package com.dailyreport.app.data

import java.time.Instant
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt

/** The moon's phase at any moment, worked out the same way as the nightly report's (pipeline/sources/moon.mjs). */
class MoonPhase(at: Instant) {
    /** How far through its cycle the moon is: 0 is new, 0.5 is full. */
    val fraction: Double = ((at.toEpochMilli() - KNOWN_NEW_MOON) / 86_400_000.0 / SYNODIC_DAYS).mod(1.0)
    /** Percent of the face that is lit. */
    val illumination: Int = ((1 - cos(2 * PI * fraction)) / 2 * 100).roundToInt()
    val name: String = NAMES[(fraction * 8).roundToInt() % 8]

    private companion object {
        const val SYNODIC_DAYS = 29.530588853
        val KNOWN_NEW_MOON = Instant.parse("2000-01-06T18:14:00Z").toEpochMilli()
        val NAMES = listOf(
            "New moon", "Waxing crescent", "First quarter", "Waxing gibbous",
            "Full moon", "Waning gibbous", "Last quarter", "Waning crescent",
        )
    }
}
