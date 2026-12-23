package com.example.engine

import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.common.model.RemoteModelManager
import com.google.mlkit.vision.digitalink.common.RecognitionResult
import com.google.mlkit.vision.digitalink.recognition.DigitalInkRecognition
import com.google.mlkit.vision.digitalink.recognition.DigitalInkRecognitionModel
import com.google.mlkit.vision.digitalink.recognition.DigitalInkRecognitionModelIdentifier
import com.google.mlkit.vision.digitalink.recognition.DigitalInkRecognizerOptions
import com.google.mlkit.vision.digitalink.recognition.Ink
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import com.google.mlkit.vision.digitalink.recognition.DigitalInkRecognizer as MlKitDigitalInkRecognizer

sealed class InkModelState {
    object NotChecked : InkModelState()
    object Downloading : InkModelState()
    object Ready : InkModelState()
    data class Error(val message: String) : InkModelState()
}

data class HandwritingGrade(
    val recognizedText: String,
    val candidates: List<String>,
    val passed: Boolean,
    val feedback: String
)

/**
 * Google ML Kit Digital Ink Recognition wrapper for Korean ("ko").
 * Handles model availability checks, downloads with UI status updates, error recovery,
 * and grading drawn characters/words against target Hangul.
 */
class HandwritingRecognizer {
    private val modelIdentifier = DigitalInkRecognitionModelIdentifier.fromLanguageTag("ko")
    private val model: DigitalInkRecognitionModel? = modelIdentifier?.let {
        DigitalInkRecognitionModel.builder(it).build()
    }
    private val remoteModelManager = RemoteModelManager.getInstance()
    private var recognizer: MlKitDigitalInkRecognizer? = null

    private val _modelState = MutableStateFlow<InkModelState>(InkModelState.NotChecked)
    val modelState: StateFlow<InkModelState> = _modelState.asStateFlow()

    fun checkModelDownloaded() {
        val m = model ?: run {
            _modelState.value = InkModelState.Error("Korean ink model identifier unavailable.")
            return
        }
        remoteModelManager.isModelDownloaded(m)
            .addOnSuccessListener { downloaded ->
                if (downloaded) {
                    ensureRecognizer()
                    _modelState.value = InkModelState.Ready
                } else {
                    _modelState.value = InkModelState.Error("Korean handwriting pack not downloaded yet.")
                }
            }
            .addOnFailureListener {
                _modelState.value = InkModelState.Error("Could not check handwriting model status.")
            }
    }

    fun downloadModel() {
        val m = model ?: run {
            _modelState.value = InkModelState.Error("Korean ink model identifier unavailable.")
            return
        }
        _modelState.value = InkModelState.Downloading
        val conditions = DownloadConditions.Builder().build()
        remoteModelManager.download(m, conditions)
            .addOnSuccessListener {
                ensureRecognizer()
                _modelState.value = InkModelState.Ready
            }
            .addOnFailureListener { e ->
                _modelState.value = InkModelState.Error(
                    e.localizedMessage ?: "Download failed — check connection and retry."
                )
            }
    }

    private fun ensureRecognizer() {
        val m = model ?: return
        if (recognizer == null) {
            recognizer = DigitalInkRecognition.getClient(
                DigitalInkRecognizerOptions.builder(m).build()
            )
        }
    }

    suspend fun recognize(ink: Ink): Result<List<String>> {
        if (_modelState.value !is InkModelState.Ready) {
            return Result.failure(IllegalStateException("Korean handwriting pack is not ready yet."))
        }
        ensureRecognizer()
        val client = recognizer ?: return Result.failure(IllegalStateException("Recognizer unavailable."))
        return suspendCancellableCoroutine { cont ->
            client.recognize(ink)
                .addOnSuccessListener { result: RecognitionResult ->
                    val texts = result.candidates.map { it.text.trim() }.filter { it.isNotEmpty() }.distinct()
                    if (cont.isActive) cont.resume(Result.success(texts))
                }
                .addOnFailureListener { e ->
                    if (cont.isActive) cont.resume(Result.failure(e))
                }
        }
    }

    suspend fun gradeInk(ink: Ink, targetKorean: String): Result<HandwritingGrade> {
        val target = targetKorean.trim()
        val recResult = recognize(ink)
        return recResult.map { candidates ->
            val top = candidates.firstOrNull().orEmpty()
            val topFive = candidates.take(5)
            val exactMatch = topFive.any { it.replace(" ", "") == target.replace(" ", "") }
            val jamoSim = if (top.isNotEmpty()) {
                val tJ = HangulComposer.decomposeToJamo(target).joinToString("")
                val rJ = HangulComposer.decomposeToJamo(top).joinToString("")
                val maxLen = maxOf(tJ.length, rJ.length).coerceAtLeast(1)
                val shared = tJ.zip(rJ).count { it.first == it.second }
                shared.toDouble() / maxLen
            } else 0.0
            val passed = exactMatch || jamoSim >= 0.85
            val feedback = when {
                topFive.firstOrNull() == target -> "Spot on! Clean balance and proportions."
                exactMatch -> "Great! Recognized \"$target\" among top matches."
                top.isNotEmpty() -> "Looked closest to \"$top\" — keep target \"$target\" centered inside the quadrant."
                else -> "Couldn't read the strokes. Write a bit larger and clearer."
            }
            HandwritingGrade(
                recognizedText = top,
                candidates = topFive,
                passed = passed,
                feedback = feedback
            )
        }
    }

    fun close() {
        runCatching { recognizer?.close() }
        recognizer = null
    }
}
