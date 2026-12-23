package com.example.engine

/**
 * Pure-Kotlin `.srt` subtitle parser and short drama dialogue snippet parser.
 * Strips timestamps and inline styling tags, merges multi-line cues, detects speaker
 * labels (`민수:`, `[수진]`, `- 지호:`), and safely ignores malformed blocks.
 */
object SrtParser {

    data class DramaCue(
        val index: Int,
        val startMs: Long? = null,
        val endMs: Long? = null,
        val timestampLabel: String = "",
        val speaker: String? = null,
        val text: String
    )

    data class SrtParseResult(
        val cues: List<DramaCue>,
        val malformedBlocksSkipped: Int = 0
    )

    private val TIME_LINE_REGEX = Regex(
        """^\s*(\d{1,2}):([0-5]\d):([0-5]\d)[,.](\d{1,3})\s*-->\s*(\d{1,2}):([0-5]\d):([0-5]\d)[,.](\d{1,3}).*$"""
    )
    private val HTML_TAG_REGEX = Regex("""<[^>]+>""")
    private val ASS_TAG_REGEX = Regex("""\{[^}]+}""")
    private val SPEAKER_COLON_REGEX = Regex("""^[-–—]?\s*([가-힣A-Za-z0-9\s]{1,12})\s*[:：]\s*(.+)$""")
    private val SPEAKER_BRACKET_REGEX = Regex("""^\[([^]]{1,16})]\s*(.+)$""")
    private val SPEAKER_PAREN_REGEX = Regex("""^\(([^)]{1,16})\)\s*(.+)$""")

    fun parseSrt(rawSrt: String): SrtParseResult {
        if (rawSrt.isBlank()) return SrtParseResult(emptyList())

        val cleanInput = rawSrt
            .removePrefix("\uFEFF")
            .replace("\r\n", "\n")
            .replace("\r", "\n")
            .trim()

        val blocks = cleanInput.split(Regex("""\n{2,}"""))
        val cues = mutableListOf<DramaCue>()
        var malformed = 0
        var nextAutoIndex = 1

        for (rawBlock in blocks) {
            val lines = rawBlock.split("\n").map { it.trim() }.filter { it.isNotEmpty() }
            if (lines.isEmpty()) continue

            val timeIdx = lines.indexOfFirst { TIME_LINE_REGEX.matches(it) }
            if (timeIdx == -1) {
                malformed++
                continue
            }

            val timeMatch = TIME_LINE_REGEX.matchEntire(lines[timeIdx])
            if (timeMatch == null) {
                malformed++
                continue
            }

            val startMs = toMillis(
                timeMatch.groupValues[1],
                timeMatch.groupValues[2],
                timeMatch.groupValues[3],
                timeMatch.groupValues[4]
            )
            val endMs = toMillis(
                timeMatch.groupValues[5],
                timeMatch.groupValues[6],
                timeMatch.groupValues[7],
                timeMatch.groupValues[8]
            )
            if (startMs == null || endMs == null || endMs < startMs) {
                malformed++
                continue
            }

            val textLines = lines.drop(timeIdx + 1)
                .map { stripTags(it) }
                .filter { it.isNotEmpty() }

            if (textLines.isEmpty()) {
                malformed++
                continue
            }

            val explicitIndex = if (timeIdx > 0) lines[timeIdx - 1].toIntOrNull() else null
            val cueIndex = explicitIndex ?: nextAutoIndex
            nextAutoIndex = cueIndex + 1

            val joinedRaw = textLines.joinToString(" ").replace(Regex("\\s+"), " ").trim()
            val (speaker, cleanedText) = extractSpeaker(joinedRaw)

            cues.add(
                DramaCue(
                    index = cueIndex,
                    startMs = startMs,
                    endMs = endMs,
                    timestampLabel = formatClock(startMs),
                    speaker = speaker,
                    text = cleanedText
                )
            )
        }

        return SrtParseResult(cues = cues, malformedBlocksSkipped = malformed)
    }

    /**
     * Parses a pasted 2–10 line Korean drama dialogue snippet without timestamps.
     * Automatically extracts optional speaker names.
     */
    fun parseDialogueSnippet(rawText: String, maxLines: Int = 10): List<DramaCue> {
        if (rawText.isBlank()) return emptyList()
        return rawText
            .replace("\r\n", "\n")
            .replace("\r", "\n")
            .split("\n")
            .map { stripTags(it).trim() }
            .filter { it.isNotEmpty() }
            .take(maxLines)
            .mapIndexed { idx, line ->
                val (speaker, content) = extractSpeaker(line)
                DramaCue(
                    index = idx + 1,
                    startMs = null,
                    endMs = null,
                    timestampLabel = "",
                    speaker = speaker,
                    text = content
                )
            }
    }

    private fun extractSpeaker(line: String): Pair<String?, String> {
        SPEAKER_BRACKET_REGEX.matchEntire(line)?.let { m ->
            val sp = m.groupValues[1].trim()
            val body = m.groupValues[2].trim()
            if (body.isNotEmpty()) return sp to body
        }
        SPEAKER_COLON_REGEX.matchEntire(line)?.let { m ->
            val sp = m.groupValues[1].trim()
            val body = m.groupValues[2].trim()
            if (body.isNotEmpty()) return sp to body
        }
        SPEAKER_PAREN_REGEX.matchEntire(line)?.let { m ->
            val sp = m.groupValues[1].trim()
            val body = m.groupValues[2].trim()
            if (body.isNotEmpty()) return sp to body
        }
        return null to line.removePrefix("-").removePrefix("–").trim()
    }

    private fun stripTags(line: String): String =
        line.replace(HTML_TAG_REGEX, "")
            .replace(ASS_TAG_REGEX, "")
            .replace("&nbsp;", " ")
            .trim()

    private fun toMillis(h: String, m: String, s: String, ms: String): Long? {
        val hh = h.toLongOrNull() ?: return null
        val mm = m.toLongOrNull() ?: return null
        val ss = s.toLongOrNull() ?: return null
        val padded = ms.padEnd(3, '0').take(3)
        val millis = padded.toLongOrNull() ?: return null
        return ((hh * 3600L) + (mm * 60L) + ss) * 1_000L + millis
    }

    fun formatClock(ms: Long): String {
        val safe = ms.coerceAtLeast(0L)
        val totalSeconds = safe / 1_000L
        val hours = totalSeconds / 3600L
        val minutes = (totalSeconds % 3600L) / 60L
        val seconds = totalSeconds % 60L
        return if (hours > 0) "%d:%02d:%02d".format(hours, minutes, seconds)
        else "%02d:%02d".format(minutes, seconds)
    }
}
