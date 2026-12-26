package com.dailyreport.app.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import java.time.LocalDate
import java.time.LocalTime

/** How much water has been logged each day. Kept on the phone only; one number per date. */
object WaterStore {

    const val SERVE_ML = 600
    const val DEFAULT_GOAL_ML = 3000
    const val BIG_DRUM_ML = 200_000
    private const val GOAL_KEY = "goal_ml"
    private const val DAY_PREFIX = "day_"
    private const val TAPS_PREFIX = "taps_"
    private const val REMIND_KEY = "remind_on"
    private const val REMIND_FROM_KEY = "remind_from"
    private const val REMIND_TO_KEY = "remind_to"
    private const val REMINDED_AT_KEY = "reminded_at"

    /** Goes up on every change, so open widgets know to redraw. */
    val changes = MutableStateFlow(0)

    data class Day(val date: LocalDate, val ml: Int)

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences("water", Context.MODE_PRIVATE)

    private fun key(date: LocalDate) = DAY_PREFIX + date

    fun on(context: Context, date: LocalDate): Int = prefs(context).getInt(key(date), 0)

    fun today(context: Context): Int = on(context, LocalDate.now())

    /**
     * Adds (or with a negative amount, removes) water for today and returns the new total.
     * Each bottle added also records the time of day; undo removes the latest time.
     */
    fun add(context: Context, ml: Int): Int {
        val date = LocalDate.now()
        val total = (today(context) + ml).coerceAtLeast(0)
        val taps = tapsOn(context, date).toMutableList()
        if (ml > 0) taps.add(LocalTime.now().withSecond(0).withNano(0)) else if (taps.isNotEmpty()) taps.removeAt(taps.lastIndex)
        prefs(context).edit()
            .putInt(key(date), total)
            .putString(TAPS_PREFIX + date, taps.joinToString(","))
            .commit()
        changes.value++
        return total
    }

    /** The times bottles were logged on [date]. Only kept since times started being recorded. */
    fun tapsOn(context: Context, date: LocalDate): List<LocalTime> =
        prefs(context).getString(TAPS_PREFIX + date, "").orEmpty()
            .split(",")
            .filter { it.isNotBlank() }
            .mapNotNull { runCatching { LocalTime.parse(it) }.getOrNull() }

    /** Every day with water logged, by date. */
    fun allDays(context: Context): Map<LocalDate, Int> =
        prefs(context).all.entries
            .filter { it.key.startsWith(DAY_PREFIX) }
            .mapNotNull { entry ->
                val date = runCatching { LocalDate.parse(entry.key.removePrefix(DAY_PREFIX)) }.getOrNull()
                val ml = entry.value as? Int
                if (date != null && ml != null && ml > 0) date to ml else null
            }
            .toMap()

    /** Every recorded bottle time, by date. */
    fun allTaps(context: Context): Map<LocalDate, List<LocalTime>> =
        prefs(context).all.keys
            .filter { it.startsWith(TAPS_PREFIX) }
            .mapNotNull { k -> runCatching { LocalDate.parse(k.removePrefix(TAPS_PREFIX)) }.getOrNull() }
            .associateWith { tapsOn(context, it) }
            .filterValues { it.isNotEmpty() }

    // ---------- Reminders ----------

    fun remindersOn(context: Context): Boolean = prefs(context).getBoolean(REMIND_KEY, false)
    fun remindFrom(context: Context): Int = prefs(context).getInt(REMIND_FROM_KEY, 8)
    fun remindTo(context: Context): Int = prefs(context).getInt(REMIND_TO_KEY, 20)

    fun setReminders(context: Context, on: Boolean) {
        prefs(context).edit().putBoolean(REMIND_KEY, on).commit()
        changes.value++
    }

    /** Sets the hours reminders may arrive between, kept at least two hours apart. */
    fun setRemindHours(context: Context, from: Int, to: Int) {
        val start = from.coerceIn(5, 20)
        val end = to.coerceIn(start + 2, 23)
        prefs(context).edit().putInt(REMIND_FROM_KEY, start).putInt(REMIND_TO_KEY, end).commit()
        changes.value++
    }

    fun remindedAt(context: Context): Long = prefs(context).getLong(REMINDED_AT_KEY, 0)
    fun markReminded(context: Context, at: Long) {
        prefs(context).edit().putLong(REMINDED_AT_KEY, at).commit()
    }

    /**
     * How much should be in by now to reach the goal evenly between the reminder hours.
     * Zero before the window opens; the whole goal after it closes.
     */
    fun paceNow(context: Context, now: LocalTime = LocalTime.now()): Int {
        val from = remindFrom(context) * 60
        val to = remindTo(context) * 60
        val minute = now.hour * 60 + now.minute
        val part = ((minute - from).toFloat() / (to - from)).coerceIn(0f, 1f)
        return (goal(context) * part).toInt()
    }

    /** Everything ever logged, which is what fills the 200 L drum. */
    fun total(context: Context): Int =
        prefs(context).all.entries.filter { it.key.startsWith(DAY_PREFIX) }.sumOf { (it.value as? Int) ?: 0 }

    fun goal(context: Context): Int = prefs(context).getInt(GOAL_KEY, DEFAULT_GOAL_ML)

    fun setGoal(context: Context, ml: Int) {
        prefs(context).edit().putInt(GOAL_KEY, ml.coerceIn(SERVE_ML, 8000)).commit()
        changes.value++
    }

    /** The last [days] days, oldest first, ending with today. */
    fun history(context: Context, days: Int): List<Day> {
        val today = LocalDate.now()
        return (days - 1 downTo 0).map { back ->
            val date = today.minusDays(back.toLong())
            Day(date, on(context, date))
        }
    }

    /** Days in a row the goal was met, counting today only once it has been reached. */
    fun streak(context: Context): Int {
        val goal = goal(context)
        var date = LocalDate.now()
        if (on(context, date) < goal) date = date.minusDays(1)
        var count = 0
        while (count < 3650 && on(context, date) >= goal) {
            count++
            date = date.minusDays(1)
        }
        return count
    }
}
