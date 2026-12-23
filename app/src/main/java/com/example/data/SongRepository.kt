package com.example.data

import android.content.Context
import com.example.data.db.DramaSnippetDao
import com.example.data.db.DramaSnippetEntity
import com.example.data.db.LyricLayerDao
import com.example.data.db.LyricLayerEntity
import com.example.data.db.SongChallengeHistoryDao
import com.example.data.db.SongChallengeHistoryEntity
import com.example.data.db.SongDao
import com.example.data.db.SongTrackEntity
import kotlinx.coroutines.flow.Flow
import java.io.File
import java.util.UUID

/**
 * Pure-Kotlin helper describing the unlimited local BYOS track library.
 * Kept for UI labeling and testability after removing the 20-track cap.
 */
object SongLibraryCap {
    const val IS_UNLIMITED = true

    fun canImportMore(@Suppress("UNUSED_PARAMETER") currentCount: Int): Boolean = true

    fun badgeLabel(currentCount: Int): String =
        if (currentCount == 1) "1 track" else "$currentCount tracks"

    fun statusGuidance(currentCount: Int): String = when (currentCount) {
        0 -> "Unlimited local tracks via Android file picker (zero broad storage permissions)."
        1 -> "1 local track imported — unlimited library enabled."
        else -> "$currentCount local tracks imported — unlimited library enabled."
    }
}

sealed class ImportTrackResult {
    data class Success(val track: SongTrackEntity) : ImportTrackResult()
}

/**
 * Repository encapsulating unlimited local BYOS song tracks, multi-layer lyrics,
 * internal lyric backup copies, post-song challenge history, and drama snippets.
 */
class SongRepository(
    private val songDao: SongDao,
    private val lyricLayerDao: LyricLayerDao,
    private val challengeHistoryDao: SongChallengeHistoryDao,
    private val dramaSnippetDao: DramaSnippetDao,
    private val appContext: Context? = null
) {
    val allSongs: Flow<List<SongTrackEntity>> = songDao.observeAll()
    val allLyricLayers: Flow<List<LyricLayerEntity>> = lyricLayerDao.observeAll()
    val allSnippets: Flow<List<DramaSnippetEntity>> = dramaSnippetDao.observeAll()
    val activeSnippets: Flow<List<DramaSnippetEntity>> = dramaSnippetDao.observeActive()

    fun observeLayersForSong(songId: String): Flow<List<LyricLayerEntity>> =
        lyricLayerDao.observeBySong(songId)

    fun observeChallengeHistory(songId: String): Flow<List<SongChallengeHistoryEntity>> =
        challengeHistoryDao.observeBySong(songId)

    suspend fun importSong(
        title: String,
        artist: String,
        audioUri: String,
        durationMs: Long = 0L,
        lrcContent: String = ""
    ): ImportTrackResult {
        val cleanTitle = title.trim().ifBlank { "Untitled Track" }
        val track = SongTrackEntity(
            id = "song_${UUID.randomUUID().toString().take(12)}",
            title = cleanTitle,
            artist = artist.trim(),
            audioUri = audioUri,
            durationMs = durationMs.coerceAtLeast(0L),
            lrcContent = lrcContent,
            showRomanization = false,
            timingOffsetMs = 0L,
            autoAdvanceOnTap = false
        )
        songDao.upsert(track)
        if (lrcContent.isNotBlank()) {
            saveOrUpdateLyricLayer(
                songId = track.id,
                name = "Original (Korean)",
                languageTag = "ko",
                format = "lrc",
                rawContent = lrcContent,
                lineCount = lrcContent.lines().count { it.isNotBlank() },
                hasWordTiming = false,
                makePrimary = true
            )
        }
        return ImportTrackResult.Success(track)
    }

    suspend fun updateSongLrc(trackId: String, lrcContent: String) {
        songDao.updateLrc(trackId, lrcContent)
    }

    suspend fun updateSongRomanization(trackId: String, enabled: Boolean) {
        songDao.updateRomanization(trackId, enabled)
    }

    suspend fun updateSongTimingOffset(trackId: String, offsetMs: Long) {
        songDao.updateTimingOffset(trackId, offsetMs.coerceIn(-30_000L, 30_000L))
    }

    suspend fun updateSongAutoAdvance(trackId: String, enabled: Boolean) {
        songDao.updateAutoAdvance(trackId, enabled)
    }

    suspend fun autoFillMissingMetadata(trackId: String, title: String?, artist: String?, durationMs: Long?) {
        val existing = songDao.getById(trackId) ?: return
        val newTitle = if (existing.title.startsWith("Local Track") || existing.title.startsWith("Untitled")) {
            title?.trim().takeUnless { it.isNullOrBlank() } ?: existing.title
        } else {
            existing.title
        }
        val newArtist = existing.artist.ifBlank { artist?.trim().orEmpty() }
        val newDuration = if (existing.durationMs <= 0L && (durationMs ?: 0L) > 0L) durationMs!! else existing.durationMs
        if (newTitle != existing.title || newArtist != existing.artist || newDuration != existing.durationMs) {
            songDao.updateMetadata(trackId, newTitle, newArtist, newDuration)
        }
    }

    suspend fun saveOrUpdateLyricLayer(
        songId: String,
        existingLayerId: String? = null,
        name: String,
        languageTag: String,
        format: String,
        rawContent: String,
        lineCount: Int,
        hasWordTiming: Boolean,
        makePrimary: Boolean
    ): LyricLayerEntity {
        val existingLayers = lyricLayerDao.getBySong(songId)
        val shouldBePrimary = makePrimary || existingLayers.isEmpty()
        val id = existingLayerId ?: "layer_${UUID.randomUUID().toString().take(12)}"
        val sortOrder = existingLayers.firstOrNull { it.id == id }?.sortOrder ?: existingLayers.size
        val layer = LyricLayerEntity(
            id = id,
            songId = songId,
            name = name.trim().ifBlank { "Lyric Layer ${existingLayers.size + 1}" },
            languageTag = languageTag.trim().ifBlank { "ko" },
            format = format,
            rawContent = rawContent,
            isPrimary = shouldBePrimary,
            isVisible = true,
            hasWordTiming = hasWordTiming,
            lineCount = lineCount,
            sortOrder = sortOrder,
            updatedAtMs = System.currentTimeMillis()
        )
        lyricLayerDao.upsert(layer)
        if (shouldBePrimary) {
            lyricLayerDao.setPrimary(songId, layer.id)
            if (format == "lrc") {
                songDao.updateLrc(songId, rawContent)
            }
        }
        saveRawBackupFile(songId, layer.id, format, rawContent)
        return layer
    }

    suspend fun updateLayerContent(
        layerId: String,
        rawContent: String,
        format: String,
        lineCount: Int,
        hasWordTiming: Boolean
    ) {
        val existing = lyricLayerDao.getById(layerId) ?: return
        lyricLayerDao.updateContent(
            layerId = layerId,
            rawContent = rawContent,
            format = format,
            lineCount = lineCount,
            hasWordTiming = hasWordTiming,
            updatedAtMs = System.currentTimeMillis()
        )
        if (existing.isPrimary && format == "lrc") {
            songDao.updateLrc(existing.songId, rawContent)
        }
        saveRawBackupFile(existing.songId, existing.id, format, rawContent)
    }

    suspend fun setPrimaryLayer(songId: String, layerId: String) {
        lyricLayerDao.setPrimary(songId, layerId)
    }

    suspend fun setLayerVisible(layerId: String, visible: Boolean) {
        lyricLayerDao.setVisible(layerId, visible)
    }

    suspend fun deleteLayer(layerId: String) {
        val target = lyricLayerDao.getById(layerId) ?: return
        lyricLayerDao.deleteById(layerId)
        deleteRawBackupFile(target.songId, target.id)
        if (target.isPrimary) {
            val remaining = lyricLayerDao.getBySong(target.songId)
            remaining.firstOrNull()?.let { lyricLayerDao.setPrimary(target.songId, it.id) }
        }
    }

    suspend fun deleteSong(trackId: String) {
        lyricLayerDao.deleteBySong(trackId)
        challengeHistoryDao.deleteBySong(trackId)
        songDao.deleteById(trackId)
        deleteSongBackupFolder(trackId)
    }

    suspend fun recordChallengeOutcome(
        songId: String,
        lineKey: String,
        challengeType: String,
        correct: Boolean
    ) {
        val id = "${songId}|${challengeType}|${lineKey.hashCode()}"
        val existing = challengeHistoryDao.getById(id)
        challengeHistoryDao.upsert(
            SongChallengeHistoryEntity(
                id = id,
                songId = songId,
                lineKey = lineKey,
                challengeType = challengeType,
                timesAsked = (existing?.timesAsked ?: 0) + 1,
                timesCorrect = (existing?.timesCorrect ?: 0) + if (correct) 1 else 0,
                lastAskedAtMs = System.currentTimeMillis()
            )
        )
    }

    suspend fun getChallengeHistory(songId: String): List<SongChallengeHistoryEntity> =
        challengeHistoryDao.getBySong(songId)

    suspend fun saveDramaSnippet(
        title: String,
        sourceType: String,
        rawContent: String,
        cueCount: Int
    ): DramaSnippetEntity {
        val snippet = DramaSnippetEntity(
            id = "drama_${UUID.randomUUID().toString().take(12)}",
            title = title.trim().ifBlank { if (sourceType == "srt") "Imported .srt" else "Drama Snippet" },
            sourceType = sourceType,
            rawContent = rawContent.trim(),
            cueCount = cueCount.coerceAtLeast(0),
            archived = false
        )
        dramaSnippetDao.upsert(snippet)
        return snippet
    }

    suspend fun setSnippetArchived(id: String, archived: Boolean) {
        dramaSnippetDao.setArchived(id, archived)
    }

    suspend fun deleteSnippet(id: String) {
        dramaSnippetDao.deleteById(id)
    }

    suspend fun clearArchivedSnippets() {
        dramaSnippetDao.clearArchived()
    }

    private fun saveRawBackupFile(songId: String, layerId: String, format: String, content: String) {
        val ctx = appContext ?: return
        runCatching {
            val baseDir = File(ctx.filesDir, "lyrics_backup").canonicalFile
            val safeSongId = songId.replace(Regex("[^A-Za-z0-9_-]"), "_")
            val safeLayerId = layerId.replace(Regex("[^A-Za-z0-9_-]"), "_")
            val ext = when (format) {
                "lyricsfile_yaml" -> "lyricsfile.yaml"
                "lrc" -> "lrc"
                else -> "txt"
            }
            val songDir = File(baseDir, safeSongId).canonicalFile
            if (!songDir.path.startsWith(baseDir.path + File.separator)) return
            songDir.mkdirs()
            val outFile = File(songDir, "$safeLayerId.$ext").canonicalFile
            if (!outFile.path.startsWith(songDir.path + File.separator)) return
            outFile.writeText(content, Charsets.UTF_8)
        }
    }

    private fun deleteRawBackupFile(songId: String, layerId: String) {
        val ctx = appContext ?: return
        runCatching {
            val baseDir = File(ctx.filesDir, "lyrics_backup").canonicalFile
            val safeSongId = songId.replace(Regex("[^A-Za-z0-9_-]"), "_")
            val safeLayerId = layerId.replace(Regex("[^A-Za-z0-9_-]"), "_")
            val songDir = File(baseDir, safeSongId).canonicalFile
            if (!songDir.path.startsWith(baseDir.path + File.separator)) return
            songDir.listFiles()?.filter { it.name.startsWith("$safeLayerId.") }?.forEach { it.delete() }
        }
    }

    private fun deleteSongBackupFolder(songId: String) {
        val ctx = appContext ?: return
        runCatching {
            val baseDir = File(ctx.filesDir, "lyrics_backup").canonicalFile
            val safeSongId = songId.replace(Regex("[^A-Za-z0-9_-]"), "_")
            val songDir = File(baseDir, safeSongId).canonicalFile
            if (!songDir.path.startsWith(baseDir.path + File.separator)) return
            songDir.deleteRecursively()
        }
    }
}
