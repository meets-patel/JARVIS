package com.meetpatel.jarvis.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.meetpatel.jarvis.ui.theme.JarvisThemeAccess
import com.meetpatel.jarvis.viewmodel.AssistantStatus
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun JarvisCoreOrb(
    status: AssistantStatus,
    audioLevel: Float,
    modifier: Modifier = Modifier,
    size: Dp = 230.dp,
    onClick: () -> Unit = {}
) {
    val palette = JarvisThemeAccess.colors
    val targetColor = when (status) {
        AssistantStatus.IDLE -> palette.accent.copy(alpha = 0.85f)
        AssistantStatus.WAKE_LISTENING -> palette.accent
        AssistantStatus.RECORDING -> Color(0xFF00FFF0)
        AssistantStatus.PROCESSING -> palette.thinking
        AssistantStatus.SPEAKING -> palette.success
        AssistantStatus.PAUSED -> palette.warning
        AssistantStatus.ERROR -> palette.error
    }
    val coreColor by animateColorAsState(targetColor, animationSpec = tween(420), label = "orbColor")
    val levelScale by animateFloatAsState(
        targetValue = if (status == AssistantStatus.RECORDING || status == AssistantStatus.WAKE_LISTENING) {
            1f + (audioLevel * 0.22f)
        } else 1f,
        animationSpec = tween(80),
        label = "orbLevel"
    )

    val infinite = rememberInfiniteTransition(label = "jarvisOrb")
    val spinDuration = when (status) {
        AssistantStatus.PROCESSING -> 1800
        AssistantStatus.RECORDING -> 4200
        AssistantStatus.SPEAKING -> 3200
        AssistantStatus.WAKE_LISTENING -> 9000
        AssistantStatus.PAUSED -> 22000
        else -> 14000
    }
    val outerAngle by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(spinDuration, easing = LinearEasing)),
        label = "outerAngle"
    )
    val innerAngle by infinite.animateFloat(
        initialValue = 360f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(tween((spinDuration * 1.4f).toInt(), easing = LinearEasing)),
        label = "innerAngle"
    )
    val pulse by infinite.animateFloat(
        initialValue = 0.92f,
        targetValue = 1.08f,
        animationSpec = infiniteRepeatable(
            tween(
                durationMillis = if (status == AssistantStatus.SPEAKING) 480 else 1700,
                easing = FastOutSlowInEasing
            ),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse"
    )

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(size)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            )
    ) {
        Canvas(modifier = Modifier.size(size)) {
            val center = Offset(this.size.width / 2f, this.size.height / 2f)
            val baseR = this.size.minDimension / 2f

            // Ambient radial glow
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        coreColor.copy(alpha = 0.34f * pulse),
                        coreColor.copy(alpha = 0.09f),
                        Color.Transparent
                    ),
                    center = center,
                    radius = baseR * 0.98f * levelScale
                ),
                radius = baseR * 0.98f * levelScale,
                center = center
            )

            // Outer telemetry tick ring
            val tickR = baseR * 0.88f
            val tickCount = 48
            for (i in 0 until tickCount) {
                val deg = i * (360f / tickCount)
                val rad = Math.toRadians(deg.toDouble())
                val isMajor = i % 6 == 0
                val inner = tickR - if (isMajor) 14f else 7f
                val start = Offset(
                    center.x + (inner * cos(rad)).toFloat(),
                    center.y + (inner * sin(rad)).toFloat()
                )
                val end = Offset(
                    center.x + (tickR * cos(rad)).toFloat(),
                    center.y + (tickR * sin(rad)).toFloat()
                )
                drawLine(
                    color = coreColor.copy(alpha = if (isMajor) 0.72f else 0.25f),
                    start = start,
                    end = end,
                    strokeWidth = if (isMajor) 3.2f else 1.5f,
                    cap = StrokeCap.Round
                )
            }

            // Rotating segmented outer arcs
            rotate(outerAngle, pivot = center) {
                val arcR = baseR * 0.75f
                val rect = Size(arcR * 2f, arcR * 2f)
                val topLeft = Offset(center.x - arcR, center.y - arcR)
                val sweeps = listOf(0f to 62f, 120f to 78f, 240f to 58f)
                sweeps.forEach { (start, sweep) ->
                    drawArc(
                        color = coreColor.copy(alpha = 0.9f),
                        startAngle = start,
                        sweepAngle = sweep,
                        useCenter = false,
                        topLeft = topLeft,
                        size = rect,
                        style = Stroke(width = 6f, cap = StrokeCap.Round)
                    )
                }
            }

            // Counter-rotating inner ring
            rotate(innerAngle, pivot = center) {
                val innerR = baseR * 0.60f
                val rect = Size(innerR * 2f, innerR * 2f)
                val topLeft = Offset(center.x - innerR, center.y - innerR)
                val sweeps = listOf(20f to 90f, 160f to 55f, 265f to 65f)
                sweeps.forEach { (start, sweep) ->
                    drawArc(
                        color = palette.accentAlt.copy(alpha = 0.8f),
                        startAngle = start,
                        sweepAngle = sweep,
                        useCenter = false,
                        topLeft = topLeft,
                        size = rect,
                        style = Stroke(width = 4.5f, cap = StrokeCap.Round)
                    )
                }
            }

            // Core reactive sphere
            val sphereR = baseR * 0.44f * pulse * levelScale
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color.White.copy(alpha = if (palette.isDark) 0.16f else 0.4f),
                        coreColor.copy(alpha = 0.36f),
                        coreColor.copy(alpha = 0.10f)
                    ),
                    center = center,
                    radius = sphereR
                ),
                radius = sphereR,
                center = center
            )
            drawCircle(
                color = coreColor.copy(alpha = 0.9f),
                radius = baseR * 0.42f * levelScale,
                center = center,
                style = Stroke(width = 3f)
            )
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = "JARVIS",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = palette.textPrimary
            )
            Text(
                text = status.label,
                style = MaterialTheme.typography.labelMedium,
                color = coreColor
            )
        }
    }
}
