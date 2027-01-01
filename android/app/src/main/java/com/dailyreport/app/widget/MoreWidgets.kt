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
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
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
import coil.imageLoader
import coil.request.ImageRequest
import com.dailyreport.app.art.Art
import com.dailyreport.app.data.Format
import com.dailyreport.app.data.Headline
import com.dailyreport.app.data.Moon
import com.dailyreport.app.data.MoonPhase
import com.dailyreport.app.data.Report
import com.dailyreport.app.data.Space
import com.dailyreport.app.data.WaterStore
import com.dailyreport.app.data.Weather
import com.dailyreport.app.ui.Palette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.time.Instant
import java.time.LocalDate
import java.time.temporal.ChronoUnit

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
        updateWaterStyles(context)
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
            val bigDrum = remember(change) { WaterStore.total(context) % WaterStore.BIG_DRUM_ML }
            val size = LocalSize.current
            WidgetFrame(compact = size.isTiny, onClick = actionRunCallback<AddWaterAction>()) {
                WaterContent(today, goal, week, streak, bigDrum, size)
            }
        }
    }
}

class WaterWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = WaterWidget()
}

@Composable
private fun ColumnScope.WaterContent(today: Int, goal: Int, week: List<Int>, streak: Int, bigDrum: Int, size: DpSize) {
    val fraction = today.toFloat() / goal
    val reached = today >= goal
    val amountColor = if (reached) Palette.Calm else Palette.Text

    // 1x1: the drum filling up, with the total underneath.
    if (size.isTiny) {
        val side = (size.height.value - 34f).coerceAtLeast(20f)
        Image(
            provider = ImageProvider(Art.drum(fraction, px(side * 0.85f), px(side))),
            contentDescription = "Water drum",
            modifier = GlanceModifier.size(width = (side * 0.85f).dp, height = side.dp),
        )
        WidgetText(Format.litres(today), size = 12.sp, color = amountColor, bold = true)
        return
    }

    val glassHeight = if (size.isShort) size.height.value - 20f else minOf(size.height.value - 28f, 150f)
    val glassWidth = glassHeight * 0.85f
    Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Image(
            provider = ImageProvider(Art.drum(fraction, px(glassWidth), px(glassHeight))),
            contentDescription = "Water drum",
            modifier = GlanceModifier.size(width = glassWidth.dp, height = glassHeight.dp),
        )
        Spacer(GlanceModifier.width(10.dp))
        Column(modifier = GlanceModifier.defaultWeight()) {
            if (!size.isShort) WidgetLabel("Water today")
            WidgetText(Format.litres(today), size = if (size.isShort) 20.sp else 26.sp, color = amountColor, bold = true)
            WidgetText(
                if (reached) "Goal reached" else "of ${Format.litres(goal)} · ${(fraction * 100).toInt()}%",
                size = 12.sp,
                color = Palette.Muted,
            )
            if (!size.isShort && size.width >= 170.dp) {
                WidgetText("Tap to add ${WaterStore.SERVE_ML} ml", size = 11.sp, color = com.dailyreport.app.ui.TabAccents.Water)
            }
            if (size.isTall) WidgetText("Streak: $streak day${if (streak == 1) "" else "s"}", size = 11.sp, color = Palette.Muted)
            if (size.isTall) WidgetText("200 L drum: ${Format.litres(bigDrum)}", size = 11.sp, color = Palette.Muted)
        }
        // The undo button only appears when there is room to hit it without adding by mistake.
        if (size.isWide && !size.isShort) {
            WidgetText(
                "Undo",
                size = 12.sp,
                bold = true,
                modifier = GlanceModifier
                    .padding(horizontal = 12.dp, vertical = 8.dp)
                    .clickable(actionRunCallback<UndoWaterAction>()),
            )
        }
    }
    if (size.isTall && size.isWide) {
        Spacer(GlanceModifier.height(8.dp))
        WidgetLabel("Last 7 days")
        val barsHeight = (size.height.value - glassHeight - 60f).coerceIn(40f, 220f)
        val context = LocalContext.current
        val days = week.mapIndexed { i, ml ->
            val date = LocalDate.now().minusDays((week.lastIndex - i).toLong())
            com.dailyreport.app.art.WaterArt.Day(date.dayOfWeek.getDisplayName(java.time.format.TextStyle.SHORT, java.util.Locale.ENGLISH).take(1), ml, today = i == week.lastIndex)
        }
        Image(
            provider = ImageProvider(
                com.dailyreport.app.art.WaterArt.bottleBars(context, days, goal, WaterStore.SERVE_ML, px(size.width.value - 24f) * 5 / 4, px(barsHeight) * 5 / 4, com.dailyreport.app.ui.TabAccents.Water.toArgb())
            ),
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

/** The moon on the days before and after today, oldest first, with today larger in the middle. */
@Composable
private fun MoonStrip(size: DpSize) {
    val texture = Art.moonTexture(LocalContext.current)
    val now = Instant.now()
    val today = LocalDate.now()
    val eachSide = when {
        size.width >= 330.dp -> 3
        size.width >= 230.dp -> 2
        else -> 1
    }
    val twoLines = size.height >= 80.dp
    val todaySide = (size.height.value - 16f - (if (twoLines) 30f else 15f)).coerceIn(24f, 60f)
    val otherSide = todaySide * 0.76f
    val slot = ((size.width.value - 16f - TODAY_WIDTH) / (eachSide * 2)).dp

    Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom, horizontalAlignment = Alignment.CenterHorizontally) {
        for (day in -eachSide..eachSide) {
            val phase = MoonPhase(now.plus(day.toLong(), ChronoUnit.DAYS))
            val isToday = day == 0
            val side = if (isToday) todaySide else otherSide
            Column(GlanceModifier.width(if (isToday) TODAY_WIDTH.dp else slot), horizontalAlignment = Alignment.CenterHorizontally) {
                Image(
                    ImageProvider(Art.moon(phase.fraction, px(side) * 3 / 2, texture = texture)),
                    phase.name,
                    GlanceModifier.size(side.dp),
                )
                WidgetText(
                    if (isToday) phase.name else today.plusDays(day.toLong()).dayOfWeek.getDisplayName(java.time.format.TextStyle.SHORT, java.util.Locale.ENGLISH),
                    size = 10.sp,
                    color = if (day < 0) Palette.Muted else Palette.Text,
                    bold = isToday,
                )
                if (twoLines) WidgetText("${phase.illumination}%" + if (isToday) " lit" else "", size = 10.sp, color = Palette.Muted)
            }
        }
    }
}

/** Room for today's moon and the longest phase name under it, in dp. */
private const val TODAY_WIDTH = 94f

@Composable
private fun ColumnScope.MoonContent(moon: Moon?, size: DpSize) {
    // One row high with room either side: the days around today as well.
    if (size.isShort && !size.isTiny && size.width >= 170.dp) {
        MoonStrip(size)
        return
    }
    if (moon == null) {
        WidgetText("–", size = 22.sp, color = Palette.Muted)
        return
    }
    val texture = Art.moonTexture(LocalContext.current)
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
            Image(ImageProvider(Art.moon(moon.fraction, px(side), texture = texture)), moon.name, GlanceModifier.size(side.dp))
            Spacer(GlanceModifier.width(10.dp))
            Column {
                WidgetText(moon.name, size = 14.sp, bold = true)
                WidgetText("${moon.illumination}% lit · full in ${moon.daysToFull} d", size = 11.sp, color = Palette.Muted)
            }
        }
        return
    }
    val side = minOf(size.width.value - 20f, size.height.value - 20f - lines * 18f).coerceAtLeast(24f)
    Image(ImageProvider(Art.moon(moon.fraction, px(side), texture = texture)), moon.name, GlanceModifier.size(side.dp))
    if (lines >= 2) {
        WidgetText(moon.name, size = 13.sp, bold = true)
        WidgetText("${moon.illumination}% lit", size = 11.sp, color = Palette.Muted)
    }
    if (lines >= 3) {
        WidgetText("Full in ${moon.daysToFull} d · new in ${moon.daysToNew} d", size = 11.sp, color = Palette.Muted)
    }
}

// ---------- Space tonight ----------

class SpaceWidget : GlanceAppWidget() {
    override val sizeMode: SizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val first = loadReport(context)
        provideContent {
            val space = rememberReport(context, first)?.space?.data
            val size = LocalSize.current
            WidgetFrame(compact = size.isTiny || size.isShort) { SpaceContent(space, size) }
        }
    }
}

class SpaceWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = SpaceWidget()
}

@Composable
private fun ColumnScope.SpaceContent(space: Space?, size: DpSize) {
    if (space == null) {
        WidgetText(if (size.isTiny) "–" else "Open the app to load space data", color = Palette.Muted, maxLines = 3)
        return
    }
    val launch = space.launches.firstOrNull { !Format.isPast(it.net) }
    val pass = space.iss.firstOrNull { !Format.isPast(it.iso) }
    val planets = space.planets.filter { it.visible }

    // 1x1: a rocket and how long until the next launch.
    if (size.isTiny) {
        WidgetLabel("Launch")
        WidgetText(launch?.let { Format.countdown(it.net).removePrefix("in ") } ?: "–", size = 11.sp, bold = true, maxLines = 2)
        return
    }
    if (size.isShort) {
        WidgetText("${launch?.name ?: "No launch listed"} ${launch?.let { Format.countdown(it.net) }.orEmpty()}", size = 13.sp, bold = true)
        WidgetText(
            pass?.let { "Station pass ${it.day}, ${it.start}" } ?: "No station passes soon",
            size = 11.sp,
            color = Palette.Muted,
        )
        return
    }

    WidgetLabel("Space tonight")
    if (launch != null) {
        WidgetText("${launch.name}", size = 14.sp, bold = true)
        WidgetText("${Format.countdown(launch.net)} · ${launch.provider}", size = 11.sp, color = com.dailyreport.app.ui.TabAccents.Space)
    }
    Spacer(GlanceModifier.height(4.dp))
    if (pass != null) {
        WidgetText("Station: ${pass.day}, ${pass.start}", size = 13.sp, bold = true)
        WidgetText("${pass.from} to ${pass.to}, ${pass.maxElevation}° high · ${pass.brightness}", size = 11.sp, color = Palette.Muted)
    } else {
        WidgetText("No station passes soon", size = 12.sp, color = Palette.Muted)
    }
    if (size.height >= 140.dp) {
        Spacer(GlanceModifier.height(4.dp))
        WidgetText(
            if (planets.isEmpty()) "No planets visible tonight" else planets.joinToString(", ") { it.name },
            size = 12.sp,
            maxLines = 2,
        )
    }
    if (size.isTall) {
        space.weather?.let {
            Spacer(GlanceModifier.height(4.dp))
            WidgetText("Kp ${it.kp} · ${it.level}", size = 12.sp, color = if (it.kp >= 5) com.dailyreport.app.ui.TabAccents.Widget else Palette.Muted)
        }
        space.asteroids?.closest?.let {
            WidgetText("${it.name}: ${it.lunarDistances} Moon-distances", size = 12.sp, color = Palette.Muted)
        }
        space.showers.firstOrNull()?.let {
            WidgetText("${it.name} in ${it.inDays} days", size = 12.sp, color = Palette.Muted)
        }
        space.crew?.let { WidgetText("${it.count} people in space", size = 12.sp, color = Palette.Muted) }
    }
}

// ---------- News with pictures ----------

private const val NEWS_ROWS_MAX = 6

private class NewsStory(val headline: Headline, val picture: Bitmap?)

/** Downloads a story's picture at thumbnail size. Returns null on any failure. */
internal suspend fun thumbnail(context: Context, url: String?, width: Int, height: Int): Bitmap? {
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
        WidgetText(if (size.isTiny) "–" else "Open the app to load the news", color = Palette.Muted, maxLines = 3)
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
