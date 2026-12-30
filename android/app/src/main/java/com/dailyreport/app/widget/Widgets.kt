package com.dailyreport.app.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalSize
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.provideContent
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.ColumnScope
import androidx.glance.layout.ContentScale
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.size
import androidx.glance.layout.width
import com.dailyreport.app.data.Enso
import com.dailyreport.app.data.Format
import com.dailyreport.app.data.Report
import com.dailyreport.app.data.Warnings
import com.dailyreport.app.data.Weather
import com.dailyreport.app.ui.Palette

// Every widget redraws for the exact size it is given (SizeMode.Exact) and shows more as it
// grows. Sizes are in dp; on a Samsung home screen one grid cell is roughly 70 to 90 dp.

private const val NO_DATA = "Open the app to load the report"

private val DpSize.narrow get() = width < 110.dp
private val DpSize.wide get() = width >= 220.dp
private val DpSize.short get() = height < 100.dp
private val DpSize.tall get() = height >= 180.dp
private val DpSize.veryTall get() = height >= 280.dp
private val DpSize.tiny get() = narrow || height < 60.dp

/** How many extra text lines fit below [used] dp of fixed content. */
private fun DpSize.linesAfter(used: Int, lineHeight: Int = 20): Int =
    ((height.value - used) / lineHeight).toInt().coerceAtLeast(0)

// ---------- Bowen weather ----------

class WeatherWidget : GlanceAppWidget() {
    override val sizeMode: SizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val first = loadReport(context)
        provideContent {
            val report = rememberReport(context, first)
            val size = LocalSize.current
            WidgetFrame(compact = size.tiny || size.short) { WeatherContent(report?.weather?.let { s -> s.data?.let { it.copy(hourly = Format.nextHours(it.hourly, s.fetchedAt)) } }, size) }
        }
    }
}

class WeatherWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = WeatherWidget()
}

@Composable
private fun ColumnScope.WeatherContent(weather: Weather?, size: DpSize) {
    if (weather == null) {
        WidgetText(if (size.tiny) "–" else NO_DATA, color = Palette.Muted, maxLines = 3)
        return
    }
    val now = weather.current
    val today = weather.daily.firstOrNull()

    // 1x1: just the icon and temperature.
    if (size.tiny) {
        WidgetWeatherIcon(now.icon, !now.isDay, 24)
        WidgetText(Format.degrees(now.temp), size = 20.sp, bold = true)
        return
    }
    // One row high: everything on a single line.
    if (size.short) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            WidgetWeatherIcon(now.icon, !now.isDay, 28)
            Spacer(GlanceModifier.width(6.dp))
            WidgetText(Format.degrees(now.temp), size = 26.sp, bold = true)
            if (size.width >= 160.dp) {
                Spacer(GlanceModifier.width(10.dp))
                Column {
                    WidgetText(now.text, size = 13.sp)
                    if (today != null) {
                        WidgetText(
                            "${Format.degrees(today.max)} / ${Format.degrees(today.min)} · rain ${Format.percent(today.rainChance)}",
                            size = 11.sp,
                            color = Palette.Muted,
                        )
                    }
                }
            }
        }
        return
    }

    // Wide: two clear lines at the top. Icon, temperature and the sky on the left; today's
    // high, low and rain on the right. Wind, UV and humidity only when there is room to spare.
    if (size.wide) {
        Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            WidgetWeatherIcon(now.icon, !now.isDay, 44)
            Spacer(GlanceModifier.width(8.dp))
            WidgetText(Format.degrees(now.temp), size = 40.sp, bold = true)
            Spacer(GlanceModifier.width(12.dp))
            Column(modifier = GlanceModifier.defaultWeight()) {
                WidgetText(now.text, size = 16.sp, bold = true)
                WidgetText("Feels ${Format.degrees(now.feelsLike)}", size = 13.sp, color = Palette.Muted)
            }
            if (today != null) {
                Column(horizontalAlignment = Alignment.End) {
                    WidgetText("${Format.degrees(today.max)} / ${Format.degrees(today.min)}", size = 16.sp, bold = true)
                    WidgetText("Rain ${Format.percent(today.rainChance)}", size = 13.sp, color = Palette.Rain)
                }
            }
        }
        if (size.veryTall) {
            WidgetText(
                "Wind ${now.windKmh?.toInt() ?: "–"} km/h ${now.windDir} · UV ${today?.uvMax?.toInt() ?: "–"} · humidity ${Format.percent(now.humidity)}",
                size = 12.sp,
                color = Palette.Muted,
            )
        }
    } else {
        WidgetLabel("Bowen")
        Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            WidgetWeatherIcon(now.icon, !now.isDay, 32)
            Spacer(GlanceModifier.width(6.dp))
            WidgetText(Format.degrees(now.temp), size = 34.sp, bold = true)
        }
        WidgetText(now.text, size = 13.sp)
        if (today != null) {
            WidgetText(
                "${Format.degrees(today.max)} / ${Format.degrees(today.min)} · rain ${Format.percent(today.rainChance)}",
                size = 12.sp,
                color = Palette.Muted,
            )
        }
    }

    // Taller: a forecast strip, with as many days as the width allows.
    if (size.tall && weather.daily.size > 1) {
        Spacer(GlanceModifier.height(8.dp))
        val days = (size.width.value / 52).toInt().coerceIn(2, 7)
        Row(modifier = GlanceModifier.fillMaxWidth()) {
            weather.daily.take(days).forEach { day ->
                Column(modifier = GlanceModifier.defaultWeight(), horizontalAlignment = Alignment.CenterHorizontally) {
                    WidgetText(Format.dayName(day.date).take(3), size = 12.sp, color = Palette.Muted)
                    WidgetWeatherIcon(day.icon, false, 26)
                    WidgetText(Format.degrees(day.max), size = 14.sp, bold = true)
                    WidgetText(Format.degrees(day.min), size = 12.sp, color = Palette.Muted)
                    if (size.veryTall) WidgetText(Format.percent(day.rainChance), size = 10.sp, color = Palette.Rain)
                }
            }
        }
    }
    // Tallest: the next few hours as well.
    if (size.veryTall && weather.hourly.isNotEmpty()) {
        Spacer(GlanceModifier.height(8.dp))
        WidgetLabel("Coming hours")
        val step = 3
        val slots = (size.width.value / 52).toInt().coerceIn(2, 7)
        Row(modifier = GlanceModifier.fillMaxWidth()) {
            weather.hourly.filterIndexed { i, _ -> i % step == 0 }.take(slots).forEach { hour ->
                Column(modifier = GlanceModifier.defaultWeight(), horizontalAlignment = Alignment.CenterHorizontally) {
                    WidgetText(Format.hour(hour.time), size = 10.sp, color = Palette.Muted)
                    WidgetWeatherIcon(hour.icon, !hour.isDay, 20)
                    WidgetText(Format.degrees(hour.temp), size = 12.sp, bold = true)
                }
            }
        }
    }
}

// ---------- El Nino status ----------

class EnsoWidget : GlanceAppWidget() {
    override val sizeMode: SizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val first = loadReport(context)
        provideContent {
            val report = rememberReport(context, first)
            val size = LocalSize.current
            WidgetFrame(compact = size.tiny || size.short) { EnsoContent(report?.enso?.data, size) }
        }
    }
}

class EnsoWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = EnsoWidget()
}

@Composable
private fun ColumnScope.EnsoContent(enso: Enso?, size: DpSize) {
    if (enso == null) {
        WidgetText(if (size.tiny) "–" else NO_DATA, color = Palette.Muted, maxLines = 3)
        return
    }
    val color = widgetEnso(enso.status)
    val reading = "${Format.signed(enso.nino34.anom)} °C ${Format.trendArrow(enso.trend)}"

    // 1x1: the status word and the reading.
    if (size.tiny) {
        WidgetText(enso.status, size = 12.sp, color = color, bold = true, maxLines = 2)
        WidgetText(Format.signed(enso.nino34.anom), size = 16.sp, bold = true)
        return
    }
    if (size.short) {
        WidgetText(Format.ensoTitle(enso), size = 15.sp, color = color, bold = true)
        WidgetText("$reading ${enso.trend}", size = 12.sp, color = Palette.Muted)
        return
    }

    WidgetLabel("El Nino tracker")
    WidgetText(Format.ensoTitle(enso), size = if (size.wide) 20.sp else 17.sp, color = color, bold = true, maxLines = 2)
    WidgetText("$reading ${enso.trend}", size = 12.sp, color = Palette.Muted)

    val chartHeight = when {
        size.veryTall -> 110
        size.tall -> 70
        else -> 40
    }
    if (enso.nino34.history.size >= 2 && size.height >= 120.dp) {
        Spacer(GlanceModifier.height(4.dp))
        Image(
            provider = ImageProvider(
                sparkline(
                    points = enso.nino34.history,
                    color = color,
                    width = (size.width.value * 2).toInt().coerceIn(160, 900),
                    height = chartHeight * 2,
                    weeks = if (size.wide) 260 else 104,
                )
            ),
            contentDescription = "Nino 3.4 trend",
            contentScale = ContentScale.FillBounds,
            modifier = GlanceModifier.fillMaxWidth().height(chartHeight.dp),
        )
    }
    if (size.tall && size.wide) {
        Spacer(GlanceModifier.height(4.dp))
        WidgetText(
            "3-month ${Format.signed(enso.oni?.value)} °C · SOI ${Format.signed(enso.soi.latest?.value)} · ${enso.weeksInStatus} weeks",
            size = 12.sp,
            color = Palette.Muted,
        )
        val lines = size.linesAfter(used = 150 + chartHeight, lineHeight = 18).coerceAtMost(5)
        if (lines >= 2) WidgetText(enso.summary, size = 12.sp, maxLines = lines)
    }
}

// ---------- Warnings & cyclones ----------

class WarningsWidget : GlanceAppWidget() {
    override val sizeMode: SizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val first = loadReport(context)
        provideContent {
            val report = rememberReport(context, first)
            val size = LocalSize.current
            WidgetFrame(compact = size.tiny || size.short) { WarningsContent(report?.warnings?.data, size) }
        }
    }
}

class WarningsWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = WarningsWidget()
}

@Composable
private fun ColumnScope.WarningsContent(warnings: Warnings?, size: DpSize) {
    if (warnings == null) {
        WidgetText(if (size.tiny) "–" else NO_DATA, color = Palette.Muted, maxLines = 2)
        return
    }
    val count = warnings.relevantCount

    // 1x1: a tick, or a warning sign with the count.
    if (size.tiny) {
        WidgetText(if (count == 0) "OK" else "!", size = 20.sp, color = if (count == 0) Palette.Calm else Palette.Alert, bold = true)
        WidgetText(if (count == 0) "Clear" else "$count", size = 13.sp, color = if (count == 0) Palette.Calm else Palette.Alert, bold = true)
        return
    }
    if (!size.short) WidgetLabel("Bowen warnings")
    if (count == 0) {
        WidgetText("All clear for Bowen", size = 14.sp, color = Palette.Calm, bold = true, maxLines = 2)
        return
    }
    // Show as many warnings as the height allows; the last line says how many are left over.
    val room = if (size.short) 1 else (1 + size.linesAfter(used = 70, lineHeight = 38)).coerceAtMost(6)
    val shown = warnings.relevant.take(room)
    shown.forEachIndexed { index, warning ->
        val left = count - shown.size
        val suffix = if (index == shown.lastIndex && left > 0) "  (+$left more)" else ""
        WidgetText(
            (if (warning.cyclone) "Cyclone: " else "") + warning.title + suffix,
            size = 14.sp,
            color = Palette.Alert,
            bold = true,
            maxLines = if (size.short) 1 else 2,
        )
    }
}

// ---------- Daily summary ----------

class SummaryWidget : GlanceAppWidget() {
    override val sizeMode: SizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val first = loadReport(context)
        provideContent {
            val report = rememberReport(context, first)
            val size = LocalSize.current
            WidgetFrame(compact = size.tiny || size.short) { SummaryContent(report, size) }
        }
    }
}

class SummaryWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = SummaryWidget()
}

@Composable
private fun ColumnScope.SummaryContent(report: Report?, size: DpSize) {
    val weather = report?.weather?.data
    val enso = report?.enso?.data
    val warnings = report?.warnings?.data
    if (report == null) {
        WidgetText(if (size.tiny) "–" else NO_DATA, color = Palette.Muted, maxLines = 3)
        return
    }
    val temp = Format.degrees(weather?.current?.temp)
    val icon = weather?.current?.icon ?: "cloud"
    val night = weather?.current?.isDay == false
    val ensoColor = widgetEnso(enso?.status ?: "Neutral")
    val alertCount = warnings?.relevantCount ?: 0

    // 1x1: temperature, coloured dot for El Nino state, warning mark if any.
    if (size.tiny) {
        WidgetWeatherIcon(icon, night, 20)
        WidgetText(temp, size = 15.sp, bold = true)
        WidgetText(enso?.status ?: "", size = 11.sp, color = ensoColor, bold = true)
        if (alertCount > 0) WidgetText("! $alertCount", size = 11.sp, color = Palette.Alert, bold = true)
        return
    }
    // One row high: a single line of the essentials.
    if (size.short) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            WidgetWeatherIcon(icon, night, 26)
            Spacer(GlanceModifier.width(6.dp))
            WidgetText(temp, size = 20.sp, bold = true)
            Spacer(GlanceModifier.width(10.dp))
            Column {
                WidgetText(enso?.let { Format.ensoTitle(it) } ?: "", size = 13.sp, color = ensoColor, bold = true)
                WidgetText(
                    if (alertCount == 0) "No warnings for Bowen" else "$alertCount warning(s)",
                    size = 11.sp,
                    color = if (alertCount == 0) Palette.Muted else Palette.Alert,
                )
            }
        }
        return
    }

    // Narrow and tall: stack the sections. Wide: weather and El Nino side by side.
    if (size.wide) {
        Row(modifier = GlanceModifier.fillMaxWidth()) {
            Column(modifier = GlanceModifier.defaultWeight()) { SummaryWeather(weather) }
            Spacer(GlanceModifier.width(10.dp))
            Column(modifier = GlanceModifier.defaultWeight()) { SummaryEnso(enso) }
        }
    } else {
        SummaryWeather(weather)
        if (size.height >= 150.dp) {
            Spacer(GlanceModifier.height(6.dp))
            SummaryEnso(enso)
        }
    }
    val used = if (size.wide) 96 else 170
    if (size.height >= (used + 30).dp) {
        Spacer(GlanceModifier.height(6.dp))
        if (alertCount == 0) {
            WidgetText("All clear for Bowen", size = 13.sp, color = Palette.Calm, bold = true)
        } else {
            val first = warnings?.relevant?.firstOrNull()
            WidgetText(
                "${first?.title.orEmpty()}" + if (alertCount > 1) "  (+${alertCount - 1} more)" else "",
                size = 13.sp,
                color = Palette.Alert,
                bold = true,
            )
        }
    }
    // Headlines fill whatever height is left, one per two text lines.
    val headlineRoom = size.linesAfter(used = used + 60, lineHeight = 34).coerceAtMost(8)
    if (size.wide && headlineRoom > 0) {
        Spacer(GlanceModifier.height(6.dp))
        WidgetLabel("Headlines")
        val groups = report.news?.data?.groups.orEmpty()
        // Take the top story of each section first, then second stories, and so on.
        val depth = groups.maxOfOrNull { it.items.size } ?: 0
        val ordered = (0 until depth).flatMap { i -> groups.mapNotNull { it.items.getOrNull(i) } }
        if (ordered.isEmpty()) {
            WidgetText("No headlines yet", color = Palette.Muted)
        } else {
            ordered.take(headlineRoom).forEach { WidgetText("• ${it.title}", size = 12.sp, maxLines = 2) }
        }
    }
    Spacer(GlanceModifier.defaultWeight())
    if (size.height >= 150.dp) {
        val stale = Format.isStale(report.generatedAt)
        WidgetText(
            "Updated ${Format.updated(report.generatedAt)}" + if (stale) " · out of date" else "",
            size = 10.sp,
            color = if (stale) com.dailyreport.app.ui.TabAccents.Widget else Palette.Muted,
        )
    }
}

@Composable
private fun SummaryWeather(weather: Weather?) {
    WidgetLabel("Bowen")
    if (weather == null) {
        WidgetText("No weather yet", color = Palette.Muted)
        return
    }
    val today = weather.daily.firstOrNull()
    Row(verticalAlignment = Alignment.CenterVertically) {
        WidgetWeatherIcon(weather.current.icon, !weather.current.isDay, 26)
        Spacer(GlanceModifier.width(6.dp))
        WidgetText(Format.degrees(weather.current.temp), size = 24.sp, bold = true)
    }
    WidgetText(weather.current.text, size = 13.sp)
    if (today != null) {
        WidgetText(
            "${Format.degrees(today.max)} / ${Format.degrees(today.min)} · rain ${Format.percent(today.rainChance)}",
            size = 12.sp,
            color = Palette.Muted,
        )
    }
}

@Composable
private fun SummaryEnso(enso: Enso?) {
    WidgetLabel("El Nino tracker")
    if (enso == null) {
        WidgetText("No reading yet", color = Palette.Muted)
        return
    }
    WidgetText(Format.ensoTitle(enso), size = 17.sp, color = widgetEnso(enso.status), bold = true, maxLines = 2)
    WidgetText(
        "${Format.signed(enso.nino34.anom)} °C ${Format.trendArrow(enso.trend)} ${enso.trend}",
        size = 12.sp,
        color = Palette.Muted,
    )
}

/** One of the app's drawn weather symbols, at a size in dp. */
@Composable
private fun WidgetWeatherIcon(icon: String, night: Boolean, sizeDp: Int) {
    Image(
        provider = ImageProvider(com.dailyreport.app.art.WeatherIcons.draw(icon, night, sizeDp * 3)),
        contentDescription = null,
        modifier = GlanceModifier.size(sizeDp.dp),
    )
}
