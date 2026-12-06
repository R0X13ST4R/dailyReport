package com.dailyreport.app.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import com.dailyreport.app.widget.updateAllWidgets
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.draw.drawBehind
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.border
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dailyreport.app.data.Format
import com.dailyreport.app.data.Report
import kotlinx.coroutines.launch

internal const val TAB_TODAY = 0
internal const val TAB_WEATHER = 1
internal const val TAB_NEWS = 2
internal const val TAB_SPACE = 3
/** Health holds the watch data and the water counter. */
internal const val TAB_HEALTH = 4
private val TABS = listOf("Today", "Weather", "News", "Space", "Health")

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun ReportScreen(report: Report?, refreshing: Boolean, error: String?, onRefresh: () -> Unit) {
    val pager = rememberPagerState(pageCount = { TABS.size })
    val scope = rememberCoroutineScope()
    val goTo: (Int) -> Unit = { page -> scope.launch { pager.animateScrollToPage(page) } }

    // Set when the radar widget is tapped: the map opens full screen over whichever tab is showing.
    if (Shortcuts.openRadar) BomdOutFullScreen(onClose = { Shortcuts.openRadar = false })
    if (Shortcuts.showHealthPrivacy) HealthPrivacyDialog(onClose = { Shortcuts.showHealthPrivacy = false })

    Column(Modifier.fillMaxSize().background(Palette.Background).safeDrawingPadding()) {
        Header(report, error)
        UpdateBanner()
        TabRow(
            selectedTabIndex = pager.currentPage,
            containerColor = Palette.Background,
            contentColor = Palette.Accent,
        ) {
            TABS.forEachIndexed { index, title ->
                Tab(
                    selected = pager.currentPage == index,
                    onClick = { goTo(index) },
                    selectedContentColor = Palette.Accent,
                    unselectedContentColor = Palette.Muted,
                ) {
                    // Laid out by hand: the standard tab's side padding cut off "Weather" on a phone.
                    Text(
                        title,
                        fontSize = 13.sp,
                        softWrap = false,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        modifier = Modifier.padding(vertical = 14.dp),
                    )
                }
            }
        }
        PullToRefreshBox(isRefreshing = refreshing, onRefresh = onRefresh, modifier = Modifier.fillMaxSize()) {
            HorizontalPager(state = pager, modifier = Modifier.fillMaxSize(), verticalAlignment = Alignment.Top) { page ->
                val scroll = rememberScrollState()
                Column(
                    Modifier.fillMaxSize().verticalScroll(scroll).padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    if (page == TAB_HEALTH) {
                        // Health and water data live on the phone, so this works without a report.
                        HealthTab()
                    } else if (report == null) {
                        Card {
                            Text(
                                if (refreshing) "Downloading the first report…" else "No report yet. Pull down to refresh.",
                                color = Palette.Muted,
                            )
                        }
                    } else {
                        when (page) {
                            TAB_TODAY -> TodayTab(report, goTo)
                            TAB_WEATHER -> WeatherTab(report)
                            TAB_SPACE -> SpaceTab(report)
                            else -> NewsTab(report, scroll)
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                }
            }
        }
    }
}

@Composable
private fun Header(report: Report?, error: String?) {
    Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 6.dp)) {
        Text(Format.today(), color = Palette.Text, fontSize = 24.sp, fontWeight = FontWeight.Bold)
        Text("Updated ${Format.updated(report?.generatedAt)}", color = Palette.Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 2.dp))
        if (report != null && Format.isStale(report.generatedAt)) {
            Notice("This report is more than ${Format.STALE_AFTER_HOURS} hours old.")
        }
        if (error != null) Notice("Could not refresh: $error")
    }
}

@Composable
private fun Notice(text: String) {
    Text(
        text,
        color = Palette.Warm,
        fontSize = 13.sp,
        modifier = Modifier
            .padding(top = 8.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(Palette.Warm.copy(alpha = 0.12f))
            .padding(horizontal = 10.dp, vertical = 6.dp),
    )
}

// ---------- Building blocks shared by every tab ----------

@Composable
internal fun Card(
    title: String? = null,
    stale: Boolean = false,
    tint: Color? = null,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    // Explanations inside a titled card stay hidden until its small "i" is tapped.
    val notes = remember { NoteHolder() }
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(Palette.Card)
            .background(tint?.copy(alpha = 0.14f) ?: Color.Transparent)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(18.dp),
    ) {
        if (title != null) {
            Row(Modifier.fillMaxWidth().padding(bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    title.uppercase(),
                    color = Palette.Muted,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    letterSpacing = 0.9.sp,
                    modifier = Modifier.weight(1f),
                )
                if (stale) Text("not updated last night", color = Palette.Warm, fontSize = 11.sp)
                if (notes.has) {
                    Box(
                        Modifier
                            .padding(start = 8.dp)
                            .size(22.dp)
                            .clip(CircleShape)
                            .background(if (notes.open) Palette.Accent else Palette.CardRaised)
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

@Composable
internal fun Unavailable() {
    Text("Not available yet.", color = Palette.Muted, fontSize = 14.sp)
}

@Composable
internal fun Stat(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(label, color = Palette.Muted, fontSize = 11.sp, maxLines = 1)
        Text(value, color = Palette.Text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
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
        fontSize = 16.sp,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.clip(RoundedCornerShape(50)).background(color).padding(horizontal = 14.dp, vertical = 6.dp),
    )
}
