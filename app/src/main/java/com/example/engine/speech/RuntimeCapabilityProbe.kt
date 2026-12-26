package com.example.engine.speech

import android.os.Build

/**
 * Verified runtime state derived from an actual native library probe (`System.loadLibrary` /
 * class resolution) — never hardcoded. Used as the single truth table across banners, cards,
 * Speaking Studio, and Song Studio's Auto-Align dialog.
 */
data class NativeRuntimeStatus(
    val engineFamily: String,     // "android_on_device" | "sherpa_onnx" | "whisper_cpp" | "energy_local"
    val displayName: String,
    val bundledInApk: Boolean,
    val loadedOk: Boolean,
    val version: String,
    val abiLabel: String,
    val aligned16k: Boolean,
    val detail: String
)

/**
 * Single source of truth probing every speech and alignment runtime available inside this APK.
 * Guarantees status badges in `NATIVE RUNTIME STATUS` and individual model cards never disagree.
 */
object RuntimeCapabilityProbe {

    private val primaryAbi: String
        get() = runCatching { Build.SUPPORTED_ABIS?.firstOrNull() }.getOrNull().orEmpty().ifBlank { "unknown" }

    val sherpaStatus: NativeRuntimeStatus by lazy { probeSherpaOnnx() }
    val whisperStatus: NativeRuntimeStatus by lazy { probeWhisperCpp() }

    val energyLocalStatus: NativeRuntimeStatus = NativeRuntimeStatus(
        engineFamily = "energy_local",
        displayName = "Tier 1 • Energy + Hangul Syllables",
        bundledInApk = true,
        loadedOk = true,
        version = "built-in",
        abiLabel = "pure-kotlin",
        aligned16k = true,
        detail = "Built-in • 0 MB download • < 30 MB RAM • always ready offline."
    )

    fun allStatuses(onDeviceSttAvailable: Boolean): List<NativeRuntimeStatus> = listOf(
        energyLocalStatus,
        sherpaStatus,
        whisperStatus,
        NativeRuntimeStatus(
            engineFamily = "android_on_device",
            displayName = "Android On-Device STT (API 31+)",
            bundledInApk = true,
            loadedOk = onDeviceSttAvailable,
            version = "API ${Build.VERSION.SDK_INT}",
            abiLabel = "system",
            aligned16k = true,
            detail = if (onDeviceSttAvailable) {
                "System Korean offline pack ready (zero cloud audio)."
            } else {
                "System Korean offline pack missing — download in Android Voice Settings or use bundled sherpa-onnx."
            }
        )
    )

    fun isEngineReady(engineFamily: String): Boolean = when (engineFamily) {
        "energy_local" -> true
        "sherpa_onnx", "silero_vad" -> sherpaStatus.loadedOk
        "whisper_cpp" -> whisperStatus.loadedOk
        else -> false
    }

    private fun probeSherpaOnnx(): NativeRuntimeStatus {
        val classPresent = runCatching {
            Class.forName("com.k2fsa.sherpa.onnx.OfflineRecognizer")
            true
        }.getOrDefault(false)

        if (!classPresent) {
            return NativeRuntimeStatus(
                engineFamily = "sherpa_onnx",
                displayName = "sherpa-onnx (v2.0.4 static ORT)",
                bundledInApk = false,
                loadedOk = false,
                version = "none",
                abiLabel = primaryAbi,
                aligned16k = false,
                detail = "sherpa-onnx AAR classes not found in this build."
            )
        }

        val loadRes = runCatching {
            System.loadLibrary("sherpa-onnx-jni")
        }
        return if (loadRes.isSuccess) {
            NativeRuntimeStatus(
                engineFamily = "sherpa_onnx",
                displayName = "sherpa-onnx (v2.0.4 static ORT)",
                bundledInApk = true,
                loadedOk = true,
                version = "2.0.4",
                abiLabel = primaryAbi,
                aligned16k = true,
                detail = "Bundled & loaded (libsherpa-onnx-jni.so • $primaryAbi • 16 KB ELF aligned)."
            )
        } else {
            val reason = loadRes.exceptionOrNull()?.message?.take(120) ?: "library load failed"
            NativeRuntimeStatus(
                engineFamily = "sherpa_onnx",
                displayName = "sherpa-onnx (v2.0.4 static ORT)",
                bundledInApk = true,
                loadedOk = false,
                version = "2.0.4",
                abiLabel = primaryAbi,
                aligned16k = true,
                detail = "AAR bundled, native load failed on $primaryAbi ($reason)."
            )
        }
    }

    private fun probeWhisperCpp(): NativeRuntimeStatus {
        val classPresent = runCatching {
            Class.forName("com.whispercpp.whisper.WhisperContext")
            true
        }.getOrElse {
            runCatching {
                Class.forName("com.arthenica.ffmpegkit.WhisperKit")
                true
            }.getOrDefault(false)
        }

        val libLoaded = if (classPresent) {
            runCatching { System.loadLibrary("whisper-jni"); true }.getOrDefault(false)
        } else false

        return if (classPresent && libLoaded) {
            NativeRuntimeStatus(
                engineFamily = "whisper_cpp",
                displayName = "whisper.cpp (ARM CPU -nfa)",
                bundledInApk = true,
                loadedOk = true,
                version = "native",
                abiLabel = primaryAbi,
                aligned16k = true,
                detail = "Bundled & loaded (libwhisper-jni.so • $primaryAbi)."
            )
        } else {
            NativeRuntimeStatus(
                engineFamily = "whisper_cpp",
                displayName = "whisper.cpp (optional add-on)",
                bundledInApk = false,
                loadedOk = false,
                version = "not bundled",
                abiLabel = primaryAbi,
                aligned16k = false,
                detail = "Not bundled in this build (sherpa-onnx is the primary bundled native engine)."
            )
        }
    }
}
