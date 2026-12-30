package com.dailyreport.app.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import kotlin.math.abs
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dailyreport.app.data.Format
import com.dailyreport.app.data.Report
import kotlinx.coroutines.launch

// Order chosen by the user: Today, Water, Weather, Space, News.
internal const val TAB_TODAY = 0
internal const val TAB_WATER = 1
internal const val TAB_WEATHER = 2
internal const val TAB_SPACE = 3
internal const val TAB_NEWS = 4
/** Room at the foot of every page, so its last line clears the tab bar and the fade above it. */
internal val PAGE_BOTTOM = 175.dp

private val TABS = listOf("Today", "Water", "Weather", "Space", "News")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReportScreen(report: Report?, refreshing: Boolean, error: String?, onRefresh: () -> Unit) {
    val pager = rememberPagerState(pageCount = { TABS.size })
    val scope = rememberCoroutineScope()
    val goTo: (Int) -> Unit = { page -> scope.launch { pager.animateScrollToPage(page) } }

    // The accent follows the tab on screen.
    LaunchedEffect(pager) {
        snapshotFlow { pager.currentPage }.collect { TabAccents.current = TabAccents.all[it] }
    }
    LaunchedEffect(pager) {
        snapshotFlow { pager.settledPage }.collect { Shortcuts.settledPage = it }
    }

    // Set when a water reminder is tapped.
    LaunchedEffect(Shortcuts.openTab) {
        if (Shortcuts.openTab >= 0) {
            pager.scrollToPage(Shortcuts.openTab)
            Shortcuts.openTab = -1
        }
    }

    // Set when the radar widget is tapped: the map opens full screen over whichever tab is showing.
    if (Shortcuts.openRadar) BomdOutFullScreen(onClose = { Shortcuts.openRadar = false })

    Box(Modifier.fillMaxSize().background(Palette.Background)) {
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            UpdateBanner()
            PullToRefreshBox(isRefreshing = refreshing, onRefresh = onRefresh, modifier = Modifier.fillMaxSize()) {
                HorizontalPager(
                    state = pager,
                    modifier = Modifier.fillMaxSize(),
                    verticalAlignment = Alignment.Top,
                    // The pages either side are built ahead of time, so a swipe never waits for one.
                    beyondViewportPageCount = 1,
                    key = { it },
                ) { page ->
                    val scroll = rememberScrollState()
                    CompositionLocalProvider(LocalAccent provides TabAccents.all[page], LocalPage provides page, LocalPageScroll provides scroll) {
                        // The tabs either side are kept built so a swipe is instant, but they are only
                        // drawn once part of them slides onto the screen. Read while drawing, so this
                        // costs no recomposition.
                        val pageModifier = Modifier.fillMaxSize().drawWithContent {
                            val away = abs(pager.currentPage - page + pager.currentPageOffsetFraction)
                            if (away < 0.999f) drawContent()
                        }
                        if (page == TAB_NEWS && report != null) {
                            // Hundreds of stories, so this page is a list that only builds what is on screen.
                            NewsTab(report, pageModifier) { Notices(report, error) }
                        } else if (page == TAB_WEATHER && report != null) {
                            WeatherTab(report, scroll, pageModifier) { Notices(report, error) }
                        } else Column(
                            pageModifier
                                .verticalScroll(scroll)
                                .padding(horizontal = 20.dp)
                                .padding(top = 10.dp, bottom = PAGE_BOTTOM),
                            // With no panels, this gap and each section's divider separate one section from the next.
                            verticalArrangement = Arrangement.spacedBy(34.dp),
                        ) {
                            if (page != TAB_TODAY) Notices(report, error)
                            if (page == TAB_WATER) {
                                // The water log lives on the phone, so this works without a report.
                                WaterTab()
                            } else if (report == null) {
                                if (page == TAB_TODAY) Header(report, error)
                                Card(rule = false) {
                                    Text(
                                        if (refreshing) "Downloading the first report…" else "No report yet. Pull down to refresh.",
                                        color = Palette.Muted,
                                    )
                                }
                            } else {
                                when (page) {
                                    TAB_TODAY -> TodayTab(report, goTo) { Header(report, error) }
                                    else -> SpaceTab(report)
                                }
                            }
                        }
                    }
                }
            }
        }
        // The page fades to black just above the tab bar, which is solid black to the screen's edges.
        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth()) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(72.dp)
                    .background(Brush.verticalGradient(listOf(Color.Transparent, Palette.Background))),
            )
            TabBar(
                selected = pager.currentPage,
                onSelect = goTo,
                modifier = Modifier.background(Palette.Background).navigationBarsPadding().padding(horizontal = 12.dp).padding(bottom = 6.dp),
            )
        }
    }
}

/** The date and when the report was made, at the top of the Today page. */
@Composable
private fun Header(report: Report?, error: String?) {
    Column(Modifier.padding(top = 6.dp, bottom = 16.dp)) {
        Text(Format.today(), color = Palette.Text, fontSize = 26.sp, fontWeight = FontWeight.Bold)
        Text("Updated ${Format.updated(report?.generatedAt)}", color = Palette.Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 2.dp))
        Notices(report, error)
    }
}

/** Anything wrong with the report. Shown on every page, and takes no room when all is well. */
@Composable
private fun Notices(report: Report?, error: String?) {
    val old = report != null && Format.isStale(report.generatedAt)
    if (!old && error == null) return
    Column {
        if (old) Notice("This report is more than ${Format.STALE_AFTER_HOURS} hours old.")
        if (error != null) Notice("Could not refresh: $error")
    }
}

@Composable
private fun Notice(text: String) {
    Text(
        text,
        color = Palette.Warm,
        fontSize = 13.sp,
        modifier = Modifier.padding(top = 6.dp),
    )
}

// ---------- The tab bar ----------

@Composable
private fun TabBar(selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth()) {
        TABS.forEachIndexed { index, title ->
            val on = index == selected
            val accent = TabAccents.all[index]
            val tint by animateColorAsState(if (on) accent else Palette.Muted, label = "tab")
            Column(
                Modifier
                    .weight(1f)
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onSelect(index) }
                    .padding(vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Canvas(Modifier.size(22.dp)) { tabIcon(index, tint) }
                Text(
                    title,
                    color = tint,
                    fontSize = 10.sp,
                    fontWeight = if (on) FontWeight.Bold else FontWeight.Normal,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.padding(top = 3.dp),
                )
            }
        }
    }
}

/** Simple line icons for the tabs, drawn to the size of the canvas. */
private fun DrawScope.tabIcon(index: Int, color: Color) {
    val w = size.width
    val h = size.height
    val line = Stroke(1.8.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
    when (index) {
        TAB_TODAY -> {
            val c = Offset(w / 2, h / 2)
            drawCircle(color, w * 0.2f, c, style = line)
            for (i in 0 until 8) {
                val a = Math.toRadians(i * 45.0)
                val from = Offset(c.x + (kotlin.math.cos(a) * w * 0.32).toFloat(), c.y + (kotlin.math.sin(a) * h * 0.32).toFloat())
                val to = Offset(c.x + (kotlin.math.cos(a) * w * 0.44).toFloat(), c.y + (kotlin.math.sin(a) * h * 0.44).toFloat())
                drawLine(color, from, to, line.width, StrokeCap.Round)
            }
        }
        TAB_WEATHER -> {
            val p = Path()
            p.moveTo(w * 0.24f, h * 0.76f)
            p.lineTo(w * 0.78f, h * 0.76f)
            p.arcTo(Rect(Offset(w * 0.78f, h * 0.60f), w * 0.16f), 90f, -200f, false)
            p.arcTo(Rect(Offset(w * 0.52f, h * 0.46f), w * 0.22f), -25f, -155f, false)
            p.arcTo(Rect(Offset(w * 0.26f, h * 0.62f), w * 0.14f), -80f, -190f, false)
            p.close()
            drawPath(p, color, style = line)
        }
        TAB_NEWS -> {
            drawRoundRect(color, Offset(w * 0.14f, h * 0.18f), Size(w * 0.72f, h * 0.64f), androidx.compose.ui.geometry.CornerRadius(w * 0.1f), style = line)
            drawLine(color, Offset(w * 0.30f, h * 0.38f), Offset(w * 0.70f, h * 0.38f), line.width, StrokeCap.Round)
            drawLine(color, Offset(w * 0.30f, h * 0.52f), Offset(w * 0.70f, h * 0.52f), line.width, StrokeCap.Round)
            drawLine(color, Offset(w * 0.30f, h * 0.66f), Offset(w * 0.54f, h * 0.66f), line.width, StrokeCap.Round)
        }
        TAB_SPACE -> {
            val c = Offset(w / 2, h / 2)
            drawCircle(color, w * 0.2f, c, style = line)
            rotate(-22f, c) {
                drawOval(color, Offset(w * 0.06f, h * 0.36f), Size(w * 0.88f, h * 0.28f), style = line)
            }
        }
        else -> {
            val p = Path()
            p.moveTo(w * 0.5f, h * 0.12f)
            p.cubicTo(w * 0.5f, h * 0.12f, w * 0.22f, h * 0.44f, w * 0.22f, h * 0.62f)
            p.arcTo(Rect(Offset(w * 0.5f, h * 0.62f), w * 0.28f), 180f, -180f, false)
            p.cubicTo(w * 0.78f, h * 0.44f, w * 0.5f, h * 0.12f, w * 0.5f, h * 0.12f)
            p.close()
            drawPath(p, color, style = line)
        }
    }
}

// ---------- Building blocks shared by every tab ----------

/** The divider that starts each section: a thin plain line across the page. */
@Composable
internal fun SectionRule() {
    Box(Modifier.fillMaxWidth().padding(bottom = 18.dp).height(1.dp).background(Palette.Outline))
}

/**
 * One section of a page: a divider, a title and the content straight on the black, with no panel.
 * [rule] is off for content that belongs to the section above.
 */
@Composable
internal fun Card(
    title: String? = null,
    stale: Boolean = false,
    onClick: (() -> Unit)? = null,
    rule: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    val accent = LocalAccent.current
    // Explanations inside a titled card stay hidden until its small "i" is tapped.
    val notes = remember { NoteHolder() }
    Column(Modifier.fillMaxWidth()) {
    if (rule) SectionRule()
    Column(
        Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
    ) {
        if (title != null) {
            Row(Modifier.fillMaxWidth().padding(bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    title,
                    color = Palette.Text,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (stale) Text("not updated", color = Palette.Warm, fontSize = 11.sp)
                if (notes.has) {
                    Box(
                        Modifier
                            .padding(start = 8.dp)
                            .size(22.dp)
                            .clip(CircleShape)
                            .background(if (notes.open) accent else Palette.Background)
                            .border(1.dp, if (notes.open) accent else Palette.Outline, CircleShape)
                            .clickable { notes.open = !notes.open },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("i", color = if (notes.open) Palette.Background else Palette.Muted, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
        CompositionLocalProvider(LocalNotes provides if (title != null) notes else null) {
            content()
        }
    }
    }
}

@Composable
internal fun Unavailable() {
    Text("Not available yet.", color = Palette.Muted, fontSize = 14.sp)
}

@Composable
internal fun Stat(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(label, color = Palette.Muted, fontSize = 11.sp, maxLines = 1)
        Text(value, color = Palette.Text, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1, modifier = Modifier.padding(top = 2.dp))
    }
}

/** A row of equally wide stats. */
@Composable
internal fun StatRow(vararg stats: Pair<String, String>) {
    Row(Modifier.fillMaxWidth()) {
        stats.forEach { (label, value) -> Stat(label, value, Modifier.weight(1f)) }
    }
}

/** Whether a card has explanations, and whether they are showing. */
internal class NoteHolder {
    var has by mutableStateOf(false)
    var open by mutableStateOf(false)
}

internal val LocalNotes = compositionLocalOf<NoteHolder?> { null }

/** A line of explanation. Inside a titled card it only shows once the card's "i" has been tapped. */
@Composable
internal fun Caption(text: String) {
    val holder = LocalNotes.current
    if (holder != null) {
        SideEffect { holder.has = true }
        if (!holder.open) return
    }
    Text(text, color = Palette.Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 10.dp))
}

@Composable
internal fun EnsoBadge(text: String, color: Color) {
    Text(
        text,
        color = Palette.Background,
        fontSize = 15.sp,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.clip(RoundedCornerShape(50)).background(color).padding(horizontal = 14.dp, vertical = 6.dp),
    )
}
