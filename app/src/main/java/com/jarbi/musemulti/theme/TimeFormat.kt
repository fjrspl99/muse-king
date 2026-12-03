package com.jarbi.musemulti.theme

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Indonesian locale used for every user-visible date. */
val ID_LOCALE: Locale = Locale("id", "ID")

/**
 * Relative time as in the mockup: "1m" (1 minute), "48d" (48 days).
 * Seconds collapse to "Baru saja".
 */
fun relativeShort(millis: Long?, now: Long = System.currentTimeMillis()): String {
    if (millis == null) return "—"
    val diff = now - millis
    if (diff < 60_000L) return "baru saja"
    val minutes = diff / 60_000L
    if (minutes < 60) return "${minutes}m"
    val hours = minutes / 60
    if (hours < 24) return "${hours}j"
    val days = hours / 24
    if (days < 30) return "${days}h"
    val months = days / 30
    if (months < 12) return "${months}bln"
    return "${months / 12}thn"
}

/** "02 Des, 03:53" — the mockup's last-opened format. */
fun formatOpenedAt(millis: Long?): String {
    if (millis == null) return "Belum pernah dibuka"
    val fmt = SimpleDateFormat("dd MMM, HH:mm", ID_LOCALE)
    return fmt.format(Date(millis))
}

/** "Dibuka 02 Des, 03:53" for card subtitles. */
fun formatOpenedLine(millis: Long?): String =
    if (millis == null) "Belum pernah dibuka" else "Dibuka ${formatOpenedAt(millis)}"

/** Live clock in the header pill: "09:35:21". */
fun formatClock(now: Long = System.currentTimeMillis()): String {
    val fmt = SimpleDateFormat("HH:mm:ss", ID_LOCALE)
    return fmt.format(Date(now))
}
