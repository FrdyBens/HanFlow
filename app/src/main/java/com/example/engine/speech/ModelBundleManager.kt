package com.example.engine.speech

import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.Locale
import java.util.zip.ZipInputStream

/**
 * Self-contained manifest stored inside every single-bundle model archive (`manifest.json`)
 * and verified on disk inside `filesDir/ecosystem/models/<slotId>/`.
 */
data class ModelBundleManifest(
    val schemaVersion: Int = 1,
    val slotId: String,
    val engine: String,               // "sherpa_onnx" | "whisper_cpp" | "silero_vad"
    val version: String = "1.0.0",
    val displayName: String = "",
    val expectedBytes: Long = 0L,
    val sha256: String = "",
    val minRamMb: Int = 256,
    val supportsStreaming: Boolean = false,
    val supportsAlignment: Boolean = true,
    val requiresTokensTxt: Boolean = true
) {
    fun toJsonString(): String = JSONObject().apply {
        put("schemaVersion", schemaVersion)
        put("slotId", slotId)
        put("engine", engine)
        put("version", version)
        put("displayName", displayName)
        put("expectedBytes", expectedBytes)
        put("sha256", sha256)
        put("minRamMb", minRamMb)
        put("supportsStreaming", supportsStreaming)
        put("supportsAlignment", supportsAlignment)
        put("requiresTokensTxt", requiresTokensTxt)
    }.toString(2)

    companion object {
        fun fromJson(raw: String): Result<ModelBundleManifest> = runCatching {
            val obj = JSONObject(raw)
            val slotId = obj.optString("slotId").trim()
            require(slotId.isNotEmpty()) { "manifest.json is missing required 'slotId'." }
            val engine = obj.optString("engine").trim()
            require(engine.isNotEmpty()) { "manifest.json is missing required 'engine'." }
            ModelBundleManifest(
                schemaVersion = obj.optInt("schemaVersion", 1),
                slotId = slotId,
                engine = engine,
                version = obj.optString("version", "1.0.0"),
                displayName = obj.optString("displayName", ""),
                expectedBytes = obj.optLong("expectedBytes", 0L),
                sha256 = obj.optString("sha256", "").lowercase(Locale.US),
                minRamMb = obj.optInt("minRamMb", 256),
                supportsStreaming = obj.optBoolean("supportsStreaming", false),
                supportsAlignment = obj.optBoolean("supportsAlignment", true),
                requiresTokensTxt = obj.optBoolean("requiresTokensTxt", engine == "sherpa_onnx")
            )
        }
    }
}

data class BundleInstallOutcome(
    val slotId: String,
    val modelDir: File,
    val manifest: ModelBundleManifest?,
    val sha256: String,
    val totalBytes: Long,
    val verifiedMarkerFile: File,
    val stagingDeleted: Boolean
)

/**
 * Pure-Kotlin atomic single-bundle manager operating on:
 * - `ecosystemRoot/staging/` (temporary download/import staging archives)
 * - `ecosystemRoot/models/<slotId>/` (verified extracted files + `manifest.json` + `.verified`)
 * - `ecosystemRoot/archives/` (optional retained source bundle when `keepArchive = true`)
 */
object ModelBundleManager {
    const val ECOSYSTEM_DIR_NAME = "ecosystem"
    const val MODELS_SUBDIR = "models"
    const val STAGING_SUBDIR = "staging"
    const val ARCHIVES_SUBDIR = "archives"
    const val MANIFEST_FILE_NAME = "manifest.json"
    const val VERIFIED_MARKER_NAME = ".verified"

    fun modelsDir(ecosystemRoot: File): File = File(ecosystemRoot, MODELS_SUBDIR).apply { mkdirs() }
    fun stagingDir(ecosystemRoot: File): File = File(ecosystemRoot, STAGING_SUBDIR).apply { mkdirs() }
    fun archivesDir(ecosystemRoot: File): File = File(ecosystemRoot, ARCHIVES_SUBDIR).apply { mkdirs() }
    fun slotDir(ecosystemRoot: File, slotId: String): File = File(modelsDir(ecosystemRoot), slotId)

    /** Returns the canonical single-archive bundle name for each official model slot. */
    fun canonicalBundleFileName(slotId: String): String = when (slotId) {
        "sherpa_zipformer_ko_int8" -> "hanflow-pack-sherpa-zipformer-ko-int8.zip"
        "sherpa_sensevoice_int8" -> "hanflow-pack-sherpa-sensevoice-int8.zip"
        "silero_vad" -> "hanflow-pack-silero-vad.zip"
        "whisper_tiny_q5_1" -> "hanflow-pack-whisper-tiny-q5_1.bin"
        "whisper_base_q5_1" -> "hanflow-pack-whisper-base-q5_1.bin"
        "whisper_small_q5_1" -> "hanflow-pack-whisper-small-q5_1.bin"
        else -> "hanflow-pack-$slotId.zip"
    }

    /** True if the slot directory contains a non-empty `.verified` marker written after atomic install. */
    fun isSlotVerified(slotDir: File): Boolean {
        val marker = File(slotDir, VERIFIED_MARKER_NAME)
        return marker.exists() && marker.isFile && marker.length() > 0L
    }

    fun readManifest(slotDir: File): ModelBundleManifest? {
        val f = File(slotDir, MANIFEST_FILE_NAME)
        if (!f.exists() || !f.isFile) return null
        return runCatching { ModelBundleManifest.fromJson(f.readText(Charsets.UTF_8)).getOrNull() }.getOrNull()
    }

    /** Reads the recorded SHA-256 hex digest from `.verified` if present. */
    fun readVerifiedSha256(slotDir: File): String? {
        val f = File(slotDir, VERIFIED_MARKER_NAME)
        if (!f.exists() || !f.isFile) return null
        return runCatching {
            val sha = JSONObject(f.readText(Charsets.UTF_8)).optString("sha256", "").trim().lowercase(Locale.US)
            sha.takeIf { it.isNotEmpty() }
        }.getOrNull()
    }

    /** Peeks inside a `.zip` archive to auto-detect `manifest.json` (`slotId`, `engine`, `sha256`, etc.). */
    fun peekManifestFromZip(zipFile: File): ModelBundleManifest? = runCatching {
        ZipInputStream(FileInputStream(zipFile)).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                val baseName = File(entry.name).name
                if (!entry.isDirectory && baseName.equals(MANIFEST_FILE_NAME, ignoreCase = true)) {
                    val bytes = zis.readBytes()
                    return@runCatching ModelBundleManifest.fromJson(String(bytes, Charsets.UTF_8)).getOrNull()
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
            null
        }
    }.getOrNull()

    /** Computes lowercase hex SHA-256 of a file using streaming 16 KB reads (low RAM). */
    fun computeSha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val buf = ByteArray(16 * 1024)
        FileInputStream(file).use { input ->
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                digest.update(buf, 0, n)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    /**
     * Atomically verifies a staged bundle archive (SHA-256 & optional byte count), extracts into
     * `ecosystemRoot/models/<slotId>/`, writes `.verified`, and deletes staging (unless [keepArchive] is true).
     */
    fun installZipBundleAtomically(
        ecosystemRoot: File,
        stagingArchive: File,
        targetSlotId: String,
        expectedSha256: String? = null,
        expectedBytes: Long = 0L,
        keepArchive: Boolean = false,
        validateExtractedDir: (File, ModelBundleManifest?) -> Result<Long>
    ): Result<BundleInstallOutcome> {
        if (!stagingArchive.exists() || stagingArchive.length() <= 0L) {
            return Result.failure(IllegalArgumentException("Staging bundle archive is missing or empty."))
        }
        val actualBytes = stagingArchive.length()
        if (expectedBytes > 0L && actualBytes != expectedBytes) {
            return Result.failure(
                IllegalArgumentException("Bundle size mismatch (expected $expectedBytes bytes, got $actualBytes bytes).")
            )
        }
        val actualSha = computeSha256(stagingArchive)
        val normExpected = expectedSha256?.trim()?.lowercase(Locale.US).orEmpty()
        if (normExpected.isNotEmpty() && actualSha != normExpected) {
            return Result.failure(
                IllegalArgumentException("SHA-256 verification failed for bundle archive. File may be corrupted or tampered.")
            )
        }

        val peeked = peekManifestFromZip(stagingArchive)
        val extractDir = File(stagingDir(ecosystemRoot), "${targetSlotId}_extract_${System.currentTimeMillis()}").apply {
            mkdirs()
        }
        return try {
            val canonicalRoot = extractDir.canonicalPath + File.separator
            ZipInputStream(FileInputStream(stagingArchive)).use { zis ->
                val buf = ByteArray(16 * 1024)
                var entry = zis.nextEntry
                var count = 0
                while (entry != null) {
                    val outFile = File(extractDir, entry.name)
                    if (!outFile.canonicalPath.startsWith(canonicalRoot)) {
                        throw SecurityException("Blocked unsafe path in bundle archive: ${entry.name}")
                    }
                    if (entry.isDirectory) {
                        outFile.mkdirs()
                    } else {
                        outFile.parentFile?.mkdirs()
                        FileOutputStream(outFile).use { fos ->
                            while (true) {
                                val r = zis.read(buf)
                                if (r < 0) break
                                fos.write(buf, 0, r)
                            }
                            fos.flush()
                        }
                        count++
                    }
                    zis.closeEntry()
                    entry = zis.nextEntry
                }
                if (count == 0) {
                    throw IllegalArgumentException("Bundle archive contained no files.")
                }
            }

            // Flatten a single wrapping folder if present (common in exported GitHub/HF archives)
            flattenSingleWrapperDir(extractDir)

            val manifestOnDisk = readManifest(extractDir) ?: peeked
            val totalExtractedBytes = validateExtractedDir(extractDir, manifestOnDisk).getOrElse { err ->
                extractDir.deleteRecursively()
                return Result.failure(err)
            }

            // Atomic directory swap into `ecosystem/models/<targetSlotId>/`
            val finalDir = slotDir(ecosystemRoot, targetSlotId)
            val backupDir = File(stagingDir(ecosystemRoot), "${targetSlotId}_prev_${System.currentTimeMillis()}")
            if (finalDir.exists()) {
                finalDir.renameTo(backupDir)
            }
            if (!extractDir.renameTo(finalDir)) {
                finalDir.mkdirs()
                extractDir.copyRecursively(finalDir, overwrite = true)
                extractDir.deleteRecursively()
            }
            if (backupDir.exists()) backupDir.deleteRecursively()

            // Write `.verified` marker with provenance metadata
            val markerFile = File(finalDir, VERIFIED_MARKER_NAME)
            markerFile.writeText(
                JSONObject().apply {
                    put("slotId", targetSlotId)
                    put("sha256", actualSha)
                    put("archiveBytes", actualBytes)
                    put("extractedBytes", totalExtractedBytes)
                    put("verifiedAtMs", System.currentTimeMillis())
                }.toString(2),
                Charsets.UTF_8
            )

            // Optionally keep or delete staging archive
            val deleted = if (keepArchive) {
                val saved = File(archivesDir(ecosystemRoot), canonicalBundleFileName(targetSlotId))
                if (saved.exists()) saved.delete()
                if (!stagingArchive.renameTo(saved)) {
                    stagingArchive.copyTo(saved, overwrite = true)
                    stagingArchive.delete()
                }
                false
            } else {
                stagingArchive.delete()
            }

            Result.success(
                BundleInstallOutcome(
                    slotId = targetSlotId,
                    modelDir = finalDir,
                    manifest = manifestOnDisk,
                    sha256 = actualSha,
                    totalBytes = totalExtractedBytes,
                    verifiedMarkerFile = markerFile,
                    stagingDeleted = deleted
                )
            )
        } catch (t: Throwable) {
            extractDir.deleteRecursively()
            Result.failure(t)
        }
    }

    /** Writes a `.verified` marker after a verified single-file (`.bin`/`.gguf`/`.onnx`) or folder install. */
    fun writeVerifiedMarker(
        slotDir: File,
        slotId: String,
        totalBytes: Long,
        sha256: String = ""
    ): File {
        val marker = File(slotDir, VERIFIED_MARKER_NAME)
        marker.writeText(
            JSONObject().apply {
                put("slotId", slotId)
                put("sha256", sha256)
                put("extractedBytes", totalBytes)
                put("verifiedAtMs", System.currentTimeMillis())
            }.toString(2),
            Charsets.UTF_8
        )
        return marker
    }

    /** Finds Zipformer transducer ONNX model files (`encoder`, `decoder`, `joiner`) inside a directory. */
    data class TransducerFiles(
        val encoder: File,
        val decoder: File,
        val joiner: File,
        val tokens: File
    )

    fun findTransducerFiles(dir: File): TransducerFiles? {
        val files = dir.listFiles().orEmpty().filter { it.isFile && it.length() > 0L }
        val tokens = files.firstOrNull { it.name.equals("tokens.txt", ignoreCase = true) } ?: return null
        val onnx = files.filter { it.name.endsWith(".onnx", ignoreCase = true) }
        val enc = onnx.firstOrNull { it.name.contains("encoder", ignoreCase = true) } ?: return null
        val dec = onnx.firstOrNull { it.name.contains("decoder", ignoreCase = true) } ?: return null
        val join = onnx.firstOrNull { it.name.contains("joiner", ignoreCase = true) } ?: return null
        return TransducerFiles(enc, dec, join, tokens)
    }

    /** Finds SenseVoice / single-file ONNX ASR model + `tokens.txt` inside a directory. */
    data class SingleOnnxFiles(val model: File, val tokens: File)

    fun findSenseVoiceFiles(dir: File): SingleOnnxFiles? {
        val files = dir.listFiles().orEmpty().filter { it.isFile && it.length() > 0L }
        val tokens = files.firstOrNull { it.name.equals("tokens.txt", ignoreCase = true) } ?: return null
        val onnx = files.filter { it.name.endsWith(".onnx", ignoreCase = true) }
        val preferred = onnx.firstOrNull { it.name.contains("model", ignoreCase = true) && it.name.contains("int8", ignoreCase = true) }
            ?: onnx.firstOrNull { it.name.contains("model", ignoreCase = true) }
            ?: onnx.firstOrNull()
            ?: return null
        return SingleOnnxFiles(preferred, tokens)
    }

    private fun flattenSingleWrapperDir(root: File) {
        val children = root.listFiles().orEmpty()
        if (children.size == 1 && children[0].isDirectory) {
            val nested = children[0]
            nested.listFiles().orEmpty().forEach { item ->
                val target = File(root, item.name)
                if (!item.renameTo(target)) {
                    item.copyTo(target, overwrite = true)
                    item.delete()
                }
            }
            nested.deleteRecursively()
        }
    }
}
