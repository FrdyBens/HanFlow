package com.example.ui.components

import android.net.Uri
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.VideocamOff
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView

/**
 * Audio-First Media3 ExoPlayer + `PlayerView` surface.
 *
 * Strictly enforces the Audio-First Lock:
 * - While [videoRevealed] is `false`, the video surface is completely hidden and only audio plays.
 * - After attempt submission (`videoRevealed == true`), video unlocks seamlessly unless [audioOnlyMode] is on.
 */
@OptIn(UnstableApi::class)
@Composable
fun AudioFirstDramaPlayer(
    audioUri: String,
    videoUri: String,
    videoRevealed: Boolean,
    audioOnlyMode: Boolean,
    modifier: Modifier = Modifier,
    onFallbackTtsPlay: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val effectiveUri = remember(audioUri, videoUri, videoRevealed, audioOnlyMode) {
        when {
            videoRevealed && !audioOnlyMode && videoUri.isNotBlank() -> videoUri
            audioUri.isNotBlank() -> audioUri
            !audioOnlyMode && videoUri.isNotBlank() -> videoUri
            else -> ""
        }
    }

    var isPlaying by remember { mutableStateOf(false) }

    val exoPlayer = remember(context) {
        ExoPlayer.Builder(context).build().apply {
            setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_SPEECH)
                    .build(),
                /* handleAudioFocus = */ true
            )
            addListener(object : Player.Listener {
                override fun onIsPlayingChanged(playing: Boolean) {
                    isPlaying = playing
                }
            })
        }
    }

    LaunchedEffect(effectiveUri) {
        exoPlayer.stop()
        if (effectiveUri.isNotBlank()) {
            runCatching {
                exoPlayer.setMediaItem(MediaItem.fromUri(Uri.parse(effectiveUri)))
                exoPlayer.prepare()
            }
        }
    }

    DisposableEffect(exoPlayer) {
        onDispose {
            exoPlayer.release()
        }
    }

    val showVideoSurface = videoRevealed && !audioOnlyMode && videoUri.isNotBlank()

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Video surface is hidden until the learner submits an attempt
        AnimatedVisibility(
            visible = showVideoSurface,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .clip(RoundedCornerShape(16.dp))
                    .testTag("drama_video_surface")
            ) {
                AndroidView(
                    factory = { ctx ->
                        PlayerView(ctx).apply {
                            layoutParams = FrameLayout.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT
                            )
                            useController = true
                            player = exoPlayer
                        }
                    },
                    update = { view ->
                        if (view.player !== exoPlayer) view.player = exoPlayer
                    }
                )
            }
        }

        // Audio-First locked card (or audio-only badge when revealed in storage-saving mode)
        if (!showVideoSurface) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("drama_audio_lock_card")
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = when {
                            videoRevealed && audioOnlyMode -> Icons.Filled.VideocamOff
                            !videoRevealed -> Icons.Filled.Lock
                            else -> Icons.Filled.Headphones
                        },
                        contentDescription = if (!videoRevealed) "Video locked until attempt" else "Audio only",
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(28.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = when {
                                !videoRevealed -> "AUDIO-FIRST LOCKED"
                                audioOnlyMode -> "AUDIO-ONLY MODE ACTIVE"
                                else -> "AUDIO CLIP READY"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.secondary
                        )
                        Text(
                            text = when {
                                !videoRevealed -> "Listen carefully and submit your attempt to unlock the video & transcript."
                                audioOnlyMode -> "Video hidden to keep device storage lean."
                                else -> "No video file linked for this clip — audio playback active."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = {
                    if (effectiveUri.isBlank()) {
                        onFallbackTtsPlay?.invoke()
                    } else if (isPlaying) {
                        exoPlayer.pause()
                    } else {
                        if (exoPlayer.playbackState == Player.STATE_ENDED) {
                            exoPlayer.seekTo(0)
                        }
                        exoPlayer.play()
                    }
                },
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("drama_play_audio_button")
            ) {
                Icon(
                    imageVector = if (isPlaying) Icons.Filled.Stop else Icons.Filled.PlayArrow,
                    contentDescription = if (isPlaying) "Pause audio" else "Play audio",
                    modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(if (isPlaying) "Pause" else "Play Audio")
            }

            OutlinedButton(
                onClick = {
                    if (effectiveUri.isBlank()) {
                        onFallbackTtsPlay?.invoke()
                    } else {
                        exoPlayer.seekTo(0)
                        exoPlayer.play()
                    }
                },
                modifier = Modifier
                    .height(48.dp)
                    .testTag("drama_replay_audio_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.Replay,
                    contentDescription = "Replay clip",
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(4.dp))
                Text("Replay")
            }
        }
    }
}
