package com.example.engine

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.example.data.curriculum.CurriculumRepository
import com.example.data.curriculum.OfflineDictionary
import com.example.data.curriculum.ReadingPassage
import com.example.data.db.AiCacheDao
import com.example.data.db.AiCacheEntity
import com.example.data.db.StoryEntity
import com.example.data.settings.GeminiModelInfo
import com.example.data.settings.GradingMode
import com.example.data.settings.SettingsRepository
import com.example.data.settings.UserSettings
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import org.json.JSONObject
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.POST
import retrofit2.http.Path
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import kotlin.math.max
import kotlin.math.min

// ------------------------------------------------------------------
// Alerts & Result Models
// ------------------------------------------------------------------

enum class GradingSource(val label: String) {
    CACHE("Cached • 0 Tokens"),
    GEMINI_ONLINE("Gemini AI"),
    MLKIT_OFFLINE("ML Kit Offline"),
    LOCAL_OFFLINE("Offline Engine")
}

object GradingAlerts {
    const val MISSING_KEY =
        "No Gemini API key detected — using offline grader. Add a key in Settings for AI nuance grading."
    const val OFFLINE =
        "You're offline — using local grading engine. Reconnect for AI feedback."
    const val FORCED_OFFLINE =
        "Offline-first grading active (0 tokens)."
    const val API_ERROR =
        "Gemini request failed — using local grading engine."
}

@JsonClass(generateAdapter = true)
data class TranslationResult(
    val sourceText: String = "",
    val translatedText: String = "",
    val romanization: String = "",
    val literalBreakdown: String = "",
    val particleNotes: String = "",
    val formalityNote: String = "",
    val source: GradingSource = GradingSource.LOCAL_OFFLINE,
    val alertMessage: String? = null
)

@JsonClass(generateAdapter = true)
data class SpeakExpressionResult(
    val inputText: String = "",
    val casual: String = "",
    val polite: String = "",
    val formal: String = "",
    val romanization: String = "",
    val grammarBreakdown: String = "",
    val naturalTip: String = "",
    val source: GradingSource = GradingSource.LOCAL_OFFLINE,
    val alertMessage: String? = null
)

@JsonClass(generateAdapter = true)
data class ReadingGradeResult(
    val scorePercent: Int = 0,
    val summaryFeedback: String = "",
    val missedDetails: List<String> = emptyList(),
    val strengths: List<String> = emptyList(),
    val modelTranslation: String = "",
    val source: GradingSource = GradingSource.LOCAL_OFFLINE,
    val alertMessage: String? = null
)

@JsonClass(generateAdapter = true)
data class PronunciationScoreResult(
    val scorePercent: Int,
    val matchedWords: Int,
    val totalWords: Int,
    val feedback: String,
    val passed: Boolean,
    val syllableDiff: List<KoreanGrammarEngine.SyllableDiff> = emptyList(),
    val spokenTranscript: String = ""
)

@JsonClass(generateAdapter = true)
data class LyricConvertResult(
    val originalLine: String = "",
    val politeEveryday: String = "",
    val englishMeaning: String = "",
    val explanation: String = "",
    val source: GradingSource = GradingSource.LOCAL_OFFLINE,
    val alertMessage: String? = null
)

@JsonClass(generateAdapter = true)
data class SongAiAnalysisResult(
    val summary: String = "",
    val keyExpressions: List<String> = emptyList(),
    val slangNotes: String = "",
    val source: GradingSource = GradingSource.LOCAL_OFFLINE,
    val alertMessage: String? = null
)

@JsonClass(generateAdapter = true)
data class DramaNuanceResult(
    val line: String = "",
    val speechLevel: String = "",
    val impliedEmotion: String = "",
    val grammarAndSlangNote: String = "",
    val literalGloss: String = "",
    val source: GradingSource = GradingSource.LOCAL_OFFLINE,
    val alertMessage: String? = null
)

// ------------------------------------------------------------------
// Minimal Gemini REST API Retrofit contract (no API key logging!)
// ------------------------------------------------------------------

@JsonClass(generateAdapter = true)
data class GeminiPart(val text: String)

@JsonClass(generateAdapter = true)
data class GeminiContent(val parts: List<GeminiPart>)

@JsonClass(generateAdapter = true)
data class GeminiGenerationConfig(
    val responseMimeType: String = "application/json",
    val temperature: Double = 0.2
)

@JsonClass(generateAdapter = true)
data class GeminiRequest(
    val contents: List<GeminiContent>,
    val generationConfig: GeminiGenerationConfig = GeminiGenerationConfig()
)

@JsonClass(generateAdapter = true)
data class GeminiCandidate(val content: GeminiContent?)

@JsonClass(generateAdapter = true)
data class GeminiResponse(val candidates: List<GeminiCandidate>?)

@JsonClass(generateAdapter = true)
data class GeminiModelDto(
    val name: String = "",
    val displayName: String? = null,
    val description: String? = null,
    val supportedGenerationMethods: List<String>? = null
)

@JsonClass(generateAdapter = true)
data class GeminiModelsListResponse(
    val models: List<GeminiModelDto>? = null
)

data class GeminiTestOutcome(
    val success: Boolean,
    val httpStatus: Int?,
    val model: String,
    val latencyMs: Long,
    val message: String,
    val isModelNotFound: Boolean = false
)

sealed class GeminiCallOutcome {
    data class Success(val text: String, val httpStatus: Int, val latencyMs: Long, val model: String) : GeminiCallOutcome()
    data class Failure(
        val httpStatus: Int?,
        val errorMessage: String,
        val model: String,
        val isModelNotFound: Boolean
    ) : GeminiCallOutcome() {
        fun toUserAlert(): String {
            val codePrefix = httpStatus?.let { "HTTP $it" } ?: "Network error"
            return if (isModelNotFound) {
                "Model \"$model\" returned $codePrefix ($errorMessage). Open Settings → Fetch Available Models to pick an active model. Using offline engine."
            } else {
                "Gemini failed ($codePrefix): $errorMessage — falling back offline."
            }
        }
    }
}

interface GeminiRestApi {
    @GET("v1beta/models")
    suspend fun listModels(
        @Header("x-goog-api-key") apiKey: String
    ): Response<GeminiModelsListResponse>

    @POST("v1beta/models/{model}:generateContent")
    suspend fun generateContent(
        @Path("model") model: String,
        @Header("x-goog-api-key") apiKey: String,
        @Body body: GeminiRequest
    ): Response<GeminiResponse>
}

interface ConnectivityChecker {
    fun isOnline(): Boolean
}

class AndroidConnectivityChecker(private val context: Context) : ConnectivityChecker {
    override fun isOnline(): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }
}

// ------------------------------------------------------------------
// Hybrid Grader & Token-Saving Cache Router
// ------------------------------------------------------------------

class HybridGrader(
    private val aiCacheDao: AiCacheDao,
    private val connectivityChecker: ConnectivityChecker,
    private val moshi: Moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build(),
    private val geminiApi: GeminiRestApi = buildDefaultGeminiApi(moshi),
    private val offlineTranslator: OfflineTranslator? = null
) {
    private val translationAdapter = moshi.adapter(TranslationResult::class.java)
    private val speakAdapter = moshi.adapter(SpeakExpressionResult::class.java)
    private val readingAdapter = moshi.adapter(ReadingGradeResult::class.java)
    private val lyricConvertAdapter = moshi.adapter(LyricConvertResult::class.java)
    private val songAnalysisAdapter = moshi.adapter(SongAiAnalysisResult::class.java)
    private val dramaNuanceAdapter = moshi.adapter(DramaNuanceResult::class.java)
    private val coachInsightAdapter = moshi.adapter(CoachInsightResult::class.java)

    sealed class RouteDecision {
        object UseOnline : RouteDecision()
        data class UseOffline(val alert: String) : RouteDecision()
    }

    fun decideRoute(apiKey: String, mode: GradingMode): RouteDecision {
        if (mode == GradingMode.OFFLINE_ONLY) {
            return RouteDecision.UseOffline(GradingAlerts.FORCED_OFFLINE)
        }
        val online = connectivityChecker.isOnline()
        val hasKey = apiKey.isNotBlank()
        if (!hasKey) {
            return RouteDecision.UseOffline(GradingAlerts.MISSING_KEY)
        }
        if (!online) {
            return RouteDecision.UseOffline(GradingAlerts.OFFLINE)
        }
        return RouteDecision.UseOnline
    }

    fun buildCacheKey(
        mode: String,
        sourceLang: String,
        targetLang: String,
        formality: String,
        rawInput: String
    ): Pair<String, String> {
        val normalizedInput = rawInput.trim().lowercase().replace(Regex("\\s+"), " ")
        val inputHash = sha256(normalizedInput)
        val key = "${mode.lowercase()}|${sourceLang.lowercase()}|${targetLang.lowercase()}|${formality.lowercase()}|$inputHash"
        return key to inputHash
    }

    private fun sha256(text: String): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest(text.toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }.take(24)
    }

    /**
     * AI #2 (Cloud Coach) strict privacy-gated channel.
     * Enforces [PrivacyGate.sanitize] so ONLY compact JSON metrics (`word_id`, `score`,
     * `error_types[]`, `pattern_id`, `drama_clips_heard[]`, `mode`) ever leave the device.
     * Raw audio, keystroke logs, and typed Korean/English sentences are strictly prohibited.
     */
    suspend fun requestCoachInsight(
        metrics: CoachMetricsInput,
        apiKey: String,
        mode: GradingMode,
        model: String = UserSettings.DEFAULT_GEMINI_MODEL
    ): CoachInsightResult = withContext(Dispatchers.IO) {
        val sanitized = try {
            PrivacyGate.sanitize(metrics)
        } catch (e: PrivacyGateViolationException) {
            return@withContext CoachInsightResult(
                focusTag = "privacy_blocked",
                tip = "Request stayed local because input did not meet strict metrics-only privacy rules.",
                nextPatternId = "tier_2_object_verb",
                source = GradingSource.LOCAL_OFFLINE,
                alertMessage = e.message,
                sanitizedPayloadJson = ""
            )
        }

        val (cacheKey, inputHash) = buildCacheKey("coach_metrics", "json", "en", sanitized.mode, sanitized.compactJson)
        val cached = aiCacheDao.getByKey(cacheKey)
        if (cached != null) {
            aiCacheDao.incrementHit(cacheKey)
            val parsed = runCatching { coachInsightAdapter.fromJson(cached.responseJson) }.getOrNull()
            if (parsed != null) {
                return@withContext parsed.copy(
                    source = GradingSource.CACHE,
                    alertMessage = null,
                    sanitizedPayloadJson = sanitized.compactJson
                )
            }
        }

        when (val decision = decideRoute(apiKey, mode)) {
            is RouteDecision.UseOnline -> {
                // Double-check before emitting network prompt
                PrivacyGate.assertCleanJson(sanitized.compactJson)
                val prompt = """
                    You are a Korean study coach. Analyze ONLY this anonymized JSON metric object and give one concise actionable study tip (max 160 chars).
                    Metrics: ${sanitized.compactJson}
                    Respond ONLY with valid JSON:
                    {"focusTag":"short_snake_tag","tip":"...","nextPatternId":"tier_1_label|tier_2_object_verb|tier_3_object_loc_verb|tier_4_chained_command|repair_particle_contrast|repair_minimal_pair"}
                """.trimIndent()
                when (val call = callGeminiJson(apiKey, model, prompt)) {
                    is GeminiCallOutcome.Success -> {
                        val parsed = runCatching { coachInsightAdapter.fromJson(stripJsonFences(call.text)) }.getOrNull()
                        if (parsed != null && parsed.tip.isNotBlank()) {
                            val toSave = parsed.copy(
                                source = GradingSource.GEMINI_ONLINE,
                                alertMessage = null,
                                sanitizedPayloadJson = sanitized.compactJson
                            )
                            aiCacheDao.upsert(
                                AiCacheEntity(
                                    cacheKey = cacheKey,
                                    mode = "coach_metrics",
                                    sourceLang = "json",
                                    targetLang = "en",
                                    formality = sanitized.mode,
                                    inputHash = inputHash,
                                    responseJson = coachInsightAdapter.toJson(toSave),
                                    provider = model
                                )
                            )
                            return@withContext toSave
                        }
                        PrivacyGate.buildOfflineCoachInsight(sanitized, "Gemini returned unexpected JSON — using local coach.")
                    }
                    is GeminiCallOutcome.Failure -> PrivacyGate.buildOfflineCoachInsight(sanitized, call.toUserAlert())
                }
            }
            is RouteDecision.UseOffline -> PrivacyGate.buildOfflineCoachInsight(sanitized, decision.alert)
        }
    }

    suspend fun translate(
        text: String,
        enToKo: Boolean,
        apiKey: String,
        mode: GradingMode,
        model: String = UserSettings.DEFAULT_GEMINI_MODEL
    ): TranslationResult = withContext(Dispatchers.IO) {
        val cleaned = text.trim()
        if (cleaned.isEmpty()) return@withContext TranslationResult()

        val sourceLang = if (enToKo) "en" else "ko"
        val targetLang = if (enToKo) "ko" else "en"
        val (cacheKey, inputHash) = buildCacheKey("translate", sourceLang, targetLang, "polite", cleaned)

        // 1) Cache first — 0 tokens!
        val cached = aiCacheDao.getByKey(cacheKey)
        if (cached != null) {
            aiCacheDao.incrementHit(cacheKey)
            val parsed = runCatching { translationAdapter.fromJson(cached.responseJson) }.getOrNull()
            if (parsed != null) {
                return@withContext parsed.copy(source = GradingSource.CACHE, alertMessage = null)
            }
        }

        // 2) Route online vs offline
        when (val decision = decideRoute(apiKey, mode)) {
            is RouteDecision.UseOnline -> {
                val prompt = """
                    You are a Korean language tutor. Translate from ${if (enToKo) "English to natural polite Korean (-요)" else "Korean to natural English"}.
                    Input: "$cleaned"
                    Respond ONLY with valid JSON matching:
                    {
                      "sourceText": "$cleaned",
                      "translatedText": "...",
                      "romanization": "...",
                      "literalBreakdown": "word = meaning, ...",
                      "particleNotes": "key grammar or particle note",
                      "formalityNote": "brief politeness nuance"
                    }
                """.trimIndent()
                when (val call = callGeminiJson(apiKey, model, prompt)) {
                    is GeminiCallOutcome.Success -> {
                        val parsed = runCatching { translationAdapter.fromJson(stripJsonFences(call.text)) }.getOrNull()
                        if (parsed != null && parsed.translatedText.isNotBlank()) {
                            val toSave = parsed.copy(source = GradingSource.GEMINI_ONLINE, alertMessage = null)
                            aiCacheDao.upsert(
                                AiCacheEntity(
                                    cacheKey = cacheKey,
                                    mode = "translate",
                                    sourceLang = sourceLang,
                                    targetLang = targetLang,
                                    formality = "polite",
                                    inputHash = inputHash,
                                    responseJson = translationAdapter.toJson(toSave),
                                    provider = model
                                )
                            )
                            return@withContext toSave
                        }
                        offlineTranslateSmart(cleaned, enToKo, "Gemini returned unexpected JSON — using offline engine.")
                    }
                    is GeminiCallOutcome.Failure -> offlineTranslateSmart(cleaned, enToKo, call.toUserAlert())
                }
            }
            is RouteDecision.UseOffline -> offlineTranslateSmart(cleaned, enToKo, decision.alert)
        }
    }

    private suspend fun offlineTranslateSmart(input: String, enToKo: Boolean, alert: String): TranslationResult {
        // 1) Try on-device ML Kit Translation if downloaded (100% offline free-form sentences!)
        val mlKitText = offlineTranslator?.translateOffline(input, enToKo)
        if (!mlKitText.isNullOrBlank()) {
            val lookup = if (!enToKo) OfflineDictionary.lookupByKorean(input) else OfflineDictionary.lookupByKorean(mlKitText)
            return TranslationResult(
                sourceText = input,
                translatedText = mlKitText,
                romanization = lookup?.romanization.orEmpty(),
                literalBreakdown = lookup?.let { "${it.korean} = ${it.english}" } ?: "Translated on-device with Google ML Kit (0 tokens).",
                particleNotes = if (lookup?.isVerb == true) {
                    val conj = KoreanGrammarEngine.conjugate(lookup.korean)
                    "Verb forms: ${conj.casual} / ${conj.polite} / ${conj.formal} | Request: ${conj.imperativePolite}"
                } else "Offline ML Kit engine active.",
                formalityNote = "100% on-device translation",
                source = GradingSource.MLKIT_OFFLINE,
                alertMessage = null
            )
        }
        return offlineTranslate(input, enToKo, alert)
    }

    suspend fun speakExpression(
        input: String,
        sourceLang: String,
        apiKey: String,
        mode: GradingMode,
        model: String = UserSettings.DEFAULT_GEMINI_MODEL
    ): SpeakExpressionResult = withContext(Dispatchers.IO) {
        val cleaned = input.trim()
        if (cleaned.isEmpty()) return@withContext SpeakExpressionResult()

        val (cacheKey, inputHash) = buildCacheKey("speak", sourceLang, "ko", "multi", cleaned)

        val cached = aiCacheDao.getByKey(cacheKey)
        if (cached != null) {
            aiCacheDao.incrementHit(cacheKey)
            val parsed = runCatching { speakAdapter.fromJson(cached.responseJson) }.getOrNull()
            if (parsed != null) {
                return@withContext parsed.copy(source = GradingSource.CACHE, alertMessage = null)
            }
        }

        when (val decision = decideRoute(apiKey, mode)) {
            is RouteDecision.UseOnline -> {
                val prompt = """
                    You are a native Seoul Korean coach. Turn the learner's thought into natural Korean in three speech levels.
                    Input ($sourceLang): "$cleaned"
                    Respond ONLY with valid JSON:
                    {
                      "inputText": "$cleaned",
                      "casual": "banmal form",
                      "polite": "haeyoche (-요) form",
                      "formal": "hasipsioche (-ㅂ니다) form",
                      "romanization": "Revised Romanization of polite form",
                      "grammarBreakdown": "particles and verb ending explained concisely",
                      "naturalTip": "one short cultural or pronunciation tip"
                    }
                """.trimIndent()
                when (val call = callGeminiJson(apiKey, model, prompt)) {
                    is GeminiCallOutcome.Success -> {
                        val parsed = runCatching { speakAdapter.fromJson(stripJsonFences(call.text)) }.getOrNull()
                        if (parsed != null && parsed.polite.isNotBlank()) {
                            val toSave = parsed.copy(source = GradingSource.GEMINI_ONLINE, alertMessage = null)
                            aiCacheDao.upsert(
                                AiCacheEntity(
                                    cacheKey = cacheKey,
                                    mode = "speak",
                                    sourceLang = sourceLang,
                                    targetLang = "ko",
                                    formality = "multi",
                                    inputHash = inputHash,
                                    responseJson = speakAdapter.toJson(toSave),
                                    provider = model
                                )
                            )
                            return@withContext toSave
                        }
                        offlineSpeakExpression(cleaned, "Gemini returned unexpected JSON — using offline engine.")
                    }
                    is GeminiCallOutcome.Failure -> offlineSpeakExpression(cleaned, call.toUserAlert())
                }
            }
            is RouteDecision.UseOffline -> offlineSpeakExpression(cleaned, decision.alert)
        }
    }

    suspend fun gradeReadingComprehension(
        passage: ReadingPassage,
        userEnglishAttempt: String,
        apiKey: String,
        mode: GradingMode,
        model: String = UserSettings.DEFAULT_GEMINI_MODEL
    ): ReadingGradeResult = withContext(Dispatchers.IO) {
        val cleaned = userEnglishAttempt.trim()
        if (cleaned.isEmpty()) {
            return@withContext ReadingGradeResult(
                scorePercent = 0,
                summaryFeedback = "Write what you understood from the passage in English first.",
                modelTranslation = passage.modelTranslation
            )
        }

        val (cacheKey, inputHash) = buildCacheKey("reading_${passage.id}", "ko", "en", "neutral", cleaned)
        val cached = aiCacheDao.getByKey(cacheKey)
        if (cached != null) {
            aiCacheDao.incrementHit(cacheKey)
            val parsed = runCatching { readingAdapter.fromJson(cached.responseJson) }.getOrNull()
            if (parsed != null) {
                return@withContext parsed.copy(source = GradingSource.CACHE, alertMessage = null)
            }
        }

        when (val decision = decideRoute(apiKey, mode)) {
            is RouteDecision.UseOnline -> {
                val koText = passage.sentences.joinToString(" ")
                val prompt = """
                    Grade this learner's English translation of a short Korean passage.
                    Korean passage: "$koText"
                    Reference English: "${passage.modelTranslation}"
                    Learner translation: "$cleaned"
                    Respond ONLY with valid JSON:
                    {
                      "scorePercent": 0 to 100 integer,
                      "summaryFeedback": "encouraging 1-2 sentence assessment",
                      "missedDetails": ["short missed detail 1", "..."],
                      "strengths": ["short strength 1"],
                      "modelTranslation": "${passage.modelTranslation}"
                    }
                """.trimIndent()
                when (val call = callGeminiJson(apiKey, model, prompt)) {
                    is GeminiCallOutcome.Success -> {
                        val parsed = runCatching { readingAdapter.fromJson(stripJsonFences(call.text)) }.getOrNull()
                        if (parsed != null && parsed.summaryFeedback.isNotBlank()) {
                            val toSave = parsed.copy(
                                scorePercent = parsed.scorePercent.coerceIn(0, 100),
                                modelTranslation = parsed.modelTranslation.ifBlank { passage.modelTranslation },
                                source = GradingSource.GEMINI_ONLINE,
                                alertMessage = null
                            )
                            aiCacheDao.upsert(
                                AiCacheEntity(
                                    cacheKey = cacheKey,
                                    mode = "reading_${passage.id}",
                                    sourceLang = "ko",
                                    targetLang = "en",
                                    formality = "neutral",
                                    inputHash = inputHash,
                                    responseJson = readingAdapter.toJson(toSave),
                                    provider = model
                                )
                            )
                            return@withContext toSave
                        }
                        offlineGradeReading(passage, cleaned, "Gemini returned unexpected JSON — using offline engine.")
                    }
                    is GeminiCallOutcome.Failure -> offlineGradeReading(passage, cleaned, call.toUserAlert())
                }
            }
            is RouteDecision.UseOffline -> offlineGradeReading(passage, cleaned, decision.alert)
        }
    }

    /**
     * Live model discovery against GET /v1beta/models.
     * Filters strictly to models whose supportedGenerationMethods contains "generateContent".
     * Never logs the API key.
     */
    suspend fun fetchAvailableModels(rawApiKey: String): Result<List<GeminiModelInfo>> = withContext(Dispatchers.IO) {
        val cleanKey = SettingsRepository.normalizeApiKey(rawApiKey)
        if (cleanKey.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("Enter and save your Gemini API key first."))
        }
        if (!connectivityChecker.isOnline()) {
            return@withContext Result.failure(IllegalStateException("Device appears offline. Cannot fetch live models."))
        }
        try {
            val response = geminiApi.listModels(cleanKey)
            if (response.isSuccessful) {
                val models = response.body()?.models.orEmpty()
                    .filter { dto -> dto.supportedGenerationMethods.orEmpty().contains("generateContent") }
                    .map { dto ->
                        val id = dto.name.removePrefix("models/").trim()
                        GeminiModelInfo(
                            id = id,
                            displayName = dto.displayName?.trim().takeUnless { it.isNullOrBlank() } ?: id,
                            description = dto.description?.trim().orEmpty()
                        )
                    }
                    .filter { it.id.isNotBlank() }
                    .sortedWith(
                        compareByDescending<GeminiModelInfo> { it.id.contains("flash", ignoreCase = true) && !it.id.contains("8b") }
                            .thenByDescending { it.id.contains("gemini-2.5") || it.id.contains("gemini-3") }
                            .thenBy { it.id }
                    )
                if (models.isEmpty()) {
                    Result.failure(IllegalStateException("HTTP ${response.code()}: No models supporting generateContent returned."))
                } else {
                    Result.success(models)
                }
            } else {
                val errorMsg = parseErrorMessage(response.errorBody()?.string(), response.message())
                Result.failure(IllegalStateException("HTTP ${response.code()}: $errorMsg"))
            }
        } catch (e: Exception) {
            Result.failure(IllegalStateException("Network error: ${e.message ?: "Unable to reach Gemini API."}"))
        }
    }

    /** Sends a tiny "Reply with OK" prompt reporting exact HTTP code, latency, or error.message. */
    suspend fun testApiKeyDetailed(
        rawApiKey: String,
        model: String = UserSettings.DEFAULT_GEMINI_MODEL
    ): GeminiTestOutcome = withContext(Dispatchers.IO) {
        val cleanKey = SettingsRepository.normalizeApiKey(rawApiKey)
        val cleanModel = model.trim().removePrefix("models/").ifBlank { UserSettings.DEFAULT_GEMINI_MODEL }
        if (cleanKey.isBlank()) {
            return@withContext GeminiTestOutcome(
                success = false,
                httpStatus = null,
                model = cleanModel,
                latencyMs = 0L,
                message = "Enter a Gemini API key first."
            )
        }
        if (!connectivityChecker.isOnline()) {
            return@withContext GeminiTestOutcome(
                success = false,
                httpStatus = null,
                model = cleanModel,
                latencyMs = 0L,
                message = "Device appears offline."
            )
        }
        val startMs = System.currentTimeMillis()
        try {
            val req = GeminiRequest(
                contents = listOf(GeminiContent(parts = listOf(GeminiPart("Reply with OK")))),
                generationConfig = GeminiGenerationConfig(responseMimeType = "text/plain", temperature = 0.0)
            )
            val response = geminiApi.generateContent(cleanModel, cleanKey, req)
            val latency = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
            if (response.isSuccessful) {
                val reply = response.body()?.candidates?.firstOrNull()?.content?.parts?.firstOrNull()?.text?.trim().orEmpty()
                GeminiTestOutcome(
                    success = true,
                    httpStatus = response.code(),
                    model = cleanModel,
                    latencyMs = latency,
                    message = "HTTP ${response.code()} OK • Model: $cleanModel • ${latency}ms" +
                        if (reply.isNotBlank()) " • Reply: \"${reply.take(40)}\"" else ""
                )
            } else {
                val errMsg = parseErrorMessage(response.errorBody()?.string(), response.message())
                GeminiTestOutcome(
                    success = false,
                    httpStatus = response.code(),
                    model = cleanModel,
                    latencyMs = latency,
                    message = "HTTP ${response.code()} • $errMsg",
                    isModelNotFound = response.code() == 404
                )
            }
        } catch (e: Exception) {
            val latency = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
            GeminiTestOutcome(
                success = false,
                httpStatus = null,
                model = cleanModel,
                latencyMs = latency,
                message = "Network error after ${latency}ms: ${e.message ?: "Request failed"}"
            )
        }
    }

    /** Lightweight key verification ping preserving legacy signature. */
    suspend fun testApiKey(
        apiKey: String,
        model: String = UserSettings.DEFAULT_GEMINI_MODEL
    ): Result<String> {
        val outcome = testApiKeyDetailed(apiKey, model)
        return if (outcome.success) Result.success(outcome.message)
        else Result.failure(IllegalStateException(outcome.message))
    }

    /** Deterministic pronunciation / read-back scorer with syllable-by-syllable diffing. */
    fun scorePronunciation(targetKorean: String, spokenText: String): PronunciationScoreResult {
        val cleanTarget = normalizeKorean(targetKorean)
        val cleanSpoken = normalizeKorean(spokenText)
        if (cleanSpoken.isEmpty()) {
            return PronunciationScoreResult(
                scorePercent = 0,
                matchedWords = 0,
                totalWords = cleanTarget.split(" ").size,
                feedback = "No speech detected — tap the mic and try again.",
                passed = false,
                syllableDiff = KoreanGrammarEngine.diffSyllables(cleanTarget, ""),
                spokenTranscript = ""
            )
        }
        val targetJamo = HangulComposer.decomposeToJamo(cleanTarget.replace(" ", "")).joinToString("")
        val spokenJamo = HangulComposer.decomposeToJamo(cleanSpoken.replace(" ", "")).joinToString("")
        val similarity = jamoSimilarity(targetJamo, spokenJamo)
        val pct = (similarity * 100).toInt().coerceIn(0, 100)
        val targetWords = cleanTarget.split(" ").filter { it.isNotBlank() }
        val matched = targetWords.count { tw -> cleanSpoken.contains(tw) }
        val feedback = when {
            pct >= 88 -> "Crystal clear! Natural rhythm and vowels."
            pct >= 68 -> "Good match! Slow down slightly on the red syllables below."
            else -> "Close try — listen at 0.7x speed and mirror each syllable block."
        }
        return PronunciationScoreResult(
            scorePercent = pct,
            matchedWords = matched,
            totalWords = targetWords.size.coerceAtLeast(1),
            feedback = feedback,
            passed = pct >= 70,
            syllableDiff = KoreanGrammarEngine.diffSyllables(cleanTarget, cleanSpoken),
            spokenTranscript = cleanSpoken
        )
    }

    /** Full-story read-aloud grader returning overall score and syllable diff. */
    fun scoreFullStoryReadAloud(passage: ReadingPassage, spokenText: String): PronunciationScoreResult {
        val fullTarget = passage.sentences.joinToString(" ")
        return scorePronunciation(fullTarget, spokenText)
    }

    /**
     * Converts poetic/casual Korean song lyric into everyday polite (-아요/어요) Korean.
     * Cached in Room for 0-token replay; falls back to KoreanGrammarEngine + OfflineDictionary offline.
     */
    suspend fun convertLyricToNormalSpeech(
        lyricLine: String,
        apiKey: String,
        mode: GradingMode,
        model: String = UserSettings.DEFAULT_GEMINI_MODEL
    ): LyricConvertResult = withContext(Dispatchers.IO) {
        val cleaned = lyricLine.trim()
        if (cleaned.isEmpty()) return@withContext LyricConvertResult()

        val (cacheKey, inputHash) = buildCacheKey("lyric_convert", "ko", "ko", "polite", cleaned)
        aiCacheDao.getByKey(cacheKey)?.let { cached ->
            aiCacheDao.incrementHit(cacheKey)
            val parsed = runCatching { lyricConvertAdapter.fromJson(cached.responseJson) }.getOrNull()
            if (parsed != null) return@withContext parsed.copy(source = GradingSource.CACHE, alertMessage = null)
        }

        when (val decision = decideRoute(apiKey, mode)) {
            is RouteDecision.UseOnline -> {
                val prompt = """
                    You are a Korean tutor. Convert this Korean song lyric into natural everyday polite (-아요/어요) spoken Korean.
                    Lyric: "$cleaned"
                    Respond ONLY with valid JSON:
                    {
                      "originalLine": "$cleaned",
                      "politeEveryday": "natural everyday polite Korean",
                      "englishMeaning": "concise English meaning",
                      "explanation": "1 short sentence explaining poetic phrasing/slang converted"
                    }
                """.trimIndent()
                when (val call = callGeminiJson(apiKey, model, prompt)) {
                    is GeminiCallOutcome.Success -> {
                        val parsed = runCatching { lyricConvertAdapter.fromJson(stripJsonFences(call.text)) }.getOrNull()
                        if (parsed != null && parsed.politeEveryday.isNotBlank()) {
                            val toSave = parsed.copy(source = GradingSource.GEMINI_ONLINE, alertMessage = null)
                            aiCacheDao.upsert(
                                AiCacheEntity(
                                    cacheKey = cacheKey,
                                    mode = "lyric_convert",
                                    sourceLang = "ko",
                                    targetLang = "ko",
                                    formality = "polite",
                                    inputHash = inputHash,
                                    responseJson = lyricConvertAdapter.toJson(toSave),
                                    provider = model
                                )
                            )
                            return@withContext toSave
                        }
                        offlineConvertLyric(cleaned, "Gemini returned unexpected JSON — using offline engine.")
                    }
                    is GeminiCallOutcome.Failure -> offlineConvertLyric(cleaned, call.toUserAlert())
                }
            }
            is RouteDecision.UseOffline -> offlineConvertLyric(cleaned, decision.alert)
        }
    }

    private suspend fun offlineConvertLyric(cleaned: String, alert: String): LyricConvertResult {
        val (polite, note) = KoreanGrammarEngine.convertEndingToPoliteOffline(cleaned)
        val mlKitMeaning = offlineTranslator?.translateOffline(cleaned, enToKo = false)
        val dictGloss = KoreanGrammarEngine.tokenizeKoreanWords(cleaned)
            .mapNotNull { w -> OfflineDictionary.lookupByKorean(w)?.let { "${it.korean}: ${it.english}" } }
            .distinct()
            .take(4)
            .joinToString(" • ")
        return LyricConvertResult(
            originalLine = cleaned,
            politeEveryday = polite,
            englishMeaning = mlKitMeaning?.takeIf { it.isNotBlank() } ?: dictGloss.ifBlank { "Tap any Korean word for offline dictionary gloss." },
            explanation = note,
            source = if (!mlKitMeaning.isNullOrBlank()) GradingSource.MLKIT_OFFLINE else GradingSource.LOCAL_OFFLINE,
            alertMessage = alert
        )
    }

    /**
     * Optional hybrid key-line extractor and slang explainer for imported song lyrics.
     */
    suspend fun analyzeSongLines(
        trackTitle: String,
        lyricsSample: String,
        apiKey: String,
        mode: GradingMode,
        model: String = UserSettings.DEFAULT_GEMINI_MODEL
    ): SongAiAnalysisResult = withContext(Dispatchers.IO) {
        val sourceText = lyricsSample.trim().ifBlank { trackTitle.trim() }.take(1200)
        if (sourceText.isEmpty()) return@withContext SongAiAnalysisResult()

        val (cacheKey, inputHash) = buildCacheKey("song_analyze", "ko", "en", "neutral", sourceText)
        aiCacheDao.getByKey(cacheKey)?.let { cached ->
            aiCacheDao.incrementHit(cacheKey)
            val parsed = runCatching { songAnalysisAdapter.fromJson(cached.responseJson) }.getOrNull()
            if (parsed != null) return@withContext parsed.copy(source = GradingSource.CACHE, alertMessage = null)
        }

        when (val decision = decideRoute(apiKey, mode)) {
            is RouteDecision.UseOnline -> {
                val prompt = """
                    You are a Korean tutor helping a learner study a song they imported locally.
                    Title: "$trackTitle"
                    Lyrics excerpt: "$sourceText"
                    Respond ONLY with valid JSON:
                    {
                      "summary": "1-2 sentence theme summary for a learner",
                      "keyExpressions": ["Korean phrase = English meaning", "... up to 5"],
                      "slangNotes": "brief note on contractions, dropped particles, or poetic wording"
                    }
                """.trimIndent()
                when (val call = callGeminiJson(apiKey, model, prompt)) {
                    is GeminiCallOutcome.Success -> {
                        val parsed = runCatching { songAnalysisAdapter.fromJson(stripJsonFences(call.text)) }.getOrNull()
                        if (parsed != null && parsed.summary.isNotBlank()) {
                            val toSave = parsed.copy(source = GradingSource.GEMINI_ONLINE, alertMessage = null)
                            aiCacheDao.upsert(
                                AiCacheEntity(
                                    cacheKey = cacheKey,
                                    mode = "song_analyze",
                                    sourceLang = "ko",
                                    targetLang = "en",
                                    formality = "neutral",
                                    inputHash = inputHash,
                                    responseJson = songAnalysisAdapter.toJson(toSave),
                                    provider = model
                                )
                            )
                            return@withContext toSave
                        }
                        offlineAnalyzeSong(sourceText, "Gemini returned unexpected JSON — using offline engine.")
                    }
                    is GeminiCallOutcome.Failure -> offlineAnalyzeSong(sourceText, call.toUserAlert())
                }
            }
            is RouteDecision.UseOffline -> offlineAnalyzeSong(sourceText, decision.alert)
        }
    }

    private fun offlineAnalyzeSong(sourceText: String, alert: String): SongAiAnalysisResult {
        val foundWords = KoreanGrammarEngine.tokenizeKoreanWords(sourceText)
            .mapNotNull { w -> OfflineDictionary.lookupByKorean(w)?.let { "${it.korean} = ${it.english}" } }
            .distinct()
            .take(5)
        return SongAiAnalysisResult(
            summary = "Offline mode active — use Import .lrc / Lyricsfile YAML or Tap-to-Sync to time your own lyrics.",
            keyExpressions = foundWords,
            slangNotes = "Tap any Korean word in the synced lyric list for instant offline dictionary glosses and verb conjugations.",
            source = GradingSource.LOCAL_OFFLINE,
            alertMessage = alert
        )
    }

    /**
     * Hybrid nuance explainer for a Korean drama dialogue line (cached in Room).
     */
    suspend fun analyzeDramaNuance(
        line: String,
        contextLines: String,
        apiKey: String,
        mode: GradingMode,
        model: String = UserSettings.DEFAULT_GEMINI_MODEL
    ): DramaNuanceResult = withContext(Dispatchers.IO) {
        val cleaned = line.trim()
        if (cleaned.isEmpty()) return@withContext DramaNuanceResult()

        val speechTag = KoreanGrammarEngine.detectSpeechLevel(cleaned)
        val (cacheKey, inputHash) = buildCacheKey("drama_nuance", "ko", "en", speechTag.name.lowercase(), cleaned)
        aiCacheDao.getByKey(cacheKey)?.let { cached ->
            aiCacheDao.incrementHit(cacheKey)
            val parsed = runCatching { dramaNuanceAdapter.fromJson(cached.responseJson) }.getOrNull()
            if (parsed != null) return@withContext parsed.copy(source = GradingSource.CACHE, alertMessage = null)
        }

        when (val decision = decideRoute(apiKey, mode)) {
            is RouteDecision.UseOnline -> {
                val prompt = """
                    Analyze this Korean drama dialogue line for an intermediate learner.
                    Line: "$cleaned"
                    Surrounding snippet: "${contextLines.take(500)}"
                    Respond ONLY with valid JSON:
                    {
                      "line": "$cleaned",
                      "speechLevel": "Banmal / Polite (-요) / Formal (-ㅂ니다)",
                      "impliedEmotion": "short description of tone or emotion",
                      "grammarAndSlangNote": "explain honorifics, contractions, or slang concisely",
                      "literalGloss": "natural English meaning"
                    }
                """.trimIndent()
                when (val call = callGeminiJson(apiKey, model, prompt)) {
                    is GeminiCallOutcome.Success -> {
                        val parsed = runCatching { dramaNuanceAdapter.fromJson(stripJsonFences(call.text)) }.getOrNull()
                        if (parsed != null && parsed.impliedEmotion.isNotBlank()) {
                            val toSave = parsed.copy(source = GradingSource.GEMINI_ONLINE, alertMessage = null)
                            aiCacheDao.upsert(
                                AiCacheEntity(
                                    cacheKey = cacheKey,
                                    mode = "drama_nuance",
                                    sourceLang = "ko",
                                    targetLang = "en",
                                    formality = speechTag.name.lowercase(),
                                    inputHash = inputHash,
                                    responseJson = dramaNuanceAdapter.toJson(toSave),
                                    provider = model
                                )
                            )
                            return@withContext toSave
                        }
                        offlineDramaNuance(cleaned, decisionAlert = "Gemini returned unexpected JSON — using offline engine.")
                    }
                    is GeminiCallOutcome.Failure -> offlineDramaNuance(cleaned, decisionAlert = call.toUserAlert())
                }
            }
            is RouteDecision.UseOffline -> offlineDramaNuance(cleaned, decisionAlert = decision.alert)
        }
    }

    /** Optional AI generator for 1-2 contextual grammar/idiom questions from a song's primary lyric layer. */
    suspend fun generateSongContextQuestion(
        trackTitle: String,
        lyricsSample: String,
        apiKey: String,
        mode: GradingMode,
        model: String = UserSettings.DEFAULT_GEMINI_MODEL
    ): Pair<SongChallengeItem?, String?> = withContext(Dispatchers.IO) {
        val sample = lyricsSample.trim().take(900)
        if (sample.isBlank()) return@withContext null to null
        val decision = decideRoute(apiKey, mode)
        if (decision is RouteDecision.UseOffline) {
            return@withContext null to null
        }
        val prompt = """
            Create 1 short multiple-choice Korean grammar or idiom comprehension question based on these song lyrics.
            Song title: "$trackTitle"
            Lyrics: "$sample"
            Respond ONLY with valid JSON:
            {
              "prompt": "short English question about a Korean ending, idiom, or nuance in one line",
              "targetLine": "exact Korean line referenced",
              "options": ["option A", "option B", "option C", "option D"],
              "correctIndex": 0,
              "explanation": "1 concise teaching sentence"
            }
        """.trimIndent()
        when (val call = callGeminiJson(apiKey, model, prompt)) {
            is GeminiCallOutcome.Success -> {
                val parsed = runCatching {
                    val obj = JSONObject(stripJsonFences(call.text))
                    val optsJson = obj.getJSONArray("options")
                    val opts = (0 until optsJson.length()).map { optsJson.getString(it) }
                    if (opts.size >= 2) {
                        SongChallengeItem(
                            id = "ai_${sample.hashCode()}",
                            lineKey = obj.optString("targetLine", trackTitle),
                            type = SongChallengeType.AI_CONTEXT,
                            prompt = obj.getString("prompt"),
                            displayKorean = obj.optString("targetLine", ""),
                            options = opts,
                            correctOptionIndex = obj.optInt("correctIndex", 0).coerceIn(0, opts.lastIndex),
                            correctAnswerText = opts[obj.optInt("correctIndex", 0).coerceIn(0, opts.lastIndex)],
                            explanation = obj.optString("explanation", ""),
                            isAiGenerated = true
                        )
                    } else null
                }.getOrNull()
                parsed to if (parsed == null) "AI question response could not be parsed." else null
            }
            is GeminiCallOutcome.Failure -> null to call.toUserAlert()
        }
    }

    private suspend fun offlineDramaNuance(cleaned: String, decisionAlert: String): DramaNuanceResult {
        val tag = KoreanGrammarEngine.detectSpeechLevel(cleaned)
        val mlKit = offlineTranslator?.translateOffline(cleaned, enToKo = false)
        val glosses = KoreanGrammarEngine.tokenizeKoreanWords(cleaned)
            .mapNotNull { w -> OfflineDictionary.lookupByKorean(w)?.let { "${it.korean}: ${it.english}" } }
            .distinct()
            .take(5)
            .joinToString(" • ")
        return DramaNuanceResult(
            line = cleaned,
            speechLevel = "${tag.label} (${tag.endingHint})",
            impliedEmotion = when (tag) {
                KoreanGrammarEngine.SpeechLevelTag.BANMAL -> "Direct, close, angry, or speaking to someone younger/close."
                KoreanGrammarEngine.SpeechLevelTag.POLITE -> "Respectful everyday conversation with strangers or coworkers."
                KoreanGrammarEngine.SpeechLevelTag.FORMAL -> "Very respectful, dramatic, workplace, or public tone."
                KoreanGrammarEngine.SpeechLevelTag.PLAIN -> "Internal monologue, narration, or exclamation."
                KoreanGrammarEngine.SpeechLevelTag.NEUTRAL -> "Short phrase or fragment — check context tone."
            },
            grammarAndSlangNote = glosses.ifBlank { "Tap individual Korean words to inspect offline dictionary entries." },
            literalGloss = mlKit?.takeIf { it.isNotBlank() } ?: "Add a Gemini API key in Settings for AI drama slang & subtext analysis.",
            source = if (!mlKit.isNullOrBlank()) GradingSource.MLKIT_OFFLINE else GradingSource.LOCAL_OFFLINE,
            alertMessage = decisionAlert
        )
    }

    /**
     * Generates a Korean-learning twist story using the user's configured live Gemini model.
     * Falls back seamlessly to [StoryEngine.buildOfflineTwistStory] when offline or missing key.
     * Returns `(story, optionalAlertMessage)`.
     */
    suspend fun generateTwistStory(
        topic: String,
        difficulty: String,
        apiKey: String,
        mode: GradingMode,
        model: String = UserSettings.DEFAULT_GEMINI_MODEL
    ): Pair<StoryEntity, String?> = withContext(Dispatchers.IO) {
        val chosenTopic = topic.trim().ifBlank { StoryEngine.TOPICS.random() }
        val chosenDiff = difficulty.trim().ifBlank { StoryEngine.DIFFICULTIES.first() }
        val fallback = StoryEngine.buildOfflineTwistStory(topic = chosenTopic, difficulty = chosenDiff)

        when (val decision = decideRoute(apiKey, mode)) {
            is RouteDecision.UseOffline -> return@withContext fallback to decision.alert
            is RouteDecision.UseOnline -> {
                val prompt = """
                    Write a short Korean-learning mystery/drama story with an explicit plot twist.
                    Topic: "$chosenTopic"
                    Difficulty: "$chosenDiff"
                    Respond ONLY with valid JSON:
                    {
                      "title": "English title",
                      "koreanTitle": "Korean title",
                      "summary": "1-2 sentence English premise",
                      "characters": [
                        {"nameKo": "민지", "nameEn": "Minji", "role": "short role", "action": "short action"}
                      ],
                      "scenes": [
                        {"index": 1, "heading": "Scene heading", "koreanText": "1-2 Korean sentences", "englishText": "English translation", "isTwistScene": false}
                      ],
                      "twistMoment": "Exact description of the twist reveal and which scene reveals it",
                      "twistSceneIndex": 4,
                      "twistCulprit": "NameKo (NameEn)",
                      "twistMotive": "Clear reason why the culprit caused the twist",
                      "vocab": [
                        {"korean": "단어", "english": "meaning", "grammarNote": "short note"}
                      ]
                    }
                    Include 4-5 characters, 5 scenes (exactly one scene with isTwistScene: true), and 10-12 vocab items.
                """.trimIndent()
                when (val call = callGeminiJson(apiKey, model, prompt)) {
                    is GeminiCallOutcome.Success -> {
                        val parsed = runCatching {
                            val obj = JSONObject(stripJsonFences(call.text))
                            val chars = mutableListOf<StoryCharacter>()
                            val cArr = obj.optJSONArray("characters")
                            if (cArr != null) {
                                for (i in 0 until cArr.length()) {
                                    val c = cArr.getJSONObject(i)
                                    chars.add(
                                        StoryCharacter(
                                            nameKo = c.optString("nameKo", ""),
                                            nameEn = c.optString("nameEn", ""),
                                            role = c.optString("role", ""),
                                            action = c.optString("action", "")
                                        )
                                    )
                                }
                            }
                            val scenes = mutableListOf<StoryScene>()
                            val sArr = obj.optJSONArray("scenes")
                            if (sArr != null) {
                                for (i in 0 until sArr.length()) {
                                    val s = sArr.getJSONObject(i)
                                    scenes.add(
                                        StoryScene(
                                            index = s.optInt("index", i + 1),
                                            heading = s.optString("heading", "Scene ${i + 1}"),
                                            koreanText = s.optString("koreanText", ""),
                                            englishText = s.optString("englishText", ""),
                                            isTwistScene = s.optBoolean("isTwistScene", false)
                                        )
                                    )
                                }
                            }
                            val vocab = mutableListOf<StoryVocabItem>()
                            val vArr = obj.optJSONArray("vocab")
                            if (vArr != null) {
                                for (i in 0 until vArr.length()) {
                                    val v = vArr.getJSONObject(i)
                                    vocab.add(
                                        StoryVocabItem(
                                            korean = v.optString("korean", ""),
                                            english = v.optString("english", ""),
                                            grammarNote = v.optString("grammarNote", "")
                                        )
                                    )
                                }
                            }
                            val title = obj.optString("title", fallback.title).ifBlank { fallback.title }
                            if (scenes.isEmpty() || chars.isEmpty()) null
                            else {
                                val twistIdx = obj.optInt(
                                    "twistSceneIndex",
                                    scenes.firstOrNull { it.isTwistScene }?.index ?: scenes.last().index
                                )
                                StoryEntity(
                                    id = "story_${System.currentTimeMillis().toString(36)}",
                                    title = title,
                                    koreanTitle = obj.optString("koreanTitle", fallback.koreanTitle),
                                    topic = chosenTopic,
                                    difficulty = chosenDiff,
                                    summary = obj.optString("summary", fallback.summary),
                                    fullKoreanText = scenes.joinToString("\n\n") { it.koreanText },
                                    fullEnglishText = scenes.joinToString("\n\n") { it.englishText },
                                    charactersJson = StoryEngine.encodeCharacters(chars),
                                    scenesJson = StoryEngine.encodeScenes(scenes),
                                    twistMoment = obj.optString("twistMoment", "Revealed in Scene $twistIdx"),
                                    twistSceneIndex = twistIdx,
                                    twistCulprit = obj.optString("twistCulprit", chars.last().displayName),
                                    twistMotive = obj.optString("twistMotive", ""),
                                    vocabJson = StoryEngine.encodeVocab(vocab),
                                    source = "gemini",
                                    createdAtMs = System.currentTimeMillis()
                                )
                            }
                        }.getOrNull()
                        if (parsed != null) parsed to null
                        else fallback to "Gemini story JSON could not be parsed — created an offline twist story instead."
                    }
                    is GeminiCallOutcome.Failure -> fallback to call.toUserAlert()
                }
            }
        }
    }

    /**
     * Generates a chunk of up to [count] multiple-choice questions for a saved [StoryEntity]
     * from Gemini. Always returns a list (empty if offline/failed) so [StoryEngine.buildHundredQuestionBank]
     * deterministically fills the bank to EXACTLY 100 distinct questions.
     */
    suspend fun generateStoryQuizChunk(
        story: StoryEntity,
        batchIndex: Int,
        count: Int = 25,
        apiKey: String,
        mode: GradingMode,
        model: String = UserSettings.DEFAULT_GEMINI_MODEL
    ): List<DraftQuizQuestion> = withContext(Dispatchers.IO) {
        if (decideRoute(apiKey, mode) !is RouteDecision.UseOnline) return@withContext emptyList()
        val prompt = """
            Generate $count DISTINCT multiple-choice questions (batch #${batchIndex + 1}) for this Korean story.
            Balance evenly across categories: CHARACTERS, TOPIC, TWIST_LOCATION, TWIST_CULPRIT, KOREAN_VOCAB.
            Title: "${story.title}" (${story.koreanTitle})
            Summary: "${story.summary}"
            Characters JSON: ${story.charactersJson.take(900)}
            Twist Scene #: ${story.twistSceneIndex} — ${story.twistMoment}
            Twist Culprit: ${story.twistCulprit} | Motive: ${story.twistMotive}
            Vocab JSON: ${story.vocabJson.take(900)}
            Respond ONLY with valid JSON:
            {
              "questions": [
                {
                  "category": "CHARACTERS",
                  "prompt": "unique question text",
                  "koreanFocus": "optional Hangul focus",
                  "options": ["opt1", "opt2", "opt3", "opt4"],
                  "correctOptionIndex": 0,
                  "explanation": "1 short explanation sentence"
                }
              ]
            }
        """.trimIndent()
        when (val call = callGeminiJson(apiKey, model, prompt)) {
            is GeminiCallOutcome.Success -> runCatching {
                val root = JSONObject(stripJsonFences(call.text))
                val arr = root.optJSONArray("questions") ?: return@runCatching emptyList()
                val out = mutableListOf<DraftQuizQuestion>()
                for (i in 0 until arr.length()) {
                    val q = arr.getJSONObject(i)
                    val optArr = q.optJSONArray("options") ?: continue
                    val opts = (0 until optArr.length()).map { optArr.optString(it, "") }.filter { it.isNotBlank() }
                    if (opts.size >= 2) {
                        out.add(
                            DraftQuizQuestion(
                                category = q.optString("category", "TOPIC"),
                                prompt = q.optString("prompt", ""),
                                koreanFocus = q.optString("koreanFocus", ""),
                                options = opts,
                                correctOptionIndex = q.optInt("correctOptionIndex", 0).coerceIn(0, opts.lastIndex),
                                explanation = q.optString("explanation", "")
                            )
                        )
                    }
                }
                out
            }.getOrDefault(emptyList())
            is GeminiCallOutcome.Failure -> emptyList()
        }
    }

    // ------------------------------------------------------------------
    // Internal Offline Fallback Engines
    // ------------------------------------------------------------------

    fun offlineTranslate(input: String, enToKo: Boolean, alert: String): TranslationResult {
        val lower = input.lowercase()
        val match = CurriculumRepository.offlineDictionary.maxByOrNull { entry ->
            var score = 0
            if (enToKo) {
                if (entry.english.lowercase() == lower) score += 100
                entry.keywords.forEach { kw -> if (lower.contains(kw)) score += 12 }
                score += (tokenOverlap(lower, entry.english.lowercase()) * 40).toInt()
            } else {
                if (entry.korean == input || entry.polite == input || entry.casual == input) score += 100
                entry.keywords.forEach { kw -> if (input.contains(kw)) score += 15 }
                score += (jamoSimilarity(input, entry.polite) * 45).toInt()
            }
            score
        }

        val hasDecentMatch = match != null && (
            (enToKo && (match.keywords.any { lower.contains(it) } || tokenOverlap(lower, match.english.lowercase()) > 0.25)) ||
                (!enToKo && (match.keywords.any { input.contains(it) } || jamoSimilarity(input, match.polite) > 0.45))
            )

        val matchDictWord = OfflineDictionary.entries.firstOrNull { entry ->
            if (enToKo) entry.english.lowercase().contains(lower)
            else entry.korean == input || KoreanGrammarEngine.guessStemCandidates(input).contains(entry.korean)
        }

        return if (hasDecentMatch && match != null) {
            TranslationResult(
                sourceText = input,
                translatedText = if (enToKo) match.polite else match.english,
                romanization = match.romanization,
                literalBreakdown = match.breakdown,
                particleNotes = "Matched via local HanFlow phrasebook.",
                formalityNote = "Polite (-요) standard. See Speak Studio for casual & formal forms.",
                source = GradingSource.LOCAL_OFFLINE,
                alertMessage = alert
            )
        } else if (matchDictWord != null) {
            val conj = if (matchDictWord.isVerb) KoreanGrammarEngine.conjugate(matchDictWord.korean) else null
            TranslationResult(
                sourceText = input,
                translatedText = if (enToKo) (conj?.polite ?: matchDictWord.korean) else matchDictWord.english,
                romanization = matchDictWord.romanization,
                literalBreakdown = if (matchDictWord.exampleKo.isNotBlank()) "Ex: ${matchDictWord.exampleKo} — ${matchDictWord.exampleEn}" else "Category: ${matchDictWord.category}",
                particleNotes = conj?.let { "Casual: ${it.casual} | Polite: ${it.polite} | Formal: ${it.formal} | Request: ${it.imperativePolite}" } ?: "Noun/Expression in local dictionary.",
                formalityNote = "Matched offline dictionary (0 tokens).",
                source = GradingSource.LOCAL_OFFLINE,
                alertMessage = alert
            )
        } else {
            val jamoCount = HangulComposer.decomposeToJamo(input).size
            TranslationResult(
                sourceText = input,
                translatedText = if (enToKo) "No exact offline match — download the ML Kit pack in Settings for full sentences!" else "No exact offline match yet ($jamoCount Jamo detected)",
                romanization = "",
                literalBreakdown = if (!enToKo) "Decomposed Jamo: ${HangulComposer.decomposeToJamo(input).take(16).joinToString(" ")}" else "Download ML Kit EN↔KO offline pack for free-form offline translation.",
                particleNotes = "Tip: search the built-in Offline Dictionary inside Translator too.",
                formalityNote = "Offline fallback active",
                source = GradingSource.LOCAL_OFFLINE,
                alertMessage = alert
            )
        }
    }

    fun offlineSpeakExpression(input: String, alert: String): SpeakExpressionResult {
        val lower = input.lowercase()
        val match = CurriculumRepository.offlineDictionary.maxByOrNull { entry ->
            var s = 0
            if (entry.english.lowercase() == lower || entry.polite == input) s += 100
            entry.keywords.forEach { kw -> if (lower.contains(kw)) s += 15 }
            s += (tokenOverlap(lower, entry.english.lowercase()) * 35).toInt()
            s
        }

        return if (match != null && (match.keywords.any { lower.contains(it) } || tokenOverlap(lower, match.english.lowercase()) > 0.2)) {
            SpeakExpressionResult(
                inputText = input,
                casual = match.casual,
                polite = match.polite,
                formal = match.formal,
                romanization = match.romanization,
                grammarBreakdown = match.breakdown,
                naturalTip = "Closest local phrase matched: \"${match.english}\".",
                source = GradingSource.LOCAL_OFFLINE,
                alertMessage = alert
            )
        } else {
            SpeakExpressionResult(
                inputText = input,
                casual = "한국어 연습 중이야",
                polite = "한국어 연습 중이에요",
                formal = "한국어를 연습하고 있습니다",
                romanization = "hangugeo yeonseup jungieyo",
                grammarBreakdown = "한국어 (Korean) + 연습 (practice) + 중이에요 (in the middle of).",
                naturalTip = "Try asking about coffee, water, weather, hungry, sorry, or help offline — or add a Gemini key for any thought.",
                source = GradingSource.LOCAL_OFFLINE,
                alertMessage = alert
            )
        }
    }

    fun offlineGradeReading(passage: ReadingPassage, userEnglish: String, alert: String): ReadingGradeResult {
        val lower = userEnglish.lowercase()
        val synonymGroups = mapOf(
            "cafe" to listOf("coffee shop", "cafes", "café", "coffeeshop"),
            "talk" to listOf("chat", "speak", "converse", "conversation"),
            "quiet" to listOf("quietly", "silent", "silently"),
            "created" to listOf("invented", "made", "built", "designed"),
            "fast" to listOf("quick", "quickly", "speedy"),
            "delicious" to listOf("tasty", "yummy", "good food"),
            "convenience store" to listOf("conv store", "mart", "corner store", "7-eleven", "cu", "gs25"),
            "kimbap" to listOf("gimbap", "rice roll"),
            "ramen" to listOf("ramyeon", "noodles"),
            "buy" to listOf("bought", "purchase", "purchased")
        )
        fun conceptMatches(concept: String): Boolean {
            val c = concept.lowercase()
            if (lower.contains(c)) return true
            val syns = synonymGroups[c].orEmpty()
            return syns.any { lower.contains(it) }
        }
        val hits = passage.keyConcepts.filter { conceptMatches(it) }
        val misses = passage.keyConcepts.filterNot { conceptMatches(it) }
        val rawRatio = if (passage.keyConcepts.isEmpty()) 0.0 else hits.size.toDouble() / passage.keyConcepts.size.toDouble()
        val score = (rawRatio * 130.0).toInt().coerceIn(if (userEnglish.split(" ").size >= 4) 20 else 5, 100)

        val feedback = when {
            score >= 80 -> "Strong comprehension! You captured the whole story's meaning accurately."
            score >= 55 -> "Good start — compare your answer with the model translation for a few missed details."
            else -> "Keep going! Tap the Korean words above to check offline dictionary glosses and try again."
        }
        return ReadingGradeResult(
            scorePercent = score,
            summaryFeedback = feedback,
            missedDetails = misses.take(4).map { "Mention: $it" },
            strengths = if (hits.isNotEmpty()) listOf("Caught key ideas: ${hits.take(5).joinToString(", ")}") else emptyList(),
            modelTranslation = passage.modelTranslation,
            source = GradingSource.LOCAL_OFFLINE,
            alertMessage = alert
        )
    }

    private suspend fun callGeminiJson(apiKey: String, model: String, prompt: String): GeminiCallOutcome {
        val cleanKey = SettingsRepository.normalizeApiKey(apiKey)
        val cleanModel = model.trim().removePrefix("models/").ifBlank { UserSettings.DEFAULT_GEMINI_MODEL }
        val startMs = System.currentTimeMillis()
        return try {
            val req = GeminiRequest(
                contents = listOf(GeminiContent(parts = listOf(GeminiPart(prompt))))
            )
            val response = geminiApi.generateContent(cleanModel, cleanKey, req)
            val latency = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
            if (response.isSuccessful) {
                val text = response.body()?.candidates?.firstOrNull()?.content?.parts?.firstOrNull()?.text
                if (!text.isNullOrBlank()) {
                    GeminiCallOutcome.Success(text, response.code(), latency, cleanModel)
                } else {
                    GeminiCallOutcome.Failure(response.code(), "Empty response body from Gemini.", cleanModel, false)
                }
            } else {
                val errMsg = parseErrorMessage(response.errorBody()?.string(), response.message())
                GeminiCallOutcome.Failure(
                    httpStatus = response.code(),
                    errorMessage = errMsg,
                    model = cleanModel,
                    isModelNotFound = response.code() == 404
                )
            }
        } catch (e: Exception) {
            GeminiCallOutcome.Failure(
                httpStatus = null,
                errorMessage = e.message ?: "Request failed",
                model = cleanModel,
                isModelNotFound = false
            )
        }
    }

    private fun parseErrorMessage(rawErrorJson: String?, fallback: String?): String {
        if (!rawErrorJson.isNullOrBlank()) {
            runCatching {
                val root = JSONObject(rawErrorJson)
                val errObj = root.optJSONObject("error")
                val msg = errObj?.optString("message").orEmpty()
                if (msg.isNotBlank()) return msg
            }
            return rawErrorJson.take(240)
        }
        return fallback?.takeIf { it.isNotBlank() } ?: "Unknown API error"
    }

    private fun stripJsonFences(raw: String): String {
        val trimmed = raw.trim()
        return trimmed
            .removePrefix("```json")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()
    }

    private fun normalizeKorean(text: String): String =
        text.replace(Regex("[^\\p{IsHangul}\\s]"), "").replace(Regex("\\s+"), " ").trim()

    private fun tokenOverlap(a: String, b: String): Double {
        val sa = a.split(Regex("\\W+")).filter { it.length > 1 }.toSet()
        val sb = b.split(Regex("\\W+")).filter { it.length > 1 }.toSet()
        if (sa.isEmpty() || sb.isEmpty()) return 0.0
        val inter = sa.intersect(sb).size.toDouble()
        return inter / max(sa.size, sb.size).toDouble()
    }

    fun jamoSimilarity(a: String, b: String): Double {
        if (a.isEmpty() && b.isEmpty()) return 1.0
        if (a.isEmpty() || b.isEmpty()) return 0.0
        val dist = levenshtein(a, b)
        return 1.0 - dist.toDouble() / max(a.length, b.length).toDouble()
    }

    private fun levenshtein(a: String, b: String): Int {
        val dp = IntArray(b.length + 1) { it }
        for (i in 1..a.length) {
            var prev = dp[0]
            dp[0] = i
            for (j in 1..b.length) {
                val temp = dp[j]
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                dp[j] = min(min(dp[j] + 1, dp[j - 1] + 1), prev + cost)
                prev = temp
            }
        }
        return dp[b.length]
    }

    companion object {
        private fun buildDefaultGeminiApi(moshi: Moshi): GeminiRestApi {
            // Intentionally no HTTP logging interceptor to guarantee API keys are never logged.
            val client = OkHttpClient.Builder()
                .connectTimeout(15, TimeUnit.SECONDS)
                .readTimeout(25, TimeUnit.SECONDS)
                .writeTimeout(15, TimeUnit.SECONDS)
                .build()
            return Retrofit.Builder()
                .baseUrl("https://generativelanguage.googleapis.com/")
                .client(client)
                .addConverterFactory(MoshiConverterFactory.create(moshi))
                .build()
                .create(GeminiRestApi::class.java)
        }
    }
}
