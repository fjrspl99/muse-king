package com.jarbi.musemulti.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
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
    // Dialogs and dropdown menus use the surface containers — keep
    // them card-white so the popups stay white, as the user approved.
    surfaceContainerLowest = MuseColors.CardWhite,
    surfaceContainerLow = MuseColors.CardWhite,
    surfaceContainer = MuseColors.CardWhite,
    surfaceContainerHigh = MuseColors.CardWhite,
    surfaceContainerHighest = MuseColors.SurfaceMuted,
    outline = MuseColors.SurfaceMuted,
    error = MuseColors.PinkDeep,
)

private val DarkScheme = darkColorScheme(
    // Lighter blue primary: the light primary (#3A7CA5) is too dark
    // for text/icons on a dark background.
    primary = MuseColors.DarkBlue,
    onPrimary = Color.White,
    primaryContainer = MuseColors.DarkSurfaceHigh,
    onPrimaryContainer = Color(0xFF8FC3E8),
    secondary = MuseColors.Gold,
    onSecondary = MuseColors.TextDark,
    background = MuseColors.DarkBg,
    onBackground = MuseColors.DarkText,
    surface = MuseColors.DarkSurface,
    onSurface = MuseColors.DarkText,
    surfaceVariant = MuseColors.DarkSurfaceHigh,
    onSurfaceVariant = MuseColors.DarkMuted,
    surfaceContainerLowest = Color(0xFF0A141D),
    surfaceContainerLow = MuseColors.DarkBg,
    surfaceContainer = MuseColors.DarkSurface,
    surfaceContainerHigh = MuseColors.DarkSurfaceHigh,
    surfaceContainerHighest = Color(0xFF24405A),
    outline = MuseColors.DarkOutline,
    outlineVariant = Color(0xFF24333F),
    error = MuseColors.Pink,
    onError = MuseColors.TextDark,
)

/**
 * Theme-aware palette for the colours the app hardcodes outside the
 * Material 3 scheme (cream background, white cards, dark text in
 * light mode). Brand colours that work in both modes (gold, blue,
 * the hero gradient, the dark filter/nav bars, the pastel pills and
 * avatar tints) are NOT in here — they stay in MuseColors and are
 * used directly.
 */
data class MusePalette(
    val background: Color,
    val card: Color,
    val cardStrip: Color,
    val text: Color,
    val muted: Color,
    val outline: Color,
    val danger: Color,
    /**
     * LIVE pill (header clock): light = the original cream-gold pill
     * with dark text; dark = a dark surface with light text, so the
     * clock stays readable in both modes (0.1.6 QC, user 4 Des
     * 12:17 WIB: dark mode had white text on the cream pill).
     */
    val livePillBg: Color,
    val livePillDot: Color,
    /**
     * Token stats bars (0.1.12, user 9 Des 19:07 WIB: "warna yang
     * cocok + ikut sama mode light + dark"): the filled part is
     * what's still available, the track is what's used. Light =
     * brand blue on a muted surface; dark = lighter blue on a dark
     * outline, so both stay visible on the card strip.
     */
    val statsFill: Color,
    val statsTrack: Color,
    /**
     * Extra token line text (0.1.19, user 9 Des 21:03 WIB:
     * "biru kalo mode light, putih kalo mode dark"): the
     * "Extra 14% · 26B" text is blue in light mode and white in
     * dark mode. (The bar keeps statsFill in both modes.)
     */
    val extraText: Color,
)

private val LightPalette = MusePalette(
    background = MuseColors.Cream,
    card = MuseColors.CardWhite,
    cardStrip = MuseColors.Cream,
    text = MuseColors.TextDark,
    muted = MuseColors.TextMuted,
    outline = MuseColors.SurfaceMuted,
    danger = MuseColors.PinkDeep,
    livePillBg = MuseColors.GoldSoft,
    livePillDot = MuseColors.Blue,
    statsFill = MuseColors.Blue,
    statsTrack = MuseColors.SurfaceMuted,
    extraText = MuseColors.Blue,
)

private val DarkPalette = MusePalette(
    background = MuseColors.DarkBg,
    card = MuseColors.DarkSurface,
    cardStrip = MuseColors.DarkSurfaceHigh,
    text = MuseColors.DarkText,
    muted = MuseColors.DarkMuted,
    outline = MuseColors.DarkOutline,
    danger = MuseColors.DarkDanger,
    livePillBg = MuseColors.DarkSurfaceHigh,
    livePillDot = MuseColors.DarkBlue,
    statsFill = MuseColors.DarkBlue,
    statsTrack = MuseColors.DarkOutline,
    // 0.1.22 (user 9 Des 21:43 WIB: "mode malam jangan terlalu
    // putih, gunakan warna soft kayak contoh tulisan diagnosa
    // itu"): pure white in dark mode was too harsh. The stats
    // label + line now use the same soft blue-gray as the
    // diagnostic text (palette.muted / DarkMuted 0xFFA8B8C4).
    // Light mode keeps the blue (user 9 Des 21:03 WIB).
    extraText = MuseColors.DarkMuted,
)

val LocalMusePalette = staticCompositionLocalOf { LightPalette }

/**
 * App theme: fixed mockup palette (no dynamic colour — the cream/teal/
 * gold identity is the point), in a light and a dark variant.
 *
 * History: the theme used to follow the system dark mode while the
 * whole UI hardcoded light colours, so on a phone in dark mode the
 * Material 3 AlertDialogs rendered a dark surface with dark text —
 * unreadable (user 4 Des 11:59 WIB, 0.1.6 QC). That was patched by
 * forcing LIGHT-ONLY (4 Des 12:04 WIB). The user then asked for a
 * real dark mode instead (4 Des 12:05 WIB), so the light-only patch
 * is reversed here: both schemes are real, every hardcoded colour
 * resolves through [LocalMusePalette], and the hero card carries a
 * light/dark switch (see ThemeModeStore).
 */
@Composable
fun MuseMultiTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) DarkScheme else LightScheme
    val palette = if (darkTheme) DarkPalette else LightPalette
    CompositionLocalProvider(LocalMusePalette provides palette) {
        MaterialTheme(
            colorScheme = colorScheme,
            content = content,
        )
    }
}
