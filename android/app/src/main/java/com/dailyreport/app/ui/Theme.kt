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

/** The colours of the app: pure black (OLED) with faint glass panels. */
object Palette {
    val Background = Color(0xFF000000)
    val Card = Color(0xFF0D0D10)
    val CardRaised = Color(0xFF18181D)
    val Text = Color(0xFFF2F2F5)
    val Muted = Color(0xFF8B8B96)
    val Warm = Color(0xFFFF9F5A)
    val Cool = Color(0xFF5AB4FF)
    val Calm = Color(0xFF5EE0A0)
    val Alert = Color(0xFFFF5A5F)
    val Rain = Color(0xFF5AB4FF)

    /** Faint white used for glass fills and edges. */
    val GlassFill = Color.White.copy(alpha = 0.045f)
    val GlassEdge = Color.White.copy(alpha = 0.10f)

    /** The accent of the tab on screen. Widgets, which have no tab, get Today's. */
    val Accent: Color get() = TabAccents.current

    fun enso(status: String): Color = when (status) {
        "El Nino" -> Warm
        "La Nina" -> Cool
        else -> Calm
    }
}

/** Each tab has its own accent colour. */
object TabAccents {
    val Today = Color(0xFFFF7A6B)
    val Weather = Color(0xFF4FC3F7)
    val News = Color(0xFFFFB547)
    val Space = Color(0xFFA78BFA)
    val Water = Color(0xFF2DD4BF)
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
        surface = Palette.Card,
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
