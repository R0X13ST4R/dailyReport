package com.dailyreport.app.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.provideContent
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.ColumnScope
import androidx.glance.layout.ContentScale
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.width
import com.dailyreport.app.data.Enso
import com.dailyreport.app.data.Format
import com.dailyreport.app.data.Report
import com.dailyreport.app.data.Warnings
import com.dailyreport.app.data.Weather
import com.dailyreport.app.ui.Palette

private const val NO_DATA = "Open the app to load the report"

// ---------- Bowen weather (2x2) ----------

class WeatherWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val report = loadReport(context)
        provideContent { WidgetFrame { WeatherBlock(report?.weather?.data, large = true) } }
    }
}

class WeatherWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = WeatherWidget()
}

@Composable
private fun WeatherBlock(weather: Weather?, large: Boolean) {
    WidgetLabel("Bowen")
    if (weather == null) {
        WidgetText(NO_DATA, color = Palette.Muted, maxLines = 3)
        return
    }
    val now = weather.current
    val today = weather.daily.firstOrNull()
    Row(verticalAlignment = Alignment.CenterVertically) {
        WidgetText(Format.weatherEmoji(now.icon), size = if (large) 26.sp else 20.sp)
        Spacer(GlanceModifier.width(6.dp))
        WidgetText(Format.degrees(now.temp), size = if (large) 34.sp else 24.sp, bold = true)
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

// ---------- El Nino status (2x2) ----------

class EnsoWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val report = loadReport(context)
        provideContent { WidgetFrame { EnsoBlock(report?.enso?.data, chart = true) } }
    }
}

class EnsoWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = EnsoWidget()
}

@Composable
private fun EnsoBlock(enso: Enso?, chart: Boolean) {
    WidgetLabel("El Nino tracker")
    if (enso == null) {
        WidgetText(NO_DATA, color = Palette.Muted, maxLines = 3)
        return
    }
    val color = Palette.enso(enso.status)
    WidgetText(Format.ensoTitle(enso), size = 17.sp, color = color, bold = true, maxLines = 2)
    WidgetText(
        "${Format.signed(enso.nino34.anom)} °C ${Format.trendArrow(enso.trend)} ${enso.trend}",
        size = 12.sp,
        color = Palette.Muted,
    )
    if (chart && enso.nino34.history.size >= 2) {
        Spacer(GlanceModifier.height(4.dp))
        Image(
            provider = ImageProvider(sparkline(enso.nino34.history, color)),
            contentDescription = "Nino 3.4 trend over the last two years",
            contentScale = ContentScale.FillBounds,
            modifier = GlanceModifier.fillMaxWidth().height(40.dp),
        )
    }
}

// ---------- Warnings & cyclones (4x1) ----------

class WarningsWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val report = loadReport(context)
        provideContent { WidgetFrame { WarningsBlock(report?.warnings?.data, lines = 2) } }
    }
}

class WarningsWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = WarningsWidget()
}

@Composable
private fun WarningsBlock(warnings: Warnings?, lines: Int) {
    WidgetLabel("Warnings & cyclones")
    if (warnings == null) {
        WidgetText(NO_DATA, color = Palette.Muted, maxLines = 2)
        return
    }
    if (warnings.relevantCount == 0) {
        WidgetText("✅ All clear for the Bowen area", size = 14.sp, color = Palette.Calm, bold = true)
        return
    }
    val first = warnings.relevant.first()
    val extra = warnings.relevantCount - 1
    WidgetText(
        (if (first.cyclone) "🌀 " else "⚠️ ") + first.title + if (extra > 0) "  (+$extra more)" else "",
        size = 14.sp,
        color = Palette.Alert,
        bold = true,
        maxLines = lines,
    )
}

// ---------- Daily summary (4x3) ----------

class SummaryWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val report = loadReport(context)
        provideContent { WidgetFrame { SummaryContent(report) } }
    }
}

class SummaryWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = SummaryWidget()
}

@Composable
private fun ColumnScope.SummaryContent(report: Report?) {
    if (report == null) {
        WidgetLabel("Daily report")
        WidgetText(NO_DATA, color = Palette.Muted, maxLines = 3)
        return
    }
    Row(modifier = GlanceModifier.fillMaxWidth()) {
        Column(modifier = GlanceModifier.defaultWeight()) {
            WeatherBlock(report.weather?.data, large = false)
        }
        Spacer(GlanceModifier.width(10.dp))
        Column(modifier = GlanceModifier.defaultWeight()) {
            EnsoBlock(report.enso?.data, chart = false)
        }
    }
    Spacer(GlanceModifier.height(8.dp))
    WarningsBlock(report.warnings?.data, lines = 1)
    Spacer(GlanceModifier.height(8.dp))
    WidgetLabel("Headlines")
    val headlines = report.news?.data?.groups.orEmpty().mapNotNull { it.items.firstOrNull() }.take(2)
    if (headlines.isEmpty()) {
        WidgetText("No headlines yet", color = Palette.Muted)
    } else {
        headlines.forEach { WidgetText("• ${it.title}", size = 12.sp, maxLines = 2) }
    }
    Spacer(GlanceModifier.defaultWeight())
    WidgetText(
        "Updated ${Format.updated(report.generatedAt)}" + if (Format.isStale(report.generatedAt)) " · out of date" else "",
        size = 10.sp,
        color = if (Format.isStale(report.generatedAt)) Palette.Warm else Palette.Muted,
    )
}
