package com.example.ui.components

import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.sin

/**
 * Crisp, minimalist animated HanFlow brand intro overlay (<= 1.5s, skippable on tap,
 * honors system reduced-motion setting `ANIMATOR_DURATION_SCALE == 0`).
 */
@Composable
fun StartupSplashOverlay(
    onFinish: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val reducedMotion = remember(context) {
        runCatching {
            Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f
            ) == 0f
        }.getOrDefault(false)
    }

    val drawProgress = remember { Animatable(if (reducedMotion) 1f else 0f) }
    val glowAlpha = remember { Animatable(if (reducedMotion) 0.5f else 0f) }
    val textAlpha = remember { Animatable(if (reducedMotion) 1f else 0f) }

    LaunchedEffect(reducedMotion) {
        if (reducedMotion) {
            delay(450L)
            onFinish()
            return@LaunchedEffect
        }
        drawProgress.animateTo(1f, tween(durationMillis = 720, easing = FastOutSlowInEasing))
        glowAlpha.animateTo(0.85f, tween(durationMillis = 280))
        textAlpha.animateTo(1f, tween(durationMillis = 260))
        delay(320L)
        onFinish()
    }

    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary
    val bg = MaterialTheme.colorScheme.background

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(bg)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onFinish
            )
            .testTag("startup_splash_overlay")
            .semantics { contentDescription = "HanFlow startup intro. Tap to skip." },
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.size(132.dp)) {
                // Soft ambient celadon glow ring
                Canvas(
                    modifier = Modifier
                        .size(132.dp)
                        .alpha(glowAlpha.value * 0.45f)
                        .scale(0.92f + 0.12f * drawProgress.value)
                ) {
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(primary.copy(alpha = 0.55f), Color.Transparent),
                            center = center,
                            radius = size.minDimension * 0.5f
                        )
                    )
                }

                // Minimalist geometric ㅎ + wave emblem
                Canvas(modifier = Modifier.size(84.dp)) {
                    val p = drawProgress.value
                    val w = size.width
                    val h = size.height
                    val strokeW = w * 0.085f
                    val grad = Brush.linearGradient(
                        colors = listOf(primary, secondary),
                        start = Offset.Zero,
                        end = Offset(w, h)
                    )

                    // Top stroke of geometric ㅎ
                    val topLen = w * 0.28f * p
                    drawLine(
                        brush = grad,
                        start = Offset(w * 0.28f - topLen * 0.5f, h * 0.28f),
                        end = Offset(w * 0.28f + topLen * 0.5f, h * 0.28f),
                        strokeWidth = strokeW * 0.72f,
                        cap = StrokeCap.Round
                    )
                    // Small vertical stem
                    drawLine(
                        brush = grad,
                        start = Offset(w * 0.28f, h * 0.16f),
                        end = Offset(w * 0.28f, h * (0.16f + 0.12f * p)),
                        strokeWidth = strokeW * 0.65f,
                        cap = StrokeCap.Round
                    )
                    // Circle of ㅎ
                    drawArc(
                        brush = grad,
                        startAngle = -90f,
                        sweepAngle = 360f * p,
                        useCenter = false,
                        topLeft = Offset(w * 0.16f, h * 0.37f),
                        size = Size(w * 0.24f, w * 0.24f),
                        style = Stroke(width = strokeW * 0.7f, cap = StrokeCap.Round)
                    )

                    // Flowing acoustic wave right side
                    val path = Path()
                    val startX = w * 0.44f
                    val endX = w * (0.44f + 0.48f * p)
                    val steps = 32
                    for (i in 0..steps) {
                        val frac = i.toFloat() / steps.toFloat()
                        val x = startX + (endX - startX) * frac
                        val amp = h * 0.24f * sin(frac * PI).toFloat()
                        val y = h * 0.50f - sin(frac * PI * 3.0).toFloat() * amp
                        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                    }
                    drawPath(
                        path = path,
                        brush = grad,
                        style = Stroke(width = strokeW * 0.78f, cap = StrokeCap.Round)
                    )
                }
            }

            Spacer(Modifier.height(10.dp))
            Text(
                text = "HanFlow",
                style = MaterialTheme.typography.displayMedium.copy(
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.5.sp
                ),
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.alpha(textAlpha.value)
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = "SOUND  •  LYRICS  •  LANGUAGE",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.alpha(textAlpha.value * 0.85f)
            )
        }
    }
}

/**
 * Compact animated pulsing waveform bars shown on the mini-player & active media rows.
 */
@Composable
fun WaveformIndicator(
    isPlaying: Boolean,
    modifier: Modifier = Modifier,
    barColor: Color = MaterialTheme.colorScheme.primary
) {
    val infinite = rememberInfiniteTransition(label = "waveform")
    val phase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = (2 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 820, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "wave_phase"
    )

    Row(
        modifier = modifier
            .size(width = 20.dp, height = 16.dp)
            .semantics { contentDescription = if (isPlaying) "Audio playing" else "Audio paused" },
        horizontalArrangement = Arrangement.spacedBy(2.5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val offsets = listOf(0f, 1.4f, 2.8f, 4.1f)
        offsets.forEach { offset ->
            val factor = if (isPlaying) {
                (0.32f + 0.68f * ((sin((phase + offset).toDouble()) + 1.0) * 0.5).toFloat())
            } else {
                0.28f
            }
            Canvas(
                modifier = Modifier
                    .weight(1f)
                    .height(16.dp)
            ) {
                val barH = size.height * factor
                drawRoundRect(
                    color = barColor,
                    topLeft = Offset(0f, (size.height - barH) * 0.5f),
                    size = Size(size.width, barH),
                    cornerRadius = CornerRadius(size.width * 0.5f, size.width * 0.5f)
                )
            }
        }
    }
}
