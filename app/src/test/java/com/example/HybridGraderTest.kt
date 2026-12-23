package com.example

import com.example.data.curriculum.CurriculumRepository
import com.example.data.db.AiCacheDao
import com.example.data.db.AiCacheEntity
import com.example.data.settings.GradingMode
import com.example.data.settings.SettingsRepository
import com.example.engine.ConnectivityChecker
import com.example.engine.GeminiCandidate
import com.example.engine.GeminiContent
import com.example.engine.GeminiModelDto
import com.example.engine.GeminiModelsListResponse
import com.example.engine.GeminiPart
import com.example.engine.GeminiRequest
import com.example.engine.GeminiResponse
import com.example.engine.GeminiRestApi
import com.example.engine.GradingAlerts
import com.example.engine.GradingSource
import com.example.engine.HybridGrader
import com.example.engine.QuizEngine
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runTest
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.Response

class HybridGraderTest {

    private class FakeCacheDao : AiCacheDao {
        private val map = linkedMapOf<String, AiCacheEntity>()
        private val flow = MutableStateFlow(0)

        override suspend fun getByKey(cacheKey: String): AiCacheEntity? = map[cacheKey]
        override suspend fun getAll(): List<AiCacheEntity> = map.values.toList()
        override suspend fun upsert(entry: AiCacheEntity) {
            map[entry.cacheKey] = entry
            flow.value = map.size
        }
        override suspend fun upsertAll(entries: List<AiCacheEntity>) {
            entries.forEach { map[it.cacheKey] = it }
            flow.value = map.size
        }
        override suspend fun incrementHit(cacheKey: String) {
            val existing = map[cacheKey] ?: return
            map[cacheKey] = existing.copy(hitCount = existing.hitCount + 1)
        }
        override fun observeCount(): Flow<Int> = flow
        override fun observeTotalHits(): Flow<Int> = flow.map { map.values.sumOf { it.hitCount } }
        override suspend fun clearAll() {
            map.clear()
            flow.value = 0
        }
    }

    private class FakeConnectivity(var online: Boolean) : ConnectivityChecker {
        override fun isOnline(): Boolean = online
    }

    private class FakeGeminiApi(
        var replyJson: String? = null,
        var errorCode: Int? = null,
        var errorBody: String? = null,
        var modelsResponse: List<GeminiModelDto> = emptyList()
    ) : GeminiRestApi {
        var callCount = 0
        var lastModelCalled: String = ""

        override suspend fun listModels(apiKey: String): Response<GeminiModelsListResponse> {
            return if (errorCode != null) {
                Response.error(errorCode!!, (errorBody ?: "error").toResponseBody(null))
            } else {
                Response.success(GeminiModelsListResponse(modelsResponse))
            }
        }

        override suspend fun generateContent(
            model: String,
            apiKey: String,
            body: GeminiRequest
        ): Response<GeminiResponse> {
            callCount++
            lastModelCalled = model
            if (errorCode != null) {
                return Response.error(errorCode!!, (errorBody ?: "error").toResponseBody(null))
            }
            val text = replyJson ?: return Response.error(500, "error".toResponseBody(null))
            return Response.success(
                GeminiResponse(listOf(GeminiCandidate(GeminiContent(listOf(GeminiPart(text))))))
            )
        }
    }

    @Test
    fun normalizeApiKeyStripsWhitespaceAndNewlines() {
        assertEquals("AIzaSecret123", SettingsRepository.normalizeApiKey("  AIzaSecret\n123\t "))
    }

    @Test
    fun fetchAvailableModelsFiltersStrictlyToGenerateContent() = runTest {
        val fakeApi = FakeGeminiApi(
            modelsResponse = listOf(
                GeminiModelDto(
                    name = "models/text-embedding-004",
                    displayName = "Embedding",
                    supportedGenerationMethods = listOf("embedContent")
                ),
                GeminiModelDto(
                    name = "models/gemini-2.5-pro",
                    displayName = "Gemini 2.5 Pro",
                    supportedGenerationMethods = listOf("generateContent", "countTokens")
                ),
                GeminiModelDto(
                    name = "models/gemini-2.5-flash",
                    displayName = "Gemini 2.5 Flash",
                    supportedGenerationMethods = listOf("generateContent")
                )
            )
        )
        val grader = HybridGrader(FakeCacheDao(), FakeConnectivity(online = true), geminiApi = fakeApi)
        val res = grader.fetchAvailableModels("  AIzaTestKey123 \n")
        assertTrue(res.isSuccess)
        val list = res.getOrThrow()
        assertEquals(2, list.size)
        assertEquals("gemini-2.5-flash", list.first().id)
        assertTrue(list.none { it.id.contains("embedding") })
    }

    @Test
    fun testApiKeyDetailedReportsExactHttp404AndErrorMessage() = runTest {
        val fakeApi = FakeGeminiApi(
            errorCode = 404,
            errorBody = """{"error":{"code":404,"message":"Model models/old-model is not found"}}"""
        )
        val grader = HybridGrader(FakeCacheDao(), FakeConnectivity(online = true), geminiApi = fakeApi)
        val outcome = grader.testApiKeyDetailed("AIzaKey", "old-model")
        assertFalse(outcome.success)
        assertTrue(outcome.isModelNotFound)
        assertEquals(404, outcome.httpStatus)
        assertTrue(outcome.message.contains("HTTP 404"))
        assertTrue(outcome.message.contains("is not found"))
    }

    @Test
    fun missingKeyTriggersOfflineFallbackAndAlert() = runTest {
        val grader = HybridGrader(FakeCacheDao(), FakeConnectivity(online = true), geminiApi = FakeGeminiApi())
        val result = grader.translate("thank you", enToKo = true, apiKey = "", mode = GradingMode.AUTO)
        assertEquals(GradingSource.LOCAL_OFFLINE, result.source)
        assertEquals(GradingAlerts.MISSING_KEY, result.alertMessage)
        assertTrue(result.translatedText.contains("고마") || result.translatedText.contains("감사"))
    }

    @Test
    fun offlineNetworkTriggersOfflineFallbackAndAlert() = runTest {
        val grader = HybridGrader(FakeCacheDao(), FakeConnectivity(online = false), geminiApi = FakeGeminiApi())
        val result = grader.translate("water please", enToKo = true, apiKey = "AIzaTestKey123", mode = GradingMode.AUTO)
        assertEquals(GradingSource.LOCAL_OFFLINE, result.source)
        assertEquals(GradingAlerts.OFFLINE, result.alertMessage)
    }

    @Test
    fun forcedOfflineModeAlwaysUsesLocalGrader() = runTest {
        val fakeApi = FakeGeminiApi()
        val grader = HybridGrader(FakeCacheDao(), FakeConnectivity(online = true), geminiApi = fakeApi)
        val result = grader.translate("hello", enToKo = true, apiKey = "AIzaTestKey123", mode = GradingMode.OFFLINE_ONLY)
        assertEquals(GradingSource.LOCAL_OFFLINE, result.source)
        assertEquals(GradingAlerts.FORCED_OFFLINE, result.alertMessage)
        assertEquals(0, fakeApi.callCount)
    }

    @Test
    fun repeatedQueryUsesRoomCacheWithZeroExtraApiCalls() = runTest {
        val fakeApi = FakeGeminiApi(
            replyJson = """{"sourceText":"Good morning","translatedText":"좋은 아침이에요","romanization":"joeun achimieyo","literalBreakdown":"좋은=good 아침=morning","particleNotes":"polite -이에요","formalityNote":"daily polite"}"""
        )
        val cache = FakeCacheDao()
        val grader = HybridGrader(cache, FakeConnectivity(online = true), geminiApi = fakeApi)

        val first = grader.translate("Good morning", enToKo = true, apiKey = "AIzaTestKey123", mode = GradingMode.AUTO, model = "gemini-2.5-flash")
        assertEquals(GradingSource.GEMINI_ONLINE, first.source)
        assertEquals("gemini-2.5-flash", fakeApi.lastModelCalled)
        assertEquals(1, fakeApi.callCount)

        val second = grader.translate("  good   morning ", enToKo = true, apiKey = "AIzaTestKey123", mode = GradingMode.AUTO, model = "gemini-2.5-flash")
        assertEquals(GradingSource.CACHE, second.source)
        assertEquals("좋은 아침이에요", second.translatedText)
        assertEquals(1, fakeApi.callCount)
    }

    @Test
    fun offlineReadingRubricScoresAccurately() = runTest {
        val grader = HybridGrader(FakeCacheDao(), FakeConnectivity(online = false), geminiApi = FakeGeminiApi())
        val cafe = CurriculumRepository.readingPassages.first()
        val res = grader.gradeReadingComprehension(
            cafe,
            "Korean people love cafes in Seoul and drink iced americano in the morning with friends to talk and study",
            apiKey = "",
            mode = GradingMode.OFFLINE_ONLY
        )
        assertTrue(res.scorePercent >= 70)
        assertEquals(GradingSource.LOCAL_OFFLINE, res.source)
    }

    @Test
    fun srsSchedulingExpandsOnPassAndResetsOnMiss() {
        val missed = QuizEngine.createOrResetMissedItem(
            existing = null,
            itemId = "v_a",
            prompt = "Vowel 아",
            targetKorean = "아",
            meaningEnglish = "ah",
            category = "quiz",
            hint = "Vertical + right tick",
            nowMs = 1_000L
        )
        assertEquals(0, missed.repetition)
        assertEquals(10L, missed.intervalMinutes)

        val rep1 = QuizEngine.scheduleReview(missed, passed = true, nowMs = 2_000L)
        assertEquals(1, rep1.repetition)
        assertEquals(24 * 60L, rep1.intervalMinutes)

        val rep2 = QuizEngine.scheduleReview(rep1, passed = true, nowMs = 3_000L)
        assertEquals(2, rep2.repetition)
        assertEquals(3 * 24 * 60L, rep2.intervalMinutes)

        val reset = QuizEngine.scheduleReview(rep2, passed = false, nowMs = 4_000L)
        assertEquals(0, reset.repetition)
        assertEquals(10L, reset.intervalMinutes)
        assertEquals(2, reset.lapses)
    }
}
