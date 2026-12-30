package com.dailyreport.app.ui

import androidx.compose.foundation.background
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.foundation.clickable
import android.net.Uri
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.dailyreport.app.data.Asteroids
import com.dailyreport.app.data.Crew
import com.dailyreport.app.data.Format
import com.dailyreport.app.data.Launch
import com.dailyreport.app.data.Report
import com.dailyreport.app.data.Space
import com.dailyreport.app.data.SpacePicture
import com.dailyreport.app.data.SpaceWeather

private val PLANET_COLORS = mapOf(
    "Mercury" to Color(0xFFB8B0A4),
    "Venus" to Color(0xFFF6E7B4),
    "Mars" to Color(0xFFE2725B),
    "Jupiter" to Color(0xFFE0B58A),
    "Saturn" to Color(0xFFE8D28A),
)

@Composable
internal fun SpaceTab(report: Report) {
    val section = report.space
    val space = section?.data
    if (space == null) {
        Card(title = "Space", stale = section?.stale ?: false) { Unavailable() }
        return
    }
    if (section?.stale == true) Text("Space data was not updated last night.", color = Palette.Warm, fontSize = 12.sp)
    space.picture?.let { PictureCard(it) }
    // Order chosen by the user: the compass and its list, then the planets.
    // The compass and the list share one choice: tap a sight in the list to get an arrow to it.
    val sky = rememberSkyView()
    var target by rememberSaveable { mutableStateOf<String?>(null) }
    SkyCompassCard(sky, target) { target = it }
    InViewCard(sky, target) { target = it }
    SkyTonightCard(space)
    LaunchesCard(space.launches.filterNot { Format.isPast(it.net) })
    ShowersCard(space)
    space.weather?.let { SpaceWeatherCard(it) }
    IssCard(space)
    EclipsesCard(space)
    space.crew?.let { CrewCard(it) }
    SpaceNewsCard(report.extras?.data?.spaceNews.orEmpty())
    space.asteroids?.let { AsteroidsCard(it) }
    FireballsCard(space)
}

private const val ISS_PASSES = "https://www.heavens-above.com/PassSummary.aspx?satid=25544&lat=-20.01&lng=148.25&loc=Bowen&alt=0&tz=AEST"
private const val AURORA = "https://www.sws.bom.gov.au/Aurora"
private const val ECLIPSES = "https://www.timeanddate.com/eclipse/list.html"
private const val FIREBALLS = "https://cneos.jpl.nasa.gov/fireballs/"

/** Wikipedia's article for a subject, or its search results when there is no exact match. */
private fun wiki(subject: String): String = "https://en.wikipedia.org/wiki/Special:Search?go=Go&search=" + Uri.encode(subject)

/** NASA JPL's page for one asteroid. */
private fun asteroidPage(name: String): String = "https://ssd.jpl.nasa.gov/tools/sbdb_lookup.html#/?sstr=" + Uri.encode(name)

/** Makes a row open a web page when tapped, the way headlines do. */
@Composable
internal fun Modifier.opens(address: String?): Modifier {
    if (address.isNullOrEmpty()) return this
    val uri = LocalUriHandler.current
    return clickable {
        try {
            uri.openUri(address)
        } catch (e: Exception) {
            // No browser to open it with.
        }
    }
}

/** A "more on the web" line at the foot of a card. */
@Composable
internal fun MoreLink(label: String, address: String) {
    Text("$label ↗", color = Palette.Accent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.opens(address).padding(top = 10.dp, bottom = 2.dp))
}

@Composable
private fun Divider() {
    Box(Modifier.fillMaxWidth().height(1.dp).background(Palette.Track))
}

@Composable
private fun Pill(text: String, color: Color) {
    Text(
        text,
        color = Palette.Background,
        fontSize = 11.sp,
        fontWeight = FontWeight.Bold,
        maxLines = 1,
        modifier = Modifier.clip(RoundedCornerShape(50)).background(color).padding(horizontal = 9.dp, vertical = 3.dp),
    )
}

@Composable
private fun SkyTonightCard(space: Space) {
    if (space.planets.isEmpty()) return
    Card(title = "Planets tonight from Bowen") {
        space.night?.let {
            Text("Dark from ${it.dark} to ${it.light}", color = Palette.Muted, fontSize = 13.sp, modifier = Modifier.padding(bottom = 6.dp))
        }
        // One tidy line per planet: name, when to look, and where. Visible ones first.
        Row(Modifier.fillMaxWidth().padding(bottom = 4.dp)) {
            Text("PLANET", color = Palette.Muted, fontSize = 10.sp, modifier = Modifier.weight(1.25f))
            Text("LOOK", color = Palette.Muted, fontSize = 10.sp, modifier = Modifier.weight(1.5f))
            Text("BEST AT", color = Palette.Muted, fontSize = 10.sp, textAlign = TextAlign.End, modifier = Modifier.weight(1.25f))
        }
        space.planets.sortedByDescending { it.visible }.forEach { planet ->
            Divider()
            Row(Modifier.fillMaxWidth().opens(wiki("${planet.name} planet")).padding(vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                Row(Modifier.weight(1.25f), verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background((PLANET_COLORS[planet.name] ?: Palette.Muted).copy(alpha = if (planet.visible) 1f else 0.3f)),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        planet.name,
                        color = if (planet.visible) Palette.Text else Palette.Muted,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                    )
                }
                if (planet.visible) {
                    Column(Modifier.weight(1.5f)) {
                        Text(planet.`when`, color = Palette.Accent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                        val window = listOfNotNull(planet.from, planet.until).joinToString(" – ")
                        if (window.isNotEmpty()) Text(window, color = Palette.Muted, fontSize = 11.sp, maxLines = 1)
                    }
                    Column(Modifier.weight(1.25f), horizontalAlignment = Alignment.End) {
                        Text(planet.bestTime ?: "–", color = Palette.Text, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                        val where = listOfNotNull(planet.altitude?.let { "$it° up" }, planet.direction).joinToString(" · ")
                        if (where.isNotEmpty()) Text(where, color = Palette.Muted, fontSize = 11.sp, maxLines = 1)
                    }
                } else {
                    Text("Not visible tonight", color = Palette.Muted, fontSize = 12.sp, modifier = Modifier.weight(2.75f))
                }
            }
        }
        Caption("Up is degrees above the horizon (90° is overhead). Planets shine steadily; stars twinkle. Tap a planet to read about it.")
    }
}

@Composable
private fun IssCard(space: Space) {
    val passes = space.iss.filterNot { Format.isPast(it.iso) }
    Card(title = "Space station passes over Bowen") {
        if (passes.isEmpty()) {
            // A failed lookup must not read as "nothing to see".
            val failed = space.errors.any { it.startsWith("iss") }
            Text(
                if (failed) "Could not work out the passes last night, so there may be some." else "No visible passes in the next few days.",
                color = Palette.Muted,
                fontSize = 14.sp,
            )
            return@Card
        }
        val next = passes.first()
        Text("${next.day}, ${next.start}", color = Palette.Text, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        Text(Format.countdown(next.iso), color = Palette.Accent, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        Text(
            "Rises in the ${next.from}, crosses to the ${next.to}, ${next.maxElevation}° high at ${next.peak}. " +
                "${next.brightness}. Visible for about ${next.minutes} minutes.",
            color = Palette.Text,
            fontSize = 14.sp,
            modifier = Modifier.padding(top = 6.dp),
        )
        passes.drop(1).forEach { pass ->
            Spacer(Modifier.height(8.dp))
            Divider()
            Row(Modifier.fillMaxWidth().opens(ISS_PASSES).padding(top = 8.dp)) {
                Text("${pass.day}, ${pass.start}", color = Palette.Text, fontSize = 14.sp, modifier = Modifier.weight(1f))
                Text("${pass.from} → ${pass.to} · ${pass.maxElevation}°", color = Palette.Muted, fontSize = 13.sp)
            }
        }
        Caption("It looks like a bright star gliding steadily across the sky, with no flashing lights. 90° is straight overhead.")
        MoreLink("Every pass, with sky charts", ISS_PASSES)
    }
}

/** NASA's picture of the day. The explanation is cut short until it is tapped. */
@Composable
private fun PictureCard(picture: SpacePicture) {
    if (picture.image.isEmpty()) return
    var open by rememberSaveable(picture.link) { mutableStateOf(false) }
    Card(title = "Space picture of the day") {
        AsyncImage(
            model = picture.image,
            contentDescription = picture.title,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxWidth().aspectRatio(4f / 3f).clip(RoundedCornerShape(14.dp)).opens(picture.link),
        )
        Text(picture.title, color = Palette.Text, fontSize = 19.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 12.dp))
        Text(
            listOf(Format.shortDate(picture.date), picture.credit).filter { it.isNotEmpty() }.joinToString(" · "),
            color = Palette.Muted,
            fontSize = 12.sp,
            modifier = Modifier.padding(top = 2.dp, bottom = 8.dp),
        )
        Text(
            picture.explanation,
            color = Palette.Text.copy(alpha = 0.85f),
            fontSize = 14.sp,
            maxLines = if (open) Int.MAX_VALUE else 3,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.clickable { open = !open },
        )
        MoreLink("See it full size at NASA", picture.link)
    }
}

@Composable
private fun LaunchesCard(launches: List<Launch>) {
    if (launches.isEmpty()) return
    val next = launches.first()
    Column(Modifier.fillMaxWidth()) {
        SectionRule()
        Column(Modifier.fillMaxWidth().opens(next.link)) {
        if (next.image != null) {
            AsyncImage(
                model = next.image,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxWidth().aspectRatio(4f / 3f).clip(RoundedCornerShape(14.dp)),
            )
        }
        Column(Modifier.padding(top = 12.dp)) {
            Text("NEXT ROCKET LAUNCH", color = Palette.Muted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            Text(next.name, color = Palette.Text, fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 6.dp))
            Text("${next.provider} · ${next.rocket}", color = Palette.Muted, fontSize = 14.sp)
            Text(
                "Lifts off ${Format.countdown(next.net)}" + if (next.firm) "" else " (date not firm)",
                color = Palette.Accent,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(top = 6.dp),
            )
            Text("${next.`when`} Bowen time · ${next.site}", color = Palette.Muted, fontSize = 13.sp)
            }
        }
        Column {

            launches.drop(1).forEach { launch ->
                Spacer(Modifier.height(10.dp))
                Divider()
                Row(Modifier.fillMaxWidth().opens(launch.link).padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(launch.name, color = Palette.Text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("${launch.provider} · ${launch.rocket}", color = Palette.Muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Text(launch.`when`, color = Palette.Muted, fontSize = 12.sp, modifier = Modifier.padding(start = 8.dp))
                }
            }
        }
    }
}

@Composable
private fun CrewCard(crew: Crew) {
    if (crew.count == 0) return
    Card(title = "People in space right now") {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("${crew.count}", color = Palette.Text, fontSize = 52.sp, fontWeight = FontWeight.Light)
            Spacer(Modifier.width(14.dp))
            Text("people are living off the planet today.", color = Palette.Muted, fontSize = 14.sp)
        }
        Spacer(Modifier.height(6.dp))
        // Two names to a row; each opens that person's Wikipedia page.
        crew.people.chunked(2).forEach { pair ->
            Row(Modifier.fillMaxWidth()) {
                pair.forEach { person ->
                    Text(
                        "${person.name} ↗",
                        color = Palette.Text,
                        fontSize = 13.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f).opens(wiki("${person.name} astronaut")).padding(vertical = 6.dp),
                    )
                }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun SpaceWeatherCard(weather: SpaceWeather) {
    val stormy = weather.kp >= 5
    Card(title = "Space weather") {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Kp ${Format.signed(weather.kp).removePrefix("+")}", color = Palette.Text, fontSize = 34.sp, fontWeight = FontWeight.Light)
            Spacer(Modifier.width(12.dp))
            Pill(weather.level, if (stormy) Palette.Warm else Palette.Calm)
        }
        if (weather.kpHistory.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            BarChart(
                values = weather.kpHistory,
                color = Palette.Accent,
                startLabel = "7 days ago",
                middleLabel = "storm at Kp 5 and above",
                endLabel = "now",
                height = 70.dp,
                minimumTop = 6.0,
            )
        }
        weather.forecastPeakKp?.let {
            Text(
                "Next 3 days: up to Kp ${Format.signed(it).removePrefix("+")} (${weather.forecastLevel.lowercase()}) around ${weather.forecastPeakWhen.orEmpty()}.",
                color = Palette.Text,
                fontSize = 14.sp,
                modifier = Modifier.padding(top = 10.dp),
            )
        }
        Text("${weather.aurora}", color = Palette.Text, fontSize = 14.sp, modifier = Modifier.padding(top = 6.dp))
        weather.flare?.let {
            Text(
                "Latest solar flare: class ${it.`class`} (${it.note}), ${it.`when`}.",
                color = Palette.Muted,
                fontSize = 13.sp,
                modifier = Modifier.padding(top = 6.dp),
            )
        }
        weather.sunspots?.let { spots ->
            Spacer(Modifier.height(14.dp))
            Text("Sunspots: ${spots.latest} last month", color = Palette.Text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(6.dp))
            BarChart(
                values = spots.history.map { it.toDouble() },
                color = Palette.Warm,
                startLabel = spots.startMonth.take(4),
                middleLabel = spots.peak?.let { "peak ${it.value} in ${it.month}" } ?: "",
                endLabel = spots.month.take(4),
                height = 70.dp,
                minimumTop = 50.0,
            )
            Caption("The Sun runs on an 11-year cycle. More sunspots mean more flares and more chance of aurora.")
        }
        MoreLink("Live aurora watch for Australia", AURORA)
    }
}

@Composable
private fun AsteroidsCard(asteroids: Asteroids) {
    val coming = asteroids.list.filterNot { Format.isPast(it.iso) }
    if (coming.isEmpty()) return
    Card(title = "Asteroids passing Earth") {
        asteroids.closest?.let {
            Text(
                "Closest this month: ${it.name}",
                color = Palette.Text,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold,
            )
            Text(
                "${it.lunarDistances} × the Moon's distance (${String.format(java.util.Locale.US, "%,d", it.km)} km), " +
                    "${it.minM}–${it.maxM} m across, ${it.speedKmS} km/s. ${it.`when`}.",
                color = Palette.Muted,
                fontSize = 13.sp,
                modifier = Modifier.opens(asteroidPage(it.name)).padding(bottom = 8.dp),
            )
        }
        coming.forEach { rock ->
            Divider()
            Row(Modifier.fillMaxWidth().opens(asteroidPage(rock.name)).padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(rock.name, color = Palette.Text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    Text("${rock.`when`} · ${rock.minM}–${rock.maxM} m", color = Palette.Muted, fontSize = 12.sp)
                }
                Text("${rock.lunarDistances} LD", color = Palette.Text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            }
        }
        Caption("${asteroids.count} known asteroids pass within 8 Moon-distances in the next 30 days. LD is the distance to the Moon; none are a threat. Sizes are estimates from brightness.")
    }
}

@Composable
private fun FireballsCard(space: Space) {
    if (space.fireballs.isEmpty()) return
    Card(title = "Recent fireballs") {
        space.fireballs.forEachIndexed { index, fireball ->
            if (index > 0) Divider()
            Row(Modifier.fillMaxWidth().opens(FIREBALLS).padding(vertical = 8.dp)) {
                Column(Modifier.weight(1f)) {
                    Text(fireball.`when`, color = Palette.Text, fontSize = 14.sp)
                    Text(fireball.where, color = Palette.Muted, fontSize = 12.sp)
                }
                Text(
                    fireball.energyKt?.let { "$it kt" } ?: "–",
                    color = Palette.Warm,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
        Caption("Large meteors that exploded in the atmosphere, detected by US government sensors. Energy is in kilotons of TNT; these reports arrive weeks late.")
    }
}

@Composable
private fun ShowersCard(space: Space) {
    if (space.showers.isEmpty()) return
    Card(title = "Meteor showers coming up") {
        space.showers.forEachIndexed { index, shower ->
            if (index > 0) Divider()
            Column(Modifier.fillMaxWidth().opens(wiki("${shower.name} meteor shower")).padding(vertical = 9.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("${shower.name}", color = Palette.Text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    Text(if (shower.inDays == 0) "tonight" else "in ${shower.inDays} days", color = Palette.Accent, fontSize = 13.sp)
                }
                Text(
                    "Peaks ${shower.peak} · up to ${shower.ratePerHour} an hour in ideal conditions · Moon ${shower.moonLit}% lit",
                    color = Palette.Muted,
                    fontSize = 12.sp,
                )
                Text("${shower.note} ${shower.moonNote}", color = Palette.Text, fontSize = 13.sp)
            }
        }
    }
}

@Composable
private fun EclipsesCard(space: Space) {
    if (space.eclipses.isEmpty()) return
    Card(title = "Next eclipses") {
        space.eclipses.forEachIndexed { index, eclipse ->
            if (index > 0) Divider()
            Column(Modifier.fillMaxWidth().opens(ECLIPSES).padding(vertical = 9.dp)) {
                Text(eclipse.type, color = Palette.Text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                Text("${eclipse.`when`} · in ${eclipse.inDays} days", color = Palette.Accent, fontSize = 13.sp)
                Text(eclipse.note, color = Palette.Muted, fontSize = 13.sp)
            }
        }
    }
}
