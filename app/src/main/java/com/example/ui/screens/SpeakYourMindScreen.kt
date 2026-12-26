package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Send
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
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
import com.example.engine.PronunciationScoreResult
import com.example.engine.SpeakExpressionResult
import com.example.engine.SpeechCaptureState
import com.example.ui.components.AudioPlayButton
import com.example.ui.components.GradingSourceBadge
import com.example.ui.components.HangulKeyboard
import com.example.ui.components.HanjiCard
import com.example.ui.components.SectionHeader

@Composable
fun SpeakYourMindScreen(
    result: SpeakExpressionResult?,
    isLoading: Boolean,
    pronunciationResult: PronunciationScoreResult?,
    speechState: SpeechCaptureState,
    showRomanization: Boolean,
    speechSpeed: Float,
    onSubmitThought: (String, String) -> Unit,
    onStartSpeech: (String) -> Unit,
    onStopSpeech: () -> Unit,
    onResetSpeech: () -> Unit,
    onSpeakKorean: (String, Float) -> Unit,
    onScorePronunciation: (String, String) -> Unit,
    onSwitchToSherpaOffline: () -> Unit = {},
    onOpenModelsManager: () -> Unit = {},
    serverDictationActive: Boolean = false,
    serverNodeName: String = "",
    serverActiveModel: String = "",
    isServerTranscribing: Boolean = false,
    serverFallbackNotice: String? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var inputText by remember { mutableStateOf("") }
    var sourceLang by remember { mutableStateOf("en-US") }
    var useHangulKeyboard by remember { mutableStateOf(false) }
    var isScoringReadBack by remember { mutableStateOf(false) }
    var readBackTarget by remember { mutableStateOf("") }
    var permissionDeniedMsg by remember { mutableStateOf<String?>(null) }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            permissionDeniedMsg = null
            onStartSpeech(if (isScoringReadBack) "ko-KR" else sourceLang)
        } else {
            permissionDeniedMsg = "Microphone permission is needed for speech input. You can still type below."
            isScoringReadBack = false
        }
    }

    fun requestMicAndListen(forReadBack: Boolean, targetKo: String = "") {
        isScoringReadBack = forReadBack
        if (forReadBack) readBackTarget = targetKo
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            permissionDeniedMsg = null
            onStartSpeech(if (forReadBack) "ko-KR" else sourceLang)
        } else {
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    LaunchedEffect(speechState) {
        if (speechState is SpeechCaptureState.Result) {
            if (isScoringReadBack && readBackTarget.isNotBlank()) {
                onScorePronunciation(readBackTarget, speechState.text)
                isScoringReadBack = false
            } else {
                inputText = speechState.text
                onSubmitThought(speechState.text, if (sourceLang.startsWith("ko")) "ko" else "en")
            }
            onResetSpeech()
        }
    }

    val isListening = speechState is SpeechCaptureState.Listening || speechState is SpeechCaptureState.Partial

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("speak_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            SectionHeader(
                eyebrow = "Speaking Studio",
                title = "Speak Your Mind"
            )
            Text(
                text = "Say or type any thought and get Casual, Polite (-요), and Formal (-ㅂ니다) Korean with grammar breakdown.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        // Input Card
        item {
            HanjiCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilterChip(
                        selected = sourceLang == "en-US",
                        onClick = { sourceLang = "en-US"; useHangulKeyboard = false },
                        label = { Text("English") }
                    )
                    FilterChip(
                        selected = sourceLang == "ko-KR",
                        onClick = { sourceLang = "ko-KR" },
                        label = { Text("Korean") }
                    )
                    Spacer(Modifier.weight(1f))
                    IconButton(
                        onClick = { useHangulKeyboard = !useHangulKeyboard },
                        modifier = Modifier.testTag("speak_toggle_hangul_kb")
                    ) {
                        Icon(
                            Icons.Filled.Keyboard,
                            contentDescription = "Toggle Hangul keyboard",
                            tint = if (useHangulKeyboard) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Spacer(Modifier.height(8.dp))

                OutlinedTextField(
                    value = inputText,
                    onValueChange = { inputText = it },
                    placeholder = { Text("e.g., \"One iced americano please\" or \"I'm hungry\"") },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("speak_input_field")
                )

                if (permissionDeniedMsg != null) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = permissionDeniedMsg!!,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }

                if (serverDictationActive) {
                    Spacer(Modifier.height(6.dp))
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.7f),
                        modifier = Modifier.testTag("speak_server_active_badge")
                    ) {
                        Text(
                            text = "CachyOS Mic Active • ${serverNodeName.ifBlank { "LAN Node" }} (${serverActiveModel.ifBlank { "whisper" }})",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                } else if (!serverFallbackNotice.isNullOrBlank()) {
                    Spacer(Modifier.height(6.dp))
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
                        modifier = Modifier.testTag("speak_server_fallback_chip")
                    ) {
                        Text(
                            text = serverFallbackNotice,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }

                if (isServerTranscribing) {
                    Spacer(Modifier.height(6.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.testTag("speak_server_transcribing_indicator")
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        Text(
                            text = "Transcribing on CachyOS...",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                if (speechState is SpeechCaptureState.Error) {
                    Spacer(Modifier.height(8.dp))
                    if (speechState.isOfflinePackMissing && !serverDictationActive) {
                        androidx.compose.material3.Surface(
                            shape = androidx.compose.foundation.shape.RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.65f),
                            modifier = Modifier.fillMaxWidth().testTag("offline_speech_recovery_card")
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "Offline Speech Pack Needed",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer
                                )
                                Text(
                                    text = speechState.message,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = { com.example.engine.KoreanAudioEngine.openVoiceLanguageSettings(context) },
                                        modifier = Modifier.weight(1f).height(48.dp).testTag("open_voice_settings_button")
                                    ) {
                                        Text("Voice Settings", style = MaterialTheme.typography.labelSmall)
                                    }
                                    Button(
                                        onClick = {
                                            onSwitchToSherpaOffline()
                                        },
                                        modifier = Modifier.weight(1f).height(48.dp).testTag("switch_sherpa_offline_button")
                                    ) {
                                        Text("Use sherpa-onnx", style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = {
                                            useHangulKeyboard = true
                                            onResetSpeech()
                                        },
                                        modifier = Modifier.weight(1f).height(48.dp).testTag("fallback_keyboard_button")
                                    ) {
                                        Text("Use Keyboard", style = MaterialTheme.typography.labelSmall)
                                    }
                                    OutlinedButton(
                                        onClick = onOpenModelsManager,
                                        modifier = Modifier.weight(1f).height(48.dp).testTag("open_models_from_speak_button")
                                    ) {
                                        Text("Model Packs", style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                            }
                        }
                    } else {
                        Text(
                            text = speechState.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                } else if (isListening && !isServerTranscribing) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = when {
                            speechState is SpeechCaptureState.Partial && speechState.text.isNotBlank() -> speechState.text
                            serverDictationActive -> "Recording for CachyOS... tap Stop when done"
                            else -> "Listening offline..."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                Spacer(Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            if (isListening) onStopSpeech() else requestMicAndListen(forReadBack = false)
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("speak_mic_button")
                    ) {
                        Icon(
                            imageVector = if (isListening && !isScoringReadBack) Icons.Filled.MicOff else Icons.Filled.Mic,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(if (isListening && !isScoringReadBack) "Stop" else "Dictate")
                    }
                    Button(
                        onClick = {
                            onSubmitThought(inputText, if (sourceLang.startsWith("ko")) "ko" else "en")
                        },
                        enabled = inputText.isNotBlank() && !isLoading,
                        modifier = Modifier
                            .weight(1.2f)
                            .height(48.dp)
                            .testTag("speak_generate_button")
                    ) {
                        if (isLoading) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                color = MaterialTheme.colorScheme.onPrimary,
                                strokeWidth = 2.dp
                            )
                        } else {
                            Icon(Icons.Filled.Send, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Coach Me")
                        }
                    }
                }
            }
        }

        if (useHangulKeyboard) {
            item {
                HangulKeyboard(
                    currentText = inputText,
                    onTextChange = { inputText = it },
                    onEnter = {
                        if (inputText.isNotBlank()) {
                            onSubmitThought(inputText, "ko")
                        }
                    },
                    showRomanizationHints = showRomanization
                )
            }
        }

        // Quick Starter Prompts
        if (result == null && !isLoading) {
            item {
                Text("Try a phrase", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(6.dp))
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("One iced americano please", "Where is the restroom?", "Thank you so much", "The weather is really nice today").forEach { starter ->
                        Surface(
                            onClick = {
                                inputText = starter
                                onSubmitThought(starter, "en")
                            },
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = starter,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
                            )
                        }
                    }
                }
            }
        }

        // 3 Formality Levels Result
        if (result != null && result.polite.isNotBlank()) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Three Speech Levels", style = MaterialTheme.typography.titleLarge)
                    GradingSourceBadge(source = result.source)
                }
            }

            item {
                FormalityCard(
                    badge = "POLITE (-요) • DAILY STANDARD",
                    korean = result.polite,
                    romanization = if (showRomanization) result.romanization else "",
                    highlighted = true,
                    speechSpeed = speechSpeed,
                    onPlay = { spd -> onSpeakKorean(result.polite, spd) },
                    onReadBack = { requestMicAndListen(forReadBack = true, targetKo = result.polite) }
                )
            }
            item {
                FormalityCard(
                    badge = "CASUAL (반말) • CLOSE FRIENDS",
                    korean = result.casual,
                    romanization = "",
                    highlighted = false,
                    speechSpeed = speechSpeed,
                    onPlay = { spd -> onSpeakKorean(result.casual, spd) },
                    onReadBack = { requestMicAndListen(forReadBack = true, targetKo = result.casual) }
                )
            }
            item {
                FormalityCard(
                    badge = "FORMAL (-ㅂ니다) • PROFESSIONAL",
                    korean = result.formal,
                    romanization = "",
                    highlighted = false,
                    speechSpeed = speechSpeed,
                    onPlay = { spd -> onSpeakKorean(result.formal, spd) },
                    onReadBack = { requestMicAndListen(forReadBack = true, targetKo = result.formal) }
                )
            }

            if (pronunciationResult != null) {
                item {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = if (pronunciationResult.passed) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.secondaryContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "Pronunciation Score: ${pronunciationResult.scorePercent}%",
                                style = MaterialTheme.typography.titleMedium,
                                color = if (pronunciationResult.passed) MaterialTheme.colorScheme.onTertiaryContainer else MaterialTheme.colorScheme.onSecondaryContainer
                            )
                            Text(
                                text = pronunciationResult.feedback,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (pronunciationResult.passed) MaterialTheme.colorScheme.onTertiaryContainer else MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }
                    }
                }
            }

            item {
                HanjiCard(modifier = Modifier.fillMaxWidth()) {
                    Text("GRAMMAR & PARTICLE BREAKDOWN", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
                    Spacer(Modifier.height(4.dp))
                    Text(result.grammarBreakdown, style = MaterialTheme.typography.bodyMedium)
                    if (result.naturalTip.isNotBlank()) {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = "Tip: ${result.naturalTip}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FormalityCard(
    badge: String,
    korean: String,
    romanization: String,
    highlighted: Boolean,
    speechSpeed: Float,
    onPlay: (Float) -> Unit,
    onReadBack: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = if (highlighted) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f) else MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = if (highlighted) 1.5.dp else 1.dp,
            color = if (highlighted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(badge, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
            Text(
                text = korean,
                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface
            )
            if (romanization.isNotBlank()) {
                Text(romanization, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.secondary)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AudioPlayButton(onClick = { onPlay(speechSpeed) }, speed = speechSpeed, label = "Listen")
                AudioPlayButton(onClick = { onPlay(0.7f) }, speed = 0.7f, label = "0.7x", isSecondary = true)
                OutlinedButton(
                    onClick = onReadBack,
                    modifier = Modifier.height(44.dp)
                ) {
                    Icon(Icons.Filled.RecordVoiceOver, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Speak Back", style = MaterialTheme.typography.labelMedium)
                }
            }
        }
    }
}
