package com.example.engine.lan

import java.security.MessageDigest
import java.util.Locale
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

const val HANFLOW_MDNS_SERVICE_TYPE = "_hanflow._tcp."
const val HANFLOW_LAN_DEFAULT_PORT = 47821

data class DiscoveredLanNode(
    val serviceName: String,
    val host: String,
    val port: Int,
    val version: String = "1",
    val ramGb: String = "",
    val cores: String = "",
    val certFpPrefix: String = "",
    val pairingOpen: Boolean = false
) {
    val endpointLabel: String get() = "$host:$port"
}

data class PairedLanNodeConfig(
    val host: String = "",
    val port: Int = HANFLOW_LAN_DEFAULT_PORT,
    val nodeName: String = "",
    val deviceId: String = "",
    val deviceKeyHex: String = "",
    val certSha256: String = ""
) {
    val isPaired: Boolean
        get() = host.isNotBlank() && port in 1..65535 && deviceId.isNotBlank() && deviceKeyHex.isNotBlank()

    val baseUrl: String get() = "https://$host:$port"
}

data class LanHardwareProfile(
    val cpuModel: String = "Unknown CPU",
    val arch: String = "x86_64",
    val physicalCores: Int = 1,
    val logicalCores: Int = 1,
    val recommendedThreads: Int = 1,
    val isaFlags: List<String> = emptyList(),
    val ramTotalMb: Long = 0L,
    val ramAvailMb: Long = 0L,
    val diskFreeMb: Long = 0L,
    val recommendedModel: String = "whisper-small-q5_1"
)

data class LanNodeStatus(
    val nodeName: String,
    val version: String,
    val uptimeSec: Long,
    val activeModel: String?,
    val whisperInstalled: Boolean,
    val pairingOpen: Boolean,
    val threadCount: Int,
    val hardware: LanHardwareProfile,
    val serviceState: String = "running"
)

data class LanRemoteModel(
    val fileName: String,
    val sizeBytes: Long,
    val sha256: String,
    val isActive: Boolean,
    val family: String
)

data class LanPairResult(
    val nodeName: String,
    val deviceId: String,
    val deviceKeyHex: String,
    val certSha256: String
)

enum class LanControlAction(val wireName: String, val label: String) {
    UNLOAD_MODEL("unload_model", "Unload Model"),
    REPROBE_HW("reprobe_hw", "Re-Probe CPU"),
    RESTART_SERVICE("restart_service", "Restart Server"),
    STOP_SERVICE("stop_service", "Stop Server"),
    ROTATE_PAIR_CODE("rotate_pair_code", "New Pair Code")
}

data class LanPullableModelPreset(
    val id: String,
    val fileName: String,
    val displayName: String,
    val sizeLabel: String,
    val url: String,
    val minRamMb: Int
)

/** Verified public HTTP 200 presets the CachyOS server can pull directly (zero auth required). */
object LanPullablePresets {
    val official: List<LanPullableModelPreset> = listOf(
        LanPullableModelPreset(
            id = "whisper_tiny_q5_1",
            fileName = "ggml-tiny-q5_1.bin",
            displayName = "Whisper Tiny (q5_1)",
            sizeLabel = "~32 MB",
            url = "https://huggingface.co/ggerganov/whisper.cpp/resolve/main/ggml-tiny-q5_1.bin",
            minRamMb = 500
        ),
        LanPullableModelPreset(
            id = "whisper_base_q5_1",
            fileName = "ggml-base-q5_1.bin",
            displayName = "Whisper Base (q5_1)",
            sizeLabel = "~60 MB",
            url = "https://huggingface.co/ggerganov/whisper.cpp/resolve/main/ggml-base-q5_1.bin",
            minRamMb = 700
        ),
        LanPullableModelPreset(
            id = "whisper_small_q5_1",
            fileName = "ggml-small-q5_1.bin",
            displayName = "Whisper Small (q5_1)",
            sizeLabel = "~190 MB",
            url = "https://huggingface.co/ggerganov/whisper.cpp/resolve/main/ggml-small-q5_1.bin",
            minRamMb = 1200
        ),
        LanPullableModelPreset(
            id = "whisper_medium_q5_0",
            fileName = "ggml-medium-q5_0.bin",
            displayName = "Whisper Medium (q5_0)",
            sizeLabel = "~539 MB",
            url = "https://huggingface.co/ggerganov/whisper.cpp/resolve/main/ggml-medium-q5_0.bin",
            minRamMb = 2500
        ),
        LanPullableModelPreset(
            id = "whisper_large_v3_turbo_q5_0",
            fileName = "ggml-large-v3-turbo-q5_0.bin",
            displayName = "Whisper Large-v3-Turbo (q5_0)",
            sizeLabel = "~574 MB",
            url = "https://huggingface.co/ggerganov/whisper.cpp/resolve/main/ggml-large-v3-turbo-q5_0.bin",
            minRamMb = 3200
        )
    )
}

enum class TransferDirection(val label: String) {
    PULL("PULL"),
    PUSH("PUSH")
}

data class TransferProgress(
    val activeFileName: String,
    val direction: TransferDirection,
    val bytesTransferred: Long = 0L,
    val totalBytes: Long = -1L,
    val percent: Int? = null,
    val speedLabel: String = "",
    val statusText: String = "",
    val canCancel: Boolean = true,
    val isZipArchive: Boolean = false
)

data class HardwareRecommendationInfo(
    val recommendedFileName: String,
    val isLowEndBaselineCpu: Boolean,
    val warningMessage: String? = null
)

/**
 * Pure-Kotlin HMAC-SHA256 challenge-response request signer & safe filename validator.
 * Neither the device key nor raw secrets are ever transmitted in plaintext over LAN.
 */
object LanHandshakeSigner {
    private val SAFE_FILENAME_REGEX = Regex("^[A-Za-z0-9][A-Za-z0-9._-]{0,127}$")
    private val ALLOWED_EXTENSIONS = listOf(".bin", ".gguf", ".onnx", ".zip", ".tar.bz2", ".json")

    fun sha256Hex(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun canonicalPayload(
        method: String,
        path: String,
        timestampSec: Long,
        nonce: String,
        bodySha256Hex: String
    ): String = "${method.uppercase(Locale.US)}\n$path\n$timestampSec\n$nonce\n${bodySha256Hex.lowercase(Locale.US)}"

    fun signRequest(
        deviceKeyHex: String,
        method: String,
        path: String,
        timestampSec: Long,
        nonce: String,
        bodySha256Hex: String
    ): String {
        val keyBytes = hexToBytes(deviceKeyHex)
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(keyBytes, "HmacSHA256"))
        val payload = canonicalPayload(method, path, timestampSec, nonce, bodySha256Hex)
        return mac.doFinal(payload.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }
    }

    fun sanitizeModelFileName(raw: String): String? {
        val trimmed = raw.trim().substringAfterLast('/').substringAfterLast('\\')
        if (!SAFE_FILENAME_REGEX.matches(trimmed)) return null
        if (trimmed.contains("..")) return null
        val lower = trimmed.lowercase(Locale.US)
        if (ALLOWED_EXTENSIONS.none { lower.endsWith(it) }) return null
        return trimmed
    }

    fun isZipArchive(fileName: String): Boolean =
        fileName.trim().lowercase(Locale.US).endsWith(".zip")

    fun isHeavyCpuPreset(fileName: String): Boolean {
        val lower = fileName.lowercase(Locale.US)
        return lower.contains("medium") || lower.contains("large")
    }

    fun isLowEndBaselineCpu(
        cpuModel: String,
        physicalCores: Int,
        isaFlags: List<String>
    ): Boolean {
        val hasAvx2 = isaFlags.any { it.equals("avx2", ignoreCase = true) }
        val lower = cpuModel.lowercase(Locale.US)
        val legacyBrand = lower.contains("celeron") || lower.contains("pentium") || lower.contains("atom")
        return (!hasAvx2 && physicalCores <= 2) || (legacyBrand && !hasAvx2)
    }

    fun evaluateHardwareRecommendation(hw: LanHardwareProfile): HardwareRecommendationInfo {
        val hasAvx2 = hw.isaFlags.any { it.equals("avx2", ignoreCase = true) }
        val lowEnd = isLowEndBaselineCpu(hw.cpuModel, hw.physicalCores, hw.isaFlags)
        val rec = recommendModelForHardware(
            ramTotalMb = hw.ramTotalMb,
            hasAvx2 = hasAvx2,
            physicalCores = hw.physicalCores,
            cpuModel = hw.cpuModel
        )
        val warning = if (lowEnd) {
            "Baseline CPU detected (${hw.physicalCores}C, no AVX2). Avoid medium/large models for CPU-only runs — use tiny or base for practical speed."
        } else {
            null
        }
        return HardwareRecommendationInfo(
            recommendedFileName = rec,
            isLowEndBaselineCpu = lowEnd,
            warningMessage = warning
        )
    }

    /** Recommends the best Whisper model tier for a given RAM budget (MB), CPU flags, and core count. */
    fun recommendModelForHardware(
        ramTotalMb: Long,
        hasAvx2: Boolean,
        physicalCores: Int = 4,
        cpuModel: String = ""
    ): String {
        val lowEnd = isLowEndBaselineCpu(
            cpuModel = cpuModel,
            physicalCores = physicalCores,
            isaFlags = if (hasAvx2) listOf("avx2") else emptyList()
        )
        if (lowEnd) {
            return if (ramTotalMb >= 4000L) "ggml-base-q5_1.bin" else "ggml-tiny-q5_1.bin"
        }
        return when {
            ramTotalMb >= 7000L && hasAvx2 -> "ggml-large-v3-turbo-q5_0.bin"
            ramTotalMb >= 5500L && hasAvx2 -> "ggml-medium-q5_0.bin"
            ramTotalMb >= 3000L -> "ggml-small-q5_1.bin"
            else -> "ggml-base-q5_1.bin"
        }
    }

    fun formatBytesCompact(bytes: Long): String {
        if (bytes < 0L) return "0 B"
        val kb = 1024.0
        val mb = kb * 1024.0
        val gb = mb * 1024.0
        return when {
            bytes >= gb -> String.format(Locale.US, "%.2f GB", bytes / gb)
            bytes >= mb -> String.format(Locale.US, "%.1f MB", bytes / mb)
            bytes >= kb -> String.format(Locale.US, "%.0f KB", bytes / kb)
            else -> "$bytes B"
        }
    }

    fun formatTransferSpeed(bytesPerSec: Double): String {
        if (bytesPerSec <= 0.0 || bytesPerSec.isNaN() || bytesPerSec.isInfinite()) return ""
        val mbps = bytesPerSec / (1024.0 * 1024.0)
        return if (mbps >= 1.0) {
            String.format(Locale.US, "%.1f MB/s", mbps)
        } else {
            String.format(Locale.US, "%.0f KB/s", bytesPerSec / 1024.0)
        }
    }

    fun normalizeFingerprint(raw: String): String =
        raw.trim().replace(":", "").replace(" ", "").lowercase(Locale.US)

    private fun hexToBytes(hex: String): ByteArray {
        val clean = hex.trim()
        require(clean.length % 2 == 0 && clean.isNotEmpty()) { "Invalid hex key." }
        return ByteArray(clean.length / 2) { idx ->
            clean.substring(idx * 2, idx * 2 + 2).toInt(16).toByte()
        }
    }
}
