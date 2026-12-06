package com.dailyreport.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dailyreport.app.data.HealthDay
import com.dailyreport.app.data.SleepSegment
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sqrt

// The Sleep view of the Health tab: one night in detail (a timeline of sleep stages and how long
// each lasted), then how that night compares with the nights before it.

private val STAGE_DEEP = Color(0xFF5B5BD6)
private val STAGE_LIGHT = Color(0xFF9B8CFF)
private val STAGE_REM = Color(0xFF4CC9F0)
private val STAGE_RESTLESS = Color(0xFFFFC857)
private val STAGE_AWAKE = Color(0xFFFF8A4C)
private val STAGE_PLAIN = Color(0xFF6F7C8F)

private val NIGHT_DATE: DateTimeFormatter = DateTimeFormatter.ofPattern("EEE d MMM", Locale.ENGLISH)
private val CLOCK_12: DateTimeFormatter = DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH)

private fun stageColor(stage: Int): Color = when (stage) {
    SleepSegment.DEEP -> STAGE_DEEP
    SleepSegment.LIGHT -> STAGE_LIGHT
    SleepSegment.REM -> STAGE_REM
    SleepSegment.RESTLESS -> STAGE_RESTLESS
    SleepSegment.AWAKE -> STAGE_AWAKE
    else -> STAGE_PLAIN
}

private fun stageName(stage: Int): String = when (stage) {
    SleepSegment.DEEP -> "Deep"
    SleepSegment.LIGHT -> "Light"
    SleepSegment.REM -> "REM"
    SleepSegment.RESTLESS -> "Restless"
    SleepSegment.AWAKE -> "Awake"
    else -> "Asleep"
}

private fun duration(minutes: Int): String = if (minutes < 60) "$minutes min" else "${minutes / 60} h ${minutes % 60} min"

/** "22:42" as "10:42 pm". */
private fun twelveHour(clock: String?): String? {
    val parts = clock?.split(":") ?: return null
    val hour = parts.getOrNull(0)?.toIntOrNull() ?: return null
    val minute = parts.getOrNull(1)?.toIntOrNull() ?: return null
    val shown = if (hour % 12 == 0) 12 else hour % 12
    return String.format(Locale.US, "%d:%02d %s", shown, minute, if (hour < 12) "am" else "pm")
}

/** Minutes after midday, so bedtimes either side of midnight can be averaged sensibly. */
private fun afterMidday(clock: String?): Int? {
    val parts = clock?.split(":") ?: return null
    val hour = parts.getOrNull(0)?.toIntOrNull() ?: return null
    val minute = parts.getOrNull(1)?.toIntOrNull() ?: return null
    return (hour * 60 + minute - 720 + 1440) % 1440
}

private fun fromMidday(minutes: Double): String {
    val total = ((minutes.roundToInt() + 720) % 1440 + 1440) % 1440
    return twelveHour(String.format(Locale.US, "%02d:%02d", total / 60, total % 60)).orEmpty()
}

/** Time in bed: asleep plus awake and restless. */
private fun inBed(night: HealthDay): Int = (night.sleepMin ?: 0) + (night.awakeMin ?: 0) + (night.restlessMin ?: 0)

/** [nights] are the days that have sleep recorded, oldest first. */
@Composable
internal fun SleepSection(nights: List<HealthDay>) {
    if (nights.isEmpty()) {
        Card(title = "Sleep") {
            Text(
                "No sleep has come through from your watch yet. Wear it overnight, let the Google Health app sync in the morning, then open this tab again.",
                color = Palette.Muted,
                fontSize = 13.sp,
            )
        }
        return
    }
    // Counted back from the latest night, so a new night arriving keeps "last night" selected.
    var back by rememberSaveable { mutableIntStateOf(0) }
    val index = (nights.lastIndex - back).coerceIn(0, nights.lastIndex)
    val night = nights[index]
    val earlier = nights.take(index)

    NightPicker(
        night = night,
        hasOlder = index > 0,
        hasNewer = index < nights.lastIndex,
        onOlder = { back = (nights.lastIndex - index) + 1 },
        onNewer = { back = (nights.lastIndex - index) - 1 },
    )
    NightCard(night)
    StagesCard(night)
    AgainstAveragesCard(night, earlier)
    RecentNightsCard(nights, index) { picked -> back = nights.lastIndex - picked }
    HabitsCard(nights)
}

@Composable
private fun NightPicker(night: HealthDay, hasOlder: Boolean, hasNewer: Boolean, onOlder: () -> Unit, onNewer: () -> Unit) {
    val date = try {
        LocalDate.parse(night.date)
    } catch (e: Exception) {
        null
    }
    val label = when {
        date == null -> night.date
        date == LocalDate.now() -> "Last night · ${NIGHT_DATE.format(date)}"
        else -> "Night ending ${NIGHT_DATE.format(date)}"
    }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Arrow("‹  Earlier", hasOlder, onOlder)
        Text(label, color = Palette.Text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
        Arrow("Later  ›", hasNewer, onNewer)
    }
}

@Composable
private fun Arrow(label: String, enabled: Boolean, onClick: () -> Unit) {
    Text(
        label,
        color = if (enabled) Palette.Text else Palette.Muted.copy(alpha = 0.35f),
        fontSize = 13.sp,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(Palette.Card)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
    )
}

// ---------- One night ----------

@Composable
private fun NightCard(night: HealthDay) {
    val asleep = night.sleepMin ?: 0
    val bed = inBed(night)
    Card(title = "Time asleep") {
        Text(duration(asleep), color = Palette.Text, fontSize = 40.sp, fontWeight = FontWeight.Light)
        val times = listOfNotNull(twelveHour(night.bedtime)?.let { "Asleep from $it" }, twelveHour(night.wake)?.let { "up at $it" }).joinToString(" · ")
        if (times.isNotEmpty()) Text(times, color = Palette.Muted, fontSize = 13.sp)
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth()) {
            Stat("Time in bed", duration(bed), Modifier.weight(1f))
            Stat("Asleep", if (bed > 0) "${(asleep * 100f / bed).roundToInt()}% of it" else "–", Modifier.weight(1f))
            Stat("Awake + restless", duration((night.awakeMin ?: 0) + (night.restlessMin ?: 0)), Modifier.weight(1f))
        }

        val segments = night.segments.sortedBy { it.start }
        if (segments.none { it.stage != SleepSegment.ASLEEP }) {
            Caption(
                if (segments.isEmpty()) "The stage-by-stage timeline was not saved for this night."
                else "Your watch reported only total sleep for this night, without stages."
            )
            return@Card
        }
        Spacer(Modifier.height(14.dp))
        Timeline(segments)
    }
}

/** The night left to right, with one row per sleep stage: awake at the top, deep at the bottom. */
@Composable
private fun Timeline(segments: List<SleepSegment>) {
    val rows = listOfNotNull(
        SleepSegment.AWAKE,
        SleepSegment.RESTLESS.takeIf { code -> segments.any { it.stage == code } },
        SleepSegment.REM,
        SleepSegment.LIGHT,
        SleepSegment.DEEP,
    )
    val start = segments.first().start
    val end = max(segments.maxOf { it.end }, start + 60)
    val labelWidth = 58.dp
    val chartHeight = 150.dp

    Row(Modifier.fillMaxWidth()) {
        Column(Modifier.width(labelWidth).height(chartHeight)) {
            rows.forEach { stage ->
                Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    Text(stageName(stage), color = stageColor(stage), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
        Canvas(Modifier.weight(1f).height(chartHeight)) {
            val rowHeight = size.height / rows.size
            // A stretch with no detail is drawn on the Light row, in grey.
            fun rowOf(stage: Int): Int = rows.indexOf(if (stage == SleepSegment.ASLEEP) SleepSegment.LIGHT else stage).coerceAtLeast(0)
            fun x(time: Long): Float = size.width * (time - start).toFloat() / (end - start).toFloat()
            for (line in 1 until rows.size) {
                drawLine(Palette.CardRaised, Offset(0f, rowHeight * line), Offset(size.width, rowHeight * line), strokeWidth = 1.dp.toPx())
            }
            var previousRow = -1
            for (segment in segments) {
                val row = rowOf(segment.stage)
                val left = x(segment.start)
                val width = max(x(segment.end) - left, 1.5.dp.toPx())
                // A thin riser joins each stretch to the one before it, like a staircase.
                if (previousRow >= 0 && previousRow != row) {
                    drawLine(
                        Color.White.copy(alpha = 0.22f),
                        Offset(left, rowHeight * (previousRow + 0.5f)),
                        Offset(left, rowHeight * (row + 0.5f)),
                        strokeWidth = 1.dp.toPx(),
                    )
                }
                drawRoundRect(
                    stageColor(segment.stage),
                    topLeft = Offset(left, rowHeight * row + rowHeight * 0.20f),
                    size = Size(width, rowHeight * 0.60f),
                    cornerRadius = CornerRadius(2.dp.toPx()),
                )
                previousRow = row
            }
        }
    }
    val zone = ZoneId.systemDefault()
    fun at(time: Long): String = CLOCK_12.format(Instant.ofEpochSecond(time).atZone(zone)).lowercase()
    Row(Modifier.fillMaxWidth().padding(start = labelWidth, top = 4.dp)) {
        Text(at(start), color = Palette.Muted, fontSize = 10.sp, modifier = Modifier.weight(1f))
        Text(at((start + end) / 2), color = Palette.Muted, fontSize = 10.sp, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
        Text(at(end), color = Palette.Muted, fontSize = 10.sp, textAlign = TextAlign.End, modifier = Modifier.weight(1f))
    }
}

/** What a night's stage came to, with the share usual for adults where there is one. */
private class StageLine(val stage: Int, val minutes: Int, val usual: String?)

private fun stageLines(night: HealthDay): List<StageLine> = listOf(
    StageLine(SleepSegment.DEEP, night.deepMin ?: 0, "usually 10–25%"),
    StageLine(SleepSegment.REM, night.remMin ?: 0, "usually 20–25%"),
    StageLine(SleepSegment.LIGHT, night.lightMin ?: 0, "usually 45–60%"),
    StageLine(SleepSegment.RESTLESS, night.restlessMin ?: 0, null),
    StageLine(SleepSegment.AWAKE, night.awakeMin ?: 0, "some is normal"),
).filter { it.minutes > 0 }

@Composable
private fun StagesCard(night: HealthDay) {
    val lines = stageLines(night)
    if (lines.isEmpty()) return
    val bed = inBed(night).coerceAtLeast(1)
    Card(title = "Sleep stages") {
        lines.forEachIndexed { index, line ->
            if (index > 0) Spacer(Modifier.height(12.dp))
            val share = line.minutes * 100f / bed
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(10.dp).clip(RoundedCornerShape(50)).background(stageColor(line.stage)))
                Spacer(Modifier.width(8.dp))
                Text(stageName(line.stage), color = Palette.Text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                Text("${duration(line.minutes)} · ${share.roundToInt()}%", color = Palette.Text, fontSize = 14.sp)
            }
            Spacer(Modifier.height(5.dp))
            Box(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)).background(Palette.CardRaised)) {
                Box(Modifier.fillMaxWidth((share / 100f).coerceIn(0.01f, 1f)).height(8.dp).clip(RoundedCornerShape(4.dp)).background(stageColor(line.stage)))
            }
            if (line.usual != null) Text(line.usual, color = Palette.Muted, fontSize = 10.sp, modifier = Modifier.padding(top = 2.dp))
        }
        Caption(
            "Percentages are of your time in bed. Deep sleep restores the body, REM is when most dreaming happens, and light sleep fills the rest. " +
                "The usual ranges are a rough guide for adults, and watches estimate stages from movement and pulse, so treat them as approximate."
        )
    }
}

// ---------- Comparisons ----------

private class Measure(val label: String, val color: Color?, val pick: (HealthDay) -> Double?, val show: (Double) -> String, val moreIsBetter: Boolean?)

private val MEASURES: List<Measure> = listOf(
    Measure("Time asleep", null, { it.sleepMin?.toDouble() }, { duration(it.roundToInt()) }, true),
    Measure("Deep", STAGE_DEEP, { it.deepMin?.takeIf { m -> m > 0 }?.toDouble() }, { duration(it.roundToInt()) }, true),
    Measure("REM", STAGE_REM, { it.remMin?.takeIf { m -> m > 0 }?.toDouble() }, { duration(it.roundToInt()) }, true),
    Measure("Light", STAGE_LIGHT, { it.lightMin?.takeIf { m -> m > 0 }?.toDouble() }, { duration(it.roundToInt()) }, null),
    Measure("Restless", STAGE_RESTLESS, { it.restlessMin?.takeIf { m -> m > 0 }?.toDouble() }, { duration(it.roundToInt()) }, false),
    Measure("Awake", STAGE_AWAKE, { it.awakeMin?.takeIf { m -> m > 0 }?.toDouble() }, { duration(it.roundToInt()) }, false),
    Measure("Fell asleep", null, { afterMidday(it.bedtime)?.toDouble() }, { fromMidday(it) }, null),
    Measure("Woke up", null, { afterMidday(it.wake)?.toDouble() }, { fromMidday(it) }, null),
)

private fun mean(nights: List<HealthDay>, measure: Measure): Double? =
    nights.mapNotNull(measure.pick).takeIf { it.isNotEmpty() }?.average()

@Composable
private fun AgainstAveragesCard(night: HealthDay, earlier: List<HealthDay>) {
    val week = earlier.takeLast(7)
    val month = earlier.takeLast(30)
    Card(title = "This night against your earlier nights") {
        if (earlier.isEmpty()) {
            Text("This is the first night saved, so there is nothing to compare it with yet.", color = Palette.Muted, fontSize = 13.sp)
            return@Card
        }
        Row(Modifier.fillMaxWidth().padding(bottom = 4.dp)) {
            Text("", modifier = Modifier.weight(1.3f))
            listOf("This night", "${week.size}-night avg", "${month.size}-night avg").forEach {
                Text(it, color = Palette.Muted, fontSize = 10.sp, textAlign = TextAlign.End, modifier = Modifier.weight(1f))
            }
        }
        MEASURES.filter { it.pick(night) != null }.forEach { measure ->
            val value = measure.pick(night) ?: 0.0
            val weekly = mean(week, measure)
            val monthly = mean(month, measure)
            Box(Modifier.fillMaxWidth().height(1.dp).background(Palette.CardRaised))
            Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Row(Modifier.weight(1.3f), verticalAlignment = Alignment.CenterVertically) {
                    if (measure.color != null) {
                        Box(Modifier.size(8.dp).clip(RoundedCornerShape(50)).background(measure.color))
                        Spacer(Modifier.width(6.dp))
                    }
                    Text(measure.label, color = Palette.Text, fontSize = 13.sp)
                }
                // Coloured when clearly better or worse than the recent average.
                val change = if (weekly != null) value - weekly else 0.0
                val tone = when {
                    weekly == null || measure.moreIsBetter == null || abs(change) < 10 -> Palette.Text
                    (change > 0) == measure.moreIsBetter -> Palette.Calm
                    else -> Palette.Warm
                }
                Text(measure.show(value), color = tone, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.End, modifier = Modifier.weight(1f))
                Text(weekly?.let(measure.show) ?: "–", color = Palette.Muted, fontSize = 13.sp, textAlign = TextAlign.End, modifier = Modifier.weight(1f))
                Text(monthly?.let(measure.show) ?: "–", color = Palette.Muted, fontSize = 13.sp, textAlign = TextAlign.End, modifier = Modifier.weight(1f))
            }
        }
        Caption("Averages are of the nights before this one. Green is at least 10 minutes better than your recent average, orange at least 10 minutes worse.")
    }
}

/** Up to 14 nights as stacked bars. Tapping a bar shows that night above. */
@Composable
private fun RecentNightsCard(nights: List<HealthDay>, selected: Int, onPick: (Int) -> Unit) {
    val first = (nights.size - 14).coerceAtLeast(0)
    val recent = nights.drop(first)
    if (recent.size < 2) return
    val tallest = recent.maxOf { inBed(it) }.coerceAtLeast(60)
    // Leave headroom so the 8 hour line is always on the chart.
    val top = max(tallest, 8 * 60 + 30).toFloat()

    Card(title = "Last ${recent.size} nights") {
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(170.dp)
                .pointerInput(recent.size, first) {
                    detectTapGestures { tap ->
                        val slot = size.width.toFloat() / recent.size
                        onPick(first + (tap.x / slot).toInt().coerceIn(0, recent.lastIndex))
                    }
                },
        ) {
            val slot = size.width / recent.size
            fun y(minutes: Float): Float = size.height * (1 - minutes / top)
            for (hours in listOf(6, 8)) {
                drawLine(
                    Palette.Muted.copy(alpha = 0.5f),
                    Offset(0f, y(hours * 60f)),
                    Offset(size.width, y(hours * 60f)),
                    strokeWidth = 1.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx())),
                )
            }
            recent.forEachIndexed { i, night ->
                val left = i * slot + slot * 0.16f
                val width = slot * 0.68f
                if (first + i == selected) {
                    drawRoundRect(
                        Color.White.copy(alpha = 0.10f),
                        topLeft = Offset(i * slot, 0f),
                        size = Size(slot, size.height),
                        cornerRadius = CornerRadius(4.dp.toPx()),
                    )
                }
                // Deep at the bottom, then light, REM, restless and awake on top.
                val parts = listOf(
                    STAGE_DEEP to (night.deepMin ?: 0),
                    STAGE_LIGHT to (night.lightMin ?: 0),
                    STAGE_REM to (night.remMin ?: 0),
                    STAGE_RESTLESS to (night.restlessMin ?: 0),
                    STAGE_AWAKE to (night.awakeMin ?: 0),
                ).filter { it.second > 0 }
                val staged = parts.sumOf { it.second }
                var stacked = 0f
                if (staged == 0) {
                    val minutes = (night.sleepMin ?: 0).toFloat()
                    drawRect(STAGE_PLAIN, topLeft = Offset(left, y(minutes)), size = Size(width, size.height - y(minutes)))
                } else {
                    // Sleep with no stage detail is added as a grey block so the bar is still the full night.
                    val plain = ((night.sleepMin ?: 0) - (night.deepMin ?: 0) - (night.lightMin ?: 0) - (night.remMin ?: 0)).coerceAtLeast(0)
                    for ((color, minutes) in parts + listOf(STAGE_PLAIN to plain)) {
                        if (minutes <= 0) continue
                        val bottom = y(stacked)
                        stacked += minutes
                        drawRect(color, topLeft = Offset(left, y(stacked)), size = Size(width, bottom - y(stacked)))
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
            val firstDate = try {
                NIGHT_DATE.format(LocalDate.parse(recent.first().date))
            } catch (e: Exception) {
                recent.first().date
            }
            Text(firstDate, color = Palette.Muted, fontSize = 10.sp, modifier = Modifier.weight(1f))
            Text("latest", color = Palette.Muted, fontSize = 10.sp)
        }
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth()) {
            listOf("Deep" to STAGE_DEEP, "Light" to STAGE_LIGHT, "REM" to STAGE_REM, "Restless" to STAGE_RESTLESS, "Awake" to STAGE_AWAKE).forEach { (name, color) ->
                Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(8.dp).clip(RoundedCornerShape(50)).background(color))
                    Spacer(Modifier.width(4.dp))
                    Text(name, color = Palette.Muted, fontSize = 10.sp, maxLines = 1)
                }
            }
        }
        Caption("Each bar is one night's time in bed. Dashed lines mark 6 and 8 hours. Tap a bar to see that night in detail above.")
    }
}

@Composable
private fun HabitsCard(nights: List<HealthDay>) {
    val recent = nights.takeLast(30)
    if (recent.size < 3) return
    val asleep = recent.mapNotNull { it.sleepMin }
    val bedtimes = recent.mapNotNull { afterMidday(it.bedtime)?.toDouble() }
    val wakes = recent.mapNotNull { afterMidday(it.wake)?.toDouble() }
    // How far a typical night's bedtime sits from the average.
    val spread = if (bedtimes.size >= 3) {
        val centre = bedtimes.average()
        sqrt(bedtimes.sumOf { (it - centre) * (it - centre) } / bedtimes.size).roundToInt()
    } else {
        null
    }
    val longest = recent.maxByOrNull { it.sleepMin ?: 0 }
    val shortest = recent.minByOrNull { it.sleepMin ?: 0 }

    Card(title = "Your sleep habits · last ${recent.size} nights") {
        Row(Modifier.fillMaxWidth()) {
            Stat("Average asleep", duration(asleep.average().roundToInt()), Modifier.weight(1f))
            Stat("Usually asleep by", if (bedtimes.isEmpty()) "–" else fromMidday(bedtimes.average()), Modifier.weight(1f))
            Stat("Usually up at", if (wakes.isEmpty()) "–" else fromMidday(wakes.average()), Modifier.weight(1f))
        }
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth()) {
            Stat("7 hours or more", "${asleep.count { it >= 420 }} of ${asleep.size} nights", Modifier.weight(1f))
            Stat("Longest", longest?.sleepMin?.let { duration(it) } ?: "–", Modifier.weight(1f))
            Stat("Shortest", shortest?.sleepMin?.let { duration(it) } ?: "–", Modifier.weight(1f))
        }
        if (spread != null) {
            Caption(
                "Your bedtime varies by about ${duration(spread)} from night to night. " +
                    if (spread <= 30) "That is very regular." else if (spread <= 60) "That is fairly regular." else "A steadier bedtime usually means better sleep."
            )
        }
    }
}
