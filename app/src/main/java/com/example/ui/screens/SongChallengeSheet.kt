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
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.engine.SongChallengeItem
import com.example.engine.SongChallengeType
import com.example.engine.SpeechCaptureState

/**
 * Interactive post-song practice modal triggered when audio finishes (STATE_ENDED)
 * or via "Practice This Song". Supports non-repetitive challenge rotation and optional
 * Gemini contextual grammar question with real error surfacing.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SongChallengeSheet(
    songTitle: String,
    items: List<SongChallengeItem>,
    isAiLoading: Boolean,
    aiErrorMessage: String?,
    speechState: SpeechCaptureState,
    onDismiss: () -> Unit,
    onPlaySnippet: (startMs: Long, endMs: Long?) -> Unit,
    onSpeakKorean: (String, Float) -> Unit,
    onStartMic: () -> Unit,
    onResetMic: () -> Unit,
    onRecordOutcome: (item: SongChallengeItem, correct: Boolean) -> Unit,
    onPracticeAgain: () -> Unit,
    onFinishWithScore: (correctCount: Int, totalCount: Int) -> Unit
) {
    var currentIndex by remember(items) { mutableIntStateOf(0) }
    var correctCount by remember(items) { mutableIntStateOf(0) }
    var finished by remember(items) { mutableStateOf(false) }

    var selectedOption by remember(currentIndex, items) { mutableIntStateOf(-1) }
    val pickedChunks = remember(currentIndex, items) { mutableStateListOf<Int>() }
    var typedAnswer by remember(currentIndex, items) { mutableStateOf("") }
    var submitted by remember(currentIndex, items) { mutableStateOf(false) }
    var lastCorrect by remember(currentIndex, items) { mutableStateOf(false) }

    val currentItem = items.getOrNull(currentIndex)

    // Populate speech recognition transcript for SHADOWING_RECALL
    LaunchedEffect(speechState, currentItem) {
        if (currentItem?.type == SongChallengeType.SHADOWING_RECALL && speechState is SpeechCaptureState.Result) {
            typedAnswer = speechState.text
            onResetMic()
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 24.dp)
                .testTag("song_challenge_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "POST-SONG CHALLENGE",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.secondary
                        )
                        Text(songTitle, style = MaterialTheme.typography.titleMedium, maxLines = 1)
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.testTag("close_challenge_button")) {
                        Icon(Icons.Filled.Close, contentDescription = "Close challenge")
                    }
                }

                if (isAiLoading) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        Text("Fetching optional AI grammar question...", style = MaterialTheme.typography.bodySmall)
                    }
                }

                if (!aiErrorMessage.isNullOrBlank()) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            aiErrorMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }

                when {
                    items.isEmpty() -> {
                        Text(
                            "Add Korean lyrics in the primary layer first to unlock post-song challenges.",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Button(
                            onClick = onDismiss,
                            modifier = Modifier.fillMaxWidth().height(48.dp)
                        ) { Text("Back to Song") }
                    }
                    finished -> {
                        val pct = if (items.isEmpty()) 0 else (correctCount * 100) / items.size
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(18.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    Icons.Filled.CheckCircle,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(40.dp)
                                )
                                Text("Round Complete!", style = MaterialTheme.typography.titleLarge)
                                Text(
                                    "$correctCount / ${items.size} correct ($pct%)",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    "Your accuracy history is saved so the next round focuses on weaker lines without repeating.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    onPracticeAgain()
                                    finished = false
                                    currentIndex = 0
                                    correctCount = 0
                                },
                                modifier = Modifier.weight(1f).height(48.dp).testTag("challenge_again_button")
                            ) {
                                Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("New Round")
                            }
                            Button(
                                onClick = onDismiss,
                                modifier = Modifier.weight(1f).height(48.dp).testTag("challenge_done_button")
                            ) { Text("Done") }
                        }
                    }
                    currentItem != null -> {
                        LinearProgressIndicator(
                            progress = { (currentIndex + 1).toFloat() / items.size.toFloat() },
                            modifier = Modifier.fillMaxWidth().height(6.dp)
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = if (currentItem.isAiGenerated) MaterialTheme.colorScheme.tertiaryContainer
                                else MaterialTheme.colorScheme.secondaryContainer
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    if (currentItem.isAiGenerated) {
                                        Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(14.dp))
                                    }
                                    Text(currentItem.type.label, style = MaterialTheme.typography.labelSmall)
                                }
                            }
                            Text(
                                "${currentIndex + 1} / ${items.size}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Text(currentItem.prompt, style = MaterialTheme.typography.bodyMedium)

                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    currentItem.displayKorean,
                                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    if (currentItem.seekStartMs != null) {
                                        OutlinedButton(
                                            onClick = { onPlaySnippet(currentItem.seekStartMs, currentItem.seekEndMs) },
                                            modifier = Modifier.height(48.dp)
                                        ) {
                                            Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Play Clip")
                                        }
                                    }
                                    OutlinedButton(
                                        onClick = { onSpeakKorean(currentItem.lineKey, 0.85f) },
                                        modifier = Modifier.height(48.dp)
                                    ) {
                                        Icon(Icons.Filled.VolumeUp, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Listen")
                                    }
                                }
                            }
                        }

                        // Challenge input area
                        when (currentItem.type) {
                            SongChallengeType.FILL_BLANK,
                            SongChallengeType.LINE_MEANING_MATCH,
                            SongChallengeType.AI_CONTEXT -> {
                                currentItem.options.forEachIndexed { idx, opt ->
                                    val isSelected = selectedOption == idx
                                    val isRight = idx == currentItem.correctOptionIndex
                                    val borderCol = when {
                                        submitted && isRight -> MaterialTheme.colorScheme.tertiary
                                        submitted && isSelected && !isRight -> MaterialTheme.colorScheme.error
                                        isSelected -> MaterialTheme.colorScheme.primary
                                        else -> MaterialTheme.colorScheme.outlineVariant
                                    }
                                    Surface(
                                        onClick = { if (!submitted) selectedOption = idx },
                                        shape = RoundedCornerShape(12.dp),
                                        color = when {
                                            submitted && isRight -> MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.55f)
                                            submitted && isSelected && !isRight -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f)
                                            isSelected -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                                            else -> MaterialTheme.colorScheme.surface
                                        },
                                        border = BorderStroke(if (isSelected || (submitted && isRight)) 2.dp else 1.dp, borderCol),
                                        modifier = Modifier.fillMaxWidth().testTag("challenge_option_$idx")
                                    ) {
                                        Text(
                                            opt,
                                            style = MaterialTheme.typography.bodyLarge,
                                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp)
                                        )
                                    }
                                }
                            }
                            SongChallengeType.REORDER_CHUNKS -> {
                                val built = pickedChunks.mapNotNull { currentItem.shuffledChunks.getOrNull(it) }
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.28f),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        built.joinToString(" ").ifBlank { "Tap chunks below in order..." },
                                        style = MaterialTheme.typography.bodyLarge,
                                        modifier = Modifier.padding(14.dp)
                                    )
                                }
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    currentItem.shuffledChunks.forEachIndexed { idx, chunk ->
                                        val used = idx in pickedChunks
                                        Surface(
                                            onClick = {
                                                if (!submitted) {
                                                    if (used) pickedChunks.remove(idx) else pickedChunks.add(idx)
                                                }
                                            },
                                            shape = RoundedCornerShape(10.dp),
                                            color = if (used) MaterialTheme.colorScheme.surfaceVariant else MaterialTheme.colorScheme.secondaryContainer
                                        ) {
                                            Text(
                                                chunk,
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = if (used) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSecondaryContainer,
                                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
                                            )
                                        }
                                    }
                                }
                                if (!submitted && pickedChunks.isNotEmpty()) {
                                    TextButton(onClick = { pickedChunks.clear() }) { Text("Clear order") }
                                }
                            }
                            SongChallengeType.SHADOWING_RECALL -> {
                                OutlinedTextField(
                                    value = typedAnswer,
                                    onValueChange = { if (!submitted) typedAnswer = it },
                                    label = { Text("Speak or type the Korean line") },
                                    modifier = Modifier.fillMaxWidth().testTag("challenge_shadow_input")
                                )
                                OutlinedButton(
                                    onClick = onStartMic,
                                    enabled = !submitted,
                                    modifier = Modifier.height(48.dp).testTag("challenge_mic_button")
                                ) {
                                    Icon(Icons.Filled.Mic, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(if (speechState is SpeechCaptureState.Listening) "Listening..." else "Speak Korean")
                                }
                            }
                        }

                        if (submitted) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (lastCorrect) MaterialTheme.colorScheme.tertiaryContainer
                                else MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Text(
                                        if (lastCorrect) "Correct!" else "Keep practicing",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = if (lastCorrect) MaterialTheme.colorScheme.onTertiaryContainer
                                        else MaterialTheme.colorScheme.onErrorContainer
                                    )
                                    Text(
                                        currentItem.explanation,
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                            }
                        }

                        Button(
                            onClick = {
                                if (!submitted) {
                                    val isCorrect = when (currentItem.type) {
                                        SongChallengeType.FILL_BLANK,
                                        SongChallengeType.LINE_MEANING_MATCH,
                                        SongChallengeType.AI_CONTEXT ->
                                            selectedOption == currentItem.correctOptionIndex
                                        SongChallengeType.REORDER_CHUNKS -> {
                                            val attempt = pickedChunks.joinToString(" ") { currentItem.shuffledChunks[it] }
                                            attempt.replace(" ", "") == currentItem.correctAnswerText.replace(" ", "")
                                        }
                                        SongChallengeType.SHADOWING_RECALL -> {
                                            val normAttempt = typedAnswer.filter { it.code in 0xAC00..0xD7A3 }
                                            val normTarget = currentItem.correctAnswerText.filter { it.code in 0xAC00..0xD7A3 }
                                            normAttempt.isNotEmpty() && (
                                                normAttempt == normTarget ||
                                                    normTarget.contains(normAttempt) && normAttempt.length >= normTarget.length / 2
                                                )
                                        }
                                    }
                                    lastCorrect = isCorrect
                                    if (isCorrect) correctCount++
                                    submitted = true
                                    onRecordOutcome(currentItem, isCorrect)
                                } else {
                                    if (currentIndex + 1 >= items.size) {
                                        finished = true
                                        onFinishWithScore(correctCount, items.size)
                                    } else {
                                        currentIndex++
                                        submitted = false
                                    }
                                }
                            },
                            enabled = submitted || when (currentItem.type) {
                                SongChallengeType.REORDER_CHUNKS -> pickedChunks.isNotEmpty()
                                SongChallengeType.SHADOWING_RECALL -> typedAnswer.isNotBlank()
                                else -> selectedOption >= 0
                            },
                            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("challenge_submit_next_button")
                        ) {
                            Text(
                                when {
                                    !submitted -> "Check Answer"
                                    currentIndex + 1 >= items.size -> "See Results"
                                    else -> "Next Question"
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}
