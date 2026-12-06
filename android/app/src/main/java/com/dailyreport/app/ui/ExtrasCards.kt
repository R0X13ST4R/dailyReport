package com.dailyreport.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.BoxWithConstraints
import coil.compose.AsyncImage
import com.dailyreport.app.data.AirQuality
import com.dailyreport.app.data.Comic
import com.dailyreport.app.data.Extras
import com.dailyreport.app.data.Fact
import com.dailyreport.app.data.Format
import com.dailyreport.app.data.FreeGame
import com.dailyreport.app.data.GameDeal
import com.dailyreport.app.data.Headline
import com.dailyreport.app.data.HistoryEvent
import com.dailyreport.app.data.Holiday
import com.dailyreport.app.data.Live
import com.dailyreport.app.data.Trivia
import com.dailyreport.app.data.Wildlife
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.floor

@Composable
private fun Line() {
    Box(Modifier.fillMaxWidth().height(1.dp).background(Palette.CardRaised))
}

// ---------- Weather tab: live rain radar and air quality ----------

private const val RADAR_ZOOM = 7
private val RADAR_TIME = DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH).withZone(ZoneId.of("Australia/Brisbane"))

/**
 * The last two hours of rain radar over Bowen, played as a loop. A 2 x 2 block of map tiles is
 * chosen so Bowen sits as near the middle as the tile grid allows. Needs a connection.
 */
@Composable
internal fun RadarCard() {
    var frames by remember { mutableStateOf<List<Live.Frame>?>(null) }
    var failed by remember { mutableStateOf(false) }
    var index by remember { mutableIntStateOf(0) }

    LaunchedEffect(Unit) {
        try {
            frames = Live.radarFrames()
        } catch (e: Exception) {
            failed = true
        }
    }
    val loaded = frames
    LaunchedEffect(loaded) {
        if (loaded.isNullOrEmpty()) return@LaunchedEffect
        index = loaded.lastIndex
        delay(1500) // show the latest picture first, then loop
        while (true) {
            index = (index + 1) % loaded.size
            // Pause on the newest frame so "now" is easy to read.
            delay(if (index == loaded.lastIndex) 1800 else 450)
        }
    }

    val (tileX, tileY) = Live.tilePosition(Live.BOWEN_LAT, Live.BOWEN_LON, RADAR_ZOOM)
    // Start one tile back when Bowen is in the first half of its tile, to centre it better.
    val startX = floor(tileX).toInt() - if (tileX - floor(tileX) < 0.5) 1 else 0
    val startY = floor(tileY).toInt() - if (tileY - floor(tileY) < 0.5) 1 else 0
    val bowenX = ((tileX - startX) / 2).toFloat()
    val bowenY = ((tileY - startY) / 2).toFloat()

    Card(title = "Rain radar") {
        BoxWithConstraints(Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(14.dp)).background(Palette.CardRaised)) {
            val side = maxWidth
            @Composable
            fun Tiles(address: (Int, Int) -> String, visible: Boolean = true) {
                Column(Modifier.fillMaxSize().alpha(if (visible) 1f else 0f)) {
                    for (dy in 0..1) {
                        Row(Modifier.weight(1f)) {
                            for (dx in 0..1) {
                                AsyncImage(
                                    model = address(startX + dx, startY + dy),
                                    contentDescription = null,
                                    contentScale = ContentScale.FillBounds,
                                    modifier = Modifier.weight(1f).fillMaxSize(),
                                )
                            }
                        }
                    }
                }
            }
            Tiles({ x, y -> Live.mapTile(RADAR_ZOOM, x, y) })
            // Every frame stays loaded and only the current one is shown, so the loop is smooth.
            loaded?.forEachIndexed { i, frame ->
                Tiles({ x, y -> Live.radarTile(frame, RADAR_ZOOM, x, y) }, visible = i == index)
            }
            Box(
                Modifier
                    .offset(x = side * bowenX - 6.dp, y = side * bowenY - 6.dp)
                    .size(12.dp)
                    .clip(CircleShape)
                    .background(Color.White),
            )
            Text(
                "Bowen",
                color = Color.White,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.offset(x = side * bowenX + 10.dp, y = side * bowenY - 9.dp),
            )
            val label = when {
                failed -> "Radar needs an internet connection"
                loaded.isNullOrEmpty() -> "Loading radar…"
                else -> RADAR_TIME.format(Instant.ofEpochSecond(loaded[index.coerceIn(0, loaded.lastIndex)].epochSeconds)).lowercase() +
                    if (index == loaded.lastIndex) " · latest" else ""
            }
            Text(
                label,
                color = Color.White,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(8.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0xAA000000))
                    .padding(horizontal = 8.dp, vertical = 4.dp),
            )
        }
        Caption("Live when you open this tab: the last two hours, in 10-minute steps. Blue and green are light rain; yellow to red is heavy. Radar: RainViewer. Map: © OpenStreetMap contributors, © CARTO.")
    }
}

@Composable
internal fun AirCard(air: AirQuality?) {
    if (air == null) return
    val color = when {
        air.aqi <= 50 -> Palette.Calm
        air.aqi <= 100 -> Color(0xFFFFD257)
        air.aqi <= 150 -> Palette.Warm
        else -> Palette.Alert
    }
    Card(title = "Air quality") {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("${air.aqi}", color = Palette.Text, fontSize = 40.sp, fontWeight = FontWeight.Light)
            Spacer(Modifier.width(12.dp))
            Text(
                air.label,
                color = Palette.Background,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.clip(RoundedCornerShape(50)).background(color).padding(horizontal = 12.dp, vertical = 5.dp),
            )
        }
        Spacer(Modifier.height(8.dp))
        StatRow(
            "Fine particles (PM2.5)" to (air.pm25?.let { String.format(Locale.US, "%.1f µg/m³", it) } ?: "–"),
            "Coarse (PM10)" to (air.pm10?.let { String.format(Locale.US, "%.1f µg/m³", it) } ?: "–"),
            "Dust" to (air.dust?.let { String.format(Locale.US, "%.0f µg/m³", it) } ?: "–"),
        )
        Caption("Air quality index: 0 to 50 is good, over 100 is unhealthy for sensitive people. Smoke from cane fires and bushfires shows up as fine particles. A model estimate, not a local monitor.")
    }
}

// ---------- Today tab: wildlife and daily fun ----------

@Composable
internal fun WildlifeCard(wildlife: Wildlife?) {
    val sightings = wildlife?.sightings.orEmpty().filter { it.image != null }
    if (sightings.isEmpty()) return
    val uri = LocalUriHandler.current
    Card(title = "Wildlife spotted near Bowen") {
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            sightings.forEach { sighting ->
                Column(Modifier.width(168.dp).clickable(enabled = sighting.link.isNotEmpty()) { uri.openUri(sighting.link) }) {
                    AsyncImage(
                        model = sighting.image,
                        contentDescription = sighting.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(14.dp)).background(Palette.CardRaised),
                    )
                    Text(sighting.name, color = Palette.Text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, modifier = Modifier.padding(top = 6.dp))
                    Text(
                        "${Format.shortDate(sighting.date)} · ${sighting.place.substringBefore(",")}",
                        color = Palette.Muted,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(sighting.credit, color = Palette.Muted, fontSize = 9.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        Caption("Recent confirmed sightings within 30 km, recorded by people on iNaturalist. Swipe sideways; tap one for details.")
    }
}

@Composable
internal fun HolidayCard(holiday: Holiday?) {
    if (holiday == null) return
    Card(title = "Next public holiday") {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("🎉", fontSize = 30.sp)
            Spacer(Modifier.width(12.dp))
            Column {
                Text(holiday.name, color = Palette.Text, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                Text(
                    when (holiday.inDays) {
                        0 -> "Today"
                        1 -> "Tomorrow"
                        else -> "In ${holiday.inDays} days"
                    } + " · ${Format.shortDate(holiday.date)}",
                    color = Palette.Accent,
                    fontSize = 14.sp,
                )
            }
        }
    }
}

@Composable
internal fun FactCard(fact: Fact?) {
    if (fact == null) return
    Card(title = "Fact of the day") {
        Text("💡 ${fact.text}", color = Palette.Text, fontSize = 16.sp)
    }
}

/** A multiple-choice question; tapping an answer shows whether it was right. */
@Composable
internal fun TriviaCard(trivia: Trivia?) {
    if (trivia == null || trivia.answers.isEmpty()) return
    // Remembered against the question, so a new day's question starts unanswered.
    var picked by rememberSaveable(trivia.question) { mutableIntStateOf(-1) }
    Card(title = "Trivia · ${trivia.category}") {
        Text(trivia.question, color = Palette.Text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(10.dp))
        trivia.answers.forEachIndexed { i, answer ->
            val answered = picked >= 0
            val background = when {
                answered && i == trivia.correct -> Palette.Calm.copy(alpha = 0.30f)
                answered && i == picked -> Palette.Alert.copy(alpha = 0.30f)
                else -> Palette.CardRaised
            }
            Text(
                (if (answered && i == trivia.correct) "✅ " else if (answered && i == picked) "❌ " else "") + answer,
                color = Palette.Text,
                fontSize = 15.sp,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(background)
                    .clickable(enabled = !answered) { picked = i }
                    .padding(horizontal = 14.dp, vertical = 11.dp),
            )
        }
        if (picked >= 0) {
            Text(
                if (picked == trivia.correct) "Correct!" else "Not quite. New question tomorrow.",
                color = if (picked == trivia.correct) Palette.Calm else Palette.Muted,
                fontSize = 13.sp,
                modifier = Modifier.padding(top = 6.dp),
            )
        }
    }
}

@Composable
internal fun OnThisDayCard(events: List<HistoryEvent>) {
    if (events.isEmpty()) return
    val uri = LocalUriHandler.current
    Card(title = "On this day") {
        events.forEachIndexed { index, event ->
            if (index > 0) Line()
            Row(
                Modifier.fillMaxWidth().clickable(enabled = event.link.isNotEmpty()) { uri.openUri(event.link) }.padding(vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text("${event.year}", color = Palette.Accent, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    Text(event.text, color = Palette.Text, fontSize = 14.sp, maxLines = 5, overflow = TextOverflow.Ellipsis)
                }
                if (event.image != null) {
                    Spacer(Modifier.width(12.dp))
                    AsyncImage(
                        model = event.image,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.size(72.dp).clip(RoundedCornerShape(12.dp)).background(Palette.CardRaised),
                    )
                }
            }
        }
        Caption("From Wikipedia.")
    }
}

// ---------- News tab: games and the comic ----------

@Composable
internal fun FreeGamesCard(games: List<FreeGame>) {
    if (games.isEmpty()) return
    val uri = LocalUriHandler.current
    Card(title = "Free PC games right now") {
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            games.forEach { game ->
                Column(Modifier.width(210.dp).clickable(enabled = game.link.isNotEmpty()) { uri.openUri(game.link) }) {
                    AsyncImage(
                        model = game.image,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(12.dp)).background(Palette.CardRaised),
                    )
                    Text(game.title, color = Palette.Text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("FREE", color = Palette.Calm, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        game.worth?.let {
                            Spacer(Modifier.width(6.dp))
                            Text("US" + it, color = Palette.Muted, fontSize = 12.sp, textDecoration = TextDecoration.LineThrough)
                        }
                    }
                    Text(
                        game.store + (game.ends?.let { end -> if (Format.isPast(end)) "" else " · ends ${Format.countdown(end)}" } ?: ""),
                        color = Palette.Muted,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        Caption("Swipe sideways; tap to claim. Listed by GamerPower. Offers can end early.")
    }
}

@Composable
internal fun GameDealsCard(deals: List<GameDeal>) {
    if (deals.isEmpty()) return
    val uri = LocalUriHandler.current
    Card(title = "Best game deals") {
        deals.forEachIndexed { index, deal ->
            if (index > 0) Line()
            Row(
                Modifier.fillMaxWidth().clickable(enabled = deal.link.isNotEmpty()) { uri.openUri(deal.link) }.padding(vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AsyncImage(
                    model = deal.image,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(width = 96.dp, height = 44.dp).clip(RoundedCornerShape(8.dp)).background(Palette.CardRaised),
                )
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(deal.title, color = Palette.Text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        listOfNotNull(deal.store.ifEmpty { null }, deal.score?.let { "Metacritic $it" } ?: deal.steamRating).joinToString(" · "),
                        color = Palette.Muted,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(String.format(Locale.US, "US$%.2f", deal.sale), color = Palette.Calm, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    Text("−${deal.percentOff}%", color = Palette.Muted, fontSize = 12.sp)
                }
            }
        }
        Caption("Prices are in US dollars, from CheapShark. Tap a deal to open the store.")
    }
}

@Composable
internal fun ComicCard(comic: Comic?) {
    if (comic?.image == null) return
    val uri = LocalUriHandler.current
    Card(title = "xkcd · ${comic.title}") {
        // The comics are black on white, so they sit on a white panel.
        AsyncImage(
            model = comic.image,
            contentDescription = comic.title,
            contentScale = ContentScale.FillWidth,
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(Color.White)
                .clickable { uri.openUri(comic.link) }
                .padding(8.dp),
        )
        if (comic.caption.isNotEmpty()) Caption(comic.caption)
    }
}

// ---------- Space tab: news and planes ----------

@Composable
internal fun SpaceNewsCard(news: List<Headline>) {
    if (news.isEmpty()) return
    Card(title = "Spaceflight news") {
        news.take(6).forEachIndexed { index, item ->
            if (index > 0) Line()
            HeadlineRow(item)
        }
    }
}

/** Aircraft in the air near Bowen right now, fetched when the Space tab is opened. */
@Composable
internal fun PlanesCard() {
    var planes by remember { mutableStateOf<List<Live.Plane>?>(null) }
    var failed by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        try {
            planes = Live.planesNearBowen()
        } catch (e: Exception) {
            failed = true
        }
    }
    Card(title = "Planes overhead now") {
        val list = planes
        when {
            failed -> Text("Could not load live aircraft. It needs a connection, and the free service limits how often it can be asked.", color = Palette.Muted, fontSize = 14.sp)
            list == null -> Text("Looking up…", color = Palette.Muted, fontSize = 14.sp)
            list.isEmpty() -> Text("No aircraft in the air within about 250 km right now.", color = Palette.Muted, fontSize = 14.sp)
            else -> list.take(8).forEachIndexed { index, plane ->
                if (index > 0) Line()
                Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("✈️", fontSize = 18.sp)
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(plane.callsign.ifEmpty { "Unknown" }, color = Palette.Text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                        Text(
                            listOfNotNull(
                                plane.country.ifEmpty { null },
                                plane.altitudeM?.let { String.format(Locale.US, "%,d m up", it.toInt()) },
                                plane.speedKmh?.let { "${it.toInt()} km/h" },
                                plane.heading?.let { "heading ${Live.compass(it)}" },
                            ).joinToString(" · "),
                            color = Palette.Muted,
                            fontSize = 12.sp,
                        )
                    }
                    Text("${plane.distanceKm.toInt()} km ${plane.bearing}", color = Palette.Accent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
        Caption("Live from the OpenSky Network when you open this tab. Only aircraft whose signals volunteers' receivers pick up are shown, so coverage near Bowen is patchy.")
    }
}

/** Everything from the extras section that belongs on the Today tab, in order. */
@Composable
internal fun TodayExtras(extras: Extras?) {
    if (extras == null) return
    HolidayCard(extras.holiday)
    WildlifeCard(extras.wildlife)
    TriviaCard(extras.trivia)
    FactCard(extras.fact)
    OnThisDayCard(extras.onThisDay)
}
