package com.example.engine

/**
 * Pure-Kotlin `.lrc` synced lyric parser, formatter, and active-line matcher.
 * Supports `[mm:ss.xx]`, `[mm:ss.xxx]`, `[mm:ss]`, multiple tags per line,
 * metadata tags (`[ti:]`, `[ar:]`, `[offset:+/-ms]`), and skips malformed lines safely.
 */
object LrcParser {

    data class LrcLine(
        val timestampMs: Long,
        val text: String
    )

    data class LrcDocument(
        val title: String? = null,
        val artist: String? = null,
        val offsetMs: Long = 0L,
        val lines: List<LrcLine> = emptyList(),
        val malformedLinesSkipped: Int = 0
    )

    private val TIMESTAMP_REGEX = Regex("""\[(\d{1,3}):([0-5]?\d)(?:[.:](\d{1,3}))?]""")
    private val META_TAG_REGEX = Regex("""^\s*\[([a-zA-Z]+):(.*?)]\s*$""")

    fun parse(rawLrc: String): LrcDocument {
        if (rawLrc.isBlank()) return LrcDocument()

        var title: String? = null
        var artist: String? = null
        var offsetMs = 0L
        val parsedEntries = mutableListOf<LrcLine>()
        var malformed = 0

        val normalizedLines = rawLrc.replace("\r\n", "\n").replace("\r", "\n").split("\n")
        for (rawLine in normalizedLines) {
            val line = rawLine.trim()
            if (line.isEmpty()) continue

            val timestampMatches = TIMESTAMP_REGEX.findAll(line).toList()
            if (timestampMatches.isNotEmpty()) {
                val lyricText = line.replace(TIMESTAMP_REGEX, "").trim()
                if (lyricText.isEmpty()) continue

                var validCount = 0
                for (match in timestampMatches) {
                    val minutes = match.groupValues[1].toLongOrNull() ?: continue
                    val seconds = match.groupValues[2].toLongOrNull() ?: continue
                    val fracRaw = match.groupValues[3]
                    val millis = when (fracRaw.length) {
                        0 -> 0L
                        1 -> (fracRaw.toLongOrNull() ?: 0L) * 100L
                        2 -> (fracRaw.toLongOrNull() ?: 0L) * 10L
                        else -> fracRaw.take(3).toLongOrNull() ?: 0L
                    }
                    val totalMs = minutes * 60_000L + seconds * 1_000L + millis
                    parsedEntries.add(LrcLine(timestampMs = totalMs, text = lyricText))
                    validCount++
                }
                if (validCount == 0) malformed++
                continue
            }

            val metaMatch = META_TAG_REGEX.matchEntire(line)
            if (metaMatch != null) {
                val tag = metaMatch.groupValues[1].lowercase()
                val value = metaMatch.groupValues[2].trim()
                when (tag) {
                    "ti" -> if (value.isNotEmpty()) title = value
                    "ar" -> if (value.isNotEmpty()) artist = value
                    "offset" -> {
                        val parsedOffset = value.toLongOrNull()
                        if (parsedOffset != null) offsetMs = parsedOffset else malformed++
                    }
                    // Ignore other recognized metadata tags like al, by, re, ve, length
                    "al", "au", "by", "re", "ve", "length" -> Unit
                    else -> malformed++
                }
            } else {
                // Non-empty line without valid timestamp or metadata tag
                malformed++
            }
        }

        val adjusted = parsedEntries
            .map { it.copy(timestampMs = (it.timestampMs - offsetMs).coerceAtLeast(0L)) }
            .sortedBy { it.timestampMs }

        return LrcDocument(
            title = title,
            artist = artist,
            offsetMs = offsetMs,
            lines = adjusted,
            malformedLinesSkipped = malformed
        )
    }

    /** Formats timestamped lyric lines into standard `.lrc` format for local Room storage. */
    fun formatToLrc(lines: List<LrcLine>, title: String? = null, artist: String? = null): String {
        val sb = StringBuilder()
        if (!title.isNullOrBlank()) sb.appendLine("[ti:${title.trim()}]")
        if (!artist.isNullOrBlank()) sb.appendLine("[ar:${artist.trim()}]")
        lines.sortedBy { it.timestampMs }.forEach { line ->
            val cleanText = line.text.trim()
            if (cleanText.isNotEmpty()) {
                sb.appendLine("[${formatTimestamp(line.timestampMs)}]$cleanText")
            }
        }
        return sb.toString().trimEnd()
    }

    /** Formats milliseconds as `mm:ss.xx`. */
    fun formatTimestamp(ms: Long): String {
        val safe = ms.coerceAtLeast(0L)
        val minutes = safe / 60_000L
        val seconds = (safe % 60_000L) / 1_000L
        val centis = (safe % 1_000L) / 10L
        return "%02d:%02d.%02d".format(minutes, seconds, centis)
    }

    /** Returns the active line index for a given playback position, or -1 if before the first cue. */
    fun findActiveLineIndex(lines: List<LrcLine>, positionMs: Long): Int {
        if (lines.isEmpty()) return -1
        var active = -1
        for (i in lines.indices) {
            if (lines[i].timestampMs <= positionMs) {
                active = i
            } else {
                break
            }
        }
        return active
    }

    /** Splits pasted plain lyrics into clean non-empty lines for Tap-to-Sync. */
    fun splitPlainLyrics(rawLyrics: String): List<String> =
        rawLyrics
            .replace("\r\n", "\n")
            .replace("\r", "\n")
            .split("\n")
            .map { it.trim() }
            .filter { it.isNotEmpty() }
}
