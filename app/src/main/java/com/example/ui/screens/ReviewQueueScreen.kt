package com.example.ui.screens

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
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.db.SrsItemEntity
import com.example.engine.LocalAutoReplayController
import com.example.ui.components.AudioPlayButton
import com.example.ui.components.HangulKeyboard
import com.example.ui.components.HanjiCard

private enum class SrsDrillMode(val label: String) {
    FLIP("Flip Card"),
    TYPE("Type Hangul"),
    LISTEN("Listen Only")
}

@Composable
fun ReviewQueueScreen(
    allItems: List<SrsItemEntity>,
    showRomanization: Boolean,
    onBack: () -> Unit,
    onSpeak: (String, Float) -> Unit,
    onSubmitReview: (SrsItemEntity, Boolean) -> Unit,
    onDeleteItem: (String) -> Unit
) {
    val autoReplayController = LocalAutoReplayController.current
    val now = System.currentTimeMillis()
    val dueItems = remember(allItems) { allItems.filter { it.nextDueMs <= now + 60_000L } }
    var activeItem by remember { mutableStateOf<SrsItemEntity?>(null) }
    var revealed by remember { mutableStateOf(false) }
    var drillMode by remember { mutableStateOf(SrsDrillMode.FLIP) }
    var typedAnswer by remember(activeItem?.itemId) { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .testTag("review_queue_screen")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = {
                if (activeItem != null) {
                    activeItem = null
                    revealed = false
                } else onBack()
            }) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
            }
            Column(modifier = Modifier.weight(1f)) {
                Text("SPACED REPETITION", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
                Text("SRS Review Queue", style = MaterialTheme.typography.titleLarge)
            }
            Surface(shape = RoundedCornerShape(999.dp), color = MaterialTheme.colorScheme.secondaryContainer) {
                Text(
                    text = "${dueItems.size} due",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                )
            }
        }

        if (activeItem != null) {
            val card = activeItem!!
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        SrsDrillMode.entries.forEach { mode ->
                            FilterChip(
                                selected = drillMode == mode,
                                onClick = { drillMode = mode; revealed = false },
                                label = { Text(mode.label) }
                            )
                        }
                    }
                }
                item {
                    HanjiCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(22.dp)) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(card.category.uppercase(), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
                            Text(
                                text = when (drillMode) {
                                    SrsDrillMode.TYPE -> "Type the Korean for: \"${card.meaningEnglish}\""
                                    SrsDrillMode.LISTEN -> "Listen and recall the meaning!"
                                    SrsDrillMode.FLIP -> card.prompt
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                textAlign = TextAlign.Center
                            )
                            if (drillMode == SrsDrillMode.FLIP || revealed) {
                                Text(
                                    text = card.targetKorean,
                                    fontSize = if (card.targetKorean.length <= 3) 54.sp else 28.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary,
                                    textAlign = TextAlign.Center
                                )
                            }
                            AudioPlayButton(onClick = { onSpeak(card.targetKorean, 1.0f) }, label = "Listen")

                            if (drillMode == SrsDrillMode.TYPE && !revealed) {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = typedAnswer.ifEmpty { "Type below with Hangul keyboard..." },
                                        fontSize = if (typedAnswer.isEmpty()) 14.sp else 26.sp,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier.padding(12.dp)
                                    )
                                }
                            }

                            if (revealed) {
                                Text(card.meaningEnglish, style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.tertiary, textAlign = TextAlign.Center)
                                if (drillMode == SrsDrillMode.TYPE) {
                                    val matched = typedAnswer.replace(" ", "") == card.targetKorean.replace(" ", "")
                                    Text(
                                        text = if (matched) "✓ Exact match!" else "You typed: $typedAnswer",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (matched) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.secondary
                                    )
                                }
                                if (card.hint.isNotBlank()) {
                                    Text(card.hint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
                                }
                            }
                        }
                    }
                }

                if (drillMode == SrsDrillMode.TYPE && !revealed) {
                    item {
                        HangulKeyboard(
                            currentText = typedAnswer,
                            onTextChange = { typedAnswer = it },
                            onEnter = { revealed = true },
                            showRomanizationHints = showRomanization
                        )
                    }
                }

                item {
                    if (!revealed) {
                        Button(
                            onClick = { revealed = true },
                            modifier = Modifier.fillMaxWidth().height(50.dp)
                        ) { Text(if (drillMode == SrsDrillMode.TYPE) "Check Answer" else "Reveal Answer") }
                    } else {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedButton(
                                onClick = {
                                    autoReplayController?.onItemAdvanced()
                                    onSubmitReview(card, false)
                                    activeItem = null
                                    revealed = false
                                },
                                modifier = Modifier.weight(1f).height(50.dp)
                            ) {
                                Icon(Icons.Filled.Replay, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Again (10m)")
                            }
                            Button(
                                onClick = {
                                    autoReplayController?.onItemAdvanced()
                                    onSubmitReview(card, true)
                                    activeItem = null
                                    revealed = false
                                },
                                modifier = Modifier.weight(1f).height(50.dp)
                            ) {
                                Icon(Icons.Filled.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Got It!")
                            }
                        }
                    }
                }
            }
        } else if (allItems.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.tertiary, modifier = Modifier.size(48.dp))
                    Text("All Caught Up!", style = MaterialTheme.typography.headlineSmall)
                    Text(
                        text = "Any missed quiz, handwriting, reading, or command challenge item will automatically appear here for smart active-recall drills.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }
            }
        } else {
            LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (dueItems.isNotEmpty()) {
                    item {
                        Button(
                            onClick = { activeItem = dueItems.first(); revealed = false },
                            modifier = Modifier.fillMaxWidth().height(50.dp)
                        ) { Text("Drill Next Due Card (${dueItems.size})") }
                    }
                }
                items(allItems, key = { it.itemId }) { item ->
                    val isDue = item.nextDueMs <= now + 60_000L
                    HanjiCard(onClick = { activeItem = item; revealed = false }, modifier = Modifier.fillMaxWidth()) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("${item.targetKorean} — ${item.meaningEnglish}", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    "${item.category.replaceFirstChar { it.uppercase() }} • Rep ${item.repetition} • ${if (isDue) "Due now" else "Scheduled"}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (isDue) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(onClick = { onDeleteItem(item.itemId) }) {
                                Icon(Icons.Filled.DeleteOutline, contentDescription = "Remove from queue", modifier = Modifier.size(20.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}
