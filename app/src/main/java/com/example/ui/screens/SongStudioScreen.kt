package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Loop
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Quiz
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarOutline
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.filled.Transform
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.CompareArrows
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.rounded.School
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import com.example.data.SongLibraryCap
import com.example.data.db.LyricLayerEntity
import com.example.data.db.SongTrackEntity
import com.example.data.db.WordTimingEntity
import com.example.engine.AbLoopController
import com.example.engine.AbLoopState
import com.example.engine.HangulTextHelper
import com.example.engine.KoreanGrammarEngine
import com.example.engine.LrclibClient
import com.example.engine.LrcParser
import com.example.engine.LyricConvertResult
import com.example.engine.LyricsfileParser
import com.example.engine.PronunciationScoreResult
import com.example.engine.SongAiAnalysisResult
import com.example.engine.SongChallengeItem
import com.example.engine.SpeechCaptureState
import com.example.engine.alignment.AlignmentLineRequest
import com.example.engine.alignment.AlignmentProgress
import com.example.engine.alignment.WordSyncEngine
import com.example.media.SongMediaControllerHelper
import com.example.ui.components.DictionaryGlossSheet
import com.example.ui.components.GradingSourceBadge
import com.example.ui.components.HanjiCard
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * BYOS (Bring-Your-Own-Song) Lyric Studio — Unlimited local audio library.
 * Supports multi-layer lyrics (YAML/LRC/Plain), smart clipboard auto-detect, optional LRCLIB search,
 * frozen sticky sync bar with real-time timing offset nudge, and non-repetitive post-song challenges.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SongStudioScreen(
    songs: List<SongTrackEntity>,
    allLyricLayers: List<LyricLayerEntity>,
    speechState: SpeechCaptureState,
    lyricConvertResult: LyricConvertResult?,
    songAnalysisResult: SongAiAnalysisResult?,
    shadowingScore: PronunciationScoreResult?,
    challengeItems: List<SongChallengeItem>,
    challengeAiLoading: Boolean,
    challengeAiError: String?,
    isAiLoading: Boolean,
    hasApiKey: Boolean,
    onBack: () -> Unit,
    onImportSong: (title: String, artist: String, audioUri: String, durationMs: Long) -> Unit,
    onUpdateSongLrc: (trackId: String, lrcContent: String) -> Unit,
    onUpdateSongRomanization: (trackId: String, enabled: Boolean) -> Unit,
    onUpdateSongTimingOffset: (trackId: String, offsetMs: Long) -> Unit,
    onUpdateSongAutoAdvance: (trackId: String, enabled: Boolean) -> Unit,
    onAutoFillSongMetadata: (trackId: String, title: String?, artist: String?, durationMs: Long?) -> Unit,
    onSaveLyricLayer: (
        songId: String,
        existingLayerId: String?,
        name: String,
        languageTag: String,
        format: String,
        rawContent: String,
        lineCount: Int,
        hasWordTiming: Boolean,
        makePrimary: Boolean
    ) -> Unit,
    onUpdateLayerContent: (layerId: String, rawContent: String, format: String, lineCount: Int, hasWordTiming: Boolean) -> Unit,
    onSetPrimaryLayer: (songId: String, layerId: String) -> Unit,
    onSetLayerVisible: (layerId: String, visible: Boolean) -> Unit,
    onDeleteLayer: (layerId: String) -> Unit,
    onDeleteSong: (trackId: String) -> Unit,
    onBuildPostSongChallenge: (
        track: SongTrackEntity,
        primaryParsed: LyricsfileParser.ParsedLyricLayer?,
        translationParsed: LyricsfileParser.ParsedLyricLayer?
    ) -> Unit,
    onRecordChallengeOutcome: (songId: String, item: SongChallengeItem, correct: Boolean) -> Unit,
    onAwardChallengeXp: (correctCount: Int, totalCount: Int) -> Unit,
    onSpeakKorean: (String, Float) -> Unit,
    onStartSpeech: (String) -> Unit,
    onStopSpeech: () -> Unit,
    onResetSpeech: () -> Unit,
    onScoreShadowing: (targetLine: String, spokenText: String) -> Unit,
    onConvertLyricToPolite: (String) -> Unit,
    onAnalyzeSongHybrid: (trackTitle: String, lyricsSample: String) -> Unit,
    onBookmarkToSrs: (itemId: String, korean: String, english: String, category: String, hint: String) -> Unit,
    onClearHelperResults: () -> Unit,
    wordTimings: List<WordTimingEntity> = emptyList(),
    selectedWordSyncEngine: WordSyncEngine = WordSyncEngine.ENERGY_LOCAL,
    alignmentProgress: AlignmentProgress? = null,
    alignmentStatusMessage: String? = null,
    sherpaReadyLabel: String = "On-demand int8 model",
    whisperReadyLabel: String = "On-demand ggml-tiny model",
    onObserveWordTimings: (songId: String, layerId: String) -> Unit = { _, _ -> },
    onRunWordAlignment: (track: SongTrackEntity, layerId: String, engine: WordSyncEngine, requests: List<AlignmentLineRequest>) -> Unit = { _, _, _, _ -> },
    onCancelWordAlignment: () -> Unit = {},
    onKeepLineEngine: (songId: String, layerId: String, lineIndex: Int, engine: WordSyncEngine) -> Unit = { _, _, _, _ -> },
    onTranscribeMissingLyrics: (track: SongTrackEntity) -> Unit = {},
    onOpenLocalModelsManager: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var selectedTrackId by remember { mutableStateOf<String?>(null) }
    val selectedTrack = remember(songs, selectedTrackId) { songs.firstOrNull { it.id == selectedTrackId } }

    val audioPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            val displayName = resolveDisplayName(context, uri)
                .substringBeforeLast('.')
                .ifBlank { "Local Track ${songs.size + 1}" }
            onImportSong(displayName, "", uri.toString(), 0L)
            Toast.makeText(context, "Imported: $displayName", Toast.LENGTH_SHORT).show()
        }
    }

    if (selectedTrack == null) {
        SongLibraryView(
            songs = songs,
            layerCounts = remember(allLyricLayers) { allLyricLayers.groupingBy { it.songId }.eachCount() },
            onBack = onBack,
            onImportClick = { audioPicker.launch(arrayOf("audio/*")) },
            onSelectTrack = { track ->
                onClearHelperResults()
                selectedTrackId = track.id
            },
            onDeleteTrack = { id ->
                onDeleteSong(id)
                if (selectedTrackId == id) selectedTrackId = null
            },
            modifier = modifier
        )
    } else {
        val songLayers = remember(allLyricLayers, selectedTrack.id) {
            allLyricLayers.filter { it.songId == selectedTrack.id }
                .sortedWith(compareByDescending<LyricLayerEntity> { it.isPrimary }.thenBy { it.sortOrder })
        }
        SongPlayerWorkspace(
            track = selectedTrack,
            allSongs = songs,
            layers = songLayers,
            speechState = speechState,
            lyricConvertResult = lyricConvertResult,
            songAnalysisResult = songAnalysisResult,
            shadowingScore = shadowingScore,
            challengeItems = challengeItems,
            challengeAiLoading = challengeAiLoading,
            challengeAiError = challengeAiError,
            isAiLoading = isAiLoading,
            hasApiKey = hasApiKey,
            onBack = {
                onClearHelperResults()
                selectedTrackId = null
            },
            onSwitchTrack = { newId ->
                if (songs.any { it.id == newId }) selectedTrackId = newId
            },
            onUpdateLrc = { lrc -> onUpdateSongLrc(selectedTrack.id, lrc) },
            onToggleRomanization = { enabled -> onUpdateSongRomanization(selectedTrack.id, enabled) },
            onUpdateTimingOffset = { offset -> onUpdateSongTimingOffset(selectedTrack.id, offset) },
            onUpdateAutoAdvance = { enabled -> onUpdateSongAutoAdvance(selectedTrack.id, enabled) },
            onAutoFillMetadata = { t, a, d -> onAutoFillSongMetadata(selectedTrack.id, t, a, d) },
            onSaveLayer = { existingId, name, lang, format, raw, lineCount, hasWord, primary ->
                onSaveLyricLayer(selectedTrack.id, existingId, name, lang, format, raw, lineCount, hasWord, primary)
            },
            onUpdateLayerContent = onUpdateLayerContent,
            onSetPrimaryLayer = { layerId -> onSetPrimaryLayer(selectedTrack.id, layerId) },
            onSetLayerVisible = onSetLayerVisible,
            onDeleteLayer = onDeleteLayer,
            onBuildChallenge = { primary, translation ->
                onBuildPostSongChallenge(selectedTrack, primary, translation)
            },
            onRecordChallengeOutcome = { item, correct ->
                onRecordChallengeOutcome(selectedTrack.id, item, correct)
            },
            onAwardChallengeXp = onAwardChallengeXp,
            onSpeakKorean = onSpeakKorean,
            onStartSpeech = onStartSpeech,
            onStopSpeech = onStopSpeech,
            onResetSpeech = onResetSpeech,
            onScoreShadowing = onScoreShadowing,
            onConvertLyricToPolite = onConvertLyricToPolite,
            onAnalyzeSongHybrid = onAnalyzeSongHybrid,
            onBookmarkToSrs = onBookmarkToSrs,
            wordTimings = wordTimings,
            selectedWordSyncEngine = selectedWordSyncEngine,
            alignmentProgress = alignmentProgress,
            alignmentStatusMessage = alignmentStatusMessage,
            sherpaReadyLabel = sherpaReadyLabel,
            whisperReadyLabel = whisperReadyLabel,
            onObserveWordTimings = onObserveWordTimings,
            onRunWordAlignment = onRunWordAlignment,
            onCancelWordAlignment = onCancelWordAlignment,
            onKeepLineEngine = onKeepLineEngine,
            onTranscribeMissingLyrics = onTranscribeMissingLyrics,
            onOpenLocalModelsManager = onOpenLocalModelsManager,
            modifier = modifier
        )
    }
}

@Composable
private fun SongLibraryView(
    songs: List<SongTrackEntity>,
    layerCounts: Map<String, Int>,
    onBack: () -> Unit,
    onImportClick: () -> Unit,
    onSelectTrack: (SongTrackEntity) -> Unit,
    onDeleteTrack: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .testTag("song_studio_screen")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
            }
            Column(modifier = Modifier.weight(1f)) {
                Text("BYOS • UNLIMITED LIBRARY", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
                Text("Song Lyric Studio", style = MaterialTheme.typography.titleLarge)
            }
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = MaterialTheme.colorScheme.primaryContainer
            ) {
                Text(
                    text = SongLibraryCap.badgeLabel(songs.size),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }
        }

        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                HanjiCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(Icons.Filled.LibraryMusic, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Your Unlimited Audio Shelf", style = MaterialTheme.typography.titleMedium)
                            Text(
                                SongLibraryCap.statusGuidance(songs.size),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Button(
                        onClick = onImportClick,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("import_song_button")
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Import Local Audio (MP3, M4A, WAV, FLAC, OGG)")
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Supports Lyricsfile YAML (word-sync), Synced LRC, Plain Text, and multi-layer translations. Zero copyrighted songs bundled.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (songs.isEmpty()) {
                item {
                    HanjiCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 18.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                Icons.Filled.MusicNote,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(36.dp)
                            )
                            Text("Your song shelf is empty", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "Import any local audio file, then paste/import Lyricsfile YAML, LRC, or plain lyrics in multiple layers.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                items(songs, key = { it.id }) { track ->
                    val layerCount = layerCounts[track.id] ?: if (track.lrcContent.isNotBlank()) 1 else 0
                    HanjiCard(
                        modifier = Modifier.fillMaxWidth().testTag("song_track_${track.id}"),
                        onClick = { onSelectTrack(track) }
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(Icons.Filled.MusicNote, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(track.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                val sub = buildString {
                                    if (track.artist.isNotBlank()) append("${track.artist} • ")
                                    append(
                                        when (layerCount) {
                                            0 -> "No lyric layers yet"
                                            1 -> "1 lyric layer"
                                            else -> "$layerCount lyric layers"
                                        }
                                    )
                                }
                                Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            IconButton(onClick = { onDeleteTrack(track.id) }) {
                                Icon(
                                    Icons.Filled.DeleteOutline,
                                    contentDescription = "Remove track",
                                    tint = MaterialTheme.colorScheme.secondary
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SongPlayerWorkspace(
    track: SongTrackEntity,
    allSongs: List<SongTrackEntity>,
    layers: List<LyricLayerEntity>,
    speechState: SpeechCaptureState,
    lyricConvertResult: LyricConvertResult?,
    songAnalysisResult: SongAiAnalysisResult?,
    shadowingScore: PronunciationScoreResult?,
    challengeItems: List<SongChallengeItem>,
    challengeAiLoading: Boolean,
    challengeAiError: String?,
    isAiLoading: Boolean,
    hasApiKey: Boolean,
    onBack: () -> Unit,
    onSwitchTrack: (String) -> Unit,
    onUpdateLrc: (String) -> Unit,
    onToggleRomanization: (Boolean) -> Unit,
    onUpdateTimingOffset: (Long) -> Unit,
    onUpdateAutoAdvance: (Boolean) -> Unit,
    onAutoFillMetadata: (title: String?, artist: String?, durationMs: Long?) -> Unit,
    onSaveLayer: (
        existingLayerId: String?,
        name: String,
        languageTag: String,
        format: String,
        rawContent: String,
        lineCount: Int,
        hasWordTiming: Boolean,
        makePrimary: Boolean
    ) -> Unit,
    onUpdateLayerContent: (layerId: String, rawContent: String, format: String, lineCount: Int, hasWordTiming: Boolean) -> Unit,
    onSetPrimaryLayer: (layerId: String) -> Unit,
    onSetLayerVisible: (layerId: String, visible: Boolean) -> Unit,
    onDeleteLayer: (layerId: String) -> Unit,
    onBuildChallenge: (LyricsfileParser.ParsedLyricLayer?, LyricsfileParser.ParsedLyricLayer?) -> Unit,
    onRecordChallengeOutcome: (SongChallengeItem, Boolean) -> Unit,
    onAwardChallengeXp: (Int, Int) -> Unit,
    onSpeakKorean: (String, Float) -> Unit,
    onStartSpeech: (String) -> Unit,
    onStopSpeech: () -> Unit,
    onResetSpeech: () -> Unit,
    onScoreShadowing: (targetLine: String, spokenText: String) -> Unit,
    onConvertLyricToPolite: (String) -> Unit,
    onAnalyzeSongHybrid: (trackTitle: String, lyricsSample: String) -> Unit,
    onBookmarkToSrs: (itemId: String, korean: String, english: String, category: String, hint: String) -> Unit,
    wordTimings: List<WordTimingEntity> = emptyList(),
    selectedWordSyncEngine: WordSyncEngine = WordSyncEngine.ENERGY_LOCAL,
    alignmentProgress: AlignmentProgress? = null,
    alignmentStatusMessage: String? = null,
    sherpaReadyLabel: String = "On-demand int8 model",
    whisperReadyLabel: String = "On-demand ggml-tiny model",
    onObserveWordTimings: (songId: String, layerId: String) -> Unit = { _, _ -> },
    onRunWordAlignment: (track: SongTrackEntity, layerId: String, engine: WordSyncEngine, requests: List<AlignmentLineRequest>) -> Unit = { _, _, _, _ -> },
    onCancelWordAlignment: () -> Unit = {},
    onKeepLineEngine: (songId: String, layerId: String, lineIndex: Int, engine: WordSyncEngine) -> Unit = { _, _, _, _ -> },
    onTranscribeMissingLyrics: (track: SongTrackEntity) -> Unit = {},
    onOpenLocalModelsManager: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    // Parse all layers safely (preserving YAML end_ms, overlaps, words, and English words!)
    val parsedLayerMap = remember(layers) {
        layers.associate { layer ->
            val hint = when (layer.format) {
                LyricsfileParser.LyricFormat.LYRICSFILE_YAML.dbValue -> LyricsfileParser.LyricFormat.LYRICSFILE_YAML
                LyricsfileParser.LyricFormat.SYNCED_LRC.dbValue -> LyricsfileParser.LyricFormat.SYNCED_LRC
                LyricsfileParser.LyricFormat.PLAIN_TEXT.dbValue -> LyricsfileParser.LyricFormat.PLAIN_TEXT
                else -> null
            }
            layer.id to LyricsfileParser.parseAuto(layer.rawContent, hint)
        }
    }

    val primaryLayer = remember(layers) { layers.firstOrNull { it.isPrimary } ?: layers.firstOrNull() }
    val primaryParsed = remember(primaryLayer, parsedLayerMap, track.lrcContent) {
        primaryLayer?.let { parsedLayerMap[it.id] }
            ?: if (track.lrcContent.isNotBlank()) LyricsfileParser.parseAuto(track.lrcContent) else null
    }
    val secondaryVisibleLayers = remember(layers, primaryLayer) {
        layers.filter { it.id != primaryLayer?.id && it.isVisible }
    }
    val translationLayerForQuiz = remember(layers, primaryLayer, parsedLayerMap) {
        val candidate = layers.firstOrNull {
            it.id != primaryLayer?.id && (it.languageTag.startsWith("en", true) || it.name.contains("eng", true) || it.name.contains("trans", true))
        } ?: layers.firstOrNull { it.id != primaryLayer?.id }
        candidate?.let { parsedLayerMap[it.id] }
    }

    var mediaController by remember { mutableStateOf<MediaController?>(null) }

    var isPlaying by remember { mutableStateOf(false) }
    var positionMs by remember { mutableLongStateOf(0L) }
    var durationMs by remember { mutableLongStateOf(track.durationMs.coerceAtLeast(1L)) }
    var playbackSpeed by remember { mutableFloatStateOf(1.0f) }
    var loopState by remember { mutableStateOf(AbLoopState()) }
    var activeLoopLabel by remember { mutableStateOf<String?>(null) }
    var playbackError by remember { mutableStateOf<String?>(null) }
    var songFinishedBanner by remember { mutableStateOf(false) }
    var snippetEndMs by remember { mutableStateOf<Long?>(null) }

    // Manual sync / selection state (prevents auto-jumping while syncing!)
    var selectedLineIndex by remember { mutableIntStateOf(0) }
    var syncModeActive by remember { mutableStateOf(false) }
    var autoScrollOnPlay by remember { mutableStateOf(false) }

    // Word slice / range selection state for tapping Korean words
    var selectedWordLineIdx by remember { mutableIntStateOf(-1) }
    var rangeAnchorWordIdx by remember { mutableIntStateOf(-1) }
    var selectedWordLabel by remember { mutableStateOf<String?>(null) }
    var practiceLineIndex by remember { mutableStateOf<Int?>(null) }

    // Dialog states
    var glossWord by remember { mutableStateOf<String?>(null) }
    var showAddLayerDialog by remember { mutableStateOf(false) }
    var showManageLayersDialog by remember { mutableStateOf(false) }
    var showLrclibDialog by remember { mutableStateOf(false) }
    var showAutoAlignDialog by remember { mutableStateOf(false) }
    var compareLineIndex by remember { mutableStateOf<Int?>(null) }

    LaunchedEffect(track.id, primaryLayer?.id) {
        val layerId = primaryLayer?.id ?: return@LaunchedEffect
        onObserveWordTimings(track.id, layerId)
    }
    var showChallengeDialog by remember { mutableStateOf(false) }
    var shadowingTargetLine by remember { mutableStateOf<String?>(null) }

    // Add/Paste Layer draft states
    var layerDraftName by remember { mutableStateOf("") }
    var layerDraftLang by remember { mutableStateOf("ko") }
    var layerDraftRaw by remember { mutableStateOf("") }
    var layerDraftMakePrimary by remember { mutableStateOf(true) }
    var layerDraftBadge by remember { mutableStateOf<String?>(null) }
    var layerDraftRepairEncoding by remember { mutableStateOf(false) }
    var layerDraftStripPromo by remember { mutableStateOf(true) }
    var layerDraftIgnoredRaw by remember { mutableStateOf("") }
    var selectedSpeakerFilter by remember(track.id, primaryLayer?.id) { mutableStateOf<String?>(null) }
    var repairViewEncoding by remember(track.id, primaryLayer?.id) { mutableStateOf(false) }

    // LRCLIB Search states
    var lrclibQuery by remember { mutableStateOf(listOf(track.title, track.artist).filter { it.isNotBlank() }.joinToString(" ")) }
    var lrclibLoading by remember { mutableStateOf(false) }
    var lrclibError by remember { mutableStateOf<String?>(null) }
    var lrclibResults by remember { mutableStateOf<List<LrclibClient.LrclibTrackResult>>(emptyList()) }

    // Connect to background MediaSessionService (does NOT release service player on exit -> background audio keeps playing!)
    LaunchedEffect(Unit) {
        try {
            mediaController = SongMediaControllerHelper.connect(context)
        } catch (e: Exception) {
            playbackError = "Could not connect to background audio service."
        }
    }

    DisposableEffect(mediaController) {
        val controller = mediaController ?: return@DisposableEffect onDispose {}
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                val transitionedId = mediaItem?.mediaId ?: return
                if (transitionedId != track.id) {
                    onSwitchTrack(transitionedId)
                }
            }
            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_READY && controller.duration > 0L) {
                    durationMs = controller.duration
                }
                if (playbackState == Player.STATE_ENDED) {
                    songFinishedBanner = true
                    if (!primaryParsed?.lines.isNullOrEmpty()) {
                        onBuildChallenge(primaryParsed, translationLayerForQuiz)
                        showChallengeDialog = true
                    }
                }
            }
            override fun onPlayerError(error: PlaybackException) {
                playbackError = "Unable to play this audio URI. Try re-importing the file."
                isPlaying = false
            }
        }
        controller.addListener(listener)
        isPlaying = controller.isPlaying
        positionMs = controller.currentPosition.coerceAtLeast(0L)
        if (controller.duration > 0L) durationMs = controller.duration
        onDispose {
            controller.removeListener(listener)
            controller.release() // Disconnects controller only; service keeps playing seamlessly!
        }
    }

    // Load or align queue in MediaSessionService when entering a track
    LaunchedEffect(mediaController, track.id, allSongs.size) {
        val controller = mediaController ?: return@LaunchedEffect
        val alreadyOnTrack = controller.currentMediaItem?.mediaId == track.id
        if (!alreadyOnTrack) {
            val (items, startIdx) = SongMediaControllerHelper.buildQueue(allSongs, track.id)
            if (items.isNotEmpty()) {
                controller.setMediaItems(items, startIdx, 0L)
                controller.prepare()
                loopState = AbLoopController.clearLoop()
                activeLoopLabel = null
                selectedWordLineIdx = -1
                rangeAnchorWordIdx = -1
                selectedWordLabel = null
                practiceLineIndex = null
            }
        }
    }

    LaunchedEffect(playbackSpeed, mediaController) {
        mediaController?.playbackParameters = PlaybackParameters(playbackSpeed, 1.0f)
    }

    LaunchedEffect(mediaController, loopState, snippetEndMs) {
        while (true) {
            val controller = mediaController
            if (controller != null) {
                val current = controller.currentPosition.coerceAtLeast(0L)
                positionMs = current
                val realDuration = controller.duration
                if (realDuration > 0L) durationMs = realDuration
                val endCap = snippetEndMs
                if (endCap != null && current >= endCap) {
                    controller.pause()
                    snippetEndMs = null
                }
                val loopTarget = AbLoopController.nextLoopSeekTarget(loopState, current)
                if (loopTarget != null) {
                    controller.seekTo(loopTarget)
                    positionMs = loopTarget
                }
            }
            delay(80L)
        }
    }

    // Apply real-time timing offset nudge without modifying raw timestamps
    val effectivePositionMs = (positionMs - track.timingOffsetMs).coerceAtLeast(0L)
    val primaryLines = primaryParsed?.lines.orEmpty()
    val allKoreanWordPool = remember(primaryLines) {
        primaryLines.flatMap { HangulTextHelper.koreanTokensOnly(it.text) }.distinct()
    }
    val activeLayerId = primaryLayer?.id ?: "legacy_${track.id}"
    val timingsByLine = remember(wordTimings, activeLayerId) {
        wordTimings.filter { it.layerId == activeLayerId }.groupBy { it.lineIndex }
    }
    val lineWordSpans = remember(primaryLines, durationMs, timingsByLine) {
        primaryLines.mapIndexed { idx, line ->
            val dbActive = timingsByLine[idx]?.filter { it.isActive }?.sortedBy { it.wordIndex }.orEmpty()
            if (dbActive.isNotEmpty()) {
                HangulTextHelper.WordSpanResult(
                    spans = dbActive.mapIndexed { wIdx, wt ->
                        HangulTextHelper.WordSpan(
                            index = wIdx,
                            text = wt.wordText,
                            isKorean = wt.isHangul,
                            cleanKorean = if (wt.isHangul) HangulTextHelper.extractHangulCore(wt.wordText) else "",
                            startMs = wt.startMs,
                            endMs = wt.endMs,
                            isEstimated = false
                        )
                    },
                    isEstimated = false
                )
            } else {
                val nextStart = primaryLines.getOrNull(idx + 1)?.startMs ?: durationMs.takeIf { it > (line.startMs ?: 0L) }
                HangulTextHelper.resolveWordSpans(line, nextLineStartMs = nextStart)
            }
        }
    }
    val lineEngineBadge = remember(primaryLines, timingsByLine) {
        primaryLines.mapIndexed { idx, line ->
            val dbActive = timingsByLine[idx]?.firstOrNull { it.isActive }
            when {
                dbActive != null -> WordSyncEngine.fromTag(dbActive.sourceEngine)
                line.words.isNotEmpty() -> WordSyncEngine.YAML_EXACT
                else -> null
            }
        }
    }
    val activeIndices = remember(primaryLines, effectivePositionMs) {
        LyricsfileParser.findActiveLineIndices(primaryLines, effectivePositionMs)
    }
    val activePrimaryIndex = activeIndices.minOrNull() ?: -1

    fun startLoopRange(rawStartMs: Long, rawEndMs: Long, label: String, autoPlay: Boolean = true) {
        val adjStart = (rawStartMs + track.timingOffsetMs).coerceAtLeast(0L)
        val adjEnd = (rawEndMs + track.timingOffsetMs).coerceAtLeast(adjStart + 220L)
        snippetEndMs = null
        loopState = AbLoopState(startMs = adjStart, endMs = adjEnd)
        activeLoopLabel = label
        mediaController?.seekTo(adjStart)
        positionMs = adjStart
        if (autoPlay) mediaController?.play()
    }

    fun clearActiveLoop() {
        loopState = AbLoopController.clearLoop()
        activeLoopLabel = null
        rangeAnchorWordIdx = -1
        selectedWordLineIdx = -1
        selectedWordLabel = null
    }

    // NO auto-jumping during manual sync or editing! Only follow if user explicitly enables Follow Play.
    LaunchedEffect(activePrimaryIndex, autoScrollOnPlay, syncModeActive, isPlaying) {
        if (autoScrollOnPlay && !syncModeActive && isPlaying && activePrimaryIndex >= 0) {
            listState.animateScrollToItem((activePrimaryIndex + 2).coerceAtLeast(0))
        }
    }

    // SAF multi-format lyric file picker (.yaml, .yml, .lrc, .txt)
    val lyricFilePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            val raw = runCatching {
                context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
            }.getOrNull()
            if (!raw.isNullOrBlank()) {
                val fileName = resolveDisplayName(context, uri)
                val hint = when {
                    fileName.endsWith(".yaml", true) || fileName.endsWith(".yml", true) ->
                        LyricsfileParser.LyricFormat.LYRICSFILE_YAML
                    fileName.endsWith(".lrc", true) ->
                        LyricsfileParser.LyricFormat.SYNCED_LRC
                    else -> null
                }
                val parsed = LyricsfileParser.parseAuto(raw, hint)
                onSaveLayer(
                    null,
                    fileName.substringBeforeLast('.').ifBlank { parsed.format.displayLabel },
                    "ko",
                    parsed.format.dbValue,
                    raw,
                    parsed.lines.size,
                    parsed.hasWordTiming,
                    layers.isEmpty()
                )
                onAutoFillMetadata(parsed.title, parsed.artist, parsed.durationMs)
                Toast.makeText(context, parsed.detectionBadge(), Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(context, "Could not read lyric file.", Toast.LENGTH_SHORT).show()
            }
        }
    }

    // Export current primary synced track back to YAML-synced format
    val exportYamlLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/x-yaml")
    ) { uri: Uri? ->
        val parsed = primaryParsed
        if (uri != null && parsed != null) {
            val docToExport = if (repairViewEncoding) {
                LyricsfileParser.parseAuto(
                    primaryLayer?.rawContent ?: track.lrcContent,
                    parsed.format,
                    LyricsfileParser.ParseOptions(repairEncoding = true)
                )
            } else {
                parsed
            }
            val yamlOut = LyricsfileParser.serializeYaml(docToExport)
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(yamlOut.toByteArray(Charsets.UTF_8))
                } ?: error("Could not open destination file.")
            }.onSuccess {
                Toast.makeText(context, "Exported YAML-synced lyrics!", Toast.LENGTH_SHORT).show()
            }.onFailure { err ->
                Toast.makeText(context, err.message ?: "YAML export failed.", Toast.LENGTH_LONG).show()
            }
        }
    }

    val micLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) onStartSpeech("ko-KR")
        else Toast.makeText(context, "Microphone permission is needed for shadowing check.", Toast.LENGTH_SHORT).show()
    }

    LaunchedEffect(speechState, shadowingTargetLine) {
        val target = shadowingTargetLine
        if (target != null && speechState is SpeechCaptureState.Result) {
            onScoreShadowing(target, speechState.text)
            onResetSpeech()
        }
    }

    val isListening = speechState is SpeechCaptureState.Listening || speechState is SpeechCaptureState.Partial

    fun persistEditedLineTimestamp(lineIdx: Int, newStartMs: Long) {
        val parsed = primaryParsed ?: return
        val updatedLines = parsed.lines.mapIndexed { idx, line ->
            if (idx == lineIdx) {
                val clamped = newStartMs.coerceAtLeast(0L)
                val delta = line.startMs?.let { clamped - it } ?: 0L
                val updatedWords = if (line.words.isNotEmpty()) {
                    line.words.map { w ->
                        w.copy(
                            startMs = (w.startMs + delta).coerceAtLeast(0L),
                            endMs = w.endMs?.let { (it + delta).coerceAtLeast(0L) }
                        )
                    }
                } else emptyList()
                line.copy(
                    startMs = clamped,
                    endMs = line.endMs?.let { (it + delta).coerceAtLeast(clamped + 100L) },
                    words = updatedWords
                )
            } else line
        }
        val updatedDoc = parsed.copy(lines = updatedLines)
        val serialized = LyricsfileParser.serialize(updatedDoc)
        val targetLayer = primaryLayer
        if (targetLayer != null) {
            val outFmt = if (serialized.trimStart().startsWith("version:")) {
                LyricsfileParser.LyricFormat.LYRICSFILE_YAML.dbValue
            } else {
                LyricsfileParser.LyricFormat.SYNCED_LRC.dbValue
            }
            onUpdateLayerContent(targetLayer.id, serialized, outFmt, updatedLines.size, updatedDoc.hasWordTiming)
        } else {
            onUpdateLrc(serialized)
        }
    }

    fun openSmartPasteModal() {
        val clipText = clipboard.getText()?.text.orEmpty()
        layerDraftRaw = clipText
        if (clipText.isNotBlank()) {
            val detected = LyricsfileParser.parseAuto(clipText)
            layerDraftBadge = detected.detectionBadge()
            layerDraftName = when (detected.format) {
                LyricsfileParser.LyricFormat.LYRICSFILE_YAML ->
                    if (detected.hasWordTiming) "Original (Word-Sync)" else "Original (YAML)"
                LyricsfileParser.LyricFormat.SYNCED_LRC -> "Original (LRC)"
                LyricsfileParser.LyricFormat.PLAIN_TEXT ->
                    if (layers.isEmpty()) "Original (Plain)" else "Layer ${layers.size + 1}"
            }
        } else {
            layerDraftBadge = null
            layerDraftName = if (layers.isEmpty()) "Original (Korean)" else "Layer ${layers.size + 1}"
        }
        layerDraftMakePrimary = layers.isEmpty()
        showAddLayerDialog = true
    }

    // Root vertical layout: Scrollable content on top, FROZEN STICKY bottom control bar outside LazyColumn!
    Column(
        modifier = modifier
            .fillMaxSize()
            .testTag("song_player_workspace")
    ) {
        // Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back to song shelf")
            }
            Column(modifier = Modifier.weight(1f)) {
                Text("SONG LYRIC STUDIO", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
                Text(track.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            OutlinedButton(
                onClick = {
                    if (primaryParsed?.lines.isNullOrEmpty()) {
                        Toast.makeText(context, "Add lyrics first to start a challenge.", Toast.LENGTH_SHORT).show()
                    } else {
                        onBuildChallenge(primaryParsed, translationLayerForQuiz)
                        showChallengeDialog = true
                    }
                },
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                modifier = Modifier.height(48.dp).testTag("practice_song_button")
            ) {
                Icon(Icons.Filled.Quiz, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Practice")
            }
        }

        // Scrollable lyrics & layer workspace
        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.weight(1f)
        ) {
            if (playbackError != null) {
                item {
                    Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.errorContainer, modifier = Modifier.fillMaxWidth()) {
                        Text(playbackError.orEmpty(), color = MaterialTheme.colorScheme.onErrorContainer, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(10.dp))
                    }
                }
            }

            if (songFinishedBanner) {
                item {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.tertiaryContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Track ended! Ready to test recall?", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                            Button(
                                onClick = {
                                    songFinishedBanner = false
                                    onBuildChallenge(primaryParsed, translationLayerForQuiz)
                                    showChallengeDialog = true
                                },
                                modifier = Modifier.height(48.dp)
                            ) { Text("Challenge") }
                        }
                    }
                }
            }

            // Lyric Source & Multi-Layer Toolbar
            item {
                HanjiCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("LYRIC LAYERS (${layers.size})", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Rom", style = MaterialTheme.typography.labelSmall)
                            Spacer(Modifier.width(4.dp))
                            Switch(
                                checked = track.showRomanization,
                                onCheckedChange = onToggleRomanization,
                                modifier = Modifier.testTag("song_romanization_toggle")
                            )
                        }
                    }

                    Spacer(Modifier.height(6.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Button(
                            onClick = { openSmartPasteModal() },
                            modifier = Modifier.height(48.dp).testTag("smart_paste_lyrics_button")
                        ) {
                            Icon(Icons.Filled.ContentPaste, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Paste Lyrics")
                        }
                        OutlinedButton(
                            onClick = { lyricFilePicker.launch(arrayOf("*/*")) },
                            modifier = Modifier.height(48.dp).testTag("import_lrc_button")
                        ) {
                            Icon(Icons.Filled.Subtitles, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Import File")
                        }
                        OutlinedButton(
                            onClick = { showLrclibDialog = true },
                            modifier = Modifier.height(48.dp).testTag("lrclib_search_button")
                        ) {
                            Icon(Icons.Filled.Search, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("LRCLIB")
                        }
                        OutlinedButton(
                            onClick = { showManageLayersDialog = true },
                            enabled = layers.isNotEmpty(),
                            modifier = Modifier.height(48.dp).testTag("manage_layers_button")
                        ) {
                            Icon(Icons.Filled.Layers, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Manage")
                        }
                        OutlinedButton(
                            onClick = {
                                val sample = primaryLines.take(24).joinToString("\n") { it.text }
                                onAnalyzeSongHybrid(track.title, sample)
                            },
                            enabled = !isAiLoading,
                            modifier = Modifier.height(48.dp).testTag("song_hybrid_analyze_button")
                        ) {
                            Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (hasApiKey) "AI Key Lines" else "Key Lines")
                        }
                        Button(
                            onClick = { showAutoAlignDialog = true },
                            enabled = primaryLines.isNotEmpty() && alignmentProgress == null,
                            modifier = Modifier.height(48.dp).testTag("auto_align_words_button")
                        ) {
                            Icon(Icons.Filled.GraphicEq, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Auto-Align Words (Offline)")
                        }
                        if (primaryParsed != null && primaryLines.isNotEmpty()) {
                            OutlinedButton(
                                onClick = {
                                    val safeTitle = track.title.replace(Regex("[^A-Za-z0-9_-]"), "_").ifBlank { "lyrics" }
                                    exportYamlLauncher.launch("${safeTitle}.yaml")
                                },
                                modifier = Modifier.height(48.dp).testTag("export_yaml_lyrics_button")
                            ) {
                                Text("Export YAML")
                            }
                        }
                    }

                    // Format badge + opt-in encoding repair + speaker filter pills
                    if (primaryParsed != null) {
                        Spacer(Modifier.height(8.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.tertiaryContainer,
                                modifier = Modifier.testTag("lyric_format_badge")
                            ) {
                                Text(
                                    primaryParsed.format.displayLabel,
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                            if (primaryParsed.hasCorruptedEncoding) {
                                FilterChip(
                                    selected = repairViewEncoding,
                                    onClick = { repairViewEncoding = !repairViewEncoding },
                                    label = { Text(if (repairViewEncoding) "Encoding Repaired" else "Repair encoding?") },
                                    modifier = Modifier.testTag("repair_encoding_toggle_chip")
                                )
                            }
                            if (primaryParsed.promoLinesDetected > 0) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f)
                                ) {
                                    Text(
                                        "${primaryParsed.promoLinesDetected} promo line(s)",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }
                        if (primaryParsed.detectedSpeakers.isNotEmpty()) {
                            Spacer(Modifier.height(6.dp))
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                FilterChip(
                                    selected = selectedSpeakerFilter == null,
                                    onClick = { selectedSpeakerFilter = null },
                                    label = { Text("All") },
                                    modifier = Modifier.testTag("speaker_filter_all")
                                )
                                primaryParsed.detectedSpeakers.forEach { spk ->
                                    val label = if (repairViewEncoding) LyricsfileParser.repairCorruptedEncoding(spk) else spk
                                    FilterChip(
                                        selected = selectedSpeakerFilter == spk,
                                        onClick = { selectedSpeakerFilter = if (selectedSpeakerFilter == spk) null else spk },
                                        label = { Text(label) },
                                        modifier = Modifier.testTag("speaker_filter_$spk")
                                    )
                                }
                            }
                        }
                    }
                    if (!alignmentStatusMessage.isNullOrBlank()) {
                        Spacer(Modifier.height(6.dp))
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth().testTag("alignment_status_chip")
                        ) {
                            Text(
                                alignmentStatusMessage,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }

                    // Independent layer visibility toggle chips
                    if (layers.isNotEmpty()) {
                        Spacer(Modifier.height(8.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            layers.forEach { layer ->
                                FilterChip(
                                    selected = layer.isVisible,
                                    onClick = { onSetLayerVisible(layer.id, !layer.isVisible) },
                                    leadingIcon = {
                                        Icon(
                                            if (layer.isPrimary) Icons.Filled.Star
                                            else if (layer.isVisible) Icons.Filled.Visibility
                                            else Icons.Filled.VisibilityOff,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    },
                                    label = {
                                        val tag = when (layer.format) {
                                            "lyricsfile_yaml" -> if (layer.hasWordTiming) "YAML+" else "YAML"
                                            "lrc" -> "LRC"
                                            else -> "TXT"
                                        }
                                        Text("${layer.name} [$tag]")
                                    }
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(
                                checked = syncModeActive,
                                onCheckedChange = { syncModeActive = it },
                                modifier = Modifier.testTag("sync_mode_checkbox")
                            )
                            Text("Sync Mode (no jump)", style = MaterialTheme.typography.bodySmall)
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Follow Play", style = MaterialTheme.typography.bodySmall)
                            Spacer(Modifier.width(4.dp))
                            Switch(
                                checked = autoScrollOnPlay,
                                onCheckedChange = { autoScrollOnPlay = it },
                                enabled = !syncModeActive
                            )
                        }
                    }
                }
            }

            // Hybrid AI / Shadowing Cards
            if (isAiLoading) {
                item {
                    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(8.dp))
                        Text("Checking hybrid tutor...", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            if (songAnalysisResult != null) {
                item {
                    HanjiCard(modifier = Modifier.fillMaxWidth()) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("KEY LINES & SLANG NOTES", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
                            GradingSourceBadge(source = songAnalysisResult.source)
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(songAnalysisResult.summary, style = MaterialTheme.typography.bodySmall)
                        songAnalysisResult.keyExpressions.forEach { Text("• $it", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary) }
                        if (songAnalysisResult.slangNotes.isNotBlank()) {
                            Text(songAnalysisResult.slangNotes, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
            if (lyricConvertResult != null) {
                item {
                    HanjiCard(modifier = Modifier.fillMaxWidth()) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("LYRIC → NORMAL SPEECH (-요)", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.tertiary)
                            GradingSourceBadge(source = lyricConvertResult.source)
                        }
                        Text("Lyric: ${lyricConvertResult.originalLine}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(lyricConvertResult.politeEveryday, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = MaterialTheme.colorScheme.primary)
                        if (lyricConvertResult.englishMeaning.isNotBlank()) Text(lyricConvertResult.englishMeaning, style = MaterialTheme.typography.bodySmall)
                        Text(lyricConvertResult.explanation, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            if (shadowingScore != null) {
                item {
                    HanjiCard(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            "ECHO SHADOWING SCORE: ${shadowingScore.scorePercent}%",
                            style = MaterialTheme.typography.titleSmall,
                            color = if (shadowingScore.passed) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.secondary
                        )
                        Text(shadowingScore.feedback, style = MaterialTheme.typography.bodySmall)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            shadowingScore.syllableDiff.forEach { diff ->
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = if (diff.matched) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.secondaryContainer
                                ) {
                                    Text(diff.char.toString(), style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold), modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                                }
                            }
                        }
                    }
                }
            }

            // Stacked Multi-Layer Synchronized Lyric Lines
            if (primaryLines.isEmpty()) {
                item {
                    HanjiCard(modifier = Modifier.fillMaxWidth()) {
                        Text("No lyrics added yet", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "Tap \"Paste Lyrics\" to auto-detect Lyricsfile YAML, LRC, or plain text from your clipboard — or import a file / search LRCLIB.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(8.dp))
                        OutlinedButton(
                            onClick = { onTranscribeMissingLyrics(track) },
                            modifier = Modifier.height(48.dp).testTag("transcribe_missing_lyrics_button")
                        ) {
                            Icon(Icons.Filled.GraphicEq, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Transcribe Missing Lyrics (Tier 3)")
                        }
                    }
                }
            } else {
                itemsIndexed(primaryLines, key = { idx, line -> "${idx}_${line.startMs ?: 0L}_${line.text.hashCode()}" }) { idx, line ->
                    val isActive = idx in activeIndices
                    val isSelected = idx == selectedLineIndex
                    val showPrimaryText = primaryLayer?.isVisible ?: true
                    val spanResult = lineWordSpans.getOrNull(idx) ?: HangulTextHelper.WordSpanResult(emptyList(), isEstimated = true)
                    val activeWordIdx = if (isActive) {
                        HangulTextHelper.findActiveWordSpanIndex(spanResult.spans, effectivePositionMs)
                    } else -1
                    val hasKorean = remember(line.text) { HangulTextHelper.containsHangul(line.text) }

                    val isSpeakerHighlighted = selectedSpeakerFilter != null && line.speaker == selectedSpeakerFilter
                    val displaySpeaker = line.speaker?.takeIf { it.isNotBlank() }?.let {
                        if (repairViewEncoding) LyricsfileParser.repairCorruptedEncoding(it) else it
                    }
                    val displayLineText = if (repairViewEncoding) LyricsfileParser.repairCorruptedEncoding(line.text) else line.text
                    Surface(
                        onClick = { selectedLineIndex = idx },
                        shape = RoundedCornerShape(14.dp),
                        color = when {
                            isSelected && syncModeActive -> MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f)
                            isActive -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.68f)
                            isSpeakerHighlighted -> MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.35f)
                            line.isInstrumental -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                            else -> MaterialTheme.colorScheme.surface
                        },
                        border = BorderStroke(
                            width = if (isSelected || isActive || isSpeakerHighlighted) 1.5.dp else 1.dp,
                            color = when {
                                isSelected && syncModeActive -> MaterialTheme.colorScheme.secondary
                                isActive -> MaterialTheme.colorScheme.primary
                                isSpeakerHighlighted -> MaterialTheme.colorScheme.tertiary
                                else -> MaterialTheme.colorScheme.outlineVariant
                            }
                        ),
                        modifier = Modifier.fillMaxWidth().testTag("lyric_line_$idx")
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    TextButton(
                                        onClick = {
                                            selectedLineIndex = idx
                                            line.startMs?.let { s ->
                                                mediaController?.seekTo((s + track.timingOffsetMs).coerceAtLeast(0L))
                                            }
                                        },
                                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
                                        modifier = Modifier.height(48.dp)
                                    ) {
                                        val timeStr = line.startMs?.let { LrcParser.formatTimestamp(it) } ?: "--:--.--"
                                        val endStr = line.endMs?.let { " → ${LrcParser.formatTimestamp(it)}" }.orEmpty()
                                        Text(
                                            "$timeStr$endStr",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary
                                        )
                                    }
                                    if (displaySpeaker != null) {
                                        Surface(
                                            shape = RoundedCornerShape(999.dp),
                                            color = MaterialTheme.colorScheme.secondaryContainer
                                        ) {
                                            Text(
                                                displaySpeaker,
                                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                    if (line.isInstrumental) {
                                        Text(
                                            "♪ Rest",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    } else if (line.isPromoOrNoise) {
                                        Text(
                                            "Promo",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.error
                                        )
                                    }
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    // Compare alignment engines on this line
                                    IconButton(
                                        onClick = {
                                            selectedLineIndex = idx
                                            compareLineIndex = idx
                                        },
                                        modifier = Modifier.testTag("compare_line_button_$idx")
                                    ) {
                                        Icon(
                                            Icons.Filled.CompareArrows,
                                            contentDescription = "Compare alignment engines",
                                            tint = MaterialTheme.colorScheme.secondary
                                        )
                                    }
                                    // Compact "Practice this part" button on EVERY lyric line
                                    IconButton(
                                        onClick = {
                                            selectedLineIndex = idx
                                            val start = line.startMs ?: 0L
                                            val end = line.endMs
                                                ?: primaryLines.getOrNull(idx + 1)?.startMs
                                                ?: (start + 3_500L)
                                            if (line.startMs != null) {
                                                startLoopRange(start, end, "Line ${idx + 1}")
                                            }
                                            practiceLineIndex = idx
                                        },
                                        modifier = Modifier.testTag("practice_line_button_$idx")
                                    ) {
                                        Icon(
                                            Icons.Rounded.School,
                                            contentDescription = "Practice this part",
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                    IconButton(onClick = {
                                        mediaController?.pause()
                                        onConvertLyricToPolite(line.text)
                                    }) {
                                        Icon(Icons.Filled.Transform, contentDescription = "Convert to polite speech", tint = MaterialTheme.colorScheme.tertiary)
                                    }
                                    IconButton(onClick = {
                                        mediaController?.pause()
                                        shadowingTargetLine = line.text
                                        if (isListening) onStopSpeech()
                                        else {
                                            val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                                            if (granted) onStartSpeech("ko-KR") else micLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                        }
                                    }) {
                                        Icon(
                                            if (isListening && shadowingTargetLine == line.text) Icons.Filled.MicOff else Icons.Filled.Mic,
                                            contentDescription = "Echo shadowing",
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                    IconButton(onClick = {
                                        onBookmarkToSrs(
                                            "songline_${line.text.hashCode()}",
                                            line.text,
                                            "Bookmarked from ${track.title}",
                                            "song",
                                            "Tap Korean words in Song Studio for glosses."
                                        )
                                        Toast.makeText(context, "Saved line to SRS Queue!", Toast.LENGTH_SHORT).show()
                                    }) {
                                        Icon(Icons.Filled.BookmarkAdd, contentDescription = "Bookmark line", tint = MaterialTheme.colorScheme.secondary)
                                    }
                                }
                            }

                            // Primary line: Highlight ONLY Korean (Hangul) tokens; keep English/numbers/punctuation muted plain text
                            if (showPrimaryText) {
                                if (hasKorean) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        val engTag = lineEngineBadge.getOrNull(idx)
                                        Surface(
                                            shape = RoundedCornerShape(6.dp),
                                            color = if (spanResult.isEstimated) {
                                                MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f)
                                            } else {
                                                MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.8f)
                                            }
                                        ) {
                                            Text(
                                                text = engTag?.shortBadge
                                                    ?: if (spanResult.isEstimated) "Estimated word timing" else "Exact word timing",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (spanResult.isEstimated) {
                                                    MaterialTheme.colorScheme.onSecondaryContainer
                                                } else {
                                                    MaterialTheme.colorScheme.onTertiaryContainer
                                                },
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        spanResult.spans.forEachIndexed { wIdx, span ->
                                            if (span.isKorean) {
                                                val wordActive = wIdx == activeWordIdx
                                                val isRangeSelected = selectedWordLineIdx == idx && rangeAnchorWordIdx == wIdx
                                                Surface(
                                                    onClick = {
                                                        val clean = span.cleanKorean.ifBlank { span.text }
                                                        if (selectedWordLineIdx == idx && rangeAnchorWordIdx >= 0 && rangeAnchorWordIdx != wIdx) {
                                                            // Second tap on another Korean word in the same line loops the word range!
                                                            val lo = minOf(rangeAnchorWordIdx, wIdx)
                                                            val hi = maxOf(rangeAnchorWordIdx, wIdx)
                                                            val loSpan = spanResult.spans[lo]
                                                            val hiSpan = spanResult.spans[hi]
                                                            startLoopRange(
                                                                loSpan.startMs,
                                                                hiSpan.endMs,
                                                                "${loSpan.cleanKorean.ifBlank { loSpan.text }}…${hiSpan.cleanKorean.ifBlank { hiSpan.text }}"
                                                            )
                                                            selectedWordLabel = clean
                                                            rangeAnchorWordIdx = -1
                                                        } else {
                                                            selectedWordLineIdx = idx
                                                            rangeAnchorWordIdx = wIdx
                                                            selectedWordLabel = clean
                                                            if (line.startMs != null || !spanResult.isEstimated) {
                                                                startLoopRange(span.startMs, span.endMs, clean)
                                                            } else {
                                                                glossWord = clean
                                                            }
                                                        }
                                                    },
                                                    shape = RoundedCornerShape(8.dp),
                                                    color = when {
                                                        wordActive -> MaterialTheme.colorScheme.primary
                                                        isRangeSelected -> MaterialTheme.colorScheme.tertiaryContainer
                                                        isActive -> MaterialTheme.colorScheme.primaryContainer
                                                        else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                                                    },
                                                    modifier = Modifier.minimumInteractiveComponentSize()
                                                ) {
                                                    Text(
                                                        span.text,
                                                        color = when {
                                                            wordActive -> MaterialTheme.colorScheme.onPrimary
                                                            isRangeSelected -> MaterialTheme.colorScheme.onTertiaryContainer
                                                            else -> MaterialTheme.colorScheme.onSurface
                                                        },
                                                        style = MaterialTheme.typography.bodyLarge.copy(
                                                            fontWeight = if (wordActive || isActive || isRangeSelected) FontWeight.Bold else FontWeight.Medium
                                                        ),
                                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                                                    )
                                                }
                                            } else {
                                                // English, punctuation, numbers rendered in muted plain text (never highlighted!)
                                                Text(
                                                    span.text,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    modifier = Modifier.padding(horizontal = 2.dp, vertical = 6.dp)
                                                )
                                            }
                                        }
                                    }
                                    if (selectedWordLineIdx == idx && !selectedWordLabel.isNullOrBlank()) {
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                if (rangeAnchorWordIdx >= 0) "Looping \"${selectedWordLabel}\" • Tap another Korean word to loop range"
                                                else "Selected: ${selectedWordLabel}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.tertiary,
                                                modifier = Modifier.weight(1f)
                                            )
                                            TextButton(
                                                onClick = { selectedWordLabel?.let { glossWord = it } },
                                                modifier = Modifier.height(48.dp)
                                            ) { Text("Gloss") }
                                        }
                                    }
                                } else {
                                    // Non-Hangul / instrumental / promo line rendered clearly
                                    Text(
                                        text = if (line.isInstrumental) "— Instrumental / Rest —" else displayLineText,
                                        color = if (line.isPromoOrNoise) {
                                            MaterialTheme.colorScheme.error.copy(alpha = 0.75f)
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                                        },
                                        style = MaterialTheme.typography.bodyMedium
                                    )
                                }
                            }

                            // Secondary visible layers stacked underneath (matched by timestamp or index)
                            secondaryVisibleLayers.forEach { secLayer ->
                                val secLines = parsedLayerMap[secLayer.id]?.lines.orEmpty()
                                val matchedText = findMatchedSecondaryText(line, idx, secLines)
                                if (!matchedText.isNullOrBlank()) {
                                    Text(
                                        "${secLayer.name}: $matchedText",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            // Per-line fine-tune controls shown when line is selected in Sync Mode (or tapped)
                            if (isSelected && (syncModeActive || line.startMs == null)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    OutlinedButton(
                                        onClick = { persistEditedLineTimestamp(idx, (line.startMs ?: positionMs) - 100L) },
                                        modifier = Modifier.height(48.dp)
                                    ) { Text("-100ms") }
                                    OutlinedButton(
                                        onClick = { persistEditedLineTimestamp(idx, effectivePositionMs) },
                                        modifier = Modifier.height(48.dp)
                                    ) { Text("Set to Now") }
                                    OutlinedButton(
                                        onClick = { persistEditedLineTimestamp(idx, (line.startMs ?: positionMs) + 100L) },
                                        modifier = Modifier.height(48.dp)
                                    ) { Text("+100ms") }
                                }
                            }

                            if (track.showRomanization && KoreanGrammarEngine.tokenizeKoreanWords(line.text).isNotEmpty()) {
                                Text(
                                    "Hint: ${KoreanGrammarEngine.detectSpeechLevel(line.text).label} • Tap Korean words for gloss",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.secondary
                                )
                            }
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(12.dp)) }
        }

        // =========================================================================
        // FROZEN STICKY BOTTOM BAR (OUTSIDE LazyColumn — never jumps or scrolls!)
        // Mini Player + Timing Offset Nudge + Auto-advance Toggle + Primary Sync CTA
        // =========================================================================
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            tonalElevation = 6.dp,
            shadowElevation = 8.dp,
            modifier = Modifier.fillMaxWidth().testTag("sticky_sync_player_bar")
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                // Seek bar + time readout + loop chip
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(LrcParser.formatTimestamp(positionMs), style = MaterialTheme.typography.labelSmall)
                    Slider(
                        value = positionMs.toFloat().coerceIn(0f, durationMs.toFloat()),
                        onValueChange = { next ->
                            snippetEndMs = null
                            positionMs = next.toLong()
                            mediaController?.seekTo(next.toLong())
                        },
                        valueRange = 0f..durationMs.toFloat().coerceAtLeast(1f),
                        modifier = Modifier.weight(1f).height(32.dp)
                    )
                    Text(LrcParser.formatTimestamp(durationMs), style = MaterialTheme.typography.labelSmall)
                }

                // Active word / line / A-B loop indicator chip
                activeLoopLabel?.takeIf { loopState.isActive }?.let { lbl ->
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.tertiaryContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                "Looping: $lbl",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onTertiaryContainer,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = { clearActiveLoop() }, modifier = Modifier.height(48.dp)) {
                                Text("Clear")
                            }
                        }
                    }
                }

                // Mini Player transport + speed + A-B loop
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Button(
                        onClick = {
                            snippetEndMs = null
                            val c = mediaController
                            if (c != null) {
                                if (isPlaying) c.pause() else c.play()
                            }
                        },
                        contentPadding = PaddingValues(horizontal = 12.dp),
                        modifier = Modifier.height(48.dp).testTag("song_play_pause_button")
                    ) {
                        Icon(if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow, contentDescription = if (isPlaying) "Pause" else "Play")
                        Spacer(Modifier.width(4.dp))
                        Text(if (isPlaying) "Pause" else "Play")
                    }
                    OutlinedButton(
                        onClick = {
                            loopState = AbLoopController.setPointA(loopState, positionMs, durationMs)
                            activeLoopLabel = if (loopState.isActive) "A–B Section" else null
                        },
                        contentPadding = PaddingValues(horizontal = 10.dp),
                        modifier = Modifier.height(48.dp).testTag("loop_set_a_button")
                    ) { Text(if (loopState.startMs != null) "A*" else "Set A") }
                    OutlinedButton(
                        onClick = {
                            loopState = AbLoopController.setPointB(loopState, positionMs, durationMs)
                            activeLoopLabel = if (loopState.isActive) "A–B Section" else null
                        },
                        contentPadding = PaddingValues(horizontal = 10.dp),
                        modifier = Modifier.height(48.dp).testTag("loop_set_b_button")
                    ) { Text(if (loopState.endMs != null) "B*" else "Set B") }
                    IconButton(
                        onClick = { clearActiveLoop() },
                        modifier = Modifier.testTag("loop_clear_button")
                    ) { Icon(Icons.Filled.Loop, contentDescription = "Clear loop") }
                    listOf(0.6f, 0.75f, 0.85f, 1.0f).forEach { spd ->
                        FilterChip(
                            selected = playbackSpeed == spd,
                            onClick = { playbackSpeed = spd },
                            label = { Text("${spd}x") }
                        )
                    }
                }

                HorizontalDivider()

                // Real-time Timing Offset Nudge Row (does not overwrite raw timestamps!)
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        "Offset: ${if (track.timingOffsetMs >= 0) "+" else ""}${track.timingOffsetMs}ms",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = if (track.timingOffsetMs != 0L) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(end = 4.dp)
                    )
                    listOf(-500L, -100L, -50L).forEach { delta ->
                        Surface(
                            onClick = { onUpdateTimingOffset(track.timingOffsetMs + delta) },
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.minimumInteractiveComponentSize().testTag("offset_nudge_$delta")
                        ) {
                            Text("${delta}", style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp))
                        }
                    }
                    Surface(
                        onClick = { onUpdateTimingOffset(0L) },
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        modifier = Modifier.minimumInteractiveComponentSize().testTag("offset_reset_button")
                    ) {
                        Text("Reset", style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp))
                    }
                    listOf(50L, 100L, 500L).forEach { delta ->
                        Surface(
                            onClick = { onUpdateTimingOffset(track.timingOffsetMs + delta) },
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.minimumInteractiveComponentSize().testTag("offset_nudge_plus_$delta")
                        ) {
                            Text("+$delta", style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp))
                        }
                    }
                }

                // Primary pinned Sync button + Auto-advance on Tap switch (default OFF)
                if (primaryLines.isNotEmpty()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                val target = selectedLineIndex.coerceIn(0, primaryLines.lastIndex)
                                persistEditedLineTimestamp(target, effectivePositionMs)
                                if (track.autoAdvanceOnTap && target < primaryLines.lastIndex) {
                                    selectedLineIndex = target + 1
                                }
                            },
                            modifier = Modifier.weight(1f).height(48.dp).testTag("sticky_sync_tap_button")
                        ) {
                            Text(
                                "Stamp L${selectedLineIndex + 1} @ ${LrcParser.formatTimestamp(effectivePositionMs)}",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Auto-adv", style = MaterialTheme.typography.labelSmall)
                            Spacer(Modifier.width(4.dp))
                            Switch(
                                checked = track.autoAdvanceOnTap,
                                onCheckedChange = onUpdateAutoAdvance,
                                modifier = Modifier.testTag("auto_advance_switch")
                            )
                        }
                    }
                }
            }
        }
    }

    // Smart Paste / Add Lyric Layer Dialog
    if (showAddLayerDialog) {
        AlertDialog(
            onDismissRequest = { showAddLayerDialog = false },
            title = { Text("Add Lyric Layer") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedButton(
                            onClick = {
                                val text = clipboard.getText()?.text.orEmpty()
                                layerDraftRaw = text
                                layerDraftBadge = if (text.isNotBlank()) LyricsfileParser.parseAuto(text).detectionBadge() else "Clipboard is empty"
                            },
                            modifier = Modifier.height(48.dp)
                        ) {
                            Icon(Icons.Filled.ContentPaste, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Paste Clipboard")
                        }
                    }
                    layerDraftBadge?.let { badge ->
                        Surface(shape = RoundedCornerShape(8.dp), color = MaterialTheme.colorScheme.tertiaryContainer) {
                            Text(badge, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp))
                        }
                    }
                    OutlinedTextField(
                        value = layerDraftName,
                        onValueChange = { layerDraftName = it },
                        label = { Text("Layer Name (e.g. Korean, English, Romanized)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = layerDraftLang,
                        onValueChange = { layerDraftLang = it },
                        label = { Text("Language tag (ko, en, ko-Latn)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = layerDraftMakePrimary, onCheckedChange = { layerDraftMakePrimary = it })
                        Text("Set as Primary / Original layer (used for sync & quizzes)", style = MaterialTheme.typography.bodySmall)
                    }
                    OutlinedTextField(
                        value = layerDraftRaw,
                        onValueChange = {
                            layerDraftRaw = it
                            layerDraftBadge = if (it.isNotBlank()) {
                                val opts = LyricsfileParser.ParseOptions(
                                    repairEncoding = layerDraftRepairEncoding,
                                    stripPromoLines = layerDraftStripPromo,
                                    ignoredPatterns = LyricsfileParser.parseIgnoredPatterns(layerDraftIgnoredRaw)
                                )
                                LyricsfileParser.parseAuto(it, options = opts).detectionBadge()
                            } else null
                        },
                        placeholder = { Text("Paste YAML-synced, [mm:ss.xx] LRC, or plain lyrics...") },
                        minLines = 5,
                        maxLines = 9,
                        modifier = Modifier.fillMaxWidth().testTag("layer_raw_input")
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = layerDraftStripPromo, onCheckedChange = { layerDraftStripPromo = it })
                        Text("Strip promo / URL watermark lines", style = MaterialTheme.typography.bodySmall)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = layerDraftRepairEncoding, onCheckedChange = { layerDraftRepairEncoding = it })
                        Text("Repair encoding (Ros? → Rosé, won?t → won't)", style = MaterialTheme.typography.bodySmall)
                    }
                    OutlinedTextField(
                        value = layerDraftIgnoredRaw,
                        onValueChange = { layerDraftIgnoredRaw = it },
                        label = { Text("Ignore lines containing (comma separated)") },
                        placeholder = { Text("e.g. kpoplrcfiles, <follow us") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("layer_ignored_patterns_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (layerDraftRaw.isNotBlank()) {
                            val opts = LyricsfileParser.ParseOptions(
                                repairEncoding = layerDraftRepairEncoding,
                                stripPromoLines = layerDraftStripPromo,
                                ignoredPatterns = LyricsfileParser.parseIgnoredPatterns(layerDraftIgnoredRaw)
                            )
                            val parsed = LyricsfileParser.parseAuto(layerDraftRaw, options = opts)
                            val normalizedRaw = if (layerDraftRepairEncoding || layerDraftStripPromo || layerDraftIgnoredRaw.isNotBlank()) {
                                LyricsfileParser.serialize(parsed)
                            } else {
                                layerDraftRaw
                            }
                            onSaveLayer(
                                null,
                                layerDraftName.ifBlank { parsed.format.displayLabel },
                                layerDraftLang.ifBlank { "ko" },
                                parsed.format.dbValue,
                                normalizedRaw,
                                parsed.lines.size,
                                parsed.hasWordTiming,
                                layerDraftMakePrimary
                            )
                            onAutoFillMetadata(parsed.title, parsed.artist, parsed.durationMs)
                            showAddLayerDialog = false
                            Toast.makeText(context, "Saved layer: ${parsed.detectionBadge()}", Toast.LENGTH_SHORT).show()
                        }
                    },
                    modifier = Modifier.testTag("save_lyric_layer_button")
                ) { Text("Save Layer") }
            },
            dismissButton = { TextButton(onClick = { showAddLayerDialog = false }) { Text("Cancel") } }
        )
    }

    // Manage Layers Dialog (Primary selector + delete)
    if (showManageLayersDialog) {
        AlertDialog(
            onDismissRequest = { showManageLayersDialog = false },
            title = { Text("Manage Lyric Layers") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    layers.forEach { layer ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(layer.name, style = MaterialTheme.typography.titleSmall)
                                    Text("${layer.languageTag} • ${layer.format} • ${layer.lineCount} lines", style = MaterialTheme.typography.labelSmall)
                                }
                                IconButton(onClick = { onSetPrimaryLayer(layer.id) }) {
                                    Icon(
                                        if (layer.isPrimary) Icons.Filled.Star else Icons.Filled.StarOutline,
                                        contentDescription = "Set as Primary layer",
                                        tint = if (layer.isPrimary) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                IconButton(onClick = { onDeleteLayer(layer.id) }) {
                                    Icon(Icons.Filled.DeleteOutline, contentDescription = "Delete layer", tint = MaterialTheme.colorScheme.error)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showManageLayersDialog = false }) { Text("Done") } }
        )
    }

    // Optional LRCLIB Direct Lookup Dialog
    if (showLrclibDialog) {
        AlertDialog(
            onDismissRequest = { showLrclibDialog = false },
            title = { Text("Search LRCLIB Lyrics") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = lrclibQuery,
                            onValueChange = { lrclibQuery = it },
                            label = { Text("Song title / artist") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        Button(
                            onClick = {
                                scope.launch {
                                    lrclibLoading = true
                                    lrclibError = null
                                    LrclibClient.search(lrclibQuery).fold(
                                        onSuccess = { lrclibResults = it },
                                        onFailure = { lrclibError = it.message }
                                    )
                                    lrclibLoading = false
                                }
                            },
                            enabled = !lrclibLoading,
                            modifier = Modifier.height(48.dp)
                        ) { Text("Go") }
                    }
                    if (lrclibLoading) CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                    lrclibError?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                    lrclibResults.take(5).forEach { hit ->
                        Surface(
                            onClick = {
                                val best = hit.bestAvailableRaw
                                if (best != null) {
                                    val (raw, fmt) = best
                                    val parsed = LyricsfileParser.parseAuto(raw, fmt)
                                    onSaveLayer(
                                        null,
                                        "LRCLIB (${fmt.displayLabel})",
                                        "ko",
                                        fmt.dbValue,
                                        raw,
                                        parsed.lines.size,
                                        parsed.hasWordTiming,
                                        layers.isEmpty()
                                    )
                                    val durMs = if (hit.durationSec > 0) (hit.durationSec * 1000).toLong() else null
                                    onAutoFillMetadata(hit.trackName, hit.artistName, durMs)
                                    showLrclibDialog = false
                                    Toast.makeText(context, "Imported ${parsed.detectionBadge()}", Toast.LENGTH_SHORT).show()
                                }
                            },
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(Icons.Filled.CloudDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(hit.trackName, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text("${hit.artistName} • ${hit.formatSummary}", style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showLrclibDialog = false }) { Text("Close") } }
        )
    }

    // Post-Song Challenge Dialog
    if (showChallengeDialog) {
        SongChallengeSheet(
            songTitle = track.title,
            items = challengeItems,
            isAiLoading = challengeAiLoading,
            aiErrorMessage = challengeAiError,
            speechState = speechState,
            onDismiss = { showChallengeDialog = false },
            onPlaySnippet = { startMs, endMs ->
                mediaController?.seekTo((startMs + track.timingOffsetMs).coerceAtLeast(0L))
                snippetEndMs = endMs?.let { (it + track.timingOffsetMs).coerceAtLeast(startMs + 800L) } ?: (startMs + 5_000L)
                mediaController?.play()
            },
            onSpeakKorean = onSpeakKorean,
            onStartMic = {
                val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                if (granted) onStartSpeech("ko-KR") else micLauncher.launch(Manifest.permission.RECORD_AUDIO)
            },
            onResetMic = onResetSpeech,
            onRecordOutcome = onRecordChallengeOutcome,
            onPracticeAgain = { onBuildChallenge(primaryParsed, translationLayerForQuiz) },
            onFinishWithScore = onAwardChallengeXp
        )
    }

    // Per-Line "Practice This Part" Mini-Practice Dialog
    practiceLineIndex?.let { pIdx ->
        val pLine = primaryLines.getOrNull(pIdx)
        val pSpans = lineWordSpans.getOrNull(pIdx)
        if (pLine != null && pSpans != null) {
            SongLinePracticeDialog(
                line = pLine,
                wordSpanResult = pSpans,
                allKoreanWordPool = allKoreanWordPool,
                playbackSpeed = playbackSpeed,
                isLooping = loopState.isActive,
                speechState = speechState,
                shadowingScore = if (shadowingTargetLine != null) shadowingScore else null,
                onSpeedChange = { playbackSpeed = it },
                onLoopLine = {
                    val start = pLine.startMs ?: 0L
                    val end = pLine.endMs ?: primaryLines.getOrNull(pIdx + 1)?.startMs ?: (start + 3_500L)
                    startLoopRange(start, end, "Line ${pIdx + 1}")
                },
                onLoopWord = { wordSpan ->
                    startLoopRange(wordSpan.startMs, wordSpan.endMs, wordSpan.cleanKorean.ifBlank { wordSpan.text })
                },
                onStopLoop = {
                    clearActiveLoop()
                    mediaController?.pause()
                },
                onSpeakKorean = onSpeakKorean,
                onOpenGloss = { word -> glossWord = word },
                onStartShadowing = { target ->
                    mediaController?.pause()
                    shadowingTargetLine = target
                    val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                    if (granted) onStartSpeech("ko-KR") else micLauncher.launch(Manifest.permission.RECORD_AUDIO)
                },
                onStopShadowing = onStopSpeech,
                onDismiss = { practiceLineIndex = null }
            )
        }
    }

    // Tap-to-gloss dictionary bottom sheet
    glossWord?.let { word ->
        DictionaryGlossSheet(
            rawWord = word,
            showRomanization = track.showRomanization,
            onDismiss = { glossWord = null },
            onSpeak = onSpeakKorean,
            onBookmarkToSrs = { ko, en ->
                onBookmarkToSrs("dict_${ko.hashCode()}", ko, en, "song", "Saved from Song Lyric Studio")
                Toast.makeText(context, "Saved \"$ko\" to SRS Queue!", Toast.LENGTH_SHORT).show()
            }
        )
    }

    // 3-Tier Local Word-Sync Lab: Setup Dialog
    if (showAutoAlignDialog) {
        val buildRequest = { idx: Int, l: LyricsfileParser.TimedLyricLine ->
            val start = (l.startMs ?: (idx * 3_500L)).coerceAtLeast(0L)
            val end = (l.endMs ?: primaryLines.getOrNull(idx + 1)?.startMs ?: (start + 3_500L))
                .coerceAtLeast(start + 250L)
            AlignmentLineRequest(
                audioUri = track.audioUri,
                lineIndex = idx,
                lineText = l.text,
                lineStartMs = start,
                lineEndMs = end
            )
        }
        val selLine = primaryLines.getOrNull(selectedLineIndex)
        val effectiveDefaultEngine = com.example.engine.speech.NativeRuntimeAvailability.resolveAlignmentEngine(
            requested = selectedWordSyncEngine,
            whisperNativeLoaded = com.example.engine.speech.NativeRuntimeAvailability.isWhisperCppAvailable() &&
                whisperReadyLabel.startsWith("Ready", ignoreCase = true),
            sherpaNativeLoaded = com.example.engine.speech.NativeRuntimeAvailability.isSherpaOnnxAvailable(),
            sherpaModelReady = sherpaReadyLabel.startsWith("Ready", ignoreCase = true)
        ).engine
        AutoAlignSetupDialog(
            defaultEngine = effectiveDefaultEngine,
            selectedLineIndex = selectedLineIndex,
            selectedLineText = selLine?.text,
            totalTimedLines = primaryLines.size,
            sherpaReadyLabel = sherpaReadyLabel,
            whisperReadyLabel = whisperReadyLabel,
            onRunFullLayer = { engine ->
                showAutoAlignDialog = false
                val reqs = primaryLines.mapIndexedNotNull { idx, l ->
                    if (l.isInstrumental || l.isPromoOrNoise || l.isIgnored || l.text.isBlank()) null
                    else buildRequest(idx, l)
                }
                onRunWordAlignment(track, activeLayerId, engine, reqs)
            },
            onRunSingleLine = { engine ->
                showAutoAlignDialog = false
                if (selLine != null) {
                    onRunWordAlignment(track, activeLayerId, engine, listOf(buildRequest(selectedLineIndex, selLine)))
                }
            },
            onOpenModelsManager = onOpenLocalModelsManager,
            onDismiss = { showAutoAlignDialog = false }
        )
    }

    // 3-Tier Local Word-Sync Lab: Live Progress & RAM Dialog
    alignmentProgress?.let { prog ->
        AlignmentProgressDialog(
            progress = prog,
            onCancel = onCancelWordAlignment
        )
    }

    // 3-Tier Local Word-Sync Lab: Per-Line Engine Comparison Dialog
    compareLineIndex?.let { cIdx ->
        val cLine = primaryLines.getOrNull(cIdx)
        if (cLine != null) {
            LineEngineCompareDialog(
                lineIndex = cIdx,
                lineText = cLine.text,
                timingsForLine = timingsByLine[cIdx].orEmpty(),
                onRealignWithEngine = { engine ->
                    val start = (cLine.startMs ?: (cIdx * 3_500L)).coerceAtLeast(0L)
                    val end = (cLine.endMs ?: primaryLines.getOrNull(cIdx + 1)?.startMs ?: (start + 3_500L))
                        .coerceAtLeast(start + 250L)
                    onRunWordAlignment(
                        track,
                        activeLayerId,
                        engine,
                        listOf(AlignmentLineRequest(track.audioUri, cIdx, cLine.text, start, end))
                    )
                },
                onKeepEngine = { engine ->
                    onKeepLineEngine(track.id, activeLayerId, cIdx, engine)
                    Toast.makeText(context, "Kept ${engine.shortBadge} for Line #${cIdx + 1}", Toast.LENGTH_SHORT).show()
                },
                onPreviewRange = { s, e ->
                    startLoopRange(s, e, "Preview")
                },
                onDismiss = { compareLineIndex = null }
            )
        }
    }
}

private fun findMatchedSecondaryText(
    primary: LyricsfileParser.TimedLyricLine,
    primaryIndex: Int,
    secondaryLines: List<LyricsfileParser.TimedLyricLine>
): String? {
    if (secondaryLines.isEmpty()) return null
    val pStart = primary.startMs
    if (pStart != null) {
        val byTime = secondaryLines
            .filter { it.startMs != null }
            .minByOrNull { kotlin.math.abs(it.startMs!! - pStart) }
        if (byTime != null && kotlin.math.abs(byTime.startMs!! - pStart) <= 2_500L) {
            return byTime.text
        }
    }
    return secondaryLines.getOrNull(primaryIndex)?.text
}

private fun resolveDisplayName(context: android.content.Context, uri: Uri): String {
    return runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        }
    }.getOrNull().orEmpty()
}
