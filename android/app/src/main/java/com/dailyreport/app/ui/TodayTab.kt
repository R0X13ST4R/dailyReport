package com.dailyreport.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dailyreport.app.data.Report

/** The at-a-glance page. The date sits at its top and scrolls away with it. Order chosen by the user down to El Nino. */
@Composable
internal fun TodayTab(report: Report, goTo: (Int) -> Unit, header: @Composable () -> Unit) {
    val weather = report.weather?.data
    val extras = report.extras?.data
    Column {
        header()
        if (weather != null) HourlyCard(weather, report.weather?.fetchedAt)
    }
    BomdOutCard(mode = "cyclones", title = "BOM'D OUT cyclones", height = 380)
    MoonCard(report.moon?.data)
    HolidayCard(extras?.holiday)
    FactCard(extras?.fact)
    WaterSummaryCard(onClick = { goTo(TAB_WATER) })
    EnsoStatusCard(report.enso, detailed = false, onClick = {
        Shortcuts.weatherTopic = WEATHER_CLIMATE
        goTo(TAB_WEATHER)
    })
    if (weather != null) {
        SkyHero(weather, report.moon?.data?.fraction, onClick = {
            Shortcuts.weatherTopic = WEATHER_NOW
            goTo(TAB_WEATHER)
        })
    }

    val top = report.news?.data?.groups.orEmpty().mapNotNull { it.items.firstOrNull() }
    if (top.isNotEmpty()) {
        Card(title = "Top headlines", stale = report.news?.stale ?: false) {
            top.forEachIndexed { index, item ->
                if (index > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(Palette.Hairline))
                HeadlineRow(item)
            }
            Text("More in the News tab", color = Palette.Accent, fontSize = 13.sp, modifier = Modifier.clickable { goTo(TAB_NEWS) }.padding(vertical = 6.dp))
        }
    }
    WildlifeCard(extras?.wildlife)
    if (extras != null) OnThisDayCard(extras.onThisDay)
}
