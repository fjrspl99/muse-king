package com.jarbi.musemulti.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import com.jarbi.musemulti.R

/**
 * Graen Metal — the King Jarbi wordmark font (Nirmana Visual, 1001fonts).
 * FREE for personal use / demo version; the full version is commercial
 * (nirmanavisual.com). This app is for personal use, so the free licence
 * covers it. Used only for the "KingJarbi" word in the hero subtitle and
 * the brand line in the empty state — never for body text.
 */
val GraenMetal: FontFamily = FontFamily(
    Font(R.font.graen_metal_regular, FontWeight.Normal),
)

private val LightScheme = lightColorScheme(
    primary = MuseColors.Teal,
    onPrimary = MuseColors.TextOnTeal,
    primaryContainer = MuseColors.PillGreenBg,
    onPrimaryContainer = MuseColors.PillGreenText,
    secondary = MuseColors.Gold,
    onSecondary = MuseColors.TextDark,
    background = MuseColors.Cream,
    onBackground = MuseColors.TextDark,
    surface = MuseColors.CardWhite,
    onSurface = MuseColors.TextDark,
    surfaceVariant = MuseColors.SurfaceMuted,
    onSurfaceVariant = MuseColors.TextMuted,
    outline = MuseColors.SurfaceMuted,
    error = MuseColors.PinkDeep,
)

private val DarkScheme = darkColorScheme(
    primary = MuseColors.DarkTeal,
    onPrimary = MuseColors.TextOnTeal,
    primaryContainer = MuseColors.TealDark,
    onPrimaryContainer = MuseColors.TextOnTealDim,
    secondary = MuseColors.Gold,
    onSecondary = MuseColors.TextDark,
    background = MuseColors.DarkBg,
    onBackground = MuseColors.Cream,
    surface = MuseColors.DarkSurface,
    onSurface = MuseColors.Cream,
    surfaceVariant = MuseColors.DarkSurfaceHigh,
    onSurfaceVariant = MuseColors.TextOnTealDim,
    outline = MuseColors.DarkSurfaceHigh,
    error = MuseColors.Pink,
)

/**
 * App theme: fixed mockup palette (no dynamic colour — the cream/teal/
 * gold identity is the point). Dark mode follows the system with a dark
 * teal variant of the same palette.
 */
@Composable
fun MuseMultiTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkScheme else LightScheme,
        content = content,
    )
}
