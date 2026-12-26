package com.dailyreport.app.data

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.view.View
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import java.io.File
import kotlin.coroutines.resume

/**
 * A still picture of the BOM'D OUT radar around Bowen, for the home-screen widget.
 *
 * A widget cannot show a live web page, so the site is opened in a hidden browser, set to its
 * newest radar frame with its buttons and panels hidden, and photographed. If the picture comes
 * out blank (some phones do not draw hidden browsers), the last good picture is kept.
 */
object RadarSnapshot {

    private const val URL = "https://bomdout.pages.dev/"
    /** The hidden browser's width in screen pixels; the saved picture is scaled down to [SAVED] wide. */
    private const val VIEW_PX = 1080
    private const val SAVED = 720
    private const val KEY_SHAPE = "widget_shape"
    private const val IMAGE_FILE = "radar_snapshot.png"
    private const val PREFS = "radar_snapshot"
    private const val KEY_TIME = "frame_time"
    private const val KEY_LABEL = "site_label"
    private const val KEY_ATTEMPT = "attempt_at"

    /** Goes up each time a new picture is saved, so a widget on screen knows to reload. */
    val changes = MutableStateFlow(0)

    private fun imageFile(context: Context) = File(context.filesDir, IMAGE_FILE)
    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** The saved picture, or null if none has been made yet. Call off the main thread. */
    fun load(context: Context): Bitmap? = try {
        imageFile(context).takeIf { it.exists() }?.let { BitmapFactory.decodeFile(it.path) }
    } catch (e: Exception) {
        null
    }

    /** When the saved picture was taken, in seconds since 1970; 0 if there is none. */
    fun frameTime(context: Context): Long = prefs(context).getLong(KEY_TIME, 0)

    /** The radar time the site showed when the picture was taken, if it showed one. */
    fun siteLabel(context: Context): String = prefs(context).getString(KEY_LABEL, "").orEmpty()

    /**
     * Height over width of the radar widget on the home screen, so the picture is taken in the
     * same shape and is never stretched or squashed. Returns true if it changed noticeably.
     */
    fun setShape(context: Context, widthDp: Float, heightDp: Float): Boolean {
        if (widthDp <= 0f || heightDp <= 0f) return false
        val shape = (heightDp / widthDp).coerceIn(0.4f, 2.5f)
        val old = prefs(context).getFloat(KEY_SHAPE, 1f)
        if (Math.abs(old - shape) < 0.03f) return false
        prefs(context).edit().putFloat(KEY_SHAPE, shape).apply()
        return true
    }

    private fun shape(context: Context): Float = prefs(context).getFloat(KEY_SHAPE, 1f)

    /** When a picture was last tried, in milliseconds, whether or not it worked. */
    fun attemptedAt(context: Context): Long = prefs(context).getLong(KEY_ATTEMPT, 0)

    /** Takes and saves a fresh picture. Returns false, keeping the old one, if it did not work. */
    suspend fun refresh(context: Context): Boolean {
        prefs(context).edit().putLong(KEY_ATTEMPT, System.currentTimeMillis()).apply()
        val (picture, label) = capture(context.applicationContext) ?: return false
        return withContext(Dispatchers.IO) {
            try {
                val scaled = Bitmap.createScaledBitmap(picture, SAVED, SAVED * picture.height / picture.width, true)
                val temp = File(context.filesDir, "$IMAGE_FILE.tmp")
                temp.outputStream().use { scaled.compress(Bitmap.CompressFormat.PNG, 100, it) }
                if (!temp.renameTo(imageFile(context))) {
                    temp.copyTo(imageFile(context), overwrite = true)
                    temp.delete()
                }
                prefs(context).edit()
                    .putLong(KEY_TIME, System.currentTimeMillis() / 1000)
                    .putString(KEY_LABEL, label)
                    .apply()
                changes.value++
                true
            } catch (e: Exception) {
                false
            }
        }
    }

    // ---------- The hidden browser ----------

    /**
     * Runs before the site's scripts. The site draws its smooth rain with WebGL, which a hidden
     * browser cannot photograph; with WebGL unavailable it falls back to plain radar images.
     */
    private const val NO_WEBGL_JS = """
(function () {
  function block(proto) {
    if (!proto || proto.__noWebgl) return;
    var original = proto.getContext;
    proto.getContext = function (type) {
      if (type === 'webgl2' || type === 'webgl' || type === 'experimental-webgl') return null;
      return original.apply(this, arguments);
    };
    proto.__noWebgl = true;
  }
  block(window.HTMLCanvasElement && HTMLCanvasElement.prototype);
  block(window.OffscreenCanvas && OffscreenCanvas.prototype);
})();
"""

    /** True once the site's map and radar timeline are ready. */
    private const val READY_JS =
        "!!(window.BOMDOUT && BOMDOUT.state && BOMDOUT.state.map && BOMDOUT.state.timestamps && BOMDOUT.state.timestamps.length)"

    /**
     * Stops the loop on the newest frame, centres on Bowen, hides everything but the map, and
     * returns the time the site shows for that frame.
     */
    private const val PREPARE_JS = """
(function () {
  try {
    var B = window.BOMDOUT, s = B.state;
    B.stopPlayback();
    B.scrubRadar(s.timestamps.length - 1);
    clearTimeout(s.resumeTimeout);
    var t = document.getElementById('timestampDisplay');
    var label = t ? t.textContent.trim() : '';
    var css = document.createElement('style');
    css.textContent = '#mainContainer > :not(#map), body > :not(#mainContainer), .leaflet-control-container { display: none !important; }';
    document.head.appendChild(css);
    s.map.invalidateSize();
    s.map.setView(B.CONFIG.center, B.CONFIG.zoom, { animate: false });
    return label;
  } catch (e) {
    return '';
  }
})()
"""

    /**
     * Checked just before the picture: keeps the loop stopped, and answers with the time the
     * site shows, or "again" if it is not on the newest frame yet (after jumping there again).
     */
    private const val SETTLED_JS = """
(function () {
  try {
    var B = window.BOMDOUT, s = B.state, last = s.timestamps.length - 1;
    if (s.isPlaying) B.stopPlayback();
    clearTimeout(s.resumeTimeout);
    if (s.currentIndex !== last) { B.scrubRadar(last); clearTimeout(s.resumeTimeout); return 'again'; }
    var t = document.getElementById('timestampDisplay');
    return t ? t.textContent.trim() : '';
  } catch (e) {
    return '';
  }
})()
"""

    /** True once every picture on the page (map and radar tiles) has finished loading. */
    private const val LOADED_JS = "Array.prototype.every.call(document.images, function (i) { return i.complete; })"

    @SuppressLint("SetJavaScriptEnabled")
    private suspend fun capture(context: Context): Pair<Bitmap, String>? = withContext(Dispatchers.Main) {
        val viewHeight = (VIEW_PX * shape(context)).toInt()
        val view = WebView(context)
        try {
            withTimeoutOrNull(60_000) {
                view.settings.javaScriptEnabled = true
                view.settings.domStorageEnabled = true
                view.setBackgroundColor(Color.BLACK)
                view.measure(
                    View.MeasureSpec.makeMeasureSpec(VIEW_PX, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(viewHeight, View.MeasureSpec.EXACTLY),
                )
                view.layout(0, 0, VIEW_PX, viewHeight)

                if (WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
                    WebViewCompat.addDocumentStartJavaScript(view, NO_WEBGL_JS, setOf("*"))
                }
                suspendCancellableCoroutine<Unit> { done ->
                    view.webViewClient = object : WebViewClient() {
                        // Older WebViews without start scripts: as early as possible instead.
                        override fun onPageStarted(page: WebView, url: String, favicon: Bitmap?) {
                            if (!WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
                                page.evaluateJavascript(NO_WEBGL_JS, null)
                            }
                        }

                        override fun onPageFinished(page: WebView, url: String) {
                            if (done.isActive) done.resume(Unit)
                        }
                    }
                    view.loadUrl(URL)
                }

                // Wait for the site's own start-up (map, then the list of radar frames).
                var ready = false
                for (i in 0 until 50) {
                    if (run(view, READY_JS) == "true") {
                        ready = true
                        break
                    }
                    delay(500)
                }
                if (!ready) return@withTimeoutOrNull null

                run(view, PREPARE_JS)
                var label = ""
                // Up to three tries for the site to settle on the newest frame. Each gives its
                // tiles time to arrive, then up to 12 s more for stragglers.
                for (attempt in 0 until 3) {
                    delay(4_000)
                    for (i in 0 until 24) {
                        if (run(view, LOADED_JS) == "true") break
                        delay(500)
                    }
                    delay(1_500)
                    label = text(run(view, SETTLED_JS))
                    if (label != "again") break
                }
                if (label == "again") label = ""

                // Diagnostics for the widget's shape: what size the page thinks it is.
                android.util.Log.i(
                    "RadarSnapshot",
                    "view ${VIEW_PX}x$viewHeight shape ${shape(context)} page " + run(
                        view,
                        "(function(){var m=document.getElementById('map');return innerWidth+'x'+innerHeight+' dpr '+devicePixelRatio+' map '+(m?m.offsetWidth+'x'+m.offsetHeight:'none')+' vv '+(window.visualViewport?visualViewport.width+'x'+visualViewport.height+' s'+visualViewport.scale:'');})()",
                    ),
                )
                val picture = Bitmap.createBitmap(VIEW_PX, viewHeight, Bitmap.Config.ARGB_8888)
                view.draw(Canvas(picture))
                try {
                    context.getExternalFilesDir(null)?.let { dir ->
                        java.io.File(dir, "radar_raw.png").outputStream().use { picture.compress(Bitmap.CompressFormat.PNG, 100, it) }
                    }
                } catch (e: Exception) {
                    // Only a debugging copy.
                }
                if (isBlank(picture)) null else picture to label
            }
        } catch (e: Exception) {
            null
        } finally {
            view.stopLoading()
            view.destroy()
        }
    }

    private suspend fun run(view: WebView, script: String): String = suspendCancellableCoroutine<String> { done ->
        view.evaluateJavascript(script) { result -> if (done.isActive) done.resume(result ?: "") }
    }

    /** evaluateJavascript hands strings back JSON-quoted. */
    private fun text(result: String): String = try {
        (Json.parseToJsonElement(result) as? JsonPrimitive)?.content.orEmpty()
    } catch (e: Exception) {
        ""
    }

    /** A picture where nearly every sampled spot is the same colour was not really drawn. */
    private fun isBlank(picture: Bitmap): Boolean {
        val first = picture.getPixel(picture.width / 2, picture.height / 2)
        var different = 0
        for (gx in 1 until 20) {
            for (gy in 1 until 20) {
                val pixel = picture.getPixel(picture.width * gx / 20, picture.height * gy / 20)
                val gap = Math.abs(Color.red(pixel) - Color.red(first)) +
                    Math.abs(Color.green(pixel) - Color.green(first)) +
                    Math.abs(Color.blue(pixel) - Color.blue(first))
                if (gap > 24) different++
            }
        }
        return different < 10
    }
}
