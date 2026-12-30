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
    val space: Section<Space>? = null,
    val extras: Section<Extras>? = null,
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

// ---------- Space ----------

@Serializable
data class Space(
    val night: Night? = null,
    val planets: List<Planet> = emptyList(),
    val iss: List<IssPass> = emptyList(),
    val showers: List<MeteorShower> = emptyList(),
    val eclipses: List<Eclipse> = emptyList(),
    val launches: List<Launch> = emptyList(),
    val crew: Crew? = null,
    val weather: SpaceWeather? = null,
    val asteroids: Asteroids? = null,
    val fireballs: List<Fireball> = emptyList(),
    val picture: SpacePicture? = null,
    /** Parts of the section that could not be fetched, as "name: reason". */
    val errors: List<String> = emptyList(),
)

/** NASA's Astronomy Picture of the Day. */
@Serializable
data class SpacePicture(
    val title: String = "",
    val date: String = "",
    val image: String = "",
    val link: String = "",
    val credit: String = "",
    val explanation: String = "",
)

@Serializable
data class Night(val date: String = "", val dark: String = "", val light: String = "")

@Serializable
data class Planet(
    val name: String = "",
    val visible: Boolean = false,
    val `when`: String = "",
    val detail: String = "",
    val magnitude: Double? = null,
    val direction: String? = null,
    val altitude: Int? = null,
    val bestTime: String? = null,
    val from: String? = null,
    val until: String? = null,
)

@Serializable
data class IssPass(
    val day: String = "",
    val start: String = "",
    val peak: String = "",
    val minutes: Int = 0,
    val maxElevation: Int = 0,
    val from: String = "",
    val to: String = "",
    val brightness: String = "",
    val iso: String = "",
)

@Serializable
data class MeteorShower(
    val name: String = "",
    val peak: String = "",
    val inDays: Int = 0,
    val ratePerHour: Int = 0,
    val moonLit: Int = 0,
    val moonNote: String = "",
    val note: String = "",
)

@Serializable
data class Eclipse(val type: String = "", val `when`: String = "", val inDays: Int = 0, val note: String = "")

@Serializable
data class Launch(
    val name: String = "",
    val rocket: String = "",
    val provider: String = "",
    val missionType: String = "",
    val site: String = "",
    val net: String = "",
    val `when`: String = "",
    val status: String = "",
    val firm: Boolean = false,
    val image: String? = null,
    val link: String? = null,
)

@Serializable
data class Crew(val count: Int = 0, val people: List<Astronaut> = emptyList())

@Serializable
data class Astronaut(val name: String = "", val agency: String = "", val nationality: String = "")

@Serializable
data class SpaceWeather(
    val kp: Double = 0.0,
    val level: String = "",
    val kpHistory: List<Double> = emptyList(),
    val forecastPeakKp: Double? = null,
    val forecastPeakWhen: String? = null,
    val forecastLevel: String = "",
    val aurora: String = "",
    val flare: Flare? = null,
    val sunspots: Sunspots? = null,
)

@Serializable
data class Flare(val `class`: String = "", val `when`: String = "", val note: String = "")

@Serializable
data class Sunspots(
    val latest: Int = 0,
    val month: String = "",
    val peak: SunspotPeak? = null,
    val startMonth: String = "",
    val history: List<Int> = emptyList(),
)

@Serializable
data class SunspotPeak(val value: Int = 0, val month: String = "")

@Serializable
data class Asteroids(val count: Int = 0, val closest: Asteroid? = null, val list: List<Asteroid> = emptyList())

@Serializable
data class Asteroid(
    val name: String = "",
    val `when`: String = "",
    val iso: String? = null,
    val lunarDistances: Double = 0.0,
    val km: Long = 0,
    val speedKmS: Double = 0.0,
    val minM: Int = 0,
    val maxM: Int = 0,
)

@Serializable
data class Fireball(
    val `when`: String = "",
    val energyKt: Double? = null,
    val where: String = "",
    val speedKmS: Double? = null,
)

// ---------- Extras ----------

@Serializable
data class Extras(
    val date: String = "",
    val wildlife: Wildlife? = null,
    val newGames: List<NewGame> = emptyList(),
    val freeGames: List<FreeGame> = emptyList(),
    val gameDeals: List<GameDeal> = emptyList(),
    val spaceNews: List<Headline> = emptyList(),
    val onThisDay: List<HistoryEvent> = emptyList(),
    val fact: Fact? = null,
    val trivia: Trivia? = null,
    val holiday: Holiday? = null,
)

@Serializable
data class Wildlife(val total: Int = 0, val sightings: List<Sighting> = emptyList())

@Serializable
data class Sighting(
    val name: String = "",
    val scientific: String = "",
    val group: String = "",
    val date: String = "",
    val place: String = "",
    val image: String? = null,
    val credit: String = "",
    val link: String = "",
)

@Serializable
data class FreeGame(
    val title: String = "",
    val store: String = "",
    val worth: String? = null,
    val ends: String? = null,
    val image: String? = null,
    val link: String = "",
)

/**
 * A popular game that came out lately. [liked] is the percentage of good reviews; [price] is in Australian dollars.
 * [players] is "single", "multi", "both", or null when Steam does not say.
 */
@Serializable
data class NewGame(
    val title: String = "",
    val released: String = "",
    val liked: Int = 0,
    val reviews: Int = 0,
    val price: Double? = null,
    val players: String? = null,
    val image: String? = null,
    val link: String = "",
)

@Serializable
data class GameDeal(
    val title: String = "",
    val store: String = "",
    val sale: Double = 0.0,
    val normal: Double = 0.0,
    val percentOff: Int = 0,
    val score: Int? = null,
    val steamRating: String? = null,
    val image: String? = null,
    val link: String = "",
)

@Serializable
data class HistoryEvent(val year: Int = 0, val text: String = "", val image: String? = null, val link: String = "")

@Serializable
data class Fact(val text: String = "", val source: String = "")

@Serializable
data class Trivia(
    val category: String = "",
    val difficulty: String = "",
    val question: String = "",
    val answers: List<String> = emptyList(),
    val correct: Int = 0,
)

@Serializable
data class Holiday(val name: String = "", val date: String = "", val inDays: Int = 0)
