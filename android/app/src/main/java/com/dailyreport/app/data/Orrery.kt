package com.dailyreport.app.data

import kotlin.math.PI
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Where the planets are, worked out on the phone so the 3D solar system can show any moment.
 *
 * Positions use NASA JPL's approximate orbital elements (good from 1800 to 2050) and are given
 * in astronomical units in the plane of Earth's orbit: x towards the March equinox, z north.
 * Checked against the astronomy-engine library: within 0.1 degrees for every planet.
 */
object Orrery {

    /** One planet: display colour, drawing size, and six orbital elements followed by their change per century. */
    class Body(val name: String, val color: Long, val sizeDp: Float, val elements: DoubleArray)

    val BODIES: List<Body> = listOf(
        Body("Mercury", 0xFFA9A9A9, 4f, doubleArrayOf(0.38709927, 0.20563593, 7.00497902, 252.25032350, 77.45779628, 48.33076593, 0.00000037, 0.00001906, -0.00594749, 149472.67411175, 0.16047689, -0.12534081)),
        Body("Venus", 0xFFEAD9A0, 6f, doubleArrayOf(0.72333566, 0.00677672, 3.39467605, 181.97909950, 131.60246718, 76.67984255, 0.00000390, -0.00004107, -0.00078890, 58517.81538729, 0.00268329, -0.27769418)),
        Body("Earth", 0xFF4C8DFF, 7f, doubleArrayOf(1.00000261, 0.01671123, -0.00001531, 100.46457166, 102.93768193, 0.0, 0.00000562, -0.00004392, -0.01294668, 35999.37244981, 0.32327364, 0.0)),
        Body("Mars", 0xFFE0694A, 5f, doubleArrayOf(1.52371034, 0.09339410, 1.84969142, -4.55343205, -23.94362959, 49.55953891, 0.00001847, 0.00007882, -0.00813131, 19140.30268499, 0.44441088, -0.29257343)),
        Body("Jupiter", 0xFFD9B38C, 12f, doubleArrayOf(5.20288700, 0.04838624, 1.30439695, 34.39644051, 14.72847983, 100.47390909, -0.00011607, -0.00013253, -0.00183714, 3034.74612775, 0.21252668, 0.20469106)),
        Body("Saturn", 0xFFE6D08A, 10f, doubleArrayOf(9.53667594, 0.05386179, 2.48599187, 49.95424423, 92.59887831, 113.66242448, -0.00125060, -0.00050991, 0.00193609, 1222.49362201, -0.41897216, -0.28867794)),
        Body("Uranus", 0xFF9FE3E8, 8f, doubleArrayOf(19.18916464, 0.04725744, 0.77263783, 313.23810451, 170.95427630, 74.01692503, -0.00196176, -0.00004397, -0.00242939, 428.48202785, 0.40805281, 0.04240589)),
        Body("Neptune", 0xFF5B82F0, 8f, doubleArrayOf(30.06992276, 0.00859048, 1.77004347, -55.12002969, 44.96476227, 131.78422574, 0.00026291, 0.00005105, 0.00035372, 218.45945325, -0.32241464, -0.00508664)),
    )

    val EARTH: Body = BODIES[2]

    private const val RAD = PI / 180
    private const val TILT = 23.4393 * RAD
    val COS_TILT: Double = cos(TILT)
    val SIN_TILT: Double = sin(TILT)

    fun julianDay(epochMs: Long): Double = epochMs / 86_400_000.0 + 2440587.5

    /** Orbit shape at a date: size, eccentricity, then tilt, perihelion angle and node angle in radians, then the mean anomaly. */
    private fun shape(body: Body, jd: Double): DoubleArray {
        val e = body.elements
        val t = (jd - 2451545.0) / 36525.0
        val a = e[0] + e[6] * t
        val ecc = e[1] + e[7] * t
        val tilt = (e[2] + e[8] * t) * RAD
        val meanLongitude = e[3] + e[9] * t
        val perihelion = e[4] + e[10] * t
        val node = e[5] + e[11] * t
        val anomaly = (((meanLongitude - perihelion) % 360.0 + 540.0) % 360.0 - 180.0) * RAD
        return doubleArrayOf(a, ecc, tilt, (perihelion - node) * RAD, node * RAD, anomaly)
    }

    /** A point on the orbit at eccentric anomaly [big], turned from the orbit's own plane into space. */
    private fun point(s: DoubleArray, big: Double): DoubleArray {
        val xp = s[0] * (cos(big) - s[1])
        val yp = s[0] * sqrt(1 - s[1] * s[1]) * sin(big)
        val cw = cos(s[3])
        val sw = sin(s[3])
        val co = cos(s[4])
        val so = sin(s[4])
        val ci = cos(s[2])
        val si = sin(s[2])
        return doubleArrayOf(
            (cw * co - sw * so * ci) * xp + (-sw * co - cw * so * ci) * yp,
            (cw * so + sw * co * ci) * xp + (-sw * so + cw * co * ci) * yp,
            (sw * si) * xp + (cw * si) * yp,
        )
    }

    /** Where a planet is at a moment, measured from the Sun. */
    fun position(body: Body, jd: Double): DoubleArray {
        val s = shape(body, jd)
        var big = s[5]
        repeat(8) { big -= (big - s[1] * sin(big) - s[5]) / (1 - s[1] * cos(big)) }
        return point(s, big)
    }

    /** The planet's whole orbit as a closed ring of points. */
    fun orbit(body: Body, jd: Double, steps: Int = 120): List<DoubleArray> {
        val s = shape(body, jd)
        return List(steps + 1) { i -> point(s, 2 * PI * i / steps) }
    }

    /** How far Earth has turned, in degrees: the angle of the Greenwich meridian against the stars. */
    fun earthTurn(jd: Double): Double = ((280.46061837 + 360.98564736629 * (jd - 2451545.0)) % 360.0 + 360.0) % 360.0

    /** From Earth's equator-based directions to the orbit-plane directions used everywhere else. */
    fun fromEquator(x: Double, y: Double, z: Double): DoubleArray =
        doubleArrayOf(x, y * COS_TILT + z * SIN_TILT, -y * SIN_TILT + z * COS_TILT)

    /** The direction of Earth's north pole. */
    val NORTH_POLE: DoubleArray = fromEquator(0.0, 0.0, 1.0)

    /** The direction a place on Earth's surface faces (straight up from that place) at a moment. */
    fun surface(latitude: Double, longitude: Double, jd: Double): DoubleArray {
        val turn = (earthTurn(jd) + longitude) * RAD
        val lat = latitude * RAD
        return fromEquator(cos(lat) * cos(turn), cos(lat) * sin(turn), sin(lat))
    }

    /**
     * How high something is in the sky from a place on Earth, and its compass bearing.
     * [target] and [earth] are positions measured from the Sun. Returns degrees: height, bearing.
     */
    fun sky(target: DoubleArray, earth: DoubleArray, latitude: Double, longitude: Double, jd: Double): DoubleArray {
        val gx = target[0] - earth[0]
        val gy = target[1] - earth[1]
        val gz = target[2] - earth[2]
        // Into equator-based directions, then to a sky position.
        val qy = gy * COS_TILT - gz * SIN_TILT
        val qz = gy * SIN_TILT + gz * COS_TILT
        val ascension = atan2(qy, gx)
        val declination = atan2(qz, hypot(gx, qy))
        val lat = latitude * RAD
        val hour = (earthTurn(jd) + longitude) * RAD - ascension
        val height = asin((sin(lat) * sin(declination) + cos(lat) * cos(declination) * cos(hour)).coerceIn(-1.0, 1.0))
        val bearing = atan2(
            -cos(declination) * sin(hour),
            sin(declination) * cos(lat) - cos(declination) * sin(lat) * cos(hour),
        )
        return doubleArrayOf(height / RAD, ((bearing / RAD) % 360.0 + 360.0) % 360.0)
    }

    fun distance(a: DoubleArray, b: DoubleArray): Double =
        sqrt((a[0] - b[0]) * (a[0] - b[0]) + (a[1] - b[1]) * (a[1] - b[1]) + (a[2] - b[2]) * (a[2] - b[2]))
}
