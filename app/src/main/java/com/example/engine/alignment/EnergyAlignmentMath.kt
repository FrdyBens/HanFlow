package com.example.engine.alignment

import com.example.engine.HangulTextHelper
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Pure-Kotlin signal analysis & token alignment math shared by Tier 1 and Tier 3.
 * Zero Android dependencies so every algorithm is thoroughly unit-tested on plain JVM.
 */
object EnergyAlignmentMath {

    const val FRAME_DURATION_MS = 20

    private val HANGUL_SYLLABLE_REGEX = Regex("[\\uAC00-\\uD7A3]")
    private val HANGUL_JAMO_REGEX = Regex("[\\u1100-\\u11FF\\u3130-\\u318F]")
    private val ENGLISH_VOWEL_GROUP_REGEX = Regex("[aeiouyAEIOUY]+")
    private val PAUSE_PUNCT_REGEX = Regex("[,.;:!?…—–]")

    data class EnergyEnvelope(
        val frameDurationMs: Int,
        val rms: FloatArray,
        val onset: FloatArray
    ) {
        val frameCount: Int get() = rms.size

        fun frameIndexForOffset(offsetMs: Long): Int {
            if (rms.isEmpty()) return 0
            return (offsetMs / frameDurationMs).toInt().coerceIn(0, rms.lastIndex)
        }
    }

    data class RecognizedToken(
        val text: String,
        val startMs: Long,
        val endMs: Long,
        val confidence: Float = 0.85f
    )

    /** Computes RMS energy and positive-flux vocal onset envelope in 20 ms frames. */
    fun computeEnergyEnvelope20ms(pcm16: ShortArray, sampleRate: Int): EnergyEnvelope {
        if (pcm16.isEmpty() || sampleRate <= 0) {
            return EnergyEnvelope(FRAME_DURATION_MS, FloatArray(0), FloatArray(0))
        }
        val frameSamples = ((sampleRate * FRAME_DURATION_MS) / 1000).coerceAtLeast(1)
        val numFrames = max(1, (pcm16.size + frameSamples - 1) / frameSamples)
        val rms = FloatArray(numFrames)
        val onset = FloatArray(numFrames)

        var maxRms = 1e-6f
        for (f in 0 until numFrames) {
            val start = f * frameSamples
            val end = min(pcm16.size, start + frameSamples)
            var sumSq = 0.0
            for (i in start until end) {
                val norm = pcm16[i] / 32768.0
                sumSq += norm * norm
            }
            val count = (end - start).coerceAtLeast(1)
            val frameRms = sqrt(sumSq / count).toFloat()
            rms[f] = frameRms
            if (frameRms > maxRms) maxRms = frameRms
        }

        // Normalize RMS to 0..1 and compute positive energy flux (vocal onset)
        var prev = 0f
        var maxOnset = 1e-6f
        for (f in 0 until numFrames) {
            val n = (rms[f] / maxRms).coerceIn(0f, 1f)
            rms[f] = n
            val flux = (n - prev).coerceAtLeast(0f)
            onset[f] = flux
            if (flux > maxOnset) maxOnset = flux
            prev = n
        }
        for (f in 0 until numFrames) {
            onset[f] = (onset[f] / maxOnset).coerceIn(0f, 1f)
        }
        return EnergyEnvelope(FRAME_DURATION_MS, rms, onset)
    }

    /**
     * Computes relative speaking-duration weight for a lyric token:
     * - Hangul syllable blocks (\uAC00-\uD7A3) count 1.0 each
     * - Compatibility/standalone Jamo count 0.6 each
     * - English/Latin words estimate syllables via vowel groups (min 0.7)
     * - Trailing punctuation adds light pause weight (0.28..0.55)
     * - Base spacing breath weight guarantees even very short tokens stay audible
     */
    fun computeTokenWeight(token: String): Float {
        if (token.isBlank()) return 0.2f
        val hangulCount = HANGUL_SYLLABLE_REGEX.findAll(token).count()
        val jamoCount = HANGUL_JAMO_REGEX.findAll(token).count()
        val asciiLetters = token.filter { it in 'a'..'z' || it in 'A'..'Z' }
        val engSyllables = if (asciiLetters.isNotEmpty()) {
            val groups = ENGLISH_VOWEL_GROUP_REGEX.findAll(asciiLetters).count()
            // Light adjustment for silent trailing 'e'
            val adjusted = if (asciiLetters.length > 3 && asciiLetters.endsWith('e', ignoreCase = true) && groups > 1) {
                groups - 1
            } else {
                groups
            }
            max(1, adjusted) * 0.75f
        } else 0f

        val pauseWeight = when {
            token.contains('…') || token.contains('.') || token.contains('!') || token.contains('?') -> 0.45f
            PAUSE_PUNCT_REGEX.containsMatchIn(token) -> 0.30f
            else -> 0.08f // subtle inter-word gap
        }

        val digitWeight = token.count { it.isDigit() } * 0.55f
        val core = hangulCount * 1.0f + jamoCount * 0.6f + engSyllables + digitWeight
        return (core.coerceAtLeast(0.45f) + pauseWeight)
    }

    /**
     * Aligns space-delimited tokens in [lineText] across `[lineStartMs, lineEndMs]`.
     * When [envelope] has enough frames, snaps each internal boundary to the nearest local
     * vocal energy dip or strong onset inside a bounded search window.
     */
    fun alignTokensWithEnvelope(
        lineText: String,
        lineStartMs: Long,
        lineEndMs: Long,
        envelope: EnergyEnvelope?,
        sourceEngine: WordSyncEngine = WordSyncEngine.ENERGY_LOCAL
    ): List<AlignedWord> {
        val tokens = HangulTextHelper.splitDisplayTokens(lineText)
        if (tokens.isEmpty()) return emptyList()

        val safeStart = lineStartMs.coerceAtLeast(0L)
        val minTotalMs = tokens.size * 120L
        val safeEnd = lineEndMs.coerceAtLeast(safeStart + minTotalMs)
        val totalMs = safeEnd - safeStart

        val weights = tokens.map { computeTokenWeight(it.text) }
        val totalWeight = weights.sum().coerceAtLeast(0.01f)

        // Initial weighted boundaries (size = tokens.size + 1)
        val boundaries = LongArray(tokens.size + 1)
        boundaries[0] = safeStart
        boundaries[tokens.size] = safeEnd

        var acc = 0f
        for (i in 1 until tokens.size) {
            acc += weights[i - 1]
            val proportional = safeStart + ((acc / totalWeight) * totalMs).toLong()
            boundaries[i] = proportional
        }

        var snappedCount = 0
        val hasUsableAudio = envelope != null && envelope.frameCount >= 4
        if (hasUsableAudio && envelope != null) {
            val maxSearchMs = (totalMs / (tokens.size * 2)).coerceIn(80L, 260L)
            for (i in 1 until tokens.size) {
                val targetMs = boundaries[i]
                val prevMin = boundaries[i - 1] + 100L
                val remaining = (tokens.size - i)
                val nextMax = safeEnd - (remaining * 100L)
                if (prevMin >= nextMax) continue

                val windowLo = (targetMs - maxSearchMs).coerceAtLeast(prevMin)
                val windowHi = (targetMs + maxSearchMs).coerceAtMost(nextMax)
                val snappedMs = findBestBoundaryMs(
                    safeStart = safeStart,
                    targetMs = targetMs,
                    windowLoMs = windowLo,
                    windowHiMs = windowHi,
                    envelope = envelope
                )
                if (snappedMs != null) {
                    boundaries[i] = snappedMs.coerceIn(prevMin, nextMax)
                    snappedCount++
                }
            }
        }

        // Enforce strict monotonic ordering
        for (i in 1 until tokens.size) {
            val minB = boundaries[i - 1] + 60L
            val maxB = safeEnd - (tokens.size - i) * 60L
            boundaries[i] = boundaries[i].coerceIn(minB, maxB.coerceAtLeast(minB))
        }

        val confidenceBase = if (hasUsableAudio) {
            val snapRatio = snappedCount.toFloat() / max(1, tokens.size - 1)
            (0.62f + snapRatio * 0.24f).coerceIn(0.55f, 0.88f)
        } else {
            0.48f
        }

        return tokens.mapIndexed { idx, tok ->
            AlignedWord(
                text = tok.text,
                startMs = boundaries[idx],
                endMs = boundaries[idx + 1].coerceAtLeast(boundaries[idx] + 60L),
                isHangul = tok.isKorean,
                confidence = confidenceBase,
                sourceEngine = sourceEngine
            )
        }
    }

    /**
     * Scores candidate frames inside `[windowLoMs, windowHiMs]`:
     * prefers low RMS energy dips right before a strong vocal onset, with a light distance
     * penalty so boundaries don't drift wildly away from syllable-weighted expectations.
     */
    private fun findBestBoundaryMs(
        safeStart: Long,
        targetMs: Long,
        windowLoMs: Long,
        windowHiMs: Long,
        envelope: EnergyEnvelope
    ): Long? {
        val loFrame = envelope.frameIndexForOffset(windowLoMs - safeStart)
        val hiFrame = envelope.frameIndexForOffset(windowHiMs - safeStart)
        if (hiFrame <= loFrame) return null

        val radius = max(1L, (windowHiMs - windowLoMs) / 2L).toFloat()
        var bestFrame = -1
        var bestScore = Float.NEGATIVE_INFINITY

        for (f in loFrame..hiFrame) {
            val frameMs = safeStart + f.toLong() * envelope.frameDurationMs
            val distPenalty = (abs(frameMs - targetMs).toFloat() / radius) * 0.35f
            val dipScore = 1.0f - envelope.rms[f]
            val nextOnset = envelope.onset.getOrElse(f + 1) { envelope.onset[f] }
            val score = dipScore * 0.65f + nextOnset * 0.55f - distPenalty
            if (score > bestScore) {
                bestScore = score
                bestFrame = f
            }
        }
        return if (bestFrame >= 0) safeStart + bestFrame.toLong() * envelope.frameDurationMs else null
    }

    /**
     * Token / DTW-style alignment matching existing pasted lyric tokens (Korean/English mixed)
     * against recognized word timestamps emitted by `whisper.cpp` or `sherpa-onnx`.
     * Guarantees every original lyric token gets a valid monotonic `[startMs, endMs]` inside the line window.
     */
    fun alignExistingTokensToRecognized(
        lineText: String,
        lineStartMs: Long,
        lineEndMs: Long,
        recognizedTokens: List<RecognizedToken>,
        sourceEngine: WordSyncEngine
    ): List<AlignedWord> {
        val targetTokens = HangulTextHelper.splitDisplayTokens(lineText)
        if (targetTokens.isEmpty()) return emptyList()
        val sortedRec = recognizedTokens
            .filter { it.text.isNotBlank() && it.endMs >= it.startMs }
            .sortedBy { it.startMs }

        if (sortedRec.isEmpty()) {
            return alignTokensWithEnvelope(lineText, lineStartMs, lineEndMs, null, sourceEngine)
        }

        val n = targetTokens.size
        val m = sortedRec.size
        // Dynamic Programming cost table (DTW / monotonic sequence matching)
        val dp = Array(n + 1) { FloatArray(m + 1) { 1e9f } }
        val back = Array(n + 1) { IntArray(m + 1) { -1 } }
        dp[0][0] = 0f
        for (j in 1..m) {
            dp[0][j] = dp[0][j - 1] + 0.35f // skipping extra ASR noise token
            back[0][j] = 2 // left
        }
        for (i in 1..n) {
            dp[i][0] = dp[i - 1][0] + 0.65f // missing recognized token
            back[i][0] = 1 // up
        }

        for (i in 1..n) {
            val tNorm = normalizeForMatch(targetTokens[i - 1].text)
            for (j in 1..m) {
                val rNorm = normalizeForMatch(sortedRec[j - 1].text)
                val matchCost = 1.0f - tokenSimilarity(tNorm, rNorm)
                val diag = dp[i - 1][j - 1] + matchCost
                val up = dp[i - 1][j] + 0.65f
                val left = dp[i][j - 1] + 0.35f
                when {
                    diag <= up && diag <= left -> {
                        dp[i][j] = diag
                        back[i][j] = 0
                    }
                    up <= left -> {
                        dp[i][j] = up
                        back[i][j] = 1
                    }
                    else -> {
                        dp[i][j] = left
                        back[i][j] = 2
                    }
                }
            }
        }

        val matched = arrayOfNulls<RecognizedToken>(n)
        var ci = n
        var cj = m
        while (ci > 0 || cj > 0) {
            when (back[ci][cj]) {
                0 -> {
                    matched[ci - 1] = sortedRec[cj - 1]
                    ci--
                    cj--
                }
                1 -> ci--
                else -> cj--
            }
        }

        // Fill unmatched tokens by interpolating smoothly between matched neighbors
        val safeStart = lineStartMs.coerceAtLeast(0L)
        val safeEnd = lineEndMs.coerceAtLeast(safeStart + n * 100L)
        val starts = LongArray(n)
        val ends = LongArray(n)
        val confs = FloatArray(n)

        var idx = 0
        while (idx < n) {
            val hit = matched[idx]
            if (hit != null) {
                starts[idx] = hit.startMs.coerceIn(safeStart, safeEnd)
                ends[idx] = hit.endMs.coerceIn(starts[idx] + 60L, safeEnd.coerceAtLeast(starts[idx] + 60L))
                val sim = tokenSimilarity(normalizeForMatch(targetTokens[idx].text), normalizeForMatch(hit.text))
                confs[idx] = ((hit.confidence * 0.6f) + (sim * 0.4f)).coerceIn(0.35f, 0.99f)
                idx++
            } else {
                val runStart = idx
                while (idx < n && matched[idx] == null) idx++
                val runEnd = idx - 1
                val leftMs = if (runStart > 0) ends[runStart - 1] else safeStart
                val rightMs = if (idx < n) matched[idx]!!.startMs.coerceIn(leftMs + 60L, safeEnd.coerceAtLeast(leftMs + 60L)) else safeEnd
                val runCount = runEnd - runStart + 1
                val weights = (runStart..runEnd).map { computeTokenWeight(targetTokens[it].text) }
                val totalW = weights.sum().coerceAtLeast(0.01f)
                var cursor = leftMs
                for (k in 0 until runCount) {
                    val slotMs = if (k == runCount - 1) {
                        (rightMs - cursor).coerceAtLeast(60L)
                    } else {
                        (((rightMs - leftMs) * weights[k]) / totalW).toLong().coerceAtLeast(60L)
                    }
                    starts[runStart + k] = cursor
                    ends[runStart + k] = cursor + slotMs
                    confs[runStart + k] = 0.50f
                    cursor += slotMs
                }
            }
        }

        // Enforce strict monotonic non-overlapping bounds
        for (i in 1 until n) {
            if (starts[i] < ends[i - 1]) {
                val mid = ((starts[i] + ends[i - 1]) / 2L).coerceAtLeast(starts[i - 1] + 50L)
                ends[i - 1] = mid
                starts[i] = mid
            }
            if (ends[i] <= starts[i]) ends[i] = starts[i] + 60L
        }

        return targetTokens.mapIndexed { i, tok ->
            AlignedWord(
                text = tok.text,
                startMs = starts[i],
                endMs = ends[i],
                isHangul = tok.isKorean,
                confidence = confs[i],
                sourceEngine = sourceEngine
            )
        }
    }

    private fun normalizeForMatch(raw: String): String =
        raw.lowercase().filter { it.isLetterOrDigit() || HangulTextHelper.containsHangul(it.toString()) }

    private fun tokenSimilarity(a: String, b: String): Float {
        if (a.isEmpty() || b.isEmpty()) return 0f
        if (a == b) return 1f
        val dist = levenshtein(a, b)
        val maxLen = max(a.length, b.length)
        return (1f - dist.toFloat() / maxLen.toFloat()).coerceIn(0f, 1f)
    }

    private fun levenshtein(a: String, b: String): Int {
        val prev = IntArray(b.length + 1) { it }
        val curr = IntArray(b.length + 1)
        for (i in 1..a.length) {
            curr[0] = i
            for (j in 1..b.length) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                curr[j] = min(min(curr[j - 1] + 1, prev[j] + 1), prev[j - 1] + cost)
            }
            for (j in 0..b.length) prev[j] = curr[j]
        }
        return prev[b.length]
    }
}
