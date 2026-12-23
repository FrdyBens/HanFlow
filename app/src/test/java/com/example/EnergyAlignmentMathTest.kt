package com.example

import com.example.engine.alignment.EnergyAlignmentMath
import com.example.engine.alignment.WordSyncEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EnergyAlignmentMathTest {

    @Test
    fun hangulSyllablesAndPausePunctuationWeightAppropriately() {
        val shortEng = EnergyAlignmentMath.computeTokenWeight("oh")
        val twoSyllableKo = EnergyAlignmentMath.computeTokenWeight("사랑")
        val fourSyllableKo = EnergyAlignmentMath.computeTokenWeight("사랑해요")
        val fourSyllableWithPause = EnergyAlignmentMath.computeTokenWeight("사랑해요!")

        assertTrue("Expected 사랑 > oh", twoSyllableKo > shortEng)
        assertTrue("Expected 사랑해요 > 사랑", fourSyllableKo > twoSyllableKo)
        assertTrue("Expected punctuation pause weight", fourSyllableWithPause > fourSyllableKo)
    }

    @Test
    fun computes20msEnvelopeAndSnapsBoundaryToEnergyDip() {
        val sr = 16_000
        val totalSamples = sr * 2 // 2 seconds = 100 frames of 20 ms
        val pcm = ShortArray(totalSamples)
        // Burst 1: 0..840ms, Dip/silence: 840..960ms, Burst 2: 960..2000ms
        for (i in pcm.indices) {
            val ms = (i * 1000L) / sr
            val active = (ms in 40..840) || (ms in 960..1960)
            pcm[i] = if (active) (if (i % 16 < 8) 18000 else -18000).toShort() else 0
        }

        val env = EnergyAlignmentMath.computeEnergyEnvelope20ms(pcm, sr)
        assertEquals(100, env.frameCount)

        val aligned = EnergyAlignmentMath.alignTokensWithEnvelope(
            lineText = "오늘 사랑",
            lineStartMs = 0L,
            lineEndMs = 2_000L,
            envelope = env,
            sourceEngine = WordSyncEngine.ENERGY_LOCAL
        )
        assertEquals(2, aligned.size)
        assertTrue(aligned[0].isHangul)
        assertTrue(aligned[1].isHangul)
        assertEquals(WordSyncEngine.ENERGY_LOCAL, aligned[0].sourceEngine)
        assertTrue("First word end should stay monotonic before second", aligned[0].endMs <= aligned[1].startMs)
        assertTrue("Boundary should snap into the silence dip (820..980ms), got ${aligned[0].endMs}", aligned[0].endMs in 820L..980L)
    }

    @Test
    fun dtwAlignsExistingMixedKoreanEnglishTokensToRecognizedTimestamps() {
        val recognized = listOf(
            EnergyAlignmentMath.RecognizedToken("Yeah", 1_050L, 1_300L, 0.90f),
            EnergyAlignmentMath.RecognizedToken("오늘도", 1_350L, 1_900L, 0.94f),
            EnergyAlignmentMath.RecognizedToken("너를", 1_950L, 2_350L, 0.91f),
            EnergyAlignmentMath.RecognizedToken("사랑해", 2_450L, 3_150L, 0.95f)
        )
        val aligned = EnergyAlignmentMath.alignExistingTokensToRecognized(
            lineText = "Yeah 오늘도 너를 사랑해요",
            lineStartMs = 1_000L,
            lineEndMs = 3_300L,
            recognizedTokens = recognized,
            sourceEngine = WordSyncEngine.WHISPER_CPP
        )
        assertEquals(4, aligned.size)
        assertFalse(aligned[0].isHangul)
        assertTrue(aligned[1].isHangul)
        assertTrue(aligned[2].isHangul)
        assertTrue(aligned[3].isHangul)
        assertEquals(WordSyncEngine.WHISPER_CPP, aligned[3].sourceEngine)
        for (i in 1 until aligned.size) {
            assertTrue("Must remain monotonic", aligned[i].startMs >= aligned[i - 1].endMs)
        }
        assertTrue("오늘도 should anchor near recognized 1350ms, got ${aligned[1].startMs}", aligned[1].startMs in 1_300L..1_450L)
    }
}
