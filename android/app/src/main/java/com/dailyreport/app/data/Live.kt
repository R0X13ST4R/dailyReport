package com.dailyreport.app.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.math.PI
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

/**
 * Things that go out of date within minutes, so the app fetches them itself when the screen
 * opens rather than taking them from the nightly report: the rain radar and planes overhead.
 */
object Live {

    const val BOWEN_LAT = -20.01
    const val BOWEN_LON = 148.25
    private val json = Json { ignoreUnknownKeys = true }

    // ---------- Rain radar (RainViewer) ----------

    @Serializable
    private data class RadarIndex(val host: String = "", val radar: RadarFrames = RadarFrames())

    @Serializable
    private data class RadarFrames(val past: List<RadarFrame> = emptyList(), val nowcast: List<RadarFrame> = emptyList())

    @Serializable
    private data class RadarFrame(val time: Long = 0, val path: String = "")

    /** One moment of radar: when it was, and the address prefix of its map tiles. */
    data class Frame(val epochSeconds: Long, val tilePrefix: String)

    suspend fun radarFrames(): List<Frame> = withContext(Dispatchers.IO) {
        val index = json.decodeFromString<RadarIndex>(
            ReportRepository.download("https://api.rainviewer.com/public/weather-maps.json")
        )
        index.radar.past.map { Frame(it.time, index.host + it.path) }
    }

    /** Radar tile for a frame: 256 px, colour scheme 2, smoothed, with snow shown. */
    fun radarTile(frame: Frame, zoom: Int, x: Int, y: Int): String = "${frame.tilePrefix}/256/$zoom/$x/$y/2/1_1.png"

    /** Dark base map tile underneath the radar (CARTO, from OpenStreetMap data). */
    fun mapTile(zoom: Int, x: Int, y: Int): String = "https://basemaps.cartocdn.com/dark_all/$zoom/$x/$y.png"

    /** Where a place falls on the web-map tile grid, as fractional tile numbers. */
    fun tilePosition(lat: Double, lon: Double, zoom: Int): Pair<Double, Double> {
        val n = 2.0.pow(zoom)
        val rad = lat * PI / 180
        return (lon + 180) / 360 * n to (1 - ln(tan(rad) + 1 / cos(rad)) / PI) / 2 * n
    }

    // ---------- Planes overhead (OpenSky Network) ----------

    data class Plane(
        val callsign: String,
        val country: String,
        val altitudeM: Double?,
        val speedKmh: Double?,
        val heading: Double?,
        val distanceKm: Double,
        val bearing: String,
    )

    private const val REACH_DEGREES = 2.5

    /** Aircraft in the air within roughly 250 km of Bowen, nearest first. */
    suspend fun planesNearBowen(): List<Plane> = withContext(Dispatchers.IO) {
        val url = "https://opensky-network.org/api/states/all" +
            "?lamin=${BOWEN_LAT - REACH_DEGREES}&lomin=${BOWEN_LON - REACH_DEGREES}" +
            "&lamax=${BOWEN_LAT + REACH_DEGREES}&lomax=${BOWEN_LON + REACH_DEGREES}"
        val root = json.parseToJsonElement(ReportRepository.download(url)).jsonObject
        val states = root["states"] as? JsonArray ?: return@withContext emptyList()
        states.mapNotNull { element ->
            val s = element.jsonArray
            fun text(i: Int) = (s.getOrNull(i) as? JsonPrimitive)?.takeIf { it !is JsonNull }?.content?.trim().orEmpty()
            fun number(i: Int) = (s.getOrNull(i) as? JsonPrimitive)?.doubleOrNull
            val lon = number(5) ?: return@mapNotNull null
            val lat = number(6) ?: return@mapNotNull null
            val onGround = (s.getOrNull(8) as? JsonPrimitive)?.content == "true"
            if (onGround) return@mapNotNull null
            Plane(
                callsign = text(1).ifEmpty { text(0).uppercase() },
                country = text(2),
                altitudeM = number(13) ?: number(7),
                speedKmh = number(9)?.times(3.6),
                heading = number(10),
                distanceKm = distanceKm(BOWEN_LAT, BOWEN_LON, lat, lon),
                bearing = compass(bearing(BOWEN_LAT, BOWEN_LON, lat, lon)),
            )
        }.sortedBy { it.distanceKm }
    }

    private fun distanceKm(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val p1 = lat1 * PI / 180
        val p2 = lat2 * PI / 180
        val dp = p2 - p1
        val dl = (lon2 - lon1) * PI / 180
        val a = sin(dp / 2).pow(2) + cos(p1) * cos(p2) * sin(dl / 2).pow(2)
        return 6371 * 2 * asin(sqrt(a))
    }

    private fun bearing(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val p1 = lat1 * PI / 180
        val p2 = lat2 * PI / 180
        val dl = (lon2 - lon1) * PI / 180
        val y = sin(dl) * cos(p2)
        val x = cos(p1) * sin(p2) - sin(p1) * cos(p2) * cos(dl)
        return (atan2(y, x) * 180 / PI + 360) % 360
    }

    private val COMPASS = listOf("N", "NE", "E", "SE", "S", "SW", "W", "NW")

    fun compass(degrees: Double): String = COMPASS[Math.round((((degrees % 360) + 360) % 360) / 45).toInt() % 8]
}
