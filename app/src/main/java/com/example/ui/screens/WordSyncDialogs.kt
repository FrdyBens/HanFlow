package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CompareArrows
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.db.WordTimingEntity
import com.example.engine.LrcParser
import com.example.engine.alignment.AlignmentProgress
import com.example.engine.alignment.MemoryMonitor
import com.example.engine.alignment.WordSyncEngine

/**
 * Dialog launched by "Auto-Align Words (Offline)" in Song Studio.
 * Lets the user pick Tier 1 / Tier 2 / Tier 3 and run alignment on either the whole layer
 * or just the selected lyric line, without overwriting raw imported LRC/YAML text.
 */
@Composable
fun AutoAlignSetupDialog(
    defaultEngine: WordSyncEngine,
    selectedLineIndex: Int,
    selectedLineText: String?,
    totalTimedLines: Int,
    sherpaReadyLabel: String,
    whisperReadyLabel: String,
    onRunFullLayer: (WordSyncEngine) -> Unit,
    onRunSingleLine: (WordSyncEngine) -> Unit,
    onOpenModelsManager: () -> Unit,
    onDismiss: () -> Unit
) {
    var chosenEngine by remember(defaultEngine) { mutableStateOf(defaultEngine) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Auto-Align Words (Offline)") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    "Stores word timings in Room tagged by engine without overwriting your raw LRC/YAML lyrics.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                WordSyncEngine.availableSelectableEngines().forEach { eng ->
                    val selected = chosenEngine == eng
                    val subNote = when (eng) {
                        WordSyncEngine.ENERGY_LOCAL -> "Built-in • 0 MB download • Ready"
                        WordSyncEngine.SHERPA_ONNX -> sherpaReadyLabel
                        WordSyncEngine.WHISPER_CPP -> whisperReadyLabel
                        else -> eng.modelSummary
                    }
                    Surface(
                        onClick = { chosenEngine = eng },
                        shape = RoundedCornerShape(12.dp),
                        color = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
                        else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                        border = BorderStroke(
                            width = if (selected) 1.5.dp else 1.dp,
                            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                        ),
                        modifier = Modifier.fillMaxWidth().testTag("align_setup_option_${eng.dbTag}")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(selected = selected, onClick = { chosenEngine = eng })
                            Column(modifier = Modifier.weight(1f)) {
                                Text(eng.tierLabel, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold))
                                Text(subNote, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }

                if (chosenEngine != WordSyncEngine.ENERGY_LOCAL) {
                    TextButton(
                        onClick = {
                            onDismiss()
                            onOpenModelsManager()
                        },
                        modifier = Modifier.height(48.dp)
                    ) {
                        Text("Manage Downloaded Models")
                    }
                }

                if (!selectedLineText.isNullOrBlank()) {
                    HorizontalDivider()
                    Text(
                        "Selected Line #${selectedLineIndex + 1}: \"$selectedLineText\"",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.secondary
                    )
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!selectedLineText.isNullOrBlank()) {
                    OutlinedButton(
                        onClick = { onRunSingleLine(chosenEngine) },
                        modifier = Modifier.height(48.dp).testTag("align_single_line_button")
                    ) { Text("Line Only") }
                }
                Button(
                    onClick = { onRunFullLayer(chosenEngine) },
                    enabled = totalTimedLines > 0,
                    modifier = Modifier.height(48.dp).testTag("align_all_lines_button")
                ) { Text("Align All ($totalTimedLines)") }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

/**
 * Live benchmark & safety dialog during offline word alignment.
 * Shows current line (`12 / 42`), active engine name, elapsed time, live app RAM usage
 * (`Debug.getNativeHeapAllocatedSize()` + JVM heap), and a working Cancel button.
 */
@Composable
fun AlignmentProgressDialog(
    progress: AlignmentProgress,
    onCancel: () -> Unit
) {
    val pct = if (progress.totalLines > 0) {
        (progress.currentLine.toFloat() / progress.totalLines.toFloat()).coerceIn(0f, 1f)
    } else 0f

    AlertDialog(
        onDismissRequest = onCancel,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Filled.GraphicEq, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text("Aligning Words Offline")
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    progress.engine.tierLabel,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.primary
                )
                LinearProgressIndicator(progress = { pct }, modifier = Modifier.fillMaxWidth())
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(
                        "Line ${progress.currentLine} / ${progress.totalLines}",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold)
                    )
                    Text(
                        "${"%.1f".format(progress.elapsedMs / 1000.0)}s elapsed",
                        style = MaterialTheme.typography.labelMedium
                    )
                }
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Filled.Memory, contentDescription = null, modifier = Modifier.size(16.dp))
                            Text("App RAM (Native + JVM)", style = MaterialTheme.typography.labelSmall)
                        }
                        Text(
                            MemoryMonitor.formatMb(progress.currentRamMb),
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.tertiary
                        )
                    }
                }
                Text(
                    "\"${progress.lineText}\"",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2
                )
            }
        },
        confirmButton = {},
        dismissButton = {
            OutlinedButton(
                onClick = onCancel,
                modifier = Modifier.height(48.dp).testTag("cancel_alignment_button")
            ) {
                Icon(Icons.Filled.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Cancel")
            }
        }
    )
}

/**
 * Side-by-side comparison sheet/dialog for a single lyric line.
 * Lets the user quickly re-align that line with Tier 1, Tier 2, or Tier 3, preview each result
 * (start/end timestamps, elapsed ms, peak RAM MB), preview audio, and tap "Keep" on the winner.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LineEngineCompareDialog(
    lineIndex: Int,
    lineText: String,
    timingsForLine: List<WordTimingEntity>,
    onRealignWithEngine: (WordSyncEngine) -> Unit,
    onKeepEngine: (WordSyncEngine) -> Unit,
    onPreviewRange: (Long, Long) -> Unit,
    onDismiss: () -> Unit
) {
    val grouped = remember(timingsForLine) {
        timingsForLine.groupBy { WordSyncEngine.fromTag(it.sourceEngine) }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Filled.CompareArrows, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text("Compare Engines — Line #${lineIndex + 1}")
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    lineText,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                )
                Text(
                    "Re-align just this line with any engine and keep whichever timing sounds tightest.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    WordSyncEngine.availableSelectableEngines().forEach { eng ->
                        OutlinedButton(
                            onClick = { onRealignWithEngine(eng) },
                            modifier = Modifier.height(48.dp).testTag("compare_run_${eng.dbTag}")
                        ) {
                            Text(
                                when (eng) {
                                    WordSyncEngine.ENERGY_LOCAL -> "Run Tier 1"
                                    WordSyncEngine.SHERPA_ONNX -> "Run Tier 2"
                                    WordSyncEngine.WHISPER_CPP -> "Run Tier 3"
                                    else -> eng.shortBadge
                                }
                            )
                        }
                    }
                }

                HorizontalDivider()

                if (grouped.isEmpty()) {
                    Text(
                        "No engine timings saved for this line yet. Tap Run Tier 1 above to benchmark.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    grouped.entries.forEach { (eng, words) ->
                        val isActive = words.any { it.isActive }
                        val first = words.firstOrNull()
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (isActive) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                            else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            border = BorderStroke(
                                width = if (isActive) 1.5.dp else 1.dp,
                                color = if (isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            eng.shortBadge + if (isActive) " (ACTIVE)" else "",
                                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                            color = if (isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                        )
                                        if (first != null) {
                                            Text(
                                                "${first.elapsedMs} ms • Peak ${MemoryMonitor.formatMb(first.peakMemMb)}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                    if (!isActive) {
                                        Button(
                                            onClick = { onKeepEngine(eng) },
                                            modifier = Modifier.height(48.dp).testTag("keep_engine_${eng.dbTag}")
                                        ) {
                                            Icon(Icons.Filled.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Keep")
                                        }
                                    }
                                }
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    words.sortedBy { it.wordIndex }.forEach { w ->
                                        Surface(
                                            onClick = { onPreviewRange(w.startMs, w.endMs) },
                                            shape = RoundedCornerShape(6.dp),
                                            color = MaterialTheme.colorScheme.surface
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                                            ) {
                                                Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(12.dp))
                                                Text(
                                                    "${w.wordText} (${LrcParser.formatTimestamp(w.startMs)})",
                                                    style = MaterialTheme.typography.labelSmall
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Done") }
        }
    )
}
