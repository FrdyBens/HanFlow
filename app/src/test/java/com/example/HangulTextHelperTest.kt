package com.example

import com.example.engine.HangulTextHelper
import com.example.engine.LyricsfileParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HangulTextHelperTest {

    @Test
    fun detectsHangulSyllablesAndJamoOnly() {
        assertTrue(HangulTextHelper.containsHangul("안녕하세요"))
        assertTrue(HangulTextHelper.containsHangul("ㄱ"))
        assertTrue(HangulTextHelper.containsHangul("hello 사랑!"))
        assertFalse(HangulTextHelper.containsHangul("hello world"))
        assertFalse(HangulTextHelper.containsHangul("12345 !?."))
        assertFalse(HangulTextHelper.containsHangul(""))
    }

    @Test
    fun extractsOnlyKoreanTokensIgnoringEnglishAndPunctuation() {
        val tokens = HangulTextHelper.koreanTokensOnly("Yeah 오늘도! 너를? Love 123 사랑해요.")
        assertEquals(listOf("오늘도", "너를", "사랑해요"), tokens)
    }

    @Test
    fun resolveWordSpansMarksExactYamlTimingVsEstimated() {
        val exactLine = LyricsfileParser.TimedLyricLine(
            index = 0,
            text = "오늘도 사랑해",
            startMs = 1_000L,
            endMs = 3_000L,
            words = listOf(
                LyricsfileParser.WordTiming("오늘도", 1_000L, 1_800L),
                LyricsfileParser.WordTiming("사랑해", 1_900L, 2_900L)
            )
        )
        val exact = HangulTextHelper.resolveWordSpans(exactLine)
        assertFalse(exact.isEstimated)
        assertEquals(2, exact.spans.size)
        assertEquals(1_000L, exact.spans[0].startMs)
        assertEquals(1_800L, exact.spans[0].endMs)
        assertEquals(0, HangulTextHelper.findActiveWordSpanIndex(exact.spans, 1_400L))

        val estimatedLine = LyricsfileParser.TimedLyricLine(
            index = 1,
            text = "Yeah 따뜻한 커피",
            startMs = 4_000L,
            endMs = 7_000L
        )
        val estimated = HangulTextHelper.resolveWordSpans(estimatedLine)
        assertTrue(estimated.isEstimated)
        assertEquals(3, estimated.spans.size)
        assertFalse(estimated.spans[0].isKorean)
        assertTrue(estimated.spans[1].isKorean)
        assertTrue(estimated.spans[2].isKorean)
        assertEquals(4_000L, estimated.spans.first().startMs)
        assertEquals(7_000L, estimated.spans.last().endMs)
    }
}
