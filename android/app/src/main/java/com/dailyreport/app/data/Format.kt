package com.dailyreport.app.data

import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.roundToInt

/** Small display helpers shared by the app screen and the widgets. */
object Format {

    private val BOWEN: ZoneId = ZoneId.of("Australia/Brisbane")
    private val UPDATED = DateTimeFormatter.ofPattern("EEE d MMM, h:mm a", Locale.ENGLISH)
    private val LONG_DATE = DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.ENGLISH)

    private val DAY_TIME = DateTimeFormatter.ofPattern("EEE h:mm a", Locale.ENGLISH)
    private val DATE = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH)

    const val STALE_AFTER_HOURS = 36L

    fun degrees(value: Double?): String = value?.let { "${it.roundToInt()}°" } ?: "–"

    fun percent(value: Double?): String = value?.let { "${it.roundToInt()}%" } ?: "–"

    fun millimetres(value: Double?): String = value?.let { String.format(Locale.US, "%.1f mm", it) } ?: "–"

    fun signed(value: Double?): String = value?.let { String.format(Locale.US, "%+.1f", it) } ?: "–"

    fun today(): String = LocalDate.now(BOWEN).format(LONG_DATE)

    private fun instant(iso: String?): Instant? = try {
        if (iso.isNullOrBlank()) null else Instant.parse(iso)
    } catch (e: Exception) {
        null
    }

    fun updated(iso: String?): String =
        instant(iso)?.atZone(BOWEN)?.format(UPDATED) ?: "never"

    /** The next 24 hours of a forecast fetched at [fetchedAt], without the hours that have gone by since. */
    fun nextHours(hours: List<HourForecast>, fetchedAt: String?): List<HourForecast> {
        val fetched = instant(fetchedAt) ?: return hours.take(24)
        // The list starts at the hour it was fetched in, so count whole clock hours, not elapsed time.
        val gone = Instant.now().epochSecond / 3600 - fetched.epochSecond / 3600
        return hours.drop(gone.coerceIn(0L, hours.size.toLong()).toInt()).take(24)
    }

    /** "Today 3:34 pm" or "Thu 4:10 am", in Bowen's time. */
    fun dayAndTime(iso: String?): String {
        val then = instant(iso)?.atZone(BOWEN) ?: return ""
        val text = then.format(DAY_TIME).replace("AM", "am").replace("PM", "pm")
        return if (then.toLocalDate() == LocalDate.now(BOWEN)) "Today " + text.substringAfter(' ') else text
    }

    /** "3 Dec", in Bowen's time. */
    fun dateOf(iso: String?): String = instant(iso)?.atZone(BOWEN)?.format(DATE).orEmpty()

    fun hoursSince(iso: String?): Long? =
        instant(iso)?.let { Duration.between(it, Instant.now()).toHours() }

    /** "3 h ago", "2 d ago" for a headline's publish time. */
    fun ago(iso: String?): String {
        val then = instant(iso) ?: return ""
        val minutes = Duration.between(then, Instant.now()).toMinutes().coerceAtLeast(0)
        return when {
            minutes < 60 -> "$minutes min ago"
            minutes < 60 * 24 -> "${minutes / 60} h ago"
            else -> "${minutes / (60 * 24)} d ago"
        }
    }

    /** True once the moment has passed (or if it cannot be read). */
    fun isPast(iso: String?): Boolean = instant(iso)?.isBefore(Instant.now()) ?: true

    /** "in 2 d 4 h", "in 5 h 12 min", "in 8 min" or "now" for a time still to come. */
    fun countdown(iso: String?): String {
        val then = instant(iso) ?: return ""
        val minutes = Duration.between(Instant.now(), then).toMinutes()
        return when {
            minutes <= 0 -> "now"
            minutes < 60 -> "in $minutes min"
            minutes < 60 * 24 -> "in ${minutes / 60} h ${minutes % 60} min"
            else -> "in ${minutes / (60 * 24)} d ${(minutes / 60) % 24} h"
        }
    }

    /** "18:00" -> "6 pm" */
    fun hour(time: String): String {
        val h = time.take(2).toIntOrNull() ?: return time
        val twelve = if (h % 12 == 0) 12 else h % 12
        return "$twelve ${if (h < 12) "am" else "pm"}"
    }

    private fun minutes(time: String): Int? {
        val parts = time.split(":")
        val h = parts.getOrNull(0)?.toIntOrNull() ?: return null
        val m = parts.getOrNull(1)?.toIntOrNull() ?: return null
        return h * 60 + m
    }

    /** Minutes since midnight in Bowen right now. */
    fun nowMinutes(): Int = java.time.LocalTime.now(BOWEN).let { it.hour * 60 + it.minute }

    /** How far through daylight it is: below 0 before sunrise, above 1 after sunset. */
    fun dayProgress(sunrise: String, sunset: String): Float {
        val rise = minutes(sunrise) ?: return -1f
        val set = minutes(sunset) ?: return -1f
        if (set <= rise) return -1f
        return (nowMinutes() - rise).toFloat() / (set - rise)
    }

    /** "05:19", "18:36" -> "13 h 17 min" */
    fun dayLength(sunrise: String, sunset: String): String {
        val rise = minutes(sunrise) ?: return "–"
        val set = minutes(sunset) ?: return "–"
        val length = set - rise
        return "${length / 60} h ${length % 60} min"
    }

    /** "2026-12-09" -> "9 Dec" */
    fun shortDate(date: String): String = try {
        LocalDate.parse(date).format(DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH))
    } catch (e: Exception) {
        date
    }

    /** 1800 -> "1.8 L", 600 -> "600 ml" */
    fun litres(ml: Int): String =
        if (ml < 1000) "$ml ml" else String.format(Locale.US, "%.1f L", ml / 1000.0)

    fun whole(value: Double?, unit: String): String = value?.let { "${it.roundToInt()} $unit" } ?: "–"

    fun isStale(iso: String?): Boolean = (hoursSince(iso) ?: Long.MAX_VALUE) > STALE_AFTER_HOURS

    /** "2026-12-05" -> "Sat" (or "Today" for the current Bowen date). */
    fun dayName(date: String): String = try {
        val day = LocalDate.parse(date)
        if (day == LocalDate.now(BOWEN)) "Today"
        else day.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.ENGLISH)
    } catch (e: Exception) {
        date
    }

    /** "05:19" -> "5:19 am" */
    fun clock(time: String): String {
        val parts = time.split(":")
        val hour = parts.getOrNull(0)?.toIntOrNull() ?: return time
        val minute = parts.getOrNull(1) ?: return time
        val twelve = if (hour % 12 == 0) 12 else hour % 12
        return "$twelve:$minute ${if (hour < 12) "am" else "pm"}"
    }

    fun weatherEmoji(icon: String): String = when (icon) {
        "clear" -> "☀️"
        "partly" -> "⛅"
        "cloud" -> "☁️"
        "fog" -> "🌫️"
        "drizzle" -> "🌦️"
        "rain" -> "🌧️"
        "showers" -> "🌦️"
        "storm" -> "⛈️"
        "snow" -> "❄️"
        else -> "☁️"
    }

    fun moonEmoji(name: String): String = when (name) {
        "New moon" -> "🌑"
        "Waxing crescent" -> "🌒"
        "First quarter" -> "🌓"
        "Waxing gibbous" -> "🌔"
        "Full moon" -> "🌕"
        "Waning gibbous" -> "🌖"
        "Last quarter" -> "🌗"
        "Waning crescent" -> "🌘"
        else -> "🌙"
    }

    fun trendArrow(trend: String): String = when (trend) {
        "rising" -> "↑"
        "falling" -> "↓"
        else -> "→"
    }

    fun ensoTitle(enso: Enso): String =
        if (enso.strength != null) "${enso.strength} ${enso.status}" else enso.status
}
