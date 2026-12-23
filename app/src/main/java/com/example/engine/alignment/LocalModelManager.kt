package com.example.engine.alignment

import android.app.ActivityManager
import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import com.example.data.db.ModelCatalogEntity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit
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
        displayName = "sherpa-onnx Korean int8 Model",
        fileName = "sherpa_ko_encoder_int8.onnx",
        approxSizeLabel = "~65–85 MB",
        downloadUrl = "https://huggingface.co/csukuangfj/sherpa-onnx-zipformer-korean-2024-06-24/resolve/main/encoder-epoch-99-avg-1.int8.onnx",
        safMimeTypes = arrayOf("application/octet-stream", "*/*"),
        compatibilityNote = "Requires 16 KB page-aligned sherpa-onnx v1.12.10+ AAR (Android 15+/16 ready)."
    ),
    SHERPA_ONNX_TOKENS(
        id = "sherpa_onnx_tokens",
        engine = WordSyncEngine.SHERPA_ONNX,
        displayName = "sherpa-onnx Tokens Vocab",
        fileName = "sherpa_ko_tokens.txt",
        approxSizeLabel = "< 1 MB",
        downloadUrl = "https://huggingface.co/csukuangfj/sherpa-onnx-zipformer-korean-2024-06-24/resolve/main/tokens.txt",
        safMimeTypes = arrayOf("text/plain", "*/*"),
        compatibilityNote = "Token vocabulary paired with the Korean int8 encoder."
    ),
    WHISPER_GGML_TINY(
        id = "whisper_ggml_tiny",
        engine = WordSyncEngine.WHISPER_CPP,
        displayName = "whisper.cpp ggml-tiny (Multilingual)",
        fileName = "ggml-tiny-q5_1.bin",
        approxSizeLabel = "~32 MB",
        downloadUrl = "https://huggingface.co/ggerganov/whisper.cpp/resolve/main/ggml-tiny-q5_1.bin",
        safMimeTypes = arrayOf("application/octet-stream", "*/*"),
        compatibilityNote = "Quantized q5_1 multilingual (Korean + English). ARM CPU runs with -nfa (flash attention OFF)."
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
            notes = "Fastest CPU check on older phones (-nfa). Weaker on Korean batchim."
        ),
        ModelCatalogSpec(
            id = "whisper_base_q5_1",
            displayName = "whisper.cpp base (q5_1)",
            engineFamily = "whisper_cpp",
            role = "speech_asr",
            approxSizeLabel = "~59.7 MB",
            estimatedPeakRamMb = 388,
            primaryExtension = ".bin",
            notes = "Recommended lightweight default (language parameterized, defaults to 'ko')."
        ),
        ModelCatalogSpec(
            id = "whisper_small_q5_1",
            displayName = "whisper.cpp small (q5_1)",
            engineFamily = "whisper_cpp",
            role = "speech_asr",
            approxSizeLabel = "~190 MB",
            estimatedPeakRamMb = 852,
            primaryExtension = ".bin",
            notes = "Optional higher-accuracy download for tougher or noisy speech."
        ),
        ModelCatalogSpec(
            id = "sherpa_sensevoice_int8",
            displayName = "sherpa-onnx SenseVoice (int8)",
            engineFamily = "sherpa_onnx",
            role = "speech_asr",
            approxSizeLabel = "~226–239 MB",
            estimatedPeakRamMb = 730,
            requiresTokensTxt = true,
            primaryExtension = ".onnx",
            notes = "Fast East Asian specialist (KO/ZH/JA/YUE/EN). Requires companion tokens.txt."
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
            notes = "Forced word alignment for Song Studio. Requires companion tokens.txt."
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
    /** Unified private root: `context.filesDir/models/<id>/` (hidden from media scanners & other apps). */
    val modelsRootDir: File
        get() = File(context.filesDir, "models").apply { mkdirs() }

    /** Legacy folder preserved strictly for non-destructive read fallback. */
    private val legacyAlignDir: File
        get() = File(context.filesDir, "alignment_models")

    fun modelDirFor(modelId: String): File {
        val safeId = sanitizeModelId(modelId)
        return File(modelsRootDir, safeId).apply { mkdirs() }
    }

    fun fileFor(slot: LocalModelSlot): File {
        val primary = File(modelDirFor(slot.id), slot.fileName)
        if (primary.exists() && primary.length() > 0L) return primary
        val legacy = File(legacyAlignDir, slot.fileName)
        if (legacy.exists() && legacy.length() > 0L) return legacy
        return primary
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
        val dir = File(modelsRootDir, sanitizeModelId(modelId))
        return if (dir.exists()) dir.deleteRecursively() else false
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
                    return@withContext Result.failure(
                        IllegalStateException("Download failed (HTTP ${response.code}). You can import the file locally via SAF instead.")
                    )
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

