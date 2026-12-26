package com.example.ui.screens

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.StopCircle
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.engine.alignment.LocalModelManager
import com.example.engine.lan.CachyOsScriptGenerator
import com.example.engine.lan.DiscoveredLanNode
import com.example.engine.lan.HANFLOW_LAN_DEFAULT_PORT
import com.example.engine.lan.LanControlAction
import com.example.engine.lan.LanHandshakeSigner
import com.example.engine.lan.LanNodeStatus
import com.example.engine.lan.LanPullableModelPreset
import com.example.engine.lan.LanPullablePresets
import com.example.engine.lan.LanRemoteModel
import com.example.engine.lan.PairedLanNodeConfig
import com.example.engine.lan.TransferDirection
import com.example.engine.lan.TransferProgress
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Full-control dashboard for the portable CachyOS HanFlow LAN Node.
 * Provides zero-config mDNS discovery, 6-digit pairing with pinned TLS + HMAC handshake,
 * live CPU/RAM monitoring (safe across CPU swaps on external SSD), remote controls,
 * streaming SAF model push, server-side preset pulls, and downloadable one-paste installer.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LanNodeScreen(
    pairedNode: PairedLanNodeConfig,
    discoveredNodes: List<DiscoveredLanNode>,
    isScanning: Boolean,
    discoveryError: String?,
    nodeStatus: LanNodeStatus?,
    remoteModels: List<LanRemoteModel>,
    isBusy: Boolean,
    transferProgress: TransferProgress?,
    statusMessage: String?,
    errorMessage: String?,
    onBack: () -> Unit,
    onStartScan: () -> Unit,
    onStopScan: () -> Unit,
    onPairNode: (host: String, port: Int, pairCode: String, certFp: String) -> Unit,
    onRefreshNode: () -> Unit,
    onPushModelUri: (Uri) -> Unit,
    onCancelTransfer: () -> Unit = {},
    onActivateRemoteModel: (String) -> Unit,
    onDeleteRemoteModel: (String) -> Unit,
    onPullPreset: (LanPullableModelPreset) -> Unit,
    onRunControl: (LanControlAction) -> Unit,
    onSetThreads: (Int) -> Unit,
    onUnpairNode: () -> Unit,
    onClearFeedback: () -> Unit = {}
) {
    BackHandler { onBack() }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    var manualEndpoint by remember { mutableStateOf(if (pairedNode.host.isNotBlank()) "${pairedNode.host}:${pairedNode.port}" else "") }
    var pairTarget by remember { mutableStateOf<Triple<String, Int, String>?>(null) } // host, port, fpPrefix
    var pairCodeInput by remember { mutableStateOf("") }
    var pairFpInput by remember { mutableStateOf("") }
    var showStopConfirm by remember { mutableStateOf(false) }
    var showUnpairConfirm by remember { mutableStateOf(false) }
    var showScriptPreview by remember { mutableStateOf(false) }
    var pendingZipImport by remember { mutableStateOf<Pair<Uri, String>?>(null) }

    val notifPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { /* If denied, in-app pinned progress card still works seamlessly. */ }

    fun requestNotifPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    val installScript = remember { CachyOsScriptGenerator.buildInstallScript(HANFLOW_LAN_DEFAULT_PORT) }
    val onePasteCommand = remember { CachyOsScriptGenerator.onePasteInstallCommand(HANFLOW_LAN_DEFAULT_PORT) }

    var sliderThreads by remember(nodeStatus?.threadCount, nodeStatus?.hardware?.logicalCores) {
        mutableFloatStateOf((nodeStatus?.threadCount ?: 1).toFloat())
    }

    LaunchedEffect(statusMessage) {
        if (!statusMessage.isNullOrBlank()) {
            snackbarHostState.showSnackbar(statusMessage, duration = SnackbarDuration.Short)
            onClearFeedback()
        }
    }
    LaunchedEffect(errorMessage) {
        if (!errorMessage.isNullOrBlank()) {
            snackbarHostState.showSnackbar(errorMessage, duration = SnackbarDuration.Long)
            onClearFeedback()
        }
    }

    fun handlePickedModelUri(uri: Uri) {
        val name = resolvePickedFileName(context, uri) ?: "model.bin"
        if (LanHandshakeSigner.isZipArchive(name)) {
            pendingZipImport = uri to name
        } else {
            requestNotifPermissionIfNeeded()
            onPushModelUri(uri)
        }
    }

    val pushModelLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            handlePickedModelUri(uri)
        }
    }

    val saveScriptLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/x-shellscript")
    ) { uri ->
        if (uri != null) {
            scope.launch(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(installScript.toByteArray(Charsets.UTF_8))
                    } ?: error("Could not open destination file.")
                }.onSuccess {
                    scope.launch(Dispatchers.Main) {
                        Toast.makeText(
                            context,
                            "Saved ${CachyOsScriptGenerator.SCRIPT_FILE_NAME}",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }.onFailure { err ->
                    scope.launch(Dispatchers.Main) {
                        Toast.makeText(context, err.message ?: "Save failed.", Toast.LENGTH_LONG).show()
                    }
                }
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize().testTag("lan_node_screen")) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Top bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("lan_node_back_button")
                ) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text("CachyOS LAN Node", style = MaterialTheme.typography.titleLarge)
                    Text(
                        "Zero-config mDNS • Pinned TLS • Portable multi-CPU",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (pairedNode.isPaired) {
                    IconButton(
                        onClick = onRefreshNode,
                        enabled = !isBusy,
                        modifier = Modifier.testTag("lan_node_top_refresh_button")
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Refresh node status")
                    }
                }
            }

            // Pinned top progress bar during active pull/push so progress is always visible while scrolling
            if (transferProgress != null) {
                TransferProgressCard(
                    progress = transferProgress,
                    onCancel = onCancelTransfer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                        .testTag("lan_pinned_transfer_card")
                )
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 92.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // 1. Connection Status Card
                item {
                    LanConnectionCard(
                        pairedNode = pairedNode,
                        nodeStatus = nodeStatus,
                        isBusy = isBusy,
                        onRefresh = onRefreshNode,
                        onUnpair = { showUnpairConfirm = true }
                    )
                }

                // 2. Auto-Discovery & Pairing Card
                item {
                    LanSectionCard(
                        icon = Icons.Rounded.Radar,
                        title = "Auto-Discovery & Pairing",
                        subtitle = "Finds _hanflow._tcp.local. nodes automatically on your Wi-Fi"
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = { if (isScanning) onStopScan() else onStartScan() },
                                modifier = Modifier.weight(1f).height(48.dp).testTag("lan_scan_toggle_button")
                            ) {
                                if (isScanning) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp,
                                        color = MaterialTheme.colorScheme.onPrimary
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text("Stop Scan")
                                } else {
                                    Icon(Icons.Rounded.Radar, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Scan LAN")
                                }
                            }
                        }

                        if (!discoveryError.isNullOrBlank()) {
                            Text(
                                discoveryError,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }

                        if (discoveredNodes.isNotEmpty()) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                discoveredNodes.forEach { node ->
                                    DiscoveredNodeRow(
                                        node = node,
                                        onPairClick = {
                                            pairCodeInput = ""
                                            pairFpInput = ""
                                            pairTarget = Triple(node.host, node.port, node.certFpPrefix)
                                        }
                                    )
                                }
                            }
                        } else if (isScanning) {
                            Text(
                                "Listening for CachyOS broadcasts on your LAN...",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                        Text(
                            "Manual host:port fallback",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = manualEndpoint,
                                onValueChange = { manualEndpoint = it },
                                label = { Text("192.168.1.x:$HANFLOW_LAN_DEFAULT_PORT") },
                                singleLine = true,
                                modifier = Modifier.weight(1f).testTag("lan_manual_endpoint_input")
                            )
                            OutlinedButton(
                                onClick = {
                                    val parsed = parseManualEndpoint(manualEndpoint)
                                    if (parsed != null) {
                                        pairCodeInput = ""
                                        pairFpInput = ""
                                        pairTarget = Triple(parsed.first, parsed.second, "")
                                    } else {
                                        Toast.makeText(
                                            context,
                                            "Enter IP or hostname (e.g. 192.168.1.25:$HANFLOW_LAN_DEFAULT_PORT)",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                },
                                modifier = Modifier.height(52.dp).testTag("lan_manual_pair_button")
                            ) {
                                Text("Pair")
                            }
                        }
                    }
                }

                // 3. Live Hardware & Server Controls Card (when paired)
                if (pairedNode.isPaired) {
                    item {
                        LanHardwareControlCard(
                            nodeStatus = nodeStatus,
                            isBusy = isBusy,
                            sliderThreads = sliderThreads,
                            onSliderChange = { sliderThreads = it },
                            onApplyThreads = { onSetThreads(sliderThreads.roundToInt()) },
                            onRunControl = { action ->
                                if (action == LanControlAction.STOP_SERVICE) {
                                    showStopConfirm = true
                                } else {
                                    onRunControl(action)
                                }
                            }
                        )
                    }

                    // 4. Remote Models & Push Card
                    item {
                        val hwRec = nodeStatus?.hardware?.let { LanHandshakeSigner.evaluateHardwareRecommendation(it) }
                        LanSectionCard(
                            icon = Icons.Rounded.Memory,
                            title = "Remote Models on CachyOS",
                            subtitle = "${remoteModels.size} installed • Pull presets, push files, or import already-downloaded models"
                        ) {
                            if (transferProgress != null) {
                                TransferProgressCard(
                                    progress = transferProgress,
                                    onCancel = onCancelTransfer,
                                    modifier = Modifier.fillMaxWidth().testTag("lan_remote_transfer_card")
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = { pushModelLauncher.launch(arrayOf("*/*")) },
                                    enabled = !isBusy && transferProgress == null,
                                    modifier = Modifier.weight(1f).height(48.dp).testTag("lan_push_model_button")
                                ) {
                                    Icon(Icons.Rounded.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Push File")
                                }
                                OutlinedButton(
                                    onClick = { pushModelLauncher.launch(arrayOf("*/*")) },
                                    enabled = !isBusy && transferProgress == null,
                                    modifier = Modifier.weight(1f).height(48.dp).testTag("lan_import_local_model_button")
                                ) {
                                    Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Import Local")
                                }
                            }
                            Text(
                                "Accepts .bin, .gguf, .onnx, or .zip (SHA-256 verified before & during transfer; .zip bundles upload as-is for extraction on the node).",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )

                            if (remoteModels.isEmpty()) {
                                Text(
                                    "No models on CachyOS yet. Push or import a local file from your phone, or pull a verified preset below.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            } else {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    remoteModels.forEach { model ->
                                        RemoteModelRow(
                                            model = model,
                                            isBusy = isBusy,
                                            onActivate = { onActivateRemoteModel(model.fileName) },
                                            onDelete = { onDeleteRemoteModel(model.fileName) }
                                        )
                                    }
                                }
                            }

                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                            Text(
                                "PULL VERIFIED WHISPER PRESETS DIRECTLY ON CACHYOS",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                            val ramTotalMb = nodeStatus?.hardware?.ramTotalMb ?: 0L
                            val isLowEndCpu = hwRec?.isLowEndBaselineCpu == true
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                LanPullablePresets.official.forEach { preset ->
                                    val alreadyPresent = remoteModels.any { it.fileName == preset.fileName }
                                    val fitsRam = ramTotalMb == 0L || ramTotalMb >= preset.minRamMb
                                    val isRecommended = (hwRec?.recommendedFileName ?: nodeStatus?.hardware?.recommendedModel) == preset.fileName
                                    val isPracticalLowEnd = isLowEndCpu && (preset.id.contains("tiny") || preset.id.contains("base"))
                                    val cpuWarning = isLowEndCpu && LanHandshakeSigner.isHeavyCpuPreset(preset.fileName)
                                    PresetPullRow(
                                        preset = preset,
                                        alreadyPresent = alreadyPresent,
                                        isRecommended = isRecommended,
                                        isPracticalDefault = isPracticalLowEnd,
                                        cpuHeavyWarning = cpuWarning,
                                        fitsRam = fitsRam,
                                        isBusy = isBusy || transferProgress != null,
                                        onPull = {
                                            requestNotifPermissionIfNeeded()
                                            onPullPreset(preset)
                                        }
                                    )
                                }
                            }
                        }
                    }
                }

                // 5. CachyOS One-Paste Setup Card (always visible)
                item {
                    LanSectionCard(
                        icon = Icons.Rounded.Terminal,
                        title = "CachyOS One-Paste Setup",
                        subtitle = "Installs portable whisper.cpp (-DGGML_NATIVE=OFF), TLS, mDNS & systemd service"
                    ) {
                        Text(
                            "Paste this into your CachyOS terminal once. Safe on external drives when you boot across different CPUs.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Button(
                            onClick = {
                                copyToClipboard(context, "HanFlow CachyOS Installer", onePasteCommand)
                                Toast.makeText(context, "One-line install command copied!", Toast.LENGTH_SHORT).show()
                            },
                            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("lan_copy_command_button")
                        ) {
                            Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Copy One-Line Paste")
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = { saveScriptLauncher.launch(CachyOsScriptGenerator.SCRIPT_FILE_NAME) },
                                modifier = Modifier.weight(1f).height(48.dp).testTag("lan_save_script_button")
                            ) {
                                Icon(Icons.Rounded.SaveAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Save .sh")
                            }
                            OutlinedButton(
                                onClick = { shareScript(context, onePasteCommand) },
                                modifier = Modifier.weight(1f).height(48.dp).testTag("lan_share_script_button")
                            ) {
                                Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Share")
                            }
                        }

                        OutlinedButton(
                            onClick = { showScriptPreview = !showScriptPreview },
                            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("lan_toggle_preview_button")
                        ) {
                            Icon(
                                if (showScriptPreview) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(if (showScriptPreview) "Hide Script Preview" else "Preview Script")
                        }

                        AnimatedVisibility(visible = showScriptPreview) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = installScript.lines().take(60).joinToString("\n") +
                                        "\n... (${installScript.lines().size} lines total)",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                    modifier = Modifier
                                        .horizontalScroll(rememberScrollState())
                                        .padding(10.dp)
                                )
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                Icon(
                                    Icons.Rounded.Security,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    "Uses one-time 6-digit pairing to issue a device key stored encrypted in Android Keystore, pinned TLS fingerprint, and signed per-request handshakes on your LAN only.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(horizontal = 16.dp, vertical = 12.dp)
        )
    }

    // Pair Dialog
    pairTarget?.let { (host, port, fpPrefix) ->
        AlertDialog(
            onDismissRequest = { pairTarget = null },
            title = { Text("Pair with CachyOS") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "Endpoint: $host:$port" +
                            if (fpPrefix.isNotBlank()) "\nTLS prefix: $fpPrefix" else "",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = pairCodeInput,
                        onValueChange = { raw -> pairCodeInput = raw.filter { it.isDigit() }.take(6) },
                        label = { Text("6-digit Pair Code") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth().testTag("lan_pair_code_input")
                    )
                    OutlinedTextField(
                        value = pairFpInput,
                        onValueChange = { pairFpInput = it },
                        label = { Text("Optional TLS SHA-256 Fingerprint") },
                        placeholder = { Text("Shown in CachyOS terminal") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("lan_pair_fp_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val code = pairCodeInput.trim()
                        val fp = pairFpInput.trim()
                        pairTarget = null
                        onPairNode(host, port, code, fp)
                    },
                    enabled = pairCodeInput.length == 6 && !isBusy,
                    modifier = Modifier.height(48.dp).testTag("lan_confirm_pair_button")
                ) {
                    Text("Pair Node")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { pairTarget = null },
                    modifier = Modifier.height(48.dp)
                ) {
                    Text("Cancel")
                }
            }
        )
    }

    // Stop Service Confirmation
    if (showStopConfirm) {
        AlertDialog(
            onDismissRequest = { showStopConfirm = false },
            title = { Text("Stop CachyOS Server?") },
            text = {
                Text("This stops hanflow-node.service on CachyOS. To start it again later, run 'systemctl --user start hanflow-node' in your CachyOS terminal.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        showStopConfirm = false
                        onRunControl(LanControlAction.STOP_SERVICE)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.height(48.dp).testTag("lan_confirm_stop_button")
                ) {
                    Text("Stop Server")
                }
            },
            dismissButton = {
                TextButton(onClick = { showStopConfirm = false }, modifier = Modifier.height(48.dp)) {
                    Text("Cancel")
                }
            }
        )
    }

    // Unpair Confirmation
    if (showUnpairConfirm) {
        AlertDialog(
            onDismissRequest = { showUnpairConfirm = false },
            title = { Text("Unpair CachyOS Node?") },
            text = {
                Text("Removes the saved endpoint, pinned certificate fingerprint, and encrypted device key from this phone.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        showUnpairConfirm = false
                        onUnpairNode()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.height(48.dp).testTag("lan_confirm_unpair_button")
                ) {
                    Text("Unpair")
                }
            },
            dismissButton = {
                TextButton(onClick = { showUnpairConfirm = false }, modifier = Modifier.height(48.dp)) {
                    Text("Cancel")
                }
            }
        )
    }

    // Explicit .zip bundle upload-mode confirmation
    pendingZipImport?.let { (zipUri, zipName) ->
        AlertDialog(
            onDismissRequest = { pendingZipImport = null },
            title = { Text("Upload .zip Bundle As-Is?") },
            text = {
                Text(
                    "'$zipName' will be SHA-256 verified and uploaded as-is into ~/hanflow-node/models/. It will not be auto-extracted by the node—unzip it on CachyOS before activating individual .bin/.gguf weights."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        pendingZipImport = null
                        requestNotifPermissionIfNeeded()
                        onPushModelUri(zipUri)
                    },
                    modifier = Modifier.height(48.dp).testTag("lan_confirm_zip_upload_button")
                ) {
                    Text("Upload As-Is")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { pendingZipImport = null },
                    modifier = Modifier.height(48.dp)
                ) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun LanConnectionCard(
    pairedNode: PairedLanNodeConfig,
    nodeStatus: LanNodeStatus?,
    isBusy: Boolean,
    onRefresh: () -> Unit,
    onUnpair: () -> Unit
) {
    val stateLabel = when {
        !pairedNode.isPaired -> "Unpaired"
        nodeStatus != null -> "Connected"
        else -> "Offline"
    }
    val positive = pairedNode.isPaired && nodeStatus != null
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            1.dp,
            if (positive) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = Modifier.fillMaxWidth().testTag("lan_connection_card")
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = when {
                            positive -> Icons.Rounded.CheckCircle
                            pairedNode.isPaired -> Icons.Rounded.WarningAmber
                            else -> Icons.Rounded.Dns
                        },
                        contentDescription = null,
                        tint = when {
                            positive -> MaterialTheme.colorScheme.tertiary
                            pairedNode.isPaired -> MaterialTheme.colorScheme.secondary
                            else -> MaterialTheme.colorScheme.primary
                        },
                        modifier = Modifier.size(24.dp)
                    )
                    Column {
                        Text(
                            text = if (pairedNode.isPaired) pairedNode.nodeName.ifBlank { pairedNode.host } else "No Node Paired",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (pairedNode.isPaired) "${pairedNode.host}:${pairedNode.port}" else "Run the setup command below on CachyOS, then scan",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (positive) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.surfaceVariant
                ) {
                    Text(
                        text = stateLabel,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = if (positive) MaterialTheme.colorScheme.onTertiaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            if (pairedNode.isPaired) {
                if (pairedNode.certSha256.isNotBlank()) {
                    Text(
                        text = "Pinned TLS SHA-256: ${pairedNode.certSha256.take(16)}…",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onRefresh,
                        enabled = !isBusy,
                        modifier = Modifier.weight(1f).height(48.dp).testTag("lan_refresh_button")
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Refresh")
                    }
                    OutlinedButton(
                        onClick = onUnpair,
                        enabled = !isBusy,
                        modifier = Modifier.weight(1f).height(48.dp).testTag("lan_unpair_button")
                    ) {
                        Icon(Icons.Rounded.LinkOff, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Unpair")
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LanHardwareControlCard(
    nodeStatus: LanNodeStatus?,
    isBusy: Boolean,
    sliderThreads: Float,
    onSliderChange: (Float) -> Unit,
    onApplyThreads: () -> Unit,
    onRunControl: (LanControlAction) -> Unit
) {
    LanSectionCard(
        icon = Icons.Rounded.Tune,
        title = "Live Hardware & Controls",
        subtitle = "Auto-probes CPU on every boot so swapping machines stays safe"
    ) {
        if (nodeStatus == null) {
            Text(
                "Tap Refresh once your CachyOS node is online to load live CPU, RAM, and control options.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            return@LanSectionCard
        }

        val hw = nodeStatus.hardware
        val hwRec = LanHandshakeSigner.evaluateHardwareRecommendation(hw)
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    hw.cpuModel,
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    "${hw.arch} • ${hw.physicalCores}C / ${hw.logicalCores}T • ISA: ${hw.isaFlags.joinToString(", ").ifBlank { "baseline" }}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                val ramUsedMb = (hw.ramTotalMb - hw.ramAvailMb).coerceAtLeast(0L)
                val ramFrac = if (hw.ramTotalMb > 0L) (ramUsedMb.toFloat() / hw.ramTotalMb.toFloat()).coerceIn(0f, 1f) else 0f
                Text(
                    "RAM: ${ramUsedMb} / ${hw.ramTotalMb} MB used • Disk free: ${hw.diskFreeMb / 1024} GB",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                LinearProgressIndicator(progress = { ramFrac }, modifier = Modifier.fillMaxWidth())
                Text(
                    "Active model: ${nodeStatus.activeModel ?: "None loaded"} • Recommended: ${hwRec.recommendedFileName}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }

        if (hwRec.warningMessage != null) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary),
                modifier = Modifier.fillMaxWidth().testTag("lan_cpu_guardrail_warning")
            ) {
                Row(
                    modifier = Modifier.padding(10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Icon(
                        Icons.Rounded.WarningAmber,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        hwRec.warningMessage,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                }
            }
        }

        // Thread slider
        val maxThreads = hw.logicalCores.coerceAtLeast(1)
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "Whisper CPU Threads: ${sliderThreads.roundToInt()} / $maxThreads",
                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold)
                )
                Text(
                    "Suggested: ${hw.recommendedThreads}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Slider(
                value = sliderThreads.coerceIn(1f, maxThreads.toFloat()),
                onValueChange = onSliderChange,
                valueRange = 1f..maxThreads.toFloat(),
                steps = (maxThreads - 2).coerceAtLeast(0),
                enabled = maxThreads > 1 && !isBusy,
                modifier = Modifier.fillMaxWidth().testTag("lan_threads_slider")
            )
            OutlinedButton(
                onClick = onApplyThreads,
                enabled = !isBusy,
                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("lan_apply_threads_button")
            ) {
                Text("Apply Threads (${sliderThreads.roundToInt()})")
            }
        }

        // Remote action buttons
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = { onRunControl(LanControlAction.REPROBE_HW) },
                enabled = !isBusy,
                modifier = Modifier.height(48.dp).testTag("lan_reprobe_button")
            ) {
                Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Re-Probe CPU")
            }
            OutlinedButton(
                onClick = { onRunControl(LanControlAction.UNLOAD_MODEL) },
                enabled = !isBusy,
                modifier = Modifier.height(48.dp).testTag("lan_unload_model_button")
            ) {
                Icon(Icons.Rounded.StopCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Unload Model")
            }
            OutlinedButton(
                onClick = { onRunControl(LanControlAction.ROTATE_PAIR_CODE) },
                enabled = !isBusy,
                modifier = Modifier.height(48.dp).testTag("lan_rotate_code_button")
            ) {
                Icon(Icons.Rounded.Key, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("New Pair Code")
            }
            OutlinedButton(
                onClick = { onRunControl(LanControlAction.RESTART_SERVICE) },
                enabled = !isBusy,
                modifier = Modifier.height(48.dp).testTag("lan_restart_service_button")
            ) {
                Icon(Icons.Rounded.RestartAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Restart Server")
            }
            OutlinedButton(
                onClick = { onRunControl(LanControlAction.STOP_SERVICE) },
                enabled = !isBusy,
                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                modifier = Modifier.height(48.dp).testTag("lan_stop_service_button")
            ) {
                Icon(Icons.Rounded.PowerSettingsNew, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Stop Server")
            }
        }
    }
}

@Composable
private fun DiscoveredNodeRow(
    node: DiscoveredLanNode,
    onPairClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    node.serviceName,
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val specs = buildList {
                    add(node.endpointLabel)
                    if (node.cores.isNotBlank()) add("${node.cores}C")
                    if (node.ramGb.isNotBlank()) add("${node.ramGb} GB RAM")
                    if (node.pairingOpen) add("Pair open")
                }.joinToString(" • ")
                Text(
                    specs,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(Modifier.width(8.dp))
            Button(
                onClick = onPairClick,
                modifier = Modifier.height(48.dp).testTag("lan_pair_discovered_${node.serviceName}")
            ) {
                Text("Pair")
            }
        }
    }
}

@Composable
private fun RemoteModelRow(
    model: LanRemoteModel,
    isBusy: Boolean,
    onActivate: () -> Unit,
    onDelete: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (model.isActive) MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.45f)
        else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    model.fileName,
                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    LocalModelManager.formatBytes(model.sizeBytes) +
                        " • ${model.family}" +
                        if (model.isActive) " • ACTIVE" else "",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (model.isActive) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (!model.isActive) {
                OutlinedButton(
                    onClick = onActivate,
                    enabled = !isBusy,
                    modifier = Modifier.height(48.dp).testTag("lan_activate_${model.fileName}")
                ) {
                    Text("Activate")
                }
            }
            IconButton(
                onClick = onDelete,
                enabled = !isBusy,
                modifier = Modifier.testTag("lan_delete_${model.fileName}")
            ) {
                Icon(
                    Icons.Rounded.DeleteOutline,
                    contentDescription = "Delete ${model.fileName} from CachyOS",
                    tint = MaterialTheme.colorScheme.error
                )
            }
        }
    }
}

@Composable
private fun PresetPullRow(
    preset: LanPullableModelPreset,
    alreadyPresent: Boolean,
    isRecommended: Boolean,
    isPracticalDefault: Boolean = false,
    cpuHeavyWarning: Boolean = false,
    fitsRam: Boolean,
    isBusy: Boolean,
    onPull: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = when {
            cpuHeavyWarning && !alreadyPresent -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.25f)
            isRecommended -> MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.35f)
            else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
        },
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    preset.displayName + if (isRecommended) " ★" else "",
                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    "${preset.sizeLabel} • min ~${preset.minRamMb} MB RAM" +
                        when {
                            alreadyPresent -> " • Already on node"
                            cpuHeavyWarning -> " • Warning: very slow on baseline dual-core/no-AVX2 CPU"
                            !fitsRam -> " • Tight on current RAM"
                            isRecommended && isPracticalDefault -> " • Practical default for this CPU"
                            isPracticalDefault -> " • Practical CPU choice"
                            isRecommended -> " • Best match for this CPU/RAM"
                            else -> ""
                        },
                    style = MaterialTheme.typography.labelSmall,
                    color = when {
                        cpuHeavyWarning && !alreadyPresent -> MaterialTheme.colorScheme.error
                        isRecommended || isPracticalDefault -> MaterialTheme.colorScheme.primary
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )
            }
            OutlinedButton(
                onClick = onPull,
                enabled = !isBusy && !alreadyPresent,
                modifier = Modifier.height(48.dp).testTag("lan_pull_${preset.id}")
            ) {
                Icon(Icons.Rounded.CloudDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(if (alreadyPresent) "Installed" else "Pull")
            }
        }
    }
}

@Composable
private fun TransferProgressCard(
    progress: TransferProgress,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.78f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = MaterialTheme.colorScheme.primary
                    ) {
                        Text(
                            text = progress.direction.label,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                    Text(
                        text = progress.activeFileName,
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (progress.canCancel) {
                    TextButton(
                        onClick = onCancel,
                        modifier = Modifier.height(48.dp).testTag("lan_cancel_transfer_button")
                    ) {
                        Text("Cancel", color = MaterialTheme.colorScheme.error)
                    }
                }
            }
            if (progress.percent != null) {
                LinearProgressIndicator(
                    progress = { (progress.percent / 100f).coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth()
                )
            } else {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }
            val metricsLine = buildList {
                if (progress.totalBytes > 0L) {
                    add("${LanHandshakeSigner.formatBytesCompact(progress.bytesTransferred)} / ${LanHandshakeSigner.formatBytesCompact(progress.totalBytes)}")
                } else if (progress.bytesTransferred > 0L) {
                    add(LanHandshakeSigner.formatBytesCompact(progress.bytesTransferred))
                }
                if (progress.percent != null) add("${progress.percent}%")
                if (progress.speedLabel.isNotBlank()) add(progress.speedLabel)
                if (progress.isZipArchive) add(".zip as-is")
            }.joinToString(" • ")
            Text(
                text = if (metricsLine.isNotBlank()) "${progress.statusText}  ($metricsLine)" else progress.statusText,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )
        }
    }
}

private fun resolvePickedFileName(context: Context, uri: Uri): String? = runCatching {
    context.contentResolver.query(
        uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null
    )?.use { cursor ->
        if (cursor.moveToFirst()) cursor.getString(0) else null
    } ?: uri.lastPathSegment?.substringAfterLast('/')
}.getOrNull()

@Composable
private fun LanSectionCard(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    content: @Composable () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                    Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            content()
        }
    }
}

private fun parseManualEndpoint(raw: String): Pair<String, Int>? {
    val clean = raw.trim()
        .removePrefix("https://")
        .removePrefix("http://")
        .substringBefore('/')
    if (clean.isEmpty()) return null
    return if (clean.contains(':')) {
        val host = clean.substringBeforeLast(':').trim()
        val port = clean.substringAfterLast(':').trim().toIntOrNull()
        if (host.isNotBlank() && port != null && port in 1..65535) host to port else null
    } else {
        clean to HANFLOW_LAN_DEFAULT_PORT
    }
}

private fun copyToClipboard(context: Context, label: String, text: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    clipboard.setPrimaryClip(ClipData.newPlainText(label, text))
}

private fun shareScript(context: Context, text: String) {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, CachyOsScriptGenerator.SCRIPT_FILE_NAME)
        putExtra(Intent.EXTRA_TEXT, text)
    }
    context.startActivity(Intent.createChooser(intent, "Share CachyOS Installer"))
}
