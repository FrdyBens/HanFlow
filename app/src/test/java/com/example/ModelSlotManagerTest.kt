package com.example

import com.example.data.db.ModelCatalogEntity
import com.example.engine.alignment.LocalModelManager
import com.example.engine.speech.ModelRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class ModelSlotManagerTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val builtinSlot = ModelCatalogEntity(
        id = "android_on_device",
        displayName = "Android On-Device STT",
        engineFamily = "android_on_device",
        role = "speech_asr",
        localPath = "",
        sizeBytes = 0L,
        estimatedPeakRamMb = 40,
        isCustom = false,
        isInstalled = true,
        isActive = false
    )

    private val whisperTiny = ModelCatalogEntity(
        id = "whisper_tiny_q5_1",
        displayName = "whisper.cpp tiny (q5_1)",
        engineFamily = "whisper_cpp",
        role = "speech_asr",
        localPath = "",
        sizeBytes = 0L,
        estimatedPeakRamMb = 270,
        isCustom = false,
        isInstalled = false,
        isActive = false
    )

    private val whisperBase = ModelCatalogEntity(
        id = "whisper_base_q5_1",
        displayName = "whisper.cpp base (q5_1)",
        engineFamily = "whisper_cpp",
        role = "speech_asr",
        localPath = "",
        sizeBytes = 0L,
        estimatedPeakRamMb = 388,
        isCustom = false,
        isInstalled = true,
        isActive = false
    )

    private val senseVoice = ModelCatalogEntity(
        id = "sherpa_sensevoice_int8",
        displayName = "sherpa-onnx SenseVoice (int8)",
        engineFamily = "sherpa_onnx",
        role = "speech_asr",
        localPath = "",
        sizeBytes = 0L,
        estimatedPeakRamMb = 730,
        isCustom = false,
        isInstalled = false,
        isActive = false
    )

    @Test
    fun activeModelSlotId_survivesRestartWhenFilesAreValid() {
        val entries = listOf(builtinSlot, whisperTiny, whisperBase, senseVoice)
        val restored = ModelRegistry.resolveActiveSlotOnRestore(
            persistedSlotId = "whisper_base_q5_1",
            entries = entries,
            isSlotFilesValid = { it.id == "whisper_base_q5_1" }
        )
        assertEquals("whisper_base_q5_1", restored)
    }

    @Test
    fun activeModelSlotId_fallsBackToBuiltinWhenFilesMissing() {
        val entries = listOf(builtinSlot, whisperTiny, whisperBase)
        val restored = ModelRegistry.resolveActiveSlotOnRestore(
            persistedSlotId = "whisper_base_q5_1",
            entries = entries,
            isSlotFilesValid = { false }
        )
        assertEquals(ModelRegistry.BUILTIN_SLOT_ID, restored)
    }

    @Test
    fun resolveTargetSlot_matchesExactSlotAndNeverDefaultsToCustom() {
        val entries = listOf(builtinSlot, whisperTiny, whisperBase, senseVoice)
        val matched = ModelRegistry.resolveTargetSlot("whisper_base_q5_1", entries)
        assertNotNull(matched)
        assertEquals("whisper_base_q5_1", matched!!.id)
        assertFalse(matched.isCustom)

        assertNull(ModelRegistry.resolveTargetSlot("does_not_exist", entries))
        assertNull(ModelRegistry.resolveTargetSlot("", entries))
    }

    @Test
    fun extensionValidation_enforcesSlotFamilyRulesAndCompoundTarBz2() {
        assertTrue(ModelRegistry.validateImportExtension("ggml-base-q5_1.bin", whisperBase).isCompatible)
        assertTrue(ModelRegistry.validateImportExtension("whisper-base.gguf", whisperBase).isCompatible)
        assertFalse(ModelRegistry.validateImportExtension("model.onnx", whisperBase).isCompatible)

        assertTrue(ModelRegistry.validateImportExtension("model.onnx", senseVoice).isCompatible)
        assertTrue(ModelRegistry.validateImportExtension("sensevoice.zip", senseVoice).isCompatible)
        assertTrue(ModelRegistry.validateImportExtension("sensevoice-int8.tar.bz2", senseVoice).isCompatible)
        assertEquals(".tar.bz2", ModelRegistry.extractExtension("sensevoice-int8.tar.bz2"))
        assertFalse(ModelRegistry.validateImportExtension("ggml-tiny.bin", senseVoice).isCompatible)
    }

    @Test
    fun nextCustomSlotId_allocatesSequentialUniqueIds() {
        assertEquals("custom_slot_1", ModelRegistry.nextCustomSlotId(listOf("android_on_device", "whisper_base_q5_1")))
        assertEquals("custom_slot_2", ModelRegistry.nextCustomSlotId(listOf("custom_slot_1")))
        assertEquals("custom_slot_2", ModelRegistry.nextCustomSlotId(listOf("custom_slot_1", "custom_slot_3")))
    }

    @Test
    fun compatibleReassignTargets_filtersByEngineFamilyAndExcludesBuiltinAndSelf() {
        val entries = listOf(builtinSlot, whisperTiny, whisperBase, senseVoice)
        val targets = ModelRegistry.compatibleReassignTargets(whisperBase, entries)
        assertEquals(listOf("whisper_tiny_q5_1"), targets.map { it.id })
    }

    @Test
    fun validateWhisperModelDir_acceptsBinAndGgufHeaders() {
        val dir = tempFolder.newFolder("whisper_test")
        val ggufFile = File(dir, "tiny.gguf")
        FileOutputStream(ggufFile).use { out ->
            out.write("GGUF".toByteArray(Charsets.ISO_8859_1))
            out.write(ByteArray(64) { 1 })
        }
        val res = LocalModelManager.validateWhisperModelDir(dir)
        assertTrue(res.isValid)
        assertEquals("gguf", res.formatTag)

        val badDir = tempFolder.newFolder("whisper_bad")
        val badFile = File(badDir, "fake.bin")
        FileOutputStream(badFile).use { it.write(ByteArray(64) { 0x41 }) }
        assertFalse(LocalModelManager.validateWhisperModelDir(badDir).isValid)
    }

    @Test
    fun extractZipSafely_extractsValidEntriesAndBlocksZipSlip() {
        val goodZip = tempFolder.newFile("good.zip")
        ZipOutputStream(FileOutputStream(goodZip)).use { zos ->
            zos.putNextEntry(ZipEntry("model.onnx"))
            zos.write(ByteArray(32) { 7 })
            zos.closeEntry()
            zos.putNextEntry(ZipEntry("tokens.txt"))
            zos.write("a 0\nb 1\n".toByteArray())
            zos.closeEntry()
        }
        val outDir = tempFolder.newFolder("out_good")
        val goodRes = LocalModelManager.extractZipSafely(goodZip, outDir)
        assertTrue(goodRes.isSuccess)
        assertTrue(LocalModelManager.validateOnnxModelDir(outDir, requiresTokensTxt = true).isValid)

        val evilZip = tempFolder.newFile("evil.zip")
        ZipOutputStream(FileOutputStream(evilZip)).use { zos ->
            zos.putNextEntry(ZipEntry("../escape.txt"))
            zos.write("nope".toByteArray())
            zos.closeEntry()
        }
        val evilOut = tempFolder.newFolder("out_evil")
        val evilRes = LocalModelManager.extractZipSafely(evilZip, evilOut)
        assertTrue(evilRes.isFailure)
    }
}
