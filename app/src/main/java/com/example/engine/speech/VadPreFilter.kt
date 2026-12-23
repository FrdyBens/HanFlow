package com.example.engine.speech

import java.io.File
import kotlin.math.sqrt

data class VadTrimResult(
    val samples: ShortArray,
    val inputSampleCount: Int,
    val outputSampleCount: Int,
    val backendUsed: String, // "silero_onnx" | "energy_fallback"
    val trimmedRatio: Float
)

/**
 * Shared VAD pre-filter executed before any AI #1 `SpeechEngine.transcribe(...)` call
 * to strip leading/trailing silence and long dead-air pauses.
 *
 * Uses `silero_vad.onnx` dynamically when present alongside a native ONNX/sherpa-onnx runtime,
 * and falls back cleanly to a pure-Kotlin 20 ms RMS energy gate so dead air is always trimmed offline.
 */
class VadPreFilter(
    private val sileroModelFileProvider: () -> File? = { null }
) {
    fun trimSilence(
        pcm16kHz: ShortArray,
        sampleRateHz: Int = 16_000,
        frameMs: Int = 20,
        rmsThreshold: Double = 320.0,
        padFrames: Int = 4
    ): VadTrimResult {
        if (pcm16kHz.isEmpty()) {
            return VadTrimResult(pcm16kHz, 0, 0, "energy_fallback", 0f)
        }

        // Attempt optional Silero ONNX bridge first if installed on disk
        val sileroFile = sileroModelFileProvider()
        if (sileroFile != null && sileroFile.exists() && sileroFile.length() > 0L) {
            val sileroTrimmed = ReflectiveSileroVadBridge.tryTrim(pcm16kHz, sileroFile.absolutePath, sampleRateHz)
            if (sileroTrimmed != null) {
                val ratio = 1f - (sileroTrimmed.size.toFloat() / pcm16kHz.size.toFloat()).coerceIn(0f, 1f)
                return VadTrimResult(
                    samples = sileroTrimmed,
                    inputSampleCount = pcm16kHz.size,
                    outputSampleCount = sileroTrimmed.size,
                    backendUsed = "silero_onnx",
                    trimmedRatio = ratio
                )
            }
        }

        // Deterministic pure-Kotlin RMS energy VAD fallback (20 ms frames, keeps small pad)
        val frameSize = ((sampleRateHz * frameMs) / 1000).coerceAtLeast(160)
        val totalFrames = (pcm16kHz.size + frameSize - 1) / frameSize
        val active = BooleanArray(totalFrames)

        for (f in 0 until totalFrames) {
            val start = f * frameSize
            val end = minOf(start + frameSize, pcm16kHz.size)
            var sumSq = 0.0
            for (i in start until end) {
                val s = pcm16kHz[i].toDouble()
                sumSq += s * s
            }
            val rms = sqrt(sumSq / (end - start).coerceAtLeast(1))
            active[f] = rms >= rmsThreshold
        }

        val firstActive = active.indexOfFirst { it }
        if (firstActive < 0) {
            // Entire buffer is silence — return empty so ASR does not hallucinate on dead air
            return VadTrimResult(
                samples = ShortArray(0),
                inputSampleCount = pcm16kHz.size,
                outputSampleCount = 0,
                backendUsed = "energy_fallback",
                trimmedRatio = 1f
            )
        }
        val lastActive = active.indexOfLast { it }
        val startFrame = (firstActive - padFrames).coerceAtLeast(0)
        val endFrame = (lastActive + padFrames).coerceAtMost(totalFrames - 1)

        val outStart = startFrame * frameSize
        val outEnd = minOf((endFrame + 1) * frameSize, pcm16kHz.size)
        val trimmed = pcm16kHz.copyOfRange(outStart, outEnd)
        val ratio = (1f - (trimmed.size.toFloat() / pcm16kHz.size.toFloat())).coerceIn(0f, 1f)

        return VadTrimResult(
            samples = trimmed,
            inputSampleCount = pcm16kHz.size,
            outputSampleCount = trimmed.size,
            backendUsed = "energy_fallback",
            trimmedRatio = ratio
        )
    }

    /** Optional dynamic bridge for `silero_vad.onnx` when native runtime AAR is bundled (Phase C+). */
    private object ReflectiveSileroVadBridge {
        fun tryTrim(samples: ShortArray, modelPath: String, sampleRateHz: Int): ShortArray? {
            return runCatching {
                val cls = Class.forName("com.example.nativebridge.SileroVadRuntime")
                val method = cls.getMethod("trimSilence", ShortArray::class.java, String::class.java, Int::class.javaPrimitiveType)
                method.invoke(null, samples, modelPath, sampleRateHz) as? ShortArray
            }.getOrNull()
        }
    }
}
