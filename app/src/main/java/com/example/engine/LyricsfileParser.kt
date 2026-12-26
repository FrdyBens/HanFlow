package com.example.engine

/**
 * Pure-Kotlin 3-format lyric parser, normalizer & serializer:
 * 1) YAML-Synced Lyricsfile (.yaml / .yml / `lyricsfile` field) — preserves metadata
 *    (`title`, `artist`, `album`, `duration_ms`, `instrumental`), `lines[]` (`text`, `start_ms`,
 *    `end_ms`, `speaker`, optional `words`), and optional `plain` block scalar.
 * 2) Synced LRC (.lrc) — delegates cleanly to [LrcParser].
 * 3) Unsynced / Plain Text (.txt / `plainLyrics`) — splits into non-empty lines with null timestamps.
 *
 * Intentionally avoids SnakeYAML/reflective deserializers for safety and zero dependency bloat.
 * NEVER strips English words inside Korean/original layers.
 * NEVER silently mangles corrupted characters — encoding repair is opt-in via [ParseOptions].
 */
object LyricsfileParser {

    enum class LyricFormat(val dbValue: String, val displayLabel: String) {
        LYRICSFILE_YAML("lyricsfile_yaml", "YAML Synced"),
        SYNCED_LRC("lrc", "Synced LRC"),
        PLAIN_TEXT("plain", "Plain Text")
    }

    data class ParseOptions(
        val extractSpeakerTags: Boolean = true,
        val repairEncoding: Boolean = false,
        val stripPromoLines: Boolean = false,
        val preserveInstrumentalSpans: Boolean = true,
        val ignoredPatterns: List<String> = emptyList()
    )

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
        val words: List<WordTiming> = emptyList(),
        val isInstrumental: Boolean = false,
        val isPromoOrNoise: Boolean = false,
        val isIgnored: Boolean = false
    ) {
        val isRestMarker: Boolean get() = isInstrumental || text.isBlank()
    }

    data class ParsedLyricLayer(
        val format: LyricFormat,
        val title: String? = null,
        val artist: String? = null,
        val album: String? = null,
        val durationMs: Long? = null,
        val instrumental: Boolean = false,
        val version: String? = null,
        val plainText: String? = null,
        val lines: List<TimedLyricLine>,
        val hasWordTiming: Boolean = false,
        val malformedSkipped: Int = 0,
        val detectedSpeakers: List<String> = emptyList(),
        val hasCorruptedEncoding: Boolean = false,
        val promoLinesDetected: Int = 0,
        val ignoredLinesSkipped: Int = 0
    ) {
        /** Returns singable lyric lines for compact study/flashcard views (hides rests, promos, ignored). */
        fun compactStudyLines(): List<TimedLyricLine> =
            lines.filter { !it.isInstrumental && !it.isPromoOrNoise && !it.isIgnored && it.text.isNotBlank() }

        fun detectionBadge(): String {
            val base = when (format) {
                LyricFormat.LYRICSFILE_YAML ->
                    if (hasWordTiming) "YAML Synced (Word-Sync)"
                    else "YAML Synced"
                LyricFormat.SYNCED_LRC -> "Synced LRC"
                LyricFormat.PLAIN_TEXT -> "Plain Text"
            }
            val extras = buildList {
                if (detectedSpeakers.isNotEmpty()) add("${detectedSpeakers.size} speakers")
                if (promoLinesDetected > 0) add("$promoLinesDetected promo")
                if (hasCorruptedEncoding) add("encoding warning")
            }
            val suffix = if (extras.isNotEmpty()) " • ${extras.joinToString(" • ")}" else ""
            return "$base — ${lines.size} ${if (lines.size == 1) "line" else "lines"}$suffix"
        }
    }

    private val LRC_LINE_START_REGEX = Regex("""^\s*\[\d{1,3}:[0-5]?\d(?:[.:]\d{1,3})?]""")
    private val YAML_VERSION_REGEX = Regex("""(?m)^\s*version\s*:""")
    private val YAML_LINES_OR_PLAIN_REGEX = Regex("""(?m)^\s*(lines|plain)\s*:""")
    private val LEADING_SPEAKER_TAG_REGEX = Regex("""^\s*\{([^{}\r\n]{1,40})\}\s*(.*)$""")
    private val PROMO_LINE_REGEX = Regex(
        """(?i)(<\s*follow\s+us\b|https?://|www\.[a-z0-9-]+\.[a-z]{2,}|\.wordpress\.com|\bblogspot\.com\b|\bsynced\s+by\b|\blyrics\s+by\b|\bsubtitles?\s+by\b|^<\s*[^>]*\.[a-z]{2,}[^>]*>$)"""
    )
    private val CORRUPTED_ENCODING_REGEX = Regex(
        """(\uFFFD|\bRos\?(?!\w)|\b(?:won|don|can|didn|isn|aren|wasn|weren|shouldn|wouldn|couldn|doesn|hasn|haven|hadn)\?t\b|\bI\?m\b|\b(?:it|that|what|he|she|there|here|who)\?s\b|\b(?:you|we|they)\?(?:re|ve|ll|d)\b)"""
    )
    private val ENCODING_REPAIR_RULES: List<Pair<Regex, String>> = listOf(
        Regex("""\bRos\?(?!\w)""") to "Rosé",
        Regex("""\b(won|don|can|didn|isn|aren|wasn|weren|shouldn|wouldn|couldn|doesn|hasn|haven|hadn)\?t\b""", RegexOption.IGNORE_CASE) to "$1't",
        Regex("""\b(I)\?m\b""") to "$1'm",
        Regex("""\b(it|that|what|he|she|there|here|who)\?s\b""", RegexOption.IGNORE_CASE) to "$1's",
        Regex("""\b(you|we|they)\?(re|ve|ll|d)\b""", RegexOption.IGNORE_CASE) to "$1'$2"
    )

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
    fun parseAuto(
        rawContent: String,
        hintFormat: LyricFormat? = null,
        options: ParseOptions = ParseOptions()
    ): ParsedLyricLayer {
        val format = hintFormat ?: detectFormat(rawContent)
        return when (format) {
            LyricFormat.LYRICSFILE_YAML -> parseLyricsfileYaml(rawContent, options)
            LyricFormat.SYNCED_LRC -> parseSyncedLrc(rawContent, options)
            LyricFormat.PLAIN_TEXT -> parsePlainText(rawContent, options)
        }
    }

    fun isPromoOrNoiseLine(text: String): Boolean {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return false
        return PROMO_LINE_REGEX.containsMatchIn(trimmed)
    }

    fun hasCorruptedEncoding(text: String): Boolean =
        CORRUPTED_ENCODING_REGEX.containsMatchIn(text)

    fun repairCorruptedEncoding(text: String): String {
        var out = text
        ENCODING_REPAIR_RULES.forEach { (regex, replacement) ->
            out = regex.replace(out, replacement)
        }
        return out
    }

    /** Extracts a leading `{Speaker}` tag from [rawText], returning `(speaker, cleanedText)`. */
    fun extractSpeakerTag(rawText: String): Pair<String?, String> {
        val match = LEADING_SPEAKER_TAG_REGEX.matchEntire(rawText) ?: return null to rawText
        val speaker = match.groupValues[1].trim().takeIf { it.isNotEmpty() }
        val rest = match.groupValues[2].trim()
        return speaker to rest
    }

    /** Parses a comma- or newline-separated ignore-pattern list cleanly. */
    fun parseIgnoredPatterns(raw: String): List<String> =
        raw.split('\n', ',')
            .map { it.trim() }
            .filter { it.isNotEmpty() }

    private fun matchesIgnoredPattern(text: String, patterns: List<String>): Boolean {
        if (patterns.isEmpty() || text.isBlank()) return false
        return patterns.any { pat ->
            if (pat.startsWith("/") && pat.endsWith("/") && pat.length > 2) {
                runCatching {
                    Regex(pat.substring(1, pat.length - 1), RegexOption.IGNORE_CASE).containsMatchIn(text)
                }.getOrDefault(false)
            } else {
                text.contains(pat, ignoreCase = true)
            }
        }
    }

    fun parseSyncedLrc(
        rawLrc: String,
        options: ParseOptions = ParseOptions()
    ): ParsedLyricLayer {
        val doc = LrcParser.parse(rawLrc)
        var promoCount = 0
        var ignoredCount = 0
        var foundCorrupt = false
        val speakers = LinkedHashSet<String>()
        val result = mutableListOf<TimedLyricLine>()
        doc.lines.forEachIndexed { idx, line ->
            val rawText = line.text
            if (hasCorruptedEncoding(rawText)) foundCorrupt = true
            val isPromo = isPromoOrNoiseLine(rawText)
            if (isPromo) promoCount++
            if (isPromo && options.stripPromoLines) return@forEachIndexed
            val isIgnored = matchesIgnoredPattern(rawText, options.ignoredPatterns)
            if (isIgnored) {
                ignoredCount++
                return@forEachIndexed
            }
            val (rawSpeaker, bodyRaw) = if (options.extractSpeakerTags) extractSpeakerTag(rawText) else null to rawText
            val speaker = if (options.repairEncoding && rawSpeaker != null) repairCorruptedEncoding(rawSpeaker) else rawSpeaker
            val text = if (options.repairEncoding) repairCorruptedEncoding(bodyRaw) else bodyRaw
            if (!speaker.isNullOrBlank()) speakers.add(speaker)
            result.add(
                TimedLyricLine(
                    index = result.size,
                    text = text,
                    startMs = line.timestampMs,
                    endMs = doc.lines.getOrNull(idx + 1)?.timestampMs?.takeIf { it > line.timestampMs },
                    speaker = speaker,
                    isPromoOrNoise = isPromo
                )
            )
        }
        return ParsedLyricLayer(
            format = LyricFormat.SYNCED_LRC,
            title = doc.title,
            artist = doc.artist,
            lines = result,
            hasWordTiming = false,
            malformedSkipped = doc.malformedLinesSkipped,
            detectedSpeakers = speakers.toList(),
            hasCorruptedEncoding = foundCorrupt,
            promoLinesDetected = promoCount,
            ignoredLinesSkipped = ignoredCount
        )
    }

    fun parsePlainText(
        rawText: String,
        options: ParseOptions = ParseOptions()
    ): ParsedLyricLayer {
        val split = LrcParser.splitPlainLyrics(rawText)
        var promoCount = 0
        var ignoredCount = 0
        var foundCorrupt = false
        val speakers = LinkedHashSet<String>()
        val result = mutableListOf<TimedLyricLine>()
        split.forEach { rawLine ->
            if (hasCorruptedEncoding(rawLine)) foundCorrupt = true
            val isPromo = isPromoOrNoiseLine(rawLine)
            if (isPromo) promoCount++
            if (isPromo && options.stripPromoLines) return@forEach
            val isIgnored = matchesIgnoredPattern(rawLine, options.ignoredPatterns)
            if (isIgnored) {
                ignoredCount++
                return@forEach
            }
            val (rawSpeaker, bodyRaw) = if (options.extractSpeakerTags) extractSpeakerTag(rawLine) else null to rawLine
            val speaker = if (options.repairEncoding && rawSpeaker != null) repairCorruptedEncoding(rawSpeaker) else rawSpeaker
            val text = if (options.repairEncoding) repairCorruptedEncoding(bodyRaw) else bodyRaw
            if (!speaker.isNullOrBlank()) speakers.add(speaker)
            result.add(
                TimedLyricLine(
                    index = result.size,
                    text = text,
                    startMs = null,
                    speaker = speaker,
                    isPromoOrNoise = isPromo
                )
            )
        }
        return ParsedLyricLayer(
            format = LyricFormat.PLAIN_TEXT,
            plainText = result.joinToString("\n") { it.text },
            lines = result,
            detectedSpeakers = speakers.toList(),
            hasCorruptedEncoding = foundCorrupt,
            promoLinesDetected = promoCount,
            ignoredLinesSkipped = ignoredCount
        )
    }

    /**
     * Parses YAML-synced lyrics documents cleanly without external reflection libraries.
     * Supports `version`, `metadata` (`title`, `artist`, `album`, `duration_ms`, `instrumental`),
     * `lines[]` (`text`, `start_ms`, `end_ms`, `speaker`, `words[]`), and optional `plain: |-`.
     */
    fun parseLyricsfileYaml(
        rawYaml: String,
        options: ParseOptions = ParseOptions()
    ): ParsedLyricLayer {
        val rows = rawYaml.removePrefix("\uFEFF")
            .replace("\r\n", "\n")
            .replace("\r", "\n")
            .split("\n")

        var version: String? = null
        var title: String? = null
        var artist: String? = null
        var album: String? = null
        var durationMs: Long? = null
        var instrumentalMeta = false
        val plainBuffer = mutableListOf<String>()

        var section = ""
        var plainBlockIndent = -1
        var inWordsList = false
        var wordsBaseIndent = -1
        var linesBaseIndent = -1
        var malformed = 0
        var promoCount = 0
        var ignoredCount = 0
        var foundCorrupt = false
        val speakers = LinkedHashSet<String>()

        class MutableLine(
            var text: String = "",
            var hasExplicitText: Boolean = false,
            var startMs: Long? = null,
            var endMs: Long? = null,
            var speaker: String? = null,
            var badTimestamp: Boolean = false,
            val words: MutableList<MutableWord> = mutableListOf()
        ) : MutableLineRef {
            override fun onText(value: String) {
                text = value
                hasExplicitText = true
            }
            override fun onStart(value: Long?) {
                if (value != null && value < 0L) badTimestamp = true else startMs = value
            }
            override fun onEnd(value: Long?) {
                if (value != null && value < 0L) badTimestamp = true else endMs = value
            }
            override fun onSpeaker(value: String) { speaker = value }
        }

        val collectedLines = mutableListOf<MutableLine>()
        var currentLine: MutableLine? = null
        var currentWord: MutableWord? = null

        fun flushWord() {
            val w = currentWord ?: return
            val validStart = w.startMs != null && w.startMs!! >= 0L
            val validEnd = w.endMs == null || (w.endMs!! >= 0L && (w.startMs == null || w.endMs!! >= w.startMs!!))
            if (validStart && validEnd && (w.text.isNotEmpty() || w.startMs != null)) {
                currentLine?.words?.add(w)
            } else {
                malformed++
            }
            currentWord = null
        }

        fun flushLine() {
            flushWord()
            val l = currentLine ?: return
            currentLine = null
            inWordsList = false

            if (l.badTimestamp) {
                malformed++
                return
            }
            val start = l.startMs
            val end = l.endMs
            if (start != null && end != null && end < start) {
                malformed++
                return
            }

            if (l.text.isBlank() && l.words.isNotEmpty()) {
                l.text = l.words.joinToString(" ") { it.text }.trim()
            }

            val isBlankSpan = l.text.isBlank() && l.words.isEmpty() && l.hasExplicitText && (start != null || end != null)
            if (!isBlankSpan && l.text.isBlank() && l.words.isEmpty()) {
                return
            }

            if (isBlankSpan && !options.preserveInstrumentalSpans) {
                return
            }

            if (hasCorruptedEncoding(l.text) || (l.speaker != null && hasCorruptedEncoding(l.speaker!!))) {
                foundCorrupt = true
            }

            val isPromo = !isBlankSpan && isPromoOrNoiseLine(l.text)
            if (isPromo) promoCount++
            if (isPromo && options.stripPromoLines) {
                return
            }

            val isIgnored = !isBlankSpan && matchesIgnoredPattern(l.text, options.ignoredPatterns)
            if (isIgnored) {
                ignoredCount++
                return
            }

            var extractedSpeaker = l.speaker?.trim()?.takeIf { it.isNotEmpty() }
            var bodyText = l.text
            if (!isBlankSpan && options.extractSpeakerTags && extractedSpeaker == null) {
                val (tag, rest) = extractSpeakerTag(bodyText)
                if (tag != null) {
                    extractedSpeaker = tag
                    bodyText = rest
                }
            }
            if (options.repairEncoding) {
                bodyText = repairCorruptedEncoding(bodyText)
                extractedSpeaker = extractedSpeaker?.let { repairCorruptedEncoding(it) }
            }
            if (!extractedSpeaker.isNullOrBlank()) {
                speakers.add(extractedSpeaker)
            }

            l.text = bodyText
            l.speaker = extractedSpeaker
            collectedLines.add(l)
        }

        for (rawRow in rows) {
            if (section == "plain_block") {
                val indent = rawRow.takeWhile { it == ' ' }.length
                if (rawRow.trim().isEmpty()) {
                    plainBuffer.add("")
                    continue
                }
                if ((plainBlockIndent == -1 && indent > 0) || (plainBlockIndent != -1 && indent >= plainBlockIndent)) {
                    if (plainBlockIndent == -1) plainBlockIndent = indent
                    plainBuffer.add(rawRow.drop(plainBlockIndent.coerceAtMost(indent)).trimEnd())
                    continue
                } else {
                    section = ""
                    plainBlockIndent = -1
                }
            }

            if (rawRow.trim().isEmpty() || rawRow.trimStart().startsWith("#")) continue
            val indent = rawRow.takeWhile { it == ' ' }.length
            val trimmed = rawRow.trim()

            // Top-level keys (not list items under `lines:`)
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
                        "duration_ms" -> durationMs = parseLongFlexible(v)?.takeIf { it >= 0L }
                        "duration" -> durationMs = parseLongFlexible(v)?.takeIf { it >= 0L }?.let { if (it < 10_000L) it * 1000L else it }
                        "instrumental" -> instrumentalMeta = unquote(v).equals("true", ignoreCase = true)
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

                    val (k, v) = splitKeyValue(trimmed) ?: run { malformed++; continue }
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

        val rawPlain = plainBuffer.joinToString("\n").trimEnd()
        if (rawPlain.isNotBlank() && hasCorruptedEncoding(rawPlain)) {
            foundCorrupt = true
        }
        val finalPlain = if (options.repairEncoding && rawPlain.isNotBlank()) {
            repairCorruptedEncoding(rawPlain)
        } else {
            rawPlain
        }

        val finalLines = if (collectedLines.isNotEmpty()) {
            collectedLines.mapIndexed { idx, ml ->
                val isInst = ml.text.isBlank() && ml.words.isEmpty()
                val isPromo = !isInst && isPromoOrNoiseLine(ml.text)
                TimedLyricLine(
                    index = idx,
                    text = ml.text,
                    startMs = ml.startMs,
                    endMs = ml.endMs,
                    speaker = ml.speaker,
                    words = ml.words.mapNotNull { mw ->
                        mw.startMs?.let { s ->
                            val wText = if (options.repairEncoding) repairCorruptedEncoding(mw.text) else mw.text
                            WordTiming(wText, s, mw.endMs)
                        }
                    },
                    isInstrumental = isInst,
                    isPromoOrNoise = isPromo
                )
            }
        } else if (finalPlain.isNotBlank()) {
            // Graceful fallback to `plain` section if `lines` was empty/malformed
            LrcParser.splitPlainLyrics(finalPlain).mapNotNull { rawLine ->
                val isPromo = isPromoOrNoiseLine(rawLine)
                if (isPromo) promoCount++
                if (isPromo && options.stripPromoLines) return@mapNotNull null
                if (matchesIgnoredPattern(rawLine, options.ignoredPatterns)) {
                    ignoredCount++
                    return@mapNotNull null
                }
                val (spk, body) = if (options.extractSpeakerTags) extractSpeakerTag(rawLine) else null to rawLine
                if (!spk.isNullOrBlank()) speakers.add(spk)
                TimedLyricLine(
                    index = 0,
                    text = body,
                    startMs = null,
                    speaker = spk,
                    isPromoOrNoise = isPromo
                )
            }.mapIndexed { i, item -> item.copy(index = i) }
        } else {
            emptyList()
        }

        val hasWordTiming = finalLines.any { it.words.isNotEmpty() }
        return ParsedLyricLayer(
            format = LyricFormat.LYRICSFILE_YAML,
            title = title,
            artist = artist,
            album = album,
            durationMs = durationMs,
            instrumental = instrumentalMeta,
            version = version ?: "1.0",
            plainText = finalPlain.takeIf { it.isNotBlank() },
            lines = finalLines,
            hasWordTiming = hasWordTiming,
            malformedSkipped = malformed,
            detectedSpeakers = speakers.toList(),
            hasCorruptedEncoding = foundCorrupt,
            promoLinesDetected = promoCount,
            ignoredLinesSkipped = ignoredCount
        )
    }

    /**
     * Returns all currently active line indices at [effectivePositionMs].
     * Supports overlapping vocals and instrumental rest spans.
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

    /** Serializes an edited [ParsedLyricLayer] back to YAML or LRC cleanly without losing metadata/speakers/rest spans. */
    fun serialize(layer: ParsedLyricLayer): String {
        val needsYaml = layer.format == LyricFormat.LYRICSFILE_YAML ||
            layer.lines.any { it.endMs != null || it.words.isNotEmpty() || !it.speaker.isNullOrBlank() || it.isInstrumental }
        return when {
            needsYaml -> serializeYaml(layer)
            layer.lines.any { it.startMs != null } -> {
                val lrcLines = layer.lines.mapNotNull { l ->
                    l.startMs?.let { LrcParser.LrcLine(it, l.text) }
                }
                LrcParser.formatToLrc(lrcLines, layer.title, layer.artist)
            }
            else -> layer.lines.joinToString("\n") { it.text }
        }
    }

    fun serializeYaml(layer: ParsedLyricLayer): String = buildString {
        appendLine("version: '${layer.version ?: "1.0"}'")
        if (!layer.title.isNullOrBlank() || !layer.artist.isNullOrBlank() || !layer.album.isNullOrBlank() || layer.durationMs != null || layer.instrumental) {
            appendLine("metadata:")
            layer.title?.takeIf { it.isNotBlank() }?.let { appendLine("  title: ${yamlQuoteIfNeeded(it)}") }
            layer.artist?.takeIf { it.isNotBlank() }?.let { appendLine("  artist: ${yamlQuoteIfNeeded(it)}") }
            layer.album?.takeIf { it.isNotBlank() }?.let { appendLine("  album: ${yamlQuoteIfNeeded(it)}") }
            layer.durationMs?.let { appendLine("  duration_ms: $it") }
            appendLine("  instrumental: ${layer.instrumental}")
        }
        appendLine("lines:")
        layer.lines.forEach { line ->
            val outText = if (line.isInstrumental || line.text.isBlank()) {
                "''"
            } else {
                val prefixed = if (!line.speaker.isNullOrBlank()) "{${line.speaker}} ${line.text}" else line.text
                "\"${escapeYaml(prefixed)}\""
            }
            appendLine("- text: $outText")
            line.startMs?.let { appendLine("  start_ms: $it") }
            line.endMs?.let { appendLine("  end_ms: $it") }
            if (line.words.isNotEmpty()) {
                appendLine("  words:")
                line.words.forEach { w ->
                    appendLine("  - text: \"${escapeYaml(w.text)}\"")
                    appendLine("    start_ms: ${w.startMs}")
                    w.endMs?.let { appendLine("    end_ms: $it") }
                }
            }
        }
        val plain = layer.plainText?.takeIf { it.isNotBlank() }
        if (plain != null) {
            appendLine("plain: |-")
            plain.replace("\r\n", "\n").split("\n").forEach { row ->
                if (row.isEmpty()) appendLine() else appendLine("  $row")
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
        if (t.length >= 2) {
            if (t.startsWith("\"") && t.endsWith("\"")) {
                return t.substring(1, t.length - 1)
                    .replace("\\\"", "\"")
                    .replace("\\\\", "\\")
            }
            if (t.startsWith("'") && t.endsWith("'")) {
                return t.substring(1, t.length - 1)
                    .replace("''", "'")
            }
        }
        return t
    }

    private fun yamlQuoteIfNeeded(value: String): String =
        "\"${escapeYaml(value)}\""

    private fun escapeYaml(value: String): String =
        value.replace("\\", "\\\\").replace("\"", "\\\"")
}
