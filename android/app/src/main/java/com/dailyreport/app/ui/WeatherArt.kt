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

private val CLOUDY = setOf("partly", "cloud", "fog", "drizzle", "rain", "showers", "storm")
private val WET = setOf("drizzle", "rain", "showers", "storm")

private fun skyColors(icon: String, isDay: Boolean): List<Color> = when {
    icon == "storm" -> listOf(Color(0xFF232842), Color(0xFF4A4F70))
    icon in WET && isDay -> listOf(Color(0xFF3F5268), Color(0xFF7388A0))
    icon in WET -> listOf(Color(0xFF161C2B), Color(0xFF39445A))
    (icon == "cloud" || icon == "fog") && isDay -> listOf(Color(0xFF58789A), Color(0xFFA3B8CB))
    icon == "cloud" || icon == "fog" -> listOf(Color(0xFF141A2B), Color(0xFF3A4358))
    isDay -> listOf(Color(0xFF1E7FE0), Color(0xFF7CC6F7))
    else -> listOf(Color(0xFF080C26), Color(0xFF2A2F6E))
}

private fun DrawScope.cloud(x: Float, y: Float, scale: Float, color: Color) {
    val u = 18.dp.toPx() * scale
    drawCircle(color, u * 1.0f, Offset(x, y))
    drawCircle(color, u * 1.35f, Offset(x + u * 1.3f, y - u * 0.55f))
    drawCircle(color, u * 1.05f, Offset(x + u * 2.7f, y - u * 0.05f))
    drawRoundRect(
        color = color,
        topLeft = Offset(x - u, y),
        size = Size(u * 4.7f, u * 1.0f),
        cornerRadius = androidx.compose.ui.geometry.CornerRadius(u * 0.5f),
    )
}

/**
 * The top of the weather tab: a sky that matches the conditions and time of day, with a turning
 * sun or tonight's moon, drifting clouds and falling rain, and the current reading over it.
 */
@Composable
internal fun SkyHero(weather: Weather, moonFraction: Double?, onClick: (() -> Unit)? = null) {
    val now = weather.current
    val today = weather.daily.firstOrNull()
    val transition = rememberInfiniteTransition(label = "sky")
    val fast by transition.animateFloat(0f, 1f, infiniteRepeatable(tween(1400, easing = LinearEasing)), label = "rain")
    val slow by transition.animateFloat(0f, 1f, infiniteRepeatable(tween(60000, easing = LinearEasing)), label = "drift")
    val pulse by transition.animateFloat(0.85f, 1f, infiniteRepeatable(tween(2600), RepeatMode.Reverse), label = "glow")
    val context = LocalContext.current
    val moon = remember(moonFraction) {
        moonFraction?.let { Art.moon(it, 260, texture = Art.moonTexture(context)).asImageBitmap() }
    }

    Box(
        Modifier
            .fillMaxWidth()
            .height(230.dp)
            .clip(RoundedCornerShape(28.dp))
            .background(Brush.verticalGradient(skyColors(now.icon, now.isDay)))
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val body = Offset(w * 0.80f, h * 0.30f)

            if (!now.isDay) {
                // Stars sit at fixed pseudo-random spots and twinkle out of step with each other.
                for (i in 0 until 40) {
                    val sx = (i * 73 % 100) / 100f * w
                    val sy = (i * 37 % 60) / 100f * h
                    val twinkle = 0.35f + 0.65f * ((sin(2 * PI * (slow * 20 + i * 0.13)).toFloat() + 1) / 2)
                    drawCircle(Color.White.copy(alpha = twinkle * 0.8f), (1 + i % 3) * 0.6.dp.toPx(), Offset(sx, sy))
                }
            }
            if (now.icon == "clear" || now.icon == "partly") {
                if (now.isDay) {
                    val radius = 30.dp.toPx()
                    drawCircle(Color(0x33FFE08A), radius * 2.1f * pulse, body)
                    drawCircle(Color(0x55FFE08A), radius * 1.5f * pulse, body)
                    rotate(slow * 360f * 3, body) {
                        for (i in 0 until 12) {
                            val angle = 2 * PI * i / 12
                            val from = Offset(body.x + cos(angle).toFloat() * radius * 1.25f, body.y + sin(angle).toFloat() * radius * 1.25f)
                            val to = Offset(body.x + cos(angle).toFloat() * radius * 1.6f, body.y + sin(angle).toFloat() * radius * 1.6f)
                            drawLine(Color(0xFFFFE08A), from, to, strokeWidth = 3.dp.toPx(), cap = StrokeCap.Round)
                        }
                    }
                    drawCircle(Color(0xFFFFD257), radius, body)
                } else if (moon != null) {
                    val side = 84.dp.toPx().toInt()
                    drawImage(
                        image = moon,
                        dstOffset = androidx.compose.ui.unit.IntOffset((body.x - side / 2).toInt(), (body.y - side / 2).toInt()),
                        dstSize = androidx.compose.ui.unit.IntSize(side, side),
                    )
                }
            }
            if (now.icon in CLOUDY) {
                val tint = if (now.isDay && now.icon !in WET) Color.White else Color(0xFFB8C2D0)
                val count = if (now.icon == "partly") 2 else 4
                for (i in 0 until count) {
                    // Each cloud drifts across and wraps round, at its own height, size and speed.
                    val span = w + 200.dp.toPx()
                    val cx = ((slow * (1 + i * 0.35f) + i * 0.29f) % 1f) * span - 120.dp.toPx()
                    val cy = h * (0.20f + 0.13f * (i % 3))
                    // Clouds fade out over the left of the card, where the temperature is written.
                    val clear = ((cx - w * 0.30f) / (w * 0.22f)).coerceIn(0f, 1f)
                    cloud(cx, cy, 0.8f + 0.25f * (i % 2), tint.copy(alpha = (0.55f + 0.1f * (i % 2)) * clear))
                }
            }
            if (now.icon in WET) {
                val drops = if (now.icon == "drizzle") 26 else 60
                val length = if (now.icon == "drizzle") 7.dp.toPx() else 14.dp.toPx()
                for (i in 0 until drops) {
                    val dx = (i * 61 % 100) / 100f * w
                    val dy = (((i * 29 % 100) / 100f + fast) % 1f) * h
                    drawLine(
                        Color.White.copy(alpha = 0.45f),
                        Offset(dx, dy),
                        Offset(dx - length * 0.25f, dy + length),
                        strokeWidth = 1.5.dp.toPx(),
                        cap = StrokeCap.Round,
                    )
                }
            }
            if (now.icon == "storm" && fast > 0.9f) {
                drawRect(Color.White.copy(alpha = 0.18f))
            }
        }
        Column(Modifier.align(Alignment.BottomStart).padding(20.dp)) {
            Text(weather.location, color = Color.White.copy(alpha = 0.85f), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            Text(Format.degrees(now.temp), color = Color.White, fontSize = 76.sp, fontWeight = FontWeight.Light)
            Text(now.text, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
            Text(
                "Feels like ${Format.degrees(now.feelsLike)}" +
                    (today?.let { " · High ${Format.degrees(it.max)} · Low ${Format.degrees(it.min)}" } ?: ""),
                color = Color.White.copy(alpha = 0.85f),
                fontSize = 14.sp,
            )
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
    drawArc(Palette.CardRaised, 135f, 270f, false, Offset(inset, inset), box, style = Stroke(stroke, cap = StrokeCap.Round))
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
        drawCircle(Palette.CardRaised, radius, centre, style = Stroke(3.dp.toPx()))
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

/** A strip of moving sea, rougher when the waves are higher. */
@Composable
internal fun WaveStrip(waveHeightM: Double?, modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "sea")
    val phase by transition.animateFloat(0f, 1f, infiniteRepeatable(tween(5000, easing = LinearEasing)), label = "wave")
    val roughness = ((waveHeightM ?: 0.5) / 2.0).toFloat().coerceIn(0.15f, 1f)
    Canvas(modifier.fillMaxWidth().height(64.dp).clip(RoundedCornerShape(14.dp)).background(Color(0xFF0F2A44))) {
        for (layer in 0 until 3) {
            val amplitude = size.height * 0.22f * roughness * (1f - layer * 0.2f)
            val base = size.height * (0.42f + layer * 0.17f)
            val path = Path().apply {
                moveTo(0f, size.height)
                var x = 0f
                while (x <= size.width + 8f) {
                    val angle = 2 * PI * (x / size.width * (1.5f + layer * 0.6f) + phase * (if (layer % 2 == 0) 1 else -1) + layer * 0.3f)
                    lineTo(x, base + sin(angle).toFloat() * amplitude)
                    x += 8f
                }
                lineTo(size.width, size.height)
                close()
            }
            drawPath(path, listOf(Color(0xFF2F7FD6), Color(0xFF3F97EA), Color(0xFF6DB8F7))[layer].copy(alpha = 0.75f))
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
    Picture(com.dailyreport.app.art.WeatherIcons.draw(icon, night, pixels), icon, modifier.size(size))
}
