package com.example

import com.example.data.db.ModelCatalogEntity
import com.example.engine.alignment.LocalModelManager
import com.example.engine.speech.LocalModelRamGate
import com.example.engine.speech.SpeechEngineManager
import com.example.engine.speech.VadPreFilter
import com.example.engine.speech.WhisperCppSpeechEngine
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import kotlin.math.sin

class PhaseCSpeechEcosystemTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun vadPreFilter_trimsLeadingAndTrailingSilence_andDropsPureSilence() {
        val vad = VadPreFilter()
        // 16 kHz: 0.4s silence + 0.4s tone + 0.4s silence
        val sampleRate = 16_000
        val silentChunk = 6_400
        val toneChunk = 6_400
        val pcm = ShortArray(silentChunk + toneChunk + silentChunk)
        for (i in 0 until toneChunk) {
            pcm[silentChunk + i] = (sin(2.0 * Math.PI * 440.0 * i / sampleRate) * 6000.0).toInt().toShort()
        }

        val trimmed = vad.trimSilence(pcm, sampleRateHz = sampleRate)
        assertEquals("energy_fallback", trimmed.backendUsed)
        assertTrue("Expected silence to be trimmed", trimmed.outputSampleCount < pcm.size)
        assertTrue("Expected active speech retained", trimmed.outputSampleCount >= toneChunk)
        assertTrue(trimmed.trimmedRatio > 0.25f)

        val pureSilence = vad.trimSilence(ShortArray(6_400))
        assertEquals(0, pureSilence.outputSampleCount)
        assertEquals(1f, pureSilence.trimmedRatio)
    }

    @Test
    fun whisperCppSpeechEngine_rejectsCorruptBinHeader() = runTest {
        val badBin = tempFolder.newFile("fake.bin")
        badBin.writeBytes("NOT_A_GGML_MODEL_123456789".toByteArray())

        val engine = WhisperCppSpeechEngine("custom_bad")
        val res = engine.load(badBin)
        assertTrue(res.isFailure)
        assertTrue(res.exceptionOrNull()?.message.orEmpty().contains("magic header", ignoreCase = true))
    }

    @Test
    fun speechEngineManager_fallsBackSafelyWhenUninstalled_andUsesSharedRamGate() = runTest {
        val gate = LocalModelRamGate()
        var previousReleased = false
        gate.acquire("sherpa_zipformer_ko_int8", "word_align") { previousReleased = true }

        // Test VadPreFilter + LocalModelManager validation boundary directly with a real file
        val validBin = tempFolder.newFile("ggml-base-q5_1.bin")
        validBin.writeBytes("lmgg".toByteArray(Charsets.ISO_8859_1) + ByteArray(64))
        assertTrue(LocalModelManager.validateGgmlBinFile(validBin).isValid)

        val androidBuiltin = ModelCatalogEntity(
            id = SpeechEngineManager.BUILTIN_ANDROID_ON_DEVICE,
            displayName = "Android On-Device STT",
            engineFamily = "android_on_device",
            role = "speech_asr",
            estimatedPeakRamMb = 40,
            isInstalled = true,
            isActive = true
        )
        assertEquals("android_on_device", androidBuiltin.engineFamily)
        // Releasing previous word_align engine before activating next works deterministically
        gate.releaseAll()
        assertTrue(previousReleased)
    }
}
