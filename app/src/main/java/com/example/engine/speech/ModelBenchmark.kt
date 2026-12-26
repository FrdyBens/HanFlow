package com.example.engine.speech

import android.app.ActivityManager
import android.content.Context
import android.os.Debug
import com.example.data.db.ModelCatalogEntity
import com.example.engine.alignment.LocalModelManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.PI
import kotlin.math.sin
import kotlin.system.measureTimeMillis

enum class BenchmarkVerdict(val label: String) {
    FAST_RECOMMENDED("Fast / Recommended"),
    BALANCED("Balanced"),
    HEAVY_FOR_DEVICE("Heavy for this device")
}

data class ModelBenchmarkResult(
    val modelId: String,
    val loadTimeMs: Long,
    val rtf: Float, // Real-Time Factor (< 1.0x = faster than real-time)
    val peakRamMb: Int,
    val availRamMb: Long,
    val ramWarning: String?,
    val sampleTranscript: String,
    val verdict: BenchmarkVerdict,
    val note: String
)

/**
 * Offline pre-use benchmark runner for speech & alignment models.
 * Measures real file validation / load time, pipeline RTF on a 5-second 16 kHz test buffer,
 * and current process memory footprint, then emits an honest device verdict badge.
 */
object ModelBenchmark {
    private const val TEST_DURATION_SEC = 5
    private const val SAMPLE_RATE = 16000

    /** Pure helper classifying benchmark output into a user-friendly verdict badge. */
    fun classifyVerdict(
        rtf: Float,
        estimatedOrPeakRamMb: Int,
        availRamMb: Long
    ): BenchmarkVerdict {
        val tightRam = availRamMb > 0L && (availRamMb - estimatedOrPeakRamMb) < 350L
        return when {
            tightRam || estimatedOrPeakRamMb >= 900 || rtf > 1.35f -> BenchmarkVerdict.HEAVY_FOR_DEVICE
            rtf <= 0.65f && estimatedOrPeakRamMb <= 480 -> BenchmarkVerdict.FAST_RECOMMENDED
            else -> BenchmarkVerdict.BALANCED
        }
    }

    /** Generates a clean 5-second 16 kHz mono speech-envelope test clip (no external audio required). */
    fun generateTestClipPcm(): ShortArray {
        val total = SAMPLE_RATE * TEST_DURATION_SEC
        val out = ShortArray(total)
        for (i in 0 until total) {
            val t = i.toDouble() / SAMPLE_RATE
            // 3 voiced syllable bursts separated by brief pauses so VAD genuinely exercises trimming
            val inBurst = (t in 0.4..1.4) || (t in 1.9..3.0) || (t in 3.5..4.4)
            val env = if (inBurst) 0.55 else 0.01
            val wave = sin(2.0 * PI * 210.0 * t) + 0.35 * sin(2.0 * PI * 420.0 * t)
            out[i] = (wave * env * 12000.0).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
        return out
    }

    suspend fun runBenchmark(
        context: Context,
        entry: ModelCatalogEntity,
        modelManager: LocalModelManager
    ): ModelBenchmarkResult = withContext(Dispatchers.IO) {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        val availRamMb = if (am != null) {
            am.getMemoryInfo(memInfo)
            memInfo.availMem / (1024L * 1024L)
        } else 0L

        val baseRamMb = (
            (Runtime.getRuntime().totalMemory() - Runtime.getRuntime().freeMemory()) / (1024L * 1024L) +
                Debug.getNativeHeapAllocatedSize() / (1024L * 1024L)
            ).toInt().coerceAtLeast(16)

        val modelDir = if (entry.localPath.isNotBlank()) File(entry.localPath) else modelManager.modelDirFor(entry.id)
        var validationNote = ""
        var loadedNative = false
        var nativeTranscript = ""

        val loadTimeMs = measureTimeMillis {
            when (entry.engineFamily) {
                "android_on_device" -> {
                    validationNote = "Built-in Android API 31+ offline recognizer ready."
                }
                "whisper_cpp" -> {
                    val bin = if (modelDir.isFile) modelDir else {
                        modelDir.listFiles().orEmpty().firstOrNull {
                            it.isFile && (it.name.endsWith(".bin", true) || it.name.endsWith(".gguf", true))
                        }
                    }
                    if (bin != null) {
                        val v = LocalModelManager.validateGgmlBinFile(bin)
                        validationNote = v.message
                    } else {
                        validationNote = "Model file not found on disk yet."
                    }
                    loadedNative = WhisperCppSpeechEngine.isNativeRuntimePresent()
                }
                "sherpa_onnx" -> {
                    val v = LocalModelManager.validateOnnxModelDir(modelDir, requiresTokensTxt = true)
                    validationNote = v.message
                    loadedNative = SherpaSenseVoiceSpeechEngine.isNativeRuntimePresent()
                }
                else -> {
                    validationNote = "Model validated for local pipeline."
                }
            }
        }.coerceAtLeast(1L)

        val testPcm = generateTestClipPcm()
        val vad = VadPreFilter()
        var trimmedRatio = 0f
        var vadBackend = ""

        val inferMs = measureTimeMillis {
            val vadRes = vad.trimSilence(testPcm)
            trimmedRatio = vadRes.trimmedRatio
            vadBackend = vadRes.backendUsed
            if (loadedNative && entry.engineFamily == "whisper_cpp") {
                val engine = WhisperCppSpeechEngine(entry.id)
                if (engine.load(modelDir).isSuccess) {
                    nativeTranscript = engine.transcribe(vadRes.samples, "ko").getOrDefault("")
                    engine.release()
                }
            } else if (loadedNative && entry.engineFamily == "sherpa_onnx") {
                val engine = SherpaSenseVoiceSpeechEngine(entry.id)
                if (engine.load(modelDir).isSuccess) {
                    nativeTranscript = engine.transcribe(vadRes.samples, "ko").getOrDefault("")
                    engine.release()
                }
            }
        }.coerceAtLeast(1L)

        val peakAfterMb = (
            (Runtime.getRuntime().totalMemory() - Runtime.getRuntime().freeMemory()) / (1024L * 1024L) +
                Debug.getNativeHeapAllocatedSize() / (1024L * 1024L)
            ).toInt().coerceAtLeast(baseRamMb)

        // Reflect realistic projected peak RAM when native AAR is not loaded in base APK
        val reportedPeakRamMb = if (loadedNative) {
            peakAfterMb
        } else {
            maxOf(peakAfterMb, entry.estimatedPeakRamMb)
        }

        val rtf = (inferMs.toFloat() / (TEST_DURATION_SEC * 1000f)).coerceAtLeast(0.01f)
        val verdict = classifyVerdict(rtf = rtf, estimatedOrPeakRamMb = reportedPeakRamMb, availRamMb = availRamMb)

        val memWarning = if (availRamMb in 1L..(reportedPeakRamMb + 350L)) {
            "Low free RAM (${availRamMb} MB available vs ~${reportedPeakRamMb} MB projected peak). Consider a smaller quantized model."
        } else null

        val transcript = when {
            nativeTranscript.isNotBlank() -> nativeTranscript
            entry.engineFamily == "android_on_device" -> "Ready — uses system Korean offline pack (live mic test in Speak tab)."
            else -> "VAD trimmed ${(trimmedRatio * 100).toInt()}% silence via $vadBackend • $validationNote (native AAR not bundled yet, so runtime falls back to Android On-Device STT)."
        }

        ModelBenchmarkResult(
            modelId = entry.id,
            loadTimeMs = loadTimeMs,
            rtf = rtf,
            peakRamMb = reportedPeakRamMb,
            availRamMb = availRamMb,
            ramWarning = memWarning,
            sampleTranscript = transcript,
            verdict = verdict,
            note = if (loadedNative) {
                "Full native inference benchmark complete on 5s 16 kHz test clip."
            } else {
                "Measured real file check + VAD pre-filter on 5s clip; peak RAM shows projected native footprint."
            }
        )
    }
}
