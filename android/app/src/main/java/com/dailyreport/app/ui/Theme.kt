package com.dailyreport.app.ui

import android.content.Context
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color

/** One complete set of colours for the app. */
class Look(
    val sciFi: Boolean,
    val background: Color,
    val card: Color,
    val cardRaised: Color,
    val text: Color,
    val muted: Color,
    val accent: Color,
    val warm: Color,
    val cool: Color,
    val calm: Color,
    val alert: Color,
    val rain: Color,
)

/** The looks on offer and which one is in use. The choice is remembered on the phone. */
object Looks {
    private const val PREFS = "settings"
    private const val KEY = "sci_fi"

    val Classic = Look(
        sciFi = false,
        background = Color(0xFF0B0E13),
        card = Color(0xFF151A22),
        cardRaised = Color(0xFF1D242E),
        text = Color(0xFFE8ECF1),
        muted = Color(0xFF8C97A6),
        accent = Color(0xFF5CC8FF),
        warm = Color(0xFFFF8A4C),
        cool = Color(0xFF4CA6FF),
        calm = Color(0xFF7BD389),
        alert = Color(0xFFFF5D5D),
        rain = Color(0xFF4CA6FF),
    )

    /** Near-black blue with neon cyan, like a ship's console. */
    val SciFi = Look(
        sciFi = true,
        background = Color(0xFF02050B),
        card = Color(0xFF07111E),
        cardRaised = Color(0xFF0D1F33),
        text = Color(0xFFD9F7FF),
        muted = Color(0xFF6391AD),
        accent = Color(0xFF00E5FF),
        warm = Color(0xFFFFA726),
        cool = Color(0xFF4D8DFF),
        calm = Color(0xFF39FFA0),
        alert = Color(0xFFFF3D71),
        rain = Color(0xFF4D8DFF),
    )

    /** Reading this while drawing makes the screen redraw when the look changes. */
    var current: Look by mutableStateOf(Classic)
        private set

    fun load(context: Context) {
        val sciFi = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY, false)
        current = if (sciFi) SciFi else Classic
    }

    fun toggle(context: Context) {
        current = if (current.sciFi) Classic else SciFi
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY, current.sciFi).apply()
    }
}

/** The colours of the look in use. Every screen and widget takes its colours from here. */
object Palette {
    val Background: Color get() = Looks.current.background
    val Card: Color get() = Looks.current.card
    val CardRaised: Color get() = Looks.current.cardRaised
    val Text: Color get() = Looks.current.text
    val Muted: Color get() = Looks.current.muted
    val Accent: Color get() = Looks.current.accent
    val Warm: Color get() = Looks.current.warm
    val Cool: Color get() = Looks.current.cool
    val Calm: Color get() = Looks.current.calm
    val Alert: Color get() = Looks.current.alert
    val Rain: Color get() = Looks.current.rain

    fun enso(status: String): Color = when (status) {
        "El Nino" -> Warm
        "La Nina" -> Cool
        else -> Calm
    }
}

@Composable
fun DailyReportTheme(content: @Composable () -> Unit) {
    val scheme = darkColorScheme(
        primary = Palette.Accent,
        background = Palette.Background,
        surface = Palette.Card,
        onBackground = Palette.Text,
        onSurface = Palette.Text,
        error = Palette.Alert,
    )
    MaterialTheme(colorScheme = scheme, content = content)
}
