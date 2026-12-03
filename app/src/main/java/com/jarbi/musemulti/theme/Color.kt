package com.jarbi.musemulti.theme

import androidx.compose.ui.graphics.Color

/**
 * Palette sampled from the user's mockup (krem / teal tua / emas / pink).
 * All neutrals come from these values so light and dark themes stay in
 * the same family.
 */
object MuseColors {
    // Backgrounds
    val Cream = Color(0xFFF7F3E8) // app background
    val CreamCard = Color(0xFFFFFBF2) // slightly lighter cream (LIVE pill)
    val CardWhite = Color(0xFFFFFFFF)
    val SurfaceMuted = Color(0xFFEFE9D8)

    // Brand
    val Teal = Color(0xFF14685A) // hero card, primary buttons
    val TealDark = Color(0xFF0E4B43) // logo tile teal (v6 artwork)
    val TealDeep = Color(0xFF01373C) // launcher background (KJ artwork)
    val Gold = Color(0xFFF2C230) // accent, badges, "+ Tambah"
    val GoldSoft = Color(0xFFFBF0C8) // LIVE pill background
    val Pink = Color(0xFFF2A0B5) // semicircle, avatar tint
    val PinkDeep = Color(0xFFC25E7A)

    // Dark bars (filter bar, bottom nav)
    val Ink = Color(0xFF11181A)
    val InkSoft = Color(0xFF2A2E33) // unselected count badge on dark

    // Text
    val TextDark = Color(0xFF1A1E1D)
    val TextMuted = Color(0xFF6E7268)
    val TextOnTeal = Color(0xFFFFFFFF)
    val TextOnTealDim = Color(0xFFBFE3D8)

    // Pills
    val PillGreenBg = Color(0xFFD9EEE6)
    val PillGreenText = Color(0xFF14685A)
    val PillLavenderBg = Color(0xFFE9E6F7)
    val PillLavenderText = Color(0xFF4A4580)
    val PillGreyBg = Color(0xFFECEAE2)
    val PillGreyText = Color(0xFF6E7268)

    // Avatar tints (see data.AccountTints for the pairs)
    val AvatarTealBg = Color(0xFFD8EDE8)
    val AvatarPinkBg = Color(0xFFFBE3E8)
    val AvatarGoldBg = Color(0xFFFBF0D3)
    val AvatarLavenderBg = Color(0xFFE9E6F7)
    val AvatarMintBg = Color(0xFFDFF0E9)

    // Dark theme
    val DarkBg = Color(0xFF0F1B18)
    val DarkSurface = Color(0xFF16261F)
    val DarkSurfaceHigh = Color(0xFF1E322A)
    val DarkTeal = Color(0xFF2E8B78)
}
