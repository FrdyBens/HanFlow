package com.example.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface LessonProgressDao {
    @Query("SELECT * FROM lesson_progress")
    fun observeAll(): Flow<List<LessonProgressEntity>>

    @Query("SELECT * FROM lesson_progress")
    suspend fun getAll(): List<LessonProgressEntity>

    @Query("SELECT * FROM lesson_progress WHERE lessonId = :lessonId LIMIT 1")
    suspend fun getById(lessonId: String): LessonProgressEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: LessonProgressEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entities: List<LessonProgressEntity>)

    @Query("SELECT COUNT(*) FROM lesson_progress WHERE sectorId = :sectorId AND microQuizPassed = 1")
    suspend fun countPassedInSector(sectorId: Int): Int

    @Query("DELETE FROM lesson_progress")
    suspend fun deleteAll()
}

@Dao
interface SectorExamDao {
    @Query("SELECT * FROM sector_exam_progress ORDER BY sectorId ASC")
    fun observeAll(): Flow<List<SectorExamEntity>>

    @Query("SELECT * FROM sector_exam_progress ORDER BY sectorId ASC")
    suspend fun getAll(): List<SectorExamEntity>

    @Query("SELECT * FROM sector_exam_progress WHERE sectorId = :sectorId LIMIT 1")
    suspend fun getBySector(sectorId: Int): SectorExamEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: SectorExamEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entities: List<SectorExamEntity>)

    @Query("DELETE FROM sector_exam_progress")
    suspend fun deleteAll()
}

@Dao
interface SrsDao {
    @Query("SELECT * FROM srs_items ORDER BY nextDueMs ASC")
    fun observeAll(): Flow<List<SrsItemEntity>>

    @Query("SELECT * FROM srs_items ORDER BY nextDueMs ASC")
    suspend fun getAll(): List<SrsItemEntity>

    @Query("SELECT * FROM srs_items WHERE nextDueMs <= :nowMs ORDER BY nextDueMs ASC")
    fun observeDue(nowMs: Long): Flow<List<SrsItemEntity>>

    @Query("SELECT * FROM srs_items WHERE itemId = :itemId LIMIT 1")
    suspend fun getById(itemId: String): SrsItemEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: SrsItemEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<SrsItemEntity>)

    @Query("DELETE FROM srs_items WHERE itemId = :itemId")
    suspend fun deleteById(itemId: String)

    @Query("DELETE FROM srs_items")
    suspend fun deleteAll()
}

@Dao
interface AiCacheDao {
    @Query("SELECT * FROM ai_response_cache WHERE cacheKey = :cacheKey LIMIT 1")
    suspend fun getByKey(cacheKey: String): AiCacheEntity?

    @Query("SELECT * FROM ai_response_cache")
    suspend fun getAll(): List<AiCacheEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entry: AiCacheEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entries: List<AiCacheEntity>)

    @Query("UPDATE ai_response_cache SET hitCount = hitCount + 1 WHERE cacheKey = :cacheKey")
    suspend fun incrementHit(cacheKey: String)

    @Query("SELECT COUNT(*) FROM ai_response_cache")
    fun observeCount(): Flow<Int>

    @Query("SELECT COALESCE(SUM(hitCount), 0) FROM ai_response_cache")
    fun observeTotalHits(): Flow<Int>

    @Query("DELETE FROM ai_response_cache")
    suspend fun clearAll()
}

@Dao
interface UserStatsDao {
    @Query("SELECT * FROM user_stats WHERE id = 1 LIMIT 1")
    fun observeStats(): Flow<UserStatsEntity?>

    @Query("SELECT * FROM user_stats WHERE id = 1 LIMIT 1")
    suspend fun getStats(): UserStatsEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(stats: UserStatsEntity)
}

@Dao
interface SongDao {
    @Query("SELECT * FROM song_tracks ORDER BY addedAtMs DESC")
    fun observeAll(): Flow<List<SongTrackEntity>>

    @Query("SELECT * FROM song_tracks ORDER BY addedAtMs DESC")
    suspend fun getAll(): List<SongTrackEntity>

    @Query("SELECT * FROM song_tracks WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): SongTrackEntity?

    @Query("SELECT COUNT(*) FROM song_tracks")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(track: SongTrackEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(tracks: List<SongTrackEntity>)

    @Query("UPDATE song_tracks SET lrcContent = :lrcContent WHERE id = :id")
    suspend fun updateLrc(id: String, lrcContent: String)

    @Query("UPDATE song_tracks SET showRomanization = :enabled WHERE id = :id")
    suspend fun updateRomanization(id: String, enabled: Boolean)

    @Query("UPDATE song_tracks SET timingOffsetMs = :offsetMs WHERE id = :id")
    suspend fun updateTimingOffset(id: String, offsetMs: Long)

    @Query("UPDATE song_tracks SET autoAdvanceOnTap = :enabled WHERE id = :id")
    suspend fun updateAutoAdvance(id: String, enabled: Boolean)

    @Query("UPDATE song_tracks SET title = :title, artist = :artist, durationMs = :durationMs WHERE id = :id")
    suspend fun updateMetadata(id: String, title: String, artist: String, durationMs: Long)

    @Query("DELETE FROM song_tracks WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM song_tracks")
    suspend fun deleteAll()
}

@Dao
interface LyricLayerDao {
    @Query("SELECT * FROM lyric_layers ORDER BY songId ASC, sortOrder ASC, updatedAtMs ASC")
    fun observeAll(): Flow<List<LyricLayerEntity>>

    @Query("SELECT * FROM lyric_layers WHERE songId = :songId ORDER BY isPrimary DESC, sortOrder ASC, updatedAtMs ASC")
    fun observeBySong(songId: String): Flow<List<LyricLayerEntity>>

    @Query("SELECT * FROM lyric_layers ORDER BY songId ASC, sortOrder ASC")
    suspend fun getAll(): List<LyricLayerEntity>

    @Query("SELECT * FROM lyric_layers WHERE songId = :songId ORDER BY isPrimary DESC, sortOrder ASC")
    suspend fun getBySong(songId: String): List<LyricLayerEntity>

    @Query("SELECT * FROM lyric_layers WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): LyricLayerEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(layer: LyricLayerEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(layers: List<LyricLayerEntity>)

    @Query("UPDATE lyric_layers SET isPrimary = CASE WHEN id = :layerId THEN 1 ELSE 0 END WHERE songId = :songId")
    suspend fun setPrimary(songId: String, layerId: String)

    @Query("UPDATE lyric_layers SET isVisible = :visible WHERE id = :layerId")
    suspend fun setVisible(layerId: String, visible: Boolean)

    @Query("UPDATE lyric_layers SET rawContent = :rawContent, format = :format, lineCount = :lineCount, hasWordTiming = :hasWordTiming, updatedAtMs = :updatedAtMs WHERE id = :layerId")
    suspend fun updateContent(layerId: String, rawContent: String, format: String, lineCount: Int, hasWordTiming: Boolean, updatedAtMs: Long)

    @Query("DELETE FROM lyric_layers WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM lyric_layers WHERE songId = :songId")
    suspend fun deleteBySong(songId: String)

    @Query("DELETE FROM lyric_layers")
    suspend fun deleteAll()
}

@Dao
interface SongChallengeHistoryDao {
    @Query("SELECT * FROM song_challenge_history WHERE songId = :songId")
    fun observeBySong(songId: String): Flow<List<SongChallengeHistoryEntity>>

    @Query("SELECT * FROM song_challenge_history WHERE songId = :songId")
    suspend fun getBySong(songId: String): List<SongChallengeHistoryEntity>

    @Query("SELECT * FROM song_challenge_history")
    suspend fun getAll(): List<SongChallengeHistoryEntity>

    @Query("SELECT * FROM song_challenge_history WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): SongChallengeHistoryEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entry: SongChallengeHistoryEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entries: List<SongChallengeHistoryEntity>)

    @Query("DELETE FROM song_challenge_history WHERE songId = :songId")
    suspend fun deleteBySong(songId: String)

    @Query("DELETE FROM song_challenge_history")
    suspend fun deleteAll()
}

@Dao
interface DramaSnippetDao {
    @Query("SELECT * FROM drama_snippets ORDER BY archived ASC, addedAtMs DESC")
    fun observeAll(): Flow<List<DramaSnippetEntity>>

    @Query("SELECT * FROM drama_snippets ORDER BY archived ASC, addedAtMs DESC")
    suspend fun getAll(): List<DramaSnippetEntity>

    @Query("SELECT * FROM drama_snippets WHERE archived = 0 ORDER BY addedAtMs DESC")
    fun observeActive(): Flow<List<DramaSnippetEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(snippet: DramaSnippetEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(snippets: List<DramaSnippetEntity>)

    @Query("UPDATE drama_snippets SET archived = :archived WHERE id = :id")
    suspend fun setArchived(id: String, archived: Boolean)

    @Query("DELETE FROM drama_snippets WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM drama_snippets WHERE archived = 1")
    suspend fun clearArchived()

    @Query("DELETE FROM drama_snippets")
    suspend fun deleteAll()
}

@Dao
interface StoryDao {
    @Query("SELECT * FROM stories ORDER BY createdAtMs DESC")
    fun observeAll(): Flow<List<StoryEntity>>

    @Query("SELECT * FROM stories ORDER BY createdAtMs DESC")
    suspend fun getAll(): List<StoryEntity>

    @Query("SELECT * FROM stories WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): StoryEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(story: StoryEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(stories: List<StoryEntity>)

    @Query("DELETE FROM stories WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM stories")
    suspend fun deleteAll()
}

@Dao
interface StoryQuizDao {
    @Query("SELECT * FROM story_quiz_questions WHERE storyId = :storyId ORDER BY id ASC")
    fun observeByStory(storyId: String): Flow<List<StoryQuizQuestionEntity>>

    @Query("SELECT * FROM story_quiz_questions WHERE storyId = :storyId ORDER BY id ASC")
    suspend fun getByStory(storyId: String): List<StoryQuizQuestionEntity>

    @Query("SELECT * FROM story_quiz_questions WHERE storyId = :storyId AND category = :category ORDER BY id ASC")
    suspend fun getByStoryAndCategory(storyId: String, category: String): List<StoryQuizQuestionEntity>

    @Query("SELECT COUNT(*) FROM story_quiz_questions WHERE storyId = :storyId")
    suspend fun countByStory(storyId: String): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(questions: List<StoryQuizQuestionEntity>)

    @Query(
        """
        UPDATE story_quiz_questions
        SET timesAsked = timesAsked + 1,
            timesCorrect = timesCorrect + :correctIncrement,
            lastAskedAtMs = :nowMs
        WHERE id = :questionId
        """
    )
    suspend fun recordAnswer(questionId: String, correctIncrement: Int, nowMs: Long)

    @Query("UPDATE story_quiz_questions SET timesAsked = 0, timesCorrect = 0, lastAskedAtMs = 0 WHERE storyId = :storyId")
    suspend fun resetProgressForStory(storyId: String)

    @Query("DELETE FROM story_quiz_questions WHERE storyId = :storyId")
    suspend fun deleteByStory(storyId: String)

    @Query("DELETE FROM story_quiz_questions")
    suspend fun deleteAll()
}

@Dao
interface WordTimingDao {
    @Query(
        """
        SELECT * FROM lyric_word_timings
        WHERE songId = :songId AND layerId = :layerId
        ORDER BY lineIndex ASC, sourceEngine ASC, wordIndex ASC
        """
    )
    fun observeBySongAndLayer(songId: String, layerId: String): Flow<List<WordTimingEntity>>

    @Query(
        """
        SELECT * FROM lyric_word_timings
        WHERE songId = :songId AND layerId = :layerId AND lineIndex = :lineIndex
        ORDER BY sourceEngine ASC, wordIndex ASC
        """
    )
    suspend fun getByLine(songId: String, layerId: String, lineIndex: Int): List<WordTimingEntity>

    @Query(
        """
        SELECT * FROM lyric_word_timings
        WHERE songId = :songId AND layerId = :layerId AND lineIndex = :lineIndex AND sourceEngine = :sourceEngine
        ORDER BY wordIndex ASC
        """
    )
    suspend fun getByLineAndEngine(
        songId: String,
        layerId: String,
        lineIndex: Int,
        sourceEngine: String
    ): List<WordTimingEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<WordTimingEntity>)

    @Query(
        """
        DELETE FROM lyric_word_timings
        WHERE songId = :songId AND layerId = :layerId AND lineIndex = :lineIndex AND sourceEngine = :sourceEngine
        """
    )
    suspend fun deleteLineEngine(songId: String, layerId: String, lineIndex: Int, sourceEngine: String)

    @Query(
        """
        UPDATE lyric_word_timings
        SET isActive = CASE WHEN sourceEngine = :sourceEngine THEN 1 ELSE 0 END
        WHERE songId = :songId AND layerId = :layerId AND lineIndex = :lineIndex
        """
    )
    suspend fun activateEngineForLine(songId: String, layerId: String, lineIndex: Int, sourceEngine: String)

    @Query(
        """
        UPDATE lyric_word_timings
        SET isActive = CASE WHEN sourceEngine = :sourceEngine THEN 1 ELSE 0 END
        WHERE songId = :songId AND layerId = :layerId
        """
    )
    suspend fun activateEngineForLayer(songId: String, layerId: String, sourceEngine: String)

    @Query("DELETE FROM lyric_word_timings WHERE layerId = :layerId")
    suspend fun deleteByLayer(layerId: String)

    @Query("DELETE FROM lyric_word_timings WHERE songId = :songId")
    suspend fun deleteBySong(songId: String)

    @Query("DELETE FROM lyric_word_timings")
    suspend fun deleteAll()
}

// ------------------------------------------------------------------
// Phase A DAOs (Room v6)
// ------------------------------------------------------------------

@Dao
interface CoreWordDao {
    @Query("SELECT * FROM core_words ORDER BY wordType DESC, category ASC, id ASC")
    fun observeAll(): Flow<List<CoreWordEntity>>

    @Query("SELECT * FROM core_words ORDER BY wordType DESC, category ASC, id ASC")
    suspend fun getAll(): List<CoreWordEntity>

    @Query("SELECT * FROM core_words WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): CoreWordEntity?

    @Query("SELECT * FROM core_words WHERE wordType = :wordType ORDER BY category ASC, id ASC")
    suspend fun getByType(wordType: String): List<CoreWordEntity>

    @Query("SELECT * FROM core_words WHERE masteryState = :state ORDER BY nextDueMs ASC, id ASC")
    fun observeByMasteryState(state: String): Flow<List<CoreWordEntity>>

    @Query("SELECT COUNT(*) FROM core_words")
    suspend fun count(): Int

    @Query("SELECT COUNT(*) FROM core_words WHERE masteryState = :state")
    fun observeCountByState(state: String): Flow<Int>

    @Query("SELECT COUNT(*) FROM core_words WHERE seenInObjectMode = 1 OR totalAttempts > 0")
    fun observeIntroducedCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM core_words WHERE dramaClipsHeard > 0")
    fun observeHeardInDramaCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM core_words WHERE syntheticNeeded = 1")
    fun observeSyntheticNeededCount(): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnoreAll(words: List<CoreWordEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(word: CoreWordEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(words: List<CoreWordEntity>)

    @Query("UPDATE core_words SET seenInObjectMode = 1 WHERE id = :wordId")
    suspend fun markSeenInObjectMode(wordId: String)

    @Query("UPDATE core_words SET preTestPassed = :passed WHERE id = :wordId")
    suspend fun markPreTestResult(wordId: String, passed: Boolean)

    @Query(
        """
        UPDATE core_words
        SET masteryState = :state,
            totalAttempts = :totalAttempts,
            correctAttempts = :correctAttempts,
            lastReviewedMs = :lastReviewedMs,
            nextDueMs = :nextDueMs
        WHERE id = :wordId
        """
    )
    suspend fun updateProgress(
        wordId: String,
        state: String,
        totalAttempts: Int,
        correctAttempts: Int,
        lastReviewedMs: Long,
        nextDueMs: Long
    )

    @Query(
        """
        UPDATE core_words
        SET dramaClipIdsJson = :clipIdsJson,
            dramaClipsHeard = :clipsHeard,
            emotionTagsJson = :emotionTagsJson,
            syntheticNeeded = :syntheticNeeded
        WHERE id = :wordId
        """
    )
    suspend fun updateDramaCoverage(
        wordId: String,
        clipIdsJson: String,
        clipsHeard: Int,
        emotionTagsJson: String,
        syntheticNeeded: Boolean
    )

    @Query("DELETE FROM core_words")
    suspend fun deleteAll()
}

@Dao
interface FailureProfileDao {
    @Query("SELECT * FROM failure_profiles ORDER BY updatedAtMs DESC")
    fun observeAll(): Flow<List<FailureProfileEntity>>

    @Query("SELECT * FROM failure_profiles WHERE wordId = :wordId LIMIT 1")
    suspend fun getByWordId(wordId: String): FailureProfileEntity?

    @Query(
        """
        SELECT * FROM failure_profiles
        ORDER BY (wrongNounCount + wrongParticleCount + wordOrderCount + vowelMisheardCount + hesitationCount + backspaceSpikeCount) DESC,
                 updatedAtMs DESC
        LIMIT :limit
        """
    )
    suspend fun getTopWeakProfiles(limit: Int = 15): List<FailureProfileEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(profile: FailureProfileEntity)

    @Query("DELETE FROM failure_profiles")
    suspend fun deleteAll()
}

@Dao
interface LocalRawTelemetryDao {
    @Insert
    suspend fun insert(event: LocalRawTelemetryEntity): Long

    @Query("SELECT * FROM local_raw_telemetry ORDER BY createdAtMs DESC, id DESC LIMIT :limit")
    fun observeRecent(limit: Int = 100): Flow<List<LocalRawTelemetryEntity>>

    @Query("SELECT * FROM local_raw_telemetry WHERE createdAtMs >= :sinceMs ORDER BY createdAtMs DESC")
    suspend fun getSince(sinceMs: Long): List<LocalRawTelemetryEntity>

    @Query("SELECT COUNT(*) FROM local_raw_telemetry")
    suspend fun count(): Int

    @Query("SELECT COUNT(*) FROM local_raw_telemetry")
    fun observeCount(): Flow<Int>

    @Query("DELETE FROM local_raw_telemetry WHERE createdAtMs < :cutoffMs")
    suspend fun deleteOlderThan(cutoffMs: Long): Int

    @Query(
        """
        DELETE FROM local_raw_telemetry
        WHERE id NOT IN (
            SELECT id FROM local_raw_telemetry
            ORDER BY createdAtMs DESC, id DESC
            LIMIT :maxRows
        )
        """
    )
    suspend fun trimToMaxRows(maxRows: Int): Int

    @Query("DELETE FROM local_raw_telemetry")
    suspend fun deleteAll()
}

@Dao
interface ModelCatalogDao {
    @Query("SELECT * FROM model_catalog ORDER BY isCustom ASC, role ASC, estimatedPeakRamMb ASC, id ASC")
    fun observeAll(): Flow<List<ModelCatalogEntity>>

    @Query("SELECT * FROM model_catalog ORDER BY isCustom ASC, role ASC, estimatedPeakRamMb ASC, id ASC")
    suspend fun getAll(): List<ModelCatalogEntity>

    @Query("SELECT * FROM model_catalog WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): ModelCatalogEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entry: ModelCatalogEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entries: List<ModelCatalogEntity>)

    @Query("UPDATE model_catalog SET isActive = CASE WHEN id = :modelId THEN 1 ELSE 0 END WHERE role = :role")
    suspend fun setActiveForRole(role: String, modelId: String)

    @Query("UPDATE model_catalog SET isInstalled = :installed, localPath = :localPath, sizeBytes = :sizeBytes, updatedAtMs = :updatedAtMs WHERE id = :id")
    suspend fun updateInstallState(id: String, installed: Boolean, localPath: String, sizeBytes: Long, updatedAtMs: Long)

    @Query("DELETE FROM model_catalog WHERE id = :id")
    suspend fun deleteById(id: String)
}

// ------------------------------------------------------------------
// Phase B DAOs (Room v7)
// ------------------------------------------------------------------

@Dao
interface DramaClipDao {
    @Query("SELECT * FROM drama_clips ORDER BY episodeId ASC, orderIndex ASC")
    fun observeAll(): Flow<List<DramaClipEntity>>

    @Query("SELECT * FROM drama_clips ORDER BY episodeId ASC, orderIndex ASC")
    suspend fun getAll(): List<DramaClipEntity>

    @Query("SELECT * FROM drama_clips WHERE episodeId = :episodeId ORDER BY orderIndex ASC")
    suspend fun getByEpisode(episodeId: String): List<DramaClipEntity>

    @Query("SELECT * FROM drama_clips WHERE clipId = :clipId LIMIT 1")
    suspend fun getById(clipId: String): DramaClipEntity?

    @Query("SELECT * FROM drama_clips WHERE wordIdsJson LIKE :pattern OR transcriptKo LIKE :koPattern ORDER BY episodeId ASC, orderIndex ASC")
    suspend fun findConcordance(pattern: String, koPattern: String): List<DramaClipEntity>

    @Query("SELECT COUNT(*) FROM drama_clips")
    fun observeCount(): Flow<Int>

    @Query("SELECT DISTINCT episodeId FROM drama_clips ORDER BY episodeId ASC")
    fun observeEpisodes(): Flow<List<String>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(clips: List<DramaClipEntity>)

    @Query("UPDATE drama_clips SET audioOnly = :audioOnly WHERE episodeId = :episodeId")
    suspend fun setEpisodeAudioOnly(episodeId: String, audioOnly: Boolean)

    @Query("DELETE FROM drama_clips WHERE episodeId = :episodeId")
    suspend fun deleteByEpisode(episodeId: String)

    @Query("DELETE FROM drama_clips WHERE clipId = :clipId")
    suspend fun deleteById(clipId: String)

    @Query("DELETE FROM drama_clips")
    suspend fun deleteAll()
}

