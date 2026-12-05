package com.dailyreport.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dailyreport.app.data.Enso
import com.dailyreport.app.data.EnsoEvent
import com.dailyreport.app.data.Format
import com.dailyreport.app.data.Report
import com.dailyreport.app.data.Section

/** The El Nino cards, shown at the end of the Weather tab under their own heading. */
@Composable
internal fun EnsoSection(report: Report) {
    val section = report.enso
    val enso = section?.data
    Text(
        "El Nino",
        color = Palette.Text,
        fontSize = 22.sp,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(top = 12.dp),
    )
    EnsoStatusCard(section, detailed = true)
    if (enso != null) {
        RegionsCard(enso)
        RecordCard(enso)
        LongHistoryCard(enso)
        SoiCard(enso)
        ExplainerCard()
    }
}

@Composable
internal fun EnsoStatusCard(section: Section<Enso>?, detailed: Boolean, onClick: (() -> Unit)? = null) {
    val data = section?.data
    Card(title = "El Nino tracker", stale = section?.stale ?: false, onClick = onClick) {
        if (data == null) {
            Unavailable()
            return@Card
        }
        val color = Palette.enso(data.status)
        Row(verticalAlignment = Alignment.CenterVertically) {
            EnsoBadge(Format.ensoTitle(data), color)
            Spacer(Modifier.width(10.dp))
            Text("${Format.trendArrow(data.trend)} ${data.trend}", color = Palette.Muted, fontSize = 14.sp)
        }
        Spacer(Modifier.height(12.dp))
        StatRow(
            "Nino 3.4 this week" to "${Format.signed(data.nino34.anom)} °C",
            "3-month (ONI)" to (data.oni?.let { "${Format.signed(it.value)} °C" } ?: "–"),
            "SOI" to Format.signed(data.soi.latest?.value),
        )
        if (!detailed) return@Card

        Spacer(Modifier.height(12.dp))
        StatRow(
            "Change in a month" to "${Format.signed(data.nino34.changeOverMonth)} °C",
            "Water temp" to (data.nino34.sst?.let { "$it °C" } ?: "–"),
            "In this state" to "${data.weeksInStatus} weeks",
        )
        Spacer(Modifier.height(12.dp))
        val history = data.nino34.history
        AnomalyLineChart(
            values = history.map { it.anom },
            lineColor = color,
            startLabel = history.firstOrNull()?.date?.take(4).orEmpty(),
            endLabel = history.lastOrNull()?.date?.take(4).orEmpty(),
        )
        Text(data.summary, color = Palette.Text, fontSize = 14.sp, modifier = Modifier.padding(top = 10.dp))
        data.comparison?.let {
            Text(it, color = color, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 8.dp))
        }
    }
}

/** How warm each strip of the equatorial Pacific is, from South America (top) to the west. */
@Composable
private fun RegionsCard(enso: Enso) {
    if (enso.regions.isEmpty()) return
    val reach = maxOf(2.0, enso.regions.maxOf { kotlin.math.abs(it.anom) })
    Card(title = "Across the Pacific this week") {
        enso.regions.forEach { region ->
            Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(region.name, color = Palette.Text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.width(72.dp))
                Box(Modifier.weight(1f).height(14.dp).clip(RoundedCornerShape(7.dp)).background(Palette.CardRaised)) {
                    val fraction = (kotlin.math.abs(region.anom) / reach).toFloat().coerceIn(0.02f, 1f)
                    Box(
                        Modifier
                            .fillMaxWidth(fraction)
                            .height(14.dp)
                            .clip(RoundedCornerShape(7.dp))
                            .background(if (region.anom >= 0) Palette.Warm else Palette.Cool),
                    )
                }
                Text(
                    "${Format.signed(region.anom)}°",
                    color = Palette.Text,
                    fontSize = 13.sp,
                    modifier = Modifier.width(52.dp).padding(start = 8.dp),
                )
            }
        }
        Caption("Sea-surface temperature compared with normal. Nino 1+2 is off Peru, Nino 4 is the western Pacific; Nino 3.4 in the middle is the one used to call El Nino.")
    }
}

@Composable
private fun EventRow(event: EnsoEvent) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Text(
            event.label + if (event.ongoing) "  (now)" else "",
            color = if (event.ongoing) Palette.Accent else Palette.Text,
            fontSize = 14.sp,
            fontWeight = if (event.ongoing) FontWeight.Bold else FontWeight.Normal,
            modifier = Modifier.weight(1f),
        )
        Text("${Format.signed(event.peak)} °C", color = Palette.Text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        Text(event.peakSeason, color = Palette.Muted, fontSize = 12.sp, modifier = Modifier.width(84.dp).padding(start = 10.dp))
    }
}

@Composable
private fun RecordCard(enso: Enso) {
    if (enso.strongestElNinos.isEmpty() && enso.strongestLaNinas.isEmpty()) return
    Card(title = "How this compares") {
        if (enso.strongestElNinos.isNotEmpty()) {
            Text("Strongest El Ninos since 1950", color = Palette.Warm, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            enso.strongestElNinos.forEach { EventRow(it) }
        }
        if (enso.strongestLaNinas.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            Text("Strongest La Ninas since 1950", color = Palette.Cool, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            enso.strongestLaNinas.forEach { EventRow(it) }
        }
        Caption("Ranked by peak 3-month average (ONI) and the season it peaked.")
    }
}

@Composable
private fun LongHistoryCard(enso: Enso) {
    val series = enso.oniSeries ?: return
    if (series.values.size < 2) return
    Card(title = "Every El Nino and La Nina since ${series.startYear}") {
        AnomalyLineChart(
            values = series.values,
            lineColor = Palette.Text,
            startLabel = series.startYear.toString(),
            endLabel = "now",
            height = 150.dp,
            strokeWidth = 1.5.dp,
        )
    }
}

@Composable
private fun SoiCard(enso: Enso) {
    val history = enso.soi.history
    if (history.isEmpty()) return
    Card(title = "Southern Oscillation Index") {
        SignedBarChart(
            values = history.map { it.value },
            positive = Palette.Cool,
            negative = Palette.Warm,
            startLabel = history.first().month.take(4),
            middleLabel = "latest ${Format.signed(enso.soi.latest?.value)}",
            endLabel = history.last().month.take(4),
        )
        Caption("The air-pressure see-saw between Tahiti and Darwin. Sustained negative values (orange) go with El Nino; sustained positive values (blue) go with La Nina.")
    }
}

@Composable
private fun ExplainerCard() {
    Card(title = "What the numbers mean") {
        Text(
            "Nino 3.4 is how much warmer or cooler than normal the central Pacific is. " +
                "At +0.5 °C or more it is El Nino; at −0.5 °C or less it is La Nina. " +
                "Weak is under 1 °C, moderate 1 to 1.5, strong 1.5 to 2, very strong above 2.",
            color = Palette.Muted,
            fontSize = 13.sp,
        )
    }
}
