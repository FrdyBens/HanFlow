package com.example

import com.example.engine.speech.BenchmarkVerdict
import com.example.engine.speech.ModelBenchmark
import com.example.media.MediaDeduplicator
import com.example.media.StartupChimePlayer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class V2FeaturesTest {

    @Test
    fun startupChime_synthesizesNonSilentClippedSafeStereoPcm() {
        val pcm = StartupChimePlayer.synthesizeStereoPcm(sampleRateHz = 16000, durationMs = 500)
        assertEquals(16000 * 500 / 1000 * 2, pcm.size)
        val maxAmp = pcm.maxOf { abs(it.toInt()) }
        assertTrue("Expected audible chime amplitude, got $maxAmp", maxAmp > 2000)
        assertTrue("Expected no clipping, got $maxAmp", maxAmp < Short.MAX_VALUE)
        // Final sample should fade smoothly to near zero
        assertTrue(abs(pcm.last().toInt()) < 400)
    }

    @Test
    fun mediaDeduplicator_partialSha256DetectsMiddleChunkMutation() {
        val size = 300 * 1024 // > 192 KB
        val a = ByteArray(size) { (it % 97).toByte() }
        val b = a.copyOf()
        assertEquals(
            MediaDeduplicator.computePartialSha256(a),
            MediaDeduplicator.computePartialSha256(b)
        )
        // Mutate a byte in the middle 64 KB chunk
        b[size / 2] = (b[size / 2].toInt() xor 0xFF).toByte()
        assertNotEquals(
            MediaDeduplicator.computePartialSha256(a),
            MediaDeduplicator.computePartialSha256(b)
        )
    }

    @Test
    fun mediaDeduplicator_durationToleranceWorks() {
        assertTrue(MediaDeduplicator.isSimilarDuration(180_000L, 180_120L))
        assertFalse(MediaDeduplicator.isSimilarDuration(180_000L, 181_000L))
    }

    @Test
    fun modelBenchmark_classifiesVerdictsHonestly() {
        assertEquals(
            BenchmarkVerdict.FAST_RECOMMENDED,
            ModelBenchmark.classifyVerdict(rtf = 0.25f, estimatedOrPeakRamMb = 300, availRamMb = 2400L)
        )
        assertEquals(
            BenchmarkVerdict.BALANCED,
            ModelBenchmark.classifyVerdict(rtf = 0.85f, estimatedOrPeakRamMb = 620, availRamMb = 2400L)
        )
        assertEquals(
            BenchmarkVerdict.HEAVY_FOR_DEVICE,
            ModelBenchmark.classifyVerdict(rtf = 0.45f, estimatedOrPeakRamMb = 1200, availRamMb = 4000L)
        )
        assertEquals(
            BenchmarkVerdict.HEAVY_FOR_DEVICE,
            ModelBenchmark.classifyVerdict(rtf = 0.35f, estimatedOrPeakRamMb = 500, availRamMb = 700L)
        )
    }
}
