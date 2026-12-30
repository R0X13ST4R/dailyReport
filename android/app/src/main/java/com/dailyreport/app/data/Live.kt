package com.dailyreport.app.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonObject
import java.net.URLEncoder
import java.time.OffsetDateTime
import kotlin.math.PI
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Earthquakes near Bowen, which should not wait for the nightly report, so the app fetches them
 * itself.
 */
object Live {

    const val BOWEN_LAT = -20.01
    const val BOWEN_LON = 148.25

    const val QUAKE_REACH_KM = 500

    private val json = Json { ignoreUnknownKeys = true }

    /** A fetched list, with when it was fetched (milliseconds). */
    class Checked<T>(val items: List<T>, val at: Long)

    /** Keeps an answer for ten minutes, so moving between tabs does not ask again. */
    private class Kept<T>(private val fetch: () -> List<T>) {
        private var last: Checked<T>? = null

        suspend fun get(): Checked<T> {
            last?.takeIf { System.currentTimeMillis() - it.at < 10 * 60_000 }?.let { return it }
            return withContext(Dispatchers.IO) { Checked(fetch(), System.currentTimeMillis()) }.also { last = it }
        }
    }

    // ---------- Earthquakes (Geoscience Australia) ----------

    data class Quake(
        val magnitude: Double,
        val place: String,
        val time: String?,
        val depthKm: Double?,
        val distanceKm: Double,
        val bearing: String,
        val link: String,
    )

    private val keptQuakes = Kept(::fetchQuakes)

    /** The latest earthquakes within [QUAKE_REACH_KM] of Bowen, newest first. */
    suspend fun quakes(): Checked<Quake> = keptQuakes.get()

    private fun fetchQuakes(): List<Quake> {
        // A box around the circle; the corners are dropped below.
        val area = "display_flag='Y' AND latitude BETWEEN -24.6 AND -15.4 AND longitude BETWEEN 143.4 AND 153.1"
        val url = "https://earthquakes.ga.gov.au/geoserver/earthquakes/wfs?service=WFS&request=getfeature" +
            "&typeNames=earthquakes:earthquakes&outputFormat=application/json&count=12" +
            "&sortBy=" + encode("origin_time D") + "&CQL_FILTER=" + encode(area)
        return features(url).mapNotNull { p ->
            val lat = p.number("latitude") ?: return@mapNotNull null
            val lon = p.number("longitude") ?: return@mapNotNull null
            val id = p.text("event_id")
            Quake(
                magnitude = p.number("preferred_magnitude") ?: return@mapNotNull null,
                place = p.text("description").removeSuffix(", Australia").removeSuffix(", QLD"),
                time = instantOf(p.text("origin_time")),
                depthKm = p.number("depth"),
                distanceKm = distanceKm(BOWEN_LAT, BOWEN_LON, lat, lon),
                bearing = compass(bearing(BOWEN_LAT, BOWEN_LON, lat, lon)),
                link = "https://earthquakes.ga.gov.au/" + if (id.isEmpty()) "" else "event/$id",
            )
        }.filter { it.distanceKm <= QUAKE_REACH_KM }
    }

    // ---------- Reading map feeds ----------

    /** The properties of every feature in a GeoJSON document. Fails if it is not one. */
    private fun features(url: String): List<JsonObject> {
        val root = json.parseToJsonElement(ReportRepository.download(url)).jsonObject
        val list = root["features"] as? JsonArray ?: throw IllegalStateException("The feed had no list in it")
        return list.mapNotNull { (it as? JsonObject)?.get("properties") as? JsonObject }
    }

    private fun JsonObject.text(name: String): String =
        (get(name) as? JsonPrimitive)?.takeIf { it !is JsonNull }?.content?.trim().orEmpty()

    private fun JsonObject.number(name: String): Double? = (get(name) as? JsonPrimitive)?.doubleOrNull

    private fun encode(text: String): String = URLEncoder.encode(text, "UTF-8")

    /** A time with any offset, as the plain UTC form the rest of the app reads. */
    private fun instantOf(text: String): String? =
        runCatching { OffsetDateTime.parse(text).toInstant().toString() }.getOrNull()

    // ---------- Distances ----------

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
