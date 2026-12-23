package com.example.data.core

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import com.example.data.db.CoreWordDao
import com.example.data.db.DramaClipDao
import com.example.data.db.DramaClipEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext

data class DramaImportSummary(
    val episodeId: String,
    val clipsImported: Int,
    val coreWordsLinked: Int,
    val audioOnly: Boolean,
    val missingMediaCount: Int
)

/**
 * Zero-broad-permission Android SAF (`OpenDocumentTree`) importer & concordance repository.
 * Indexes an episode folder's `manifest.json` ONCE into Room `drama_clips` at import time
 * and links matching `word_ids[]` back to `CoreWord` (`dramaClipIdsJson`, `dramaClipsHeard`,
 * `emotionTagsJson`, and `syntheticNeeded = false`).
 */
class DramaClipRepository(
    private val context: Context,
    private val dramaClipDao: DramaClipDao,
    private val coreWordDao: CoreWordDao
) {
    val allClips: Flow<List<DramaClipEntity>> = dramaClipDao.observeAll()
    val clipCount: Flow<Int> = dramaClipDao.observeCount()
    val episodeIds: Flow<List<String>> = dramaClipDao.observeEpisodes()

    suspend fun getAllClips(): List<DramaClipEntity> = withContext(Dispatchers.IO) {
        dramaClipDao.getAll()
    }

    suspend fun getConcordanceForWord(wordId: String, lemmaKo: String): List<DramaClipEntity> =
        withContext(Dispatchers.IO) {
            dramaClipDao.findConcordance(
                pattern = "%\"$wordId\"%",
                koPattern = if (lemmaKo.isNotBlank()) "%$lemmaKo%" else "\u0000"
            )
        }

    suspend fun setEpisodeAudioOnly(episodeId: String, audioOnly: Boolean) = withContext(Dispatchers.IO) {
        dramaClipDao.setEpisodeAudioOnly(episodeId, audioOnly)
    }

    suspend fun deleteEpisode(episodeId: String) = withContext(Dispatchers.IO) {
        dramaClipDao.deleteByEpisode(episodeId)
        recomputeAllCoreWordCoverage()
    }

    /**
     * Imports a user-selected episode folder via `OpenDocumentTree`, persisting read permission,
     * parsing `manifest.json`, indexing child media URIs in one pass, and updating CoreWord links.
     */
    suspend fun importFromTreeUri(
        treeUri: Uri,
        audioOnly: Boolean = false
    ): Result<DramaImportSummary> = withContext(Dispatchers.IO) {
        try {
            // Persist SAF read permission so clips stay playable across restarts
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    treeUri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }

            // Build a single relative-path -> Uri map via DocumentsContract (fast, zero broad perms)
            val fileIndex = indexTreeFiles(treeUri)
            val manifestUri = fileIndex["manifest.json"]
                ?: fileIndex.entries.firstOrNull { it.key.endsWith("/manifest.json", ignoreCase = true) }?.value
                ?: return@withContext Result.failure(
                    IllegalArgumentException("No manifest.json found in the selected episode folder.")
                )

            val rawJson = context.contentResolver.openInputStream(manifestUri)?.use { input ->
                input.bufferedReader(Charsets.UTF_8).readText()
            } ?: return@withContext Result.failure(
                IllegalStateException("Could not read manifest.json from selected folder.")
            )

            val parsed = DramaManifestParser.parse(rawJson).getOrElse {
                return@withContext Result.failure(it)
            }

            var missingMedia = 0
            val entities = parsed.clips.map { clip ->
                val resolvedAudio = lookupRelativeUri(fileIndex, clip.audioRelPath)?.toString().orEmpty()
                val resolvedVideo = if (audioOnly || clip.videoRelPath.isBlank()) {
                    ""
                } else {
                    lookupRelativeUri(fileIndex, clip.videoRelPath)?.toString().orEmpty()
                }
                if (resolvedAudio.isBlank() && resolvedVideo.isBlank()) {
                    missingMedia++
                }
                DramaClipEntity(
                    clipId = clip.clipId,
                    episodeId = parsed.episodeId,
                    orderIndex = clip.orderIndex,
                    audioUri = resolvedAudio,
                    videoUri = resolvedVideo,
                    transcriptKo = clip.transcriptKo,
                    wordIdsJson = DramaManifestParser.encodeStringList(clip.wordIds),
                    emotionLabel = clip.emotionLabel,
                    audioOnly = audioOnly,
                    treeUri = treeUri.toString()
                )
            }

            dramaClipDao.upsertAll(entities)
            val linkedCount = recomputeAllCoreWordCoverage()

            Result.success(
                DramaImportSummary(
                    episodeId = parsed.episodeId,
                    clipsImported = entities.size,
                    coreWordsLinked = linkedCount,
                    audioOnly = audioOnly,
                    missingMediaCount = missingMedia
                )
            )
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }

    /**
     * Links every imported `DramaClip`'s `word_ids[]` back to `CoreWord` coverage fields
     * (`dramaClipIdsJson`, `dramaClipsHeard`, `emotionTagsJson`, and `syntheticNeeded`).
     */
    suspend fun recomputeAllCoreWordCoverage(): Int = withContext(Dispatchers.IO) {
        val allClips = dramaClipDao.getAll()
        val clipsByWordId = mutableMapOf<String, MutableSet<String>>()
        val emotionsByWordId = mutableMapOf<String, MutableSet<String>>()

        allClips.forEach { clip ->
            val wordIds = DramaManifestParser.decodeStringList(clip.wordIdsJson)
            wordIds.forEach { wid ->
                clipsByWordId.getOrPut(wid) { linkedSetOf() }.add(clip.clipId)
                if (clip.emotionLabel.isNotBlank()) {
                    emotionsByWordId.getOrPut(wid) { linkedSetOf() }.add(clip.emotionLabel)
                }
            }
        }

        val allWords = coreWordDao.getAll()
        var linkedWords = 0
        allWords.forEach { word ->
            val clipIds = clipsByWordId[word.id].orEmpty().toList()
            val emotions = emotionsByWordId[word.id].orEmpty().toList()
            val needsSynthetic = clipIds.isEmpty()
            if (clipIds.isNotEmpty()) linkedWords++
            coreWordDao.updateDramaCoverage(
                wordId = word.id,
                clipIdsJson = DramaManifestParser.encodeStringList(clipIds),
                clipsHeard = clipIds.size,
                emotionTagsJson = DramaManifestParser.encodeStringList(emotions),
                syntheticNeeded = needsSynthetic
            )
        }
        linkedWords
    }

    private fun lookupRelativeUri(index: Map<String, Uri>, relPath: String): Uri? {
        if (relPath.isBlank()) return null
        val norm = DramaManifestParser.normalizeSafeRelPath(relPath) ?: return null
        index[norm]?.let { return it }
        index.entries.firstOrNull { it.key.equals(norm, ignoreCase = true) }?.let { return it.value }
        val fileName = norm.substringAfterLast('/')
        return index.entries.firstOrNull { it.key.substringAfterLast('/').equals(fileName, ignoreCase = true) }?.value
    }

    /** Recursively indexes all files under a SAF tree URI once during import (max depth 4). */
    private fun indexTreeFiles(treeUri: Uri, maxDepth: Int = 4): Map<String, Uri> {
        val result = linkedMapOf<String, Uri>()
        val rootDocId = DocumentsContract.getTreeDocumentId(treeUri)
        val queue = ArrayDeque<Triple<String, String, Int>>()
        queue.add(Triple(rootDocId, "", 0))
        val resolver = context.contentResolver
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE
        )

        while (queue.isNotEmpty()) {
            val (parentDocId, prefix, depth) = queue.removeFirst()
            if (depth > maxDepth) continue
            val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocId)
            runCatching {
                resolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
                    val idIdx = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                    val nameIdx = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                    val mimeIdx = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_MIME_TYPE)
                    while (cursor.moveToNext()) {
                        val docId = cursor.getString(idIdx) ?: continue
                        val name = cursor.getString(nameIdx) ?: continue
                        val mime = cursor.getString(mimeIdx) ?: ""
                        val rel = if (prefix.isEmpty()) name else "$prefix/$name"
                        if (mime == DocumentsContract.Document.MIME_TYPE_DIR) {
                            queue.add(Triple(docId, rel, depth + 1))
                        } else {
                            val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
                            result[rel] = docUri
                        }
                    }
                }
            }
        }
        return result
    }
}
