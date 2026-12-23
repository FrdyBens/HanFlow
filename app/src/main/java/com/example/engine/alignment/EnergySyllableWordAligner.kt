package com.example.engine.alignment

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Tier 1 — Built-in Energy + Hangul Syllable Aligner (0 MB download, < 30 MB peak RAM).
 * Decodes only one lyric line window at a time via [MediaCodecPcmDecoder], computes a 20 ms
 * RMS energy + positive-flux vocal onset envelope, weights Hangul syllables / English tokens /
 * punctuation pauses, and snaps internal boundaries to nearby vocal dips or onsets.
 */
class EnergySyllableWordAligner(
    private val pcmDecoder: MediaCodecPcmDecoder
) : WordAligner {

    override val engine: WordSyncEngine = WordSyncEngine.ENERGY_LOCAL

    override suspend fun alignLine(
        request: AlignmentLineRequest,
        onProgress: (Float) -> Unit
    ): AlignmentResult = withContext(Dispatchers.Default) {
        val startedNs = System.nanoTime()
        onProgress(0.15f)
        val chunk = runCatching {
            pcmDecoder.decodeWindowMono16k(
                audioUriString = request.audioUri,
                startMs = request.lineStartMs,
                endMs = request.lineEndMs
            )
        }.getOrNull()

        val afterDecodeRam = MemoryMonitor.currentAppRamMb()
        onProgress(0.65f)

        val envelope = chunk?.let {
            EnergyAlignmentMath.computeEnergyEnvelope20ms(it.samples, it.sampleRate)
        }
        val words = EnergyAlignmentMath.alignTokensWithEnvelope(
            lineText = request.lineText,
            lineStartMs = request.lineStartMs,
            lineEndMs = request.lineEndMs,
            envelope = envelope,
            sourceEngine = engine
        )

        val elapsedMs = ((System.nanoTime() - startedNs) / 1_000_000L).coerceAtLeast(1L)
        val peakRam = maxOf(afterDecodeRam, MemoryMonitor.currentAppRamMb())
        onProgress(1.0f)

        AlignmentResult(
            words = words,
            metrics = AlignmentMetrics(
                elapsedMs = elapsedMs,
                peakMemMb = peakRam,
                engine = engine,
                note = if (chunk != null) "20 ms RMS+onset snapped" else "Syllable-weighted (audio stream unreadable)"
            )
        )
    }

    override fun releaseResources() {
        // Zero persistent native state; per-line ShortArray buffers are GC'd immediately.
    }
}
