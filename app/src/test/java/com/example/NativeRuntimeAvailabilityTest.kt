package com.example

import com.example.engine.alignment.WordSyncEngine
import com.example.engine.speech.NativeRuntimeAvailability
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NativeRuntimeAvailabilityTest {

    @Test
    fun whisperRequestRoutesToSherpaWhenWhisperMissingAndSherpaReady() {
        val resolved = NativeRuntimeAvailability.resolveAlignmentEngine(
            requested = WordSyncEngine.WHISPER_CPP,
            whisperNativeLoaded = false,
            sherpaNativeLoaded = true,
            sherpaModelReady = true
        )
        assertEquals(WordSyncEngine.SHERPA_ONNX, resolved.engine)
        assertTrue(resolved.didFallback)
        assertEquals(
            "Aligned with sherpa-onnx • whisper.cpp JNI not in APK",
            NativeRuntimeAvailability.formatFallbackBanner(resolved)
        )
    }

    @Test
    fun whisperRequestRoutesToTier1WhenNeitherOptionalEngineReady() {
        val resolved = NativeRuntimeAvailability.resolveAlignmentEngine(
            requested = WordSyncEngine.WHISPER_CPP,
            whisperNativeLoaded = false,
            sherpaNativeLoaded = true,
            sherpaModelReady = false
        )
        assertEquals(WordSyncEngine.ENERGY_LOCAL, resolved.engine)
        assertTrue(resolved.didFallback)
        assertEquals(
            "Aligned with Tier 1 (Energy + Syllables) • whisper.cpp JNI not in APK",
            NativeRuntimeAvailability.formatFallbackBanner(resolved)
        )
    }

    @Test
    fun sherpaRequestFallsBackToTier1WhenModelMissing() {
        val resolved = NativeRuntimeAvailability.resolveAlignmentEngine(
            requested = WordSyncEngine.SHERPA_ONNX,
            whisperNativeLoaded = false,
            sherpaNativeLoaded = true,
            sherpaModelReady = false
        )
        assertEquals(WordSyncEngine.ENERGY_LOCAL, resolved.engine)
        assertTrue(resolved.didFallback)
        assertEquals(
            "Aligned with Tier 1 (Energy + Syllables) • sherpa-onnx model bundle not installed",
            NativeRuntimeAvailability.formatFallbackBanner(resolved)
        )
    }

    @Test
    fun energyLocalNeverTriggersFallback() {
        val resolved = NativeRuntimeAvailability.resolveAlignmentEngine(
            requested = WordSyncEngine.ENERGY_LOCAL,
            whisperNativeLoaded = false,
            sherpaNativeLoaded = false,
            sherpaModelReady = false
        )
        assertEquals(WordSyncEngine.ENERGY_LOCAL, resolved.engine)
        assertFalse(resolved.didFallback)
        assertNull(NativeRuntimeAvailability.formatFallbackBanner(resolved))
    }

    @Test
    fun availableSelectableEnginesExcludesWhisperUntilBundled() {
        val withoutWhisper = WordSyncEngine.availableSelectableEngines(whisperNativeLoaded = false)
        assertEquals(listOf(WordSyncEngine.ENERGY_LOCAL, WordSyncEngine.SHERPA_ONNX), withoutWhisper)

        val withWhisper = WordSyncEngine.availableSelectableEngines(whisperNativeLoaded = true)
        assertEquals(
            listOf(WordSyncEngine.ENERGY_LOCAL, WordSyncEngine.SHERPA_ONNX, WordSyncEngine.WHISPER_CPP),
            withWhisper
        )
    }
}
