package com.example.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        LessonProgressEntity::class,
        SectorExamEntity::class,
        SrsItemEntity::class,
        AiCacheEntity::class,
        UserStatsEntity::class,
        SongTrackEntity::class,
        LyricLayerEntity::class,
        SongChallengeHistoryEntity::class,
        DramaSnippetEntity::class,
        StoryEntity::class,
        StoryQuizQuestionEntity::class,
        WordTimingEntity::class,
        CoreWordEntity::class,
        FailureProfileEntity::class,
        LocalRawTelemetryEntity::class,
        ModelCatalogEntity::class,
        DramaClipEntity::class
    ],
    version = 7,
    exportSchema = false
)
abstract class HanFlowDatabase : RoomDatabase() {
    abstract fun lessonProgressDao(): LessonProgressDao
    abstract fun sectorExamDao(): SectorExamDao
    abstract fun srsDao(): SrsDao
    abstract fun aiCacheDao(): AiCacheDao
    abstract fun userStatsDao(): UserStatsDao
    abstract fun songDao(): SongDao
    abstract fun lyricLayerDao(): LyricLayerDao
    abstract fun songChallengeHistoryDao(): SongChallengeHistoryDao
    abstract fun dramaSnippetDao(): DramaSnippetDao
    abstract fun storyDao(): StoryDao
    abstract fun storyQuizDao(): StoryQuizDao
    abstract fun wordTimingDao(): WordTimingDao
    abstract fun coreWordDao(): CoreWordDao
    abstract fun failureProfileDao(): FailureProfileDao
    abstract fun localRawTelemetryDao(): LocalRawTelemetryDao
    abstract fun modelCatalogDao(): ModelCatalogDao
    abstract fun dramaClipDao(): DramaClipDao

    companion object {
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `song_tracks` (
                        `id` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `artist` TEXT NOT NULL,
                        `audioUri` TEXT NOT NULL,
                        `durationMs` INTEGER NOT NULL,
                        `lrcContent` TEXT NOT NULL,
                        `showRomanization` INTEGER NOT NULL,
                        `addedAtMs` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `drama_snippets` (
                        `id` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `sourceType` TEXT NOT NULL,
                        `rawContent` TEXT NOT NULL,
                        `cueCount` INTEGER NOT NULL,
                        `archived` INTEGER NOT NULL,
                        `addedAtMs` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `song_tracks` ADD COLUMN `timingOffsetMs` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `song_tracks` ADD COLUMN `autoAdvanceOnTap` INTEGER NOT NULL DEFAULT 0")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `lyric_layers` (
                        `id` TEXT NOT NULL,
                        `songId` TEXT NOT NULL,
                        `name` TEXT NOT NULL,
                        `languageTag` TEXT NOT NULL,
                        `format` TEXT NOT NULL,
                        `rawContent` TEXT NOT NULL,
                        `isPrimary` INTEGER NOT NULL,
                        `isVisible` INTEGER NOT NULL,
                        `hasWordTiming` INTEGER NOT NULL,
                        `lineCount` INTEGER NOT NULL,
                        `sortOrder` INTEGER NOT NULL,
                        `updatedAtMs` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_lyric_layers_songId` ON `lyric_layers` (`songId`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `song_challenge_history` (
                        `id` TEXT NOT NULL,
                        `songId` TEXT NOT NULL,
                        `lineKey` TEXT NOT NULL,
                        `challengeType` TEXT NOT NULL,
                        `timesAsked` INTEGER NOT NULL,
                        `timesCorrect` INTEGER NOT NULL,
                        `lastAskedAtMs` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_song_challenge_history_songId` ON `song_challenge_history` (`songId`)")

                // Preserve any existing single-track LRC lyrics by promoting them into lyric_layers
                db.query("SELECT `id`, `lrcContent`, `addedAtMs` FROM `song_tracks` WHERE TRIM(`lrcContent`) != ''").use { cursor ->
                    while (cursor.moveToNext()) {
                        val songId = cursor.getString(0)
                        val lrc = cursor.getString(1)
                        val addedAt = cursor.getLong(2)
                        val approxLines = lrc.lines().count { it.contains("]") && it.substringAfterLast("]").isNotBlank() }
                        db.execSQL(
                            """
                            INSERT OR IGNORE INTO `lyric_layers`
                            (`id`, `songId`, `name`, `languageTag`, `format`, `rawContent`, `isPrimary`, `isVisible`, `hasWordTiming`, `lineCount`, `sortOrder`, `updatedAtMs`)
                            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                            """.trimIndent(),
                            arrayOf<Any?>(
                                "layer_migrated_$songId",
                                songId,
                                "Original (LRC)",
                                "ko",
                                "lrc",
                                lrc,
                                1,
                                1,
                                0,
                                approxLines,
                                0,
                                addedAt
                            )
                        )
                    }
                }
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `stories` (
                        `id` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `koreanTitle` TEXT NOT NULL,
                        `topic` TEXT NOT NULL,
                        `difficulty` TEXT NOT NULL,
                        `summary` TEXT NOT NULL,
                        `fullKoreanText` TEXT NOT NULL,
                        `fullEnglishText` TEXT NOT NULL,
                        `charactersJson` TEXT NOT NULL,
                        `scenesJson` TEXT NOT NULL,
                        `twistMoment` TEXT NOT NULL,
                        `twistSceneIndex` INTEGER NOT NULL,
                        `twistCulprit` TEXT NOT NULL,
                        `twistMotive` TEXT NOT NULL,
                        `vocabJson` TEXT NOT NULL,
                        `source` TEXT NOT NULL,
                        `createdAtMs` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `story_quiz_questions` (
                        `id` TEXT NOT NULL,
                        `storyId` TEXT NOT NULL,
                        `category` TEXT NOT NULL,
                        `prompt` TEXT NOT NULL,
                        `koreanFocus` TEXT NOT NULL,
                        `optionsJson` TEXT NOT NULL,
                        `correctOptionIndex` INTEGER NOT NULL,
                        `explanation` TEXT NOT NULL,
                        `timesAsked` INTEGER NOT NULL,
                        `timesCorrect` INTEGER NOT NULL,
                        `lastAskedAtMs` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_story_quiz_questions_storyId` ON `story_quiz_questions` (`storyId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_story_quiz_questions_storyId_category` ON `story_quiz_questions` (`storyId`, `category`)")
            }
        }

        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `lyric_word_timings` (
                        `id` TEXT NOT NULL,
                        `songId` TEXT NOT NULL,
                        `layerId` TEXT NOT NULL,
                        `lineIndex` INTEGER NOT NULL,
                        `wordIndex` INTEGER NOT NULL,
                        `wordText` TEXT NOT NULL,
                        `startMs` INTEGER NOT NULL,
                        `endMs` INTEGER NOT NULL,
                        `isHangul` INTEGER NOT NULL,
                        `confidence` REAL NOT NULL,
                        `sourceEngine` TEXT NOT NULL,
                        `elapsedMs` INTEGER NOT NULL,
                        `peakMemMb` REAL NOT NULL,
                        `isActive` INTEGER NOT NULL,
                        `updatedAtMs` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_lyric_word_timings_songId_layerId_lineIndex` ON `lyric_word_timings` (`songId`, `layerId`, `lineIndex`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_lyric_word_timings_songId_layerId_lineIndex_sourceEngine` ON `lyric_word_timings` (`songId`, `layerId`, `lineIndex`, `sourceEngine`)")
            }
        }

        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `core_words` (
                        `id` TEXT NOT NULL,
                        `lemmaKo` TEXT NOT NULL,
                        `glossEn` TEXT NOT NULL,
                        `wordType` TEXT NOT NULL,
                        `category` TEXT NOT NULL,
                        `masteryState` TEXT NOT NULL,
                        `seenInObjectMode` INTEGER NOT NULL,
                        `preTestPassed` INTEGER NOT NULL,
                        `dramaClipIdsJson` TEXT NOT NULL,
                        `dramaClipsHeard` INTEGER NOT NULL,
                        `emotionTagsJson` TEXT NOT NULL,
                        `syntheticNeeded` INTEGER NOT NULL,
                        `totalAttempts` INTEGER NOT NULL,
                        `correctAttempts` INTEGER NOT NULL,
                        `lastReviewedMs` INTEGER NOT NULL,
                        `nextDueMs` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_core_words_wordType` ON `core_words` (`wordType`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_core_words_masteryState` ON `core_words` (`masteryState`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_core_words_syntheticNeeded` ON `core_words` (`syntheticNeeded`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_core_words_nextDueMs` ON `core_words` (`nextDueMs`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `failure_profiles` (
                        `wordId` TEXT NOT NULL,
                        `wrongNounCount` INTEGER NOT NULL,
                        `wrongParticleCount` INTEGER NOT NULL,
                        `wordOrderCount` INTEGER NOT NULL,
                        `vowelMisheardCount` INTEGER NOT NULL,
                        `hesitationCount` INTEGER NOT NULL,
                        `backspaceSpikeCount` INTEGER NOT NULL,
                        `lastErrorType` TEXT NOT NULL,
                        `avgResponseMs` INTEGER NOT NULL,
                        `updatedAtMs` INTEGER NOT NULL,
                        PRIMARY KEY(`wordId`)
                    )
                    """.trimIndent()
                )

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `local_raw_telemetry` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `wordId` TEXT NOT NULL,
                        `sessionId` TEXT NOT NULL,
                        `mode` TEXT NOT NULL,
                        `eventType` TEXT NOT NULL,
                        `numericValue` REAL NOT NULL,
                        `errorTag` TEXT NOT NULL,
                        `isCorrect` INTEGER NOT NULL,
                        `payloadJson` TEXT NOT NULL,
                        `createdAtMs` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_local_raw_telemetry_createdAtMs` ON `local_raw_telemetry` (`createdAtMs`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_local_raw_telemetry_wordId` ON `local_raw_telemetry` (`wordId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_local_raw_telemetry_sessionId` ON `local_raw_telemetry` (`sessionId`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `model_catalog` (
                        `id` TEXT NOT NULL,
                        `displayName` TEXT NOT NULL,
                        `engineFamily` TEXT NOT NULL,
                        `role` TEXT NOT NULL,
                        `localPath` TEXT NOT NULL,
                        `sizeBytes` INTEGER NOT NULL,
                        `estimatedPeakRamMb` INTEGER NOT NULL,
                        `isCustom` INTEGER NOT NULL,
                        `isInstalled` INTEGER NOT NULL,
                        `isActive` INTEGER NOT NULL,
                        `sha256` TEXT NOT NULL,
                        `updatedAtMs` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_model_catalog_role` ON `model_catalog` (`role`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_model_catalog_engineFamily` ON `model_catalog` (`engineFamily`)")
            }
        }

        val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `drama_clips` (
                        `clipId` TEXT NOT NULL,
                        `episodeId` TEXT NOT NULL,
                        `orderIndex` INTEGER NOT NULL,
                        `audioUri` TEXT NOT NULL,
                        `videoUri` TEXT NOT NULL,
                        `transcriptKo` TEXT NOT NULL,
                        `wordIdsJson` TEXT NOT NULL,
                        `emotionLabel` TEXT NOT NULL,
                        `audioOnly` INTEGER NOT NULL,
                        `treeUri` TEXT NOT NULL,
                        `importedAtMs` INTEGER NOT NULL,
                        PRIMARY KEY(`clipId`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_drama_clips_episodeId_orderIndex` ON `drama_clips` (`episodeId`, `orderIndex`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_drama_clips_emotionLabel` ON `drama_clips` (`emotionLabel`)")
            }
        }

        @Volatile
        private var INSTANCE: HanFlowDatabase? = null

        fun getInstance(context: Context): HanFlowDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    HanFlowDatabase::class.java,
                    "hanflow.db"
                )
                    .addMigrations(
                        MIGRATION_1_2,
                        MIGRATION_2_3,
                        MIGRATION_3_4,
                        MIGRATION_4_5,
                        MIGRATION_5_6,
                        MIGRATION_6_7
                    )
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}

