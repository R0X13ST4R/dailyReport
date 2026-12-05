package com.dailyreport.app.ui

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dailyreport.app.data.Format
import com.dailyreport.app.data.Moon
import com.dailyreport.app.data.Report
import com.dailyreport.app.data.Section
import com.dailyreport.app.data.Warnings
import com.dailyreport.app.data.Weather

@Composable
internal fun WeatherTab(report: Report) {
    val section = report.weather
    val weather = section?.data
    report.warnings?.let { WarningsCard(it) }
    NowCard(section, detailed = true)
    if (weather != null) {
        HourlyCard(weather)
        ForecastCard(weather)
        RainCard(weather)
        SeaCard(weather)
    }
    SunMoonCard(weather, report.moon?.data)
}

@Composable
internal fun WarningsCard(section: Section<Warnings>, onClick: (() -> Unit)? = null) {
    val data = section.data
    val uri = LocalUriHandler.current
    val active = data != null && data.relevantCount > 0
    Card(
        title = "Warnings & cyclones",
        stale = section.stale,
        tint = if (active) Palette.Alert else null,
        onClick = onClick,
    ) {
        if (data == null) {
            Unavailable()
            return@Card
        }
        if (!active) {
            Text("All clear for the Bowen area", color = Palette.Calm, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
        } else {
            data.relevant.forEach { warning ->
                Text(
                    (if (warning.cyclone) "🌀 " else "⚠️ ") + warning.title,
                    color = Palette.Text,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.fillMaxWidth().clickable { uri.openUri(warning.link) }.padding(vertical = 4.dp),
                )
            }
        }
        val cyclones = if (data.cycloneCount == 0) "No current cyclone warnings" else "${data.cycloneCount} cyclone warning(s)"
        Text(
            "$cyclones · ${data.total} warnings across Queensland",
            color = Palette.Muted,
            fontSize = 13.sp,
            modifier = Modifier.padding(top = 6.dp).clickable { uri.openUri(data.page) },
        )
    }
}

@Composable
internal fun NowCard(section: Section<Weather>?, detailed: Boolean, onClick: (() -> Unit)? = null) {
    val data = section?.data
    Card(title = data?.location ?: "Bowen", stale = section?.stale ?: false, onClick = onClick) {
        if (data == null) {
            Unavailable()
            return@Card
        }
        val now = data.current
        val today = data.daily.firstOrNull()
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(Format.weatherEmoji(now.icon), fontSize = 44.sp)
            Spacer(Modifier.width(12.dp))
            Text(Format.degrees(now.temp), color = Palette.Text, fontSize = 56.sp, fontWeight = FontWeight.Light)
            Spacer(Modifier.width(14.dp))
            Column {
                Text(now.text, color = Palette.Text, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                Text("Feels like ${Format.degrees(now.feelsLike)}", color = Palette.Muted, fontSize = 14.sp)
                if (today != null) {
                    Text(
                        "High ${Format.degrees(today.max)} · Low ${Format.degrees(today.min)}",
                        color = Palette.Muted,
                        fontSize = 14.sp,
                    )
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        StatRow(
            "Rain chance" to Format.percent(today?.rainChance),
            "Rain today" to Format.millimetres(today?.rainMm),
            "Wind" to (now.windKmh?.let { "${it.toInt()} km/h ${now.windDir}" } ?: "–"),
            "UV" to (today?.uvMax?.let { "${it.toInt()} ${today?.uvLabel.orEmpty()}" } ?: "–"),
        )
        if (detailed) {
            Spacer(Modifier.height(12.dp))
            StatRow(
                "Gusts" to Format.whole(now.gustKmh, "km/h"),
                "Humidity" to Format.percent(now.humidity),
                "Dew point" to Format.degrees(now.dewPoint),
                "Pressure" to Format.whole(now.pressureHpa, "hPa"),
            )
            Caption("Cloud cover ${Format.percent(now.cloudCover)} · a dew point above 21° feels muggy")
        }
    }
}

@Composable
private fun HourlyCard(weather: Weather) {
    if (weather.hourly.isEmpty()) return
    Card(title = "Next 24 hours") {
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            weather.hourly.forEach { hour ->
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(Format.hour(hour.time), color = Palette.Muted, fontSize = 12.sp)
                    Text(Format.weatherEmoji(hour.icon), fontSize = 20.sp, modifier = Modifier.padding(vertical = 4.dp))
                    Text(Format.degrees(hour.temp), color = Palette.Text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    Text(Format.percent(hour.rainChance), color = Palette.Rain, fontSize = 11.sp)
                    Text(hour.windKmh?.let { "${it.toInt()} km/h" } ?: "", color = Palette.Muted, fontSize = 10.sp)
                }
            }
        }
        Caption("Temperature, chance of rain and wind speed for each hour. Swipe sideways for more.")
    }
}

@Composable
private fun ForecastCard(weather: Weather) {
    if (weather.daily.isEmpty()) return
    val maxRain = maxOf(5.0, weather.daily.maxOf { it.rainMm ?: 0.0 })
    Card(title = "7-day forecast") {
        Row(Modifier.fillMaxWidth()) {
            weather.daily.forEach { day ->
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(Format.dayName(day.date), color = Palette.Muted, fontSize = 12.sp, maxLines = 1)
                    Text(Format.weatherEmoji(day.icon), fontSize = 22.sp, modifier = Modifier.padding(vertical = 4.dp))
                    Text(Format.degrees(day.max), color = Palette.Text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    Text(Format.degrees(day.min), color = Palette.Muted, fontSize = 13.sp)
                    Box(Modifier.height(40.dp).padding(top = 6.dp), contentAlignment = Alignment.BottomCenter) {
                        val fraction = ((day.rainMm ?: 0.0) / maxRain).toFloat().coerceIn(0f, 1f)
                        Box(
                            Modifier
                                .width(12.dp)
                                .height((2 + 32 * fraction).dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(Palette.Rain.copy(alpha = if (fraction > 0f) 1f else 0.25f)),
                        )
                    }
                    Text(Format.percent(day.rainChance), color = Palette.Rain, fontSize = 11.sp)
                }
            }
        }
        Caption("Bars show expected rain; percentages show the chance of rain.")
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

@Composable
private fun SeaCard(weather: Weather) {
    val sea = weather.sea ?: return
    Card(title = "Sea off Bowen") {
        StatRow(
            "🌊 Water temp" to (sea.temp?.let { String.format(java.util.Locale.US, "%.1f°", it) } ?: "–"),
            "Waves" to (sea.waveHeightM?.let { String.format(java.util.Locale.US, "%.1f m", it) } ?: "–"),
            "Wave period" to (sea.wavePeriodS?.let { "${it.toInt()} s" } ?: "–"),
            "From" to (sea.waveDir ?: "–"),
        )
        Caption("Water at 26.5° or warmer can sustain tropical cyclones.")
    }
}

@Composable
internal fun SunMoonCard(weather: Weather?, moon: Moon?) {
    val today = weather?.daily?.firstOrNull()
    if (today == null && moon == null) return
    Card(title = "Sun & moon") {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Stat("🌅 Sunrise", today?.let { Format.clock(it.sunrise) } ?: "–")
            Stat("🌇 Sunset", today?.let { Format.clock(it.sunset) } ?: "–")
            Stat(
                "${Format.moonEmoji(moon?.name.orEmpty())} Moon",
                moon?.let { "${it.name} · ${it.illumination}%" } ?: "–",
            )
        }
        if (moon != null) {
            Caption("Full moon in ${moon.daysToFull} days · new moon in ${moon.daysToNew} days")
        }
    }
}
