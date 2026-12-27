package com.meetpatel.jarvis.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.meetpatel.jarvis.ui.theme.JarvisThemeAccess

@Composable
fun SparklineChart(
    values: List<Float>,
    color: Color,
    modifier: Modifier = Modifier
) {
    val palette = JarvisThemeAccess.colors
    Canvas(modifier = modifier.fillMaxWidth().height(92.dp)) {
        val w = size.width
        val h = size.height
        // Reference grid lines
        listOf(0.25f, 0.5f, 0.75f).forEach { frac ->
            drawLine(
                color = palette.glassBorder,
                start = Offset(0f, h * frac),
                end = Offset(w, h * frac),
                strokeWidth = 1f
            )
        }
        if (values.size < 2) return@Canvas
        val maxV = (values.maxOrNull() ?: 1f).coerceAtLeast(1f)
        val minV = (values.minOrNull() ?: 0f).coerceAtLeast(0f)
        val range = (maxV - minV).coerceAtLeast(1f)

        val stepX = w / (values.size - 1)
        val linePath = Path()
        val fillPath = Path()

        values.forEachIndexed { i, v ->
            val x = i * stepX
            val norm = (v - minV) / range
            val y = h - 10f - (norm * (h - 20f))
            if (i == 0) {
                linePath.moveTo(x, y)
                fillPath.moveTo(x, h)
                fillPath.lineTo(x, y)
            } else {
                linePath.lineTo(x, y)
                fillPath.lineTo(x, y)
            }
            drawCircle(color, radius = 4f, center = Offset(x, y))
        }
        fillPath.lineTo(w, h)
        fillPath.close()

        drawPath(
            path = fillPath,
            brush = Brush.verticalGradient(listOf(color.copy(alpha = 0.30f), Color.Transparent))
        )
        drawPath(
            path = linePath,
            color = color,
            style = Stroke(width = 3f, cap = StrokeCap.Round)
        )
    }
}

@Composable
fun CategoryBarChart(
    items: List<Pair<String, Double>>,
    accent: Color,
    modifier: Modifier = Modifier
) {
    val palette = JarvisThemeAccess.colors
    val maxVal = (items.maxOfOrNull { it.second } ?: 1.0).coerceAtLeast(1.0)
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items.forEach { (label, amount) ->
            val fraction = (amount / maxVal).toFloat().coerceIn(0.04f, 1f)
            Column {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(label, style = MaterialTheme.typography.bodySmall, color = palette.textPrimary)
                    Text("₹${amount.toInt()}", style = MaterialTheme.typography.labelMedium, color = accent)
                }
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .padding(top = 2.dp)
                ) {
                    drawRoundRect(
                        color = palette.glassBorder,
                        size = size,
                        cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                    )
                    drawRoundRect(
                        color = accent,
                        size = Size(size.width * fraction, size.height),
                        cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                    )
                }
            }
        }
    }
}
