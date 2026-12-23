package com.example

import com.example.engine.SrtParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SrtParserTest {

    @Test
    fun parseSrtStripsTimestampsTagsAndMergesMultiLineCues() {
        val rawSrt = """
            1
            00:00:01,250 --> 00:00:04,000
            <i>민수: 지금 어디 가?</i>
            잠깐만 기다려!

            2
            00:01:05,500 --> 00:01:08,000
            [수진] 알겠어요.
            금방 갈게요.
        """.trimIndent()

        val result = SrtParser.parseSrt(rawSrt)
        assertEquals(2, result.cues.size)
        assertEquals(0, result.malformedBlocksSkipped)

        val cue1 = result.cues[0]
        assertEquals(1, cue1.index)
        assertEquals(1_250L, cue1.startMs)
        assertEquals("00:01", cue1.timestampLabel)
        assertEquals("민수", cue1.speaker)
        assertEquals("지금 어디 가? 잠깐만 기다려!", cue1.text)

        val cue2 = result.cues[1]
        assertEquals("01:05", cue2.timestampLabel)
        assertEquals("수진", cue2.speaker)
        assertEquals("알겠어요. 금방 갈게요.", cue2.text)
    }

    @Test
    fun parseSrtSkipsMalformedBlocksGracefully() {
        val rawSrt = """
            garbage block without timestamps

            3
            00:00:10,000 --> 00:00:05,000
            reversed range should skip

            4
            00:00:12,000 --> 00:00:14,500
            괜찮아요?
        """.trimIndent()

        val result = SrtParser.parseSrt(rawSrt)
        assertEquals(1, result.cues.size)
        assertTrue(result.malformedBlocksSkipped >= 2)
        assertEquals("괜찮아요?", result.cues[0].text)
        assertNull(result.cues[0].speaker)
    }

    @Test
    fun parseDialogueSnippetCapsLinesAndExtractsSpeakers() {
        val snippet = (1..12).joinToString("\n") { i ->
            if (i % 2 == 0) "지호: 대사 $i" else "대사 $i"
        }
        val parsed = SrtParser.parseDialogueSnippet(snippet, maxLines = 10)
        assertEquals(10, parsed.size)
        assertNull(parsed[0].speaker)
        assertEquals("대사 1", parsed[0].text)
        assertEquals("지호", parsed[1].speaker)
        assertEquals("대사 2", parsed[1].text)
    }
}
