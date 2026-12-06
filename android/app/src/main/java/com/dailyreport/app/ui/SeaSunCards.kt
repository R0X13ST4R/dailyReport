package com.dailyreport.app.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dailyreport.app.data.Format
import com.dailyreport.app.data.Live
import com.dailyreport.app.data.Orrery
import com.dailyreport.app.data.Weather
import kotlinx.coroutines.delay
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

// The "Sea off Bowen" and "Sun" cards of the Weather tab, drawn as small live scenes.

private val BOWEN_ZONE: ZoneId = ZoneId.of("Australia/Brisbane")

/** A small raised tile holding one figure and a word about it. */
@Composable
private fun Tile(label: String, value: String, note: String, modifier: Modifier = Modifier, extra: (@Composable () -> Unit)? = null) {
    Row(
        modifier.clip(RoundedCornerShape(14.dp)).background(Palette.CardRaised).padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(label, color = Palette.Muted, fontSize = 11.sp, maxLines = 1)
            Text(value, color = Palette.Text, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
            if (note.isNotEmpty()) Text(note, color = Palette.Muted, fontSize = 11.sp, maxLines = 1)
        }
        if (extra != null) extra()
    }
}

// ---------- Sea ----------

/** The everyday name for a sea with waves this high (the Douglas sea scale). */
private fun seaState(metres: Double): String = when {
    metres < 0.1 -> "Glassy calm"
    metres < 0.5 -> "Smooth seas"
    metres < 1.25 -> "Slight seas"
    metres < 2.5 -> "Moderate seas"
    metres < 4.0 -> "Rough seas"
    else -> "Very rough seas"
}

private val COMPASS_POINTS = listOf("N", "NNE", "NE", "ENE", "E", "ESE", "SE", "SSE", "S", "SSW", "SW", "WSW", "W", "WNW", "NW", "NNW")

@Composable
internal fun SeaCard(weather: Weather) {
    val sea = weather.sea ?: return
    val height = sea.waveHeightM
    val temp = sea.temp
    val isDay = weather.current.isDay
    val motion = rememberInfiniteTransition(label = "sea")
    val phase by motion.animateFloat(0f, 1f, infiniteRepeatable(tween(7000, easing = LinearEasing)), label = "wave")
    val roughness = ((height ?: 0.5) / 2.0).toFloat().coerceIn(0.18f, 1f)
    val warm = (temp ?: 26.0) >= 27.0

    Card(title = "Sea off Bowen") {
        Box(Modifier.fillMaxWidth().height(190.dp).clip(RoundedCornerShape(16.dp))) {
            Canvas(Modifier.fillMaxSize()) {
                val horizon = size.height * 0.46f
                // Sky, with the sun by day or stars by night.
                drawRect(
                    Brush.verticalGradient(
                        if (isDay) listOf(Color(0xFF5AA9EE), Color(0xFFCFE9FB)) else listOf(Color(0xFF060C1A), Color(0xFF1A2C4F)),
                        endY = horizon,
                    ),
                    size = Size(size.width, horizon + 2f),
                )
                if (isDay) {
                    val sun = Offset(size.width * 0.82f, size.height * 0.18f)
                    drawCircle(Brush.radialGradient(listOf(Color(0xCCFFF3C4), Color.Transparent), center = sun, radius = 46.dp.toPx()), 46.dp.toPx(), sun)
                    drawCircle(Color(0xFFFFF1B8), 13.dp.toPx(), sun)
                } else {
                    val random = Random(5)
                    repeat(40) {
                        drawCircle(
                            Color.White.copy(alpha = 0.3f + 0.6f * random.nextFloat()),
                            (0.6f + random.nextFloat()).dp.toPx() * 0.7f,
                            Offset(random.nextFloat() * size.width, random.nextFloat() * horizon * 0.9f),
                        )
                    }
                }

                // Four bands of water, nearer ones lighter. Rougher seas make taller waves.
                val colours = if (warm) {
                    listOf(Color(0xFF17638F), Color(0xFF1C82AA), Color(0xFF26A0BD), Color(0xFF55C4D2))
                } else {
                    listOf(Color(0xFF1B4F8A), Color(0xFF2468AD), Color(0xFF2F7FD6), Color(0xFF5AA3EA))
                }
                fun surface(layer: Int, x: Float): Float {
                    val base = horizon + (size.height - horizon) * (0.06f + layer * 0.24f)
                    val amplitude = (size.height - horizon) * 0.13f * roughness * (0.7f + layer * 0.2f)
                    val along = x / size.width * (1.4f + layer * 0.5f) + phase * (if (layer % 2 == 0) 1 else -1) + layer * 0.31f
                    return base + sin(2 * PI * along).toFloat() * amplitude
                }
                for (layer in 0 until 4) {
                    val path = Path()
                    path.moveTo(0f, size.height)
                    var x = 0f
                    while (x <= size.width + 6f) {
                        path.lineTo(x, surface(layer, x))
                        x += 6f
                    }
                    path.lineTo(size.width, size.height)
                    path.close()
                    drawPath(path, colours[layer])

                    // A little sailing boat rides the second band and leans with the swell.
                    if (layer == 1) {
                        val bx = size.width * 0.64f
                        val by = surface(1, bx)
                        val slope = (surface(1, bx + 8f) - surface(1, bx - 8f)) / 16f
                        val u = 8.dp.toPx()
                        rotate((atan(slope) * 180 / PI).toFloat(), pivot = Offset(bx, by)) {
                            val hull = Path()
                            hull.moveTo(bx - 1.7f * u, by - 0.35f * u)
                            hull.lineTo(bx + 1.7f * u, by - 0.35f * u)
                            hull.lineTo(bx + 1.1f * u, by + 0.35f * u)
                            hull.lineTo(bx - 1.1f * u, by + 0.35f * u)
                            hull.close()
                            drawLine(Color(0xFFE8ECF1), Offset(bx, by - 0.35f * u), Offset(bx, by - 2.9f * u), strokeWidth = 1.5.dp.toPx())
                            val sail = Path()
                            sail.moveTo(bx + 0.15f * u, by - 2.8f * u)
                            sail.lineTo(bx + 0.15f * u, by - 0.6f * u)
                            sail.lineTo(bx + 1.5f * u, by - 0.6f * u)
                            sail.close()
                            drawPath(sail, Color.White)
                            val jib = Path()
                            jib.moveTo(bx - 0.15f * u, by - 2.4f * u)
                            jib.lineTo(bx - 0.15f * u, by - 0.6f * u)
                            jib.lineTo(bx - 1.1f * u, by - 0.6f * u)
                            jib.close()
                            drawPath(jib, Color(0xFFFFC857))
                            drawPath(hull, Color(0xFFF2F4F7))
                        }
                    }
                }
            }
            Column(Modifier.align(Alignment.TopStart).padding(14.dp)) {
                Text(
                    temp?.let { String.format(Locale.US, "%.1f°", it) } ?: "–",
                    color = Color.White,
                    fontSize = 40.sp,
                    fontWeight = FontWeight.Light,
                )
                Text("water temperature", color = Color.White.copy(alpha = 0.85f), fontSize = 12.sp)
            }
            if (height != null) {
                Text(
                    seaState(height),
                    color = Color.White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(12.dp)
                        .clip(RoundedCornerShape(50))
                        .background(Color(0x99000000))
                        .padding(horizontal = 12.dp, vertical = 5.dp),
                )
            }
        }

        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Tile("Waves", height?.let { String.format(Locale.US, "%.1f m", it) } ?: "–", height?.let { if (it < 0.5) "ankle to knee" else if (it < 1.25) "knee to chest" else "overhead" } ?: "", Modifier.weight(1f))
            val period = sea.wavePeriodS
            Tile("Between waves", period?.let { "${it.roundToInt()} s" } ?: "–", period?.let { if (it < 6) "short chop" else if (it < 10) "wind swell" else "long swell" } ?: "", Modifier.weight(1f))
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val bearing = COMPASS_POINTS.indexOf(sea.waveDir).takeIf { it >= 0 }?.let { it * 22.5f }
            Tile("Waves from", sea.waveDir ?: "–", "", Modifier.weight(1f)) {
                if (bearing != null) {
                    Canvas(Modifier.size(40.dp)) {
                        val centre = Offset(size.width / 2, size.height / 2)
                        val reach = size.width / 2 - 2.dp.toPx()
                        drawCircle(Palette.Muted.copy(alpha = 0.5f), reach, centre, style = Stroke(1.5.dp.toPx()))
                        // North tick, then an arrow from the rim where the waves come from towards the middle.
                        drawLine(Palette.Muted, Offset(centre.x, centre.y - reach), Offset(centre.x, centre.y - reach + 5.dp.toPx()), strokeWidth = 2.dp.toPx())
                        rotate(bearing, pivot = centre) {
                            val tip = Offset(centre.x, centre.y + reach * 0.35f)
                            drawLine(Palette.Accent, Offset(centre.x, centre.y - reach * 0.85f), tip, strokeWidth = 2.5.dp.toPx(), cap = StrokeCap.Round)
                            val head = Path()
                            head.moveTo(tip.x, tip.y + 4.dp.toPx())
                            head.lineTo(tip.x - 5.dp.toPx(), tip.y - 4.dp.toPx())
                            head.lineTo(tip.x + 5.dp.toPx(), tip.y - 4.dp.toPx())
                            head.close()
                            drawPath(head, Palette.Accent)
                        }
                    }
                }
            }
            Tile("For a swim", temp?.let { if (it >= 28) "Bath-warm" else if (it >= 24) "Comfortable" else if (it >= 21) "Fresh" else "Cold" } ?: "–", "", Modifier.weight(1f))
        }

        if (temp != null) {
            Spacer(Modifier.height(14.dp))
            // A scale from 20 to 32 degrees, with the cyclone threshold marked.
            Canvas(Modifier.fillMaxWidth().height(26.dp)) {
                val barTop = 8.dp.toPx()
                val barHeight = 10.dp.toPx()
                fun x(degrees: Double): Float = (size.width * ((degrees - 20.0) / 12.0).coerceIn(0.0, 1.0)).toFloat()
                drawRoundRect(
                    Brush.horizontalGradient(listOf(Color(0xFF2F7FD6), Color(0xFF26B5B0), Color(0xFFFFC857), Color(0xFFFF7A4C))),
                    topLeft = Offset(0f, barTop),
                    size = Size(size.width, barHeight),
                    cornerRadius = CornerRadius(barHeight / 2),
                )
                val line = x(26.5)
                drawLine(Color.White, Offset(line, barTop - 5.dp.toPx()), Offset(line, barTop + barHeight + 5.dp.toPx()), strokeWidth = 2.dp.toPx())
                val mark = Offset(x(temp), barTop + barHeight / 2)
                drawCircle(Palette.Background, 9.dp.toPx(), mark)
                drawCircle(Color.White, 6.5.dp.toPx(), mark)
            }
            Row(Modifier.fillMaxWidth()) {
                Text("20°", color = Palette.Muted, fontSize = 10.sp, modifier = Modifier.weight(1f))
                Text("26.5° cyclone line", color = Palette.Muted, fontSize = 10.sp)
                Spacer(Modifier.weight(0.75f))
                Text("32°", color = Palette.Muted, fontSize = 10.sp)
            }
            val gap = temp - 26.5
            Caption(
                String.format(Locale.US, "The water is %.1f° %s the 26.5° that can feed a tropical cyclone.", abs(gap), if (gap >= 0) "above" else "below") +
                    if (LocalDate.now(BOWEN_ZONE).monthValue.let { it >= 11 || it <= 5 }) " It is marine stinger season (November to May): a stinger suit is wise." else ""
            )
        }
    }
}

// ---------- Sun ----------

private fun minutesOf(clock: String): Int? {
    val parts = clock.split(":")
    val hour = parts.getOrNull(0)?.toIntOrNull() ?: return null
    val minute = parts.getOrNull(1)?.toIntOrNull() ?: return null
    return hour * 60 + minute
}

private fun clockOf(minutes: Int): String = Format.clock(String.format(Locale.US, "%02d:%02d", (minutes / 60) % 24, minutes % 60))

private fun span(minutes: Int): String = if (minutes < 60) "$minutes min" else "${minutes / 60} h ${minutes % 60} min"

/** How high the Sun is from Bowen at a time of day today, and its compass bearing. */
private fun sunFromBowen(minutesOfDay: Int): DoubleArray {
    val moment = LocalDate.now(BOWEN_ZONE).atStartOfDay(BOWEN_ZONE).plusMinutes(minutesOfDay.toLong()).toInstant().toEpochMilli()
    val jd = Orrery.julianDay(moment)
    return Orrery.sky(doubleArrayOf(0.0, 0.0, 0.0), Orrery.position(Orrery.EARTH, jd), Live.BOWEN_LAT, Live.BOWEN_LON, jd)
}

@Composable
internal fun SunCard(weather: Weather?) {
    val today = weather?.daily?.firstOrNull() ?: return
    val rise = minutesOf(today.sunrise) ?: return
    val set = minutesOf(today.sunset) ?: return
    if (set <= rise) return
    // The current minute in Bowen, refreshed while the card is on screen.
    val now by produceState(LocalTime.now(BOWEN_ZONE).let { it.hour * 60 + it.minute }) {
        while (true) {
            delay(30_000)
            value = LocalTime.now(BOWEN_ZONE).let { it.hour * 60 + it.minute }
        }
    }
    val dayLength = set - rise
    val nightLength = 1440 - dayLength
    val up = now in rise until set
    val dayPart = (now - rise).toFloat() / dayLength
    val nightPart = (if (now >= set) now - set else now + 1440 - set).toFloat() / nightLength
    val noon = (rise + set) / 2
    val tomorrow = weather?.daily?.getOrNull(1)
    val nextRise = tomorrow?.let { minutesOf(it.sunrise) } ?: rise

    // How close to sunrise or sunset it is, for the colour of the sky: 1 at the moment, 0 an hour away.
    val nearEdge = 1f - (minOf(abs(now - rise), abs(now - set)) / 55f).coerceIn(0f, 1f)
    val sky = sunFromBowen(now)

    Card(title = "Sun") {
        Box(Modifier.fillMaxWidth().height(230.dp).clip(RoundedCornerShape(16.dp))) {
            Canvas(Modifier.fillMaxSize()) {
                val horizon = size.height * 0.76f
                val pad = size.width * 0.09f
                val lift = size.height * 0.40f
                val top = lerp(if (up) Color(0xFF2F7FD6) else Color(0xFF050A16), Color(0xFF3A2F6B), nearEdge)
                val low = lerp(if (up) Color(0xFFA9D6F7) else Color(0xFF14213F), Color(0xFFFF8A4C), nearEdge)
                drawRect(Brush.verticalGradient(listOf(top, low), endY = horizon), size = Size(size.width, horizon))
                // The ground below the horizon.
                drawRect(Brush.verticalGradient(listOf(Color(0xFF10192B), Color(0xFF0B0F17)), startY = horizon), topLeft = Offset(0f, horizon), size = Size(size.width, size.height - horizon))

                if (!up) {
                    val random = Random(9)
                    repeat(45) {
                        drawCircle(
                            Color.White.copy(alpha = (0.25f + 0.6f * random.nextFloat()) * (1f - nearEdge * 0.7f)),
                            (0.6f + random.nextFloat()).dp.toPx() * 0.7f,
                            Offset(random.nextFloat() * size.width, random.nextFloat() * horizon * 0.92f),
                        )
                    }
                }

                fun onArc(part: Float): Offset = Offset(pad + part * (size.width - 2 * pad), horizon - sin(PI * part).toFloat() * lift)
                // The first and last hour of daylight, when the light is golden.
                val golden = (60f / dayLength).coerceAtMost(0.5f)
                for (band in listOf(0f to golden, 1f - golden to 1f)) {
                    // A warm glow rising from the horizon, strongest at the ground.
                    val glowTop = horizon - lift * 0.9f
                    drawRect(
                        Brush.verticalGradient(listOf(Color.Transparent, Color(0xFFFFC857).copy(alpha = 0.38f)), startY = glowTop, endY = horizon),
                        topLeft = Offset(onArc(band.first).x, glowTop),
                        size = Size(onArc(band.second).x - onArc(band.first).x, horizon - glowTop),
                    )
                }
                // The whole day's path dashed, then the part already travelled in solid gold.
                val whole = Path()
                val done = Path()
                for (step in 0..60) {
                    val part = step / 60f
                    val point = onArc(part)
                    if (step == 0) whole.moveTo(point.x, point.y) else whole.lineTo(point.x, point.y)
                    if (up && part <= dayPart) {
                        if (step == 0) done.moveTo(point.x, point.y) else done.lineTo(point.x, point.y)
                    }
                }
                drawPath(whole, Color.White.copy(alpha = 0.45f), style = Stroke(2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 6.dp.toPx()))))
                drawLine(Color.White.copy(alpha = 0.35f), Offset(0f, horizon), Offset(size.width, horizon), strokeWidth = 1.5.dp.toPx())

                if (up) {
                    val sun = onArc(dayPart.coerceIn(0f, 1f))
                    done.lineTo(sun.x, sun.y)
                    drawPath(done, Color(0xFFFFC857), style = Stroke(4.dp.toPx(), cap = StrokeCap.Round))
                    drawCircle(Brush.radialGradient(listOf(Color(0xDDFFE08A), Color.Transparent), center = sun, radius = 38.dp.toPx()), 38.dp.toPx(), sun)
                    drawCircle(Color(0xFFFFF1B8), 12.dp.toPx(), sun)
                } else {
                    // At night the Sun is drawn under the horizon, on its way back to the east.
                    val part = nightPart.coerceIn(0f, 1f)
                    val sun = Offset(size.width - pad - part * (size.width - 2 * pad), horizon + sin(PI * part).toFloat() * (size.height - horizon) * 0.62f)
                    drawCircle(Color(0xFFFFC857).copy(alpha = 0.35f), 9.dp.toPx(), sun)
                }
                drawCircle(Color.White, 3.5.dp.toPx(), onArc(0f))
                drawCircle(Color.White, 3.5.dp.toPx(), onArc(1f))
            }
            Column(Modifier.align(Alignment.TopStart).padding(14.dp)) {
                Text(
                    if (up) "Sets in ${span(set - now)}" else "Rises in ${span(if (now >= set) 1440 - now + nextRise else rise - now)}",
                    color = Color.White,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    if (sky[0] > 0) "${sky[0].roundToInt()}° up in the ${Live.compass(sky[1])}" else "below the horizon",
                    color = Color.White.copy(alpha = 0.85f),
                    fontSize = 12.sp,
                )
            }
            Row(Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)) {
                Text("🌅 ${Format.clock(today.sunrise)}", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                Text("${Format.clock(today.sunset)} 🌇", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            }
        }

        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Tile("Daylight", span(dayLength), if (up) "${(dayPart * 100).roundToInt()}% gone" else "", Modifier.weight(1f))
            Tile("Highest at", clockOf(noon), "${sunFromBowen(noon)[0].roundToInt()}° up", Modifier.weight(1f))
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Tile("Golden hour", clockOf(set - 60), "evening, until sunset", Modifier.weight(1f))
            val change = tomorrow?.let { day ->
                val r = minutesOf(day.sunrise)
                val s = minutesOf(day.sunset)
                if (r != null && s != null) (s - r) - dayLength else null
            }
            Tile(
                "Tomorrow",
                when {
                    change == null -> "–"
                    change == 0 -> "Same length"
                    else -> "${abs(change)} min ${if (change > 0) "longer" else "shorter"}"
                },
                tomorrow?.let { "sunrise ${Format.clock(it.sunrise)}" } ?: "",
                Modifier.weight(1f),
            )
        }
        Caption("The warm glow at each end marks the golden hours after sunrise and before sunset, when the light is soft.")
    }
}
