package com.example.ui.viewmodel

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ImportTrackResult
import com.example.data.SongRepository
import com.example.data.StoryRepository
import com.example.data.WordTimingRepository
import com.example.data.backup.BackupManager
import com.example.data.backup.GoogleDriveBackupClient
import com.example.data.backup.RestoreMode
import com.example.data.core.CoreLearningRepository
import com.example.data.core.CoverageStats
import com.example.data.core.DramaClipRepository
import com.example.data.core.FailureTag
import com.example.data.curriculum.CurriculumRepository
import com.example.data.curriculum.ReadingPassage
import com.example.data.db.CoreWordEntity
import com.example.data.db.DramaClipEntity
import com.example.data.db.DramaSnippetEntity
import com.example.data.db.FailureProfileEntity
import com.example.data.db.HanFlowDatabase
import com.example.data.db.LessonProgressEntity
import com.example.data.db.LyricLayerEntity
import com.example.data.db.ModelCatalogEntity
import com.example.data.db.SectorExamEntity
import com.example.data.db.SongTrackEntity
import com.example.data.db.SrsItemEntity
import com.example.data.db.StoryEntity
import com.example.data.db.StoryQuizQuestionEntity
import com.example.data.db.UserStatsEntity
import com.example.data.db.WordTimingEntity
import com.example.data.settings.GeminiModelInfo
import com.example.data.settings.GradingMode
import com.example.data.settings.SettingsRepository
import com.example.data.settings.UserSettings
import com.example.engine.AndroidConnectivityChecker
import com.example.engine.CoachInsightResult
import com.example.engine.CoachMetricsInput
import com.example.engine.DraftQuizQuestion
import com.example.engine.DramaNuanceResult
import com.example.engine.GeminiTestOutcome
import com.example.engine.GradingSource
import com.example.engine.HandwritingGrade
import com.example.engine.HandwritingRecognizer
import com.example.engine.HybridGrader
import com.example.engine.InkModelState
import com.example.engine.KoreanAudioEngine
import com.example.engine.LyricConvertResult
import com.example.engine.LyricsfileParser
import com.example.engine.OfflineTranslator
import com.example.engine.PronunciationScoreResult
import com.example.engine.QuizEngine
import com.example.engine.ReadingGradeResult
import com.example.engine.SongAiAnalysisResult
import com.example.engine.SongChallengeEngine
import com.example.engine.SongChallengeItem
import com.example.engine.SpeakExpressionResult
import com.example.engine.SpeechCaptureState
import com.example.engine.StoryEngine
import com.example.engine.TranslateModelState
import com.example.engine.TranslationResult
import com.example.engine.alignment.AlignmentLineRequest
import com.example.engine.alignment.AlignmentProgress
import com.example.engine.alignment.EnergySyllableWordAligner
import com.example.engine.alignment.LocalModelManager
import com.example.engine.alignment.LocalModelSlot
import com.example.engine.alignment.LocalModelStatus
import com.example.engine.alignment.MediaCodecPcmDecoder
import com.example.engine.alignment.MemoryMonitor
import com.example.engine.alignment.ModelCatalog
import com.example.engine.alignment.SherpaOnnxWordAligner
import com.example.engine.alignment.WhisperCppWordAligner
import com.example.engine.alignment.WordAlignmentCoordinator
import com.example.engine.alignment.WordSyncEngine
import com.example.engine.core.LocalLiveDirector
import android.util.Log
import com.example.engine.speech.LocalModelRamGate
import com.example.engine.speech.ModelBenchmark
import com.example.engine.speech.ModelBenchmarkResult
import com.example.engine.speech.ModelBundleManager
import com.example.engine.speech.ModelRegistry
import com.example.engine.speech.NativeRuntimeStatus
import com.example.engine.speech.OfflineMicCapture
import com.example.engine.speech.NativeRuntimeAvailability
import com.example.engine.speech.RuntimeCapabilityProbe
import com.example.engine.speech.SpeechEngineManager
import android.provider.OpenableColumns
import com.example.engine.lan.DiscoveredLanNode
import com.example.engine.lan.LanControlAction
import com.example.engine.lan.LanNodeClient
import com.example.engine.lan.LanNodeDiscovery
import com.example.engine.lan.LanNodeStatus
import com.example.engine.lan.LanPullableModelPreset
import com.example.engine.lan.LanRemoteModel
import com.example.engine.lan.LanTransferNotificationHelper
import com.example.engine.lan.PairedLanNodeConfig
import com.example.engine.lan.TransferDirection
import com.example.engine.lan.TransferProgress
import com.example.media.DedupeScanResult
import com.example.media.MediaDeduplicator
import com.example.media.StartupChimePlayer
import com.example.ui.screens.ModelDownloadProgressState
import com.google.mlkit.vision.digitalink.recognition.Ink
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class PendingDuplicateCustomImport(
    val uri: Uri,
    val fileName: String?,
    val sizeBytes: Long,
    val sha256: String?,
    val existingEntry: ModelCatalogEntity
)

data class HanFlowDashboardState(
    val stats: UserStatsEntity = UserStatsEntity(),
    val lessonProgress: Map<String, LessonProgressEntity> = emptyMap(),
    val sectorExams: Map<Int, SectorExamEntity> = emptyMap(),
    val dueSrsCount: Int = 0,
    val totalCacheEntries: Int = 0,
    val totalCacheHits: Int = 0,
    val settings: UserSettings = UserSettings()
)

class HanFlowViewModel(application: Application) : AndroidViewModel(application) {

    private val db = HanFlowDatabase.getInstance(application)
    private val settingsRepo = SettingsRepository(application)
    private val connectivityChecker = AndroidConnectivityChecker(application)
    val offlineTranslator = OfflineTranslator()
    val hybridGrader = HybridGrader(
        aiCacheDao = db.aiCacheDao(),
        connectivityChecker = connectivityChecker,
        offlineTranslator = offlineTranslator
    )
    val audioEngine = KoreanAudioEngine(application)
    val handwritingRecognizer = HandwritingRecognizer()
    val songRepository = SongRepository(
        songDao = db.songDao(),
        lyricLayerDao = db.lyricLayerDao(),
        challengeHistoryDao = db.songChallengeHistoryDao(),
        dramaSnippetDao = db.dramaSnippetDao(),
        appContext = application
    )
    val storyRepository = StoryRepository(
        storyDao = db.storyDao(),
        storyQuizDao = db.storyQuizDao()
    )
    val wordTimingRepository = WordTimingRepository(db.wordTimingDao())
    val coreLearningRepository = CoreLearningRepository(
        coreWordDao = db.coreWordDao(),
        failureProfileDao = db.failureProfileDao(),
        telemetryDao = db.localRawTelemetryDao()
    )
    val dramaClipRepository = DramaClipRepository(
        context = application,
        dramaClipDao = db.dramaClipDao(),
        coreWordDao = db.coreWordDao()
    )
    val localLiveDirector = LocalLiveDirector()
    val ramGate = LocalModelRamGate()
    val localModelManager = LocalModelManager(application)
    private val pcmDecoder = MediaCodecPcmDecoder(application)
    private val energyAligner = EnergySyllableWordAligner(pcmDecoder)
    private val sherpaAligner = SherpaOnnxWordAligner(pcmDecoder, localModelManager)
    private val whisperAligner = WhisperCppWordAligner(pcmDecoder, localModelManager)
    private val alignmentCoordinator = WordAlignmentCoordinator(
        energyAligner = energyAligner,
        sherpaAligner = sherpaAligner,
        whisperAligner = whisperAligner,
        ramGate = ramGate
    )
    private val speechEngineManager = SpeechEngineManager(
        modelManager = localModelManager,
        ramGate = ramGate
    )
    private val backupManager = BackupManager(db, settingsRepo)
    private val driveBackupClient = GoogleDriveBackupClient(application)
    private val lanNodeDiscovery = LanNodeDiscovery(application)
    private val lanNodeClient = LanNodeClient(application)
    private val lanNotifications = LanTransferNotificationHelper(application)
    private var lanTransferJob: Job? = null

    val coreWordsFlow: StateFlow<List<CoreWordEntity>> = coreLearningRepository.allCoreWords
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val coverageStatsFlow: StateFlow<CoverageStats> = coreLearningRepository.coverageStats
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), CoverageStats())

    val failureProfilesFlow: StateFlow<List<FailureProfileEntity>> = coreLearningRepository.allFailureProfiles
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val modelCatalogFlow: StateFlow<List<ModelCatalogEntity>> = db.modelCatalogDao().observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _directorSnapshot = MutableStateFlow(localLiveDirector.snapshot())
    val directorSnapshotFlow: StateFlow<LocalLiveDirector.DirectorSnapshot> = _directorSnapshot.asStateFlow()

    private val _coachInsight = MutableStateFlow<CoachInsightResult?>(null)
    val coachInsightFlow: StateFlow<CoachInsightResult?> = _coachInsight.asStateFlow()

    val dramaClipsFlow: StateFlow<List<DramaClipEntity>> = dramaClipRepository.allClips
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _dramaImportStatus = MutableStateFlow<String?>(null)
    val dramaImportStatusFlow: StateFlow<String?> = _dramaImportStatus.asStateFlow()

    val settingsFlow: StateFlow<UserSettings> = settingsRepo.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), UserSettings())

    val pairedLanNodeFlow: StateFlow<PairedLanNodeConfig> = settingsFlow
        .map { s ->
            PairedLanNodeConfig(
                host = s.lanNodeHost,
                port = s.lanNodePort,
                nodeName = s.lanNodeName,
                deviceId = s.lanNodeDeviceId,
                deviceKeyHex = s.lanNodeDeviceKeyHex,
                certSha256 = s.lanNodeCertSha256
            )
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), PairedLanNodeConfig())

    val discoveredLanNodesFlow: StateFlow<List<DiscoveredLanNode>> = lanNodeDiscovery.discoveredNodes
    val lanScanningFlow: StateFlow<Boolean> = lanNodeDiscovery.isScanning
    val lanDiscoveryErrorFlow: StateFlow<String?> = lanNodeDiscovery.lastError

    private val _lanNodeStatus = MutableStateFlow<LanNodeStatus?>(null)
    val lanNodeStatusFlow: StateFlow<LanNodeStatus?> = _lanNodeStatus.asStateFlow()

    private val _lanRemoteModels = MutableStateFlow<List<LanRemoteModel>>(emptyList())
    val lanRemoteModelsFlow: StateFlow<List<LanRemoteModel>> = _lanRemoteModels.asStateFlow()

    private val _lanBusy = MutableStateFlow(false)
    val lanBusyFlow: StateFlow<Boolean> = _lanBusy.asStateFlow()

    private val _lanTransferProgress = MutableStateFlow<TransferProgress?>(null)
    val lanTransferProgressFlow: StateFlow<TransferProgress?> = _lanTransferProgress.asStateFlow()

    private val _lanStatusMessage = MutableStateFlow<String?>(null)
    val lanStatusMessageFlow: StateFlow<String?> = _lanStatusMessage.asStateFlow()

    private val _lanErrorMessage = MutableStateFlow<String?>(null)
    val lanErrorMessageFlow: StateFlow<String?> = _lanErrorMessage.asStateFlow()

    private val _lanTranscribing = MutableStateFlow(false)
    val lanTranscribingFlow: StateFlow<Boolean> = _lanTranscribing.asStateFlow()

    private val _speechFallbackNotice = MutableStateFlow<String?>(null)
    val speechFallbackNoticeFlow: StateFlow<String?> = _speechFallbackNotice.asStateFlow()

    val lanDictationActiveFlow: StateFlow<Boolean> = combine(pairedLanNodeFlow, _lanNodeStatus) { cfg, st ->
        cfg.isPaired && st != null && !st.activeModel.isNullOrBlank()
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    val availableModelsFlow: StateFlow<List<GeminiModelInfo>> = settingsFlow
        .map { decodeCachedModels(it.cachedModelsJson) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val srsItemsFlow: StateFlow<List<SrsItemEntity>> = db.srsDao().observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val songsFlow: StateFlow<List<SongTrackEntity>> = songRepository.allSongs
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allLyricLayersFlow: StateFlow<List<LyricLayerEntity>> = songRepository.allLyricLayers
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val dramaSnippetsFlow: StateFlow<List<DramaSnippetEntity>> = songRepository.allSnippets
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val storiesFlow: StateFlow<List<StoryEntity>> = storyRepository.observeStories()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _activeStoryId = MutableStateFlow<String?>(null)
    @OptIn(ExperimentalCoroutinesApi::class)
    val activeStoryQuestionsFlow: StateFlow<List<StoryQuizQuestionEntity>> = _activeStoryId
        .flatMapLatest { storyId ->
            if (storyId.isNullOrBlank()) flowOf(emptyList())
            else storyRepository.observeQuestionsForStory(storyId)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val dueSrsItemsFlow: StateFlow<List<SrsItemEntity>> = db.srsDao().observeDue(System.currentTimeMillis() + 60_000L)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val inkModelState: StateFlow<InkModelState> = handwritingRecognizer.modelState
    val translateModelState: StateFlow<TranslateModelState> = offlineTranslator.modelState
    val speechState: StateFlow<SpeechCaptureState> = audioEngine.speechState
    val onDeviceSttAvailable: StateFlow<Boolean> = audioEngine.onDeviceSttAvailable
    val ttsReady: StateFlow<Boolean> = audioEngine.ttsReady
    val ttsStatusMessage: StateFlow<String?> = audioEngine.ttsStatusMessage

    private val _speechRamWarning = MutableStateFlow<String?>(null)
    val speechRamWarningFlow: StateFlow<String?> = _speechRamWarning.asStateFlow()

    // Single source of truth for active Offline AI model slot (persisted in DataStore)
    private val _activeModelSlotId = MutableStateFlow<String?>(null)
    val activeModelSlotIdFlow: StateFlow<String?> = _activeModelSlotId.asStateFlow()
    private val _switchingModelSlotId = MutableStateFlow<String?>(null)
    val switchingModelSlotIdFlow: StateFlow<String?> = _switchingModelSlotId.asStateFlow()
    private val _modelErrorMessage = MutableStateFlow<String?>(null)
    val modelErrorMessageFlow: StateFlow<String?> = _modelErrorMessage.asStateFlow()

    // HanFlow 2.0 flows: Dedupe, Model Benchmarks, Lyrics status
    private val _dedupeScanning = MutableStateFlow(false)
    val dedupeScanningFlow: StateFlow<Boolean> = _dedupeScanning.asStateFlow()
    private val _dedupeResult = MutableStateFlow<DedupeScanResult?>(null)
    val dedupeResultFlow: StateFlow<DedupeScanResult?> = _dedupeResult.asStateFlow()

    private val _benchmarkResults = MutableStateFlow<Map<String, ModelBenchmarkResult>>(emptyMap())
    val benchmarkResultsFlow: StateFlow<Map<String, ModelBenchmarkResult>> = _benchmarkResults.asStateFlow()
    private val _benchmarkingModelId = MutableStateFlow<String?>(null)
    val benchmarkingModelIdFlow: StateFlow<String?> = _benchmarkingModelId.asStateFlow()

    private val _fetchingLyrics = MutableStateFlow(false)
    val fetchingLyricsFlow: StateFlow<Boolean> = _fetchingLyrics.asStateFlow()
    private val _lyricsStatusMessage = MutableStateFlow<String?>(null)
    val lyricsStatusMessageFlow: StateFlow<String?> = _lyricsStatusMessage.asStateFlow()

    private val _globalAlert = MutableStateFlow<String?>(null)
    val globalAlert: StateFlow<String?> = _globalAlert.asStateFlow()

    // Screen-level async results
    private val _translationResult = MutableStateFlow<TranslationResult?>(null)
    val translationResult: StateFlow<TranslationResult?> = _translationResult.asStateFlow()
    private val _translationLoading = MutableStateFlow(false)
    val translationLoading: StateFlow<Boolean> = _translationLoading.asStateFlow()

    private val _speakResult = MutableStateFlow<SpeakExpressionResult?>(null)
    val speakResult: StateFlow<SpeakExpressionResult?> = _speakResult.asStateFlow()
    private val _speakLoading = MutableStateFlow(false)
    val speakLoading: StateFlow<Boolean> = _speakLoading.asStateFlow()
    private val _pronunciationResult = MutableStateFlow<PronunciationScoreResult?>(null)
    val pronunciationResult: StateFlow<PronunciationScoreResult?> = _pronunciationResult.asStateFlow()

    private val _storyReadAloudScore = MutableStateFlow<PronunciationScoreResult?>(null)
    val storyReadAloudScore: StateFlow<PronunciationScoreResult?> = _storyReadAloudScore.asStateFlow()

    private val _readingGradeResult = MutableStateFlow<ReadingGradeResult?>(null)
    val readingGradeResult: StateFlow<ReadingGradeResult?> = _readingGradeResult.asStateFlow()
    private val _readingLoading = MutableStateFlow(false)
    val readingLoading: StateFlow<Boolean> = _readingLoading.asStateFlow()

    private val _handwritingGrade = MutableStateFlow<HandwritingGrade?>(null)
    val handwritingGrade: StateFlow<HandwritingGrade?> = _handwritingGrade.asStateFlow()
    private val _isRecognizingInk = MutableStateFlow(false)
    val isRecognizingInk: StateFlow<Boolean> = _isRecognizingInk.asStateFlow()

    private val _keyTestStatus = MutableStateFlow<String?>(null)
    val keyTestStatus: StateFlow<String?> = _keyTestStatus.asStateFlow()
    private val _keyTesting = MutableStateFlow(false)
    val keyTesting: StateFlow<Boolean> = _keyTesting.asStateFlow()
    private val _isFetchingModels = MutableStateFlow(false)
    val isFetchingModels: StateFlow<Boolean> = _isFetchingModels.asStateFlow()
    private val _geminiTestOutcome = MutableStateFlow<GeminiTestOutcome?>(null)
    val geminiTestOutcome: StateFlow<GeminiTestOutcome?> = _geminiTestOutcome.asStateFlow()

    private val _backupStatusMessage = MutableStateFlow<String?>(null)
    val backupStatusMessage: StateFlow<String?> = _backupStatusMessage.asStateFlow()
    private val _driveBusy = MutableStateFlow(false)
    val driveBusy: StateFlow<Boolean> = _driveBusy.asStateFlow()

    // Song Studio & Drama Snippet Lab async states
    private val _lyricConvertResult = MutableStateFlow<LyricConvertResult?>(null)
    val lyricConvertResult: StateFlow<LyricConvertResult?> = _lyricConvertResult.asStateFlow()
    private val _songAnalysisResult = MutableStateFlow<SongAiAnalysisResult?>(null)
    val songAnalysisResult: StateFlow<SongAiAnalysisResult?> = _songAnalysisResult.asStateFlow()
    private val _dramaNuanceResult = MutableStateFlow<DramaNuanceResult?>(null)
    val dramaNuanceResult: StateFlow<DramaNuanceResult?> = _dramaNuanceResult.asStateFlow()
    private val _immersionAiLoading = MutableStateFlow(false)
    val immersionAiLoading: StateFlow<Boolean> = _immersionAiLoading.asStateFlow()
    private val _shadowingScore = MutableStateFlow<PronunciationScoreResult?>(null)
    val shadowingScore: StateFlow<PronunciationScoreResult?> = _shadowingScore.asStateFlow()

    // Post-song challenge states
    private val _challengeItems = MutableStateFlow<List<SongChallengeItem>>(emptyList())
    val challengeItems: StateFlow<List<SongChallengeItem>> = _challengeItems.asStateFlow()
    private val _challengeAiLoading = MutableStateFlow(false)
    val challengeAiLoading: StateFlow<Boolean> = _challengeAiLoading.asStateFlow()
    private val _challengeAiError = MutableStateFlow<String?>(null)
    val challengeAiError: StateFlow<String?> = _challengeAiError.asStateFlow()
    private var lastAskedChallengeSignature: String? = null

    // Story Mode states
    private val _storyGenerating = MutableStateFlow(false)
    val storyGenerating: StateFlow<Boolean> = _storyGenerating.asStateFlow()
    private val _storyStatusMessage = MutableStateFlow<String?>(null)
    val storyStatusMessage: StateFlow<String?> = _storyStatusMessage.asStateFlow()

    // 3-Tier Local Word-Sync Lab states
    private val _activeWordTimingTarget = MutableStateFlow<Pair<String, String>?>(null)
    @OptIn(ExperimentalCoroutinesApi::class)
    val wordTimingsFlow: StateFlow<List<WordTimingEntity>> = _activeWordTimingTarget
        .flatMapLatest { pair ->
            if (pair == null) flowOf(emptyList())
            else wordTimingRepository.observeForLayer(pair.first, pair.second)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _alignmentProgress = MutableStateFlow<AlignmentProgress?>(null)
    val alignmentProgress: StateFlow<AlignmentProgress?> = _alignmentProgress.asStateFlow()
    private val _alignmentStatusMessage = MutableStateFlow<String?>(null)
    val alignmentStatusMessage: StateFlow<String?> = _alignmentStatusMessage.asStateFlow()
    private val _localModelStatuses = MutableStateFlow<List<LocalModelStatus>>(localModelManager.getAllStatuses())
    val localModelStatuses: StateFlow<List<LocalModelStatus>> = _localModelStatuses.asStateFlow()
    private val _modelDownloadState = MutableStateFlow<ModelDownloadProgressState?>(null)
    val modelDownloadState: StateFlow<ModelDownloadProgressState?> = _modelDownloadState.asStateFlow()
    private val _modelStatusMessage = MutableStateFlow<String?>(null)
    val modelStatusMessage: StateFlow<String?> = _modelStatusMessage.asStateFlow()
    private val _pendingDuplicateImport = MutableStateFlow<PendingDuplicateCustomImport?>(null)
    val pendingDuplicateImport: StateFlow<PendingDuplicateCustomImport?> = _pendingDuplicateImport.asStateFlow()
    private var alignmentJob: Job? = null
    private var modelTransferJob: Job? = null
    private var offlineMicJob: Job? = null
    private val offlineMicCapture = OfflineMicCapture()

    val sherpaNativeReady: Boolean get() = RuntimeCapabilityProbe.sherpaStatus.loadedOk
    val whisperNativeReady: Boolean get() = RuntimeCapabilityProbe.whisperStatus.loadedOk
    val sherpaStatusNote: String get() = sherpaAligner.statusSummary()
    val whisperStatusNote: String get() = whisperAligner.statusSummary()
    val runtimeCapabilities: List<NativeRuntimeStatus>
        get() = RuntimeCapabilityProbe.allStatuses(onDeviceSttAvailable.value)

    val dashboardState: StateFlow<HanFlowDashboardState> = combine(
        db.userStatsDao().observeStats(),
        db.lessonProgressDao().observeAll(),
        db.sectorExamDao().observeAll(),
        db.srsDao().observeAll(),
        db.aiCacheDao().observeCount(),
        db.aiCacheDao().observeTotalHits(),
        settingsRepo.settingsFlow
    ) { args ->
        @Suppress("UNCHECKED_CAST")
        val stats = (args[0] as? UserStatsEntity) ?: UserStatsEntity()
        @Suppress("UNCHECKED_CAST")
        val lessons = (args[1] as List<LessonProgressEntity>).associateBy { it.lessonId }
        @Suppress("UNCHECKED_CAST")
        val exams = (args[2] as List<SectorExamEntity>).associateBy { it.sectorId }
        @Suppress("UNCHECKED_CAST")
        val srs = args[3] as List<SrsItemEntity>
        val cacheCount = args[4] as Int
        val cacheHits = args[5] as Int
        val settings = args[6] as UserSettings
        val now = System.currentTimeMillis()
        HanFlowDashboardState(
            stats = stats,
            lessonProgress = lessons,
            sectorExams = exams,
            dueSrsCount = srs.count { it.nextDueMs <= now + 60_000L },
            totalCacheEntries = cacheCount,
            totalCacheHits = cacheHits,
            settings = settings
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), HanFlowDashboardState())

    init {
        viewModelScope.launch {
            // Ensure Sector 1 is unlocked on first launch
            if (db.sectorExamDao().getBySector(1) == null) {
                db.sectorExamDao().upsert(SectorExamEntity(sectorId = 1, unlocked = true))
            }
            if (db.userStatsDao().getStats() == null) {
                db.userStatsDao().upsert(UserStatsEntity(id = 1, totalXp = 0, streakDays = 0))
            }
            // Phase A: idempotently seed 150 CoreWords & prune rolling 30-day / 5,000-row telemetry
            coreLearningRepository.ensureSeeded()
            // Seed official ModelCatalog entries if missing (custom imports are always preserved)
            val existingModels = db.modelCatalogDao().getAll().associateBy { it.id }
            val missingOfficial = ModelCatalog.officialSpecs
                .filter { it.id !in existingModels }
                .map { spec ->
                    spec.toEntity(
                        isInstalled = spec.id == ModelRegistry.BUILTIN_SLOT_ID,
                        isActive = false
                    )
                }
            if (missingOfficial.isNotEmpty()) {
                db.modelCatalogDao().upsertAll(missingOfficial)
            }
            // Restore persisted activeModelSlotId from DataStore & rebind engine cleanly
            val allModels = db.modelCatalogDao().getAll()
            val persistedSlotId = settingsRepo.settingsFlow.first().activeModelSlotId
            val restoredCandidate = ModelRegistry.resolveActiveSlotOnRestore(
                persistedSlotId = persistedSlotId,
                entries = allModels,
                isSlotFilesValid = { entry -> localModelManager.validateSlotFiles(entry).isValid }
            )
            // Never keep an unbundled whisper.cpp slot as active when a working engine is available.
            val candidateEntry = allModels.firstOrNull { it.id == restoredCandidate }
            val resolvedSlotId = if (
                candidateEntry?.engineFamily == "whisper_cpp" &&
                !NativeRuntimeAvailability.isWhisperCppAvailable()
            ) {
                val workingSherpa = allModels.firstOrNull {
                    it.engineFamily == "sherpa_onnx" &&
                        it.role == "speech_asr" &&
                        it.isInstalled &&
                        NativeRuntimeAvailability.isSherpaOnnxAvailable() &&
                        localModelManager.validateSlotFiles(it).isValid
                }
                workingSherpa?.id ?: ModelRegistry.BUILTIN_SLOT_ID
            } else {
                restoredCandidate
            }
            _activeModelSlotId.value = resolvedSlotId
            if (resolvedSlotId != persistedSlotId) {
                settingsRepo.setActiveModelSlotId(resolvedSlotId)
                Log.w("HanFlowModels", "Persisted slot '$persistedSlotId' was unavailable on startup; defaulted to '$resolvedSlotId'.")
            } else {
                Log.i("HanFlowModels", "Restored activeModelSlotId='$resolvedSlotId' from DataStore.")
            }
            db.modelCatalogDao().setActiveForRole("speech_asr", resolvedSlotId)
            val resolvedEntry = allModels.firstOrNull { it.id == resolvedSlotId }
            if (resolvedEntry != null) {
                val restoreOutcome = speechEngineManager.activateModel(resolvedEntry)
                _speechRamWarning.value = restoreOutcome.memoryCheck.warningMessage
                Log.i("HanFlowModels", "Startup engine rebind: ${restoreOutcome.note}")
            }
        }
        handwritingRecognizer.checkModelDownloaded()
        offlineTranslator.checkModelDownloaded()
    }

    // ---------------- Phase A — Core Brain & Strict Metrics Coach ----------------

    fun recordCoreWordAttempt(
        wordId: String,
        sessionId: String,
        mode: String,
        isCorrect: Boolean,
        responseMs: Long,
        backspaceCount: Int = 0,
        failureTags: List<FailureTag> = emptyList()
    ) {
        viewModelScope.launch {
            localLiveDirector.recordOutcome(isCorrect, failureTags)
            _directorSnapshot.value = localLiveDirector.snapshot()
            coreLearningRepository.recordWordAttempt(
                wordId = wordId,
                sessionId = sessionId,
                mode = mode,
                isCorrect = isCorrect,
                responseMs = responseMs,
                backspaceCount = backspaceCount,
                failureTags = failureTags
            )
        }
    }

    fun requestSanitizedCoachInsight(metrics: CoachMetricsInput) {
        viewModelScope.launch {
            val s = settingsFlow.value
            val result = hybridGrader.requestCoachInsight(
                metrics = metrics,
                apiKey = s.apiKey,
                mode = s.gradingMode,
                model = s.selectedModel
            )
            _coachInsight.value = result
        }
    }

    // ---------------- Phase B — Drama SAF Importer, Object Deck & Audio-First Puzzle ----------------

    fun markCoreWordSeen(wordId: String) {
        viewModelScope.launch {
            coreLearningRepository.markSeenInObjectMode(wordId)
        }
    }

    fun setAudioOnlyDramaMode(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepo.setAudioOnlyDramaMode(enabled)
        }
    }

    // ---------------- HanFlow 2.0: Theme, Chime, SAF Folders, Dedupe, Benchmarks & Lyrics ----------------

    fun setThemeMode(mode: String) {
        viewModelScope.launch { settingsRepo.setThemeMode(mode) }
    }

    fun setStartupSoundEnabled(enabled: Boolean) {
        viewModelScope.launch { settingsRepo.setStartupSoundEnabled(enabled) }
    }

    fun playStartupChime(forcePreview: Boolean = false) {
        viewModelScope.launch {
            val enabled = forcePreview || settingsFlow.value.startupSoundEnabled
            StartupChimePlayer.playIfAllowed(getApplication(), enabled)
        }
    }

    fun addSafMediaFolder(treeUri: Uri) {
        viewModelScope.launch {
            settingsRepo.addSafFolderUri(treeUri.toString())
            _globalAlert.value = "Linked SAF media folder."
        }
    }

    fun removeSafMediaFolder(uriString: String) {
        viewModelScope.launch {
            settingsRepo.removeSafFolderUri(uriString)
        }
    }

    fun runDedupeScan() {
        if (_dedupeScanning.value) return
        viewModelScope.launch {
            _dedupeScanning.value = true
            runCatching {
                MediaDeduplicator.scanLibrary(getApplication(), songsFlow.value)
            }.onSuccess { result ->
                _dedupeResult.value = result
            }.onFailure { err ->
                _dedupeResult.value = DedupeScanResult(
                    scannedCount = songsFlow.value.size,
                    hashedCount = 0,
                    groups = emptyList(),
                    note = "Scan error: ${err.message ?: "Could not inspect library URIs."}"
                )
            }
            _dedupeScanning.value = false
        }
    }

    fun runModelBenchmark(entry: ModelCatalogEntity) {
        if (_benchmarkingModelId.value != null) return
        viewModelScope.launch {
            _benchmarkingModelId.value = entry.id
            runCatching {
                ModelBenchmark.runBenchmark(getApplication(), entry, localModelManager)
            }.onSuccess { result ->
                _benchmarkResults.value = _benchmarkResults.value + (entry.id to result)
                _speechRamWarning.value = result.ramWarning
            }.onFailure { err ->
                _modelStatusMessage.value = "Benchmark failed: ${err.message}"
            }
            _benchmarkingModelId.value = null
        }
    }

    fun autoFetchLyricsForTrack(track: SongTrackEntity) {
        if (_fetchingLyrics.value) return
        viewModelScope.launch {
            _fetchingLyrics.value = true
            _lyricsStatusMessage.value = "Searching LRCLIB for \"${track.title}\"..."
            val query = "${track.title} ${track.artist}".trim()
            com.example.engine.LrclibClient.search(query).fold(
                onSuccess = { results ->
                    val best = results.firstOrNull { !it.syncedLyrics.isNullOrBlank() }
                        ?: results.firstOrNull { !it.plainLyrics.isNullOrBlank() }
                    val raw = best?.syncedLyrics ?: best?.plainLyrics
                    if (!raw.isNullOrBlank()) {
                        songRepository.updateSongLrc(track.id, raw)
                        _lyricsStatusMessage.value = "Cached ${best?.formatSummary ?: "lyrics"} from LRCLIB."
                    } else {
                        _lyricsStatusMessage.value = "No match found on LRCLIB — tap Paste LRC to add manually."
                    }
                },
                onFailure = { err ->
                    _lyricsStatusMessage.value = err.message ?: "LRCLIB unavailable offline — use Paste LRC."
                }
            )
            _fetchingLyrics.value = false
        }
    }

    fun aiCleanLyricsForTrack(track: SongTrackEntity) {
        viewModelScope.launch {
            val raw = track.lrcContent.trim()
            if (raw.isEmpty()) {
                _lyricsStatusMessage.value = "No lyrics to clean yet."
                return@launch
            }
            // Strip blank duplicate tags & normalize whitespace cleanly offline first
            val cleaned = raw.lines()
                .map { it.trim() }
                .filter { it.isNotEmpty() && !it.matches(Regex("""^\[\d{1,3}:\d{2}(?:[.:]\d{1,3})?]$""")) }
                .joinToString("\n")
            songRepository.updateSongLrc(track.id, cleaned)
            _lyricsStatusMessage.value = "Cleaned ${raw.lines().size - cleaned.lines().size} empty/malformed lines."
        }
    }

    fun triggerQuickCoachInsight() {
        val profiles = failureProfilesFlow.value
        val rankedTags = listOf(
            "wrong_noun" to profiles.sumOf { it.wrongNounCount },
            "wrong_particle" to profiles.sumOf { it.wrongParticleCount },
            "word_order" to profiles.sumOf { it.wordOrderCount },
            "vowel_misheard" to profiles.sumOf { it.vowelMisheardCount },
            "hesitation" to profiles.sumOf { it.hesitationCount },
            "backspace_spike" to profiles.sumOf { it.backspaceSpikeCount }
        ).filter { it.second > 0 }.sortedByDescending { it.second }.take(3).map { it.first }
        val tags = if (rankedTags.isEmpty()) listOf("general_review") else rankedTags
        val snap = localLiveDirector.snapshot()
        requestSanitizedCoachInsight(
            CoachMetricsInput(
                wordId = "core_session",
                score = snap.rollingAccuracyPercent,
                errorTypes = tags,
                patternId = snap.activeTier.name.lowercase(),
                mode = "core_hub"
            )
        )
    }

    fun importDramaEpisodeFolder(treeUri: Uri) {
        viewModelScope.launch {
            _dramaImportStatus.value = "Indexing manifest.json…"
            val audioOnly = settingsFlow.value.audioOnlyDramaMode
            dramaClipRepository.importFromTreeUri(treeUri, audioOnly = audioOnly)
                .onSuccess { summary ->
                    _dramaImportStatus.value =
                        "Imported ${summary.episodeId}: ${summary.clipsImported} clips, ${summary.coreWordsLinked} core words linked" +
                            if (summary.missingMediaCount > 0) " (${summary.missingMediaCount} missing media)" else "."
                }
                .onFailure { err ->
                    _dramaImportStatus.value = err.message ?: "Episode import failed."
                }
        }
    }

    fun deleteDramaEpisode(episodeId: String) {
        viewModelScope.launch {
            dramaClipRepository.deleteEpisode(episodeId)
            _dramaImportStatus.value = "Removed episode '$episodeId' and updated coverage."
        }
    }

    fun recordPuzzleOutcome(
        wordId: String,
        sessionId: String,
        isCorrect: Boolean,
        moves: Int,
        responseMs: Long
    ) {
        viewModelScope.launch {
            coreLearningRepository.recordTelemetry(
                wordId = wordId,
                sessionId = sessionId,
                mode = "drama_puzzle",
                eventType = "puzzle_move",
                numericValue = moves.toFloat(),
                errorTag = if (isCorrect) "" else FailureTag.WORD_ORDER.wireName,
                isCorrect = isCorrect,
                payloadJson = "{\"moves\":$moves,\"responseMs\":$responseMs}"
            )
            if (wordId.isNotBlank()) {
                val tags = if (isCorrect) emptyList() else listOf(FailureTag.WORD_ORDER)
                localLiveDirector.recordOutcome(isCorrect, tags)
                _directorSnapshot.value = localLiveDirector.snapshot()
                coreLearningRepository.recordWordAttempt(
                    wordId = wordId,
                    sessionId = sessionId,
                    mode = "drama_puzzle",
                    isCorrect = isCorrect,
                    responseMs = responseMs,
                    failureTags = tags
                )
            }
        }
    }

    // ---------------- Audio & Speech ----------------

    fun speakKorean(text: String, overrideSpeed: Float? = null) {
        val speed = overrideSpeed ?: settingsFlow.value.speechSpeed
        audioEngine.speakKorean(text, speed)
    }

    fun startSpeechCapture(languageTag: String) {
        _speechFallbackNotice.value = null
        val langShort = if (languageTag.startsWith("en", ignoreCase = true)) "en" else "ko"

        // 1. Server-First: if CachyOS LAN Node is paired, connected, and has an active Whisper model, route straight to /v1/transcribe!
        val lanCfg = pairedLanNodeFlow.value
        val lanStatus = _lanNodeStatus.value
        val serverReady = lanCfg.isPaired && lanStatus != null && !lanStatus.activeModel.isNullOrBlank()
        if (serverReady) {
            offlineMicJob?.cancel()
            audioEngine.emitExternalPartial("Recording for CachyOS...")
            offlineMicJob = viewModelScope.launch {
                val pcmRes = offlineMicCapture.recordUntilStopped()
                pcmRes.fold(
                    onSuccess = { samples ->
                        if (samples.isEmpty()) {
                            audioEngine.emitExternalError("No microphone audio captured — try again.")
                            return@fold
                        }
                        _lanTranscribing.value = true
                        audioEngine.emitExternalPartial("Transcribing on CachyOS...")
                        val wavBytes = OfflineMicCapture.encodePcm16ToWav(samples, 16_000)
                        val txRes = lanNodeClient.transcribeWav(lanCfg, wavBytes, language = langShort)
                        _lanTranscribing.value = false
                        txRes.fold(
                            onSuccess = { text ->
                                if (text.isNotBlank()) {
                                    audioEngine.emitExternalResult(text)
                                } else {
                                    audioEngine.emitExternalError("CachyOS returned empty transcript — try speaking closer.")
                                }
                            },
                            onFailure = { err ->
                                // Mark node offline briefly and fall back cleanly with a single non-blocking chip
                                _lanNodeStatus.value = null
                                _speechFallbackNotice.value = "Server offline — using local dictation"
                                android.util.Log.w("HanFlowLAN", "Remote transcribe failed, falling back locally: ${err.message}")
                                startLocalDictationFallback(languageTag, langShort)
                            }
                        )
                    },
                    onFailure = { err ->
                        _lanTranscribing.value = false
                        audioEngine.emitExternalError(err.message ?: "Microphone capture failed.")
                    }
                )
            }
            return
        }

        // 2. If paired with a server that is currently offline/unreachable, show non-blocking notice & fall back locally
        if (lanCfg.isPaired && lanStatus == null) {
            _speechFallbackNotice.value = "Server offline — using local dictation"
        }

        startLocalDictationFallback(languageTag, langShort)
    }

    private fun startLocalDictationFallback(languageTag: String, langShort: String) {
        val activeSlot = _activeModelSlotId.value.orEmpty()
        val useBundledSherpa = activeSlot != ModelRegistry.BUILTIN_SLOT_ID &&
            activeSlot.isNotBlank() &&
            RuntimeCapabilityProbe.sherpaStatus.loadedOk &&
            speechEngineManager.currentModelId() == activeSlot

        if (useBundledSherpa) {
            offlineMicJob?.cancel()
            audioEngine.emitExternalPartial("")
            offlineMicJob = viewModelScope.launch {
                val pcmRes = offlineMicCapture.recordUntilStopped()
                pcmRes.fold(
                    onSuccess = { samples ->
                        if (samples.isEmpty()) {
                            audioEngine.emitExternalError("No microphone audio captured — try again.")
                            return@fold
                        }
                        val out = speechEngineManager.transcribe(samples, language = langShort)
                        if (out.text.isNotBlank()) {
                            audioEngine.emitExternalResult(out.text)
                        } else if (out.usedFallback) {
                            audioEngine.emitExternalError(
                                out.note ?: "Active sherpa-onnx slot fell back — check your model bundle in Model Packs.",
                                missingPack = true
                            )
                        } else {
                            audioEngine.emitExternalError(out.note ?: "No speech matched — try speaking a little closer.")
                        }
                    },
                    onFailure = { err ->
                        audioEngine.emitExternalError(err.message ?: "Offline microphone capture failed.")
                    }
                )
            }
            return
        }
        audioEngine.startListening(languageTag)
    }

    fun stopSpeechCapture() {
        offlineMicCapture.stop()
        audioEngine.stopListening()
    }

    fun resetSpeechState() {
        _lanTranscribing.value = false
        audioEngine.resetSpeechState()
    }

    /** 1-tap switch from Speaking Studio's recovery card to a ready bundled `sherpa-onnx` offline model. */
    fun switchToBundledSherpaOffline(onNeedInstall: () -> Unit = {}) {
        viewModelScope.launch {
            val all = db.modelCatalogDao().getAll()
            val candidate = all.firstOrNull {
                it.engineFamily == "sherpa_onnx" && it.role == "speech_asr" && it.isInstalled
            } ?: all.firstOrNull {
                it.engineFamily == "sherpa_onnx" && it.isInstalled
            }
            if (candidate != null) {
                setActiveModel(candidate.id)
                audioEngine.resetSpeechState()
            } else {
                _modelErrorMessage.value = "Import a single sherpa-onnx bundle (${ModelBundleManager.canonicalBundleFileName("sherpa_sensevoice_int8")}) to use offline mic."
                onNeedInstall()
            }
        }
    }

    fun setKeepBundleArchive(enabled: Boolean) {
        viewModelScope.launch { settingsRepo.setKeepBundleArchive(enabled) }
    }

    // ---------------- Alerts ----------------

    fun clearGlobalAlert() {
        _globalAlert.value = null
    }

    // ---------------- Settings ----------------

    fun saveApiKey(rawKey: String, onComplete: (Boolean) -> Unit = {}) {
        viewModelScope.launch {
            val ok = settingsRepo.saveApiKey(rawKey)
            _geminiTestOutcome.value = null
            _keyTestStatus.value = if (ok) "API key trimmed & encrypted in Android Keystore." else "Failed to encrypt key on this device."
            onComplete(ok)
        }
    }

    fun clearApiKey() {
        viewModelScope.launch {
            settingsRepo.clearApiKey()
            _geminiTestOutcome.value = null
            _keyTestStatus.value = "API key cleared. Offline grading active."
        }
    }

    fun fetchAvailableModels(rawKeyOrSaved: String) {
        viewModelScope.launch {
            val keyToUse = SettingsRepository.normalizeApiKey(rawKeyOrSaved.ifBlank { settingsFlow.value.apiKey })
            _isFetchingModels.value = true
            _keyTestStatus.value = "Fetching live models from Gemini API..."
            val res = hybridGrader.fetchAvailableModels(keyToUse)
            res.fold(
                onSuccess = { models ->
                    settingsRepo.setCachedModelsJson(encodeCachedModels(models))
                    val currentModel = settingsFlow.value.selectedModel
                    if (models.none { it.id == currentModel }) {
                        val preferred = models.firstOrNull { it.id == UserSettings.DEFAULT_GEMINI_MODEL }
                            ?: models.firstOrNull { it.id.contains("flash", ignoreCase = true) }
                            ?: models.first()
                        settingsRepo.setSelectedModel(preferred.id)
                    }
                    _geminiTestOutcome.value = null
                    _keyTestStatus.value = "Loaded ${models.size} live generateContent models (cached offline)."
                },
                onFailure = { err ->
                    val msg = err.message ?: "Failed to fetch live models."
                    _keyTestStatus.value = msg
                    _globalAlert.value = msg
                }
            )
            _isFetchingModels.value = false
        }
    }

    fun setSelectedModel(modelId: String) {
        viewModelScope.launch {
            settingsRepo.setSelectedModel(modelId)
            _geminiTestOutcome.value = null
        }
    }

    fun testApiKeyDetailed(rawKeyOrSaved: String, model: String = settingsFlow.value.selectedModel) {
        viewModelScope.launch {
            val keyToTest = SettingsRepository.normalizeApiKey(rawKeyOrSaved.ifBlank { settingsFlow.value.apiKey })
            _keyTesting.value = true
            _keyTestStatus.value = "Testing $model..."
            val outcome = hybridGrader.testApiKeyDetailed(keyToTest, model)
            _geminiTestOutcome.value = outcome
            _keyTestStatus.value = outcome.message
            if (!outcome.success) {
                _globalAlert.value = if (outcome.isModelNotFound) {
                    "HTTP 404: Model \"${outcome.model}\" not found. Tap Fetch Models in Settings to pick an active model."
                } else {
                    outcome.message
                }
            }
            _keyTesting.value = false
        }
    }

    fun testApiKey(rawKeyOrSaved: String) = testApiKeyDetailed(rawKeyOrSaved, settingsFlow.value.selectedModel)

    fun setGradingMode(mode: GradingMode) {
        viewModelScope.launch { settingsRepo.setGradingMode(mode) }
    }

    fun setShowRomanization(enabled: Boolean) {
        viewModelScope.launch { settingsRepo.setShowRomanization(enabled) }
    }

    fun setSpeechSpeed(speed: Float) {
        viewModelScope.launch { settingsRepo.setSpeechSpeed(speed) }
    }

    fun setMuteOfflineAlerts(muted: Boolean) {
        viewModelScope.launch {
            settingsRepo.setMuteOfflineAlerts(muted)
            if (muted) _globalAlert.value = null
        }
    }

    fun setAutoReplayCount(count: Int) {
        viewModelScope.launch { settingsRepo.setAutoReplayCount(count) }
    }

    fun setAutoReplayDelayMs(delayMs: Long) {
        viewModelScope.launch { settingsRepo.setAutoReplayDelayMs(delayMs) }
    }

    fun setAutoReplayStopOnNext(enabled: Boolean) {
        viewModelScope.launch { settingsRepo.setAutoReplayStopOnNext(enabled) }
    }

    fun setWordSyncEngine(engineTag: String) {
        viewModelScope.launch { settingsRepo.setWordSyncEngine(engineTag) }
    }

    fun setReleaseModelsAfterSync(enabled: Boolean) {
        viewModelScope.launch { settingsRepo.setReleaseModelsAfterSync(enabled) }
    }

    fun downloadTranslateModel() {
        offlineTranslator.downloadModel()
    }

    fun clearAiCache() {
        viewModelScope.launch {
            db.aiCacheDao().clearAll()
            _keyTestStatus.value = "AI response cache cleared."
        }
    }

    private fun maybeEmitAlert(message: String?) {
        if (message.isNullOrBlank()) return
        val isRealApiError = message.contains("HTTP ") || message.contains("Gemini failed") || message.contains("Model \"")
        if (isRealApiError || !settingsFlow.value.muteOfflineAlerts) {
            _globalAlert.value = message
        }
    }

    // ---------------- Hybrid AI / Offline Flows ----------------

    fun translate(text: String, enToKo: Boolean) {
        if (text.isBlank()) return
        viewModelScope.launch {
            _translationLoading.value = true
            val s = settingsFlow.value
            val result = hybridGrader.translate(text, enToKo, s.apiKey, s.gradingMode, s.selectedModel)
            _translationResult.value = result
            maybeEmitAlert(result.alertMessage)
            if (result.source == GradingSource.CACHE || result.source == GradingSource.MLKIT_OFFLINE) {
                recordCacheTokenSaved()
            }
            _translationLoading.value = false
        }
    }

    fun submitSpeakThought(input: String, sourceLang: String) {
        if (input.isBlank()) return
        viewModelScope.launch {
            _speakLoading.value = true
            _pronunciationResult.value = null
            val s = settingsFlow.value
            val result = hybridGrader.speakExpression(input, sourceLang, s.apiKey, s.gradingMode, s.selectedModel)
            _speakResult.value = result
            maybeEmitAlert(result.alertMessage)
            if (result.source == GradingSource.CACHE) {
                recordCacheTokenSaved()
            }
            _speakLoading.value = false
        }
    }

    fun scorePronunciationReadBack(targetKorean: String, spokenText: String) {
        val score = hybridGrader.scorePronunciation(targetKorean, spokenText)
        _pronunciationResult.value = score
        viewModelScope.launch {
            if (score.passed) {
                awardXp(15)
            } else {
                logMissedItem(
                    itemId = "speak_${targetKorean.hashCode()}",
                    prompt = "Pronounce naturally:",
                    targetKorean = targetKorean,
                    meaningEnglish = _speakResult.value?.inputText ?: targetKorean,
                    category = "speaking",
                    hint = "Listen at 0.7x and repeat each syllable block."
                )
            }
        }
    }

    fun scoreStoryReadAloud(passage: ReadingPassage, spokenText: String) {
        val score = hybridGrader.scoreFullStoryReadAloud(passage, spokenText)
        _storyReadAloudScore.value = score
        viewModelScope.launch {
            if (score.passed) awardXp(25)
        }
    }

    fun clearStoryReadAloud() {
        _storyReadAloudScore.value = null
    }

    fun awardBonusXp(amount: Int) {
        viewModelScope.launch { awardXp(amount) }
    }

    fun gradeReading(passage: ReadingPassage, userEnglish: String) {
        viewModelScope.launch {
            _readingLoading.value = true
            val s = settingsFlow.value
            val result = hybridGrader.gradeReadingComprehension(passage, userEnglish, s.apiKey, s.gradingMode, s.selectedModel)
            _readingGradeResult.value = result
            maybeEmitAlert(result.alertMessage)
            if (result.source == GradingSource.CACHE) {
                recordCacheTokenSaved()
            }
            if (result.scorePercent >= 70) {
                awardXp(25)
            } else if (userEnglish.isNotBlank()) {
                logMissedItem(
                    itemId = "reading_${passage.id}",
                    prompt = "Translate key idea of \"${passage.title}\":",
                    targetKorean = passage.sentences.first(),
                    meaningEnglish = passage.modelTranslation,
                    category = "reading",
                    hint = "Tap words in the passage for glosses."
                )
            }
            _readingLoading.value = false
        }
    }

    fun clearReadingResult() {
        _readingGradeResult.value = null
    }

    // ---------------- Handwriting ----------------

    fun downloadInkModel() {
        handwritingRecognizer.downloadModel()
    }

    fun clearHandwritingGrade() {
        _handwritingGrade.value = null
    }

    fun gradeHandwriting(ink: Ink, targetKorean: String, logMissToSrs: Boolean = true) {
        viewModelScope.launch {
            _isRecognizingInk.value = true
            val res = handwritingRecognizer.gradeInk(ink, targetKorean)
            res.fold(
                onSuccess = { grade ->
                    _handwritingGrade.value = grade
                    if (grade.passed) {
                        awardXp(10)
                    } else if (logMissToSrs) {
                        logMissedItem(
                            itemId = "hw_${targetKorean.hashCode()}",
                            prompt = "Draw this Hangul character:",
                            targetKorean = targetKorean,
                            meaningEnglish = "Handwriting practice",
                            category = "handwriting",
                            hint = "Follow top-to-bottom, left-to-right strokes inside the quadrant."
                        )
                    }
                },
                onFailure = { err ->
                    _globalAlert.value = err.message ?: "Handwriting recognition unavailable."
                    _handwritingGrade.value = HandwritingGrade(
                        recognizedText = "",
                        candidates = emptyList(),
                        passed = false,
                        feedback = err.message ?: "Download the Korean handwriting model first."
                    )
                }
            )
            _isRecognizingInk.value = false
        }
    }

    // ---------------- Curriculum, Quizzes & SRS ----------------

    fun markLessonCompleted(lessonId: String) {
        val lesson = CurriculumRepository.findLesson(lessonId) ?: return
        viewModelScope.launch {
            val existing = db.lessonProgressDao().getById(lessonId)
            db.lessonProgressDao().upsert(
                (existing ?: LessonProgressEntity(lessonId = lessonId, sectorId = lesson.sectorId))
                    .copy(completed = true, updatedAtMs = System.currentTimeMillis())
            )
            awardXp(20)
        }
    }

    fun recordMicroQuizResult(lessonId: String, scorePercent: Int) {
        val lesson = CurriculumRepository.findLesson(lessonId) ?: return
        val passed = scorePercent >= 67
        viewModelScope.launch {
            val existing = db.lessonProgressDao().getById(lessonId)
            val updated = (existing ?: LessonProgressEntity(lessonId = lessonId, sectorId = lesson.sectorId)).copy(
                completed = true,
                bestScorePercent = maxOf(existing?.bestScorePercent ?: 0, scorePercent),
                microQuizPassed = (existing?.microQuizPassed == true) || passed,
                attempts = (existing?.attempts ?: 0) + 1,
                updatedAtMs = System.currentTimeMillis()
            )
            db.lessonProgressDao().upsert(updated)
            awardXp(if (passed) 35 else 10)
        }
    }

    fun recordSectorExamResult(sectorId: Int, scorePercent: Int) {
        val sector = CurriculumRepository.findSector(sectorId) ?: return
        val passed = scorePercent >= sector.examPassPercent
        viewModelScope.launch {
            val existing = db.sectorExamDao().getBySector(sectorId)
            db.sectorExamDao().upsert(
                (existing ?: SectorExamEntity(sectorId = sectorId, unlocked = true)).copy(
                    unlocked = true,
                    passed = (existing?.passed == true) || passed,
                    bestScorePercent = maxOf(existing?.bestScorePercent ?: 0, scorePercent),
                    attempts = (existing?.attempts ?: 0) + 1,
                    updatedAtMs = System.currentTimeMillis()
                )
            )
            if (passed) {
                // Unlock next sector!
                val nextSectorId = sectorId + 1
                if (CurriculumRepository.findSector(nextSectorId) != null) {
                    val next = db.sectorExamDao().getBySector(nextSectorId)
                    db.sectorExamDao().upsert(
                        (next ?: SectorExamEntity(sectorId = nextSectorId)).copy(unlocked = true)
                    )
                }
                awardXp(100)
            } else {
                awardXp(20)
            }
        }
    }

    fun logMissedItem(
        itemId: String,
        prompt: String,
        targetKorean: String,
        meaningEnglish: String,
        category: String,
        hint: String
    ) {
        viewModelScope.launch {
            val existing = db.srsDao().getById(itemId)
            db.srsDao().upsert(
                QuizEngine.createOrResetMissedItem(
                    existing = existing,
                    itemId = itemId,
                    prompt = prompt,
                    targetKorean = targetKorean,
                    meaningEnglish = meaningEnglish,
                    category = category,
                    hint = hint
                )
            )
        }
    }

    fun submitSrsReview(item: SrsItemEntity, passed: Boolean) {
        viewModelScope.launch {
            db.srsDao().upsert(QuizEngine.scheduleReview(item, passed))
            if (passed) awardXp(10)
        }
    }

    fun deleteSrsItem(itemId: String) {
        viewModelScope.launch { db.srsDao().deleteById(itemId) }
    }

    // ---------------- BYOS Song Lyric Studio ----------------

    fun importLocalSong(
        title: String,
        artist: String,
        audioUri: String,
        durationMs: Long = 0L,
        onResult: (ImportTrackResult) -> Unit = {}
    ) {
        viewModelScope.launch {
            val result = songRepository.importSong(title, artist, audioUri, durationMs)
            onResult(result)
        }
    }

    fun updateSongLrc(trackId: String, lrcContent: String) {
        viewModelScope.launch { songRepository.updateSongLrc(trackId, lrcContent) }
    }

    fun updateSongRomanization(trackId: String, enabled: Boolean) {
        viewModelScope.launch { songRepository.updateSongRomanization(trackId, enabled) }
    }

    fun updateSongTimingOffset(trackId: String, offsetMs: Long) {
        viewModelScope.launch { songRepository.updateSongTimingOffset(trackId, offsetMs) }
    }

    fun updateSongAutoAdvance(trackId: String, enabled: Boolean) {
        viewModelScope.launch { songRepository.updateSongAutoAdvance(trackId, enabled) }
    }

    fun autoFillSongMetadata(trackId: String, title: String?, artist: String?, durationMs: Long?) {
        viewModelScope.launch { songRepository.autoFillMissingMetadata(trackId, title, artist, durationMs) }
    }

    fun saveLyricLayer(
        songId: String,
        existingLayerId: String?,
        name: String,
        languageTag: String,
        format: String,
        rawContent: String,
        lineCount: Int,
        hasWordTiming: Boolean,
        makePrimary: Boolean
    ) {
        viewModelScope.launch {
            songRepository.saveOrUpdateLyricLayer(
                songId = songId,
                existingLayerId = existingLayerId,
                name = name,
                languageTag = languageTag,
                format = format,
                rawContent = rawContent,
                lineCount = lineCount,
                hasWordTiming = hasWordTiming,
                makePrimary = makePrimary
            )
        }
    }

    fun updateLayerContent(
        layerId: String,
        rawContent: String,
        format: String,
        lineCount: Int,
        hasWordTiming: Boolean
    ) {
        viewModelScope.launch {
            songRepository.updateLayerContent(layerId, rawContent, format, lineCount, hasWordTiming)
        }
    }

    fun setPrimaryLayer(songId: String, layerId: String) {
        viewModelScope.launch { songRepository.setPrimaryLayer(songId, layerId) }
    }

    fun setLayerVisible(layerId: String, visible: Boolean) {
        viewModelScope.launch { songRepository.setLayerVisible(layerId, visible) }
    }

    fun deleteLayer(layerId: String) {
        viewModelScope.launch {
            wordTimingRepository.deleteByLayer(layerId)
            songRepository.deleteLayer(layerId)
        }
    }

    fun deleteSong(trackId: String) {
        viewModelScope.launch {
            wordTimingRepository.deleteBySong(trackId)
            songRepository.deleteSong(trackId)
        }
    }

    // ---------------- 3-Tier Local Word-Sync Lab ----------------

    fun refreshLocalModelStatuses() {
        _localModelStatuses.value = localModelManager.getAllStatuses()
    }

    fun observeWordTimingsForLayer(songId: String, layerId: String) {
        _activeWordTimingTarget.value = songId to layerId
    }

    fun downloadLocalModel(slot: LocalModelSlot) {
        if (modelTransferJob?.isActive == true) return
        _modelStatusMessage.value = null
        modelTransferJob = viewModelScope.launch {
            _modelDownloadState.value = ModelDownloadProgressState(slot, 0f, 0L, 0L, isImporting = false)
            val result = localModelManager.download(slot) { frac, done, total ->
                _modelDownloadState.value = ModelDownloadProgressState(slot, frac, done, total, isImporting = false)
            }
            _modelDownloadState.value = null
            refreshLocalModelStatuses()
            result.fold(
                onSuccess = { st ->
                    _modelStatusMessage.value = "Installed ${slot.displayName} (${LocalModelManager.formatBytes(st.sizeBytes)})."
                },
                onFailure = { err ->
                    _modelStatusMessage.value = err.message ?: "Model download failed."
                }
            )
        }
    }

    fun importLocalModelFromSaf(slot: LocalModelSlot, uri: Uri) {
        if (modelTransferJob?.isActive == true) return
        _modelStatusMessage.value = null
        modelTransferJob = viewModelScope.launch {
            _modelDownloadState.value = ModelDownloadProgressState(slot, 0f, 0L, 0L, isImporting = true)
            val result = localModelManager.importFromUri(slot, uri) { frac, copied ->
                _modelDownloadState.value = ModelDownloadProgressState(slot, frac, copied, 0L, isImporting = true)
            }
            _modelDownloadState.value = null
            refreshLocalModelStatuses()
            result.fold(
                onSuccess = { st ->
                    _modelStatusMessage.value = "Imported ${slot.displayName} (${LocalModelManager.formatBytes(st.sizeBytes)})."
                },
                onFailure = { err ->
                    _modelStatusMessage.value = err.message ?: "Failed to import local model."
                }
            )
        }
    }

    fun cancelLocalModelTransfer() {
        modelTransferJob?.cancel()
        modelTransferJob = null
        _modelDownloadState.value = null
        _modelStatusMessage.value = "Model transfer cancelled and partial file cleaned up."
    }

    fun deleteLocalModel(slot: LocalModelSlot) {
        viewModelScope.launch {
            alignmentCoordinator.releaseAll()
            localModelManager.delete(slot)
            refreshLocalModelStatuses()
            _modelStatusMessage.value = "Deleted ${slot.displayName} from app-private storage."
        }
    }

    // ---------------- Phase C / Patch: Slot-Aware AI #1 Speech Model Catalog & SAF Imports ----------------

    fun clearModelFeedback() {
        _modelStatusMessage.value = null
        _modelErrorMessage.value = null
    }

    /**
     * Activates an explicit model slot as the single source of truth:
     * - Verifies the slot exists and is READY (files exist + pass header/manifest check)
     * - Releases previous native session first inside [SpeechEngineManager]
     * - Persists [slotId] in DataStore, updates [activeModelSlotIdFlow], and syncs Room
     * - Surfaces explicit error message if activation fails without overwriting the active slot
     */
    fun setActiveModel(slotId: String) {
        if (_switchingModelSlotId.value != null) return
        viewModelScope.launch {
            val allEntries = db.modelCatalogDao().getAll()
            val entry = ModelRegistry.resolveTargetSlot(slotId, allEntries)
            if (entry == null) {
                val msg = "Cannot activate unknown model slot '$slotId'."
                _modelErrorMessage.value = msg
                _modelStatusMessage.value = null
                Log.e("HanFlowModels", msg)
                return@launch
            }
            if (entry.role != "speech_asr") {
                val msg = "${entry.displayName} is a ${entry.role} slot and cannot be set as the active speech engine."
                _modelErrorMessage.value = msg
                return@launch
            }
            _switchingModelSlotId.value = entry.id
            _modelErrorMessage.value = null
            try {
                val outcome = speechEngineManager.activateModel(entry)
                if (outcome.selectionAccepted) {
                    settingsRepo.setActiveModelSlotId(outcome.activeModelId)
                    _activeModelSlotId.value = outcome.activeModelId
                    db.modelCatalogDao().setActiveForRole("speech_asr", outcome.activeModelId)
                    _speechRamWarning.value = outcome.memoryCheck.warningMessage
                    _modelStatusMessage.value = outcome.note
                    _modelErrorMessage.value = null
                    Log.i("HanFlowModels", "Active model slot updated & persisted: ${outcome.activeModelId} (native=${outcome.loadedNative})")
                } else {
                    _modelErrorMessage.value = outcome.note
                    _modelStatusMessage.value = null
                    Log.w("HanFlowModels", "Activation rejected for '${entry.id}': ${outcome.note}")
                }
            } finally {
                _switchingModelSlotId.value = null
            }
        }
    }

    fun selectSpeechCatalogModel(entry: ModelCatalogEntity) {
        setActiveModel(entry.id)
    }

    /**
     * Slot-targeted SAF file import (`.bin`, `.gguf`, `.onnx`, `.zip`, `.tar.bz2`).
     * Never silently falls back to a generic `custom` slot.
     */
    fun importModelFileIntoSlot(targetSlotId: String, uri: Uri) {
        if (modelTransferJob?.isActive == true) {
            _modelErrorMessage.value = "Another model transfer is already in progress."
            return
        }
        _modelStatusMessage.value = null
        _modelErrorMessage.value = null
        modelTransferJob = viewModelScope.launch {
            val allEntries = db.modelCatalogDao().getAll()
            val targetEntry = ModelRegistry.resolveTargetSlot(targetSlotId, allEntries)
            if (targetEntry == null) {
                val msg = "Target model slot '$targetSlotId' was not found. Import cancelled."
                _modelErrorMessage.value = msg
                Log.e("HanFlowModels", msg)
                return@launch
            }
            val displayName = localModelManager.resolveDisplayName(uri)
            val result = localModelManager.importFileIntoSlot(
                targetEntry = targetEntry,
                uri = uri,
                displayFileName = displayName,
                keepArchive = settingsFlow.value.keepBundleArchive
            )
            result.fold(
                onSuccess = { updated ->
                    val preservedActive = (_activeModelSlotId.value == updated.id)
                    val toSave = updated.copy(isActive = preservedActive)
                    db.modelCatalogDao().upsert(toSave)
                    val memCheck = localModelManager.checkMemoryForModel(toSave.estimatedPeakRamMb)
                    _speechRamWarning.value = memCheck.warningMessage
                    _modelStatusMessage.value = "Imported into ${toSave.displayName} [${toSave.id}] (${LocalModelManager.formatBytes(toSave.sizeBytes)})." +
                        (memCheck.warningMessage?.let { " $it" } ?: "")
                    Log.i("HanFlowModels", "Imported file '$displayName' into exact slot '${toSave.id}' (size=${toSave.sizeBytes}).")
                    if (preservedActive) {
                        val rebind = speechEngineManager.activateModel(toSave)
                        _modelStatusMessage.value = rebind.note
                    }
                },
                onFailure = { err ->
                    val msg = err.message ?: "Failed to import file into ${targetEntry.displayName}."
                    _modelErrorMessage.value = msg
                    Log.w("HanFlowModels", "Import into '${targetEntry.id}' failed: $msg")
                }
            )
        }
    }

    /**
     * Slot-targeted SAF folder import (`OpenDocumentTree`). Always binds to [targetSlotId].
     */
    fun importModelFolderIntoSlot(targetSlotId: String, treeUri: Uri) {
        if (modelTransferJob?.isActive == true) {
            _modelErrorMessage.value = "Another model transfer is already in progress."
            return
        }
        _modelStatusMessage.value = null
        _modelErrorMessage.value = null
        modelTransferJob = viewModelScope.launch {
            val allEntries = db.modelCatalogDao().getAll()
            val targetEntry = ModelRegistry.resolveTargetSlot(targetSlotId, allEntries)
            if (targetEntry == null) {
                val msg = "Target model slot '$targetSlotId' was not found. Folder import cancelled."
                _modelErrorMessage.value = msg
                Log.e("HanFlowModels", msg)
                return@launch
            }
            val result = localModelManager.importFolderIntoSlot(
                targetEntry = targetEntry,
                treeUri = treeUri
            )
            result.fold(
                onSuccess = { updated ->
                    val preservedActive = (_activeModelSlotId.value == updated.id)
                    val toSave = updated.copy(isActive = preservedActive)
                    db.modelCatalogDao().upsert(toSave)
                    val memCheck = localModelManager.checkMemoryForModel(toSave.estimatedPeakRamMb)
                    _speechRamWarning.value = memCheck.warningMessage
                    _modelStatusMessage.value = "Imported folder into ${toSave.displayName} [${toSave.id}] (${LocalModelManager.formatBytes(toSave.sizeBytes)})." +
                        (memCheck.warningMessage?.let { " $it" } ?: "")
                    Log.i("HanFlowModels", "Imported folder into exact slot '${toSave.id}' (size=${toSave.sizeBytes}).")
                    if (preservedActive) {
                        val rebind = speechEngineManager.activateModel(toSave)
                        _modelStatusMessage.value = rebind.note
                    }
                },
                onFailure = { err ->
                    val msg = err.message ?: "Failed to import folder into ${targetEntry.displayName}."
                    _modelErrorMessage.value = msg
                    Log.w("HanFlowModels", "Folder import into '${targetEntry.id}' failed: $msg")
                }
            )
        }
    }

    /**
     * Explicit **Import into Custom Slot** action from the header.
     * Allocates a dedicated sequential ID (`custom_slot_1`, `custom_slot_2`, ...).
     */
    fun importIntoCustomSlotFile(uri: Uri) {
        if (modelTransferJob?.isActive == true) {
            _modelErrorMessage.value = "Another model transfer is already in progress."
            return
        }
        _modelStatusMessage.value = null
        _modelErrorMessage.value = null
        modelTransferJob = viewModelScope.launch {
            val allEntries = db.modelCatalogDao().getAll()
            val fileName = localModelManager.resolveDisplayName(uri)
            val ext = ModelRegistry.extractExtension(fileName)
            val keepArchive = settingsFlow.value.keepBundleArchive

            // Auto-detect canonical slotId from manifest.json when user drops a single .zip bundle.
            if (ext == ".zip") {
                val manifest = localModelManager.peekBundleManifestFromUri(uri)
                val detectedSlotId = manifest?.slotId?.takeIf { it.isNotBlank() }
                val matchedEntry = detectedSlotId?.let { ModelRegistry.resolveTargetSlot(it, allEntries) }
                if (matchedEntry != null) {
                    val routed = localModelManager.importFileIntoSlot(
                        targetEntry = matchedEntry,
                        uri = uri,
                        displayFileName = fileName,
                        keepArchive = keepArchive
                    )
                    routed.fold(
                        onSuccess = { updated ->
                            val preservedActive = (_activeModelSlotId.value == updated.id)
                            val toSave = updated.copy(isActive = preservedActive)
                            db.modelCatalogDao().upsert(toSave)
                            val memCheck = localModelManager.checkMemoryForModel(toSave.estimatedPeakRamMb)
                            _speechRamWarning.value = memCheck.warningMessage
                            _modelStatusMessage.value = "Auto-detected manifest.json → ${toSave.displayName} [${toSave.id}] (${LocalModelManager.formatBytes(toSave.sizeBytes)})." +
                                (memCheck.warningMessage?.let { " $it" } ?: "")
                            Log.i("HanFlowModels", "Auto-routed bundle '$fileName' to exact slot '${toSave.id}'.")
                            if (preservedActive) {
                                val rebind = speechEngineManager.activateModel(toSave)
                                _modelStatusMessage.value = rebind.note
                            }
                        },
                        onFailure = { err ->
                            _modelErrorMessage.value = err.message ?: "Bundle import failed for ${matchedEntry.displayName}."
                        }
                    )
                    return@launch
                }
            }

            // Detect duplicate installed slot by SHA-256 hash or exact byte size before spawning another custom slot.
            val digestInfo = localModelManager.computeSha256AndSizeForUri(uri)
            val dup = if (digestInfo != null) {
                ModelRegistry.findDuplicateEntry(
                    entries = allEntries,
                    sizeBytes = digestInfo.first,
                    sha256 = digestInfo.second,
                    sha256Provider = { entry -> localModelManager.readSlotVerifiedSha256(entry.id) }
                )
            } else null

            if (dup != null) {
                _pendingDuplicateImport.value = PendingDuplicateCustomImport(
                    uri = uri,
                    fileName = fileName,
                    sizeBytes = digestInfo?.first ?: 0L,
                    sha256 = digestInfo?.second,
                    existingEntry = dup
                )
                return@launch
            }

            createNewCustomSlotFromFile(uri, fileName, allEntries, keepArchive)
        }
    }

    private suspend fun createNewCustomSlotFromFile(
        uri: Uri,
        fileName: String?,
        allEntries: List<ModelCatalogEntity>,
        keepArchive: Boolean
    ) {
        val ext = ModelRegistry.extractExtension(fileName)
        val existingIds = allEntries.map { it.id }
        val newSlotId = ModelRegistry.nextCustomSlotId(existingIds)
        val family = ModelRegistry.inferEngineFamilyForExtension(ext, fallback = "whisper_cpp")
        val slotTemplate = ModelCatalogEntity(
            id = newSlotId,
            displayName = fileName?.substringBeforeLast('.')?.take(36)?.ifBlank { null }
                ?: "Custom Model ($newSlotId)",
            engineFamily = family,
            role = "speech_asr",
            localPath = "",
            sizeBytes = 0L,
            estimatedPeakRamMb = 388,
            isCustom = true,
            isInstalled = false,
            isActive = false
        )
        val result = localModelManager.importFileIntoSlot(
            targetEntry = slotTemplate,
            uri = uri,
            displayFileName = fileName,
            keepArchive = keepArchive
        )
        result.fold(
            onSuccess = { created ->
                db.modelCatalogDao().upsert(created)
                val memCheck = localModelManager.checkMemoryForModel(created.estimatedPeakRamMb)
                _speechRamWarning.value = memCheck.warningMessage
                _modelStatusMessage.value = "Created custom slot ${created.id} (${LocalModelManager.formatBytes(created.sizeBytes)})." +
                    (memCheck.warningMessage?.let { " $it" } ?: "")
                Log.i("HanFlowModels", "Explicit custom slot created: ${created.id} (family=${created.engineFamily}).")
            },
            onFailure = { err ->
                _modelErrorMessage.value = err.message ?: "Custom slot import failed."
            }
        )
    }

    fun resolveDuplicateCustomImport(replaceExisting: Boolean) {
        val pending = _pendingDuplicateImport.value ?: return
        _pendingDuplicateImport.value = null
        if (replaceExisting) {
            importModelFileIntoSlot(pending.existingEntry.id, pending.uri)
        } else {
            modelTransferJob = viewModelScope.launch {
                val allEntries = db.modelCatalogDao().getAll()
                createNewCustomSlotFromFile(
                    uri = pending.uri,
                    fileName = pending.fileName,
                    allEntries = allEntries,
                    keepArchive = settingsFlow.value.keepBundleArchive
                )
            }
        }
    }

    fun dismissDuplicateCustomImport() {
        _pendingDuplicateImport.value = null
    }

    /** Removes every custom imported slot (`isCustom == true`) from Room and app-private storage. */
    fun clearAllCustomSlots() {
        viewModelScope.launch {
            val customs = db.modelCatalogDao().getAll().filter { it.isCustom }
            if (customs.isEmpty()) {
                _modelStatusMessage.value = "No custom slots to clear."
                return@launch
            }
            val activeWasCustom = customs.any { it.id == _activeModelSlotId.value || it.isActive }
            if (activeWasCustom) {
                speechEngineManager.releaseActive()
                settingsRepo.setActiveModelSlotId(ModelRegistry.BUILTIN_SLOT_ID)
                _activeModelSlotId.value = ModelRegistry.BUILTIN_SLOT_ID
                db.modelCatalogDao().setActiveForRole("speech_asr", ModelRegistry.BUILTIN_SLOT_ID)
            }
            customs.forEach { entry ->
                localModelManager.deleteModelDir(entry.id)
                db.modelCatalogDao().deleteById(entry.id)
            }
            _modelStatusMessage.value = "Cleared ${customs.size} custom slot(s)" +
                if (activeWasCustom) " and switched back to Android On-Device STT." else "."
            _modelErrorMessage.value = null
            Log.i("HanFlowModels", "Cleared all ${customs.size} custom model slots (activeWasCustom=$activeWasCustom).")
        }
    }

    /** Explicit **Import Folder into Custom Slot** action from the header. */
    fun importIntoCustomSlotFolder(treeUri: Uri) {
        if (modelTransferJob?.isActive == true) {
            _modelErrorMessage.value = "Another model transfer is already in progress."
            return
        }
        _modelStatusMessage.value = null
        _modelErrorMessage.value = null
        modelTransferJob = viewModelScope.launch {
            val existingIds = db.modelCatalogDao().getAll().map { it.id }
            val newSlotId = ModelRegistry.nextCustomSlotId(existingIds)
            val slotTemplate = ModelCatalogEntity(
                id = newSlotId,
                displayName = "Custom ONNX ($newSlotId)",
                engineFamily = "sherpa_onnx",
                role = "speech_asr",
                localPath = "",
                sizeBytes = 0L,
                estimatedPeakRamMb = 500,
                isCustom = true,
                isInstalled = false,
                isActive = false
            )
            val result = localModelManager.importFolderIntoSlot(slotTemplate, treeUri)
            result.fold(
                onSuccess = { created ->
                    db.modelCatalogDao().upsert(created)
                    val memCheck = localModelManager.checkMemoryForModel(created.estimatedPeakRamMb)
                    _speechRamWarning.value = memCheck.warningMessage
                    _modelStatusMessage.value = "Created custom slot ${created.id} (${LocalModelManager.formatBytes(created.sizeBytes)})." +
                        (memCheck.warningMessage?.let { " $it" } ?: "")
                    Log.i("HanFlowModels", "Explicit custom ONNX slot created: ${created.id}.")
                },
                onFailure = { err ->
                    _modelErrorMessage.value = err.message ?: "Custom folder import failed."
                }
            )
        }
    }

    /** Reassigns / moves an imported model's files from [sourceSlotId] into [destSlotId] without re-downloading. */
    fun reassignModelSlot(sourceSlotId: String, destSlotId: String) {
        if (sourceSlotId == destSlotId) return
        viewModelScope.launch {
            val all = db.modelCatalogDao().getAll()
            val src = ModelRegistry.resolveTargetSlot(sourceSlotId, all)
            val dst = ModelRegistry.resolveTargetSlot(destSlotId, all)
            if (src == null || dst == null) {
                _modelErrorMessage.value = "Could not move model: source or destination slot missing."
                return@launch
            }
            if (src.engineFamily != dst.engineFamily) {
                _modelErrorMessage.value = "Incompatible slots: ${src.displayName} (${src.engineFamily}) cannot move into ${dst.displayName} (${dst.engineFamily})."
                return@launch
            }
            val wasActive = (_activeModelSlotId.value == src.id)
            if (wasActive) {
                speechEngineManager.releaseActive()
            }
            val moveRes = localModelManager.moveSlotFiles(src.id, dst.id)
            moveRes.fold(
                onSuccess = { (destDir, totalBytes) ->
                    val updatedDst = dst.copy(
                        localPath = destDir.absolutePath,
                        sizeBytes = totalBytes,
                        isInstalled = true,
                        isActive = wasActive,
                        updatedAtMs = System.currentTimeMillis()
                    )
                    db.modelCatalogDao().upsert(updatedDst)
                    if (src.isCustom) {
                        db.modelCatalogDao().deleteById(src.id)
                    } else {
                        db.modelCatalogDao().updateInstallState(
                            id = src.id,
                            installed = false,
                            localPath = "",
                            sizeBytes = 0L,
                            updatedAtMs = System.currentTimeMillis()
                        )
                    }
                    if (wasActive) {
                        settingsRepo.setActiveModelSlotId(dst.id)
                        _activeModelSlotId.value = dst.id
                        db.modelCatalogDao().setActiveForRole("speech_asr", dst.id)
                        speechEngineManager.activateModel(updatedDst)
                    }
                    _modelStatusMessage.value = "Moved files from ${src.displayName} to ${dst.displayName} [${dst.id}]."
                    _modelErrorMessage.value = null
                    Log.i("HanFlowModels", "Reassigned model slot '${src.id}' -> '${dst.id}' (wasActive=$wasActive).")
                },
                onFailure = { err ->
                    _modelErrorMessage.value = "Move failed: ${err.message ?: "Unknown I/O error."}"
                }
            )
        }
    }

    fun deleteCatalogModel(entry: ModelCatalogEntity) {
        viewModelScope.launch {
            val wasActive = (_activeModelSlotId.value == entry.id || entry.isActive)
            if (wasActive) {
                speechEngineManager.releaseActive()
                settingsRepo.setActiveModelSlotId(ModelRegistry.BUILTIN_SLOT_ID)
                _activeModelSlotId.value = ModelRegistry.BUILTIN_SLOT_ID
                db.modelCatalogDao().setActiveForRole("speech_asr", ModelRegistry.BUILTIN_SLOT_ID)
            }
            localModelManager.deleteModelDir(entry.id)
            if (entry.isCustom) {
                db.modelCatalogDao().deleteById(entry.id)
            } else {
                db.modelCatalogDao().updateInstallState(
                    id = entry.id,
                    installed = false,
                    localPath = "",
                    sizeBytes = 0L,
                    updatedAtMs = System.currentTimeMillis()
                )
            }
            _modelStatusMessage.value = if (wasActive) {
                "Cleared ${entry.displayName} and switched active engine back to Android On-Device STT."
            } else {
                "Cleared ${entry.displayName} from app-private storage."
            }
            _modelErrorMessage.value = null
            Log.i("HanFlowModels", "Cleared slot '${entry.id}' (wasActive=$wasActive).")
        }
    }

    fun runWordAlignment(
        track: SongTrackEntity,
        layerId: String,
        engine: WordSyncEngine,
        requests: List<AlignmentLineRequest>
    ) {
        if (requests.isEmpty()) return
        alignmentJob?.cancel()
        _activeWordTimingTarget.value = track.id to layerId
        _alignmentStatusMessage.value = null
        val releaseAfter = settingsFlow.value.releaseModelsAfterSync

        alignmentJob = viewModelScope.launch {
            try {
                val res = alignmentCoordinator.alignLines(
                    engine = engine,
                    requests = requests,
                    releaseAfterSync = releaseAfter,
                    onProgress = { prog -> _alignmentProgress.value = prog }
                )
                _alignmentProgress.value = null
                res.fold(
                    onSuccess = { outcome ->
                        outcome.resultsByLine.forEach { (lineIdx, aligned) ->
                            wordTimingRepository.saveLineAlignment(
                                songId = track.id,
                                layerId = layerId,
                                lineIndex = lineIdx,
                                words = aligned.words,
                                metrics = aligned.metrics,
                                activateImmediately = true
                            )
                        }
                        val fallbackBanner = outcome.fallbackReason?.let { reason ->
                            NativeRuntimeAvailability.formatFallbackBanner(
                                com.example.engine.speech.ResolvedAlignmentEngine(
                                    engine = outcome.engine,
                                    requestedEngine = outcome.requestedEngine,
                                    fallbackReason = reason
                                )
                            )
                        }
                        val releaseNote = if (releaseAfter) " • Models released" else ""
                        _alignmentStatusMessage.value = fallbackBanner
                            ?: "Synced ${outcome.resultsByLine.size} line(s) via ${outcome.engine.shortBadge} in ${outcome.totalElapsedMs} ms (Peak ${MemoryMonitor.formatMb(outcome.peakMemMb)})$releaseNote."
                    },
                    onFailure = { err ->
                        _alignmentStatusMessage.value = err.message ?: "Alignment failed."
                    }
                )
            } catch (_: CancellationException) {
                _alignmentProgress.value = null
                _alignmentStatusMessage.value = "Alignment cancelled — memory freed."
            } finally {
                if (releaseAfter) {
                    alignmentCoordinator.releaseAll()
                }
            }
        }
    }

    fun cancelWordAlignment() {
        alignmentJob?.cancel()
        alignmentJob = null
        _alignmentProgress.value = null
        alignmentCoordinator.releaseAll()
        _alignmentStatusMessage.value = "Alignment cancelled — memory freed."
    }

    fun keepLineEngine(songId: String, layerId: String, lineIndex: Int, engine: WordSyncEngine) {
        viewModelScope.launch {
            wordTimingRepository.activateEngineForLine(songId, layerId, lineIndex, engine)
        }
    }

    fun transcribeMissingLyrics(track: SongTrackEntity) {
        alignmentJob?.cancel()
        if (!NativeRuntimeAvailability.isWhisperCppAvailable()) {
            _alignmentStatusMessage.value =
                "Auto-transcription needs optional whisper.cpp JNI (not in APK). Paste lyrics or import LRC/YAML to align with Tier 1."
            return
        }
        _alignmentStatusMessage.value = "Checking Tier 3 (whisper.cpp) model..."
        alignmentJob = viewModelScope.launch {
            val res = whisperAligner.transcribeMissingLyrics(
                audioUri = track.audioUri,
                durationMs = track.durationMs.coerceAtLeast(30_000L),
                onProgress = { cur, total ->
                    _alignmentProgress.value = AlignmentProgress(
                        currentLine = cur,
                        totalLines = total,
                        engine = WordSyncEngine.WHISPER_CPP,
                        lineText = "Transcribing chunk $cur of $total...",
                        elapsedMs = 0L,
                        currentRamMb = MemoryMonitor.currentAppRamMb()
                    )
                }
            )
            _alignmentProgress.value = null
            res.fold(
                onSuccess = { drafts ->
                    if (drafts.isEmpty()) {
                        _alignmentStatusMessage.value = "No lyrics were transcribed. Check audio or import lyrics manually."
                    } else {
                        val lrc = drafts.joinToString("\n") {
                            "[${com.example.engine.LrcParser.formatTimestamp(it.startMs)}] ${it.text}"
                        }
                        songRepository.saveOrUpdateLyricLayer(
                            songId = track.id,
                            name = "Whisper Draft (ko)",
                            languageTag = "ko",
                            format = "lrc",
                            rawContent = lrc,
                            lineCount = drafts.size,
                            hasWordTiming = false,
                            makePrimary = true
                        )
                        _alignmentStatusMessage.value = "Created Whisper draft with ${drafts.size} lines."
                    }
                },
                onFailure = { err ->
                    _alignmentStatusMessage.value = err.message ?: "Transcription unavailable."
                }
            )
        }
    }

    fun buildPostSongChallenge(
        track: SongTrackEntity,
        primaryParsed: LyricsfileParser.ParsedLyricLayer?,
        translationParsed: LyricsfileParser.ParsedLyricLayer?
    ) {
        val primaryLines = primaryParsed?.lines.orEmpty()
        val translationLines = translationParsed?.lines.orEmpty()
        viewModelScope.launch {
            _challengeAiError.value = null
            val history = songRepository.getChallengeHistory(track.id)
            val generated = SongChallengeEngine.buildChallengeSet(
                primaryLines = primaryLines,
                translationLines = translationLines,
                history = history,
                count = 5,
                lastAskedSignature = lastAskedChallengeSignature
            )
            generated.lastOrNull()?.let { lastAskedChallengeSignature = "${it.type.name}|${it.lineKey}" }
            _challengeItems.value = generated

            // Optional 1 contextual Gemini question when online + key + grading mode allows
            val s = settingsFlow.value
            if (primaryLines.isNotEmpty() && s.hasApiKey && s.gradingMode != GradingMode.OFFLINE_ONLY) {
                _challengeAiLoading.value = true
                val sample = primaryLines.take(18).joinToString("\n") { it.text }
                val (aiItem, errMsg) = hybridGrader.generateSongContextQuestion(
                    trackTitle = track.title,
                    lyricsSample = sample,
                    apiKey = s.apiKey,
                    mode = s.gradingMode,
                    model = s.selectedModel
                )
                if (aiItem != null) {
                    _challengeItems.value = generated + aiItem
                } else if (!errMsg.isNullOrBlank()) {
                    _challengeAiError.value = errMsg
                    _globalAlert.value = errMsg
                }
                _challengeAiLoading.value = false
            }
        }
    }

    fun recordChallengeOutcome(songId: String, item: SongChallengeItem, correct: Boolean) {
        viewModelScope.launch {
            songRepository.recordChallengeOutcome(songId, item.lineKey, item.type.name, correct)
        }
    }

    fun awardChallengeXp(correctCount: Int, totalCount: Int) {
        if (totalCount <= 0) return
        viewModelScope.launch {
            awardXp((correctCount * 10).coerceAtLeast(10))
        }
    }

    fun convertLyricToPolite(lyricLine: String) {
        if (lyricLine.isBlank()) return
        viewModelScope.launch {
            _immersionAiLoading.value = true
            val s = settingsFlow.value
            val result = hybridGrader.convertLyricToNormalSpeech(lyricLine, s.apiKey, s.gradingMode, s.selectedModel)
            _lyricConvertResult.value = result
            maybeEmitAlert(result.alertMessage)
            if (result.source == GradingSource.CACHE || result.source == GradingSource.MLKIT_OFFLINE) {
                recordCacheTokenSaved()
            }
            _immersionAiLoading.value = false
        }
    }

    fun analyzeSongWithHybrid(trackTitle: String, lyricsSample: String) {
        viewModelScope.launch {
            _immersionAiLoading.value = true
            val s = settingsFlow.value
            val result = hybridGrader.analyzeSongLines(trackTitle, lyricsSample, s.apiKey, s.gradingMode, s.selectedModel)
            _songAnalysisResult.value = result
            maybeEmitAlert(result.alertMessage)
            if (result.source == GradingSource.CACHE) {
                recordCacheTokenSaved()
            }
            _immersionAiLoading.value = false
        }
    }

    fun scoreLyricShadowing(targetLine: String, spokenText: String) {
        val score = hybridGrader.scorePronunciation(targetLine, spokenText)
        _shadowingScore.value = score
        viewModelScope.launch {
            if (score.passed) {
                awardXp(15)
            } else {
                logMissedItem(
                    itemId = "lyric_${targetLine.hashCode()}",
                    prompt = "Shadow this lyric line:",
                    targetKorean = targetLine,
                    meaningEnglish = "Song lyric shadowing practice",
                    category = "song",
                    hint = "Loop the chorus at 0.75x speed and echo each syllable."
                )
            }
        }
    }

    fun clearSongHelperResults() {
        _lyricConvertResult.value = null
        _songAnalysisResult.value = null
        _shadowingScore.value = null
    }

    // ---------------- Drama Snippet & .srt Lab ----------------

    fun saveDramaSnippet(title: String, sourceType: String, rawContent: String, cueCount: Int) {
        viewModelScope.launch {
            songRepository.saveDramaSnippet(title, sourceType, rawContent, cueCount)
        }
    }

    fun setDramaSnippetArchived(id: String, archived: Boolean) {
        viewModelScope.launch { songRepository.setSnippetArchived(id, archived) }
    }

    fun deleteDramaSnippet(id: String) {
        viewModelScope.launch { songRepository.deleteSnippet(id) }
    }

    fun clearArchivedDramaSnippets() {
        viewModelScope.launch { songRepository.clearArchivedSnippets() }
    }

    fun checkDramaLineNuance(line: String, contextLines: String) {
        if (line.isBlank()) return
        viewModelScope.launch {
            _immersionAiLoading.value = true
            val s = settingsFlow.value
            val result = hybridGrader.analyzeDramaNuance(line, contextLines, s.apiKey, s.gradingMode, s.selectedModel)
            _dramaNuanceResult.value = result
            maybeEmitAlert(result.alertMessage)
            if (result.source == GradingSource.CACHE || result.source == GradingSource.MLKIT_OFFLINE) {
                recordCacheTokenSaved()
            }
            _immersionAiLoading.value = false
        }
    }

    fun clearDramaNuance() {
        _dramaNuanceResult.value = null
    }

    // ---------------- Story Mode (Twist Stories + 100-Q Bank) ----------------

    fun selectStory(storyId: String) {
        _activeStoryId.value = storyId
        viewModelScope.launch {
            val existing = storyRepository.getQuestionsForStory(storyId)
            if (existing.isEmpty()) {
                val story = storyRepository.getStoryById(storyId) ?: return@launch
                val bank = StoryEngine.buildHundredQuestionBank(story = story)
                storyRepository.saveStoryWithQuestions(story, bank)
            }
        }
    }

    fun generateStory(topic: String, difficulty: String) {
        if (_storyGenerating.value) return
        viewModelScope.launch {
            _storyGenerating.value = true
            _storyStatusMessage.value = "Creating twist story..."
            val s = settingsFlow.value
            val (story, alert) = hybridGrader.generateTwistStory(
                topic = topic,
                difficulty = difficulty,
                apiKey = s.apiKey,
                mode = s.gradingMode,
                model = s.selectedModel
            )
            maybeEmitAlert(alert)

            val collectedDrafts = mutableListOf<DraftQuizQuestion>()
            val canTryAiQuiz = story.source == "gemini" && s.hasApiKey && s.gradingMode != GradingMode.OFFLINE_ONLY
            if (canTryAiQuiz) {
                for (batchIndex in 0 until 4) {
                    _storyStatusMessage.value = "Generating quiz bank (${batchIndex * 25}/100)..."
                    val chunk = hybridGrader.generateStoryQuizChunk(
                        story = story,
                        batchIndex = batchIndex,
                        count = 25,
                        apiKey = s.apiKey,
                        mode = s.gradingMode,
                        model = s.selectedModel
                    )
                    if (chunk.isEmpty()) break
                    collectedDrafts.addAll(chunk)
                }
            }

            val hundredQuestions = StoryEngine.buildHundredQuestionBank(
                story = story,
                aiQuestions = collectedDrafts
            )
            storyRepository.saveStoryWithQuestions(story, hundredQuestions)
            _activeStoryId.value = story.id
            awardXp(20)
            val sourceLabel = if (story.source == "gemini") "AI story" else "Offline story"
            _storyStatusMessage.value = "$sourceLabel saved with ${hundredQuestions.size} unique quiz questions."
            _storyGenerating.value = false
        }
    }

    fun recordStoryQuizAnswer(questionId: String, correct: Boolean) {
        viewModelScope.launch {
            storyRepository.recordQuestionAnswer(questionId, correct)
            if (correct) awardXp(5)
        }
    }

    fun resetStoryQuizProgress(storyId: String) {
        viewModelScope.launch {
            storyRepository.resetQuizProgress(storyId)
            _storyStatusMessage.value = "Quiz progress reset for story."
        }
    }

    fun deleteStory(storyId: String) {
        viewModelScope.launch {
            storyRepository.deleteStory(storyId)
            if (_activeStoryId.value == storyId) {
                _activeStoryId.value = null
            }
            _storyStatusMessage.value = "Story deleted."
        }
    }

    fun bookmarkPhraseToSrs(
        itemId: String,
        targetKorean: String,
        meaningEnglish: String,
        category: String,
        hint: String
    ) {
        viewModelScope.launch {
            val existing = db.srsDao().getById(itemId)
            db.srsDao().upsert(
                existing ?: SrsItemEntity(
                    itemId = itemId,
                    prompt = "Review saved phrase:",
                    targetKorean = targetKorean,
                    meaningEnglish = meaningEnglish,
                    category = category,
                    hint = hint
                )
            )
            awardXp(5)
        }
    }

    private suspend fun awardXp(amount: Int) {
        val current = db.userStatsDao().getStats() ?: UserStatsEntity(id = 1)
        val today = TimeUnit.MILLISECONDS.toDays(System.currentTimeMillis())
        val newStreak = when {
            current.lastStudyEpochDay == today -> current.streakDays.coerceAtLeast(1)
            current.lastStudyEpochDay == today - 1 -> current.streakDays + 1
            else -> 1
        }
        db.userStatsDao().upsert(
            current.copy(
                totalXp = current.totalXp + amount,
                streakDays = newStreak,
                lastStudyEpochDay = today
            )
        )
    }

    private suspend fun recordCacheTokenSaved() {
        val current = db.userStatsDao().getStats() ?: UserStatsEntity(id = 1)
        db.userStatsDao().upsert(
            current.copy(
                cachedHitsCount = current.cachedHitsCount + 1,
                tokensSavedCount = current.tokensSavedCount + 250
            )
        )
    }

    // ---------------- Backup & Restore (Local JSON & Drive AppData) ----------------

    fun exportLocalBackup(uri: Uri, includeApiKey: Boolean) {
        viewModelScope.launch {
            val (json, summary) = backupManager.buildBackupJson(settingsFlow.value, includeApiKey)
            val writeRes = withContext(Dispatchers.IO) {
                runCatching {
                    getApplication<Application>().contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(json.toByteArray(Charsets.UTF_8))
                    } ?: error("Could not open destination file.")
                }
            }
            writeRes.fold(
                onSuccess = {
                    val keyNote = if (summary.includedApiKey) "API key INCLUDED" else "API key excluded"
                    _backupStatusMessage.value = "Exported ${summary.totalRecords} records (${summary.songCount} songs, ${summary.layerCount} layers, ${summary.srsCount} SRS). $keyNote."
                },
                onFailure = { err ->
                    _backupStatusMessage.value = "Export failed: ${err.message}"
                }
            )
        }
    }

    fun importLocalBackup(uri: Uri, mode: RestoreMode) {
        viewModelScope.launch {
            val readRes = withContext(Dispatchers.IO) {
                runCatching {
                    getApplication<Application>().contentResolver.openInputStream(uri)
                        ?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                        ?: error("Could not read selected file.")
                }
            }
            val rawJson = readRes.getOrElse { err ->
                _backupStatusMessage.value = "Import failed: ${err.message}"
                return@launch
            }
            backupManager.restoreBackupJson(rawJson, mode).fold(
                onSuccess = { s ->
                    _backupStatusMessage.value = "Restored (${s.mode.label}): ${s.lessonCount} lessons, ${s.songCount} songs, ${s.layerCount} layers, ${s.srsCount} SRS, ${s.dramaCount} drama snippets." +
                        if (s.restoredApiKey) " API key restored." else ""
                },
                onFailure = { err ->
                    _backupStatusMessage.value = err.message ?: "Backup restore failed."
                }
            )
        }
    }

    fun saveGoogleWebClientId(clientId: String) {
        viewModelScope.launch { settingsRepo.setGoogleWebClientId(clientId) }
    }

    fun setDriveSignedInAccount(email: String) {
        viewModelScope.launch {
            settingsRepo.setDriveBackupStatus(email = email)
            _backupStatusMessage.value = "Signed in to Google Drive AppData as $email."
        }
    }

    fun backupToDrive(accessToken: String, includeApiKey: Boolean) {
        viewModelScope.launch {
            _driveBusy.value = true
            val (json, summary) = backupManager.buildBackupJson(settingsFlow.value, includeApiKey)
            driveBackupClient.uploadBackup(accessToken, json).fold(
                onSuccess = { meta ->
                    settingsRepo.setDriveBackupStatus(
                        email = null,
                        timestampMs = meta.modifiedTimeMs,
                        sizeBytes = meta.sizeBytes
                    )
                    _backupStatusMessage.value = "Backed up ${summary.totalRecords} records to Google Drive AppData (${meta.sizeBytes} bytes)."
                },
                onFailure = { err ->
                    _backupStatusMessage.value = err.message ?: "Google Drive backup failed."
                    _globalAlert.value = _backupStatusMessage.value
                }
            )
            _driveBusy.value = false
        }
    }

    fun restoreFromDrive(accessToken: String, mode: RestoreMode) {
        viewModelScope.launch {
            _driveBusy.value = true
            val metaRes = driveBackupClient.findLatestBackup(accessToken)
            val meta = metaRes.getOrElse { err ->
                _backupStatusMessage.value = err.message ?: "Failed to locate Drive backup."
                _driveBusy.value = false
                return@launch
            }
            if (meta == null) {
                _backupStatusMessage.value = "No HanFlow backup found in Google Drive AppData yet."
                _driveBusy.value = false
                return@launch
            }
            settingsRepo.setDriveBackupStatus(email = null, timestampMs = meta.modifiedTimeMs, sizeBytes = meta.sizeBytes)
            val jsonRes = driveBackupClient.downloadBackup(accessToken, meta.fileId)
            val rawJson = jsonRes.getOrElse { err ->
                _backupStatusMessage.value = err.message ?: "Failed to download Drive backup."
                _driveBusy.value = false
                return@launch
            }
            backupManager.restoreBackupJson(rawJson, mode).fold(
                onSuccess = { s ->
                    _backupStatusMessage.value = "Restored from Drive (${s.mode.label}): ${s.songCount} songs, ${s.layerCount} layers, ${s.srsCount} SRS."
                },
                onFailure = { err ->
                    _backupStatusMessage.value = err.message ?: "Drive restore failed."
                }
            )
            _driveBusy.value = false
        }
    }

    fun disconnectDrive() {
        viewModelScope.launch {
            settingsRepo.clearDriveAccount()
            _backupStatusMessage.value = "Disconnected Google Drive AppData backup."
        }
    }

    fun setBackupStatusMessage(msg: String) {
        _backupStatusMessage.value = msg
    }

    private fun encodeCachedModels(models: List<GeminiModelInfo>): String {
        val arr = JSONArray()
        models.forEach { m ->
            arr.put(
                JSONObject().apply {
                    put("id", m.id)
                    put("displayName", m.displayName)
                    put("description", m.description)
                }
            )
        }
        return arr.toString()
    }

    private fun decodeCachedModels(raw: String): List<GeminiModelInfo> {
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                val id = o.optString("id").trim()
                if (id.isEmpty()) null
                else GeminiModelInfo(
                    id = id,
                    displayName = o.optString("displayName", id).ifBlank { id },
                    description = o.optString("description", "")
                )
            }
        }.getOrDefault(emptyList())
    }

    // ── CachyOS LAN Node Controls ────────────────────────────────────────────

    fun startLanScan() {
        lanNodeDiscovery.startScan()
    }

    fun stopLanScan() {
        lanNodeDiscovery.stopScan()
    }

    fun clearLanFeedback() {
        _lanStatusMessage.value = null
        _lanErrorMessage.value = null
    }

    fun pairLanNode(host: String, port: Int, pairCode: String, certFp: String) {
        viewModelScope.launch {
            _lanBusy.value = true
            _lanErrorMessage.value = null
            val res = lanNodeClient.pair(host, port, pairCode, certFp)
            res.onSuccess { paired ->
                settingsRepo.savePairedLanNode(
                    host = host,
                    port = port,
                    nodeName = paired.nodeName,
                    deviceId = paired.deviceId,
                    deviceKeyHex = paired.deviceKeyHex,
                    certSha256 = paired.certSha256
                )
                lanNodeDiscovery.stopScan()
                _lanStatusMessage.value = "Paired with ${paired.nodeName} ($host:$port)."
                val cfg = PairedLanNodeConfig(
                    host = host,
                    port = port,
                    nodeName = paired.nodeName,
                    deviceId = paired.deviceId,
                    deviceKeyHex = paired.deviceKeyHex,
                    certSha256 = paired.certSha256
                )
                refreshLanNodeInternal(cfg)
            }.onFailure { err ->
                _lanErrorMessage.value = err.message ?: "Pairing failed."
            }
            _lanBusy.value = false
        }
    }

    fun refreshLanNode() {
        val cfg = pairedLanNodeFlow.value
        if (!cfg.isPaired) return
        viewModelScope.launch {
            _lanBusy.value = true
            refreshLanNodeInternal(cfg)
            _lanBusy.value = false
        }
    }

    private suspend fun refreshLanNodeInternal(cfg: PairedLanNodeConfig) {
        val statusRes = lanNodeClient.fetchStatus(cfg)
        statusRes.onSuccess { st ->
            _lanNodeStatus.value = st
        }.onFailure { err ->
            _lanNodeStatus.value = null
            _lanErrorMessage.value = err.message ?: "CachyOS node unreachable."
            return
        }
        lanNodeClient.listModels(cfg)
            .onSuccess { _lanRemoteModels.value = it }
            .onFailure { _lanErrorMessage.value = it.message ?: "Could not load remote models." }
    }

    fun cancelLanTransfer() {
        lanTransferJob?.cancel()
        lanTransferJob = null
        lanNodeClient.cancelActiveTransfer()
        val active = _lanTransferProgress.value
        _lanTransferProgress.value = null
        _lanBusy.value = false
        if (active != null) {
            lanNotifications.showFailure(
                title = "Transfer canceled",
                message = "Canceled ${active.direction.label.lowercase()} for ${active.activeFileName}."
            )
            _lanStatusMessage.value = "Canceled ${active.activeFileName}."
        } else {
            lanNotifications.dismiss()
        }
    }

    fun pushModelToLanNode(uri: Uri) {
        val cfg = pairedLanNodeFlow.value
        if (!cfg.isPaired) {
            _lanErrorMessage.value = "Pair a CachyOS node first."
            return
        }
        if (lanTransferJob?.isActive == true) {
            _lanErrorMessage.value = "Another transfer is already in progress. Cancel it first."
            return
        }
        val fileName = resolveDisplayName(uri) ?: "model.bin"
        val isZip = com.example.engine.lan.LanHandshakeSigner.isZipArchive(fileName)
        lanTransferJob = viewModelScope.launch {
            _lanBusy.value = true
            val initial = TransferProgress(
                activeFileName = fileName,
                direction = TransferDirection.PUSH,
                bytesTransferred = 0L,
                totalBytes = -1L,
                percent = null,
                statusText = if (isZip) "Preparing .zip (uploads as-is)..." else "Preparing upload...",
                canCancel = true,
                isZipArchive = isZip
            )
            _lanTransferProgress.value = initial
            lanNotifications.showProgress(initial)
            val res = lanNodeClient.pushModelFromUri(cfg, uri, fileName) { prog ->
                _lanTransferProgress.value = prog
                lanNotifications.showProgress(prog)
            }
            _lanTransferProgress.value = null
            _lanBusy.value = false
            res.onSuccess { msg ->
                _lanStatusMessage.value = msg
                lanNotifications.showComplete("Push complete", msg)
                refreshLanNodeInternal(cfg)
            }.onFailure { err ->
                if (err is CancellationException) {
                    _lanStatusMessage.value = "Upload canceled: $fileName"
                    lanNotifications.showFailure("Upload canceled", "Stopped pushing $fileName and cleaned staging.")
                } else {
                    val msg = err.message ?: "Upload failed."
                    _lanErrorMessage.value = msg
                    lanNotifications.showFailure("Upload failed", msg)
                }
            }
            lanTransferJob = null
        }
    }

    fun activateLanModel(fileName: String) {
        val cfg = pairedLanNodeFlow.value
        if (!cfg.isPaired) return
        viewModelScope.launch {
            _lanBusy.value = true
            lanNodeClient.activateRemoteModel(cfg, fileName)
                .onSuccess { msg ->
                    _lanStatusMessage.value = msg
                    refreshLanNodeInternal(cfg)
                }
                .onFailure { _lanErrorMessage.value = it.message ?: "Activation failed." }
            _lanBusy.value = false
        }
    }

    fun deleteLanModel(fileName: String) {
        val cfg = pairedLanNodeFlow.value
        if (!cfg.isPaired) return
        viewModelScope.launch {
            _lanBusy.value = true
            lanNodeClient.deleteRemoteModel(cfg, fileName)
                .onSuccess { msg ->
                    _lanStatusMessage.value = msg
                    refreshLanNodeInternal(cfg)
                }
                .onFailure { _lanErrorMessage.value = it.message ?: "Delete failed." }
            _lanBusy.value = false
        }
    }

    fun pullLanPreset(preset: LanPullableModelPreset) {
        val cfg = pairedLanNodeFlow.value
        if (!cfg.isPaired) return
        if (lanTransferJob?.isActive == true) {
            _lanErrorMessage.value = "Another transfer is already in progress. Cancel it first."
            return
        }
        lanTransferJob = viewModelScope.launch {
            _lanBusy.value = true
            val initial = TransferProgress(
                activeFileName = preset.fileName,
                direction = TransferDirection.PULL,
                bytesTransferred = 0L,
                totalBytes = -1L,
                percent = null,
                statusText = "Starting pull of ${preset.displayName} on CachyOS...",
                canCancel = true
            )
            _lanTransferProgress.value = initial
            lanNotifications.showProgress(initial)
            val res = lanNodeClient.pullPresetOnServer(cfg, preset) { prog ->
                _lanTransferProgress.value = prog
                lanNotifications.showProgress(prog)
            }
            _lanTransferProgress.value = null
            _lanBusy.value = false
            res.onSuccess { msg ->
                _lanStatusMessage.value = msg
                lanNotifications.showComplete("Pull complete", msg)
                refreshLanNodeInternal(cfg)
            }.onFailure { err ->
                if (err is CancellationException) {
                    _lanStatusMessage.value = "Pull canceled: ${preset.fileName}"
                    lanNotifications.showFailure("Pull canceled", "Stopped downloading ${preset.fileName}.")
                } else {
                    val msg = err.message ?: "Server pull failed."
                    _lanErrorMessage.value = msg
                    lanNotifications.showFailure("Pull failed", msg)
                }
            }
            lanTransferJob = null
        }
    }

    fun runLanControl(action: LanControlAction) {
        val cfg = pairedLanNodeFlow.value
        if (!cfg.isPaired) return
        viewModelScope.launch {
            _lanBusy.value = true
            lanNodeClient.sendControl(cfg, action)
                .onSuccess { msg ->
                    _lanStatusMessage.value = msg
                    if (action == LanControlAction.STOP_SERVICE) {
                        _lanNodeStatus.value = null
                    } else {
                        refreshLanNodeInternal(cfg)
                    }
                }
                .onFailure { _lanErrorMessage.value = it.message ?: "${action.label} failed." }
            _lanBusy.value = false
        }
    }

    fun setLanThreads(threads: Int) {
        val cfg = pairedLanNodeFlow.value
        if (!cfg.isPaired) return
        viewModelScope.launch {
            _lanBusy.value = true
            lanNodeClient.setThreads(cfg, threads)
                .onSuccess { msg ->
                    _lanStatusMessage.value = msg
                    refreshLanNodeInternal(cfg)
                }
                .onFailure { _lanErrorMessage.value = it.message ?: "Could not update threads." }
            _lanBusy.value = false
        }
    }

    fun unpairLanNode() {
        viewModelScope.launch {
            lanNodeDiscovery.stopScan()
            settingsRepo.clearPairedLanNode()
            _lanNodeStatus.value = null
            _lanRemoteModels.value = emptyList()
            _lanStatusMessage.value = "Unpaired CachyOS node."
        }
    }

    private fun resolveDisplayName(uri: Uri): String? = runCatching {
        getApplication<Application>().contentResolver.query(
            uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null
        )?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        } ?: uri.lastPathSegment?.substringAfterLast('/')
    }.getOrNull()

    override fun onCleared() {
        super.onCleared()
        lanTransferJob?.cancel()
        lanNodeClient.cancelActiveTransfer()
        lanNotifications.dismiss()
        lanNodeDiscovery.stopScan()
        alignmentJob?.cancel()
        modelTransferJob?.cancel()
        alignmentCoordinator.releaseAll()
        audioEngine.release()
        handwritingRecognizer.close()
        offlineTranslator.close()
    }
}
