package com.example.ui.screens

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import com.example.ui.components.HanjiCard

data class ModelDownloadProgressState(
    val slot: LocalModelSlot,
    val fraction: Float,
    val transferredBytes: Long,
    val totalBytes: Long,
    val isImporting: Boolean = false
)

/**
 * On-demand Local Models Manager inside Settings.
 * Manages app-private storage (`filesDir/alignment_models/`) for Tier 2 (`sherpa-onnx` int8)
 * and Tier 3 (`whisper.cpp` ggml-tiny) without bundling any models in the APK and using
 * zero-permission Storage Access Framework (SAF) for local imports.
 */
@Composable
fun LocalModelsManagerScreen(
    modelStatuses: List<LocalModelStatus>,
    catalogEntries: List<ModelCatalogEntity> = emptyList(),
    onDeviceSttAvailable: Boolean = false,
    speechRamWarning: String? = null,
    sherpaNativeReady: Boolean,
    sherpaStatusNote: String,
    whisperNativeReady: Boolean,
    whisperStatusNote: String,
    releaseModelsAfterSync: Boolean,
    downloadState: ModelDownloadProgressState?,
    statusMessage: String?,
    onBack: () -> Unit,
    onToggleReleaseAfterSync: (Boolean) -> Unit,
    onDownloadSlot: (LocalModelSlot) -> Unit,
    onCancelDownload: () -> Unit,
    onImportSlotUri: (LocalModelSlot, Uri) -> Unit,
    onDeleteSlot: (LocalModelSlot) -> Unit,
    onSelectSpeechModel: (ModelCatalogEntity) -> Unit = {},
    onImportCustomBinUri: (Uri) -> Unit = {},
    onImportCustomOnnxTreeUri: (Uri) -> Unit = {},
    onDeleteCatalogModel: (ModelCatalogEntity) -> Unit = {}
) {
    val context = LocalContext.current
    var pendingImportSlot by remember { mutableStateOf<LocalModelSlot?>(null) }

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

    val customBinPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            onImportCustomBinUri(uri)
            Toast.makeText(context, "Validating & importing .bin model...", Toast.LENGTH_SHORT).show()
        }
    }

    val customOnnxFolderPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { treeUri ->
        if (treeUri != null) {
            onImportCustomOnnxTreeUri(treeUri)
            Toast.makeText(context, "Validating & importing .onnx folder...", Toast.LENGTH_SHORT).show()
        }
    }

    val totalBytes = remember(modelStatuses) { modelStatuses.sumOf { it.sizeBytes } }
    val appRamMb = remember(modelStatuses, downloadState) { MemoryMonitor.currentAppRamMb() }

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
                    "App-private storage • 100% offline • < 8 GB RAM safe",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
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
                    if (!statusMessage.isNullOrBlank()) {
                        Spacer(Modifier.height(8.dp))
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.7f),
                            modifier = Modifier.fillMaxWidth()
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
                        RuntimeRow("Tier 2 • sherpa-onnx (v1.12.10+, 16 KB aligned)", sherpaNativeReady, sherpaStatusNote)
                        RuntimeRow("Tier 3 • whisper.cpp (ARM CPU -nfa)", whisperNativeReady, whisperStatusNote)
                    }
                }
            }

            // Phase C: AI #1 Speech Models Catalog & Custom SAF Imports
            item(key = "speech_models_catalog_header") {
                SpeechModelsCatalogHeader(
                    onDeviceSttAvailable = onDeviceSttAvailable,
                    availMemWarning = speechRamWarning,
                    onImportCustomBin = { customBinPicker.launch(arrayOf("*/*")) },
                    onImportCustomOnnxFolder = { customOnnxFolderPicker.launch(null) }
                )
            }

            items(catalogEntries, key = { "cat_${it.id}" }) { entry ->
                ModelCatalogEntryCard(
                    entry = entry,
                    onSelectActive = onSelectSpeechModel,
                    onDelete = onDeleteCatalogModel
                )
            }

            // Downloadable / SAF-importable alignment model slots
            LocalModelSlot.entries.forEach { slot ->
                val status = modelStatuses.firstOrNull { it.slot == slot }
                    ?: LocalModelStatus(slot, false, 0L, "", 0L)
                val activeTransfer = downloadState?.takeIf { it.slot == slot }
                item(key = slot.id) {
                    HanjiCard(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(slot.displayName, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                                Text(
                                    "${slot.fileName} • Est. ${slot.approxSizeLabel}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            StatusPill(
                                text = if (status.isInstalled) LocalModelManager.formatBytes(status.sizeBytes) else "MISSING",
                                positive = status.isInstalled
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(
                            slot.compatibilityNote,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        if (activeTransfer != null) {
                            Spacer(Modifier.height(8.dp))
                            if (activeTransfer.fraction > 0f) {
                                LinearProgressIndicator(
                                    progress = { activeTransfer.fraction },
                                    modifier = Modifier.fillMaxWidth()
                                )
                            } else {
                                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                            }
                            Spacer(Modifier.height(4.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                val verb = if (activeTransfer.isImporting) "Importing" else "Downloading"
                                val sizeInfo = if (activeTransfer.totalBytes > 0L) {
                                    "${LocalModelManager.formatBytes(activeTransfer.transferredBytes)} / ${LocalModelManager.formatBytes(activeTransfer.totalBytes)}"
                                } else {
                                    LocalModelManager.formatBytes(activeTransfer.transferredBytes)
                                }
                                Text("$verb: $sizeInfo", style = MaterialTheme.typography.labelSmall)
                                OutlinedButton(
                                    onClick = onCancelDownload,
                                    modifier = Modifier.height(48.dp).testTag("cancel_model_download_${slot.id}")
                                ) {
                                    Icon(Icons.Filled.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Cancel")
                                }
                            }
                        } else {
                            Spacer(Modifier.height(10.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Button(
                                    onClick = { onDownloadSlot(slot) },
                                    enabled = downloadState == null,
                                    modifier = Modifier.weight(1f).height(48.dp).testTag("download_model_${slot.id}")
                                ) {
                                    Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(if (status.isInstalled) "Re-download" else "Download")
                                }
                                OutlinedButton(
                                    onClick = {
                                        pendingImportSlot = slot
                                        safPicker.launch(slot.safMimeTypes)
                                    },
                                    enabled = downloadState == null,
                                    modifier = Modifier.weight(1f).height(48.dp).testTag("import_model_${slot.id}")
                                ) {
                                    Icon(Icons.Filled.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Import SAF")
                                }
                                IconButton(
                                    onClick = { onDeleteSlot(slot) },
                                    enabled = status.isInstalled && downloadState == null,
                                    modifier = Modifier.testTag("delete_model_${slot.id}")
                                ) {
                                    Icon(
                                        Icons.Filled.DeleteOutline,
                                        contentDescription = "Delete ${slot.displayName}",
                                        tint = if (status.isInstalled) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(24.dp)) }
        }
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
