package com.dailyreport.app.ui

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.PermissionController
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.dailyreport.app.data.DayWeather
import com.dailyreport.app.data.Format
import com.dailyreport.app.data.HealthDay
import com.dailyreport.app.data.HealthLog
import com.dailyreport.app.data.HealthStore
import com.dailyreport.app.data.HeartSample
import com.dailyreport.app.data.WaterStore
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt

// The Health tab: the watch's data read from Health Connect, the water counter, and
// comparisons over time. Everything shown here stays on the phone.

private const val STEP_GOAL = 10_000
private val SLEEP_PURPLE = Color(0xFF9B8CFF)
private val DEEP = Color(0xFF5B5BD6)
private val REM = Color(0xFF4CC9F0)
private val LIGHT = Color(0xFF9B8CFF)
private val AWAKE = Color(0xFFFF8A4C)
private val SHORT_DATE: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH)
private val LONG_DATE: DateTimeFormatter = DateTimeFormatter.ofPattern("EEE d MMM yyyy", Locale.ENGLISH)

/** One calendar day with everything known about it, from every source. */
private class DayView(val date: LocalDate, val health: HealthDay?, val waterMl: Int?, val weather: DayWeather?)

/** Something that can be charted and compared. [higherIsBetter] is null when neither way is "good". */
private class Metric(
    val label: String,
    val color: Color,
    val bars: Boolean,
    val higherIsBetter: Boolean?,
    val pick: (DayView) -> Double?,
    val show: (Double) -> String,
)

private fun hm(minutes: Int): String = if (minutes < 60) "$minutes min" else "${minutes / 60} h ${minutes % 60} min"

private fun whole(value: Double): String = String.format(Locale.US, "%,d", value.roundToInt())

private fun oneDecimal(value: Double): String = String.format(Locale.US, "%.1f", value)

private val METRICS: List<Metric> = listOf(
    Metric("Steps", Palette.Accent, true, true, { it.health?.steps?.toDouble() }, { whole(it) }),
    Metric("Sleep", SLEEP_PURPLE, true, true, { it.health?.sleepMin?.toDouble() }, { hm(it.roundToInt()) }),
    Metric("Resting heart rate", Palette.Alert, false, false, { it.health?.restingHr?.toDouble() }, { "${it.roundToInt()} bpm" }),
    Metric("Heart rate variability", Palette.Calm, false, true, { it.health?.hrv }, { "${it.roundToInt()} ms" }),
    Metric("Active calories", Palette.Warm, true, true, { it.health?.activeKcal }, { "${whole(it)} kcal" }),
    Metric("Exercise", Color(0xFFFFC857), true, true, { it.health?.exerciseMin?.toDouble() }, { hm(it.roundToInt()) }),
    Metric("Water", Palette.Rain, true, true, { it.waterMl?.toDouble() }, { Format.litres(it.roundToInt()) }),
    Metric("Distance", Color(0xFF4CC9F0), true, true, { it.health?.distanceM?.div(1000) }, { "${oneDecimal(it)} km" }),
    Metric("Weight", Color(0xFFB9C6D6), false, null, { it.health?.weightKg }, { "${oneDecimal(it)} kg" }),
)

@Composable
internal fun HealthTab() {
    val context = LocalContext.current
    val status = remember { HealthStore.status(context) }
    var log by remember { mutableStateOf(HealthLog()) }
    var granted by remember { mutableStateOf<Set<String>?>(null) }
    var heart by remember { mutableStateOf<List<HeartSample>>(emptyList()) }
    var weather by remember { mutableStateOf<Map<String, DayWeather>>(emptyMap()) }
    var syncing by remember { mutableStateOf(false) }
    var reload by remember { mutableIntStateOf(0) }

    // Coming back from the permission screen or Health Connect's settings re-reads everything.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { reload++ }
    val askPermission = rememberLauncherForActivityResult(PermissionController.createRequestPermissionResultContract()) { reload++ }

    LaunchedEffect(reload) {
        if (status != HealthStore.AVAILABLE) {
            granted = emptySet()
            return@LaunchedEffect
        }
        log = HealthStore.load(context)
        val allowed = HealthStore.granted(context)
        granted = allowed
        if (allowed.isNotEmpty()) {
            syncing = true
            try {
                log = HealthStore.sync(context)
                heart = HealthStore.todayHeart(context)
            } finally {
                syncing = false
            }
        }
        weather = HealthStore.weather(context)
    }

    val (water, changeWater) = rememberWater()
    // 0 is the overview of everything; 1 is the Sleep view.
    var view by rememberSaveable { mutableIntStateOf(0) }

    val today = LocalDate.now()
    val byDate = remember(log) { log.days.associateBy { it.date } }
    // The last year, oldest first, ending today.
    val days = remember(log, weather, reload, water.today) {
        (364 downTo 0).map { back ->
            val date = today.minusDays(back.toLong())
            val key = date.toString()
            DayView(date, byDate[key], WaterStore.on(context, date).takeIf { it > 0 }, weather[key])
        }
    }
    val connected = granted?.isNotEmpty() == true

    if (connected) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Choice("Overview", view == 0) { view = 0 }
            Choice("Sleep", view == 1) { view = 1 }
        }
        if (view == 1) {
            SleepSection(log.days.filter { (it.sleepMin ?: 0) > 0 })
            return
        }
    }

    if (!connected) {
        ConnectCard(
            status = status,
            checking = granted == null,
            onConnect = { askPermission.launch(HealthStore.PERMISSIONS) },
        )
    } else {
        TodayHealthCard(byDate[today.toString()], syncing)
    }

    // Today's water sits near the top; the rest of the water cards are at the bottom.
    WaterTodayCard(water, changeWater)

    if (connected) {
        if (log.days.isEmpty() && !syncing) NoDataCard()
        SleepCard(days) { view = 1 }
        HeartCard(days, heart)
        VitalsCard(days)
    }
    CompareCard(days)
    TrendsCard(days)
    if (connected) {
        RecordsCard(days)
        WeatherCompareCard(days)
        WorkoutsCard(log)
    }
    WaterHistoryCards(water, changeWater)
    if (connected) {
        Card {
            val synced = if (log.syncedAt > 0) Format.ago(Instant.ofEpochMilli(log.syncedAt).toString()) else ""
            Text(
                "${log.days.size} days of health data saved on this phone" + if (synced.isNotEmpty()) " · updated $synced" else "",
                color = Palette.Text,
                fontSize = 13.sp,
            )
            Caption(
                "Your health data never leaves the phone: it is not in the nightly report and is not uploaded anywhere. " +
                    "It is read from Health Connect when you open this tab, so open it at least once a month to keep the history unbroken. " +
                    "Uninstalling the app deletes the saved history."
            )
            if (granted?.contains(androidx.health.connect.client.permission.HealthPermission.PERMISSION_READ_HEALTH_DATA_HISTORY) == false ||
                (granted?.size ?: 0) < HealthStore.PERMISSIONS.size
            ) {
                Spacer(Modifier.height(8.dp))
                PillButton("Allow the data types still switched off") { askPermission.launch(HealthStore.PERMISSIONS) }
            }
        }
    }
}

// ---------- Setting up ----------

@Composable
private fun PillButton(label: String, primary: Boolean = true, onClick: () -> Unit) {
    Text(
        label,
        color = if (primary) Palette.Background else Palette.Text,
        fontSize = 14.sp,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(if (primary) Palette.Accent else Palette.CardRaised)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
    )
}

@Composable
private fun ConnectCard(status: Int, checking: Boolean, onConnect: () -> Unit) {
    val context = LocalContext.current
    fun open(intent: Intent) {
        try {
            context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (e: Exception) {
            // Nothing on this phone can open it.
        }
    }
    Card(title = "Health") {
        when {
            checking -> Text("Checking Health Connect…", color = Palette.Muted, fontSize = 14.sp)
            status == HealthStore.UNAVAILABLE -> Text(
                "This phone does not have Health Connect, which is how the app reads your watch's data.",
                color = Palette.Muted,
                fontSize = 14.sp,
            )
            status == HealthStore.NEEDS_UPDATE -> {
                Text("Health Connect needs installing or updating before the app can read your watch's data.", color = Palette.Text, fontSize = 14.sp)
                Spacer(Modifier.height(10.dp))
                PillButton("Open it in the Play Store") {
                    open(Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=com.google.android.apps.healthdata")))
                }
            }
            else -> {
                Text("Connect your watch's data", color = Palette.Text, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(8.dp))
                listOf(
                    "1. In the Google Health (Fitbit) app, open your profile or settings, find Health Connect, and switch on sharing for every data type.",
                    "2. Tap Connect below and choose Allow all, so this app may read that data.",
                    "3. Give it a minute, then pull down or reopen this tab.",
                ).forEach { Text(it, color = Palette.Muted, fontSize = 13.sp, modifier = Modifier.padding(vertical = 3.dp)) }
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PillButton("Connect", onClick = onConnect)
                    PillButton("Open Health Connect", primary = false) { open(Intent(HealthConnectClient.ACTION_HEALTH_CONNECT_SETTINGS)) }
                }
                Caption("The app only reads. Your health data stays on this phone and is never uploaded.")
            }
        }
    }
}

@Composable
private fun NoDataCard() {
    Card(title = "No health data yet") {
        Text(
            "The app is connected, but Health Connect has not handed over any data. In the Google Health (Fitbit) app, check that sharing with Health Connect is switched on, then come back in a few minutes.",
            color = Palette.Muted,
            fontSize = 13.sp,
        )
    }
}

/** Shown when Android asks the app to explain why it wants health data. */
@Composable
internal fun HealthPrivacyDialog(onClose: () -> Unit) {
    Dialog(onDismissRequest = onClose) {
        Column(Modifier.clip(RoundedCornerShape(20.dp)).background(Palette.Card).padding(20.dp)) {
            Text("How Daily Report uses health data", color = Palette.Text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(8.dp))
            Text(
                "Daily Report reads your activity, sleep, heart and body measurements from Health Connect so it can show them on the Health tab and compare them over time. " +
                    "It only reads; it never writes or changes anything. The data is kept on this phone only and is never uploaded or shared.",
                color = Palette.Muted,
                fontSize = 13.sp,
            )
            Spacer(Modifier.height(14.dp))
            PillButton("Close", onClick = onClose)
        }
    }
}

// ---------- Today ----------

@Composable
private fun TodayHealthCard(day: HealthDay?, syncing: Boolean) {
    val steps = day?.steps ?: 0
    val fraction = (steps.toFloat() / STEP_GOAL).coerceIn(0f, 1f)
    Card(title = if (syncing) "Today · updating…" else "Today") {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(132.dp), contentAlignment = Alignment.Center) {
                Canvas(Modifier.size(132.dp)) {
                    val stroke = 12.dp.toPx()
                    val inset = Offset(stroke / 2, stroke / 2)
                    val arc = Size(size.width - stroke, size.height - stroke)
                    drawArc(Palette.CardRaised, 135f, 270f, false, topLeft = inset, size = arc, style = Stroke(stroke, cap = StrokeCap.Round))
                    if (fraction > 0f) {
                        drawArc(
                            if (fraction >= 1f) Palette.Calm else Palette.Accent,
                            135f,
                            270f * fraction,
                            false,
                            topLeft = inset,
                            size = arc,
                            style = Stroke(stroke, cap = StrokeCap.Round),
                        )
                    }
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(whole(steps.toDouble()), color = Palette.Text, fontSize = 26.sp, fontWeight = FontWeight.Bold)
                    Text("steps", color = Palette.Muted, fontSize = 12.sp)
                }
            }
            Spacer(Modifier.width(16.dp))
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row {
                    Stat("Distance", day?.distanceM?.let { "${oneDecimal(it / 1000)} km" } ?: "–", Modifier.weight(1f))
                    Stat("Exercise", day?.exerciseMin?.let { hm(it) } ?: "–", Modifier.weight(1f))
                }
                Row {
                    Stat("Active burn", day?.activeKcal?.let { "${whole(it)} kcal" } ?: "–", Modifier.weight(1f))
                    Stat("Total burn", day?.totalKcal?.let { "${whole(it)} kcal" } ?: "–", Modifier.weight(1f))
                }
                Row {
                    Stat("Floors", day?.floors?.let { whole(it) } ?: "–", Modifier.weight(1f))
                    Stat("Heart now-ish", day?.avgHr?.let { "$it bpm avg" } ?: "–", Modifier.weight(1f))
                }
            }
        }
        Caption("The ring fills towards ${whole(STEP_GOAL.toDouble())} steps. A dash means the watch has not reported that yet today.")
    }
}

// ---------- Sleep ----------

@Composable
private fun SleepCard(days: List<DayView>, onOpen: () -> Unit) {
    val latest = days.lastOrNull { (it.health?.sleepMin ?: 0) > 0 } ?: return
    val sleep = latest.health ?: return
    val total = sleep.sleepMin ?: return
    val isLastNight = latest.date == LocalDate.now()
    val week = days.takeLast(7).mapNotNull { it.health?.sleepMin?.takeIf { m -> m > 0 } }

    Card(title = if (isLastNight) "Sleep last night" else "Sleep · ${SHORT_DATE.format(latest.date)}", onClick = onOpen) {
        Text(hm(total), color = Palette.Text, fontSize = 36.sp, fontWeight = FontWeight.Light)
        val times = listOfNotNull(sleep.bedtime?.let { "in bed $it" }, sleep.wake?.let { "up $it" }).joinToString(" · ")
        if (times.isNotEmpty()) Text(times, color = Palette.Muted, fontSize = 13.sp)

        val stages = listOf(
            Triple("Deep", sleep.deepMin ?: 0, DEEP),
            Triple("REM", sleep.remMin ?: 0, REM),
            Triple("Light", sleep.lightMin ?: 0, LIGHT),
            Triple("Awake", sleep.awakeMin ?: 0, AWAKE),
        ).filter { it.second > 0 }
        if (stages.isNotEmpty()) {
            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth().height(16.dp).clip(RoundedCornerShape(8.dp))) {
                stages.forEach { (_, minutes, color) ->
                    Box(Modifier.weight(minutes.toFloat()).height(16.dp).background(color))
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth()) {
                stages.forEach { (name, minutes, color) ->
                    Column(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(8.dp).clip(RoundedCornerShape(50)).background(color))
                            Spacer(Modifier.width(5.dp))
                            Text(name, color = Palette.Muted, fontSize = 11.sp)
                        }
                        Text(hm(minutes), color = Palette.Text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
        if (week.size >= 2) Caption("Average over the last 7 days: ${hm(week.average().roundToInt())} a night.")
        Text("See the full night and compare ›", color = Palette.Accent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 8.dp))
    }
}

// ---------- Heart ----------

@Composable
private fun HeartCard(days: List<DayView>, samples: List<HeartSample>) {
    val today = days.last().health
    val resting = days.lastOrNull { it.health?.restingHr != null }
    val hrv = days.lastOrNull { it.health?.hrv != null }
    if (resting == null && today?.avgHr == null && samples.isEmpty()) return

    Card(title = "Heart") {
        Row(verticalAlignment = Alignment.Bottom) {
            Text(resting?.health?.restingHr?.toString() ?: "–", color = Palette.Text, fontSize = 40.sp, fontWeight = FontWeight.Light)
            Spacer(Modifier.width(8.dp))
            Text("bpm resting", color = Palette.Muted, fontSize = 14.sp, modifier = Modifier.padding(bottom = 8.dp))
        }
        Spacer(Modifier.height(6.dp))
        Row(Modifier.fillMaxWidth()) {
            Stat("Lowest today", today?.minHr?.let { "$it bpm" } ?: "–", Modifier.weight(1f))
            Stat("Highest today", today?.maxHr?.let { "$it bpm" } ?: "–", Modifier.weight(1f))
            Stat("Variability", hrv?.health?.hrv?.let { "${it.roundToInt()} ms" } ?: "–", Modifier.weight(1f))
        }
        if (samples.size >= 2) {
            Spacer(Modifier.height(12.dp))
            val zone = ZoneId.systemDefault()
            val dayStart = LocalDate.now().atStartOfDay(zone).toInstant().toEpochMilli()
            Canvas(Modifier.fillMaxWidth().height(120.dp)) {
                val low = samples.minOf { it.bpm } - 5f
                val high = samples.maxOf { it.bpm } + 5f
                fun x(sample: HeartSample) = size.width * ((sample.epochMs - dayStart) / 86_400_000f).coerceIn(0f, 1f)
                fun y(sample: HeartSample) = size.height * (1 - (sample.bpm - low) / (high - low))
                // Faint lines at 6 am, noon and 6 pm.
                for (quarter in 1..3) {
                    val gx = size.width * quarter / 4f
                    drawLine(Palette.CardRaised, Offset(gx, 0f), Offset(gx, size.height), strokeWidth = 1.dp.toPx())
                }
                val path = Path()
                samples.forEachIndexed { index, sample ->
                    if (index == 0) path.moveTo(x(sample), y(sample)) else path.lineTo(x(sample), y(sample))
                }
                drawPath(path, Palette.Alert, style = Stroke(1.8.dp.toPx(), cap = StrokeCap.Round))
            }
            Row(Modifier.fillMaxWidth()) {
                listOf("12 am", "6 am", "noon", "6 pm").forEach {
                    Text(it, color = Palette.Muted, fontSize = 10.sp, modifier = Modifier.weight(1f))
                }
            }
        }
        Caption("Resting heart rate is your pulse when calm; lower usually means fitter. Variability is the tiny change between beats; higher usually means better recovered.")
    }
}

// ---------- Body and vitals ----------

@Composable
private fun VitalsCard(days: List<DayView>) {
    fun latest(pick: (HealthDay) -> Double?, show: (Double) -> String): Pair<String, String>? {
        val day = days.lastOrNull { it.health?.let(pick) != null } ?: return null
        val value = day.health?.let(pick) ?: return null
        val on = if (day.date == LocalDate.now()) "today" else SHORT_DATE.format(day.date)
        return show(value) to on
    }
    val items = listOfNotNull(
        latest({ it.spo2 }, { "${it.roundToInt()}%" })?.let { Triple("Blood oxygen", it.first, it.second) },
        latest({ it.breathing }, { "${oneDecimal(it)} / min" })?.let { Triple("Breathing rate", it.first, it.second) },
        latest({ it.skinTemp }, { (if (it >= 0) "+" else "") + "${oneDecimal(it)}°" })?.let { Triple("Skin temperature", it.first, it.second) },
        latest({ it.weightKg }, { "${oneDecimal(it)} kg" })?.let { Triple("Weight", it.first, it.second) },
        latest({ it.bodyFat }, { "${oneDecimal(it)}%" })?.let { Triple("Body fat", it.first, it.second) },
        latest({ it.vo2Max }, { oneDecimal(it) })?.let { Triple("Cardio fitness (VO2 max)", it.first, it.second) },
    )
    if (items.isEmpty()) return
    Card(title = "Body & vitals") {
        items.chunked(2).forEachIndexed { index, pair ->
            if (index > 0) Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth()) {
                pair.forEach { (label, value, on) ->
                    Column(Modifier.weight(1f)) {
                        Text(label, color = Palette.Muted, fontSize = 11.sp)
                        Text(value, color = Palette.Text, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                        Text(on, color = Palette.Muted, fontSize = 10.sp)
                    }
                }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
        Caption("Only what your watch shares with Health Connect appears here. Skin temperature is the change from your usual.")
    }
}

// ---------- Comparisons ----------

private fun average(days: List<DayView>, metric: Metric): Double? =
    days.mapNotNull(metric.pick).filter { it > 0 }.takeIf { it.isNotEmpty() }?.average()

@Composable
private fun CompareCard(days: List<DayView>) {
    // Complete days only: today is still filling up, so it is left out of both weeks.
    val finished = days.dropLast(1)
    val thisWeek = finished.takeLast(7)
    val lastWeek = finished.dropLast(7).takeLast(7)
    val rows = METRICS.mapNotNull { metric ->
        val now = average(thisWeek, metric) ?: return@mapNotNull null
        Triple(metric, now, average(lastWeek, metric))
    }
    if (rows.isEmpty()) return

    Card(title = "Last 7 days vs the 7 before") {
        rows.forEachIndexed { index, (metric, now, before) ->
            if (index > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(Palette.CardRaised))
            Row(Modifier.fillMaxWidth().padding(vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(9.dp).clip(RoundedCornerShape(50)).background(metric.color))
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f)) {
                    Text(metric.label, color = Palette.Text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    Text(
                        if (before != null) "was ${metric.show(before)}" else "nothing to compare yet",
                        color = Palette.Muted,
                        fontSize = 11.sp,
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(metric.show(now), color = Palette.Text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    if (before != null && before > 0) {
                        val change = (now - before) / before * 100
                        val better = metric.higherIsBetter?.let { (change > 0) == it }
                        val arrow = if (change > 0) "▲" else "▼"
                        Text(
                            if (abs(change) < 1) "about the same" else "$arrow ${abs(change).roundToInt()}%",
                            color = when {
                                abs(change) < 1 || better == null -> Palette.Muted
                                better == true -> Palette.Calm
                                else -> Palette.Warm
                            },
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
        }
        Caption("Daily averages, leaving out today because it is not finished. Green means the change is in the healthy direction.")
    }
}

@Composable
private fun TrendChart(values: List<Double?>, color: Color, bars: Boolean) {
    Canvas(Modifier.fillMaxWidth().height(150.dp)) {
        val present = values.filterNotNull().filter { it > 0 }
        if (present.isEmpty()) return@Canvas
        val top = present.max()
        val bottom = if (bars) 0.0 else present.min()
        val span = (top - bottom).takeIf { it > 0 } ?: 1.0
        val pad = if (bars) 0.0 else span * 0.18
        fun y(value: Double): Float = (size.height * (1 - (value - (bottom - pad)) / (span + 2 * pad))).toFloat()
        val slot = size.width / values.size

        // Dashed line at the average.
        val mean = y(present.average())
        drawLine(
            Palette.Muted.copy(alpha = 0.6f),
            Offset(0f, mean),
            Offset(size.width, mean),
            strokeWidth = 1.dp.toPx(),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx())),
        )
        if (bars) {
            values.forEachIndexed { index, value ->
                if (value != null && value > 0) {
                    val topY = y(value)
                    drawRoundRect(
                        color,
                        topLeft = Offset(index * slot + slot * 0.15f, topY),
                        size = Size(slot * 0.7f, size.height - topY),
                        cornerRadius = CornerRadius(min(slot * 0.25f, 4.dp.toPx())),
                    )
                }
            }
        } else {
            val path = Path()
            var started = false
            values.forEachIndexed { index, value ->
                if (value != null && value > 0) {
                    val px = index * slot + slot / 2
                    if (started) path.lineTo(px, y(value)) else path.moveTo(px, y(value))
                    started = true
                    if (values.size <= 31) drawCircle(color, 2.5.dp.toPx(), Offset(px, y(value)))
                }
            }
            drawPath(path, color, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round))
        }
    }
}

@Composable
private fun TrendsCard(days: List<DayView>) {
    var metricIndex by rememberSaveable { mutableIntStateOf(0) }
    var range by rememberSaveable { mutableIntStateOf(30) }
    val metric = METRICS[metricIndex.coerceIn(0, METRICS.lastIndex)]
    val window = days.takeLast(range)
    val values = window.map(metric.pick)
    val present = values.filterNotNull().filter { it > 0 }

    Card(title = "Trends") {
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            METRICS.forEachIndexed { index, item -> Choice(item.label, index == metricIndex) { metricIndex = index } }
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(7 to "7 days", 30 to "30 days", 90 to "90 days", 365 to "1 year").forEach { (count, label) ->
                Choice(label, range == count) { range = count }
            }
        }
        Spacer(Modifier.height(12.dp))
        if (present.isEmpty()) {
            Text("No ${metric.label.lowercase()} data in this period yet.", color = Palette.Muted, fontSize = 13.sp)
        } else {
            TrendChart(values, metric.color, metric.bars)
            Row(Modifier.fillMaxWidth()) {
                Text(SHORT_DATE.format(window.first().date), color = Palette.Muted, fontSize = 10.sp, modifier = Modifier.weight(1f))
                Text("today", color = Palette.Muted, fontSize = 10.sp)
            }
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth()) {
                Stat("Average", metric.show(present.average()), Modifier.weight(1f))
                Stat("Highest", metric.show(present.max()), Modifier.weight(1f))
                Stat("Lowest", metric.show(present.min()), Modifier.weight(1f))
            }
            Caption("${present.size} of ${window.size} days have data. The dashed line is the average.")
        }
    }
}

@Composable
private fun Choice(label: String, active: Boolean, onClick: () -> Unit) {
    Text(
        label,
        color = if (active) Palette.Background else Palette.Text,
        fontSize = 12.sp,
        fontWeight = FontWeight.SemiBold,
        maxLines = 1,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(if (active) Palette.Accent else Palette.CardRaised)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp),
    )
}

// ---------- Records ----------

@Composable
private fun RecordsCard(days: List<DayView>) {
    fun best(label: String, pick: (DayView) -> Double?, show: (Double) -> String, lowest: Boolean = false): Triple<String, String, String>? {
        val candidates = days.filter { (pick(it) ?: 0.0) > 0 }
        val day = (if (lowest) candidates.minByOrNull { pick(it) ?: 0.0 } else candidates.maxByOrNull { pick(it) ?: 0.0 }) ?: return null
        return Triple(label, show(pick(day) ?: 0.0), LONG_DATE.format(day.date))
    }
    val records = listOfNotNull(
        best("Most steps in a day", { it.health?.steps?.toDouble() }, { whole(it) }),
        best("Furthest in a day", { it.health?.distanceM?.div(1000) }, { "${oneDecimal(it)} km" }),
        best("Longest sleep", { it.health?.sleepMin?.toDouble() }, { hm(it.roundToInt()) }),
        best("Lowest resting heart rate", { it.health?.restingHr?.toDouble() }, { "${it.roundToInt()} bpm" }, lowest = true),
        best("Highest heart rate variability", { it.health?.hrv }, { "${it.roundToInt()} ms" }),
        best("Most active calories", { it.health?.activeKcal }, { "${whole(it)} kcal" }),
        best("Most water", { it.waterMl?.toDouble() }, { Format.litres(it.roundToInt()) }),
    )
    if (records.isEmpty()) return
    // Days in a row, ending yesterday or today, with the step goal met.
    var streak = 0
    for (day in days.reversed()) {
        val steps = day.health?.steps ?: 0
        if (steps >= STEP_GOAL) streak++ else if (day.date != LocalDate.now()) break
    }
    Card(title = "Personal records") {
        records.forEachIndexed { index, (label, value, date) ->
            if (index > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(Palette.CardRaised))
            Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(label, color = Palette.Text, fontSize = 14.sp)
                    Text(date, color = Palette.Muted, fontSize = 11.sp)
                }
                Text("🏆 $value", color = Palette.Accent, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            }
        }
        Caption("Step-goal streak: $streak day${if (streak == 1) "" else "s"} of ${whole(STEP_GOAL.toDouble())} or more. Records cover the days saved on this phone.")
    }
}

// ---------- Against the weather ----------

@Composable
private fun WeatherCompareCard(days: List<DayView>) {
    /** Splits days in two by a weather test and compares the average of a health value in each. */
    fun compare(
        title: String,
        yes: String,
        no: String,
        test: (DayWeather) -> Boolean?,
        pick: (DayView) -> Double?,
        show: (Double) -> String,
    ): List<String> {
        val usable = days.filter { it.weather != null && (pick(it) ?: 0.0) > 0 }
        val a = usable.filter { it.weather?.let(test) == true }.mapNotNull(pick)
        val b = usable.filter { it.weather?.let(test) == false }.mapNotNull(pick)
        if (a.size < 3 || b.size < 3) return listOf(title, "Needs at least 3 days of each kind (has ${a.size} and ${b.size}).")
        return listOf(title, "$yes: ${show(a.average())} (${a.size} days)", "$no: ${show(b.average())} (${b.size} days)")
    }

    // "Warm" and "hot" are measured against your own typical days, so both halves have data.
    fun middle(values: List<Double>): Double? = values.sorted().let { if (it.isEmpty()) null else it[it.size / 2] }
    val nightMiddle = middle(days.filter { (it.health?.sleepMin ?: 0) > 0 }.mapNotNull { it.weather?.min })
    val dayMiddle = middle(days.filter { (it.health?.steps ?: 0) > 0 }.mapNotNull { it.weather?.max })

    val blocks = listOfNotNull(
        nightMiddle?.let { limit ->
            compare(
                "Sleep on warm nights",
                "Warmer nights (${oneDecimal(limit)}° or more)",
                "Cooler nights",
                { w -> w.min?.let { it >= limit } },
                { it.health?.sleepMin?.toDouble() },
                { hm(it.roundToInt()) },
            )
        },
        dayMiddle?.let { limit ->
            compare(
                "Steps on hot days",
                "Hotter days (${oneDecimal(limit)}° or more)",
                "Milder days",
                { w -> w.max?.let { it >= limit } },
                { it.health?.steps?.toDouble() },
                { whole(it) },
            )
        },
        compare(
            "Steps on rainy days",
            "Rainy days (1 mm or more)",
            "Dry days",
            { w -> w.rain?.let { it >= 1.0 } },
            { it.health?.steps?.toDouble() },
            { whole(it) },
        ),
        compare(
            "Water on hot days",
            "Hot days (31° or more)",
            "Cooler days",
            { w -> w.max?.let { it >= 31.0 } },
            { it.waterMl?.toDouble() },
            { Format.litres(it.roundToInt()) },
        ),
    )
    Card(title = "Against Bowen's weather") {
        blocks.forEachIndexed { index, lines ->
            if (index > 0) Spacer(Modifier.height(12.dp))
            lines.forEachIndexed { i, line ->
                Text(
                    line,
                    color = if (i == 0) Palette.Text else Palette.Muted,
                    fontSize = if (i == 0) 14.sp else 13.sp,
                    fontWeight = if (i == 0) FontWeight.SemiBold else FontWeight.Normal,
                )
            }
        }
        Caption("Averages from days where both your data and Bowen's weather are known. With only a few weeks of data these are for fun, not proof.")
    }
}

// ---------- Workouts ----------

@Composable
private fun WorkoutsCard(log: HealthLog) {
    if (log.workouts.isEmpty()) return
    val zone = ZoneId.systemDefault()
    val stamp = DateTimeFormatter.ofPattern("EEE d MMM, h:mm a", Locale.ENGLISH)
    Card(title = "Recent workouts") {
        log.workouts.take(6).forEachIndexed { index, workout ->
            if (index > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(Palette.CardRaised))
            Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(workout.name, color = Palette.Text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    val started = try {
                        stamp.format(Instant.parse(workout.start).atZone(zone)).lowercase()
                    } catch (e: Exception) {
                        ""
                    }
                    Text(started, color = Palette.Muted, fontSize = 11.sp)
                }
                Text(hm(workout.minutes), color = Palette.Accent, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}
