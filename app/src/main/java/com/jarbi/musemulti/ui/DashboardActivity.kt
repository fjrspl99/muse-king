@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package com.jarbi.musemulti.ui

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.lifecycle.lifecycleScope
import com.jarbi.musemulti.BuildConfig
import com.jarbi.musemulti.R
import com.jarbi.musemulti.data.Account
import com.jarbi.musemulti.data.AccountStore
import com.jarbi.musemulti.data.SessionActivityExtras
import com.jarbi.musemulti.data.Slots
import com.jarbi.musemulti.i18n.LocaleHelper
import com.jarbi.musemulti.notify.Notifier
import com.jarbi.musemulti.theme.FaunaPro
import com.jarbi.musemulti.theme.LocalMusePalette
import com.jarbi.musemulti.theme.MuseColors
import com.jarbi.musemulti.theme.MuseMultiTheme
import com.jarbi.musemulti.theme.ThemeMode
import com.jarbi.musemulti.theme.ThemeModeStore
import com.jarbi.musemulti.theme.isDark
import com.jarbi.musemulti.theme.formatClock
import com.jarbi.musemulti.theme.formatOpenedAt
import com.jarbi.musemulti.theme.formatOpenedLine
import com.jarbi.musemulti.theme.relativeShort
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

// 0.1.4 (user 4 Des 03:47 WIB): Monitor diganti Pengaturan, Sesi
// pindah ke tengah — Akun / Sesi / Pengaturan.
private enum class Tab { ACCOUNTS, SESSIONS, SETTINGS }
private enum class Filter { ALL, ACTIVE, NEW }

/**
 * Formats an absolute token count the way the user asked (0.1.8):
 * 1_000_000_000 -> "1B", 10_000_000_000 -> "10B", 200_000_000 ->
 * "200M", 1_500 -> "1.5K". Whole values never show ".0".
 */
private fun formatTokenCount(n: Long): String {
    val scaled: Double
    val suffix: String
    when {
        n >= 1_000_000_000_000L -> { scaled = n / 1e12; suffix = "T" }
        n >= 1_000_000_000L -> { scaled = n / 1e9; suffix = "B" }
        n >= 1_000_000L -> { scaled = n / 1e6; suffix = "M" }
        n >= 1_000L -> { scaled = n / 1e3; suffix = "K" }
        else -> return n.toString()
    }
    val oneDecimal = Math.round(scaled * 10) / 10.0
    return if (oneDecimal == oneDecimal.toLong().toDouble()) {
        "${oneDecimal.toLong()}$suffix"
    } else {
        "$oneDecimal$suffix"
    }
}

/** "1B/10B" when the total is known, otherwise just "200M". */
/**
 * Token stats rows (0.1.12): Free token = plan tokens as a remaining
 * percent ("70%"), Bonus token = referral balance as an absolute
 * number ("15B"). A null fraction means "unknown" — the bar stays
 * empty and the value shows "—".
 */
/**
 * Used share of the bonus tokens, 0..1, or null if unknown
 * (0.1.16, reference-repo format: the reference app's bar shows
 * the used percent — "Extra 3%" is ~3% filled — so this row's
 * bar matches its "14% · 26B" value; the Free row's bar still
 * shows the remaining share). Falls back to the remaining share
 * while the used percent is unknown.
 */
private fun bonusFraction(account: Account): Float? {
    val used = account.freeUsedPercent
    if (used != null) return (used / 100f).coerceIn(0f, 1f)
    val free = account.freeTokens ?: return null
    val total = account.freeTotalTokens
    if (total == null || total <= 0) return 1f
    return (free.toFloat() / total.toFloat()).coerceIn(0f, 1f)
}

/**
 * Free (weekly) token used percent (0.1.33, user 10 Des 00:01
 * WIB: "dibawah token statistik tambahin ... StatsFreetoken-
 * mingguan Free 4%"). The stats stores the Free plan as
 * remaining/total: percent mode (total == 100, remaining =
 * 100 - percentUsed) when the API gives percentUsed, absolute
 * counts when it only gives a label pair. The user confirmed
 * (00:03 WIB) that pct=100 on PLENGER V5 is the weekly
 * free-token usage — percentUsed — and lbl=100% is the same
 * thing in label form ("100% used"). So "Free 4%" = 4% of the
 * weekly free quota used. Null = unknown, the line shows "—".
 */
private fun freeUsedPercent(account: Account): Int? {
    val remaining = account.remainingTokens ?: return null
    val total = account.totalTokens ?: return null
    if (total <= 0) return null
    return if (total == 100L) {
        (100 - remaining).toInt().coerceIn(0, 100)
    } else {
        ((total - remaining) * 100 / total).toInt().coerceIn(0, 100)
    }
}

private fun freeLineText(account: Account, freeLabel: String, usedLabel: String): String {
    val used = freeUsedPercent(account) ?: return "$freeLabel —"
    // 0.1.35 (user 10 Des 00:13 WIB: "pake simbol bisa? ...
    // Weekly Used » %"): the » (U+00BB) separates "Used" from
    // the percent — "Weekly Used » 4%" — same word order as the
    // Additional line ("Used 0% • 1B tokens left"), so both lines
    // scan the same way. Both words are localized per language
    // (token_free_short_label: "Weekly" / "Mingguan" / "每周" /
    // "週間"; token_used_label: "Used" / "Terpakai" / "已用" /
    // "使用済み"). The » symbol is plain Unicode and renders in
    // Compose Text on all locales.
    return "$freeLabel $usedLabel » $used%"
}

private fun freeFraction(account: Account): Float? {
    val used = freeUsedPercent(account) ?: return null
    return (used / 100f).coerceIn(0f, 1f)
}

/**
 * "Extra 14% • 26B token" (0.1.18, the reference app's line —
 * user 9 Des 20:46 WIB: "buat kaya gini percis"; 0.1.19: only
 * the count, not the full "26B tokens left" — the full label does
 * not fit beside the Open button at a readable size, and the user
 * reported it truncated ("14% digu..."). 21:10 WIB the user
 * settled the wording himself: "Extra 14% • 26B token" — bullet
 * separator, count + "token". The percent + remaining count are
 * the information. The label is the Usage page's own string
 * (topupRowValueLabel), but in the Indonesian locale it is a
 * percent ("14% digunakan"), not a count — so when the label has
 * no token count in it, the count is built from the raw
 * topupBalance instead (26B, not the 1.1B the raw number used to
 * show — that was a different field).
 * 0.1.27 (user 9 Des 22:40 WIB: "kata Extra ganti dengan
 * Used/Terpakai sesuain sama bahasa"): the leading word is no
 * longer hardcoded "Extra" — it is the localized
 * token_used_label ("Used" / "Terpakai" / "已用" / "使用済み"),
 * passed in from the calling composable.
 */
private fun extraLineText(account: Account, usedLabel: String): String {
    val label = account.freeLabel
    val count = extraCountText(account, label)
    if (count == "—") return "$usedLabel —"
    val used = account.freeUsedPercent
    // 0.1.22 (user 9 Des 21:42 WIB: "Stats Extra • tokens
    // left"): the count is followed by the words "tokens left",
    // like the reference app ("29B tokens left") — the bare
    // "token" of 0.1.19/0.1.20/0.1.21 is replaced.
    return if (used != null) "$usedLabel $used% • $count tokens left" else "$usedLabel $count tokens left"
}

/**
 * Just the remaining-count part of the Extra line ("26B").
 * Prefers the count inside the API label ("26B tokens left" ->
 * "26B"); a percent-style label ("14% digunakan") has no count,
 * so the raw balance is formatted instead. "—" when nothing is
 * known yet.
 */
private fun extraCountText(account: Account, label: String?): String {
    if (label != null) {
        val trimmed = label.trim()
        // The count sits in the token phrase, NOT at the head of
        // the label. The Indonesian label is percent-first:
        // "14% digunakan (sisa 26 M token...)" — the old code took
        // the leading word and returned "14%", which is how 0.1.19
        // showed "Extra 14% • 14% token". The English label is
        // "14% used (26B tokens left)". So find a number + unit
        // directly before "token(s)": "26 M token" or "26B tokens".
        // The Indonesian "M" is miliar (billion) — the same
        // account's English Usage page says "26B tokens left" —
        // so an Indonesian label maps M to B; an English label
        // keeps its unit (M = million). Comma decimals ("5,9")
        // are normalised to dots ("5.9").
        val m = Regex("(\\d+(?:[.,]\\d+)?)\\s*([BMK])?\\s*tokens?", RegexOption.IGNORE_CASE)
            .find(trimmed)
        if (m != null) {
            val num = m.groupValues[1].replace(',', '.')
            var unit = m.groupValues[2].uppercase()
            val indonesian = trimmed.contains("digunakan", ignoreCase = true) ||
                trimmed.contains("sisa", ignoreCase = true)
            if (indonesian && unit == "M") unit = "B"
            return num + unit
        }
    }
    val free = account.freeTokens ?: return label?.trim() ?: "—"
    return formatTokenCount(free)
}

/**
 * Dashboard — the mockup, exactly: cream background, console header with
 * a live clock, teal hero card with the King Jarbi v6 logo, dark filter
 * bar, white account cards with a green bottom line, and a dark bottom
 * nav with a gold "+ Tambah" button.
 */
class DashboardActivity : ComponentActivity() {

    companion object {
        /** Open the dashboard with the "add account" dialog already open. */
        const val EXTRA_OPEN_ADD = "open_add"
    }

    private lateinit var store: AccountStore
    private val accountsFlow = MutableStateFlow<List<Account>>(emptyList())

    // Language: every Activity wraps its base context so its resources
    // use the saved language (see LocaleHelper).
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(LocaleHelper.wrap(newBase))
    }

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { /* result ignored — the app works without notifications */ }

    /** Slot waiting for a picked avatar photo (set before launching). */
    private var pendingAvatarSlot: Int? = null

    private val pickAvatarLauncher = registerForActivityResult(
        // GetContent (not PickVisualMedia): works on every API level
        // with no storage permission, and its contract type is stable.
        ActivityResultContracts.GetContent(),
    ) { uri ->
        val slot = pendingAvatarSlot
        pendingAvatarSlot = null
        if (slot == null || uri == null) return@registerForActivityResult
        lifecycleScope.launch(Dispatchers.IO) {
            val result = store.saveAvatar(this@DashboardActivity, slot, uri)
            reload()
            launch(Dispatchers.Main) {
                // The specific reason, not a generic message: 0.1.2
                // hid every failure behind "tidak bisa menyimpan foto".
                val text = when (result) {
                    is AccountStore.AvatarSaveResult.Ok ->
                        getString(R.string.photo_saved)
                    is AccountStore.AvatarSaveResult.Failed ->
                        getString(R.string.photo_failed_reason, result.reason)
                }
                Toast.makeText(this@DashboardActivity, text, Toast.LENGTH_LONG).show()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        store = AccountStore(this)
        applySystemBars(ThemeModeStore.isDark(this))

        setContent {
            // Theme state lives here (0.1.6): the hero card's switch
            // flips it, the choice is persisted, and the whole
            // dashboard recomposes in the new mode.
            var themeMode by remember {
                mutableStateOf(ThemeModeStore.getSaved(this))
            }
            val dark = themeMode.isDark()
            MuseMultiTheme(darkTheme = dark) {
                DashboardScreen(
                    dark = dark,
                    onToggleTheme = {
                        val next =
                            if (dark) ThemeMode.LIGHT else ThemeMode.DARK
                        ThemeModeStore.set(this, next)
                        themeMode = next
                        applySystemBars(next == ThemeMode.DARK)
                    },
                )
            }
        }
        maybeAskNotificationPermission()
    }

    /**
     * Status bar biru soft mengikuti warna biru lainnya (user 4 Des
     * 02:33 WIB: yang ditunjuk panah di screenshot — ternyata status
     * bar-nya, bukan pill LIVE). Dulu teal/hijau #14685A seperti
     * mockup awal; sekarang #3A7CA5. Ikon status bar tetap putih
     * (terang di atas biru). Navigation bar mengikuti tema: krem di
     * mode terang, gelap di mode gelap (0.1.6).
     */
    private fun applySystemBars(dark: Boolean) {
        window.statusBarColor = android.graphics.Color.parseColor("#3A7CA5")
        window.navigationBarColor = android.graphics.Color.parseColor(
            if (dark) "#0D1B26" else "#F7F3E8",
        )
        WindowCompat.getInsetsController(window, window.decorView)
            .isAppearanceLightStatusBars = false
    }

    override fun onResume() {
        super.onResume()
        reload()
    }

    private fun reload() {
        lifecycleScope.launch(Dispatchers.IO) {
            accountsFlow.value = store.loadAll()
        }
    }

    /**
     * "Refresh token" from a card's ⋮ menu (0.1.10, user 9 Des 18:35
     * WIB): re-run the token stats on demand instead of waiting for
     * the next session open.
     * - Session open: ask the running session process to re-read the
     *   usage now (broadcast, no activity switch); the card updates
     *   when the stats reports back, so reload a couple of times
     *   while the (possibly slow) stats chain finishes.
     * - Session closed: open it with EXTRA_REFRESH_TOKENS — the
     *   stats runs on page load plus one late re-run, and the card
     *   updates when the user comes back (onResume reloads).
     */
    private fun refreshTokensFor(account: Account) {
        if (account.isOpenNow()) {
            sendBroadcast(Slots.refreshIntent(this, account.slot))
            Toast.makeText(
                this,
                R.string.refreshing_tokens,
                Toast.LENGTH_SHORT,
            ).show()
            lifecycleScope.launch {
                delay(8_000)
                reload()
                delay(12_000)
                reload()
            }
        } else {
            val intent = Slots.openIntent(this, account.slot).apply {
                putExtra(SessionActivityExtras.EXTRA_REFRESH_TOKENS, true)
            }
            startActivity(intent)
        }
    }

    private fun maybeAskNotificationPermission() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        if (ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
        ) return
        // 0.1.27 (user 9 Des 22:39 WIB: "notif di layar hp aja
        // gak ada"): the old one-time gate (notif_asked) meant a
        // single deny at first launch silenced system
        // notifications forever — Android 13+ posts nothing
        // without this permission, so a background reply produced
        // no phone-screen notification at all. Ask on every
        // launch until granted; if the user denied with "don't
        // ask again" the system silently ignores the request and
        // the bell still shows the saved preference.
        permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    /**
     * Ask for POST_NOTIFICATIONS when the user explicitly turns a
     * bell ON (0.1.6): the launch-time ask above happens only once
     * ever, so a user who denied it there would otherwise get an ON
     * bell that never rings. No `notif_asked` gate here — this is an
     * explicit user action. If the permission is permanently denied
     * the system silently ignores the request and the bell still
     * shows the saved preference; the app works without
     * notifications either way.
     */
    private fun requestNotificationPermission() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        if (ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
        ) return
        permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    @Composable
    private fun DashboardScreen(
        dark: Boolean,
        onToggleTheme: () -> Unit,
    ) {
        val palette = LocalMusePalette.current
        val accounts by accountsFlow.collectAsState()
        var tab by remember { mutableStateOf(Tab.ACCOUNTS) }
        var filter by remember { mutableStateOf(Filter.ALL) }
        // Drag-to-reorder (0.1.6): long-press a card, drag it up/down,
        // drop to swap positions. Only under the ALL filter — reordering
        // a filtered subset would be ambiguous (the hidden accounts
        // have no position in the filtered view). The ⋮ button still
        // opens the menu; long-press no longer does, it starts the drag.
        val listState = rememberLazyListState()
        val spacingPx = with(LocalDensity.current) { 14.dp.toPx() }
        var draggingSlot by remember { mutableStateOf<Int?>(null) }
        var dragTranslation by remember { mutableStateOf(0f) }
        var dragOrder by remember { mutableStateOf<List<Account>?>(null) }
        var now by remember { mutableStateOf(System.currentTimeMillis()) }
        var addDialog by remember {
            mutableStateOf(intent.getBooleanExtra(EXTRA_OPEN_ADD, false))
        }
        var renameFor by remember { mutableStateOf<Account?>(null) }
        var deleteFor by remember { mutableStateOf<Account?>(null) }
        var menuFor by remember { mutableStateOf<Int?>(null) }

        // Live clock, one tick per second — but never while the list
        // is scrolling (0.1.14, user 9 Des 19:35 WIB: "scroll masih
        // patah"). At 120 Hz a recomposition mid-fling drops a frame,
        // so the tick waits for the scroll to settle; the clock just
        // resumes a second later, nobody notices.
        LaunchedEffect(Unit) {
            while (true) {
                delay(1_000)
                if (!listState.isScrollInProgress) {
                    now = System.currentTimeMillis()
                }
            }
        }

        val filtered = when (filter) {
            Filter.ALL -> accounts
            Filter.ACTIVE -> accounts.filter { it.isActive }
            Filter.NEW -> accounts.filter { it.isNew }
        }
        // The list actually shown: the live drag order while a drag is
        // in progress, otherwise the (possibly filtered) list.
        val shownAccounts = dragOrder ?: filtered
        val openCount = accounts.count { it.isOpenNow(now) }

        fun onDragStart(slot: Int) {
            draggingSlot = slot
            dragTranslation = 0f
            dragOrder = filtered
        }

        fun onDragEnd(commit: Boolean) {
            val finalOrder = dragOrder
            draggingSlot = null
            dragTranslation = 0f
            dragOrder = null
            if (!commit || finalOrder == null) return
            // Skip the write when nothing actually moved.
            if (finalOrder.map { it.slot } == accounts.map { it.slot }) return
            lifecycleScope.launch(Dispatchers.IO) {
                store.saveOrder(finalOrder)
                reload()
            }
        }

        fun onDragMove(slot: Int, dragAmount: Offset, change: PointerInputChange) {
            val order = dragOrder ?: return
            val fromIndex = order.indexOfFirst { it.slot == slot }
            if (fromIndex < 0) return
            dragTranslation += dragAmount.y
            change.consume()
            // Card items start after the 4 header items (HeaderRow,
            // HeroCard, SectionHeader, FilterBar).
            val cards = listState.layoutInfo.visibleItemsInfo
                .filter { it.index >= 4 }
            val myPos = cards.indexOfFirst { it.key == slot }
            if (myPos < 0) return
            val mine = cards[myPos]
            val centerY = mine.offset + dragTranslation + mine.size / 2f
            // One step down: the dragged centre crossed the boundary
            // into the card below.
            val below = cards.getOrNull(myPos + 1)
            if (below != null && centerY > below.offset - spacingPx / 2f) {
                dragOrder = order.toMutableList().apply {
                    add(fromIndex + 1, removeAt(fromIndex))
                }
                // The dragged card's layout offset grew by the card
                // below's height + spacing; shift the translation back
                // so the card stays glued to the finger.
                dragTranslation -= (below.size + spacingPx)
                return
            }
            // One step up: the dragged centre crossed the boundary
            // into the card above.
            val above = cards.getOrNull(myPos - 1)
            if (above != null && centerY < above.offset + above.size + spacingPx / 2f) {
                dragOrder = order.toMutableList().apply {
                    add(fromIndex - 1, removeAt(fromIndex))
                }
                dragTranslation += (above.size + spacingPx)
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(palette.background),
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(
                    start = 20.dp,
                    end = 20.dp,
                    top = 14.dp,
                    bottom = 12.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                item { HeaderRow(now, dark, onToggleTheme) }
                item { HeroCard() }

                when (tab) {
                    Tab.ACCOUNTS -> {
                        item {
                            SectionHeader(
                                title = getString(R.string.section_accounts),
                                pill = getString(
                                    R.string.profiles_count,
                                    accounts.size,
                                    Slots.MAX_SLOTS,
                                ),
                            )
                        }
                        item {
                            FilterBar(
                                filter = filter,
                                total = accounts.size,
                                active = accounts.count { it.isActive },
                                fresh = accounts.count { it.isNew },
                                onSelect = { filter = it },
                            )
                        }
                        if (shownAccounts.isEmpty()) {
                            item { EmptyState(onAdd = { addDialog = true }) }
                        } else {
                            items(shownAccounts, key = { it.slot }) { account ->
                                val isDragging = draggingSlot == account.slot
                                AccountCard(
                                    modifier = Modifier
                                        .zIndex(if (isDragging) 1f else 0f)
                                        .graphicsLayer {
                                            translationY =
                                                if (isDragging) dragTranslation else 0f
                                            val scale =
                                                if (isDragging) 1.02f else 1f
                                            scaleX = scale
                                            scaleY = scale
                                        }
                                        .then(
                                            if (isDragging) {
                                                Modifier.shadow(
                                                    12.dp,
                                                    RoundedCornerShape(24.dp),
                                                )
                                            } else {
                                                Modifier
                                            },
                                        )
                                        .then(
                                            if (filter == Filter.ALL) {
                                                Modifier.pointerInput(account.slot) {
                                                    detectDragGesturesAfterLongPress(
                                                        onDragStart = {
                                                            onDragStart(account.slot)
                                                        },
                                                        onDragEnd = {
                                                            onDragEnd(commit = true)
                                                        },
                                                        onDragCancel = {
                                                            onDragEnd(commit = false)
                                                        },
                                                        onDrag = { change, dragAmount ->
                                                            onDragMove(
                                                                account.slot,
                                                                dragAmount,
                                                                change,
                                                            )
                                                        },
                                                    )
                                                }
                                            } else {
                                                Modifier
                                            },
                                        ),
                                    account = account,
                                    menuOpen = menuFor == account.slot,
                                    onMenuOpen = { menuFor = account.slot },
                                    onMenuClose = { menuFor = null },
                                    onChangePhoto = {
                                        menuFor = null
                                        pendingAvatarSlot = account.slot
                                        pickAvatarLauncher.launch("image/*")
                                    },
                                    onRemovePhoto = {
                                        menuFor = null
                                        lifecycleScope.launch(Dispatchers.IO) {
                                            store.clearAvatar(
                                                this@DashboardActivity,
                                                account.slot,
                                            )
                                            reload()
                                            launch(Dispatchers.Main) {
                                                Toast.makeText(
                                                    this@DashboardActivity,
                                                    R.string.photo_removed,
                                                    Toast.LENGTH_SHORT,
                                                ).show()
                                            }
                                        }
                                    },
                                    onRename = {
                                        menuFor = null
                                        renameFor = account
                                    },
                                    onToggleMute = {
                                        menuFor = null
                                        val muted = !account.muted
                                        lifecycleScope.launch(Dispatchers.IO) {
                                            store.setMuted(account.slot, muted)
                                            if (muted) {
                                                // A muted account must not
                                                // keep a stale "reply done"
                                                // notification in the tray.
                                                Notifier.cancelForSlot(
                                                    this@DashboardActivity,
                                                    account.slot,
                                                )
                                            }
                                            reload()
                                        }
                                        // Turning the bell ON: make sure the
                                        // system permission is there, else
                                        // the ON bell would never ring.
                                        if (!muted) requestNotificationPermission()
                                        Toast.makeText(
                                            this@DashboardActivity,
                                            if (muted) R.string.mute_on else R.string.mute_off,
                                            Toast.LENGTH_SHORT,
                                        ).show()
                                    },
                                    onDelete = {
                                        menuFor = null
                                        deleteFor = account
                                    },
                                    onOpen = {
                                        startActivity(Slots.openIntent(this@DashboardActivity, account.slot))
                                    },
                                    onRefreshTokens = {
                                        menuFor = null
                                        refreshTokensFor(account)
                                    },
                                )
                            }
                        }
                    }
                    Tab.SETTINGS -> {
                        item {
                            SectionHeader(
                                title = getString(R.string.tab_settings),
                                pill = getString(
                                    R.string.settings_version,
                                    BuildConfig.VERSION_NAME,
                                ),
                            )
                        }
                        item {
                            SettingsLanguageCard(
                                current = LocaleHelper.getSavedLanguage(
                                    this@DashboardActivity,
                                ),
                                onSelect = { code ->
                                    if (code == LocaleHelper.getSavedLanguage(
                                            this@DashboardActivity,
                                        )
                                    ) return@SettingsLanguageCard
                                    LocaleHelper.setLanguage(this@DashboardActivity, code)
                                    Toast.makeText(
                                        this@DashboardActivity,
                                        R.string.language_changed,
                                        Toast.LENGTH_SHORT,
                                    ).show()
                                    // Recreate so every string reloads in
                                    // the new language (attachBaseContext
                                    // wraps with the just-saved choice).
                                    recreate()
                                },
                            )
                        }
                        item {
                            WhatsNewCard()
                        }
                    }
                    Tab.SESSIONS -> {
                        item {
                            SectionHeader(
                                title = getString(R.string.tab_sessions),
                                pill = "$openCount",
                            )
                        }
                        val withSession = accounts.filter { it.hasCookie || it.isOpenNow(now) }
                        if (withSession.isEmpty()) {
                            item {
                                Text(
                                    text = getString(R.string.sessions_empty),
                                    color = palette.muted,
                                    fontSize = 14.sp,
                                )
                            }
                        } else {
                            items(withSession, key = { it.slot }) { account ->
                                SessionRow(
                                    account = account,
                                    now = now,
                                    onOpen = {
                                        startActivity(Slots.openIntent(this@DashboardActivity, account.slot))
                                    },
                                    onClose = {
                                        // 0.1.5 (LOW-3): send with the
                                        // signature permission so only
                                        // this app can close a session.
                                        sendBroadcast(
                                            Slots.closeIntent(this@DashboardActivity, account.slot),
                                            Slots.PERMISSION_CLOSE_SESSION,
                                        )
                                        lifecycleScope.launch(Dispatchers.IO) {
                                            store.update { list ->
                                                list.map {
                                                    if (it.slot == account.slot) {
                                                        it.copy(isOpen = false, lastSeenAt = null)
                                                    } else {
                                                        it
                                                    }
                                                }
                                            }
                                            reload()
                                        }
                                    },
                                )
                            }
                        }
                    }
                }
            }

            BottomNav(
                tab = tab,
                accountCount = accounts.size,
                openCount = openCount,
                onTab = { tab = it },
                onAdd = { addDialog = true },
            )
        }

        if (addDialog) {
            NameDialog(
                title = getString(R.string.add_account_title),
                initial = "",
                onDismiss = { addDialog = false },
                onSave = { name ->
                    addDialog = false
                    lifecycleScope.launch(Dispatchers.IO) {
                        val created = store.add(name)
                        reload()
                        launch(Dispatchers.Main) {
                            if (created != null) {
                                Toast.makeText(
                                    this@DashboardActivity,
                                    getString(R.string.account_added, created.name),
                                    Toast.LENGTH_SHORT,
                                ).show()
                            } else {
                                Toast.makeText(
                                    this@DashboardActivity,
                                    R.string.slots_full,
                                    Toast.LENGTH_SHORT,
                                ).show()
                            }
                        }
                    }
                },
            )
        }

        renameFor?.let { account ->
            NameDialog(
                title = getString(R.string.rename_title),
                initial = account.name,
                onDismiss = { renameFor = null },
                onSave = { name ->
                    renameFor = null
                    lifecycleScope.launch(Dispatchers.IO) {
                        store.rename(account.slot, name)
                        reload()
                    }
                    Toast.makeText(
                        this,
                        R.string.account_renamed,
                        Toast.LENGTH_SHORT,
                    ).show()
                },
            )
        }

        deleteFor?.let { account ->
            AlertDialog(
                onDismissRequest = { deleteFor = null },
                // Theme-aware colours (0.1.6): card surface + text
                // from the palette, so the dialog follows light/dark.
                containerColor = palette.card,
                titleContentColor = palette.text,
                textContentColor = palette.text,
                title = { Text(text = getString(R.string.delete_title)) },
                text = {
                    Text(
                        text = getString(R.string.delete_message, account.name),
                    )
                },
                confirmButton = {
                    TextButton(onClick = {
                        deleteFor = null
                        lifecycleScope.launch(Dispatchers.IO) {
                            store.delete(this@DashboardActivity, account.slot)
                            reload()
                            launch(Dispatchers.Main) {
                                Toast.makeText(
                                    this@DashboardActivity,
                                    R.string.account_deleted,
                                    Toast.LENGTH_SHORT,
                                ).show()
                            }
                        }
                    }) {
                        Text(
                            text = getString(R.string.delete),
                            color = palette.danger,
                        )
                    }
                },
                dismissButton = {
                    TextButton(onClick = { deleteFor = null }) {
                        Text(text = getString(R.string.cancel))
                    }
                },
            )
        }
    }

    // -- pieces ------------------------------------------------------------

    @Composable
    private fun HeaderRow(now: Long, dark: Boolean, onToggleTheme: () -> Unit) {
        val palette = LocalMusePalette.current
        // 0.1.31 (user 9 Des 23:52 WIB: "kenapa mode light/dark
        // ga ditengah sesuai garis?"): the theme switch was NOT
        // at the screen's centre. The row used SpaceBetween with
        // three children — CONSOLE (narrow) on the left, the
        // toggle in the middle, the LIVE pill (wide) on the right.
        // SpaceBetween splits the FREE space equally, so the
        // middle item lands left of centre whenever the right
        // item is wider than the left one — and the LIVE pill
        // ("LIVE • 23:52:21") is much wider than "CONSOLE".
        // 0.1.32 (user 9 Des 23:58 WIB: "tuhh jadi jelek jam
        // nya"): the 0.1.31 fix (three equal weight-1f thirds)
        // centred the toggle but SQUEEZED the LIVE pill into one
        // third of the width, so its clock wrapped onto a second
        // line ("LIVE •" / "23:57:59"). Now the header is a Box:
        // CONSOLE pinned to the start, the toggle pinned to the
        // exact centre, the LIVE pill pinned to the end — each
        // takes its own natural width, so the toggle stays centred
        // (aligned with the front camera) AND the clock stays on
        // one line.
        Box(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = getString(R.string.console_label),
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 2.sp,
                color = palette.text,
                modifier = Modifier.align(Alignment.CenterStart),
            )
            // 0.1.11 (user 9 Des 18:49 WIB): theme switch sits in
            // the MIDDLE of the header row — not beside the live
            // clock, not in the hero card's corner. Moon in light
            // mode -> dark, sun in dark mode -> light.
            IconButton(
                onClick = onToggleTheme,
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(36.dp),
            ) {
                Icon(
                    if (dark) Icons.Filled.LightMode else Icons.Filled.DarkMode,
                    contentDescription = getString(
                        if (dark) R.string.theme_switch_to_light
                        else R.string.theme_switch_to_dark,
                    ),
                    tint = palette.text,
                    modifier = Modifier.size(18.dp),
                )
            }
            // LIVE pill — KEMBALI ke warna awal (krem) per user
            // 4 Des 02:54 WIB ("live nya balikin ke warna awal").
            // Sempat diganti biru karena panah di screenshot dikira
            // menunjuk pill ini — ternyata yang ditunjuk panah adalah
            // status bar (hijau), yang sekarang sudah dibirukan.
            // LIVE pill — theme-aware background (0.1.6 QC, user
            // 4 Des 12:17 WIB): the old hardcoded cream pill kept its
            // light background in dark mode while the text went white
            // (palette.text), so the clock was invisible. Now the pill
            // is cream + dark text in light mode, dark surface + light
            // text in dark mode; the dot uses the lighter blue in
            // dark mode so it stays visible on the dark pill.
            Row(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .clip(RoundedCornerShape(50))
                    .background(palette.livePillBg)
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(palette.livePillDot),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "${getString(R.string.live_label)} • ${formatClock(now)}",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = palette.text,
                    maxLines = 1,
                )
            }
        }
    }

    @Composable
    private fun HeroCard() {
        // Hero card: diagonal gradient royal -> soft blue, NO bubbles
        // (user 4 Des 02:53 WIB: "royal soft aja" — varian A dari mockup
        // hero-gradient). Bubbles dihapus total (dulu lingkaran pojok
        // kanan 150dp + setengah lingkaran bawah 84x42dp + bubble kecil
        // pojok kiri 56dp). Gradasi diagonal: royal #1D4ED8 (kiri atas,
        // warna logo) -> soft blue #3A7CA5 (kanan bawah). Offset.Infinite
        // = ujung diagonal bawah-kanan.
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(158.dp)
                .clip(RoundedCornerShape(28.dp))
                .background(
                    Brush.linearGradient(
                        colors = listOf(
                            Color(0xFF1D4ED8),
                            MuseColors.Blue,
                        ),
                        start = Offset.Zero,
                        end = Offset.Infinite,
                    ),
                ),
        ) {
            // 0.1.10 (user 9 Des 18:38 WIB): the theme switch moved
            // out of this corner, to the left of the live clock in
            // the header row above. The top-right corner is empty now.
            // Thin white divider under the subtitle (user 4 Des 03:15 WIB:
            // "dibawah king jarbi kasih garis putih tipis kaya digambar").
            // Spans the content width (20dp margins, aligned with the
            // logo / text block), near the bottom of the card.
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(start = 20.dp, end = 20.dp, bottom = 18.dp)
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(Color.White.copy(alpha = 0.7f)),
            )
            // Logo + texts.
            Row(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(start = 20.dp, end = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Image(
                    painter = painterResource(R.drawable.muse_king_hero),
                    contentDescription = "MuseKing",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(68.dp)
                        .clip(RoundedCornerShape(20.dp)),
                )
                Spacer(modifier = Modifier.width(14.dp))
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = getString(R.string.hero_title),
                            fontSize = 26.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Box(
                            modifier = Modifier
                                .border(
                                    1.dp,
                                    Color.White.copy(alpha = 0.7f),
                                    RoundedCornerShape(50),
                                )
                                .padding(horizontal = 10.dp, vertical = 3.dp),
                        ) {
                            Text(
                                text = getString(R.string.hero_online),
                                fontSize = 12.sp,
                                color = Color.White,
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    // Subtitle shadow (user feedback 0.1.2 + 4 Des 02:03 WIB):
                    // black shadow so the subtitle stays readable on the
                    // soft-blue hero card. The "KingJarbi" brand text itself
                    // is NOT changed (gold, Fauna Pro since 4 Des 02:41 WIB
                    // — was Graen Metal, swapped for the public repo).
                    val subtitleShadow = Shadow(
                        color = Color.Black.copy(alpha = 0.65f),
                        offset = Offset(0f, 2f),
                        blurRadius = 5f,
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = getString(R.string.hero_subtitle_prefix),
                            fontSize = 13.sp,
                            color = MuseColors.TextOnBlueDim,
                            style = TextStyle(shadow = subtitleShadow),
                        )
                        Text(
                            text = getString(R.string.hero_subtitle_brand),
                            fontSize = 13.sp,
                            fontFamily = FaunaPro,
                            color = MuseColors.Gold,
                            style = TextStyle(shadow = subtitleShadow),
                        )
                    }
                }
            }
        }
    }

    @Composable
    private fun SectionHeader(title: String, pill: String) {
        val palette = LocalMusePalette.current
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = title,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                color = palette.text,
            )
            Box(
                modifier = Modifier
                    .border(1.dp, palette.outline, RoundedCornerShape(50))
                    .background(palette.card, RoundedCornerShape(50))
                    .padding(horizontal = 12.dp, vertical = 5.dp),
            ) {
                Text(text = pill, fontSize = 12.sp, color = palette.text)
            }
        }
    }

    @Composable
    private fun FilterBar(
        filter: Filter,
        total: Int,
        active: Int,
        fresh: Int,
        onSelect: (Filter) -> Unit,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(50))
                .background(MuseColors.Ink)
                .padding(6.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FilterSegment(
                label = getString(R.string.filter_all),
                count = total,
                selected = filter == Filter.ALL,
                onClick = { onSelect(Filter.ALL) },
            )
            FilterSegment(
                label = getString(R.string.filter_active),
                count = active,
                selected = filter == Filter.ACTIVE,
                onClick = { onSelect(Filter.ACTIVE) },
            )
            FilterSegment(
                label = getString(R.string.filter_new),
                count = fresh,
                selected = filter == Filter.NEW,
                onClick = { onSelect(Filter.NEW) },
            )
        }
    }

    @Composable
    private fun FilterSegment(
        label: String,
        count: Int,
        selected: Boolean,
        onClick: () -> Unit,
    ) {
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .then(
                    if (selected) Modifier.background(MuseColors.Cream)
                    else Modifier,
                )
                .clickable { onClick() }
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                fontSize = 14.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                color = if (selected) MuseColors.TextDark else Color.White,
            )
            Spacer(modifier = Modifier.width(6.dp))
            Box(
                modifier = Modifier
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(
                        if (selected) MuseColors.Gold else MuseColors.InkSoft,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "$count",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (selected) MuseColors.TextDark else Color.White,
                )
            }
        }
    }

    @Composable
    private fun AccountCard(
        modifier: Modifier = Modifier,
        account: Account,
        menuOpen: Boolean,
        onMenuOpen: () -> Unit,
        onMenuClose: () -> Unit,
        onChangePhoto: () -> Unit,
        onRemovePhoto: () -> Unit,
        onRename: () -> Unit,
        onToggleMute: () -> Unit,
        onDelete: () -> Unit,
        onOpen: () -> Unit,
        onRefreshTokens: () -> Unit,
    ) {
        val palette = LocalMusePalette.current
        Column(
            modifier = modifier
                .fillMaxWidth()
                // 0.1.14 (user 9 Des 19:35 WIB: "scroll masih patah"):
                // no shadow on the card — a rounded-corner shadow is
                // re-rendered for every card on every scroll frame and
                // costs frame time at 120 Hz. The card keeps its own
                // background + rounded corners, so the look is the same.
                .clip(RoundedCornerShape(24.dp))
                .background(palette.card)
                // 0.1.15 (user 9 Des 19:58 WIB): tapping the card
                // must NOT open the session — opening is ONLY via
                // the Open button. The 0.1.6 tap-to-open is removed
                // entirely; long-press drag still lives on the
                // caller's modifier, and the ⋮ menu is untouched.
                .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 0.dp),
        ) {
            Row(verticalAlignment = Alignment.Top) {
                // Avatar: custom photo when set, else initials.
                // 0.1.29 (user 9 Des 23:27-23:30 WIB: revert
                // notification to 0.1.18): the unread badge is
                // back on the avatar's top corner, with the 0.1.19
                // sizing that showed "1" (sizeIn 18x18, padding
                // 3dp, -1dp nudge). When there is no unread, the
                // corner holds the connection status dot: GREEN
                // when the session has connected at all (isActive
                // = hasCookie — logged in, open OR idle; user
                // 9 Des 23:49 WIB: idle is green too), GRAY only
                // for a container that has NEVER connected (new
                // container, no cookie yet).
                Box(modifier = Modifier.size(56.dp)) {
                    AccountAvatar(
                        account = account,
                        store = store,
                        size = 56.dp,
                        cornerRadius = 16.dp,
                        fontSize = 20,
                    )
                    if (account.unread > 0) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .offset(x = 4.dp, y = (-4).dp)
                                .sizeIn(minWidth = 18.dp, minHeight = 18.dp)
                                .clip(CircleShape)
                                .background(Color(0xFFE53935))
                                .padding(horizontal = 3.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = if (account.unread > 99) "99+" else "${account.unread}",
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.offset(y = (-1).dp),
                            )
                        }
                    } else {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .offset(x = 2.dp, y = (-2).dp)
                                .size(12.dp)
                                .clip(CircleShape)
                                .background(
                                    // 0.1.30 (user 9 Des 23:49 WIB:
                                    // "gunakan hijau untuk sesi yang
                                    // sudah terhubung, gunakan abu"
                                    // jika belum terkoneksi dengan/
                                    // containers baru" + "jadi idle
                                    // juga kamu ganti warna hijau"):
                                    // GREEN when the session has
                                    // connected at all (isActive =
                                    // hasCookie — logged in, whether
                                    // currently open or idle). GRAY
                                    // only for a container that has
                                    // NEVER connected (new container,
                                    // no cookie yet). Idle is green
                                    // too, not gray.
                                    if (account.isActive) Color(0xFF22C55E)
                                    else Color(0xFF9AA5B1),
                                ),
                        )
                    }
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = account.name,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            color = palette.text,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        // Notification bell (0.1.6, user 4 Des 12:12 WIB):
                        // one tap on the card, NOT hidden in the ⋮ menu.
                        // Same `muted` flag the menu item and the session
                        // gate use — one source of truth, no new field.
                        // ON: filled bell in soft blue (theme primary:
                        // #3A7CA5 light, #4A8BB5 dark). OFF: crossed bell
                        // in gray (palette.muted).
                        // 0.1.29: the unread badge is back on the
                        // avatar (0.1.18) — nothing sits next to
                        // the bell any more.
                        IconButton(
                            onClick = onToggleMute,
                            modifier = Modifier.size(32.dp),
                        ) {
                            Icon(
                                if (account.muted) Icons.Filled.NotificationsOff
                                else Icons.Filled.Notifications,
                                contentDescription = getString(
                                    if (account.muted) R.string.unmute
                                    else R.string.mute,
                                ),
                                tint = if (account.muted) palette.muted
                                else MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        StatusPill(
                            text = if (account.isActive) {
                                getString(R.string.session_active)
                            } else {
                                getString(R.string.not_logged_in)
                            },
                            background = if (account.isActive) {
                                MuseColors.PillBlueBg
                            } else {
                                MuseColors.PillGreyBg
                            },
                            foreground = if (account.isActive) {
                                MuseColors.PillBlueText
                            } else {
                                MuseColors.PillGreyText
                            },
                            dot = account.isActive,
                        )
                        if (account.hasCookie) {
                            StatusPill(
                                text = getString(R.string.cookie_saved),
                                background = MuseColors.PillLavenderBg,
                                foreground = MuseColors.PillLavenderText,
                                dot = false,
                            )
                        }
                        // 0.1.16: the "Token 0/100" pill is gone —
                        // it showed the percent-encoded Free pair
                        // (remaining 0 / total 100) as if it were
                        // absolute counts, and when the pill row ran
                        // out of width it collapsed into a vertical
                        // "Token 0/100" strip on the card (user
                        // screenshot 9 Des 20:18 WIB). The stats
                        // rows below already carry both numbers.
                    }
                }
                Box {
                    IconButton(onClick = onMenuOpen, modifier = Modifier.size(36.dp)) {
                        Icon(
                            Icons.Filled.MoreVert,
                            contentDescription = getString(R.string.account_options),
                            tint = palette.text,
                        )
                    }
                    DropdownMenu(
                        expanded = menuOpen,
                        onDismissRequest = onMenuClose,
                    ) {
                        // 0.1.10 (user 9 Des 18:35 WIB): re-read the
                        // remaining tokens on demand — posts the
                        // usage request again instead of waiting for
                        // the next session open.
                        DropdownMenuItem(
                            text = { Text(text = getString(R.string.refresh_tokens)) },
                            leadingIcon = {
                                Icon(
                                    Icons.Filled.Refresh,
                                    contentDescription = null,
                                )
                            },
                            onClick = onRefreshTokens,
                        )
                        DropdownMenuItem(
                            text = { Text(text = getString(R.string.change_photo)) },
                            onClick = onChangePhoto,
                        )
                        if (account.avatarPath != null) {
                            DropdownMenuItem(
                                text = { Text(text = getString(R.string.remove_photo)) },
                                onClick = onRemovePhoto,
                            )
                        }
                        DropdownMenuItem(
                            text = { Text(text = getString(R.string.rename)) },
                            onClick = onRename,
                        )
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = getString(
                                        if (account.muted) R.string.unmute else R.string.mute,
                                    ),
                                )
                            },
                            onClick = onToggleMute,
                        )
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = getString(R.string.delete),
                                    color = palette.danger,
                                )
                            },
                            onClick = onDelete,
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(palette.cardStrip)
                    // 0.1.15: the inert clickable from 0.1.14 is gone
                    // — the card itself no longer opens on tap, so
                    // there is nothing to block here any more.
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    // 0.1.12 (user 9 Des 19:04 WIB): the crossed-out
                    // block ("Tokens left —", debug codes, muse.ai +
                    // opened time) is replaced by the token line.
                    // 0.1.18 (user 9 Des 20:46 WIB: "buat kaya gini
                    // percis" — the reference app, and 20:46 WIB:
                    // "1 stats + extr, sama token left, ukuran
                    // font + bold juga samain"): exactly ONE line —
                    // a small bar + "Extra 14% • 26B token", 12sp
                    // SemiBold, colour follows the mode (user 9 Des
                    // 21:03 WIB: blue in light, white in dark). No
                    // "Free token" / "Token tambahan" labels, no
                    // Free line (the reference app shows only the
                    // Extra line). The bar shows the used share.
                    // 0.1.19 (user 9 Des 21:09 WIB: "pindahkan
                    // tulisan Token Left ke atas stats, ganti Open
                    // Conversation dengan Token Left :"): a label
                    // sits above the stats, in the subtitle slot the
                    // reference app uses for "Open conversation".
                    // 0.1.20 (user 9 Des 21:36 WIB: "ganti token
                    // left jadi Token Stats"): the label is now
                    // "Token Stats". 0.1.22 (user 9 Des 21:42 WIB:
                    // "Token Stats :"): colon back, like "Token
                    // Left :" before. 0.1.22 (user 9 Des 21:43 WIB:
                    // "ukuran font perkecil lagi"): 12sp -> 10sp.
                    // 0.1.23 (user 9 Des 21:45 WIB: "token stats
                    // nya jadi Token Statistic, agar bisa diubah
                    // kedalam berbagai bahasa"): the label is a
                    // STRING RESOURCE (token_stats_label) now, not
                    // hardcoded — "Token Statistic :" in English,
                    // "Statistik Token :" in Indonesian, "令牌统计："
                    // in Chinese, "トークン統計：" in Japanese — so
                    // it follows the app language. Colors follow
                    // the theme via palette.statsFill/statsTrack
                    // (user 19:07 WIB). Sessions tab is untouched
                    // — its container keeps muse.ai + the time.
                    Text(
                        text = stringResource(R.string.token_stats_label),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = palette.extraText,
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    // 0.1.33 (user 10 Des 00:01 WIB: "dibawah token
                    // statistik tambahin ... StatsFreetokenmingguan
                    // Free 4% / StatsTokenAdditional Used 0% •
                    // 1B Token Left"): the Token Statistic section
                    // now shows TWO stats lines — the weekly FREE
                    // token stats first ("Free 4%"), then the
                    // ADDITIONAL token stats ("Used 0% • 1B Token
                    // Left", the line that was already here).
                    TokenLine(
                        text = freeLineText(
                            account,
                            stringResource(R.string.token_free_short_label),
                            stringResource(R.string.token_used_label),
                        ),
                        fraction = freeFraction(account),
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    TokenLine(
                        text = extraLineText(account, stringResource(R.string.token_used_label)),
                        fraction = bonusFraction(account),
                    )
                    // 0.1.30 (user 9 Des 23:46 WIB: "hapus
                    // diagnosa dicontainernya"): the diagnostic
                    // line (L1:/L2: and the raw bal= numbers) is
                    // REMOVED from the card — 0.1.29 loads the
                    // stats correctly, so the debug text is no
                    // longer needed on screen. The values are still
                    // stored in AccountStore (tokenDebug) for
                    // debugging, just not displayed.
                }
                // 0.1.13 (user 9 Des 19:17 WIB): gap so the value
                // never touches the Open button. 0.1.19 (user 9 Des
                // 21:03 WIB: "buat sedikit lebih jauh dengan tombol
                // buka"): 10dp -> 16dp. 0.1.22 (user 9 Des 21:43
                // WIB: "terlalu deket ke tombol open"): 16dp ->
                // 24dp, plus the smaller 10sp text, so the stats
                // sits clearly apart from Open.
                Spacer(modifier = Modifier.width(24.dp))
                // 0.1.11 (user 9 Des 18:46 WIB): compact Open so
                // the token text beside it gets more room — smaller
                // padding, shorter height, smaller label + icon.
                Button(
                    onClick = onOpen,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MuseColors.Blue,
                        contentColor = Color.White,
                    ),
                    shape = RoundedCornerShape(50),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                    modifier = Modifier.height(34.dp),
                ) {
                    Text(text = getString(R.string.open), fontSize = 13.sp)
                    Spacer(modifier = Modifier.width(4.dp))
                    Icon(
                        Icons.Filled.OpenInNew,
                        contentDescription = null,
                        modifier = Modifier.size(14.dp),
                    )
                }
            }
            Spacer(modifier = Modifier.height(14.dp))
            // Thin green accent line at the bottom edge.
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp)
                    .background(MuseColors.Blue),
            )
        }
    }

    /**
     * One token stats row (0.1.12, fixed 0.1.13): label + horizontal
     * 2-color statistic bar + value. The bar's filled part is what's
     * still available (palette.statsFill), the rest is what's used
     * (palette.statsTrack). Colors follow light/dark mode through
     * the palette. The outer clip rounds the bar's ends; the fill
     * is left square inside so its edge reads as the split point.
     * 0.1.13 (user 9 Des 19:16 WIB): labels are NOT bold, and the
     * label + value have FIXED widths (value right-aligned) so both
     * rows' bars start and end at the same x — neat and aligned.
     * The parent row keeps a gap to the Open button, so even a wide
     * value ("100%", "15B") or the "—" placeholder never touches it.
     */
    @Composable
    /**
     * The reference app's token line (0.1.18): a small bar + one
     * inline text ("Extra 3% · 29B tokens left"). 0.1.19 (user 9
     * Des 21:02 WIB: "tulisannya kegedean", 21:03 WIB:
     * "perkecil stats + text"): 14sp -> 12sp, bar 56dp -> 48dp,
     * so the whole line fits beside the Open button. Text colour
     * follows the mode (user 21:03 WIB: blue in light, white in
     * dark) via palette.extraText; the bar keeps statsFill.
     */
    private fun TokenLine(
        text: String,
        fraction: Float?,
    ) {
        val palette = LocalMusePalette.current
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    // 0.1.22 (user 9 Des 21:43 WIB: "ukuran font
                    // perkecil lagi"): bar 48dp -> 40dp to match
                    // the smaller text and leave more room before
                    // the Open button.
                    .width(40.dp)
                    .height(4.dp)
                    .clip(RoundedCornerShape(50))
                    .background(palette.statsTrack),
            ) {
                val f = (fraction ?: 0f).coerceIn(0f, 1f)
                if (f > 0f) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(f)
                            .fillMaxHeight()
                            .background(palette.statsFill),
                    )
                }
            }
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = text,
                // 0.1.22 (user 9 Des 21:43 WIB: "ukuran font
                // perkecil lagi"): 12sp -> 10sp.
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
                color = palette.extraText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
        }
    }

    @Composable
    private fun StatusPill(
        text: String,
        background: Color,
        foreground: Color,
        dot: Boolean,
    ) {
        // 0.1.13 (user 9 Des 19:20 WIB): pills ditipisin — padding
        // vertikal 4dp -> 2dp, horizontal 9dp -> 7dp, dot 7dp -> 6dp,
        // supaya "Active Session" / "Cookies Saved" nggak kelihatan
        // besar. Teks tetap 11sp biar kebaca.
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .background(background)
                .padding(horizontal = 7.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (dot) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(foreground),
                )
                Spacer(modifier = Modifier.width(4.dp))
            }
            Text(text = text, fontSize = 11.sp, color = foreground)
        }
    }

    @Composable
    private fun SettingsLanguageCard(
        current: String,
        onSelect: (String) -> Unit,
    ) {
        val palette = LocalMusePalette.current
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(palette.card)
                .padding(14.dp),
        ) {
            Text(
                text = getString(R.string.settings_language),
                fontWeight = FontWeight.Bold,
                color = palette.text,
            )
            Text(
                text = getString(R.string.settings_language_desc),
                fontSize = 12.sp,
                color = palette.muted,
            )
            Spacer(modifier = Modifier.height(10.dp))
            LocaleHelper.LANGUAGES.forEach { (code, name) ->
                val selected = code == current
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onSelect(code) }
                        .padding(vertical = 10.dp, horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = name,
                        modifier = Modifier.weight(1f),
                        color = palette.text,
                    )
                    // Radio: gold ring + filled dot when selected.
                    Box(
                        modifier = Modifier
                            .size(20.dp)
                            .clip(CircleShape)
                            .border(
                                2.dp,
                                if (selected) MuseColors.Gold else palette.outline,
                                CircleShape,
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (selected) {
                            Box(
                                modifier = Modifier
                                    .size(10.dp)
                                    .clip(CircleShape)
                                    .background(MuseColors.Gold),
                            )
                        }
                    }
                }
            }
        }
    }

    @Composable
    private fun SessionRow(
        account: Account,
        now: Long,
        onOpen: () -> Unit,
        onClose: () -> Unit,
    ) {
        val palette = LocalMusePalette.current
        val open = account.isOpenNow(now)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(palette.card)
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = account.name,
                    fontWeight = FontWeight.Bold,
                    color = palette.text,
                )
                Text(
                    text = if (open) {
                        getString(R.string.session_open_now)
                    } else {
                        getString(R.string.session_closed)
                    },
                    fontSize = 12.sp,
                    // Theme primary, not the hardcoded light blue:
                    // #3A7CA5 on the dark card is too dim to read in
                    // dark mode (same class of bug as the LIVE pill).
                    color = if (open) MaterialTheme.colorScheme.primary else palette.muted,
                )
                Text(
                    text = formatOpenedLine(this@DashboardActivity, account.lastOpenedAt),
                    fontSize = 12.sp,
                    color = palette.muted,
                )
            }
            TextButton(onClick = onOpen) {
                // Theme primary, not hardcoded #3A7CA5 (too dim on the
                // dark card in dark mode — same class as the LIVE pill).
                Text(text = getString(R.string.open), color = MaterialTheme.colorScheme.primary)
            }
            TextButton(onClick = onClose) {
                Text(text = getString(R.string.close_session), color = palette.danger)
            }
        }
    }

    @Composable
    private fun EmptyState(onAdd: () -> Unit) {
        val palette = LocalMusePalette.current
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Image(
                painter = painterResource(R.drawable.muse_king_hero),
                contentDescription = "MuseKing",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(96.dp)
                    .clip(RoundedCornerShape(24.dp)),
            )
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = getString(R.string.empty_title),
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = palette.text,
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = getString(R.string.empty_body),
                fontSize = 14.sp,
                color = palette.muted,
            )
            Spacer(modifier = Modifier.height(16.dp))
            Button(
                onClick = onAdd,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MuseColors.Blue,
                    contentColor = Color.White,
                ),
                shape = RoundedCornerShape(50),
            ) {
                Text(text = getString(R.string.add_account))
            }
        }
    }

    @Composable
    private fun BottomNav(
        tab: Tab,
        accountCount: Int,
        openCount: Int,
        onTab: (Tab) -> Unit,
        onAdd: () -> Unit,
    ) {
        // Layout math (360dp screen, the narrowest common case):
        // content = 360 - 16*2 = 328dp. The "+ Tambah" button is
        // ~121dp (12sp text + 16dp icon + 12dp side padding), the
        // spacer 8dp, so the pill gets ~199dp for three tabs — each
        // tab is weight(1f) with 2dp side padding, so nothing can
        // overflow or wrap vertically (the 0.1.0 bug: the button's
        // 24dp default side padding + 15sp text made it ~167dp and
        // the un-weighted tabs needed ~200dp, so "Sesi" wrapped
        // letter-by-letter and the button was clipped).
        //
        // 0.1.3 slimming (user: the bar is still too big and not
        // neat; measured from his screenshot the pill was ~62dp
        // tall): pill padding 6->4dp, tab vertical padding 6->4dp,
        // icon 20->18dp, label 10->9sp, button 52->44dp. New pill
        // height: 4 + (4 + 18 + ~11 + 4) + 4 = ~45dp.
        //
        // 0.1.3c slimming (user 4 Des 02:33 WIB: bottom navbar lebih
        // kecil, mirip ukuran tombol "+ Tambah akun"): pill padding
        // 4->3dp, tab padding 4->3dp, icon 18->16dp, button 44->40dp
        // (teks 12->11sp, ikon 16->14dp). Pill baru ~37dp vs tombol
        // 40dp — sejajar. Label dikasih lineHeight == fontSize supaya
        // kotak teksnya tidak 24sp (default Material 3) — itu yang
        // bikin ikon kelihatan jauh dari teks; sekarang ikon nempel
        // ke huruf label.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(LocalMusePalette.current.background)
                .padding(start = 16.dp, end = 16.dp, top = 2.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(50))
                    .background(MuseColors.Ink)
                    .padding(3.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                NavTab(
                    label = getString(R.string.tab_accounts),
                    icon = Icons.Filled.Group,
                    badge = "$accountCount",
                    selected = tab == Tab.ACCOUNTS,
                    onClick = { onTab(Tab.ACCOUNTS) },
                    modifier = Modifier.weight(1f),
                )
                // 0.1.4 (user 4 Des 03:47 WIB): Sesi pindah ke tengah,
                // Monitor diganti Pengaturan di kanan — Akun / Sesi /
                // Pengaturan. Ikon Pengaturan = roda gerigi (Settings).
                NavTab(
                    label = getString(R.string.tab_sessions),
                    icon = Icons.Filled.GridView,
                    badge = "$openCount",
                    selected = tab == Tab.SESSIONS,
                    onClick = { onTab(Tab.SESSIONS) },
                    modifier = Modifier.weight(1f),
                )
                NavTab(
                    label = getString(R.string.tab_settings),
                    icon = Icons.Filled.Settings,
                    badge = null,
                    selected = tab == Tab.SETTINGS,
                    onClick = { onTab(Tab.SETTINGS) },
                    modifier = Modifier.weight(1f),
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Button(
                onClick = onAdd,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MuseColors.Gold,
                    contentColor = MuseColors.TextDark,
                ),
                shape = RoundedCornerShape(50),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(
                    horizontal = 12.dp,
                    vertical = 0.dp,
                ),
                modifier = Modifier.height(40.dp),
            ) {
                Icon(
                    Icons.Filled.Add,
                    contentDescription = null,
                    modifier = Modifier.size(14.dp),
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = getString(R.string.add_account),
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.sp,
                    maxLines = 1,
                )
            }
        }
    }

    @Composable
    private fun NavTab(
        label: String,
        icon: androidx.compose.ui.graphics.vector.ImageVector,
        // Null = no badge (Pengaturan tab has none).
        badge: String?,
        selected: Boolean,
        onClick: () -> Unit,
        modifier: Modifier = Modifier,
    ) {
        Column(
            modifier = modifier
                .clip(RoundedCornerShape(50))
                .then(if (selected) Modifier.background(MuseColors.Cream) else Modifier)
                .clickable { onClick() }
                .padding(horizontal = 2.dp, vertical = 3.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box {
                Icon(
                    icon,
                    contentDescription = label,
                    tint = if (selected) MuseColors.TextDark else Color.White,
                    modifier = Modifier.size(16.dp),
                )
                // 0.1.3 badge fix. The 0.1.2 badge (14dp circle,
                // offset (10,-6)dp, 7sp text) rendered its digits at
                // the BOTTOM edge of the circle, spilling out below
                // it — measured from the user's screenshot: the
                // "OK" glyphs sit ~4dp below the circle centre, so
                // the badge looks half-cut and is barely readable.
                // Cause: the Text inherited Material 3's default
                // text style (bodyLarge, 24sp line height) — only
                // the font size was overridden, so the Text box was
                // 24dp tall inside a 14dp badge and the glyphs
                // landed low. Fix: explicit lineHeight == fontSize
                // so the Text box is exactly the glyph height and
                // centres properly; bigger circle (16dp) and text
                // (8sp) so it is actually readable.
                //
                // 0.1.3d: badge dikecilin lagi (user 4 Des 02:58 WIB:
                // "ukuran tulisan + bulatannya kecilin sedikit lgi
                // biar gak kepotong atasnya"). Badge 16dp -> 14dp,
                // teks 8sp -> 7sp, offset (12,-5)dp -> (12,-4)dp.
                // Atas badge sekarang 2dp di bawah tepi pill
                // (pill 3dp + tab 3dp - 4dp offset) — tidak mepet
                // tepi lagi, jadi tidak kelihatan kepotong.
                // Tepi kiri badge di x=12dp pada ikon 16dp — cuma
                // pojok kanan-atas ikon yang tersentuh.
                if (!badge.isNullOrEmpty()) {
                    Box(
                        modifier = Modifier
                            .offset(x = 12.dp, y = (-4).dp)
                            .size(14.dp)
                            .clip(CircleShape)
                            .background(MuseColors.Gold),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = badge,
                            fontSize = 7.sp,
                            lineHeight = 7.sp,
                            fontWeight = FontWeight.Bold,
                            color = MuseColors.TextDark,
                        )
                    }
                }
            }
            // Label: lineHeight == fontSize (0.1.3c, user 4 Des 02:33 WIB:
            // ikon kelihatan jauh dari teks). Tanpa ini, Text mewarisi
            // lineHeight default Material 3 (24sp) — kotak teks 24dp
            // dengan glyph 9sp di tengahnya, jadi ada ~7dp ruang kosong
            // antara ikon dan huruf. Sekarang ikon nempel ke label.
            // 0.1.3d: label 9sp -> 8sp (user 4 Des 02:58 WIB).
            Text(
                text = label,
                fontSize = 8.sp,
                lineHeight = 8.sp,
                maxLines = 1,
                softWrap = false,
                color = if (selected) MuseColors.TextDark else Color.White,
            )
        }
    }

    @Composable
    private fun NameDialog(
        title: String,
        initial: String,
        onDismiss: () -> Unit,
        onSave: (String) -> Unit,
    ) {
        val palette = LocalMusePalette.current
        var name by remember { mutableStateOf(initial) }
        AlertDialog(
            onDismissRequest = onDismiss,
            // Theme-aware colours (0.1.6): card surface + text from
            // the palette, so the dialog follows light/dark.
            containerColor = palette.card,
            titleContentColor = palette.text,
            textContentColor = palette.text,
            title = { Text(text = title) },
            text = {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(text = getString(R.string.account_name_label)) },
                    placeholder = { Text(text = getString(R.string.account_name_hint)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    if (name.isBlank()) {
                        Toast.makeText(
                            this,
                            R.string.account_name_empty,
                            Toast.LENGTH_SHORT,
                        ).show()
                    } else {
                        onSave(name.trim())
                    }
                }) {
                    Text(text = getString(R.string.save))
                }
            },
            dismissButton = {
                TextButton(onClick = onDismiss) {
                    Text(text = getString(R.string.cancel))
                }
            },
        )
    }
}
