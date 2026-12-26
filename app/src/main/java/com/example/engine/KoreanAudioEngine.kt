package com.example.engine

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.provider.Settings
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
    data class Error(
        val message: String,
        val errorCode: Int = 0,
        val isOfflinePackMissing: Boolean = false
    ) : SpeechCaptureState()
}

/**
 * Wraps Android TextToSpeech (Korean locale with 1.0x / 0.7x playback) and API 31+ on-device
 * SpeechRecognizer for strictly offline EN/KO dictation and pronunciation read-back.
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
                message = "System offline STT needs Android 12+. Switch to bundled sherpa-onnx offline speech or type using the Hangul keyboard.",
                errorCode = SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE,
                isOfflinePackMissing = true
            )
            return
        }
        if (!isSpeechRecognitionAvailable()) {
            _speechState.value = SpeechCaptureState.Error(
                message = mapSpeechError(SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE, languageTag).first,
                errorCode = SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE,
                isOfflinePackMissing = true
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
                        val (msg, missingPack) = mapSpeechError(error, languageTag)
                        _speechState.value = SpeechCaptureState.Error(
                            message = msg,
                            errorCode = error,
                            isOfflinePackMissing = missingPack
                        )
                    }
                    override fun onResults(results: Bundle?) {
                        val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
                        _speechState.value = if (text.isNotBlank()) {
                            SpeechCaptureState.Result(text)
                        } else {
                            SpeechCaptureState.Error("Didn't catch that — try speaking a little closer.")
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
            _speechState.value = SpeechCaptureState.Error(
                message = "Could not start system offline mic. Switch to bundled sherpa-onnx or type below.",
                isOfflinePackMissing = true
            )
        }
    }

    fun emitExternalPartial(text: String) {
        _speechState.value = if (text.isNotBlank()) SpeechCaptureState.Partial(text) else SpeechCaptureState.Listening
    }

    fun emitExternalResult(text: String) {
        _speechState.value = if (text.isNotBlank()) {
            SpeechCaptureState.Result(text)
        } else {
            SpeechCaptureState.Error("No speech detected — try speaking a bit closer.")
        }
    }

    fun emitExternalError(message: String, missingPack: Boolean = false) {
        _speechState.value = SpeechCaptureState.Error(message = message, isOfflinePackMissing = missingPack)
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

    companion object {
        /**
         * Translates Android SpeechRecognizer numeric error codes (including code 12 & 13)
         * into friendly, actionable offline messages — never surfacing raw `"error (13)"`.
         */
        fun mapSpeechError(errorCode: Int, languageTag: String = "ko-KR"): Pair<String, Boolean> {
            val langLabel = if (languageTag.startsWith("ko", ignoreCase = true)) "Korean" else "English"
            return when (errorCode) {
                SpeechRecognizer.ERROR_AUDIO ->
                    "Microphone audio couldn't be captured. Check other apps using the mic and try again." to false
                SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS ->
                    "Microphone permission is required for offline dictation." to false
                SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT ->
                    "$langLabel offline voice pack is needed (cloud speech is disabled for privacy)." to true
                SpeechRecognizer.ERROR_NO_MATCH ->
                    "No speech matched — try speaking a little closer or switch to the Hangul keyboard." to false
                SpeechRecognizer.ERROR_SPEECH_TIMEOUT ->
                    "Listening timed out before speech was detected — tap Dictate to try again." to false
                SpeechRecognizer.ERROR_RECOGNIZER_BUSY ->
                    "The offline recognizer is busy — wait a moment and tap Dictate again." to false
                SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED -> // 12
                    "$langLabel isn't supported by this device's built-in recognizer. Switch to bundled sherpa-onnx offline speech or type below." to true
                SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE -> // 13
                    "$langLabel offline speech pack isn't downloaded on this device. Install it in Android Voice Settings, switch to bundled sherpa-onnx, or type below." to true
                14 -> // ERROR_CANNOT_CHECK_SUPPORT
                    "Couldn't verify $langLabel offline pack status on this device. Try bundled sherpa-onnx offline speech or type below." to true
                15 -> // ERROR_CANNOT_LISTEN_TO_DOWNLOAD_EVENTS
                    "Offline language pack is still unavailable. Open Voice Settings, switch to sherpa-onnx, or use the keyboard." to true
                else ->
                    "$langLabel offline dictation couldn't start right now. Open Voice Settings, switch to bundled sherpa-onnx, or type below." to true
            }
        }

        /** Opens Android's Voice / Speech / Language settings cleanly with safe multi-intent fallback. */
        fun openVoiceLanguageSettings(context: Context) {
            val intents = listOf(
                Intent("android.speech.action.RECOGNIZE_SPEECH_SETTINGS"),
                Intent("com.android.settings.TTS_SETTINGS"),
                Intent(Settings.ACTION_LOCALE_SETTINGS),
                Intent(Settings.ACTION_SETTINGS)
            )
            for (intent in intents) {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                val opened = runCatching { context.startActivity(intent) }.isSuccess
                if (opened) return
            }
        }
    }
}
