package com.meetpatel.jarvis.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import com.meetpatel.jarvis.ui.theme.JarvisThemeAccess

/**
 * Subtle futuristic HUD backdrop with radial ambient glow, crisp micro-grid,
 * and Stark-style corner framing brackets. Zero GPU overhead.
 */
@Composable
fun HudBackdrop(modifier: Modifier = Modifier) {
    val palette = JarvisThemeAccess.colors
    Canvas(modifier = modifier.fillMaxSize()) {
        // Subtle ambient center glow
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(palette.background, palette.backgroundBottom)
            )
        )
        if (palette.isDark) {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(palette.accent.copy(alpha = 0.085f), Color.Transparent),
                    center = Offset(size.width * 0.5f, size.height * 0.24f),
                    radius = size.width * 0.85f
                ),
                radius = size.width * 0.85f,
                center = Offset(size.width * 0.5f, size.height * 0.24f)
            )

            // Faint precision grid
            val step = 72f
            val lineColor = palette.accent.copy(alpha = 0.032f)
            var x = 0f
            while (x < size.width) {
                drawLine(lineColor, Offset(x, 0f), Offset(x, size.height), strokeWidth = 1f)
                x += step
            }
            var y = 0f
            while (y < size.height) {
                drawLine(lineColor, Offset(0f, y), Offset(size.width, y), strokeWidth = 1f)
                y += step
            }

            // Delicate top corner brackets
            val bLen = 40f
            val pad = 18f
            val bColor = palette.accent.copy(alpha = 0.28f)
            val stroke = Stroke(width = 2.2f)
            drawPath(Path().apply { moveTo(pad, pad + bLen); lineTo(pad, pad); lineTo(pad + bLen, pad) }, bColor, style = stroke)
            drawPath(Path().apply { moveTo(size.width - pad - bLen, pad); lineTo(size.width - pad, pad); lineTo(size.width - pad, pad + bLen) }, bColor, style = stroke)
        }
    }
}
