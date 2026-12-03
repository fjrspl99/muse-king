package com.jarbi.musemulti.data

/**
 * One account slot. All fields are plain data so the whole list can be
 * serialised to a single JSON file (see AccountStore) that every process
 * (dashboard + each `:acc_XX` session) reads and writes.
 *
 * - [hasCookie]: a session cookie for muse.ai exists in this slot's
 *   WebView cookie store (checked by the session activity, never by
 *   injected JS).
 * - [isOpen]: the slot's session activity is currently open. Best-effort:
 *   it is set on activity create/destroy and can go stale if a process
 *   is killed; the Sesi tab treats it as a hint, not ground truth.
 * - [tokenPercent]: best-effort usage % read from the in-app usage panel.
 *   Null means "unknown" — the UI shows "—", never a guessed number.
 * - [unread]: replies finished while this session was in the background.
 */
data class Account(
    val slot: Int,
    val name: String,
    val tint: Int,
    val createdAt: Long,
    val lastOpenedAt: Long?,
    val openCount: Int,
    val hasCookie: Boolean,
    val isOpen: Boolean,
    val muted: Boolean,
    val unread: Int,
    val tokenPercent: Int?,
    /** Last heartbeat from the slot's session activity (epoch ms). */
    val lastSeenAt: Long?,
    /**
     * File name of the account's custom avatar inside files/avatars/
     * (e.g. "acc_03.jpg"). Null = no custom photo, show initials.
     * The file is a downscaled copy owned by the app, never a raw
     * gallery URI (gallery URI grants expire and do not survive
     * across processes).
     */
    val avatarPath: String? = null,
) {
    /** Two-letter initials from the name ("Muse 1" -> "M1"). */
    val initials: String
        get() {
            val parts = name.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
            return when {
                parts.isEmpty() -> "?"
                parts.size == 1 -> parts[0].take(2).uppercase()
                else -> {
                    val first = parts[0].first()
                    val second = parts.getOrNull(1)?.firstOrNull()
                        ?: parts[0].getOrNull(1)
                        ?: ' '
                    "$first$second".uppercase().trim()
                }
            }
        }

    /** "Baru" in the filter bar = never opened. */
    val isNew: Boolean get() = openCount == 0

    /** A session counts as active when a login cookie is stored. */
    val isActive: Boolean get() = hasCookie

    /**
     * Whether the session process is (very likely) alive right now.
     * The session activity sends a heartbeat every 30 s; a stale
     * heartbeat means the process died without a clean onDestroy.
     */
    fun isOpenNow(now: Long = System.currentTimeMillis()): Boolean =
        lastSeenAt != null && now - lastSeenAt < 90_000L
}
