package com.dailyreport.app.ui

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.dailyreport.app.data.Format
import com.dailyreport.app.data.Headline
import com.dailyreport.app.data.Report

@Composable
internal fun NewsTab(report: Report, scroll: ScrollState) {
    val section = report.news
    val groups = section?.data?.groups.orEmpty().filter { it.items.isNotEmpty() }
    if (groups.isEmpty()) {
        Card(title = "News", stale = section?.stale ?: false) { Unavailable() }
        return
    }

    var selected by rememberSaveable { mutableIntStateOf(0) }
    val group = groups[selected.coerceIn(0, groups.lastIndex)]

    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        groups.forEachIndexed { index, item ->
            val active = item.id == group.id
            Text(
                item.title,
                color = if (active) Palette.Background else Palette.Text,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(if (active) Palette.Accent else Palette.Card)
                    .clickable { selected = index }
                    .padding(horizontal = 16.dp, vertical = 8.dp),
            )
        }
    }
    if (section?.stale == true) {
        Text("News was not updated last night.", color = Palette.Warm, fontSize = 12.sp)
    }

    // The first story that has a picture leads the section as a large card.
    val lead = group.items.firstOrNull { it.image != null }
    val rest = group.items.filter { it !== lead }
    if (lead != null) LeadStory(lead)
    HeadlineList(rest.take(FIRST_BATCH))
    // Games and the comic sit with the tech, games and 3D printing headlines.
    if (group.id == "tech") {
        val extras = report.extras?.data
        if (extras != null) {
            FreeGamesCard(extras.freeGames)
            GameDealsCard(extras.gameDeals)
            ComicCard(extras.comic)
        }
    }

    // More headlines appear as the reader nears the bottom, a batch at a time.
    val older = rest.drop(FIRST_BATCH)
    var shown by rememberSaveable(group.id) { mutableIntStateOf(0) }
    LaunchedEffect(group.id, older.size) {
        snapshotFlow { scroll.maxValue - scroll.value < LOAD_AHEAD_PX && shown < older.size }
            .collect { nearEnd -> if (nearEnd) shown = minOf(shown + BATCH, older.size) }
    }
    if (older.isNotEmpty()) {
        HeadlineList(older.take(shown))
        Text(
            if (shown < older.size) "Loading more…" else "That is every story saved for this section. New ones arrive overnight.",
            color = Palette.Muted,
            fontSize = 12.sp,
            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
        )
    }
}

private const val FIRST_BATCH = 9
private const val BATCH = 10
private const val LOAD_AHEAD_PX = 1500

@Composable
private fun HeadlineList(items: List<Headline>) {
    if (items.isEmpty()) return
    Card {
        items.forEachIndexed { index, item ->
            if (index > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(Palette.CardRaised))
            HeadlineRow(item)
        }
    }
}

@Composable
private fun LeadStory(item: Headline) {
    val uri = LocalUriHandler.current
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(Palette.Card)
            .clickable { uri.openUri(item.link) },
    ) {
        AsyncImage(
            model = item.image,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f).background(Palette.CardRaised),
        )
        Column(Modifier.padding(16.dp)) {
            Text(item.title, color = Palette.Text, fontSize = 19.sp, fontWeight = FontWeight.Bold, maxLines = 4, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(6.dp))
            Byline(item)
        }
    }
}

@Composable
internal fun HeadlineRow(item: Headline) {
    val uri = LocalUriHandler.current
    Row(
        Modifier.fillMaxWidth().clickable { uri.openUri(item.link) }.padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(item.title, color = Palette.Text, fontSize = 15.sp, maxLines = 3, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(4.dp))
            Byline(item)
        }
        Spacer(Modifier.width(12.dp))
        Thumbnail(item)
    }
}

@Composable
private fun Byline(item: Headline) {
    val ago = Format.ago(item.published)
    Text(
        if (ago.isEmpty()) item.source else "${item.source} · $ago",
        color = Palette.Muted,
        fontSize = 12.sp,
        maxLines = 1,
    )
}

/** The story's picture, or a tile with the source's initials when the feed supplies none. */
@Composable
private fun Thumbnail(item: Headline) {
    val shape = RoundedCornerShape(12.dp)
    if (item.image != null) {
        AsyncImage(
            model = item.image,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.size(width = 92.dp, height = 70.dp).clip(shape).background(Palette.CardRaised),
        )
    } else {
        Box(
            Modifier.size(width = 92.dp, height = 70.dp).clip(shape).background(Palette.CardRaised),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                item.source.split(" ").mapNotNull { it.firstOrNull()?.uppercase() }.take(2).joinToString(""),
                color = Palette.Muted,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}
