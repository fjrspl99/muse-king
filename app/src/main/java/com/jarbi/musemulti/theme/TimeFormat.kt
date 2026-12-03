package com.jarbi.musemulti.theme

import android.content.Context
import com.jarbi.musemulti.R
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Relative time as in the mockup: "1m" (1 minute), "48d" (48 days).
 * Seconds collapse to "just now". Units follow the app language —
 * Locale.getDefault() IS the app language here, because
 * LocaleHelper.wrap() calls Locale.setDefault() for every Activity.
 * Minutes are "m" in every language.
 */
fun relativeShort(millis: Long?, now: Long = System.currentTimeMillis()): String {
    if (millis == null) return "—"
    val units = relativeUnits(Locale.getDefault().language)
    val diff = now - millis
    if (diff < 60_000L) return units.justNow
    val minutes = diff / 60_000L
    if (minutes < 60) return "${minutes}m"
    val hours = minutes / 60
    if (hours < 24) return "${hours}${units.hour}"
    val days = hours / 24
    if (days < 30) return "${days}${units.day}"
    val months = days / 30
    if (months < 12) return "${months}${units.month}"
    return "${months / 12}${units.year}"
}

private data class RelativeUnits(
    val justNow: String,
    val hour: String,
    val day: String,
    val month: String,
    val year: String,
)

/** Compact relative-time units per app language ("in" covers "id" too). */
private fun relativeUnits(language: String): RelativeUnits = when (language) {
    "in", "id" -> RelativeUnits("baru saja", "j", "h", "bln", "thn")
    "en" -> RelativeUnits("just now", "h", "d", "mo", "y")
    "zh" -> RelativeUnits("刚刚", "小时", "天", "个月", "年")
    "ja" -> RelativeUnits("たった今", "時間", "日", "か月", "年")
    else -> RelativeUnits("just now", "h", "d", "mo", "y")
}

/**
 * "02 Des, 03:53" — the mockup's last-opened format. The month
 * abbreviation follows the app language (Locale.getDefault() is set
 * by LocaleHelper.wrap()): ID "02 Des", EN "02 Dec", ZH/JA "02 12月".
 * Null never reaches here from the UI (callers guard it) — "—" is
 * just a safe fallback, same as relativeShort.
 */
fun formatOpenedAt(millis: Long?): String {
    if (millis == null) return "—"
    val fmt = SimpleDateFormat("dd MMM, HH:mm", Locale.getDefault())
    return fmt.format(Date(millis))
}

/** "Dibuka 02 Des, 03:53" for card subtitles — words from resources. */
fun formatOpenedLine(context: Context, millis: Long?): String =
    if (millis == null) context.getString(R.string.last_opened_never)
    else context.getString(R.string.opened_line, formatOpenedAt(millis))

/** Live clock in the header pill: "09:35:21" (digits only). */
fun formatClock(now: Long = System.currentTimeMillis()): String {
    val fmt = SimpleDateFormat("HH:mm:ss", Locale.getDefault())
    return fmt.format(Date(now))
}
