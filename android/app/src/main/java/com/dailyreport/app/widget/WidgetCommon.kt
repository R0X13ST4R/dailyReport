package com.dailyreport.app.widget

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import android.net.Uri
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import android.util.TypedValue
import androidx.core.content.res.ResourcesCompat
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import com.dailyreport.app.R
import kotlin.math.ceil
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceModifier
import androidx.glance.action.Action
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.ColumnScope
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.padding
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.dailyreport.app.data.EnsoPoint
import com.dailyreport.app.data.Report
import com.dailyreport.app.data.ReportRepository
import com.dailyreport.app.ui.MainActivity
import com.dailyreport.app.ui.Palette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Redraws every widget from the saved report. Safe to call when no widgets are placed. */
suspend fun updateAllWidgets(context: Context) {
    try {
        WeatherWidget().updateAll(context)
        EnsoWidget().updateAll(context)
        WarningsWidget().updateAll(context)
        SummaryWidget().updateAll(context)
        NewsWidget().updateAll(context)
        MoonWidget().updateAll(context)
        WaterWidget().updateAll(context)
        updateWaterStyles(context)
        SpaceWidget().updateAll(context)
        RadarWidget().updateAll(context)
        SpacePictureWidget().updateAll(context)
    } catch (e: Exception) {
        // A widget failing to redraw must never crash a refresh.
    }
}

suspend fun loadReport(context: Context): Report? =
    withContext(Dispatchers.IO) { ReportRepository.cached(context) }

/**
 * The saved report for a widget's content. A widget that is still on screen is only recomposed
 * on update, not rebuilt, so this reloads the report whenever a new one has been downloaded.
 */
@Composable
fun rememberReport(context: Context, initial: Report?): Report? {
    val version by ReportRepository.version.collectAsState()
    return produceState(initial, version) { value = loadReport(context) }.value
}

private const val EDGE = "com.microsoft.emmx"

/** A tap that opens [url] in Edge, or in the phone's usual browser if Edge is not installed. */
internal fun openInEdge(context: Context, url: String): Action {
    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    if (context.packageManager.getLaunchIntentForPackage(EDGE) != null) intent.setPackage(EDGE)
    return androidx.glance.appwidget.action.actionStartActivity(intent)
}

/** Pure black panel shared by every widget; tapping it opens the app. */
@Composable
fun WidgetFrame(
    compact: Boolean = false,
    onClick: Action = actionStartActivity<MainActivity>(),
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(ImageProvider(R.drawable.widget_black))
            .cornerRadius(24.dp)
            .padding(if (compact) 8.dp else 12.dp)
            .clickable(onClick),
        verticalAlignment = if (compact) Alignment.CenterVertically else Alignment.Top,
        horizontalAlignment = if (compact) Alignment.CenterHorizontally else Alignment.Start,
        content = content,
    )
}

/**
 * Text in the app's font. Widgets can only use the phone's own fonts, so each piece of text is
 * drawn to a picture in Adventor and shown as an image. Lines wrap to the widget's width.
 */
@Composable
fun WidgetText(
    text: String,
    size: TextUnit = 13.sp,
    color: Color = Palette.Text,
    bold: Boolean = false,
    maxLines: Int = 1,
    modifier: GlanceModifier = GlanceModifier,
) {
    val context = LocalContext.current
    val room = (LocalSize.current.width.value - 24f).coerceAtLeast(40f)
    val picture = textPicture(context, text, size.value, color, bold, maxLines, room)
    Image(ImageProvider(picture), contentDescription = text, modifier = modifier)
}

@Composable
fun WidgetLabel(text: String) {
    WidgetText(text, size = 11.sp, color = Palette.Muted, bold = true)
}

private var regularFace: Typeface? = null
private var boldFace: Typeface? = null

private fun face(context: Context, bold: Boolean): Typeface {
    val cached = if (bold) boldFace else regularFace
    if (cached != null) return cached
    val loaded = ResourcesCompat.getFont(context, if (bold) R.font.adventor_bold else R.font.adventor_regular)
        ?: Typeface.DEFAULT
    if (bold) boldFace = loaded else regularFace = loaded
    return loaded
}

/** Draws [text] at [sizeSp] in the app's font, wrapped to at most [maxWidthDp] and [maxLines]. */
fun textPicture(context: Context, text: String, sizeSp: Float, color: Color, bold: Boolean, maxLines: Int, maxWidthDp: Float): Bitmap {
    val metrics = context.resources.displayMetrics
    val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = face(context, bold)
        textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, sizeSp, metrics)
        this.color = color.toArgb()
    }
    val shown = text.ifEmpty { " " }
    val limit = (maxWidthDp * metrics.density).toInt().coerceAtLeast(1)
    val natural = ceil(paint.measureText(shown)).toInt().coerceAtLeast(1)
    val layout = StaticLayout.Builder.obtain(shown, 0, shown.length, paint, minOf(natural, limit))
        .setMaxLines(maxLines)
        .setEllipsize(TextUtils.TruncateAt.END)
        .setIncludePad(false)
        .setLineSpacing(0f, 1.08f)
        .build()
    val lines = minOf(layout.lineCount, maxLines).coerceAtLeast(1)
    var width = 1
    for (i in 0 until lines) width = maxOf(width, ceil(layout.getLineWidth(i)).toInt())
    // A little room above and below, so stacked lines of text don't touch.
    val pad = (paint.textSize * 0.14f).toInt()
    val height = layout.getLineBottom(lines - 1).coerceAtLeast(1) + pad * 2
    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    // Marked with the screen's density, so the widget shows it at its real size.
    bitmap.density = metrics.densityDpi
    val canvas = Canvas(bitmap)
    canvas.translate(0f, pad.toFloat())
    layout.draw(canvas)
    return bitmap
}

/** Glance has no canvas, so the trend line is drawn to a bitmap and shown as an image. */
fun sparkline(points: List<EnsoPoint>, color: Color, width: Int = 320, height: Int = 90, weeks: Int = 104): Bitmap {
    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val recent = points.takeLast(weeks) // 104 weekly readings is about two years
    if (recent.size < 2) return bitmap

    val canvas = Canvas(bitmap)
    val values = recent.map { it.anom }
    val top = maxOf(1.0, values.max()) + 0.2
    val bottom = minOf(-1.0, values.min()) - 0.2
    val inset = 6f
    fun y(value: Double) = (inset + (height - 2 * inset) * (top - value) / (top - bottom)).toFloat()
    fun x(index: Int) = inset + (width - 2 * inset) * index / (values.size - 1)

    val zero = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = Palette.Muted.copy(alpha = 0.5f).toArgb()
        strokeWidth = 2f
    }
    canvas.drawLine(0f, y(0.0), width.toFloat(), y(0.0), zero)

    val path = Path()
    values.forEachIndexed { i, value ->
        if (i == 0) path.moveTo(x(i), y(value)) else path.lineTo(x(i), y(value))
    }
    val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = color.toArgb()
        style = Paint.Style.STROKE
        strokeWidth = 5f
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    canvas.drawPath(path, line)

    val dot = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color.toArgb() }
    canvas.drawCircle(x(values.lastIndex), y(values.last()), 7f, dot)
    return bitmap
}

/** The El Nino colour on widgets: the widgets' red rather than the app's warm orange. */
internal fun widgetEnso(status: String): androidx.compose.ui.graphics.Color =
    if (status == "El Nino") com.dailyreport.app.ui.TabAccents.Widget else Palette.enso(status)
