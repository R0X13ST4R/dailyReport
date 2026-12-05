package com.dailyreport.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dailyreport.app.data.Enso
import com.dailyreport.app.data.Format
import com.dailyreport.app.data.Moon
import com.dailyreport.app.data.News
import com.dailyreport.app.data.Report
import com.dailyreport.app.data.Section
import com.dailyreport.app.data.Warnings
import com.dailyreport.app.data.Weather

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReportScreen(report: Report?, refreshing: Boolean, error: String?, onRefresh: () -> Unit) {
    PullToRefreshBox(
        isRefreshing = refreshing,
        onRefresh = onRefresh,
        modifier = Modifier.fillMaxSize().background(Palette.Background).safeDrawingPadding(),
    ) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Header(report, error)
            if (report == null) {
                Card {
                    Text(
                        if (refreshing) "Downloading the first report…" else "No report yet. Pull down to refresh.",
                        color = Palette.Muted,
                    )
                }
            } else {
                report.warnings?.let { WarningsCard(it) }
                report.weather?.let { WeatherCard(it) }
                report.weather?.data?.let { ForecastCard(it) }
                report.enso?.let { EnsoCard(it) }
                SunMoonCard(report.weather?.data, report.moon?.data)
                report.news?.let { NewsCards(it) }
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
private fun Header(report: Report?, error: String?) {
    Column {
        Text(Format.today(), color = Palette.Text, fontSize = 24.sp, fontWeight = FontWeight.Bold)
        Text("Updated ${Format.updated(report?.generatedAt)}", color = Palette.Muted, fontSize = 13.sp)
        if (report != null && Format.isStale(report.generatedAt)) {
            Notice("This report is more than ${Format.STALE_AFTER_HOURS} hours old.")
        }
        if (error != null) Notice("Could not refresh: $error")
    }
}

@Composable
private fun Notice(text: String) {
    Text(
        text,
        color = Palette.Warm,
        fontSize = 13.sp,
        modifier = Modifier
            .padding(top = 8.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(Palette.Warm.copy(alpha = 0.12f))
            .padding(horizontal = 10.dp, vertical = 6.dp),
    )
}

@Composable
private fun Card(
    title: String? = null,
    stale: Boolean = false,
    border: Color? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(border?.copy(alpha = 0.16f) ?: Palette.Card)
            .padding(16.dp),
    ) {
        if (title != null) {
            Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    title.uppercase(),
                    color = Palette.Muted,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
                if (stale) Text("not updated last night", color = Palette.Warm, fontSize = 11.sp)
            }
        }
        content()
    }
}

@Composable
private fun Unavailable() {
    Text("Not available yet.", color = Palette.Muted, fontSize = 14.sp)
}

@Composable
private fun WarningsCard(section: Section<Warnings>) {
    val data = section.data
    val uri = LocalUriHandler.current
    val active = data != null && data.relevantCount > 0
    Card(
        title = "Warnings & cyclones",
        stale = section.stale,
        border = if (active) Palette.Alert else null,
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
private fun WeatherCard(section: Section<Weather>) {
    val data = section.data
    Card(title = data?.location ?: "Bowen", stale = section.stale) {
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
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Stat("Rain chance", Format.percent(today?.rainChance))
            Stat("Rain today", Format.millimetres(today?.rainMm))
            Stat("Wind", now.windKmh?.let { "${it.toInt()} km/h ${now.windDir}" } ?: "–")
            Stat("UV", today?.uvMax?.let { "${it.toInt()} ${today?.uvLabel.orEmpty()}" } ?: "–")
        }
    }
}

@Composable
private fun Stat(label: String, value: String) {
    Column {
        Text(label, color = Palette.Muted, fontSize = 11.sp)
        Text(value, color = Palette.Text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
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
        Text(
            "Bars show expected rain; percentages show the chance of rain.",
            color = Palette.Muted,
            fontSize = 11.sp,
            modifier = Modifier.padding(top = 8.dp),
        )
    }
}

@Composable
private fun EnsoCard(section: Section<Enso>) {
    val data = section.data
    Card(title = "El Nino tracker", stale = section.stale) {
        if (data == null) {
            Unavailable()
            return@Card
        }
        val color = Palette.enso(data.status)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                Format.ensoTitle(data),
                color = Palette.Background,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.clip(RoundedCornerShape(50)).background(color).padding(horizontal = 14.dp, vertical = 6.dp),
            )
            Spacer(Modifier.width(10.dp))
            Text("${Format.trendArrow(data.trend)} ${data.trend}", color = Palette.Muted, fontSize = 14.sp)
        }
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Stat("Nino 3.4 this week", "${Format.signed(data.nino34.anom)} °C")
            Stat("3-month (ONI)", data.oni?.let { "${Format.signed(it.value)} °C" } ?: "–")
            Stat("SOI", Format.signed(data.soi.latest?.value))
        }
        Spacer(Modifier.height(12.dp))
        EnsoChart(data.nino34.history, color)
        Text(data.summary, color = Palette.Text, fontSize = 14.sp, modifier = Modifier.padding(top = 10.dp))
    }
}

@Composable
private fun SunMoonCard(weather: Weather?, moon: Moon?) {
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
            Text(
                "Full moon in ${moon.daysToFull} days · new moon in ${moon.daysToNew} days",
                color = Palette.Muted,
                fontSize = 12.sp,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
    }
}

@Composable
private fun NewsCards(section: Section<News>) {
    val uri = LocalUriHandler.current
    val groups = section.data?.groups.orEmpty().filter { it.items.isNotEmpty() }
    if (groups.isEmpty()) {
        Card(title = "News", stale = section.stale) { Unavailable() }
        return
    }
    groups.forEach { group ->
        Card(title = "News · ${group.title}", stale = section.stale) {
            group.items.forEachIndexed { index, item ->
                if (index > 0) {
                    Box(Modifier.fillMaxWidth().height(1.dp).background(Palette.CardRaised))
                }
                Column(Modifier.fillMaxWidth().clickable { uri.openUri(item.link) }.padding(vertical = 9.dp)) {
                    Text(
                        item.title,
                        color = Palette.Text,
                        fontSize = 15.sp,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(item.source, color = Palette.Muted, fontSize = 12.sp, textAlign = TextAlign.Start)
                }
            }
        }
    }
}
