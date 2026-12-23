package com.example.engine

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

/**
 * Optional direct LRCLIB REST client (https://lrclib.net/api/search & /api/get).
 * Sends a polite Lrclib-App-Id header. Returns Lyricsfile YAML, Synced LRC, and Plain lyrics.
 */
object LrclibClient {
    private const val APP_ID = "HanFlow/2.0 (Android Korean Learner)"

    data class LrclibTrackResult(
        val id: Long,
        val trackName: String,
        val artistName: String,
        val albumName: String,
        val durationSec: Double,
        val lyricsfileYaml: String?,
        val syncedLyrics: String?,
        val plainLyrics: String?
    ) {
        val bestAvailableRaw: Pair<String, LyricsfileParser.LyricFormat>?
            get() = when {
                !lyricsfileYaml.isNullOrBlank() -> lyricsfileYaml to LyricsfileParser.LyricFormat.LYRICSFILE_YAML
                !syncedLyrics.isNullOrBlank() -> syncedLyrics to LyricsfileParser.LyricFormat.SYNCED_LRC
                !plainLyrics.isNullOrBlank() -> plainLyrics to LyricsfileParser.LyricFormat.PLAIN_TEXT
                else -> null
            }

        val formatSummary: String
            get() = buildList {
                if (!lyricsfileYaml.isNullOrBlank()) add("YAML")
                if (!syncedLyrics.isNullOrBlank()) add("LRC")
                if (!plainLyrics.isNullOrBlank()) add("Plain")
            }.joinToString(" • ").ifBlank { "No lyrics" }
    }

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(18, TimeUnit.SECONDS)
            .build()
    }

    suspend fun search(query: String): Result<List<LrclibTrackResult>> = withContext(Dispatchers.IO) {
        val cleaned = query.trim()
        if (cleaned.isEmpty()) return@withContext Result.failure(IllegalArgumentException("Enter a song title or artist."))
        try {
            val encoded = URLEncoder.encode(cleaned, "UTF-8")
            val request = Request.Builder()
                .url("https://lrclib.net/api/search?q=$encoded")
                .header("Lrclib-App-Id", APP_ID)
                .header("User-Agent", APP_ID)
                .get()
                .build()
            client.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    return@withContext Result.failure(IllegalStateException("LRCLIB HTTP ${response.code}: ${body.take(120)}"))
                }
                val arr = JSONArray(body)
                val out = (0 until arr.length()).mapNotNull { i ->
                    runCatching { parseTrackJson(arr.getJSONObject(i)) }.getOrNull()
                }
                Result.success(out)
            }
        } catch (e: Exception) {
            Result.failure(IllegalStateException("LRCLIB unreachable: ${e.message ?: "Network error"}"))
        }
    }

    suspend fun getExact(trackName: String, artistName: String, durationSec: Int? = null): Result<LrclibTrackResult> =
        withContext(Dispatchers.IO) {
            try {
                val url = buildString {
                    append("https://lrclib.net/api/get?track_name=")
                    append(URLEncoder.encode(trackName.trim(), "UTF-8"))
                    append("&artist_name=")
                    append(URLEncoder.encode(artistName.trim(), "UTF-8"))
                    if (durationSec != null && durationSec > 0) {
                        append("&duration=").append(durationSec)
                    }
                }
                val request = Request.Builder()
                    .url(url)
                    .header("Lrclib-App-Id", APP_ID)
                    .header("User-Agent", APP_ID)
                    .get()
                    .build()
                client.newCall(request).execute().use { response ->
                    val body = response.body?.string().orEmpty()
                    if (!response.isSuccessful) {
                        return@withContext Result.failure(IllegalStateException("LRCLIB HTTP ${response.code}"))
                    }
                    Result.success(parseTrackJson(JSONObject(body)))
                }
            } catch (e: Exception) {
                Result.failure(IllegalStateException("LRCLIB lookup failed: ${e.message ?: "Network error"}"))
            }
        }

    private fun parseTrackJson(obj: JSONObject): LrclibTrackResult = LrclibTrackResult(
        id = obj.optLong("id", 0L),
        trackName = obj.optString("trackName", ""),
        artistName = obj.optString("artistName", ""),
        albumName = obj.optString("albumName", ""),
        durationSec = obj.optDouble("duration", 0.0),
        lyricsfileYaml = obj.optString("lyricsfile").takeIf { it.isNotBlank() && it != "null" },
        syncedLyrics = obj.optString("syncedLyrics").takeIf { it.isNotBlank() && it != "null" },
        plainLyrics = obj.optString("plainLyrics").takeIf { it.isNotBlank() && it != "null" }
    )
}
