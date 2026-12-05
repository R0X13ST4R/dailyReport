package com.dailyreport.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
private fun AxisLabels(start: String, middle: String, end: String) {
    Row(
        Modifier.fillMaxWidth().padding(top = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(start, color = Palette.Muted, fontSize = 11.sp)
        Text(middle, color = Palette.Muted, fontSize = 11.sp)
        Text(end, color = Palette.Muted, fontSize = 11.sp)
    }
}

/**
 * A sea-temperature anomaly line. The warm band (above +0.5) is El Nino territory and the cool
 * band (below -0.5) is La Nina territory.
 */
@Composable
fun AnomalyLineChart(
    values: List<Double>,
    lineColor: Color,
    startLabel: String,
    endLabel: String,
    modifier: Modifier = Modifier,
    height: Dp = 140.dp,
    strokeWidth: Dp = 2.5.dp,
) {
    if (values.size < 2) return
    val top = maxOf(2.5, values.max() + 0.3)
    val bottom = minOf(-2.5, values.min() - 0.3)

    Column(modifier) {
        Canvas(Modifier.fillMaxWidth().height(height)) {
            fun y(value: Double) = (size.height * (top - value) / (top - bottom)).toFloat()
            fun x(index: Int) = size.width * index / (values.size - 1)

            drawRect(
                color = Palette.Warm.copy(alpha = 0.13f),
                topLeft = Offset.Zero,
                size = Size(size.width, y(0.5)),
            )
            drawRect(
                color = Palette.Cool.copy(alpha = 0.13f),
                topLeft = Offset(0f, y(-0.5)),
                size = Size(size.width, size.height - y(-0.5)),
            )
            drawLine(
                color = Palette.Muted.copy(alpha = 0.6f),
                start = Offset(0f, y(0.0)),
                end = Offset(size.width, y(0.0)),
                strokeWidth = 1.dp.toPx(),
            )

            val path = Path()
            values.forEachIndexed { i, value ->
                if (i == 0) path.moveTo(x(i), y(value)) else path.lineTo(x(i), y(value))
            }
            drawPath(
                path = path,
                color = lineColor,
                style = Stroke(width = strokeWidth.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
            )
            drawCircle(color = lineColor, radius = 4.dp.toPx(), center = Offset(x(values.lastIndex), y(values.last())))
        }
        AxisLabels(startLabel, "El Nino above +0.5 · La Nina below −0.5", endLabel)
    }
}

/** Bars that only go up from the baseline, such as daily rainfall. */
@Composable
fun BarChart(
    values: List<Double>,
    color: Color,
    startLabel: String,
    middleLabel: String,
    endLabel: String,
    modifier: Modifier = Modifier,
    height: Dp = 90.dp,
    minimumTop: Double = 5.0,
) {
    if (values.isEmpty()) return
    val top = maxOf(minimumTop, values.max())
    Column(modifier) {
        Canvas(Modifier.fillMaxWidth().height(height)) {
            val slot = size.width / values.size
            val barWidth = slot * 0.7f
            values.forEachIndexed { i, value ->
                val barHeight = maxOf(2.dp.toPx(), (size.height * value / top).toFloat())
                drawRoundRect(
                    color = if (value > 0) color else color.copy(alpha = 0.25f),
                    topLeft = Offset(i * slot + (slot - barWidth) / 2, size.height - barHeight),
                    size = Size(barWidth, barHeight),
                    cornerRadius = CornerRadius(2.dp.toPx()),
                )
            }
        }
        AxisLabels(startLabel, middleLabel, endLabel)
    }
}

/** Bars above and below a zero line, coloured by sign, such as the monthly SOI. */
@Composable
fun SignedBarChart(
    values: List<Double>,
    positive: Color,
    negative: Color,
    startLabel: String,
    middleLabel: String,
    endLabel: String,
    modifier: Modifier = Modifier,
    height: Dp = 110.dp,
) {
    if (values.isEmpty()) return
    val reach = maxOf(1.5, values.maxOf { kotlin.math.abs(it) })
    Column(modifier) {
        Canvas(Modifier.fillMaxWidth().height(height)) {
            val slot = size.width / values.size
            val barWidth = slot * 0.7f
            val zero = size.height / 2
            values.forEachIndexed { i, value ->
                val length = (zero * kotlin.math.abs(value) / reach).toFloat()
                drawRect(
                    color = if (value >= 0) positive else negative,
                    topLeft = Offset(i * slot + (slot - barWidth) / 2, if (value >= 0) zero - length else zero),
                    size = Size(barWidth, maxOf(1f, length)),
                )
            }
            drawLine(
                color = Palette.Muted.copy(alpha = 0.6f),
                start = Offset(0f, zero),
                end = Offset(size.width, zero),
                strokeWidth = 1.dp.toPx(),
            )
        }
        AxisLabels(startLabel, middleLabel, endLabel)
    }
}
