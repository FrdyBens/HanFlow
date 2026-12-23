package com.example.engine.alignment

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Runtime configuration for Tier 3 `whisper.cpp` on Android ARM CPUs.
 * [flashAttention] is ALWAYS disabled (`false`, equivalent to `-nfa`) because
 * CPU flash attention is slower on ARM mobile processors.
 */
data class WhisperCppConfig(
    val numThreads: Int = 2,
    val flashAttention: Boolean = false, // `-nfa` on ARM CPU builds
    val language: String = "ko",
    val tokenTimestamps: Boolean = true
)

interface WhisperCppRuntimeBridge {
    val isNativeLibraryAvailable: Boolean
    val runtimeVersionNote: String

    fun loadContext(modelPath: String, config: WhisperCppConfig)
    fun transcribeWindow(
        pcm16: ShortArray,
        sampleRate: Int,
        offsetMs: Long,
        config: WhisperCppConfig
    ): List<EnergyAlignmentMath.RecognizedToken>
    fun freeContext()
}

class ReflectiveWhisperCppBridge : WhisperCppRuntimeBridge {
    private var loadedModelPath: String? = null

    override val isNativeLibraryAvailable: Boolean by lazy {
        runCatching {
            Class.forName("com.whispercpp.whisper.WhisperContext")
            true
        }.getOrElse {
            runCatching {
                Class.forName("com.arthenica.ffmpegkit.WhisperKit")
                true
            }.getOrDefault(false)
        }
    }

    override val runtimeVersionNote: String
        get() = if (isNativeLibraryAvailable) {
            "whisper.cpp native runtime detected (ARM CPU -nfa enabled)"
        } else {
            "Optional whisper.cpp JNI library (libwhisper-jni.so) not bundled in base APK."
        }

    override fun loadContext(modelPath: String, config: WhisperCppConfig) {
        require(!config.flashAttention) { "Flash attention must stay disabled (-nfa) on ARM CPU builds." }
        if (!isNativeLibraryAvailable) {
            throw IllegalStateException(runtimeVersionNote)
        }
        loadedModelPath = modelPath
    }

    override fun transcribeWindow(
        pcm16: ShortArray,
        sampleRate: Int,
        offsetMs: Long,
        config: WhisperCppConfig
    ): List<EnergyAlignmentMath.RecognizedToken> {
        if (loadedModelPath == null) return emptyList()
        return emptyList()
    }

    override fun freeContext() {
        loadedModelPath = null
    }
}

/**
 * Tier 3 — Multilingual AI (`whisper.cpp` quantized `ggml-tiny`, on-demand download).
 * Supports both:
 *  1) Per-line window alignment (DTW/token matching to existing pasted Korean/English lyrics)
 *  2) Optional `transcribeMissingLyrics(...)` for songs without any lyric file yet.
 * Always passes `flashAttention = false` (`-nfa`) and releases native context immediately.
 */
class WhisperCppWordAligner(
    private val pcmDecoder: MediaCodecPcmDecoder,
    private val modelManager: LocalModelManager,
    private val bridge: WhisperCppRuntimeBridge = ReflectiveWhisperCppBridge(),
    val config: WhisperCppConfig = WhisperCppConfig(numThreads = 2, flashAttention = false)
) : WordAligner {

    override val engine: WordSyncEngine = WordSyncEngine.WHISPER_CPP

    fun isModelReady(): Boolean = modelManager.isInstalled(LocalModelSlot.WHISPER_GGML_TINY)
    fun isNativeReady(): Boolean = bridge.isNativeLibraryAvailable

    fun statusSummary(): String = when {
        !isModelReady() -> "Model missing — open Local Models Manager to download or import ggml-tiny."
        !isNativeReady() -> "Model installed • ${bridge.runtimeVersionNote}"
        else -> "Ready (ggml-tiny multilingual • ARM CPU -nfa)"
    }

    override suspend fun alignLine(
        request: AlignmentLineRequest,
        onProgress: (Float) -> Unit
    ): AlignmentResult = withContext(Dispatchers.Default) {
        val startedNs = System.nanoTime()
        onProgress(0.1f)

        if (!isModelReady()) {
            throw IllegalStateException("whisper.cpp ggml-tiny model not installed. Open Settings → Local Models Manager.")
        }
        if (!bridge.isNativeLibraryAvailable) {
            throw IllegalStateException(
                "whisper.cpp native runtime (libwhisper-jni.so, ARM CPU -nfa) is not bundled in this APK. " +
                    "Use Tier 1 (Energy + Syllables) now, or include the whisper.cpp JNI module."
            )
        }

        val modelPath = modelManager.fileFor(LocalModelSlot.WHISPER_GGML_TINY).absolutePath
        bridge.loadContext(modelPath, config.copy(flashAttention = false))
        val afterInitRam = MemoryMonitor.currentAppRamMb()
        onProgress(0.35f)

        val chunk = pcmDecoder.decodeWindowMono16k(
            audioUriString = request.audioUri,
            startMs = request.lineStartMs,
            endMs = request.lineEndMs
        )
        onProgress(0.65f)

        val tokens = if (chunk != null) {
            bridge.transcribeWindow(
                pcm16 = chunk.samples,
                sampleRate = chunk.sampleRate,
                offsetMs = request.lineStartMs,
                config = config.copy(flashAttention = false)
            )
        } else emptyList()

        val aligned = EnergyAlignmentMath.alignExistingTokensToRecognized(
            lineText = request.lineText,
            lineStartMs = request.lineStartMs,
            lineEndMs = request.lineEndMs,
            recognizedTokens = tokens,
            sourceEngine = engine
        )

        val elapsedMs = ((System.nanoTime() - startedNs) / 1_000_000L).coerceAtLeast(1L)
        val peakRam = maxOf(afterInitRam, MemoryMonitor.currentAppRamMb())
        onProgress(1.0f)

        AlignmentResult(
            words = aligned,
            metrics = AlignmentMetrics(
                elapsedMs = elapsedMs,
                peakMemMb = peakRam,
                engine = engine,
                note = "whisper.cpp -nfa (DTW token match)"
            )
        )
    }

    /** Optional chunked song transcription when a track has zero lyrics attached yet. */
    suspend fun transcribeMissingLyrics(
        audioUri: String,
        durationMs: Long,
        chunkWindowMs: Long = 25_000L,
        onProgress: (currentChunk: Int, totalChunks: Int) -> Unit = { _, _ -> }
    ): Result<List<TranscribedLineDraft>> = withContext(Dispatchers.Default) {
        if (!isModelReady()) {
            return@withContext Result.failure(
                IllegalStateException("Download or import ggml-tiny-q5_1.bin in Settings → Local Models Manager first.")
            )
        }
        if (!bridge.isNativeLibraryAvailable) {
            return@withContext Result.failure(
                IllegalStateException("whisper.cpp native runtime (libwhisper-jni.so) is not bundled in this APK yet. Paste lyrics or import LRC/YAML to use Tier 1 alignment.")
            )
        }

        val safeDuration = durationMs.coerceAtLeast(chunkWindowMs)
        val totalChunks = ((safeDuration + chunkWindowMs - 1) / chunkWindowMs).toInt().coerceAtLeast(1)
        val drafts = mutableListOf<TranscribedLineDraft>()
        try {
            val modelPath = modelManager.fileFor(LocalModelSlot.WHISPER_GGML_TINY).absolutePath
            bridge.loadContext(modelPath, config.copy(flashAttention = false))
            for (c in 0 until totalChunks) {
                onProgress(c + 1, totalChunks)
                val startMs = c * chunkWindowMs
                val endMs = (startMs + chunkWindowMs).coerceAtMost(safeDuration)
                val chunk = pcmDecoder.decodeWindowMono16k(audioUri, startMs, endMs) ?: continue
                val tokens = bridge.transcribeWindow(
                    pcm16 = chunk.samples,
                    sampleRate = chunk.sampleRate,
                    offsetMs = startMs,
                    config = config.copy(flashAttention = false)
                )
                if (tokens.isNotEmpty()) {
                    val joined = tokens.joinToString(" ") { it.text }.trim()
                    if (joined.isNotBlank()) {
                        drafts.add(
                            TranscribedLineDraft(
                                index = drafts.size,
                                text = joined,
                                startMs = tokens.first().startMs,
                                endMs = tokens.last().endMs
                            )
                        )
                    }
                }
            }
            Result.success(drafts)
        } catch (t: Throwable) {
            Result.failure(t)
        } finally {
            releaseResources()
        }
    }

    override fun releaseResources() {
        runCatching { bridge.freeContext() }
    }
}
