package com.dailyreport.app.data

import kotlinx.serialization.Serializable

// Mirrors data/report.json written by pipeline/build-report.mjs.
// Everything has a default so a missing or new field never breaks parsing.

@Serializable
data class Report(
    val schema: Int = 1,
    val generatedAt: String = "",
    val weather: Section<Weather>? = null,
    val enso: Section<Enso>? = null,
    val warnings: Section<Warnings>? = null,
    val news: Section<News>? = null,
    val moon: Section<Moon>? = null,
)

@Serializable
data class Section<T>(
    val fetchedAt: String? = null,
    val stale: Boolean = false,
    val error: String? = null,
    val data: T? = null,
)

@Serializable
data class Weather(
    val location: String = "Bowen, QLD",
    val current: CurrentWeather = CurrentWeather(),
    val daily: List<DayForecast> = emptyList(),
)

@Serializable
data class CurrentWeather(
    val time: String = "",
    val temp: Double? = null,
    val feelsLike: Double? = null,
    val humidity: Double? = null,
    val text: String = "",
    val icon: String = "cloud",
    val windKmh: Double? = null,
    val windDir: String = "",
    val precipMm: Double? = null,
)

@Serializable
data class DayForecast(
    val date: String = "",
    val text: String = "",
    val icon: String = "cloud",
    val max: Double? = null,
    val min: Double? = null,
    val rainMm: Double? = null,
    val rainChance: Double? = null,
    val uvMax: Double? = null,
    val uvLabel: String? = null,
    val windMaxKmh: Double? = null,
    val sunrise: String = "",
    val sunset: String = "",
)

@Serializable
data class Enso(
    val status: String = "Neutral",
    val strength: String? = null,
    val trend: String = "steady",
    val summary: String = "",
    val nino34: Nino34 = Nino34(),
    val oni: Oni? = null,
    val soi: Soi = Soi(),
)

@Serializable
data class Nino34(
    val date: String = "",
    val anom: Double = 0.0,
    val sst: Double? = null,
    val fourWeekAverage: Double? = null,
    val changeOverMonth: Double? = null,
    val history: List<EnsoPoint> = emptyList(),
)

@Serializable
data class EnsoPoint(val date: String = "", val anom: Double = 0.0)

@Serializable
data class Oni(val season: String = "", val year: Int = 0, val value: Double = 0.0)

@Serializable
data class Soi(val latest: SoiPoint? = null, val history: List<SoiPoint> = emptyList())

@Serializable
data class SoiPoint(val month: String = "", val value: Double = 0.0)

@Serializable
data class Warnings(
    val page: String = "http://www.bom.gov.au/qld/warnings/",
    val total: Int = 0,
    val relevantCount: Int = 0,
    val cycloneCount: Int = 0,
    val relevant: List<Warning> = emptyList(),
    val other: List<Warning> = emptyList(),
)

@Serializable
data class Warning(
    val title: String = "",
    val link: String = "",
    val issued: String? = null,
    val local: Boolean = false,
    val statewide: Boolean = false,
    val cyclone: Boolean = false,
    val cancelled: Boolean = false,
)

@Serializable
data class News(val groups: List<NewsGroup> = emptyList())

@Serializable
data class NewsGroup(
    val id: String = "",
    val title: String = "",
    val items: List<Headline> = emptyList(),
)

@Serializable
data class Headline(
    val title: String = "",
    val link: String = "",
    val source: String = "",
    val published: String? = null,
)

@Serializable
data class Moon(
    val name: String = "",
    val fraction: Double = 0.0,
    val illumination: Int = 0,
    val ageDays: Double = 0.0,
    val daysToFull: Int = 0,
    val daysToNew: Int = 0,
)
