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

    val sciFi = Looks.current.sciFi
    val gridLine = Palette.Accent.copy(alpha = 0.05f)
    Column(
        Modifier
            .fillMaxSize()
            .background(Palette.Background)
            // The sci-fi look has a faint grid behind everything, like a console screen.
            .drawBehind {
                if (sciFi) {
                    val step = 28.dp.toPx()
                    var x = 0f
                    while (x < size.width) {
                        drawLine(gridLine, Offset(x, 0f), Offset(x, size.height), strokeWidth = 1f)
                        x += step
                    }
                    var y = 0f
                    while (y < size.height) {
                        drawLine(gridLine, Offset(0f, y), Offset(size.width, y), strokeWidth = 1f)
                        y += step
                    }
                }
            }
            .safeDrawingPadding(),
    ) {
        Header(report, error)
        UpdateBanner()
        TabRow(
            selectedTabIndex = pager.currentPage,
            containerColor = if (sciFi) Color.Transparent else Palette.Background,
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
                        if (sciFi) title.uppercase() else title,
                        fontSize = if (sciFi) 12.sp else 13.sp,
                        fontFamily = if (sciFi) FontFamily.Monospace else null,
                        letterSpacing = if (sciFi) 1.sp else TextUnit.Unspecified,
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
                    Modifier.fillMaxSize().verticalScroll(scroll).padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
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
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sciFi = Looks.current.sciFi
    Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (sciFi) Format.today().uppercase() else Format.today(),
                color = if (sciFi) Palette.Accent else Palette.Text,
                fontSize = if (sciFi) 19.sp else 22.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = if (sciFi) FontFamily.Monospace else null,
                letterSpacing = if (sciFi) 1.sp else TextUnit.Unspecified,
                modifier = Modifier.weight(1f),
            )
            // Switches between the classic and sci-fi looks; the widgets follow.
            Text(
                if (sciFi) "◈ SCI-FI" else "◇ Classic",
                color = Palette.Accent,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                fontFamily = if (sciFi) FontFamily.Monospace else null,
                modifier = Modifier
                    .clip(if (sciFi) CutCornerShape(6.dp) else RoundedCornerShape(50))
                    .border(1.dp, Palette.Accent.copy(alpha = 0.5f), if (sciFi) CutCornerShape(6.dp) else RoundedCornerShape(50))
                    .clickable {
                        Looks.toggle(context)
                        scope.launch { updateAllWidgets(context) }
                    }
                    .padding(horizontal = 10.dp, vertical = 6.dp),
            )
        }
        Text(
            if (sciFi) "// SYNC ${Format.updated(report?.generatedAt).uppercase()}" else "Updated ${Format.updated(report?.generatedAt)}",
            color = Palette.Muted,
            fontSize = if (sciFi) 11.sp else 12.sp,
            fontFamily = if (sciFi) FontFamily.Monospace else null,
        )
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
    val sciFi = Looks.current.sciFi
    // Sci-fi panels have two cut corners, a thin glowing edge and a faint top-to-bottom sheen.
    val shape = if (sciFi) CutCornerShape(topStart = 16.dp, bottomEnd = 16.dp) else RoundedCornerShape(20.dp)
    val edge = tint ?: Palette.Accent
    Column(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .then(
                if (sciFi) {
                    Modifier
                        .background(Brush.verticalGradient(listOf(Palette.CardRaised.copy(alpha = 0.92f), Palette.Card.copy(alpha = 0.92f))))
                        .background(tint?.copy(alpha = 0.14f) ?: Color.Transparent)
                        .border(1.dp, Brush.linearGradient(listOf(edge.copy(alpha = 0.75f), edge.copy(alpha = 0.12f))), shape)
                } else {
                    Modifier.background(tint?.copy(alpha = 0.16f) ?: Palette.Card)
                }
            )
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(16.dp),
    ) {
        if (title != null) {
            Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                if (sciFi) Text("▸ ", color = Palette.Accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Text(
                    title.uppercase(),
                    color = if (sciFi) Palette.Accent.copy(alpha = 0.85f) else Palette.Muted,
                    fontSize = if (sciFi) 11.sp else 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    fontFamily = if (sciFi) FontFamily.Monospace else null,
                    letterSpacing = if (sciFi) 1.5.sp else TextUnit.Unspecified,
                    modifier = Modifier.weight(1f),
                )
                if (stale) Text("not updated last night", color = Palette.Warm, fontSize = 11.sp)
            }
        }
        content()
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

@Composable
internal fun Caption(text: String) {
    Text(text, color = Palette.Muted, fontSize = 11.sp, modifier = Modifier.padding(top = 8.dp))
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
