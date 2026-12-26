package com.example

import com.example.engine.LyricsfileParser
import com.example.engine.LyricsfileParser.LyricFormat
import com.example.engine.LyricsfileParser.ParseOptions
import com.example.engine.speech.OfflineMicCapture
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

class YamlSyncedLyricsTest {

    private val blackpinkYaml = """
        version: '1.0'
        metadata:
          title: As If It's Your Last
          artist: BLACKPINK
          album: As If It's Your Last - Single
          duration_ms: 211000
          instrumental: false
        lines:
        - text: ''
          start_ms: 0
          end_ms: 14200
        - text: '{Jennie} 너 뭔데 자꾸 생각나'
          start_ms: 14200
          end_ms: 18500
        - text: '{Jisoo} I''m falling for you tonight'
          start_ms: 18500
          end_ms: 22100
        - text: '{Ros?} 마지막처럼 마-마-마지막처럼'
          start_ms: 22100
          end_ms: 26400
        - text: '{Lisa} you won?t regret this'
          start_ms: 26400
          end_ms: 30000
        - text: ''
          start_ms: 30000
          end_ms: 33500
        - text: '<follow us on www.kpoplrcfiles.wordpress.com>'
          start_ms: 205000
          end_ms: 210000
        plain: |-
          너 뭔데 자꾸 생각나
          I'm falling for you tonight

          마지막처럼 마-마-마지막처럼
          you won?t regret this
    """.trimIndent()

    @Test
    fun parseBlackpinkYaml_preservesMetadataSpeakersEscapesAndRests_defaultNoSilentRepair() {
        assertEquals(LyricFormat.LYRICSFILE_YAML, LyricsfileParser.detectFormat(blackpinkYaml))

        val parsed = LyricsfileParser.parseAuto(blackpinkYaml)
        assertEquals(LyricFormat.LYRICSFILE_YAML, parsed.format)
        assertEquals("1.0", parsed.version)
        assertEquals("As If It's Your Last", parsed.title)
        assertEquals("BLACKPINK", parsed.artist)
        assertEquals("As If It's Your Last - Single", parsed.album)
        assertEquals(211000L, parsed.durationMs)
        assertFalse(parsed.instrumental)
        assertEquals(0, parsed.malformedSkipped)

        // Encoding warning raised, yet raw text is NOT silently mangled when repairEncoding = false
        assertTrue(parsed.hasCorruptedEncoding)
        assertEquals(listOf("Jennie", "Jisoo", "Ros?", "Lisa"), parsed.detectedSpeakers)
        assertEquals(1, parsed.promoLinesDetected)

        // Total lines includes 2 blank rest spans + 4 sung + 1 promo (not stripped by default)
        assertEquals(7, parsed.lines.size)
        assertTrue(parsed.lines[0].isInstrumental)
        assertTrue(parsed.lines[0].isRestMarker)
        assertEquals(0L, parsed.lines[0].startMs)
        assertEquals(14200L, parsed.lines[0].endMs)

        // Speaker tags stripped of raw braces and stored cleanly
        assertEquals("Jennie", parsed.lines[1].speaker)
        assertEquals("너 뭔데 자꾸 생각나", parsed.lines[1].text)

        // Single-quote YAML escape '' -> '
        assertEquals("Jisoo", parsed.lines[2].speaker)
        assertEquals("I'm falling for you tonight", parsed.lines[2].text)

        // Original corrupted tokens preserved when repairEncoding == false
        assertEquals("Ros?", parsed.lines[3].speaker)
        assertEquals("마지막처럼 마-마-마지막처럼", parsed.lines[3].text)
        assertEquals("Lisa", parsed.lines[4].speaker)
        assertEquals("you won?t regret this", parsed.lines[4].text)

        // Second blank rest span preserved
        assertTrue(parsed.lines[5].isInstrumental)
        assertEquals(30000L, parsed.lines[5].startMs)
        assertEquals(33500L, parsed.lines[5].endMs)

        // Promo line detected
        assertTrue(parsed.lines[6].isPromoOrNoise)

        // Plain block scalar keeps empty stanza separator line
        assertNotNull(parsed.plainText)
        assertTrue(parsed.plainText!!.contains("I'm falling for you tonight\n\n마지막처럼"))

        // compactStudyLines hides rests & promo lines
        val compact = parsed.compactStudyLines()
        assertEquals(4, compact.size)
        assertEquals(listOf("Jennie", "Jisoo", "Ros?", "Lisa"), compact.map { it.speaker })
    }

    @Test
    fun parseBlackpinkYaml_optInRepairAndPromoStripAndIgnoredPatterns() {
        val parsed = LyricsfileParser.parseLyricsfileYaml(
            blackpinkYaml,
            ParseOptions(
                extractSpeakerTags = true,
                repairEncoding = true,
                stripPromoLines = true,
                preserveInstrumentalSpans = true,
                ignoredPatterns = listOf("/falling\\s+for/")
            )
        )

        assertEquals(listOf("Jennie", "Rosé", "Lisa"), parsed.detectedSpeakers)
        assertTrue(parsed.lines.none { it.isPromoOrNoise })
        assertEquals(1, parsed.promoLinesDetected)
        assertEquals(1, parsed.ignoredLinesSkipped)

        val roseLine = parsed.lines.first { it.speaker == "Rosé" }
        assertEquals("마지막처럼 마-마-마지막처럼", roseLine.text)

        val lisaLine = parsed.lines.first { it.speaker == "Lisa" }
        assertEquals("you won't regret this", lisaLine.text)

        // Plain text also repaired when opt-in is enabled
        assertTrue(parsed.plainText!!.contains("you won't regret this"))
        assertFalse(parsed.plainText!!.contains("won?t"))
    }

    @Test
    fun parseYaml_rejectsMalformedAndNegativeTimestampsSafely_fallsBackToPlain() {
        val badYaml = """
            version: '1.0'
            metadata:
              title: Broken Song
            lines:
            - text: Negative start
              start_ms: -500
              end_ms: 1000
            - text: Reversed range
              start_ms: 5000
              end_ms: 2000
            plain: |-
              Fallback line one
              Fallback line two
        """.trimIndent()

        val parsed = LyricsfileParser.parseLyricsfileYaml(badYaml)
        assertEquals(2, parsed.malformedSkipped)
        assertEquals(2, parsed.lines.size)
        assertEquals("Fallback line one", parsed.lines[0].text)
        assertNull(parsed.lines[0].startMs)
        assertEquals("Fallback line two", parsed.lines[1].text)
    }

    @Test
    fun serializeYaml_roundTripsMetadataSpeakersAndRests() {
        val original = LyricsfileParser.parseLyricsfileYaml(
            blackpinkYaml,
            ParseOptions(repairEncoding = true, stripPromoLines = true)
        )
        val yamlOut = LyricsfileParser.serializeYaml(original)
        assertTrue(yamlOut.contains("version: '1.0'"))
        assertTrue(yamlOut.contains("title: \"As If It's Your Last\""))
        assertTrue(yamlOut.contains("{Rosé}"))
        assertTrue(yamlOut.contains("text: ''"))
        assertTrue(yamlOut.contains("plain: |-"))

        val reparsed = LyricsfileParser.parseLyricsfileYaml(yamlOut)
        assertEquals(original.title, reparsed.title)
        assertEquals(original.artist, reparsed.artist)
        assertEquals(original.durationMs, reparsed.durationMs)
        assertEquals(original.lines.size, reparsed.lines.size)
        assertEquals(original.detectedSpeakers, reparsed.detectedSpeakers)
        assertEquals(original.lines.count { it.isInstrumental }, reparsed.lines.count { it.isInstrumental })
    }

    @Test
    fun encodePcm16ToWav_writesValidRiffWaveHeaderAndSamples() {
        val samples = shortArrayOf(0, 1000, -1000, Short.MAX_VALUE)
        val wav = OfflineMicCapture.encodePcm16ToWav(samples, sampleRateHz = 16_000)
        assertEquals(44 + samples.size * 2, wav.size)
        assertEquals("RIFF", String(wav, 0, 4, Charsets.US_ASCII))
        assertEquals("WAVE", String(wav, 8, 4, Charsets.US_ASCII))
        assertEquals("fmt ", String(wav, 12, 4, Charsets.US_ASCII))
        assertEquals("data", String(wav, 36, 4, Charsets.US_ASCII))

        val buf = ByteBuffer.wrap(wav).order(ByteOrder.LITTLE_ENDIAN)
        assertEquals(36 + samples.size * 2, buf.getInt(4)) // RIFF chunk size
        assertEquals(16, buf.getInt(16)) // PCM fmt chunk size
        assertEquals(1.toShort(), buf.getShort(20)) // PCM format
        assertEquals(1.toShort(), buf.getShort(22)) // mono
        assertEquals(16_000, buf.getInt(24)) // sample rate
        assertEquals(32_000, buf.getInt(28)) // byte rate
        assertEquals(2.toShort(), buf.getShort(32)) // block align
        assertEquals(16.toShort(), buf.getShort(34)) // bits per sample
        assertEquals(samples.size * 2, buf.getInt(40)) // data chunk size
        assertEquals(1000.toShort(), buf.getShort(46))
        assertEquals((-1000).toShort(), buf.getShort(48))
        assertEquals(Short.MAX_VALUE, buf.getShort(50))
    }
}
