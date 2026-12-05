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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dailyreport.app.data.EnsoPoint

/**
 * Nino 3.4 anomaly over time. The warm band (above +0.5) is El Nino territory and the cool
 * band (below -0.5) is La Nina territory; the line is coloured by where the latest value sits.
 */
@Composable
fun EnsoChart(history: List<EnsoPoint>, lineColor: Color, modifier: Modifier = Modifier) {
    if (history.size < 2) return
    val values = history.map { it.anom }
    val top = maxOf(2.5, values.max() + 0.3)
    val bottom = minOf(-2.5, values.min() - 0.3)

    Column(modifier) {
        Canvas(Modifier.fillMaxWidth().height(140.dp)) {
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
                style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
            )
            drawCircle(color = lineColor, radius = 4.dp.toPx(), center = Offset(x(values.lastIndex), y(values.last())))
        }

        val firstYear = history.first().date.take(4)
        val lastYear = history.last().date.take(4)
        Row(
            Modifier.fillMaxWidth().padding(top = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(firstYear, color = Palette.Muted, fontSize = 11.sp)
            Text("El Nino above +0.5 · La Nina below −0.5", color = Palette.Muted, fontSize = 11.sp)
            Text(lastYear, color = Palette.Muted, fontSize = 11.sp)
        }
    }
}
