package com.example.data.db

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "lesson_progress")
data class LessonProgressEntity(
    @PrimaryKey val lessonId: String,
    val sectorId: Int,
    val completed: Boolean = false,
    val bestScorePercent: Int = 0,
    val microQuizPassed: Boolean = false,
    val attempts: Int = 0,
    val updatedAtMs: Long = System.currentTimeMillis()
)

@Entity(tableName = "sector_exam_progress")
data class SectorExamEntity(
    @PrimaryKey val sectorId: Int,
    val unlocked: Boolean = false,
    val passed: Boolean = false,
    val bestScorePercent: Int = 0,
    val attempts: Int = 0,
    val updatedAtMs: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "srs_items",
    indices = [Index(value = ["nextDueMs"])]
)
data class SrsItemEntity(
    @PrimaryKey val itemId: String,
    val prompt: String,
    val targetKorean: String,
    val meaningEnglish: String,
    val category: String, // "quiz", "handwriting", "translation", "reading"
    val hint: String = "",
    val repetition: Int = 0,
    val intervalMinutes: Long = 10L,
    val easeFactor: Double = 2.5,
    val nextDueMs: Long = System.currentTimeMillis(),
    val lapses: Int = 0,
    val lastReviewedMs: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "ai_response_cache",
    indices = [Index(value = ["cacheKey"], unique = true)]
)
data class AiCacheEntity(
    @PrimaryKey val cacheKey: String,
    val mode: String,
    val sourceLang: String,
    val targetLang: String,
    val formality: String,
    val inputHash: String,
    val responseJson: String,
    val provider: String, // "gemini"
    val hitCount: Int = 0,
    val createdAtMs: Long = System.currentTimeMillis()
)

@Entity(tableName = "user_stats")
data class UserStatsEntity(
    @PrimaryKey val id: Int = 1,
    val totalXp: Int = 0,
    val streakDays: Int = 0,
    val lastStudyEpochDay: Long = 0L,
    val tokensSavedCount: Int = 0,
    val cachedHitsCount: Int = 0
)

@Entity(tableName = "song_tracks")
data class SongTrackEntity(
    @PrimaryKey val id: String,
    val title: String,
    val artist: String = "",
    val audioUri: String,
    val durationMs: Long = 0L,
    val lrcContent: String = "",
    val showRomanization: Boolean = false,
    val timingOffsetMs: Long = 0L,
    val autoAdvanceOnTap: Boolean = false,
    val addedAtMs: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "lyric_layers",
    indices = [Index(value = ["songId"])]
)
data class LyricLayerEntity(
    @PrimaryKey val id: String,
    val songId: String,
    val name: String,
    val languageTag: String = "ko",
    val format: String = "plain", // "lyricsfile_yaml", "lrc", "plain"
    val rawContent: String = "",
    val isPrimary: Boolean = false,
    val isVisible: Boolean = true,
    val hasWordTiming: Boolean = false,
    val lineCount: Int = 0,
    val sortOrder: Int = 0,
    val updatedAtMs: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "song_challenge_history",
    indices = [Index(value = ["songId"])]
)
data class SongChallengeHistoryEntity(
    @PrimaryKey val id: String,
    val songId: String,
    val lineKey: String,
    val challengeType: String,
    val timesAsked: Int = 0,
    val timesCorrect: Int = 0,
    val lastAskedAtMs: Long = System.currentTimeMillis()
)

@Entity(tableName = "drama_snippets")
data class DramaSnippetEntity(
    @PrimaryKey val id: String,
    val title: String,
    val sourceType: String, // "srt" or "paste"
    val rawContent: String,
    val cueCount: Int = 0,
    val archived: Boolean = false,
    val addedAtMs: Long = System.currentTimeMillis()
)

@Entity(tableName = "stories")
data class StoryEntity(
    @PrimaryKey val id: String,
    val title: String,
    val koreanTitle: String = "",
    val topic: String,
    val difficulty: String = "Beginner",
    val summary: String,
    val fullKoreanText: String,
    val fullEnglishText: String = "",
    val charactersJson: String = "[]", // JSON array of {nameKo, nameEn, role, action}
    val scenesJson: String = "[]",     // JSON array of {index, heading, koreanText, englishText, isTwistScene}
    val twistMoment: String = "",
    val twistSceneIndex: Int = 0,
    val twistCulprit: String = "",
    val twistMotive: String = "",
    val vocabJson: String = "[]",      // JSON array of {korean, english, grammarNote}
    val source: String = "local",      // "gemini" or "local"
    val createdAtMs: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "story_quiz_questions",
    indices = [Index(value = ["storyId"]), Index(value = ["storyId", "category"])]
)
data class StoryQuizQuestionEntity(
    @PrimaryKey val id: String,
    val storyId: String,
    val category: String, // CHARACTERS, TOPIC, TWIST_LOCATION, TWIST_CULPRIT, KOREAN_VOCAB
    val prompt: String,
    val koreanFocus: String = "",
    val optionsJson: String, // JSON array of strings
    val correctOptionIndex: Int,
    val explanation: String,
    val timesAsked: Int = 0,
    val timesCorrect: Int = 0,
    val lastAskedAtMs: Long = 0L
)

@Entity(
    tableName = "lyric_word_timings",
    indices = [
        Index(value = ["songId", "layerId", "lineIndex"]),
        Index(value = ["songId", "layerId", "lineIndex", "sourceEngine"])
    ]
)
data class WordTimingEntity(
    @PrimaryKey val id: String,
    val songId: String,
    val layerId: String,
    val lineIndex: Int,
    val wordIndex: Int,
    val wordText: String,
    val startMs: Long,
    val endMs: Long,
    val isHangul: Boolean,
    val confidence: Float = 1.0f,
    val sourceEngine: String, // YAML_EXACT, ENERGY_LOCAL, SHERPA_ONNX, WHISPER_CPP
    val elapsedMs: Long = 0L,
    val peakMemMb: Float = 0f,
    val isActive: Boolean = true,
    val updatedAtMs: Long = System.currentTimeMillis()
)

// ------------------------------------------------------------------
// Phase A — Core Brain, Failure Profiles, Local-Only Telemetry & Model Catalog (Room v6)
// ------------------------------------------------------------------

@Entity(
    tableName = "core_words",
    indices = [
        Index(value = ["wordType"]),
        Index(value = ["masteryState"]),
        Index(value = ["syntheticNeeded"]),
        Index(value = ["nextDueMs"])
    ]
)
data class CoreWordEntity(
    @PrimaryKey val id: String,
    val lemmaKo: String,
    val glossEn: String,
    val wordType: String,              // "object" | "action"
    val category: String,              // "desk", "kitchen", "daily", etc.
    val masteryState: String = "new",  // "new" | "learning" | "mastered"
    val seenInObjectMode: Boolean = false,
    val preTestPassed: Boolean = false,
    val dramaClipIdsJson: String = "[]",
    val dramaClipsHeard: Int = 0,
    val emotionTagsJson: String = "[]",
    val syntheticNeeded: Boolean = true,
    val totalAttempts: Int = 0,
    val correctAttempts: Int = 0,
    val lastReviewedMs: Long = 0L,
    val nextDueMs: Long = 0L
)

@Entity(tableName = "failure_profiles")
data class FailureProfileEntity(
    @PrimaryKey val wordId: String,
    val wrongNounCount: Int = 0,
    val wrongParticleCount: Int = 0,
    val wordOrderCount: Int = 0,
    val vowelMisheardCount: Int = 0,
    val hesitationCount: Int = 0,
    val backspaceSpikeCount: Int = 0,
    val lastErrorType: String = "",
    val avgResponseMs: Long = 0L,
    val updatedAtMs: Long = System.currentTimeMillis()
)

/**
 * Strictly local-only interaction telemetry (typing edits, backspaces, retries, puzzle moves).
 * Rolling cap: max 30 days AND max 5,000 rows.
 * NEVER included in cloud backups, Drive AppData export, or AI #2 network payloads.
 */
@Entity(
    tableName = "local_raw_telemetry",
    indices = [
        Index(value = ["createdAtMs"]),
        Index(value = ["wordId"]),
        Index(value = ["sessionId"])
    ]
)
data class LocalRawTelemetryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val wordId: String = "",
    val sessionId: String,
    val mode: String,                  // "object_pretest", "combinatorial", "typing", "speaking", "drama_puzzle", "action_tpr"
    val eventType: String,             // "typing_add", "backspace", "edit", "speaking_retry", "puzzle_move", "attempt_result", "hesitation"
    val numericValue: Float = 0f,
    val errorTag: String = "",
    val isCorrect: Boolean = false,
    val payloadJson: String = "{}",
    val createdAtMs: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "model_catalog",
    indices = [
        Index(value = ["role"]),
        Index(value = ["engineFamily"])
    ]
)
data class ModelCatalogEntity(
    @PrimaryKey val id: String,
    val displayName: String,
    val engineFamily: String,          // "android_on_device", "silero_vad", "whisper_cpp", "sherpa_onnx", "energy_local"
    val role: String,                  // "speech_asr", "vad", "word_align"
    val localPath: String = "",
    val sizeBytes: Long = 0L,
    val estimatedPeakRamMb: Int = 0,
    val isCustom: Boolean = false,
    val isInstalled: Boolean = false,
    val isActive: Boolean = false,
    val sha256: String = "",
    val updatedAtMs: Long = System.currentTimeMillis()
)

// ------------------------------------------------------------------
// Phase B — Unified DramaClip Table (Room v7)
// ------------------------------------------------------------------

@Entity(
    tableName = "drama_clips",
    indices = [
        Index(value = ["episodeId", "orderIndex"]),
        Index(value = ["emotionLabel"])
    ]
)
data class DramaClipEntity(
    @PrimaryKey val clipId: String,
    val episodeId: String,
    val orderIndex: Int = 0,
    val audioUri: String = "",
    val videoUri: String = "",
    val transcriptKo: String = "",
    val wordIdsJson: String = "[]",
    val emotionLabel: String = "neutral",
    val audioOnly: Boolean = false,
    val treeUri: String = "",
    val importedAtMs: Long = System.currentTimeMillis()
)

