package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.material.icons.filled.Loop
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.rounded.School
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.engine.HangulTextHelper
import com.example.engine.LyricsfileParser
import com.example.engine.PronunciationScoreResult
import com.example.engine.SpeechCaptureState

/**
 * Focused mini-practice dialog launched by the "Practice this part" icon button on any lyric line.
 * Loops the selected line at adjustable speed, displays Korean-only word breakdown with
 * exact vs estimated word-timing labels, offers a quick Korean fill-in-the-blank drill,
 * and supports Echo Shadowing check.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SongLinePracticeDialog(
    line: LyricsfileParser.TimedLyricLine,
    wordSpanResult: HangulTextHelper.WordSpanResult,
    allKoreanWordPool: List<String>,
    playbackSpeed: Float,
    isLooping: Boolean,
    speechState: SpeechCaptureState,
    shadowingScore: PronunciationScoreResult?,
    onSpeedChange: (Float) -> Unit,
    onLoopLine: () -> Unit,
    onLoopWord: (HangulTextHelper.WordSpan) -> Unit,
    onStopLoop: () -> Unit,
    onSpeakKorean: (String, Float) -> Unit,
    onOpenGloss: (String) -> Unit,
    onStartShadowing: (String) -> Unit,
    onStopShadowing: () -> Unit,
    onDismiss: () -> Unit
) {
    val koreanSpans = remember(wordSpanResult) { wordSpanResult.spans.filter { it.isKorean } }
    val targetWord = remember(koreanSpans) {
        koreanSpans.maxByOrNull { it.cleanKorean.length }?.cleanKorean.orEmpty()
    }
    val blankedLine = remember(line.text, targetWord) {
        if (targetWord.isNotBlank()) line.text.replaceFirst(targetWord, "_____") else line.text
    }
    val quizOptions = remember(targetWord, allKoreanWordPool) {
        if (targetWord.isBlank()) emptyList()
        else {
            val distractors = allKoreanWordPool
                .filter { it != targetWord && it.length >= 2 }
                .distinct()
                .shuffled()
                .take(3)
                .ifEmpty { listOf("마음", "오늘", "기억").filter { it != targetWord } }
            (listOf(targetWord) + distractors).distinct().shuffled()
        }
    }
    var selectedQuizOption by remember(line.index, line.text) { mutableStateOf<String?>(null) }
    val isListening = speechState is SpeechCaptureState.Listening || speechState is SpeechCaptureState.Partial

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Rounded.School, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text("Practice This Part", style = MaterialTheme.typography.titleMedium)
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Timing provenance badge
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (wordSpanResult.isEstimated) {
                        MaterialTheme.colorScheme.secondaryContainer
                    } else {
                        MaterialTheme.colorScheme.tertiaryContainer
                    }
                ) {
                    Text(
                        text = if (wordSpanResult.isEstimated) "Estimated word timing" else "Exact word timing",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (wordSpanResult.isEstimated) {
                            MaterialTheme.colorScheme.onSecondaryContainer
                        } else {
                            MaterialTheme.colorScheme.onTertiaryContainer
                        },
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }

                // Target line preview (Korean emphasized, English muted)
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    FlowRow(
                        modifier = Modifier.padding(10.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        wordSpanResult.spans.forEach { span ->
                            if (span.isKorean) {
                                Surface(
                                    onClick = { onLoopWord(span) },
                                    shape = RoundedCornerShape(6.dp),
                                    color = MaterialTheme.colorScheme.primaryContainer
                                ) {
                                    Text(
                                        span.text,
                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                                    )
                                }
                            } else {
                                Text(
                                    span.text,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                                    modifier = Modifier.padding(vertical = 3.dp)
                                )
                            }
                        }
                    }
                }

                // Audio loop & speed row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Button(
                        onClick = if (isLooping) onStopLoop else onLoopLine,
                        contentPadding = PaddingValues(horizontal = 12.dp),
                        modifier = Modifier.height(48.dp).testTag("mini_practice_loop_button")
                    ) {
                        Icon(
                            if (isLooping) Icons.Filled.Stop else Icons.Filled.Loop,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(if (isLooping) "Stop Loop" else "Loop Line")
                    }
                    OutlinedButton(
                        onClick = {
                            val koText = koreanSpans.joinToString(" ") { it.cleanKorean.ifBlank { it.text } }
                                .ifBlank { line.text }
                            onSpeakKorean(koText, playbackSpeed)
                        },
                        contentPadding = PaddingValues(horizontal = 12.dp),
                        modifier = Modifier.height(48.dp)
                    ) {
                        Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("TTS")
                    }
                }

                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(0.6f, 0.75f, 0.85f, 1.0f).forEach { spd ->
                        FilterChip(
                            selected = playbackSpeed == spd,
                            onClick = { onSpeedChange(spd) },
                            label = { Text("${spd}x") }
                        )
                    }
                }

                HorizontalDivider()

                // Korean Word Breakdown (ignores English)
                Text("KOREAN WORDS (TAP TO LOOP OR LOOK UP)", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
                if (koreanSpans.isEmpty()) {
                    Text(
                        "No Korean (Hangul) words in this line.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        koreanSpans.forEach { span ->
                            val clean = span.cleanKorean.ifBlank { span.text }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    clean,
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                    modifier = Modifier.weight(1f)
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    OutlinedButton(
                                        onClick = { onLoopWord(span) },
                                        contentPadding = PaddingValues(horizontal = 8.dp),
                                        modifier = Modifier.height(48.dp)
                                    ) {
                                        Icon(Icons.Filled.Loop, contentDescription = "Loop $clean", modifier = Modifier.size(14.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Loop", style = MaterialTheme.typography.labelSmall)
                                    }
                                    OutlinedButton(
                                        onClick = { onOpenGloss(clean) },
                                        contentPadding = PaddingValues(horizontal = 8.dp),
                                        modifier = Modifier.height(48.dp)
                                    ) {
                                        Icon(Icons.Filled.MenuBook, contentDescription = "Define $clean", modifier = Modifier.size(14.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Gloss", style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                            }
                        }
                    }
                }

                // Quick Fill-in-the-Blank Recall Drill (Korean words only!)
                if (targetWord.isNotBlank() && quizOptions.size >= 2) {
                    HorizontalDivider()
                    Text("QUICK RECALL DRILL", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
                    Text(blankedLine, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        quizOptions.forEach { option ->
                            val isPicked = selectedQuizOption == option
                            val isCorrect = option == targetWord
                            Surface(
                                onClick = { selectedQuizOption = option },
                                shape = RoundedCornerShape(10.dp),
                                color = when {
                                    selectedQuizOption == null -> MaterialTheme.colorScheme.surfaceVariant
                                    isCorrect -> MaterialTheme.colorScheme.tertiaryContainer
                                    isPicked -> MaterialTheme.colorScheme.errorContainer
                                    else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                                },
                                modifier = Modifier.height(48.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 12.dp)
                                ) {
                                    Text(option, style = MaterialTheme.typography.bodyMedium)
                                }
                            }
                        }
                    }
                    selectedQuizOption?.let { picked ->
                        Text(
                            if (picked == targetWord) "Correct! \"$targetWord\" completes this line."
                            else "Close! The Korean word here is \"$targetWord\".",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (picked == targetWord) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.error
                        )
                    }
                }

                // Shadowing Check
                HorizontalDivider()
                Text("SHADOWING CHECK", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
                OutlinedButton(
                    onClick = {
                        val koTarget = koreanSpans.joinToString(" ") { it.cleanKorean.ifBlank { it.text } }.ifBlank { line.text }
                        if (isListening) onStopShadowing() else onStartShadowing(koTarget)
                    },
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("mini_practice_shadow_button")
                ) {
                    Icon(if (isListening) Icons.Filled.MicOff else Icons.Filled.Mic, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text(if (isListening) "Listening... Tap to Stop" else "Speak Korean Line to Check")
                }
                shadowingScore?.let { res ->
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (res.passed) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.secondaryContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("Score: ${res.scorePercent}%", style = MaterialTheme.typography.labelLarge)
                            Text(res.feedback, style = MaterialTheme.typography.bodySmall)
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
