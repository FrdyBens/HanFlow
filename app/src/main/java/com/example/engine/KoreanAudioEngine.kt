package com.example.engine

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

sealed class SpeechCaptureState {
    object Idle : SpeechCaptureState()
    object Listening : SpeechCaptureState()
    data class Partial(val text: String) : SpeechCaptureState()
    data class Result(val text: String) : SpeechCaptureState()
    data class Error(val message: String) : SpeechCaptureState()
}

/**
 * Wraps Android TextToSpeech (Korean locale with 1.0x / 0.7x playback) and SpeechRecognizer
 * for EN/KO dictation and pronunciation read-back.
 */
class KoreanAudioEngine(private val context: Context) {

    private var tts: TextToSpeech? = null
    private var speechRecognizer: SpeechRecognizer? = null

    private val _ttsReady = MutableStateFlow(false)
    val ttsReady: StateFlow<Boolean> = _ttsReady.asStateFlow()

    private val _ttsStatusMessage = MutableStateFlow<String?>(null)
    val ttsStatusMessage: StateFlow<String?> = _ttsStatusMessage.asStateFlow()

    private val _speechState = MutableStateFlow<SpeechCaptureState>(SpeechCaptureState.Idle)
    val speechState: StateFlow<SpeechCaptureState> = _speechState.asStateFlow()

    private val _onDeviceSttAvailable = MutableStateFlow(checkOnDeviceSttAvailable())
    val onDeviceSttAvailable: StateFlow<Boolean> = _onDeviceSttAvailable.asStateFlow()

    init {
        initTts()
    }

    private fun checkOnDeviceSttAvailable(): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            runCatching { SpeechRecognizer.isOnDeviceRecognitionAvailable(context) }.getOrDefault(false)

    private fun initTts() {
        try {
            tts = TextToSpeech(context.applicationContext) { status ->
                if (status == TextToSpeech.SUCCESS) {
                    val result = tts?.setLanguage(Locale.KOREAN)
                    if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
                        _ttsReady.value = false
                        _ttsStatusMessage.value = "Korean TTS voice pack is not installed on this device."
                    } else {
                        _ttsReady.value = true
                        _ttsStatusMessage.value = null
                    }
                } else {
                    _ttsReady.value = false
                    _ttsStatusMessage.value = "Text-to-Speech unavailable on this device."
                }
            }
        } catch (_: Exception) {
            _ttsReady.value = false
            _ttsStatusMessage.value = "Could not initialize Korean TTS."
        }
    }

    fun speakKorean(text: String, speed: Float = 1.0f) {
        if (text.isBlank()) return
        val engine = tts ?: return
        if (!_ttsReady.value) return
        val rate = speed.coerceIn(0.6f, 1.25f)
        engine.setSpeechRate(rate)
        engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, "hanflow_${System.currentTimeMillis()}")
    }

    fun stopSpeaking() {
        tts?.stop()
    }

    fun isSpeechRecognitionAvailable(): Boolean {
        val available = checkOnDeviceSttAvailable()
        _onDeviceSttAvailable.value = available
        return available
    }

    /**
     * Strictly uses Android API 31+ on-device speech recognition (`createOnDeviceSpeechRecognizer`)
     * so raw microphone audio NEVER leaves the device to cloud STT services.
     * [languageTag] defaults to `"ko-KR"` and stays parameterized for English/Korean drills.
     */
    fun startListening(languageTag: String = "ko-KR") {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            _speechState.value = SpeechCaptureState.Error(
                "On-device STT requires Android 12+ (API 31). Download or import a local whisper.cpp / sherpa-onnx model in Settings → Local Models."
            )
            return
        }
        if (!isSpeechRecognitionAvailable()) {
            _speechState.value = SpeechCaptureState.Error(
                "Offline on-device speech pack not installed. Raw audio will NOT be sent to the cloud — install the system offline pack or use a local model."
            )
            return
        }
        stopListening()
        try {
            speechRecognizer = SpeechRecognizer.createOnDeviceSpeechRecognizer(context).apply {
                setRecognitionListener(object : RecognitionListener {
                    override fun onReadyForSpeech(params: Bundle?) {
                        _speechState.value = SpeechCaptureState.Listening
                    }
                    override fun onBeginningOfSpeech() {}
                    override fun onRmsChanged(rmsdB: Float) {}
                    override fun onBufferReceived(buffer: ByteArray?) {}
                    override fun onEndOfSpeech() {}
                    override fun onError(error: Int) {
                        val msg = when (error) {
                            SpeechRecognizer.ERROR_AUDIO -> "Audio recording error."
                            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Microphone permission required."
                            SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "Offline voice pack required (network STT is disabled for privacy)."
                            SpeechRecognizer.ERROR_NO_MATCH -> "No speech matched — try speaking a little closer."
                            SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "Listening timed out — tap the mic again."
                            else -> "On-device speech error ($error)."
                        }
                        _speechState.value = SpeechCaptureState.Error(msg)
                    }
                    override fun onResults(results: Bundle?) {
                        val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
                        _speechState.value = if (text.isNotBlank()) {
                            SpeechCaptureState.Result(text)
                        } else {
                            SpeechCaptureState.Error("Didn't catch that — try again.")
                        }
                    }
                    override fun onPartialResults(partialResults: Bundle?) {
                        val text = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
                        if (text.isNotBlank()) _speechState.value = SpeechCaptureState.Partial(text)
                    }
                    override fun onEvent(eventType: Int, params: Bundle?) {}
                })
            }
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, languageTag)
                putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            }
            _speechState.value = SpeechCaptureState.Listening
            speechRecognizer?.startListening(intent)
        } catch (_: Exception) {
            _speechState.value = SpeechCaptureState.Error("Unable to start on-device microphone capture.")
        }
    }

    fun stopListening() {
        runCatching {
            speechRecognizer?.stopListening()
            speechRecognizer?.destroy()
        }
        speechRecognizer = null
        if (_speechState.value is SpeechCaptureState.Listening) {
            _speechState.value = SpeechCaptureState.Idle
        }
    }

    fun resetSpeechState() {
        _speechState.value = SpeechCaptureState.Idle
    }

    fun release() {
        stopListening()
        runCatching {
            tts?.stop()
            tts?.shutdown()
        }
        tts = null
    }
}
