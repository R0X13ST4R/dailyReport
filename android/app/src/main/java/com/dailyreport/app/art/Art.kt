package com.dailyreport.app.art

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * Pictures drawn in code and shared by the app screen and the widgets (widgets can only show
 * bitmaps). Drawing them means the moon shows the exact phase rather than the nearest of eight.
 */
object Art {

    private const val MOON_DARK = 0xFF262B36.toInt()
    private const val MOON_LIT = 0xFFF3ECD6.toInt()
    private const val MOON_CRATER = 0xFFD9D0B4.toInt()
    private const val SUN = 0xFFFFB347.toInt()
    private const val MUTED = 0xFF8C97A6.toInt()
    private const val WATER = 0xFF4CA6FF.toInt()
    private const val WATER_DEEP = 0xFF2F7FD6.toInt()
    private const val GOOD = 0xFF7BD389.toInt()
    private const val GLASS = 0xFFB9C6D6.toInt()

    private fun paint(color: Int, stroke: Float? = null) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = color
        if (stroke != null) {
            style = Paint.Style.STROKE
            strokeWidth = stroke
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
    }

    /**
     * The moon at [fraction] of its cycle (0 = new, 0.5 = full). In the southern hemisphere the
     * waxing moon is lit on its left side, the reverse of the northern view.
     */
    fun moon(fraction: Double, sizePx: Int, southern: Boolean = true): Bitmap {
        val size = sizePx.coerceAtLeast(16)
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val c = size / 2f
        val r = size * 0.44f
        val f = ((fraction % 1.0) + 1.0) % 1.0
        val terminator = cos(2 * PI * f)

        canvas.drawCircle(c, c, r * 1.1f, paint(0x22F3ECD6))
        canvas.drawCircle(c, c, r, paint(MOON_DARK))

        val waxing = f < 0.5
        val litRight = waxing != southern
        val disc = RectF(c - r, c - r, c + r, c + r)
        val lit = Path().apply {
            moveTo(c, c - r)
            arcTo(disc, -90f, if (litRight) 180f else -180f)
            close()
        }
        val rx = (r * abs(terminator)).toFloat()
        val ellipse = Path().apply { addOval(RectF(c - rx, c - r, c + rx, c + r), Path.Direction.CW) }
        // Past the quarters the lit part bulges beyond the half disc; before them it is a crescent.
        lit.op(ellipse, if (terminator < 0) Path.Op.UNION else Path.Op.DIFFERENCE)
        canvas.drawPath(lit, paint(MOON_LIT))

        canvas.save()
        canvas.clipPath(lit)
        val crater = paint(MOON_CRATER)
        listOf(
            Triple(-0.35f, -0.30f, 0.16f), Triple(0.28f, -0.42f, 0.10f), Triple(0.38f, 0.12f, 0.18f),
            Triple(-0.18f, 0.36f, 0.13f), Triple(-0.52f, 0.10f, 0.08f), Triple(0.05f, -0.05f, 0.07f),
        ).forEach { (dx, dy, cr) -> canvas.drawCircle(c + dx * r, c + dy * r, cr * r, crater) }
        canvas.restore()
        return bitmap
    }

    /**
     * The sun's path across the day. [progress] is 0 at sunrise and 1 at sunset; outside that
     * range the sun is below the horizon and is not drawn.
     */
    fun sunArc(progress: Float, width: Int, height: Int): Bitmap {
        val w = width.coerceAtLeast(40)
        val h = height.coerceAtLeast(24)
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val unit = h / 100f
        val left = w * 0.08f
        val right = w * 0.92f
        val horizon = h * 0.84f
        val peak = h * 0.14f
        fun x(t: Float) = left + (right - left) * t
        fun y(t: Float) = horizon - sin(PI * t).toFloat() * (horizon - peak)
        fun arc(until: Float) = Path().apply {
            moveTo(x(0f), y(0f))
            var t = 0f
            while (t < until) {
                t = (t + 0.02f).coerceAtMost(until)
                lineTo(x(t), y(t))
            }
        }

        val dashed = paint(MUTED, 2.5f * unit).apply {
            pathEffect = DashPathEffect(floatArrayOf(5f * unit, 7f * unit), 0f)
            alpha = 150
        }
        canvas.drawPath(arc(1f), dashed)
        canvas.drawLine(0f, horizon, w.toFloat(), horizon, paint(MUTED, 2f * unit).apply { alpha = 120 })

        if (progress in 0f..1f) {
            // Fill the part of the day already gone, then the sun itself with a soft glow.
            val gone = arc(progress).apply {
                lineTo(x(progress), horizon)
                lineTo(x(0f), horizon)
                close()
            }
            canvas.drawPath(gone, paint(SUN).apply { alpha = 45 })
            canvas.drawPath(arc(progress), paint(SUN, 4f * unit))
            canvas.drawCircle(x(progress), y(progress), 15f * unit, paint(SUN).apply { alpha = 70 })
            canvas.drawCircle(x(progress), y(progress), 9f * unit, paint(SUN))
        }
        canvas.drawCircle(x(0f), horizon, 3f * unit, paint(MUTED))
        canvas.drawCircle(x(1f), horizon, 3f * unit, paint(MUTED))
        return bitmap
    }

    /** A tumbler filled to [fraction] of the daily goal (anything over 1 shows as full). */
    fun glass(fraction: Float, width: Int, height: Int): Bitmap {
        val w = width.coerceAtLeast(24)
        val h = height.coerceAtLeast(24)
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        // Keep the glass a sensible shape whatever box it is given.
        val glassHeight = h * 0.92f
        val glassWidth = minOf(w * 0.9f, glassHeight * 0.72f)
        val cx = w / 2f
        val top = (h - glassHeight) / 2f
        val bottom = top + glassHeight
        val topHalf = glassWidth / 2f
        val bottomHalf = topHalf * 0.72f
        val outline = Path().apply {
            moveTo(cx - topHalf, top)
            lineTo(cx - bottomHalf, bottom - bottomHalf * 0.25f)
            quadTo(cx - bottomHalf, bottom, cx - bottomHalf * 0.7f, bottom)
            lineTo(cx + bottomHalf * 0.7f, bottom)
            quadTo(cx + bottomHalf, bottom, cx + bottomHalf, bottom - bottomHalf * 0.25f)
            lineTo(cx + topHalf, top)
            close()
        }
        canvas.drawPath(outline, paint(0x22B9C6D6))

        val fill = fraction.coerceIn(0f, 1f)
        if (fill > 0f) {
            val level = bottom - (glassHeight * 0.94f) * fill
            val wave = glassHeight * 0.018f
            canvas.save()
            canvas.clipPath(outline)
            val water = Path().apply {
                moveTo(0f, level)
                var px = 0f
                val step = w / 24f
                while (px <= w) {
                    lineTo(px, level + sin(px / w * 4 * PI).toFloat() * wave)
                    px += step
                }
                lineTo(w.toFloat(), h.toFloat())
                lineTo(0f, h.toFloat())
                close()
            }
            canvas.drawPath(water, paint(if (fraction >= 1f) GOOD else WATER))
            canvas.drawRect(0f, level + glassHeight * 0.35f, w.toFloat(), h.toFloat(), paint(WATER_DEEP).apply { alpha = if (fraction >= 1f) 0 else 90 })
            canvas.restore()
        }
        canvas.drawPath(outline, paint(GLASS, maxOf(2f, glassWidth * 0.035f)))
        return bitmap
    }

    /** Daily totals as bars with the goal as a dashed line; days that met the goal are green. */
    fun waterBars(values: List<Int>, goal: Int, width: Int, height: Int): Bitmap {
        val w = width.coerceAtLeast(40)
        val h = height.coerceAtLeast(20)
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        if (values.isEmpty()) return bitmap
        val canvas = Canvas(bitmap)
        val top = maxOf(goal * 1.2f, (values.maxOrNull() ?: 0).toFloat(), 1f)
        val slot = w.toFloat() / values.size
        val barWidth = slot * 0.62f
        val radius = barWidth * 0.3f
        values.forEachIndexed { i, value ->
            val barHeight = maxOf(h * 0.03f, h * value / top)
            val x = i * slot + (slot - barWidth) / 2
            val color = when {
                value >= goal -> GOOD
                value > 0 -> WATER
                else -> 0x338C97A6
            }
            canvas.drawRoundRect(RectF(x, h - barHeight, x + barWidth, h.toFloat()), radius, radius, paint(color))
        }
        val goalY = h - h * goal / top
        val line = paint(GLASS, maxOf(1.5f, h * 0.012f)).apply {
            pathEffect = DashPathEffect(floatArrayOf(h * 0.06f, h * 0.06f), 0f)
            alpha = 170
        }
        canvas.drawLine(0f, goalY, w.toFloat(), goalY, line)
        return bitmap
    }
}
