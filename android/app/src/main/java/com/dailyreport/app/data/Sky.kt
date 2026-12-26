package com.dailyreport.app.data

import java.time.Instant
import kotlin.math.PI
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

/**
 * Where things are in Bowen's sky at a given moment, worked out on the phone so the compass
 * can follow it live. Planets use NASA JPL's approximate orbital elements (good to well under
 * a degree, far finer than the eye needs); the Moon and Sun use short textbook series; stars
 * and deep-sky objects have fixed positions.
 */
object Sky {

    enum class Kind { Moon, Planet, Star, DeepSky }

    /** Something to look at, with where it sits right now: [azimuth] from true north, east positive. */
    data class Body(
        val name: String,
        val kind: Kind,
        val note: String,
        val magnitude: Double,
        val altitude: Double,
        val azimuth: Double,
    ) {
        val up: Boolean get() = altitude > 0
    }

    private const val RAD = PI / 180
    private const val OBLIQUITY = 23.43928 * RAD

    private fun julian(at: Instant): Double = at.toEpochMilli() / 86_400_000.0 + 2_440_587.5

    private fun norm(degrees: Double): Double = ((degrees % 360) + 360) % 360

    /** Altitude and azimuth in degrees for a right ascension and declination in radians. */
    private fun horizontal(ra: Double, dec: Double, jd: Double): Pair<Double, Double> {
        val d = jd - 2_451_545.0
        val lst = norm(280.46061837 + 360.98564736629 * d + Live.BOWEN_LON) * RAD
        val h = lst - ra
        val lat = Live.BOWEN_LAT * RAD
        val alt = asin(sin(lat) * sin(dec) + cos(lat) * cos(dec) * cos(h))
        val az = atan2(-cos(dec) * sin(h), sin(dec) * cos(lat) - cos(dec) * cos(h) * sin(lat))
        return alt / RAD to norm(az / RAD)
    }

    private fun eclipticToEquatorial(lon: Double, lat: Double): Pair<Double, Double> {
        val ra = atan2(sin(lon) * cos(OBLIQUITY) - tan(lat) * sin(OBLIQUITY), cos(lon))
        val dec = asin(sin(lat) * cos(OBLIQUITY) + cos(lat) * sin(OBLIQUITY) * sin(lon))
        return ra to dec
    }

    // ---------- Sun and Moon ----------

    private fun sunEcliptic(jd: Double): Double {
        val d = jd - 2_451_545.0
        val g = norm(357.529 + 0.98560028 * d) * RAD
        val q = norm(280.459 + 0.98564736 * d)
        return norm(q + 1.915 * sin(g) + 0.020 * sin(2 * g)) * RAD
    }

    /** The Sun's height above Bowen's horizon, in degrees. */
    fun sunAltitude(at: Instant): Double {
        val jd = julian(at)
        val (ra, dec) = eclipticToEquatorial(sunEcliptic(jd), 0.0)
        return horizontal(ra, dec, jd).first
    }

    private fun moon(jd: Double): Body {
        val d = jd - 2_451_545.0
        val l = norm(218.316 + 13.176396 * d)
        val m = norm(134.963 + 13.064993 * d) * RAD
        val f = norm(93.272 + 13.229350 * d) * RAD
        val lon = norm(l + 6.289 * sin(m)) * RAD
        val lat = 5.128 * sin(f) * RAD
        val (ra, dec) = eclipticToEquatorial(lon, lat)
        val (alt, az) = horizontal(ra, dec, jd)
        // How lit it is, from the angle between Moon and Sun.
        val elongation = norm(lon / RAD - sunEcliptic(jd) / RAD)
        val lit = ((1 - cos(elongation * RAD)) / 2 * 100).toInt()
        return Body("Moon", Kind.Moon, "$lit% lit", -12.0, alt, az)
    }

    // ---------- Planets ----------

    /** a, e, I, L, long. of perihelion, long. of node, and their changes per century (JPL, 1800–2050). */
    private class Orbit(val el: DoubleArray, val rate: DoubleArray)

    private val EARTH = Orbit(
        doubleArrayOf(1.00000261, 0.01671123, -0.00001531, 100.46457166, 102.93768193, 0.0),
        doubleArrayOf(0.00000562, -0.00004392, -0.01294668, 35999.37244981, 0.32327364, 0.0),
    )

    private class PlanetInfo(val name: String, val note: String, val magnitude: Double, val orbit: Orbit)

    private val PLANETS = listOf(
        PlanetInfo("Mercury", "Hard to catch, always near the Sun", 0.0, Orbit(
            doubleArrayOf(0.38709927, 0.20563593, 7.00497902, 252.25032350, 77.45779628, 48.33076593),
            doubleArrayOf(0.00000037, 0.00001906, -0.00594749, 149472.67411175, 0.16047689, -0.12534081),
        )),
        PlanetInfo("Venus", "Brightest planet, steady white light", -4.2, Orbit(
            doubleArrayOf(0.72333566, 0.00677672, 3.39467605, 181.97909950, 131.60246718, 76.67984255),
            doubleArrayOf(0.00000390, -0.00004107, -0.00078890, 58517.81538729, 0.00268329, -0.27769418),
        )),
        PlanetInfo("Mars", "Small and orange-red", 0.8, Orbit(
            doubleArrayOf(1.52371034, 0.09339410, 1.84969142, -4.55343205, -23.94362959, 49.55953891),
            doubleArrayOf(0.00001847, 0.00007882, -0.00813131, 19140.30268499, 0.44441088, -0.29257343),
        )),
        PlanetInfo("Jupiter", "Binoculars show up to four moons", -2.3, Orbit(
            doubleArrayOf(5.20288700, 0.04838624, 1.30439695, 34.39644051, 14.72847983, 100.47390909),
            doubleArrayOf(-0.00011607, -0.00013253, -0.00183714, 3034.74612775, 0.21252668, 0.20469106),
        )),
        PlanetInfo("Saturn", "A small telescope shows the rings", 0.6, Orbit(
            doubleArrayOf(9.53667594, 0.05386179, 2.48599187, 49.95424423, 92.59887831, 113.66242448),
            doubleArrayOf(-0.00125060, -0.00050991, 0.00193609, 1222.49362201, -0.41897216, -0.28867794),
        )),
    )

    /** Heliocentric ecliptic x, y, z in AU. */
    private fun position(orbit: Orbit, t: Double): DoubleArray {
        val e0 = DoubleArray(6) { orbit.el[it] + orbit.rate[it] * t }
        val a = e0[0]; val e = e0[1]; val i = e0[2] * RAD
        val l = e0[3]; val peri = e0[4]; val node = e0[5]
        val w = (peri - node) * RAD
        val om = node * RAD
        var m = norm(l - peri)
        if (m > 180) m -= 360
        val mr = m * RAD
        var ea = mr + e * sin(mr)
        repeat(8) { ea -= (ea - e * sin(ea) - mr) / (1 - e * cos(ea)) }
        val xp = a * (cos(ea) - e)
        val yp = a * sqrt(1 - e * e) * sin(ea)
        val x = (cos(w) * cos(om) - sin(w) * sin(om) * cos(i)) * xp + (-sin(w) * cos(om) - cos(w) * sin(om) * cos(i)) * yp
        val y = (cos(w) * sin(om) + sin(w) * cos(om) * cos(i)) * xp + (-sin(w) * sin(om) + cos(w) * cos(om) * cos(i)) * yp
        val z = sin(w) * sin(i) * xp + cos(w) * sin(i) * yp
        return doubleArrayOf(x, y, z)
    }

    private fun planet(info: PlanetInfo, jd: Double): Body {
        val t = (jd - 2_451_545.0) / 36525
        val p = position(info.orbit, t)
        val earth = position(EARTH, t)
        val x = p[0] - earth[0]; val y = p[1] - earth[1]; val z = p[2] - earth[2]
        val xe = x
        val ye = y * cos(OBLIQUITY) - z * sin(OBLIQUITY)
        val ze = y * sin(OBLIQUITY) + z * cos(OBLIQUITY)
        val ra = atan2(ye, xe)
        val dec = atan2(ze, sqrt(xe * xe + ye * ye))
        val (alt, az) = horizontal(ra, dec, jd)
        return Body(info.name, Kind.Planet, info.note, info.magnitude, alt, az)
    }

    // ---------- Stars and deep sky ----------

    private class Fixed(val name: String, val kind: Kind, val raHours: Double, val dec: Double, val magnitude: Double, val note: String)

    private val FIXED = listOf(
        Fixed("Sirius", Kind.Star, 6.752, -16.716, -1.46, "Brightest star in the night sky"),
        Fixed("Canopus", Kind.Star, 6.399, -52.696, -0.74, "Second brightest star"),
        Fixed("Alpha Centauri", Kind.Star, 14.660, -60.834, -0.27, "Nearest star system, 4.4 light years"),
        Fixed("Arcturus", Kind.Star, 14.261, 19.182, -0.05, "Orange giant, low in the north"),
        Fixed("Vega", Kind.Star, 18.616, 38.784, 0.03, "Bright blue-white star"),
        Fixed("Rigel", Kind.Star, 5.242, -8.202, 0.13, "Blue supergiant in Orion"),
        Fixed("Achernar", Kind.Star, 1.629, -57.237, 0.46, "End of the river Eridanus"),
        Fixed("Betelgeuse", Kind.Star, 5.919, 7.407, 0.5, "Red supergiant in Orion"),
        Fixed("Southern Cross", Kind.Star, 12.443, -63.099, 0.8, "Points the way to south"),
        Fixed("Aldebaran", Kind.Star, 4.599, 16.509, 0.85, "Red eye of Taurus"),
        Fixed("Antares", Kind.Star, 16.490, -26.432, 1.0, "Red heart of Scorpius"),
        Fixed("Spica", Kind.Star, 13.420, -11.161, 0.97, "Brightest star in Virgo"),
        Fixed("Fomalhaut", Kind.Star, 22.961, -29.622, 1.16, "Lonely bright star of spring"),
        Fixed("Orion's Belt", Kind.Star, 5.603, -1.2, 1.7, "Three stars in a row: the Saucepan"),
        Fixed("Large Magellanic Cloud", Kind.DeepSky, 5.392, -69.756, 0.9, "Neighbouring galaxy, a faint smudge"),
        Fixed("Small Magellanic Cloud", Kind.DeepSky, 0.877, -72.83, 2.7, "Smaller neighbouring galaxy"),
        Fixed("Carina Nebula", Kind.DeepSky, 10.752, -59.87, 1.0, "Big glowing gas cloud"),
        Fixed("Pleiades", Kind.DeepSky, 3.79, 24.12, 1.6, "Seven Sisters star cluster"),
        Fixed("Orion Nebula", Kind.DeepSky, 5.588, -5.39, 4.0, "Star nursery under the Saucepan"),
        Fixed("Omega Centauri", Kind.DeepSky, 13.447, -47.479, 3.9, "Biggest globular cluster, 10 million stars"),
        Fixed("Jewel Box", Kind.DeepSky, 12.894, -60.33, 4.2, "Colourful cluster by the Cross"),
        Fixed("47 Tucanae", Kind.DeepSky, 0.403, -72.08, 4.1, "Bright globular cluster by the SMC"),
        Fixed("Milky Way core", Kind.DeepSky, 17.761, -29.008, 2.0, "Centre of our galaxy, best from a dark spot"),
        Fixed("Andromeda Galaxy", Kind.DeepSky, 0.712, 41.27, 3.4, "2.5 million light years away, very low"),
    )

    /** Everything this knows about, above the horizon or not, at [at]. */
    fun bodies(at: Instant): List<Body> {
        val jd = julian(at)
        val fixed = FIXED.map {
            val (alt, az) = horizontal(it.raHours * 15 * RAD, it.dec * RAD, jd)
            Body(it.name, it.kind, it.note, it.magnitude, alt, az)
        }
        return listOf(moon(jd)) + PLANETS.map { planet(it, jd) } + fixed
    }

    /** True when the Sun is far enough down for stars to show. */
    fun isDark(at: Instant): Boolean = sunAltitude(at) < -8

    /** Now if it is dark, otherwise when it next gets properly dark (Sun 12° down). */
    fun nextDark(now: Instant): Instant {
        if (isDark(now)) return now
        var t = now
        repeat(24 * 6) {
            t = t.plusSeconds(600)
            if (sunAltitude(t) < -12) return t
        }
        return now
    }

    private val POINTS = listOf("N", "NE", "E", "SE", "S", "SW", "W", "NW")

    /** "NE" and so on for an azimuth. */
    fun compassPoint(azimuth: Double): String = POINTS[((norm(azimuth) + 22.5) / 45).toInt() % 8]

    /** The signed turn from [heading] to [azimuth], -180 to 180: positive is to the right. */
    fun turn(heading: Double, azimuth: Double): Double {
        var d = norm(azimuth - heading)
        if (d > 180) d -= 360
        return d
    }
}
