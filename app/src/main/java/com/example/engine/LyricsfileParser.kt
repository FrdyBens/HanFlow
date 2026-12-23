package com.example.engine

/**
 * Pure-Kotlin 3-format LRCLIB lyric parser & serializer:
 * 1) Lyricsfile YAML (.yaml / .yml / `lyricsfile` field) — preserves metadata, plain text,
 *    start_ms, end_ms, overlapping vocals, and optional word-level timing (`words`).
 * 2) Synced LRC (.lrc) — delegates cleanly to [LrcParser].
 * 3) Unsynced / Plain Text (.txt / `plainLyrics`) — splits into non-empty lines with null timestamps.
 *
 * Intentionally avoids SnakeYAML/reflective deserializers for safety and zero dependency bloat.
 * NEVER strips English words inside Korean/original layers.
 */
object LyricsfileParser {

    enum class LyricFormat(val dbValue: String, val displayLabel: String) {
        LYRICSFILE_YAML("lyricsfile_yaml", "Lyricsfile YAML"),
        SYNCED_LRC("lrc", "Synced LRC"),
        PLAIN_TEXT("plain", "Plain Text")
    }

    data class WordTiming(
        val text: String,
        val startMs: Long,
        val endMs: Long? = null
    )

    data class TimedLyricLine(
        val index: Int,
        val text: String,
        val startMs: Long? = null,
        val endMs: Long? = null,
        val speaker: String? = null,
        val words: List<WordTiming> = emptyList()
    )

    data class ParsedLyricLayer(
        val format: LyricFormat,
        val title: String? = null,
        val artist: String? = null,
        val album: String? = null,
        val durationMs: Long? = null,
        val version: String? = null,
        val plainText: String? = null,
        val lines: List<TimedLyricLine>,
        val hasWordTiming: Boolean = false,
        val malformedSkipped: Int = 0
    ) {
        fun detectionBadge(): String {
            val base = when (format) {
                LyricFormat.LYRICSFILE_YAML ->
                    if (hasWordTiming) "Detected: Lyricsfile YAML (Word-Sync)"
                    else "Detected: Lyricsfile YAML"
                LyricFormat.SYNCED_LRC -> "Detected: Synced LRC"
                LyricFormat.PLAIN_TEXT -> "Detected: Plain / Unsynced Text"
            }
            return "$base — ${lines.size} ${if (lines.size == 1) "line" else "lines"}"
        }
    }

    private val LRC_LINE_START_REGEX = Regex("""^\s*\[\d{1,3}:[0-5]?\d(?:[.:]\d{1,3})?]""")
    private val YAML_VERSION_REGEX = Regex("""(?m)^\s*version\s*:""")
    private val YAML_LINES_OR_PLAIN_REGEX = Regex("""(?m)^\s*(lines|plain)\s*:""")

    /** Auto-detects format from raw pasted text or file contents. */
    fun detectFormat(rawContent: String): LyricFormat {
        val text = rawContent.removePrefix("\uFEFF").trim()
        if (text.isEmpty()) return LyricFormat.PLAIN_TEXT

        val hasYamlHeader = YAML_VERSION_REGEX.containsMatchIn(text) &&
            YAML_LINES_OR_PLAIN_REGEX.containsMatchIn(text)
        if (hasYamlHeader) return LyricFormat.LYRICSFILE_YAML

        val nonEmptyLines = text.replace("\r\n", "\n").replace("\r", "\n")
            .split("\n")
            .map { it.trim() }
            .filter { it.isNotEmpty() }
        val lrcMatches = nonEmptyLines.count { LRC_LINE_START_REGEX.containsMatchIn(it) }
        if (lrcMatches >= 1) return LyricFormat.SYNCED_LRC

        return LyricFormat.PLAIN_TEXT
    }

    /** Auto-detects format and parses into a unified [ParsedLyricLayer]. */
    fun parseAuto(rawContent: String, hintFormat: LyricFormat? = null): ParsedLyricLayer {
        val format = hintFormat ?: detectFormat(rawContent)
        return when (format) {
            LyricFormat.LYRICSFILE_YAML -> parseLyricsfileYaml(rawContent)
            LyricFormat.SYNCED_LRC -> parseSyncedLrc(rawContent)
            LyricFormat.PLAIN_TEXT -> parsePlainText(rawContent)
        }
    }

    fun parseSyncedLrc(rawLrc: String): ParsedLyricLayer {
        val doc = LrcParser.parse(rawLrc)
        val lines = doc.lines.mapIndexed { idx, line ->
            TimedLyricLine(
                index = idx,
                text = line.text,
                startMs = line.timestampMs,
                endMs = doc.lines.getOrNull(idx + 1)?.timestampMs
                    ?.takeIf { it > line.timestampMs }
            )
        }
        return ParsedLyricLayer(
            format = LyricFormat.SYNCED_LRC,
            title = doc.title,
            artist = doc.artist,
            lines = lines,
            hasWordTiming = false,
            malformedSkipped = doc.malformedLinesSkipped
        )
    }

    fun parsePlainText(rawText: String): ParsedLyricLayer {
        val split = LrcParser.splitPlainLyrics(rawText)
        return ParsedLyricLayer(
            format = LyricFormat.PLAIN_TEXT,
            plainText = split.joinToString("\n"),
            lines = split.mapIndexed { idx, text -> TimedLyricLine(index = idx, text = text, startMs = null) }
        )
    }

    /**
     * Parses LRCLIB Lyricsfile YAML format:
     * ```yaml
     * version: 1
     * metadata:
     *   title: ...
     *   artist: ...
     *   duration_ms: 195000
     * plain: |
     *   ...
     * lines:
     *   - text: "안녕하세요 hello"
     *     start_ms: 1200
     *     end_ms: 4200
     *     speaker: "A"
     *     words:
     *       - text: "안녕하세요"
     *         start_ms: 1200
     *         end_ms: 2500
     * ```
     */
    fun parseLyricsfileYaml(rawYaml: String): ParsedLyricLayer {
        val rows = rawYaml.removePrefix("\uFEFF")
            .replace("\r\n", "\n")
            .replace("\r", "\n")
            .split("\n")

        var version: String? = null
        var title: String? = null
        var artist: String? = null
        var album: String? = null
        var durationMs: Long? = null
        val plainBuffer = mutableListOf<String>()

        var section = ""
        var plainBlockIndent = -1
        var inWordsList = false
        var wordsBaseIndent = -1
        var linesBaseIndent = -1
        var malformed = 0

        class MutableLine(
            var text: String = "",
            var startMs: Long? = null,
            var endMs: Long? = null,
            var speaker: String? = null,
            val words: MutableList<MutableWord> = mutableListOf()
        ) : MutableLineRef {
            override fun onText(value: String) { text = value }
            override fun onStart(value: Long?) { startMs = value }
            override fun onEnd(value: Long?) { endMs = value }
            override fun onSpeaker(value: String) { speaker = value }
        }

        val collectedLines = mutableListOf<MutableLine>()
        var currentLine: MutableLine? = null
        var currentWord: MutableWord? = null

        fun flushWord() {
            val w = currentWord ?: return
            if (w.text.isNotEmpty() || w.startMs != null) {
                currentLine?.words?.add(w)
            }
            currentWord = null
        }

        fun flushLine() {
            flushWord()
            val l = currentLine ?: return
            if (l.text.isNotBlank() || l.words.isNotEmpty()) {
                if (l.text.isBlank()) {
                    l.text = l.words.joinToString(" ") { it.text }.trim()
                }
                collectedLines.add(l)
            }
            currentLine = null
            inWordsList = false
        }

        for (rawRow in rows) {
            if (rawRow.trim().isEmpty() || rawRow.trimStart().startsWith("#")) continue
            val indent = rawRow.takeWhile { it == ' ' }.length
            val trimmed = rawRow.trim()

            // Handle multiline `plain: |` block
            if (section == "plain_block") {
                if (indent > plainBlockIndent || (plainBlockIndent == -1 && indent > 0)) {
                    if (plainBlockIndent == -1) plainBlockIndent = indent
                    plainBuffer.add(rawRow.drop(plainBlockIndent.coerceAtMost(indent)).trimEnd())
                    continue
                } else {
                    section = ""
                    plainBlockIndent = -1
                }
            }

            // Top-level keys
            if (indent == 0 && !trimmed.startsWith("-")) {
                val (k, v) = splitKeyValue(trimmed) ?: run { malformed++; continue }
                when (k.lowercase()) {
                    "version" -> {
                        flushLine()
                        version = unquote(v)
                        section = ""
                    }
                    "metadata" -> {
                        flushLine()
                        section = "metadata"
                    }
                    "plain" -> {
                        flushLine()
                        if (v == "|" || v == ">" || v == "|-" || v == ">-") {
                            section = "plain_block"
                            plainBlockIndent = -1
                        } else if (v.isNotBlank()) {
                            plainBuffer.add(unquote(v))
                            section = ""
                        }
                    }
                    "lines" -> {
                        flushLine()
                        section = "lines"
                        linesBaseIndent = -1
                    }
                    else -> section = ""
                }
                continue
            }

            when (section) {
                "metadata" -> {
                    val (k, v) = splitKeyValue(trimmed) ?: continue
                    when (k.lowercase()) {
                        "title" -> title = unquote(v).takeIf { it.isNotBlank() }
                        "artist" -> artist = unquote(v).takeIf { it.isNotBlank() }
                        "album" -> album = unquote(v).takeIf { it.isNotBlank() }
                        "duration_ms" -> durationMs = parseLongFlexible(v)
                        "duration" -> durationMs = parseLongFlexible(v)?.let { if (it < 10_000L) it * 1000L else it }
                    }
                }
                "lines" -> {
                    if (trimmed.startsWith("-")) {
                        val afterDash = trimmed.removePrefix("-").trim()
                        if (inWordsList && indent > linesBaseIndent && currentLine != null &&
                            (afterDash.startsWith("text:") || afterDash.startsWith("start_ms:") || afterDash.startsWith("word:"))
                        ) {
                            if (wordsBaseIndent == -1) wordsBaseIndent = indent
                            if (indent >= wordsBaseIndent) {
                                flushWord()
                                val w = MutableWord()
                                if (afterDash.isNotEmpty()) applyWordKv(w, afterDash)
                                currentWord = w
                                continue
                            }
                        }
                        // New line item
                        flushLine()
                        if (linesBaseIndent == -1) linesBaseIndent = indent
                        val newLine = MutableLine()
                        if (afterDash.isNotEmpty()) {
                            applyLineKv(newLine, afterDash)
                        }
                        currentLine = newLine
                        continue
                    }

                    val (k, v) = splitKeyValue(trimmed) ?: continue
                    if (k.equals("words", ignoreCase = true) && v.isEmpty()) {
                        inWordsList = true
                        wordsBaseIndent = -1
                        continue
                    }
                    if (inWordsList && currentWord != null) {
                        applyWordKv(currentWord!!, trimmed)
                    } else if (currentLine != null) {
                        applyLineKv(currentLine!!, trimmed)
                    }
                }
            }
        }
        flushLine()

        val finalLines = if (collectedLines.isNotEmpty()) {
            collectedLines.mapIndexed { idx, ml ->
                TimedLyricLine(
                    index = idx,
                    text = ml.text,
                    startMs = ml.startMs,
                    endMs = ml.endMs,
                    speaker = ml.speaker,
                    words = ml.words.mapNotNull { mw ->
                        mw.startMs?.let { s -> WordTiming(mw.text, s, mw.endMs) }
                    }
                )
            }
        } else {
            // Fallback to `plain` section if `lines` was empty
            LrcParser.splitPlainLyrics(plainBuffer.joinToString("\n"))
                .mapIndexed { idx, text -> TimedLyricLine(index = idx, text = text, startMs = null) }
        }

        val hasWordTiming = finalLines.any { it.words.isNotEmpty() }
        return ParsedLyricLayer(
            format = LyricFormat.LYRICSFILE_YAML,
            title = title,
            artist = artist,
            album = album,
            durationMs = durationMs,
            version = version ?: "1",
            plainText = plainBuffer.joinToString("\n").takeIf { it.isNotBlank() },
            lines = finalLines,
            hasWordTiming = hasWordTiming,
            malformedSkipped = malformed
        )
    }

    /**
     * Returns all currently active line indices at [effectivePositionMs].
     * Supports overlapping vocals (multiple lines whose `[startMs, endMs]` overlap).
     */
    fun findActiveLineIndices(lines: List<TimedLyricLine>, effectivePositionMs: Long): Set<Int> {
        val timed = lines.withIndex().filter { it.value.startMs != null }
        if (timed.isEmpty()) return emptySet()

        val explicitMatches = timed.filter { (_, line) ->
            val start = line.startMs!!
            val end = line.endMs
            end != null && end > start && effectivePositionMs in start..end
        }.map { it.index }.toSet()

        if (explicitMatches.isNotEmpty()) return explicitMatches

        // Fallback to standard latest started line
        var bestIdx = -1
        var bestStart = -1L
        for ((idx, line) in timed) {
            val s = line.startMs!!
            if (s <= effectivePositionMs && s >= bestStart) {
                bestStart = s
                bestIdx = idx
            }
        }
        return if (bestIdx >= 0) setOf(bestIdx) else emptySet()
    }

    /** Returns the active word index within a word-synced line at [effectivePositionMs], or -1. */
    fun findActiveWordIndex(words: List<WordTiming>, effectivePositionMs: Long): Int {
        if (words.isEmpty()) return -1
        for (i in words.indices) {
            val w = words[i]
            val end = w.endMs ?: words.getOrNull(i + 1)?.startMs ?: (w.startMs + 800L)
            if (effectivePositionMs in w.startMs..end) return i
        }
        return -1
    }

    /** Serializes an edited [ParsedLyricLayer] back to YAML or LRC cleanly without losing end_ms/words. */
    fun serialize(layer: ParsedLyricLayer): String {
        val hasEndOrWords = layer.lines.any { it.endMs != null || it.words.isNotEmpty() || !it.speaker.isNullOrBlank() }
        return when {
            layer.format == LyricFormat.LYRICSFILE_YAML || hasEndOrWords -> serializeYaml(layer)
            layer.lines.any { it.startMs != null } -> {
                val lrcLines = layer.lines.mapNotNull { l ->
                    l.startMs?.let { LrcParser.LrcLine(it, l.text) }
                }
                LrcParser.formatToLrc(lrcLines, layer.title, layer.artist)
            }
            else -> layer.lines.joinToString("\n") { it.text }
        }
    }

    private fun serializeYaml(layer: ParsedLyricLayer): String = buildString {
        appendLine("version: ${layer.version ?: "1"}")
        if (!layer.title.isNullOrBlank() || !layer.artist.isNullOrBlank() || layer.durationMs != null) {
            appendLine("metadata:")
            layer.title?.takeIf { it.isNotBlank() }?.let { appendLine("  title: \"${escapeYaml(it)}\"") }
            layer.artist?.takeIf { it.isNotBlank() }?.let { appendLine("  artist: \"${escapeYaml(it)}\"") }
            layer.durationMs?.let { appendLine("  duration_ms: $it") }
        }
        appendLine("lines:")
        layer.lines.forEach { line ->
            appendLine("  - text: \"${escapeYaml(line.text)}\"")
            line.startMs?.let { appendLine("    start_ms: $it") }
            line.endMs?.let { appendLine("    end_ms: $it") }
            line.speaker?.takeIf { it.isNotBlank() }?.let { appendLine("    speaker: \"${escapeYaml(it)}\"") }
            if (line.words.isNotEmpty()) {
                appendLine("    words:")
                line.words.forEach { w ->
                    appendLine("      - text: \"${escapeYaml(w.text)}\"")
                    appendLine("        start_ms: ${w.startMs}")
                    w.endMs?.let { appendLine("        end_ms: $it") }
                }
            }
        }
    }.trimEnd()

    private class MutableWord(
        var text: String = "",
        var startMs: Long? = null,
        var endMs: Long? = null
    )

    private fun applyWordKv(target: MutableWord, pairLine: String) {
        val (k, v) = splitKeyValue(pairLine) ?: return
        when (k.lowercase()) {
            "text", "word" -> target.text = unquote(v)
            "start_ms", "start" -> target.startMs = parseLongFlexible(v)
            "end_ms", "end" -> target.endMs = parseLongFlexible(v)
        }
    }

    private fun applyLineKv(target: MutableLineRef, pairLine: String) {
        val (k, v) = splitKeyValue(pairLine) ?: return
        when (k.lowercase()) {
            "text" -> target.onText(unquote(v))
            "start_ms", "start" -> target.onStart(parseLongFlexible(v))
            "end_ms", "end" -> target.onEnd(parseLongFlexible(v))
            "speaker" -> target.onSpeaker(unquote(v))
        }
    }

    private interface MutableLineRef {
        fun onText(value: String)
        fun onStart(value: Long?)
        fun onEnd(value: Long?)
        fun onSpeaker(value: String)
    }

    private fun parseLongFlexible(raw: String): Long? =
        unquote(raw).trim().toDoubleOrNull()?.toLong()

    private fun splitKeyValue(line: String): Pair<String, String>? {
        val idx = line.indexOf(':')
        if (idx <= 0) return null
        val key = line.substring(0, idx).trim()
        val value = line.substring(idx + 1).trim()
        return key to value
    }

    private fun unquote(value: String): String {
        val t = value.trim()
        if ((t.startsWith("\"") && t.endsWith("\"")) || (t.startsWith("'") && t.endsWith("'"))) {
            if (t.length >= 2) {
                return t.substring(1, t.length - 1)
                    .replace("\\\"", "\"")
                    .replace("\\\\", "\\")
            }
        }
        return t
    }

    private fun escapeYaml(value: String): String =
        value.replace("\\", "\\\\").replace("\"", "\\\"")
}
