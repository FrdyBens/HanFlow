package com.example.ui.screens

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Logout
import androidx.compose.material.icons.filled.NetworkCheck
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.data.backup.BackupManager
import com.example.data.backup.DriveAuthResult
import com.example.data.backup.GoogleDriveBackupClient
import com.example.data.backup.RestoreMode
import com.example.data.settings.GeminiModelInfo
import com.example.data.settings.GradingMode
import com.example.data.settings.UserSettings
import com.example.engine.GeminiTestOutcome
import com.example.engine.InkModelState
import com.example.engine.TranslateModelState
import com.example.engine.alignment.WordSyncEngine
import com.example.ui.components.HanjiCard
import com.example.ui.components.SectionHeader
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    settings: UserSettings,
    cacheEntriesCount: Int,
    cacheHitsCount: Int,
    inkModelState: InkModelState,
    translateModelState: TranslateModelState,
    availableModels: List<GeminiModelInfo>,
    isFetchingModels: Boolean,
    geminiTestOutcome: GeminiTestOutcome?,
    keyTestStatus: String?,
    keyTesting: Boolean,
    ttsStatusMessage: String?,
    backupStatusMessage: String?,
    driveBusy: Boolean,
    onSaveApiKey: (String) -> Unit,
    onClearApiKey: () -> Unit,
    onFetchAvailableModels: (String) -> Unit,
    onSelectModel: (String) -> Unit,
    onTestApiKeyDetailed: (String, String) -> Unit,
    onSetGradingMode: (GradingMode) -> Unit,
    onSetRomanization: (Boolean) -> Unit,
    onSetSpeechSpeed: (Float) -> Unit,
    onSetMuteOfflineAlerts: (Boolean) -> Unit,
    onSetAutoReplayCount: (Int) -> Unit = {},
    onSetAutoReplayDelayMs: (Long) -> Unit = {},
    onSetAutoReplayStopOnNext: (Boolean) -> Unit = {},
    onSetWordSyncEngine: (String) -> Unit = {},
    onSetReleaseModelsAfterSync: (Boolean) -> Unit = {},
    onOpenLocalModelsManager: () -> Unit = {},
    onClearCache: () -> Unit,
    onDownloadInkModel: () -> Unit,
    onDownloadTranslateModel: () -> Unit,
    onExportLocalBackup: (Uri, Boolean) -> Unit,
    onImportLocalBackup: (Uri, RestoreMode) -> Unit,
    onSaveGoogleWebClientId: (String) -> Unit,
    onDriveSignInSuccess: (String) -> Unit,
    onDriveBackupWithToken: (String, Boolean) -> Unit,
    onDriveRestoreWithToken: (String, RestoreMode) -> Unit,
    onDriveDisconnect: () -> Unit,
    onDriveStatusMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val scope = rememberCoroutineScope()
    val driveClient = remember(context) { GoogleDriveBackupClient(context.applicationContext) }

    var keyDraft by remember(settings.apiKey) { mutableStateOf(settings.apiKey) }
    var showKey by remember { mutableStateOf(false) }
    var modelDropdownExpanded by remember { mutableStateOf(false) }
    var customModelDraft by remember(settings.selectedModel) { mutableStateOf(settings.selectedModel) }

    // Backup & Drive states
    var includeApiKeyInBackup by remember { mutableStateOf(false) }
    var restoreMode by remember { mutableStateOf(RestoreMode.MERGE) }
    var webClientIdDraft by remember(settings.googleWebClientId) { mutableStateOf(settings.googleWebClientId) }
    var showDriveInfoDialog by remember { mutableStateOf(false) }
    var pendingDriveAction by remember { mutableStateOf<String?>(null) } // "backup" or "restore"

    // SAF local JSON export/import
    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri: Uri? ->
        if (uri != null) onExportLocalBackup(uri, includeApiKeyInBackup)
    }

    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) onImportLocalBackup(uri, restoreMode)
    }

    // Drive OAuth consent resolution launcher
    val driveAuthLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        val action = pendingDriveAction
        pendingDriveAction = null
        if (result.resultCode == Activity.RESULT_OK) {
            driveClient.extractTokenFromActivityResult(result.data).fold(
                onSuccess = { token ->
                    if (action == "backup") onDriveBackupWithToken(token, includeApiKeyInBackup)
                    else if (action == "restore") onDriveRestoreWithToken(token, restoreMode)
                },
                onFailure = { err -> onDriveStatusMessage(err.message ?: "Drive authorization failed.") }
            )
        } else {
            onDriveStatusMessage("Google Drive authorization was cancelled.")
        }
    }

    fun startDriveAction(action: String) {
        val act = activity
        if (act == null) {
            onDriveStatusMessage("Unable to launch Google authorization from this screen.")
            return
        }
        scope.launch {
            when (val res = driveClient.authorizeDriveAppData(act)) {
                is DriveAuthResult.Authorized -> {
                    if (action == "backup") onDriveBackupWithToken(res.accessToken, includeApiKeyInBackup)
                    else onDriveRestoreWithToken(res.accessToken, restoreMode)
                }
                is DriveAuthResult.ResolutionRequired -> {
                    pendingDriveAction = action
                    driveAuthLauncher.launch(IntentSenderRequest.Builder(res.pendingIntent.intentSender).build())
                }
                is DriveAuthResult.Error -> onDriveStatusMessage(res.message)
            }
        }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("settings_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            SectionHeader(
                eyebrow = "Offline-First, Dynamic AI & Backup",
                title = "Settings"
            )
        }

        // Offline Packs Card
        item {
            HanjiCard(modifier = Modifier.fillMaxWidth()) {
                Text("OFFLINE ML KIT PACKS (0 TOKENS)", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.tertiary)
                Spacer(Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Offline Translation (EN ↔ KO)", style = MaterialTheme.typography.titleSmall)
                        Text(
                            when (translateModelState) {
                                is TranslateModelState.Ready -> "Installed & ready offline"
                                is TranslateModelState.Downloading -> "Downloading EN↔KO models..."
                                is TranslateModelState.Error -> translateModelState.message
                                TranslateModelState.NotChecked -> "Not checked"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    OutlinedButton(
                        onClick = onDownloadTranslateModel,
                        enabled = translateModelState !is TranslateModelState.Downloading,
                        modifier = Modifier.height(48.dp)
                    ) {
                        Icon(Icons.Filled.CloudDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(if (translateModelState is TranslateModelState.Ready) "Ready" else "Get Pack")
                    }
                }

                Spacer(Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Korean Handwriting Recognition", style = MaterialTheme.typography.titleSmall)
                        Text(
                            when (inkModelState) {
                                is InkModelState.Ready -> "Installed & ready offline"
                                is InkModelState.Downloading -> "Downloading model..."
                                is InkModelState.Error -> inkModelState.message
                                InkModelState.NotChecked -> "Not checked"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    OutlinedButton(
                        onClick = onDownloadInkModel,
                        enabled = inkModelState !is InkModelState.Downloading,
                        modifier = Modifier.height(48.dp)
                    ) {
                        Icon(Icons.Filled.CloudDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(if (inkModelState is InkModelState.Ready) "Ready" else "Get Pack")
                    }
                }
            }
        }

        // Grading Mode Selector
        item {
            HanjiCard(modifier = Modifier.fillMaxWidth()) {
                Text("GRADING MODE", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
                Spacer(Modifier.height(6.dp))
                GradingMode.entries.forEach { mode ->
                    val selected = settings.gradingMode == mode
                    Surface(
                        onClick = { onSetGradingMode(mode) },
                        shape = RoundedCornerShape(12.dp),
                        color = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f) else MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 3.dp)
                            .testTag("grading_mode_${mode.name}")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(selected = selected, onClick = { onSetGradingMode(mode) })
                            Column(modifier = Modifier.weight(1f)) {
                                Text(mode.label, style = MaterialTheme.typography.titleSmall)
                                Text(mode.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }

        // Study Preferences
        item {
            HanjiCard(modifier = Modifier.fillMaxWidth()) {
                Text("STUDY PREFERENCES", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Romanization Hints", style = MaterialTheme.typography.titleSmall)
                        Text("Show Latin spelling clues on cards & keyboard", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(checked = settings.showRomanization, onCheckedChange = onSetRomanization, modifier = Modifier.testTag("settings_romanization_switch"))
                }

                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Mute Offline Banners", style = MaterialTheme.typography.titleSmall)
                        Text("Hide the offline fallback alert while studying offline", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(checked = settings.muteOfflineAlerts, onCheckedChange = onSetMuteOfflineAlerts, modifier = Modifier.testTag("settings_mute_alerts_switch"))
                }

                Spacer(Modifier.height(12.dp))
                Text("Default Speech Speed", style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = settings.speechSpeed >= 0.85f, onClick = { onSetSpeechSpeed(1.0f) }, label = { Text("1.0x Normal") }, modifier = Modifier.testTag("speed_normal_chip"))
                    FilterChip(selected = settings.speechSpeed < 0.85f, onClick = { onSetSpeechSpeed(0.7f) }, label = { Text("0.7x Careful") }, modifier = Modifier.testTag("speed_slow_chip"))
                }

                if (!ttsStatusMessage.isNullOrBlank()) {
                    Spacer(Modifier.height(6.dp))
                    Text(ttsStatusMessage, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }

                Spacer(Modifier.height(14.dp))
                HorizontalDivider()
                Spacer(Modifier.height(12.dp))

                Text("HOLD-TO-AUTO-REPLAY DRILLS", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.height(4.dp))
                Text(
                    "Tap any audio button to play once. Press & hold to repeat automatically with a pause between plays.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(8.dp))
                Text("Default Repeat Count", style = MaterialTheme.typography.titleSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(3 to "3x", 5 to "5x", 10 to "10x", 0 to "Infinite").forEach { (count, label) ->
                        FilterChip(
                            selected = settings.autoReplayCount == count,
                            onClick = { onSetAutoReplayCount(count) },
                            label = { Text(label) },
                            modifier = Modifier.testTag("auto_replay_count_$count")
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text("Pause Delay", style = MaterialTheme.typography.titleSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(300L to "0.3s", 500L to "0.5s", 1000L to "1.0s", 1500L to "1.5s", 2000L to "2.0s").forEach { (ms, label) ->
                        FilterChip(
                            selected = settings.autoReplayDelayMs == ms,
                            onClick = { onSetAutoReplayDelayMs(ms) },
                            label = { Text(label) },
                            modifier = Modifier.testTag("auto_replay_delay_$ms")
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Auto-stop when moving to Next item", style = MaterialTheme.typography.titleSmall)
                        Text("Stops looping audio when advancing drills or quiz questions", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(
                        checked = settings.autoReplayStopOnNext,
                        onCheckedChange = onSetAutoReplayStopOnNext,
                        modifier = Modifier.testTag("auto_replay_stop_on_next_switch")
                    )
                }
            }
        }

        // 3-Tier Local Word-Sync Lab Card (100% offline, < 8 GB RAM safe)
        item {
            HanjiCard(modifier = Modifier.fillMaxWidth()) {
                Text("3-Tier Local Word-Sync Lab", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(4.dp))
                Text(
                    "Choose the default 100% offline alignment engine for Song Studio. All engines process short per-line chunks to stay safe on phones under 8 GB RAM.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(8.dp))

                WordSyncEngine.selectableEngines.forEach { eng ->
                    val selected = settings.wordSyncEngine == eng.dbTag
                    Surface(
                        onClick = { onSetWordSyncEngine(eng.dbTag) },
                        shape = RoundedCornerShape(12.dp),
                        color = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                        else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                        border = BorderStroke(
                            width = if (selected) 1.5.dp else 1.dp,
                            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 3.dp)
                            .testTag("word_sync_engine_${eng.dbTag}")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = selected,
                                onClick = { onSetWordSyncEngine(eng.dbTag) }
                            )
                            Spacer(Modifier.width(6.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(eng.tierLabel, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    eng.modelSummary,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Release AI models from RAM immediately after sync", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "Frees sherpa-onnx / whisper.cpp contexts right after alignment completes.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = settings.releaseModelsAfterSync,
                        onCheckedChange = onSetReleaseModelsAfterSync,
                        modifier = Modifier.testTag("release_models_after_sync_switch")
                    )
                }

                Spacer(Modifier.height(10.dp))
                OutlinedButton(
                    onClick = onOpenLocalModelsManager,
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("open_local_models_manager_button")
                ) {
                    Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Open Local Models Manager (SAF / Download)")
                }
            }
        }

        // Dynamic Gemini API Key & Live Model Discovery Card
        item {
            HanjiCard(modifier = Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Filled.Key, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text("Gemini AI & Live Model Selection", style = MaterialTheme.typography.titleMedium)
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Whitespace & newlines are trimmed automatically. Keys are encrypted locally with Android Keystore (AES-256-GCM) and never logged.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(10.dp))

                OutlinedTextField(
                    value = keyDraft,
                    onValueChange = { keyDraft = it },
                    label = { Text("Gemini API Key") },
                    placeholder = { Text("Paste AIza... key") },
                    singleLine = true,
                    visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { showKey = !showKey }, modifier = Modifier.testTag("settings_toggle_key_visibility")) {
                            Icon(if (showKey) Icons.Filled.VisibilityOff else Icons.Filled.Visibility, contentDescription = if (showKey) "Hide API key" else "Show API key")
                        }
                    },
                    modifier = Modifier.fillMaxWidth().testTag("settings_api_key_input")
                )

                if (settings.hasApiKey && !showKey) {
                    Spacer(Modifier.height(4.dp))
                    Text("Saved key: ${settings.maskedApiKey}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.tertiary)
                }

                Spacer(Modifier.height(10.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { onSaveApiKey(keyDraft) },
                        modifier = Modifier.weight(1f).height(48.dp).testTag("settings_save_key_button")
                    ) {
                        Icon(Icons.Filled.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Save Key")
                    }
                    OutlinedButton(
                        onClick = { onFetchAvailableModels(keyDraft.ifBlank { settings.apiKey }) },
                        enabled = !isFetchingModels && (keyDraft.isNotBlank() || settings.hasApiKey),
                        modifier = Modifier.weight(1.4f).height(48.dp).testTag("fetch_models_button")
                    ) {
                        if (isFetchingModels) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Fetch Models")
                        }
                    }
                    IconButton(
                        onClick = { keyDraft = ""; onClearApiKey() },
                        enabled = settings.hasApiKey || keyDraft.isNotBlank(),
                        modifier = Modifier.testTag("settings_clear_key_button")
                    ) { Icon(Icons.Filled.DeleteOutline, contentDescription = "Clear API key") }
                }

                Spacer(Modifier.height(12.dp))
                HorizontalDivider()
                Spacer(Modifier.height(10.dp))

                Text("ACTIVE MODEL", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
                Spacer(Modifier.height(4.dp))

                // Dropdown selector for live/cached models
                Box(modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = { modelDropdownExpanded = true },
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("model_selector_button")
                    ) {
                        Text(
                            text = availableModels.firstOrNull { it.id == settings.selectedModel }
                                ?.let { "${it.displayName} (${it.id})" }
                                ?: settings.selectedModel,
                            modifier = Modifier.weight(1f),
                            maxLines = 1
                        )
                        Icon(Icons.Filled.ArrowDropDown, contentDescription = "Choose model")
                    }
                    DropdownMenu(
                        expanded = modelDropdownExpanded,
                        onDismissRequest = { modelDropdownExpanded = false }
                    ) {
                        if (availableModels.isEmpty()) {
                            DropdownMenuItem(
                                text = { Text("No cached models — tap Fetch Models above") },
                                onClick = { modelDropdownExpanded = false }
                            )
                        } else {
                            availableModels.forEach { m ->
                                DropdownMenuItem(
                                    text = {
                                        Column {
                                            Text(m.displayName, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold))
                                            Text(m.id, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    },
                                    onClick = {
                                        onSelectModel(m.id)
                                        customModelDraft = m.id
                                        modelDropdownExpanded = false
                                    }
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = customModelDraft,
                        onValueChange = { customModelDraft = it },
                        label = { Text("Custom model ID (fallback)") },
                        placeholder = { Text(UserSettings.DEFAULT_GEMINI_MODEL) },
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("custom_model_input")
                    )
                    OutlinedButton(
                        onClick = {
                            onSelectModel(customModelDraft)
                            Toast.makeText(context, "Selected model: ${customModelDraft.trim()}", Toast.LENGTH_SHORT).show()
                        },
                        enabled = customModelDraft.isNotBlank(),
                        modifier = Modifier.height(48.dp)
                    ) { Text("Use") }
                }

                Spacer(Modifier.height(10.dp))
                Button(
                    onClick = { onTestApiKeyDetailed(keyDraft.ifBlank { settings.apiKey }, settings.selectedModel) },
                    enabled = !keyTesting && (keyDraft.isNotBlank() || settings.hasApiKey),
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("settings_test_key_button")
                ) {
                    if (keyTesting) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                        Spacer(Modifier.width(8.dp))
                        Text("Testing ${settings.selectedModel}...")
                    } else {
                        Icon(Icons.Filled.NetworkCheck, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Test AI Connection (${settings.selectedModel})")
                    }
                }

                val statusText = geminiTestOutcome?.message ?: keyTestStatus
                if (!statusText.isNullOrBlank()) {
                    Spacer(Modifier.height(8.dp))
                    val isErr = geminiTestOutcome != null && !geminiTestOutcome.success
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (isErr) MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f)
                        else MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                statusText,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (isErr) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (geminiTestOutcome?.isModelNotFound == true) {
                                OutlinedButton(
                                    onClick = { onFetchAvailableModels(keyDraft.ifBlank { settings.apiKey }) },
                                    modifier = Modifier.height(48.dp)
                                ) {
                                    Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Re-fetch Live Models (HTTP 404)")
                                }
                            }
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("AI Response Cache", style = MaterialTheme.typography.titleSmall)
                        Text("$cacheEntriesCount cached • $cacheHitsCount zero-token hits", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    OutlinedButton(onClick = onClearCache, modifier = Modifier.height(48.dp)) { Text("Clear") }
                }
            }
        }

        // Full Local Backup/Restore & Google Drive AppData Backup Card
        item {
            HanjiCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("BACKUP & RESTORE", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                    IconButton(onClick = { showDriveInfoDialog = true }, modifier = Modifier.testTag("drive_setup_info_button")) {
                        Icon(Icons.Filled.Info, contentDescription = "Google Drive OAuth setup info")
                    }
                }
                Text(
                    "Export or restore all lessons, exams, SRS queue, songs, multi-layer lyrics, challenge history, drama snippets, and settings.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(
                        checked = includeApiKeyInBackup,
                        onCheckedChange = { includeApiKeyInBackup = it },
                        modifier = Modifier.testTag("include_api_key_checkbox")
                    )
                    Text("Include API key in local backup (off by default)", style = MaterialTheme.typography.bodySmall)
                }

                Spacer(Modifier.height(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Restore Mode:", style = MaterialTheme.typography.labelMedium)
                    RestoreMode.entries.forEach { mode ->
                        FilterChip(
                            selected = restoreMode == mode,
                            onClick = { restoreMode = mode },
                            label = { Text(mode.label) },
                            modifier = Modifier.testTag("restore_mode_${mode.name}")
                        )
                    }
                }

                Spacer(Modifier.height(8.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { exportLauncher.launch(BackupManager.BACKUP_FILE_NAME) },
                        modifier = Modifier.weight(1f).height(48.dp).testTag("export_backup_button")
                    ) {
                        Icon(Icons.Filled.Upload, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Export JSON")
                    }
                    OutlinedButton(
                        onClick = { importLauncher.launch(arrayOf("application/json", "*/*")) },
                        modifier = Modifier.weight(1f).height(48.dp).testTag("import_backup_button")
                    ) {
                        Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Import JSON")
                    }
                }

                Spacer(Modifier.height(14.dp))
                HorizontalDivider()
                Spacer(Modifier.height(10.dp))

                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Filled.CloudDone, contentDescription = null, tint = MaterialTheme.colorScheme.tertiary, modifier = Modifier.size(18.dp))
                    Text("Google Drive AppData Backup", style = MaterialTheme.typography.titleSmall)
                }
                Text(
                    "Uses only the least-privilege drive.appdata hidden app folder (cannot read other Drive files).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(8.dp))

                if (settings.driveAccountEmail.isBlank()) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = webClientIdDraft,
                            onValueChange = { webClientIdDraft = it },
                            label = { Text("OAuth Web Client ID") },
                            placeholder = { Text("xxxx.apps.googleusercontent.com") },
                            singleLine = true,
                            modifier = Modifier.weight(1f).testTag("drive_client_id_input")
                        )
                        OutlinedButton(
                            onClick = { onSaveGoogleWebClientId(webClientIdDraft) },
                            modifier = Modifier.height(48.dp)
                        ) { Text("Save") }
                    }
                    Spacer(Modifier.height(8.dp))
                    Button(
                        onClick = {
                            onSaveGoogleWebClientId(webClientIdDraft)
                            val act = activity ?: return@Button
                            scope.launch {
                                driveClient.signInWithGoogle(act, webClientIdDraft).fold(
                                    onSuccess = { email -> onDriveSignInSuccess(email) },
                                    onFailure = { err -> onDriveStatusMessage(err.message ?: "Google Sign-In failed.") }
                                )
                            }
                        },
                        enabled = webClientIdDraft.isNotBlank() && !driveBusy,
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("drive_sign_in_button")
                    ) {
                        Text("Sign In with Google")
                    }
                } else {
                    Text("Connected: ${settings.driveAccountEmail}", style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold), color = MaterialTheme.colorScheme.primary)
                    val lastBackupText = if (settings.driveLastBackupAtMs > 0L) {
                        val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault())
                        "Last backup: ${fmt.format(Date(settings.driveLastBackupAtMs))} (${formatBytes(settings.driveLastBackupSizeBytes)})"
                    } else "No Drive backup uploaded yet"
                    Text(lastBackupText, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

                    Spacer(Modifier.height(8.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { startDriveAction("backup") },
                            enabled = !driveBusy,
                            modifier = Modifier.weight(1f).height(48.dp).testTag("drive_backup_now_button")
                        ) {
                            Icon(Icons.Filled.CloudUpload, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Back Up")
                        }
                        OutlinedButton(
                            onClick = { startDriveAction("restore") },
                            enabled = !driveBusy,
                            modifier = Modifier.weight(1f).height(48.dp).testTag("drive_restore_button")
                        ) {
                            Icon(Icons.Filled.CloudDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Restore")
                        }
                        IconButton(
                            onClick = {
                                scope.launch {
                                    driveClient.signOut()
                                    onDriveDisconnect()
                                }
                            },
                            modifier = Modifier.testTag("drive_disconnect_button")
                        ) {
                            Icon(Icons.Filled.Logout, contentDescription = "Disconnect Google Drive")
                        }
                    }
                }

                if (driveBusy) {
                    Spacer(Modifier.height(6.dp))
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        Text("Syncing with Google Drive AppData...", style = MaterialTheme.typography.bodySmall)
                    }
                }

                if (!backupStatusMessage.isNullOrBlank()) {
                    Spacer(Modifier.height(8.dp))
                    Surface(shape = RoundedCornerShape(10.dp), color = MaterialTheme.colorScheme.surfaceVariant, modifier = Modifier.fillMaxWidth()) {
                        Text(backupStatusMessage, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(10.dp))
                    }
                }
            }
        }

        item {
            Text(
                text = "HanFlow v${BuildConfig.VERSION_NAME} (build ${BuildConfig.VERSION_CODE})",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp)
                    .testTag("settings_app_version_text")
            )
        }
    }

    if (showDriveInfoDialog) {
        AlertDialog(
            onDismissRequest = { showDriveInfoDialog = false },
            title = { Text("Google Drive AppData Setup") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "To enable cloud backup in your own Google Cloud project:",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Text("1. Enable the Google Drive API in Google Cloud Console.", style = MaterialTheme.typography.bodySmall)
                    Text("2. Create an OAuth 2.0 Web Client ID (paste it into Settings) and an Android Client ID matching package app.aestylla.hanflow.", style = MaterialTheme.typography.bodySmall)
                    Text("3. Register your debug and release keystore SHA-1 fingerprints under the Android Client ID.", style = MaterialTheme.typography.bodySmall)
                    Text("4. Add scope https://www.googleapis.com/auth/drive.appdata only (hidden app folder).", style = MaterialTheme.typography.bodySmall)
                    Text(
                        "Tip: Local JSON Export/Import works 100% offline without any OAuth setup.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.tertiary
                    )
                }
            },
            confirmButton = { TextButton(onClick = { showDriveInfoDialog = false }) { Text("Got It") } }
        )
    }
}

private fun formatBytes(bytes: Long): String = when {
    bytes <= 0L -> "0 B"
    bytes < 1024L -> "$bytes B"
    bytes < 1024L * 1024L -> String.format(Locale.US, "%.1f KB", bytes / 1024.0)
    else -> String.format(Locale.US, "%.2f MB", bytes / (1024.0 * 1024.0))
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
