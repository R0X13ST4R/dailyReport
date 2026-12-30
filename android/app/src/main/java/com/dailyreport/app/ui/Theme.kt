package com.dailyreport.app.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.material3.darkColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.dailyreport.app.R

/**
 * The app's one typeface: TeX Gyre Adventor, a free (GUST Font License) geometric sans in the
 * same family of shapes as Century Gothic. It ships inside the app, so no system font is used.
 * Only regular and bold files exist: Compose maps lighter weights to regular and SemiBold to bold.
 */
val AppFont = FontFamily(
    Font(R.font.adventor_regular, FontWeight.Normal),
    Font(R.font.adventor_bold, FontWeight.Bold),
)

/** The colours of the app: pure black (OLED) everywhere, with no panels behind anything. */
object Palette {
    val Background = Color(0xFF000000)

    /** Only for thin lines and the unfilled part of bars and dials, never behind content. */
    val Track = Color(0xFF1E1E24)
    val Text = Color(0xFFF2F2F5)
    val Muted = Color(0xFF8B8B96)
    val Warm = Color(0xFFFF9F5A)
    val Cool = Color(0xFF5AB4FF)
    val Calm = Color(0xFF5EE0A0)
    val Alert = Color(0xFFFF5A5F)
    val Rain = Color(0xFF5AB4FF)

    /** The line between rows, and the stronger outline around a button that has no fill. */
    val Hairline = Color.White.copy(alpha = 0.10f)
    val Outline = Color.White.copy(alpha = 0.24f)

    /** The accent of the tab on screen. Widgets use TabAccents.Widget instead. */
    val Accent: Color get() = TabAccents.current

    fun enso(status: String): Color = when (status) {
        "El Nino" -> Warm
        "La Nina" -> Cool
        else -> Calm
    }
}

/** Each tab has its own accent colour. */
object TabAccents {
    /** Today and News share one red (user's choice). */
    val Today = Color(0xFFFF6B5E)
    val Weather = Color(0xFF4FC3F7)
    val News = Today
    val Space = Color(0xFFA78BFA)
    val Water = Color(0xFF2DD4BF)
    /** The widgets' own red. It is separate, so changing a tab's colour leaves the widgets alone. */
    val Widget = Color(0xFFFF7A6B)
    /** In tab order. */
    val all = listOf(Today, Water, Weather, Space, News)

    /** Follows the tab the pager is on; read by Palette.Accent. */
    var current by mutableStateOf(Today)
}

/** The accent of the page being drawn, so a page keeps its own colour while it slides in. */
val LocalAccent = compositionLocalOf { TabAccents.Today }

@Composable
fun DailyReportTheme(content: @Composable () -> Unit) {
    val scheme = darkColorScheme(
        primary = TabAccents.Today,
        background = Palette.Background,
        surface = Palette.Background,
        // The pull-to-refresh spinner sits on this one.
        surfaceContainerHigh = Palette.Background,
        onBackground = Palette.Text,
        onSurface = Palette.Text,
        error = Palette.Alert,
    )
    // Every text style uses the app's font, with line spacing tied to the size of the text and no
    // extra letter spacing or font padding.
    fun TextStyle.styled() = copy(
        fontFamily = AppFont,
        lineHeight = 1.3.em,
        letterSpacing = 0.sp,
        platformStyle = PlatformTextStyle(includeFontPadding = false),
    )
    val base = Typography()
    val typography = Typography(
        displayLarge = base.displayLarge.styled(),
        displayMedium = base.displayMedium.styled(),
        displaySmall = base.displaySmall.styled(),
        headlineLarge = base.headlineLarge.styled(),
        headlineMedium = base.headlineMedium.styled(),
        headlineSmall = base.headlineSmall.styled(),
        titleLarge = base.titleLarge.styled(),
        titleMedium = base.titleMedium.styled(),
        titleSmall = base.titleSmall.styled(),
        bodyLarge = base.bodyLarge.styled(),
        bodyMedium = base.bodyMedium.styled(),
        bodySmall = base.bodySmall.styled(),
        labelLarge = base.labelLarge.styled(),
        labelMedium = base.labelMedium.styled(),
        labelSmall = base.labelSmall.styled(),
    )
    MaterialTheme(colorScheme = scheme, typography = typography, content = content)
}
