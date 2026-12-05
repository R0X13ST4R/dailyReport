package com.dailyreport.app.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import java.time.LocalDate

/** How much water has been logged each day. Kept on the phone only; one number per date. */
object WaterStore {

    const val SERVE_ML = 600
    const val DEFAULT_GOAL_ML = 3000
    const val BIG_DRUM_ML = 200_000
    private const val GOAL_KEY = "goal_ml"
    private const val DAY_PREFIX = "day_"

    /** Goes up on every change, so open widgets know to redraw. */
    val changes = MutableStateFlow(0)

    data class Day(val date: LocalDate, val ml: Int)

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences("water", Context.MODE_PRIVATE)

    private fun key(date: LocalDate) = DAY_PREFIX + date

    fun on(context: Context, date: LocalDate): Int = prefs(context).getInt(key(date), 0)

    fun today(context: Context): Int = on(context, LocalDate.now())

    /** Adds (or with a negative amount, removes) water for today and returns the new total. */
    fun add(context: Context, ml: Int): Int {
        val total = (today(context) + ml).coerceAtLeast(0)
        prefs(context).edit().putInt(key(LocalDate.now()), total).commit()
        changes.value++
        return total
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
