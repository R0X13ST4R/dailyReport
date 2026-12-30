package com.dailyreport.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.dailyreport.app.art.Art
import com.dailyreport.app.art.WaterArt
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.ui.graphics.toArgb
import com.dailyreport.app.data.Format
import com.dailyreport.app.data.WaterStore
import com.dailyreport.app.data.WaterStats
import com.dailyreport.app.data.BowenHeat
import androidx.compose.runtime.produceState
import com.dailyreport.app.widget.updateWaterWidgets
import kotlinx.coroutines.launch
import java.time.format.TextStyle
import java.util.Locale

/** Everything the water screens show, read fresh from storage. */
internal class WaterState(
    val today: Int,
    val goal: Int,
    val week: List<WaterStore.Day>,
    val month: List<WaterStore.Day>,
    val streak: Int,
    val total: Int,
    val remindOn: Boolean,
    val remindFrom: Int,
    val remindTo: Int,
)

/** Reads the water log, and re-reads it after every change and whenever the app comes back. */
@Composable
internal fun rememberWater(): Pair<WaterState, (() -> Unit) -> Unit> {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var version by remember { mutableIntStateOf(0) }
    // Widget taps change the log while the app is in the background.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { version++ }
    val state = remember(version) {
        WaterState(
            today = WaterStore.today(context),
            goal = WaterStore.goal(context),
            week = WaterStore.history(context, 7),
            month = WaterStore.history(context, 30),
            streak = WaterStore.streak(context),
            total = WaterStore.total(context),
            remindOn = WaterStore.remindersOn(context),
            remindFrom = WaterStore.remindFrom(context),
            remindTo = WaterStore.remindTo(context),
        )
    }
    val change: (() -> Unit) -> Unit = { action ->
        action()
        version++
        scope.launch { updateWaterWidgets(context) }
    }
    return state to change
}

/** Today's drum with the add and undo buttons. */
@Composable
internal fun WaterTodayCard(water: WaterState, change: (() -> Unit) -> Unit) {
    val context = LocalContext.current
    val fraction = water.today.toFloat() / water.goal
    val glass = remember(water.today, water.goal) { Art.drum(fraction, 520, 600) }
    val left = (water.goal - water.today).coerceAtLeast(0)
    val serves = (left + WaterStore.SERVE_ML - 1) / WaterStore.SERVE_ML

    Card(title = "Water today", tint = if (fraction >= 1f) Palette.Calm else null) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Picture(glass, "Drum filled to ${(fraction * 100).toInt()} percent", Modifier.size(width = 148.dp, height = 170.dp))
            Spacer(Modifier.width(16.dp))
            Column {
                Text(Format.litres(water.today), color = Palette.Text, fontSize = 44.sp, fontWeight = FontWeight.Bold)
                Text("of ${Format.litres(water.goal)} · ${(fraction * 100).toInt()}%", color = Palette.Muted, fontSize = 15.sp)
                Text(
                    if (left == 0) "Goal reached" else "$serves more bottle${if (serves == 1) "" else "s"} to go",
                    color = if (left == 0) Palette.Calm else Palette.Accent,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
        }
        Spacer(Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button("+ ${WaterStore.SERVE_ML} ml", Palette.Accent, Palette.Background, Modifier.weight(2f)) {
                change { WaterStore.add(context, WaterStore.SERVE_ML) }
            }
            Button("Undo", Palette.Background, Palette.Text, Modifier.weight(1f)) {
                change { WaterStore.add(context, -WaterStore.SERVE_ML) }
            }
        }
        Caption("Tapping the water widget on your home screen also adds ${WaterStore.SERVE_ML} ml.")
    }

}

/** The 200 litre drum: every bottle ever logged pours into it. */
@Composable
internal fun DrumCard(water: WaterState) {
    // The long game: every bottle ever logged goes into a 200 L drum.
    val inDrum = water.total % WaterStore.BIG_DRUM_ML
    val drumsFilled = water.total / WaterStore.BIG_DRUM_ML
    Card(title = "The 200 litre drum") {
        Row(verticalAlignment = Alignment.CenterVertically) {
            val big = remember(inDrum) { Art.drum(inDrum.toFloat() / WaterStore.BIG_DRUM_ML, 400, 460) }
            Picture(big, "The 200 litre drum", Modifier.size(width = 104.dp, height = 120.dp))
            Spacer(Modifier.width(16.dp))
            Column {
                Text(
                    String.format(Locale.US, "%.1f of 200 L", inDrum / 1000.0),
                    color = Palette.Text,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Text("Drum number ${drumsFilled + 1} · $drumsFilled filled so far", color = Palette.Muted, fontSize = 14.sp)
                Text(
                    "${(WaterStore.BIG_DRUM_ML - inDrum + water.goal - 1) / water.goal} days to fill it at your goal",
                    color = Palette.Accent,
                    fontSize = 14.sp,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
        }
        Caption("Every bottle you log pours into this drum. All-time total: ${Format.litres(water.total)}.")
    }

}

@Composable
internal fun WeekCard(water: WaterState) {
    val context = LocalContext.current
    val accent = LocalAccent.current
    Card(title = "Last 7 days") {
        val bars = remember(water.week, water.goal, accent) {
            val days = water.week.mapIndexed { i, day ->
                WaterArt.Day(day.date.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.ENGLISH), day.ml, today = i == water.week.lastIndex)
            }
            WaterArt.bottleBars(context, days, water.goal, WaterStore.SERVE_ML, 1000, 560, accent.toArgb())
        }
        Picture(bars, "Water each day this week, in bottles", Modifier.fillMaxWidth().aspectRatio(1000f / 560f))
        Caption("Each block is one ${WaterStore.SERVE_ML} ml bottle. Green days reached the goal; the dashed line is the goal; today is outlined.")
    }
}

@Composable
internal fun MonthCard(water: WaterState) {
    Card(title = "Last 30 days") {
        val logged = water.month.filter { it.ml > 0 }
        val average = if (logged.isEmpty()) 0 else logged.sumOf { it.ml } / logged.size
        val hit = water.month.count { it.ml >= water.goal }
        StatRow(
            "Streak" to "${water.streak} day${if (water.streak == 1) "" else "s"}",
            "Goal reached" to "$hit of 30 days",
            "Daily average" to Format.litres(average),
        )
        Spacer(Modifier.height(12.dp))
        val accent = LocalAccent.current
        val context = LocalContext.current
        val bars = remember(water.month, water.goal, accent) {
            val days = water.month.mapIndexed { i, day -> WaterArt.Day("", day.ml, today = i == water.month.lastIndex) }
            WaterArt.bottleBars(context, days, water.goal, WaterStore.SERVE_ML, 1000, 300, accent.toArgb(), labels = false)
        }
        Picture(bars, "Water each day this month, in bottles", Modifier.fillMaxWidth().aspectRatio(1000f / 300f))
        Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
            Text("30 days ago", color = Palette.Muted, fontSize = 10.sp, modifier = Modifier.weight(1f))
            Text("today", color = Palette.Muted, fontSize = 10.sp)
        }
        Caption("The average counts only days with something logged.")
    }

}

@Composable
internal fun GoalCard(water: WaterState, change: (() -> Unit) -> Unit) {
    val context = LocalContext.current
    Card(title = "Daily goal") {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Button("−", Palette.Background, Palette.Text, Modifier.width(56.dp)) {
                change { WaterStore.setGoal(context, water.goal - WaterStore.SERVE_ML) }
            }
            Text(
                "${Format.litres(water.goal)}  (${water.goal / WaterStore.SERVE_ML} bottles)",
                color = Palette.Text,
                fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f),
            )
            Button("+", Palette.Background, Palette.Text, Modifier.width(56.dp)) {
                change { WaterStore.setGoal(context, water.goal + WaterStore.SERVE_ML) }
            }
        }
        Caption("Stored on this phone only. In hot, humid weather you need more than on a cool day.")
    }
}

@Composable
private fun Button(label: String, background: Color, textColor: Color, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Text(
        label,
        color = textColor,
        fontSize = 16.sp,
        fontWeight = FontWeight.Bold,
        textAlign = TextAlign.Center,
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(background)
            // A black button gets an outline, so it still reads as a button.
            .then(if (background == Palette.Background) Modifier.border(1.dp, Palette.Outline, RoundedCornerShape(16.dp)) else Modifier)
            .clickable(onClick = onClick)
            .padding(vertical = 14.dp),
    )
}

/** The compact water card on the Today tab; tapping it opens the Water tab. */
@Composable
internal fun WaterSummaryCard(onClick: () -> Unit) {
    val (water, _) = rememberWater()
    val fraction = water.today.toFloat() / water.goal
    val glass = remember(water.today, water.goal) { Art.drum(fraction, 190, 220) }
    Card(title = "Water today", onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Picture(glass, "Water drum", Modifier.size(width = 52.dp, height = 60.dp))
            Spacer(Modifier.width(14.dp))
            Column {
                Text(
                    "${Format.litres(water.today)} of ${Format.litres(water.goal)}",
                    color = Palette.Text,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    if (fraction >= 1f) "Goal reached" else "${(fraction * 100).toInt()}% · streak ${water.streak} days",
                    color = Palette.Muted,
                    fontSize = 13.sp,
                )
            }
        }
    }
}

/** The Water tab. Everything here is kept on the phone, so it works without a report. */
@Composable
internal fun WaterTab(report: com.dailyreport.app.data.Report?) {
    val (water, change) = rememberWater()
    val context = LocalContext.current
    val heat by produceState(emptyMap<java.time.LocalDate, Double>()) { value = BowenHeat.load(context) }
    val stats = remember(water, heat) {
        WaterStats(WaterStore.allDays(context), WaterStore.allTaps(context), water.goal, heat)
    }
    val todayMax = report?.weather?.data?.daily?.firstOrNull()?.max
    WaterTodayCard(water, change)
    YourDayCard(stats)
    WeekCard(water)
    HeatCard(stats, todayMax)
    NumbersCard(stats)
    BadgesCard(stats)
    WhenCard(stats)
    DrumCard(water)
    MonthCard(water)
    RemindersCard(water, change)
    GoalCard(water, change)
}
