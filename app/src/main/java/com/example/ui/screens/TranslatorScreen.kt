package com.example.ui.screens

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.shape.RoundedCornerShape
import com.example.engine.TranslationResult
import com.example.ui.components.AudioPlayButton
import com.example.ui.components.GradingSourceBadge
import com.example.ui.components.HangulKeyboard
import com.example.ui.components.HanjiCard
import com.example.ui.components.SectionHeader

@Composable
fun TranslatorScreen(
    result: TranslationResult?,
    isLoading: Boolean,
    showRomanization: Boolean,
    speechSpeed: Float,
    tokensSavedCount: Int,
    onTranslate: (String, Boolean) -> Unit,
    onSpeakKorean: (String, Float) -> Unit,
    modifier: Modifier = Modifier
) {
    var enToKo by remember { mutableStateOf(true) }
    var inputText by remember { mutableStateOf("") }
    var showHangulKb by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("translator_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                SectionHeader(eyebrow = "Token-Saving Hybrid Lab", title = "Translator")
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = MaterialTheme.colorScheme.tertiaryContainer
                ) {
                    Text(
                        text = "~$tokensSavedCount tok saved",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }
        }

        // Direction Toggle Bar
        item {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = if (enToKo) "English" else "한국어 (Korean)",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    IconButton(
                        onClick = {
                            enToKo = !enToKo
                            showHangulKb = !enToKo
                        },
                        modifier = Modifier.testTag("translator_swap_button")
                    ) {
                        Icon(Icons.Filled.SwapHoriz, contentDescription = "Swap translation direction")
                    }
                    Text(
                        text = if (enToKo) "한국어 (Korean)" else "English",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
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
                    Text(
                        text = if (enToKo) "ENTER ENGLISH" else "ENTER HANGUL",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.secondary
                    )
                    if (!enToKo) {
                        IconButton(onClick = { showHangulKb = !showHangulKb }) {
                            Icon(
                                Icons.Filled.Keyboard,
                                contentDescription = "Toggle Hangul keyboard",
                                tint = if (showHangulKb) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                Spacer(Modifier.height(6.dp))
                OutlinedTextField(
                    value = inputText,
                    onValueChange = { inputText = it },
                    placeholder = {
                        Text(if (enToKo) "e.g., \"How much is it?\" or \"Water please\"" else "e.g., \"감사합니다\" or \"맛있어요\"")
                    },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("translator_input_field")
                )
                Spacer(Modifier.height(10.dp))
                Button(
                    onClick = { onTranslate(inputText, enToKo) },
                    enabled = inputText.isNotBlank() && !isLoading,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("translator_submit_button")
                ) {
                    if (isLoading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            color = MaterialTheme.colorScheme.onPrimary,
                            strokeWidth = 2.dp
                        )
                    } else {
                        Icon(Icons.Filled.Translate, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Translate")
                    }
                }
            }
        }

        if (showHangulKb && !enToKo) {
            item {
                HangulKeyboard(
                    currentText = inputText,
                    onTextChange = { inputText = it },
                    onEnter = { if (inputText.isNotBlank()) onTranslate(inputText, false) },
                    showRomanizationHints = showRomanization
                )
            }
        }

        // Output Card
        if (result != null && result.translatedText.isNotBlank()) {
            item {
                HanjiCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("RESULT", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                        GradingSourceBadge(source = result.source)
                    }
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = result.translatedText,
                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (showRomanization && result.romanization.isNotBlank()) {
                        Spacer(Modifier.height(4.dp))
                        Text(result.romanization, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.secondary)
                    }
                    Spacer(Modifier.height(10.dp))
                    val koToSpeak = if (enToKo) result.translatedText else result.sourceText
                    if (koToSpeak.isNotBlank()) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            AudioPlayButton(onClick = { onSpeakKorean(koToSpeak, speechSpeed) }, label = "Listen")
                            AudioPlayButton(onClick = { onSpeakKorean(koToSpeak, 0.7f) }, speed = 0.7f, label = "0.7x", isSecondary = true)
                        }
                    }

                    if (result.literalBreakdown.isNotBlank()) {
                        Spacer(Modifier.height(12.dp))
                        Text("BREAKDOWN", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
                        Text(result.literalBreakdown, style = MaterialTheme.typography.bodyMedium)
                    }
                    if (result.particleNotes.isNotBlank()) {
                        Spacer(Modifier.height(8.dp))
                        Text("GRAMMAR & PARTICLES", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
                        Text(result.particleNotes, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}
