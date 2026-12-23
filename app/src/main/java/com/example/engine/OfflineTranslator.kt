package com.example.engine

import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.common.model.RemoteModelManager
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.TranslateRemoteModel
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.Translator
import com.google.mlkit.nl.translate.TranslatorOptions
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

sealed class TranslateModelState {
    object NotChecked : TranslateModelState()
    object Downloading : TranslateModelState()
    object Ready : TranslateModelState()
    data class Error(val message: String) : TranslateModelState()
}

/**
 * On-device Google ML Kit Translation wrapper (EN <-> KO).
 * Once the Korean pack is downloaded, translations run 100% offline with zero tokens.
 */
class OfflineTranslator {
    private val koModel = TranslateRemoteModel.Builder(TranslateLanguage.KOREAN).build()
    private val modelManager = RemoteModelManager.getInstance()

    private val enToKoTranslator: Translator = Translation.getClient(
        TranslatorOptions.Builder()
            .setSourceLanguage(TranslateLanguage.ENGLISH)
            .setTargetLanguage(TranslateLanguage.KOREAN)
            .build()
    )
    private val koToEnTranslator: Translator = Translation.getClient(
        TranslatorOptions.Builder()
            .setSourceLanguage(TranslateLanguage.KOREAN)
            .setTargetLanguage(TranslateLanguage.ENGLISH)
            .build()
    )

    private val _modelState = MutableStateFlow<TranslateModelState>(TranslateModelState.NotChecked)
    val modelState: StateFlow<TranslateModelState> = _modelState.asStateFlow()

    fun checkModelDownloaded() {
        modelManager.isModelDownloaded(koModel)
            .addOnSuccessListener { downloaded ->
                _modelState.value = if (downloaded) {
                    TranslateModelState.Ready
                } else {
                    TranslateModelState.Error("Offline EN↔KO pack not downloaded yet.")
                }
            }
            .addOnFailureListener {
                _modelState.value = TranslateModelState.Error("Could not check offline translation pack.")
            }
    }

    fun downloadModel() {
        _modelState.value = TranslateModelState.Downloading
        val conditions = DownloadConditions.Builder().build()
        enToKoTranslator.downloadModelIfNeeded(conditions)
            .addOnSuccessListener {
                koToEnTranslator.downloadModelIfNeeded(conditions)
                    .addOnSuccessListener { _modelState.value = TranslateModelState.Ready }
                    .addOnFailureListener { e ->
                        _modelState.value = TranslateModelState.Error(e.localizedMessage ?: "KO→EN download failed.")
                    }
            }
            .addOnFailureListener { e ->
                _modelState.value = TranslateModelState.Error(e.localizedMessage ?: "EN→KO download failed.")
            }
    }

    suspend fun translateOffline(text: String, enToKo: Boolean): String? {
        if (_modelState.value !is TranslateModelState.Ready || text.isBlank()) return null
        val client = if (enToKo) enToKoTranslator else koToEnTranslator
        return suspendCancellableCoroutine { cont ->
            client.translate(text)
                .addOnSuccessListener { translated ->
                    if (cont.isActive) cont.resume(translated.trim().ifBlank { null })
                }
                .addOnFailureListener {
                    if (cont.isActive) cont.resume(null)
                }
        }
    }

    fun close() {
        runCatching { enToKoTranslator.close() }
        runCatching { koToEnTranslator.close() }
    }
}
