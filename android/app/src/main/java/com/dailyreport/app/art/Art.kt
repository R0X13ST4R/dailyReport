package com.dailyreport.app.art

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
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
    private const val MOON_SHADOW = 0xF205070C.toInt()
    private const val SUN = 0xFFFFB347.toInt()
    private const val MUTED = 0xFF8C97A6.toInt()
    private const val WATER = 0xFF4CA6FF.toInt()
    private const val WATER_TOP = 0xFF8CC8FF.toInt()
    private const val WATER_DEEP = 0xFF2F7FD6.toInt()
    private const val GOOD = 0xFF7BD389.toInt()
    private const val GOOD_TOP = 0xFFB2EDBC.toInt()
    private const val DRUM = 0xFF6F9CCB.toInt()
    private const val GLASS = 0xFFB9C6D6.toInt()

    private const val MOON_TEXTURE_ASSET = "moon_full.webp"
    private var moonTexture: Bitmap? = null
    private var moonTextureTried = false

    private fun paint(color: Int, stroke: Float? = null) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = color
        if (stroke != null) {
            style = Paint.Style.STROKE
            strokeWidth = stroke
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
    }

    /** The full-moon photograph the phases are cut from, or null if the app has none bundled. */
    @Synchronized
    fun moonTexture(context: Context): Bitmap? {
        if (!moonTextureTried) {
            moonTextureTried = true
            moonTexture = try {
                context.applicationContext.assets.open(MOON_TEXTURE_ASSET).use { BitmapFactory.decodeStream(it) }
            } catch (e: Exception) {
                null
            }
        }
        return moonTexture
    }

    /**
     * The moon at [fraction] of its cycle (0 = new, 0.5 = full). With a [texture] (a north-up
     * photo of the full moon) the phase is made by shading the unlit part of the photo; without
     * one it is drawn. In the southern hemisphere the moon appears upside down compared with the
     * northern view, so the waxing moon is lit on its left.
     */
    fun moon(fraction: Double, sizePx: Int, southern: Boolean = true, texture: Bitmap? = null): Bitmap {
        val size = sizePx.coerceAtLeast(16)
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val c = size / 2f
        val r = size * (if (texture != null) 0.48f else 0.44f)
        val f = ((fraction % 1.0) + 1.0) % 1.0
        val terminator = cos(2 * PI * f)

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

        if (texture != null) {
            canvas.save()
            if (southern) canvas.rotate(180f, c, c)
            canvas.drawBitmap(texture, null, disc, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
            canvas.restore()

            // Shade the unlit side, with a soft edge like the real terminator. A little of the
            // surface still shows through, as earthshine does.
            // The shadow reaches past the limb on the dark side only, so its blurred edge never
            // dims the rim of the lit side.
            val big = r * 1.3f
            val whole = Path().apply { addCircle(c, c, big, Path.Direction.CW) }
            val beyondLitLimb = Path().apply {
                moveTo(c, c - big)
                arcTo(RectF(c - big, c - big, c + big, c + big), -90f, if (litRight) 180f else -180f)
                close()
                op(Path().apply { addCircle(c, c, r, Path.Direction.CW) }, Path.Op.DIFFERENCE)
            }
            val shadow = Path(whole).apply {
                op(lit, Path.Op.DIFFERENCE)
                op(beyondLitLimb, Path.Op.DIFFERENCE)
            }
            if (!shadow.isEmpty) {
                val soft = paint(MOON_SHADOW).apply { maskFilter = BlurMaskFilter(maxOf(1f, r * 0.07f), BlurMaskFilter.Blur.NORMAL) }
                canvas.drawPath(shadow, soft)
            }
            // The blur and the oversized shadow spill past the limb; trim back to a clean circle.
            val outside = Path().apply {
                fillType = Path.FillType.EVEN_ODD
                addRect(0f, 0f, size.toFloat(), size.toFloat(), Path.Direction.CW)
                addCircle(c, c, r, Path.Direction.CW)
            }
            canvas.drawPath(outside, Paint(Paint.ANTI_ALIAS_FLAG).apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR) })
            return bitmap
        }

        canvas.drawCircle(c, c, r * 1.1f, paint(0x22F3ECD6))
        canvas.drawCircle(c, c, r, paint(MOON_DARK))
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

    /**
     * A see-through water drum filled to [fraction] (anything over 1 shows as full, in green):
     * a ribbed barrel with a lid and bung, a tap at the bottom and level marks up the side.
     */
    fun drum(fraction: Float, width: Int, height: Int): Bitmap {
        val w = width.coerceAtLeast(24)
        val h = height.coerceAtLeast(24)
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        // Keep the drum a sensible shape whatever box it is given, leaving room for the tap.
        val drumWidth = minOf(w * 0.80f, h * 0.66f)
        val ry = drumWidth * 0.13f
        val cx = w * 0.46f
        val left = cx - drumWidth / 2
        val right = cx + drumWidth / 2
        val top = h * 0.05f + ry
        val bottom = h * 0.97f - ry
        val line = maxOf(2f, drumWidth * 0.025f)
        val full = fraction >= 1f

        val body = Path().apply {
            moveTo(left, top)
            lineTo(left, bottom)
            arcTo(RectF(left, bottom - ry, right, bottom + ry), 180f, -180f)
            lineTo(right, top)
            arcTo(RectF(left, top - ry, right, top + ry), 0f, -180f)
            close()
        }
        canvas.drawPath(body, paint(0x226F9CCB))

        val fill = fraction.coerceIn(0f, 1f)
        if (fill > 0f) {
            val level = bottom - (bottom - top) * fill
            canvas.save()
            canvas.clipPath(body)
            canvas.drawRect(left, level, right, bottom + ry, paint(if (full) GOOD else WATER))
            if (!full) {
                // Darker towards the bottom, for depth.
                canvas.drawRect(left, level + (bottom - level) * 0.45f, right, bottom + ry, paint(WATER_DEEP).apply { alpha = 110 })
            }
            // Bubbles rising through the water, at fixed spots so the picture does not flicker.
            val bubble = paint(0x55FFFFFF)
            listOf(0.22f to 0.30f, 0.58f to 0.55f, 0.74f to 0.20f, 0.38f to 0.78f, 0.66f to 0.86f).forEach { (bx, by) ->
                val y = level + (bottom - level) * by
                if (y > level + ry) canvas.drawCircle(left + drumWidth * bx, y, drumWidth * 0.022f, bubble)
            }
            canvas.restore()
            // The water's surface, seen slightly from above.
            canvas.drawOval(RectF(left, level - ry, right, level + ry), paint(if (full) GOOD_TOP else WATER_TOP))
        }

        // A streak of light down the side of the drum.
        canvas.drawRoundRect(
            RectF(left + drumWidth * 0.10f, top + ry * 1.3f, left + drumWidth * 0.17f, bottom - ry * 0.2f),
            drumWidth * 0.04f, drumWidth * 0.04f, paint(0x33FFFFFF),
        )

        val shell = paint(DRUM, line)
        canvas.drawPath(body, shell)
        // Two raised ribs round the middle (only the front half is visible).
        for (at in listOf(0.34f, 0.67f)) {
            val y = top + (bottom - top) * at
            canvas.drawArc(RectF(left, y - ry, right, y + ry), 0f, 180f, false, shell)
        }
        // Level marks at a quarter, half and three quarters.
        val tick = paint(GLASS, line * 0.7f)
        for (at in listOf(0.25f, 0.5f, 0.75f)) {
            val y = bottom - (bottom - top) * at + ry * 0.75f
            canvas.drawLine(left + drumWidth * 0.26f, y, left + drumWidth * (if (at == 0.5f) 0.40f else 0.34f), y + ry * 0.12f, tick)
        }
        // Lid and bung.
        canvas.drawOval(RectF(left, top - ry, right, top + ry), paint(0x446F9CCB))
        canvas.drawOval(RectF(left, top - ry, right, top + ry), shell)
        canvas.drawOval(
            RectF(cx + drumWidth * 0.12f, top - ry * 0.55f, cx + drumWidth * 0.30f, top - ry * 0.05f),
            paint(DRUM),
        )
        // Tap near the bottom.
        val tapY = bottom - (bottom - top) * 0.10f
        val tap = paint(GLASS, line * 1.6f)
        canvas.drawLine(right, tapY, right + drumWidth * 0.10f, tapY, tap)
        canvas.drawLine(right + drumWidth * 0.10f, tapY, right + drumWidth * 0.10f, tapY + drumWidth * 0.07f, tap)
        canvas.drawLine(right + drumWidth * 0.06f, tapY - drumWidth * 0.06f, right + drumWidth * 0.14f, tapY - drumWidth * 0.06f, tap)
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
