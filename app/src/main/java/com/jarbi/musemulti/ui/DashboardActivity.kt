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
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.MoreVert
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.lifecycle.lifecycleScope
import com.jarbi.musemulti.BuildConfig
import com.jarbi.musemulti.R
import com.jarbi.musemulti.data.Account
import com.jarbi.musemulti.data.AccountStore
import com.jarbi.musemulti.data.Slots
import com.jarbi.musemulti.i18n.LocaleHelper
import com.jarbi.musemulti.theme.FaunaPro
import com.jarbi.musemulti.theme.MuseColors
import com.jarbi.musemulti.theme.MuseMultiTheme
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

        // Status bar biru soft mengikuti warna biru lainnya
        // (user 4 Des 02:33 WIB: yang ditunjuk panah di screenshot —
        // ternyata status bar-nya, bukan pill LIVE). Dulu teal/hijau
        // #14685A seperti mockup awal; sekarang #3A7CA5. Ikon status
        // bar tetap putih (terang di atas biru).
        window.statusBarColor = android.graphics.Color.parseColor("#3A7CA5")
        window.navigationBarColor = android.graphics.Color.parseColor("#F7F3E8")
        WindowCompat.getInsetsController(window, window.decorView)
            .isAppearanceLightStatusBars = false

        setContent {
            MuseMultiTheme {
                DashboardScreen()
            }
        }
        maybeAskNotificationPermission()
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

    private fun maybeAskNotificationPermission() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        if (ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
        ) return
        val prefs = getSharedPreferences("muse_multi", MODE_PRIVATE)
        if (prefs.getBoolean("notif_asked", false)) return
        prefs.edit().putBoolean("notif_asked", true).apply()
        permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    @Composable
    private fun DashboardScreen() {
        val accounts by accountsFlow.collectAsState()
        var tab by remember { mutableStateOf(Tab.ACCOUNTS) }
        var filter by remember { mutableStateOf(Filter.ALL) }
        var now by remember { mutableStateOf(System.currentTimeMillis()) }
        var addDialog by remember {
            mutableStateOf(intent.getBooleanExtra(EXTRA_OPEN_ADD, false))
        }
        var renameFor by remember { mutableStateOf<Account?>(null) }
        var deleteFor by remember { mutableStateOf<Account?>(null) }
        var menuFor by remember { mutableStateOf<Int?>(null) }

        // Live clock, one tick per second.
        LaunchedEffect(Unit) {
            while (true) {
                delay(1_000)
                now = System.currentTimeMillis()
            }
        }

        val filtered = when (filter) {
            Filter.ALL -> accounts
            Filter.ACTIVE -> accounts.filter { it.isActive }
            Filter.NEW -> accounts.filter { it.isNew }
        }
        val openCount = accounts.count { it.isOpenNow(now) }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MuseColors.Cream),
        ) {
            LazyColumn(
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
                item { HeaderRow(now) }
                item { HeroCard(onRefresh = { reload() }) }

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
                        if (filtered.isEmpty()) {
                            item { EmptyState(onAdd = { addDialog = true }) }
                        } else {
                            items(filtered, key = { it.slot }) { account ->
                                AccountCard(
                                    account = account,
                                    now = now,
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
                                            reload()
                                        }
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
                                    color = MuseColors.TextMuted,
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
                            color = MuseColors.PinkDeep,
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
    private fun HeaderRow(now: Long) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = getString(R.string.console_label),
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 2.sp,
                color = MuseColors.TextDark,
            )
            // LIVE pill — KEMBALI ke warna awal (krem) per user
            // 4 Des 02:54 WIB ("live nya balikin ke warna awal").
            // Sempat diganti biru karena panah di screenshot dikira
            // menunjuk pill ini — ternyata yang ditunjuk panah adalah
            // status bar (hijau), yang sekarang sudah dibirukan.
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(MuseColors.GoldSoft)
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(MuseColors.Blue),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "${getString(R.string.live_label)} • ${formatClock(now)}",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = MuseColors.TextDark,
                )
            }
        }
    }

    @Composable
    private fun HeroCard(onRefresh: () -> Unit) {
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
            // Refresh button. Smaller per user 4 Des 02:56 WIB
            // (was 46dp + 24dp icon): 36dp + 18dp icon.
            // Stays black (user 4 Des 02:01 WIB): dark border + dark icon.
            IconButton(
                onClick = onRefresh,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(16.dp)
                    .size(36.dp)
                    .border(2.dp, MuseColors.TextDark, CircleShape),
            ) {
                Icon(
                    Icons.Filled.Refresh,
                    contentDescription = getString(R.string.refresh),
                    tint = MuseColors.TextDark,
                    modifier = Modifier.size(18.dp),
                )
            }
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
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = title,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                color = MuseColors.TextDark,
            )
            Box(
                modifier = Modifier
                    .border(1.dp, MuseColors.SurfaceMuted, RoundedCornerShape(50))
                    .background(Color.White, RoundedCornerShape(50))
                    .padding(horizontal = 12.dp, vertical = 5.dp),
            ) {
                Text(text = pill, fontSize = 12.sp, color = MuseColors.TextDark)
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
        account: Account,
        now: Long,
        menuOpen: Boolean,
        onMenuOpen: () -> Unit,
        onMenuClose: () -> Unit,
        onChangePhoto: () -> Unit,
        onRemovePhoto: () -> Unit,
        onRename: () -> Unit,
        onToggleMute: () -> Unit,
        onDelete: () -> Unit,
        onOpen: () -> Unit,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .shadow(2.dp, RoundedCornerShape(24.dp))
                .clip(RoundedCornerShape(24.dp))
                .background(Color.White)
                .combinedClickable(
                    onClick = onOpen,
                    onLongClick = onMenuOpen,
                )
                .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 0.dp),
        ) {
            Row(verticalAlignment = Alignment.Top) {
                // Avatar: custom photo when set, else initials.
                AccountAvatar(
                    account = account,
                    store = store,
                    size = 56.dp,
                    cornerRadius = 16.dp,
                    fontSize = 20,
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = account.name,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            color = MuseColors.TextDark,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        if (account.unread > 0) {
                            Spacer(modifier = Modifier.width(6.dp))
                            Box(
                                modifier = Modifier
                                    .size(22.dp)
                                    .clip(CircleShape)
                                    .background(MuseColors.Gold),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = "${account.unread}",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MuseColors.TextDark,
                                )
                            }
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
                        account.tokenPercent?.let { pct ->
                            StatusPill(
                                text = getString(R.string.token_short, pct),
                                background = MuseColors.PillGreyBg,
                                foreground = MuseColors.PillGreyText,
                                dot = false,
                            )
                        }
                    }
                }
                Box {
                    IconButton(onClick = onMenuOpen, modifier = Modifier.size(36.dp)) {
                        Icon(
                            Icons.Filled.MoreVert,
                            contentDescription = getString(R.string.account_options),
                            tint = MuseColors.TextDark,
                        )
                    }
                    DropdownMenu(
                        expanded = menuOpen,
                        onDismissRequest = onMenuClose,
                    ) {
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
                                    color = MuseColors.PinkDeep,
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
                    .background(MuseColors.Cream)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = getString(R.string.opened_count, account.openCount),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = MuseColors.TextDark,
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Icon(
                            Icons.Filled.Schedule,
                            contentDescription = null,
                            tint = MuseColors.TextMuted,
                            modifier = Modifier.size(15.dp),
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = relativeShort(account.lastOpenedAt, now),
                            fontSize = 13.sp,
                            color = MuseColors.TextDark,
                        )
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = if (account.lastOpenedAt == null) {
                            "muse.ai • ${getString(R.string.last_opened_never)}"
                        } else {
                            getString(
                                R.string.opened_on,
                                formatOpenedAt(account.lastOpenedAt),
                            )
                        },
                        fontSize = 12.sp,
                        color = MuseColors.TextMuted,
                    )
                }
                Button(
                    onClick = onOpen,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MuseColors.Blue,
                        contentColor = Color.White,
                    ),
                    shape = RoundedCornerShape(50),
                ) {
                    Text(text = getString(R.string.open), fontSize = 14.sp)
                    Spacer(modifier = Modifier.width(6.dp))
                    Icon(
                        Icons.Filled.OpenInNew,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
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

    @Composable
    private fun StatusPill(
        text: String,
        background: Color,
        foreground: Color,
        dot: Boolean,
    ) {
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .background(background)
                .padding(horizontal = 9.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (dot) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(foreground),
                )
                Spacer(modifier = Modifier.width(5.dp))
            }
            Text(text = text, fontSize = 11.sp, color = foreground)
        }
    }

    @Composable
    private fun SettingsLanguageCard(
        current: String,
        onSelect: (String) -> Unit,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(Color.White)
                .padding(14.dp),
        ) {
            Text(
                text = getString(R.string.settings_language),
                fontWeight = FontWeight.Bold,
                color = MuseColors.TextDark,
            )
            Text(
                text = getString(R.string.settings_language_desc),
                fontSize = 12.sp,
                color = MuseColors.TextMuted,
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
                        color = MuseColors.TextDark,
                    )
                    // Radio: gold ring + filled dot when selected.
                    Box(
                        modifier = Modifier
                            .size(20.dp)
                            .clip(CircleShape)
                            .border(
                                2.dp,
                                if (selected) MuseColors.Gold else MuseColors.PillGreyBg,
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
        val open = account.isOpenNow(now)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(Color.White)
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = account.name,
                    fontWeight = FontWeight.Bold,
                    color = MuseColors.TextDark,
                )
                Text(
                    text = if (open) {
                        getString(R.string.session_open_now)
                    } else {
                        getString(R.string.session_closed)
                    },
                    fontSize = 12.sp,
                    color = if (open) MuseColors.PillBlueText else MuseColors.TextMuted,
                )
                Text(
                    text = formatOpenedLine(this@DashboardActivity, account.lastOpenedAt),
                    fontSize = 12.sp,
                    color = MuseColors.TextMuted,
                )
            }
            TextButton(onClick = onOpen) {
                Text(text = getString(R.string.open), color = MuseColors.Blue)
            }
            TextButton(onClick = onClose) {
                Text(text = getString(R.string.close_session), color = MuseColors.PinkDeep)
            }
        }
    }

    @Composable
    private fun EmptyState(onAdd: () -> Unit) {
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
                color = MuseColors.TextDark,
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = getString(R.string.empty_body),
                fontSize = 14.sp,
                color = MuseColors.TextMuted,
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
                .background(MuseColors.Cream)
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
        var name by remember { mutableStateOf(initial) }
        AlertDialog(
            onDismissRequest = onDismiss,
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
