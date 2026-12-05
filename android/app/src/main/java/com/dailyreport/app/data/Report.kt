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
    val hourly: List<HourForecast> = emptyList(),
    val daily: List<DayForecast> = emptyList(),
    val rain: RainTotals? = null,
    val sea: Sea? = null,
)

@Serializable
data class HourForecast(
    val time: String = "",
    val temp: Double? = null,
    val rainChance: Double? = null,
    val rainMm: Double? = null,
    val windKmh: Double? = null,
    val isDay: Boolean = true,
    val uv: Double? = null,
    val text: String = "",
    val icon: String = "cloud",
)

@Serializable
data class RainTotals(
    val last7Mm: Double? = null,
    val last30Mm: Double? = null,
    val monthToDateMm: Double? = null,
    val wettestDay: RainDay? = null,
    val history: List<RainDay> = emptyList(),
)

@Serializable
data class RainDay(val date: String = "", val mm: Double = 0.0)

@Serializable
data class Sea(
    val temp: Double? = null,
    val waveHeightM: Double? = null,
    val wavePeriodS: Double? = null,
    val waveDir: String? = null,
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
    val windDeg: Double? = null,
    val isDay: Boolean = true,
    val precipMm: Double? = null,
    val gustKmh: Double? = null,
    val pressureHpa: Double? = null,
    val dewPoint: Double? = null,
    val cloudCover: Double? = null,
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
    val gustMaxKmh: Double? = null,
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
    val weeksInStatus: Int = 0,
    val comparison: String? = null,
    val regions: List<NinoRegion> = emptyList(),
    val oniSeries: OniSeries? = null,
    val strongestElNinos: List<EnsoEvent> = emptyList(),
    val strongestLaNinas: List<EnsoEvent> = emptyList(),
    val soi: Soi = Soi(),
)

@Serializable
data class NinoRegion(val name: String = "", val where: String = "", val anom: Double = 0.0)

@Serializable
data class OniSeries(val startYear: Int = 1950, val values: List<Double> = emptyList())

@Serializable
data class EnsoEvent(
    val label: String = "",
    val peak: Double = 0.0,
    val peakSeason: String = "",
    val seasons: Int = 0,
    val ongoing: Boolean = false,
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
    val image: String? = null,
)

@Serializable
data class Moon(
    val name: String = "",
    val fraction: Double = 0.0,
    val illumination: Int = 0,
    val ageDays: Double = 0.0,
    val daysToFull: Int = 0,
    val daysToNew: Int = 0,
    val waxing: Boolean = true,
    val upcoming: List<MoonPhase> = emptyList(),
)

@Serializable
data class MoonPhase(val name: String = "", val date: String = "", val inDays: Int = 0)
