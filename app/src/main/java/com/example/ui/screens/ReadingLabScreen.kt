package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.R
import com.example.data.curriculum.CurriculumRepository
import com.example.data.curriculum.GlossWord
import com.example.data.curriculum.OfflineDictionary
import com.example.data.curriculum.ReadingPassage
import com.example.engine.PronunciationScoreResult
import com.example.engine.ReadingGradeResult
import com.example.engine.SpeechCaptureState
import com.example.ui.components.AudioPlayButton
import com.example.ui.components.GradingSourceBadge
import com.example.ui.components.HanjiCard
import com.example.ui.components.SectionHeader

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ReadingLabScreen(
    gradeResult: ReadingGradeResult?,
    isLoading: Boolean,
    showRomanization: Boolean,
    speechSpeed: Float,
    speechState: SpeechCaptureState,
    storyReadAloudScore: PronunciationScoreResult?,
    onSpeakKorean: (String, Float) -> Unit,
    onGradeReading: (ReadingPassage, String) -> Unit,
    onClearResult: () -> Unit,
    onStartSpeech: (String) -> Unit,
    onStopSpeech: () -> Unit,
    onResetSpeech: () -> Unit,
    onScoreStoryReadAloud: (ReadingPassage, String) -> Unit,
    onClearStoryReadAloud: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var selectedPassage by remember { mutableStateOf<ReadingPassage?>(null) }
    var selectedGloss by remember { mutableStateOf<GlossWord?>(null) }
    var englishAttempt by remember { mutableStateOf("") }
    var micDenied by remember { mutableStateOf(false) }
    val quizAnswers = remember(selectedPassage?.id) { mutableStateMapOf<Int, Int>() }

    val micLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            micDenied = false
            onStartSpeech("ko-KR")
        } else {
            micDenied = true
        }
    }

    LaunchedEffect(speechState, selectedPassage) {
        val passage = selectedPassage
        if (passage != null && speechState is SpeechCaptureState.Result) {
            onScoreStoryReadAloud(passage, speechState.text)
            onResetSpeech()
        }
    }

    val isListening = speechState is SpeechCaptureState.Listening || speechState is SpeechCaptureState.Partial

    if (selectedPassage == null) {
        LazyColumn(
            modifier = modifier
                .fillMaxSize()
                .testTag("reading_lab_screen"),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                SectionHeader(
                    eyebrow = "8 Short Stories • Offline Ready",
                    title = "Reading Corner & Lab"
                )
                Text(
                    text = "Read short Korean stories, take the story quiz, translate what you understood, and read the whole story aloud for syllable-by-syllable grading!",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            items(CurriculumRepository.readingPassages, key = { it.id }) { passage ->
                val imgRes = when (passage.imageResName) {
                    "img_reading_hangul" -> R.drawable.img_reading_hangul
                    "img_reading_subway" -> R.drawable.img_reading_subway
                    else -> R.drawable.img_reading_cafe
                }
                HanjiCard(
                    onClick = {
                        selectedPassage = passage
                        selectedGloss = null
                        englishAttempt = ""
                        onClearResult()
                        onClearStoryReadAloud()
                    },
                    contentPadding = PaddingValues(0.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("reading_card_${passage.id}")
                ) {
                    Image(
                        painter = painterResource(id = imgRes),
                        contentDescription = passage.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(132.dp)
                            .clip(RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
                    )
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "${passage.levelTag} • ${passage.koreanTitle} • ${passage.quiz.size}Q quiz",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.secondary
                        )
                        Text(passage.title, style = MaterialTheme.typography.titleLarge)
                        Text(
                            text = passage.sentences.first(),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
        return
    }

    val passage = selectedPassage!!
    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("reading_detail_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = {
                    selectedPassage = null
                    selectedGloss = null
                    onClearResult()
                    onClearStoryReadAloud()
                }) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back to stories")
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(passage.koreanTitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
                    Text(passage.title, style = MaterialTheme.typography.titleLarge)
                }
                AudioPlayButton(
                    onClick = { onSpeakKorean(passage.sentences.joinToString(" "), speechSpeed) },
                    label = "Read All"
                )
            }
        }

        // Interactive sentences + Read Whole Story Aloud card
        item {
            HanjiCard(modifier = Modifier.fillMaxWidth()) {
                Text("TAP A SENTENCE TO LISTEN", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.height(8.dp))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    passage.sentences.forEach { sentence ->
                        Surface(
                            onClick = { onSpeakKorean(sentence, speechSpeed) },
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = sentence,
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Medium),
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                OutlinedButton(
                    onClick = {
                        if (isListening) onStopSpeech()
                        else {
                            val ok = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                            if (ok) onStartSpeech("ko-KR") else micLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        }
                    },
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) {
                    Icon(if (isListening) Icons.Filled.MicOff else Icons.Filled.Mic, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (isListening) "Listening... Tap When Done" else "Read Whole Story Aloud for Grading")
                }
                if (micDenied) {
                    Spacer(Modifier.height(4.dp))
                    Text("Microphone permission required for read-aloud grading.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
            }
        }

        // Full-Story Read-Aloud Grade Result
        if (storyReadAloudScore != null) {
            item {
                HanjiCard(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "Read-Aloud Score: ${storyReadAloudScore.scorePercent}% (${storyReadAloudScore.matchedWords}/${storyReadAloudScore.totalWords} words)",
                        style = MaterialTheme.typography.titleMedium,
                        color = if (storyReadAloudScore.passed) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.secondary
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(storyReadAloudScore.feedback, style = MaterialTheme.typography.bodySmall)
                    if (storyReadAloudScore.spokenTranscript.isNotBlank()) {
                        Spacer(Modifier.height(4.dp))
                        Text("Heard: \"${storyReadAloudScore.spokenTranscript}\"", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (storyReadAloudScore.syllableDiff.isNotEmpty()) {
                        Spacer(Modifier.height(8.dp))
                        Text("SYLLABLE MATCH", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(3.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            storyReadAloudScore.syllableDiff.forEach { sd ->
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = if (sd.matched) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.errorContainer
                                ) {
                                    Text(
                                        sd.char.toString(),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (sd.matched) MaterialTheme.colorScheme.onTertiaryContainer else MaterialTheme.colorScheme.onErrorContainer,
                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Interactive Word Gloss Chips + Offline Dictionary Lookup
        item {
            Text("TAP ANY WORD FOR GLOSS & AUDIO", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
            Spacer(Modifier.height(6.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                passage.glossWords.forEach { gloss ->
                    val active = selectedGloss?.korean == gloss.korean
                    Surface(
                        onClick = {
                            selectedGloss = gloss
                            onSpeakKorean(gloss.korean, speechSpeed)
                        },
                        shape = RoundedCornerShape(10.dp),
                        color = if (active) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Text(gloss.korean, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp))
                    }
                }
            }
            if (selectedGloss != null) {
                val dictExtra = remember(selectedGloss?.korean) { OfflineDictionary.lookupByKorean(selectedGloss!!.korean) }
                Spacer(Modifier.height(8.dp))
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("${selectedGloss!!.korean} = ${selectedGloss!!.english}", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onPrimaryContainer)
                        if (showRomanization) {
                            Text(selectedGloss!!.romanization, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                        }
                        if (selectedGloss!!.grammarNote.isNotBlank()) {
                            Text(selectedGloss!!.grammarNote, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f))
                        }
                        if (dictExtra != null && dictExtra.korean != selectedGloss!!.korean) {
                            Text("Root: ${dictExtra.korean} (${dictExtra.english})", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.tertiary)
                        }
                    }
                }
            }
        }

        // Story Comprehension Micro-Quiz
        if (passage.quiz.isNotEmpty()) {
            item {
                HanjiCard(modifier = Modifier.fillMaxWidth()) {
                    Text("STORY COMPREHENSION QUIZ", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
                    Spacer(Modifier.height(8.dp))
                    passage.quiz.forEachIndexed { qIdx, sq ->
                        val picked = quizAnswers[qIdx]
                        Text("${qIdx + 1}. ${sq.question}", style = MaterialTheme.typography.titleSmall)
                        Spacer(Modifier.height(6.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            sq.options.forEachIndexed { optIdx, optText ->
                                val isChosen = picked == optIdx
                                val isRight = optIdx == sq.correctIndex
                                Surface(
                                    onClick = { if (picked == null) quizAnswers[qIdx] = optIdx },
                                    shape = RoundedCornerShape(10.dp),
                                    color = when {
                                        picked != null && isRight -> MaterialTheme.colorScheme.tertiaryContainer
                                        picked != null && isChosen && !isRight -> MaterialTheme.colorScheme.secondaryContainer
                                        else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(optText, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp))
                                }
                            }
                        }
                        if (picked != null) {
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = (if (picked == sq.correctIndex) "✓ Correct! " else "✗ Check: ") + sq.explanation,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (picked == sq.correctIndex) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.secondary
                            )
                        }
                        if (qIdx < passage.quiz.lastIndex) Spacer(Modifier.height(12.dp))
                    }
                }
            }
        }

        // Full-Story Translation Lab input
        item {
            HanjiCard(modifier = Modifier.fillMaxWidth()) {
                Text("WHOLE-STORY TRANSLATION LAB", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
                Spacer(Modifier.height(4.dp))
                Text("Translate what you understood from the whole story into English:", style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = englishAttempt,
                    onValueChange = { englishAttempt = it },
                    placeholder = { Text("Summarize or translate all 4 sentences...") },
                    minLines = 3,
                    maxLines = 6,
                    modifier = Modifier.fillMaxWidth().testTag("reading_translation_input")
                )
                Spacer(Modifier.height(10.dp))
                Button(
                    onClick = { onGradeReading(passage, englishAttempt) },
                    enabled = englishAttempt.isNotBlank() && !isLoading,
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("reading_grade_button")
                ) {
                    if (isLoading) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), color = MaterialTheme.colorScheme.onPrimary, strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Filled.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Grade Whole Story")
                    }
                }
            }
        }

        if (gradeResult != null) {
            item {
                HanjiCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Accuracy: ${gradeResult.scorePercent}%",
                            style = MaterialTheme.typography.titleLarge,
                            color = if (gradeResult.scorePercent >= 70) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.secondary
                        )
                        GradingSourceBadge(source = gradeResult.source)
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(gradeResult.summaryFeedback, style = MaterialTheme.typography.bodyMedium)
                    if (gradeResult.missedDetails.isNotEmpty()) {
                        Spacer(Modifier.height(8.dp))
                        Text("DETAILS TO CHECK", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
                        gradeResult.missedDetails.forEach { detail -> Text("• $detail", style = MaterialTheme.typography.bodySmall) }
                    }
                    Spacer(Modifier.height(10.dp))
                    Text("MODEL TRANSLATION", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                    Text(gradeResult.modelTranslation, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}
