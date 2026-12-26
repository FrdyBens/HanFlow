package com.example.engine.speech

import com.example.engine.alignment.WordSyncEngine

/**
 * Result of routing a requested alignment engine through actual APK native runtime availability.
 */
data class ResolvedAlignmentEngine(
    val engine: WordSyncEngine,
    val requestedEngine: WordSyncEngine,
    val fallbackReason: String? = null
) {
    val didFallback: Boolean get() = fallbackReason != null
}

/**
 * Single runtime probe gate verifying whether optional native JNI libraries
 * (`libwhisper-jni.so`, `libsherpa-onnx-jni.so`) are actually loadable in this process.
 * Never assumes an engine is runnable just because model files exist on disk.
 */
object NativeRuntimeAvailability {

    /**
     * Checks `libwhisper-jni.so` via a safe `try/catch` probe (delegates to the cached
     * [RuntimeCapabilityProbe.whisperStatus] result so `System.loadLibrary` runs at most once).
     */
    fun isWhisperCppAvailable(): Boolean = runCatching {
        RuntimeCapabilityProbe.whisperStatus.loadedOk
    }.getOrDefault(false)

    /** Checks `libsherpa-onnx-jni.so` via a safe `try/catch` probe. */
    fun isSherpaOnnxAvailable(): Boolean = runCatching {
        RuntimeCapabilityProbe.sherpaStatus.loadedOk
    }.getOrDefault(false)

    /**
     * Pure deterministic alignment router:
     * 1. If `WHISPER_CPP` is requested but `libwhisper-jni.so` is not loaded:
     *    route to `SHERPA_ONNX` (if native lib + model bundle are ready), otherwise `ENERGY_LOCAL`.
     * 2. If `SHERPA_ONNX` is requested but its native lib or model bundle isn't ready:
     *    route to `ENERGY_LOCAL`.
     * 3. Otherwise execute the requested engine directly.
     */
    fun resolveAlignmentEngine(
        requested: WordSyncEngine,
        whisperNativeLoaded: Boolean = isWhisperCppAvailable(),
        sherpaNativeLoaded: Boolean = isSherpaOnnxAvailable(),
        sherpaModelReady: Boolean = false
    ): ResolvedAlignmentEngine = when (requested) {
        WordSyncEngine.WHISPER_CPP -> when {
            whisperNativeLoaded -> ResolvedAlignmentEngine(WordSyncEngine.WHISPER_CPP, requested)
            sherpaNativeLoaded && sherpaModelReady -> ResolvedAlignmentEngine(
                engine = WordSyncEngine.SHERPA_ONNX,
                requestedEngine = requested,
                fallbackReason = "whisper.cpp JNI not in APK"
            )
            else -> ResolvedAlignmentEngine(
                engine = WordSyncEngine.ENERGY_LOCAL,
                requestedEngine = requested,
                fallbackReason = "whisper.cpp JNI not in APK"
            )
        }
        WordSyncEngine.SHERPA_ONNX -> when {
            sherpaNativeLoaded && sherpaModelReady -> ResolvedAlignmentEngine(WordSyncEngine.SHERPA_ONNX, requested)
            else -> ResolvedAlignmentEngine(
                engine = WordSyncEngine.ENERGY_LOCAL,
                requestedEngine = requested,
                fallbackReason = if (!sherpaNativeLoaded) {
                    "sherpa-onnx JNI not loaded"
                } else {
                    "sherpa-onnx model bundle not installed"
                }
            )
        }
        WordSyncEngine.YAML_EXACT, WordSyncEngine.ENERGY_LOCAL ->
            ResolvedAlignmentEngine(WordSyncEngine.ENERGY_LOCAL, requested)
    }

    /** Formats a calm, non-blocking info message when an auto-align run fell back cleanly. */
    fun formatFallbackBanner(resolved: ResolvedAlignmentEngine): String? {
        val reason = resolved.fallbackReason ?: return null
        val targetLabel = when (resolved.engine) {
            WordSyncEngine.ENERGY_LOCAL -> "Tier 1 (Energy + Syllables)"
            WordSyncEngine.SHERPA_ONNX -> "sherpa-onnx"
            WordSyncEngine.WHISPER_CPP -> "whisper.cpp"
            WordSyncEngine.YAML_EXACT -> "YAML Exact"
        }
        return "Aligned with $targetLabel • $reason"
    }
}
