package com.dailyreport.app.ui

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.dailyreport.app.data.Format
import com.dailyreport.app.data.Headline
import com.dailyreport.app.data.Report
import kotlinx.coroutines.launch

/** A story in the feed, with the topic it came from. */
private class Post(val story: Headline, val topic: String)

private const val ALL = "All"
private const val GAMES = "Games"

/** Stories opened since the app started, so they can be shown as read. */
private val readStories = mutableStateMapOf<String, Boolean>()

/** Short names, so all the topics fit along the top. */
private fun topicName(id: String, title: String): String = when (id) {
    "australia" -> "Aus"
    "climate" -> "Climate"
    "tech" -> "Tech"
    else -> title
}

/**
 * The news as one long feed, in the manner of Reddit: topics along the top, which stay put, then
 * post after post with the newest first. Cards or a compact list, as the reader prefers.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun NewsTab(report: Report, modifier: Modifier, notices: @Composable () -> Unit) {
    val section = report.news
    val extras = report.extras?.data
    val posts = remember(section) {
        section?.data?.groups.orEmpty()
            .flatMap { group -> group.items.map { Post(it, topicName(group.id, group.title)) } }
            .distinctBy { it.story.link }
            // The times are all in the same form, so they sort as text.
            .sortedByDescending { it.story.published.orEmpty() }
    }
    val hasGames = extras != null && (extras.newGames.isNotEmpty() || extras.freeGames.isNotEmpty() || extras.gameDeals.isNotEmpty())
    val topics = remember(posts, hasGames) {
        listOf(ALL) + section?.data?.groups.orEmpty().filter { it.items.isNotEmpty() }.map { topicName(it.id, it.title) } +
            if (hasGames) listOf(GAMES) else emptyList()
    }

    var topic by rememberSaveable { mutableStateOf(ALL) }
    val shownTopic = if (topic in topics) topic else ALL
    val shown = remember(posts, shownTopic) { if (shownTopic == ALL) posts else posts.filter { it.topic == shownTopic } }

    val settings = LocalContext.current.getSharedPreferences("news", Context.MODE_PRIVATE)
    var compact by remember { mutableStateOf(settings.getBoolean("compact", false)) }

    val list = rememberLazyListState()
    val scope = rememberCoroutineScope()

    LazyColumn(modifier, state = list, contentPadding = PaddingValues(bottom = PAGE_BOTTOM)) {
        stickyHeader(key = "topics") {
            TopicBar(
                topics = topics,
                selected = shownTopic,
                onSelect = {
                    topic = it
                    scope.launch { list.scrollToItem(0) }
                },
                // Close together, so all seven show whole beside the layout button.
                gap = 5.dp,
            ) {
                LayoutButton(compact) {
                    compact = !compact
                    settings.edit().putBoolean("compact", compact).apply()
                }
            }
        }
        item(key = "notices") {
            Column(Modifier.padding(horizontal = 20.dp)) {
                notices()
                if (section?.stale == true) Text("News was not updated last night.", color = Palette.Warm, fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp))
                if (posts.isEmpty() && shownTopic != GAMES) Text("No news yet. Pull down to refresh.", color = Palette.Muted, fontSize = 14.sp, modifier = Modifier.padding(top = 20.dp))
            }
        }
        if (shownTopic == GAMES && extras != null) {
            item(key = "games") {
                Column(Modifier.padding(horizontal = 20.dp).padding(top = 18.dp), verticalArrangement = Arrangement.spacedBy(34.dp)) {
                    NewGamesCard(extras.newGames, rule = false)
                    FreeGamesCard(extras.freeGames, rule = extras.newGames.isNotEmpty())
                    GameDealsCard(extras.gameDeals)
                }
            }
        } else {
            items(shown, key = { it.story.link }, contentType = { if (compact) 0 else if (it.story.image != null) 1 else 2 }) { post ->
                val label = if (shownTopic == ALL) post.topic else null
                if (compact) CompactPost(post.story, label) else CardPost(post.story, label)
                Box(Modifier.fillMaxWidth().height(1.dp).background(Palette.Hairline))
            }
        }
    }
}

// ---------- The topics ----------

/**
 * A page's topics along its top, used by News and Weather. [gap] is the room either side of each
 * word, and [end] goes at the right-hand side.
 */
@Composable
internal fun TopicBar(topics: List<String>, selected: String, onSelect: (String) -> Unit, gap: Dp = 10.dp, end: @Composable () -> Unit = {}) {
    val accent = LocalAccent.current
    Column(Modifier.fillMaxWidth().background(Palette.Background)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()).padding(start = 20.dp - gap)) {
                topics.forEach { topic ->
                    val on = topic == selected
                    // The underline is as wide as its word.
                    Column(Modifier.clickable { onSelect(topic) }.padding(horizontal = gap).width(androidx.compose.foundation.layout.IntrinsicSize.Max)) {
                        Text(
                            topic,
                            color = if (on) Palette.Text else Palette.Muted,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(top = 14.dp, bottom = 10.dp),
                        )
                        Box(Modifier.fillMaxWidth().height(3.dp).background(if (on) accent else Color.Transparent))
                    }
                }
            }
            end()
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(Palette.Outline))
    }
}

/** Switches between cards and the compact list; the drawing shows what a tap changes to. */
@Composable
private fun LayoutButton(compact: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.clickable(onClickLabel = if (compact) "Show as cards" else "Show as a compact list", onClick = onClick)
            .padding(start = 8.dp, end = 20.dp, top = 12.dp, bottom = 12.dp),
    ) {
        Canvas(Modifier.size(20.dp)) {
            val line = 1.8.dp.toPx()
            if (compact) {
                drawRoundRect(Palette.Muted, Offset(line, line), Size(size.width - 2 * line, size.height * 0.52f), CornerRadius(3.dp.toPx()), style = Stroke(line))
                drawLine(Palette.Muted, Offset(line, size.height * 0.84f), Offset(size.width - line, size.height * 0.84f), line, StrokeCap.Round)
            } else {
                for (y in listOf(0.2f, 0.5f, 0.8f)) {
                    drawLine(Palette.Muted, Offset(line, size.height * y), Offset(size.width - line, size.height * y), line, StrokeCap.Round)
                }
            }
        }
    }
}

// ---------- Posts ----------

private val SOURCE_COLORS = mapOf(
    "ABC News" to Color(0xFF4FA8FF),
    "BBC News" to Color(0xFFFF6B6B),
    "Al Jazeera" to Color(0xFFFFB547),
    "Carbon Brief" to Color(0xFF5EE0A0),
    "Ars Technica" to Color(0xFFFF8A4C),
    "PC Gamer" to Color(0xFFF472B6),
    "3D Printing Industry" to Color(0xFF2DD4BF),
    "Hackaday" to Color(0xFFD9E04C),
    "The Guardian" to Color(0xFF7CA8FF),
    "TechCrunch" to Color(0xFF4ADE80),
    "Wired" to Color(0xFFE5E5EA),
    "The Decoder" to Color(0xFFA78BFA),
)

/** Who published it, how long ago, and the topic when the feed is mixed. */
@Composable
private fun PostSource(item: Headline, topic: String?) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.size(24.dp).clip(CircleShape).background(SOURCE_COLORS[item.source] ?: Palette.Muted),
            contentAlignment = Alignment.Center,
        ) {
            Text(item.source.take(1).uppercase(), color = Palette.Background, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }
        Text(item.source, color = Palette.Text, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, modifier = Modifier.padding(start = 8.dp))
        val ago = Format.ago(item.published)
        if (ago.isNotEmpty()) Text(" · $ago", color = Palette.Muted, fontSize = 12.sp, maxLines = 1)
        Spacer(Modifier.weight(1f))
        if (topic != null) Text(topic, color = Palette.Muted, fontSize = 12.sp, maxLines = 1)
    }
}

@Composable
private fun openStory(item: Headline): () -> Unit {
    val uri = LocalUriHandler.current
    return {
        readStories[item.link] = true
        try {
            uri.openUri(item.link)
        } catch (e: Exception) {
            // No browser to open it with.
        }
    }
}

@Composable
private fun CardPost(item: Headline, topic: String?) {
    val context = LocalContext.current
    Column(Modifier.fillMaxWidth().clickable(onClick = openStory(item)).padding(horizontal = 20.dp).padding(top = 16.dp, bottom = 6.dp)) {
        PostSource(item, topic)
        Text(
            item.title,
            color = if (readStories[item.link] == true) Palette.Muted else Palette.Text,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 4,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 10.dp),
        )
        if (item.image != null) {
            AsyncImage(
                model = item.image,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.padding(top = 12.dp).fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(14.dp)),
            )
        }
        Row(
            Modifier.clickable { share(context, item) }.padding(top = 10.dp, bottom = 10.dp, end = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Canvas(Modifier.size(14.dp)) {
                // An arrow leaving a tray.
                val line = 1.6.dp.toPx()
                val mid = size.width / 2
                drawLine(Palette.Muted, Offset(mid, line), Offset(mid, size.height * 0.66f), line, StrokeCap.Round)
                drawLine(Palette.Muted, Offset(mid, line), Offset(mid - size.width * 0.24f, size.height * 0.30f), line, StrokeCap.Round)
                drawLine(Palette.Muted, Offset(mid, line), Offset(mid + size.width * 0.24f, size.height * 0.30f), line, StrokeCap.Round)
                drawLine(Palette.Muted, Offset(line, size.height * 0.62f), Offset(line, size.height - line), line, StrokeCap.Round)
                drawLine(Palette.Muted, Offset(line, size.height - line), Offset(size.width - line, size.height - line), line, StrokeCap.Round)
                drawLine(Palette.Muted, Offset(size.width - line, size.height - line), Offset(size.width - line, size.height * 0.62f), line, StrokeCap.Round)
            }
            Text("Share", color = Palette.Muted, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 8.dp))
        }
    }
}

@Composable
private fun CompactPost(item: Headline, topic: String?) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = openStory(item)).padding(horizontal = 20.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                item.title,
                color = if (readStories[item.link] == true) Palette.Muted else Palette.Text,
                fontSize = 15.sp,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                listOf(item.source, Format.ago(item.published), topic.orEmpty()).filter { it.isNotEmpty() }.joinToString(" · "),
                color = Palette.Muted,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
        if (item.image != null) {
            Spacer(Modifier.width(12.dp))
            Thumbnail(item)
        }
    }
}

private fun share(context: Context, item: Headline) {
    val send = Intent(Intent.ACTION_SEND).setType("text/plain")
        .putExtra(Intent.EXTRA_SUBJECT, item.title)
        .putExtra(Intent.EXTRA_TEXT, "${item.title}\n${item.link}")
    try {
        context.startActivity(Intent.createChooser(send, null))
    } catch (e: Exception) {
        // Nothing on the phone can share it.
    }
}

// ---------- Headline rows, used by the Today and Space tabs ----------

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

/** The story's picture, or the source's initials when the feed supplies none. */
@Composable
private fun Thumbnail(item: Headline) {
    val shape = RoundedCornerShape(12.dp)
    if (item.image != null) {
        AsyncImage(
            model = item.image,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.size(width = 92.dp, height = 70.dp).clip(shape),
        )
    } else {
        Box(
            Modifier.size(width = 92.dp, height = 70.dp).clip(shape),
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
