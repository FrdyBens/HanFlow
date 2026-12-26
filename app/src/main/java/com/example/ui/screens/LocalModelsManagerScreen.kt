package com.example.ui.screens

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.db.ModelCatalogEntity
import com.example.engine.alignment.LocalModelManager
import com.example.engine.alignment.LocalModelSlot
import com.example.engine.alignment.LocalModelStatus
import com.example.engine.alignment.MemoryMonitor
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import com.example.engine.speech.ModelBenchmarkResult
import com.example.engine.speech.NativeRuntimeStatus
import com.example.ui.components.HanjiCard
import com.example.ui.viewmodel.PendingDuplicateCustomImport

data class ModelDownloadProgressState(
    val slot: LocalModelSlot,
    val fraction: Float,
    val transferredBytes: Long,
    val totalBytes: Long,
    val isImporting: Boolean = false
)

/**
 * On-demand Local Models Manager with explicit slot-targeted SAF imports,
 * persisted single-source-of-truth active slot selection, Move/Reassign & Clear Slot,
 * and visible snackbar + inline feedback so errors are never swallowed silently.
 */
@Composable
fun LocalModelsManagerScreen(
    modelStatuses: List<LocalModelStatus>,
    catalogEntries: List<ModelCatalogEntity> = emptyList(),
    activeModelSlotId: String? = null,
    switchingModelSlotId: String? = null,
    onDeviceSttAvailable: Boolean = false,
    speechRamWarning: String? = null,
    sherpaNativeReady: Boolean,
    sherpaStatusNote: String,
    whisperNativeReady: Boolean,
    whisperStatusNote: String,
    runtimeCapabilities: List<NativeRuntimeStatus> = emptyList(),
    releaseModelsAfterSync: Boolean,
    keepBundleArchive: Boolean = false,
    downloadState: ModelDownloadProgressState?,
    statusMessage: String?,
    errorMessage: String? = null,
    onBack: () -> Unit,
    onToggleReleaseAfterSync: (Boolean) -> Unit,
    onToggleKeepBundleArchive: (Boolean) -> Unit = {},
    onDownloadSlot: (LocalModelSlot) -> Unit,
    onCancelDownload: () -> Unit,
    onImportSlotUri: (LocalModelSlot, Uri) -> Unit,
    onDeleteSlot: (LocalModelSlot) -> Unit,
    onSetActiveModel: (slotId: String) -> Unit = {},
    onImportFileIntoSlot: (targetSlotId: String, Uri) -> Unit = { _, _ -> },
    onImportFolderIntoSlot: (targetSlotId: String, Uri) -> Unit = { _, _ -> },
    onImportCustomFile: (Uri) -> Unit = {},
    onImportCustomFolder: (Uri) -> Unit = {},
    onReassignSlot: (sourceSlotId: String, destSlotId: String) -> Unit = { _, _ -> },
    onClearCatalogModel: (ModelCatalogEntity) -> Unit = {},
    benchmarkResults: Map<String, ModelBenchmarkResult> = emptyMap(),
    benchmarkingModelId: String? = null,
    onRunBenchmark: (ModelCatalogEntity) -> Unit = {},
    pendingDuplicateImport: PendingDuplicateCustomImport? = null,
    onResolveDuplicateImport: (replaceExisting: Boolean) -> Unit = {},
    onDismissDuplicateImport: () -> Unit = {},
    onClearAllCustoms: () -> Unit = {},
    onOpenLanNode: () -> Unit = {}
) {
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }

    // Remember the exact invoking slotId across the SAF activity launcher round-trip.
    // `null` is ONLY used when the user explicitly taps the header's "New Custom File/Folder" button.
    var pendingImportSlot by remember { mutableStateOf<LocalModelSlot?>(null) }
    var pendingTargetFileSlotId by remember { mutableStateOf<String?>(null) }
    var pendingTargetFolderSlotId by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(statusMessage) {
        if (!statusMessage.isNullOrBlank()) {
            snackbarHostState.showSnackbar(
                message = statusMessage,
                duration = SnackbarDuration.Short
            )
        }
    }

    LaunchedEffect(errorMessage) {
        if (!errorMessage.isNullOrBlank()) {
            snackbarHostState.showSnackbar(
                message = errorMessage,
                duration = SnackbarDuration.Long
            )
        }
    }

    val safPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        val slot = pendingImportSlot
        pendingImportSlot = null
        if (uri != null && slot != null) {
            onImportSlotUri(slot, uri)
            Toast.makeText(context, "Importing ${slot.displayName}...", Toast.LENGTH_SHORT).show()
        }
    }

    val slotFilePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        val targetSlotId = pendingTargetFileSlotId
        pendingTargetFileSlotId = null
        if (uri != null) {
            if (targetSlotId != null) {
                onImportFileIntoSlot(targetSlotId, uri)
                Toast.makeText(context, "Validating & importing into slot $targetSlotId...", Toast.LENGTH_SHORT).show()
            } else {
                onImportCustomFile(uri)
                Toast.makeText(context, "Validating & creating custom model slot...", Toast.LENGTH_SHORT).show()
            }
        }
    }

    val slotFolderPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { treeUri ->
        val targetSlotId = pendingTargetFolderSlotId
        pendingTargetFolderSlotId = null
        if (treeUri != null) {
            if (targetSlotId != null) {
                onImportFolderIntoSlot(targetSlotId, treeUri)
                Toast.makeText(context, "Validating & importing folder into slot $targetSlotId...", Toast.LENGTH_SHORT).show()
            } else {
                onImportCustomFolder(treeUri)
                Toast.makeText(context, "Validating & creating custom ONNX slot...", Toast.LENGTH_SHORT).show()
            }
        }
    }

    val totalBytes = remember(modelStatuses, catalogEntries) {
        modelStatuses.sumOf { it.sizeBytes } + catalogEntries.sumOf { it.sizeBytes }
    }
    val appRamMb = remember(modelStatuses, downloadState) { MemoryMonitor.currentAppRamMb() }
    val resolvedActiveSlotId = activeModelSlotId
        ?: catalogEntries.firstOrNull { it.isActive }?.id
    val activeDisplayName = catalogEntries.firstOrNull { it.id == resolvedActiveSlotId }?.displayName

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("local_models_back_button")
                ) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text("Local Models Manager", style = MaterialTheme.typography.titleLarge)
                    Text(
                        "filesDir/ecosystem/models/<slotId>/ • 100% offline after install",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(
                    onClick = onOpenLanNode,
                    modifier = Modifier.testTag("local_models_open_lan_node_button")
                ) {
                    Icon(
                        Icons.Rounded.Dns,
                        contentDescription = "Open CachyOS LAN Node",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }

            val onDeviceCatalog = remember(catalogEntries, whisperNativeReady) {
                if (whisperNativeReady) catalogEntries
                else catalogEntries.filter { it.engineFamily != "whisper_cpp" }
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 84.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Memory Safety Overview Card
                item {
                    HanjiCard(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(Icons.Filled.Memory, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Text("RAM & Storage Summary", style = MaterialTheme.typography.titleMedium)
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            MetricTile(
                                label = "Live App RAM",
                                value = MemoryMonitor.formatMb(appRamMb),
                                modifier = Modifier.weight(1f)
                            )
                            MetricTile(
                                label = "Models on Disk",
                                value = LocalModelManager.formatBytes(totalBytes),
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Spacer(Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Release AI models from RAM immediately after sync", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "Recommended ON for 4 GB–6 GB phones. Frees native contexts after every alignment run.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = releaseModelsAfterSync,
                                onCheckedChange = onToggleReleaseAfterSync,
                                modifier = Modifier.testTag("models_release_ram_switch")
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Keep bundle archive after install", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "OFF by default to save storage. Staging archives are deleted after SHA-256 verification and atomic unpack.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = keepBundleArchive,
                                onCheckedChange = onToggleKeepBundleArchive,
                                modifier = Modifier.testTag("models_keep_archive_switch")
                            )
                        }
                        if (!errorMessage.isNullOrBlank()) {
                            Spacer(Modifier.height(8.dp))
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.errorContainer,
                                modifier = Modifier.fillMaxWidth().testTag("model_error_banner")
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.Top
                                ) {
                                    Icon(
                                        Icons.Filled.WarningAmber,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        errorMessage,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onErrorContainer
                                    )
                                }
                            }
                        } else if (!statusMessage.isNullOrBlank()) {
                            Spacer(Modifier.height(8.dp))
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.7f),
                                modifier = Modifier.fillMaxWidth().testTag("model_status_banner")
                            ) {
                                Text(
                                    statusMessage,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        }
                    }
                }

                // Tier 1 Built-in Card
                item {
                    HanjiCard(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(Icons.Filled.Speed, contentDescription = null, tint = MaterialTheme.colorScheme.tertiary)
                                Column {
                                    Text("Tier 1 — Energy + Hangul Syllables", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                                    Text("Built-in • 0 MB download • < 30 MB peak RAM", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            StatusPill(text = "READY", positive = true)
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "Decodes one lyric line window at a time with MediaCodec (16 kHz mono PCM), builds a 20 ms RMS + vocal onset envelope, and snaps Hangul syllable-weighted word boundaries.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // Runtime Availability Note for Tier 2 & Tier 3
                item {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("NATIVE RUNTIME STATUS", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
                            if (runtimeCapabilities.isNotEmpty()) {
                                runtimeCapabilities.forEach { cap ->
                                    RuntimeRow(
                                        title = "${cap.displayName} • ${if (cap.loadedOk) "LOADED" else "NOT BUNDLED"}",
                                        ready = cap.loadedOk,
                                        note = cap.detail
                                    )
                                }
                            } else {
                                RuntimeRow("sherpa-onnx (v2.0.4 static ORT, 16 KB aligned)", sherpaNativeReady, sherpaStatusNote)
                                RuntimeRow("whisper.cpp (optional ARM CPU -nfa)", whisperNativeReady, whisperStatusNote)
                            }
                        }
                    }
                }

                // Unified AI #1 Speech Models Catalog & Explicit Custom-Slot Creation
                item(key = "speech_models_catalog_header") {
                    val activeEntry = catalogEntries.firstOrNull { it.id == resolvedActiveSlotId }
                    val customCount = catalogEntries.count { it.isCustom }
                    SpeechModelsCatalogHeader(
                        activeModelSlotId = resolvedActiveSlotId,
                        activeModelDisplayName = activeDisplayName,
                        activeEngineFamily = activeEntry?.engineFamily,
                        whisperNativeReady = whisperNativeReady,
                        sherpaNativeReady = sherpaNativeReady,
                        customCount = customCount,
                        onDeviceSttAvailable = onDeviceSttAvailable,
                        availMemWarning = speechRamWarning,
                        onImportCustomFile = {
                            pendingTargetFileSlotId = null
                            slotFilePicker.launch(arrayOf("*/*"))
                        },
                        onImportCustomFolder = {
                            pendingTargetFolderSlotId = null
                            slotFolderPicker.launch(null)
                        },
                        onClearAllCustoms = onClearAllCustoms
                    )
                }

                items(onDeviceCatalog, key = { "cat_${it.id}" }) { entry ->
                    ModelCatalogEntryCard(
                        entry = entry,
                        isActive = resolvedActiveSlotId == entry.id,
                        isSwitching = switchingModelSlotId == entry.id,
                        whisperNativeReady = whisperNativeReady,
                        sherpaNativeReady = sherpaNativeReady,
                        allEntries = onDeviceCatalog,
                        benchmarkResult = benchmarkResults[entry.id],
                        isBenchmarking = benchmarkingModelId == entry.id,
                        onRunBenchmark = onRunBenchmark,
                        onSetActive = { slotId -> onSetActiveModel(slotId) },
                        onTrySmallerModel = {
                            val smaller = onDeviceCatalog.firstOrNull { it.id == "sherpa_zipformer_ko_int8" && it.isInstalled && sherpaNativeReady }
                                ?: onDeviceCatalog.firstOrNull { it.id == "android_on_device" }
                            if (smaller != null) onSetActiveModel(smaller.id)
                        },
                        onImportFileIntoSlot = { targetSlotId ->
                            pendingTargetFileSlotId = targetSlotId
                            slotFilePicker.launch(arrayOf("*/*"))
                        },
                        onImportFolderIntoSlot = { targetSlotId ->
                            pendingTargetFolderSlotId = targetSlotId
                            slotFolderPicker.launch(null)
                        },
                        onReassignSlot = onReassignSlot,
                        onClearSlot = onClearCatalogModel
                    )
                }

                if (!whisperNativeReady) {
                    item(key = "whisper_moved_to_server_card") {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth().testTag("whisper_server_only_card")
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    "SERVER / CACHYOS NODE ONLY — WHISPER.CPP",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    "whisper.cpp models (tiny, base, small, medium, large-v3-turbo) run on your CachyOS LAN Node instead of Android. Manage, pull, push, and tune them there.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Button(
                                    onClick = onOpenLanNode,
                                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("open_lan_node_from_models_button")
                                ) {
                                    Icon(Icons.Rounded.Dns, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text("Open CachyOS LAN Node")
                                }
                            }
                        }
                    }
                }

                item { Spacer(Modifier.height(24.dp)) }
            }
        }

        pendingDuplicateImport?.let { dup ->
            AlertDialog(
                onDismissRequest = onDismissDuplicateImport,
                title = { Text("Duplicate Model Detected") },
                text = {
                    Text(
                        "'${dup.fileName ?: "Selected file"}' (${LocalModelManager.formatBytes(dup.sizeBytes)}) matches existing slot '${dup.existingEntry.displayName}' [${dup.existingEntry.id}]. Replace the existing slot or keep it as a separate custom slot?"
                    )
                },
                confirmButton = {
                    Button(
                        onClick = { onResolveDuplicateImport(true) },
                        modifier = Modifier.height(48.dp).testTag("duplicate_replace_existing_button")
                    ) { Text("Replace Existing") }
                },
                dismissButton = {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { onResolveDuplicateImport(false) },
                            modifier = Modifier.height(48.dp).testTag("duplicate_keep_separate_button")
                        ) { Text("Keep Separate") }
                        TextButton(onClick = onDismissDuplicateImport) { Text("Cancel") }
                    }
                }
            )
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(horizontal = 16.dp, vertical = 12.dp)
        )
    }
}

@Composable
private fun MetricTile(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = MaterialTheme.colorScheme.primary)
        }
    }
}

@Composable
private fun StatusPill(text: String, positive: Boolean) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = if (positive) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.secondaryContainer
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
            color = if (positive) MaterialTheme.colorScheme.onTertiaryContainer else MaterialTheme.colorScheme.onSecondaryContainer,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

@Composable
private fun RuntimeRow(title: String, ready: Boolean, note: String) {
    Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(
            imageVector = if (ready) Icons.Filled.CheckCircle else Icons.Filled.WarningAmber,
            contentDescription = null,
            tint = if (ready) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.secondary,
            modifier = Modifier.size(18.dp).padding(top = 2.dp)
        )
        Column {
            Text(title, style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold))
            Text(note, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
