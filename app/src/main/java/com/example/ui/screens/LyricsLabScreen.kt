package com.example.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.db.SongTrackEntity
import com.example.engine.HangulTextHelper
import com.example.engine.LrcParser
import com.example.ui.components.formatTimeMs

/**
 * Tab 2 — Synced Lyrics & Study Lab.
 * 1 tap from Now Playing or bottom nav. Features tap-to-seek, animated active line highlight
 * & auto-scroll, offset nudge, compact action chips (Auto-Fetch | Paste LRC | AI Clean | Study Mode),
 * and clean jump to full multi-layer Song Studio.
 */
@Composable
fun LyricsLabScreen(
    tracks: List<SongTrackEntity>,
    activeTrack: SongTrackEntity?,
    positionMs: Long,
    isFetchingLyrics: Boolean,
    lyricsStatusMessage: String?,
    studyMode: Boolean,
    showRomanization: Boolean,
    abLoopEnabled: Boolean,
    onSelectTrack: (SongTrackEntity) -> Unit,
    onSeekTo: (Long) -> Unit,
    onNudgeOffset: (trackId: String, newOffsetMs: Long) -> Unit,
    onAutoFetchLyrics: (SongTrackEntity) -> Unit,
    onSavePastedLrc: (trackId: String, rawLrc: String) -> Unit,
    onAiCleanLyrics: (SongTrackEntity) -> Unit,
    onToggleStudyMode: (Boolean) -> Unit,
    onToggleAbLoop: () -> Unit,
    onSpeakKorean: (String) -> Unit,
    onOpenFullSongStudio: () -> Unit,
    modifier: Modifier = Modifier
) {
    var trackMenuExpanded by remember { mutableStateOf(false) }
    var showPasteDialog by remember { mutableStateOf(false) }
    var pasteDraft by remember { mutableStateOf("") }

    val parsedLines = remember(activeTrack?.lrcContent) {
        val raw = activeTrack?.lrcContent.orEmpty()
        if (raw.isBlank()) emptyList()
        else {
            val lrcDoc = LrcParser.parse(raw)
            if (lrcDoc.lines.isNotEmpty()) {
                lrcDoc.lines
            } else {
                // Plain text fallback: evenly spaced pseudo-lines so user can read & tap-to-speak
                raw.lines().map { it.trim() }.filter { it.isNotEmpty() }.mapIndexed { idx, line ->
                    LrcParser.LrcLine(timestampMs = idx * 4_000L, text = line)
                }
            }
        }
    }

    val adjustedPosMs = positionMs + (activeTrack?.timingOffsetMs ?: 0L)
    val activeLineIndex = remember(parsedLines, adjustedPosMs) {
        if (parsedLines.isEmpty()) -1
        else parsedLines.indexOfLast { it.timestampMs <= adjustedPosMs }.coerceAtLeast(0)
    }

    val listState = rememberLazyListState()
    LaunchedEffect(activeLineIndex) {
        if (activeLineIndex >= 0 && parsedLines.size > 4) {
            listState.animateScrollToItem((activeLineIndex - 1).coerceAtLeast(0))
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .testTag("lyrics_lab_screen")
    ) {
        // Header + Track Switcher
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("SYNCED LAB", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                Box {
                    Row(
                        modifier = Modifier
                            .clickable(enabled = tracks.isNotEmpty()) { trackMenuExpanded = true }
                            .padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = activeTrack?.title ?: "Select a track",
                            style = MaterialTheme.typography.headlineMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Icon(
                            imageVector = Icons.Rounded.GraphicEq,
                            contentDescription = "Choose track",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(start = 6.dp).size(18.dp)
                        )
                    }
                    DropdownMenu(
                        expanded = trackMenuExpanded,
                        onDismissRequest = { trackMenuExpanded = false }
                    ) {
                        tracks.forEach { t ->
                            DropdownMenuItem(
                                text = { Text(t.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                onClick = {
                                    trackMenuExpanded = false
                                    onSelectTrack(t)
                                }
                            )
                        }
                    }
                }
            }
            IconButton(
                onClick = onOpenFullSongStudio,
                modifier = Modifier.testTag("open_full_song_studio_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.OpenInNew,
                    contentDescription = "Open advanced multi-layer Song Studio",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Compact top action chips: Auto-Fetch | Paste LRC | AI Clean | Study Mode
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item {
                FilterChip(
                    selected = false,
                    enabled = activeTrack != null && !isFetchingLyrics,
                    onClick = { activeTrack?.let(onAutoFetchLyrics) },
                    leadingIcon = {
                        if (isFetchingLyrics) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Rounded.CloudDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                        }
                    },
                    label = { Text("Auto-Fetch") },
                    modifier = Modifier.testTag("lyrics_autofetch_chip")
                )
            }
            item {
                FilterChip(
                    selected = false,
                    enabled = activeTrack != null,
                    onClick = {
                        pasteDraft = activeTrack?.lrcContent.orEmpty()
                        showPasteDialog = true
                    },
                    leadingIcon = { Icon(Icons.Rounded.ContentPaste, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    label = { Text("Paste LRC") },
                    modifier = Modifier.testTag("lyrics_paste_chip")
                )
            }
            item {
                FilterChip(
                    selected = false,
                    enabled = activeTrack != null && activeTrack.lrcContent.isNotBlank(),
                    onClick = { activeTrack?.let(onAiCleanLyrics) },
                    leadingIcon = { Icon(Icons.Rounded.AutoFixHigh, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    label = { Text("AI Clean") },
                    modifier = Modifier.testTag("lyrics_ai_clean_chip")
                )
            }
            item {
                FilterChip(
                    selected = studyMode,
                    onClick = { onToggleStudyMode(!studyMode) },
                    leadingIcon = { Icon(Icons.Rounded.School, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    label = { Text("Study Mode") },
                    modifier = Modifier.testTag("lyrics_study_mode_chip")
                )
            }
        }

        // Offset nudge + A-B loop bar when a track is active
        if (activeTrack != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    "Offset: ${activeTrack.timingOffsetMs}ms",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                TextButton(
                    onClick = { onNudgeOffset(activeTrack.id, activeTrack.timingOffsetMs - 100L) },
                    modifier = Modifier.testTag("lyrics_offset_minus")
                ) { Text("-100ms", style = MaterialTheme.typography.labelSmall) }
                TextButton(
                    onClick = { onNudgeOffset(activeTrack.id, 0L) },
                    modifier = Modifier.testTag("lyrics_offset_reset")
                ) { Text("0", style = MaterialTheme.typography.labelSmall) }
                TextButton(
                    onClick = { onNudgeOffset(activeTrack.id, activeTrack.timingOffsetMs + 100L) },
                    modifier = Modifier.testTag("lyrics_offset_plus")
                ) { Text("+100ms", style = MaterialTheme.typography.labelSmall) }
                if (studyMode) {
                    IconButton(onClick = onToggleAbLoop, modifier = Modifier.testTag("lyrics_ab_loop_button")) {
                        Icon(
                            Icons.Rounded.Repeat,
                            contentDescription = "Toggle A–B shadowing loop",
                            tint = if (abLoopEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        if (!lyricsStatusMessage.isNullOrBlank()) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp)
            ) {
                Text(
                    text = lyricsStatusMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                )
            }
        }

        if (activeTrack == null || parsedLines.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxSize().padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(Icons.Rounded.Lyrics, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(36.dp))
                        Text(
                            if (activeTrack == null) "No track loaded" else "No lyrics cached yet",
                            style = MaterialTheme.typography.titleLarge
                        )
                        Text(
                            if (activeTrack == null) "Pick a song or video from Library, then jump back here in 1 tap."
                            else "Tap Auto-Fetch (LRCLIB) or Paste LRC above to sync this track.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (activeTrack != null) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(onClick = { onAutoFetchLyrics(activeTrack) }, modifier = Modifier.height(48.dp)) {
                                    Text("Auto-Fetch")
                                }
                                OutlinedButton(onClick = { pasteDraft = ""; showPasteDialog = true }, modifier = Modifier.height(48.dp)) {
                                    Text("Paste LRC")
                                }
                            }
                        }
                    }
                }
            }
        } else {
            LazyColumn(
                state = listState,
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                itemsIndexed(parsedLines, key = { idx, line -> "${idx}_${line.timestampMs}" }) { idx, line ->
                    val isActive = idx == activeLineIndex
                    val bgColor by animateColorAsState(
                        targetValue = if (isActive) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                        else MaterialTheme.colorScheme.surface.copy(alpha = 0.65f),
                        animationSpec = tween(220),
                        label = "lyric_bg"
                    )
                    val hasKorean = HangulTextHelper.containsHangul(line.text)

                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = bgColor,
                        border = if (isActive) BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.6f))
                        else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSeekTo((line.timestampMs - activeTrack.timingOffsetMs).coerceAtLeast(0L)) }
                            .testTag("lyric_line_$idx")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = formatTimeMs(line.timestampMs),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = line.text,
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontSize = if (isActive) 18.sp else 15.sp,
                                        fontWeight = if (isActive) FontWeight.Bold else FontWeight.Normal
                                    ),
                                    color = if (isActive) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (studyMode && hasKorean) {
                                    Text(
                                        text = if (showRomanization) "Hangul study active • tap speaker to shadow"
                                        else "Korean line • tap to seek & shadow",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.85f)
                                    )
                                }
                            }
                            if (studyMode && hasKorean) {
                                IconButton(
                                    onClick = { onSpeakKorean(line.text) },
                                    modifier = Modifier.testTag("lyric_speak_$idx")
                                ) {
                                    Icon(
                                        Icons.Rounded.VolumeUp,
                                        contentDescription = "Pronounce Korean line",
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }
                }
                item { Spacer(Modifier.height(24.dp)) }
            }
        }
    }

    if (showPasteDialog && activeTrack != null) {
        AlertDialog(
            onDismissRequest = { showPasteDialog = false },
            title = { Text("Paste Synced LRC or Lyrics") },
            text = {
                OutlinedTextField(
                    value = pasteDraft,
                    onValueChange = { pasteDraft = it },
                    placeholder = { Text("[00:12.30] 오늘도 좋은 하루예요\n[00:16.80] 천천히 걸어가요") },
                    minLines = 6,
                    maxLines = 12,
                    modifier = Modifier.fillMaxWidth().testTag("lyrics_paste_input")
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onSavePastedLrc(activeTrack.id, pasteDraft)
                        showPasteDialog = false
                    },
                    modifier = Modifier.testTag("lyrics_paste_save_button")
                ) { Text("Save Lyrics") }
            },
            dismissButton = {
                TextButton(onClick = { showPasteDialog = false }) { Text("Cancel") }
            }
        )
    }
}
