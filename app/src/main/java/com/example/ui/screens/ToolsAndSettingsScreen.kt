package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.FilterNone
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.data.settings.UserSettings
import com.example.engine.alignment.LocalModelManager
import com.example.media.DedupeScanResult

/**
 * Tab 4 — Tools & Settings (clean grouped cards, zero buried nested menus).
 * Hosts Duplicate Scanner, Offline AI Models jump, Storage & SAF Folders,
 * Backup & Restore shortcut, Appearance/Startup Sound, Gemini API status, and version.
 */
@Composable
fun ToolsAndSettingsScreen(
    settings: UserSettings,
    trackCount: Int,
    installedModelCount: Int,
    dedupeScanning: Boolean,
    dedupeResult: DedupeScanResult?,
    onRunDedupeScan: () -> Unit,
    onRemoveDuplicateTrack: (String) -> Unit,
    onOpenModelManager: () -> Unit,
    onOpenLanNode: () -> Unit = {},
    serverConnected: Boolean = false,
    serverActiveModel: String = "",
    onAddSafFolder: (Uri) -> Unit,
    onRemoveSafFolder: (String) -> Unit,
    onSetThemeMode: (String) -> Unit,
    onToggleStartupSound: (Boolean) -> Unit,
    onPlayTestChime: () -> Unit,
    onOpenFullSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val folderPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) onAddSafFolder(uri)
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("tools_settings_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Column {
                Text("SYSTEM & UTILITIES", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                Text("Tools & Settings", style = MaterialTheme.typography.displayMedium)
            }
        }

        item {
            Text(
                "ON-DEVICE ONLY — RUNS DIRECTLY ON ANDROID",
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.tertiary,
                modifier = Modifier.padding(top = 4.dp).testTag("tools_section_on_device")
            )
        }

        // 1. Offline On-Device Models (sherpa-onnx + Tier 1 only — no dead whisper.cpp cards)
        item {
            ToolActionCard(
                icon = Icons.Rounded.Memory,
                title = "On-Device Models (sherpa-onnx)",
                subtitle = "$installedModelCount local pack(s) • Tier 1 aligner, dictionary, Tap-to-Sync & keyboard work with zero server",
                onClick = onOpenModelManager,
                testTag = "tools_open_models_card"
            )
        }

        // 2. 3-Stage Duplicate Scanner
        item {
            ToolCard(
                icon = Icons.Rounded.FilterNone,
                title = "Duplicate Scanner",
                subtitle = "Size/duration → 192 KB partial SHA-256 → safe review"
            ) {
                Button(
                    onClick = onRunDedupeScan,
                    enabled = !dedupeScanning,
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("tools_run_dedupe_button")
                ) {
                    if (dedupeScanning) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                        Spacer(Modifier.width(8.dp))
                        Text("Scanning $trackCount tracks...")
                    } else {
                        Text("Scan Library ($trackCount tracks)")
                    }
                }
                if (dedupeResult != null) {
                    Spacer(Modifier.height(6.dp))
                    Text(dedupeResult.note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    dedupeResult.groups.forEach { group ->
                        Spacer(Modifier.height(8.dp))
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    "Match ${group.hashPrefix} • ${group.matchReason}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                group.tracks.forEach { t ->
                                    val isKeep = t.id == group.recommendedKeepId
                                    val sz = group.trackSizes[t.id] ?: 0L
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(t.title, style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text(
                                                (if (isKeep) "Recommended KEEP" else "Duplicate") +
                                                    if (sz > 0L) " • ${LocalModelManager.formatBytes(sz)}" else "",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (isKeep) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        if (!isKeep) {
                                            IconButton(onClick = { onRemoveDuplicateTrack(t.id) }) {
                                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Remove duplicate ${t.title}", tint = MaterialTheme.colorScheme.error)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        item {
            Text(
                "SERVER / CACHYOS NODE ONLY — REMOTE AI & WHISPER.CPP",
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(top = 8.dp).testTag("tools_section_server")
            )
        }

        // 3. CachyOS LAN Node (All whisper.cpp models, /v1/transcribe dictation & server controls)
        item {
            ToolActionCard(
                icon = Icons.Rounded.Dns,
                title = "CachyOS LAN Node",
                subtitle = if (serverConnected) {
                    "Connected • Active: ${serverActiveModel.ifBlank { "none" }} • /v1/transcribe, whisper.cpp push/pull, threads & CPU probe"
                } else {
                    "whisper.cpp models (tiny–large-v3-turbo), /v1/transcribe dictation, push/pull & CPU controls"
                },
                onClick = onOpenLanNode,
                testTag = "tools_open_lan_node_card"
            )
        }

        item {
            Text(
                "APP & BACKUP",
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 8.dp)
            )
        }

        // 3. Storage & SAF Folders
        item {
            ToolCard(
                icon = Icons.Rounded.FolderOpen,
                title = "Storage & SAF Folders",
                subtitle = "${settings.safFolderUris.size} linked folder(s) • Zero broad permissions"
            ) {
                OutlinedButton(
                    onClick = { folderPicker.launch(null) },
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("tools_add_folder_button")
                ) {
                    Text("Link Media Folder")
                }
                settings.safFolderUris.forEach { uriStr ->
                    val label = Uri.parse(uriStr).lastPathSegment?.substringAfterLast(":") ?: uriStr
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(label, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        IconButton(onClick = { onRemoveSafFolder(uriStr) }) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Unlink folder $label", tint = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }
        }

        // 4. Appearance & Startup Sound
        item {
            ToolCard(
                icon = Icons.Rounded.DarkMode,
                title = "Appearance & Startup Signature",
                subtitle = "Minimalist dark-mode-first & synthesized chime"
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("dark" to "Dark", "light" to "Light", "system" to "System").forEach { (key, label) ->
                        FilterChip(
                            selected = settings.themeMode == key,
                            onClick = { onSetThemeMode(key) },
                            label = { Text(label) },
                            modifier = Modifier.testTag("theme_chip_$key")
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1f)) {
                        Icon(Icons.Rounded.GraphicEq, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                        Column {
                            Text("Startup Sound", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold))
                            Text("Play ~1.1s pentatonic chime on launch", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    IconButton(onClick = onPlayTestChime, modifier = Modifier.testTag("test_startup_chime_button")) {
                        Icon(Icons.Rounded.VolumeUp, contentDescription = "Preview startup chime", tint = MaterialTheme.colorScheme.primary)
                    }
                    Switch(
                        checked = settings.startupSoundEnabled,
                        onCheckedChange = onToggleStartupSound,
                        modifier = Modifier.testTag("startup_sound_switch")
                    )
                }
            }
        }

        // 5. Backup, Restore & Gemini API Preferences
        item {
            ToolActionCard(
                icon = Icons.Rounded.Backup,
                title = "Backup, Restore & Gemini API",
                subtitle = (if (settings.hasApiKey) "Gemini connected (${settings.selectedModel})" else "Offline-first • No API key set") +
                    " • Local JSON & Drive AppData",
                onClick = onOpenFullSettings,
                testTag = "tools_open_full_settings_card"
            )
        }

        item {
            Text(
                text = "HanFlow v${BuildConfig.VERSION_NAME} (build ${BuildConfig.VERSION_CODE}) • app.aestylla.hanflow",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp).testTag("tools_version_footer")
            )
        }
    }
}

@Composable
private fun ToolCard(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    content: @Composable () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                    Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            content()
        }
    }
}

@Composable
private fun ToolActionCard(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    testTag: String
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth().testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Icon(Icons.Rounded.ChevronRight, contentDescription = "Open $title", tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
