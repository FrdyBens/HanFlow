package com.example.engine.lan

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okio.BufferedSink
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.URLEncoder
import java.security.MessageDigest
import java.security.SecureRandom
import java.security.cert.CertificateException
import java.security.cert.X509Certificate
import java.util.UUID
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import javax.net.ssl.SSLContext
import javax.net.ssl.TrustManager
import javax.net.ssl.X509TrustManager
import kotlin.coroutines.coroutineContext

/**
 * Real HTTPS client for the CachyOS HanFlow LAN Node.
 * - Pins the exact self-signed TLS cert SHA-256 fingerprint captured during pairing (never trusts arbitrary certs).
 * - Signs every authenticated request with HMAC-SHA256 + timestamp + single-use nonce + body SHA-256.
 * - Streams model files directly from Android SAF URIs without buffering whole weights in RAM.
 */
class LanNodeClient(private val context: Context) {

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()
    private val octetMediaType = "application/octet-stream".toMediaType()
    private val activeCallRef = AtomicReference<Call?>(null)
    @Volatile
    private var transferCanceled = false

    fun cancelActiveTransfer() {
        transferCanceled = true
        activeCallRef.getAndSet(null)?.cancel()
        cleanupClientStagingParts()
    }

    /** Removes any stale client-side `.part` staging files created during interrupted transfers. */
    fun cleanupClientStagingParts() {
        runCatching {
            val dir = File(context.cacheDir, "lan_staging")
            if (dir.exists()) {
                dir.listFiles()?.forEach { file ->
                    if (file.isFile && file.name.endsWith(".part")) {
                        file.delete()
                    }
                }
            }
        }
    }

    private fun buildPinnedClient(
        expectedCertSha256: String,
        allowTrustOnFirstPair: Boolean = false,
        timeoutSec: Long = 30L
    ): OkHttpClient {
        val normExpected = LanHandshakeSigner.normalizeFingerprint(expectedCertSha256)
        val trustManager = object : X509TrustManager {
            override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?) = Unit
            override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
            override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) {
                val leaf = chain?.firstOrNull() ?: throw CertificateException("Server presented no TLS certificate.")
                val actualFp = MessageDigest.getInstance("SHA-256")
                    .digest(leaf.encoded)
                    .joinToString("") { "%02x".format(it) }
                if (normExpected.isNotEmpty()) {
                    if (!actualFp.equals(normExpected, ignoreCase = true)) {
                        throw CertificateException("TLS fingerprint mismatch! Expected ${normExpected.take(12)}..., got ${actualFp.take(12)}...")
                    }
                } else if (!allowTrustOnFirstPair) {
                    throw CertificateException("No pinned certificate fingerprint configured for this LAN node.")
                }
            }
        }
        val sslCtx = SSLContext.getInstance("TLS").apply {
            init(null, arrayOf<TrustManager>(trustManager), SecureRandom())
        }
        return OkHttpClient.Builder()
            .sslSocketFactory(sslCtx.socketFactory, trustManager)
            .hostnameVerifier { _, _ -> true } // Verified strictly via pinned leaf cert SHA-256 fingerprint
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(timeoutSec, TimeUnit.SECONDS)
            .writeTimeout(timeoutSec, TimeUnit.SECONDS)
            .build()
    }

    /** Exchanges a one-time 6-digit pairing code over pinned TLS for a persistent per-device HMAC key. */
    suspend fun pair(
        host: String,
        port: Int,
        pairCode: String,
        expectedFingerprint: String
    ): Result<LanPairResult> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanFp = LanHandshakeSigner.normalizeFingerprint(expectedFingerprint)
            val client = buildPinnedClient(cleanFp, allowTrustOnFirstPair = cleanFp.isEmpty())
            val bodyJson = JSONObject().put("pairCode", pairCode.trim()).toString()
            val req = Request.Builder()
                .url("https://${host.trim()}:$port/v1/pair")
                .post(bodyJson.toRequestBody(jsonMediaType))
                .build()
            client.newCall(req).execute().use { resp ->
                val text = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    val errMsg = runCatching { JSONObject(text).optString("error") }.getOrNull()
                    throw IllegalStateException(errMsg?.ifBlank { null } ?: "Pairing failed (HTTP ${resp.code}).")
                }
                val obj = JSONObject(text)
                val serverFp = LanHandshakeSigner.normalizeFingerprint(obj.optString("certSha256"))
                if (cleanFp.isNotEmpty() && serverFp.isNotEmpty() && !cleanFp.equals(serverFp, ignoreCase = true)) {
                    throw SecurityException("Returned certificate fingerprint does not match pairing pin.")
                }
                LanPairResult(
                    nodeName = obj.optString("nodeName", host),
                    deviceId = obj.getString("deviceId"),
                    deviceKeyHex = obj.getString("deviceKeyHex"),
                    certSha256 = cleanFp.ifEmpty { serverFp }
                )
            }
        }
    }

    private fun signedRequest(
        cfg: PairedLanNodeConfig,
        method: String,
        path: String,
        bodyBytes: ByteArray = ByteArray(0),
        body: RequestBody? = null,
        extraHeaders: Map<String, String> = emptyMap(),
        precomputedSha256: String? = null
    ): Request {
        val ts = System.currentTimeMillis() / 1000L
        val nonce = UUID.randomUUID().toString().replace("-", "")
        val sha = precomputedSha256 ?: LanHandshakeSigner.sha256Hex(bodyBytes)
        val sig = LanHandshakeSigner.signRequest(cfg.deviceKeyHex, method, path, ts, nonce, sha)
        val builder = Request.Builder()
            .url("${cfg.baseUrl}$path")
            .header("X-HF-Device", cfg.deviceId)
            .header("X-HF-Ts", ts.toString())
            .header("X-HF-Nonce", nonce)
            .header("X-HF-Sig", sig)
        if (precomputedSha256 != null) {
            builder.header("X-HF-Body-Sha256", precomputedSha256)
        }
        extraHeaders.forEach { (k, v) -> builder.header(k, v) }
        when (method.uppercase()) {
            "GET" -> builder.get()
            "DELETE" -> builder.delete()
            "POST" -> builder.post(body ?: bodyBytes.toRequestBody(jsonMediaType))
            "PUT" -> builder.put(body ?: bodyBytes.toRequestBody(octetMediaType))
        }
        return builder.build()
    }

    suspend fun fetchStatus(cfg: PairedLanNodeConfig): Result<LanNodeStatus> = withContext(Dispatchers.IO) {
        runCatching {
            val client = buildPinnedClient(cfg.certSha256, timeoutSec = 10L)
            client.newCall(signedRequest(cfg, "GET", "/v1/node/status")).execute().use { resp ->
                val text = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) throw IllegalStateException(parseError(text, resp.code))
                parseStatus(JSONObject(text))
            }
        }
    }

    suspend fun listModels(cfg: PairedLanNodeConfig): Result<List<LanRemoteModel>> = withContext(Dispatchers.IO) {
        runCatching {
            val client = buildPinnedClient(cfg.certSha256, timeoutSec = 15L)
            client.newCall(signedRequest(cfg, "GET", "/v1/models")).execute().use { resp ->
                val text = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) throw IllegalStateException(parseError(text, resp.code))
                val arr: JSONArray = JSONObject(text).optJSONArray("models") ?: JSONArray()
                List(arr.length()) { i ->
                    val o = arr.getJSONObject(i)
                    LanRemoteModel(
                        fileName = o.getString("fileName"),
                        sizeBytes = o.optLong("sizeBytes", 0L),
                        sha256 = o.optString("sha256", ""),
                        isActive = o.optBoolean("isActive", false),
                        family = o.optString("family", "whisper_cpp")
                    )
                }
            }
        }
    }

    /** Streams a local model file picked via SAF directly to `~/hanflow-node/models/<name>` on CachyOS. */
    suspend fun pushModelFromUri(
        cfg: PairedLanNodeConfig,
        uri: Uri,
        rawFileName: String,
        onProgress: (TransferProgress) -> Unit = {}
    ): Result<String> = withContext(Dispatchers.IO) {
        transferCanceled = false
        try {
            val safeName = LanHandshakeSigner.sanitizeModelFileName(rawFileName)
                ?: return@withContext Result.failure(IllegalArgumentException("Unsupported model filename '$rawFileName'."))
            val isZip = LanHandshakeSigner.isZipArchive(safeName)
            val estTotal = queryFileSize(uri)

            // Pass 1: streaming SHA-256 + byte size (low RAM even for 1 GB+ models)
            onProgress(
                TransferProgress(
                    activeFileName = safeName,
                    direction = TransferDirection.PUSH,
                    bytesTransferred = 0L,
                    totalBytes = estTotal,
                    percent = if (estTotal > 0L) 0 else null,
                    statusText = if (isZip) "Verifying SHA-256 (.zip uploads as-is)..." else "Verifying SHA-256...",
                    canCancel = true,
                    isZipArchive = isZip
                )
            )
            val digest = MessageDigest.getInstance("SHA-256")
            var totalBytes = 0L
            val hashStartNs = System.nanoTime()
            var lastHashEmitMs = 0L
            val buf = ByteArray(64 * 1024)
            context.contentResolver.openInputStream(uri)?.use { input ->
                while (true) {
                    coroutineContext.ensureActive()
                    if (transferCanceled) throw CancellationException("Upload canceled.")
                    val n = input.read(buf)
                    if (n < 0) break
                    digest.update(buf, 0, n)
                    totalBytes += n
                    val nowMs = System.currentTimeMillis()
                    if (nowMs - lastHashEmitMs >= 160L) {
                        lastHashEmitMs = nowMs
                        val elapsedSec = ((System.nanoTime() - hashStartNs) / 1e9).coerceAtLeast(0.05)
                        val speed = LanHandshakeSigner.formatTransferSpeed(totalBytes / elapsedSec)
                        val pct = if (estTotal > 0L) ((totalBytes * 100L) / estTotal).toInt().coerceIn(0, 99) else null
                        onProgress(
                            TransferProgress(
                                activeFileName = safeName,
                                direction = TransferDirection.PUSH,
                                bytesTransferred = totalBytes,
                                totalBytes = estTotal,
                                percent = pct,
                                speedLabel = speed,
                                statusText = if (isZip) "Hashing .zip bundle (uploads as-is)..." else "Hashing file before push...",
                                canCancel = true,
                                isZipArchive = isZip
                            )
                        )
                    }
                }
            } ?: return@withContext Result.failure(IllegalStateException("Could not open selected file."))
            val bodySha = digest.digest().joinToString("") { "%02x".format(it) }

            val uploadStartNs = System.nanoTime()
            var lastUploadEmitMs = 0L
            onProgress(
                TransferProgress(
                    activeFileName = safeName,
                    direction = TransferDirection.PUSH,
                    bytesTransferred = 0L,
                    totalBytes = totalBytes,
                    percent = 0,
                    statusText = if (isZip) "Uploading .zip as-is to CachyOS..." else "Uploading to CachyOS...",
                    canCancel = true,
                    isZipArchive = isZip
                )
            )

            val streamingBody = object : RequestBody() {
                override fun contentType() = octetMediaType
                override fun contentLength() = totalBytes
                override fun writeTo(sink: BufferedSink) {
                    var sent = 0L
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        val chunk = ByteArray(64 * 1024)
                        while (true) {
                            if (transferCanceled) throw IOException("Upload canceled by user.")
                            val read = input.read(chunk)
                            if (read < 0) break
                            sink.write(chunk, 0, read)
                            sent += read
                            val nowMs = System.currentTimeMillis()
                            if (nowMs - lastUploadEmitMs >= 150L || sent == totalBytes) {
                                lastUploadEmitMs = nowMs
                                val elapsedSec = ((System.nanoTime() - uploadStartNs) / 1e9).coerceAtLeast(0.05)
                                val speed = LanHandshakeSigner.formatTransferSpeed(sent / elapsedSec)
                                val pct = if (totalBytes > 0L) ((sent * 100L) / totalBytes).toInt().coerceIn(0, 100) else null
                                onProgress(
                                    TransferProgress(
                                        activeFileName = safeName,
                                        direction = TransferDirection.PUSH,
                                        bytesTransferred = sent,
                                        totalBytes = totalBytes,
                                        percent = pct,
                                        speedLabel = speed,
                                        statusText = if (isZip) {
                                            "Uploading .zip as-is (extract on node)..."
                                        } else {
                                            "Streaming to CachyOS..."
                                        },
                                        canCancel = true,
                                        isZipArchive = isZip
                                    )
                                )
                            }
                        }
                    } ?: throw IllegalStateException("Selected file closed during upload.")
                }
            }

            val encodedName = URLEncoder.encode(safeName, "UTF-8").replace("+", "%20")
            val path = "/v1/models/$encodedName"
            val client = buildPinnedClient(cfg.certSha256, timeoutSec = 300L)
            val req = signedRequest(
                cfg = cfg,
                method = "PUT",
                path = path,
                body = streamingBody,
                precomputedSha256 = bodySha
            )
            val call = client.newCall(req)
            activeCallRef.set(call)
            call.execute().use { resp ->
                val text = resp.body?.string().orEmpty()
                if (transferCanceled) throw CancellationException("Upload canceled.")
                if (!resp.isSuccessful) throw IllegalStateException(parseError(text, resp.code))
                val sizeLabel = LanHandshakeSigner.formatBytesCompact(totalBytes)
                val suffix = if (isZip) " (uploaded as-is; extract on CachyOS to load weights)" else ""
                Result.success("Pushed $safeName ($sizeLabel) to CachyOS$suffix.")
            }
        } catch (ce: CancellationException) {
            cleanupClientStagingParts()
            Result.failure(ce)
        } catch (t: Throwable) {
            cleanupClientStagingParts()
            if (transferCanceled) {
                Result.failure(CancellationException("Upload canceled."))
            } else {
                Result.failure(t)
            }
        } finally {
            activeCallRef.set(null)
        }
    }

    private fun queryFileSize(uri: Uri): Long = runCatching {
        context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { it.length } ?: -1L
    }.getOrDefault(-1L)

    suspend fun activateRemoteModel(cfg: PairedLanNodeConfig, fileName: String): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val safe = LanHandshakeSigner.sanitizeModelFileName(fileName)
                ?: throw IllegalArgumentException("Invalid model filename.")
            val path = "/v1/models/${URLEncoder.encode(safe, "UTF-8").replace("+", "%20")}/activate"
            val client = buildPinnedClient(cfg.certSha256, timeoutSec = 15L)
            client.newCall(signedRequest(cfg, "POST", path)).execute().use { resp ->
                val text = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) throw IllegalStateException(parseError(text, resp.code))
                "Activated $safe on CachyOS."
            }
        }
    }

    suspend fun deleteRemoteModel(cfg: PairedLanNodeConfig, fileName: String): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val safe = LanHandshakeSigner.sanitizeModelFileName(fileName)
                ?: throw IllegalArgumentException("Invalid model filename.")
            val path = "/v1/models/${URLEncoder.encode(safe, "UTF-8").replace("+", "%20")}"
            val client = buildPinnedClient(cfg.certSha256, timeoutSec = 15L)
            client.newCall(signedRequest(cfg, "DELETE", path)).execute().use { resp ->
                val text = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) throw IllegalStateException(parseError(text, resp.code))
                "Deleted $safe from CachyOS."
            }
        }
    }

    /**
     * Triggers a server-side pull on CachyOS with live byte-level NDJSON progress streaming.
     * Falls back cleanly to indeterminate elapsed-time progress if the server replies with plain JSON.
     */
    suspend fun pullPresetOnServer(
        cfg: PairedLanNodeConfig,
        preset: LanPullableModelPreset,
        onProgress: (TransferProgress) -> Unit = {}
    ): Result<String> = withContext(Dispatchers.IO) {
        transferCanceled = false
        try {
            val startNs = System.nanoTime()
            onProgress(
                TransferProgress(
                    activeFileName = preset.fileName,
                    direction = TransferDirection.PULL,
                    bytesTransferred = 0L,
                    totalBytes = -1L,
                    percent = null,
                    statusText = "Starting pull on CachyOS...",
                    canCancel = true
                )
            )
            val payload = JSONObject()
                .put("fileName", preset.fileName)
                .put("url", preset.url)
                .toString()
                .toByteArray(Charsets.UTF_8)
            val client = buildPinnedClient(cfg.certSha256, timeoutSec = 600L)
            val req = signedRequest(
                cfg = cfg,
                method = "POST",
                path = "/v1/models/download",
                bodyBytes = payload,
                extraHeaders = mapOf(
                    "Accept" to "application/x-ndjson, application/json",
                    "X-HF-Stream" to "1"
                )
            )
            val call = client.newCall(req)
            activeCallRef.set(call)

            coroutineScope {
                var streamingStarted = false
                val tickerJob = launch {
                    while (!streamingStarted && !transferCanceled) {
                        delay(900L)
                        if (streamingStarted || transferCanceled) break
                        val elapsedSec = ((System.nanoTime() - startNs) / 1e9).toInt().coerceAtLeast(1)
                        onProgress(
                            TransferProgress(
                                activeFileName = preset.fileName,
                                direction = TransferDirection.PULL,
                                bytesTransferred = 0L,
                                totalBytes = -1L,
                                percent = null,
                                statusText = "Pulling on CachyOS (${elapsedSec}s elapsed)...",
                                canCancel = true
                            )
                        )
                    }
                }
                try {
                    call.execute().use { resp ->
                        if (transferCanceled) throw CancellationException("Pull canceled.")
                        val contentType = resp.header("Content-Type").orEmpty().lowercase()
                        if (!resp.isSuccessful) {
                            val errBody = resp.body?.string().orEmpty()
                            throw IllegalStateException(parseError(errBody, resp.code))
                        }
                        if (contentType.contains("ndjson")) {
                            streamingStarted = true
                            tickerJob.cancel()
                            val source = resp.body?.source()
                                ?: throw IllegalStateException("Server closed progress stream unexpectedly.")
                            var finalMsg: String? = null
                            var lastEmitMs = 0L
                            while (!source.exhausted()) {
                                coroutineContext.ensureActive()
                                if (transferCanceled) throw CancellationException("Pull canceled.")
                                val line = source.readUtf8Line() ?: break
                                if (line.isBlank()) continue
                                val ev = runCatching { JSONObject(line) }.getOrNull() ?: continue
                                when (ev.optString("event")) {
                                    "progress" -> {
                                        val nowMs = System.currentTimeMillis()
                                        val got = ev.optLong("bytesTransferred", 0L)
                                        val total = ev.optLong("totalBytes", -1L)
                                        val pct = if (total > 0L) ((got * 100L) / total).toInt().coerceIn(0, 100) else null
                                        if (nowMs - lastEmitMs >= 150L || pct == 100) {
                                            lastEmitMs = nowMs
                                            val elapsedSec = ((System.nanoTime() - startNs) / 1e9).coerceAtLeast(0.05)
                                            val speed = LanHandshakeSigner.formatTransferSpeed(got / elapsedSec)
                                            val status = if (total > 0L) {
                                                "Downloading on CachyOS..."
                                            } else {
                                                "Downloading (${LanHandshakeSigner.formatBytesCompact(got)}, total unknown)..."
                                            }
                                            onProgress(
                                                TransferProgress(
                                                    activeFileName = preset.fileName,
                                                    direction = TransferDirection.PULL,
                                                    bytesTransferred = got,
                                                    totalBytes = total,
                                                    percent = pct,
                                                    speedLabel = speed,
                                                    statusText = status,
                                                    canCancel = true
                                                )
                                            )
                                        }
                                    }
                                    "done" -> {
                                        val sz = ev.optLong("sizeBytes", 0L)
                                        finalMsg = "Downloaded ${preset.displayName} (${LanHandshakeSigner.formatBytesCompact(sz)}) on CachyOS."
                                    }
                                    "error" -> {
                                        throw IllegalStateException(ev.optString("error", "Server pull failed."))
                                    }
                                }
                            }
                            Result.success(finalMsg ?: "Downloaded ${preset.displayName} on CachyOS.")
                        } else {
                            streamingStarted = true
                            tickerJob.cancel()
                            val text = resp.body?.string().orEmpty()
                            val sizeBytes = runCatching { JSONObject(text).optLong("sizeBytes", 0L) }.getOrDefault(0L)
                            val sizeText = if (sizeBytes > 0L) " (${LanHandshakeSigner.formatBytesCompact(sizeBytes)})" else ""
                            Result.success("Downloaded ${preset.displayName}$sizeText on CachyOS.")
                        }
                    }
                } finally {
                    tickerJob.cancel()
                }
            }
        } catch (ce: CancellationException) {
            cleanupClientStagingParts()
            Result.failure(ce)
        } catch (t: Throwable) {
            cleanupClientStagingParts()
            if (transferCanceled) {
                Result.failure(CancellationException("Pull canceled."))
            } else {
                Result.failure(t)
            }
        } finally {
            activeCallRef.set(null)
        }
    }

    suspend fun sendControl(
        cfg: PairedLanNodeConfig,
        action: LanControlAction,
        threads: Int? = null
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val obj = JSONObject().put("action", action.wireName)
            if (threads != null) obj.put("threads", threads)
            val payload = obj.toString().toByteArray(Charsets.UTF_8)
            val client = buildPinnedClient(cfg.certSha256, timeoutSec = 20L)
            client.newCall(signedRequest(cfg, "POST", "/v1/control", bodyBytes = payload)).execute().use { resp ->
                val text = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) throw IllegalStateException(parseError(text, resp.code))
                val respObj = JSONObject(text)
                val pairCode = respObj.optString("pairCode", "")
                val msg = respObj.optString("message", "${action.label} succeeded.")
                if (pairCode.isNotEmpty()) "$msg Code: $pairCode" else msg
            }
        }
    }

    suspend fun setThreads(cfg: PairedLanNodeConfig, threads: Int): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val payload = JSONObject().put("action", "set_threads").put("threads", threads).toString().toByteArray(Charsets.UTF_8)
            val client = buildPinnedClient(cfg.certSha256, timeoutSec = 15L)
            client.newCall(signedRequest(cfg, "POST", "/v1/control", bodyBytes = payload)).execute().use { resp ->
                val text = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) throw IllegalStateException(parseError(text, resp.code))
                JSONObject(text).optString("message", "Thread count updated.")
            }
        }
    }

    suspend fun transcribeWav(
        cfg: PairedLanNodeConfig,
        wavBytes: ByteArray,
        language: String = "ko"
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val safeLang = language.lowercase().filter { it in 'a'..'z' || it == '-' }.take(8).ifBlank { "ko" }
            val wavType = "audio/wav".toMediaType()
            val body = wavBytes.toRequestBody(wavType)
            val client = buildPinnedClient(cfg.certSha256, timeoutSec = 90L)
            val req = signedRequest(
                cfg = cfg,
                method = "POST",
                path = "/v1/transcribe",
                bodyBytes = wavBytes,
                body = body,
                extraHeaders = mapOf("X-HF-Lang" to safeLang)
            )
            client.newCall(req).execute().use { resp ->
                val text = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) throw IllegalStateException(parseError(text, resp.code))
                JSONObject(text).optString("text", "").trim()
            }
        }
    }

    private fun parseStatus(o: JSONObject): LanNodeStatus {
        val hw = o.optJSONObject("hardware") ?: JSONObject()
        val isaArr = hw.optJSONArray("isaFlags") ?: JSONArray()
        return LanNodeStatus(
            nodeName = o.optString("nodeName", "hanflow-node"),
            version = o.optString("version", "1.0.0"),
            uptimeSec = o.optLong("uptimeSec", 0L),
            activeModel = o.optString("activeModel", "").takeIf { it.isNotBlank() && it != "null" },
            whisperInstalled = o.optBoolean("whisperInstalled", false),
            pairingOpen = o.optBoolean("pairingOpen", false),
            threadCount = o.optInt("threadCount", 1),
            serviceState = o.optString("serviceState", "running"),
            hardware = LanHardwareProfile(
                cpuModel = hw.optString("cpuModel", "Unknown CPU"),
                arch = hw.optString("arch", "x86_64"),
                physicalCores = hw.optInt("physicalCores", 1),
                logicalCores = hw.optInt("logicalCores", 1),
                recommendedThreads = hw.optInt("recommendedThreads", 1),
                isaFlags = List(isaArr.length()) { isaArr.optString(it) },
                ramTotalMb = hw.optLong("ramTotalMb", 0L),
                ramAvailMb = hw.optLong("ramAvailMb", 0L),
                diskFreeMb = hw.optLong("diskFreeMb", 0L),
                recommendedModel = hw.optString("recommendedModel", "ggml-small-q5_1.bin")
            )
        )
    }

    private fun parseError(text: String, code: Int): String =
        runCatching { JSONObject(text).optString("error") }.getOrNull()?.takeIf { it.isNotBlank() }
            ?: "CachyOS node returned HTTP $code."
}
