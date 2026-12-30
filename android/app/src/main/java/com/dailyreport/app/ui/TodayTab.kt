package com.dailyreport.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dailyreport.app.data.Report

/** The at-a-glance page: one compact section per topic; tapping one opens its tab. */
@Composable
internal fun TodayTab(report: Report, goTo: (Int) -> Unit) {
    val weather = report.weather?.data
    // The next 24 hours come first (user's choice).
    if (weather != null) HourlyCard(weather, report.weather?.fetchedAt)
    // The BOM'D OUT cyclone map replaces the old warnings list (user's choice).
    BomdOutCard(mode = "cyclones", title = "BOM'D OUT cyclones", height = 380)
    if (weather != null) {
        SkyHero(weather, report.moon?.data?.fraction, onClick = { goTo(TAB_WEATHER) })
    }
    EnsoStatusCard(report.enso, detailed = false, onClick = { goTo(TAB_WEATHER) })
    WaterSummaryCard(onClick = { goTo(TAB_WATER) })
    MoonCard(report.moon?.data)

    val top = report.news?.data?.groups.orEmpty().mapNotNull { it.items.firstOrNull() }
    if (top.isNotEmpty()) {
        Card(title = "Top headlines", stale = report.news?.stale ?: false) {
            top.forEachIndexed { index, item ->
                if (index > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(Palette.Hairline))
                HeadlineRow(item)
            }
            Text("More in the News tab", color = Palette.Accent, fontSize = 13.sp)
        }
    }
    TodayExtras(report.extras?.data)
}
