package com.dailyreport.app.widget

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.Action
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ContentScale
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.unit.ColorProvider
import com.dailyreport.app.art.WaterArt
import com.dailyreport.app.data.Format
import com.dailyreport.app.data.WaterStore
import com.dailyreport.app.ui.MainActivity
import com.dailyreport.app.ui.Palette
import com.dailyreport.app.ui.TabAccents
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

// Extra water widget styles to try side by side: Ring, Week, Bottles and Dashboard.

// The blue of the water in the drum, rather than the Water tab's teal.
private val ACCENT = androidx.compose.ui.graphics.Color(0xFF4CA6FF)
private val CLOCK: DateTimeFormatter = DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH)

/** Bitmap pixels for [dp]: doubled so pictures stay sharp. */
private fun px(dp: Float): Int = (dp * 2.5f).toInt().coerceIn(24, 1400)

/** Everything a water widget shows, read fresh after each change. */
private class WaterNow(context: Context) {
    val today = WaterStore.today(context)
    val goal = WaterStore.goal(context)
    val week = WaterStore.history(context, 7)
    val streak = WaterStore.streak(context)
    val taps: List<LocalTime> = WaterStore.tapsOn(context, LocalDate.now())
    val fraction = today.toFloat() / goal
    val bottles = today / WaterStore.SERVE_ML
    val goalBottles = (goal + WaterStore.SERVE_ML - 1) / WaterStore.SERVE_ML
    val left = (goal - today).coerceAtLeast(0)
}

@Composable
private fun rememberWaterNow(context: Context): WaterNow {
    val change by WaterStore.changes.collectAsState()
    return remember(change) { WaterNow(context) }
}

private fun openWater(context: Context): Action = actionStartActivity(
    Intent(context, MainActivity::class.java)
        .putExtra(MainActivity.EXTRA_OPEN, MainActivity.OPEN_WATER)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
)

/** A button: a coloured pill, or just its word on the black when not [filled]. */
@Composable
private fun Pill(label: String, filled: Boolean, action: Action, modifier: GlanceModifier = GlanceModifier) {
    Box(
        modifier
            .background(ColorProvider(if (filled) ACCENT else Palette.Background))
            .cornerRadius(18.dp)
            .padding(horizontal = 14.dp, vertical = 8.dp)
            .clickable(action),
        contentAlignment = Alignment.Center,
    ) {
        WidgetText(label, size = 13.sp, color = if (filled) Palette.Background else Palette.Text, bold = true)
    }
}

@Composable
private fun Buttons(modifier: GlanceModifier = GlanceModifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Pill("+ ${WaterStore.SERVE_ML} ml", true, actionRunCallback<AddWaterAction>())
        Spacer(GlanceModifier.width(8.dp))
        Pill("Undo", false, actionRunCallback<UndoWaterAction>())
    }
}

@Composable
private fun WeekBars(context: Context, water: WaterNow, widthDp: Float, heightDp: Float, labels: Boolean = true) {
    val days = water.week.mapIndexed { i, day ->
        val name = day.date.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.ENGLISH).take(if (widthDp < 220f) 1 else 3)
        WaterArt.Day(name, day.ml, today = i == water.week.lastIndex)
    }
    Image(
        provider = ImageProvider(WaterArt.bottleBars(context, days, water.goal, WaterStore.SERVE_ML, px(widthDp), px(heightDp), ACCENT.toArgb(), labels)),
        contentDescription = "Water each day this week, in bottles",
        contentScale = ContentScale.FillBounds,
        modifier = GlanceModifier.fillMaxWidth().height(heightDp.dp),
    )
}

private fun lastBottle(water: WaterNow): String =
    water.taps.maxOrNull()?.let { "last bottle ${it.format(CLOCK).lowercase(Locale.ENGLISH)}" } ?: "no bottles yet today"

// ---------- Ring ----------

/** A progress ring with today's litres in the middle and the two buttons under it. */
class WaterRingWidget : GlanceAppWidget() {
    override val sizeMode: SizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        provideContent {
            val water = rememberWaterNow(context)
            val size = LocalSize.current
            WidgetFrame(compact = true, onClick = openWater(context)) {
                val showButtons = size.height >= 150.dp && size.width >= 150.dp
                val side = (minOf(size.width.value - 16f, size.height.value - if (showButtons) 64f else 16f)).coerceAtLeast(40f)
                Image(
                    provider = ImageProvider(
                        WaterArt.ring(LocalContext.current, water.fraction, px(side), ACCENT.toArgb(), Format.litres(water.today), "${(water.fraction * 100).toInt()}% of ${Format.litres(water.goal)}")
                    ),
                    contentDescription = "Water today",
                    modifier = GlanceModifier.size(side.dp),
                )
                if (showButtons) {
                    Spacer(GlanceModifier.height(6.dp))
                    Buttons()
                }
            }
        }
    }
}

class WaterRingWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = WaterRingWidget()
}

// ---------- Week ----------

/** Today's total and buttons on top, the week's bottle bars filling the rest. */
class WaterWeekWidget : GlanceAppWidget() {
    override val sizeMode: SizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        provideContent {
            val water = rememberWaterNow(context)
            val size = LocalSize.current
            WidgetFrame(onClick = openWater(context)) {
                Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(GlanceModifier.defaultWeight()) {
                        WidgetText(Format.litres(water.today), size = 24.sp, color = if (water.today >= water.goal) Palette.Calm else Palette.Text, bold = true)
                        WidgetText(
                            if (water.left == 0) "Goal reached · streak ${water.streak}" else "${Format.litres(water.left)} to go · ${water.goalBottles - water.bottles} more bottles",
                            size = 11.sp,
                            color = Palette.Muted,
                        )
                    }
                    if (size.width >= 200.dp) Buttons()
                }
                Spacer(GlanceModifier.height(8.dp))
                val barsHeight = (size.height.value - 78f).coerceIn(40f, 400f)
                WeekBars(LocalContext.current, water, size.width.value - 24f, barsHeight)
            }
        }
    }
}

class WaterWeekWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = WaterWeekWidget()
}

// ---------- Bottles ----------

/** A row of bottles for the day's goal, filled as they are drunk. Tap anywhere to add one. */
class WaterBottlesWidget : GlanceAppWidget() {
    override val sizeMode: SizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        provideContent {
            val water = rememberWaterNow(context)
            val size = LocalSize.current
            WidgetFrame(onClick = actionRunCallback<AddWaterAction>()) {
                Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    WidgetText("${water.bottles} of ${water.goalBottles} bottles", size = 15.sp, bold = true, modifier = GlanceModifier.defaultWeight())
                    WidgetText(Format.litres(water.today), size = 15.sp, color = ACCENT, bold = true)
                }
                val bottleHeight = (size.height.value - 66f).coerceIn(24f, 140f)
                Spacer(GlanceModifier.height(6.dp))
                Image(
                    provider = ImageProvider(WaterArt.bottles(water.bottles, water.goalBottles, px(size.width.value - 24f), px(bottleHeight), ACCENT.toArgb())),
                    contentDescription = "${water.bottles} bottles today",
                    contentScale = ContentScale.FillBounds,
                    modifier = GlanceModifier.fillMaxWidth().height(bottleHeight.dp),
                )
                Spacer(GlanceModifier.height(4.dp))
                WidgetText("Tap to add ${WaterStore.SERVE_ML} ml · ${lastBottle(water)}", size = 10.sp, color = Palette.Muted)
            }
        }
    }
}

class WaterBottlesWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = WaterBottlesWidget()
}

// ---------- Dashboard ----------

/** Ring and figures on top, the week's bars under them, buttons at the bottom. */
class WaterDashboardWidget : GlanceAppWidget() {
    override val sizeMode: SizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        provideContent {
            val water = rememberWaterNow(context)
            val size = LocalSize.current
            val glance = LocalContext.current
            WidgetFrame(onClick = openWater(context)) {
                val ringSide = (size.height.value * 0.36f).coerceIn(60f, 140f)
                Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Image(
                        provider = ImageProvider(WaterArt.ring(glance, water.fraction, px(ringSide), ACCENT.toArgb(), Format.litres(water.today), "${(water.fraction * 100).toInt()}%")),
                        contentDescription = "Water today",
                        modifier = GlanceModifier.size(ringSide.dp),
                    )
                    Spacer(GlanceModifier.width(12.dp))
                    Column(GlanceModifier.defaultWeight()) {
                        WidgetLabel("Water today")
                        WidgetText(
                            if (water.left == 0) "Goal reached" else "${Format.litres(water.left)} to go",
                            size = 16.sp,
                            color = if (water.left == 0) Palette.Calm else Palette.Text,
                            bold = true,
                        )
                        WidgetText("Streak ${water.streak} day${if (water.streak == 1) "" else "s"}", size = 11.sp, color = Palette.Muted)
                        WidgetText(lastBottle(water), size = 11.sp, color = Palette.Muted)
                    }
                }
                Spacer(GlanceModifier.height(8.dp))
                val barsHeight = (size.height.value - ringSide - 90f).coerceIn(40f, 360f)
                WeekBars(glance, water, size.width.value - 24f, barsHeight)
                Spacer(GlanceModifier.height(6.dp))
                Buttons()
            }
        }
    }
}

class WaterDashboardWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = WaterDashboardWidget()
}

/** Redraws every water style after a change. */
suspend fun updateWaterStyles(context: Context) {
    WaterRingWidget().updateAll(context)
    WaterWeekWidget().updateAll(context)
    WaterBottlesWidget().updateAll(context)
    WaterDashboardWidget().updateAll(context)
}
