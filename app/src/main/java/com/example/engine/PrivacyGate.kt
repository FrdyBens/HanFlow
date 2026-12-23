package com.example.engine

import com.example.data.core.FailureTag
import com.squareup.moshi.JsonClass

/**
 * Compact, metrics-only payload allowed to cross the boundary to AI #2 (Cloud Coach).
 * Contains zero raw audio, zero user-typed sentences, and zero personal identifiers.
 */
data class CoachMetricsInput(
    val wordId: String,
    val score: Int,
    val errorTypes: List<String>,
    val patternId: String,
    val dramaClipsHeard: List<String> = emptyList(),
    val mode: String = "combinatorial"
)

data class SanitizedCoachPayload(
    val wordId: String,
    val score: Int,
    val errorTypes: List<String>,
    val patternId: String,
    val dramaClipsHeard: List<String>,
    val mode: String,
    val compactJson: String
)

@JsonClass(generateAdapter = true)
data class CoachInsightResult(
    val focusTag: String = "",
    val tip: String = "",
    val nextPatternId: String = "",
    val source: GradingSource = GradingSource.LOCAL_OFFLINE,
    val alertMessage: String? = null,
    val sanitizedPayloadJson: String = ""
)

class PrivacyGateViolationException(message: String) : SecurityException(message)

/**
 * Strict boundary sanitizer enforced before ANY AI #2 (Cloud Coach) network request.
 *
 * Guarantees:
 * - Only allowlisted identifier keys exit: `word_id`, `score`, `error_types`, `pattern_id`, `drama_clips_heard`, `mode`
 * - Rejects or strips raw audio, raw typed strings, emails, phone numbers, file/content URIs, and keystroke logs
 * - Validates every ID matches `[a-zA-Z0-9_-]{1,48}`
 */
object PrivacyGate {

    private val SAFE_ID_REGEX = Regex("^[a-zA-Z0-9_-]{1,48}$")
    private val ALLOWED_MODES = setOf(
        "object_pretest",
        "combinatorial",
        "typing",
        "speaking",
        "drama_puzzle",
        "action_tpr",
        "review"
    )
    private val ALLOWED_KEYS = setOf(
        "word_id",
        "score",
        "error_types",
        "pattern_id",
        "drama_clips_heard",
        "mode"
    )
    private val FORBIDDEN_SUBSTRINGS = listOf(
        "audio",
        "pcm",
        "wav",
        "mp3",
        "keystroke",
        "backspace",
        "transcript",
        "rawtext",
        "userinput",
        "content://",
        "file://",
        "http://",
        "https://",
        "email",
        "@"
    )

    private val KEY_REGEX = Regex("\"([^\"]+)\"\\s*:")

    /**
     * Converts [input] into a strictly validated, compact metrics-only JSON payload.
     * Drops any non-allowlisted error tags or malformed clip IDs automatically, and
     * throws [PrivacyGateViolationException] if `wordId` or `patternId` is not a safe opaque ID.
     */
    fun sanitize(input: CoachMetricsInput): SanitizedCoachPayload {
        val cleanWordId = input.wordId.trim()
        if (!SAFE_ID_REGEX.matches(cleanWordId)) {
            throw PrivacyGateViolationException(
                "PrivacyGate blocked unsafe word_id (must be opaque [a-zA-Z0-9_-]{1,48})."
            )
        }

        val cleanPatternId = input.patternId.trim()
        if (!SAFE_ID_REGEX.matches(cleanPatternId)) {
            throw PrivacyGateViolationException(
                "PrivacyGate blocked unsafe pattern_id (must be opaque [a-zA-Z0-9_-]{1,48})."
            )
        }

        val cleanScore = input.score.coerceIn(0, 100)
        val cleanMode = input.mode.trim().lowercase().let { candidate ->
            if (candidate in ALLOWED_MODES) candidate else "combinatorial"
        }

        val cleanErrors = input.errorTypes
            .map { it.trim().lowercase() }
            .filter { it in FailureTag.allowlist }
            .distinct()
            .take(6)

        val cleanClipIds = input.dramaClipsHeard
            .map { it.trim() }
            .filter { SAFE_ID_REGEX.matches(it) }
            .distinct()
            .take(10)

        val json = buildString {
            append('{')
            append("\"word_id\":\"").append(cleanWordId).append("\",")
            append("\"score\":").append(cleanScore).append(',')
            append("\"error_types\":[").append(cleanErrors.joinToString(",") { "\"$it\"" }).append("],")
            append("\"pattern_id\":\"").append(cleanPatternId).append("\",")
            append("\"drama_clips_heard\":[").append(cleanClipIds.joinToString(",") { "\"$it\"" }).append("],")
            append("\"mode\":\"").append(cleanMode).append('\"')
            append('}')
        }

        assertCleanJson(json)

        return SanitizedCoachPayload(
            wordId = cleanWordId,
            score = cleanScore,
            errorTypes = cleanErrors,
            patternId = cleanPatternId,
            dramaClipsHeard = cleanClipIds,
            mode = cleanMode,
            compactJson = json
        )
    }

    /**
     * Final pre-flight audit ensuring no forbidden key, raw Hangul text, URI, email,
     * or non-allowlisted JSON field ever crosses the AI #2 network boundary.
     */
    fun assertCleanJson(json: String) {
        val lower = json.lowercase()
        if (FORBIDDEN_SUBSTRINGS.any { lower.contains(it) }) {
            throw PrivacyGateViolationException(
                "PrivacyGate blocked outgoing JSON containing a forbidden token or URI."
            )
        }
        // Reject raw Hangul characters — only opaque ASCII IDs and numeric math are permitted.
        if (json.any { it.code in 0xAC00..0xD7A3 || it.code in 0x1100..0x11FF || it.code in 0x3130..0x318F }) {
            throw PrivacyGateViolationException(
                "PrivacyGate blocked outgoing JSON containing raw Hangul text."
            )
        }
        val keys = KEY_REGEX.findAll(json).map { it.groupValues[1] }.toSet()
        val unexpected = keys - ALLOWED_KEYS
        if (unexpected.isNotEmpty()) {
            throw PrivacyGateViolationException(
                "PrivacyGate blocked unexpected JSON fields: ${unexpected.joinToString(", ")}"
            )
        }
    }

    /** Generates a 0-token local coaching insight from sanitized metrics alone. */
    fun buildOfflineCoachInsight(sanitized: SanitizedCoachPayload, alert: String? = null): CoachInsightResult {
        val primaryError = sanitized.errorTypes.firstOrNull().orEmpty()
        val (tip, nextPattern) = when (primaryError) {
            FailureTag.WRONG_PARTICLE.wireName ->
                "Focus on batchim checks: consonant ending takes 을/이/은, vowel ending takes 를/가/는." to "repair_particle_contrast"
            FailureTag.WORD_ORDER.wireName ->
                "Anchor Korean sentence order: place time/location and object before the verb." to "tier_3_object_loc_verb"
            FailureTag.VOWEL_MISHEARD.wireName ->
                "Slow playback to 0.7x and compare vowel shape and final consonant (batchim) pairs." to "repair_minimal_pair"
            FailureTag.WRONG_NOUN.wireName ->
                "Revisit the object card audio-first before trying the sentence merge again." to "tier_1_label"
            FailureTag.HESITATION.wireName ->
                "Run a quick 2-second recall sprint on known objects to build automatic retrieval." to "tier_2_object_verb"
            FailureTag.BACKSPACE_SPIKE.wireName ->
                "Break the syllable block down by consonant + vowel before typing the full phrase." to "tier_2_object_verb"
            else -> when {
                sanitized.score >= 88 ->
                    "Strong accuracy! Ready to escalate to a two-step chained action drill." to "tier_4_chained_command"
                sanitized.dramaClipsHeard.isEmpty() ->
                    "No drama clips heard yet — keep pairing with synthetic fallback drills." to "synthetic_fallback"
                else ->
                    "Solid progress. Keep reinforcing this pattern across one more recall pass." to sanitized.patternId
            }
        }
        return CoachInsightResult(
            focusTag = primaryError.ifBlank { "reinforce" },
            tip = tip,
            nextPatternId = nextPattern,
            source = GradingSource.LOCAL_OFFLINE,
            alertMessage = alert,
            sanitizedPayloadJson = sanitized.compactJson
        )
    }
}
