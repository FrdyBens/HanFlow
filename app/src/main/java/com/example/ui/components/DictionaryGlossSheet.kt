package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.curriculum.OfflineDictionary
import com.example.engine.KoreanGrammarEngine

/**
 * Reusable Tap-to-Gloss bottom sheet powered by OfflineDictionary, KoreanGrammarEngine
 * conjugation stems, and 1.0x / 0.7x TTS playback.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DictionaryGlossSheet(
    rawWord: String,
    showRomanization: Boolean,
    onDismiss: () -> Unit,
    onSpeak: (String, Float) -> Unit,
    onBookmarkToSrs: ((korean: String, english: String) -> Unit)? = null
) {
    val cleanToken = remember(rawWord) {
        rawWord.replace(Regex("[^\\p{IsHangul}]"), "")
    }
    val dictMatch = remember(cleanToken) {
        OfflineDictionary.lookupByKorean(cleanToken)
    }
    val candidates = remember(cleanToken) {
        KoreanGrammarEngine.guessStemCandidates(cleanToken)
    }
    val conjugation = remember(dictMatch, cleanToken) {
        when {
            dictMatch?.isVerb == true -> KoreanGrammarEngine.conjugate(dictMatch.korean)
            candidates.any { it.endsWith("다") && it.length >= 2 } ->
                KoreanGrammarEngine.conjugate(candidates.first { it.endsWith("다") })
            else -> null
        }
    }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "OFFLINE DICTIONARY GLOSS",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.secondary
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = dictMatch?.korean ?: cleanToken.ifBlank { rawWord },
                        style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.primary
                    )
                    if (showRomanization && dictMatch != null) {
                        Text(
                            text = dictMatch.romanization,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.secondary
                        )
                    }
                    Text(
                        text = dictMatch?.english ?: "No exact local entry found — stem check below.",
                        style = MaterialTheme.typography.titleMedium
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    AudioPlayButton(
                        onClick = { onSpeak(cleanToken.ifBlank { rawWord }, 1.0f) },
                        speed = 1.0f,
                        label = "1.0x"
                    )
                    AudioPlayButton(
                        onClick = { onSpeak(cleanToken.ifBlank { rawWord }, 0.7f) },
                        speed = 0.7f,
                        label = "0.7x",
                        isSecondary = true
                    )
                }
            }

            if (cleanToken.isNotBlank() && dictMatch != null && dictMatch.korean != cleanToken) {
                Text(
                    text = "Matched stem from \"$cleanToken\" → \"${dictMatch.korean}\"",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else if (dictMatch == null && candidates.size > 1) {
                Text(
                    text = "Possible stems: ${candidates.take(4).joinToString(", ")}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (conjugation != null) {
                HanjiCard(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "CONJUGATION STEM: ${conjugation.stem}-",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.tertiary
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Casual: ${conjugation.casual}  •  Polite: ${conjugation.polite}",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Text(
                        text = "Formal: ${conjugation.formal}  •  Past: ${conjugation.pastPolite}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (!dictMatch?.exampleKo.isNullOrBlank()) {
                Text(
                    text = "Example: ${dictMatch?.exampleKo} (${dictMatch?.exampleEn})",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (onBookmarkToSrs != null && cleanToken.isNotBlank()) {
                OutlinedButton(
                    onClick = {
                        onBookmarkToSrs(
                            dictMatch?.korean ?: cleanToken,
                            dictMatch?.english ?: "Saved word from immersion"
                        )
                        onDismiss()
                    },
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) {
                    Icon(Icons.Filled.BookmarkAdd, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Save Word to SRS Queue")
                }
            }
        }
    }
}
