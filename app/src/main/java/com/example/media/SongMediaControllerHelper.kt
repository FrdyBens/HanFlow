package com.example.media

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.example.data.db.SongTrackEntity
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Helper to connect Compose UI to [HanFlowMediaService] via [MediaController] and [SessionToken],
 * and build [MediaItem] entries with rich [MediaMetadata] for system media controls.
 */
object SongMediaControllerHelper {

    suspend fun connect(context: Context): MediaController {
        val appContext = context.applicationContext
        val token = SessionToken(appContext, ComponentName(appContext, HanFlowMediaService::class.java))
        val future: ListenableFuture<MediaController> = MediaController.Builder(appContext, token).buildAsync()
        return suspendCancellableCoroutine { cont ->
            future.addListener(
                {
                    try {
                        cont.resume(future.get())
                    } catch (e: Exception) {
                        cont.resumeWithException(e)
                    }
                },
                ContextCompat.getMainExecutor(appContext)
            )
            cont.invokeOnCancellation {
                MediaController.releaseFuture(future)
            }
        }
    }

    fun buildMediaItem(track: SongTrackEntity): MediaItem {
        val artist = track.artist.ifBlank { "HanFlow Song Studio" }
        val metadata = MediaMetadata.Builder()
            .setTitle(track.title)
            .setDisplayTitle(track.title)
            .setArtist(artist)
            .setAlbumTitle("HanFlow Lyric Studio")
            .build()
        return MediaItem.Builder()
            .setMediaId(track.id)
            .setUri(Uri.parse(track.audioUri))
            .setMediaMetadata(metadata)
            .build()
    }

    fun buildQueue(tracks: List<SongTrackEntity>, targetTrackId: String): Pair<List<MediaItem>, Int> {
        if (tracks.isEmpty()) return emptyList<MediaItem>() to 0
        val items = tracks.map(::buildMediaItem)
        val startIndex = tracks.indexOfFirst { it.id == targetTrackId }.coerceAtLeast(0)
        return items to startIndex
    }
}
