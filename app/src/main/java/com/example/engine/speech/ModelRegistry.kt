package com.example.engine.speech

import com.example.data.db.ModelCatalogEntity
import com.example.engine.alignment.ModelCatalog
import com.example.engine.alignment.ModelCatalogSpec
import java.util.Locale

/**
 * Result of validating a selected file or folder name against a target model slot.
 */
data class SlotFormatCheck(
    val isCompatible: Boolean,
    val detectedExtension: String,
    val message: String
)

/**
 * Canonical slot metadata & pure-Kotlin routing rules for the Offline AI Models Manager.
 * Guarantees imports always target an explicit `slotId` (never silently falling back to `custom`)
 * and keeps slot validation, custom-slot allocation, and reassignment rules unit-testable.
 */
object ModelRegistry {
    const val BUILTIN_SLOT_ID = "android_on_device"
    const val CUSTOM_SLOT_PREFIX = "custom_slot_"

    val WHISPER_EXTENSIONS = listOf(".bin", ".gguf")
    val ONNX_EXTENSIONS = listOf(".onnx", ".zip", ".tar.bz2")
    val ALL_IMPORT_EXTENSIONS = listOf(".bin", ".gguf", ".onnx", ".zip", ".tar.bz2")

    fun findOfficialSpec(slotId: String): ModelCatalogSpec? =
        ModelCatalog.officialSpecs.firstOrNull { it.id == slotId }

    fun acceptedExtensionsFor(engineFamily: String, role: String = "speech_asr"): List<String> = when {
        engineFamily == "whisper_cpp" -> WHISPER_EXTENSIONS
        engineFamily == "sherpa_onnx" -> ONNX_EXTENSIONS
        engineFamily == "silero_vad" || role == "vad" -> listOf(".onnx", ".zip")
        else -> ALL_IMPORT_EXTENSIONS
    }

    fun acceptedExtensionsFor(entry: ModelCatalogEntity): List<String> =
        acceptedExtensionsFor(entry.engineFamily, entry.role)

    fun requiresTokensTxtFor(entry: ModelCatalogEntity): Boolean {
        val official = findOfficialSpec(entry.id)
        if (official != null) return official.requiresTokensTxt
        return entry.engineFamily == "sherpa_onnx" && entry.role != "vad"
    }

    /**
     * Resolves an extension from a display filename (handles compound `.tar.bz2`).
     */
    fun extractExtension(fileName: String?): String {
        val lower = fileName?.trim()?.lowercase(Locale.US).orEmpty()
        if (lower.isEmpty()) return ""
        if (lower.endsWith(".tar.bz2")) return ".tar.bz2"
        val dot = lower.lastIndexOf('.')
        return if (dot >= 0 && dot < lower.length - 1) lower.substring(dot) else ""
    }

    /**
     * Validates that a chosen file matches the expected extensions for [targetEntry].
     * When SAF does not expose a filename extension, allows proceeding to magic-byte validation
     * instead of rejecting blindly.
     */
    fun validateImportExtension(
        fileName: String?,
        targetEntry: ModelCatalogEntity
    ): SlotFormatCheck {
        val accepted = acceptedExtensionsFor(targetEntry)
        val ext = extractExtension(fileName)
        if (ext.isEmpty()) {
            return SlotFormatCheck(
                isCompatible = true,
                detectedExtension = "",
                message = "No filename extension detected — validating binary header for ${targetEntry.displayName}."
            )
        }
        return if (ext in accepted) {
            SlotFormatCheck(
                isCompatible = true,
                detectedExtension = ext,
                message = "Accepted $ext for ${targetEntry.displayName}."
            )
        } else {
            SlotFormatCheck(
                isCompatible = false,
                detectedExtension = ext,
                message = "File type '$ext' is not compatible with ${targetEntry.displayName} (expected ${accepted.joinToString(", ")})."
            )
        }
    }

    /**
     * Determines the engine family for an explicit custom-slot import based on filename extension.
     */
    fun inferEngineFamilyForExtension(ext: String, fallback: String = "whisper_cpp"): String = when (ext.lowercase(Locale.US)) {
        ".bin", ".gguf" -> "whisper_cpp"
        ".onnx", ".zip", ".tar.bz2" -> "sherpa_onnx"
        else -> fallback
    }

    /**
     * Allocates the next dedicated custom slot ID (`custom_slot_1`, `custom_slot_2`, ...)
     * without reusing any existing slot ID.
     */
    fun nextCustomSlotId(existingIds: Collection<String>): String {
        val used = existingIds.toSet()
        var idx = 1
        while ("$CUSTOM_SLOT_PREFIX$idx" in used) {
            idx++
        }
        return "$CUSTOM_SLOT_PREFIX$idx"
    }

    /**
     * Finds the exact target slot in [entries] by [targetSlotId] — never defaults silently to `custom`.
     */
    fun resolveTargetSlot(
        targetSlotId: String,
        entries: List<ModelCatalogEntity>
    ): ModelCatalogEntity? {
        val clean = targetSlotId.trim()
        if (clean.isEmpty()) return null
        return entries.firstOrNull { it.id == clean }
    }

    /**
     * Lists compatible destination slots for Reassign / Move (excludes built-in and the source itself).
     */
    fun compatibleReassignTargets(
        source: ModelCatalogEntity,
        allEntries: List<ModelCatalogEntity>
    ): List<ModelCatalogEntity> = allEntries.filter { candidate ->
        candidate.id != source.id &&
            candidate.id != BUILTIN_SLOT_ID &&
            candidate.engineFamily == source.engineFamily
    }

    /**
     * Finds an existing installed custom or catalog entry matching the incoming file's SHA-256 hash
     * (preferred) or exact byte size when hashes aren't recorded.
     */
    fun findDuplicateEntry(
        entries: List<ModelCatalogEntity>,
        sizeBytes: Long,
        sha256: String?,
        sha256Provider: (ModelCatalogEntity) -> String?
    ): ModelCatalogEntity? {
        if (sizeBytes <= 0L && sha256.isNullOrBlank()) return null
        val normalizedSha = sha256?.trim()?.lowercase(Locale.US).orEmpty()
        val candidates = entries.filter { it.isInstalled && it.id != BUILTIN_SLOT_ID }
        if (normalizedSha.isNotEmpty()) {
            candidates.firstOrNull { entry ->
                val existingSha = sha256Provider(entry)?.trim()?.lowercase(Locale.US).orEmpty()
                existingSha.isNotEmpty() && existingSha == normalizedSha
            }?.let { return it }
        }
        if (sizeBytes > 0L) {
            candidates.firstOrNull { it.sizeBytes == sizeBytes }?.let { return it }
        }
        return null
    }

    /**
     * Pure helper resolving which slot should remain active after restart:
     * keeps [persistedSlotId] iff it exists in [entries] and is installed & valid; otherwise falls back to built-in.
     */
    fun resolveActiveSlotOnRestore(
        persistedSlotId: String?,
        entries: List<ModelCatalogEntity>,
        isSlotFilesValid: (ModelCatalogEntity) -> Boolean
    ): String {
        val requested = persistedSlotId?.trim().orEmpty()
        if (requested.isEmpty() || requested == BUILTIN_SLOT_ID) return BUILTIN_SLOT_ID
        val target = entries.firstOrNull { it.id == requested } ?: return BUILTIN_SLOT_ID
        return if (target.isInstalled && isSlotFilesValid(target)) target.id else BUILTIN_SLOT_ID
    }
}
