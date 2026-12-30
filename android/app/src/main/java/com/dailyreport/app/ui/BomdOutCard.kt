package com.dailyreport.app.ui

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Color as AndroidColor
import android.view.MotionEvent
import android.view.ViewGroup
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

private const val BOMD_OUT_URL = "https://bomdout.pages.dev/"
private const val BOMD_OUT_HOST = "bomdout.pages.dev"

/**
 * The BOM'D OUT live map, shown inside the app, with a button to open it full screen.
 * [mode] picks the site's view to open in: null for its usual radar, or one of its own view
 * names such as "cyclones".
 */
@Composable
internal fun BomdOutCard(mode: String? = null, title: String = "BOM'D OUT live radar", height: Int = 460) {
    var fullScreen by remember { mutableStateOf(false) }

    Card(title = title) {
        // The map is a whole web page, so it only runs while its tab is showing and it is on
        // screen, and it is not built at all until it first is.
        val page = LocalPage.current
        var onScreen by remember { mutableStateOf(false) }
        val screenHeight = with(LocalDensity.current) { LocalConfiguration.current.screenHeightDp.dp.toPx() }
        // Its animation also holds still while the page scrolls, so scrolling stays smooth.
        val scrolling = LocalPageScroll.current?.isScrollInProgress == true
        val active = onScreen && !scrolling && (page < 0 || Shortcuts.settledPage == page) && !fullScreen && !Shortcuts.openRadar
        var built by remember { mutableStateOf(false) }
        if (onScreen && (page < 0 || Shortcuts.settledPage == page)) built = true
        Box(
            Modifier
                .fillMaxWidth()
                .height(height.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(Palette.Background)
                .onGloballyPositioned {
                    val box = it.boundsInWindow()
                    onScreen = box.bottom > 0f && box.top < screenHeight && box.height > 0f
                },
        ) {
            // While the map is open full screen the small one is removed, so only one copy runs.
            if (built && !fullScreen && !Shortcuts.openRadar) BomdOutView(Modifier.fillMaxSize(), mode, active)
            if (!built) Text("Loading map…", color = Palette.Muted, fontSize = 12.sp, modifier = Modifier.align(Alignment.Center))
        }
        Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Drag and pinch to move the map.", color = Palette.Muted, fontSize = 12.sp, modifier = Modifier.weight(1f))
            Text(
                "Full screen",
                color = Palette.Background,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(Palette.Accent)
                    .clickable { fullScreen = true }
                    .padding(horizontal = 14.dp, vertical = 7.dp),
            )
        }
    }

    if (fullScreen) BomdOutFullScreen(onClose = { fullScreen = false }, mode = mode)
}

/** Set from outside the screen (a widget tap) to ask for something to be opened. */
internal object Shortcuts {
    var openRadar by mutableStateOf(false)
    /** A tab to switch to, or -1. */
    var openTab by mutableStateOf(-1)
    /** The topic showing on the Weather tab. */
    var weatherTopic by mutableStateOf(WEATHER_NOW)
    /** The tab the pager has come to rest on. */
    var settledPage by mutableStateOf(0)
}

/** Which tab a piece of the screen is on, so live maps can pause when their tab is not showing. */
internal val LocalPage = compositionLocalOf { -1 }

/** The page's scroll, so a live map can hold still while the page moves. */
internal val LocalPageScroll = compositionLocalOf<androidx.compose.foundation.ScrollState?> { null }

/** The map over the whole screen, with a Close button. */
@Composable
internal fun BomdOutFullScreen(onClose: () -> Unit, mode: String? = null) {
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize().background(Palette.Background).statusBarsPadding()) {
            BomdOutView(Modifier.fillMaxSize(), mode)
            Text(
                "Close",
                color = Palette.Background,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(10.dp)
                    .clip(RoundedCornerShape(50))
                    .background(Palette.Accent)
                    .clickable(onClick = onClose)
                    .padding(horizontal = 16.dp, vertical = 8.dp),
            )
        }
    }
}

@Composable
private fun BomdOutView(modifier: Modifier, mode: String? = null, active: Boolean = true) {
    AndroidView(
        modifier = modifier,
        factory = { context -> bomdOutWebView(context, mode) },
        // A paused page stops animating and drawing, so an off-screen map costs nothing.
        update = { view -> if (active) view.onResume() else view.onPause() },
        onRelease = { it.destroy() },
    )
}

// The site is a script-driven map and remembers its settings in page storage, so both are needed.
@SuppressLint("SetJavaScriptEnabled", "ClickableViewAccessibility")
private fun bomdOutWebView(context: Context, mode: String?): WebView = WebView(context).apply {
    layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
    setBackgroundColor(AndroidColor.TRANSPARENT)
    settings.javaScriptEnabled = true
    settings.domStorageEnabled = true
    webViewClient = object : WebViewClient() {
        // Opens the asked-for view by pressing the site's own button for it, once it exists.
        override fun onPageFinished(view: WebView, url: String) {
            if (mode == null) return
            view.evaluateJavascript(
                "(function(){var n=0;var t=setInterval(function(){var b=document.querySelector('[data-mode=\"$mode\"]');" +
                    "if(b){b.click();clearInterval(t);}else if(++n>80){clearInterval(t);}},250);})()",
                null,
            )
        }
        // Links that leave the site open in the phone's browser rather than inside the card.
        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
            if (request.url.host == BOMD_OUT_HOST) return false
            try {
                context.startActivity(Intent(Intent.ACTION_VIEW, request.url).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            } catch (e: Exception) {
                // No app can open the link; stay where we are.
            }
            return true
        }
    }
    // Keep finger drags on the map from scrolling the page or swiping to the next tab.
    setOnTouchListener { view, event ->
        if (event.actionMasked == MotionEvent.ACTION_DOWN) view.parent?.requestDisallowInterceptTouchEvent(true)
        false
    }
    loadUrl(BOMD_OUT_URL)
}
