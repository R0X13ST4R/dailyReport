package com.dailyreport.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dailyreport.app.art.Art
import com.dailyreport.app.data.Format
import com.dailyreport.app.data.Moon
import com.dailyreport.app.data.Report
import com.dailyreport.app.data.Section
import com.dailyreport.app.data.Warnings
import com.dailyreport.app.data.Weather

internal const val WEATHER_NOW = "Now"
internal const val WEATHER_CLIMATE = "Climate"
private const val WEATHER_FORECAST = "Forecast"
private const val WEATHER_SEA_SKY = "Sea & sky"
private val WEATHER_TOPICS = listOf(WEATHER_NOW, WEATHER_FORECAST, WEATHER_SEA_SKY, WEATHER_CLIMATE)

/** The weather in four topics along the top, like the news. The topics stay put while the page scrolls. */
@Composable
internal fun WeatherTab(report: Report, scroll: ScrollState, modifier: Modifier, notices: @Composable () -> Unit) {
    val topic = Shortcuts.weatherTopic
    // Each topic opens at its top.
    LaunchedEffect(topic) { scroll.scrollTo(0) }
    Column(modifier) {
        TopicBar(WEATHER_TOPICS, topic, onSelect = { Shortcuts.weatherTopic = it })
        Column(
            Modifier.fillMaxSize().verticalScroll(scroll).padding(horizontal = 20.dp).padding(top = 18.dp, bottom = PAGE_BOTTOM),
            verticalArrangement = Arrangement.spacedBy(34.dp),
        ) {
            notices()
            WeatherTopic(topic, report)
        }
    }
}

/** The sections of one topic. The first has no divider, because the topic bar's line is right above it. */
@Composable
private fun WeatherTopic(topic: String, report: Report) {
    val section = report.weather
    val weather = section?.data
    val moon = report.moon?.data
    if (weather == null && topic != WEATHER_CLIMATE) Card(title = "Bowen", stale = section?.stale ?: false, rule = false) { Unavailable() }
    if (weather != null && section?.stale == true) Text("Weather was not updated last night.", color = Palette.Warm, fontSize = 12.sp)
    when (topic) {
        WEATHER_FORECAST -> if (weather != null) {
            HourlyCard(weather, section?.fetchedAt, rule = false)
            ForecastCard(weather)
            RainCard(weather)
        }
        WEATHER_SEA_SKY -> {
            if (weather != null) SeaCard(weather, rule = false)
            SunCard(weather)
            MoonCard(moon)
        }
        WEATHER_CLIMATE -> {
            EnsoSection(report)
            EarthquakesCard(section?.fetchedAt)
        }
        else -> {
            if (weather != null) SkyHero(weather, moon?.fraction, rule = false)
            BomdOutCard()
            if (weather != null) DialsCard(weather)
        }
    }
}

@Composable
internal fun WarningsCard(section: Section<Warnings>) {
    val data = section.data
    val uri = LocalUriHandler.current
    val active = data != null && data.relevantCount > 0
    Card(title = "Bowen warnings & cyclones", stale = section.stale) {
        if (data == null) {
            Unavailable()
            return@Card
        }
        if (!active) {
            Text("All clear for Bowen", color = Palette.Calm, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
        } else {
            data.relevant.forEach { warning ->
                Text(
                    (if (warning.cyclone) "Cyclone: " else "") + warning.title,
                    color = Palette.Text,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.fillMaxWidth().clickable { uri.openUri(warning.link) }.padding(vertical = 4.dp),
                )
            }
        }
    }
}

@Composable
private fun DialsCard(weather: Weather) {
    val now = weather.current
    val today = weather.daily.firstOrNull()
    Card(title = "Right now") {
        Row(Modifier.fillMaxWidth()) {
            UvDial(today?.uvMax, today?.uvLabel, Modifier.weight(1f))
            WindDial(now.windKmh, now.windDeg, now.windDir, now.gustKmh, Modifier.weight(1f))
            HumidityDial(now.humidity, now.dewPoint, Modifier.weight(1f))
        }
        Spacer(Modifier.height(12.dp))
        StatRow(
            "Rain chance" to Format.percent(today?.rainChance),
            "Rain today" to Format.millimetres(today?.rainMm),
            "Pressure" to Format.whole(now.pressureHpa, "hPa"),
            "Cloud" to Format.percent(now.cloudCover),
        )
        Caption("UV is today's peak. The wind arrow shows where it is blowing from. A dew point above 21° feels muggy.")
    }
}

/** The colour key of the 24-hour line. The user chose 20 as the lowest and 35 as the highest. */
private val TEMP_COLORS = listOf(
    20.0 to Color(0xFF5AB4FF),
    23.5 to Color(0xFF2DD4BF),
    26.5 to Color(0xFF7BD389),
    28.5 to Color(0xFFFFD84D),
    30.5 to Color(0xFFFFA24A),
    33.0 to Color(0xFFFF6A3D),
    35.0 to Color(0xFFFF3B4E),
)

/** The colour for a temperature: blue when cool, through green and yellow, to red when hot. */
private fun tempColor(temp: Double): Color {
    val next = TEMP_COLORS.indexOfFirst { temp < it.first }
    if (next == -1) return TEMP_COLORS.last().second
    if (next == 0) return TEMP_COLORS.first().second
    val (from, cool) = TEMP_COLORS[next - 1]
    val (to, warm) = TEMP_COLORS[next]
    return lerp(cool, warm, ((temp - from) / (to - from)).toFloat())
}

/** Hour-by-hour columns with the temperature drawn as one continuous curve through them. */
@Composable
internal fun HourlyCard(weather: Weather, fetchedAt: String?, rule: Boolean = true) {
    val hours = Format.nextHours(weather.hourly, fetchedAt)
    if (hours.size < 2) return
    val temps = hours.map { it.temp ?: 0.0 }
    val low = temps.min()
    val high = maxOf(temps.max(), low + 1.0)
    val column = 58.dp
    val curveHeight = 54.dp

    Card(title = "Next 24 hours", rule = rule) {
        Box(Modifier.horizontalScroll(rememberScrollState())) {
            Canvas(Modifier.padding(top = 76.dp).width(column * hours.size).height(curveHeight)) {
                val step = size.width / hours.size
                fun x(i: Int) = step * i + step / 2
                fun y(v: Double) = (size.height * 0.85f - size.height * 0.7f * ((v - low) / (high - low))).toFloat()
                val line = Path()
                temps.forEachIndexed { i, v ->
                    if (i == 0) {
                        line.moveTo(x(i), y(v))
                    } else {
                        // Smooth the line between neighbouring hours.
                        val midX = (x(i - 1) + x(i)) / 2
                        line.cubicTo(midX, y(temps[i - 1]), midX, y(v), x(i), y(v))
                    }
                }
                val fill = Path().apply {
                    addPath(line)
                    lineTo(x(temps.lastIndex), size.height)
                    lineTo(x(0), size.height)
                    close()
                }
                // Each hour takes the colour of its own temperature, blending into the next.
                val colors = temps.map { tempColor(it) }
                val stops = colors.mapIndexed { i, color -> x(i) / size.width to color }.toTypedArray()
                drawPath(fill, Brush.horizontalGradient(*stops), alpha = 0.35f)
                drawPath(fill, Brush.verticalGradient(listOf(Color.Transparent, Palette.Background)))
                drawPath(line, Brush.horizontalGradient(*stops), style = Stroke(3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                temps.forEachIndexed { i, v -> drawCircle(colors[i], 3.5.dp.toPx(), Offset(x(i), y(v))) }
            }
            Row {
                hours.forEach { hour ->
                    Column(
                        Modifier
                            .width(column)
                            .padding(vertical = 4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(Format.hour(hour.time), color = Palette.Muted, fontSize = 12.sp)
                        WeatherIcon(hour.icon, night = !hour.isDay, size = 26.dp, modifier = Modifier.padding(vertical = 3.dp))
                        Text(Format.degrees(hour.temp), color = Palette.Text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.height(curveHeight))
                        Text("${Format.percent(hour.rainChance)}", color = Palette.Rain, fontSize = 11.sp)
                        Text(hour.windKmh?.let { "${it.toInt()} km/h" } ?: "", color = Palette.Muted, fontSize = 10.sp)
                    }
                }
            }
        }
        Caption("Swipe sideways to see more hours. The line's colour follows the temperature, from blue when cool to red when hot.")
    }
}

/** One row per day, with a bar showing where its low and high sit in the week's range. */
@Composable
private fun ForecastCard(weather: Weather) {
    val days = weather.daily
    if (days.isEmpty()) return
    val weekLow = days.minOf { it.min ?: 0.0 }
    val weekHigh = maxOf(days.maxOf { it.max ?: 0.0 }, weekLow + 1.0)
    Card(title = "7-day forecast") {
        days.forEach { day ->
            Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(Format.dayName(day.date), color = Palette.Text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.width(52.dp))
                Box(Modifier.width(34.dp)) { WeatherIcon(day.icon, night = false, size = 26.dp) }
                Text(
                    if ((day.rainChance ?: 0.0) >= 20) Format.percent(day.rainChance) else "",
                    color = Palette.Rain,
                    fontSize = 11.sp,
                    modifier = Modifier.width(36.dp),
                )
                Text(Format.degrees(day.min), color = Palette.Muted, fontSize = 14.sp, textAlign = TextAlign.End, modifier = Modifier.width(34.dp))
                Canvas(Modifier.weight(1f).height(8.dp).padding(horizontal = 8.dp)) {
                    val from = (((day.min ?: weekLow) - weekLow) / (weekHigh - weekLow)).toFloat()
                    val to = (((day.max ?: weekHigh) - weekLow) / (weekHigh - weekLow)).toFloat()
                    val mid = size.height / 2
                    drawLine(Palette.Track, Offset(0f, mid), Offset(size.width, mid), size.height, StrokeCap.Round)
                    drawLine(
                        Brush.horizontalGradient(listOf(Palette.Cool, Color(0xFFFFD257), Palette.Warm)),
                        Offset(size.width * from, mid),
                        Offset(maxOf(size.width * to, size.width * from + 1f), mid),
                        size.height,
                        StrokeCap.Round,
                    )
                }
                Text(Format.degrees(day.max), color = Palette.Text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.width(34.dp))
            }
        }
        Caption("Percentages are the chance of rain, shown when 20% or more.")
    }
}

@Composable
private fun RainCard(weather: Weather) {
    val rain = weather.rain ?: return
    Card(title = "Rainfall so far") {
        StatRow(
            "Last 7 days" to Format.millimetres(rain.last7Mm),
            "Last 30 days" to Format.millimetres(rain.last30Mm),
            "This month" to Format.millimetres(rain.monthToDateMm),
        )
        if (rain.history.isNotEmpty()) {
            Spacer(Modifier.height(12.dp))
            BarChart(
                values = rain.history.map { it.mm },
                color = Palette.Rain,
                startLabel = "30 days ago",
                middleLabel = rain.wettestDay?.let { "wettest day ${Format.millimetres(it.mm)}" } ?: "",
                endLabel = "yesterday",
            )
        }
        Caption("Estimated from weather-model data for the Bowen area, not a rain gauge.")
    }
}

/** The sun's arc for today, with the sun placed where it is now. */
/** Tonight's moon drawn at its exact phase, with the dates of the next four main phases. */
@Composable
internal fun MoonCard(moon: Moon?) {
    if (moon == null) return
    val context = LocalContext.current
    val texture = remember { Art.moonTexture(context) }
    val picture = remember(moon.fraction) { Art.moon(moon.fraction, 420, texture = texture) }
    Card(title = "Moon") {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Picture(picture, moon.name, Modifier.size(120.dp))
            Spacer(Modifier.width(16.dp))
            Column {
                Text(moon.name, color = Palette.Text, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Text("${moon.illumination}% lit · day ${moon.ageDays.toInt()} of 29", color = Palette.Muted, fontSize = 14.sp)
                Text(if (moon.waxing) "Growing towards full" else "Shrinking towards new", color = Palette.Muted, fontSize = 14.sp)
            }
        }
        if (moon.upcoming.isNotEmpty()) {
            Spacer(Modifier.height(14.dp))
            Row(Modifier.fillMaxWidth()) {
                moon.upcoming.forEach { phase ->
                    val fraction = when (phase.name) {
                        "New moon" -> 0.0
                        "First quarter" -> 0.25
                        "Full moon" -> 0.5
                        else -> 0.75
                    }
                    val small = remember(fraction) { Art.moon(fraction, 140, texture = texture) }
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        Picture(small, phase.name, Modifier.size(46.dp))
                        Text(phase.name.removeSuffix(" moon"), color = Palette.Text, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                        Text(Format.shortDate(phase.date), color = Palette.Muted, fontSize = 11.sp)
                    }
                }
            }
        }
        Caption("Shown as seen from Bowen: in the southern hemisphere the growing moon is lit on the left.")
    }
}
