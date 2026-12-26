package com.dailyreport.app.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dailyreport.app.data.Format
import com.dailyreport.app.data.WaterStats
import com.dailyreport.app.data.WaterStore
import com.dailyreport.app.work.WaterReminder
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

private val CLOCK: DateTimeFormatter = DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH)
private val DAY: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH)

private fun LocalTime.clock(): String = format(CLOCK).lowercase(Locale.ENGLISH)
private fun LocalDate.short(): String = format(DAY)
private fun DayOfWeek.plural(): String = getDisplayName(TextStyle.FULL, Locale.ENGLISH) + "s"

/** A big figure with a small label under it. */
@Composable
private fun Figure(value: String, label: String, modifier: Modifier = Modifier, color: Color = Palette.Text) {
    Column(modifier) {
        Text(value, color = color, fontSize = 22.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        Text(label, color = Palette.Muted, fontSize = 11.sp, maxLines = 2)
    }
}

/** A label on the left and a value on the right. */
@Composable
private fun Line(label: String, value: String, note: String = "") {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = Palette.Muted, fontSize = 13.sp, modifier = Modifier.weight(1f))
        Column(horizontalAlignment = Alignment.End) {
            Text(value, color = Palette.Text, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            if (note.isNotEmpty()) Text(note, color = Palette.Muted, fontSize = 11.sp)
        }
    }
}

@Composable
private fun Hairline() {
    Box(Modifier.fillMaxWidth().height(1.dp).background(Palette.GlassEdge))
}

// ---------- Your day ----------

/** Today's bottles on a line from 5 am to 11 pm, with the time now marked. */
@Composable
internal fun YourDayCard(stats: WaterStats) {
    val accent = LocalAccent.current
    val taps = stats.taps[stats.today].orEmpty()
    Card(title = "Your day") {
        val start = 5 * 60f
        val end = 23 * 60f
        val now = LocalTime.now().let { it.hour * 60 + it.minute }
        Canvas(Modifier.fillMaxWidth().height(36.dp)) {
            val mid = size.height / 2
            fun x(minute: Float) = ((minute - start) / (end - start)).coerceIn(0f, 1f) * size.width
            drawLine(Color.White.copy(alpha = 0.10f), Offset(0f, mid), Offset(size.width, mid), 4.dp.toPx(), StrokeCap.Round)
            drawLine(accent.copy(alpha = 0.35f), Offset(0f, mid), Offset(x(now.toFloat()), mid), 4.dp.toPx(), StrokeCap.Round)
            taps.forEach { time ->
                val at = Offset(x((time.hour * 60 + time.minute).toFloat()), mid)
                drawCircle(Palette.Background, 8.dp.toPx(), at)
                drawCircle(accent, 6.dp.toPx(), at)
            }
            drawLine(Color.White, Offset(x(now.toFloat()), mid - 10.dp.toPx()), Offset(x(now.toFloat()), mid + 10.dp.toPx()), 1.5.dp.toPx(), StrokeCap.Round)
        }
        Row(Modifier.fillMaxWidth()) {
            Text("5 am", color = Palette.Muted, fontSize = 10.sp, modifier = Modifier.weight(1f))
            Text("2 pm", color = Palette.Muted, fontSize = 10.sp, modifier = Modifier.weight(1f), textAlign = TextAlign.Center)
            Text("11 pm", color = Palette.Muted, fontSize = 10.sp, modifier = Modifier.weight(1f), textAlign = TextAlign.End)
        }
        Spacer(Modifier.height(14.dp))
        Row(Modifier.fillMaxWidth()) {
            Figure(stats.firstToday?.clock() ?: "–", "first bottle", Modifier.weight(1f))
            Figure(stats.lastToday?.clock() ?: "–", "latest", Modifier.weight(1f))
            Figure(stats.usualFirst?.clock() ?: "–", "usual first", Modifier.weight(1f))
        }
        Caption("Bottle times are recorded from this version on, including taps on the widget.")
    }
}

// ---------- By the numbers ----------

@Composable
internal fun NumbersCard(stats: WaterStats) {
    if (stats.total == 0) return
    val accent = LocalAccent.current
    Card(title = "By the numbers") {
        Text(String.format(Locale.US, "%,.1f L", stats.total / 1000.0), color = Palette.Text, fontSize = 44.sp, fontWeight = FontWeight.Bold)
        Text(
            "since ${stats.firstDay?.short() ?: "–"} · ${stats.daysLogged} day${if (stats.daysLogged == 1) "" else "s"} logged",
            color = Palette.Muted,
            fontSize = 13.sp,
        )
        Spacer(Modifier.height(12.dp))
        Text("That's about", color = Palette.Muted, fontSize = 12.sp)
        stats.comparisons.forEach { line ->
            Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(5.dp).clip(CircleShape).background(accent))
                Text(line, color = Palette.Text, fontSize = 15.sp, modifier = Modifier.padding(start = 10.dp))
            }
        }
        Spacer(Modifier.height(14.dp))
        Hairline()
        stats.bestDay?.let { (date, ml) -> Line("Best day", Format.litres(ml), date.short()) }
        stats.bestWeek?.let { (monday, ml) -> Line("Best week", Format.litres(ml), "from ${monday.short()}") }
        Line("Longest streak", "${stats.longestStreak} day${if (stats.longestStreak == 1) "" else "s"}", "${stats.goalDays} goal days in all")
        stats.bestWeekday?.let { day ->
            Line("Thirstiest day", day.plural(), "${Format.litres(stats.weekdayAverage[day] ?: 0)} on average")
        }
    }
}

// ---------- Water and the heat ----------

@Composable
internal fun HeatCard(stats: WaterStats, todayMax: Double?) {
    val hot = stats.hotAverage
    val mild = stats.mildAverage
    Card(title = "Water and the heat", tint = if ((todayMax ?: 0.0) >= WaterStats.HOT) Palette.Warm else null) {
        if (todayMax != null && todayMax >= WaterStats.HOT) {
            Text("Hot one today: ${Format.degrees(todayMax)}", color = Palette.Warm, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            Text("Add an extra bottle or two on top of your goal.", color = Palette.Muted, fontSize = 13.sp, modifier = Modifier.padding(bottom = 12.dp))
        }
        if (hot == null || mild == null) {
            Text(
                "Once you've logged some days of 30° or more and some cooler days, this compares them.",
                color = Palette.Muted,
                fontSize = 13.sp,
            )
            return@Card
        }
        Row(Modifier.fillMaxWidth()) {
            Figure(Format.litres(hot.first), "on 30°+ days (${hot.second})", Modifier.weight(1f), Palette.Warm)
            Figure(Format.litres(mild.first), "on cooler days (${mild.second})", Modifier.weight(1f), Palette.Cool)
        }
        val gap = hot.first - mild.first
        Text(
            when {
                gap >= 300 -> "You drink ${Format.litres(gap)} more when it's hot. Nice."
                gap > -300 -> "About the same either way. Hot days need more."
                else -> "You drink ${Format.litres(-gap)} less when it's hot. Worth watching."
            },
            color = Palette.Text,
            fontSize = 14.sp,
            modifier = Modifier.padding(top = 12.dp),
        )
        Caption("Daily top temperatures for Bowen from Open-Meteo. Days in brackets.")
    }
}

// ---------- When you drink ----------

@Composable
internal fun WhenCard(stats: WaterStats) {
    val accent = LocalAccent.current
    Card(title = "When you drink") {
        if (stats.timedBottles < 3) {
            Text("Bottle times are recorded from now on. Check back after a few bottles.", color = Palette.Muted, fontSize = 13.sp)
            return@Card
        }
        val counts = stats.byHour
        val top = counts.max().coerceAtLeast(1)
        Canvas(Modifier.fillMaxWidth().height(90.dp)) {
            val step = size.width / 24
            for (hour in 0 until 24) {
                val h = size.height * counts[hour] / top
                val color = if (counts[hour] == top) accent else accent.copy(alpha = 0.45f)
                if (counts[hour] > 0) {
                    drawRoundRect(
                        color,
                        Offset(hour * step + step * 0.18f, size.height - h),
                        Size(step * 0.64f, h),
                        androidx.compose.ui.geometry.CornerRadius(step * 0.3f),
                    )
                } else {
                    drawCircle(Color.White.copy(alpha = 0.10f), 1.5.dp.toPx(), Offset(hour * step + step / 2, size.height - 2.dp.toPx()))
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
            listOf("12 am", "6 am", "12 pm", "6 pm").forEach {
                Text(it, color = Palette.Muted, fontSize = 10.sp, modifier = Modifier.weight(1f))
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth()) {
            stats.parts.forEach { (name, count) ->
                Figure("${count * 100 / stats.timedBottles}%", name.lowercase(), Modifier.weight(1f))
            }
        }
        val peak = counts.indices.maxByOrNull { counts[it] } ?: 0
        Caption("Your busiest hour is ${LocalTime.of(peak, 0).clock()}. Based on ${stats.timedBottles} bottles with times.")
    }
}

// ---------- Achievements ----------

@Composable
internal fun BadgesCard(stats: WaterStats) {
    val accent = LocalAccent.current
    val done = stats.badges.count { it.done }
    Card(title = "Achievements · $done of ${stats.badges.size}") {
        // Closest one still to get, as a nudge.
        stats.badges.filter { !it.done }.maxByOrNull { it.progress }?.let { next ->
            Text("Next up: ${next.name}", color = Palette.Text, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            Text("${next.how} · ${(next.progress * 100).toInt()}% there", color = Palette.Muted, fontSize = 12.sp, modifier = Modifier.padding(bottom = 12.dp))
        }
        stats.badges.chunked(3).forEach { row ->
            Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { badge ->
                    Column(
                        Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(16.dp))
                            .background(if (badge.done) accent.copy(alpha = 0.10f) else Palette.GlassFill)
                            .border(1.dp, if (badge.done) accent.copy(alpha = 0.4f) else Palette.GlassEdge, RoundedCornerShape(16.dp))
                            .padding(vertical = 12.dp, horizontal = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Canvas(Modifier.size(34.dp)) {
                            val r = size.minDimension / 2 - 2.dp.toPx()
                            val c = Offset(size.width / 2, size.height / 2)
                            drawCircle(Color.White.copy(alpha = 0.10f), r, c, style = Stroke(3.dp.toPx()))
                            drawArc(
                                if (badge.done) accent else accent.copy(alpha = 0.6f),
                                -90f,
                                360f * badge.progress,
                                false,
                                Offset(c.x - r, c.y - r),
                                Size(r * 2, r * 2),
                                style = Stroke(3.dp.toPx(), cap = StrokeCap.Round),
                            )
                            if (badge.done) drawCircle(accent, r * 0.45f, c)
                        }
                        Text(
                            badge.name,
                            color = if (badge.done) Palette.Text else Palette.Muted,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center,
                            maxLines = 2,
                            modifier = Modifier.padding(top = 8.dp),
                        )
                    }
                }
                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
        Caption("Streak badges count days at your current goal.")
    }
}

// ---------- Reminders ----------

@Composable
internal fun RemindersCard(water: WaterState, change: (() -> Unit) -> Unit) {
    val context = LocalContext.current
    val accent = LocalAccent.current
    val on = water.remindOn
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        change { WaterStore.setReminders(context, granted) }
    }
    Card(title = "Reminders") {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(if (on) "On" else "Off", color = Palette.Text, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                Text("A nudge when you're a bottle or more behind", color = Palette.Muted, fontSize = 12.sp)
            }
            Switch(
                checked = on,
                onCheckedChange = { wanted ->
                    if (wanted && Build.VERSION.SDK_INT >= 33 && !WaterReminder.canNotify(context)) {
                        ask.launch(Manifest.permission.POST_NOTIFICATIONS)
                    } else {
                        change { WaterStore.setReminders(context, wanted) }
                    }
                },
                colors = SwitchDefaults.colors(
                    checkedThumbColor = Palette.Background,
                    checkedTrackColor = accent,
                    checkedBorderColor = accent,
                    uncheckedThumbColor = Palette.Muted,
                    uncheckedTrackColor = Palette.CardRaised,
                    uncheckedBorderColor = Palette.GlassEdge,
                ),
            )
        }
        if (on) {
            Spacer(Modifier.height(14.dp))
            HourStepper("From", water.remindFrom) { change { WaterStore.setRemindHours(context, it, water.remindTo) } }
            HourStepper("Until", water.remindTo) { change { WaterStore.setRemindHours(context, water.remindFrom, it) } }
        }
        Caption("Checked about every half hour, at most one reminder every 90 minutes. The reminder has an Add ${WaterStore.SERVE_ML} ml button.")
    }
}

@Composable
private fun HourStepper(label: String, hour: Int, set: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = Palette.Muted, fontSize = 13.sp, modifier = Modifier.weight(1f))
        StepButton("−") { set(hour - 1) }
        Text(
            LocalTime.of(hour % 24, 0).clock(),
            color = Palette.Text,
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            modifier = Modifier.width(84.dp),
        )
        StepButton("+") { set(hour + 1) }
    }
}

@Composable
private fun StepButton(label: String, onClick: () -> Unit) {
    Box(
        Modifier
            .size(36.dp)
            .clip(CircleShape)
            .background(Palette.GlassFill)
            .border(1.dp, Palette.GlassEdge, CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, color = Palette.Text, fontSize = 18.sp, fontWeight = FontWeight.Bold)
    }
}
