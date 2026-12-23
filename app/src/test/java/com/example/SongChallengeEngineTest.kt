package com.example

import com.example.data.db.SongChallengeHistoryEntity
import com.example.engine.LyricsfileParser
import com.example.engine.SongChallengeEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class SongChallengeEngineTest {

    private val samplePrimary = listOf(
        LyricsfileParser.TimedLyricLine(0, "오늘도 너를 많이 사랑해요", 1_000L, 4_000L),
        LyricsfileParser.TimedLyricLine(1, "따뜻한 커피 한 잔 마실래요", 5_000L, 8_000L),
        LyricsfileParser.TimedLyricLine(2, "밤하늘 별빛 아래 함께 걸어요", 9_000L, 12_000L),
        LyricsfileParser.TimedLyricLine(3, "우리의 기억은 영원히 남아요", 13_000L, 16_000L)
    )

    private val sampleTranslation = listOf(
        LyricsfileParser.TimedLyricLine(0, "I love you so much today too", 1_000L, 4_000L),
        LyricsfileParser.TimedLyricLine(1, "Would you like a warm cup of coffee", 5_000L, 8_000L),
        LyricsfileParser.TimedLyricLine(2, "Let's walk together under the starry night sky", 9_000L, 12_000L),
        LyricsfileParser.TimedLyricLine(3, "Our memories will last forever", 13_000L, 16_000L)
    )

    @Test
    fun rotatesChallengeTypesAndPreventsBackToBackRepeats() {
        val items = SongChallengeEngine.buildChallengeSet(
            primaryLines = samplePrimary,
            translationLines = sampleTranslation,
            history = emptyList(),
            count = 5,
            random = Random(42)
        )
        assertEquals(5, items.size)
        val distinctTypes = items.map { it.type }.toSet()
        assertTrue("Expected rotated challenge types, got $distinctTypes", distinctTypes.size >= 3)

        // Zero back-to-back exact (type|lineKey) repeats
        for (i in 1 until items.size) {
            val prevSig = "${items[i - 1].type.name}|${items[i - 1].lineKey}"
            val currSig = "${items[i].type.name}|${items[i].lineKey}"
            assertNotEquals(prevSig, currSig)
            assertNotEquals(items[i - 1].type, items[i].type)
        }
    }

    @Test
    fun prioritizesLinesWithLowestTimesAsked() {
        val history = listOf(
            SongChallengeHistoryEntity("h1", "s1", samplePrimary[0].text, "FILL_BLANK", timesAsked = 8, timesCorrect = 8),
            SongChallengeHistoryEntity("h2", "s1", samplePrimary[1].text, "FILL_BLANK", timesAsked = 7, timesCorrect = 7),
            SongChallengeHistoryEntity("h3", "s1", samplePrimary[2].text, "FILL_BLANK", timesAsked = 6, timesCorrect = 6)
            // samplePrimary[3] has 0 timesAsked -> must be chosen first for FILL_BLANK!
        )
        val items = SongChallengeEngine.buildChallengeSet(
            primaryLines = samplePrimary,
            translationLines = sampleTranslation,
            history = history,
            count = 2,
            random = Random(7)
        )
        val fillItem = items.firstOrNull { it.type.name == "FILL_BLANK" }
        assertEquals(samplePrimary[3].text, fillItem?.lineKey)
    }

    @Test
    fun ignoresEnglishOnlyLinesAndNeverBlanksEnglishWords() {
        val mixedLines = listOf(
            LyricsfileParser.TimedLyricLine(0, "Yeah baby let's dance tonight", 0L, 2_000L),
            LyricsfileParser.TimedLyricLine(1, "Oh oh oh tonight forever", 2_000L, 4_000L),
            LyricsfileParser.TimedLyricLine(2, "Yeah 오늘도 너를 사랑해요 baby", 4_000L, 7_000L),
            LyricsfileParser.TimedLyricLine(3, "Come on 따뜻한 커피 한 잔 please", 7_000L, 10_000L)
        )
        val items = SongChallengeEngine.buildChallengeSet(
            primaryLines = mixedLines,
            translationLines = emptyList(),
            history = emptyList(),
            count = 5,
            random = Random(99)
        )
        assertTrue(items.isNotEmpty())
        val englishOnlySet = setOf("Yeah baby let's dance tonight", "Oh oh oh tonight forever")
        items.forEach { item ->
            assertTrue(
                "English-only line should never be selected: ${item.lineKey}",
                item.lineKey !in englishOnlySet
            )
            if (item.type.name == "FILL_BLANK" && item.options.isNotEmpty()) {
                val answer = item.options[item.correctOptionIndex]
                assertTrue(
                    "Blanked answer must contain Hangul, got: $answer",
                    com.example.engine.HangulTextHelper.containsHangul(answer)
                )
            }
        }
    }
}
