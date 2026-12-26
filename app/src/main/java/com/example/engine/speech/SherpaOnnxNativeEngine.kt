package com.example.engine.speech

import com.example.engine.alignment.EnergyAlignmentMath
import com.k2fsa.sherpa.onnx.FeatureConfig
import com.k2fsa.sherpa.onnx.OfflineModelConfig
import com.k2fsa.sherpa.onnx.OfflineRecognizer
import com.k2fsa.sherpa.onnx.OfflineRecognizerConfig
import com.k2fsa.sherpa.onnx.OfflineSenseVoiceModelConfig
import com.k2fsa.sherpa.onnx.OfflineTransducerModelConfig
import com.k2fsa.sherpa.onnx.OfflineWhisperModelConfig
import com.k2fsa.sherpa.onnx.SileroVadModelConfig
import com.k2fsa.sherpa.onnx.Vad
import com.k2fsa.sherpa.onnx.VadModelConfig
import java.io.File

/**
 * Direct native wrapper around the bundled official `k2-fsa/sherpa-onnx` v2.0.4 AAR
 * (`libsherpa-onnx-jni.so`, static-linked ONNX Runtime, 16 KB ELF page-aligned).
 *
 * Automatically chooses the correct config based on files present in the verified bundle dir:
 * - SenseVoice (`model*.onnx` + `tokens.txt`)
 * - Zipformer Transducer (`encoder*.onnx` + `decoder*.onnx` + `joiner*.onnx` + `tokens.txt`)
 * - Whisper ONNX (`encoder*.onnx` + `decoder*.onnx` + `tokens.txt`)
 */
class SherpaOnnxNativeSession(
    val slotId: String,
    private val numThreads: Int = 2
) {
    private var recognizer: OfflineRecognizer? = null
    private var loadedMode: String = ""

    val isLoaded: Boolean get() = recognizer != null
    val activeModeLabel: String get() = loadedMode

    fun load(modelDir: File, language: String = "ko"): Result<String> = runCatching {
        release()
        if (!RuntimeCapabilityProbe.sherpaStatus.loadedOk) {
            throw IllegalStateException(RuntimeCapabilityProbe.sherpaStatus.detail)
        }
        val transducer = ModelBundleManager.findTransducerFiles(modelDir)
        val modelConfig = when {
            transducer != null -> {
                loadedMode = "zipformer_transducer"
                OfflineModelConfig(
                    transducer = OfflineTransducerModelConfig(
                        encoder = transducer.encoder.absolutePath,
                        decoder = transducer.decoder.absolutePath,
                        joiner = transducer.joiner.absolutePath
                    ),
                    tokens = transducer.tokens.absolutePath,
                    numThreads = numThreads,
                    debug = false,
                    modelType = "transducer"
                )
            }
            slotId.contains("whisper", ignoreCase = true) -> {
                val files = modelDir.listFiles().orEmpty().filter { it.isFile && it.length() > 0L }
                val enc = files.firstOrNull { it.name.contains("encoder", true) && it.name.endsWith(".onnx", true) }
                val dec = files.firstOrNull { it.name.contains("decoder", true) && it.name.endsWith(".onnx", true) }
                val tok = files.firstOrNull { it.name.equals("tokens.txt", true) }
                require(enc != null && dec != null && tok != null) {
                    "Whisper ONNX bundle requires encoder*.onnx, decoder*.onnx, and tokens.txt."
                }
                loadedMode = "whisper_onnx"
                OfflineModelConfig(
                    whisper = OfflineWhisperModelConfig(
                        encoder = enc.absolutePath,
                        decoder = dec.absolutePath,
                        language = language.ifBlank { "ko" },
                        task = "transcribe",
                        enableTokenTimestamps = true
                    ),
                    tokens = tok.absolutePath,
                    numThreads = numThreads,
                    debug = false
                )
            }
            else -> {
                val sv = ModelBundleManager.findSenseVoiceFiles(modelDir)
                    ?: throw IllegalArgumentException(
                        "No supported sherpa-onnx weights + tokens.txt found in ${modelDir.name}."
                    )
                loadedMode = "sensevoice"
                OfflineModelConfig(
                    senseVoice = OfflineSenseVoiceModelConfig(
                        model = sv.model.absolutePath,
                        language = if (language.isBlank()) "ko" else language,
                        useInverseTextNormalization = true
                    ),
                    tokens = sv.tokens.absolutePath,
                    numThreads = numThreads,
                    debug = false
                )
            }
        }

        val config = OfflineRecognizerConfig(
            featConfig = FeatureConfig(sampleRate = 16_000, featureDim = 80),
            modelConfig = modelConfig
        )
        recognizer = OfflineRecognizer(assetManager = null, config = config)
        loadedMode
    }

    /** Recognizes 16 kHz mono PCM samples and returns plain transcript text. */
    fun transcribeText(pcm16kHz: ShortArray, sampleRateHz: Int = 16_000): Result<String> = runCatching {
        val rec = recognizer ?: throw IllegalStateException("sherpa-onnx recognizer is not loaded.")
        val floats = shortToFloatPcm(pcm16kHz)
        val stream = rec.createStream()
        try {
            stream.acceptWaveform(floats, sampleRateHz)
            rec.decode(stream)
            rec.getResult(stream).text.trim()
        } finally {
            runCatching { stream.release() }
        }
    }

    /** Recognizes 16 kHz mono PCM samples and returns timestamped tokens for forced lyric alignment. */
    fun recognizeTokens(
        pcm16kHz: ShortArray,
        sampleRateHz: Int = 16_000,
        offsetMs: Long = 0L
    ): List<EnergyAlignmentMath.RecognizedToken> {
        val rec = recognizer ?: return emptyList()
        if (pcm16kHz.isEmpty()) return emptyList()
        return runCatching {
            val stream = rec.createStream()
            try {
                stream.acceptWaveform(shortToFloatPcm(pcm16kHz), sampleRateHz)
                rec.decode(stream)
                val res = rec.getResult(stream)
                val toks = res.tokens
                val stamps = res.timestamps
                val durs = res.durations
                if (toks.isEmpty() || stamps.isEmpty()) return@runCatching emptyList()
                val out = mutableListOf<EnergyAlignmentMath.RecognizedToken>()
                for (i in toks.indices) {
                    val tokenText = toks[i].trim()
                    if (tokenText.isEmpty()) continue
                    val startMs = offsetMs + (stamps.getOrElse(i) { 0f } * 1000f).toLong()
                    val durMs = if (i < durs.size && durs[i] > 0f) {
                        (durs[i] * 1000f).toLong()
                    } else if (i + 1 < stamps.size) {
                        ((stamps[i + 1] - stamps[i]) * 1000f).toLong().coerceAtLeast(40L)
                    } else 120L
                    out.add(
                        EnergyAlignmentMath.RecognizedToken(
                            text = tokenText,
                            startMs = startMs,
                            endMs = startMs + durMs
                        )
                    )
                }
                out
            } finally {
                runCatching { stream.release() }
            }
        }.getOrDefault(emptyList())
    }

    fun release() {
        runCatching { recognizer?.release() }
        recognizer = null
        loadedMode = ""
    }

    companion object {
        fun shortToFloatPcm(samples: ShortArray): FloatArray {
            val out = FloatArray(samples.size)
            for (i in samples.indices) {
                out[i] = samples[i] / 32768.0f
            }
            return out
        }

        /** Trims dead air with bundled `com.k2fsa.sherpa.onnx.Vad` when `silero_vad.onnx` is present. */
        fun trySileroVadTrim(
            samples: ShortArray,
            modelPath: String,
            sampleRateHz: Int = 16_000
        ): ShortArray? {
            if (!RuntimeCapabilityProbe.sherpaStatus.loadedOk) return null
            if (samples.isEmpty() || !File(modelPath).exists()) return null
            return runCatching {
                val cfg = VadModelConfig(
                    sileroVadModelConfig = SileroVadModelConfig(
                        model = modelPath,
                        threshold = 0.45f,
                        minSilenceDuration = 0.25f,
                        minSpeechDuration = 0.15f,
                        windowSize = 512,
                        maxSpeechDuration = 30.0f
                    ),
                    sampleRate = sampleRateHz,
                    numThreads = 1,
                    provider = "cpu",
                    debug = false
                )
                val vad = Vad(assetManager = null, config = cfg)
                try {
                    val floats = shortToFloatPcm(samples)
                    val window = 512
                    var idx = 0
                    while (idx + window <= floats.size) {
                        vad.acceptWaveform(floats.copyOfRange(idx, idx + window))
                        idx += window
                    }
                    vad.flush()
                    val kept = ArrayList<Short>(samples.size / 2)
                    while (!vad.empty()) {
                        val seg = vad.front()
                        vad.pop()
                        val segFloats = seg.samples
                        for (f in segFloats) {
                            kept.add((f * 32767.0f).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort())
                        }
                    }
                    if (kept.isEmpty()) ShortArray(0) else kept.toShortArray()
                } finally {
                    runCatching { vad.release() }
                }
            }.getOrNull()
        }
    }
}
