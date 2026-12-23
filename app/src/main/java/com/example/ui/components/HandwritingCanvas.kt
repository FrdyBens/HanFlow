package com.example.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.engine.HandwritingGrade
import com.example.engine.InkModelState
import com.google.mlkit.vision.digitalink.recognition.Ink

data class TimedPoint(val x: Float, val y: Float, val t: Long)

// Normalized (0..1) animated stroke-order paths for core Hangul blocks & Jamo
private fun strokePathsFor(target: String): List<List<Offset>> {
    val ch = target.firstOrNull() ?: return emptyList()
    return when (ch) {
        'ㄱ' -> listOf(listOf(Offset(0.28f, 0.28f), Offset(0.72f, 0.28f), Offset(0.70f, 0.75f)))
        'ㄴ' -> listOf(listOf(Offset(0.30f, 0.26f), Offset(0.30f, 0.72f), Offset(0.74f, 0.72f)))
        'ㄷ' -> listOf(
            listOf(Offset(0.30f, 0.28f), Offset(0.72f, 0.28f)),
            listOf(Offset(0.30f, 0.28f), Offset(0.30f, 0.72f), Offset(0.74f, 0.72f))
        )
        'ㅁ' -> listOf(
            listOf(Offset(0.30f, 0.28f), Offset(0.30f, 0.72f)),
            listOf(Offset(0.30f, 0.28f), Offset(0.70f, 0.28f), Offset(0.70f, 0.72f)),
            listOf(Offset(0.30f, 0.72f), Offset(0.70f, 0.72f))
        )
        'ㅅ' -> listOf(
            listOf(Offset(0.50f, 0.24f), Offset(0.26f, 0.74f)),
            listOf(Offset(0.50f, 0.42f), Offset(0.74f, 0.74f))
        )
        'ㅏ', '아' -> listOf(
            listOf(Offset(0.62f, 0.22f), Offset(0.62f, 0.78f)),
            listOf(Offset(0.62f, 0.50f), Offset(0.80f, 0.50f))
        )
        '가' -> listOf(
            listOf(Offset(0.22f, 0.30f), Offset(0.46f, 0.30f), Offset(0.42f, 0.72f)),
            listOf(Offset(0.62f, 0.22f), Offset(0.62f, 0.78f)),
            listOf(Offset(0.62f, 0.50f), Offset(0.78f, 0.50f))
        )
        '나' -> listOf(
            listOf(Offset(0.24f, 0.30f), Offset(0.24f, 0.70f), Offset(0.48f, 0.66f)),
            listOf(Offset(0.64f, 0.22f), Offset(0.64f, 0.78f)),
            listOf(Offset(0.64f, 0.50f), Offset(0.80f, 0.50f))
        )
        '한' -> listOf(
            listOf(Offset(0.34f, 0.16f), Offset(0.44f, 0.20f)),
            listOf(Offset(0.22f, 0.27f), Offset(0.54f, 0.27f)),
            listOf(Offset(0.68f, 0.18f), Offset(0.68f, 0.56f)),
            listOf(Offset(0.68f, 0.38f), Offset(0.82f, 0.38f)),
            listOf(Offset(0.30f, 0.62f), Offset(0.30f, 0.84f), Offset(0.72f, 0.84f))
        )
        '물' -> listOf(
            listOf(Offset(0.34f, 0.16f), Offset(0.34f, 0.38f)),
            listOf(Offset(0.34f, 0.16f), Offset(0.66f, 0.16f), Offset(0.66f, 0.38f)),
            listOf(Offset(0.34f, 0.38f), Offset(0.66f, 0.38f)),
            listOf(Offset(0.20f, 0.50f), Offset(0.80f, 0.50f)),
            listOf(Offset(0.50f, 0.50f), Offset(0.50f, 0.63f)),
            listOf(Offset(0.30f, 0.67f), Offset(0.70f, 0.67f), Offset(0.70f, 0.77f), Offset(0.30f, 0.77f), Offset(0.30f, 0.88f), Offset(0.72f, 0.88f))
        )
        '글' -> listOf(
            listOf(Offset(0.30f, 0.18f), Offset(0.70f, 0.18f), Offset(0.66f, 0.40f)),
            listOf(Offset(0.20f, 0.50f), Offset(0.80f, 0.50f)),
            listOf(Offset(0.30f, 0.64f), Offset(0.70f, 0.64f), Offset(0.70f, 0.75f), Offset(0.30f, 0.75f), Offset(0.30f, 0.87f), Offset(0.72f, 0.87f))
        )
        else -> listOf(
            listOf(Offset(0.24f, 0.30f), Offset(0.76f, 0.30f)),
            listOf(Offset(0.50f, 0.24f), Offset(0.50f, 0.78f))
        )
    }
}

/**
 * Korean calligraphy practice canvas with won-go-ji quadrant guides, animated stroke-order demo,
 * Undo, Clear, toggleable faint target hint, and ML Kit Digital Ink model status & grading.
 */
@Composable
fun HandwritingCanvas(
    targetKorean: String,
    strokeHintText: String,
    modelState: InkModelState,
    onDownloadModel: () -> Unit,
    onGradeInk: (Ink) -> Unit,
    lastGrade: HandwritingGrade?,
    modifier: Modifier = Modifier,
    isRecognizing: Boolean = false,
    blindMode: Boolean = false,
    revealed: Boolean = false,
    resetKey: Any = targetKorean,
    onPeekUsed: () -> Unit = {}
) {
    val strokes = remember(targetKorean, resetKey) { mutableStateListOf<List<TimedPoint>>() }
    val currentStroke = remember(targetKorean, resetKey) { mutableStateListOf<TimedPoint>() }
    var showGuideGlyph by remember(targetKorean, resetKey, blindMode) { mutableStateOf(!blindMode) }
    var peekUsed by remember(targetKorean, resetKey, blindMode) { mutableStateOf(false) }
    var animateTrigger by remember(targetKorean, resetKey) { mutableIntStateOf(0) }
    val animProgress = remember(targetKorean, resetKey) { Animatable(0f) }
    val demoPaths = remember(targetKorean) { strokePathsFor(targetKorean) }
    val effectiveRevealed = !blindMode || revealed || lastGrade != null
    val canShowTarget = effectiveRevealed || showGuideGlyph

    LaunchedEffect(targetKorean, resetKey) {
        strokes.clear()
        currentStroke.clear()
        animateTrigger = 0
        animProgress.snapTo(0f)
        if (blindMode) {
            showGuideGlyph = false
            peekUsed = false
        }
    }

    LaunchedEffect(animateTrigger) {
        if (animateTrigger > 0) {
            animProgress.snapTo(0f)
            animProgress.animateTo(
                targetValue = demoPaths.size.toFloat(),
                animationSpec = tween(durationMillis = (demoPaths.size * 650).coerceAtLeast(900), easing = LinearEasing)
            )
        }
    }

    val guideLineColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)
    val inkColor = MaterialTheme.colorScheme.primary
    val hintStrokeColor = MaterialTheme.colorScheme.secondary.copy(alpha = 0.55f)
    val canvasBg = MaterialTheme.colorScheme.surface

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        when (modelState) {
            is InkModelState.NotChecked -> Unit
            is InkModelState.Downloading -> {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        Text(
                            text = "Downloading Korean handwriting pack (ML Kit)...",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
            }
            is InkModelState.Error -> {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(start = 12.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Filled.ErrorOutline, contentDescription = null, tint = MaterialTheme.colorScheme.onSecondaryContainer, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(modelState.message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSecondaryContainer, modifier = Modifier.weight(1f))
                        TextButton(onClick = onDownloadModel, modifier = Modifier.testTag("download_ink_model_button")) {
                            Icon(Icons.Filled.CloudDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Download")
                        }
                    }
                }
            }
            is InkModelState.Ready -> {
                Surface(shape = RoundedCornerShape(999.dp), color = MaterialTheme.colorScheme.tertiaryContainer) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.onTertiaryContainer, modifier = Modifier.size(14.dp))
                        Text("ML Kit Korean Ink Ready", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onTertiaryContainer)
                    }
                }
            }
        }

        // Drawing Square with Korean won-go-ji quadrant guides + Animated Stroke-Order Demo
        Surface(
            shape = RoundedCornerShape(20.dp),
            border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.outline),
            color = canvasBg,
            tonalElevation = 1.dp,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1.15f)
                .clip(RoundedCornerShape(20.dp))
                .testTag("handwriting_canvas")
                .semantics {
                    contentDescription = if (canShowTarget && !blindMode) {
                        "Handwriting drawing area for $targetKorean"
                    } else {
                        "Blind handwriting drawing area"
                    }
                }
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                if (showGuideGlyph && canShowTarget && targetKorean.isNotBlank()) {
                    Text(
                        text = targetKorean,
                        fontSize = if (targetKorean.length <= 2) 138.sp else 72.sp,
                        fontWeight = FontWeight.Light,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.11f),
                        textAlign = TextAlign.Center,
                        modifier = Modifier.align(Alignment.Center)
                    )
                }

                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Transparent)
                        .pointerInput(targetKorean, resetKey) {
                            detectDragGestures(
                                onDragStart = { offset ->
                                    currentStroke.clear()
                                    currentStroke.add(TimedPoint(offset.x, offset.y, System.currentTimeMillis()))
                                },
                                onDrag = { change, _ ->
                                    change.consume()
                                    currentStroke.add(TimedPoint(change.position.x, change.position.y, System.currentTimeMillis()))
                                },
                                onDragEnd = {
                                    if (currentStroke.isNotEmpty()) {
                                        strokes.add(currentStroke.toList())
                                        currentStroke.clear()
                                    }
                                },
                                onDragCancel = { currentStroke.clear() }
                            )
                        }
                ) {
                    val dash = PathEffect.dashPathEffect(floatArrayOf(12f, 12f), 0f)
                    drawLine(guideLineColor, Offset(size.width / 2f, 20f), Offset(size.width / 2f, size.height - 20f), strokeWidth = 2f, pathEffect = dash)
                    drawLine(guideLineColor, Offset(20f, size.height / 2f), Offset(size.width - 20f, size.height / 2f), strokeWidth = 2f, pathEffect = dash)

                    // Animated stroke-order overlay only when allowed (never leaks in blind mode until Peek/Submit)
                    if (canShowTarget && animateTrigger > 0 && animProgress.value > 0f) {
                        val animStrokeStyle = Stroke(width = 11f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                        demoPaths.forEachIndexed { idx, pts ->
                            val localProgress = (animProgress.value - idx).coerceIn(0f, 1f)
                            if (localProgress > 0f && pts.size >= 2) {
                                val segCount = pts.size - 1
                                val totalT = localProgress * segCount
                                val path = Path().apply {
                                    moveTo(pts[0].x * size.width, pts[0].y * size.height)
                                    for (s in 0 until segCount) {
                                        val segT = (totalT - s).coerceIn(0f, 1f)
                                        if (segT > 0f) {
                                            val x = pts[s].x + (pts[s + 1].x - pts[s].x) * segT
                                            val y = pts[s].y + (pts[s + 1].y - pts[s].y) * segT
                                            lineTo(x * size.width, y * size.height)
                                        }
                                    }
                                }
                                drawPath(path = path, color = hintStrokeColor, style = animStrokeStyle)
                                drawCircle(
                                    color = Color(0xFFD6453A),
                                    radius = 9f,
                                    center = Offset(pts[0].x * size.width, pts[0].y * size.height)
                                )
                            }
                        }
                    }

                    val strokeStyle = Stroke(width = 16f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                    (strokes + listOf(currentStroke)).forEach { pts ->
                        if (pts.size == 1) {
                            drawCircle(color = inkColor, radius = 8f, center = Offset(pts[0].x, pts[0].y))
                        } else if (pts.size > 1) {
                            val path = Path().apply {
                                moveTo(pts[0].x, pts[0].y)
                                for (i in 1 until pts.size) lineTo(pts[i].x, pts[i].y)
                            }
                            drawPath(path = path, color = inkColor, style = strokeStyle)
                        }
                    }
                }

                if (strokeHintText.isNotBlank() && showGuideGlyph && canShowTarget) {
                    Text(
                        text = strokeHintText,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                    )
                }
            }
        }

        if (blindMode && peekUsed && !effectiveRevealed) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.secondaryContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    "Peek Hint used — this attempt will be recorded as Assisted (non-perfect).",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }
        }

        // Control Bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedButton(
                onClick = { if (strokes.isNotEmpty()) strokes.removeAt(strokes.lastIndex) },
                enabled = strokes.isNotEmpty(),
                modifier = Modifier.testTag("canvas_undo_button")
            ) {
                Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = "Undo stroke", modifier = Modifier.size(18.dp))
            }

            OutlinedButton(
                onClick = { strokes.clear(); currentStroke.clear() },
                enabled = strokes.isNotEmpty(),
                modifier = Modifier.testTag("canvas_clear_button")
            ) {
                Icon(Icons.Filled.DeleteOutline, contentDescription = "Clear canvas", modifier = Modifier.size(18.dp))
            }

            if (!blindMode || effectiveRevealed) {
                OutlinedButton(
                    onClick = { showGuideGlyph = true; animateTrigger++ },
                    modifier = Modifier.testTag("canvas_animate_strokes_button")
                ) {
                    Icon(Icons.Filled.PlayArrow, contentDescription = "Play stroke order animation", modifier = Modifier.size(18.dp))
                    Text("Order")
                }

                TextButton(
                    onClick = { showGuideGlyph = !showGuideGlyph },
                    modifier = Modifier.testTag("canvas_hint_toggle")
                ) {
                    Icon(
                        imageVector = if (showGuideGlyph) Icons.Filled.Visibility else Icons.Filled.VisibilityOff,
                        contentDescription = "Toggle faint stroke guide",
                        modifier = Modifier.size(18.dp)
                    )
                }
            } else {
                OutlinedButton(
                    onClick = {
                        if (!peekUsed) {
                            peekUsed = true
                            onPeekUsed()
                        }
                        showGuideGlyph = !showGuideGlyph
                    },
                    modifier = Modifier.testTag("canvas_peek_hint_button")
                ) {
                    Icon(
                        imageVector = if (showGuideGlyph) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                        contentDescription = "Peek hint (marks attempt assisted)",
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(if (showGuideGlyph) "Hide" else "Peek Hint")
                }
            }

            Spacer(Modifier.weight(1f))

            Button(
                onClick = {
                    val builder = Ink.builder()
                    strokes.forEach { pts ->
                        val strokeBuilder = Ink.Stroke.builder()
                        pts.forEach { p -> strokeBuilder.addPoint(Ink.Point.create(p.x, p.y, p.t)) }
                        builder.addStroke(strokeBuilder.build())
                    }
                    onGradeInk(builder.build())
                },
                enabled = strokes.isNotEmpty() && !isRecognizing,
                modifier = Modifier
                    .height(48.dp)
                    .testTag("canvas_check_button")
            ) {
                if (isRecognizing) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), color = MaterialTheme.colorScheme.onPrimary, strokeWidth = 2.dp)
                } else {
                    Text("Check")
                }
            }
        }

        if (lastGrade != null) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = if (lastGrade.passed) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.secondaryContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = if (lastGrade.passed) "Match: ${lastGrade.recognizedText}" else "Detected: ${lastGrade.recognizedText.ifBlank { "unclear" }}",
                        style = MaterialTheme.typography.titleSmall,
                        color = if (lastGrade.passed) MaterialTheme.colorScheme.onTertiaryContainer else MaterialTheme.colorScheme.onSecondaryContainer
                    )
                    Text(
                        text = lastGrade.feedback,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (lastGrade.passed) MaterialTheme.colorScheme.onTertiaryContainer else MaterialTheme.colorScheme.onSecondaryContainer
                    )
                }
            }
        }
    }
}
