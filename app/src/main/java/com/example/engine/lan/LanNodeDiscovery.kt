package com.example.engine.lan

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.net.Inet4Address

/**
 * Zero-config LAN discovery using Android's built-in [NsdManager] looking for
 * `_hanflow._tcp.` services advertised by CachyOS via Avahi / python-zeroconf.
 */
class LanNodeDiscovery(private val context: Context) {
    private val nsdManager = context.getSystemService(Context.NSD_SERVICE) as? NsdManager
    private val wifiManager = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager

    private val _discovered = MutableStateFlow<List<DiscoveredLanNode>>(emptyList())
    val discoveredNodes: StateFlow<List<DiscoveredLanNode>> = _discovered.asStateFlow()

    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    private val _lastError = MutableStateFlow<String?>(null)
    val lastError: StateFlow<String?> = _lastError.asStateFlow()

    private var discoveryListener: NsdManager.DiscoveryListener? = null
    private var multicastLock: WifiManager.MulticastLock? = null

    fun startScan() {
        val manager = nsdManager ?: run {
            _lastError.value = "Network Service Discovery is unavailable on this device."
            return
        }
        stopScan()
        _lastError.value = null
        _discovered.value = emptyList()

        runCatching {
            val lock = wifiManager?.createMulticastLock("hanflow_mdns_lock")?.apply {
                setReferenceCounted(false)
                acquire()
            }
            multicastLock = lock
        }

        val listener = object : NsdManager.DiscoveryListener {
            override fun onStartDiscoveryFailed(serviceType: String?, errorCode: Int) {
                _isScanning.value = false
                _lastError.value = "Discovery failed (code $errorCode). You can enter host:port manually."
                releaseMulticastLock()
            }

            override fun onStopDiscoveryFailed(serviceType: String?, errorCode: Int) {
                _isScanning.value = false
                releaseMulticastLock()
            }

            override fun onDiscoveryStarted(serviceType: String?) {
                _isScanning.value = true
            }

            override fun onDiscoveryStopped(serviceType: String?) {
                _isScanning.value = false
                releaseMulticastLock()
            }

            override fun onServiceFound(serviceInfo: NsdServiceInfo) {
                resolveService(manager, serviceInfo)
            }

            override fun onServiceLost(serviceInfo: NsdServiceInfo) {
                val name = serviceInfo.serviceName
                _discovered.value = _discovered.value.filterNot { it.serviceName == name }
            }
        }
        discoveryListener = listener
        runCatching {
            manager.discoverServices(HANFLOW_MDNS_SERVICE_TYPE, NsdManager.PROTOCOL_DNS_SD, listener)
        }.onFailure { err ->
            _isScanning.value = false
            _lastError.value = err.message ?: "Could not start LAN scan."
            releaseMulticastLock()
        }
    }

    private fun resolveService(manager: NsdManager, serviceInfo: NsdServiceInfo) {
        @Suppress("DEPRECATION")
        runCatching {
            manager.resolveService(serviceInfo, object : NsdManager.ResolveListener {
                override fun onResolveFailed(info: NsdServiceInfo?, errorCode: Int) {
                    // Transient busy error is common when several peers reply at once; ignore safely.
                }

                override fun onServiceResolved(resolved: NsdServiceInfo) {
                    val hostAddr = resolveIpv4(resolved) ?: return
                    val attrs = resolved.attributes.orEmpty()
                    fun txt(key: String): String = attrs[key]?.toString(Charsets.UTF_8).orEmpty()

                    val node = DiscoveredLanNode(
                        serviceName = resolved.serviceName.ifBlank { txt("node").ifBlank { "hanflow-node" } },
                        host = hostAddr,
                        port = resolved.port,
                        version = txt("ver").ifBlank { "1" },
                        ramGb = txt("ram_gb"),
                        cores = txt("cores"),
                        certFpPrefix = txt("fp"),
                        pairingOpen = txt("pair") == "1"
                    )
                    val current = _discovered.value.toMutableList()
                    val existingIdx = current.indexOfFirst { it.host == node.host && it.port == node.port }
                    if (existingIdx >= 0) current[existingIdx] = node else current.add(node)
                    _discovered.value = current
                }
            })
        }
    }

    @Suppress("DEPRECATION")
    private fun resolveIpv4(info: NsdServiceInfo): String? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            info.hostAddresses.firstOrNull { it is Inet4Address }?.hostAddress?.let { return it }
            info.hostAddresses.firstOrNull()?.hostAddress?.let { return it }
        }
        return info.host?.hostAddress
    }

    fun stopScan() {
        val listener = discoveryListener
        discoveryListener = null
        if (listener != null) {
            runCatching { nsdManager?.stopServiceDiscovery(listener) }
        }
        _isScanning.value = false
        releaseMulticastLock()
    }

    private fun releaseMulticastLock() {
        runCatching {
            if (multicastLock?.isHeld == true) multicastLock?.release()
        }
        multicastLock = null
    }
}
