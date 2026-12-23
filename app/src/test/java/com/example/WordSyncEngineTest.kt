package com.example

import com.example.engine.alignment.LocalModelManager
import com.example.engine.alignment.LocalModelSlot
import com.example.engine.alignment.MemoryMonitor
import com.example.engine.alignment.WhisperCppConfig
import com.example.engine.alignment.WordSyncEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WordSyncEngineTest {

    @Test
    fun mapsAllFourEngineProvenanceTagsAndKeepsThreeSelectable() {
        assertEquals(3, WordSyncEngine.selectableEngines.size)
        assertEquals(WordSyncEngine.YAML_EXACT, WordSyncEngine.fromTag("YAML_EXACT"))
        assertEquals(WordSyncEngine.ENERGY_LOCAL, WordSyncEngine.fromTag("ENERGY_LOCAL"))
        assertEquals(WordSyncEngine.SHERPA_ONNX, WordSyncEngine.fromTag("SHERPA_ONNX"))
        assertEquals(WordSyncEngine.WHISPER_CPP, WordSyncEngine.fromTag("WHISPER_CPP"))
        assertEquals(WordSyncEngine.ENERGY_LOCAL, WordSyncEngine.fromTag("UNKNOWN_FALLBACK"))
    }

    @Test
    fun whisperConfigDisablesFlashAttentionOnArmCpuByDefault() {
        val cfg = WhisperCppConfig()
        assertFalse("Flash attention must be disabled (-nfa) on ARM CPU builds", cfg.flashAttention)
        assertEquals("ko", cfg.language)
    }

    @Test
    fun localModelSlotsAndMemoryFormatterReturnValidValues() {
        assertEquals(3, LocalModelSlot.entries.size)
        assertEquals("0 B", LocalModelManager.formatBytes(0L))
        assertEquals("1.0 KB", LocalModelManager.formatBytes(1024L))
        assertTrue(MemoryMonitor.currentAppRamMb() >= 0f)
    }
}
