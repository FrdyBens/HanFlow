package com.example.data

import com.example.data.db.WordTimingDao
import com.example.data.db.WordTimingEntity
import com.example.engine.alignment.AlignmentMetrics
import com.example.engine.alignment.AlignedWord
import com.example.engine.alignment.WordSyncEngine
import kotlinx.coroutines.flow.Flow

/**
 * Room-backed repository for engine-tagged word timings (`YAML_EXACT`, `ENERGY_LOCAL`,
 * `SHERPA_ONNX`, `WHISPER_CPP`). Keeps separate comparison entries per line so users can
 * re-align a single line with different engines and keep whichever sounds tightest without
 * ever overwriting raw imported LRC/YAML text.
 */
class WordTimingRepository(
    private val wordTimingDao: WordTimingDao
) {
    fun observeForLayer(songId: String, layerId: String): Flow<List<WordTimingEntity>> =
        wordTimingDao.observeBySongAndLayer(songId, layerId)

    suspend fun getByLine(songId: String, layerId: String, lineIndex: Int): List<WordTimingEntity> =
        wordTimingDao.getByLine(songId, layerId, lineIndex)

    suspend fun saveLineAlignment(
        songId: String,
        layerId: String,
        lineIndex: Int,
        words: List<AlignedWord>,
        metrics: AlignmentMetrics,
        activateImmediately: Boolean = true
    ) {
        val engineTag = metrics.engine.dbTag
        val now = System.currentTimeMillis()
        wordTimingDao.deleteLineEngine(songId, layerId, lineIndex, engineTag)
        val entities = words.mapIndexed { idx, w ->
            WordTimingEntity(
                id = "${layerId}|${lineIndex}|${engineTag}|${idx}",
                songId = songId,
                layerId = layerId,
                lineIndex = lineIndex,
                wordIndex = idx,
                wordText = w.text,
                startMs = w.startMs,
                endMs = w.endMs,
                isHangul = w.isHangul,
                confidence = w.confidence,
                sourceEngine = engineTag,
                elapsedMs = metrics.elapsedMs,
                peakMemMb = metrics.peakMemMb,
                isActive = activateImmediately,
                updatedAtMs = now
            )
        }
        if (entities.isNotEmpty()) {
            wordTimingDao.upsertAll(entities)
            if (activateImmediately) {
                wordTimingDao.activateEngineForLine(songId, layerId, lineIndex, engineTag)
            }
        }
    }

    suspend fun activateEngineForLine(
        songId: String,
        layerId: String,
        lineIndex: Int,
        engine: WordSyncEngine
    ) {
        wordTimingDao.activateEngineForLine(songId, layerId, lineIndex, engine.dbTag)
    }

    suspend fun deleteByLayer(layerId: String) = wordTimingDao.deleteByLayer(layerId)
    suspend fun deleteBySong(songId: String) = wordTimingDao.deleteBySong(songId)
}
