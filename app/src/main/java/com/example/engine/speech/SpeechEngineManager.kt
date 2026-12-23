package com.example.engine.speech

import com.example.data.db.ModelCatalogEntity
import com.example.engine.alignment.LocalModelManager
import com.example.engine.alignment.MemoryCheckResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

data class SpeechLoadOutcome(
    val activeModelId: String,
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
 * Validates GGML magic header before attempting native load so corrupt `.bin` imports cannot crash JNI.
 */
class WhisperCppSpeechEngine(
    override val id: String,
    override val engineFamily: String = "whisper_cpp"
) : SpeechEngine {

    private var loadedModelPath: String? = null
    override val isReady: Boolean get() = loadedModelPath != null && isNativeRuntimePresent()

    override suspend fun load(modelDir: File): Result<Unit> = withContext(Dispatchers.IO) {
        val binFile = if (modelDir.isFile) modelDir else {
            modelDir.listFiles().orEmpty().firstOrNull { it.isFile && it.name.endsWith(".bin", ignoreCase = true) }
        } ?: return@withContext Result.failure(IllegalArgumentException("No .bin model file found in ${modelDir.name}."))

        val headerCheck = LocalModelManager.validateGgmlBinFile(binFile)
        if (!headerCheck.isValid) {
            return@withContext Result.failure(IllegalArgumentException(headerCheck.message))
        }
        if (!isNativeRuntimePresent()) {
            return@withContext Result.failure(
                IllegalStateException("Model header valid (${headerCheck.formatTag}), but whisper.cpp native AAR is not bundled yet. Fallback to Android On-Device STT is active.")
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
        fun isNativeRuntimePresent(): Boolean =
            runCatching { Class.forName("com.example.nativebridge.WhisperSpeechRuntime") }.isSuccess
    }
}

/**
 * Reflective `sherpa-onnx` SenseVoice / East-Asian specialist speech engine wrapper.
 * Verifies `.onnx` + companion `tokens.txt` before attempting native load.
 */
class SherpaSenseVoiceSpeechEngine(
    override val id: String,
    override val engineFamily: String = "sherpa_onnx"
) : SpeechEngine {

    private var loadedDirPath: String? = null
    override val isReady: Boolean get() = loadedDirPath != null && isNativeRuntimePresent()

    override suspend fun load(modelDir: File): Result<Unit> = withContext(Dispatchers.IO) {
        val dirCheck = LocalModelManager.validateOnnxModelDir(modelDir, requiresTokensTxt = true)
        if (!dirCheck.isValid) {
            return@withContext Result.failure(IllegalArgumentException(dirCheck.message))
        }
        if (!isNativeRuntimePresent()) {
            return@withContext Result.failure(
                IllegalStateException("ONNX + tokens.txt verified, but 16 KB-aligned sherpa-onnx native AAR is not bundled yet. Fallback to Android On-Device STT is active.")
            )
        }
        runCatching {
            val cls = Class.forName("com.example.nativebridge.SherpaSenseVoiceRuntime")
            cls.getMethod("load", String::class.java).invoke(null, modelDir.absolutePath)
            loadedDirPath = modelDir.absolutePath
        }
    }

    override suspend fun transcribe(pcm16kHz: ShortArray, language: String): Result<String> =
        withContext(Dispatchers.IO) {
            if (!isReady) {
                return@withContext Result.failure(IllegalStateException("sherpa-onnx SenseVoice engine is not loaded."))
            }
            runCatching {
                val cls = Class.forName("com.example.nativebridge.SherpaSenseVoiceRuntime")
                val method = cls.getMethod("transcribe", ShortArray::class.java, String::class.java)
                (method.invoke(null, pcm16kHz, language) as? String).orEmpty().trim()
            }
        }

    override fun release() {
        if (loadedDirPath != null) {
            runCatching {
                val cls = Class.forName("com.example.nativebridge.SherpaSenseVoiceRuntime")
                cls.getMethod("release").invoke(null)
            }
            loadedDirPath = null
        }
    }

    companion object {
        fun isNativeRuntimePresent(): Boolean =
            runCatching { Class.forName("com.example.nativebridge.SherpaSenseVoiceRuntime") }.isSuccess
    }
}

/**
 * Coordinates pluggable AI #1 speech engines under strict single-model RAM discipline:
 * - Shares [LocalModelRamGate] with `WordAligner` so switching releases the previous engine first
 * - Checks `ActivityManager.MemoryInfo.availMem` before loading large/custom models
 * - Runs shared [VadPreFilter] (`silero_vad.onnx` or pure-Kotlin energy fallback) before inference
 * - Defaults `language` to `"ko"` while keeping it parameterized for mixed drills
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

        if (entry.engineFamily == BUILTIN_ANDROID_ON_DEVICE || !entry.isInstalled) {
            ramGate.releaseAll()
            activeEngine = null
            activeModelId = BUILTIN_ANDROID_ON_DEVICE
            return SpeechLoadOutcome(
                activeModelId = BUILTIN_ANDROID_ON_DEVICE,
                loadedNative = false,
                fallbackEngineId = BUILTIN_ANDROID_ON_DEVICE,
                memoryCheck = memCheck,
                note = if (!entry.isInstalled) {
                    "${entry.displayName} is not installed yet — using built-in Android On-Device STT."
                } else {
                    "Active: Android On-Device STT (API 31+, 0 MB download)."
                }
            )
        }

        val engine: SpeechEngine = when (entry.engineFamily) {
            "whisper_cpp" -> WhisperCppSpeechEngine(entry.id)
            "sherpa_onnx" -> SherpaSenseVoiceSpeechEngine(entry.id)
            else -> {
                activeEngine = null
                activeModelId = BUILTIN_ANDROID_ON_DEVICE
                return SpeechLoadOutcome(
                    activeModelId = BUILTIN_ANDROID_ON_DEVICE,
                    loadedNative = false,
                    fallbackEngineId = BUILTIN_ANDROID_ON_DEVICE,
                    memoryCheck = memCheck,
                    note = "Engine family '${entry.engineFamily}' uses built-in Android On-Device STT fallback."
                )
            }
        }

        // Release ANY currently loaded model (WordAligner or SpeechEngine) before loading the next one
        ramGate.acquire(entry.id, "speech_asr") { engine.release() }
        val modelDir = if (entry.localPath.isNotBlank()) File(entry.localPath) else modelManager.modelDirFor(entry.id)
        val loadRes = engine.load(modelDir)

        return if (loadRes.isSuccess) {
            activeEngine = engine
            activeModelId = entry.id
            SpeechLoadOutcome(
                activeModelId = entry.id,
                loadedNative = true,
                fallbackEngineId = null,
                memoryCheck = memCheck,
                note = memCheck.warningMessage ?: "Loaded ${entry.displayName} into RAM."
            )
        } else {
            ramGate.releaseIfActive(entry.id)
            activeEngine = null
            activeModelId = BUILTIN_ANDROID_ON_DEVICE
            SpeechLoadOutcome(
                activeModelId = BUILTIN_ANDROID_ON_DEVICE,
                loadedNative = false,
                fallbackEngineId = BUILTIN_ANDROID_ON_DEVICE,
                memoryCheck = memCheck,
                note = loadRes.exceptionOrNull()?.message
                    ?: "Falling back to Android On-Device STT."
            )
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
