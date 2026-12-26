package com.dailyreport.app.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonObject
import java.io.File
import java.time.LocalDate

/** Bowen's weather on one day. Same file format the old Health tab kept, so its history carries on. */
@Serializable
data class DayWeather(val max: Double? = null, val min: Double? = null, val rain: Double? = null)

/**
 * Bowen's daily top temperatures, kept on the phone and topped up from Open-Meteo at most once a
 * day, so water can be compared with the heat on the same days.
 */
object BowenHeat {
    private const val FILE = "weather_days.json"
    private val json = Json { ignoreUnknownKeys = true; coerceInputValues = true }
    private val FORMAT = MapSerializer(String.serializer(), DayWeather.serializer())

    suspend fun load(context: Context): Map<LocalDate, Double> = withContext(Dispatchers.IO) {
        val file = File(context.filesDir, FILE)
        var saved: Map<String, DayWeather> = try {
            if (file.exists()) json.decodeFromString(FORMAT, file.readText()) else emptyMap()
        } catch (e: Exception) {
            emptyMap()
        }
        val prefs = context.getSharedPreferences("water", Context.MODE_PRIVATE)
        val today = LocalDate.now().toString()
        if (prefs.getString("heat_fetched", "") != today) {
            try {
                val text = ReportRepository.download(
                    "https://api.open-meteo.com/v1/forecast?latitude=${Live.BOWEN_LAT}&longitude=${Live.BOWEN_LON}" +
                        "&daily=temperature_2m_max,temperature_2m_min,precipitation_sum&past_days=92&forecast_days=1&timezone=Australia%2FBrisbane"
                )
                val daily = json.parseToJsonElement(text).jsonObject["daily"]?.jsonObject
                if (daily != null) {
                    fun numbers(name: String): List<Double?> =
                        (daily[name] as? JsonArray)?.map { (it as? JsonPrimitive)?.doubleOrNull } ?: emptyList()
                    val dates = (daily["time"] as? JsonArray)?.map { (it as? JsonPrimitive)?.content.orEmpty() } ?: emptyList()
                    val max = numbers("temperature_2m_max")
                    val min = numbers("temperature_2m_min")
                    val rain = numbers("precipitation_sum")
                    val merged = saved.toMutableMap()
                    dates.forEachIndexed { i, date ->
                        if (date.isNotEmpty()) merged[date] = DayWeather(max.getOrNull(i), min.getOrNull(i), rain.getOrNull(i))
                    }
                    file.writeText(json.encodeToString(FORMAT, merged))
                    prefs.edit().putString("heat_fetched", today).apply()
                    saved = merged
                }
            } catch (e: Exception) {
                // Offline: use what is saved.
            }
        }
        saved.mapNotNull { (date, day) ->
            val parsed = runCatching { LocalDate.parse(date) }.getOrNull()
            if (parsed == null) null else day.max?.let { parsed to it }
        }.toMap()
    }
}
