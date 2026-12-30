package com.dailyreport.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dailyreport.app.data.Format
import com.dailyreport.app.data.Live
import com.dailyreport.app.data.Sea
import kotlinx.coroutines.CancellationException
import java.time.Instant
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

// The Weather tab's tides, bushfires and earthquakes.

private const val FIRE_SITE = "https://www.fire.qld.gov.au/Current-Incidents"
private const val QUAKE_SITE = "https://earthquakes.ga.gov.au/"

@Composable
private fun RowLine() {
    Box(Modifier.fillMaxWidth().height(1.dp).background(Palette.Hairline))
}

/** The next four high and low tides, worked out by the nightly report from a sea-level model. */
@Composable
internal fun TidesCard(sea: Sea?) {
    val tides = sea?.tides.orEmpty().filterNot { Format.isPast(it.time) }.take(4)
    if (tides.isEmpty()) return
    val next = tides.first()
    Card(title = "Tides at Bowen") {
        Text(if (next.high) "Coming in" else "Going out", color = Palette.Text, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        Text(
            "${if (next.high) "High" else "Low"} tide ${Format.countdown(next.time)}",
            color = LocalAccent.current,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(bottom = 6.dp),
        )
        tides.forEachIndexed { index, tide ->
            if (index > 0) RowLine()
            Row(Modifier.fillMaxWidth().padding(vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(if (tide.high) "High" else "Low", color = Palette.Text, fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(56.dp))
                Text(Format.dayAndTime(tide.time), color = Palette.Text, fontSize = 15.sp, modifier = Modifier.weight(1f))
                Text(
                    String.format(Locale.US, "%.1f m %s", abs(tide.metres), if (tide.metres >= 0) "above" else "below"),
                    color = Palette.Muted,
                    fontSize = 13.sp,
                )
            }
        }
        Text("Estimates only. Not for boating or navigation.", color = Palette.Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))
        Caption("Heights are above or below the average sea level, so they read lower than a printed tide table. From Open-Meteo's sea-level model, not a tide gauge.")
    }
}

/** Something fetched by the app itself: still loading, loaded, or not reachable. */
private class Fetched<T>(val value: Live.Checked<T>? = null, val failed: Boolean = false)

/** Loads once, and again each time [refresh] changes. A failed reload keeps the last answer and its time. */
@Composable
private fun <T> rememberFetched(refresh: Any?, load: suspend () -> Live.Checked<T>): Fetched<T> {
    var state by remember { mutableStateOf(Fetched<T>()) }
    LaunchedEffect(refresh) {
        state = try {
            Fetched(load())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Fetched(state.value, failed = true)
        }
    }
    return state
}

@Composable
private fun CheckedAt(at: Long, failed: Boolean) {
    val time = Format.dayAndTime(Instant.ofEpochMilli(at).toString())
    Text(
        if (failed) "Could not check again. Last checked $time." else "Checked $time.",
        color = if (failed) Palette.Warm else Palette.Muted,
        fontSize = 12.sp,
        modifier = Modifier.padding(top = 8.dp),
    )
}

@Composable
internal fun BushfiresCard(refresh: Any?) {
    val fetched = rememberFetched(refresh) { Live.fires() }
    val checked = fetched.value
    Card(title = "Bushfires near Bowen") {
        when {
            checked == null && fetched.failed -> Text("Could not load the fire list, so there may be fires it isn't showing.", color = Palette.Warm, fontSize = 14.sp)
            checked == null -> Text("Looking up…", color = Palette.Muted, fontSize = 14.sp)
            checked.items.isEmpty() -> Text("None listed within ${Live.FIRE_REACH_KM} km.", color = Palette.Text, fontSize = 15.sp)
            else -> checked.items.take(6).forEachIndexed { index, fire ->
                if (index > 0) RowLine()
                val color = when (fire.severity) {
                    3 -> Palette.Alert
                    2 -> Palette.Warm
                    else -> LocalAccent.current
                }
                Column(Modifier.fillMaxWidth().padding(vertical = 9.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(fire.place, color = Palette.Text, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        Spacer(Modifier.width(10.dp))
                        Text("${fire.distanceKm.roundToInt()} km ${fire.bearing}", color = color, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    }
                    if (fire.severity > 0) Text(fire.level, color = color, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    Text(
                        listOf(fire.kind, fire.status, Format.ago(fire.since)).filter { it.isNotEmpty() }.joinToString(" · "),
                        color = Palette.Muted,
                        fontSize = 12.sp,
                    )
                    // The department's own words, for anything above plain information.
                    if (fire.severity > 0 && fire.advice.isNotEmpty()) {
                        Text(fire.advice, color = Palette.Text, fontSize = 13.sp, maxLines = 6, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp))
                    }
                }
            }
        }
        if (checked != null) CheckedAt(checked.at, fetched.failed)
        Text("This list can lag behind. In danger, call 000.", color = Palette.Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 2.dp))
        MoreLink("Official warnings and map", FIRE_SITE)
    }
}

@Composable
internal fun EarthquakesCard(refresh: Any?) {
    val fetched = rememberFetched(refresh) { Live.quakes() }
    val checked = fetched.value
    Card(title = "Latest earthquakes") {
        when {
            checked == null && fetched.failed -> Text("Could not load the earthquake list.", color = Palette.Muted, fontSize = 14.sp)
            checked == null -> Text("Looking up…", color = Palette.Muted, fontSize = 14.sp)
            checked.items.isEmpty() -> Text("None listed within ${Live.QUAKE_REACH_KM} km.", color = Palette.Text, fontSize = 15.sp)
            else -> checked.items.take(4).forEachIndexed { index, quake ->
                if (index > 0) RowLine()
                Row(Modifier.fillMaxWidth().opens(quake.link).padding(vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        String.format(Locale.US, "%.1f", quake.magnitude),
                        color = if (quake.magnitude >= 5) Palette.Warm else Palette.Text,
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.width(56.dp),
                    )
                    Column(Modifier.weight(1f)) {
                        Text(quake.place, color = Palette.Text, fontSize = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(
                            listOfNotNull(
                                Format.dateOf(quake.time).ifEmpty { null },
                                "${quake.distanceKm.roundToInt()} km ${quake.bearing} of Bowen",
                                quake.depthKm?.let { "${it.roundToInt()} km deep" },
                            ).joinToString(" · "),
                            color = Palette.Muted,
                            fontSize = 12.sp,
                        )
                    }
                }
            }
        }
        if (checked != null && fetched.failed) CheckedAt(checked.at, true)
        Caption("The last few within ${Live.QUAKE_REACH_KM} km, from Geoscience Australia. The big number is the magnitude; below about 3 is rarely felt.")
        MoreLink("All recent earthquakes", QUAKE_SITE)
    }
}
