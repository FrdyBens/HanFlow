package com.example

import com.example.engine.lan.CachyOsScriptGenerator
import com.example.engine.lan.HANFLOW_LAN_DEFAULT_PORT
import com.example.engine.lan.LanHandshakeSigner
import com.example.engine.lan.LanPullablePresets
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LanNodeSystemTest {

    private val keyA = "00112233445566778899aabbccddeeff00112233445566778899aabbccddeeff"
    private val keyB = "ffeeddccbbaa99887766554433221100ffeeddccbbaa99887766554433221100"

    @Test
    fun signRequest_isDeterministicAndSensitiveToTampering() {
        val bodySha = LanHandshakeSigner.sha256Hex("hello".toByteArray())
        val sig1 = LanHandshakeSigner.signRequest(keyA, "POST", "/v1/control", 1700000000L, "nonce1", bodySha)
        val sig2 = LanHandshakeSigner.signRequest(keyA, "POST", "/v1/control", 1700000000L, "nonce1", bodySha)
        assertEquals(sig1, sig2)
        assertEquals(64, sig1.length)

        // Mutating any canonical field must change the signature
        assertNotEquals(sig1, LanHandshakeSigner.signRequest(keyA, "GET", "/v1/control", 1700000000L, "nonce1", bodySha))
        assertNotEquals(sig1, LanHandshakeSigner.signRequest(keyA, "POST", "/v1/models", 1700000000L, "nonce1", bodySha))
        assertNotEquals(sig1, LanHandshakeSigner.signRequest(keyA, "POST", "/v1/control", 1700000001L, "nonce1", bodySha))
        assertNotEquals(sig1, LanHandshakeSigner.signRequest(keyA, "POST", "/v1/control", 1700000000L, "nonce2", bodySha))
        assertNotEquals(sig1, LanHandshakeSigner.signRequest(keyB, "POST", "/v1/control", 1700000000L, "nonce1", bodySha))
    }

    @Test
    fun sanitizeModelFileName_blocksTraversalAndInvalidExtensions() {
        assertEquals("ggml-small-q5_1.bin", LanHandshakeSigner.sanitizeModelFileName("ggml-small-q5_1.bin"))
        assertEquals("model.gguf", LanHandshakeSigner.sanitizeModelFileName("/some/dir/model.gguf"))
        assertEquals("zipformer.tar.bz2", LanHandshakeSigner.sanitizeModelFileName("zipformer.tar.bz2"))
        assertNotNull(LanHandshakeSigner.sanitizeModelFileName("encoder.onnx"))

        assertNull(LanHandshakeSigner.sanitizeModelFileName("../../etc/passwd"))
        assertNull(LanHandshakeSigner.sanitizeModelFileName("evil..bin"))
        assertNull(LanHandshakeSigner.sanitizeModelFileName("script.sh"))
        assertNull(LanHandshakeSigner.sanitizeModelFileName("binary.exe"))
        assertNull(LanHandshakeSigner.sanitizeModelFileName("   "))
        assertNull(LanHandshakeSigner.sanitizeModelFileName(".hidden.bin"))
    }

    @Test
    fun recommendModelForHardware_selectsAppropriateTier() {
        assertEquals("ggml-large-v3-turbo-q5_0.bin", LanHandshakeSigner.recommendModelForHardware(8000L, hasAvx2 = true))
        assertEquals("ggml-small-q5_1.bin", LanHandshakeSigner.recommendModelForHardware(8000L, hasAvx2 = false))
        assertEquals("ggml-medium-q5_0.bin", LanHandshakeSigner.recommendModelForHardware(6000L, hasAvx2 = true))
        assertEquals("ggml-small-q5_1.bin", LanHandshakeSigner.recommendModelForHardware(4000L, hasAvx2 = true))
        assertEquals("ggml-base-q5_1.bin", LanHandshakeSigner.recommendModelForHardware(2000L, hasAvx2 = false))
    }

    @Test
    fun normalizeFingerprint_stripsColonsSpacesAndLowercases() {
        assertEquals(
            "ab12cd34",
            LanHandshakeSigner.normalizeFingerprint(" AB:12:CD 34 ")
        )
    }

    @Test
    fun cachyOsScript_containsPortableBuildDiscoverySecurityAndNoSecrets() {
        val script = CachyOsScriptGenerator.buildInstallScript(HANFLOW_LAN_DEFAULT_PORT)
        assertTrue(script.contains("-DGGML_NATIVE=OFF"))
        assertTrue(script.contains("_hanflow._tcp.local."))
        assertTrue(script.contains("hmac.compare_digest"))
        assertTrue(script.contains("shell=False"))
        assertTrue(script.contains("hanflow-node.service"))
        assertTrue(script.contains("/v1/transcribe"))
        assertTrue(script.contains("/v1/pair"))
        assertTrue(script.contains("probe_hardware"))
        assertTrue(script.contains("reprobe_hw"))
        assertFalse(script.contains("shell=True"))
        assertFalse(script.contains("BEGIN PRIVATE KEY"))
        assertFalse(script.contains("BEGIN RSA PRIVATE KEY"))

        val onePaste = CachyOsScriptGenerator.onePasteInstallCommand(HANFLOW_LAN_DEFAULT_PORT)
        assertTrue(onePaste.contains("HANFLOW_EOF"))
        assertTrue(onePaste.contains("install-hanflow-node.sh"))
        assertTrue(onePaste.contains("chmod +x"))
    }

    @Test
    fun officialPresets_allUseHttpsAndSafeNames() {
        assertTrue(LanPullablePresets.official.isNotEmpty())
        LanPullablePresets.official.forEach { preset ->
            assertTrue(preset.url.startsWith("https://"))
            assertNotNull(LanHandshakeSigner.sanitizeModelFileName(preset.fileName))
        }
    }

    @Test
    fun hardwareGuardrail_flagsCeleronDualCoreNoAvx2() {
        val celeron = com.example.engine.lan.LanHardwareProfile(
            cpuModel = "Intel(R) Celeron(R) CPU 1005M @ 1.90GHz",
            arch = "x86_64",
            physicalCores = 2,
            logicalCores = 2,
            recommendedThreads = 2,
            isaFlags = listOf("sse4_2"),
            ramTotalMb = 7900L,
            ramAvailMb = 5500L,
            diskFreeMb = 50000L
        )
        val rec = LanHandshakeSigner.evaluateHardwareRecommendation(celeron)
        assertTrue(rec.isLowEndBaselineCpu)
        assertEquals("ggml-base-q5_1.bin", rec.recommendedFileName)
        assertNotNull(rec.warningMessage)
        assertTrue(LanHandshakeSigner.isHeavyCpuPreset("ggml-medium-q5_0.bin"))
        assertTrue(LanHandshakeSigner.isHeavyCpuPreset("ggml-large-v3-turbo-q5_0.bin"))
        assertFalse(LanHandshakeSigner.isHeavyCpuPreset("ggml-tiny-q5_1.bin"))
    }

    @Test
    fun transferHelpers_formatSizesSpeedsAndZipDetection() {
        assertTrue(LanHandshakeSigner.isZipArchive("bundle.ZIP"))
        assertFalse(LanHandshakeSigner.isZipArchive("ggml-tiny-q5_1.bin"))
        assertEquals("1.0 MB", LanHandshakeSigner.formatBytesCompact(1024L * 1024L))
        assertEquals("512 KB", LanHandshakeSigner.formatBytesCompact(512L * 1024L))
        assertEquals("2.0 MB/s", LanHandshakeSigner.formatTransferSpeed(2.0 * 1024.0 * 1024.0))
        assertEquals("500 KB/s", LanHandshakeSigner.formatTransferSpeed(500.0 * 1024.0))

        val script = CachyOsScriptGenerator.buildInstallScript(HANFLOW_LAN_DEFAULT_PORT)
        assertTrue(script.contains("application/x-ndjson"))
        assertTrue(script.contains("X-HF-Stream"))
        assertTrue(script.contains("low_end_cpu"))
    }
}
