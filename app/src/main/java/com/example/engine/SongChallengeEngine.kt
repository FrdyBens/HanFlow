package com.example.engine

import com.example.data.db.SongChallengeHistoryEntity
import kotlin.random.Random

enum class SongChallengeType(val label: String) {
    FILL_BLANK("Fill in the Blank"),
    LINE_MEANING_MATCH("Line → Meaning"),
    REORDER_CHUNKS("Reorder Chunks"),
    SHADOWING_RECALL("Shadow & Recall"),
    AI_CONTEXT("AI Grammar Insight")
}

data class SongChallengeItem(
    val id: String,
    val lineKey: String,
    val type: SongChallengeType,
    val prompt: String,
    val displayKorean: String,
    val options: List<String> = emptyList(),
    val correctOptionIndex: Int = 0,
    val shuffledChunks: List<String> = emptyList(),
    val correctAnswerText: String,
    val explanation: String,
    val seekStartMs: Long? = null,
    val seekEndMs: Long? = null,
    val isAiGenerated: Boolean = false
)

/**
 * Pure-Kotlin non-repetitive post-song challenge generator.
 * Rotates across FILL_BLANK, LINE_MEANING_MATCH, REORDER_CHUNKS, and SHADOWING_RECALL,
 * prioritizing lines with lowest timesAsked / accuracy and avoiding back-to-back repeats.
 */
object SongChallengeEngine {

    private val BASE_TYPES = listOf(
        SongChallengeType.FILL_BLANK,
        SongChallengeType.LINE_MEANING_MATCH,
        SongChallengeType.REORDER_CHUNKS,
        SongChallengeType.SHADOWING_RECALL
    )

    fun buildChallengeSet(
        primaryLines: List<LyricsfileParser.TimedLyricLine>,
        translationLines: List<LyricsfileParser.TimedLyricLine>,
        history: List<SongChallengeHistoryEntity>,
        count: Int = 5,
        lastAskedSignature: String? = null,
        random: Random = Random.Default
    ): List<SongChallengeItem> {
        val candidates = primaryLines.filter {
            HangulTextHelper.containsHangul(it.text) &&
                HangulTextHelper.koreanTokensOnly(it.text).isNotEmpty()
        }
        if (candidates.isEmpty()) return emptyList()

        val historyMap = history.associateBy { "${it.challengeType}|${it.lineKey}" }
        val results = mutableListOf<SongChallengeItem>()
        var prevSignature = lastAskedSignature
        var prevType: SongChallengeType? = null

        val targetCount = count.coerceAtMost((candidates.size * 2).coerceAtLeast(1))
        for (slot in 0 until targetCount) {
            // Choose next challenge type rotating so we never duplicate the exact previous type if avoidable
            val availableTypes = BASE_TYPES.filter { type ->
                when (type) {
                    SongChallengeType.LINE_MEANING_MATCH ->
                        translationLines.isNotEmpty() || candidates.size >= 2
                    SongChallengeType.REORDER_CHUNKS ->
                        candidates.any { HangulTextHelper.koreanTokensOnly(it.text).size in 3..8 }
                    SongChallengeType.FILL_BLANK ->
                        candidates.any { HangulTextHelper.koreanTokensOnly(it.text).size >= 2 }
                    else -> true
                }
            }.ifEmpty { listOf(SongChallengeType.SHADOWING_RECALL) }

            val rotatedType = availableTypes
                .filter { it != prevType || availableTypes.size == 1 }
                .let { pool -> pool[slot % pool.size] }

            // Sort candidate lines by lowest timesAsked, then lowest accuracy, then random tie-break
            val rankedLines = candidates.sortedWith(
                compareBy<LyricsfileParser.TimedLyricLine> { line ->
                    val h = historyMap["${rotatedType.name}|${line.text.trim()}"]
                    h?.timesAsked ?: 0
                }.thenBy { line ->
                    val h = historyMap["${rotatedType.name}|${line.text.trim()}"]
                    if (h == null || h.timesAsked == 0) 0.0 else h.timesCorrect.toDouble() / h.timesAsked.toDouble()
                }.thenBy { random.nextDouble() }
            )

            // Pick a line whose (lineKey + type) signature does not match the previous item
            val chosen = rankedLines.firstOrNull { line ->
                val sig = "${rotatedType.name}|${line.text.trim()}"
                sig != prevSignature && (results.none { "${it.type.name}|${it.lineKey}" == sig })
            } ?: rankedLines.first()

            val item = createChallengeItem(
                type = rotatedType,
                chosen = chosen,
                allPrimary = candidates,
                translationLines = translationLines,
                random = random
            )
            if (item != null) {
                results.add(item)
                prevSignature = "${item.type.name}|${item.lineKey}"
                prevType = item.type
            }
        }
        return results
    }

    private fun createChallengeItem(
        type: SongChallengeType,
        chosen: LyricsfileParser.TimedLyricLine,
        allPrimary: List<LyricsfileParser.TimedLyricLine>,
        translationLines: List<LyricsfileParser.TimedLyricLine>,
        random: Random
    ): SongChallengeItem? {
        val tokens = HangulTextHelper.koreanTokensOnly(chosen.text)
        if (tokens.isEmpty()) return null
        val translationMatch = findClosestTranslation(chosen, translationLines)

        return when (type) {
            SongChallengeType.FILL_BLANK -> {
                val targetToken = tokens.filter { it.length >= 2 }
                    .maxByOrNull { it.length }
                    ?: tokens.firstOrNull()
                    ?: return null
                val blanked = chosen.text.replaceFirst(targetToken, "_____")
                val distractors = allPrimary
                    .flatMap { HangulTextHelper.koreanTokensOnly(it.text) }
                    .filter { it != targetToken && it.length >= 2 }
                    .distinct()
                    .shuffled(random)
                    .take(3)
                    .ifEmpty { listOf("마음", "오늘", "기억").filter { it != targetToken } }
                val options = (listOf(targetToken) + distractors).distinct().shuffled(random)
                SongChallengeItem(
                    id = "fill_${chosen.text.hashCode()}_${targetToken.hashCode()}",
                    lineKey = chosen.text.trim(),
                    type = SongChallengeType.FILL_BLANK,
                    prompt = "Fill in the missing Korean word from this lyric line:",
                    displayKorean = blanked,
                    options = options,
                    correctOptionIndex = options.indexOf(targetToken).coerceAtLeast(0),
                    correctAnswerText = targetToken,
                    explanation = "Full line: ${chosen.text}" + (translationMatch?.let { "\nMeaning: $it" } ?: ""),
                    seekStartMs = chosen.startMs,
                    seekEndMs = chosen.endMs
                )
            }
            SongChallengeType.LINE_MEANING_MATCH -> {
                if (translationMatch != null) {
                    val distractors = translationLines
                        .map { it.text.trim() }
                        .filter { it != translationMatch && it.isNotBlank() }
                        .distinct()
                        .shuffled(random)
                        .take(3)
                    val options = (listOf(translationMatch) + distractors).distinct().shuffled(random)
                    SongChallengeItem(
                        id = "match_${chosen.text.hashCode()}",
                        lineKey = chosen.text.trim(),
                        type = SongChallengeType.LINE_MEANING_MATCH,
                        prompt = "Match this lyric line to the closest meaning:",
                        displayKorean = chosen.text,
                        options = options,
                        correctOptionIndex = options.indexOf(translationMatch).coerceAtLeast(0),
                        correctAnswerText = translationMatch,
                        explanation = "Paired with your translation layer: \"$translationMatch\"",
                        seekStartMs = chosen.startMs,
                        seekEndMs = chosen.endMs
                    )
                } else {
                    val polite = KoreanGrammarEngine.convertEndingToPoliteOffline(chosen.text).first
                    val tag = KoreanGrammarEngine.detectSpeechLevel(chosen.text)
                    val otherLines = allPrimary.map { it.text }.filter { it != chosen.text }.shuffled(random).take(2)
                    val options = (listOf(tag.label) + listOf("Banmal (Casual)", "Polite", "Formal", "Plain / Lyric"))
                        .distinct()
                        .take(4)
                        .shuffled(random)
                    SongChallengeItem(
                        id = "tone_${chosen.text.hashCode()}",
                        lineKey = chosen.text.trim(),
                        type = SongChallengeType.LINE_MEANING_MATCH,
                        prompt = "What speech register is used at the end of this line?",
                        displayKorean = chosen.text,
                        options = options,
                        correctOptionIndex = options.indexOf(tag.label).coerceAtLeast(0),
                        correctAnswerText = tag.label,
                        explanation = "${tag.label} (${tag.endingHint}). Everyday polite: $polite" +
                            if (otherLines.isNotEmpty()) "" else "",
                        seekStartMs = chosen.startMs,
                        seekEndMs = chosen.endMs
                    )
                }
            }
            SongChallengeType.REORDER_CHUNKS -> {
                val usable = if (tokens.size in 3..8) tokens else return createChallengeItem(
                    SongChallengeType.SHADOWING_RECALL, chosen, allPrimary, translationLines, random
                )
                var shuffled = usable.shuffled(random)
                if (shuffled == usable && usable.size > 1) shuffled = usable.reversed()
                SongChallengeItem(
                    id = "order_${chosen.text.hashCode()}",
                    lineKey = chosen.text.trim(),
                    type = SongChallengeType.REORDER_CHUNKS,
                    prompt = "Tap the chunks in order to rebuild this lyric line:",
                    displayKorean = translationMatch ?: "Rebuild the original line",
                    shuffledChunks = shuffled,
                    correctAnswerText = usable.joinToString(" "),
                    explanation = "Correct order: ${chosen.text}",
                    seekStartMs = chosen.startMs,
                    seekEndMs = chosen.endMs
                )
            }
            SongChallengeType.SHADOWING_RECALL -> {
                val koreanOnlyLine = tokens.joinToString(" ")
                SongChallengeItem(
                    id = "shadow_${chosen.text.hashCode()}",
                    lineKey = chosen.text.trim(),
                    type = SongChallengeType.SHADOWING_RECALL,
                    prompt = if (translationMatch != null) "Listen or read the meaning, then say or type the Korean words:" else "Echo the Korean words aloud (or type from memory):",
                    displayKorean = translationMatch ?: koreanOnlyLine,
                    correctAnswerText = koreanOnlyLine,
                    explanation = "Target Korean: $koreanOnlyLine" +
                        if (koreanOnlyLine != chosen.text.trim()) "\nFull lyric: ${chosen.text}" else "",
                    seekStartMs = chosen.startMs,
                    seekEndMs = chosen.endMs
                )
            }
            SongChallengeType.AI_CONTEXT -> null
        }
    }

    private fun findClosestTranslation(
        primary: LyricsfileParser.TimedLyricLine,
        translationLines: List<LyricsfileParser.TimedLyricLine>
    ): String? {
        if (translationLines.isEmpty()) return null
        val pStart = primary.startMs
        if (pStart != null) {
            val byTime = translationLines
                .filter { it.startMs != null }
                .minByOrNull { kotlin.math.abs(it.startMs!! - pStart) }
            if (byTime != null && kotlin.math.abs(byTime.startMs!! - pStart) <= 2_500L) {
                return byTime.text.trim()
            }
        }
        return translationLines.getOrNull(primary.index)?.text?.trim()?.takeIf { it.isNotBlank() }
    }
}
