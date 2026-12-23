package com.example.ui.screens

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Draw
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.Quiz
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.curriculum.CurriculumRepository
import com.example.engine.HandwritingGrade
import com.example.engine.InkModelState
import com.example.engine.LocalAutoReplayController
import com.example.ui.components.AudioPlayButton
import com.example.ui.components.HandwritingCanvas
import com.example.ui.components.HanjiCard
import com.google.mlkit.vision.digitalink.recognition.Ink

@Composable
fun LessonScreen(
    lessonId: String,
    showRomanization: Boolean,
    speechSpeed: Float,
    inkModelState: InkModelState,
    handwritingGrade: HandwritingGrade?,
    isRecognizingInk: Boolean,
    onBack: () -> Unit,
    onSpeak: (String, Float) -> Unit,
    onDownloadInkModel: () -> Unit,
    onGradeInk: (Ink, String) -> Unit,
    onClearInkGrade: () -> Unit,
    onCompleteAndStartQuiz: () -> Unit
) {
    val lesson = remember(lessonId) { CurriculumRepository.findLesson(lessonId) }
    if (lesson == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("Lesson not found.")
        }
        return
    }

    val autoReplayController = LocalAutoReplayController.current
    var currentIndex by remember(lessonId) { mutableIntStateOf(0) }
    var showHandwriting by remember(lessonId) { mutableStateOf(false) }
    var localRomToggle by remember(showRomanization) { mutableStateOf(showRomanization) }
    val item = lesson.items[currentIndex]

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("lesson_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Top Bar
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack, modifier = Modifier.testTag("lesson_back_button")) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "SECTOR ${lesson.sectorId} • CARD ${currentIndex + 1}/${lesson.items.size}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.secondary
                    )
                    Text(
                        text = lesson.title,
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }
                TextButton(onClick = { localRomToggle = !localRomToggle }) {
                    Text(if (localRomToggle) "ABC On" else "ABC Off")
                }
            }
            Spacer(Modifier.height(6.dp))
            LinearProgressIndicator(
                progress = { (currentIndex + 1).toFloat() / lesson.items.size.toFloat() },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(999.dp))
            )
        }

        // Intro Note on card 0
        if (currentIndex == 0) {
            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Lightbulb,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = lesson.introNote,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
            }
        }

        // Liaison Note if present
        if (lesson.liaisonNote != null && currentIndex == lesson.items.lastIndex) {
            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.tertiaryContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "SOUND & LIAISON CHEATSHEET",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onTertiaryContainer
                        )
                        Text(
                            text = lesson.liaisonNote,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onTertiaryContainer
                        )
                    }
                }
            }
        }

        // Hero Study Card
        item {
            HanjiCard(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(22.dp)
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = item.korean,
                        fontSize = if (item.korean.length <= 2) 76.sp else 40.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        textAlign = TextAlign.Center
                    )

                    if (localRomToggle && item.romanization.isNotBlank()) {
                        Text(
                            text = "[ ${item.romanization} ]",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.secondary
                        )
                    }

                    Text(
                        text = item.english,
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Center
                    )

                    if (item.breakdown.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant
                        ) {
                            Text(
                                text = item.breakdown,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }
                    }

                    if (item.soundNote.isNotBlank()) {
                        Text(
                            text = item.soundNote,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }

                    Spacer(Modifier.height(4.dp))

                    // Audio buttons (Normal + Slow 0.7x)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        AudioPlayButton(
                            onClick = { onSpeak(item.korean, speechSpeed) },
                            speed = speechSpeed,
                            label = if (speechSpeed < 0.9f) "Play 0.7x" else "Listen 1.0x",
                            modifier = Modifier.testTag("lesson_audio_normal")
                        )
                        AudioPlayButton(
                            onClick = { onSpeak(item.korean, 0.7f) },
                            speed = 0.7f,
                            label = "Slow 0.7x",
                            isSecondary = true,
                            modifier = Modifier.testTag("lesson_audio_slow")
                        )
                    }
                }
            }
        }

        // Toggle Inline Handwriting Practice for characters/words
        if (item.isHandwritingCandidate && item.korean.length <= 3) {
            item {
                OutlinedButton(
                    onClick = {
                        onClearInkGrade()
                        showHandwriting = !showHandwriting
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("lesson_toggle_handwriting")
                ) {
                    Icon(Icons.Filled.Draw, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (showHandwriting) "Hide Handwriting Pad" else "Trace \"${item.korean}\" on Pad")
                }

                if (showHandwriting) {
                    Spacer(Modifier.height(10.dp))
                    HandwritingCanvas(
                        targetKorean = item.korean,
                        strokeHintText = item.strokeHint,
                        modelState = inkModelState,
                        onDownloadModel = onDownloadInkModel,
                        onGradeInk = { ink -> onGradeInk(ink, item.korean) },
                        lastGrade = handwritingGrade,
                        isRecognizing = isRecognizingInk
                    )
                }
            }
        }

        // Navigation Controls
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        autoReplayController?.onItemAdvanced()
                        onClearInkGrade()
                        currentIndex = (currentIndex - 1).coerceAtLeast(0)
                    },
                    enabled = currentIndex > 0,
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                ) {
                    Text("Previous")
                }

                if (currentIndex < lesson.items.lastIndex) {
                    Button(
                        onClick = {
                            autoReplayController?.onItemAdvanced()
                            onClearInkGrade()
                            currentIndex++
                        },
                        modifier = Modifier
                            .weight(1.4f)
                            .height(50.dp)
                            .testTag("lesson_next_card")
                    ) {
                        Text("Next Card")
                        Spacer(Modifier.width(6.dp))
                        Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, modifier = Modifier.size(18.dp))
                    }
                } else {
                    Button(
                        onClick = {
                            autoReplayController?.onItemAdvanced()
                            onCompleteAndStartQuiz()
                        },
                        modifier = Modifier
                            .weight(1.6f)
                            .height(50.dp)
                            .testTag("start_micro_quiz_button")
                    ) {
                        Icon(Icons.Filled.Quiz, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Take Micro-Quiz")
                    }
                }
            }
        }
    }
}
