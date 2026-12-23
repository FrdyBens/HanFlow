package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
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
import com.example.data.curriculum.QuestionType
import androidx.compose.runtime.LaunchedEffect
import com.example.engine.HandwritingGrade
import com.example.engine.InkModelState
import com.example.engine.LocalAutoReplayController
import com.example.engine.QuizEngine
import com.example.ui.components.AudioPlayButton
import com.example.ui.components.HandwritingCanvas
import com.example.ui.components.HangulKeyboard
import com.example.ui.components.HanjiCard
import com.google.mlkit.vision.digitalink.recognition.Ink

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun QuizScreen(
    isExam: Boolean,
    lessonId: String?,
    sectorId: Int?,
    showRomanization: Boolean,
    inkModelState: InkModelState,
    handwritingGrade: HandwritingGrade?,
    isRecognizingInk: Boolean,
    onBack: () -> Unit,
    onSpeak: (String, Float) -> Unit,
    onDownloadInkModel: () -> Unit,
    onGradeInk: (Ink, String) -> Unit,
    onClearInkGrade: () -> Unit,
    onMissedQuestion: (String, String, String, String, String) -> Unit,
    onQuizFinished: (Int) -> Unit
) {
    val questions = remember(isExam, lessonId, sectorId) {
        if (isExam && sectorId != null) {
            QuizEngine.generateSectorExam(sectorId)
        } else if (lessonId != null) {
            CurriculumRepository.findLesson(lessonId)?.let { QuizEngine.generateMicroQuiz(it) }.orEmpty()
        } else emptyList()
    }

    if (questions.isEmpty()) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("No quiz questions available.")
        }
        return
    }

    val autoReplayController = LocalAutoReplayController.current
    var index by remember { mutableIntStateOf(0) }
    var correctCount by remember { mutableIntStateOf(0) }
    var answered by remember { mutableStateOf(false) }
    var wasCorrect by remember { mutableStateOf(false) }
    var peekUsedForStep by remember(index) { mutableStateOf(false) }
    var selectedOption by remember { mutableStateOf<String?>(null) }
    var typedHangul by remember { mutableStateOf("") }
    val pickedTokens = remember { mutableStateListOf<String>() }
    var finished by remember { mutableStateOf(false) }

    val q = questions[index]

    // Ensure no cached/previous handwriting grade leaks when entering a handwriting question
    LaunchedEffect(index, q.id) {
        if (q.type == QuestionType.HANDWRITING) {
            onClearInkGrade()
            peekUsedForStep = false
        }
    }

    fun submitResult(correct: Boolean) {
        if (answered) return
        answered = true
        wasCorrect = correct
        if (correct) {
            correctCount++
        } else {
            onMissedQuestion(
                q.id,
                q.prompt,
                q.targetKorean,
                q.meaningEnglish,
                q.hint
            )
        }
    }

    if (finished) {
        val percent = ((correctCount.toFloat() / questions.size.toFloat()) * 100).toInt()
        val passed = if (isExam) percent >= 70 else percent >= 67
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp)
                .testTag("quiz_result_screen"),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = if (passed) Icons.Filled.WorkspacePremium else Icons.Filled.Replay,
                contentDescription = null,
                tint = if (passed) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.secondary,
                modifier = Modifier.size(64.dp)
            )
            Spacer(Modifier.height(14.dp))
            Text(
                text = if (passed) {
                    if (isExam) "Sector Exam Passed!" else "Micro-Quiz Complete!"
                } else {
                    "Almost There — Keep Practicing"
                },
                style = MaterialTheme.typography.headlineLarge,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = "$percent% ($correctCount / ${questions.size} correct)",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = if (passed) {
                    if (isExam) "The next sector is now unlocked. Missed items are queued for SRS review."
                    else "XP earned! Any missed cards have been added to your SRS Review Queue."
                } else {
                    "Missed items were saved to your SRS Review Queue so you can drill them fast."
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(24.dp))
            Button(
                onClick = onBack,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("quiz_done_button")
            ) {
                Text("Back to Roadmap")
            }
        }
        return
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("quiz_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Exit quiz")
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = (if (isExam) "SECTOR EXAM" else "MICRO-QUIZ") + " • ${index + 1}/${questions.size}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.secondary
                    )
                    Text(
                        text = q.type.name.replace('_', ' '),
                        style = MaterialTheme.typography.titleMedium
                    )
                }
            }
            LinearProgressIndicator(
                progress = { (index + 1).toFloat() / questions.size.toFloat() },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(999.dp))
            )
        }

        // Question Prompt Card
        item {
            HanjiCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(18.dp)) {
                Text(q.prompt, style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.height(10.dp))

                when (q.type) {
                    QuestionType.MEANING_MCQ -> {
                        Text(
                            text = q.targetKorean,
                            fontSize = if (q.targetKorean.length <= 3) 48.sp else 28.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        if (showRomanization) {
                            Text(q.targetRomanization, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.secondary)
                        }
                        Spacer(Modifier.height(8.dp))
                        AudioPlayButton(onClick = { onSpeak(q.targetKorean, 1.0f) }, label = "Listen")
                    }
                    QuestionType.LISTENING_MCQ -> {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            AudioPlayButton(onClick = { onSpeak(q.targetKorean, 1.0f) }, label = "Play 1.0x")
                            AudioPlayButton(onClick = { onSpeak(q.targetKorean, 0.7f) }, speed = 0.7f, label = "Slow 0.7x", isSecondary = true)
                        }
                    }
                    QuestionType.JAMO_ASSEMBLY -> {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = typedHangul.ifEmpty { "Tap the Hangul keys below..." },
                                fontSize = if (typedHangul.isEmpty()) 15.sp else 30.sp,
                                fontWeight = if (typedHangul.isEmpty()) FontWeight.Normal else FontWeight.Bold,
                                color = if (typedHangul.isEmpty()) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(16.dp),
                                textAlign = TextAlign.Center
                            )
                        }
                        if (q.hint.isNotBlank()) {
                            Spacer(Modifier.height(6.dp))
                            Text(q.hint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    QuestionType.SENTENCE_ORDER -> {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = if (pickedTokens.isEmpty()) "Tap words in order..." else pickedTokens.joinToString(" "),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(14.dp)
                            )
                        }
                    }
                    QuestionType.HANDWRITING -> {
                        // Strict blind-write mode: NEVER show target Hangul, Romanization, or stroke hint before submission!
                        Text(
                            text = if (q.meaningEnglish.isNotBlank()) "Write the Korean for: \"${q.meaningEnglish}\"" else "Listen and write from memory",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(Modifier.height(6.dp))
                        AudioPlayButton(
                            onClick = { onSpeak(q.targetKorean, 1.0f) },
                            label = "Listen",
                            replayKey = "quiz_hw_${q.id}"
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "Blind-write mode: answer is hidden until you submit.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // Interaction Body
        item {
            when (q.type) {
                QuestionType.MEANING_MCQ, QuestionType.LISTENING_MCQ -> {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        q.options.forEach { opt ->
                            val isSelected = selectedOption == opt
                            val isCorrectOpt = opt == q.correctAnswer
                            val bg = when {
                                answered && isCorrectOpt -> MaterialTheme.colorScheme.tertiaryContainer
                                answered && isSelected && !isCorrectOpt -> MaterialTheme.colorScheme.secondaryContainer
                                isSelected -> MaterialTheme.colorScheme.primaryContainer
                                else -> MaterialTheme.colorScheme.surface
                            }
                            Surface(
                                onClick = {
                                    if (!answered) {
                                        selectedOption = opt
                                        submitResult(opt == q.correctAnswer)
                                    }
                                },
                                shape = RoundedCornerShape(16.dp),
                                color = bg,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("quiz_option_$opt")
                            ) {
                                Text(
                                    text = opt,
                                    style = MaterialTheme.typography.titleMedium,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)
                                )
                            }
                        }
                    }
                }
                QuestionType.JAMO_ASSEMBLY -> {
                    HangulKeyboard(
                        currentText = typedHangul,
                        onTextChange = { if (!answered) typedHangul = it },
                        onEnter = {
                            if (!answered && typedHangul.isNotBlank()) {
                                submitResult(typedHangul.trim() == q.correctAnswer.trim())
                            }
                        },
                        showRomanizationHints = showRomanization
                    )
                    Spacer(Modifier.height(10.dp))
                    if (!answered) {
                        Button(
                            onClick = { submitResult(typedHangul.trim() == q.correctAnswer.trim()) },
                            enabled = typedHangul.isNotBlank(),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("quiz_submit_jamo")
                        ) {
                            Text("Check Spelling")
                        }
                    }
                }
                QuestionType.SENTENCE_ORDER -> {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        q.tokens.forEach { token ->
                            val used = pickedTokens.contains(token)
                            Surface(
                                onClick = {
                                    if (!answered) {
                                        if (used) pickedTokens.remove(token) else pickedTokens.add(token)
                                    }
                                },
                                shape = RoundedCornerShape(12.dp),
                                color = if (used) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                            ) {
                                Text(
                                    text = token,
                                    style = MaterialTheme.typography.titleMedium,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    if (!answered) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = { pickedTokens.clear() },
                                modifier = Modifier.weight(1f).height(48.dp)
                            ) { Text("Reset") }
                            Button(
                                onClick = {
                                    submitResult(pickedTokens.joinToString(" ") == q.correctAnswer)
                                },
                                enabled = pickedTokens.size == q.tokens.size,
                                modifier = Modifier.weight(1.5f).height(48.dp)
                            ) { Text("Check Order") }
                        }
                    }
                }
                QuestionType.HANDWRITING -> {
                    HandwritingCanvas(
                        targetKorean = q.targetKorean,
                        strokeHintText = q.hint,
                        modelState = inkModelState,
                        onDownloadModel = onDownloadInkModel,
                        onGradeInk = { ink -> onGradeInk(ink, q.targetKorean) },
                        lastGrade = handwritingGrade,
                        isRecognizing = isRecognizingInk,
                        blindMode = true,
                        revealed = answered,
                        resetKey = "${q.id}_$index",
                        onPeekUsed = { peekUsedForStep = true }
                    )
                    if (!answered && handwritingGrade != null) {
                        Spacer(Modifier.height(8.dp))
                        Button(
                            onClick = {
                                val perfect = handwritingGrade.passed && !peekUsedForStep
                                submitResult(perfect)
                            },
                            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("quiz_confirm_drawing_button")
                        ) {
                            Text(if (peekUsedForStep) "Submit (Assisted)" else "Confirm Drawing Result")
                        }
                    } else if (!answered) {
                        Spacer(Modifier.height(6.dp))
                        OutlinedButton(
                            onClick = { submitResult(false) },
                            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("quiz_reveal_skip_button")
                        ) { Text("I Don't Know — Reveal Answer") }
                    }
                }
            }
        }

        // Answer Feedback & Next
        if (answered) {
            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = if (wasCorrect) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.secondaryContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (wasCorrect) Icons.Filled.CheckCircle else Icons.Filled.Close,
                            contentDescription = null,
                            tint = if (wasCorrect) MaterialTheme.colorScheme.onTertiaryContainer else MaterialTheme.colorScheme.onSecondaryContainer
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (wasCorrect) "Correct!" else "Answer: ${q.correctAnswer}",
                                style = MaterialTheme.typography.titleMedium,
                                color = if (wasCorrect) MaterialTheme.colorScheme.onTertiaryContainer else MaterialTheme.colorScheme.onSecondaryContainer
                            )
                            if (q.explanation.isNotBlank()) {
                                Text(
                                    text = q.explanation,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (wasCorrect) MaterialTheme.colorScheme.onTertiaryContainer else MaterialTheme.colorScheme.onSecondaryContainer
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                Button(
                    onClick = {
                        autoReplayController?.onItemAdvanced()
                        onClearInkGrade()
                        if (index < questions.lastIndex) {
                            index++
                            answered = false
                            selectedOption = null
                            typedHangul = ""
                            pickedTokens.clear()
                        } else {
                            val pct = ((correctCount.toFloat() / questions.size.toFloat()) * 100).toInt()
                            onQuizFinished(pct)
                            finished = true
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("quiz_next_button")
                ) {
                    Text(if (index < questions.lastIndex) "Next Question" else "Finish & Save Score")
                }
            }
        }
    }
}
