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
 * Fauna Pro Demo — the "KingJarbi" wordmark font (1001fonts).
 * FREE for commercial use. Replaces Graen Metal (Nirmana Visual,
 * demo/personal-use only) per user 4 Des 02:41 WIB — the Graen Metal
 * file was the one licence problem blocking a public repo: it was
 * bundled in the app (res/font/) and used for the "KingJarbi" word.
 * Fauna Pro is also the font of the "— KING —" subheading in the
 * launcher icon, so the subtitle now matches the icon. Used only
 * for the "KingJarbi" word in the hero subtitle — never for body text.
 */
val FaunaPro: FontFamily = FontFamily(
    Font(R.font.fauna_pro_demo_regular, FontWeight.Normal),
)

private val LightScheme = lightColorScheme(
    primary = MuseColors.Blue,
    onPrimary = MuseColors.TextOnBlue,
    primaryContainer = MuseColors.PillBlueBg,
    onPrimaryContainer = MuseColors.PillBlueText,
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
    primary = MuseColors.DarkBlue,
    onPrimary = MuseColors.TextOnBlue,
    primaryContainer = MuseColors.BlueDark,
    onPrimaryContainer = MuseColors.TextOnBlueDim,
    secondary = MuseColors.Gold,
    onSecondary = MuseColors.TextDark,
    background = MuseColors.DarkBg,
    onBackground = MuseColors.Cream,
    surface = MuseColors.DarkSurface,
    onSurface = MuseColors.Cream,
    surfaceVariant = MuseColors.DarkSurfaceHigh,
    onSurfaceVariant = MuseColors.TextOnBlueDim,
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
