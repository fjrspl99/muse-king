package com.jarbi.musemulti.theme

import androidx.compose.ui.graphics.Color

/**
 * Palette — biru soft (user 4 Des 02:01 WIB): semua warna hijau diganti
 * biru yang lebih soft, mirip hijau sebelumnya. Bubble hero jadi putih,
 * tombol reload tetap hitam.
 * All neutrals come from these values so light and dark themes stay in
 * the same family.
 */
object MuseColors {
    // Backgrounds
    val Cream = Color(0xFFF7F3E8) // app background
    val CreamCard = Color(0xFFFFFBF2) // slightly lighter cream (LIVE pill)
    val CardWhite = Color(0xFFFFFFFF)
    val SurfaceMuted = Color(0xFFEFE9D8)

    // Brand — soft blue (was deep teal #14685A)
    val Blue = Color(0xFF3A7CA5) // hero card, primary buttons
    val BlueDark = Color(0xFF2C6288) // darker blue
    val BlueDeep = Color(0xFF123A52) // deep blue
    val Gold = Color(0xFFF2C230) // accent, badges, "+ Tambah"
    val GoldSoft = Color(0xFFFBF0C8) // LIVE pill background
    val Pink = Color(0xFFF2A0B5) // avatar tint (hero bubble is now white)
    val PinkDeep = Color(0xFFC25E7A)

    // Dark bars (filter bar, bottom nav)
    val Ink = Color(0xFF11181A)
    val InkSoft = Color(0xFF2A2E33) // unselected count badge on dark

    // Text
    val TextDark = Color(0xFF1A1E1D)
    val TextMuted = Color(0xFF6E7268)
    val TextOnBlue = Color(0xFFFFFFFF)
    val TextOnBlueDim = Color(0xFFC6DCEC)

    // Pills
    val PillBlueBg = Color(0xFFDCEBF5)
    val PillBlueText = Color(0xFF3A7CA5)
    val PillLavenderBg = Color(0xFFE9E6F7)
    val PillLavenderText = Color(0xFF4A4580)
    val PillGreyBg = Color(0xFFECEAE2)
    val PillGreyText = Color(0xFF6E7268)

    // Avatar tints (see data.AccountTints for the pairs)
    val AvatarBlueBg = Color(0xFFDCEBF5)
    val AvatarPinkBg = Color(0xFFFBE3E8)
    val AvatarGoldBg = Color(0xFFFBF0D3)
    val AvatarLavenderBg = Color(0xFFE9E6F7)
    val AvatarSkyBg = Color(0xFFE4EFF7)

    // Dark theme
    val DarkBg = Color(0xFF0D1B26)
    val DarkSurface = Color(0xFF132434)
    val DarkSurfaceHigh = Color(0xFF1B3042)
    val DarkBlue = Color(0xFF4A8BB5)

    // Dark theme text (0.1.6): warm white + muted blue-grey so text
    // stays readable on the dark surfaces above.
    val DarkText = Color(0xFFF2EFE6)
    val DarkMuted = Color(0xFFA8B8C4)
    val DarkOutline = Color(0xFF3A4A58)
    val DarkDanger = Color(0xFFF2A0B5) // delete/destructive text on dark
}
