package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material3.Button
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.engine.CommandChallengeEngine
import com.example.engine.CommandEvaluation
import com.example.engine.SpeechCaptureState
import com.example.ui.components.AudioPlayButton
import com.example.ui.components.HangulKeyboard
import com.example.ui.components.HanjiCard

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CommandChallengesScreen(
    showRomanization: Boolean,
    speechSpeed: Float,
    speechState: SpeechCaptureState,
    onBack: () -> Unit,
    onSpeakKorean: (String, Float) -> Unit,
    onStartSpeech: (String) -> Unit,
    onStopSpeech: () -> Unit,
    onResetSpeech: () -> Unit,
    onChallengePassed: (Int) -> Unit,
    onChallengeMissed: (String, String, String, String, String) -> Unit
) {
    val context = LocalContext.current
    val challenges = CommandChallengeEngine.challenges
    var index by remember { mutableIntStateOf(0) }
    val challenge = challenges[index]
    var answer by remember(challenge.id) { mutableStateOf("") }
    var useHangulKb by remember { mutableStateOf(true) }
    var evaluation by remember(challenge.id) { mutableStateOf<CommandEvaluation?>(null) }
    var micError by remember { mutableStateOf<String?>(null) }

    val micLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            micError = null
            onStartSpeech("ko-KR")
        } else {
            micError = "Microphone permission denied — use the Hangul keyboard below."
        }
    }

    LaunchedEffect(speechState) {
        if (speechState is SpeechCaptureState.Result) {
            answer = speechState.text
            val ev = CommandChallengeEngine.evaluate(challenge, speechState.text)
            evaluation = ev
            if (ev.passed) onChallengePassed(20)
            else onChallengeMissed(challenge.id, challenge.scenario, challenge.modelAnswer, challenge.scenario, challenge.grammarTip)
            onResetSpeech()
        }
    }

    val isListening = speechState is SpeechCaptureState.Listening || speechState is SpeechCaptureState.Partial

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("command_challenges_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "ACTION CHALLENGES • ${index + 1}/${challenges.size}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.secondary
                    )
                    Text("Tell Someone in Korean", style = MaterialTheme.typography.titleLarge)
                }
            }
        }

        // Scenario Card
        item {
            HanjiCard(modifier = Modifier.fillMaxWidth()) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Text(
                        text = challenge.targetRegister.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
                Spacer(Modifier.height(8.dp))
                Text(challenge.scenario, style = MaterialTheme.typography.headlineSmall)
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Register tip: ${challenge.targetRegister.endingHint}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Input Card
        item {
            HanjiCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("YOUR KOREAN COMMAND", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                    IconButton(onClick = { useHangulKb = !useHangulKb }) {
                        Icon(
                            Icons.Filled.Keyboard,
                            contentDescription = "Toggle Hangul keyboard",
                            tint = if (useHangulKb) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                OutlinedTextField(
                    value = answer,
                    onValueChange = { answer = it },
                    placeholder = { Text("Type with Hangul keyboard or speak...") },
                    minLines = 2,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("command_input_field")
                )
                if (micError != null) {
                    Spacer(Modifier.height(4.dp))
                    Text(micError!!, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = {
                            if (isListening) onStopSpeech()
                            else {
                                val ok = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                                if (ok) onStartSpeech("ko-KR") else micLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            }
                        },
                        modifier = Modifier.weight(1f).height(48.dp)
                    ) {
                        Icon(if (isListening) Icons.Filled.MicOff else Icons.Filled.Mic, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(if (isListening) "Stop" else "Speak")
                    }
                    Button(
                        onClick = {
                            val ev = CommandChallengeEngine.evaluate(challenge, answer)
                            evaluation = ev
                            if (ev.passed) onChallengePassed(20)
                            else onChallengeMissed(challenge.id, challenge.scenario, challenge.modelAnswer, challenge.scenario, challenge.grammarTip)
                        },
                        enabled = answer.isNotBlank(),
                        modifier = Modifier
                            .weight(1.3f)
                            .height(48.dp)
                            .testTag("command_check_button")
                    ) {
                        Icon(Icons.Filled.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Check")
                    }
                }
            }
        }

        if (useHangulKb && evaluation == null) {
            item {
                HangulKeyboard(
                    currentText = answer,
                    onTextChange = { answer = it },
                    onEnter = {
                        if (answer.isNotBlank()) {
                            val ev = CommandChallengeEngine.evaluate(challenge, answer)
                            evaluation = ev
                            if (ev.passed) onChallengePassed(20)
                            else onChallengeMissed(challenge.id, challenge.scenario, challenge.modelAnswer, challenge.scenario, challenge.grammarTip)
                        }
                    },
                    showRomanizationHints = showRomanization
                )
            }
        }

        // Smart Evaluation Feedback Card
        if (evaluation != null) {
            val ev = evaluation!!
            item {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = if (ev.passed) MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.6f) else MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f),
                    border = BorderStroke(1.dp, if (ev.passed) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.secondary),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (ev.passed) "Great Command! ${ev.scorePercent}%" else "Keep Refining • ${ev.scorePercent}%",
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            AudioPlayButton(
                                onClick = { onSpeakKorean(ev.modelAnswer, speechSpeed) },
                                label = "Model"
                            )
                        }

                        // Rubric breakdown pills
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            RubricChip("Verb Intent", ev.intentMatched)
                            RubricChip("Object", ev.objectMatched)
                            RubricChip("Batchim Particle", ev.particleOk)
                            RubricChip("Politeness", ev.registerMatched)
                        }

                        ev.feedbackLines.forEach { line ->
                            Text(line, style = MaterialTheme.typography.bodySmall)
                        }

                        // Per-syllable diff highlights
                        if (ev.syllableDiff.isNotEmpty()) {
                            Text("SYLLABLE MATCH GUIDE", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                ev.syllableDiff.forEach { sd ->
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = if (sd.matched) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.errorContainer
                                    ) {
                                        Text(
                                            text = sd.char.toString(),
                                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                            color = if (sd.matched) MaterialTheme.colorScheme.onTertiaryContainer else MaterialTheme.colorScheme.onErrorContainer,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                            }
                        }

                        Text("Model: ${ev.modelAnswer}", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                        Text("Tip: ${challenge.grammarTip}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

                        Button(
                            onClick = {
                                index = (index + 1) % challenges.size
                                evaluation = null
                            },
                            modifier = Modifier.fillMaxWidth().height(48.dp)
                        ) {
                            Text("Next Challenge")
                            Spacer(Modifier.width(6.dp))
                            Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RubricChip(label: String, ok: Boolean) {
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = if (ok) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.errorContainer
    ) {
        Text(
            text = (if (ok) "✓ " else "✗ ") + label,
            style = MaterialTheme.typography.labelSmall,
            color = if (ok) MaterialTheme.colorScheme.onTertiaryContainer else MaterialTheme.colorScheme.onErrorContainer,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}
