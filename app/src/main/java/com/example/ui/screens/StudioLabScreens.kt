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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.engine.HandwritingGrade
import com.example.engine.HangulComposer
import com.example.engine.InkModelState
import com.example.ui.components.AudioPlayButton
import com.example.ui.components.HandwritingCanvas
import com.example.ui.components.HangulKeyboard
import com.example.ui.components.HanjiCard
import com.google.mlkit.vision.digitalink.recognition.Ink

@Composable
fun KeyboardLabScreen(
    showRomanization: Boolean,
    speechSpeed: Float,
    onBack: () -> Unit,
    onSpeakKorean: (String, Float) -> Unit
) {
    val challenges = remember {
        listOf(
            "한글" to "Hangul",
            "안녕" to "Hello (short)",
            "서울" to "Seoul",
            "커피" to "Coffee",
            "꽃" to "Flower",
            "빵" to "Bread"
        )
    }
    var target by remember { mutableStateOf(challenges.first()) }
    var composed by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(bottom = 8.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                }
                Column {
                    Text("2-SET DUBEOLSIK PRACTICE", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
                    Text("Hangul Keyboard Lab", style = MaterialTheme.typography.titleLarge)
                }
            }

            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(challenges) { pair ->
                    FilterChip(
                        selected = target == pair,
                        onClick = { target = pair; composed = "" },
                        label = { Text("${pair.first} (${pair.second})") }
                    )
                }
            }

            HanjiCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("TARGET • ${target.second}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
                        Text(target.first, fontSize = 36.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                    }
                    AudioPlayButton(onClick = { onSpeakKorean(target.first, speechSpeed) }, label = "Hear")
                }
                Spacer(Modifier.height(10.dp))
                val isMatch = composed == target.first
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (isMatch) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = composed.ifEmpty { "Type below to assemble syllables..." },
                        fontSize = if (composed.isEmpty()) 15.sp else 34.sp,
                        fontWeight = if (composed.isEmpty()) FontWeight.Normal else FontWeight.Bold,
                        color = if (isMatch) MaterialTheme.colorScheme.onTertiaryContainer else MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(16.dp)
                    )
                }
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (isMatch) "Exact match!" else "Jamo: ${HangulComposer.decomposeToJamo(target.first).joinToString(" + ")}",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (isMatch) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedButton(onClick = { composed = "" }) {
                        Text("Clear")
                    }
                }
            }
        }

        HangulKeyboard(
            currentText = composed,
            onTextChange = { composed = it },
            onEnter = { onSpeakKorean(composed.ifBlank { target.first }, speechSpeed) },
            showRomanizationHints = showRomanization,
            modifier = Modifier.padding(horizontal = 6.dp)
        )
    }
}

@Composable
fun HandwritingLabScreen(
    inkModelState: InkModelState,
    handwritingGrade: HandwritingGrade?,
    isRecognizingInk: Boolean,
    speechSpeed: Float,
    onBack: () -> Unit,
    onSpeakKorean: (String, Float) -> Unit,
    onDownloadInkModel: () -> Unit,
    onGradeInk: (Ink, String) -> Unit,
    onClearInkGrade: () -> Unit
) {
    val practiceChars = remember {
        listOf(
            "가" to "ga • ㄱ + ㅏ",
            "나" to "na • ㄴ + ㅏ",
            "한" to "han • ㅎ + ㅏ + ㄴ",
            "글" to "geul • ㄱ + ㅡ + ㄹ",
            "물" to "mul • ㅁ + ㅜ + ㄹ",
            "밥" to "bap • ㅂ + ㅏ + ㅂ",
            "꽃" to "kkot • ㄲ + ㅗ + ㅊ"
        )
    }
    var selected by remember { mutableStateOf(practiceChars.first()) }
    var blindMode by remember { mutableStateOf(true) }
    var peekUsed by remember(selected) { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text("ML KIT DIGITAL INK", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
                    Text("Handwriting Lab", style = MaterialTheme.typography.titleLarge)
                }
                AudioPlayButton(onClick = { onSpeakKorean(selected.first, speechSpeed) }, label = "Hear")
            }
        }
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Blind-Write Mode", style = MaterialTheme.typography.titleSmall)
                    Text(
                        if (blindMode) "Answer hidden until you submit or peek." else "Guide overlay visible for tracing practice.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(checked = blindMode, onCheckedChange = { blindMode = it; onClearInkGrade() })
            }
        }
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(practiceChars.indices.toList()) { idx ->
                    val item = practiceChars[idx]
                    FilterChip(
                        selected = selected == item,
                        onClick = {
                            selected = item
                            peekUsed = false
                            onClearInkGrade()
                        },
                        label = { Text(if (blindMode && selected == item && handwritingGrade == null) "Item ${idx + 1}" else if (blindMode) "Item ${idx + 1}" else item.first) }
                    )
                }
            }
        }
        if (blindMode && handwritingGrade == null) {
            item {
                Text(
                    text = "Listen to the audio above and write the Korean syllable from memory." + if (peekUsed) " (Assisted)" else "",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
        item {
            HandwritingCanvas(
                targetKorean = selected.first,
                strokeHintText = selected.second,
                modelState = inkModelState,
                onDownloadModel = onDownloadInkModel,
                onGradeInk = { ink -> onGradeInk(ink, selected.first) },
                lastGrade = handwritingGrade,
                isRecognizing = isRecognizingInk,
                blindMode = blindMode,
                revealed = handwritingGrade != null,
                resetKey = "${selected.first}_$blindMode",
                onPeekUsed = { peekUsed = true }
            )
        }
    }
}
