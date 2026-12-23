package com.example.oculus.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val OculusColors = lightColorScheme(
    primary = Base,
    onPrimary = Color.White,
    primaryContainer = Lighter,
    onPrimaryContainer = Emphasis,
    secondary = Darker,
    onSecondary = Color.White,
    background = Background,
    onBackground = Emphasis,
    surface = Background,
    onSurface = Emphasis,
    surfaceVariant = Lighter,
    onSurfaceVariant = TextSoft
)

@Composable
fun OculusTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = OculusColors, typography = OculusTypography, content = content)
}
