package com.example.engine.alignment

import com.example.engine.speech.ModelBundleManager
import com.example.engine.speech.RuntimeCapabilityProbe
import com.example.engine.speech.SherpaOnnxNativeSession
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Runtime contract bridging Tier 2 to the bundled 16 KB page-aligned `sherpa-onnx` v2.0.4 AAR
 * (`libsherpa-onnx-jni.so`, static-linked ONNX Runtime).
 */
interface SherpaOnnxRuntimeBridge {
    val isNativeLibraryAvailable: Boolean
    val runtimeVersionNote: String

    fun initialize(modelDir: File, numThreads: Int = 2)
    fun recognizeChunk(pcm16: ShortArray, sampleRate: Int, offsetMs: Long): List<EnergyAlignmentMath.RecognizedToken>
    fun release()
}

/** Real bundled `sherpa-onnx` bridge invoking `com.k2fsa.sherpa.onnx.OfflineRecognizer`. */
class BundledSherpaOnnxBridge(
    private val slotId: String = "sherpa_zipformer_ko_int8"
) : SherpaOnnxRuntimeBridge {
    private var session: SherpaOnnxNativeSession? = null

    override val isNativeLibraryAvailable: Boolean
        get() = RuntimeCapabilityProbe.sherpaStatus.loadedOk

    override val runtimeVersionNote: String
        get() = RuntimeCapabilityProbe.sherpaStatus.detail

    override fun initialize(modelDir: File, numThreads: Int) {
        if (!isNativeLibraryAvailable) {
            throw IllegalStateException(runtimeVersionNote)
        }
        val active = session
        if (active != null && active.isLoaded) return
        val newSession = SherpaOnnxNativeSession(slotId = slotId, numThreads = numThreads)
        val res = newSession.load(modelDir = modelDir, language = "ko")
        if (res.isFailure) {
            newSession.release()
            throw res.exceptionOrNull() ?: IllegalStateException("Failed to initialize sherpa-onnx aligner.")
        }
        session = newSession
    }

    override fun recognizeChunk(
        pcm16: ShortArray,
        sampleRate: Int,
        offsetMs: Long
    ): List<EnergyAlignmentMath.RecognizedToken> {
        return session?.recognizeTokens(pcm16, sampleRate, offsetMs).orEmpty()
    }

    override fun release() {
        runCatching { session?.release() }
        session = null
    }
}

/**
 * Tier 2 — Precise (`sherpa-onnx` Forced Alignment, bundled runtime + single-bundle Korean int8 pack).
 * Processes audio in short per-line 16 kHz mono PCM chunks to stay safe on 4 GB–6 GB phones
 * and recognizes verified ecosystem bundles (`filesDir/ecosystem/models/sherpa_zipformer_ko_int8/`).
 */
class SherpaOnnxWordAligner(
    private val pcmDecoder: MediaCodecPcmDecoder,
    private val modelManager: LocalModelManager,
    private val bridge: SherpaOnnxRuntimeBridge = BundledSherpaOnnxBridge(),
    private val numThreads: Int = 2
) : WordAligner {

    override val engine: WordSyncEngine = WordSyncEngine.SHERPA_ONNX

    private fun resolveBundleDir(): File {
        val ecoDir = modelManager.modelDirFor("sherpa_zipformer_ko_int8")
        if (LocalModelManager.validateOnnxModelDir(ecoDir, requiresTokensTxt = true).isValid) {
            return ecoDir
        }
        // Fallback to legacy individual slot path if user installed older layout
        return modelManager.fileFor(LocalModelSlot.SHERPA_ONNX_MODEL).parentFile ?: ecoDir
    }

    fun isModelReady(): Boolean {
        val ecoDir = modelManager.modelDirFor("sherpa_zipformer_ko_int8")
        if (LocalModelManager.validateOnnxModelDir(ecoDir, requiresTokensTxt = true).isValid) {
            return true
        }
        return modelManager.isInstalled(LocalModelSlot.SHERPA_ONNX_MODEL) &&
            modelManager.isInstalled(LocalModelSlot.SHERPA_ONNX_TOKENS)
    }

    fun isNativeReady(): Boolean = bridge.isNativeLibraryAvailable

    fun statusSummary(): String = when {
        !isNativeReady() -> RuntimeCapabilityProbe.sherpaStatus.detail
        !isModelReady() -> "Runtime READY (v2.0.4) • Import single bundle (${ModelBundleManager.canonicalBundleFileName("sherpa_zipformer_ko_int8")}) to enable."
        else -> "Ready (v2.0.4 bundled • 16 KB aligned • verified int8 bundle)"
    }

    override suspend fun alignLine(
        request: AlignmentLineRequest,
        onProgress: (Float) -> Unit
    ): AlignmentResult = withContext(Dispatchers.Default) {
        val startedNs = System.nanoTime()
        onProgress(0.1f)

        if (!isNativeReady()) {
            throw IllegalStateException(RuntimeCapabilityProbe.sherpaStatus.detail)
        }
        if (!isModelReady()) {
            throw IllegalStateException("sherpa-onnx Korean int8 bundle not installed yet. Import ${ModelBundleManager.canonicalBundleFileName("sherpa_zipformer_ko_int8")} in Local Models Manager.")
        }

        val bundleDir = resolveBundleDir()
        bridge.initialize(bundleDir, numThreads = numThreads)
        val afterInitRam = MemoryMonitor.currentAppRamMb()
        onProgress(0.35f)

        val chunk = pcmDecoder.decodeWindowMono16k(
            audioUriString = request.audioUri,
            startMs = request.lineStartMs,
            endMs = request.lineEndMs
        )
        onProgress(0.65f)

        val recognized = if (chunk != null) {
            bridge.recognizeChunk(chunk.samples, chunk.sampleRate, request.lineStartMs)
        } else emptyList()

        val words = if (recognized.isNotEmpty()) {
            EnergyAlignmentMath.alignExistingTokensToRecognized(
                lineText = request.lineText,
                lineStartMs = request.lineStartMs,
                lineEndMs = request.lineEndMs,
                recognizedTokens = recognized,
                sourceEngine = engine
            )
        } else {
            val env = chunk?.let { EnergyAlignmentMath.computeEnergyEnvelope20ms(it.samples, it.sampleRate) }
            EnergyAlignmentMath.alignTokensWithEnvelope(
                lineText = request.lineText,
                lineStartMs = request.lineStartMs,
                lineEndMs = request.lineEndMs,
                envelope = env,
                sourceEngine = engine
            )
        }

        val elapsedMs = ((System.nanoTime() - startedNs) / 1_000_000L).coerceAtLeast(1L)
        val peakRam = maxOf(afterInitRam, MemoryMonitor.currentAppRamMb())
        onProgress(1.0f)

        AlignmentResult(
            words = words,
            metrics = AlignmentMetrics(
                elapsedMs = elapsedMs,
                peakMemMb = peakRam,
                engine = engine,
                note = if (recognized.isNotEmpty()) "Forced-aligned (sherpa-onnx v2.0.4)" else "Energy-refined (no tokens matched)"
            )
        )
    }

    override fun releaseResources() {
        runCatching { bridge.release() }
    }
}
