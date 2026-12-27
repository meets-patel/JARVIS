package com.meetpatel.jarvis.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.unit.dp
import com.meetpatel.jarvis.ui.theme.JarvisThemeAccess
import com.meetpatel.jarvis.viewmodel.AssistantStatus

@Composable
fun VoiceWaveform(
    samples: List<Float>,
    status: AssistantStatus,
    modifier: Modifier = Modifier
) {
    val palette = JarvisThemeAccess.colors
    val active = status == AssistantStatus.RECORDING || status == AssistantStatus.WAKE_LISTENING || status == AssistantStatus.SPEAKING
    val barColor = when (status) {
        AssistantStatus.SPEAKING -> palette.success
        AssistantStatus.RECORDING -> palette.accent
        AssistantStatus.WAKE_LISTENING -> palette.accent.copy(alpha = 0.7f)
        AssistantStatus.PROCESSING -> palette.thinking
        AssistantStatus.ERROR -> palette.error
        AssistantStatus.PAUSED -> palette.warning
        AssistantStatus.IDLE -> palette.textSecondary.copy(alpha = 0.35f)
    }

    val gain by animateFloatAsState(if (active) 1f else 0.18f, tween(250), label = "waveGain")

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(42.dp)
    ) {
        val count = samples.size.coerceAtLeast(1)
        val slotW = size.width / count
        val barW = (slotW * 0.56f).coerceAtLeast(3f)
        val centerY = size.height / 2f

        for (i in 0 until count) {
            val raw = samples[i].coerceIn(0.05f, 1f)
            val edgeFade = 1f - kotlin.math.abs((i - (count - 1) / 2f) / ((count - 1) / 2f)) * 0.45f
            val h = (size.height * raw * gain * edgeFade).coerceAtLeast(4f)
            val x = i * slotW + (slotW - barW) / 2f
            drawRoundRect(
                brush = Brush.verticalGradient(
                    colors = listOf(barColor.copy(alpha = 0.95f), barColor.copy(alpha = 0.4f)),
                    startY = centerY - h / 2f,
                    endY = centerY + h / 2f
                ),
                topLeft = Offset(x, centerY - h / 2f),
                size = Size(barW, h),
                cornerRadius = CornerRadius(barW / 2f, barW / 2f)
            )
        }
    }
}
