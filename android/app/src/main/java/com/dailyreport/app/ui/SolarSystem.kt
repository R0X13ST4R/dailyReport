package com.dailyreport.app.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Paint
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.dailyreport.app.data.Live
import com.dailyreport.app.data.Orrery
import com.dailyreport.app.data.Planet
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

// A 3D model of the solar system, drawn by hand: real planet positions for any moment, a
// photo-textured Earth with Bowen marked and the day/night line, and green rings on the planets
// that can be seen from Bowen tonight.

private const val RAD = PI / 180
private val SPACE_BLACK = Color(0xFF04060B)
private val VISIBLE_GREEN = Color(0xFF7BD389)
private val BOWEN_RED = Color(0xFFFF5D5D)

private const val COMPACT_DISTANCE = 16f
private const val TRUE_DISTANCE = 12f

/** Everything that decides what the model looks like at one instant. */
internal class OrreryView(
    val epochMs: Long,
    /** Degrees the model is spun round. */
    val yaw: Float,
    /** Degrees the viewer is above the plane of the orbits; 90 looks straight down. */
    val pitch: Float,
    /** How far the viewer is from what they are looking at. */
    val distance: Float,
    /** The planet at the centre of the view, or null for the Sun. */
    val focus: String?,
    /** Real distances; otherwise they are squashed so the inner planets stay visible. */
    val trueScale: Boolean,
    /** Whether to ring the planets visible tonight. */
    val markers: Boolean,
    /** 0 to 1 and back, for the gentle pulse of the rings. */
    val pulse: Float,
    val labels: Boolean,
    /** Dashed sight lines from Earth, and the extra line of text under visible planets. */
    val detail: Boolean = true,
)

/** A name waiting to be written beside something, once it is known where there is room. */
private class Label(val text: String, val sub: String?, val x: Float, val y: Float, val r: Float, val color: Color, val bold: Boolean, val priority: Int)

/** Where something was drawn, so a tap can be matched to it. */
internal class Hit(val name: String, val centre: Offset, val radius: Float)

// ---------- Earth photo ----------

internal class EarthTexture(val pixels: IntArray, val width: Int, val height: Int)

/** NASA's Blue Marble map of the whole Earth, bundled with the app. Loaded once. */
private object EarthTextures {
    private var loaded: EarthTexture? = null
    private var tried = false

    @Synchronized
    fun load(context: Context): EarthTexture? {
        if (!tried) {
            tried = true
            loaded = try {
                val bitmap = context.applicationContext.assets.open("earth_day.webp").use { BitmapFactory.decodeStream(it) }
                val pixels = IntArray(bitmap.width * bitmap.height)
                bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
                EarthTexture(pixels, bitmap.width, bitmap.height)
            } catch (e: Exception) {
                null
            }
        }
        return loaded
    }
}

@Composable
private fun rememberEarthTexture(): EarthTexture? {
    val context = LocalContext.current
    return produceState<EarthTexture?>(null) {
        value = withContext(Dispatchers.Default) { EarthTextures.load(context) }
    }.value
}

/** Keeps the last globe picture, so it is only redrawn when the view or the minute changes. */
internal class GlobeCache {
    private var key = ""
    private var bitmap: Bitmap? = null
    private var pixels = IntArray(0)

    /**
     * Earth as a lit ball seen from a direction. [right], [up] and [out] are the viewer's
     * directions in space; [sun] points from Earth to the Sun.
     */
    fun globe(size: Int, texture: EarthTexture?, right: DoubleArray, up: DoubleArray, out: DoubleArray, jd: Double, sun: DoubleArray): Bitmap {
        val newKey = buildString {
            append(size).append('|').append(texture != null).append('|').append((jd * 1440).toLong())
            for (v in right) append('|').append((v * 400).roundToInt())
            for (v in up) append('|').append((v * 400).roundToInt())
            for (v in out) append('|').append((v * 400).roundToInt())
        }
        val existing = bitmap
        if (existing != null && newKey == key) return existing

        val target = if (existing != null && existing.width == size) existing else Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        if (pixels.size != size * size) pixels = IntArray(size * size)
        val turn = Orrery.earthTurn(jd)
        val cosT = Orrery.COS_TILT
        val sinT = Orrery.SIN_TILT
        for (j in 0 until size) {
            val v = 1 - (j + 0.5) / size * 2
            for (i in 0 until size) {
                val u = (i + 0.5) / size * 2 - 1
                val r2 = u * u + v * v
                if (r2 > 1.0) {
                    pixels[j * size + i] = 0
                    continue
                }
                val w = sqrt(1 - r2)
                val x = right[0] * u + up[0] * v + out[0] * w
                val y = right[1] * u + up[1] * v + out[1] * w
                val z = right[2] * u + up[2] * v + out[2] * w
                val light = x * sun[0] + y * sun[1] + z * sun[2]

                var red = 40.0
                var green = 90.0
                var blue = 170.0
                if (texture != null) {
                    // Turn the direction into a place on the map: equator-based, then longitude and latitude.
                    val ye = y * cosT - z * sinT
                    val ze = y * sinT + z * cosT
                    val longitude = ((atan2(ye, x) / RAD - turn) % 360.0 + 540.0) % 360.0 - 180.0
                    val latitude = asin(ze.coerceIn(-1.0, 1.0)) / RAD
                    val tx = ((longitude + 180.0) / 360.0 * texture.width).toInt().coerceIn(0, texture.width - 1)
                    val ty = ((90.0 - latitude) / 180.0 * texture.height).toInt().coerceIn(0, texture.height - 1)
                    val c = texture.pixels[ty * texture.width + tx]
                    red = ((c shr 16) and 0xFF) * 1.15 + 8
                    green = ((c shr 8) and 0xFF) * 1.15 + 16
                    blue = (c and 0xFF) * 1.10 + 38
                }
                // Day fades to night across a soft band; the night side stays faintly visible.
                var day = ((light + 0.08) / 0.25).coerceIn(0.0, 1.0)
                day = day * day * (3 - 2 * day)
                val shade = (0.24 + 0.76 * day * (0.65 + 0.35 * max(light, 0.0))) * (0.75 + 0.25 * w)
                val edge = ((1 - sqrt(r2)) * size / 2).coerceIn(0.0, 1.0)
                val a = (edge * 255).toInt()
                val r = (red * shade).toInt().coerceIn(0, 255)
                val g = (green * shade).toInt().coerceIn(0, 255)
                val b = (blue * shade).toInt().coerceIn(0, 255)
                pixels[j * size + i] = (a shl 24) or (r shl 16) or (g shl 8) or b
            }
        }
        target.setPixels(pixels, 0, size, 0, 0, size, size)
        bitmap = target
        key = newKey
        return target
    }
}

// ---------- Drawing the model ----------

/** Background stars: fixed directions and brightness, the same every time. */
private val STARS: List<FloatArray> = Random(11).let { random ->
    List(900) {
        val z = random.nextFloat() * 2 - 1
        val angle = random.nextFloat() * 2 * PI.toFloat()
        val flat = sqrt(1 - z * z)
        floatArrayOf(flat * cos(angle), flat * sin(angle), z, 0.25f + 0.75f * random.nextFloat())
    }
}

/** Saturn's rings lie in the plane of its equator; these two directions span that plane. */
private val RING_AXES: Pair<DoubleArray, DoubleArray> = run {
    val lon = 79.53 * RAD
    val lat = 61.95 * RAD
    val pole = doubleArrayOf(cos(lat) * cos(lon), cos(lat) * sin(lon), sin(lat))
    // Any direction square to the pole, then one square to both.
    val a = doubleArrayOf(-pole[1], pole[0], 0.0)
    val length = sqrt(a[0] * a[0] + a[1] * a[1])
    a[0] /= length
    a[1] /= length
    val b = doubleArrayOf(
        pole[1] * a[2] - pole[2] * a[1],
        pole[2] * a[0] - pole[0] * a[2],
        pole[0] * a[1] - pole[1] * a[0],
    )
    a to b
}

private fun DrawScope.caption(text: String, x: Float, y: Float, color: Color, sizeSp: Float, bold: Boolean = false) {
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    paint.color = color.toArgb()
    paint.textSize = sizeSp.sp.toPx()
    paint.textAlign = Paint.Align.CENTER
    paint.isFakeBoldText = bold
    paint.setShadowLayer(5f, 0f, 0f, android.graphics.Color.BLACK)
    drawContext.canvas.nativeCanvas.drawText(text, x, y, paint)
}

internal fun DrawScope.drawSolarSystem(
    view: OrreryView,
    planets: Map<String, Planet>,
    texture: EarthTexture?,
    cache: GlobeCache,
    hits: MutableList<Hit>?,
) {
    hits?.clear()
    val jd = Orrery.julianDay(view.epochMs)
    val bodies = Orrery.BODIES
    val yaw = view.yaw * RAD
    val pitch = view.pitch * RAD
    val cosY = cos(yaw)
    val sinY = sin(yaw)
    val cosP = cos(pitch)
    val sinP = sin(pitch)
    val distance = view.distance.toDouble()

    fun squash(p: DoubleArray): DoubleArray {
        if (view.trueScale) return p
        val r = sqrt(p[0] * p[0] + p[1] * p[1] + p[2] * p[2])
        if (r < 1e-9) return p
        // A logarithmic squeeze: the inner planets get room and Neptune still fits on screen.
        val k = 1.9 * ln(1 + 1.6 * r) / r
        return doubleArrayOf(p[0] * k, p[1] * k, p[2] * k)
    }

    val real = bodies.map { Orrery.position(it, jd) }
    val scene = real.map { squash(it) }
    val focusIndex = bodies.indexOfFirst { it.name == view.focus }
    val target = if (focusIndex >= 0) scene[focusIndex] else doubleArrayOf(0.0, 0.0, 0.0)

    /** Turns a direction to the viewer's axes: right, up, and towards the viewer. */
    fun turn(x: Double, y: Double, z: Double): DoubleArray {
        val x1 = x * cosY - y * sinY
        val y1 = x * sinY + y * cosY
        return doubleArrayOf(x1, y1 * sinP + z * cosP, -y1 * cosP + z * sinP)
    }

    fun toCamera(p: DoubleArray): DoubleArray = turn(p[0] - target[0], p[1] - target[1], p[2] - target[2])

    val focal = min(size.width, size.height) * 1.2f
    val midX = size.width / 2
    val midY = size.height / 2
    val near = max(0.02, distance * 0.05)

    fun toScreen(c: DoubleArray): Offset? {
        val depth = distance - c[2]
        if (depth < near) return null
        return Offset(midX + (focal * c[0] / depth).toFloat(), midY - (focal * c[1] / depth).toFloat())
    }

    // Stars sit infinitely far away, so they only turn with the view.
    for (star in STARS) {
        val c = turn(star[0].toDouble(), star[1].toDouble(), star[2].toDouble())
        if (c[2] > -0.15) continue
        val sx = midX + (focal * 0.7 * c[0] / -c[2]).toFloat()
        val sy = midY - (focal * 0.7 * c[1] / -c[2]).toFloat()
        if (sx < 0 || sy < 0 || sx > size.width || sy > size.height) continue
        drawCircle(Color.White.copy(alpha = star[3] * 0.8f), (0.5f + star[3]).dp.toPx() * 0.6f, Offset(sx, sy))
    }

    // Orbits.
    bodies.forEachIndexed { index, body ->
        val path = Path()
        var drawing = false
        for (p in Orrery.orbit(body, jd)) {
            val s = toScreen(toCamera(squash(p)))
            if (s == null) {
                drawing = false
            } else if (drawing) {
                path.lineTo(s.x, s.y)
            } else {
                path.moveTo(s.x, s.y)
                drawing = true
            }
        }
        val strong = index == focusIndex || (view.markers && planets[body.name]?.visible == true)
        drawPath(path, Color(body.color).copy(alpha = if (strong) 0.60f else 0.32f), style = Stroke(1.3.dp.toPx()))
    }

    val sizeFactor = ((if (view.trueScale) TRUE_DISTANCE else COMPACT_DISTANCE) / view.distance).coerceIn(0.7f, 14f)
    val cameras = scene.map { toCamera(it) }
    val screens = cameras.map { toScreen(it) }
    val sunCamera = toCamera(doubleArrayOf(0.0, 0.0, 0.0))
    val sunScreen = toScreen(sunCamera)

    fun radius(baseDp: Float, c: DoubleArray): Float =
        baseDp.dp.toPx() * sizeFactor * (distance / (distance - c[2])).toFloat().coerceIn(0.3f, 3f)

    // Sight lines from Earth to each planet visible tonight.
    val earthIndex = bodies.indexOf(Orrery.EARTH)
    val earthScreen = screens[earthIndex]
    if (view.markers && view.detail && earthScreen != null) {
        val dashes = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 6.dp.toPx()))
        bodies.forEachIndexed { index, body ->
            val s = screens[index]
            if (s != null && planets[body.name]?.visible == true) {
                drawLine(VISIBLE_GREEN.copy(alpha = 0.35f), earthScreen, s, strokeWidth = 1.dp.toPx(), pathEffect = dashes)
            }
        }
    }

    // The Sun and planets, farthest first so nearer ones cover them. Index -1 is the Sun.
    val labels = mutableListOf<Label>()
    val order = (listOf(-1) + bodies.indices).sortedBy { if (it < 0) sunCamera[2] else cameras[it][2] }
    for (index in order) {
        if (index < 0) {
            val s = sunScreen ?: continue
            val r = radius(9f, sunCamera)
            drawCircle(
                Brush.radialGradient(listOf(Color(0xFFFFE9A8), Color(0x66FFB347), Color.Transparent), center = s, radius = r * 2.6f),
                r * 2.6f,
                s,
            )
            drawCircle(Color(0xFFFFF4CC), r, s)
            if (view.detail) labels += Label("Sun", null, s.x, s.y, r, Palette.Muted, false, 0)
            hits?.add(Hit("Sun", s, max(r, 22.dp.toPx())))
            continue
        }

        val body = bodies[index]
        val c = cameras[index]
        val s = screens[index] ?: continue
        val r = radius(body.sizeDp, c)
        val info = planets[body.name]
        val visibleTonight = view.markers && info?.visible == true

        // Which way the sunlight falls across the ball, as the viewer sees it.
        val toSun = turn(-scene[index][0], -scene[index][1], -scene[index][2])
        val sunLength = sqrt(toSun[0] * toSun[0] + toSun[1] * toSun[1] + toSun[2] * toSun[2]).coerceAtLeast(1e-9)
        val lightX = (toSun[0] / sunLength).toFloat()
        val lightY = (-toSun[1] / sunLength).toFloat()
        val lightZ = (toSun[2] / sunLength).toFloat()

        if (body.name == "Saturn") drawRings(s, r, front = false) { x, y, z -> turn(x, y, z) }

        if (body.name == "Earth") {
            val right = doubleArrayOf(cosY, -sinY, 0.0)
            val up = doubleArrayOf(sinP * sinY, sinP * cosY, cosP)
            val out = doubleArrayOf(-cosP * sinY, -cosP * cosY, sinP)
            val sun = doubleArrayOf(-real[index][0], -real[index][1], -real[index][2])
            val length = sqrt(sun[0] * sun[0] + sun[1] * sun[1] + sun[2] * sun[2])
            for (i in 0..2) sun[i] /= length
            val pixels = (r * 2).roundToInt().coerceIn(16, 260)
            val globe = cache.globe(pixels, texture, right, up, out, jd, sun)
            val side = (r * 2).roundToInt().coerceAtLeast(2)
            drawImage(
                image = globe.asImageBitmap(),
                dstOffset = IntOffset((s.x - r).roundToInt(), (s.y - r).roundToInt()),
                dstSize = IntSize(side, side),
            )
            drawCircle(Color(0x664C9DFF), r * 1.05f, s, style = Stroke(r * 0.10f))

            // Bowen, when it is on the side facing the viewer.
            val bowen = Orrery.surface(Live.BOWEN_LAT, Live.BOWEN_LON, jd)
            val b = turn(bowen[0], bowen[1], bowen[2])
            if (b[2] > 0.03 && r >= 5.dp.toPx()) {
                val spot = Offset(s.x + (b[0] * r).toFloat(), s.y - (b[1] * r).toFloat())
                val dot = (r * 0.11f).coerceIn(1.8.dp.toPx(), 5.dp.toPx())
                drawCircle(Color.White, dot * 1.5f, spot)
                drawCircle(BOWEN_RED, dot, spot)
                if (r >= 26.dp.toPx()) caption("Bowen", spot.x, spot.y - dot * 2.2f, Color.White, 11f, bold = true)
            }
        } else {
            val base = Color(body.color)
            val reach = if (lightZ >= 0) 0.55f else 0.55f + 0.75f * -lightZ
            val centre = Offset(s.x + lightX * r * reach, s.y + lightY * r * reach)
            drawCircle(
                Brush.radialGradient(
                    listOf(lerp(base, Color.White, 0.45f), base, lerp(base, Color.Black, 0.82f)),
                    center = centre,
                    radius = r * 1.7f,
                ),
                r,
                s,
            )
            if (body.name == "Jupiter" && r > 6.dp.toPx()) {
                val disc = Path().apply { addOval(Rect(center = s, radius = r)) }
                clipPath(disc) {
                    val band = Color(0xFF8A5A3C).copy(alpha = 0.28f)
                    drawRect(band, topLeft = Offset(s.x - r, s.y - r * 0.50f), size = Size(r * 2, r * 0.20f))
                    drawRect(band, topLeft = Offset(s.x - r, s.y + r * 0.12f), size = Size(r * 2, r * 0.24f))
                }
            }
        }

        if (body.name == "Saturn") drawRings(s, r, front = true) { x, y, z -> turn(x, y, z) }

        if (visibleTonight) {
            drawCircle(
                VISIBLE_GREEN.copy(alpha = 0.40f + 0.50f * view.pulse),
                r + (5f + 2.5f * view.pulse).dp.toPx(),
                s,
                style = Stroke(2.dp.toPx()),
            )
        }
        labels += Label(
            text = body.name,
            sub = if (view.detail && visibleTonight && info != null) info.`when` else null,
            x = s.x,
            y = s.y,
            // Room for Saturn's rings, and for the green ring round a visible planet.
            r = (if (body.name == "Saturn") r * 2.1f else r) + (if (visibleTonight) 9.dp.toPx() else 0f),
            color = if (visibleTonight || index == focusIndex) Palette.Text else Palette.Muted,
            bold = visibleTonight,
            priority = if (index == focusIndex) 3 else if (visibleTonight) 2 else 1,
        )
        hits?.add(Hit(body.name, s, max(r, 22.dp.toPx())))
    }

    // Names go on last, most important first. Each is tried below, above, right and left of its
    // planet, and is left out altogether if every spot would cover a planet or another name.
    if (view.labels) {
        val namePaint = Paint(Paint.ANTI_ALIAS_FLAG)
        namePaint.textSize = 11.sp.toPx()
        namePaint.textAlign = Paint.Align.CENTER
        namePaint.setShadowLayer(5f, 0f, 0f, android.graphics.Color.BLACK)
        val subPaint = Paint(namePaint)
        subPaint.textSize = 9.5f.sp.toPx()
        subPaint.color = VISIBLE_GREEN.toArgb()
        val lineHeight = 13.sp.toPx()
        val gap = 3.dp.toPx()
        val discs = labels.map { Rect(center = Offset(it.x, it.y), radius = it.r + 1.dp.toPx()) }
        val taken = mutableListOf<Rect>()
        for (label in labels.sortedByDescending { it.priority }) {
            namePaint.isFakeBoldText = label.bold
            namePaint.color = label.color.toArgb()
            val width = max(namePaint.measureText(label.text), label.sub?.let { subPaint.measureText(it) } ?: 0f) + 6.dp.toPx()
            val height = lineHeight * (if (label.sub != null) 2 else 1) + 2.dp.toPx()
            val spots = listOf(
                Offset(label.x - width / 2, label.y + label.r + gap),
                Offset(label.x - width / 2, label.y - label.r - gap - height),
                Offset(label.x + label.r + gap, label.y - height / 2),
                Offset(label.x - label.r - gap - width, label.y - height / 2),
            )
            val spot = spots.firstOrNull { corner ->
                val box = Rect(corner, Size(width, height))
                box.left >= 0 && box.top >= 0 && box.right <= size.width && box.bottom <= size.height &&
                    taken.none { it.overlaps(box) } && discs.none { it.overlaps(box) }
            } ?: continue
            taken += Rect(spot, Size(width, height))
            val canvas = drawContext.canvas.nativeCanvas
            canvas.drawText(label.text, spot.x + width / 2, spot.y + lineHeight * 0.85f, namePaint)
            if (label.sub != null) canvas.drawText(label.sub, spot.x + width / 2, spot.y + lineHeight * 1.8f, subPaint)
        }
    }
}

/** Half of Saturn's rings: the far half is drawn before the planet and the near half after. */
private fun DrawScope.drawRings(centre: Offset, r: Float, front: Boolean, turn: (Double, Double, Double) -> DoubleArray) {
    val (a, b) = RING_AXES
    val steps = 72
    val rings = listOf(1.55f to 0.26f, 2.05f to 0.20f)
    for ((reach, width) in rings) {
        var previous: DoubleArray? = null
        for (i in 0..steps) {
            val angle = 2 * PI * i / steps
            val ca = cos(angle)
            val sa = sin(angle)
            val c = turn(a[0] * ca + b[0] * sa, a[1] * ca + b[1] * sa, a[2] * ca + b[2] * sa)
            val last = previous
            if (last != null && ((last[2] + c[2]) / 2 >= 0) == front) {
                drawLine(
                    Color(0xFFD8C690).copy(alpha = 0.85f),
                    Offset(centre.x + (last[0] * r * reach).toFloat(), centre.y - (last[1] * r * reach).toFloat()),
                    Offset(centre.x + (c[0] * r * reach).toFloat(), centre.y - (c[1] * r * reach).toFloat()),
                    strokeWidth = r * width,
                    cap = StrokeCap.Butt,
                )
            }
            previous = c
        }
    }
}

// ---------- The card on the Space tab ----------

private val BRISBANE: ZoneId = ZoneId.of("Australia/Brisbane")

/** Bowen's daylight state from how high the Sun is. */
private fun daylight(jd: Double): String {
    val earth = Orrery.position(Orrery.EARTH, jd)
    val height = Orrery.sky(doubleArrayOf(0.0, 0.0, 0.0), earth, Live.BOWEN_LAT, Live.BOWEN_LON, jd)[0]
    return when {
        height > 0 -> "daylight"
        height > -12 -> "twilight"
        else -> "darkness"
    }
}

/** A slowly turning model of the solar system. Tapping it opens the full-screen explorer. */
@Composable
internal fun SolarSystemPreview(planets: List<Planet>) {
    val byName = remember(planets) { planets.associateBy { it.name } }
    val texture = rememberEarthTexture()
    var open by rememberSaveable { mutableStateOf(false) }

    val motion = rememberInfiniteTransition(label = "orrery")
    val yaw by motion.animateFloat(0f, 360f, infiniteRepeatable(tween(120_000, easing = LinearEasing)), label = "yaw")
    val pulse by motion.animateFloat(0f, 1f, infiniteRepeatable(tween(1100), RepeatMode.Reverse), label = "pulse")
    val now by produceState(System.currentTimeMillis()) {
        while (true) {
            delay(30_000)
            value = System.currentTimeMillis()
        }
    }
    val cache = remember { GlobeCache() }

    Box(
        Modifier
            .fillMaxWidth()
            .height(320.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(SPACE_BLACK)
            .clickable { open = true },
    ) {
        // The small model stops while the big one is open.
        if (!open) {
            Canvas(Modifier.fillMaxSize()) {
                drawSolarSystem(
                    OrreryView(now, yaw, 50f, 11.5f, null, trueScale = false, markers = true, pulse = pulse, labels = true, detail = false),
                    byName,
                    texture,
                    cache,
                    null,
                )
            }
        }
        Text(
            "Explore in 3D",
            color = Palette.Background,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(10.dp)
                .clip(RoundedCornerShape(50))
                .background(Palette.Accent)
                .padding(horizontal = 14.dp, vertical = 6.dp),
        )
    }
    Text("Green rings mark the planets you can see tonight. The red dot on Earth is Bowen.", color = Palette.Muted, fontSize = 11.sp, modifier = Modifier.padding(top = 6.dp))
    if (open) SolarSystemExplorer(byName, texture, onClose = { open = false })
}

/** Earth seen from straight above Bowen, north up, showing whether Bowen is in day or night. */
@Composable
private fun EarthInset(epochMs: Long, texture: EarthTexture?, modifier: Modifier = Modifier) {
    val cache = remember { GlobeCache() }
    val jd = Orrery.julianDay(epochMs)
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Canvas(Modifier.size(84.dp)) {
            val out = Orrery.surface(Live.BOWEN_LAT, Live.BOWEN_LON, jd)
            val pole = Orrery.NORTH_POLE
            val along = pole[0] * out[0] + pole[1] * out[1] + pole[2] * out[2]
            val up = doubleArrayOf(pole[0] - along * out[0], pole[1] - along * out[1], pole[2] - along * out[2])
            val upLength = sqrt(up[0] * up[0] + up[1] * up[1] + up[2] * up[2])
            for (i in 0..2) up[i] /= upLength
            val right = doubleArrayOf(
                up[1] * out[2] - up[2] * out[1],
                up[2] * out[0] - up[0] * out[2],
                up[0] * out[1] - up[1] * out[0],
            )
            val earth = Orrery.position(Orrery.EARTH, jd)
            val sunLength = sqrt(earth[0] * earth[0] + earth[1] * earth[1] + earth[2] * earth[2])
            val sun = doubleArrayOf(-earth[0] / sunLength, -earth[1] / sunLength, -earth[2] / sunLength)

            val side = min(size.width, size.height).roundToInt().coerceAtLeast(16)
            val globe = cache.globe(side.coerceAtMost(260), texture, right, up, out, jd, sun)
            drawImage(globe.asImageBitmap(), dstOffset = IntOffset.Zero, dstSize = IntSize(side, side))
            val centre = Offset(size.width / 2, size.height / 2)
            drawCircle(Color(0x664C9DFF), side / 2f, centre, style = Stroke(1.5.dp.toPx()))
            drawCircle(Color.White, 4.dp.toPx(), centre)
            drawCircle(BOWEN_RED, 2.6.dp.toPx(), centre)
        }
        Text("Bowen · ${daylight(jd)}", color = Palette.Text, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
    }
}

// ---------- Full-screen explorer ----------

private val MOMENT: DateTimeFormatter = DateTimeFormatter.ofPattern("EEE d MMM yyyy, h:mm a", Locale.ENGLISH).withZone(BRISBANE)

private const val SPEED_LIVE = 0
private const val SPEED_PAUSED = -1

@Composable
private fun SolarSystemExplorer(planets: Map<String, Planet>, texture: EarthTexture?, onClose: () -> Unit) {
    var yaw by remember { mutableFloatStateOf(20f) }
    var pitch by remember { mutableFloatStateOf(34f) }
    var distance by remember { mutableFloatStateOf(COMPACT_DISTANCE) }
    var focus by remember { mutableStateOf<String?>(null) }
    var trueScale by remember { mutableStateOf(false) }
    var speed by remember { mutableIntStateOf(SPEED_LIVE) }
    var moment by remember { mutableLongStateOf(System.currentTimeMillis()) }

    // Time: the real clock, frozen, or running fast.
    LaunchedEffect(speed) {
        when {
            speed == SPEED_PAUSED -> Unit
            speed == SPEED_LIVE -> while (true) {
                moment = System.currentTimeMillis()
                delay(1000)
            }
            else -> {
                var last = withFrameNanos { it }
                while (true) {
                    val frame = withFrameNanos { it }
                    moment += ((frame - last) / 1e9 * speed * 86_400_000.0).toLong()
                    last = frame
                }
            }
        }
    }
    val motion = rememberInfiniteTransition(label = "explorer")
    val pulse by motion.animateFloat(0f, 1f, infiniteRepeatable(tween(1100), RepeatMode.Reverse), label = "pulse")

    val isTonight = abs(moment - System.currentTimeMillis()) < 12 * 3_600_000L
    val hits = remember { mutableListOf<Hit>() }
    val cache = remember { GlobeCache() }

    fun select(name: String?) {
        focus = name
        distance = when (name) {
            null -> if (trueScale) TRUE_DISTANCE else COMPACT_DISTANCE
            "Earth" -> 1.6f
            else -> 2.6f
        }
    }

    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize().background(SPACE_BLACK)) {
            Canvas(
                Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) {
                        detectTransformGestures { _, pan, zoom, _ ->
                            yaw += pan.x * 0.25f
                            pitch = (pitch + pan.y * 0.25f).coerceIn(-85f, 89f)
                            distance = (distance / zoom).coerceIn(0.45f, if (trueScale) 95f else 40f)
                        }
                    }
                    .pointerInput(Unit) {
                        detectTapGestures { tap ->
                            val hit = hits.lastOrNull { (it.centre - tap).getDistance() <= it.radius }
                            if (hit != null) select(if (hit.name == "Sun") null else hit.name)
                        }
                    },
            ) {
                drawSolarSystem(
                    OrreryView(moment, yaw, pitch, distance, focus, trueScale, markers = isTonight, pulse = pulse, labels = true),
                    planets,
                    texture,
                    cache,
                    hits,
                )
            }

            // Title and the moment being shown.
            Column(Modifier.align(Alignment.TopStart).statusBarsPadding().padding(14.dp)) {
                Text("Solar system", color = Palette.Text, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Text(MOMENT.format(Instant.ofEpochMilli(moment)), color = Palette.Muted, fontSize = 12.sp)
                if (!isTonight) Text("Green rings show tonight only. Tap Now to return.", color = Palette.Muted, fontSize = 11.sp)
            }
            Chip("Close", active = true, modifier = Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(12.dp), onClick = onClose)

            Column(
                Modifier.align(Alignment.BottomStart).fillMaxWidth().navigationBarsPadding().padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Color(0xCC10151D)).padding(12.dp),
                ) {
                    describe(focus, planets, moment, isTonight, trueScale).forEachIndexed { index, line ->
                        Text(
                            line,
                            color = if (index == 0) Palette.Text else Palette.Muted,
                            fontSize = if (index == 0) 15.sp else 12.sp,
                            fontWeight = if (index == 0) FontWeight.SemiBold else FontWeight.Normal,
                        )
                    }
                }
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Chip("Whole system", active = focus == null) { select(null) }
                    Orrery.BODIES.forEach { body ->
                        Chip(body.name, active = focus == body.name, dot = Color(body.color)) { select(body.name) }
                    }
                }
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Chip("Now", active = speed == SPEED_LIVE) { speed = SPEED_LIVE }
                    Chip("▶ 1 day a second", active = speed == 1) { speed = 1 }
                    Chip("▶▶ 1 month a second", active = speed == 30) { speed = 30 }
                    Chip("Pause", active = speed == SPEED_PAUSED) { speed = SPEED_PAUSED }
                    Chip(if (trueScale) "Real distances: on" else "Real distances: off", active = trueScale) {
                        trueScale = !trueScale
                        if (focus == null) distance = if (trueScale) TRUE_DISTANCE else COMPACT_DISTANCE
                    }
                }
            }
        }
    }
}

@Composable
private fun Chip(text: String, active: Boolean, modifier: Modifier = Modifier, dot: Color? = null, onClick: () -> Unit) {
    Row(
        modifier
            .clip(RoundedCornerShape(50))
            .background(if (active) Palette.Accent else Color(0xE61D242E))
            .clickable(onClick = onClick)
            .padding(horizontal = 13.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (dot != null) {
            Box(Modifier.size(9.dp).clip(RoundedCornerShape(50)).background(dot))
            Spacer(Modifier.size(6.dp))
        }
        Text(text, color = if (active) Palette.Background else Palette.Text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

/** The lines for the information panel: a heading, then facts about what is in view. */
private fun describe(focus: String?, planets: Map<String, Planet>, epochMs: Long, isTonight: Boolean, trueScale: Boolean): List<String> {
    val jd = Orrery.julianDay(epochMs)
    val earth = Orrery.position(Orrery.EARTH, jd)
    val moment = if (isTonight) "Right now" else "At this moment"

    if (focus == null) {
        return listOf(
            "Drag to spin, pinch to zoom, tap a planet",
            if (isTonight) "Green rings mark the planets you can see from Bowen tonight; dashed lines show where they are from Earth." else "You are looking at another date. The planets are where they will be, or were, at that time.",
            if (trueScale) "Distances are real, so the inner planets crowd the Sun. Planet sizes are not to scale." else "Distances are squashed so the inner planets are not lost. Planet sizes are not to scale.",
        )
    }
    if (focus == "Earth") {
        return listOf(
            "Earth",
            "$moment Bowen is in ${daylight(jd)}. The red dot is Bowen; if you cannot see it, drag to turn the Earth.",
            "The dark side is night. Planets on the night side of the sky are the ones you can see.",
        )
    }

    val body = Orrery.BODIES.firstOrNull { it.name == focus } ?: return listOf(focus)
    val position = Orrery.position(body, jd)
    val lines = mutableListOf(focus)

    if (isTonight) {
        val tonight = planets[focus]
        lines += when {
            tonight != null && tonight.visible -> "Tonight: ${tonight.detail}"
            tonight != null -> "Tonight: not visible. ${tonight.detail}"
            else -> "Tonight: too faint to see without a telescope."
        }
    }
    val sky = Orrery.sky(position, earth, Live.BOWEN_LAT, Live.BOWEN_LON, jd)
    lines += if (sky[0] > 0) {
        "$moment from Bowen: ${sky[0].roundToInt()}° above the horizon in the ${Live.compass(sky[1])}" +
            if (daylight(jd) == "daylight") " (hidden by daylight)." else "."
    } else {
        "$moment it is below Bowen's horizon."
    }
    val away = Orrery.distance(position, earth)
    val lightMinutes = away * 8.3167
    val travel = if (lightMinutes < 90) "${lightMinutes.roundToInt()} minutes" else String.format(Locale.US, "%.1f hours", lightMinutes / 60)
    lines += String.format(Locale.US, "%.2f times the Earth–Sun distance away; its light takes %s to reach us.", away, travel)
    return lines
}
