package com.dailyreport.app.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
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
        SpaceWidget().updateAll(context)
        RadarWidget().updateAll(context)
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

/** Dark rounded panel shared by every widget; tapping it opens the app. */
@Composable
fun WidgetFrame(
    compact: Boolean = false,
    onClick: Action = actionStartActivity<MainActivity>(),
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(ColorProvider(Palette.Card))
            .cornerRadius(22.dp)
            .padding(if (compact) 8.dp else 12.dp)
            .clickable(onClick),
        verticalAlignment = if (compact) Alignment.CenterVertically else Alignment.Top,
        horizontalAlignment = if (compact) Alignment.CenterHorizontally else Alignment.Start,
        content = content,
    )
}

@Composable
fun WidgetText(
    text: String,
    size: TextUnit = 13.sp,
    color: Color = Palette.Text,
    bold: Boolean = false,
    maxLines: Int = 1,
    modifier: GlanceModifier = GlanceModifier,
) {
    Text(
        text = text,
        modifier = modifier,
        maxLines = maxLines,
        style = TextStyle(
            color = ColorProvider(color),
            fontSize = size,
            fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
        ),
    )
}

@Composable
fun WidgetLabel(text: String) {
    WidgetText(text.uppercase(), size = 10.sp, color = Palette.Muted, bold = true)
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
