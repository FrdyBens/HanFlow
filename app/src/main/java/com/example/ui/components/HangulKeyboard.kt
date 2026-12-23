package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.automirrored.filled.KeyboardReturn
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.SpaceBar
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.engine.HangulComposer

private data class JamoKey(
    val normal: Char,
    val shifted: Char = normal,
    val isVowel: Boolean = false
)

/**
 * Custom built-in 2-Set (Dubeolsik) Hangul keyboard — consonants on left, vowels on right.
 * No OS keyboard switch needed. Shift toggles ㄲ, ㄸ, ㅃ, ㅆ, ㅉ, ㅒ, ㅖ.
 */
@Composable
fun HangulKeyboard(
    currentText: String,
    onTextChange: (String) -> Unit,
    onEnter: () -> Unit,
    modifier: Modifier = Modifier,
    showRomanizationHints: Boolean = false
) {
    var shifted by remember { mutableStateOf(false) }
    val haptics = LocalHapticFeedback.current

    val row1 = remember {
        listOf(
            JamoKey('ㅂ', 'ㅃ'), JamoKey('ㅈ', 'ㅉ'), JamoKey('ㄷ', 'ㄸ'),
            JamoKey('ㄱ', 'ㄲ'), JamoKey('ㅅ', 'ㅆ'),
            JamoKey('ㅛ', 'ㅛ', true), JamoKey('ㅕ', 'ㅕ', true),
            JamoKey('ㅑ', 'ㅑ', true), JamoKey('ㅐ', 'ㅒ', true), JamoKey('ㅔ', 'ㅖ', true)
        )
    }
    val row2 = remember {
        listOf(
            JamoKey('ㅁ'), JamoKey('ㄴ'), JamoKey('ㅇ'), JamoKey('ㄹ'), JamoKey('ㅎ'),
            JamoKey('ㅗ', 'ㅗ', true), JamoKey('ㅓ', 'ㅓ', true),
            JamoKey('ㅏ', 'ㅏ', true), JamoKey('ㅣ', 'ㅣ', true)
        )
    }
    val row3 = remember {
        listOf(
            JamoKey('ㅋ'), JamoKey('ㅌ'), JamoKey('ㅊ'), JamoKey('ㅍ'),
            JamoKey('ㅠ', 'ㅠ', true), JamoKey('ㅜ', 'ㅜ', true), JamoKey('ㅡ', 'ㅡ', true)
        )
    }

    val lastJamoBreakdown = remember(currentText) {
        if (currentText.isEmpty()) "" else HangulComposer.decomposeToJamo(currentText.takeLast(1)).joinToString(" + ")
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("hangul_keyboard"),
        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp, bottomStart = 16.dp, bottomEnd = 16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            // Subtle header showing active Jamo composition breakdown
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "2-SET DUBEOLSIK",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (lastJamoBreakdown.isNotEmpty()) {
                    Text(
                        text = "${currentText.takeLast(1)} = $lastJamoBreakdown",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            // Row 1 (10 keys)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                row1.forEach { key ->
                    val glyph = if (shifted) key.shifted else key.normal
                    JamoKeyButton(
                        glyph = glyph.toString(),
                        subLabel = if (showRomanizationHints) jamoHint(glyph) else null,
                        isVowel = key.isVowel,
                        highlighted = shifted && key.shifted != key.normal,
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onTextChange(HangulComposer.input(currentText, glyph))
                            if (shifted) shifted = false
                        },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // Row 2 (9 keys)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                row2.forEach { key ->
                    val glyph = if (shifted) key.shifted else key.normal
                    JamoKeyButton(
                        glyph = glyph.toString(),
                        subLabel = if (showRomanizationHints) jamoHint(glyph) else null,
                        isVowel = key.isVowel,
                        highlighted = false,
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onTextChange(HangulComposer.input(currentText, glyph))
                            if (shifted) shifted = false
                        },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // Row 3 (Shift + 7 keys + Backspace)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Shift Key
                Surface(
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        shifted = !shifted
                    },
                    modifier = Modifier
                        .weight(1.35f)
                        .heightIn(min = 48.dp)
                        .testTag("key_shift")
                        .semantics { contentDescription = if (shifted) "Shift on" else "Shift for double consonants and vowels" },
                    shape = RoundedCornerShape(10.dp),
                    color = if (shifted) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.surfaceContainerHighest,
                    border = if (shifted) null else BorderStroke(0.5.dp, MaterialTheme.colorScheme.outline)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Filled.ArrowUpward,
                            contentDescription = null,
                            tint = if (shifted) MaterialTheme.colorScheme.onSecondary else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                row3.forEach { key ->
                    JamoKeyButton(
                        glyph = key.normal.toString(),
                        subLabel = if (showRomanizationHints) jamoHint(key.normal) else null,
                        isVowel = key.isVowel,
                        highlighted = false,
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onTextChange(HangulComposer.input(currentText, key.normal))
                        },
                        modifier = Modifier.weight(1f)
                    )
                }

                // Backspace Key (peels one Jamo at a time)
                Surface(
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onTextChange(HangulComposer.backspace(currentText))
                    },
                    modifier = Modifier
                        .weight(1.35f)
                        .heightIn(min = 48.dp)
                        .testTag("key_backspace")
                        .semantics { contentDescription = "Backspace one Jamo" },
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHighest,
                    border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outline)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Backspace,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            // Row 4 (Space + Enter)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Surface(
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onTextChange("$currentText ")
                    },
                    modifier = Modifier
                        .weight(3.5f)
                        .heightIn(min = 48.dp)
                        .testTag("key_space")
                        .semantics { contentDescription = "Space" },
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outline)
                ) {
                    Row(
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Filled.SpaceBar,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = " 한/SPACE",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Surface(
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onEnter()
                    },
                    modifier = Modifier
                        .weight(1.4f)
                        .heightIn(min = 48.dp)
                        .testTag("key_enter")
                        .semantics { contentDescription = "Enter or Submit" },
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.primary
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardReturn,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun JamoKeyButton(
    glyph: String,
    subLabel: String?,
    isVowel: Boolean,
    highlighted: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bgColor = when {
        highlighted -> MaterialTheme.colorScheme.secondaryContainer
        isVowel -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.52f)
        else -> MaterialTheme.colorScheme.surface
    }
    val textColor = when {
        highlighted -> MaterialTheme.colorScheme.onSecondaryContainer
        isVowel -> MaterialTheme.colorScheme.onPrimaryContainer
        else -> MaterialTheme.colorScheme.onSurface
    }
    Surface(
        onClick = onClick,
        modifier = modifier
            .height(48.dp)
            .testTag("key_$glyph")
            .semantics { contentDescription = "Hangul key $glyph" },
        shape = RoundedCornerShape(10.dp),
        color = bgColor,
        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.7f))
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(bgColor),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = glyph,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = textColor,
                    lineHeight = 20.sp
                )
                if (!subLabel.isNullOrEmpty()) {
                    Text(
                        text = subLabel,
                        fontSize = 8.sp,
                        color = textColor.copy(alpha = 0.75f),
                        lineHeight = 9.sp
                    )
                }
            }
        }
    }
}

private fun jamoHint(ch: Char): String = when (ch) {
    'ㅂ' -> "b"; 'ㅃ' -> "bb"; 'ㅈ' -> "j"; 'ㅉ' -> "jj"
    'ㄷ' -> "d"; 'ㄸ' -> "dd"; 'ㄱ' -> "g"; 'ㄲ' -> "kk"
    'ㅅ' -> "s"; 'ㅆ' -> "ss"; 'ㅁ' -> "m"; 'ㄴ' -> "n"
    'ㅇ' -> "ng"; 'ㄹ' -> "r/l"; 'ㅎ' -> "h"; 'ㅋ' -> "k"
    'ㅌ' -> "t"; 'ㅊ' -> "ch"; 'ㅍ' -> "p"
    'ㅏ' -> "a"; 'ㅐ' -> "ae"; 'ㅑ' -> "ya"; 'ㅒ' -> "yae"
    'ㅓ' -> "eo"; 'ㅔ' -> "e"; 'ㅕ' -> "yeo"; 'ㅖ' -> "ye"
    'ㅗ' -> "o"; 'ㅛ' -> "yo"; 'ㅜ' -> "u"; 'ㅠ' -> "yu"
    'ㅡ' -> "eu"; 'ㅣ' -> "i"
    else -> ""
}
