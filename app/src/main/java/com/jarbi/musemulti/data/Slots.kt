package com.jarbi.musemulti.data

import android.app.Application
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import com.jarbi.musemulti.session.Session01Activity
import com.jarbi.musemulti.session.Session02Activity
import com.jarbi.musemulti.session.Session03Activity
import com.jarbi.musemulti.session.Session04Activity
import com.jarbi.musemulti.session.Session05Activity
import com.jarbi.musemulti.session.Session06Activity
import com.jarbi.musemulti.session.Session07Activity
import com.jarbi.musemulti.session.Session08Activity
import com.jarbi.musemulti.session.Session09Activity
import com.jarbi.musemulti.session.Session10Activity

/**
 * Registry for the 10 account slots. One slot = one process
 * (`:acc_01` … `:acc_10`) = one WebView data directory = one session
 * activity class. The mapping is fixed so the manifest, the store and
 * the UI can never disagree about which slot is which.
 */
object Slots {
    const val MAX_SLOTS = 10

    /** "acc_01" … "acc_10" — also the WebView data-directory suffix. */
    fun processSuffix(slot: Int): String = "acc_%02d".format(slot)

    /** Slot number for a process name, or null for the main process. */
    fun slotFromProcessName(processName: String): Int? {
        val suffix = processName.substringAfter(":", missingDelimiterValue = "")
        if (!suffix.startsWith("acc_")) return null
        return suffix.removePrefix("acc_").toIntOrNull()
            ?.takeIf { it in 1..MAX_SLOTS }
    }

    /** The session activity class for a slot. */
    fun activityClass(slot: Int): Class<*> = when (slot) {
        1 -> Session01Activity::class.java
        2 -> Session02Activity::class.java
        3 -> Session03Activity::class.java
        4 -> Session04Activity::class.java
        5 -> Session05Activity::class.java
        6 -> Session06Activity::class.java
        7 -> Session07Activity::class.java
        8 -> Session08Activity::class.java
        9 -> Session09Activity::class.java
        10 -> Session10Activity::class.java
        else -> throw IllegalArgumentException("slot out of range: $slot")
    }

    /** Intent that opens a slot's session. */
    fun openIntent(context: Context, slot: Int): Intent =
        Intent(context, activityClass(slot)).apply {
            putExtra(SessionActivityExtras.EXTRA_SLOT, slot)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

    /** Broadcast action that asks a running session to finish itself. */
    const val ACTION_CLOSE_SESSION = "com.jarbi.musemulti.CLOSE_SESSION"

    /**
     * Signature permission guarding the close-session broadcast
     * (0.1.5, LOW-3). Only this app (same signing key) may send it,
     * so no other app can force-close a session. Declared in the
     * manifest with protectionLevel="signature".
     */
    const val PERMISSION_CLOSE_SESSION = "com.jarbi.musemulti.permission.CLOSE_SESSION"

    /** Broadcast a close request for one slot. */
    fun closeIntent(context: Context, slot: Int): Intent =
        Intent(ACTION_CLOSE_SESSION).apply {
            `package` = context.packageName
            putExtra(SessionActivityExtras.EXTRA_SLOT, slot)
        }

    /**
     * Broadcast action that asks a running session to re-run the
     * token stats now (0.1.10, user 9 Des 18:35 WIB: "Refresh token"
     * in the card's ⋮ menu). Same signature-permission guard as the
     * close broadcast; a spoofed refresh would only re-read the
     * usage numbers, but there is no reason to leave it open.
     */
    const val ACTION_REFRESH_TOKENS = "com.jarbi.musemulti.REFRESH_TOKENS"
    const val PERMISSION_REFRESH_TOKENS = "com.jarbi.musemulti.permission.REFRESH_TOKENS"

    /** Broadcast a token-refresh request for one slot. */
    fun refreshIntent(context: Context, slot: Int): Intent =
        Intent(ACTION_REFRESH_TOKENS).apply {
            `package` = context.packageName
            putExtra(SessionActivityExtras.EXTRA_SLOT, slot)
        }
}

/** Intent-extra keys shared by the dashboard and the session activities. */
object SessionActivityExtras {
    const val EXTRA_SLOT = "slot"
    const val EXTRA_ACCOUNT_NAME = "account_name"
    /**
     * Open the session and re-run the token stats once the page is
     * loaded (0.1.10, "Refresh token" menu item on a closed session).
     */
    const val EXTRA_REFRESH_TOKENS = "refresh_tokens"
}

/** Avatar tint cycle (background / foreground pairs). */
object AccountTints {
    data class Tint(val background: Long, val foreground: Long)

    val TINTS = listOf(
        Tint(0xFFDCEBF5, 0xFF3A7CA5), // blue
        Tint(0xFFFBE3E8, 0xFFC25E7A), // pink
        Tint(0xFFFBF0D3, 0xFF8A6D1B), // gold
        Tint(0xFFE9E6F7, 0xFF4A4580), // lavender
        Tint(0xFFE4EFF7, 0xFF2C6288), // sky
    )
    const val COUNT = 5
}
