package com.example.engine.alignment

import android.app.ActivityManager
import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import com.example.data.db.ModelCatalogEntity
import com.example.engine.speech.ModelBundleManifest
import com.example.engine.speech.ModelBundleManager
import com.example.engine.speech.ModelRegistry
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.Locale
import java.util.concurrent.TimeUnit
import java.util.zip.ZipInputStream
import kotlin.coroutines.coroutineContext

/**
 * Metadata for an on-demand local alignment model stored strictly in app-private storage
 * (`context.filesDir/models/<id>/`). Nothing is bundled inside the base APK.
 */
enum class LocalModelSlot(
    val id: String,
    val engine: WordSyncEngine,
    val displayName: String,
    val fileName: String,
    val approxSizeLabel: String,
    val downloadUrl: String,
    val safMimeTypes: Array<String>,
    val compatibilityNote: String
) {
    SHERPA_ONNX_MODEL(
        id = "sherpa_onnx_int8",
        engine = WordSyncEngine.SHERPA_ONNX,
        displayName = "sherpa-onnx Korean int8 Bundle",
        fileName = "sherpa-onnx-zipformer-korean-2024-06-24.tar.bz2",
        approxSizeLabel = "~314 MB archive",
        downloadUrl = "https://github.com/k2-fsa/sherpa-onnx/releases/download/asr-models/sherpa-onnx-zipformer-korean-2024-06-24.tar.bz2",
        safMimeTypes = arrayOf("application/octet-stream", "*/*"),
        compatibilityNote = "Official k2-fsa/sherpa-onnx release (16 KB page-aligned v2.0.4 bundled)."
    ),
    SHERPA_ONNX_TOKENS(
        id = "sherpa_onnx_tokens",
        engine = WordSyncEngine.SHERPA_ONNX,
        displayName = "Silero VAD (Companion Pre-Filter)",
        fileName = "silero_vad.onnx",
        approxSizeLabel = "~0.6 MB",
        downloadUrl = "https://github.com/k2-fsa/sherpa-onnx/releases/download/asr-models/silero_vad.onnx",
        safMimeTypes = arrayOf("application/octet-stream", "*/*"),
        compatibilityNote = "Shared VAD pre-filter for bundled sherpa-onnx."
    ),
    WHISPER_GGML_TINY(
        id = "whisper_ggml_tiny",
        engine = WordSyncEngine.WHISPER_CPP,
        displayName = "whisper.cpp ggml-tiny (Optional)",
        fileName = "ggml-tiny-q5_1.bin",
        approxSizeLabel = "~32 MB",
        downloadUrl = "https://huggingface.co/ggerganov/whisper.cpp/resolve/main/ggml-tiny-q5_1.bin",
        safMimeTypes = arrayOf("application/octet-stream", "*/*"),
        compatibilityNote = "Optional runtime (libwhisper-jni.so not bundled in this APK — fallback active)."
    );
}

/**
 * Unified model catalog entry metadata spanning both `SpeechEngine` (AI #1) and `WordAligner`.
 * Native AAR / JNI binaries are intentionally scoped to Phase C.
 */
data class ModelCatalogSpec(
    val id: String,
    val displayName: String,
    val engineFamily: String,     // "android_on_device" | "silero_vad" | "whisper_cpp" | "sherpa_onnx" | "energy_local"
    val role: String,             // "speech_asr" | "vad" | "word_align"
    val approxSizeLabel: String,
    val estimatedPeakRamMb: Int,
    val requiresTokensTxt: Boolean = false,
    val primaryExtension: String = "", // ".bin" or ".onnx"
    val notes: String = ""
) {
    fun toEntity(
        localPath: String = "",
        sizeBytes: Long = 0L,
        isCustom: Boolean = false,
        isInstalled: Boolean = false,
        isActive: Boolean = false
    ): ModelCatalogEntity = ModelCatalogEntity(
        id = id,
        displayName = displayName,
        engineFamily = engineFamily,
        role = role,
        localPath = localPath,
        sizeBytes = sizeBytes,
        estimatedPeakRamMb = estimatedPeakRamMb,
        isCustom = isCustom,
        isInstalled = isInstalled,
        isActive = isActive
    )
}

object ModelCatalog {
    val officialSpecs: List<ModelCatalogSpec> = listOf(
        ModelCatalogSpec(
            id = "android_on_device",
            displayName = "Android On-Device STT (API 31+)",
            engineFamily = "android_on_device",
            role = "speech_asr",
            approxSizeLabel = "0 MB (Built-in)",
            estimatedPeakRamMb = 40,
            notes = "Zero-download offline fallback (replaces cloud-leaking default SpeechRecognizer in Phase C)."
        ),
        ModelCatalogSpec(
            id = "silero_vad",
            displayName = "Silero VAD (Shared Pre-Filter)",
            engineFamily = "silero_vad",
            role = "vad",
            approxSizeLabel = "~0.6–2 MB",
            estimatedPeakRamMb = 10,
            requiresTokensTxt = false,
            primaryExtension = ".onnx",
            notes = "Trims dead air before any speech engine runs."
        ),
        ModelCatalogSpec(
            id = "whisper_tiny_q5_1",
            displayName = "whisper.cpp tiny (q5_1)",
            engineFamily = "whisper_cpp",
            role = "speech_asr",
            approxSizeLabel = "~32 MB",
            estimatedPeakRamMb = 270,
            primaryExtension = ".bin",
            notes = "Optional add-on (libwhisper-jni.so not bundled). Falls back to working engine automatically."
        ),
        ModelCatalogSpec(
            id = "whisper_base_q5_1",
            displayName = "whisper.cpp base (q5_1)",
            engineFamily = "whisper_cpp",
            role = "speech_asr",
            approxSizeLabel = "~59.7 MB",
            estimatedPeakRamMb = 388,
            primaryExtension = ".bin",
            notes = "Optional add-on (libwhisper-jni.so not bundled). Falls back to working engine automatically."
        ),
        ModelCatalogSpec(
            id = "whisper_small_q5_1",
            displayName = "whisper.cpp small (q5_1)",
            engineFamily = "whisper_cpp",
            role = "speech_asr",
            approxSizeLabel = "~190 MB",
            estimatedPeakRamMb = 852,
            primaryExtension = ".bin",
            notes = "Optional add-on (libwhisper-jni.so not bundled). Falls back to working engine automatically."
        ),
        ModelCatalogSpec(
            id = "sherpa_sensevoice_int8",
            displayName = "sherpa-onnx SenseVoice (int8)",
            engineFamily = "sherpa_onnx",
            role = "speech_asr",
            approxSizeLabel = "~166 MB archive",
            estimatedPeakRamMb = 730,
            requiresTokensTxt = true,
            primaryExtension = ".onnx",
            notes = "Bundled native runtime READY (v2.0.4). Fast East Asian ASR (KO/ZH/JA/YUE/EN) + tokens.txt."
        ),
        ModelCatalogSpec(
            id = "sherpa_zipformer_ko_int8",
            displayName = "sherpa-onnx Zipformer Korean (int8)",
            engineFamily = "sherpa_onnx",
            role = "word_align",
            approxSizeLabel = "~65–85 MB",
            estimatedPeakRamMb = 260,
            requiresTokensTxt = true,
            primaryExtension = ".onnx",
            notes = "Recommended Korean engine • bundled native runtime READY (v2.0.4) + tokens.txt."
        )
    )
}

data class ModelValidationResult(
    val isValid: Boolean,
    val formatTag: String = "",
    val sizeBytes: Long = 0L,
    val message: String = ""
)

data class MemoryCheckResult(
    val availMemMb: Long,
    val requiredRamMb: Int,
    val isSafe: Boolean,
    val warningMessage: String?
)

data class LocalModelStatus(
    val slot: LocalModelSlot,
    val isInstalled: Boolean,
    val sizeBytes: Long,
    val localPath: String,
    val lastModifiedMs: Long
)

class LocalModelManager(
    private val context: Context,
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()
) {
    /** Isolated ecosystem root: `context.filesDir/ecosystem/`. */
    val ecosystemRootDir: File
        get() = File(context.filesDir, ModelBundleManager.ECOSYSTEM_DIR_NAME).apply { mkdirs() }

    /** Primary isolated model root: `context.filesDir/ecosystem/models/<slotId>/`. */
    val modelsRootDir: File
        get() = ModelBundleManager.modelsDir(ecosystemRootDir)

    /** Legacy roots preserved strictly for non-destructive read fallback. */
    private val legacyModelsDir: File
        get() = File(context.filesDir, "models")

    private val legacyAlignDir: File
        get() = File(context.filesDir, "alignment_models")

    fun modelDirFor(modelId: String): File {
        val safeId = sanitizeModelId(modelId)
        val primary = File(modelsRootDir, safeId)
        if (primary.exists() && primary.listFiles().orEmpty().isNotEmpty()) return primary
        val legacy = File(legacyModelsDir, safeId)
        if (legacy.exists() && legacy.listFiles().orEmpty().isNotEmpty()) return legacy
        return primary.apply { mkdirs() }
    }

    fun fileFor(slot: LocalModelSlot): File {
        val primary = File(File(modelsRootDir, sanitizeModelId(slot.id)), slot.fileName)
        if (primary.exists() && primary.length() > 0L) return primary
        val legacyMod = File(File(legacyModelsDir, sanitizeModelId(slot.id)), slot.fileName)
        if (legacyMod.exists() && legacyMod.length() > 0L) return legacyMod
        val legacy = File(legacyAlignDir, slot.fileName)
        if (legacy.exists() && legacy.length() > 0L) return legacy
        return primary
    }

    fun isSlotVerifiedOnDisk(modelId: String): Boolean {
        val safeId = sanitizeModelId(modelId)
        return ModelBundleManager.isSlotVerified(File(modelsRootDir, safeId))
    }

    fun isInstalled(slot: LocalModelSlot): Boolean {
        val f = fileFor(slot)
        return f.exists() && f.length() > 0L
    }

    fun getStatus(slot: LocalModelSlot): LocalModelStatus {
        val f = fileFor(slot)
        val installed = f.exists() && f.length() > 0L
        return LocalModelStatus(
            slot = slot,
            isInstalled = installed,
            sizeBytes = if (installed) f.length() else 0L,
            localPath = f.absolutePath,
            lastModifiedMs = if (installed) f.lastModified() else 0L
        )
    }

    fun getAllStatuses(): List<LocalModelStatus> = LocalModelSlot.entries.map { getStatus(it) }

    fun totalStorageBytes(): Long {
        val catalogBytes = modelsRootDir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
        val legacyBytes = if (legacyAlignDir.exists()) {
            legacyAlignDir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
        } else {
            0L
        }
        return catalogBytes + legacyBytes
    }

    fun delete(slot: LocalModelSlot): Boolean {
        val primary = File(modelDirFor(slot.id), slot.fileName)
        val primaryPart = File(modelDirFor(slot.id), "${slot.fileName}.part")
        val legacy = File(legacyAlignDir, slot.fileName)
        val legacyPart = File(legacyAlignDir, "${slot.fileName}.part")
        var deleted = false
        listOf(primaryPart, legacyPart).forEach { if (it.exists()) it.delete() }
        if (primary.exists() && primary.delete()) deleted = true
        if (legacy.exists() && legacy.delete()) deleted = true
        return deleted
    }

    fun deleteModelDir(modelId: String): Boolean {
        val safeId = sanitizeModelId(modelId)
        val primary = File(modelsRootDir, safeId)
        val legacy = File(legacyModelsDir, safeId)
        var deleted = false
        if (primary.exists() && primary.deleteRecursively()) deleted = true
        if (legacy.exists() && legacy.deleteRecursively()) deleted = true
        return deleted
    }

    /**
     * Checks device available RAM via [ActivityManager.MemoryInfo] before loading a model
     * (crucial for large custom `whisper-medium` / `large-v3-turbo` `.bin` imports).
     */
    fun checkMemoryForModel(estimatedPeakRamMb: Int): MemoryCheckResult {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val availMb = if (am != null) {
            val info = ActivityManager.MemoryInfo()
            am.getMemoryInfo(info)
            info.availMem / (1024L * 1024L)
        } else {
            0L
        }
        return evaluateMemoryBudget(availMemMb = availMb, estimatedPeakRamMb = estimatedPeakRamMb)
    }

    /**
     * Streams a model file over HTTPS into app-private storage using a `.part` temp file,
     * reporting `[0f..1f]` progress and honoring coroutine cancellation cleanly.
     */
    suspend fun download(
        slot: LocalModelSlot,
        onProgress: (fraction: Float, downloadedBytes: Long, totalBytes: Long) -> Unit = { _, _, _ -> }
    ): Result<LocalModelStatus> = withContext(Dispatchers.IO) {
        val targetDir = modelDirFor(slot.id)
        val partFile = File(targetDir, "${slot.fileName}.part")
        val targetFile = File(targetDir, slot.fileName)
        val call = httpClient.newCall(Request.Builder().url(slot.downloadUrl).build())
        try {
            call.execute().use { response ->
                if (!response.isSuccessful) {
                    val hint = when (response.code) {
                        401, 403 -> "Host rejected download (HTTP ${response.code} — gated or auth required). Use Copy Link, Browser, or Import Local File instead."
                        404 -> "File moved or missing (HTTP 404). Use Copy Link, Browser, or Import Local File instead."
                        else -> "Download failed (HTTP ${response.code}). Use Copy Link, Browser, or Import Local File instead."
                    }
                    return@withContext Result.failure(IllegalStateException(hint))
                }
                val body = response.body ?: return@withContext Result.failure(
                    IllegalStateException("Empty response body from model host.")
                )
                val total = body.contentLength()
                var downloaded = 0L
                val buffer = ByteArray(16 * 1024)
                body.byteStream().use { input ->
                    FileOutputStream(partFile).use { out ->
                        while (true) {
                            coroutineContext.ensureActive()
                            val read = input.read(buffer)
                            if (read < 0) break
                            out.write(buffer, 0, read)
                            downloaded += read
                            val frac = if (total > 0L) (downloaded.toFloat() / total.toFloat()).coerceIn(0f, 1f) else 0f
                            onProgress(frac, downloaded, total)
                        }
                        out.flush()
                    }
                }
                if (partFile.length() <= 0L) {
                    partFile.delete()
                    return@withContext Result.failure(IllegalStateException("Downloaded file was empty."))
                }
                if (slot.fileName.endsWith(".bin", ignoreCase = true)) {
                    val check = validateGgmlBinFile(partFile)
                    if (!check.isValid) {
                        partFile.delete()
                        return@withContext Result.failure(IllegalStateException(check.message))
                    }
                }
                if (targetFile.exists()) targetFile.delete()
                if (!partFile.renameTo(targetFile)) {
                    partFile.copyTo(targetFile, overwrite = true)
                    partFile.delete()
                }
                Result.success(getStatus(slot))
            }
        } catch (ce: CancellationException) {
            call.cancel()
            partFile.delete()
            throw ce
        } catch (t: Throwable) {
            call.cancel()
            partFile.delete()
            Result.failure(t)
        }
    }

    /** Copies a user-selected local model file via Storage Access Framework into `filesDir/models/<id>/`. */
    suspend fun importFromUri(
        slot: LocalModelSlot,
        uri: Uri,
        onProgress: (fraction: Float, copiedBytes: Long) -> Unit = { _, _ -> }
    ): Result<LocalModelStatus> = withContext(Dispatchers.IO) {
        val targetDir = modelDirFor(slot.id)
        val partFile = File(targetDir, "${slot.fileName}.part")
        val targetFile = File(targetDir, slot.fileName)
        try {
            copyUriToFile(uri, partFile, onProgress)
            if (partFile.length() <= 0L) {
                partFile.delete()
                return@withContext Result.failure(IllegalStateException("Selected file is empty."))
            }
            if (slot.fileName.endsWith(".bin", ignoreCase = true)) {
                val check = validateGgmlBinFile(partFile)
                if (!check.isValid) {
                    partFile.delete()
                    return@withContext Result.failure(IllegalStateException(check.message))
                }
            }
            if (targetFile.exists()) targetFile.delete()
            if (!partFile.renameTo(targetFile)) {
                partFile.copyTo(targetFile, overwrite = true)
                partFile.delete()
            }
            Result.success(getStatus(slot))
        } catch (ce: CancellationException) {
            partFile.delete()
            throw ce
        } catch (t: Throwable) {
            partFile.delete()
            Result.failure(t)
        }
    }

    /**
     * Imports a custom whisper.cpp `.bin` file into `context.filesDir/models/<customId>/`,
     * validating non-zero size AND GGML/GGUF magic header bytes before registering.
     */
    suspend fun importCustomBinModel(
        customId: String,
        displayName: String,
        uri: Uri,
        targetFileName: String = "model.bin",
        onProgress: (fraction: Float, copiedBytes: Long) -> Unit = { _, _ -> }
    ): Result<ModelCatalogEntity> = withContext(Dispatchers.IO) {
        val safeId = sanitizeModelId(customId)
        val cleanName = if (targetFileName.endsWith(".bin", ignoreCase = true)) targetFileName else "$targetFileName.bin"
        val dir = modelDirFor(safeId)
        val partFile = File(dir, "$cleanName.part")
        val targetFile = File(dir, cleanName)
        try {
            copyUriToFile(uri, partFile, onProgress)
            val validation = validateGgmlBinFile(partFile)
            if (!validation.isValid) {
                partFile.delete()
                return@withContext Result.failure(IllegalArgumentException(validation.message))
            }
            if (targetFile.exists()) targetFile.delete()
            if (!partFile.renameTo(targetFile)) {
                partFile.copyTo(targetFile, overwrite = true)
                partFile.delete()
            }
            val estRamMb = estimateWhisperPeakRamMb(targetFile.length())
            Result.success(
                ModelCatalogEntity(
                    id = safeId,
                    displayName = displayName.ifBlank { safeId },
                    engineFamily = "whisper_cpp",
                    role = "speech_asr",
                    localPath = dir.absolutePath,
                    sizeBytes = targetFile.length(),
                    estimatedPeakRamMb = estRamMb,
                    isCustom = true,
                    isInstalled = true,
                    isActive = false
                )
            )
        } catch (ce: CancellationException) {
            partFile.delete()
            throw ce
        } catch (t: Throwable) {
            partFile.delete()
            Result.failure(t)
        }
    }

    /**
     * Imports a custom multi-file `.onnx` directory (e.g. SenseVoice or sherpa-onnx Zipformer)
     * into `context.filesDir/models/<customId>/` and validates `.onnx` + companion `tokens.txt`.
     */
    suspend fun importCustomOnnxFiles(
        customId: String,
        displayName: String,
        files: List<Pair<String, Uri>>,
        requiresTokensTxt: Boolean = true,
        role: String = "speech_asr"
    ): Result<ModelCatalogEntity> = withContext(Dispatchers.IO) {
        val safeId = sanitizeModelId(customId)
        val dir = modelDirFor(safeId)
        try {
            files.forEach { (fileName, uri) ->
                coroutineContext.ensureActive()
                val safeName = File(fileName).name
                if (safeName.isNotBlank()) {
                    copyUriToFile(uri, File(dir, safeName))
                }
            }
            val validation = validateOnnxModelDir(dir, requiresTokensTxt = requiresTokensTxt)
            if (!validation.isValid) {
                dir.deleteRecursively()
                return@withContext Result.failure(IllegalArgumentException(validation.message))
            }
            val estRamMb = ((validation.sizeBytes / (1024L * 1024L)) * 3L).toInt().coerceIn(80, 2048)
            Result.success(
                ModelCatalogEntity(
                    id = safeId,
                    displayName = displayName.ifBlank { safeId },
                    engineFamily = if (role == "vad") "silero_vad" else "sherpa_onnx",
                    role = role,
                    localPath = dir.absolutePath,
                    sizeBytes = validation.sizeBytes,
                    estimatedPeakRamMb = estRamMb,
                    isCustom = true,
                    isInstalled = true,
                    isActive = false
                )
            )
        } catch (ce: CancellationException) {
            dir.deleteRecursively()
            throw ce
        } catch (t: Throwable) {
            dir.deleteRecursively()
            Result.failure(t)
        }
    }

    /**
     * Copies all top-level model files from a user-selected SAF `OpenDocumentTree` folder
     * into `context.filesDir/models/<customId>/`, validating `.onnx` + companion `tokens.txt`.
     */
    suspend fun importCustomOnnxTree(
        customId: String,
        displayName: String,
        treeUri: Uri,
        requiresTokensTxt: Boolean = true,
        role: String = "speech_asr"
    ): Result<ModelCatalogEntity> = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        val rootDocId = runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull()
            ?: return@withContext Result.failure(IllegalArgumentException("Could not open selected model folder."))
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, rootDocId)
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE
        )
        val collected = mutableListOf<Pair<String, Uri>>()
        runCatching {
            resolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
                val idIdx = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                val nameIdx = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                val mimeIdx = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_MIME_TYPE)
                while (cursor.moveToNext()) {
                    val docId = cursor.getString(idIdx) ?: continue
                    val name = cursor.getString(nameIdx) ?: continue
                    val mime = cursor.getString(mimeIdx) ?: ""
                    if (mime == DocumentsContract.Document.MIME_TYPE_DIR) continue
                    val lower = name.lowercase()
                    if (lower.endsWith(".onnx") || lower == "tokens.txt" || lower.endsWith(".json") || lower.endsWith(".yaml")) {
                        collected.add(name to DocumentsContract.buildDocumentUriUsingTree(treeUri, docId))
                    }
                }
            }
        }
        if (collected.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("No .onnx or tokens.txt files found in selected folder."))
        }
        importCustomOnnxFiles(
            customId = customId,
            displayName = displayName,
            files = collected,
            requiresTokensTxt = requiresTokensTxt,
            role = role
        )
    }

    /** Resolves a user-visible filename for a SAF document URI via `OpenableColumns.DISPLAY_NAME`. */
    fun resolveDisplayName(uri: Uri): String? = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
    }.getOrNull()

    /**
     * Validates that the files for [entry] actually exist on disk under `localPath` or `models/<id>/`
     * and satisfy the format/header rules for that slot's engine family.
     */
    fun validateSlotFiles(entry: ModelCatalogEntity): ModelValidationResult {
        if (entry.id == ModelRegistry.BUILTIN_SLOT_ID || entry.engineFamily == ModelRegistry.BUILTIN_SLOT_ID) {
            return ModelValidationResult(true, formatTag = "builtin", message = "Built-in Android On-Device STT ready.")
        }
        val dir = if (entry.localPath.isNotBlank()) File(entry.localPath) else File(modelsRootDir, sanitizeModelId(entry.id))
        return when (entry.engineFamily) {
            "whisper_cpp" -> validateWhisperModelDir(dir)
            "sherpa_onnx" -> validateOnnxModelDir(dir, requiresTokensTxt = ModelRegistry.requiresTokensTxtFor(entry))
            "silero_vad" -> validateOnnxModelDir(dir, requiresTokensTxt = false)
            else -> {
                if (dir.isFile && dir.length() > 0L) {
                    ModelValidationResult(true, formatTag = "file", sizeBytes = dir.length(), message = "Valid file.")
                } else if (dir.isDirectory) {
                    val total = dir.listFiles().orEmpty().filter { it.isFile }.sumOf { it.length() }
                    if (total > 0L) ModelValidationResult(true, formatTag = "dir", sizeBytes = total, message = "Valid slot directory.")
                    else ModelValidationResult(false, message = "Slot directory is empty.")
                } else {
                    ModelValidationResult(false, message = "Model files are missing on disk for ${entry.displayName}.")
                }
            }
        }
    }

    /** Reads recorded SHA-256 hex digest from `.verified` marker, falling back to hashing single-file slot dir. */
    fun readSlotVerifiedSha256(slotId: String): String? {
        val dir = modelDirFor(slotId)
        ModelBundleManager.readVerifiedSha256(dir)?.let { return it }
        val files = dir.listFiles().orEmpty().filter { it.isFile && !it.name.startsWith(".") && it.length() > 0L }
        return if (files.size == 1) {
            runCatching { ModelBundleManager.computeSha256(files[0]) }.getOrNull()
        } else null
    }

    /** Streams a SAF URI once to compute its exact `(sizeBytes, sha256Hex)` without buffering in RAM. */
    suspend fun computeSha256AndSizeForUri(uri: Uri): Pair<Long, String>? = withContext(Dispatchers.IO) {
        runCatching {
            val digest = java.security.MessageDigest.getInstance("SHA-256")
            var total = 0L
            val buf = ByteArray(16 * 1024)
            context.contentResolver.openInputStream(uri)?.use { input ->
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    digest.update(buf, 0, n)
                    total += n
                }
            } ?: return@withContext null
            val hex = digest.digest().joinToString("") { "%02x".format(it) }
            total to hex
        }.getOrNull()
    }

    /** Peeks `manifest.json` from a SAF `.zip` bundle URI to auto-detect target `slotId`. */
    suspend fun peekBundleManifestFromUri(uri: Uri): ModelBundleManifest? = withContext(Dispatchers.IO) {
        val tmp = File(ModelBundleManager.stagingDir(ecosystemRootDir), "peek_${System.currentTimeMillis()}.zip")
        try {
            copyUriToFile(uri, tmp)
            ModelBundleManager.peekManifestFromZip(tmp)
        } catch (_: Throwable) {
            null
        } finally {
            tmp.delete()
        }
    }

    /**
     * Slot-targeted SAF file import supporting `.bin`, `.gguf`, `.onnx`, `.zip` (atomic single-bundle),
     * and `.tar.bz2`. Stores strictly inside `filesDir/ecosystem/models/<targetEntry.id>/`, writes
     * a `.verified` marker, and preserves the exact target slot metadata.
     */
    suspend fun importFileIntoSlot(
        targetEntry: ModelCatalogEntity,
        uri: Uri,
        displayFileName: String? = null,
        keepArchive: Boolean = false,
        onProgress: (fraction: Float, copiedBytes: Long) -> Unit = { _, _ -> }
    ): Result<ModelCatalogEntity> = withContext(Dispatchers.IO) {
        val resolvedName = (displayFileName ?: resolveDisplayName(uri)).orEmpty().trim()
        val formatCheck = ModelRegistry.validateImportExtension(resolvedName.ifBlank { null }, targetEntry)
        if (!formatCheck.isCompatible) {
            return@withContext Result.failure(IllegalArgumentException(formatCheck.message))
        }

        val safeId = sanitizeModelId(targetEntry.id)
        val dir = File(modelsRootDir, safeId)
        val stagingRoot = ModelBundleManager.stagingDir(ecosystemRootDir)
        val stagingDir = File(stagingRoot, "${safeId}__staging_${System.currentTimeMillis()}").apply { mkdirs() }
        val ext = formatCheck.detectedExtension.ifEmpty {
            if (targetEntry.engineFamily == "whisper_cpp") ".bin" else ".onnx"
        }

        try {
            when (ext) {
                ".tar.bz2" -> {
                    val archiveFile = File(stagingDir, resolvedName.ifBlank { "model.tar.bz2" })
                    copyUriToFile(uri, archiveFile, onProgress)
                    val isBzip2 = runCatching {
                        FileInputStream(archiveFile).use { stream ->
                            val hdr = ByteArray(3)
                            stream.read(hdr) == 3 && hdr[0] == 'B'.code.toByte() && hdr[1] == 'Z'.code.toByte() && hdr[2] == 'h'.code.toByte()
                        }
                    }.getOrDefault(false)
                    stagingDir.deleteRecursively()
                    return@withContext Result.failure(
                        IllegalArgumentException(
                            if (isBzip2) {
                                "Valid .tar.bz2 archive detected, but in-app bzip2 extraction is not bundled. Re-pack as .zip or extract it to a folder and tap 'Import Folder' on ${targetEntry.displayName}."
                            } else {
                                "Selected file does not have a valid bzip2 (.tar.bz2) header."
                            }
                        )
                    )
                }
                ".zip" -> {
                    stagingDir.deleteRecursively()
                    val stagedZip = File(stagingRoot, "${safeId}_${System.currentTimeMillis()}.zip")
                    copyUriToFile(uri, stagedZip, onProgress)
                    val peeked = ModelBundleManager.peekManifestFromZip(stagedZip)
                    val installRes = ModelBundleManager.installZipBundleAtomically(
                        ecosystemRoot = ecosystemRootDir,
                        stagingArchive = stagedZip,
                        targetSlotId = safeId,
                        expectedSha256 = peeked?.sha256,
                        expectedBytes = peeked?.expectedBytes ?: 0L,
                        keepArchive = keepArchive,
                        validateExtractedDir = { extracted, manifest ->
                            val check = when (manifest?.engine ?: targetEntry.engineFamily) {
                                "whisper_cpp" -> validateWhisperModelDir(extracted)
                                "silero_vad" -> validateOnnxModelDir(extracted, requiresTokensTxt = false)
                                else -> validateOnnxModelDir(
                                    extracted,
                                    requiresTokensTxt = manifest?.requiresTokensTxt ?: ModelRegistry.requiresTokensTxtFor(targetEntry)
                                )
                            }
                            if (check.isValid) Result.success(check.sizeBytes)
                            else Result.failure(IllegalArgumentException(check.message))
                        }
                    )
                    stagedZip.delete()
                    return@withContext installRes.map { outcome ->
                        val updatedRam = if (targetEntry.isCustom) {
                            outcome.manifest?.minRamMb ?: ((outcome.totalBytes / (1024L * 1024L)) * 3L).toInt().coerceIn(80, 2048)
                        } else targetEntry.estimatedPeakRamMb
                        targetEntry.copy(
                            id = targetEntry.id,
                            localPath = outcome.modelDir.absolutePath,
                            sizeBytes = outcome.totalBytes,
                            estimatedPeakRamMb = updatedRam,
                            isInstalled = true,
                            updatedAtMs = System.currentTimeMillis()
                        )
                    }
                }
                else -> {
                    val fallbackName = when (ext) {
                        ".gguf" -> "model.gguf"
                        ".onnx" -> "model.onnx"
                        else -> "model.bin"
                    }
                    val fileName = File(resolvedName).name.takeIf { it.isNotBlank() && it.contains('.') } ?: fallbackName
                    val outFile = File(stagingDir, fileName)
                    copyUriToFile(uri, outFile, onProgress)
                    val sha = ModelBundleManager.computeSha256(outFile)
                    val validation = when (targetEntry.engineFamily) {
                        "whisper_cpp" -> validateWhisperModelDir(stagingDir)
                        "sherpa_onnx" -> validateOnnxModelDir(stagingDir, requiresTokensTxt = ModelRegistry.requiresTokensTxtFor(targetEntry))
                        "silero_vad" -> validateOnnxModelDir(stagingDir, requiresTokensTxt = false)
                        else -> {
                            val total = stagingDir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
                            if (total > 0L) ModelValidationResult(true, sizeBytes = total, message = "Imported.")
                            else ModelValidationResult(false, message = "Imported file was empty.")
                        }
                    }
                    if (!validation.isValid) {
                        stagingDir.deleteRecursively()
                        return@withContext Result.failure(IllegalArgumentException(validation.message))
                    }
                    replaceDirectoryContents(stagingDir, dir)
                    ModelBundleManager.writeVerifiedMarker(dir, safeId, validation.sizeBytes, sha)
                    val updatedRam = if (targetEntry.engineFamily == "whisper_cpp") {
                        estimateWhisperPeakRamMb(validation.sizeBytes)
                    } else if (targetEntry.isCustom) {
                        ((validation.sizeBytes / (1024L * 1024L)) * 3L).toInt().coerceIn(80, 2048)
                    } else {
                        targetEntry.estimatedPeakRamMb
                    }
                    Result.success(
                        targetEntry.copy(
                            id = targetEntry.id,
                            localPath = dir.absolutePath,
                            sizeBytes = validation.sizeBytes,
                            estimatedPeakRamMb = updatedRam,
                            isInstalled = true,
                            updatedAtMs = System.currentTimeMillis()
                        )
                    )
                }
            }
        } catch (ce: CancellationException) {
            stagingDir.deleteRecursively()
            throw ce
        } catch (t: Throwable) {
            stagingDir.deleteRecursively()
            Result.failure(t)
        }
    }

    /**
     * Slot-targeted SAF folder import (`OpenDocumentTree`). Always stores into `filesDir/models/<targetEntry.id>/`
     * and preserves the exact target slot metadata.
     */
    suspend fun importFolderIntoSlot(
        targetEntry: ModelCatalogEntity,
        treeUri: Uri
    ): Result<ModelCatalogEntity> = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        val rootDocId = runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull()
            ?: return@withContext Result.failure(IllegalArgumentException("Could not open selected model folder."))
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, rootDocId)
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE
        )
        val collected = mutableListOf<Pair<String, Uri>>()
        runCatching {
            resolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
                val idIdx = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                val nameIdx = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                val mimeIdx = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_MIME_TYPE)
                while (cursor.moveToNext()) {
                    val docId = cursor.getString(idIdx) ?: continue
                    val name = cursor.getString(nameIdx) ?: continue
                    val mime = cursor.getString(mimeIdx) ?: ""
                    if (mime == DocumentsContract.Document.MIME_TYPE_DIR) continue
                    val lower = name.lowercase(Locale.US)
                    if (lower.endsWith(".onnx") || lower.endsWith(".bin") || lower.endsWith(".gguf") ||
                        lower == "tokens.txt" || lower.endsWith(".json") || lower.endsWith(".yaml")
                    ) {
                        collected.add(name to DocumentsContract.buildDocumentUriUsingTree(treeUri, docId))
                    }
                }
            }
        }
        if (collected.isEmpty()) {
            return@withContext Result.failure(
                IllegalArgumentException("No supported model files (.onnx, .bin, .gguf, tokens.txt) found in selected folder.")
            )
        }

        val safeId = sanitizeModelId(targetEntry.id)
        val dir = File(modelsRootDir, safeId)
        val stagingDir = File(modelsRootDir, "${safeId}__staging_${System.currentTimeMillis()}").apply { mkdirs() }
        try {
            collected.forEach { (fileName, fileUri) ->
                coroutineContext.ensureActive()
                val safeName = File(fileName).name
                if (safeName.isNotBlank()) {
                    copyUriToFile(fileUri, File(stagingDir, safeName))
                }
            }
            val validation = when (targetEntry.engineFamily) {
                "whisper_cpp" -> validateWhisperModelDir(stagingDir)
                "silero_vad" -> validateOnnxModelDir(stagingDir, requiresTokensTxt = false)
                else -> validateOnnxModelDir(stagingDir, requiresTokensTxt = ModelRegistry.requiresTokensTxtFor(targetEntry))
            }
            if (!validation.isValid) {
                stagingDir.deleteRecursively()
                return@withContext Result.failure(IllegalArgumentException(validation.message))
            }
            replaceDirectoryContents(stagingDir, dir)
            ModelBundleManager.writeVerifiedMarker(dir, safeId, validation.sizeBytes)
            Result.success(
                targetEntry.copy(
                    id = targetEntry.id,
                    localPath = dir.absolutePath,
                    sizeBytes = validation.sizeBytes,
                    isInstalled = true,
                    updatedAtMs = System.currentTimeMillis()
                )
            )
        } catch (ce: CancellationException) {
            stagingDir.deleteRecursively()
            throw ce
        } catch (t: Throwable) {
            stagingDir.deleteRecursively()
            Result.failure(t)
        }
    }

    /**
     * Moves all files from `models/<sourceSlotId>/` into `models/<destSlotId>/` without re-downloading.
     */
    suspend fun moveSlotFiles(sourceSlotId: String, destSlotId: String): Result<Pair<File, Long>> =
        withContext(Dispatchers.IO) {
            val srcDir = File(modelsRootDir, sanitizeModelId(sourceSlotId))
            val dstDir = File(modelsRootDir, sanitizeModelId(destSlotId))
            if (!srcDir.exists() || !srcDir.isDirectory) {
                return@withContext Result.failure(IllegalStateException("Source slot files not found on disk."))
            }
            val files = srcDir.listFiles().orEmpty().filter { it.isFile && it.length() > 0L }
            if (files.isEmpty()) {
                return@withContext Result.failure(IllegalStateException("Source slot folder is empty."))
            }
            runCatching {
                if (dstDir.exists()) dstDir.deleteRecursively()
                dstDir.mkdirs()
                var total = 0L
                files.forEach { file ->
                    val target = File(dstDir, file.name)
                    if (!file.renameTo(target)) {
                        file.copyTo(target, overwrite = true)
                        file.delete()
                    }
                    total += target.length()
                }
                srcDir.deleteRecursively()
                dstDir to total
            }
        }

    private fun replaceDirectoryContents(stagingDir: File, targetDir: File) {
        if (targetDir.exists()) targetDir.deleteRecursively()
        if (!stagingDir.renameTo(targetDir)) {
            targetDir.mkdirs()
            stagingDir.copyRecursively(targetDir, overwrite = true)
            stagingDir.deleteRecursively()
        }
    }

    private fun flattenSingleNestedDir(root: File) {
        val entries = root.listFiles().orEmpty()
        if (entries.size == 1 && entries[0].isDirectory) {
            val nested = entries[0]
            nested.listFiles().orEmpty().forEach { child ->
                val dest = File(root, child.name)
                if (!child.renameTo(dest)) {
                    child.copyTo(dest, overwrite = true)
                    child.delete()
                }
            }
            nested.deleteRecursively()
        }
    }

    private suspend fun copyUriToFile(
        uri: Uri,
        destination: File,
        onProgress: (fraction: Float, copiedBytes: Long) -> Unit = { _, _ -> }
    ) {
        val resolver = context.contentResolver
        val input = resolver.openInputStream(uri)
            ?: throw IllegalStateException("Could not open selected file.")
        var copied = 0L
        val buffer = ByteArray(16 * 1024)
        input.use { stream ->
            FileOutputStream(destination).use { out ->
                while (true) {
                    coroutineContext.ensureActive()
                    val read = stream.read(buffer)
                    if (read < 0) break
                    out.write(buffer, 0, read)
                    copied += read
                    onProgress(0f, copied)
                }
                out.flush()
            }
        }
    }

    companion object {
        // Known whisper.cpp / GGML magic headers (ASCII both endiannesses):
        // 'ggml' (0x67676d6c), 'lmgg' (little-endian), 'ggjt', 'tjgg', 'ggmf', 'fmgg', 'ggla', 'algg', 'GGUF'
        private val VALID_GGML_MAGICS = setOf(
            "ggml", "lmgg",
            "ggjt", "tjgg",
            "ggmf", "fmgg",
            "ggla", "algg",
            "GGUF", "FUGG"
        )

        private const val SAFETY_HEADROOM_MB = 256L

        fun sanitizeModelId(raw: String): String =
            raw.trim()
                .lowercase()
                .replace(Regex("[^a-z0-9_-]"), "_")
                .trim('_')
                .ifBlank { "custom_model" }
                .take(48)

        /** Validates GGML/GGUF `.bin` magic header bytes before native JNI ever touches the file. */
        fun validateGgmlBinFile(file: File): ModelValidationResult {
            if (!file.exists() || !file.isFile) {
                return ModelValidationResult(false, message = "Model file does not exist.")
            }
            val size = file.length()
            if (size < 16L) {
                return ModelValidationResult(false, sizeBytes = size, message = "Model file is empty or truncated (< 16 bytes).")
            }
            val header = ByteArray(4)
            val read = runCatching {
                FileInputStream(file).use { it.read(header) }
            }.getOrDefault(0)
            if (read < 4) {
                return ModelValidationResult(false, sizeBytes = size, message = "Could not read .bin header bytes.")
            }
            val magic = String(header, Charsets.ISO_8859_1)
            return if (magic in VALID_GGML_MAGICS) {
                ModelValidationResult(
                    isValid = true,
                    formatTag = magic.lowercase(),
                    sizeBytes = size,
                    message = "Valid GGML/GGUF header ($magic)."
                )
            } else {
                ModelValidationResult(
                    isValid = false,
                    sizeBytes = size,
                    message = "Invalid whisper.cpp .bin magic header (expected ggml/ggjt/ggmf/ggla/GGUF)."
                )
            }
        }

        /** Validates an `.onnx` model directory and enforces companion `tokens.txt` when required. */
        fun validateOnnxModelDir(dir: File, requiresTokensTxt: Boolean): ModelValidationResult {
            if (!dir.exists() || !dir.isDirectory) {
                return ModelValidationResult(false, message = "Model directory does not exist.")
            }
            val files = dir.listFiles().orEmpty().filter { it.isFile }
            val onnxFiles = files.filter { it.name.endsWith(".onnx", ignoreCase = true) && it.length() > 0L }
            if (onnxFiles.isEmpty()) {
                return ModelValidationResult(false, message = "No non-empty .onnx model file found in folder.")
            }
            if (requiresTokensTxt) {
                val hasTokens = files.any { it.name.equals("tokens.txt", ignoreCase = true) && it.length() > 0L }
                if (!hasTokens) {
                    return ModelValidationResult(
                        isValid = false,
                        message = "Missing required companion tokens.txt file for sherpa-onnx / SenseVoice model."
                    )
                }
            }
            val totalSize = files.sumOf { it.length() }
            return ModelValidationResult(
                isValid = true,
                formatTag = if (requiresTokensTxt) "onnx+tokens" else "onnx",
                sizeBytes = totalSize,
                message = "Valid ONNX model directory (${formatBytes(totalSize)})."
            )
        }

        /** Validates a whisper.cpp directory or file containing a `.bin` or `.gguf` model with valid GGML/GGUF magic bytes. */
        fun validateWhisperModelDir(dirOrFile: File): ModelValidationResult {
            if (!dirOrFile.exists()) {
                return ModelValidationResult(false, message = "Model file or directory does not exist on disk.")
            }
            val modelFile = if (dirOrFile.isFile) {
                dirOrFile
            } else {
                dirOrFile.listFiles().orEmpty().firstOrNull {
                    it.isFile && (it.name.endsWith(".bin", ignoreCase = true) || it.name.endsWith(".gguf", ignoreCase = true)) && it.length() > 0L
                }
            } ?: return ModelValidationResult(false, message = "No non-empty .bin or .gguf model file found in slot directory.")
            return validateGgmlBinFile(modelFile)
        }

        /** Extracts a `.zip` archive into [targetDir] with strict canonical-path zip-slip protection. */
        fun extractZipSafely(zipFile: File, targetDir: File): Result<Int> = runCatching {
            val canonicalRoot = targetDir.canonicalPath + File.separator
            var extractedCount = 0
            ZipInputStream(FileInputStream(zipFile)).use { zis ->
                val buf = ByteArray(16 * 1024)
                var entry = zis.nextEntry
                while (entry != null) {
                    val outFile = File(targetDir, entry.name)
                    if (!outFile.canonicalPath.startsWith(canonicalRoot)) {
                        throw SecurityException("Unsafe archive path blocked: ${entry.name}")
                    }
                    if (entry.isDirectory) {
                        outFile.mkdirs()
                    } else {
                        outFile.parentFile?.mkdirs()
                        FileOutputStream(outFile).use { fos ->
                            while (true) {
                                val read = zis.read(buf)
                                if (read < 0) break
                                fos.write(buf, 0, read)
                            }
                            fos.flush()
                        }
                        extractedCount++
                    }
                    zis.closeEntry()
                    entry = zis.nextEntry
                }
            }
            if (extractedCount == 0) {
                throw IllegalArgumentException("Archive contained no model files.")
            }
            extractedCount
        }

        /** Pure helper evaluating whether [availMemMb] safely accommodates [estimatedPeakRamMb] + headroom. */
        fun evaluateMemoryBudget(availMemMb: Long, estimatedPeakRamMb: Int): MemoryCheckResult {
            if (availMemMb <= 0L) {
                return MemoryCheckResult(
                    availMemMb = 0L,
                    requiredRamMb = estimatedPeakRamMb,
                    isSafe = estimatedPeakRamMb <= 900,
                    warningMessage = if (estimatedPeakRamMb > 900) {
                        "Large model (~${estimatedPeakRamMb} MB peak RAM) — verify device has plenty of free RAM."
                    } else null
                )
            }
            val neededWithHeadroom = estimatedPeakRamMb.toLong() + SAFETY_HEADROOM_MB
            val safe = availMemMb >= neededWithHeadroom
            val warning = if (!safe) {
                "Low free RAM (${availMemMb} MB available, ~${estimatedPeakRamMb} MB needed plus headroom). Loading this model may crash on 6 GB devices."
            } else {
                null
            }
            return MemoryCheckResult(
                availMemMb = availMemMb,
                requiredRamMb = estimatedPeakRamMb,
                isSafe = safe,
                warningMessage = warning
            )
        }

        fun estimateWhisperPeakRamMb(fileSizeBytes: Long): Int {
            val sizeMb = (fileSizeBytes / (1024L * 1024L)).coerceAtLeast(10L)
            return when {
                sizeMb <= 45L -> 270
                sizeMb <= 95L -> 388
                sizeMb <= 260L -> 852
                sizeMb <= 600L -> 1550
                else -> 2400
            }
        }

        fun formatBytes(bytes: Long): String = when {
            bytes <= 0L -> "0 B"
            bytes < 1024L -> "$bytes B"
            bytes < 1024L * 1024L -> "%.1f KB".format(bytes / 1024.0)
            else -> "%.1f MB".format(bytes / (1024.0 * 1024.0))
        }
    }
}

