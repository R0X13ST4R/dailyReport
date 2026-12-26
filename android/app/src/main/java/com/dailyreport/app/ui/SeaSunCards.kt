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

// The "Sea off Bowen" and "Sun" cards of the Weather tab.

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

    Card(title = "Sea off Bowen") {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    temp?.let { String.format(Locale.US, "%.1f°", it) } ?: "–",
                    color = Palette.Text,
                    fontSize = 40.sp,
                )
                Text("water temperature", color = Palette.Muted, fontSize = 12.sp)
            }
            if (height != null) {
                Text(
                    seaState(height),
                    color = LocalAccent.current,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(LocalAccent.current.copy(alpha = 0.14f))
                        .padding(horizontal = 12.dp, vertical = 6.dp),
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

    val sky = sunFromBowen(now)

    Card(title = "Sun") {
        Text(
            if (up) "Sets in ${span(set - now)}" else "Rises in ${span(if (now >= set) 1440 - now + nextRise else rise - now)}",
            color = Palette.Text,
            fontSize = 24.sp,
            fontWeight = FontWeight.Bold,
        )
        Text(
            if (sky[0] > 0) "${sky[0].roundToInt()}° up in the ${Live.compass(sky[1])}" else "Below the horizon",
            color = Palette.Muted,
            fontSize = 12.sp,
        )
        // The day's path as a thin arc: the part travelled in gold, the Sun where it is now.
        Canvas(Modifier.fillMaxWidth().height(84.dp).padding(top = 12.dp)) {
            val horizon = size.height - 4.dp.toPx()
            val lift = size.height - 12.dp.toPx()
            fun onArc(part: Float): Offset = Offset(part * size.width, horizon - sin(PI * part).toFloat() * lift)
            val whole = Path()
            for (step in 0..60) {
                val point = onArc(step / 60f)
                if (step == 0) whole.moveTo(point.x, point.y) else whole.lineTo(point.x, point.y)
            }
            drawPath(whole, Color.White.copy(alpha = 0.18f), style = Stroke(1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 5.dp.toPx()))))
            drawLine(Color.White.copy(alpha = 0.12f), Offset(0f, horizon), Offset(size.width, horizon), strokeWidth = 1.dp.toPx())
            if (up) {
                val done = Path()
                val until = dayPart.coerceIn(0f, 1f)
                for (step in 0..60) {
                    val point = onArc(until * step / 60f)
                    if (step == 0) done.moveTo(point.x, point.y) else done.lineTo(point.x, point.y)
                }
                drawPath(done, Color(0xFFFFC857), style = Stroke(3.dp.toPx(), cap = StrokeCap.Round))
                val sun = onArc(until)
                drawCircle(Color(0x33FFC857), 14.dp.toPx(), sun)
                drawCircle(Color(0xFFFFD77A), 7.dp.toPx(), sun)
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 6.dp)) {
            Text("Sunrise ${Format.clock(today.sunrise)}", color = Palette.Muted, fontSize = 12.sp, modifier = Modifier.weight(1f))
            Text("Sunset ${Format.clock(today.sunset)}", color = Palette.Muted, fontSize = 12.sp)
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
    }
}
