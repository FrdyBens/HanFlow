package com.example.data.backup

import androidx.room.withTransaction
import com.example.data.db.AiCacheEntity
import com.example.data.db.DramaSnippetEntity
import com.example.data.db.HanFlowDatabase
import com.example.data.db.LessonProgressEntity
import com.example.data.db.LyricLayerEntity
import com.example.data.db.SectorExamEntity
import com.example.data.db.SongChallengeHistoryEntity
import com.example.data.db.SongTrackEntity
import com.example.data.db.SrsItemEntity
import com.example.data.db.UserStatsEntity
import com.example.data.settings.GradingMode
import com.example.data.settings.SettingsRepository
import com.example.data.settings.UserSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

enum class RestoreMode(val label: String, val description: String) {
    MERGE("Merge", "Add or update records from the backup while keeping existing local items."),
    REPLACE("Replace", "Clear local tables first and restore the exact backup snapshot.")
}

data class BackupSummary(
    val schemaVersion: Int,
    val createdAtMs: Long,
    val totalRecords: Int,
    val songCount: Int,
    val layerCount: Int,
    val srsCount: Int,
    val includedApiKey: Boolean,
    val sizeBytes: Long
)

data class RestoreSummary(
    val mode: RestoreMode,
    val schemaVersion: Int,
    val lessonCount: Int,
    val songCount: Int,
    val layerCount: Int,
    val srsCount: Int,
    val dramaCount: Int,
    val challengeHistoryCount: Int,
    val restoredApiKey: Boolean
)

/**
 * Versioned full-app JSON backup & restore engine covering core learning/media Room tables + DataStore settings.
 * `local_raw_telemetry` (raw typing/retry/puzzle logs) is STRICTLY excluded from all backups and cloud sync.
 * Gemini API key is NEVER included unless the user explicitly checks "Include API key in local backup".
 */
class BackupManager(
    private val db: HanFlowDatabase,
    private val settingsRepo: SettingsRepository
) {
    suspend fun buildBackupJson(
        currentSettings: UserSettings,
        includeApiKey: Boolean = false
    ): Pair<String, BackupSummary> = withContext(Dispatchers.IO) {
        val lessons = db.lessonProgressDao().getAll()
        val exams = db.sectorExamDao().getAll()
        val srs = db.srsDao().getAll()
        val cache = db.aiCacheDao().getAll()
        val stats = db.userStatsDao().getStats()
        val songs = db.songDao().getAll()
        val layers = db.lyricLayerDao().getAll()
        val challenges = db.songChallengeHistoryDao().getAll()
        val dramas = db.dramaSnippetDao().getAll()

        val nowMs = System.currentTimeMillis()
        val root = JSONObject().apply {
            put("app", "HanFlow")
            put("schemaVersion", SCHEMA_VERSION)
            put("createdAtMs", nowMs)
            put("includesApiKey", includeApiKey && currentSettings.hasApiKey)
            put("settings", encodeSettings(currentSettings, includeApiKey))
            put("tables", JSONObject().apply {
                put("lesson_progress", JSONArray().apply { lessons.forEach { put(encodeLesson(it)) } })
                put("sector_exam_progress", JSONArray().apply { exams.forEach { put(encodeExam(it)) } })
                put("srs_items", JSONArray().apply { srs.forEach { put(encodeSrs(it)) } })
                put("ai_response_cache", JSONArray().apply { cache.forEach { put(encodeCache(it)) } })
                if (stats != null) put("user_stats", encodeStats(stats))
                put("song_tracks", JSONArray().apply { songs.forEach { put(encodeSong(it)) } })
                put("lyric_layers", JSONArray().apply { layers.forEach { put(encodeLayer(it)) } })
                put("song_challenge_history", JSONArray().apply { challenges.forEach { put(encodeChallenge(it)) } })
                put("drama_snippets", JSONArray().apply { dramas.forEach { put(encodeDrama(it)) } })
            })
        }

        val json = root.toString(2)
        val summary = BackupSummary(
            schemaVersion = SCHEMA_VERSION,
            createdAtMs = nowMs,
            totalRecords = lessons.size + exams.size + srs.size + cache.size +
                (if (stats != null) 1 else 0) + songs.size + layers.size + challenges.size + dramas.size,
            songCount = songs.size,
            layerCount = layers.size,
            srsCount = srs.size,
            includedApiKey = includeApiKey && currentSettings.hasApiKey,
            sizeBytes = json.toByteArray(Charsets.UTF_8).size.toLong()
        )
        json to summary
    }

    suspend fun restoreBackupJson(
        rawJson: String,
        mode: RestoreMode
    ): Result<RestoreSummary> = withContext(Dispatchers.IO) {
        try {
            val root = JSONObject(rawJson)
            val appName = root.optString("app", "")
            if (appName.isNotBlank() && appName != "HanFlow") {
                return@withContext Result.failure(IllegalArgumentException("Not a HanFlow backup archive."))
            }
            val version = root.optInt("schemaVersion", 0)
            if (version <= 0 || version > SCHEMA_VERSION) {
                return@withContext Result.failure(
                    IllegalArgumentException("Unsupported backup schemaVersion=$version (supported: 1..$SCHEMA_VERSION).")
                )
            }
            val tables = root.optJSONObject("tables")
                ?: return@withContext Result.failure(IllegalArgumentException("Backup is missing 'tables' payload."))

            val lessons = decodeList(tables.optJSONArray("lesson_progress"), ::decodeLesson)
            val exams = decodeList(tables.optJSONArray("sector_exam_progress"), ::decodeExam)
            val srs = decodeList(tables.optJSONArray("srs_items"), ::decodeSrs)
            val cache = decodeList(tables.optJSONArray("ai_response_cache"), ::decodeCache)
            val stats = tables.optJSONObject("user_stats")?.let(::decodeStats)
            val songs = decodeList(tables.optJSONArray("song_tracks"), ::decodeSong)
            val layers = decodeList(tables.optJSONArray("lyric_layers"), ::decodeLayer)
            val challenges = decodeList(tables.optJSONArray("song_challenge_history"), ::decodeChallenge)
            val dramas = decodeList(tables.optJSONArray("drama_snippets"), ::decodeDrama)

            db.withTransaction {
                if (mode == RestoreMode.REPLACE) {
                    db.lessonProgressDao().deleteAll()
                    db.sectorExamDao().deleteAll()
                    db.srsDao().deleteAll()
                    db.aiCacheDao().clearAll()
                    db.lyricLayerDao().deleteAll()
                    db.songChallengeHistoryDao().deleteAll()
                    db.songDao().deleteAll()
                    db.dramaSnippetDao().deleteAll()
                }
                if (lessons.isNotEmpty()) db.lessonProgressDao().upsertAll(lessons)
                if (exams.isNotEmpty()) db.sectorExamDao().upsertAll(exams)
                if (srs.isNotEmpty()) db.srsDao().upsertAll(srs)
                if (cache.isNotEmpty()) db.aiCacheDao().upsertAll(cache)
                if (stats != null) {
                    if (mode == RestoreMode.REPLACE) {
                        db.userStatsDao().upsert(stats)
                    } else {
                        val cur = db.userStatsDao().getStats()
                        if (cur == null) {
                            db.userStatsDao().upsert(stats)
                        } else {
                            db.userStatsDao().upsert(
                                cur.copy(
                                    totalXp = maxOf(cur.totalXp, stats.totalXp),
                                    streakDays = maxOf(cur.streakDays, stats.streakDays),
                                    lastStudyEpochDay = maxOf(cur.lastStudyEpochDay, stats.lastStudyEpochDay),
                                    tokensSavedCount = maxOf(cur.tokensSavedCount, stats.tokensSavedCount),
                                    cachedHitsCount = maxOf(cur.cachedHitsCount, stats.cachedHitsCount)
                                )
                            )
                        }
                    }
                }
                if (songs.isNotEmpty()) db.songDao().upsertAll(songs)
                if (layers.isNotEmpty()) db.lyricLayerDao().upsertAll(layers)
                if (challenges.isNotEmpty()) db.songChallengeHistoryDao().upsertAll(challenges)
                if (dramas.isNotEmpty()) db.dramaSnippetDao().upsertAll(dramas)
            }

            var restoredApiKey = false
            root.optJSONObject("settings")?.let { s ->
                s.optString("selectedModel").takeIf { it.isNotBlank() }?.let { settingsRepo.setSelectedModel(it) }
                if (s.has("cachedModelsJson")) settingsRepo.setCachedModelsJson(s.optString("cachedModelsJson"))
                s.optString("gradingMode").takeIf { it.isNotBlank() }?.let { raw ->
                    runCatching { GradingMode.valueOf(raw) }.getOrNull()?.let { settingsRepo.setGradingMode(it) }
                }
                if (s.has("showRomanization")) settingsRepo.setShowRomanization(s.optBoolean("showRomanization"))
                if (s.has("speechSpeed")) settingsRepo.setSpeechSpeed(s.optDouble("speechSpeed", 1.0).toFloat())
                if (s.has("muteOfflineAlerts")) settingsRepo.setMuteOfflineAlerts(s.optBoolean("muteOfflineAlerts"))
                if (s.has("googleWebClientId")) settingsRepo.setGoogleWebClientId(s.optString("googleWebClientId"))
                val apiKey = s.optString("geminiApiKey", "").trim()
                if (apiKey.isNotEmpty()) {
                    settingsRepo.saveApiKey(apiKey)
                    restoredApiKey = true
                }
            }

            Result.success(
                RestoreSummary(
                    mode = mode,
                    schemaVersion = version,
                    lessonCount = lessons.size,
                    songCount = songs.size,
                    layerCount = layers.size,
                    srsCount = srs.size,
                    dramaCount = dramas.size,
                    challengeHistoryCount = challenges.size,
                    restoredApiKey = restoredApiKey
                )
            )
        } catch (e: Exception) {
            Result.failure(IllegalArgumentException("Restore failed: ${e.message ?: "Invalid JSON backup"}"))
        }
    }

    private fun encodeSettings(s: UserSettings, includeApiKey: Boolean) = JSONObject().apply {
        put("selectedModel", s.selectedModel)
        put("cachedModelsJson", s.cachedModelsJson)
        put("gradingMode", s.gradingMode.name)
        put("showRomanization", s.showRomanization)
        put("speechSpeed", s.speechSpeed.toDouble())
        put("muteOfflineAlerts", s.muteOfflineAlerts)
        put("googleWebClientId", s.googleWebClientId)
        if (includeApiKey && s.hasApiKey) {
            put("geminiApiKey", s.apiKey)
        }
    }

    private fun encodeLesson(e: LessonProgressEntity) = JSONObject().apply {
        put("lessonId", e.lessonId)
        put("sectorId", e.sectorId)
        put("completed", e.completed)
        put("bestScorePercent", e.bestScorePercent)
        put("microQuizPassed", e.microQuizPassed)
        put("attempts", e.attempts)
        put("updatedAtMs", e.updatedAtMs)
    }

    private fun decodeLesson(o: JSONObject) = LessonProgressEntity(
        lessonId = o.getString("lessonId"),
        sectorId = o.optInt("sectorId", 1),
        completed = o.optBoolean("completed", false),
        bestScorePercent = o.optInt("bestScorePercent", 0),
        microQuizPassed = o.optBoolean("microQuizPassed", false),
        attempts = o.optInt("attempts", 0),
        updatedAtMs = o.optLong("updatedAtMs", System.currentTimeMillis())
    )

    private fun encodeExam(e: SectorExamEntity) = JSONObject().apply {
        put("sectorId", e.sectorId)
        put("unlocked", e.unlocked)
        put("passed", e.passed)
        put("bestScorePercent", e.bestScorePercent)
        put("attempts", e.attempts)
        put("updatedAtMs", e.updatedAtMs)
    }

    private fun decodeExam(o: JSONObject) = SectorExamEntity(
        sectorId = o.getInt("sectorId"),
        unlocked = o.optBoolean("unlocked", false),
        passed = o.optBoolean("passed", false),
        bestScorePercent = o.optInt("bestScorePercent", 0),
        attempts = o.optInt("attempts", 0),
        updatedAtMs = o.optLong("updatedAtMs", System.currentTimeMillis())
    )

    private fun encodeSrs(e: SrsItemEntity) = JSONObject().apply {
        put("itemId", e.itemId)
        put("prompt", e.prompt)
        put("targetKorean", e.targetKorean)
        put("meaningEnglish", e.meaningEnglish)
        put("category", e.category)
        put("hint", e.hint)
        put("repetition", e.repetition)
        put("intervalMinutes", e.intervalMinutes)
        put("easeFactor", e.easeFactor)
        put("nextDueMs", e.nextDueMs)
        put("lapses", e.lapses)
        put("lastReviewedMs", e.lastReviewedMs)
    }

    private fun decodeSrs(o: JSONObject) = SrsItemEntity(
        itemId = o.getString("itemId"),
        prompt = o.optString("prompt", ""),
        targetKorean = o.optString("targetKorean", ""),
        meaningEnglish = o.optString("meaningEnglish", ""),
        category = o.optString("category", "quiz"),
        hint = o.optString("hint", ""),
        repetition = o.optInt("repetition", 0),
        intervalMinutes = o.optLong("intervalMinutes", 10L),
        easeFactor = o.optDouble("easeFactor", 2.5),
        nextDueMs = o.optLong("nextDueMs", System.currentTimeMillis()),
        lapses = o.optInt("lapses", 0),
        lastReviewedMs = o.optLong("lastReviewedMs", System.currentTimeMillis())
    )

    private fun encodeCache(e: AiCacheEntity) = JSONObject().apply {
        put("cacheKey", e.cacheKey)
        put("mode", e.mode)
        put("sourceLang", e.sourceLang)
        put("targetLang", e.targetLang)
        put("formality", e.formality)
        put("inputHash", e.inputHash)
        put("responseJson", e.responseJson)
        put("provider", e.provider)
        put("hitCount", e.hitCount)
        put("createdAtMs", e.createdAtMs)
    }

    private fun decodeCache(o: JSONObject) = AiCacheEntity(
        cacheKey = o.getString("cacheKey"),
        mode = o.optString("mode", ""),
        sourceLang = o.optString("sourceLang", ""),
        targetLang = o.optString("targetLang", ""),
        formality = o.optString("formality", ""),
        inputHash = o.optString("inputHash", ""),
        responseJson = o.optString("responseJson", "{}"),
        provider = o.optString("provider", "gemini"),
        hitCount = o.optInt("hitCount", 0),
        createdAtMs = o.optLong("createdAtMs", System.currentTimeMillis())
    )

    private fun encodeStats(e: UserStatsEntity) = JSONObject().apply {
        put("id", e.id)
        put("totalXp", e.totalXp)
        put("streakDays", e.streakDays)
        put("lastStudyEpochDay", e.lastStudyEpochDay)
        put("tokensSavedCount", e.tokensSavedCount)
        put("cachedHitsCount", e.cachedHitsCount)
    }

    private fun decodeStats(o: JSONObject) = UserStatsEntity(
        id = o.optInt("id", 1),
        totalXp = o.optInt("totalXp", 0),
        streakDays = o.optInt("streakDays", 0),
        lastStudyEpochDay = o.optLong("lastStudyEpochDay", 0L),
        tokensSavedCount = o.optInt("tokensSavedCount", 0),
        cachedHitsCount = o.optInt("cachedHitsCount", 0)
    )

    private fun encodeSong(e: SongTrackEntity) = JSONObject().apply {
        put("id", e.id)
        put("title", e.title)
        put("artist", e.artist)
        put("audioUri", e.audioUri)
        put("durationMs", e.durationMs)
        put("lrcContent", e.lrcContent)
        put("showRomanization", e.showRomanization)
        put("timingOffsetMs", e.timingOffsetMs)
        put("autoAdvanceOnTap", e.autoAdvanceOnTap)
        put("addedAtMs", e.addedAtMs)
    }

    private fun decodeSong(o: JSONObject) = SongTrackEntity(
        id = o.getString("id"),
        title = o.optString("title", "Untitled Track"),
        artist = o.optString("artist", ""),
        audioUri = o.optString("audioUri", ""),
        durationMs = o.optLong("durationMs", 0L),
        lrcContent = o.optString("lrcContent", ""),
        showRomanization = o.optBoolean("showRomanization", false),
        timingOffsetMs = o.optLong("timingOffsetMs", 0L),
        autoAdvanceOnTap = o.optBoolean("autoAdvanceOnTap", false),
        addedAtMs = o.optLong("addedAtMs", System.currentTimeMillis())
    )

    private fun encodeLayer(e: LyricLayerEntity) = JSONObject().apply {
        put("id", e.id)
        put("songId", e.songId)
        put("name", e.name)
        put("languageTag", e.languageTag)
        put("format", e.format)
        put("rawContent", e.rawContent)
        put("isPrimary", e.isPrimary)
        put("isVisible", e.isVisible)
        put("hasWordTiming", e.hasWordTiming)
        put("lineCount", e.lineCount)
        put("sortOrder", e.sortOrder)
        put("updatedAtMs", e.updatedAtMs)
    }

    private fun decodeLayer(o: JSONObject) = LyricLayerEntity(
        id = o.getString("id"),
        songId = o.getString("songId"),
        name = o.optString("name", "Lyrics"),
        languageTag = o.optString("languageTag", "ko"),
        format = o.optString("format", "plain"),
        rawContent = o.optString("rawContent", ""),
        isPrimary = o.optBoolean("isPrimary", false),
        isVisible = o.optBoolean("isVisible", true),
        hasWordTiming = o.optBoolean("hasWordTiming", false),
        lineCount = o.optInt("lineCount", 0),
        sortOrder = o.optInt("sortOrder", 0),
        updatedAtMs = o.optLong("updatedAtMs", System.currentTimeMillis())
    )

    private fun encodeChallenge(e: SongChallengeHistoryEntity) = JSONObject().apply {
        put("id", e.id)
        put("songId", e.songId)
        put("lineKey", e.lineKey)
        put("challengeType", e.challengeType)
        put("timesAsked", e.timesAsked)
        put("timesCorrect", e.timesCorrect)
        put("lastAskedAtMs", e.lastAskedAtMs)
    }

    private fun decodeChallenge(o: JSONObject) = SongChallengeHistoryEntity(
        id = o.getString("id"),
        songId = o.getString("songId"),
        lineKey = o.optString("lineKey", ""),
        challengeType = o.optString("challengeType", "SHADOWING_RECALL"),
        timesAsked = o.optInt("timesAsked", 0),
        timesCorrect = o.optInt("timesCorrect", 0),
        lastAskedAtMs = o.optLong("lastAskedAtMs", System.currentTimeMillis())
    )

    private fun encodeDrama(e: DramaSnippetEntity) = JSONObject().apply {
        put("id", e.id)
        put("title", e.title)
        put("sourceType", e.sourceType)
        put("rawContent", e.rawContent)
        put("cueCount", e.cueCount)
        put("archived", e.archived)
        put("addedAtMs", e.addedAtMs)
    }

    private fun decodeDrama(o: JSONObject) = DramaSnippetEntity(
        id = o.getString("id"),
        title = o.optString("title", "Drama Snippet"),
        sourceType = o.optString("sourceType", "paste"),
        rawContent = o.optString("rawContent", ""),
        cueCount = o.optInt("cueCount", 0),
        archived = o.optBoolean("archived", false),
        addedAtMs = o.optLong("addedAtMs", System.currentTimeMillis())
    )

    private fun <T> decodeList(arr: JSONArray?, decoder: (JSONObject) -> T): List<T> {
        if (arr == null) return emptyList()
        val out = mutableListOf<T>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            runCatching { decoder(obj) }.getOrNull()?.let { out.add(it) }
        }
        return out
    }

    companion object {
        const val SCHEMA_VERSION = 1
        const val BACKUP_FILE_NAME = "hanflow_backup.json"
    }
}
