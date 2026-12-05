package com.dailyreport.app.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

object Palette {
    val Background = Color(0xFF0B0E13)
    val Card = Color(0xFF151A22)
    val CardRaised = Color(0xFF1D242E)
    val Text = Color(0xFFE8ECF1)
    val Muted = Color(0xFF8C97A6)
    val Accent = Color(0xFF5CC8FF)
    val Warm = Color(0xFFFF8A4C)
    val Cool = Color(0xFF4CA6FF)
    val Calm = Color(0xFF7BD389)
    val Alert = Color(0xFFFF5D5D)
    val Rain = Color(0xFF4CA6FF)

    fun enso(status: String): Color = when (status) {
        "El Nino" -> Warm
        "La Nina" -> Cool
        else -> Calm
    }
}

private val Scheme = darkColorScheme(
    primary = Palette.Accent,
    background = Palette.Background,
    surface = Palette.Card,
    onBackground = Palette.Text,
    onSurface = Palette.Text,
    error = Palette.Alert,
)

@Composable
fun DailyReportTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = Scheme, content = content)
}
