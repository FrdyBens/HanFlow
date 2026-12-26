package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.engine.AutoReplayController
import com.example.engine.LocalAutoReplayController
import com.example.engine.alignment.WordSyncEngine
import com.example.navigation.HanFlowRoutes
import com.example.navigation.topLevelDestinations
import com.example.ui.components.HybridAlertBanner
import com.example.ui.screens.CommandChallengesScreen
import com.example.ui.screens.CoreGroundingLabScreen
import com.example.ui.screens.DramaSnippetScreen
import com.example.ui.screens.HandwritingLabScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.ImmersionHubScreen
import com.example.ui.screens.KeyboardLabScreen
import com.example.ui.screens.LanNodeScreen
import com.example.ui.screens.LessonScreen
import com.example.ui.screens.LocalModelsManagerScreen
import com.example.ui.screens.QuizScreen
import com.example.ui.screens.ReadingLabScreen
import com.example.ui.screens.ReviewQueueScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SongStudioScreen
import com.example.ui.screens.SpeakYourMindScreen
import com.example.ui.screens.StoryModeScreen
import com.example.ui.screens.TranslatorScreen
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.NavigationBarDefaults
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import com.example.media.SongMediaControllerHelper
import com.example.ui.components.NowPlayingModalSheet
import com.example.ui.components.PersistentMiniPlayerBar
import com.example.ui.components.StartupSplashOverlay
import com.example.ui.screens.LearnHubScreen
import com.example.ui.screens.LibraryScreen
import com.example.ui.screens.LyricsLabScreen
import com.example.ui.screens.ToolsAndSettingsScreen
import com.example.ui.theme.HanFlowTheme
import com.example.ui.viewmodel.HanFlowViewModel
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val vm: HanFlowViewModel = viewModel()
            val dash by vm.dashboardState.collectAsStateWithLifecycle()
            val useDark = when (dash.settings.themeMode) {
                "light" -> false
                "system" -> isSystemInDarkTheme()
                else -> true // Dark-mode-first default (HanFlow 2.0)
            }
            HanFlowTheme(darkTheme = useDark) {
                HanFlowApp(viewModel = vm)
            }
        }
    }
}

@Composable
fun HanFlowApp(viewModel: HanFlowViewModel = viewModel()) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route

    val dashboardState by viewModel.dashboardState.collectAsStateWithLifecycle()
    val globalAlert by viewModel.globalAlert.collectAsStateWithLifecycle()
    val srsItems by viewModel.srsItemsFlow.collectAsStateWithLifecycle()
    val inkModelState by viewModel.inkModelState.collectAsStateWithLifecycle()
    val translateModelState by viewModel.translateModelState.collectAsStateWithLifecycle()
    val handwritingGrade by viewModel.handwritingGrade.collectAsStateWithLifecycle()
    val isRecognizingInk by viewModel.isRecognizingInk.collectAsStateWithLifecycle()
    val speechState by viewModel.speechState.collectAsStateWithLifecycle()
    val ttsStatusMessage by viewModel.ttsStatusMessage.collectAsStateWithLifecycle()
    val translationResult by viewModel.translationResult.collectAsStateWithLifecycle()
    val translationLoading by viewModel.translationLoading.collectAsStateWithLifecycle()
    val speakResult by viewModel.speakResult.collectAsStateWithLifecycle()
    val speakLoading by viewModel.speakLoading.collectAsStateWithLifecycle()
    val pronunciationResult by viewModel.pronunciationResult.collectAsStateWithLifecycle()
    val storyReadAloudScore by viewModel.storyReadAloudScore.collectAsStateWithLifecycle()
    val readingResult by viewModel.readingGradeResult.collectAsStateWithLifecycle()
    val readingLoading by viewModel.readingLoading.collectAsStateWithLifecycle()
    val keyTestStatus by viewModel.keyTestStatus.collectAsStateWithLifecycle()
    val keyTesting by viewModel.keyTesting.collectAsStateWithLifecycle()
    val availableModels by viewModel.availableModelsFlow.collectAsStateWithLifecycle()
    val isFetchingModels by viewModel.isFetchingModels.collectAsStateWithLifecycle()
    val geminiTestOutcome by viewModel.geminiTestOutcome.collectAsStateWithLifecycle()
    val backupStatusMessage by viewModel.backupStatusMessage.collectAsStateWithLifecycle()
    val driveBusy by viewModel.driveBusy.collectAsStateWithLifecycle()
    val songs by viewModel.songsFlow.collectAsStateWithLifecycle()
    val allLyricLayers by viewModel.allLyricLayersFlow.collectAsStateWithLifecycle()
    val dramaSnippets by viewModel.dramaSnippetsFlow.collectAsStateWithLifecycle()
    val lyricConvertResult by viewModel.lyricConvertResult.collectAsStateWithLifecycle()
    val songAnalysisResult by viewModel.songAnalysisResult.collectAsStateWithLifecycle()
    val dramaNuanceResult by viewModel.dramaNuanceResult.collectAsStateWithLifecycle()
    val immersionAiLoading by viewModel.immersionAiLoading.collectAsStateWithLifecycle()
    val shadowingScore by viewModel.shadowingScore.collectAsStateWithLifecycle()
    val challengeItems by viewModel.challengeItems.collectAsStateWithLifecycle()
    val challengeAiLoading by viewModel.challengeAiLoading.collectAsStateWithLifecycle()
    val challengeAiError by viewModel.challengeAiError.collectAsStateWithLifecycle()
    val stories by viewModel.storiesFlow.collectAsStateWithLifecycle()
    val activeStoryQuestions by viewModel.activeStoryQuestionsFlow.collectAsStateWithLifecycle()
    val storyGenerating by viewModel.storyGenerating.collectAsStateWithLifecycle()
    val storyStatusMessage by viewModel.storyStatusMessage.collectAsStateWithLifecycle()
    val wordTimings by viewModel.wordTimingsFlow.collectAsStateWithLifecycle()
    val alignmentProgress by viewModel.alignmentProgress.collectAsStateWithLifecycle()
    val alignmentStatusMessage by viewModel.alignmentStatusMessage.collectAsStateWithLifecycle()
    val localModelStatuses by viewModel.localModelStatuses.collectAsStateWithLifecycle()
    val modelDownloadState by viewModel.modelDownloadState.collectAsStateWithLifecycle()
    val modelStatusMessage by viewModel.modelStatusMessage.collectAsStateWithLifecycle()
    val pendingDuplicateImport by viewModel.pendingDuplicateImport.collectAsStateWithLifecycle()
    val coreWords by viewModel.coreWordsFlow.collectAsStateWithLifecycle()
    val coverageStats by viewModel.coverageStatsFlow.collectAsStateWithLifecycle()
    val dramaClips by viewModel.dramaClipsFlow.collectAsStateWithLifecycle()
    val directorSnapshot by viewModel.directorSnapshotFlow.collectAsStateWithLifecycle()
    val dramaImportStatus by viewModel.dramaImportStatusFlow.collectAsStateWithLifecycle()
    val modelCatalogEntries by viewModel.modelCatalogFlow.collectAsStateWithLifecycle()
    val activeModelSlotId by viewModel.activeModelSlotIdFlow.collectAsStateWithLifecycle()
    val switchingModelSlotId by viewModel.switchingModelSlotIdFlow.collectAsStateWithLifecycle()
    val modelErrorMessage by viewModel.modelErrorMessageFlow.collectAsStateWithLifecycle()
    val onDeviceSttAvailable by viewModel.onDeviceSttAvailable.collectAsStateWithLifecycle()
    val speechRamWarning by viewModel.speechRamWarningFlow.collectAsStateWithLifecycle()
    val failureProfiles by viewModel.failureProfilesFlow.collectAsStateWithLifecycle()
    val coachInsight by viewModel.coachInsightFlow.collectAsStateWithLifecycle()
    val dedupeScanning by viewModel.dedupeScanningFlow.collectAsStateWithLifecycle()
    val dedupeResult by viewModel.dedupeResultFlow.collectAsStateWithLifecycle()
    val benchmarkResults by viewModel.benchmarkResultsFlow.collectAsStateWithLifecycle()
    val benchmarkingModelId by viewModel.benchmarkingModelIdFlow.collectAsStateWithLifecycle()
    val fetchingLyrics by viewModel.fetchingLyricsFlow.collectAsStateWithLifecycle()
    val lyricsStatusMessage by viewModel.lyricsStatusMessageFlow.collectAsStateWithLifecycle()
    val pairedLanNode by viewModel.pairedLanNodeFlow.collectAsStateWithLifecycle()
    val discoveredLanNodes by viewModel.discoveredLanNodesFlow.collectAsStateWithLifecycle()
    val lanScanning by viewModel.lanScanningFlow.collectAsStateWithLifecycle()
    val lanDiscoveryError by viewModel.lanDiscoveryErrorFlow.collectAsStateWithLifecycle()
    val lanNodeStatus by viewModel.lanNodeStatusFlow.collectAsStateWithLifecycle()
    val lanRemoteModels by viewModel.lanRemoteModelsFlow.collectAsStateWithLifecycle()
    val lanBusy by viewModel.lanBusyFlow.collectAsStateWithLifecycle()
    val lanTransferProgress by viewModel.lanTransferProgressFlow.collectAsStateWithLifecycle()
    val lanStatusMessage by viewModel.lanStatusMessageFlow.collectAsStateWithLifecycle()
    val lanErrorMessage by viewModel.lanErrorMessageFlow.collectAsStateWithLifecycle()
    val lanTranscribing by viewModel.lanTranscribingFlow.collectAsStateWithLifecycle()
    val lanDictationActive by viewModel.lanDictationActiveFlow.collectAsStateWithLifecycle()
    val speechFallbackNotice by viewModel.speechFallbackNoticeFlow.collectAsStateWithLifecycle()

    val appContext = LocalContext.current
    var showSplash by remember { mutableStateOf(true) }
    var mediaController by remember { mutableStateOf<MediaController?>(null) }
    var activeTrackId by remember { mutableStateOf<String?>(null) }
    var isPlaying by remember { mutableStateOf(false) }
    var positionMs by remember { mutableLongStateOf(0L) }
    var durationMs by remember { mutableLongStateOf(0L) }
    var playbackSpeed by remember { mutableFloatStateOf(1.0f) }
    var audioOnlyVideo by remember { mutableStateOf(false) }
    var abLoopEnabled by remember { mutableStateOf(false) }
    var showNowPlayingSheet by remember { mutableStateOf(false) }
    var lyricsStudyMode by remember { mutableStateOf(false) }

    val activeTrack = remember(songs, activeTrackId) {
        songs.firstOrNull { it.id == activeTrackId } ?: songs.firstOrNull()
    }

    // Play signature pentatonic startup chime once on cold launch (honors mute toggle)
    LaunchedEffect(Unit) {
        viewModel.playStartupChime(forcePreview = false)
    }

    // Connect shared MediaSessionService controller cleanly
    DisposableEffect(appContext) {
        var released = false
        var localCtrl: MediaController? = null
        val future = androidx.media3.session.MediaController.Builder(
            appContext,
            androidx.media3.session.SessionToken(
                appContext,
                android.content.ComponentName(appContext, com.example.media.HanFlowMediaService::class.java)
            )
        ).buildAsync()
        future.addListener({
            runCatching {
                val ctrl = future.get()
                if (released) {
                    ctrl.release()
                } else {
                    localCtrl = ctrl
                    mediaController = ctrl
                    isPlaying = ctrl.isPlaying
                }
            }
        }, androidx.core.content.ContextCompat.getMainExecutor(appContext))
        onDispose {
            released = true
            localCtrl?.release()
            androidx.media3.session.MediaController.releaseFuture(future)
        }
    }

    // Lightweight position ticker only while playing
    LaunchedEffect(mediaController, isPlaying) {
        while (true) {
            val ctrl = mediaController
            if (ctrl != null) {
                isPlaying = ctrl.isPlaying
                positionMs = ctrl.currentPosition.coerceAtLeast(0L)
                val dur = ctrl.duration
                if (dur > 0L) durationMs = dur
            }
            delay(if (isPlaying) 250L else 700L)
        }
    }

    fun playTrackInService(track: com.example.data.db.SongTrackEntity) {
        activeTrackId = track.id
        val ctrl = mediaController
        if (ctrl != null) {
            val (items, idx) = SongMediaControllerHelper.buildQueue(songs, track.id)
            if (items.isNotEmpty()) {
                ctrl.setMediaItems(items, idx, 0L)
                ctrl.prepare()
                ctrl.play()
                isPlaying = true
                durationMs = track.durationMs
            }
        }
    }

    fun navigateTopTab(route: String) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    val latestSettings by rememberUpdatedState(dashboardState.settings)
    val replayScope = rememberCoroutineScope()
    val autoReplayController = remember(replayScope) {
        AutoReplayController(
            scope = replayScope,
            configProvider = {
                AutoReplayController.Config(
                    repeatCount = latestSettings.autoReplayCount,
                    pauseDelayMs = latestSettings.autoReplayDelayMs,
                    stopOnNext = latestSettings.autoReplayStopOnNext
                )
            }
        )
    }

    val isTopLevel = topLevelDestinations.any { it.route == currentRoute }

    CompositionLocalProvider(LocalAutoReplayController provides autoReplayController) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useRail = maxWidth >= 600.dp

        Scaffold(
            contentWindowInsets = if (useRail) WindowInsets.safeDrawing else WindowInsets.navigationBars,
            bottomBar = {
                if (isTopLevel && !useRail) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        if (activeTrack != null) {
                            PersistentMiniPlayerBar(
                                track = activeTrack,
                                isPlaying = isPlaying,
                                positionMs = positionMs,
                                durationMs = durationMs.takeIf { it > 0L } ?: activeTrack.durationMs,
                                onExpand = { showNowPlayingSheet = true },
                                onTogglePlayPause = {
                                    mediaController?.let { if (it.isPlaying) it.pause() else it.play() }
                                },
                                onOpenLyrics = {
                                    activeTrackId = activeTrack.id
                                    navigateTopTab(HanFlowRoutes.LYRICS_LAB)
                                }
                            )
                        }
                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.surface,
                            tonalElevation = 0.dp
                        ) {
                            topLevelDestinations.forEach { dest ->
                                val selected = currentRoute == dest.route
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { navigateTopTab(dest.route) },
                                    icon = {
                                        Icon(
                                            imageVector = dest.icon,
                                            contentDescription = dest.contentDescription
                                        )
                                    },
                                    label = { Text(dest.label, style = MaterialTheme.typography.labelMedium) },
                                    modifier = Modifier.testTag(dest.testTag)
                                )
                            }
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .then(if (!useRail) Modifier.statusBarsPadding() else Modifier)
            ) {
                if (isTopLevel && useRail) {
                    NavigationRail(containerColor = MaterialTheme.colorScheme.surface) {
                        topLevelDestinations.forEach { dest ->
                            val selected = currentRoute == dest.route
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateTopTab(dest.route) },
                                icon = {
                                    Icon(
                                        imageVector = dest.icon,
                                        contentDescription = dest.contentDescription
                                    )
                                },
                                label = { Text(dest.label) },
                                modifier = Modifier.testTag(dest.testTag)
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.TopCenter
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 760.dp)
                    ) {
                        HybridAlertBanner(
                            message = globalAlert,
                            onDismiss = viewModel::clearGlobalAlert,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 6.dp)
                        )

                        NavHost(
                            navController = navController,
                            startDestination = HanFlowRoutes.LIBRARY,
                            modifier = Modifier.weight(1f)
                        ) {
                            composable(HanFlowRoutes.LIBRARY) {
                                LibraryScreen(
                                    tracks = songs,
                                    activeTrackId = activeTrackId,
                                    isPlaying = isPlaying,
                                    savedFolderUris = dashboardState.settings.safFolderUris,
                                    onImportMediaUri = { title, artist, uri ->
                                        viewModel.importLocalSong(title, artist, uri.toString())
                                    },
                                    onAddSafFolder = viewModel::addSafMediaFolder,
                                    onPlayTrack = { track -> playTrackInService(track) },
                                    onAddToQueue = { track ->
                                        mediaController?.addMediaItem(SongMediaControllerHelper.buildMediaItem(track))
                                    },
                                    onFindLyrics = { track ->
                                        activeTrackId = track.id
                                        viewModel.autoFetchLyricsForTrack(track)
                                        navigateTopTab(HanFlowRoutes.LYRICS_LAB)
                                    },
                                    onRunDedupe = {
                                        viewModel.runDedupeScan()
                                        navigateTopTab(HanFlowRoutes.TOOLS_SETTINGS)
                                    },
                                    onDeleteTrack = viewModel::deleteSong
                                )
                            }

                            composable(HanFlowRoutes.LYRICS_LAB) {
                                LyricsLabScreen(
                                    tracks = songs,
                                    activeTrack = activeTrack,
                                    positionMs = positionMs,
                                    isFetchingLyrics = fetchingLyrics,
                                    lyricsStatusMessage = lyricsStatusMessage,
                                    studyMode = lyricsStudyMode,
                                    showRomanization = dashboardState.settings.showRomanization,
                                    abLoopEnabled = abLoopEnabled,
                                    onSelectTrack = { track -> playTrackInService(track) },
                                    onSeekTo = { ms -> mediaController?.seekTo(ms) },
                                    onNudgeOffset = viewModel::updateSongTimingOffset,
                                    onAutoFetchLyrics = viewModel::autoFetchLyricsForTrack,
                                    onSavePastedLrc = viewModel::updateSongLrc,
                                    onAiCleanLyrics = viewModel::aiCleanLyricsForTrack,
                                    onToggleStudyMode = { lyricsStudyMode = it },
                                    onToggleAbLoop = { abLoopEnabled = !abLoopEnabled },
                                    onSpeakKorean = { text -> viewModel.speakKorean(text, dashboardState.settings.speechSpeed) },
                                    onOpenFullSongStudio = { navController.navigate(HanFlowRoutes.SONG_STUDIO) }
                                )
                            }

                            composable(HanFlowRoutes.LEARN_HUB) {
                                LearnHubScreen(
                                    coverageStats = coverageStats,
                                    dueSrsCount = dashboardState.dueSrsCount,
                                    streakDays = dashboardState.stats.streakDays,
                                    failureProfiles = failureProfiles,
                                    coachInsight = coachInsight,
                                    onSpeakKorean = { text -> viewModel.speakKorean(text, dashboardState.settings.speechSpeed) },
                                    onRequestCoachInsight = viewModel::triggerQuickCoachInsight,
                                    onOpenCoreGroundingLab = { navController.navigate(HanFlowRoutes.CORE_GROUNDING_LAB) },
                                    onOpenCurriculum = { navController.navigate(HanFlowRoutes.HOME) },
                                    onOpenStoryMode = { navController.navigate(HanFlowRoutes.STORY_MODE) },
                                    onOpenDramaSnippets = { navController.navigate(HanFlowRoutes.DRAMA_SNIPPETS) },
                                    onOpenSpeak = { navController.navigate(HanFlowRoutes.SPEAK) },
                                    onOpenTranslator = { navController.navigate(HanFlowRoutes.TRANSLATE) },
                                    onOpenRead = { navController.navigate(HanFlowRoutes.READ) },
                                    onOpenKeyboard = { navController.navigate(HanFlowRoutes.KEYBOARD_LAB) },
                                    onOpenHandwriting = { navController.navigate(HanFlowRoutes.HANDWRITING_LAB) },
                                    onOpenCommandChallenges = { navController.navigate(HanFlowRoutes.COMMAND_CHALLENGES) },
                                    onOpenReviewQueue = { navController.navigate(HanFlowRoutes.REVIEW_QUEUE) },
                                    onOpenImmersionHub = { tab -> navController.navigate(HanFlowRoutes.immersionHub(tab)) }
                                )
                            }

                            composable(HanFlowRoutes.TOOLS_SETTINGS) {
                                ToolsAndSettingsScreen(
                                    settings = dashboardState.settings,
                                    trackCount = songs.size,
                                    installedModelCount = modelCatalogEntries.count { it.isInstalled },
                                    dedupeScanning = dedupeScanning,
                                    dedupeResult = dedupeResult,
                                    onRunDedupeScan = viewModel::runDedupeScan,
                                    onRemoveDuplicateTrack = { id ->
                                        viewModel.deleteSong(id)
                                        viewModel.runDedupeScan()
                                    },
                                    onOpenModelManager = { navController.navigate(HanFlowRoutes.LOCAL_MODELS_MANAGER) },
                                    onOpenLanNode = {
                                        viewModel.refreshLanNode()
                                        navController.navigate(HanFlowRoutes.LAN_NODE)
                                    },
                                    serverConnected = lanNodeStatus != null,
                                    serverActiveModel = lanNodeStatus?.activeModel.orEmpty(),
                                    onAddSafFolder = viewModel::addSafMediaFolder,
                                    onRemoveSafFolder = viewModel::removeSafMediaFolder,
                                    onSetThemeMode = viewModel::setThemeMode,
                                    onToggleStartupSound = viewModel::setStartupSoundEnabled,
                                    onPlayTestChime = { viewModel.playStartupChime(forcePreview = true) },
                                    onOpenFullSettings = { navController.navigate(HanFlowRoutes.SETTINGS) }
                                )
                            }

                            composable(HanFlowRoutes.HOME) {
                                HomeScreen(
                                    state = dashboardState,
                                    onOpenLesson = { id -> navController.navigate(HanFlowRoutes.lesson(id)) },
                                    onOpenSectorExam = { sectorId -> navController.navigate(HanFlowRoutes.sectorExam(sectorId)) },
                                    onOpenReviewQueue = { navController.navigate(HanFlowRoutes.REVIEW_QUEUE) },
                                    onOpenKeyboardLab = { navController.navigate(HanFlowRoutes.KEYBOARD_LAB) },
                                    onOpenHandwritingLab = { navController.navigate(HanFlowRoutes.HANDWRITING_LAB) },
                                    onOpenCommandChallenges = { navController.navigate(HanFlowRoutes.COMMAND_CHALLENGES) },
                                    onOpenImmersionHub = { tab -> navController.navigate(HanFlowRoutes.immersionHub(tab)) },
                                    onOpenSongStudio = { navController.navigate(HanFlowRoutes.SONG_STUDIO) },
                                    onOpenDramaSnippets = { navController.navigate(HanFlowRoutes.DRAMA_SNIPPETS) },
                                    onOpenStoryMode = { navController.navigate(HanFlowRoutes.STORY_MODE) },
                                    onOpenCoreGroundingLab = { navController.navigate(HanFlowRoutes.CORE_GROUNDING_LAB) }
                                )
                            }

                            composable(HanFlowRoutes.SPEAK) {
                                SpeakYourMindScreen(
                                    result = speakResult,
                                    isLoading = speakLoading,
                                    pronunciationResult = pronunciationResult,
                                    speechState = speechState,
                                    showRomanization = dashboardState.settings.showRomanization,
                                    speechSpeed = dashboardState.settings.speechSpeed,
                                    onSubmitThought = viewModel::submitSpeakThought,
                                    onStartSpeech = viewModel::startSpeechCapture,
                                    onStopSpeech = viewModel::stopSpeechCapture,
                                    onResetSpeech = viewModel::resetSpeechState,
                                    onSpeakKorean = { text, spd -> viewModel.speakKorean(text, spd) },
                                    onScorePronunciation = viewModel::scorePronunciationReadBack,
                                    onSwitchToSherpaOffline = {
                                        viewModel.switchToBundledSherpaOffline {
                                            navController.navigate(HanFlowRoutes.LOCAL_MODELS_MANAGER)
                                        }
                                    },
                                    onOpenModelsManager = {
                                        navController.navigate(HanFlowRoutes.LOCAL_MODELS_MANAGER)
                                    },
                                    serverDictationActive = lanDictationActive,
                                    serverNodeName = pairedLanNode.nodeName.ifBlank { lanNodeStatus?.nodeName.orEmpty() },
                                    serverActiveModel = lanNodeStatus?.activeModel.orEmpty(),
                                    isServerTranscribing = lanTranscribing,
                                    serverFallbackNotice = speechFallbackNotice
                                )
                            }

                            composable(HanFlowRoutes.TRANSLATE) {
                                TranslatorScreen(
                                    result = translationResult,
                                    isLoading = translationLoading,
                                    showRomanization = dashboardState.settings.showRomanization,
                                    speechSpeed = dashboardState.settings.speechSpeed,
                                    tokensSavedCount = dashboardState.stats.tokensSavedCount,
                                    onTranslate = viewModel::translate,
                                    onSpeakKorean = { text, spd -> viewModel.speakKorean(text, spd) }
                                )
                            }

                            composable(HanFlowRoutes.READ) {
                                ReadingLabScreen(
                                    gradeResult = readingResult,
                                    isLoading = readingLoading,
                                    showRomanization = dashboardState.settings.showRomanization,
                                    speechSpeed = dashboardState.settings.speechSpeed,
                                    speechState = speechState,
                                    storyReadAloudScore = storyReadAloudScore,
                                    onSpeakKorean = { text, spd -> viewModel.speakKorean(text, spd) },
                                    onGradeReading = viewModel::gradeReading,
                                    onClearResult = viewModel::clearReadingResult,
                                    onStartSpeech = viewModel::startSpeechCapture,
                                    onStopSpeech = viewModel::stopSpeechCapture,
                                    onResetSpeech = viewModel::resetSpeechState,
                                    onScoreStoryReadAloud = viewModel::scoreStoryReadAloud,
                                    onClearStoryReadAloud = viewModel::clearStoryReadAloud
                                )
                            }

                            composable(HanFlowRoutes.SETTINGS) {
                                SettingsScreen(
                                    settings = dashboardState.settings,
                                    cacheEntriesCount = dashboardState.totalCacheEntries,
                                    cacheHitsCount = dashboardState.totalCacheHits,
                                    inkModelState = inkModelState,
                                    translateModelState = translateModelState,
                                    availableModels = availableModels,
                                    isFetchingModels = isFetchingModels,
                                    geminiTestOutcome = geminiTestOutcome,
                                    keyTestStatus = keyTestStatus,
                                    keyTesting = keyTesting,
                                    ttsStatusMessage = ttsStatusMessage,
                                    backupStatusMessage = backupStatusMessage,
                                    driveBusy = driveBusy,
                                    onSaveApiKey = { viewModel.saveApiKey(it) },
                                    onClearApiKey = viewModel::clearApiKey,
                                    onFetchAvailableModels = viewModel::fetchAvailableModels,
                                    onSelectModel = viewModel::setSelectedModel,
                                    onTestApiKeyDetailed = viewModel::testApiKeyDetailed,
                                    onSetGradingMode = viewModel::setGradingMode,
                                    onSetRomanization = viewModel::setShowRomanization,
                                    onSetSpeechSpeed = viewModel::setSpeechSpeed,
                                    onSetMuteOfflineAlerts = viewModel::setMuteOfflineAlerts,
                                    onClearCache = viewModel::clearAiCache,
                                    onDownloadInkModel = viewModel::downloadInkModel,
                                    onDownloadTranslateModel = viewModel::downloadTranslateModel,
                                    onExportLocalBackup = viewModel::exportLocalBackup,
                                    onImportLocalBackup = viewModel::importLocalBackup,
                                    onSaveGoogleWebClientId = viewModel::saveGoogleWebClientId,
                                    onDriveSignInSuccess = viewModel::setDriveSignedInAccount,
                                    onDriveBackupWithToken = viewModel::backupToDrive,
                                    onDriveRestoreWithToken = viewModel::restoreFromDrive,
                                    onDriveDisconnect = viewModel::disconnectDrive,
                                    onDriveStatusMessage = viewModel::setBackupStatusMessage,
                                    onSetAutoReplayCount = viewModel::setAutoReplayCount,
                                    onSetAutoReplayDelayMs = viewModel::setAutoReplayDelayMs,
                                    onSetAutoReplayStopOnNext = viewModel::setAutoReplayStopOnNext,
                                    onSetWordSyncEngine = viewModel::setWordSyncEngine,
                                    onSetReleaseModelsAfterSync = viewModel::setReleaseModelsAfterSync,
                                    onOpenLocalModelsManager = {
                                        viewModel.refreshLocalModelStatuses()
                                        navController.navigate(HanFlowRoutes.LOCAL_MODELS_MANAGER)
                                    },
                                    onOpenLanNode = {
                                        viewModel.refreshLanNode()
                                        navController.navigate(HanFlowRoutes.LAN_NODE)
                                    }
                                )
                            }

                            composable(
                                route = HanFlowRoutes.LESSON,
                                arguments = listOf(navArgument("lessonId") { type = NavType.StringType })
                            ) { entry ->
                                val lessonId = entry.arguments?.getString("lessonId").orEmpty()
                                LessonScreen(
                                    lessonId = lessonId,
                                    showRomanization = dashboardState.settings.showRomanization,
                                    speechSpeed = dashboardState.settings.speechSpeed,
                                    inkModelState = inkModelState,
                                    handwritingGrade = handwritingGrade,
                                    isRecognizingInk = isRecognizingInk,
                                    onBack = { navController.popBackStack() },
                                    onSpeak = { text, spd -> viewModel.speakKorean(text, spd) },
                                    onDownloadInkModel = viewModel::downloadInkModel,
                                    onGradeInk = { ink, target -> viewModel.gradeHandwriting(ink, target) },
                                    onClearInkGrade = viewModel::clearHandwritingGrade,
                                    onCompleteAndStartQuiz = {
                                        viewModel.markLessonCompleted(lessonId)
                                        navController.navigate(HanFlowRoutes.microQuiz(lessonId))
                                    }
                                )
                            }

                            composable(
                                route = HanFlowRoutes.MICRO_QUIZ,
                                arguments = listOf(navArgument("lessonId") { type = NavType.StringType })
                            ) { entry ->
                                val lessonId = entry.arguments?.getString("lessonId").orEmpty()
                                QuizScreen(
                                    isExam = false,
                                    lessonId = lessonId,
                                    sectorId = null,
                                    showRomanization = dashboardState.settings.showRomanization,
                                    inkModelState = inkModelState,
                                    handwritingGrade = handwritingGrade,
                                    isRecognizingInk = isRecognizingInk,
                                    onBack = { navController.popBackStack(HanFlowRoutes.HOME, false) },
                                    onSpeak = { text, spd -> viewModel.speakKorean(text, spd) },
                                    onDownloadInkModel = viewModel::downloadInkModel,
                                    onGradeInk = { ink, target -> viewModel.gradeHandwriting(ink, target) },
                                    onClearInkGrade = viewModel::clearHandwritingGrade,
                                    onMissedQuestion = { id, prompt, ko, en, hint ->
                                        viewModel.logMissedItem(id, prompt, ko, en, "quiz", hint)
                                    },
                                    onQuizFinished = { pct -> viewModel.recordMicroQuizResult(lessonId, pct) }
                                )
                            }

                            composable(
                                route = HanFlowRoutes.SECTOR_EXAM,
                                arguments = listOf(navArgument("sectorId") { type = NavType.IntType })
                            ) { entry ->
                                val sectorId = entry.arguments?.getInt("sectorId") ?: 1
                                QuizScreen(
                                    isExam = true,
                                    lessonId = null,
                                    sectorId = sectorId,
                                    showRomanization = dashboardState.settings.showRomanization,
                                    inkModelState = inkModelState,
                                    handwritingGrade = handwritingGrade,
                                    isRecognizingInk = isRecognizingInk,
                                    onBack = { navController.popBackStack(HanFlowRoutes.HOME, false) },
                                    onSpeak = { text, spd -> viewModel.speakKorean(text, spd) },
                                    onDownloadInkModel = viewModel::downloadInkModel,
                                    onGradeInk = { ink, target -> viewModel.gradeHandwriting(ink, target) },
                                    onClearInkGrade = viewModel::clearHandwritingGrade,
                                    onMissedQuestion = { id, prompt, ko, en, hint ->
                                        viewModel.logMissedItem(id, prompt, ko, en, "exam", hint)
                                    },
                                    onQuizFinished = { pct -> viewModel.recordSectorExamResult(sectorId, pct) }
                                )
                            }

                            composable(HanFlowRoutes.REVIEW_QUEUE) {
                                ReviewQueueScreen(
                                    allItems = srsItems,
                                    showRomanization = dashboardState.settings.showRomanization,
                                    onBack = { navController.popBackStack() },
                                    onSpeak = { text, spd -> viewModel.speakKorean(text, spd) },
                                    onSubmitReview = viewModel::submitSrsReview,
                                    onDeleteItem = viewModel::deleteSrsItem
                                )
                            }

                            composable(HanFlowRoutes.COMMAND_CHALLENGES) {
                                CommandChallengesScreen(
                                    showRomanization = dashboardState.settings.showRomanization,
                                    speechSpeed = dashboardState.settings.speechSpeed,
                                    speechState = speechState,
                                    onBack = { navController.popBackStack() },
                                    onSpeakKorean = { text, spd -> viewModel.speakKorean(text, spd) },
                                    onStartSpeech = viewModel::startSpeechCapture,
                                    onStopSpeech = viewModel::stopSpeechCapture,
                                    onResetSpeech = viewModel::resetSpeechState,
                                    onChallengePassed = { xp -> viewModel.awardBonusXp(xp) },
                                    onChallengeMissed = { id, prompt, ko, en, hint ->
                                        viewModel.logMissedItem(id, prompt, ko, en, "command", hint)
                                    }
                                )
                            }

                            composable(
                                route = HanFlowRoutes.IMMERSION_HUB,
                                arguments = listOf(navArgument("tabIndex") { type = NavType.IntType })
                            ) { entry ->
                                val tabIndex = entry.arguments?.getInt("tabIndex") ?: 0
                                ImmersionHubScreen(
                                    initialTab = tabIndex,
                                    showRomanization = dashboardState.settings.showRomanization,
                                    speechSpeed = dashboardState.settings.speechSpeed,
                                    onBack = { navController.popBackStack() },
                                    onSpeakKorean = { text, spd -> viewModel.speakKorean(text, spd) },
                                    onOpenSongStudio = { navController.navigate(HanFlowRoutes.SONG_STUDIO) },
                                    onOpenDramaSnippets = { navController.navigate(HanFlowRoutes.DRAMA_SNIPPETS) },
                                    onOpenCoreGroundingLab = { navController.navigate(HanFlowRoutes.CORE_GROUNDING_LAB) }
                                )
                            }

                            composable(HanFlowRoutes.SONG_STUDIO) {
                                SongStudioScreen(
                                    songs = songs,
                                    allLyricLayers = allLyricLayers,
                                    speechState = speechState,
                                    lyricConvertResult = lyricConvertResult,
                                    songAnalysisResult = songAnalysisResult,
                                    shadowingScore = shadowingScore,
                                    challengeItems = challengeItems,
                                    challengeAiLoading = challengeAiLoading,
                                    challengeAiError = challengeAiError,
                                    isAiLoading = immersionAiLoading,
                                    hasApiKey = dashboardState.settings.hasApiKey,
                                    onBack = { navController.popBackStack() },
                                    onImportSong = { title, artist, uri, dur ->
                                        viewModel.importLocalSong(title, artist, uri, dur)
                                    },
                                    onUpdateSongLrc = viewModel::updateSongLrc,
                                    onUpdateSongRomanization = viewModel::updateSongRomanization,
                                    onUpdateSongTimingOffset = viewModel::updateSongTimingOffset,
                                    onUpdateSongAutoAdvance = viewModel::updateSongAutoAdvance,
                                    onAutoFillSongMetadata = viewModel::autoFillSongMetadata,
                                    onSaveLyricLayer = viewModel::saveLyricLayer,
                                    onUpdateLayerContent = viewModel::updateLayerContent,
                                    onSetPrimaryLayer = viewModel::setPrimaryLayer,
                                    onSetLayerVisible = viewModel::setLayerVisible,
                                    onDeleteLayer = viewModel::deleteLayer,
                                    onDeleteSong = viewModel::deleteSong,
                                    onBuildPostSongChallenge = viewModel::buildPostSongChallenge,
                                    onRecordChallengeOutcome = viewModel::recordChallengeOutcome,
                                    onAwardChallengeXp = viewModel::awardChallengeXp,
                                    onSpeakKorean = { text, spd -> viewModel.speakKorean(text, spd) },
                                    onStartSpeech = viewModel::startSpeechCapture,
                                    onStopSpeech = viewModel::stopSpeechCapture,
                                    onResetSpeech = viewModel::resetSpeechState,
                                    onScoreShadowing = viewModel::scoreLyricShadowing,
                                    onConvertLyricToPolite = viewModel::convertLyricToPolite,
                                    onAnalyzeSongHybrid = viewModel::analyzeSongWithHybrid,
                                    onBookmarkToSrs = { id, ko, en, cat, hint ->
                                        viewModel.bookmarkPhraseToSrs(id, ko, en, cat, hint)
                                    },
                                    onClearHelperResults = viewModel::clearSongHelperResults,
                                    wordTimings = wordTimings,
                                    selectedWordSyncEngine = WordSyncEngine.fromTag(dashboardState.settings.wordSyncEngine),
                                    alignmentProgress = alignmentProgress,
                                    alignmentStatusMessage = alignmentStatusMessage,
                                    sherpaReadyLabel = viewModel.sherpaStatusNote,
                                    whisperReadyLabel = viewModel.whisperStatusNote,
                                    onObserveWordTimings = viewModel::observeWordTimingsForLayer,
                                    onRunWordAlignment = viewModel::runWordAlignment,
                                    onCancelWordAlignment = viewModel::cancelWordAlignment,
                                    onKeepLineEngine = viewModel::keepLineEngine,
                                    onTranscribeMissingLyrics = viewModel::transcribeMissingLyrics,
                                    onOpenLocalModelsManager = {
                                        viewModel.refreshLocalModelStatuses()
                                        navController.navigate(HanFlowRoutes.LOCAL_MODELS_MANAGER)
                                    }
                                )
                            }

                            composable(HanFlowRoutes.DRAMA_SNIPPETS) {
                                DramaSnippetScreen(
                                    snippets = dramaSnippets,
                                    showRomanization = dashboardState.settings.showRomanization,
                                    speechSpeed = dashboardState.settings.speechSpeed,
                                    nuanceResult = dramaNuanceResult,
                                    isAiLoading = immersionAiLoading,
                                    hasApiKey = dashboardState.settings.hasApiKey,
                                    onBack = { navController.popBackStack() },
                                    onSaveSnippet = viewModel::saveDramaSnippet,
                                    onSetArchived = viewModel::setDramaSnippetArchived,
                                    onDeleteSnippet = viewModel::deleteDramaSnippet,
                                    onClearArchived = viewModel::clearArchivedDramaSnippets,
                                    onCheckNuance = viewModel::checkDramaLineNuance,
                                    onClearNuance = viewModel::clearDramaNuance,
                                    onSpeakKorean = { text, spd -> viewModel.speakKorean(text, spd) },
                                    onBookmarkToSrs = { id, ko, en, cat, hint ->
                                        viewModel.bookmarkPhraseToSrs(id, ko, en, cat, hint)
                                    }
                                )
                            }

                            composable(HanFlowRoutes.KEYBOARD_LAB) {
                                KeyboardLabScreen(
                                    showRomanization = dashboardState.settings.showRomanization,
                                    speechSpeed = dashboardState.settings.speechSpeed,
                                    onBack = { navController.popBackStack() },
                                    onSpeakKorean = { text, spd -> viewModel.speakKorean(text, spd) }
                                )
                            }

                            composable(HanFlowRoutes.HANDWRITING_LAB) {
                                HandwritingLabScreen(
                                    inkModelState = inkModelState,
                                    handwritingGrade = handwritingGrade,
                                    isRecognizingInk = isRecognizingInk,
                                    speechSpeed = dashboardState.settings.speechSpeed,
                                    onBack = { navController.popBackStack() },
                                    onSpeakKorean = { text, spd -> viewModel.speakKorean(text, spd) },
                                    onDownloadInkModel = viewModel::downloadInkModel,
                                    onGradeInk = { ink, target -> viewModel.gradeHandwriting(ink, target) },
                                    onClearInkGrade = viewModel::clearHandwritingGrade
                                )
                            }

                            composable(HanFlowRoutes.STORY_MODE) {
                                StoryModeScreen(
                                    stories = stories,
                                    activeQuestions = activeStoryQuestions,
                                    isGenerating = storyGenerating,
                                    statusMessage = storyStatusMessage,
                                    hasApiKey = dashboardState.settings.hasApiKey,
                                    showRomanization = dashboardState.settings.showRomanization,
                                    speechSpeed = dashboardState.settings.speechSpeed,
                                    onBack = { navController.popBackStack() },
                                    onSelectStory = viewModel::selectStory,
                                    onGenerateStory = viewModel::generateStory,
                                    onRecordAnswer = viewModel::recordStoryQuizAnswer,
                                    onResetStoryQuiz = viewModel::resetStoryQuizProgress,
                                    onDeleteStory = viewModel::deleteStory,
                                    onSpeakKorean = { text, spd -> viewModel.speakKorean(text, spd) },
                                    onBookmarkToSrs = { id, ko, en, cat, hint ->
                                        viewModel.bookmarkPhraseToSrs(id, ko, en, cat, hint)
                                    }
                                )
                            }

                            composable(HanFlowRoutes.LOCAL_MODELS_MANAGER) {
                                LocalModelsManagerScreen(
                                    modelStatuses = localModelStatuses,
                                    catalogEntries = modelCatalogEntries,
                                    activeModelSlotId = activeModelSlotId,
                                    switchingModelSlotId = switchingModelSlotId,
                                    onDeviceSttAvailable = onDeviceSttAvailable,
                                    speechRamWarning = speechRamWarning,
                                    sherpaNativeReady = viewModel.sherpaNativeReady,
                                    sherpaStatusNote = viewModel.sherpaStatusNote,
                                    whisperNativeReady = viewModel.whisperNativeReady,
                                    whisperStatusNote = viewModel.whisperStatusNote,
                                    runtimeCapabilities = viewModel.runtimeCapabilities,
                                    releaseModelsAfterSync = dashboardState.settings.releaseModelsAfterSync,
                                    keepBundleArchive = dashboardState.settings.keepBundleArchive,
                                    downloadState = modelDownloadState,
                                    statusMessage = modelStatusMessage,
                                    errorMessage = modelErrorMessage,
                                    onBack = { navController.popBackStack() },
                                    onToggleReleaseAfterSync = viewModel::setReleaseModelsAfterSync,
                                    onToggleKeepBundleArchive = viewModel::setKeepBundleArchive,
                                    onDownloadSlot = viewModel::downloadLocalModel,
                                    onCancelDownload = viewModel::cancelLocalModelTransfer,
                                    onImportSlotUri = viewModel::importLocalModelFromSaf,
                                    onDeleteSlot = viewModel::deleteLocalModel,
                                    onSetActiveModel = viewModel::setActiveModel,
                                    onImportFileIntoSlot = viewModel::importModelFileIntoSlot,
                                    onImportFolderIntoSlot = viewModel::importModelFolderIntoSlot,
                                    onImportCustomFile = viewModel::importIntoCustomSlotFile,
                                    onImportCustomFolder = viewModel::importIntoCustomSlotFolder,
                                    onReassignSlot = viewModel::reassignModelSlot,
                                    onClearCatalogModel = viewModel::deleteCatalogModel,
                                    benchmarkResults = benchmarkResults,
                                    benchmarkingModelId = benchmarkingModelId,
                                    onRunBenchmark = viewModel::runModelBenchmark,
                                    pendingDuplicateImport = pendingDuplicateImport,
                                    onResolveDuplicateImport = viewModel::resolveDuplicateCustomImport,
                                    onDismissDuplicateImport = viewModel::dismissDuplicateCustomImport,
                                    onClearAllCustoms = viewModel::clearAllCustomSlots,
                                    onOpenLanNode = {
                                        viewModel.refreshLanNode()
                                        navController.navigate(HanFlowRoutes.LAN_NODE)
                                    }
                                )
                            }

                            composable(HanFlowRoutes.LAN_NODE) {
                                LanNodeScreen(
                                    pairedNode = pairedLanNode,
                                    discoveredNodes = discoveredLanNodes,
                                    isScanning = lanScanning,
                                    discoveryError = lanDiscoveryError,
                                    nodeStatus = lanNodeStatus,
                                    remoteModels = lanRemoteModels,
                                    isBusy = lanBusy,
                                    transferProgress = lanTransferProgress,
                                    statusMessage = lanStatusMessage,
                                    errorMessage = lanErrorMessage,
                                    onBack = {
                                        viewModel.stopLanScan()
                                        navController.popBackStack()
                                    },
                                    onStartScan = viewModel::startLanScan,
                                    onStopScan = viewModel::stopLanScan,
                                    onPairNode = viewModel::pairLanNode,
                                    onRefreshNode = viewModel::refreshLanNode,
                                    onPushModelUri = viewModel::pushModelToLanNode,
                                    onCancelTransfer = viewModel::cancelLanTransfer,
                                    onActivateRemoteModel = viewModel::activateLanModel,
                                    onDeleteRemoteModel = viewModel::deleteLanModel,
                                    onPullPreset = viewModel::pullLanPreset,
                                    onRunControl = viewModel::runLanControl,
                                    onSetThreads = viewModel::setLanThreads,
                                    onUnpairNode = viewModel::unpairLanNode,
                                    onClearFeedback = viewModel::clearLanFeedback
                                )
                            }

                            composable(HanFlowRoutes.CORE_GROUNDING_LAB) {
                                CoreGroundingLabScreen(
                                    coreWords = coreWords,
                                    coverageStats = coverageStats,
                                    dramaClips = dramaClips,
                                    directorSnapshot = directorSnapshot,
                                    audioOnlyMode = dashboardState.settings.audioOnlyDramaMode,
                                    importStatusMessage = dramaImportStatus,
                                    speechSpeed = dashboardState.settings.speechSpeed,
                                    onBack = { navController.popBackStack() },
                                    onSpeakKorean = { text, spd -> viewModel.speakKorean(text, spd) },
                                    onMarkCoreWordSeen = viewModel::markCoreWordSeen,
                                    onImportEpisodeFolder = viewModel::importDramaEpisodeFolder,
                                    onToggleAudioOnlyMode = viewModel::setAudioOnlyDramaMode,
                                    onDeleteEpisode = viewModel::deleteDramaEpisode,
                                    onRecordPuzzleOutcome = viewModel::recordPuzzleOutcome,
                                    onRecordCoreAttempt = { wordId, mode, isCorrect, tags ->
                                        viewModel.recordCoreWordAttempt(
                                            wordId = wordId,
                                            sessionId = "lab_$mode",
                                            mode = mode,
                                            isCorrect = isCorrect,
                                            responseMs = 0L,
                                            failureTags = tags
                                        )
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }

        if (showNowPlayingSheet && activeTrack != null) {
            NowPlayingModalSheet(
                track = activeTrack,
                player = mediaController,
                isPlaying = isPlaying,
                positionMs = positionMs,
                durationMs = durationMs.takeIf { it > 0L } ?: activeTrack.durationMs,
                playbackSpeed = playbackSpeed,
                audioOnlyVideo = audioOnlyVideo,
                abLoopEnabled = abLoopEnabled,
                onDismiss = { showNowPlayingSheet = false },
                onTogglePlayPause = {
                    mediaController?.let { if (it.isPlaying) it.pause() else it.play() }
                },
                onPrev = { mediaController?.seekToPreviousMediaItem() },
                onNext = { mediaController?.seekToNextMediaItem() },
                onSeekTo = { ms -> mediaController?.seekTo(ms) },
                onSpeedChange = { spd ->
                    playbackSpeed = spd
                    mediaController?.setPlaybackSpeed(spd)
                },
                onToggleAudioOnly = { audioOnlyVideo = it },
                onToggleAbLoop = { abLoopEnabled = !abLoopEnabled },
                onOpenLyrics = {
                    showNowPlayingSheet = false
                    navigateTopTab(HanFlowRoutes.LYRICS_LAB)
                }
            )
        }

        if (showSplash) {
            StartupSplashOverlay(
                onFinish = { showSplash = false },
                modifier = Modifier.fillMaxSize()
            )
        }
    }
    }
}
