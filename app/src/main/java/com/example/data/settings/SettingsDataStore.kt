package com.example.data.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

import com.squareup.moshi.JsonClass

private val Context.hanFlowDataStore: DataStore<Preferences> by preferencesDataStore(name = "hanflow_settings")

@JsonClass(generateAdapter = true)
data class GeminiModelInfo(
    val id: String,
    val displayName: String,
    val description: String = ""
)

enum class GradingMode(val label: String, val description: String) {
    OFFLINE_ONLY("Offline First (Default)", "Always use local dictionary, grammar engine & ML Kit (0 tokens)."),
    AUTO("Auto (Hybrid)", "Use Gemini AI when online with a key; fall back locally otherwise."),
    ONLINE_ONLY("Online Only", "Require Gemini AI; show alert and fall back if unavailable.")
}

data class UserSettings(
    val apiKey: String = "",
    val selectedModel: String = DEFAULT_GEMINI_MODEL,
    val cachedModelsJson: String = "",
    val gradingMode: GradingMode = GradingMode.OFFLINE_ONLY,
    val showRomanization: Boolean = false,
    val speechSpeed: Float = 1.0f,
    val muteOfflineAlerts: Boolean = false,
    val driveAccountEmail: String = "",
    val driveLastBackupAtMs: Long = 0L,
    val driveLastBackupSizeBytes: Long = 0L,
    val googleWebClientId: String = "",
    val autoReplayCount: Int = 3,           // 0 = Infinite, otherwise 3, 5, 10
    val autoReplayDelayMs: Long = 1000L,     // 300, 500, 1000, 1500, 2000
    val autoReplayStopOnNext: Boolean = true,
    val wordSyncEngine: String = DEFAULT_WORD_SYNC_ENGINE, // ENERGY_LOCAL, SHERPA_ONNX, WHISPER_CPP
    val releaseModelsAfterSync: Boolean = true,
    val audioOnlyDramaMode: Boolean = false,
    val themeMode: String = DEFAULT_THEME_MODE, // "dark", "light", "system"
    val startupSoundEnabled: Boolean = true,
    val safFoldersRaw: String = "", // newline-separated SAF tree URIs
    val activeModelSlotId: String = DEFAULT_ACTIVE_MODEL_SLOT_ID,
    val keepBundleArchive: Boolean = false,
    val lanNodeHost: String = "",
    val lanNodePort: Int = 47821,
    val lanNodeName: String = "",
    val lanNodeDeviceId: String = "",
    val lanNodeDeviceKeyHex: String = "",
    val lanNodeCertSha256: String = ""
) {
    val hasApiKey: Boolean get() = apiKey.isNotBlank()
    val maskedApiKey: String
        get() = when {
            apiKey.isBlank() -> ""
            apiKey.length <= 8 -> "•".repeat(apiKey.length)
            else -> apiKey.take(4) + "•".repeat((apiKey.length - 8).coerceAtLeast(4)) + apiKey.takeLast(4)
        }
    val safFolderUris: List<String>
        get() = safFoldersRaw.lines().map { it.trim() }.filter { it.isNotEmpty() }.distinct()

    companion object {
        const val DEFAULT_GEMINI_MODEL = "gemini-2.5-flash"
        const val DEFAULT_WORD_SYNC_ENGINE = "ENERGY_LOCAL"
        const val DEFAULT_THEME_MODE = "dark"
        const val DEFAULT_ACTIVE_MODEL_SLOT_ID = "android_on_device"
    }
}

class SettingsRepository(
    private val context: Context,
    private val keyCipher: KeyCipher = KeyCipher()
) {
    private object Keys {
        val ENCRYPTED_API_KEY = stringPreferencesKey("encrypted_gemini_api_key")
        val SELECTED_MODEL = stringPreferencesKey("selected_gemini_model")
        val CACHED_MODELS_JSON = stringPreferencesKey("cached_gemini_models_json")
        val GRADING_MODE = stringPreferencesKey("grading_mode")
        val SHOW_ROMANIZATION = booleanPreferencesKey("show_romanization")
        val SPEECH_SPEED = floatPreferencesKey("speech_speed")
        val MUTE_OFFLINE_ALERTS = booleanPreferencesKey("mute_offline_alerts")
        val DRIVE_ACCOUNT_EMAIL = stringPreferencesKey("drive_account_email")
        val DRIVE_LAST_BACKUP_AT = stringPreferencesKey("drive_last_backup_at_ms")
        val DRIVE_LAST_BACKUP_SIZE = stringPreferencesKey("drive_last_backup_size_bytes")
        val GOOGLE_WEB_CLIENT_ID = stringPreferencesKey("google_web_client_id")
        val AUTO_REPLAY_COUNT = intPreferencesKey("auto_replay_count")
        val AUTO_REPLAY_DELAY_MS = longPreferencesKey("auto_replay_delay_ms")
        val AUTO_REPLAY_STOP_ON_NEXT = booleanPreferencesKey("auto_replay_stop_on_next")
        val WORD_SYNC_ENGINE = stringPreferencesKey("word_sync_engine")
        val RELEASE_MODELS_AFTER_SYNC = booleanPreferencesKey("release_models_after_sync")
        val AUDIO_ONLY_DRAMA_MODE = booleanPreferencesKey("audio_only_drama_mode")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val STARTUP_SOUND_ENABLED = booleanPreferencesKey("startup_sound_enabled")
        val SAF_FOLDERS_RAW = stringPreferencesKey("saf_folders_raw")
        val ACTIVE_MODEL_SLOT_ID = stringPreferencesKey("active_model_slot_id")
        val KEEP_BUNDLE_ARCHIVE = booleanPreferencesKey("keep_bundle_archive")
        val LAN_NODE_HOST = stringPreferencesKey("lan_node_host")
        val LAN_NODE_PORT = intPreferencesKey("lan_node_port")
        val LAN_NODE_NAME = stringPreferencesKey("lan_node_name")
        val LAN_NODE_DEVICE_ID = stringPreferencesKey("lan_node_device_id")
        val LAN_NODE_DEVICE_KEY_ENC = stringPreferencesKey("lan_node_device_key_enc")
        val LAN_NODE_CERT_SHA256 = stringPreferencesKey("lan_node_cert_sha256")
    }

    val settingsFlow: Flow<UserSettings> = context.hanFlowDataStore.data.map { prefs ->
        val encrypted = prefs[Keys.ENCRYPTED_API_KEY].orEmpty()
        val decryptedKey = keyCipher.decrypt(encrypted).trim()
        val modeRaw = prefs[Keys.GRADING_MODE] ?: GradingMode.OFFLINE_ONLY.name
        val mode = runCatching { GradingMode.valueOf(modeRaw) }.getOrDefault(GradingMode.OFFLINE_ONLY)
        val model = prefs[Keys.SELECTED_MODEL]?.trim().takeUnless { it.isNullOrBlank() }
            ?: UserSettings.DEFAULT_GEMINI_MODEL
        UserSettings(
            apiKey = decryptedKey,
            selectedModel = model,
            cachedModelsJson = prefs[Keys.CACHED_MODELS_JSON].orEmpty(),
            gradingMode = mode,
            showRomanization = prefs[Keys.SHOW_ROMANIZATION] ?: false,
            speechSpeed = prefs[Keys.SPEECH_SPEED] ?: 1.0f,
            muteOfflineAlerts = prefs[Keys.MUTE_OFFLINE_ALERTS] ?: false,
            driveAccountEmail = prefs[Keys.DRIVE_ACCOUNT_EMAIL].orEmpty(),
            driveLastBackupAtMs = prefs[Keys.DRIVE_LAST_BACKUP_AT]?.toLongOrNull() ?: 0L,
            driveLastBackupSizeBytes = prefs[Keys.DRIVE_LAST_BACKUP_SIZE]?.toLongOrNull() ?: 0L,
            googleWebClientId = prefs[Keys.GOOGLE_WEB_CLIENT_ID].orEmpty(),
            autoReplayCount = prefs[Keys.AUTO_REPLAY_COUNT] ?: 3,
            autoReplayDelayMs = prefs[Keys.AUTO_REPLAY_DELAY_MS] ?: 1000L,
            autoReplayStopOnNext = prefs[Keys.AUTO_REPLAY_STOP_ON_NEXT] ?: true,
            wordSyncEngine = prefs[Keys.WORD_SYNC_ENGINE]?.takeIf {
                it in setOf("ENERGY_LOCAL", "SHERPA_ONNX", "WHISPER_CPP")
            } ?: UserSettings.DEFAULT_WORD_SYNC_ENGINE,
            releaseModelsAfterSync = prefs[Keys.RELEASE_MODELS_AFTER_SYNC] ?: true,
            audioOnlyDramaMode = prefs[Keys.AUDIO_ONLY_DRAMA_MODE] ?: false,
            themeMode = prefs[Keys.THEME_MODE]?.takeIf { it in setOf("dark", "light", "system") }
                ?: UserSettings.DEFAULT_THEME_MODE,
            startupSoundEnabled = prefs[Keys.STARTUP_SOUND_ENABLED] ?: true,
            safFoldersRaw = prefs[Keys.SAF_FOLDERS_RAW].orEmpty(),
            activeModelSlotId = prefs[Keys.ACTIVE_MODEL_SLOT_ID]?.trim()
                ?.takeIf { it.isNotEmpty() } ?: UserSettings.DEFAULT_ACTIVE_MODEL_SLOT_ID,
            keepBundleArchive = prefs[Keys.KEEP_BUNDLE_ARCHIVE] ?: false,
            lanNodeHost = prefs[Keys.LAN_NODE_HOST].orEmpty(),
            lanNodePort = prefs[Keys.LAN_NODE_PORT] ?: 47821,
            lanNodeName = prefs[Keys.LAN_NODE_NAME].orEmpty(),
            lanNodeDeviceId = prefs[Keys.LAN_NODE_DEVICE_ID].orEmpty(),
            lanNodeDeviceKeyHex = keyCipher.decrypt(prefs[Keys.LAN_NODE_DEVICE_KEY_ENC].orEmpty()).trim(),
            lanNodeCertSha256 = prefs[Keys.LAN_NODE_CERT_SHA256].orEmpty()
        )
    }

    /** Automatically trims whitespace and strips accidental newlines/tabs before encrypting. */
    suspend fun saveApiKey(rawKey: String): Boolean {
        val cleaned = normalizeApiKey(rawKey)
        if (cleaned.isEmpty()) {
            clearApiKey()
            return true
        }
        val encrypted = keyCipher.encrypt(cleaned)
        if (encrypted.isEmpty()) return false
        context.hanFlowDataStore.edit { prefs ->
            prefs[Keys.ENCRYPTED_API_KEY] = encrypted
        }
        return true
    }

    suspend fun clearApiKey() {
        context.hanFlowDataStore.edit { prefs ->
            prefs.remove(Keys.ENCRYPTED_API_KEY)
        }
    }

    suspend fun setSelectedModel(modelId: String) {
        val cleaned = modelId.trim().removePrefix("models/")
        if (cleaned.isBlank()) return
        context.hanFlowDataStore.edit { prefs ->
            prefs[Keys.SELECTED_MODEL] = cleaned
        }
    }

    suspend fun setCachedModelsJson(json: String) {
        context.hanFlowDataStore.edit { prefs ->
            prefs[Keys.CACHED_MODELS_JSON] = json
        }
    }

    suspend fun setGradingMode(mode: GradingMode) {
        context.hanFlowDataStore.edit { prefs ->
            prefs[Keys.GRADING_MODE] = mode.name
        }
    }

    suspend fun setShowRomanization(enabled: Boolean) {
        context.hanFlowDataStore.edit { prefs ->
            prefs[Keys.SHOW_ROMANIZATION] = enabled
        }
    }

    suspend fun setSpeechSpeed(speed: Float) {
        val normalized = if (speed < 0.85f) 0.7f else 1.0f
        context.hanFlowDataStore.edit { prefs ->
            prefs[Keys.SPEECH_SPEED] = normalized
        }
    }

    suspend fun setMuteOfflineAlerts(muted: Boolean) {
        context.hanFlowDataStore.edit { prefs ->
            prefs[Keys.MUTE_OFFLINE_ALERTS] = muted
        }
    }

    suspend fun setDriveBackupStatus(email: String?, timestampMs: Long? = null, sizeBytes: Long? = null) {
        context.hanFlowDataStore.edit { prefs ->
            if (email != null) {
                if (email.isBlank()) prefs.remove(Keys.DRIVE_ACCOUNT_EMAIL)
                else prefs[Keys.DRIVE_ACCOUNT_EMAIL] = email.trim()
            }
            if (timestampMs != null) prefs[Keys.DRIVE_LAST_BACKUP_AT] = timestampMs.toString()
            if (sizeBytes != null) prefs[Keys.DRIVE_LAST_BACKUP_SIZE] = sizeBytes.toString()
        }
    }

    suspend fun clearDriveAccount() {
        context.hanFlowDataStore.edit { prefs ->
            prefs.remove(Keys.DRIVE_ACCOUNT_EMAIL)
            prefs.remove(Keys.DRIVE_LAST_BACKUP_AT)
            prefs.remove(Keys.DRIVE_LAST_BACKUP_SIZE)
        }
    }

    suspend fun setGoogleWebClientId(clientId: String) {
        context.hanFlowDataStore.edit { prefs ->
            val trimmed = clientId.trim()
            if (trimmed.isEmpty()) prefs.remove(Keys.GOOGLE_WEB_CLIENT_ID)
            else prefs[Keys.GOOGLE_WEB_CLIENT_ID] = trimmed
        }
    }

    suspend fun setAutoReplayCount(count: Int) {
        val allowed = if (count in listOf(0, 3, 5, 10)) count else 3
        context.hanFlowDataStore.edit { prefs ->
            prefs[Keys.AUTO_REPLAY_COUNT] = allowed
        }
    }

    suspend fun setAutoReplayDelayMs(delayMs: Long) {
        val allowed = delayMs.coerceIn(300L, 2000L)
        context.hanFlowDataStore.edit { prefs ->
            prefs[Keys.AUTO_REPLAY_DELAY_MS] = allowed
        }
    }

    suspend fun setAutoReplayStopOnNext(enabled: Boolean) {
        context.hanFlowDataStore.edit { prefs ->
            prefs[Keys.AUTO_REPLAY_STOP_ON_NEXT] = enabled
        }
    }

    suspend fun setWordSyncEngine(engineTag: String) {
        val allowed = if (engineTag in setOf("ENERGY_LOCAL", "SHERPA_ONNX", "WHISPER_CPP")) engineTag else UserSettings.DEFAULT_WORD_SYNC_ENGINE
        context.hanFlowDataStore.edit { prefs ->
            prefs[Keys.WORD_SYNC_ENGINE] = allowed
        }
    }

    suspend fun setReleaseModelsAfterSync(enabled: Boolean) {
        context.hanFlowDataStore.edit { prefs ->
            prefs[Keys.RELEASE_MODELS_AFTER_SYNC] = enabled
        }
    }

    suspend fun setAudioOnlyDramaMode(enabled: Boolean) {
        context.hanFlowDataStore.edit { prefs ->
            prefs[Keys.AUDIO_ONLY_DRAMA_MODE] = enabled
        }
    }

    suspend fun setThemeMode(mode: String) {
        val allowed = if (mode in setOf("dark", "light", "system")) mode else UserSettings.DEFAULT_THEME_MODE
        context.hanFlowDataStore.edit { prefs ->
            prefs[Keys.THEME_MODE] = allowed
        }
    }

    suspend fun setStartupSoundEnabled(enabled: Boolean) {
        context.hanFlowDataStore.edit { prefs ->
            prefs[Keys.STARTUP_SOUND_ENABLED] = enabled
        }
    }

    suspend fun addSafFolderUri(uriString: String) {
        val cleaned = uriString.trim()
        if (cleaned.isEmpty()) return
        context.hanFlowDataStore.edit { prefs ->
            val current = prefs[Keys.SAF_FOLDERS_RAW].orEmpty()
                .lines().map { it.trim() }.filter { it.isNotEmpty() }.toMutableSet()
            current.add(cleaned)
            prefs[Keys.SAF_FOLDERS_RAW] = current.joinToString("\n")
        }
    }

    suspend fun removeSafFolderUri(uriString: String) {
        val cleaned = uriString.trim()
        context.hanFlowDataStore.edit { prefs ->
            val updated = prefs[Keys.SAF_FOLDERS_RAW].orEmpty()
                .lines().map { it.trim() }.filter { it.isNotEmpty() && it != cleaned }
            prefs[Keys.SAF_FOLDERS_RAW] = updated.joinToString("\n")
        }
    }

    suspend fun setActiveModelSlotId(slotId: String) {
        val cleaned = slotId.trim().ifBlank { UserSettings.DEFAULT_ACTIVE_MODEL_SLOT_ID }
        context.hanFlowDataStore.edit { prefs ->
            prefs[Keys.ACTIVE_MODEL_SLOT_ID] = cleaned
        }
    }

    suspend fun setKeepBundleArchive(enabled: Boolean) {
        context.hanFlowDataStore.edit { prefs ->
            prefs[Keys.KEEP_BUNDLE_ARCHIVE] = enabled
        }
    }

    suspend fun savePairedLanNode(
        host: String,
        port: Int,
        nodeName: String,
        deviceId: String,
        deviceKeyHex: String,
        certSha256: String
    ) {
        val encryptedKey = keyCipher.encrypt(deviceKeyHex.trim())
        context.hanFlowDataStore.edit { prefs ->
            prefs[Keys.LAN_NODE_HOST] = host.trim()
            prefs[Keys.LAN_NODE_PORT] = port
            prefs[Keys.LAN_NODE_NAME] = nodeName.trim()
            prefs[Keys.LAN_NODE_DEVICE_ID] = deviceId.trim()
            prefs[Keys.LAN_NODE_DEVICE_KEY_ENC] = encryptedKey
            prefs[Keys.LAN_NODE_CERT_SHA256] = certSha256.trim().lowercase()
        }
    }

    suspend fun clearPairedLanNode() {
        context.hanFlowDataStore.edit { prefs ->
            prefs.remove(Keys.LAN_NODE_HOST)
            prefs.remove(Keys.LAN_NODE_PORT)
            prefs.remove(Keys.LAN_NODE_NAME)
            prefs.remove(Keys.LAN_NODE_DEVICE_ID)
            prefs.remove(Keys.LAN_NODE_DEVICE_KEY_ENC)
            prefs.remove(Keys.LAN_NODE_CERT_SHA256)
        }
    }

    companion object {
        fun normalizeApiKey(raw: String): String =
            raw.trim().replace(Regex("\\s+"), "")
    }
}

