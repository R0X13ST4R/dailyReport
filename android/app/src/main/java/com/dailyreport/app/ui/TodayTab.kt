package com.dailyreport.app.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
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
    if (extras != null) OnThisDayCard(extras.onThisDay)
}
