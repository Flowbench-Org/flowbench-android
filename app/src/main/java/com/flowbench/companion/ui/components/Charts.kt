package com.flowbench.companion.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlin.math.max

data class ChartSeries(
    val label: String,
    val color: Color,
    val values: List<Double>,
    val latestText: String,
)

@Composable
fun MetricLineChart(
    seriesList: List<ChartSeries>,
    fixedMaxY: Double? = null,
    yLabelFormatter: (Double) -> String = { String.format("%.0f", it) },
    emptyText: String,
    modifier: Modifier = Modifier,
) {
    val gridColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
    val labelColor = MaterialTheme.colorScheme.onSurfaceVariant

    val maxCount = seriesList.maxOfOrNull { it.values.size } ?: 0
    val dataMax = seriesList.flatMap { it.values }.maxOrNull() ?: 0.0
    val topY = when {
        fixedMaxY != null -> fixedMaxY
        dataMax <= 1.0 -> 10.0
        else -> dataMax * 1.18
    }

    Column(modifier = modifier.fillMaxWidth()) {
        // Legend row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            seriesList.forEach { s ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(9.dp)
                            .background(s.color, CircleShape)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = s.label,
                        style = MaterialTheme.typography.labelMedium,
                        color = labelColor,
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = s.latestText,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = s.color,
                    )
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        if (maxCount < 2) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(150.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = emptyText,
                    style = MaterialTheme.typography.bodySmall,
                    color = labelColor,
                )
            }
            return
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(164.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Left Y-axis ticks
            Column(
                modifier = Modifier
                    .height(164.dp)
                    .padding(end = 6.dp),
                verticalArrangement = Arrangement.SpaceBetween,
                horizontalAlignment = Alignment.End,
            ) {
                Text(yLabelFormatter(topY), style = MaterialTheme.typography.labelSmall, color = labelColor)
                Text(yLabelFormatter(topY * 0.5), style = MaterialTheme.typography.labelSmall, color = labelColor)
                Text(yLabelFormatter(0.0), style = MaterialTheme.typography.labelSmall, color = labelColor)
            }

            Canvas(
                modifier = Modifier
                    .weight(1f)
                    .height(164.dp)
            ) {
                val w = size.width
                val h = size.height
                val topPad = 6.dp.toPx()
                val bottomPad = 6.dp.toPx()
                val plotH = (h - topPad - bottomPad).coerceAtLeast(1f)

                val dash = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f)
                for (i in 0..2) {
                    val y = topPad + plotH * (i / 2f)
                    drawLine(
                        color = gridColor,
                        start = Offset(0f, y),
                        end = Offset(w, y),
                        strokeWidth = 1.dp.toPx(),
                        pathEffect = if (i == 2) null else dash,
                    )
                }

                seriesList.forEach { series ->
                    val pts = series.values
                    if (pts.size < 2) return@forEach
                    val stepX = w / max(1, pts.size - 1)
                    val linePath = Path()
                    val fillPath = Path()

                    pts.forEachIndexed { idx, rawVal ->
                        val clamped = rawVal.coerceIn(0.0, topY)
                        val x = idx * stepX
                        val y = topPad + plotH * (1f - (clamped / topY).toFloat())
                        if (idx == 0) {
                            linePath.moveTo(x, y)
                            fillPath.moveTo(x, topPad + plotH)
                            fillPath.lineTo(x, y)
                        } else {
                            linePath.lineTo(x, y)
                            fillPath.lineTo(x, y)
                        }
                    }
                    fillPath.lineTo((pts.size - 1) * stepX, topPad + plotH)
                    fillPath.close()

                    drawPath(
                        path = fillPath,
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                series.color.copy(alpha = 0.22f),
                                series.color.copy(alpha = 0.01f),
                            ),
                            startY = topPad,
                            endY = topPad + plotH,
                        ),
                    )
                    drawPath(
                        path = linePath,
                        color = series.color,
                        style = Stroke(
                            width = 2.2.dp.toPx(),
                            cap = StrokeCap.Round,
                            join = StrokeJoin.Round,
                        ),
                    )
                }
            }
        }
    }
}
