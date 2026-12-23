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
import com.example.engine.speech.LocalModelRamGate
import com.example.engine.speech.SpeechEngineManager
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
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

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
    private var alignmentJob: Job? = null
    private var modelTransferJob: Job? = null

    val sherpaNativeReady: Boolean get() = sherpaAligner.isNativeReady()
    val whisperNativeReady: Boolean get() = whisperAligner.isNativeReady()
    val sherpaStatusNote: String get() = sherpaAligner.statusSummary()
    val whisperStatusNote: String get() = whisperAligner.statusSummary()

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
                        isInstalled = spec.id == "android_on_device",
                        isActive = spec.id == "android_on_device"
                    )
                }
            if (missingOfficial.isNotEmpty()) {
                db.modelCatalogDao().upsertAll(missingOfficial)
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
        audioEngine.startListening(languageTag)
    }

    fun stopSpeechCapture() = audioEngine.stopListening()
    fun resetSpeechState() = audioEngine.resetSpeechState()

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

    // ---------------- Phase C: AI #1 Speech Model Catalog & Custom SAF Imports ----------------

    fun selectSpeechCatalogModel(entry: ModelCatalogEntity) {
        viewModelScope.launch {
            val outcome = speechEngineManager.activateModel(entry)
            db.modelCatalogDao().setActiveForRole("speech_asr", outcome.activeModelId)
            _speechRamWarning.value = outcome.memoryCheck.warningMessage
            _modelStatusMessage.value = outcome.note
        }
    }

    fun importCustomBinSpeechModel(uri: Uri) {
        if (modelTransferJob?.isActive == true) return
        _modelStatusMessage.value = null
        modelTransferJob = viewModelScope.launch {
            val customId = "custom_bin_${System.currentTimeMillis() % 100000}"
            val result = localModelManager.importCustomBinModel(
                customId = customId,
                displayName = "Custom Whisper (.bin)",
                uri = uri
            )
            result.fold(
                onSuccess = { entity ->
                    db.modelCatalogDao().upsert(entity)
                    val memCheck = localModelManager.checkMemoryForModel(entity.estimatedPeakRamMb)
                    _speechRamWarning.value = memCheck.warningMessage
                    _modelStatusMessage.value = "Imported ${entity.displayName} (${LocalModelManager.formatBytes(entity.sizeBytes)})." +
                        (memCheck.warningMessage?.let { " $it" } ?: "")
                },
                onFailure = { err ->
                    _modelStatusMessage.value = err.message ?: "Custom .bin import failed."
                }
            )
        }
    }

    fun importCustomOnnxSpeechFolder(treeUri: Uri) {
        if (modelTransferJob?.isActive == true) return
        _modelStatusMessage.value = null
        modelTransferJob = viewModelScope.launch {
            val customId = "custom_onnx_${System.currentTimeMillis() % 100000}"
            val result = localModelManager.importCustomOnnxTree(
                customId = customId,
                displayName = "Custom ONNX Model",
                treeUri = treeUri,
                requiresTokensTxt = true,
                role = "speech_asr"
            )
            result.fold(
                onSuccess = { entity ->
                    db.modelCatalogDao().upsert(entity)
                    val memCheck = localModelManager.checkMemoryForModel(entity.estimatedPeakRamMb)
                    _speechRamWarning.value = memCheck.warningMessage
                    _modelStatusMessage.value = "Imported ${entity.displayName} (${LocalModelManager.formatBytes(entity.sizeBytes)})." +
                        (memCheck.warningMessage?.let { " $it" } ?: "")
                },
                onFailure = { err ->
                    _modelStatusMessage.value = err.message ?: "Custom .onnx folder import failed."
                }
            )
        }
    }

    fun deleteCatalogModel(entry: ModelCatalogEntity) {
        viewModelScope.launch {
            if (entry.isActive) {
                speechEngineManager.releaseActive()
                db.modelCatalogDao().setActiveForRole("speech_asr", SpeechEngineManager.BUILTIN_ANDROID_ON_DEVICE)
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
            _modelStatusMessage.value = "Removed ${entry.displayName} from app-private storage."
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
                        val releaseNote = if (releaseAfter) " • Models released" else ""
                        _alignmentStatusMessage.value =
                            "Synced ${outcome.resultsByLine.size} line(s) via ${outcome.engine.shortBadge} in ${outcome.totalElapsedMs} ms (Peak ${MemoryMonitor.formatMb(outcome.peakMemMb)})$releaseNote."
                    },
                    onFailure = { err ->
                        _alignmentStatusMessage.value = err.message ?: "Alignment failed."
                        _globalAlert.value = _alignmentStatusMessage.value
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
                    _globalAlert.value = _alignmentStatusMessage.value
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

    override fun onCleared() {
        super.onCleared()
        alignmentJob?.cancel()
        modelTransferJob?.cancel()
        alignmentCoordinator.releaseAll()
        audioEngine.release()
        handwritingRecognizer.close()
        offlineTranslator.close()
    }
}
