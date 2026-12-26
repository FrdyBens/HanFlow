package com.example.engine.alignment

import com.example.engine.speech.LocalModelRamGate
import com.example.engine.speech.NativeRuntimeAvailability
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ensureActive
import kotlin.coroutines.coroutineContext

/**
 * Coordinates multi-line offline alignment with:
 * - Runtime-gated engine routing (never blocks on unbundled `libwhisper-jni.so`)
 * - Live per-line progress (`currentLine / totalLines`)
 * - Active engine & elapsed time tracking
 * - Continuous app RAM sampling (native + JVM heap)
 * - Cooperative coroutine cancellation
 * - Guaranteed native session/context cleanup when [releaseAfterSync] is enabled
 */
class WordAlignmentCoordinator(
    private val energyAligner: EnergySyllableWordAligner,
    private val sherpaAligner: SherpaOnnxWordAligner,
    private val whisperAligner: WhisperCppWordAligner,
    private val ramGate: LocalModelRamGate = LocalModelRamGate()
) {
    fun alignerFor(engine: WordSyncEngine): WordAligner = when (engine) {
        WordSyncEngine.SHERPA_ONNX -> sherpaAligner
        WordSyncEngine.WHISPER_CPP -> whisperAligner
        else -> energyAligner
    }

    data class BatchOutcome(
        val resultsByLine: Map<Int, AlignmentResult>,
        val totalElapsedMs: Long,
        val peakMemMb: Float,
        val engine: WordSyncEngine,
        val requestedEngine: WordSyncEngine = engine,
        val fallbackReason: String? = null
    )

    suspend fun alignLines(
        engine: WordSyncEngine,
        requests: List<AlignmentLineRequest>,
        releaseAfterSync: Boolean,
        onProgress: (AlignmentProgress) -> Unit
    ): Result<BatchOutcome> {
        val resolved = NativeRuntimeAvailability.resolveAlignmentEngine(
            requested = engine,
            whisperNativeLoaded = runCatching { whisperAligner.isNativeReady() }.getOrDefault(false),
            sherpaNativeLoaded = runCatching { sherpaAligner.isNativeReady() }.getOrDefault(false),
            sherpaModelReady = runCatching { sherpaAligner.isModelReady() }.getOrDefault(false)
        )
        val activeEngine = resolved.engine

        if (requests.isEmpty()) {
            return Result.success(
                BatchOutcome(
                    resultsByLine = emptyMap(),
                    totalElapsedMs = 0L,
                    peakMemMb = MemoryMonitor.currentAppRamMb(),
                    engine = activeEngine,
                    requestedEngine = engine,
                    fallbackReason = resolved.fallbackReason
                )
            )
        }
        val aligner = alignerFor(activeEngine)
        if (activeEngine != WordSyncEngine.ENERGY_LOCAL) {
            ramGate.acquire(activeEngine.dbTag, "word_align") { aligner.releaseResources() }
        }
        val startedNs = System.nanoTime()
        var peakMem = MemoryMonitor.currentAppRamMb()
        val out = linkedMapOf<Int, AlignmentResult>()

        return try {
            requests.forEachIndexed { idx, req ->
                coroutineContext.ensureActive()
                val elapsed = ((System.nanoTime() - startedNs) / 1_000_000L).coerceAtLeast(0L)
                val ram = MemoryMonitor.currentAppRamMb()
                if (ram > peakMem) peakMem = ram

                onProgress(
                    AlignmentProgress(
                        currentLine = idx + 1,
                        totalLines = requests.size,
                        engine = activeEngine,
                        lineText = req.lineText,
                        elapsedMs = elapsed,
                        currentRamMb = ram
                    )
                )

                val res = aligner.alignLine(req)
                if (res.metrics.peakMemMb > peakMem) peakMem = res.metrics.peakMemMb
                out[req.lineIndex] = res
            }
            val totalElapsed = ((System.nanoTime() - startedNs) / 1_000_000L).coerceAtLeast(1L)
            Result.success(
                BatchOutcome(
                    resultsByLine = out,
                    totalElapsedMs = totalElapsed,
                    peakMemMb = peakMem,
                    engine = activeEngine,
                    requestedEngine = engine,
                    fallbackReason = resolved.fallbackReason
                )
            )
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            Result.failure(t)
        } finally {
            if (releaseAfterSync) {
                if (activeEngine != WordSyncEngine.ENERGY_LOCAL) {
                    ramGate.releaseIfActive(activeEngine.dbTag)
                } else {
                    aligner.releaseResources()
                }
            }
        }
    }

    fun releaseAll() {
        energyAligner.releaseResources()
        sherpaAligner.releaseResources()
        whisperAligner.releaseResources()
    }
}
