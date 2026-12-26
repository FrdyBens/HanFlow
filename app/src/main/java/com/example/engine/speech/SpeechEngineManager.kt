package com.example.engine.speech

import com.example.data.db.ModelCatalogEntity
import com.example.engine.alignment.LocalModelManager
import com.example.engine.alignment.MemoryCheckResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

data class SpeechLoadOutcome(
    val activeModelId: String,
    val selectionAccepted: Boolean,
    val loadedNative: Boolean,
    val fallbackEngineId: String?,
    val memoryCheck: MemoryCheckResult,
    val note: String
)

data class SpeechTranscribeOutcome(
    val text: String,
    val engineId: String,
    val vadBackend: String,
    val trimmedRatio: Float,
    val usedFallback: Boolean,
    val note: String? = null
)

/**
 * Reflective `whisper.cpp` speech engine wrapper (`-nfa` / flash attention disabled on ARM CPU).
 * Validates GGML/GGUF magic header before attempting native load so corrupt `.bin`/`.gguf` imports cannot crash JNI.
 */
class WhisperCppSpeechEngine(
    override val id: String,
    override val engineFamily: String = "whisper_cpp"
) : SpeechEngine {

    private var loadedModelPath: String? = null
    override val isReady: Boolean get() = loadedModelPath != null && isNativeRuntimePresent()

    override suspend fun load(modelDir: File): Result<Unit> = withContext(Dispatchers.IO) {
        val binFile = if (modelDir.isFile) modelDir else {
            modelDir.listFiles().orEmpty().firstOrNull {
                it.isFile && (it.name.endsWith(".bin", ignoreCase = true) || it.name.endsWith(".gguf", ignoreCase = true))
            }
        } ?: return@withContext Result.failure(IllegalArgumentException("No .bin or .gguf model file found in ${modelDir.name}."))

        val headerCheck = LocalModelManager.validateGgmlBinFile(binFile)
        if (!headerCheck.isValid) {
            return@withContext Result.failure(IllegalArgumentException(headerCheck.message))
        }
        if (!isNativeRuntimePresent()) {
            return@withContext Result.failure(
                NativeRuntimeUnavailableException(
                    "Model header valid (${headerCheck.formatTag}), but libwhisper-jni.so is not bundled in this APK. Runtime missing (fallback active: Android On-Device STT)."
                )
            )
        }
        runCatching {
            val cls = Class.forName("com.example.nativebridge.WhisperSpeechRuntime")
            val loadMethod = cls.getMethod("load", String::class.java, Boolean::class.javaPrimitiveType)
            loadMethod.invoke(null, binFile.absolutePath, /* flashAttention = */ false)
            loadedModelPath = binFile.absolutePath
        }
    }

    override suspend fun transcribe(pcm16kHz: ShortArray, language: String): Result<String> =
        withContext(Dispatchers.IO) {
            if (!isReady) {
                return@withContext Result.failure(IllegalStateException("whisper.cpp speech engine is not loaded."))
            }
            runCatching {
                val cls = Class.forName("com.example.nativebridge.WhisperSpeechRuntime")
                val method = cls.getMethod("transcribe", ShortArray::class.java, String::class.java)
                (method.invoke(null, pcm16kHz, language) as? String).orEmpty().trim()
            }
        }

    override fun release() {
        if (loadedModelPath != null) {
            runCatching {
                val cls = Class.forName("com.example.nativebridge.WhisperSpeechRuntime")
                cls.getMethod("release").invoke(null)
            }
            loadedModelPath = null
        }
    }

    companion object {
        fun isNativeRuntimePresent(): Boolean = RuntimeCapabilityProbe.whisperStatus.loadedOk
    }
}

/** Marker exception indicating model files are valid, but optional native JNI AAR is not bundled. */
class NativeRuntimeUnavailableException(message: String) : IllegalStateException(message)

/**
 * Bundled `sherpa-onnx` v2.0.4 speech engine wrapper (SenseVoice, Zipformer Transducer, or Whisper ONNX).
 * Directly invokes `com.k2fsa.sherpa.onnx.OfflineRecognizer` from the bundled static-ORT AAR.
 */
class SherpaSenseVoiceSpeechEngine(
    override val id: String,
    override val engineFamily: String = "sherpa_onnx"
) : SpeechEngine {

    private var nativeSession: SherpaOnnxNativeSession? = null
    override val isReady: Boolean get() = nativeSession?.isLoaded == true

    override suspend fun load(modelDir: File): Result<Unit> = withContext(Dispatchers.IO) {
        val dirCheck = LocalModelManager.validateOnnxModelDir(modelDir, requiresTokensTxt = true)
        if (!dirCheck.isValid) {
            return@withContext Result.failure(IllegalArgumentException(dirCheck.message))
        }
        if (!RuntimeCapabilityProbe.sherpaStatus.loadedOk) {
            return@withContext Result.failure(
                NativeRuntimeUnavailableException(RuntimeCapabilityProbe.sherpaStatus.detail)
            )
        }
        release()
        val session = SherpaOnnxNativeSession(slotId = id, numThreads = 2)
        val res = session.load(modelDir = modelDir, language = "ko")
        if (res.isSuccess) {
            nativeSession = session
            Result.success(Unit)
        } else {
            session.release()
            Result.failure(res.exceptionOrNull() ?: IllegalStateException("Failed to initialize sherpa-onnx recognizer."))
        }
    }

    override suspend fun transcribe(pcm16kHz: ShortArray, language: String): Result<String> =
        withContext(Dispatchers.IO) {
            val session = nativeSession
                ?: return@withContext Result.failure(IllegalStateException("sherpa-onnx engine is not loaded."))
            session.transcribeText(pcm16kHz, sampleRateHz = 16_000)
        }

    override fun release() {
        runCatching { nativeSession?.release() }
        nativeSession = null
    }

    companion object {
        fun isNativeRuntimePresent(): Boolean = RuntimeCapabilityProbe.sherpaStatus.loadedOk
    }
}

/**
 * Coordinates pluggable AI #1 speech engines under strict single-model RAM discipline:
 * - Shares [LocalModelRamGate] with `WordAligner` so switching releases the previous engine first
 * - Checks `ActivityManager.MemoryInfo.availMem` before loading large/custom models
 * - Runs shared [VadPreFilter] (`silero_vad.onnx` or pure-Kotlin energy fallback) before inference
 * - Defaults `language` to `"ko"` while keeping it parameterized for mixed drills
 * - Keeps the user's selected slot ID as active when files pass validation (even when optional native AAR is absent)
 */
class SpeechEngineManager(
    private val modelManager: LocalModelManager,
    private val ramGate: LocalModelRamGate,
    private val vadPreFilter: VadPreFilter = VadPreFilter {
        val dir = modelManager.modelDirFor("silero_vad")
        dir.listFiles().orEmpty().firstOrNull { it.isFile && it.name.endsWith(".onnx", ignoreCase = true) }
    }
) {
    private var activeEngine: SpeechEngine? = null
    private var activeModelId: String = BUILTIN_ANDROID_ON_DEVICE

    fun currentModelId(): String = activeModelId

    suspend fun activateModel(entry: ModelCatalogEntity): SpeechLoadOutcome {
        val memCheck = modelManager.checkMemoryForModel(entry.estimatedPeakRamMb)

        // Built-in Android On-Device STT is always ready
        if (entry.id == BUILTIN_ANDROID_ON_DEVICE || entry.engineFamily == BUILTIN_ANDROID_ON_DEVICE) {
            ramGate.releaseAll()
            activeEngine = null
            activeModelId = BUILTIN_ANDROID_ON_DEVICE
            return SpeechLoadOutcome(
                activeModelId = BUILTIN_ANDROID_ON_DEVICE,
                selectionAccepted = true,
                loadedNative = false,
                fallbackEngineId = BUILTIN_ANDROID_ON_DEVICE,
                memoryCheck = memCheck,
                note = "Active: Android On-Device STT (API 31+, 0 MB download)."
            )
        }

        // Refuse to activate a slot that isn't installed — do NOT clobber current activeModelId!
        if (!entry.isInstalled) {
            return SpeechLoadOutcome(
                activeModelId = activeModelId,
                selectionAccepted = false,
                loadedNative = false,
                fallbackEngineId = null,
                memoryCheck = memCheck,
                note = "Cannot activate ${entry.displayName}: slot is not ready yet. Import or download its files first."
            )
        }

        // Verify slot files exist and pass basic header/manifest validation BEFORE releasing previous session
        val validation = modelManager.validateSlotFiles(entry)
        if (!validation.isValid) {
            return SpeechLoadOutcome(
                activeModelId = activeModelId,
                selectionAccepted = false,
                loadedNative = false,
                fallbackEngineId = null,
                memoryCheck = memCheck,
                note = "Cannot activate ${entry.displayName}: ${validation.message}"
            )
        }

        val engine: SpeechEngine = when (entry.engineFamily) {
            "whisper_cpp" -> WhisperCppSpeechEngine(entry.id)
            "sherpa_onnx" -> SherpaSenseVoiceSpeechEngine(entry.id)
            else -> {
                return SpeechLoadOutcome(
                    activeModelId = activeModelId,
                    selectionAccepted = false,
                    loadedNative = false,
                    fallbackEngineId = null,
                    memoryCheck = memCheck,
                    note = "${entry.displayName} (${entry.role}) cannot be set as the active Speech ASR engine."
                )
            }
        }

        // Release ANY currently loaded model (WordAligner or previous SpeechEngine) before loading the next one
        ramGate.acquire(entry.id, "speech_asr") { engine.release() }
        val modelDir = if (entry.localPath.isNotBlank()) File(entry.localPath) else modelManager.modelDirFor(entry.id)
        val loadRes = engine.load(modelDir)

        return if (loadRes.isSuccess) {
            activeEngine = engine
            activeModelId = entry.id
            SpeechLoadOutcome(
                activeModelId = entry.id,
                selectionAccepted = true,
                loadedNative = true,
                fallbackEngineId = null,
                memoryCheck = memCheck,
                note = memCheck.warningMessage ?: "Active: ${entry.displayName} loaded into RAM."
            )
        } else {
            val err = loadRes.exceptionOrNull()
            if (err is NativeRuntimeUnavailableException) {
                // Files passed validation! Persist the user's chosen slot cleanly while using Android STT bridge.
                ramGate.releaseIfActive(entry.id)
                activeEngine = null
                activeModelId = entry.id
                SpeechLoadOutcome(
                    activeModelId = entry.id,
                    selectionAccepted = true,
                    loadedNative = false,
                    fallbackEngineId = BUILTIN_ANDROID_ON_DEVICE,
                    memoryCheck = memCheck,
                    note = "${entry.displayName} • Runtime missing (fallback active: Android On-Device STT)." +
                        (memCheck.warningMessage?.let { " $it" } ?: "")
                )
            } else {
                ramGate.releaseIfActive(entry.id)
                SpeechLoadOutcome(
                    activeModelId = activeModelId,
                    selectionAccepted = false,
                    loadedNative = false,
                    fallbackEngineId = null,
                    memoryCheck = memCheck,
                    note = "Activation failed for ${entry.displayName}: ${err?.message ?: "Unknown load error."}"
                )
            }
        }
    }

    suspend fun transcribe(
        pcm16kHz: ShortArray,
        language: String = "ko"
    ): SpeechTranscribeOutcome {
        val vad = vadPreFilter.trimSilence(pcm16kHz)
        if (vad.samples.isEmpty()) {
            return SpeechTranscribeOutcome(
                text = "",
                engineId = activeModelId,
                vadBackend = vad.backendUsed,
                trimmedRatio = vad.trimmedRatio,
                usedFallback = false,
                note = "Silence trimmed by VAD — no speech detected."
            )
        }

        val engine = activeEngine
        if (engine != null && engine.isReady) {
            val res = engine.transcribe(vad.samples, language = language)
            if (res.isSuccess) {
                return SpeechTranscribeOutcome(
                    text = res.getOrDefault(""),
                    engineId = engine.id,
                    vadBackend = vad.backendUsed,
                    trimmedRatio = vad.trimmedRatio,
                    usedFallback = false
                )
            }
            return SpeechTranscribeOutcome(
                text = "",
                engineId = BUILTIN_ANDROID_ON_DEVICE,
                vadBackend = vad.backendUsed,
                trimmedRatio = vad.trimmedRatio,
                usedFallback = true,
                note = res.exceptionOrNull()?.message ?: "Active model failed — use Android On-Device STT."
            )
        }

        return SpeechTranscribeOutcome(
            text = "",
            engineId = BUILTIN_ANDROID_ON_DEVICE,
            vadBackend = vad.backendUsed,
            trimmedRatio = vad.trimmedRatio,
            usedFallback = true,
            note = "No native ASR model loaded — using Android On-Device STT (API 31+)."
        )
    }

    suspend fun releaseActive() {
        ramGate.releaseAll()
        activeEngine = null
    }

    companion object {
        const val BUILTIN_ANDROID_ON_DEVICE = "android_on_device"
    }
}
