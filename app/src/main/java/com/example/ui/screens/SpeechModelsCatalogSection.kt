package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DriveFileMove
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.OpenInBrowser
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import com.example.engine.alignment.ModelCatalog
import com.example.engine.speech.BenchmarkVerdict
import com.example.engine.speech.ModelBenchmarkResult
import com.example.engine.speech.ModelBundleManager
import com.example.engine.speech.ModelRegistry
import com.example.ui.components.HanjiCard
import java.util.Locale

private data class ManualSourceInfo(val sourceLabel: String, val directUrl: String)

private fun manualSourceFor(modelId: String): ManualSourceInfo? = when (modelId) {
    "whisper_tiny_q5_1" -> ManualSourceInfo(
        "Hugging Face • ggerganov/whisper.cpp (ggml-tiny-q5_1.bin)",
        "https://huggingface.co/ggerganov/whisper.cpp/resolve/main/ggml-tiny-q5_1.bin"
    )
    "whisper_base_q5_1" -> ManualSourceInfo(
        "Hugging Face • ggerganov/whisper.cpp (ggml-base-q5_1.bin)",
        "https://huggingface.co/ggerganov/whisper.cpp/resolve/main/ggml-base-q5_1.bin"
    )
    "whisper_small_q5_1" -> ManualSourceInfo(
        "Hugging Face • ggerganov/whisper.cpp (ggml-small-q5_1.bin)",
        "https://huggingface.co/ggerganov/whisper.cpp/resolve/main/ggml-small-q5_1.bin"
    )
    "sherpa_sensevoice_int8" -> ManualSourceInfo(
        "GitHub • k2-fsa/sherpa-onnx (SenseVoice int8 archive, HTTP 200 verified)",
        "https://github.com/k2-fsa/sherpa-onnx/releases/download/asr-models/sherpa-onnx-sense-voice-zh-en-ja-ko-yue-int8-2025-09-09.tar.bz2"
    )
    "sherpa_zipformer_ko_int8" -> ManualSourceInfo(
        "GitHub • k2-fsa/sherpa-onnx (Korean Zipformer archive, HTTP 200 verified)",
        "https://github.com/k2-fsa/sherpa-onnx/releases/download/asr-models/sherpa-onnx-zipformer-korean-2024-06-24.tar.bz2"
    )
    "silero_vad" -> ManualSourceInfo(
        "GitHub • k2-fsa/sherpa-onnx (silero_vad.onnx, HTTP 200 verified)",
        "https://github.com/k2-fsa/sherpa-onnx/releases/download/asr-models/silero_vad.onnx"
    )
    else -> null
}

/**
 * HanFlow 2.0 unified AI #1 Speech Models header & explicit custom-slot import controls.
 */
@Composable
internal fun SpeechModelsCatalogHeader(
    activeModelSlotId: String?,
    activeModelDisplayName: String?,
    activeEngineFamily: String? = null,
    whisperNativeReady: Boolean = false,
    sherpaNativeReady: Boolean = false,
    customCount: Int = 0,
    onDeviceSttAvailable: Boolean,
    availMemWarning: String?,
    onImportCustomFile: () -> Unit,
    onImportCustomFolder: () -> Unit,
    onClearAllCustoms: () -> Unit = {}
) {
    var confirmClearCustoms by remember { mutableStateOf(false) }
    val activeRuntimeMissing = activeEngineFamily == "whisper_cpp" && !whisperNativeReady
    HanjiCard(modifier = Modifier.fillMaxWidth()) {
        Text(
            "SPEECH MODELS & SLOT-TARGETED IMPORTS",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = if (activeRuntimeMissing) {
                "Active slot: ${activeModelDisplayName ?: activeModelSlotId} • Runtime missing (fallback active)"
            } else {
                "Active slot: ${activeModelDisplayName ?: activeModelSlotId ?: "Android On-Device STT"}"
            },
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
            color = if (activeRuntimeMissing) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.testTag("active_speech_slot_summary")
        )
        if (sherpaNativeReady) {
            Spacer(Modifier.height(2.dp))
            Text(
                "Recommended: sherpa-onnx Zipformer Korean (int8) • bundled v2.0.4 runtime loaded.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.tertiary
            )
        }
        Spacer(Modifier.height(2.dp))
        Text(
            if (onDeviceSttAvailable) {
                "Android On-Device STT (API 31+) is READY — zero audio ever leaves this device."
            } else {
                "Android On-Device STT offline pack is missing on this device. Cloud STT is blocked for privacy — install the system offline pack or import a sherpa-onnx bundle."
            },
            style = MaterialTheme.typography.bodySmall,
            color = if (onDeviceSttAvailable) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error
        )

        if (!availMemWarning.isNullOrBlank()) {
            Spacer(Modifier.height(8.dp))
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                    Text(availMemWarning, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onErrorContainer)
                }
            }
        }

        Spacer(Modifier.height(10.dp))
        Text(
            "To import directly into a specific model slot, tap 'Import File' or 'Import Folder' on that card below. Use these buttons only to create a new custom slot:",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = onImportCustomFile,
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("import_custom_slot_file_button")
            ) {
                Icon(Icons.Rounded.UploadFile, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("New Custom File")
            }
            OutlinedButton(
                onClick = onImportCustomFolder,
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("import_custom_slot_folder_button")
            ) {
                Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("New Custom Folder")
            }
        }
        if (customCount > 0) {
            Spacer(Modifier.height(6.dp))
            OutlinedButton(
                onClick = { confirmClearCustoms = true },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("clear_all_customs_button")
            ) {
                Icon(Icons.Rounded.DeleteOutline, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.error)
                Spacer(Modifier.width(6.dp))
                Text("Clear All Customs ($customCount)", color = MaterialTheme.colorScheme.error)
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            "Private filesDir/ecosystem/models/<slotId>/ • validates .bin/.gguf magic bytes or .onnx + tokens.txt.",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }

    if (confirmClearCustoms) {
        AlertDialog(
            onDismissRequest = { confirmClearCustoms = false },
            title = { Text("Clear All Custom Slots?") },
            text = { Text("Removes all $customCount custom imported model slot(s) from app storage. Official catalog slots are untouched.") },
            confirmButton = {
                Button(
                    onClick = {
                        confirmClearCustoms = false
                        onClearAllCustoms()
                    },
                    modifier = Modifier.height(48.dp).testTag("confirm_clear_all_customs_button")
                ) { Text("Clear All") }
            },
            dismissButton = {
                TextButton(onClick = { confirmClearCustoms = false }) { Text("Cancel") }
            }
        )
    }
}

/**
 * Slot-aware model card featuring explicit `slot.id` wiring for Set Active, SAF Import (File & Folder),
 * Move/Reassign to compatible slot, Clear Slot, Manual Fallback guide, and Performance Benchmark.
 */
@Composable
internal fun ModelCatalogEntryCard(
    entry: ModelCatalogEntity,
    isActive: Boolean,
    isSwitching: Boolean,
    whisperNativeReady: Boolean = false,
    sherpaNativeReady: Boolean = false,
    allEntries: List<ModelCatalogEntity>,
    benchmarkResult: ModelBenchmarkResult? = null,
    isBenchmarking: Boolean = false,
    onRunBenchmark: (ModelCatalogEntity) -> Unit = {},
    onSetActive: (slotId: String) -> Unit,
    onTrySmallerModel: () -> Unit = {},
    onImportFileIntoSlot: (targetSlotId: String) -> Unit,
    onImportFolderIntoSlot: (targetSlotId: String) -> Unit,
    onReassignSlot: (sourceSlotId: String, destSlotId: String) -> Unit,
    onClearSlot: (ModelCatalogEntity) -> Unit
) {
    val context = LocalContext.current
    val runtimeMissing = entry.engineFamily == "whisper_cpp" && !whisperNativeReady
    val isRecommended = entry.id == "sherpa_zipformer_ko_int8" && sherpaNativeReady
    var showManualFallback by remember { mutableStateOf(!entry.isInstalled && entry.id != ModelRegistry.BUILTIN_SLOT_ID) }
    var showReassignDialog by remember { mutableStateOf(false) }

    val officialSpec = ModelCatalog.officialSpecs.firstOrNull { it.id == entry.id }
    val manualSource = remember(entry.id) { manualSourceFor(entry.id) }
    val acceptedExts = remember(entry.engineFamily, entry.role) {
        ModelRegistry.acceptedExtensionsFor(entry)
    }
    val reassignTargets = remember(entry, allEntries) {
        ModelRegistry.compatibleReassignTargets(entry, allEntries)
    }
    val sizeLabel = if (entry.sizeBytes > 0L) {
        LocalModelManager.formatBytes(entry.sizeBytes)
    } else {
        officialSpec?.approxSizeLabel ?: "—"
    }

    HanjiCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("model_slot_card_${entry.id}")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = entry.displayName,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                )
                Text(
                    text = "${entry.id} • ${entry.engineFamily} • $sizeLabel • ~${entry.estimatedPeakRamMb} MB RAM" +
                        if (entry.isCustom) " • CUSTOM" else "",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = when {
                    runtimeMissing -> MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.8f)
                    isActive -> MaterialTheme.colorScheme.primaryContainer
                    isRecommended -> MaterialTheme.colorScheme.tertiaryContainer
                    entry.isInstalled -> MaterialTheme.colorScheme.secondaryContainer
                    else -> MaterialTheme.colorScheme.surfaceVariant
                },
                border = if (isActive && !runtimeMissing) BorderStroke(1.dp, MaterialTheme.colorScheme.primary) else null,
                modifier = Modifier.testTag("model_status_badge_${entry.id}")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (isActive && !runtimeMissing) {
                        Icon(
                            Icons.Rounded.CheckCircle,
                            contentDescription = "Active model",
                            modifier = Modifier.size(12.dp),
                            tint = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    } else if (runtimeMissing) {
                        Icon(
                            Icons.Rounded.WarningAmber,
                            contentDescription = "Runtime missing",
                            modifier = Modifier.size(12.dp),
                            tint = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                    Text(
                        text = when {
                            runtimeMissing -> "Runtime missing (fallback active)"
                            isActive -> "Active"
                            entry.isInstalled && isRecommended -> "Ready • Recommended"
                            entry.isInstalled -> "Ready"
                            isRecommended -> "Recommended"
                            else -> "Not Installed"
                        },
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = when {
                            runtimeMissing -> MaterialTheme.colorScheme.onSecondaryContainer
                            isActive -> MaterialTheme.colorScheme.onPrimaryContainer
                            isRecommended -> MaterialTheme.colorScheme.onTertiaryContainer
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                }
            }
        }

        if (entry.id != ModelRegistry.BUILTIN_SLOT_ID) {
            Spacer(Modifier.height(2.dp))
            Text(
                text = "Bundle: ${ModelBundleManager.canonicalBundleFileName(entry.id)}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.85f)
            )
        }

        if (!officialSpec?.notes.isNullOrBlank()) {
            Spacer(Modifier.height(4.dp))
            Text(officialSpec.notes, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }

        // Primary action row: Test Performance + Set Active + Clear Slot
        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedButton(
                onClick = { onRunBenchmark(entry) },
                enabled = !isBenchmarking && !isSwitching,
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("benchmark_model_${entry.id}")
            ) {
                if (isBenchmarking) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(6.dp))
                    Text("Testing...")
                } else {
                    Icon(Icons.Rounded.Speed, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Test")
                }
            }
            if (entry.role == "speech_asr") {
                val canActivate = !runtimeMissing && entry.isInstalled && !isActive && !isSwitching && !isBenchmarking
                Button(
                    onClick = { onSetActive(entry.id) },
                    enabled = canActivate,
                    modifier = Modifier
                        .weight(1.25f)
                        .height(48.dp)
                        .testTag("select_speech_model_${entry.id}")
                ) {
                    if (isSwitching) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Switching...")
                    } else {
                        Text(
                            when {
                                runtimeMissing -> "Fallback Active"
                                isActive -> "Active"
                                !entry.isInstalled -> "Import First"
                                else -> "Set as Active"
                            }
                        )
                    }
                }
            }
            if (entry.id != ModelRegistry.BUILTIN_SLOT_ID) {
                IconButton(
                    onClick = { onClearSlot(entry) },
                    enabled = (entry.isInstalled || entry.isCustom) && !isSwitching,
                    modifier = Modifier.testTag("delete_catalog_model_${entry.id}")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = "Clear ${entry.displayName}",
                        tint = if (entry.isInstalled || entry.isCustom) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                        }
                    )
                }
            }
        }

        // Reversible slot management actions (Import directly into THIS slot / Move to another compatible slot)
        if (entry.id != ModelRegistry.BUILTIN_SLOT_ID) {
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = { onImportFileIntoSlot(entry.id) },
                    enabled = !isSwitching,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("import_slot_file_${entry.id}")
                ) {
                    Icon(Icons.Rounded.UploadFile, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(if (entry.isInstalled) "Replace File" else "Import File")
                }
                if (entry.engineFamily != "whisper_cpp") {
                    OutlinedButton(
                        onClick = { onImportFolderIntoSlot(entry.id) },
                        enabled = !isSwitching,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("import_slot_folder_${entry.id}")
                    ) {
                        Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Import Folder")
                    }
                } else if (entry.isInstalled && reassignTargets.isNotEmpty()) {
                    OutlinedButton(
                        onClick = { showReassignDialog = true },
                        enabled = !isSwitching,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("reassign_slot_${entry.id}")
                    ) {
                        Icon(Icons.Rounded.DriveFileMove, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Move Slot")
                    }
                }
            }
            if (entry.engineFamily != "whisper_cpp" && entry.isInstalled && reassignTargets.isNotEmpty()) {
                Spacer(Modifier.height(4.dp))
                TextButton(
                    onClick = { showReassignDialog = true },
                    modifier = Modifier.testTag("reassign_slot_${entry.id}")
                ) {
                    Icon(Icons.Rounded.DriveFileMove, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Move / Reassign to Another Slot")
                }
            }
            Text(
                "Accepts: ${acceptedExts.joinToString(", ")}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        // Benchmark Result Card
        AnimatedVisibility(visible = benchmarkResult != null) {
            benchmarkResult?.let { bench ->
                Spacer(Modifier.height(8.dp))
                val verdictColor = when (bench.verdict) {
                    BenchmarkVerdict.FAST_RECOMMENDED -> MaterialTheme.colorScheme.primary
                    BenchmarkVerdict.BALANCED -> MaterialTheme.colorScheme.secondary
                    BenchmarkVerdict.HEAVY_FOR_DEVICE -> MaterialTheme.colorScheme.error
                }
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    border = BorderStroke(1.dp, verdictColor.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth().testTag("benchmark_result_${entry.id}")
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("BENCHMARK RESULT", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = verdictColor.copy(alpha = 0.16f)
                            ) {
                                Text(
                                    bench.verdict.label,
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = verdictColor,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            BenchStat("Load", "${bench.loadTimeMs} ms")
                            BenchStat("Speed (RTF)", String.format(Locale.US, "%.2fx RT", bench.rtf))
                            BenchStat("Peak RAM", "${bench.peakRamMb} MB")
                        }
                        if (!bench.ramWarning.isNullOrBlank()) {
                            Text(
                                bench.ramWarning,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                        Text(
                            "Sample: ${bench.sampleTranscript}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            bench.note,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (entry.role == "speech_asr") {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (!isActive && entry.isInstalled) {
                                    Button(
                                        onClick = { onSetActive(entry.id) },
                                        enabled = !isSwitching,
                                        modifier = Modifier.weight(1f).height(48.dp)
                                    ) { Text("Set as Active Model") }
                                }
                                if (bench.verdict == BenchmarkVerdict.HEAVY_FOR_DEVICE) {
                                    OutlinedButton(
                                        onClick = onTrySmallerModel,
                                        modifier = Modifier.weight(1f).height(48.dp)
                                    ) { Text("Try Smaller Model") }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Manual Fallback ("Where to Get It" — wired strictly to THIS card's entry.id)
        if (manualSource != null) {
            Spacer(Modifier.height(4.dp))
            TextButton(onClick = { showManualFallback = !showManualFallback }) {
                Text(
                    if (showManualFallback) "Hide Download Guide" else "Where to Get It (Manual Download)",
                    style = MaterialTheme.typography.labelSmall
                )
            }
            AnimatedVisibility(visible = showManualFallback) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            "Source: ${manualSource.sourceLabel}",
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold)
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                    cm?.setPrimaryClip(ClipData.newPlainText("Model URL", manualSource.directUrl))
                                    Toast.makeText(context, "Direct link copied", Toast.LENGTH_SHORT).show()
                                },
                                modifier = Modifier.weight(1f).height(48.dp)
                            ) {
                                Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Copy Link", style = MaterialTheme.typography.labelSmall)
                            }
                            OutlinedButton(
                                onClick = {
                                    runCatching {
                                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(manualSource.directUrl)))
                                    }.onFailure {
                                        Toast.makeText(context, "No browser available", Toast.LENGTH_SHORT).show()
                                    }
                                },
                                modifier = Modifier.weight(1f).height(48.dp)
                            ) {
                                Icon(Icons.Rounded.OpenInBrowser, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Browser", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                        OutlinedButton(
                            onClick = {
                                if (officialSpec?.primaryExtension == ".bin") {
                                    onImportFileIntoSlot(entry.id)
                                } else {
                                    onImportFolderIntoSlot(entry.id)
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("manual_import_into_${entry.id}")
                        ) {
                            Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Import Local File into ${entry.displayName}")
                        }
                    }
                }
            }
        }
    }

    if (showReassignDialog) {
        AlertDialog(
            onDismissRequest = { showReassignDialog = false },
            title = { Text("Move '${entry.displayName}' to Slot") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Files will move cleanly without re-downloading. Choose a compatible ${entry.engineFamily} destination:",
                        style = MaterialTheme.typography.bodySmall
                    )
                    reassignTargets.forEach { target ->
                        OutlinedButton(
                            onClick = {
                                showReassignDialog = false
                                onReassignSlot(entry.id, target.id)
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("reassign_target_${entry.id}_to_${target.id}")
                        ) {
                            Text("${target.displayName} [${target.id}]")
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showReassignDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun BenchStat(label: String, value: String) {
    Column {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
    }
}
