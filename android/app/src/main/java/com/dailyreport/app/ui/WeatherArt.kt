package com.dailyreport.app.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dailyreport.app.art.Art
import com.dailyreport.app.data.Format
import com.dailyreport.app.data.Weather
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * The current reading, large and plain: temperature, conditions and today's range, with the
 * drawn weather symbol beside it. Nothing moves, so it costs nothing while scrolling.
 */
@Composable
internal fun SkyHero(weather: Weather, moonFraction: Double?, rule: Boolean = true, onClick: (() -> Unit)? = null) {
    val now = weather.current
    val today = weather.daily.firstOrNull()
    Card(onClick = onClick, rule = rule) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(weather.location + now.time.substringAfter('T', "").let { if (it.isEmpty()) "" else " · ${Format.clock(it)}" }, color = Palette.Muted, fontSize = 13.sp)
                Text(Format.degrees(now.temp), color = Palette.Text, fontSize = 76.sp, fontWeight = FontWeight.Normal)
                Text(now.text, color = LocalAccent.current, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            }
            WeatherIcon(now.icon, night = !now.isDay, size = 96.dp)
        }
        Row(Modifier.fillMaxWidth().padding(top = 14.dp)) {
            Stat("Feels like", Format.degrees(now.feelsLike), Modifier.weight(1f))
            Stat("High", Format.degrees(today?.max), Modifier.weight(1f))
            Stat("Low", Format.degrees(today?.min), Modifier.weight(1f))
        }
    }
}

// ---------- Dials ----------

@Composable
private fun Dial(label: String, value: String, note: String, modifier: Modifier, draw: DrawScope.() -> Unit) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(92.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize(), onDraw = draw)
            Text(value, color = Palette.Text, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        }
        Text(label, color = Palette.Text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 6.dp))
        Text(note, color = Palette.Muted, fontSize = 11.sp, maxLines = 1)
    }
}

private fun DrawScope.ring(fraction: Float, colors: List<Color>) {
    val stroke = 9.dp.toPx()
    val inset = stroke / 2
    val box = Size(size.width - stroke, size.height - stroke)
    drawArc(Palette.Track, 135f, 270f, false, Offset(inset, inset), box, style = Stroke(stroke, cap = StrokeCap.Round))
    if (fraction > 0f) {
        drawArc(
            brush = Brush.linearGradient(colors, Offset(0f, size.height), Offset(size.width, size.height)),
            startAngle = 135f,
            sweepAngle = 270f * fraction.coerceIn(0f, 1f),
            useCenter = false,
            topLeft = Offset(inset, inset),
            size = box,
            style = Stroke(stroke, cap = StrokeCap.Round),
        )
    }
}

/** A coloured UV gauge running from low (green) to extreme (purple). */
@Composable
internal fun UvDial(uv: Double?, label: String?, modifier: Modifier = Modifier) {
    Dial("UV index", uv?.toInt()?.toString() ?: "–", label ?: "", modifier) {
        ring(
            ((uv ?: 0.0) / 12.0).toFloat(),
            listOf(Color(0xFF7BD389), Color(0xFFFFD257), Color(0xFFFF8A4C), Color(0xFFFF5D5D), Color(0xFFB678FF)),
        )
    }
}

@Composable
internal fun HumidityDial(humidity: Double?, dewPoint: Double?, modifier: Modifier = Modifier) {
    Dial("Humidity", Format.percent(humidity), "dew point ${Format.degrees(dewPoint)}", modifier) {
        ring(((humidity ?: 0.0) / 100.0).toFloat(), listOf(Color(0xFF7CC6F7), Color(0xFF2F7FD6)))
    }
}

/** A compass with an arrow showing where the wind is blowing from. */
@Composable
internal fun WindDial(speed: Double?, degrees: Double?, direction: String, gust: Double?, modifier: Modifier = Modifier) {
    Dial("Wind $direction", speed?.toInt()?.toString() ?: "–", "km/h · gusts ${gust?.toInt() ?: "–"}", modifier) {
        val centre = Offset(size.width / 2, size.height / 2)
        val radius = size.minDimension / 2 - 2.dp.toPx()
        drawCircle(Palette.Track, radius, centre, style = Stroke(3.dp.toPx()))
        for (i in 0 until 8) {
            val angle = 2 * PI * i / 8
            val long = i % 2 == 0
            val inner = radius - (if (long) 7 else 4).dp.toPx()
            drawLine(
                Palette.Muted,
                Offset(centre.x + sin(angle).toFloat() * inner, centre.y - cos(angle).toFloat() * inner),
                Offset(centre.x + sin(angle).toFloat() * radius, centre.y - cos(angle).toFloat() * radius),
                strokeWidth = (if (long) 2 else 1).dp.toPx(),
            )
        }
        if (degrees != null) {
            // A wedge on the rim at the bearing the wind comes from, pointing inwards.
            rotate(degrees.toFloat(), centre) {
                val tip = Offset(centre.x, centre.y - radius + 16.dp.toPx())
                val arrow = Path().apply {
                    moveTo(tip.x, tip.y)
                    lineTo(tip.x - 7.dp.toPx(), centre.y - radius + 1.dp.toPx())
                    lineTo(tip.x + 7.dp.toPx(), centre.y - radius + 1.dp.toPx())
                    close()
                }
                drawPath(arrow, Palette.Accent)
            }
        }
    }
}

/** A drawn picture shown at a fixed size, for the moon, sun path and water glass. */
@Composable
internal fun Picture(bitmap: android.graphics.Bitmap, description: String, modifier: Modifier = Modifier) {
    Image(bitmap = remember(bitmap) { bitmap.asImageBitmap() }, contentDescription = description, modifier = modifier)
}

/** One of the app's drawn weather symbols. */
@Composable
internal fun WeatherIcon(icon: String, night: Boolean, size: androidx.compose.ui.unit.Dp, modifier: Modifier = Modifier) {
    val pixels = with(androidx.compose.ui.platform.LocalDensity.current) { size.roundToPx() }
    val picture = remember(icon, night, pixels) { com.dailyreport.app.art.WeatherIcons.draw(icon, night, pixels).asImageBitmap() }
    Image(bitmap = picture, contentDescription = icon, modifier = modifier.size(size))
}
