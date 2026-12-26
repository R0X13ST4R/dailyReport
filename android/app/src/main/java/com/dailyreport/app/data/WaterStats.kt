package com.dailyreport.app.data

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.temporal.TemporalAdjusters

/** Records, averages, comparisons and achievements worked out from the water log. */
class WaterStats(
    val days: Map<LocalDate, Int>,
    val taps: Map<LocalDate, List<LocalTime>>,
    val goal: Int,
    /** Bowen's highest temperature each day, where known. */
    val heat: Map<LocalDate, Double>,
    val today: LocalDate = LocalDate.now(),
) {
    val total: Int = days.values.sum()
    val daysLogged: Int = days.size
    val firstDay: LocalDate? = days.keys.minOrNull()
    val bottles: Int = total / WaterStore.SERVE_ML

    val bestDay: Pair<LocalDate, Int>? = days.maxByOrNull { it.value }?.toPair()

    /** The best Monday-to-Sunday week, by its Monday. */
    val bestWeek: Pair<LocalDate, Int>? = days.entries
        .groupBy { it.key.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)) }
        .mapValues { (_, list) -> list.sumOf { it.value } }
        .maxByOrNull { it.value }?.toPair()

    val goalDays: Int = days.count { it.value >= goal }

    /** The longest run of days in a row at or over the goal. */
    val longestStreak: Int = run {
        var best = 0
        var run = 0
        var last: LocalDate? = null
        for (date in days.filterValues { it >= goal }.keys.sorted()) {
            run = if (last != null && last.plusDays(1) == date) run + 1 else 1
            best = maxOf(best, run)
            last = date
        }
        best
    }

    /** Average on each weekday, over days with something logged. */
    val weekdayAverage: Map<DayOfWeek, Int> = days.entries
        .groupBy { it.key.dayOfWeek }
        .mapValues { (_, list) -> list.sumOf { it.value } / list.size }

    val bestWeekday: DayOfWeek? = weekdayAverage.takeIf { it.size >= 3 }?.maxByOrNull { it.value }?.key

    /** Whether there was a calendar week (Mon to Sun) with the goal met every day. */
    val perfectWeek: Boolean = days.filterValues { it >= goal }.keys
        .groupBy { it.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)) }
        .any { it.value.size == 7 }

    // ---------- Time of day ----------

    private val allTimes: List<LocalTime> = taps.values.flatten()

    /** Bottles logged in each hour of the day, over every day with times recorded. */
    val byHour: IntArray = IntArray(24).also { counts -> allTimes.forEach { counts[it.hour]++ } }

    val firstToday: LocalTime? = taps[today]?.minOrNull()
    val lastToday: LocalTime? = taps[today]?.maxOrNull()

    /** The usual time of the first bottle, over the last 30 days with times. */
    val usualFirst: LocalTime? = taps.filterKeys { it.isAfter(today.minusDays(31)) }.values
        .mapNotNull { it.minOrNull() }
        .takeIf { it.size >= 3 }
        ?.map { it.toSecondOfDay() }
        ?.let { LocalTime.ofSecondOfDay((it.sum() / it.size).toLong()).withSecond(0) }

    /** Share of bottles in the morning (5 to 12), afternoon (12 to 17), evening (17 to 22) and night. */
    val parts: List<Pair<String, Int>> = listOf(
        "Morning" to allTimes.count { it.hour in 5..11 },
        "Afternoon" to allTimes.count { it.hour in 12..16 },
        "Evening" to allTimes.count { it.hour in 17..21 },
        "Night" to allTimes.count { it.hour >= 22 || it.hour < 5 },
    )
    val timedBottles: Int = allTimes.size
    val earliest: LocalTime? = allTimes.minOrNull()

    // ---------- Water and the weather ----------

    /** Average on days of 30 degrees or more, and on cooler days, each with its number of days. */
    val hotAverage: Pair<Int, Int>? = averageWhere { it >= HOT }
    val mildAverage: Pair<Int, Int>? = averageWhere { it < HOT }

    private fun averageWhere(test: (Double) -> Boolean): Pair<Int, Int>? {
        val matching = days.filter { (date, _) -> heat[date]?.let(test) == true }
        if (matching.isEmpty()) return null
        return matching.values.sum() / matching.size to matching.size
    }

    /** Whether the goal was met on a day of 32 degrees or more. */
    val hotGoalDay: Boolean = days.any { (date, ml) -> ml >= goal && (heat[date] ?: 0.0) >= 32.0 }

    // ---------- Achievements ----------

    class Badge(val name: String, val how: String, val done: Boolean, val progress: Float)

    val badges: List<Badge> = listOf(
        Badge("First bottle", "Log your first bottle", total > 0, if (total > 0) 1f else 0f),
        Badge("Goal getter", "Reach your goal once", goalDays > 0, if (goalDays > 0) 1f else 0f),
        streakBadge("On a roll", 3),
        streakBadge("Week strong", 7),
        streakBadge("Month of water", 30),
        streakBadge("Hundred club", 100),
        litreBadge("Bathtub", 150),
        litreBadge("Drum full", 200),
        litreBadge("Half a tonne", 500),
        litreBadge("1,000 L club", 1000),
        Badge("Big day", "5 L in one day", (bestDay?.second ?: 0) >= 5000, ((bestDay?.second ?: 0) / 5000f).coerceAtMost(1f)),
        Badge("Early bird", "A bottle before 7 am", earliest?.isBefore(LocalTime.of(7, 0)) == true, if (earliest?.isBefore(LocalTime.of(7, 0)) == true) 1f else 0f),
        Badge("Perfect week", "Goal every day, Monday to Sunday", perfectWeek, (longestStreak / 7f).coerceAtMost(1f)),
        Badge("Heatwave hero", "Reach your goal on a 32° day", hotGoalDay, if (hotGoalDay) 1f else 0f),
    )

    private fun streakBadge(name: String, length: Int) =
        Badge(name, "$length days in a row at your goal", longestStreak >= length, (longestStreak.toFloat() / length).coerceAtMost(1f))

    private fun litreBadge(name: String, litres: Int) =
        Badge(name, "$litres L logged in total", total >= litres * 1000, (total / (litres * 1000f)).coerceAtMost(1f))

    // ---------- Comparisons ----------

    /** What the lifetime total adds up to, in everyday things. */
    val comparisons: List<String> = buildList {
        val litres = total / 1000.0
        add(String.format(java.util.Locale.US, "%,d bottles of %d ml", bottles, WaterStore.SERVE_ML))
        if (litres >= 1.7) add(String.format(java.util.Locale.US, "%,d full kettles", (litres / 1.7).toInt()))
        if (litres >= 15) add(String.format(java.util.Locale.US, "%.1f bathtubs", litres / 150))
        if (litres >= 24) add(String.format(java.util.Locale.US, "%.1f wheelie bins", litres / 240))
        if (litres >= 60) add(String.format(java.util.Locale.US, "%.1f car fuel tanks", litres / 60))
        // An Olympic pool holds about 2.5 million litres.
        if (litres >= 1) add(String.format(java.util.Locale.US, "%.4f%% of an Olympic pool", litres / 2_500_000 * 100))
    }

    companion object {
        const val HOT = 30.0
    }
}
