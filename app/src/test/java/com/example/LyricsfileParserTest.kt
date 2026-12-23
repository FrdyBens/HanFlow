package com.example

import com.example.engine.LyricsfileParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LyricsfileParserTest {

    @Test
    fun parsesLyricsfileYamlWithMetadataOverlapsWordsAndEnglishIntact() {
        val yaml = """
            version: 1
            metadata:
              title: "서울의 밤"
              artist: "HanFlow Demo"
              duration_ms: 195000
            lines:
              - text: "오늘 밤 baby 같이 가자"
                start_ms: 1000
                end_ms: 5000
                speaker: "A"
                words:
                  - text: "오늘"
                    start_ms: 1000
                    end_ms: 1800
                  - text: "baby"
                    start_ms: 1900
                    end_ms: 2600
              - text: "Yeah 들려줘"
                start_ms: 3500
                end_ms: 6000
                speaker: "B"
        """.trimIndent()

        assertEquals(LyricsfileParser.LyricFormat.LYRICSFILE_YAML, LyricsfileParser.detectFormat(yaml))
        val parsed = LyricsfileParser.parseAuto(yaml)
        assertEquals("서울의 밤", parsed.title)
        assertEquals("HanFlow Demo", parsed.artist)
        assertEquals(195_000L, parsed.durationMs)
        assertTrue(parsed.hasWordTiming)
        assertTrue(parsed.detectionBadge().contains("Word-Sync"))
        assertEquals(2, parsed.lines.size)
        // English words inside original Korean line must NEVER be stripped
        assertTrue(parsed.lines[0].text.contains("baby"))
        assertTrue(parsed.lines[1].text.contains("Yeah"))

        // Overlapping vocal detection: both lines active at 4000ms
        val activeAt4s = LyricsfileParser.findActiveLineIndices(parsed.lines, 4_000L)
        assertEquals(setOf(0, 1), activeAt4s)

        // Word-level active index
        assertEquals(0, LyricsfileParser.findActiveWordIndex(parsed.lines[0].words, 1_400L))
        assertEquals(1, LyricsfileParser.findActiveWordIndex(parsed.lines[0].words, 2_200L))

        // Serialization preserves end_ms, speaker, and word timing
        val serialized = LyricsfileParser.serialize(parsed)
        val reparsed = LyricsfileParser.parseAuto(serialized)
        assertEquals(2, reparsed.lines.size)
        assertEquals(5_000L, reparsed.lines[0].endMs)
        assertEquals("A", reparsed.lines[0].speaker)
        assertEquals(2, reparsed.lines[0].words.size)
    }

    @Test
    fun detectsAndParsesSyncedLrcAndPlainText() {
        val lrc = """
            [ti:Morning Coffee]
            [ar:Seoul Trio]
            [00:05.00]안녕하세요
            [00:10.50]오늘 커피 한잔 할래요?
        """.trimIndent()
        assertEquals(LyricsfileParser.LyricFormat.SYNCED_LRC, LyricsfileParser.detectFormat(lrc))
        val lrcParsed = LyricsfileParser.parseAuto(lrc)
        assertEquals("Morning Coffee", lrcParsed.title)
        assertEquals(2, lrcParsed.lines.size)
        assertEquals(5_000L, lrcParsed.lines[0].startMs)
        assertFalse(lrcParsed.hasWordTiming)
        assertTrue(lrcParsed.detectionBadge().contains("Synced LRC"))

        val plain = """
            첫 번째 줄
            Second line with English
        """.trimIndent()
        assertEquals(LyricsfileParser.LyricFormat.PLAIN_TEXT, LyricsfileParser.detectFormat(plain))
        val plainParsed = LyricsfileParser.parseAuto(plain)
        assertEquals(2, plainParsed.lines.size)
        assertEquals(null, plainParsed.lines[0].startMs)
        assertTrue(plainParsed.detectionBadge().contains("Plain"))
    }
}
