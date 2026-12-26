package com.example.media

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.example.data.db.SongTrackEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.security.MessageDigest
import kotlin.math.abs

data class DuplicateGroup(
    val groupId: String,
    val hashPrefix: String,
    val matchReason: String,
    val totalReclaimableBytes: Long,
    val recommendedKeepId: String,
    val tracks: List<SongTrackEntity>,
    val trackSizes: Map<String, Long>
)

data class DedupeScanResult(
    val scannedCount: Int,
    val hashedCount: Int,
    val groups: List<DuplicateGroup>,
    val note: String
)

/**
 * Real non-destructive 3-stage media deduplicator:
 * - Stage 1: Group tracks by exact byte size (or duration bucket ±150 ms when size unavailable).
 * - Stage 2: Compute 192 KB partial SHA-256 (64 KB head + 64 KB middle + 64 KB tail).
 * - Stage 3: Group confirmed hash matches and recommend keeping the richest/oldest entry.
 *
 * Never auto-deletes files — user explicitly reviews each group in Tools & Settings.
 */
object MediaDeduplicator {
    private const val CHUNK_BYTES = 64 * 1024 // 64 KB × 3 = 192 KB partial hash

    suspend fun scanLibrary(
        context: Context,
        tracks: List<SongTrackEntity>
    ): DedupeScanResult = withContext(Dispatchers.IO) {
        if (tracks.size < 2) {
            return@withContext DedupeScanResult(
                scannedCount = tracks.size,
                hashedCount = 0,
                groups = emptyList(),
                note = "Import at least 2 tracks to scan for duplicates."
            )
        }

        // Stage 1: Query sizes from ContentResolver (zero broad permissions)
        val sizeMap = mutableMapOf<String, Long>()
        tracks.forEach { t ->
            sizeMap[t.id] = queryUriSizeBytes(context, t.audioUri)
        }

        val candidatesByBucket = mutableMapOf<String, MutableList<SongTrackEntity>>()
        tracks.forEach { t ->
            val size = sizeMap[t.id] ?: -1L
            val bucketKey = when {
                size > 0L -> "size:$size"
                t.durationMs > 0L -> "dur:${t.durationMs / 150L}"
                else -> "title:${t.title.trim().lowercase()}|${t.artist.trim().lowercase()}"
            }
            candidatesByBucket.getOrPut(bucketKey) { mutableListOf() }.add(t)
        }

        val candidateBuckets = candidatesByBucket.values.filter { it.size >= 2 }
        if (candidateBuckets.isEmpty()) {
            return@withContext DedupeScanResult(
                scannedCount = tracks.size,
                hashedCount = 0,
                groups = emptyList(),
                note = "All ${tracks.size} tracks are unique (Stage 1 size/duration filter passed)."
            )
        }

        // Stage 2: Compute 192 KB partial SHA-256 on candidate buckets
        var hashedCount = 0
        val confirmedByHash = mutableMapOf<String, Pair<String, MutableList<SongTrackEntity>>>()

        for (bucket in candidateBuckets) {
            for (track in bucket) {
                val size = sizeMap[track.id] ?: -1L
                val hash = computePartialSha256FromUri(context, track.audioUri, size)
                if (hash != null) {
                    hashedCount++
                    val reason = if (size > 0L) "Exact size + 192 KB SHA-256 match" else "192 KB SHA-256 match"
                    confirmedByHash.getOrPut(hash) { reason to mutableListOf() }.second.add(track)
                } else {
                    // Fallback: flag identical normalized title + duration + URI only when file unreadable
                    val fallbackKey = "meta:${track.audioUri.trim()}|${track.durationMs / 150L}"
                    confirmedByHash.getOrPut(fallbackKey) { "Duplicate library URI reference" to mutableListOf() }.second.add(track)
                }
            }
        }

        // Stage 3: Build reviewable DuplicateGroup list (never auto-deletes)
        val groups = confirmedByHash.entries
            .filter { it.value.second.size >= 2 }
            .mapIndexed { idx, (key, pair) ->
                val (reason, dupes) = pair
                val sorted = dupes.sortedWith(
                    compareByDescending<SongTrackEntity> { it.lrcContent.isNotBlank() }
                        .thenByDescending { it.artist.isNotBlank() }
                        .thenBy { it.addedAtMs }
                )
                val keep = sorted.first()
                val reclaimable = sorted.drop(1).sumOf { (sizeMap[it.id] ?: 0L).coerceAtLeast(0L) }
                DuplicateGroup(
                    groupId = "dup_${idx + 1}",
                    hashPrefix = if (key.startsWith("meta:")) "URI" else key.take(12),
                    matchReason = reason,
                    totalReclaimableBytes = reclaimable,
                    recommendedKeepId = keep.id,
                    tracks = sorted,
                    trackSizes = sorted.associate { it.id to (sizeMap[it.id] ?: 0L).coerceAtLeast(0L) }
                )
            }

        DedupeScanResult(
            scannedCount = tracks.size,
            hashedCount = hashedCount,
            groups = groups,
            note = if (groups.isEmpty()) {
                "Checked $hashedCount candidate files with 192 KB SHA-256 — zero true duplicates found."
            } else {
                "Found ${groups.size} duplicate group(s). Review below before removing from library."
            }
        )
    }

    /** Pure-Kotlin 192 KB partial SHA-256 helper (64 KB head + 64 KB middle + 64 KB tail). */
    fun computePartialSha256(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256")
        if (bytes.size <= CHUNK_BYTES * 3) {
            digest.update(bytes)
        } else {
            // Head
            digest.update(bytes, 0, CHUNK_BYTES)
            // Middle
            val midStart = (bytes.size / 2) - (CHUNK_BYTES / 2)
            digest.update(bytes, midStart, CHUNK_BYTES)
            // Tail
            digest.update(bytes, bytes.size - CHUNK_BYTES, CHUNK_BYTES)
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private fun computePartialSha256FromUri(context: Context, rawUri: String, knownSize: Long): String? {
        return runCatching {
            val uri = Uri.parse(rawUri)
            val digest = MessageDigest.getInstance("SHA-256")
            if (knownSize > 0L && knownSize <= CHUNK_BYTES * 3L) {
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    val buf = ByteArray(16 * 1024)
                    while (true) {
                        val n = stream.read(buf)
                        if (n <= 0) break
                        digest.update(buf, 0, n)
                    }
                } ?: return null
                return digest.digest().joinToString("") { "%02x".format(it) }
            }

            // Stream head + skip to middle + skip to tail (192 KB total sampled without loading whole file)
            context.contentResolver.openInputStream(uri)?.use { stream ->
                val head = readUpTo(stream, CHUNK_BYTES)
                digest.update(head)
                if (knownSize > CHUNK_BYTES * 3L) {
                    val midTarget = (knownSize / 2L) - (CHUNK_BYTES / 2L)
                    val skippedToMid = skipFully(stream, midTarget - head.size)
                    if (skippedToMid) {
                        val mid = readUpTo(stream, CHUNK_BYTES)
                        digest.update(mid)
                        val tailTarget = knownSize - CHUNK_BYTES
                        val alreadyRead = head.size + (midTarget - head.size) + mid.size
                        val skippedToTail = skipFully(stream, tailTarget - alreadyRead)
                        if (skippedToTail) {
                            val tail = readUpTo(stream, CHUNK_BYTES)
                            digest.update(tail)
                        }
                    }
                } else {
                    // Size unknown: hash up to first 192 KB
                    val rest = readUpTo(stream, CHUNK_BYTES * 2)
                    if (rest.isNotEmpty()) digest.update(rest)
                }
            } ?: return null
            digest.digest().joinToString("") { "%02x".format(it) }
        }.getOrNull()
    }

    private fun readUpTo(stream: InputStream, maxBytes: Int): ByteArray {
        val out = ByteArrayOutputStream(minOf(maxBytes, 16 * 1024))
        val buf = ByteArray(16 * 1024)
        var remaining = maxBytes
        while (remaining > 0) {
            val n = stream.read(buf, 0, minOf(buf.size, remaining))
            if (n <= 0) break
            out.write(buf, 0, n)
            remaining -= n
        }
        return out.toByteArray()
    }

    private fun skipFully(stream: InputStream, bytesToSkip: Long): Boolean {
        var remaining = bytesToSkip
        val discard = ByteArray(8 * 1024)
        while (remaining > 0L) {
            val skipped = stream.skip(remaining)
            if (skipped > 0L) {
                remaining -= skipped
            } else {
                val n = stream.read(discard, 0, minOf(discard.size.toLong(), remaining).toInt())
                if (n <= 0) return false
                remaining -= n
            }
        }
        return true
    }

    private fun queryUriSizeBytes(context: Context, rawUri: String): Long {
        return runCatching {
            val uri = Uri.parse(rawUri)
            context.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (idx >= 0 && !cursor.isNull(idx)) cursor.getLong(idx) else -1L
                } else -1L
            } ?: -1L
        }.getOrDefault(-1L)
    }

    /** Pure helper to compare two durations within tolerance (used in tests). */
    fun isSimilarDuration(aMs: Long, bMs: Long, toleranceMs: Long = 150L): Boolean =
        abs(aMs - bMs) <= toleranceMs
}
