package com.example

import com.example.engine.CoachMetricsInput
import com.example.engine.PrivacyGate
import com.example.engine.PrivacyGateViolationException
import com.example.engine.alignment.LocalModelManager
import com.example.engine.alignment.ModelCatalog
import com.example.engine.speech.LocalModelRamGate
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class PrivacyGateAndModelValidationTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun privacyGate_emitsStrictCompactMetricsJson_andDropsUnknownErrorTags() {
        val sanitized = PrivacyGate.sanitize(
            CoachMetricsInput(
                wordId = "obj_book",
                score = 72,
                errorTypes = listOf("wrong_particle", "user_email@example.com", "WORD_ORDER"),
                patternId = "tier_3_object_loc_verb",
                dramaClipsHeard = listOf("clip_ep1_003", "content://media/secret"),
                mode = "combinatorial"
            )
        )

        assertEquals(listOf("wrong_particle", "word_order"), sanitized.errorTypes)
        assertEquals(listOf("clip_ep1_003"), sanitized.dramaClipsHeard)
        assertTrue(sanitized.compactJson.contains("\"word_id\":\"obj_book\""))
        assertTrue(sanitized.compactJson.contains("\"score\":72"))
        assertFalse(sanitized.compactJson.contains("@"))
        assertFalse(sanitized.compactJson.contains("content://"))
    }

    @Test(expected = PrivacyGateViolationException::class)
    fun privacyGate_blocksRawHangulInWordId() {
        PrivacyGate.sanitize(
            CoachMetricsInput(
                wordId = "책을읽어요",
                score = 50,
                errorTypes = listOf("wrong_particle"),
                patternId = "tier_2_object_verb"
            )
        )
    }

    @Test(expected = PrivacyGateViolationException::class)
    fun privacyGate_assertCleanJsonBlocksForbiddenKeys() {
        PrivacyGate.assertCleanJson("{\"word_id\":\"obj_book\",\"rawText\":\"hello\"}")
    }

    @Test
    fun modelValidation_checksGgmlMagicHeader_andOnnxTokensTxt() {
        val validBin = tempFolder.newFile("whisper_base.bin")
        validBin.writeBytes("lmgg".toByteArray(Charsets.ISO_8859_1) + ByteArray(64))
        assertTrue(LocalModelManager.validateGgmlBinFile(validBin).isValid)

        val badBin = tempFolder.newFile("corrupt.bin")
        badBin.writeBytes("HTML<!DOCTYPE html>".toByteArray(Charsets.ISO_8859_1))
        assertFalse(LocalModelManager.validateGgmlBinFile(badBin).isValid)

        val onnxDirNoTokens = tempFolder.newFolder("sensevoice_missing_tokens")
        File(onnxDirNoTokens, "model.int8.onnx").writeBytes(ByteArray(32) { 1 })
        assertFalse(LocalModelManager.validateOnnxModelDir(onnxDirNoTokens, requiresTokensTxt = true).isValid)
        assertTrue(LocalModelManager.validateOnnxModelDir(onnxDirNoTokens, requiresTokensTxt = false).isValid)

        File(onnxDirNoTokens, "tokens.txt").writeText("<s> 0\n</s> 1\n")
        assertTrue(LocalModelManager.validateOnnxModelDir(onnxDirNoTokens, requiresTokensTxt = true).isValid)
    }

    @Test
    fun memoryBudget_warnsWhenAvailableRamIsTooLowForLargeCustomModel() {
        val tight = LocalModelManager.evaluateMemoryBudget(availMemMb = 900L, estimatedPeakRamMb = 1550)
        assertFalse(tight.isSafe)
        assertNotNull(tight.warningMessage)

        val comfortable = LocalModelManager.evaluateMemoryBudget(availMemMb = 2400L, estimatedPeakRamMb = 388)
        assertTrue(comfortable.isSafe)
        assertTrue(ModelCatalog.officialSpecs.any { it.id == "whisper_base_q5_1" })
        assertTrue(ModelCatalog.officialSpecs.any { it.id == "sherpa_sensevoice_int8" })
        assertTrue(ModelCatalog.officialSpecs.any { it.id == "silero_vad" })
    }

    @Test
    fun ramGate_releasesPreviousEngineBeforeActivatingNext() = runTest {
        val gate = LocalModelRamGate()
        val events = mutableListOf<String>()

        gate.acquire("whisper_base_q5_1", "speech_asr") { events.add("released_whisper") }
        assertEquals("whisper_base_q5_1", gate.currentActive()?.engineId)

        gate.acquire("sherpa_zipformer_ko_int8", "word_align") { events.add("released_sherpa") }
        assertEquals(listOf("released_whisper"), events)
        assertEquals("sherpa_zipformer_ko_int8", gate.currentActive()?.engineId)

        gate.releaseAll()
        assertEquals(listOf("released_whisper", "released_sherpa"), events)
        assertEquals(null, gate.currentActive())
    }
}
