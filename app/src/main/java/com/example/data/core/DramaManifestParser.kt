package com.example.data.core

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory

@JsonClass(generateAdapter = true)
data class DramaManifestDto(
    @Json(name = "schema_version") val schemaVersion: Int = 1,
    @Json(name = "episode_id") val episodeId: String = "",
    @Json(name = "clips") val clips: List<DramaClipManifestDto> = emptyList()
)

@JsonClass(generateAdapter = true)
data class DramaClipManifestDto(
    @Json(name = "clip_id") val clipId: String = "",
    @Json(name = "order_index") val orderIndex: Int = 0,
    @Json(name = "audio_rel_path") val audioRelPath: String = "",
    @Json(name = "video_rel_path") val videoRelPath: String = "",
    @Json(name = "transcript_ko") val transcriptKo: String = "",
    @Json(name = "word_ids") val wordIds: List<String> = emptyList(),
    @Json(name = "emotion_label") val emotionLabel: String = "neutral"
)

data class ParsedDramaManifest(
    val schemaVersion: Int,
    val episodeId: String,
    val clips: List<ParsedDramaClip>
)

data class ParsedDramaClip(
    val clipId: String,
    val orderIndex: Int,
    val audioRelPath: String,
    val videoRelPath: String,
    val transcriptKo: String,
    val wordIds: List<String>,
    val emotionLabel: String
)

/**
 * Pure-Kotlin parser & validator for external episode `manifest.json` bundles.
 * Rejects path traversal (`..`) and normalizes relative media paths consistently.
 */
object DramaManifestParser {

    const val SUPPORTED_SCHEMA_VERSION = 1

    private val moshi: Moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    private val manifestAdapter = moshi.adapter(DramaManifestDto::class.java)

    fun parse(rawJson: String): Result<ParsedDramaManifest> {
        val trimmed = rawJson.trim()
        if (trimmed.isEmpty()) {
            return Result.failure(IllegalArgumentException("manifest.json is empty."))
        }
        val dto = runCatching { manifestAdapter.fromJson(trimmed) }.getOrNull()
            ?: return Result.failure(IllegalArgumentException("Could not parse manifest.json (invalid JSON structure)."))

        if (dto.schemaVersion !in 1..SUPPORTED_SCHEMA_VERSION) {
            return Result.failure(
                IllegalArgumentException("Unsupported manifest schema_version=${dto.schemaVersion} (supported: 1).")
            )
        }
        val epId = dto.episodeId.trim()
        if (epId.isBlank()) {
            return Result.failure(IllegalArgumentException("manifest.json is missing episode_id."))
        }
        if (dto.clips.isEmpty()) {
            return Result.failure(IllegalArgumentException("manifest.json contains no clips[]."))
        }

        val normalized = dto.clips.mapIndexedNotNull { idx, item ->
            val cid = item.clipId.trim().ifBlank { "${epId}_clip_$idx" }
            val audioPath = normalizeSafeRelPath(item.audioRelPath)
            val videoPath = normalizeSafeRelPath(item.videoRelPath)
            if (audioPath == null && item.audioRelPath.isNotBlank()) {
                return Result.failure(IllegalArgumentException("Unsafe audio_rel_path in clip '$cid'."))
            }
            if (videoPath == null && item.videoRelPath.isNotBlank()) {
                return Result.failure(IllegalArgumentException("Unsafe video_rel_path in clip '$cid'."))
            }
            ParsedDramaClip(
                clipId = cid,
                orderIndex = item.orderIndex,
                audioRelPath = audioPath.orEmpty(),
                videoRelPath = videoPath.orEmpty(),
                transcriptKo = item.transcriptKo.trim(),
                wordIds = item.wordIds.map { it.trim() }.filter { it.isNotBlank() }.distinct(),
                emotionLabel = item.emotionLabel.trim().lowercase().ifBlank { "neutral" }
            )
        }.sortedBy { it.orderIndex }

        return Result.success(
            ParsedDramaManifest(
                schemaVersion = dto.schemaVersion,
                episodeId = epId,
                clips = normalized
            )
        )
    }

    /** Normalizes a relative path and rejects `..` traversal or absolute roots. */
    fun normalizeSafeRelPath(raw: String): String? {
        val cleaned = raw.trim().replace('\\', '/').removePrefix("./").trimStart('/')
        if (cleaned.isEmpty()) return ""
        val parts = cleaned.split('/').filter { it.isNotEmpty() && it != "." }
        if (parts.any { it == ".." }) return null
        return parts.joinToString("/")
    }

    /** Pure helper to encode a string list into a compact JSON array without Android org.json stubs. */
    fun encodeStringList(items: List<String>): String =
        items.distinct().joinToString(prefix = "[", postfix = "]", separator = ",") { item ->
            val escaped = item.replace("\\", "\\\\").replace("\"", "\\\"")
            "\"$escaped\""
        }

    /** Pure helper to decode a simple JSON string array stored in Room columns. */
    fun decodeStringList(rawJson: String): List<String> {
        val trimmed = rawJson.trim()
        if (!trimmed.startsWith("[") || !trimmed.endsWith("]")) return emptyList()
        val regex = Regex("\"((?:\\\\.|[^\"])*)\"")
        return regex.findAll(trimmed)
            .map { it.groupValues[1].replace("\\\"", "\"").replace("\\\\", "\\") }
            .filter { it.isNotBlank() }
            .distinct()
            .toList()
    }
}
