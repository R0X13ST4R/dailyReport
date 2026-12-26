package com.dailyreport.app.art

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import androidx.core.content.res.ResourcesCompat
import com.dailyreport.app.R

/** Pictures for the water tracker: bars built from bottles, a progress ring and a row of bottles. */
object WaterArt {

    private const val WATER = 0xFF4CA6FF.toInt()
    private const val GOOD = 0xFF5EE0A0.toInt()
    private const val EMPTY = 0x1FFFFFFF
    private const val TEXT = 0xFFF2F2F5.toInt()
    private const val MUTED = 0xFF8B8B96.toInt()

    private var regular: Typeface? = null
    private var bold: Typeface? = null

    /** The app's font for drawing text into pictures. */
    fun face(context: Context, heavy: Boolean): Typeface {
        val cached = if (heavy) bold else regular
        if (cached != null) return cached
        val loaded = ResourcesCompat.getFont(context, if (heavy) R.font.adventor_bold else R.font.adventor_regular) ?: Typeface.DEFAULT
        if (heavy) bold = loaded else regular = loaded
        return loaded
    }

    class Day(val label: String, val ml: Int, val today: Boolean = false)

    private fun fill(color: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color }

    private fun text(face: Typeface, size: Float, color: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = face
        textSize = size
        this.color = color
        textAlign = Paint.Align.CENTER
    }

    /**
     * One bar per day, stacked from [serve] ml blocks so the bottles can be counted, with the
     * litres above each bar and the day under it. Days at the goal are green; today is outlined.
     * [labels] off leaves just the bars and the goal line, for narrow charts.
     */
    fun bottleBars(
        context: Context,
        days: List<Day>,
        goal: Int,
        serve: Int,
        width: Int,
        height: Int,
        accent: Int,
        labels: Boolean = true,
    ): Bitmap {
        val w = width.coerceAtLeast(40)
        val h = height.coerceAtLeast(30)
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        if (days.isEmpty()) return bitmap
        val canvas = Canvas(bitmap)
        val regularFace = face(context, false)
        val boldFace = face(context, true)

        val labelSize = if (labels) h * 0.075f else 0f
        val topRoom = if (labels) labelSize * 1.6f else h * 0.04f
        val bottomRoom = if (labels) labelSize * 1.9f else 0f
        val chartTop = topRoom
        val chartBottom = h - bottomRoom
        val chartHeight = chartBottom - chartTop
        val most = maxOf(goal, days.maxOf { it.ml }, serve).toFloat()
        // Room above the tallest bar or the goal, whichever is higher.
        val scale = chartHeight / (most * 1.08f)

        val slot = w.toFloat() / days.size
        val barWidth = slot * 0.64f
        val gap = maxOf(1.5f, h * 0.008f)
        val corner = minOf(barWidth * 0.22f, h * 0.025f)

        // The goal line, behind the bars.
        val goalY = chartBottom - goal * scale
        val dash = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0x66FFFFFF
            strokeWidth = maxOf(1.5f, h * 0.006f)
            pathEffect = DashPathEffect(floatArrayOf(h * 0.025f, h * 0.02f), 0f)
        }
        canvas.drawLine(0f, goalY, w.toFloat(), goalY, dash)

        days.forEachIndexed { i, day ->
            val x = i * slot + (slot - barWidth) / 2
            val color = if (day.ml >= goal) GOOD else WATER
            val blocks = day.ml / serve
            val part = (day.ml % serve).toFloat() / serve
            val block = serve * scale
            // A faint empty slot up to the goal, so a short day still shows what was missing.
            canvas.drawRoundRect(RectF(x, goalY, x + barWidth, chartBottom), corner, corner, fill(EMPTY))
            var bottom = chartBottom
            for (b in 0 until blocks) {
                val top = bottom - block
                canvas.drawRoundRect(RectF(x, top + gap / 2, x + barWidth, bottom - gap / 2), corner, corner, fill(color))
                bottom = top
            }
            if (part > 0f) {
                val top = bottom - block * part
                canvas.drawRoundRect(RectF(x, top + gap / 2, x + barWidth, bottom - gap / 2), corner, corner, fill(color and 0x00FFFFFF or 0xAA000000.toInt()))
                bottom = top
            }
            if (day.today) {
                val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = maxOf(2f, h * 0.01f)
                    this.color = accent
                }
                val pad = ring.strokeWidth
                canvas.drawRoundRect(RectF(x - pad, minOf(bottom, goalY) - pad, x + barWidth + pad, chartBottom + pad), corner + pad, corner + pad, ring)
            }
            if (labels) {
                val cx = x + barWidth / 2
                val litres = if (day.ml == 0) "–" else String.format(java.util.Locale.US, "%.1f", day.ml / 1000.0)
                val valuePaint = text(boldFace, labelSize, if (day.today) accent else if (day.ml >= goal) GOOD else TEXT)
                canvas.drawText(litres, cx, minOf(bottom, goalY) - labelSize * 0.45f, valuePaint)
                val dayPaint = text(if (day.today) boldFace else regularFace, labelSize, if (day.today) TEXT else MUTED)
                canvas.drawText(day.label, cx, h - labelSize * 0.45f, dayPaint)
            }
        }
        return bitmap
    }

    /** A ring filled to [fraction], with a big figure and a small line in the middle. */
    fun ring(context: Context, fraction: Float, size: Int, accent: Int, big: String, small: String): Bitmap {
        val s = size.coerceAtLeast(40)
        val bitmap = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val stroke = s * 0.09f
        val box = RectF(stroke, stroke, s - stroke, s - stroke)
        val track = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = stroke
            color = 0x22FFFFFF
        }
        canvas.drawArc(box, 0f, 360f, false, track)
        val done = fraction.coerceIn(0f, 1f)
        val arc = Paint(track).apply {
            color = if (fraction >= 1f) GOOD else accent
            strokeCap = Paint.Cap.ROUND
        }
        if (done > 0f) canvas.drawArc(box, -90f, 360f * done, false, arc)
        canvas.drawText(big, s / 2f, s / 2f + s * 0.07f, text(face(context, true), s * 0.2f, TEXT))
        canvas.drawText(small, s / 2f, s / 2f + s * 0.22f, text(face(context, false), s * 0.09f, MUTED))
        return bitmap
    }

    /** A row of bottles, one per serve of the goal: drunk ones filled, the rest outlined. */
    fun bottles(count: Int, goalCount: Int, width: Int, height: Int, accent: Int): Bitmap {
        val w = width.coerceAtLeast(40)
        val h = height.coerceAtLeast(20)
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val total = maxOf(goalCount, count, 1)
        val slot = w.toFloat() / total
        val bottleW = minOf(slot * 0.62f, h * 0.42f)
        val outline = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = maxOf(1.5f, bottleW * 0.08f)
            color = 0x55FFFFFF
        }
        for (i in 0 until total) {
            val cx = i * slot + slot / 2
            val left = cx - bottleW / 2
            val right = cx + bottleW / 2
            val neckW = bottleW * 0.42f
            val top = h * 0.06f
            val shoulder = h * 0.28f
            val bottom = h * 0.96f
            val path = Path().apply {
                moveTo(cx - neckW / 2, top)
                lineTo(cx + neckW / 2, top)
                lineTo(cx + neckW / 2, top + h * 0.1f)
                quadTo(right, top + h * 0.12f, right, shoulder)
                lineTo(right, bottom - bottleW * 0.2f)
                quadTo(right, bottom, right - bottleW * 0.2f, bottom)
                lineTo(left + bottleW * 0.2f, bottom)
                quadTo(left, bottom, left, bottom - bottleW * 0.2f)
                lineTo(left, shoulder)
                quadTo(left, top + h * 0.12f, cx - neckW / 2, top + h * 0.1f)
                close()
            }
            if (i < count) {
                canvas.drawPath(path, fill(if (count >= goalCount) GOOD else accent))
            } else {
                canvas.drawPath(path, outline)
            }
        }
        return bitmap
    }
}
