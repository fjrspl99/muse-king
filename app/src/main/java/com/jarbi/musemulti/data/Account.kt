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
 * - [remainingTokens] / [totalTokens]: best-effort absolute token
 *   counts read from the in-app usage panel (0.1.8: the user wants
 *   real amounts like "1B/10B" or "200M", never a percent). Null means
 *   "unknown" — the UI shows "—", never a guessed number.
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
    /** Tokens left on this account's plan, as an absolute count. */
    val remainingTokens: Long?,
    /** Plan's total token allowance, when the panel shows it. */
    val totalTokens: Long?,
    /**
     * Last token-stats diagnostic from the session's JS (0.1.10):
     * short codes like "L1:404 L2:noid L3:- L4:-" saying which
     * detection layer failed. Only shown while the counts are
     * unknown, so the user can report what actually happened.
     * Null = no diagnostic recorded yet.
     */
    val tokenDebug: String? = null,
    /**
     * Fresh server-action id for the token stats (0.1.12): captured
     * from the app's OWN fetchSubscriptionAction call (see
     * SessionActivity.shouldInterceptRequest) and persisted, so the
     * stats's POST uses a valid id even after Muse redeploys and the
     * built-in default goes stale (HTTP 409). Null = not captured
     * yet, the stats uses the built-in default.
     */
    val tokenActionId: String? = null,
    /**
     * Free tokens left from inviting friends (referral balance), as
     * read from the in-app usage panel. Null means "unknown" — the UI
     * shows nothing for it, never a guessed number.
     */
    val freeTokens: Long?,
    /**
     * Total referral-token allowance the free balance is drawn from
     * (topupTotal, 0.1.12). Needed to draw the Bonus bar's used vs
     * available proportion. Null = unknown, the bar shows full.
     */
    val freeTotalTokens: Long? = null,
    /**
     * Additional (topup) tokens, the Usage page's label string
     * (0.1.16, reference-repo method): e.g. "26B tokens left" —
     * the same string muse.ai shows, so the card matches it by
     * construction instead of trusting the raw topupBalance
     * number (which showed 1.1B while Usage showed 26B).
     * Null = unknown, the card falls back to the raw balance.
     */
    val freeLabel: String? = null,
    /**
     * Additional tokens used percent (0.1.16, reference-repo
     * method): round((topupTotal - topupBalance) / topupTotal *
     * 100). The card shows "14% · 26B", the way the reference
     * app does ("Extra 3% · 29B tokens left"). Null = unknown.
     */
    val freeUsedPercent: Int? = null,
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
    /**
     * Display position on the dashboard (0.1.6, drag-to-reorder).
     * The dashboard sorts by this, not by [slot], so the user can
     * arrange cards freely. Old files have no "order" key — they
     * read back as [slot], which keeps the old slot order.
     */
    val order: Int = 0,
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
