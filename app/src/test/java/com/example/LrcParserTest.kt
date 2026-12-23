package com.example

import com.example.engine.LrcParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LrcParserTest {

    @Test
    fun parseStandardAndFractionalTimestamps() {
        val raw = """
            [ti:Sample Track]
            [ar:Test Artist]
            [00:05.50]첫 번째 줄
            [01:02.125]두 번째 줄
            [01:10]세 번째 줄
        """.trimIndent()

        val doc = LrcParser.parse(raw)
        assertEquals("Sample Track", doc.title)
        assertEquals("Test Artist", doc.artist)
        assertEquals(3, doc.lines.size)
        assertEquals(5_500L, doc.lines[0].timestampMs)
        assertEquals("첫 번째 줄", doc.lines[0].text)
        assertEquals(62_125L, doc.lines[1].timestampMs)
        assertEquals(70_000L, doc.lines[2].timestampMs)
        assertEquals(0, doc.malformedLinesSkipped)
    }

    @Test
    fun parseAppliesPositiveAndNegativeOffsetSafely() {
        val rawPositive = """
            [offset:500]
            [00:01.00]빠르게
            [00:00.20]클램프
        """.trimIndent()
        val docPos = LrcParser.parse(rawPositive)
        assertEquals(500L, docPos.offsetMs)
        assertEquals(0L, docPos.lines[0].timestampMs) // clamped to 0
        assertEquals("클램프", docPos.lines[0].text)
        assertEquals(500L, docPos.lines[1].timestampMs)

        val rawNegative = """
            [offset:-1000]
            [00:02.00]천천히
        """.trimIndent()
        val docNeg = LrcParser.parse(rawNegative)
        assertEquals(3_000L, docNeg.lines[0].timestampMs)
    }

    @Test
    fun parseSkipsMalformedLinesAndSupportsMultiTimestamps() {
        val raw = """
            this is not valid lrc
            [badtag:123]
            [00:10.00][00:30.00]후렴 한 줄
            [99:99.00]invalid seconds
        """.trimIndent()

        val doc = LrcParser.parse(raw)
        assertEquals(2, doc.lines.size)
        assertEquals(10_000L, doc.lines[0].timestampMs)
        assertEquals(30_000L, doc.lines[1].timestampMs)
        assertEquals("후렴 한 줄", doc.lines[0].text)
        assertTrue(doc.malformedLinesSkipped >= 3)
    }

    @Test
    fun formatToLrcRoundTripsAndFindsActiveLine() {
        val lines = listOf(
            LrcParser.LrcLine(0L, "안녕"),
            LrcParser.LrcLine(12_340L, "오늘도 좋은 하루"),
            LrcParser.LrcLine(25_000L, "천천히 가요")
        )
        val formatted = LrcParser.formatToLrc(lines, title = "Practice")
        val reparsed = LrcParser.parse(formatted)
        assertEquals(3, reparsed.lines.size)
        assertEquals("Practice", reparsed.title)

        assertEquals(-1, LrcParser.findActiveLineIndex(emptyList(), 5_000L))
        assertEquals(0, LrcParser.findActiveLineIndex(lines, 4_000L))
        assertEquals(1, LrcParser.findActiveLineIndex(lines, 15_000L))
        assertEquals(2, LrcParser.findActiveLineIndex(lines, 30_000L))
    }
}
