package com.dailyreport.app.art

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import kotlin.math.cos
import kotlin.math.sin

/**
 * The app's own weather symbols, drawn as simple flat shapes so they look the same on every
 * phone and match the rest of the app. Used by the screens and the home-screen widgets.
 */
object WeatherIcons {

    private const val SUN = 0xFFFFC857.toInt()
    private const val MOON = 0xFFE3E8EF.toInt()
    private const val CLOUD = 0xFFCDD6E1.toInt()
    private const val STORM_CLOUD = 0xFF93A1B3.toInt()
    private const val RAIN = 0xFF5CB8FF.toInt()
    private const val BOLT = 0xFFFFD54A.toInt()

    private val cache = HashMap<String, Bitmap>()

    /** [icon] is the report's name for the weather: clear, partly, cloud, fog, drizzle, rain, showers, storm or snow. */
    @Synchronized
    fun draw(icon: String, night: Boolean, sizePx: Int): Bitmap {
        val size = sizePx.coerceIn(16, 512)
        return cache.getOrPut("$icon|$night|$size") { render(icon, night, size) }
    }

    private fun fill(color: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color }

    private fun line(color: Int, width: Float) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = color
        style = Paint.Style.STROKE
        strokeWidth = width
        strokeCap = Paint.Cap.ROUND
    }

    private fun render(icon: String, night: Boolean, size: Int): Bitmap {
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val s = size.toFloat()

        fun sun(cx: Float, cy: Float, r: Float) {
            canvas.drawCircle(cx, cy, r, fill(SUN))
            val ray = line(SUN, s * 0.055f)
            for (i in 0 until 8) {
                val angle = Math.PI * 2 * i / 8
                val dx = cos(angle).toFloat()
                val dy = sin(angle).toFloat()
                canvas.drawLine(cx + dx * r * 1.45f, cy + dy * r * 1.45f, cx + dx * r * 1.9f, cy + dy * r * 1.9f, ray)
            }
        }

        fun moon(cx: Float, cy: Float, r: Float) {
            val disc = Path().apply { addCircle(cx, cy, r, Path.Direction.CW) }
            val bite = Path().apply { addCircle(cx + r * 0.45f, cy - r * 0.25f, r * 0.85f, Path.Direction.CW) }
            disc.op(bite, Path.Op.DIFFERENCE)
            canvas.drawPath(disc, fill(MOON))
        }

        /** The Sun by day or the Moon by night. */
        fun light(cx: Float, cy: Float, r: Float) = if (night) moon(cx, cy, r * 1.25f) else sun(cx, cy, r)

        fun cloud(cx: Float, cy: Float, w: Float, color: Int) {
            val paint = fill(color)
            canvas.drawCircle(cx - w * 0.22f, cy + w * 0.04f, w * 0.20f, paint)
            canvas.drawCircle(cx + w * 0.02f, cy - w * 0.10f, w * 0.28f, paint)
            canvas.drawCircle(cx + w * 0.28f, cy + w * 0.06f, w * 0.18f, paint)
            canvas.drawRoundRect(RectF(cx - w * 0.42f, cy + w * 0.02f, cx + w * 0.46f, cy + w * 0.24f), w * 0.11f, w * 0.11f, paint)
        }

        fun drops(cx: Float, top: Float, count: Int) {
            val paint = line(RAIN, s * 0.06f)
            val gap = s * 0.17f
            val start = cx - gap * (count - 1) / 2
            for (i in 0 until count) {
                val x = start + gap * i
                canvas.drawLine(x + s * 0.03f, top, x - s * 0.03f, top + s * 0.13f, paint)
            }
        }

        when (icon) {
            "clear" -> light(s * 0.5f, s * 0.5f, s * 0.21f)
            "partly" -> {
                light(s * 0.66f, s * 0.34f, s * 0.15f)
                cloud(s * 0.44f, s * 0.58f, s * 0.60f, CLOUD)
            }
            "fog" -> {
                cloud(s * 0.5f, s * 0.36f, s * 0.60f, CLOUD)
                val mist = line(CLOUD, s * 0.06f)
                canvas.drawLine(s * 0.20f, s * 0.68f, s * 0.80f, s * 0.68f, mist)
                canvas.drawLine(s * 0.28f, s * 0.82f, s * 0.72f, s * 0.82f, mist)
            }
            "drizzle", "showers" -> {
                light(s * 0.68f, s * 0.28f, s * 0.13f)
                cloud(s * 0.46f, s * 0.46f, s * 0.60f, CLOUD)
                drops(s * 0.46f, s * 0.72f, 2)
            }
            "rain" -> {
                cloud(s * 0.5f, s * 0.40f, s * 0.70f, STORM_CLOUD)
                drops(s * 0.5f, s * 0.70f, 3)
            }
            "storm" -> {
                cloud(s * 0.5f, s * 0.36f, s * 0.70f, STORM_CLOUD)
                val bolt = Path()
                bolt.moveTo(s * 0.54f, s * 0.56f)
                bolt.lineTo(s * 0.40f, s * 0.76f)
                bolt.lineTo(s * 0.50f, s * 0.76f)
                bolt.lineTo(s * 0.44f, s * 0.94f)
                bolt.lineTo(s * 0.62f, s * 0.70f)
                bolt.lineTo(s * 0.52f, s * 0.70f)
                bolt.close()
                canvas.drawPath(bolt, fill(BOLT))
            }
            "snow" -> {
                cloud(s * 0.5f, s * 0.40f, s * 0.70f, CLOUD)
                val flake = fill(MOON)
                for (i in -1..1) canvas.drawCircle(s * 0.5f + i * s * 0.17f, s * 0.78f, s * 0.04f, flake)
            }
            else -> cloud(s * 0.5f, s * 0.48f, s * 0.74f, CLOUD)
        }
        return bitmap
    }
}
