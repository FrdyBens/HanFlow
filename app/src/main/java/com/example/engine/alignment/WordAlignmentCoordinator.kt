package com.example.engine.alignment

import com.example.engine.speech.LocalModelRamGate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ensureActive
import kotlin.coroutines.coroutineContext

/**
 * Coordinates multi-line offline alignment with:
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
        val engine: WordSyncEngine
    )

    suspend fun alignLines(
        engine: WordSyncEngine,
        requests: List<AlignmentLineRequest>,
        releaseAfterSync: Boolean,
        onProgress: (AlignmentProgress) -> Unit
    ): Result<BatchOutcome> {
        if (requests.isEmpty()) {
            return Result.success(BatchOutcome(emptyMap(), 0L, MemoryMonitor.currentAppRamMb(), engine))
        }
        val aligner = alignerFor(engine)
        if (engine != WordSyncEngine.ENERGY_LOCAL) {
            ramGate.acquire(engine.dbTag, "word_align") { aligner.releaseResources() }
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
                        engine = engine,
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
            Result.success(BatchOutcome(out, totalElapsed, peakMem, engine))
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            Result.failure(t)
        } finally {
            if (releaseAfterSync) {
                if (engine != WordSyncEngine.ENERGY_LOCAL) {
                    ramGate.releaseIfActive(engine.dbTag)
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
