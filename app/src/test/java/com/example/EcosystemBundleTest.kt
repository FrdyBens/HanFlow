package com.example

import com.example.engine.KoreanAudioEngine
import com.example.engine.speech.ModelBundleManager
import com.example.engine.speech.ModelBundleManifest
import com.example.engine.speech.RuntimeCapabilityProbe
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.io.path.createTempDirectory

@RunWith(RobolectricTestRunner::class)
class EcosystemBundleTest {

    @Test
    fun manifestJsonRoundTripsAllFields() {
        val original = ModelBundleManifest(
            schemaVersion = 1,
            slotId = "sherpa_zipformer_ko_int8",
            engine = "sherpa_onnx",
            version = "2.0.4",
            displayName = "sherpa-onnx Zipformer Korean (int8)",
            expectedBytes = 123_456L,
            sha256 = "abcdef0123456789",
            minRamMb = 320,
            supportsStreaming = true,
            supportsAlignment = true,
            requiresTokensTxt = true
        )
        val parsed = ModelBundleManifest.fromJson(original.toJsonString()).getOrThrow()
        assertEquals(original.slotId, parsed.slotId)
        assertEquals(original.engine, parsed.engine)
        assertEquals(original.version, parsed.version)
        assertEquals(original.expectedBytes, parsed.expectedBytes)
        assertEquals(original.sha256, parsed.sha256)
        assertEquals(original.minRamMb, parsed.minRamMb)
        assertTrue(parsed.supportsStreaming)
        assertTrue(parsed.supportsAlignment)
        assertTrue(parsed.requiresTokensTxt)
    }

    @Test
    fun installZipBundleAtomicallyVerifiesCreatesMarkerAndDeletesStaging() {
        val root = createTempDirectory(prefix = "hanflow_eco_test_").toFile()
        try {
            val manifest = ModelBundleManifest(
                slotId = "sherpa_sensevoice_int8",
                engine = "sherpa_onnx",
                version = "2.0.4"
            )
            val stagingZip = File(ModelBundleManager.stagingDir(root), "pack.zip")
            createZip(
                stagingZip,
                mapOf(
                    "nested/manifest.json" to manifest.toJsonString().toByteArray(),
                    "nested/model.int8.onnx" to "ONNXWEIGHTS".toByteArray(),
                    "nested/tokens.txt" to "0 <blank>\n1 안\n".toByteArray()
                )
            )
            val sha = ModelBundleManager.computeSha256(stagingZip)

            // Auto-detect manifest before installing
            val peeked = ModelBundleManager.peekManifestFromZip(stagingZip)
            assertNotNull(peeked)
            assertEquals("sherpa_sensevoice_int8", peeked?.slotId)

            val res = ModelBundleManager.installZipBundleAtomically(
                ecosystemRoot = root,
                stagingArchive = stagingZip,
                targetSlotId = "sherpa_sensevoice_int8",
                expectedSha256 = sha,
                expectedBytes = stagingZip.length(),
                keepArchive = false
            ) { dir, _ ->
                val sv = ModelBundleManager.findSenseVoiceFiles(dir)
                if (sv != null) Result.success(sv.model.length() + sv.tokens.length())
                else Result.failure(IllegalStateException("Missing SenseVoice files"))
            }

            assertTrue(res.isSuccess)
            val outcome = res.getOrThrow()
            assertTrue(outcome.stagingDeleted)
            assertFalse(stagingZip.exists())
            assertTrue(ModelBundleManager.isSlotVerified(outcome.modelDir))
            assertTrue(File(outcome.modelDir, "model.int8.onnx").exists())
            assertTrue(File(outcome.modelDir, "tokens.txt").exists())
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun installZipBundleRejectsBadSha256AndKeepArchiveRetainsZip() {
        val root = createTempDirectory(prefix = "hanflow_eco_sha_").toFile()
        try {
            val stagingZip = File(ModelBundleManager.stagingDir(root), "bad.zip")
            createZip(
                stagingZip,
                mapOf(
                    "encoder.int8.onnx" to "E".toByteArray(),
                    "decoder.int8.onnx" to "D".toByteArray(),
                    "joiner.int8.onnx" to "J".toByteArray(),
                    "tokens.txt" to "0 <blank>\n".toByteArray()
                )
            )

            val badRes = ModelBundleManager.installZipBundleAtomically(
                ecosystemRoot = root,
                stagingArchive = stagingZip,
                targetSlotId = "sherpa_zipformer_ko_int8",
                expectedSha256 = "0000000000000000000000000000000000000000000000000000000000000000",
                keepArchive = false
            ) { _, _ -> Result.success(4L) }
            assertTrue(badRes.isFailure)
            assertFalse(ModelBundleManager.isSlotVerified(ModelBundleManager.slotDir(root, "sherpa_zipformer_ko_int8")))

            val goodRes = ModelBundleManager.installZipBundleAtomically(
                ecosystemRoot = root,
                stagingArchive = stagingZip,
                targetSlotId = "sherpa_zipformer_ko_int8",
                expectedSha256 = ModelBundleManager.computeSha256(stagingZip),
                keepArchive = true
            ) { dir, _ ->
                val tr = ModelBundleManager.findTransducerFiles(dir)
                if (tr != null) Result.success(tr.encoder.length() + tr.decoder.length() + tr.joiner.length() + tr.tokens.length())
                else Result.failure(IllegalStateException("Missing transducer files"))
            }
            assertTrue(goodRes.isSuccess)
            assertFalse(goodRes.getOrThrow().stagingDeleted)
            val savedArchive = File(
                ModelBundleManager.archivesDir(root),
                ModelBundleManager.canonicalBundleFileName("sherpa_zipformer_ko_int8")
            )
            assertTrue(savedArchive.exists())
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun installZipBundleBlocksZipSlipTraversal() {
        val root = createTempDirectory(prefix = "hanflow_eco_slip_").toFile()
        try {
            val stagingZip = File(ModelBundleManager.stagingDir(root), "evil.zip")
            createZip(
                stagingZip,
                mapOf("../escaped.txt" to "nope".toByteArray())
            )
            val res = ModelBundleManager.installZipBundleAtomically(
                ecosystemRoot = root,
                stagingArchive = stagingZip,
                targetSlotId = "sherpa_sensevoice_int8",
                keepArchive = false
            ) { _, _ -> Result.success(4L) }
            assertTrue(res.isFailure)
            assertFalse(File(root, "escaped.txt").exists())
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun speechError13MapsToFriendlyOfflinePackRecoveryMessage() {
        val (msg, missingPack) = KoreanAudioEngine.mapSpeechError(errorCode = 13, languageTag = "ko-KR")
        assertTrue(missingPack)
        assertFalse(msg.contains("error (13)", ignoreCase = true))
        assertTrue(msg.contains("offline", ignoreCase = true))
        assertTrue(msg.contains("sherpa-onnx", ignoreCase = true))
    }

    @Test
    fun customSlotDeduplicationMatchesBySha256AndSize() {
        val existing = listOf(
            com.example.data.db.ModelCatalogEntity(
                id = "android_on_device",
                displayName = "Built-in",
                engineFamily = "android_on_device",
                role = "speech_asr",
                localPath = "",
                sizeBytes = 0L,
                estimatedPeakRamMb = 40,
                isCustom = false,
                isInstalled = true,
                isActive = true
            ),
            com.example.data.db.ModelCatalogEntity(
                id = "custom_slot_1",
                displayName = "My Model",
                engineFamily = "whisper_cpp",
                role = "speech_asr",
                localPath = "/tmp/m",
                sizeBytes = 42_000L,
                estimatedPeakRamMb = 300,
                isCustom = true,
                isInstalled = true,
                isActive = false
            )
        )
        val byHash = com.example.engine.speech.ModelRegistry.findDuplicateEntry(
            entries = existing,
            sizeBytes = 99_999L,
            sha256 = "abc123",
            sha256Provider = { if (it.id == "custom_slot_1") "ABC123" else null }
        )
        assertEquals("custom_slot_1", byHash?.id)

        val bySize = com.example.engine.speech.ModelRegistry.findDuplicateEntry(
            entries = existing,
            sizeBytes = 42_000L,
            sha256 = null,
            sha256Provider = { null }
        )
        assertEquals("custom_slot_1", bySize?.id)
    }

    @Test
    fun energyLocalIsAlwaysReadyAndCanonicalBundleNamesAreAtomic() {
        assertTrue(RuntimeCapabilityProbe.energyLocalStatus.loadedOk)
        assertTrue(RuntimeCapabilityProbe.energyLocalStatus.bundledInApk)
        assertEquals(
            "hanflow-pack-sherpa-zipformer-ko-int8.zip",
            ModelBundleManager.canonicalBundleFileName("sherpa_zipformer_ko_int8")
        )
        assertEquals(
            "hanflow-pack-sherpa-sensevoice-int8.zip",
            ModelBundleManager.canonicalBundleFileName("sherpa_sensevoice_int8")
        )
        assertEquals(
            "hanflow-pack-whisper-tiny-q5_1.bin",
            ModelBundleManager.canonicalBundleFileName("whisper_tiny_q5_1")
        )
    }

    private fun createZip(target: File, entries: Map<String, ByteArray>) {
        ZipOutputStream(FileOutputStream(target)).use { zos ->
            entries.forEach { (name, content) ->
                zos.putNextEntry(ZipEntry(name))
                zos.write(content)
                zos.closeEntry()
            }
        }
    }
}
