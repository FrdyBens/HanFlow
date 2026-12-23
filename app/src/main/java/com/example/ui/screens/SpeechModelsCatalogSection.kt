package com.example.ui.screens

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
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.db.ModelCatalogEntity
import com.example.engine.alignment.LocalModelManager
import com.example.engine.alignment.ModelCatalog
import com.example.ui.components.HanjiCard

/**
 * Phase C unified AI #1 Speech Models catalog & SAF custom import controls
 * (`.bin` with GGML header check, `.onnx` folder with `tokens.txt` check,
 * single-model RAM lock, and low-memory warnings).
 */
@Composable
internal fun SpeechModelsCatalogHeader(
    onDeviceSttAvailable: Boolean,
    availMemWarning: String?,
    onImportCustomBin: () -> Unit,
    onImportCustomOnnxFolder: () -> Unit
) {
    HanjiCard(modifier = Modifier.fillMaxWidth()) {
        Text(
            "AI #1 • SPEECH MODELS & CUSTOM SAF IMPORTS",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.secondary
        )
        Spacer(Modifier.height(4.dp))
        Text(
            if (onDeviceSttAvailable) {
                "Built-in Android On-Device STT (API 31+) is READY — zero audio ever leaves this device."
            } else {
                "Android On-Device STT offline pack is missing on this device. Cloud STT is blocked for privacy — install the system offline pack or import a local model."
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
                    Icon(Icons.Filled.WarningAmber, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                    Text(availMemWarning, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onErrorContainer)
                }
            }
        }

        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = onImportCustomBin,
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("import_custom_bin_button")
            ) {
                Icon(Icons.Filled.UploadFile, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Import .bin")
            }
            OutlinedButton(
                onClick = onImportCustomOnnxFolder,
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("import_custom_onnx_folder_button")
            ) {
                Icon(Icons.Filled.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Import .onnx Folder")
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            "Copies into private filesDir/models/<id>/ • verifies GGML magic header (.bin) or companion tokens.txt (.onnx).",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
internal fun ModelCatalogEntryCard(
    entry: ModelCatalogEntity,
    onSelectActive: (ModelCatalogEntity) -> Unit,
    onDelete: (ModelCatalogEntity) -> Unit
) {
    val officialSpec = ModelCatalog.officialSpecs.firstOrNull { it.id == entry.id }
    val sizeLabel = if (entry.sizeBytes > 0L) {
        LocalModelManager.formatBytes(entry.sizeBytes)
    } else {
        officialSpec?.approxSizeLabel ?: "—"
    }

    HanjiCard(modifier = Modifier.fillMaxWidth()) {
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
                    text = "${entry.engineFamily} • $sizeLabel • ~${entry.estimatedPeakRamMb} MB peak RAM" +
                        if (entry.isCustom) " • CUSTOM" else "",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = when {
                    entry.isActive -> MaterialTheme.colorScheme.tertiaryContainer
                    entry.isInstalled -> MaterialTheme.colorScheme.primaryContainer
                    else -> MaterialTheme.colorScheme.secondaryContainer
                },
                border = if (entry.isActive) BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary) else null
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (entry.isActive) {
                        Icon(Icons.Filled.CheckCircle, contentDescription = null, modifier = Modifier.size(12.dp), tint = MaterialTheme.colorScheme.onTertiaryContainer)
                    }
                    Text(
                        text = when {
                            entry.isActive -> "ACTIVE"
                            entry.isInstalled -> "INSTALLED"
                            else -> "NOT INSTALLED"
                        },
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold)
                    )
                }
            }
        }

        if (!officialSpec?.notes.isNullOrBlank()) {
            Spacer(Modifier.height(4.dp))
            Text(officialSpec.notes, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }

        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (entry.role == "speech_asr") {
                Button(
                    onClick = { onSelectActive(entry) },
                    enabled = !entry.isActive,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("select_speech_model_${entry.id}")
                ) {
                    Text(if (entry.isActive) "Selected" else "Select Active")
                }
            } else {
                Spacer(Modifier.weight(1f))
            }

            if (entry.id != "android_on_device") {
                IconButton(
                    onClick = { onDelete(entry) },
                    enabled = entry.isInstalled || entry.isCustom,
                    modifier = Modifier.testTag("delete_catalog_model_${entry.id}")
                ) {
                    Icon(
                        imageVector = Icons.Filled.DeleteOutline,
                        contentDescription = "Delete ${entry.displayName}",
                        tint = if (entry.isInstalled || entry.isCustom) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                        }
                    )
                }
            }
        }
    }
}
