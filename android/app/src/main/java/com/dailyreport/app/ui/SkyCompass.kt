package com.dailyreport.app.ui

import android.content.Context
import android.hardware.GeomagneticField
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableFloatState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.dailyreport.app.art.WaterArt
import com.dailyreport.app.data.Live
import com.dailyreport.app.data.Sky
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

private val SKY_COLORS = mapOf(
    "Moon" to Color(0xFFE9E6DA),
    "Mercury" to Color(0xFFB8B0A4),
    "Venus" to Color(0xFFF6E7B4),
    "Mars" to Color(0xFFE2725B),
    "Jupiter" to Color(0xFFE0B58A),
    "Saturn" to Color(0xFFE8D28A),
)

private fun colorOf(body: Sky.Body): Color = SKY_COLORS[body.name] ?: when (body.kind) {
    Sky.Kind.DeepSky -> Color(0xFF9FB4FF)
    else -> Color(0xFFDCE4F2)
}

private val CLOCK = DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH)

/** The sky the two cards show: now when it is dark, otherwise the coming night. */
internal class SkyView(val at: Instant, val live: Boolean, val bodies: List<Sky.Body>) {
    val label: String = if (live) "Sky right now" else "Sky at ${at.atZone(ZoneId.systemDefault()).format(CLOCK).lowercase(Locale.ENGLISH)} tonight"
    /** Worth pointing out: above 8° and bright enough to see from town, best first. */
    val inView: List<Sky.Body> = bodies
        .filter { it.altitude > 8 }
        .sortedWith(compareBy<Sky.Body> { if (it.kind == Sky.Kind.Moon || it.kind == Sky.Kind.Planet) 0 else 1 }.thenBy { it.magnitude })
}

/** Works out the sky once a minute. */
@Composable
internal fun rememberSkyView(): SkyView {
    var view by remember { mutableStateOf(skyNow()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(60_000)
            view = skyNow()
        }
    }
    return view
}

private fun skyNow(): SkyView {
    val now = Instant.now()
    val at = Sky.nextDark(now)
    return SkyView(at, at == now, Sky.bodies(at))
}

/**
 * Which way the phone points, in degrees from true north, smoothed; null when the phone has no
 * compass. Listens only while its tab is showing and the app is open.
 */
@Composable
private fun rememberHeading(active: Boolean): Pair<MutableFloatState, Boolean> {
    val context = LocalContext.current
    val heading = remember { mutableFloatStateOf(0f) }
    var available by remember { mutableStateOf(true) }
    var resumed by remember { mutableStateOf(true) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, _ -> resumed = lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    val listening = active && resumed
    DisposableEffect(listening) {
        if (!listening) return@DisposableEffect onDispose { }
        val manager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        val sensor = manager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
        if (sensor == null) {
            available = false
            return@DisposableEffect onDispose { }
        }
        val declination = GeomagneticField(Live.BOWEN_LAT.toFloat(), Live.BOWEN_LON.toFloat(), 0f, System.currentTimeMillis()).declination
        val matrix = FloatArray(9)
        var first = true
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                SensorManager.getRotationMatrixFromVector(matrix, event.values)
                // The phone's top edge when it lies flat; the back of the phone when it is held up.
                val backEast = -matrix[2]
                val backNorth = -matrix[5]
                val topEast = matrix[1]
                val topNorth = matrix[4]
                val upright = hypot(backEast, backNorth) > 0.7f
                val east = if (upright) backEast else topEast
                val north = if (upright) backNorth else topNorth
                if (hypot(east, north) < 0.15f) return
                val raw = ((Math.toDegrees(atan2(east, north).toDouble()).toFloat() + declination) + 360f) % 360f
                val current = heading.floatValue
                if (first) {
                    heading.floatValue = raw
                    first = false
                } else {
                    var step = raw - current
                    if (step > 180) step -= 360
                    if (step < -180) step += 360
                    heading.floatValue = (current + step * 0.18f + 360f) % 360f
                }
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }
        manager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_UI)
        onDispose { manager.unregisterListener(listener) }
    }
    return heading to available
}

/**
 * A small sky map that turns with the phone: the top of the circle is the way you face, the
 * middle is straight up and the edge is the horizon. Tap a name in the card below to get an
 * arrow to it.
 */
@Composable
internal fun SkyCompassCard(sky: SkyView, target: String?, onTarget: (String?) -> Unit) {
    val page = LocalPage.current
    val (headingState, available) = rememberHeading(active = page < 0 || Shortcuts.settledPage == page)
    val accent = LocalAccent.current
    val context = LocalContext.current
    val shown = sky.bodies.filter { it.altitude > 0 && (it.kind != Sky.Kind.DeepSky || it.name == target) && (it.magnitude < 1.2 || it.name == target) }
    val chosen = sky.bodies.firstOrNull { it.name == target }

    Card(title = "Sky compass") {
        Text(
            if (available) "${sky.label}. Hold the phone flat, or up at the sky, and turn until the top points at what you want."
            else "${sky.label}. This phone has no compass, so north is at the top.",
            color = Palette.Muted,
            fontSize = 12.sp,
        )
        Spacer(Modifier.height(10.dp))
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxWidth(0.86f).aspectRatio(1f).clickable { onTarget(null) }) {
                // Read here, so turning the phone only redraws the picture.
                val heading = if (available) headingState.floatValue.toDouble() else 0.0
                val c = Offset(size.width / 2, size.height / 2)
                val r = size.minDimension / 2 * 0.86f
                fun at(alt: Double, az: Double): Offset {
                    val a = Math.toRadians(az - heading)
                    val d = r * (90 - alt.coerceIn(0.0, 90.0)) / 90
                    return Offset(c.x + (d * sin(a)).toFloat(), c.y - (d * cos(a)).toFloat())
                }
                drawCircle(Color.White.copy(alpha = 0.035f), r, c)
                drawCircle(Color.White.copy(alpha = 0.16f), r, c, style = Stroke(1.5.dp.toPx()))
                listOf(30.0, 60.0).forEach {
                    drawCircle(
                        Color.White.copy(alpha = 0.08f),
                        r * (90 - it.toFloat()) / 90,
                        c,
                        style = Stroke(1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 8f))),
                    )
                }
                // Tick marks every 15°, longer at the main points.
                for (deg in 0 until 360 step 15) {
                    val a = Math.toRadians(deg - heading)
                    val long = deg % 90 == 0
                    val inner = r - (if (long) 12.dp else 6.dp).toPx()
                    drawLine(
                        Color.White.copy(alpha = if (long) 0.5f else 0.2f),
                        Offset(c.x + (inner * sin(a)).toFloat(), c.y - (inner * cos(a)).toFloat()),
                        Offset(c.x + (r * sin(a)).toFloat(), c.y - (r * cos(a)).toFloat()),
                        strokeWidth = 1.5.dp.toPx(),
                    )
                }
                val canvas = drawContext.canvas.nativeCanvas
                val letter = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                    typeface = WaterArt.face(context, true)
                    textSize = 13.sp.toPx()
                    textAlign = android.graphics.Paint.Align.CENTER
                }
                listOf("N" to 0.0, "E" to 90.0, "S" to 180.0, "W" to 270.0).forEach { (name, deg) ->
                    val a = Math.toRadians(deg - heading)
                    val d = r + 13.dp.toPx()
                    letter.color = if (name == "N") Palette.Alert.toArgb() else Palette.Muted.toArgb()
                    canvas.drawText(name, c.x + (d * sin(a)).toFloat(), c.y - (d * cos(a)).toFloat() + letter.textSize * 0.35f, letter)
                }
                // Where you face: a notch at the top.
                val notch = Path().apply {
                    moveTo(c.x, c.y - r + 2.dp.toPx())
                    lineTo(c.x - 7.dp.toPx(), c.y - r - 9.dp.toPx())
                    lineTo(c.x + 7.dp.toPx(), c.y - r - 9.dp.toPx())
                    close()
                }
                drawPath(notch, accent)

                if (chosen != null && chosen.up) {
                    drawLine(accent.copy(alpha = 0.6f), c, at(chosen.altitude, chosen.azimuth), strokeWidth = 2.dp.toPx())
                }
                val label = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                    typeface = WaterArt.face(context, false)
                    textSize = 11.sp.toPx()
                    color = Palette.Text.toArgb()
                }
                shown.forEach { body ->
                    val p = at(body.altitude, body.azimuth)
                    val dot = when (body.kind) {
                        Sky.Kind.Moon -> 7.dp
                        Sky.Kind.Planet -> 5.dp
                        else -> if (body.magnitude < 0.5) 3.dp else 2.dp
                    }.toPx()
                    if (body.name == target) drawCircle(accent, dot + 4.dp.toPx(), p, style = Stroke(2.dp.toPx()))
                    drawCircle(colorOf(body), dot, p)
                    if (body.kind == Sky.Kind.Moon || body.kind == Sky.Kind.Planet || body.name == target || body.magnitude < 0.2) {
                        canvas.drawText(body.name, p.x + dot + 4.dp.toPx(), p.y + label.textSize * 0.35f, label)
                    }
                }
                drawCircle(Color.White.copy(alpha = 0.35f), 2.dp.toPx(), c)
            }
        }
        Spacer(Modifier.height(10.dp))
        // A plain-words line to whatever was picked, or the way you face.
        val heading = if (available) headingState.floatValue.toDouble() else 0.0
        val roundedHeading = (heading / 5).roundToInt() * 5 % 360
        val line = when {
            chosen != null && !chosen.up -> "${chosen.name} is below the horizon then."
            chosen != null -> {
                val turn = Sky.turn(heading, chosen.azimuth)
                val way = when {
                    !available -> "to the ${Sky.compassPoint(chosen.azimuth)}"
                    abs(turn) < 8 -> "straight ahead"
                    turn > 0 -> "turn ${turn.roundToInt()}° right"
                    else -> "turn ${(-turn).roundToInt()}° left"
                }
                "${chosen.name}: $way, ${chosen.altitude.roundToInt()}° up"
            }
            available -> "Facing ${Sky.compassPoint(roundedHeading.toDouble())} · $roundedHeading°"
            else -> "North is at the top"
        }
        Text(line, color = if (chosen != null) accent else Palette.Text, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        Caption("The middle is straight overhead and the edge is the horizon; the dashed rings are 30° and 60° up. Tap the map to clear the arrow.")
    }
}

/** Planets, bright stars and deep-sky sights above the horizon, each tap-to-find on the compass. */
@Composable
internal fun InViewCard(sky: SkyView, target: String?, onTarget: (String?) -> Unit) {
    Card(title = "Up there ${if (sky.live) "now" else "tonight"}") {
        if (sky.inView.isEmpty()) {
            Text("Nothing bright is above the horizon.", color = Palette.Muted, fontSize = 13.sp)
            return@Card
        }
        Text("${sky.label}. Tap one to point the compass at it.", color = Palette.Muted, fontSize = 12.sp, modifier = Modifier.padding(bottom = 4.dp))
        sky.inView.take(10).forEachIndexed { i, body ->
            if (i > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(Palette.GlassEdge))
            val picked = body.name == target
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (picked) LocalAccent.current.copy(alpha = 0.10f) else Color.Transparent)
                    .clickable { onTarget(if (picked) null else body.name) }
                    .padding(vertical = 8.dp, horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(10.dp).clip(CircleShape).background(colorOf(body)))
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(body.name, color = Palette.Text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                    Text(body.note, color = Palette.Muted, fontSize = 11.sp, maxLines = 1)
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(Sky.compassPoint(body.azimuth), color = if (picked) LocalAccent.current else Palette.Text, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    Text("${body.altitude.roundToInt()}° up", color = Palette.Muted, fontSize = 11.sp)
                }
            }
        }
        Caption(
            when {
                sky.inView.any { it.kind == Sky.Kind.DeepSky } -> "Deep-sky sights like the clusters and nebulae need a dark spot away from town lights; binoculars help."
                else -> "Planets shine steadily; stars twinkle."
            }
        )
    }
}
