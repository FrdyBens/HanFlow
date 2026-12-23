package com.example.engine

/**
 * Unicode Hangul detection, token splitting (preserving English/punctuation/numbers as muted non-Korean tokens),
 * and word-timing resolution (exact YAML `words` when available, otherwise evenly estimated across line duration).
 */
object HangulTextHelper {

    // Hangul syllables (\uAC00-\uD7A3), Hangul Jamo (\u1100-\u11FF), Compatibility Jamo (\u3130-\u318F)
    private val HANGUL_CHAR_REGEX = Regex("[\\uAC00-\\uD7A3\\u1100-\\u11FF\\u3130-\\u318F]")
    private val HANGUL_CORE_REGEX = Regex("[^\\uAC00-\\uD7A3\\u1100-\\u11FF\\u3130-\\u318F]")
    private val TOKEN_REGEX = Regex("\\S+")

    data class DisplayToken(
        val index: Int,
        val text: String,
        val isKorean: Boolean,
        val cleanKorean: String = ""
    )

    data class WordSpan(
        val index: Int,
        val text: String,
        val isKorean: Boolean,
        val cleanKorean: String,
        val startMs: Long,
        val endMs: Long,
        val isEstimated: Boolean
    )

    data class WordSpanResult(
        val spans: List<WordSpan>,
        val isEstimated: Boolean
    )

    fun containsHangul(text: String): Boolean =
        HANGUL_CHAR_REGEX.containsMatchIn(text)

    /** True only if this token contains Hangul characters (syllables or Jamo). */
    fun isKoreanToken(token: String): Boolean =
        containsHangul(token)

    /** Strips surrounding punctuation/English letters so dictionary lookups get clean Hangul. */
    fun extractHangulCore(token: String): String =
        token.replace(HANGUL_CORE_REGEX, "").trim()

    /** Splits a lyric line into whitespace-delimited tokens flagged with [DisplayToken.isKorean]. */
    fun splitDisplayTokens(lineText: String): List<DisplayToken> {
        if (lineText.isBlank()) return emptyList()
        return TOKEN_REGEX.findAll(lineText).mapIndexed { idx, match ->
            val raw = match.value
            val hasHangul = containsHangul(raw)
            DisplayToken(
                index = idx,
                text = raw,
                isKorean = hasHangul,
                cleanKorean = if (hasHangul) extractHangulCore(raw) else ""
            )
        }.toList()
    }

    /** Returns only tokens that contain Hangul (ignoring English-only words, numbers, punctuation). */
    fun koreanTokensOnly(lineText: String): List<String> =
        splitDisplayTokens(lineText)
            .filter { it.isKorean }
            .map { it.cleanKorean.ifBlank { it.text } }

    /**
     * Resolves clickable/loopable word spans for a lyric line.
     * Uses exact YAML `words` `start_ms`/`end_ms` when present (`isEstimated = false`);
     * otherwise evenly estimates sub-spans across `[lineStartMs, lineEndMs]` (`isEstimated = true`).
     */
    fun resolveWordSpans(
        line: LyricsfileParser.TimedLyricLine,
        nextLineStartMs: Long? = null,
        fallbackDurationMs: Long = 3_500L
    ): WordSpanResult {
        if (line.words.isNotEmpty()) {
            val spans = line.words.mapIndexed { idx, w ->
                val end = w.endMs
                    ?: line.words.getOrNull(idx + 1)?.startMs
                    ?: line.endMs?.takeIf { it > w.startMs }
                    ?: (w.startMs + 600L)
                val isKo = isKoreanToken(w.text)
                WordSpan(
                    index = idx,
                    text = w.text,
                    isKorean = isKo,
                    cleanKorean = if (isKo) extractHangulCore(w.text) else "",
                    startMs = w.startMs,
                    endMs = end.coerceAtLeast(w.startMs + 120L),
                    isEstimated = false
                )
            }
            return WordSpanResult(spans = spans, isEstimated = false)
        }

        val tokens = splitDisplayTokens(line.text)
        if (tokens.isEmpty()) return WordSpanResult(emptyList(), isEstimated = true)

        val lineStart = line.startMs ?: 0L
        val rawEnd = when {
            line.endMs != null && line.endMs > lineStart -> line.endMs
            nextLineStartMs != null && nextLineStartMs > lineStart -> nextLineStartMs
            else -> lineStart + fallbackDurationMs
        }
        val totalDuration = (rawEnd - lineStart).coerceAtLeast(tokens.size * 250L)

        // Weight slightly by character length so longer Korean words get fairer slices
        val weights = tokens.map { it.text.length.coerceAtLeast(1) }
        val totalWeight = weights.sum().coerceAtLeast(1)

        var cursorMs = lineStart
        val spans = tokens.mapIndexed { idx, token ->
            val sliceMs = if (idx == tokens.lastIndex) {
                (lineStart + totalDuration - cursorMs).coerceAtLeast(120L)
            } else {
                ((totalDuration * weights[idx]) / totalWeight).coerceAtLeast(120L)
            }
            val endMs = cursorMs + sliceMs
            val span = WordSpan(
                index = idx,
                text = token.text,
                isKorean = token.isKorean,
                cleanKorean = token.cleanKorean,
                startMs = cursorMs,
                endMs = endMs,
                isEstimated = true
            )
            cursorMs = endMs
            span
        }
        return WordSpanResult(spans = spans, isEstimated = true)
    }

    /** Finds the currently active word span index at [effectivePositionMs], or -1. */
    fun findActiveWordSpanIndex(spans: List<WordSpan>, effectivePositionMs: Long): Int {
        if (spans.isEmpty()) return -1
        for (i in spans.indices) {
            val s = spans[i]
            if (effectivePositionMs in s.startMs..s.endMs) return i
        }
        return -1
    }
}
