package com.dailyreport.app.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/** One complete set of colours for the app. */
class Look(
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

/** The app's colours, kept in one place. */
object Looks {
    val Classic = Look(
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

    val current: Look = Classic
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
    // Material's default gives every line of text the spacing meant for 16 sp body text, which
    // leaves small print with gaping lines and large numbers cramped. This ties line spacing to
    // the size of the text and removes the extra letter spacing and font padding.
    val base = Typography()
    val typography = base.copy(
        bodyLarge = base.bodyLarge.copy(
            lineHeight = 1.3.em,
            letterSpacing = 0.sp,
            platformStyle = PlatformTextStyle(includeFontPadding = false),
        ),
    )
    MaterialTheme(colorScheme = scheme, typography = typography, content = content)
}
