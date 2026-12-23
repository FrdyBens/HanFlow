package com.example.data.core

import com.example.data.db.CoreWordDao
import com.example.data.db.CoreWordEntity
import com.example.data.db.FailureProfileDao
import com.example.data.db.FailureProfileEntity
import com.example.data.db.LocalRawTelemetryDao
import com.example.data.db.LocalRawTelemetryEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

/**
 * Canonical error categories tracked in `failure_profiles` and allowlisted for PrivacyGate.
 */
enum class FailureTag(val wireName: String, val label: String) {
    WRONG_NOUN("wrong_noun", "Wrong noun / object"),
    WRONG_PARTICLE("wrong_particle", "Wrong particle (은/는, 이/가, 을/를)"),
    WORD_ORDER("word_order", "Word order mismatch"),
    VOWEL_MISHEARD("vowel_misheard", "Vowel / batchim confusion"),
    HESITATION("hesitation", "Long hesitation pause"),
    BACKSPACE_SPIKE("backspace_spike", "High backspace / edit churn");

    companion object {
        val allowlist: Set<String> = entries.mapTo(linkedSetOf()) { it.wireName }

        fun fromWireName(raw: String?): FailureTag? =
            entries.firstOrNull { it.wireName.equals(raw?.trim(), ignoreCase = true) }
    }
}

data class CoverageStats(
    val totalWords: Int = 0,
    val introducedCount: Int = 0,
    val heardInDramaCount: Int = 0,
    val masteredCount: Int = 0,
    val learningCount: Int = 0,
    val syntheticNeededCount: Int = 0
)

/**
 * Local-only repository backing Phase A:
 * - Idempotent 150-word `CoreWord` seed & coverage counters
 * - `FailureProfile` aggregation
 * - `local_raw_telemetry` with strict rolling cap (30 days / 5,000 rows)
 *
 * Nothing logged here leaves the device.
 */
class CoreLearningRepository(
    private val coreWordDao: CoreWordDao,
    private val failureProfileDao: FailureProfileDao,
    private val telemetryDao: LocalRawTelemetryDao
) {
    val allCoreWords: Flow<List<CoreWordEntity>> = coreWordDao.observeAll()
    val allFailureProfiles: Flow<List<FailureProfileEntity>> = failureProfileDao.observeAll()
    val telemetryCount: Flow<Int> = telemetryDao.observeCount()

    val coverageStats: Flow<CoverageStats> = combine(
        coreWordDao.observeAll(),
        coreWordDao.observeIntroducedCount(),
        coreWordDao.observeHeardInDramaCount(),
        coreWordDao.observeCountByState(CoreWordSeed.STATE_MASTERED),
        coreWordDao.observeSyntheticNeededCount()
    ) { all, introduced, heard, mastered, synthetic ->
        val learning = all.count { it.masteryState == CoreWordSeed.STATE_LEARNING }
        CoverageStats(
            totalWords = all.size,
            introducedCount = introduced,
            heardInDramaCount = heard,
            masteredCount = mastered,
            learningCount = learning,
            syntheticNeededCount = synthetic
        )
    }

    suspend fun ensureSeeded() = withContext(Dispatchers.IO) {
        coreWordDao.insertIgnoreAll(CoreWordSeed.words)
        pruneTelemetry()
    }

    suspend fun getAllWords(): List<CoreWordEntity> = withContext(Dispatchers.IO) {
        coreWordDao.getAll()
    }

    suspend fun getWordById(wordId: String): CoreWordEntity? = withContext(Dispatchers.IO) {
        coreWordDao.getById(wordId)
    }

    suspend fun getTopWeakProfiles(limit: Int = 15): List<FailureProfileEntity> = withContext(Dispatchers.IO) {
        failureProfileDao.getTopWeakProfiles(limit)
    }

    suspend fun markSeenInObjectMode(wordId: String) = withContext(Dispatchers.IO) {
        coreWordDao.markSeenInObjectMode(wordId)
    }

    suspend fun markPreTestResult(wordId: String, passed: Boolean) = withContext(Dispatchers.IO) {
        coreWordDao.markPreTestResult(wordId, passed)
    }

    /**
     * Records a learner attempt, promotes/demotes `masteryState`, updates `failure_profiles`,
     * and logs a local-only telemetry event under the rolling 30-day / 5,000-row cap.
     */
    suspend fun recordWordAttempt(
        wordId: String,
        sessionId: String,
        mode: String,
        isCorrect: Boolean,
        responseMs: Long,
        backspaceCount: Int = 0,
        failureTags: List<FailureTag> = emptyList(),
        nowMs: Long = System.currentTimeMillis()
    ): CoreWordEntity? = withContext(Dispatchers.IO) {
        val current = coreWordDao.getById(wordId) ?: return@withContext null
        val newTotal = current.totalAttempts + 1
        val newCorrect = current.correctAttempts + if (isCorrect) 1 else 0
        val accuracy = if (newTotal > 0) newCorrect.toDouble() / newTotal.toDouble() else 0.0

        val nextState = when {
            newTotal >= 4 && accuracy >= 0.85 && isCorrect -> CoreWordSeed.STATE_MASTERED
            isCorrect && current.masteryState == CoreWordSeed.STATE_MASTERED -> CoreWordSeed.STATE_MASTERED
            newTotal >= 1 -> CoreWordSeed.STATE_LEARNING
            else -> CoreWordSeed.STATE_NEW
        }

        val intervalMs = when (nextState) {
            CoreWordSeed.STATE_MASTERED -> TimeUnit.DAYS.toMillis(3)
            CoreWordSeed.STATE_LEARNING -> if (isCorrect) TimeUnit.HOURS.toMillis(12) else TimeUnit.MINUTES.toMillis(15)
            else -> 0L
        }

        coreWordDao.updateProgress(
            wordId = wordId,
            state = nextState,
            totalAttempts = newTotal,
            correctAttempts = newCorrect,
            lastReviewedMs = nowMs,
            nextDueMs = nowMs + intervalMs
        )

        val effectiveTags = buildSet {
            addAll(failureTags)
            if (responseMs >= HESITATION_THRESHOLD_MS) add(FailureTag.HESITATION)
            if (backspaceCount >= BACKSPACE_SPIKE_THRESHOLD) add(FailureTag.BACKSPACE_SPIKE)
        }.toList()

        if (effectiveTags.isNotEmpty() || responseMs > 0L) {
            val existing = failureProfileDao.getByWordId(wordId) ?: FailureProfileEntity(wordId = wordId)
            val updatedAvg = if (existing.avgResponseMs <= 0L) {
                responseMs.coerceAtLeast(0L)
            } else {
                ((existing.avgResponseMs * 3L) + responseMs.coerceAtLeast(0L)) / 4L
            }
            failureProfileDao.upsert(
                existing.copy(
                    wrongNounCount = existing.wrongNounCount + effectiveTags.count { it == FailureTag.WRONG_NOUN },
                    wrongParticleCount = existing.wrongParticleCount + effectiveTags.count { it == FailureTag.WRONG_PARTICLE },
                    wordOrderCount = existing.wordOrderCount + effectiveTags.count { it == FailureTag.WORD_ORDER },
                    vowelMisheardCount = existing.vowelMisheardCount + effectiveTags.count { it == FailureTag.VOWEL_MISHEARD },
                    hesitationCount = existing.hesitationCount + effectiveTags.count { it == FailureTag.HESITATION },
                    backspaceSpikeCount = existing.backspaceSpikeCount + effectiveTags.count { it == FailureTag.BACKSPACE_SPIKE },
                    lastErrorType = effectiveTags.firstOrNull()?.wireName ?: existing.lastErrorType,
                    avgResponseMs = updatedAvg,
                    updatedAtMs = nowMs
                )
            )
        }

        logTelemetryInternal(
            LocalRawTelemetryEntity(
                wordId = wordId,
                sessionId = sessionId,
                mode = mode,
                eventType = "attempt_result",
                numericValue = responseMs.toFloat(),
                errorTag = effectiveTags.firstOrNull()?.wireName.orEmpty(),
                isCorrect = isCorrect,
                payloadJson = "{\"backspaces\":$backspaceCount,\"tagCount\":${effectiveTags.size}}",
                createdAtMs = nowMs
            ),
            nowMs = nowMs
        )

        coreWordDao.getById(wordId)
    }

    /**
     * Records a raw interaction event (`typing_add`, `backspace`, `edit`, `speaking_retry`,
     * `puzzle_move`, `hesitation`) strictly on-device with automatic rolling cap pruning.
     */
    suspend fun recordTelemetry(
        wordId: String,
        sessionId: String,
        mode: String,
        eventType: String,
        numericValue: Float = 0f,
        errorTag: String = "",
        isCorrect: Boolean = false,
        payloadJson: String = "{}",
        nowMs: Long = System.currentTimeMillis()
    ) = withContext(Dispatchers.IO) {
        logTelemetryInternal(
            LocalRawTelemetryEntity(
                wordId = wordId,
                sessionId = sessionId,
                mode = mode,
                eventType = eventType,
                numericValue = numericValue,
                errorTag = errorTag,
                isCorrect = isCorrect,
                payloadJson = payloadJson,
                createdAtMs = nowMs
            ),
            nowMs = nowMs
        )
    }

    private suspend fun logTelemetryInternal(event: LocalRawTelemetryEntity, nowMs: Long) {
        telemetryDao.insert(event)
        pruneTelemetry(nowMs)
    }

    /**
     * Enforces rolling retention: drops events older than 30 days AND trims table to <= 5,000 rows.
     */
    suspend fun pruneTelemetry(nowMs: Long = System.currentTimeMillis()): Pair<Int, Int> =
        withContext(Dispatchers.IO) {
            val cutoff = nowMs - MAX_RETENTION_MS
            val deletedByAge = telemetryDao.deleteOlderThan(cutoff)
            val deletedByCap = telemetryDao.trimToMaxRows(MAX_TELEMETRY_ROWS)
            deletedByAge to deletedByCap
        }

    suspend fun clearAllLocalTelemetry() = withContext(Dispatchers.IO) {
        telemetryDao.deleteAll()
    }

    companion object {
        const val MAX_TELEMETRY_DAYS = 30L
        const val MAX_TELEMETRY_ROWS = 5_000
        val MAX_RETENTION_MS: Long = TimeUnit.DAYS.toMillis(MAX_TELEMETRY_DAYS)
        const val HESITATION_THRESHOLD_MS = 6_500L
        const val BACKSPACE_SPIKE_THRESHOLD = 4
    }
}
