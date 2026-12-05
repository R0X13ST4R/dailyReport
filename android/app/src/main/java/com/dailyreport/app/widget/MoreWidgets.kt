package com.dailyreport.app.widget

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalSize
import androidx.glance.action.ActionParameters
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.ColumnScope
import androidx.glance.layout.ContentScale
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxHeight
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.unit.ColorProvider
import coil.imageLoader
import coil.request.ImageRequest
import com.dailyreport.app.art.Art
import com.dailyreport.app.data.Format
import com.dailyreport.app.data.Headline
import com.dailyreport.app.data.Moon
import com.dailyreport.app.data.Report
import com.dailyreport.app.data.WaterStore
import com.dailyreport.app.data.Weather
import com.dailyreport.app.ui.Palette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.time.LocalDate

private val DpSize.isTiny get() = width < 110.dp || height < 60.dp
private val DpSize.isShort get() = height < 100.dp
private val DpSize.isWide get() = width >= 220.dp
private val DpSize.isTall get() = height >= 180.dp

/** Bitmap pixels for a picture shown at [dp] on screen: doubled so it stays sharp. */
private fun px(dp: Float): Int = (dp * 2).toInt().coerceIn(24, 1000)

// ---------- Water tracker ----------

/** Tapping the widget logs one 600 ml bottle. */
class AddWaterAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        WaterStore.add(context, WaterStore.SERVE_ML)
        updateWaterWidgets(context)
    }
}

class UndoWaterAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        WaterStore.add(context, -WaterStore.SERVE_ML)
        updateWaterWidgets(context)
    }
}

suspend fun updateWaterWidgets(context: Context) {
    try {
        WaterWidget().updateAll(context)
    } catch (e: Exception) {
        // Nothing to redraw, or the launcher is busy; the next refresh catches up.
    }
}

class WaterWidget : GlanceAppWidget() {
    override val sizeMode: SizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        provideContent {
            // Reading the change counter makes this redraw the moment a bottle is logged.
            val change by WaterStore.changes.collectAsState()
            val today = remember(change) { WaterStore.today(context) }
            val goal = remember(change) { WaterStore.goal(context) }
            val week = remember(change) { WaterStore.history(context, 7).map { it.ml } }
            val streak = remember(change) { WaterStore.streak(context) }
            val size = LocalSize.current
            WidgetFrame(compact = size.isTiny, onClick = actionRunCallback<AddWaterAction>()) {
                WaterContent(today, goal, week, streak, size)
            }
        }
    }
}

class WaterWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = WaterWidget()
}

@Composable
private fun ColumnScope.WaterContent(today: Int, goal: Int, week: List<Int>, streak: Int, size: DpSize) {
    val fraction = today.toFloat() / goal
    val reached = today >= goal
    val amountColor = if (reached) Palette.Calm else Palette.Text

    // 1x1: the glass filling up, with the total underneath.
    if (size.isTiny) {
        val side = (size.height.value - 34f).coerceAtLeast(20f)
        Image(
            provider = ImageProvider(Art.glass(fraction, px(side * 0.75f), px(side))),
            contentDescription = "Water glass",
            modifier = GlanceModifier.size(width = (side * 0.75f).dp, height = side.dp),
        )
        WidgetText(Format.litres(today), size = 12.sp, color = amountColor, bold = true)
        return
    }

    val glassHeight = if (size.isShort) size.height.value - 20f else minOf(size.height.value - 28f, 150f)
    val glassWidth = glassHeight * 0.72f
    Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Image(
            provider = ImageProvider(Art.glass(fraction, px(glassWidth), px(glassHeight))),
            contentDescription = "Water glass",
            modifier = GlanceModifier.size(width = glassWidth.dp, height = glassHeight.dp),
        )
        Spacer(GlanceModifier.width(10.dp))
        Column(modifier = GlanceModifier.defaultWeight()) {
            if (!size.isShort) WidgetLabel("Water today")
            WidgetText(Format.litres(today), size = if (size.isShort) 20.sp else 26.sp, color = amountColor, bold = true)
            WidgetText(
                if (reached) "Goal reached 🎉" else "of ${Format.litres(goal)} · ${(fraction * 100).toInt()}%",
                size = 12.sp,
                color = Palette.Muted,
            )
            if (!size.isShort && size.width >= 170.dp) {
                WidgetText("Tap to add ${WaterStore.SERVE_ML} ml", size = 11.sp, color = Palette.Accent)
            }
            if (size.isTall) WidgetText("Streak: $streak day${if (streak == 1) "" else "s"}", size = 11.sp, color = Palette.Muted)
        }
        // The undo button only appears when there is room to hit it without adding by mistake.
        if (size.isWide && !size.isShort) {
            WidgetText(
                "Undo",
                size = 12.sp,
                bold = true,
                modifier = GlanceModifier
                    .background(ColorProvider(Palette.CardRaised))
                    .cornerRadius(12.dp)
                    .padding(horizontal = 12.dp, vertical = 8.dp)
                    .clickable(actionRunCallback<UndoWaterAction>()),
            )
        }
    }
    if (size.isTall && size.isWide) {
        Spacer(GlanceModifier.height(8.dp))
        WidgetLabel("Last 7 days")
        val barsHeight = (size.height.value - glassHeight - 70f).coerceIn(30f, 160f)
        Image(
            provider = ImageProvider(Art.waterBars(week, goal, px(size.width.value - 24f), px(barsHeight))),
            contentDescription = "Water each day this week",
            contentScale = ContentScale.FillBounds,
            modifier = GlanceModifier.fillMaxWidth().height(barsHeight.dp),
        )
    }
}

// ---------- Moon ----------

class MoonWidget : GlanceAppWidget() {
    override val sizeMode: SizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val first = loadReport(context)
        provideContent {
            val moon = rememberReport(context, first)?.moon?.data
            val size = LocalSize.current
            WidgetFrame(compact = true) { MoonContent(moon, size) }
        }
    }
}

class MoonWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = MoonWidget()
}

@Composable
private fun ColumnScope.MoonContent(moon: Moon?, size: DpSize) {
    if (moon == null) {
        WidgetText("🌙", size = 22.sp)
        return
    }
    // The moon takes whatever room is left after the text lines that fit at this size.
    val lines = when {
        size.isTiny -> 0
        size.isTall -> 3
        size.isShort -> 0
        else -> 2
    }
    if (size.isShort && !size.isTiny) {
        // One row high: moon on the left, words on the right.
        val side = size.height.value - 18f
        Row(verticalAlignment = Alignment.CenterVertically) {
            Image(ImageProvider(Art.moon(moon.fraction, px(side))), moon.name, GlanceModifier.size(side.dp))
            Spacer(GlanceModifier.width(10.dp))
            Column {
                WidgetText(moon.name, size = 14.sp, bold = true)
                WidgetText("${moon.illumination}% lit · full in ${moon.daysToFull} d", size = 11.sp, color = Palette.Muted)
            }
        }
        return
    }
    val side = minOf(size.width.value - 20f, size.height.value - 20f - lines * 18f).coerceAtLeast(24f)
    Image(ImageProvider(Art.moon(moon.fraction, px(side))), moon.name, GlanceModifier.size(side.dp))
    if (lines >= 2) {
        WidgetText(moon.name, size = 13.sp, bold = true)
        WidgetText("${moon.illumination}% lit", size = 11.sp, color = Palette.Muted)
    }
    if (lines >= 3) {
        WidgetText("Full in ${moon.daysToFull} d · new in ${moon.daysToNew} d", size = 11.sp, color = Palette.Muted)
    }
}

// ---------- Sun ----------

class SunWidget : GlanceAppWidget() {
    override val sizeMode: SizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val first = loadReport(context)
        provideContent {
            val weather = rememberReport(context, first)?.weather?.data
            val size = LocalSize.current
            WidgetFrame(compact = true) { SunContent(weather, size) }
        }
    }
}

class SunWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = SunWidget()
}

@Composable
private fun ColumnScope.SunContent(weather: Weather?, size: DpSize) {
    // The saved report holds a week of sun times, so pick today's rather than the first.
    val today = weather?.daily?.firstOrNull { it.date == LocalDate.now().toString() } ?: weather?.daily?.firstOrNull()
    if (today == null) {
        WidgetText("☀️", size = 22.sp)
        return
    }
    val progress = Format.dayProgress(today.sunrise, today.sunset)
    if (size.isTiny) {
        val up = progress in 0f..1f
        WidgetText(if (up) "🌇" else "🌅", size = 18.sp)
        WidgetText(Format.clock(if (up) today.sunset else today.sunrise), size = 11.sp, bold = true)
        return
    }
    val textRoom = if (size.isShort) 18f else 40f
    val arcHeight = (size.height.value - 20f - textRoom).coerceAtLeast(24f)
    Image(
        provider = ImageProvider(Art.sunArc(progress, px(size.width.value - 20f), px(arcHeight))),
        contentDescription = "The sun's path today",
        contentScale = ContentScale.FillBounds,
        modifier = GlanceModifier.fillMaxWidth().height(arcHeight.dp),
    )
    Row(modifier = GlanceModifier.fillMaxWidth()) {
        WidgetText("🌅 ${Format.clock(today.sunrise)}", size = 12.sp, bold = true)
        Spacer(GlanceModifier.defaultWeight())
        WidgetText("🌇 ${Format.clock(today.sunset)}", size = 12.sp, bold = true)
    }
    if (!size.isShort) {
        WidgetText("${Format.dayLength(today.sunrise, today.sunset)} of daylight", size = 11.sp, color = Palette.Muted)
    }
}

// ---------- Beach check ----------

class BeachWidget : GlanceAppWidget() {
    override val sizeMode: SizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val first = loadReport(context)
        provideContent {
            val weather = rememberReport(context, first)?.weather?.data
            val size = LocalSize.current
            WidgetFrame(compact = size.isTiny || size.isShort) { BeachContent(weather, size) }
        }
    }
}

class BeachWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = BeachWidget()
}

/** A one-line call on today's beach conditions from rain, wind, swell and UV. */
private fun beachVerdict(weather: Weather): Pair<String, String> {
    val now = weather.current
    val today = weather.daily.firstOrNull()
    val gust = now.gustKmh ?: 0.0
    val waves = weather.sea?.waveHeightM ?: 0.0
    val uv = today?.uvMax ?: 0.0
    return when {
        now.icon == "storm" -> "⛈️" to "Storms about, stay off the water"
        (today?.rainChance ?: 0.0) >= 70 -> "🌧️" to "Wet one, maybe tomorrow"
        gust >= 50 || waves >= 1.5 -> "🌬️" to "Rough and windy"
        gust >= 35 -> "🪁" to "Breezy, good for a kite"
        uv >= 11 -> "🧴" to "Lovely, but extreme UV"
        else -> "🏖️" to "Great beach day"
    }
}

@Composable
private fun ColumnScope.BeachContent(weather: Weather?, size: DpSize) {
    if (weather == null) {
        WidgetText("🏖️", size = 22.sp)
        return
    }
    val (emoji, verdict) = beachVerdict(weather)
    val sea = weather.sea
    val today = weather.daily.firstOrNull()
    val water = sea?.temp?.let { "${it.toInt()}°" } ?: "–"
    if (size.isTiny) {
        WidgetText(emoji, size = 20.sp)
        WidgetText("🌊 $water", size = 12.sp, bold = true)
        return
    }
    if (size.isShort) {
        WidgetText("$emoji $verdict", size = 14.sp, bold = true)
        WidgetText("Water $water · waves ${sea?.waveHeightM ?: "–"} m · UV ${today?.uvMax?.toInt() ?: "–"}", size = 11.sp, color = Palette.Muted)
        return
    }
    WidgetLabel("Beach check")
    WidgetText(emoji, size = 28.sp)
    WidgetText(verdict, size = 15.sp, bold = true, maxLines = 2)
    WidgetText("🌊 Water $water · waves ${sea?.waveHeightM ?: "–"} m", size = 12.sp, color = Palette.Muted)
    WidgetText("☀️ UV ${today?.uvMax?.toInt() ?: "–"} ${today?.uvLabel.orEmpty()}", size = 12.sp, color = Palette.Muted)
    if (size.isTall || size.isWide) {
        WidgetText(
            "💨 ${weather.current.windKmh?.toInt() ?: "–"} km/h ${weather.current.windDir}, gusts ${weather.current.gustKmh?.toInt() ?: "–"}",
            size = 12.sp,
            color = Palette.Muted,
        )
    }
    // Marine stingers are in north Queensland waters roughly November to May.
    val month = LocalDate.now().monthValue
    if (size.isTall && (month >= 11 || month <= 5)) {
        WidgetText("🪼 Stinger season: wear a stinger suit", size = 12.sp, color = Palette.Warm, maxLines = 2)
    }
}

// ---------- News with pictures ----------

private const val NEWS_ROWS_MAX = 6

private class NewsStory(val headline: Headline, val picture: Bitmap?)

/** Downloads a story's picture at thumbnail size. Returns null on any failure. */
private suspend fun thumbnail(context: Context, url: String?, width: Int, height: Int): Bitmap? {
    if (url == null) return null
    return try {
        val request = ImageRequest.Builder(context).data(url).size(width, height).allowHardware(false).build()
        (context.imageLoader.execute(request).drawable as? BitmapDrawable)?.bitmap
    } catch (e: Exception) {
        null
    }
}

/** The top stories across all sections, one section at a time, with their pictures. */
private suspend fun loadStories(context: Context, report: Report?): List<NewsStory> {
    val groups = report?.news?.data?.groups.orEmpty()
    val depth = groups.maxOfOrNull { it.items.size } ?: 0
    val ordered = (0 until depth).flatMap { i -> groups.mapNotNull { it.items.getOrNull(i) } }
    // Stories with a picture go first so the widget is not mostly blank tiles.
    val picked = (ordered.filter { it.image != null } + ordered.filter { it.image == null }).take(NEWS_ROWS_MAX)
    return withContext(Dispatchers.IO) {
        picked.mapIndexed { index, headline ->
            // The first story may be shown large, so it gets a bigger picture.
            val (w, h) = if (index == 0) 640 to 360 else 220 to 160
            NewsStory(headline, withTimeoutOrNull(6000) { thumbnail(context, headline.image, w, h) })
        }
    }
}

class NewsWidget : GlanceAppWidget() {
    override val sizeMode: SizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val stories = loadStories(context, loadReport(context))
        provideContent {
            val size = LocalSize.current
            WidgetFrame(compact = false) { NewsContent(stories, size) }
        }
    }
}

class NewsWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = NewsWidget()
}

private fun openStory(headline: Headline) =
    actionStartActivity(Intent(Intent.ACTION_VIEW, Uri.parse(headline.link)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))

@Composable
private fun ColumnScope.NewsContent(stories: List<NewsStory>, size: DpSize) {
    if (stories.isEmpty()) {
        WidgetText(if (size.isTiny) "📰" else "Open the app to load the news", color = Palette.Muted, maxLines = 3)
        return
    }
    val lead = stories.first()

    // 1x1 or one row: the lead picture with its headline beside or below it.
    if (size.isTiny) {
        if (lead.picture != null) {
            Image(
                ImageProvider(lead.picture),
                lead.headline.title,
                GlanceModifier.fillMaxWidth().defaultWeight().cornerRadius(10.dp),
                ContentScale.Crop,
            )
        } else {
            WidgetText(lead.headline.title, size = 11.sp, maxLines = 4)
        }
        return
    }
    if (size.isShort) {
        NewsRow(lead, thumb = (size.height.value - 24f).coerceIn(30f, 64f), lines = 2)
        return
    }

    var used = 24f
    // Big enough: the lead story gets a large picture across the top.
    val showHero = size.isWide && size.height >= 230.dp && lead.picture != null
    if (showHero) {
        val heroHeight = (size.height.value * 0.38f).coerceIn(90f, 190f)
        Column(modifier = GlanceModifier.fillMaxWidth().clickable(openStory(lead.headline))) {
            Image(
                ImageProvider(lead.picture!!),
                lead.headline.title,
                GlanceModifier.fillMaxWidth().height(heroHeight.dp).cornerRadius(14.dp),
                ContentScale.Crop,
            )
            Spacer(GlanceModifier.height(4.dp))
            WidgetText(lead.headline.title, size = 14.sp, bold = true, maxLines = 2)
            WidgetText(lead.headline.source, size = 10.sp, color = Palette.Muted)
        }
        used += heroHeight + 62f
    } else {
        WidgetLabel("News")
        used += 14f
    }

    val rowHeight = if (size.isWide) 62f else 56f
    val rows = ((size.height.value - used) / rowHeight).toInt().coerceIn(if (showHero) 0 else 1, NEWS_ROWS_MAX)
    stories.drop(if (showHero) 1 else 0).take(rows).forEach { story ->
        Spacer(GlanceModifier.height(6.dp))
        NewsRow(story, thumb = if (size.isWide) 52f else 0f, lines = if (size.isWide) 2 else 3)
    }
}

/** One headline, with its picture on the left when the widget is wide enough for one. */
@Composable
private fun NewsRow(story: NewsStory, thumb: Float, lines: Int) {
    Row(
        modifier = GlanceModifier.fillMaxWidth().clickable(openStory(story.headline)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (thumb > 0f && story.picture != null) {
            Image(
                ImageProvider(story.picture),
                null,
                GlanceModifier.size(width = (thumb * 1.3f).dp, height = thumb.dp).cornerRadius(10.dp),
                ContentScale.Crop,
            )
            Spacer(GlanceModifier.width(8.dp))
        }
        Column(modifier = GlanceModifier.defaultWeight()) {
            WidgetText(story.headline.title, size = 12.sp, maxLines = lines)
            WidgetText(story.headline.source, size = 10.sp, color = Palette.Muted)
        }
    }
}
