package com.dailyreport.app.data

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonObject

/**
 * Bowen's weather straight from Open-Meteo, so "right now" means now and not when the nightly
 * report was made. The same service and fields as pipeline/sources/weather.mjs; the report still
 * supplies the rain history and the sea.
 */
object LiveWeather {

    class Reading(val current: CurrentWeather, val hourly: List<HourForecast>, val daily: List<DayForecast>)

    private val json = Json { ignoreUnknownKeys = true }

    private val ADDRESS = "https://api.open-meteo.com/v1/forecast" +
        "?latitude=${Live.BOWEN_LAT}&longitude=${Live.BOWEN_LON}&timezone=Australia%2FBrisbane" +
        "&current=is_day,temperature_2m,apparent_temperature,relative_humidity_2m,weather_code,wind_speed_10m," +
        "wind_direction_10m,wind_gusts_10m,precipitation,pressure_msl,dew_point_2m,cloud_cover" +
        "&hourly=temperature_2m,precipitation_probability,precipitation,weather_code,wind_speed_10m,is_day,uv_index" +
        "&daily=weather_code,temperature_2m_max,temperature_2m_min,precipitation_sum,precipitation_probability_max," +
        "uv_index_max,sunrise,sunset,wind_speed_10m_max,wind_gusts_10m_max" +
        "&forecast_days=7&forecast_hours=48"

    /** Call from a background thread. Fails if the answer is not complete. */
    fun fetch(): Reading {
        val root = json.parseToJsonElement(ReportRepository.download(ADDRESS)).jsonObject
        val now = root.getValue("current").jsonObject
        val hours = root.getValue("hourly").jsonObject
        val days = root.getValue("daily").jsonObject

        val temp = now.number("temperature_2m") ?: throw IllegalStateException("No current temperature")
        val sky = describe(now.number("weather_code"))
        val current = CurrentWeather(
            time = now.text("time"),
            temp = temp,
            feelsLike = now.number("apparent_temperature"),
            humidity = now.number("relative_humidity_2m"),
            text = sky.first,
            icon = sky.second,
            windKmh = now.number("wind_speed_10m"),
            windDir = now.number("wind_direction_10m")?.let(::compass).orEmpty(),
            windDeg = now.number("wind_direction_10m"),
            isDay = now.number("is_day") != 0.0,
            precipMm = now.number("precipitation"),
            gustKmh = now.number("wind_gusts_10m"),
            pressureHpa = now.number("pressure_msl"),
            dewPoint = now.number("dew_point_2m"),
            cloudCover = now.number("cloud_cover"),
        )

        val hourly = hours.texts("time").mapIndexed { i, time ->
            val (text, icon) = describe(hours.numberAt("weather_code", i))
            HourForecast(
                time = time.substringAfter('T'),
                temp = hours.numberAt("temperature_2m", i),
                rainChance = hours.numberAt("precipitation_probability", i),
                rainMm = hours.numberAt("precipitation", i),
                windKmh = hours.numberAt("wind_speed_10m", i),
                isDay = hours.numberAt("is_day", i) != 0.0,
                uv = hours.numberAt("uv_index", i),
                text = text,
                icon = icon,
            )
        }

        val sunrise = days.texts("sunrise")
        val sunset = days.texts("sunset")
        val daily = days.texts("time").mapIndexed { i, date ->
            val (text, icon) = describe(days.numberAt("weather_code", i))
            val uv = days.numberAt("uv_index_max", i)
            DayForecast(
                date = date,
                text = text,
                icon = icon,
                max = days.numberAt("temperature_2m_max", i),
                min = days.numberAt("temperature_2m_min", i),
                rainMm = days.numberAt("precipitation_sum", i),
                rainChance = days.numberAt("precipitation_probability_max", i),
                uvMax = uv,
                uvLabel = uv?.let(::uvLabel),
                windMaxKmh = days.numberAt("wind_speed_10m_max", i),
                gustMaxKmh = days.numberAt("wind_gusts_10m_max", i),
                sunrise = sunrise.getOrElse(i) { "" }.substringAfter('T'),
                sunset = sunset.getOrElse(i) { "" }.substringAfter('T'),
            )
        }
        if (hourly.isEmpty() || daily.isEmpty()) throw IllegalStateException("The forecast was empty")
        return Reading(current, hourly, daily)
    }

    private fun JsonObject.number(name: String): Double? = (get(name) as? JsonPrimitive)?.doubleOrNull

    private fun JsonObject.text(name: String): String = (get(name) as? JsonPrimitive)?.contentOrNull.orEmpty()

    private fun JsonObject.numberAt(name: String, index: Int): Double? =
        ((get(name) as? JsonArray)?.getOrNull(index) as? JsonPrimitive)?.doubleOrNull

    private fun JsonObject.texts(name: String): List<String> =
        (get(name) as? JsonArray)?.map { (it as? JsonPrimitive)?.contentOrNull.orEmpty() } ?: emptyList()

    /** WMO weather codes as words and the key of the app's drawing. */
    private fun describe(code: Double?): Pair<String, String> = when (code?.toInt()) {
        0 -> "Clear" to "clear"
        1 -> "Mostly clear" to "clear"
        2 -> "Partly cloudy" to "partly"
        3 -> "Overcast" to "cloud"
        45, 48 -> "Fog" to "fog"
        51 -> "Light drizzle" to "drizzle"
        53 -> "Drizzle" to "drizzle"
        55 -> "Heavy drizzle" to "drizzle"
        56, 57 -> "Freezing drizzle" to "drizzle"
        61 -> "Light rain" to "rain"
        63 -> "Rain" to "rain"
        65 -> "Heavy rain" to "rain"
        66, 67 -> "Freezing rain" to "rain"
        71 -> "Light snow" to "snow"
        73 -> "Snow" to "snow"
        75 -> "Heavy snow" to "snow"
        77 -> "Snow grains" to "snow"
        80 -> "Light showers" to "showers"
        81 -> "Showers" to "showers"
        82 -> "Heavy showers" to "showers"
        85, 86 -> "Snow showers" to "snow"
        95 -> "Thunderstorm" to "storm"
        96, 99 -> "Thunderstorm with hail" to "storm"
        else -> "Unknown" to "cloud"
    }

    private val COMPASS = listOf("N", "NNE", "NE", "ENE", "E", "ESE", "SE", "SSE", "S", "SSW", "SW", "WSW", "W", "WNW", "NW", "NNW")

    private fun compass(degrees: Double): String = COMPASS[Math.round((((degrees % 360) + 360) % 360) / 22.5).toInt() % 16]

    private fun uvLabel(uv: Double): String = when {
        uv < 3 -> "Low"
        uv < 6 -> "Moderate"
        uv < 8 -> "High"
        uv < 11 -> "Very high"
        else -> "Extreme"
    }
}
