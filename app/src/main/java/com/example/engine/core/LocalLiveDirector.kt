package com.example.engine.core

import com.example.data.core.CoreWordSeed
import com.example.data.core.FailureTag
import com.example.data.db.CoreWordEntity
import com.example.data.db.FailureProfileEntity

/**
 * AI #3 — Local Live Curriculum Director (100% pure Kotlin, offline, 0 tokens).
 *
 * Dynamically expands or shrinks the current section length (`MIN_SECTION_LEN..MAX_SECTION_LEN`)
 * based on live rolling accuracy instead of using fixed lesson counts, and triggers:
 * - Pre-test before teaching for unseen `new` words
 * - Instant repair drills when repeated `FailureTag` spikes occur
 * - Escalated combinatorial merges when accuracy is high
 * - Zero-clip synthetic fallbacks for words with `dramaClipsHeard == 0`
 */
class LocalLiveDirector(
    private val minSectionLen: Int = MIN_SECTION_LEN,
    private val maxSectionLen: Int = MAX_SECTION_LEN,
    private val baseSectionLen: Int = BASE_SECTION_LEN,
    private val rollingWindowSize: Int = ROLLING_WINDOW_SIZE
) {
    sealed class NextDrillAction {
        data class PreTest(val word: CoreWordEntity, val reason: String) : NextDrillAction()
        data class RepairDrill(val word: CoreWordEntity, val tag: FailureTag, val reason: String) : NextDrillAction()
        data class EscalatedMerge(val word: CoreWordEntity, val tier: CombinatorialEngine.DrillTier, val reason: String) : NextDrillAction()
        data class SyntheticFallback(val word: CoreWordEntity, val reason: String) : NextDrillAction()
        data class ReviewCooling(val word: CoreWordEntity, val reason: String) : NextDrillAction()
        data class AdvanceSection(val completedCount: Int, val accuracyPercent: Int) : NextDrillAction()
    }

    data class DirectorSnapshot(
        val sectionTargetLength: Int,
        val completedInSection: Int,
        val rollingAccuracyPercent: Int,
        val activeTier: CombinatorialEngine.DrillTier,
        val lastActionReason: String,
        val recentErrorCounts: Map<FailureTag, Int>
    )

    private val recentResults = ArrayDeque<Boolean>()
    private val recentErrors = ArrayDeque<FailureTag>()
    private var completedInSection: Int = 0
    private var sectionTargetLength: Int = baseSectionLen
    private var consecutiveFailures: Int = 0
    private var activeTier: CombinatorialEngine.DrillTier = CombinatorialEngine.DrillTier.TIER_2_OBJECT_VERB
    private var lastReason: String = "Ready — starting with adaptive pacing."

    fun snapshot(): DirectorSnapshot {
        val acc = rollingAccuracyPercent()
        val errorHistogram = recentErrors.groupingBy { it }.eachCount()
        return DirectorSnapshot(
            sectionTargetLength = sectionTargetLength,
            completedInSection = completedInSection,
            rollingAccuracyPercent = acc,
            activeTier = activeTier,
            lastActionReason = lastReason,
            recentErrorCounts = errorHistogram
        )
    }

    fun resetSection() {
        completedInSection = 0
        consecutiveFailures = 0
        sectionTargetLength = baseSectionLen
        recentErrors.clear()
        lastReason = "New adaptive section started ($sectionTargetLength target drills)."
    }

    fun recordOutcome(isCorrect: Boolean, failureTags: List<FailureTag>) {
        completedInSection++
        recentResults.addLast(isCorrect)
        while (recentResults.size > rollingWindowSize) recentResults.removeFirst()

        if (isCorrect) {
            consecutiveFailures = 0
        } else {
            consecutiveFailures++
            failureTags.forEach { tag ->
                recentErrors.addLast(tag)
                while (recentErrors.size > rollingWindowSize * 2) recentErrors.removeFirst()
            }
        }

        val acc = rollingAccuracyPercent()
        // Dynamic, unfixed section sizing based on live accuracy:
        sectionTargetLength = when {
            recentResults.size >= 3 && acc >= 90 -> (sectionTargetLength - 1).coerceAtLeast(minSectionLen)
            recentResults.size >= 3 && acc < 65 -> (sectionTargetLength + 2).coerceAtMost(maxSectionLen)
            recentResults.size >= 3 && acc < 80 -> (sectionTargetLength + 1).coerceAtMost(maxSectionLen)
            else -> sectionTargetLength.coerceIn(minSectionLen, maxSectionLen)
        }

        // Escalate or step down combinatorial merge tier smoothly:
        activeTier = when {
            recentResults.size >= 4 && acc >= 88 -> escalate(activeTier)
            consecutiveFailures >= 2 || (recentResults.size >= 3 && acc < 60) -> stepDown(activeTier)
            else -> activeTier
        }
    }

    fun decideNext(
        words: List<CoreWordEntity>,
        profiles: Map<String, FailureProfileEntity> = emptyMap()
    ): NextDrillAction {
        if (words.isEmpty()) {
            return NextDrillAction.AdvanceSection(completedInSection, rollingAccuracyPercent())
        }

        val acc = rollingAccuracyPercent()
        if (completedInSection >= sectionTargetLength && (acc >= 75 || consecutiveFailures == 0)) {
            lastReason = "Section target reached ($completedInSection/$sectionTargetLength at $acc%)."
            return NextDrillAction.AdvanceSection(completedInSection, acc)
        }

        // 1) Instant repair drill if a specific error tag spiked (>= 2 in recent window)
        val spike = recentErrors.groupingBy { it }.eachCount().maxByOrNull { it.value }
        if (spike != null && spike.value >= REPAIR_SPIKE_THRESHOLD) {
            val weakWord = words.firstOrNull { w ->
                val p = profiles[w.id] ?: return@firstOrNull false
                countForTag(p, spike.key) > 0
            } ?: words.firstOrNull { it.masteryState == CoreWordSeed.STATE_LEARNING } ?: words.first()
            recentErrors.clear() // consume spike so we don't loop forever
            val reason = "Repair drill triggered after repeated '${spike.key.wireName}' errors."
            lastReason = reason
            return NextDrillAction.RepairDrill(weakWord, spike.key, reason)
        }

        // 2) Short cooling drill if learner misses 2+ in a row
        if (consecutiveFailures >= 2) {
            val easyWord = words.firstOrNull { it.masteryState == CoreWordSeed.STATE_MASTERED }
                ?: words.firstOrNull { it.preTestPassed }
                ?: words.first()
            val reason = "Quick confidence reset after $consecutiveFailures misses."
            lastReason = reason
            return NextDrillAction.ReviewCooling(easyWord, reason)
        }

        // 3) Pre-test-before-teaching for unseen new words
        val unseen = words.firstOrNull {
            it.masteryState == CoreWordSeed.STATE_NEW && !it.seenInObjectMode && it.totalAttempts == 0
        }
        if (unseen != null) {
            val reason = "Pre-test '${unseen.lemmaKo}' before teaching."
            lastReason = reason
            return NextDrillAction.PreTest(unseen, reason)
        }

        // 4) Zero-clip synthetic fallback priority for learning words with 0 drama clips
        val syntheticTarget = words.firstOrNull {
            it.syntheticNeeded && it.dramaClipsHeard == 0 && it.masteryState != CoreWordSeed.STATE_MASTERED
        }
        if (syntheticTarget != null && acc < 88) {
            val reason = "Zero drama clips yet — synthetic fallback sentence for '${syntheticTarget.lemmaKo}'."
            lastReason = reason
            return NextDrillAction.SyntheticFallback(syntheticTarget, reason)
        }

        // 5) Escalated combinatorial merge
        val mergeWord = words
            .filter { it.wordType == CoreWordSeed.TYPE_OBJECT && it.masteryState != CoreWordSeed.STATE_MASTERED }
            .minByOrNull { it.nextDueMs }
            ?: words.minByOrNull { it.nextDueMs }
            ?: words.first()
        val reason = "Live accuracy $acc% → ${activeTier.label}."
        lastReason = reason
        return NextDrillAction.EscalatedMerge(mergeWord, activeTier, reason)
    }

    private fun rollingAccuracyPercent(): Int {
        if (recentResults.isEmpty()) return 80
        val ok = recentResults.count { it }
        return ((ok.toFloat() / recentResults.size.toFloat()) * 100f).toInt()
    }

    private fun escalate(tier: CombinatorialEngine.DrillTier): CombinatorialEngine.DrillTier =
        when (tier) {
            CombinatorialEngine.DrillTier.TIER_1_LABEL -> CombinatorialEngine.DrillTier.TIER_2_OBJECT_VERB
            CombinatorialEngine.DrillTier.TIER_2_OBJECT_VERB -> CombinatorialEngine.DrillTier.TIER_3_OBJECT_LOCATION_VERB
            CombinatorialEngine.DrillTier.TIER_3_OBJECT_LOCATION_VERB -> CombinatorialEngine.DrillTier.TIER_4_CHAINED_COMMAND
            CombinatorialEngine.DrillTier.TIER_4_CHAINED_COMMAND -> CombinatorialEngine.DrillTier.TIER_4_CHAINED_COMMAND
        }

    private fun stepDown(tier: CombinatorialEngine.DrillTier): CombinatorialEngine.DrillTier =
        when (tier) {
            CombinatorialEngine.DrillTier.TIER_4_CHAINED_COMMAND -> CombinatorialEngine.DrillTier.TIER_3_OBJECT_LOCATION_VERB
            CombinatorialEngine.DrillTier.TIER_3_OBJECT_LOCATION_VERB -> CombinatorialEngine.DrillTier.TIER_2_OBJECT_VERB
            CombinatorialEngine.DrillTier.TIER_2_OBJECT_VERB -> CombinatorialEngine.DrillTier.TIER_1_LABEL
            CombinatorialEngine.DrillTier.TIER_1_LABEL -> CombinatorialEngine.DrillTier.TIER_1_LABEL
        }

    private fun countForTag(p: FailureProfileEntity, tag: FailureTag): Int = when (tag) {
        FailureTag.WRONG_NOUN -> p.wrongNounCount
        FailureTag.WRONG_PARTICLE -> p.wrongParticleCount
        FailureTag.WORD_ORDER -> p.wordOrderCount
        FailureTag.VOWEL_MISHEARD -> p.vowelMisheardCount
        FailureTag.HESITATION -> p.hesitationCount
        FailureTag.BACKSPACE_SPIKE -> p.backspaceSpikeCount
    }

    companion object {
        const val MIN_SECTION_LEN = 3
        const val BASE_SECTION_LEN = 6
        const val MAX_SECTION_LEN = 12
        const val ROLLING_WINDOW_SIZE = 8
        const val REPAIR_SPIKE_THRESHOLD = 2
    }
}
