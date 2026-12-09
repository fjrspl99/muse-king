package com.jarbi.musemulti.session

import android.annotation.SuppressLint
import android.app.AlertDialog
import android.app.DownloadManager
import android.content.BroadcastReceiver
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.net.http.SslError
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.text.TextUtils
import android.view.Gravity
import android.view.Menu
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.webkit.CookieManager
import android.webkit.DownloadListener
import android.webkit.SslErrorHandler
import android.webkit.URLUtil
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.PopupMenu
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.graphics.drawable.RoundedBitmapDrawableFactory
import androidx.lifecycle.lifecycleScope
import androidx.webkit.JavaScriptReplyProxy
import androidx.webkit.WebMessageCompat
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import com.jarbi.musemulti.R
import com.jarbi.musemulti.data.Account
import com.jarbi.musemulti.data.AccountStore
import com.jarbi.musemulti.data.AccountTints
import com.jarbi.musemulti.data.SessionActivityExtras
import com.jarbi.musemulti.data.Slots
import com.jarbi.musemulti.i18n.LocaleHelper
import com.jarbi.musemulti.js.JsPayloads
import com.jarbi.musemulti.notify.Notifier
import com.jarbi.musemulti.theme.ThemeModeStore
import com.jarbi.musemulti.ui.DashboardActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import kotlin.math.abs

/**
 * Base session activity. One subclass per slot (see SessionSlots.kt);
 * each subclass runs in its own `:acc_XX` process with its own WebView
 * data directory, so sessions never mix.
 *
 * 0.1.3 RESTRUCTURE — classic Views, not Compose. Why (evidence):
 * 0.1.2 hosted the WebView in a Compose `AndroidView` and the page
 * never rendered on the user's POCO F4: pure black screen, no loading
 * overlay, no error view — yet the page load itself completed (no
 * error ever fired) and the Compose balloon on top rendered fine.
 * The WebView configuration (settings, clients, load order, process
 * suffix) was compared line-by-line with the reference app
 * (MuseMultiAccount v0.22, MuseActivity.kt) and is effectively
 * identical — and the reference renders muse.ai normally on the SAME
 * phone, same GPU, same WebView version. The only remaining
 * difference was the hosting: Compose `AndroidView` inside a
 * `Surface`/`Box` (ours) vs a programmatic WebView in a classic
 * `FrameLayout` with `setContentView` (reference). The phone is in
 * dark mode, so the opaque Compose surface background (near-black)
 * is exactly what the user saw. The WebView's rendered output never
 * composited visibly inside the Compose hierarchy. So the session
 * screen now follows the reference's proven pattern exactly: a
 * programmatic WebView in a FrameLayout, loading/error overlays and
 * the balloon as classic Views added after the WebView (the
 * reference's switch Button proves classic Views draw over a
 * WebView in this structure). No Compose is used in this activity
 * at all. The activity theme follows the saved light/dark mode
 * (ThemeModeStore / Theme.MuseKingSessionDark, 0.1.6) — only the
 * app chrome (loading/error overlays, balloon, popup menu, dialogs)
 * follows the theme; the WebView content (muse.ai) is untouched.
 *
 * The session screen is a FULLSCREEN WebView — no URL bar. The only
 * chrome is a small floating balloon: drag it anywhere, tap it for
 * the account menu (switch account, back to the dashboard, reload)
 * and a "Diagnostik" entry that shows the current URL, load state
 * and a live JS probe, so a future blank screen can be diagnosed
 * from the user's screenshot instead of guessed at.
 *
 * Security rules enforced here:
 * - Injected JS runs ONLY when the current host is muse.ai
 *   ([isMuseAi] is updated by the WebViewClient on every navigation).
 * - Bridges never read document.cookie / localStorage / sessionStorage;
 *   they only receive what the page sends (reply snippet, token %, file
 *   bytes). The cookie check below uses android.webkit.CookieManager
 *   from Kotlin, never injected JS.
 * - 0.1.5 (pentest fixes): the balloon shows a host chip so the user
 *   always sees where they are; off-site navigations go to the system
 *   browser (except the first load's redirect chain); the JS bridges
 *   are WebMessageListeners bound to https://muse.ai by the platform,
 *   so cross-origin iframes cannot call them; muse.ai is certificate
 *   pinned (see res/xml/network_security_config.xml).
 */
open class SessionActivity : ComponentActivity() {

    // Language: wrap the base context so the balloon menu, toasts and
    // dialogs use the saved language (see LocaleHelper).
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(LocaleHelper.wrap(newBase))
    }

    companion object {
        const val MUSE_URL = "https://muse.ai"
        const val MUSE_HOST = "muse.ai"

        /**
         * First-party origins the JS bridges are bound to (0.1.7).
         * auth.muse.ai is the login host — without it the auth page
         * cannot call the bridges and the flow falls out to the
         * system browser. Only Muse's own hosts go here, never a
         * third party.
         */
        val MUSE_ORIGINS: Set<String> = setOf(
            "https://muse.ai",
            "https://auth.muse.ai",
        )

        /** True while any session activity is in the foreground. */
        @Volatile
        var anySessionForeground: Boolean = false
            private set

        // Palette (same hex as theme/MuseColors, as classic color ints).
        // NOTE: 0xFF… literals exceed Int.MAX_VALUE, so they must be
        // narrowed with .toInt() (a plain `const val` would infer Long
        // and every setTextColor/setColor call would fail to compile).
        private val TEAL = 0xFF14685A.toInt()
        private val INK = 0xFF11181A.toInt()
        private val CREAM = 0xFFF7F3E8.toInt()
        private val GOLD = 0xFFF2C230.toInt()
        private val TEXT_DARK = 0xFF1A1E1D.toInt()
        private val TEXT_MUTED = 0xFF6E7268.toInt()
        private val PINK_DEEP = 0xFFC25E7A.toInt()
        private val SURFACE_MUTED = 0xFFEFE9D8.toInt()
        // Dark mode (0.1.6): same hex as theme/MuseColors dark values.
        private val DARK_BG = 0xFF0D1B26.toInt()
        private val DARK_SURFACE_HIGH = 0xFF1B3042.toInt()
        private val DARK_TEXT = 0xFFF2EFE6.toInt()
        private val DARK_MUTED = 0xFFA8B8C4.toInt()
        private val LIGHT_BLUE = 0xFF4A8BB5.toInt()
        // Host chip in the balloon (0.1.5, HIGH-1): muse.ai in soft
        // blue, any other host in amber with a "⚠" prefix.
        private val HOST_OK = 0xFF8FC3E8.toInt()
        private val HOST_WARN = 0xFFFFB84D.toInt()

        private const val MENU_RELOAD = 1001
        private const val MENU_MAIN = 1002
        private const val MENU_ADD = 1003
        private const val MENU_DIAG = 1004

        private const val PREFS_BALLOON = "balloon_pos"
        private const val KEY_POS_X_FRAC = "x_frac"
        private const val KEY_POS_Y_FRAC = "y_frac"

        /**
         * Live JS probe (see [runJsProbe]): asks the page itself whether
         * its JavaScript ran — readyState, whether the Next.js root
         * exists, and the first visible text. If this returns a value,
         * JS is running; if the page stays black while the probe works,
         * the problem is rendering, not JS.
         */
        private const val JS_PROBE = "(function(){try{var r=document.readyState;" +
            "var n=document.getElementById('__next');" +
            "var b=(document.body&&document.body.innerText)?" +
            "document.body.innerText.slice(0,100):'';" +
            "return 'readyState='+r+' | __next='+(n?('ada ('+n.children.length+' anak)')" +
            ":'tidak ada')+' | teks='+JSON.stringify(b);}catch(e)" +
            "{return 'probe gagal: '+e;}})()"
    }

    protected val slot: Int by lazy {
        intent.getIntExtra(SessionActivityExtras.EXTRA_SLOT, 0)
            .takeIf { it in 1..Slots.MAX_SLOTS } ?: 1
    }

    private lateinit var store: AccountStore
    private lateinit var rootLayout: FrameLayout
    private var webView: WebView? = null
    private lateinit var loadingView: View
    private lateinit var progressBar: ProgressBar
    private lateinit var errorView: View
    private lateinit var errorTextView: TextView
    private lateinit var balloonView: LinearLayout
    private lateinit var balloonAvatar: ImageView
    private lateinit var balloonInitials: TextView
    private lateinit var balloonName: TextView
    private lateinit var balloonHost: TextView

    private var accountName: String = ""
    private var accounts: List<Account> = emptyList()

    /** Dark flag this instance was created with (0.1.6 theme). */
    private var appliedDark: Boolean = false

    // Load diagnostics (shown in the balloon menu's Diagnostik dialog).
    private var currentUrl: String = MUSE_URL
    private var loadState: String = ""
    private var lastError: String? = null
    private var jsProbe: String? = null
    private var hasLoadedPage = false
    private var loading = true
    private var loadProgress = 0

    /** Updated by the WebViewClient; gates ALL script injection. */
    @Volatile
    private var isMuseAi: Boolean = false

    private var fileChooserCallback: ValueCallback<Array<Uri>>? = null
    private var heartbeatJob: Job? = null
    private var closeReceiver: BroadcastReceiver? = null
    private var refreshReceiver: BroadcastReceiver? = null

    /**
     * Fresh server-action id for the token stats (0.1.12), captured
     * from the app's own fetchSubscriptionAction call (see
     * shouldInterceptRequest) or loaded from the store (a previous
     * capture). Null = not known yet, the stats uses the built-in
     * default from JsPayloads.
     */
    private var tokenActionId: String? = null
    /** Where tokenActionId came from: 'app', 'saved', or 'def'. */
    private var tokenActionSrc: String = "def"
    /** 10-minute token re-check while the session is in use (0.1.12). */
    private var tokenCheckJob: Job? = null
    // 0.1.12: snapshot token — one stats run per session open, not
    // live. The dashboard shows the stored number until the next open
    // (or an explicit Refresh token), so repeated page loads can't
    // stack POSTs and re-trigger the same server-action error.
    private var tokenSnapshotTaken: Boolean = false
    // 0.1.18: a failed snapshot gets ONE retry 30 s later (see
    // onTokenMessage) — reset on an explicit Refresh token and
    // on a new session open (a fresh activity instance).
    // 0.1.29 (user 9 Des 23:27-23:30 WIB: revert detection to
    // 0.1.18): the 0.1.24 5x retry is reverted to 0.1.18's
    // single retry.
    private var tokenStatsRetried: Boolean = false
    private var tokenStatsRunning: Boolean = false

    /** Balloon drag state (reference technique: touch slop decides tap vs drag). */
    private var dragDownRawX = 0f
    private var dragDownRawY = 0f
    private var dragStartX = 0f
    private var dragStartY = 0f
    private var dragMoved = false

    private val filePickerLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        val callback = fileChooserCallback
        fileChooserCallback = null
        if (callback == null) return@registerForActivityResult
        if (result.resultCode != RESULT_OK) {
            callback.onReceiveValue(null)
            return@registerForActivityResult
        }
        val data = result.data
        val uris = mutableListOf<Uri>()
        data?.clipData?.let { clip ->
            for (i in 0 until clip.itemCount) uris += clip.getItemAt(i).uri
        }
        data?.data?.let { uris += it }
        callback.onReceiveValue(uris.toTypedArray())
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        // Theme (0.1.6): the session chrome follows the saved mode.
        // setTheme() must run before super.onCreate() so the window
        // and the popup menu pick it up. The WebView content itself
        // (muse.ai) is untouched — only the app chrome follows.
        appliedDark = ThemeModeStore.isDark(this)
        if (appliedDark) {
            setTheme(R.style.Theme_MuseKingSessionDark)
        }
        super.onCreate(savedInstanceState)
        loadState = getString(R.string.diag_state_loading)
        store = AccountStore(this)
        refreshAccountState()
        Notifier.ensureChannel(this)
        // 0.1.12: EXTRA_REFRESH_TOKENS needs no handling here — the
        // stats runs once on every page finish, so opening the
        // session IS the refresh.

        // First creation (not a config change / restore): count the open.
        if (savedInstanceState == null) {
            lifecycleScope.launch(Dispatchers.IO) { store.markOpened(slot) }
        }

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                val wv = webView
                if (wv != null && wv.canGoBack()) {
                    wv.goBack()
                } else {
                    finish()
                }
            }
        })

        closeReceiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                if (intent?.getIntExtra(SessionActivityExtras.EXTRA_SLOT, 0) == slot) {
                    finish()
                }
            }
        }
        // 0.1.10: "Refresh token" from the dashboard's ⋮ menu — re-run
        // the stats in the already-open session, in place, without
        // opening a second activity instance.
        refreshReceiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                if (intent?.getIntExtra(SessionActivityExtras.EXTRA_SLOT, 0) == slot) {
                    refreshTokens()
                }
            }
        }
        val refreshFilter = IntentFilter(Slots.ACTION_REFRESH_TOKENS)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(
                refreshReceiver,
                refreshFilter,
                Slots.PERMISSION_REFRESH_TOKENS,
                null,
                Context.RECEIVER_NOT_EXPORTED,
            )
        } else {
            @Suppress("DEPRECATION")
            registerReceiver(
                refreshReceiver,
                refreshFilter,
                Slots.PERMISSION_REFRESH_TOKENS,
                null,
            )
        }
        val filter = IntentFilter(Slots.ACTION_CLOSE_SESSION)
        // 0.1.5 (LOW-3): the close broadcast is guarded by a signature
        // permission, so no other app can force-close a session. (Under
        // the debug key a signature permission is weaker than in a
        // release build, but the impact here is DoS-only and this still
        // blocks arbitrary apps.)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(
                closeReceiver,
                filter,
                Slots.PERMISSION_CLOSE_SESSION,
                null,
                Context.RECEIVER_NOT_EXPORTED,
            )
        } else {
            @Suppress("DEPRECATION")
            registerReceiver(
                closeReceiver,
                filter,
                Slots.PERMISSION_CLOSE_SESSION,
                null,
            )
        }

        // -- Classic view hierarchy (reference pattern): WebView first,
        //    overlays and balloon after it, so they draw on top. --------
        rootLayout = FrameLayout(this)

        val wv = createWebView(this)
        webView = wv
        rootLayout.addView(
            wv,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT,
            ),
        )

        progressBar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            progress = 0
            progressTintList = ColorStateList.valueOf(
                if (appliedDark) LIGHT_BLUE else TEAL,
            )
            progressBackgroundTintList = ColorStateList.valueOf(
                if (appliedDark) DARK_SURFACE_HIGH else SURFACE_MUTED,
            )
            visibility = View.GONE
        }
        rootLayout.addView(
            progressBar,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                dp(3),
            ).apply { gravity = Gravity.TOP },
        )

        loadingView = buildLoadingView()
        rootLayout.addView(
            loadingView,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT,
            ),
        )

        errorView = buildErrorView()
        rootLayout.addView(
            errorView,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT,
            ),
        )

        balloonView = buildBalloon()
        val margin = dp(16)
        rootLayout.addView(
            balloonView,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
            ).apply {
                gravity = Gravity.TOP or Gravity.END
                setMargins(margin, margin, margin, margin)
            },
        )

        setContentView(rootLayout)
        // Restore the balloon's last dragged position (if any); the
        // default (top-right) is what the layout params already give.
        rootLayout.post { restoreBalloonPosition() }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        // A device theme flip while the mode is SYSTEM changes the
        // effective dark flag — recreate so the chrome follows.
        if (ThemeModeStore.isDark(this) != appliedDark) {
            recreate()
            return
        }
        // Rotation changes the screen size — re-apply the saved
        // position (stored as fractions, so it stays proportional).
        if (::rootLayout.isInitialized) {
            rootLayout.post { restoreBalloonPosition() }
        }
    }

    override fun onResume() {
        super.onResume()
        // The theme may have been toggled from the dashboard while
        // this session sat behind it: recreate so the chrome follows
        // (the WebView reloads; the login survives in cookies).
        if (ThemeModeStore.isDark(this) != appliedDark) {
            recreate()
            return
        }
        anySessionForeground = true
        refreshAccountState()
        heartbeatJob = lifecycleScope.launch {
            while (true) {
                delay(30_000)
                launch(Dispatchers.IO) { store.heartbeat(slot) }
            }
        }
        // 0.1.12 (user 9 Des 18:58 WIB): while the session is in
        // continuous use, re-check the tokens every 10 minutes.
        // Snapshot, not live — one stats run per tick. Stops when
        // the user leaves the session (onPause cancels it).
        tokenCheckJob = lifecycleScope.launch {
            while (true) {
                delay(10 * 60 * 1000L)
                runTokenStatsOnce()
            }
        }
    }

    override fun onPause() {
        super.onPause()
        anySessionForeground = false
        heartbeatJob?.cancel()
        tokenCheckJob?.cancel()
        lifecycleScope.launch(Dispatchers.IO) { refreshCookieFlag() }
        // Flush cookies like the reference does when leaving a session,
        // so the login survives if the process is killed.
        CookieManager.getInstance().flush()
    }

    override fun onDestroy() {
        closeReceiver?.let { unregisterReceiver(it) }
        closeReceiver = null
        refreshReceiver?.let { unregisterReceiver(it) }
        refreshReceiver = null
        if (isFinishing) {
            // lifecycleScope is cancelled in onDestroy, so the write must
            // not go through it — a plain thread is fine for this tiny
            // fire-and-forget JSON update.
            val hasCookie = hasSessionCookie()
            Thread {
                try {
                    store.markClosed(slot, hasCookie)
                } catch (_: Exception) {
                }
            }.start()
            webView?.let {
                rootLayout.removeView(it)
                it.destroy()
                webView = null
            }
        }
        super.onDestroy()
    }

    /** Reload the account list + this slot's name/avatar from disk. */
    private fun refreshAccountState() {
        lifecycleScope.launch(Dispatchers.IO) {
            val all = store.loadAll()
            val me = all.firstOrNull { it.slot == slot }
            withContext(Dispatchers.Main) {
                accounts = all
                accountName = me?.name ?: "Muse $slot"
                // 0.1.12: a previously captured action id survives
                // restarts — the stats uses it from the first run.
                // 0.1.17: a stored literal "null" (written by the
                // 0.1.16 optString bug) is not an id — ignore it
                // instead of injecting it into the stats.
                me?.tokenActionId?.takeIf { it.isNotBlank() && it != "null" }?.let {
                    tokenActionId = it
                    tokenActionSrc = "saved"
                }
                refreshBalloon()
            }
        }
    }

    private fun retryLoad() {
        lastError = null
        loading = true
        loadState = getString(R.string.diag_state_loading)
        showLoading()
        // Fresh navigation, not reload(): if the first load never got
        // anywhere, reload() would just re-request about:blank.
        webView?.loadUrl(MUSE_URL)
    }

    private fun switchAccount(targetSlot: Int) {
        if (targetSlot == slot) return
        val intent = Slots.openIntent(this, targetSlot).apply {
            // Reuse the session if it is already open behind this one
            // instead of stacking another instance.
            addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
        }
        startActivity(intent)
    }

    private fun goDashboard(openAdd: Boolean) {
        val intent = Intent(this, DashboardActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP)
            putExtra(DashboardActivity.EXTRA_OPEN_ADD, openAdd)
        }
        startActivity(intent)
        finish()
    }

    // -- Classic overlay views -------------------------------------------

    /** Full-screen loading state: spinner + text (theme-aware). */
    private fun buildLoadingView(): View {
        val box = FrameLayout(this).apply {
            setBackgroundColor(if (appliedDark) DARK_BG else Color.WHITE)
        }
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
        }
        val spinner = ProgressBar(this).apply {
            indeterminateTintList = ColorStateList.valueOf(
                if (appliedDark) LIGHT_BLUE else TEAL,
            )
        }
        val text = TextView(this).apply {
            setText(R.string.session_loading)
            textSize = 14f
            setTextColor(if (appliedDark) DARK_MUTED else TEXT_MUTED)
            gravity = Gravity.CENTER
        }
        col.addView(spinner, LinearLayout.LayoutParams(dp(48), dp(48)))
        col.addView(
            text,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply { topMargin = dp(12) },
        )
        box.addView(
            col,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
            ).apply { gravity = Gravity.CENTER },
        )
        return box
    }

    /** Full-screen load failure: what happened + Retry (theme-aware). */
    private fun buildErrorView(): View {
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setBackgroundColor(if (appliedDark) DARK_BG else Color.WHITE)
            setPadding(dp(24), dp(24), dp(24), dp(24))
            visibility = View.GONE
        }
        val icon = ImageView(this).apply {
            setImageResource(android.R.drawable.ic_dialog_alert)
            setColorFilter(PINK_DEEP)
        }
        val title = TextView(this).apply {
            setText(R.string.session_error_title)
            textSize = 18f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(if (appliedDark) DARK_TEXT else TEXT_DARK)
            gravity = Gravity.CENTER
        }
        errorTextView = TextView(this).apply {
            textSize = 14f
            setTextColor(if (appliedDark) DARK_MUTED else TEXT_MUTED)
            gravity = Gravity.CENTER
        }
        val retry = Button(this).apply {
            setText(R.string.session_retry)
            setTextColor(Color.WHITE)
            textSize = 14f
            typeface = Typeface.DEFAULT_BOLD
            background = GradientDrawable().apply {
                setColor(if (appliedDark) LIGHT_BLUE else TEAL)
                cornerRadius = dp(25).toFloat()
            }
            setPadding(dp(24), dp(12), dp(24), dp(12))
            setOnClickListener { retryLoad() }
        }
        col.addView(icon, LinearLayout.LayoutParams(dp(48), dp(48)))
        col.addView(
            title,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply { topMargin = dp(12) },
        )
        col.addView(
            errorTextView,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply { topMargin = dp(8) },
        )
        col.addView(
            retry,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply { topMargin = dp(16) },
        )
        return col
    }

    private fun showLoading() {
        loadingView.visibility = View.VISIBLE
        errorView.visibility = View.GONE
        progressBar.visibility = View.GONE
    }

    private fun showError(message: String) {
        loadingView.visibility = View.GONE
        errorTextView.text = message
        errorView.visibility = View.VISIBLE
        progressBar.visibility = View.GONE
    }

    private fun hideOverlays() {
        loadingView.visibility = View.GONE
        errorView.visibility = View.GONE
        updateProgressBar()
    }

    /** Thin progress bar only for later full navigations. */
    private fun updateProgressBar() {
        if (loading && hasLoadedPage && lastError == null) {
            progressBar.visibility = View.VISIBLE
            progressBar.progress = loadProgress
        } else {
            progressBar.visibility = View.GONE
        }
    }

    // -- Balloon (classic View, reference technique) ----------------------

    /**
     * Dark pill with the account avatar + name + "▾", top-right by
     * default. Same idea as the reference app's switch pill: tap opens
     * the account menu, drag moves it. Drag vs tap follows the
     * reference exactly — a press that moves past the system touch
     * slop is a drag, anything less is a tap. The position is stored
     * as a fraction of the screen size, so it survives reopening the
     * session and rotation.
     */
    private fun buildBalloon(): LinearLayout {
        val pill = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = GradientDrawable().apply {
                // Ink at 92% alpha, like the reference's pill.
                setColor(Color.parseColor("#EB11181A"))
                cornerRadius = dp(24).toFloat()
            }
            elevation = dp(6).toFloat()
            setPadding(dp(12), dp(8), dp(12), dp(8))
            setOnTouchListener { v, event -> onBalloonTouch(v, event) }
        }

        // Avatar: custom photo when set, else the account initials.
        val avatarBox = FrameLayout(this)
        balloonAvatar = ImageView(this).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            visibility = View.GONE
        }
        balloonInitials = TextView(this).apply {
            gravity = Gravity.CENTER
            typeface = Typeface.DEFAULT_BOLD
            textSize = 10f
        }
        avatarBox.addView(
            balloonAvatar,
            FrameLayout.LayoutParams(dp(24), dp(24)),
        )
        avatarBox.addView(
            balloonInitials,
            FrameLayout.LayoutParams(dp(24), dp(24)),
        )
        pill.addView(avatarBox)

        balloonName = TextView(this).apply {
            text = accountName
            textSize = 13f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
            maxLines = 1
        }
        pill.addView(
            balloonName,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply { leftMargin = dp(6) },
        )
        // 0.1.5 (HIGH-1): host chip — the user always sees which site
        // the WebView is on, since there is no URL bar. muse.ai shows
        // in soft blue; any other host shows in amber with a "⚠".
        balloonHost = TextView(this).apply {
            textSize = 10f
            typeface = Typeface.MONOSPACE
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            maxWidth = dp(160)
            setTextColor(HOST_OK)
        }
        pill.addView(
            balloonHost,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply { leftMargin = dp(6) },
        )
        refreshHostChip()
        pill.addView(
            TextView(this).apply {
                text = " ▾"
                textSize = 13f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(Color.WHITE)
            },
        )
        return pill
    }

    /** Host chip text + colour from the current URL (0.1.5, HIGH-1). */
    private fun refreshHostChip() {
        if (!::balloonHost.isInitialized) return
        val host = try {
            Uri.parse(currentUrl).host
        } catch (_: Exception) {
            null
        } ?: ""
        // 0.1.8: trusted login hosts show no warning — auth.meta.com
        // is a normal login step, not a suspicious site (user 9 Des
        // 18:05 WIB: the yellow warning on the login page). Anything
        // else off-site still gets the ⚠ + warn colour.
        val trusted = isMuseHost(currentUrl) || isLoginHost(currentUrl)
        balloonHost.text = if (trusted) host else "⚠ $host"
        balloonHost.setTextColor(if (trusted) HOST_OK else HOST_WARN)
    }

    /** Avatar photo or initials in the balloon, from current state. */
    private fun refreshBalloon() {
        balloonName.text = accountName
        refreshHostChip()
        val me = accounts.firstOrNull { it.slot == slot }
        val tint = AccountTints.TINTS[(me?.tint ?: 0) % AccountTints.TINTS.size]
        val bitmap = me?.let { store.loadAvatarBitmap(this, it.avatarPath) }
        if (bitmap != null) {
            // Foto balloon BULAT (user 4 Des 03:00 WIB: "foto yang di
            // balloon dibikin bulat jangan kotak"). Dulu cornerRadius
            // 12dp — tapi radius itu dihitung dalam piksel bitmap
            // (512px), bukan ukuran tampil (24dp), jadi setelah
            // CENTER_CROP yang kelihatan cuma kotak sudut sedikit
            // membulat. isCircular = true bikin lingkaran sempurna
            // berapa pun ukuran bitmap-nya. (Kartu akun tetap kotak
            // membulat seperti mockup — cuma balloon yang bulat.)
            val drawable = RoundedBitmapDrawableFactory.create(resources, bitmap)
            drawable.isCircular = true
            balloonAvatar.setImageDrawable(drawable)
            balloonAvatar.visibility = View.VISIBLE
            balloonInitials.visibility = View.GONE
        } else {
            balloonAvatar.visibility = View.GONE
            balloonInitials.visibility = View.VISIBLE
            balloonInitials.text = me?.initials ?: "?"
            balloonInitials.background = GradientDrawable().apply {
                setColor(tint.background.toInt())
                cornerRadius = dp(12).toFloat()
            }
            balloonInitials.setTextColor(tint.foreground.toInt())
        }
    }

    private fun onBalloonTouch(v: View, event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                dragDownRawX = event.rawX
                dragDownRawY = event.rawY
                dragStartX = v.x
                dragStartY = v.y
                dragMoved = false
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                val dx = event.rawX - dragDownRawX
                val dy = event.rawY - dragDownRawY
                val slop = ViewConfiguration.get(this).scaledTouchSlop
                if (!dragMoved && (abs(dx) > slop || abs(dy) > slop)) {
                    dragMoved = true
                }
                if (dragMoved) {
                    val parent = v.parent as View
                    val maxX = (parent.width - v.width).toFloat().coerceAtLeast(0f)
                    val maxY = (parent.height - v.height).toFloat().coerceAtLeast(0f)
                    v.x = (dragStartX + dx).coerceIn(0f, maxX)
                    v.y = (dragStartY + dy).coerceIn(0f, maxY)
                }
                return true
            }
            MotionEvent.ACTION_UP -> {
                if (!dragMoved) {
                    showBalloonMenu()
                } else {
                    saveBalloonPosition()
                }
                return true
            }
            MotionEvent.ACTION_CANCEL -> return true
            else -> return false
        }
    }

    private fun saveBalloonPosition() {
        if (!::rootLayout.isInitialized || !::balloonView.isInitialized) return
        val w = rootLayout.width
        val h = rootLayout.height
        if (w <= 0 || h <= 0) return
        getSharedPreferences(PREFS_BALLOON, Context.MODE_PRIVATE).edit()
            .putFloat(KEY_POS_X_FRAC, balloonView.x / w)
            .putFloat(KEY_POS_Y_FRAC, balloonView.y / h)
            .apply()
    }

    private fun restoreBalloonPosition() {
        if (!::rootLayout.isInitialized || !::balloonView.isInitialized) return
        val w = rootLayout.width
        val h = rootLayout.height
        if (w <= 0 || h <= 0) return
        val prefs = getSharedPreferences(PREFS_BALLOON, Context.MODE_PRIVATE)
        if (!prefs.contains(KEY_POS_X_FRAC)) return
        val fx = prefs.getFloat(KEY_POS_X_FRAC, 1f).coerceIn(0f, 1f)
        val fy = prefs.getFloat(KEY_POS_Y_FRAC, 0f).coerceIn(0f, 1f)
        val maxX = (w - balloonView.width).toFloat().coerceAtLeast(0f)
        val maxY = (h - balloonView.height).toFloat().coerceAtLeast(0f)
        balloonView.x = (fx * w).coerceIn(0f, maxX)
        balloonView.y = (fy * h).coerceIn(0f, maxY)
    }

    private fun showBalloonMenu() {
        val popup = PopupMenu(this, balloonView)
        accounts.forEachIndexed { index, account ->
            // Current account marker: ➤ (user 4 Des 03:21 WIB — was ✓).
            val label = if (account.slot == slot) "➤ ${account.name}" else account.name
            popup.menu.add(Menu.NONE, index, Menu.NONE, label)
        }
        if (accounts.isNotEmpty()) {
            // Menu items as resources so they follow the app language
            // (0.1.4). "Reload" follows the language too since 0.1.5
            // (user 4 Des 04:29 WIB, reversing the 03:26 WIB rule).
            popup.menu.add(Menu.NONE, MENU_MAIN, Menu.NONE, getString(R.string.menu_main))
            popup.menu.add(Menu.NONE, MENU_ADD, Menu.NONE, getString(R.string.menu_add))
            popup.menu.add(Menu.NONE, MENU_RELOAD, Menu.NONE, getString(R.string.menu_reload))
            // Diagnostik entry REMOVED (user 4 Des 03:21 WIB) — the
            // WebView now loads fine, so the entry is no longer needed.
            // showDiagnosticsDialog() is kept below for debugging and
            // can be re-added to the menu in one line if the WebView
            // ever goes blank again.
        }
        popup.setOnMenuItemClickListener { item ->
            when (item.itemId) {
                MENU_RELOAD -> {
                    retryLoad()
                    true
                }
                MENU_MAIN -> {
                    goDashboard(false)
                    true
                }
                MENU_ADD -> {
                    goDashboard(true)
                    true
                }
                // MENU_DIAG branch removed with the menu entry (user
                // 4 Des 03:21 WIB); see the note above.
                else -> {
                    val target = accounts.getOrNull(item.itemId)
                    if (target != null) {
                        switchAccount(target.slot)
                        true
                    } else {
                        false
                    }
                }
            }
        }
        popup.show()
    }

    /** Diagnostics dialog: URL + load state + last error + JS probe. */
    private fun showDiagnosticsDialog() {
        val message = StringBuilder()
            .append(getString(R.string.diag_url)).append(": ").append(currentUrl).append("\n")
            .append(getString(R.string.diag_status)).append(": ").append(loadState).append("\n")
            .append(getString(R.string.diag_error)).append(": ")
            .append(lastError ?: getString(R.string.diag_none)).append("\n")
            .append(getString(R.string.diag_js)).append(": ")
            .append(jsProbe ?: getString(R.string.diag_not_run))
            .toString()
        AlertDialog.Builder(this)
            .setTitle(R.string.diag_title)
            .setMessage(message)
            .setPositiveButton(R.string.diag_close, null)
            .setNeutralButton(R.string.diag_reload) { _, _ -> retryLoad() }
            .show()
    }

    /** Ask the page itself whether its JS ran (see JS_PROBE). */
    private fun runJsProbe() {
        val wv = webView ?: return
        wv.evaluateJavascript(JS_PROBE) { result ->
            jsProbe = result
                ?.trim()
                ?.removeSurrounding("\"")
                ?.replace("\\\"", "\"")
        }
    }

    // -- WebView -----------------------------------------------------------

    @SuppressLint("SetJavaScriptEnabled")
    private fun createWebView(context: Context): WebView {
        val wv = WebView(context)
        webView = wv
        wv.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            databaseEnabled = true
            cacheMode = WebSettings.LOAD_DEFAULT
            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            setSupportMultipleWindows(false)
            // 0.1.5 (LOW-6): the app never needs file:// or content://
            // access — leave both off so a stray file:// navigation
            // cannot load local files into the WebView.
            allowFileAccess = false
            allowContentAccess = false
            // Keep the default user agent (sites break when it is spoofed).
        }
        // First-party cookies on (the default); third-party cookies left
        // at the default too, like the reference — muse.ai's auth flow
        // may need them, and the reference renders fine with them on.
        CookieManager.getInstance().setAcceptCookie(true)

        // 0.1.5 (MEDIUM-1): the bridges are WebMessageListeners bound
        // by the platform to MUSE_ORIGINS only (muse.ai + auth.muse.ai).
        // With the old addJavascriptInterface, scripts in ANY frame of
        // a muse.ai page — including cross-origin iframes — could call
        // the bridges; now the platform rejects other origins outright.
        // If the WebView is too old for listeners, the features
        // degrade gracefully: the JS payloads' try/catch swallows the
        // missing object. (The isMuseAi check in each handler stays as
        // defense in depth.)
        if (WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER)) {
            WebViewCompat.addWebMessageListener(
                wv, "MuseReplyBridge", MUSE_ORIGINS,
                object : WebViewCompat.WebMessageListener {
                    override fun onPostMessage(
                        view: WebView,
                        message: WebMessageCompat,
                        sourceOrigin: Uri,
                        isMainFrame: Boolean,
                        replyProxy: JavaScriptReplyProxy,
                    ) {
                        onReplyMessage(message.data)
                    }
                },
            )
            WebViewCompat.addWebMessageListener(
                wv, "MuseDownloadBridge", MUSE_ORIGINS,
                object : WebViewCompat.WebMessageListener {
                    override fun onPostMessage(
                        view: WebView,
                        message: WebMessageCompat,
                        sourceOrigin: Uri,
                        isMainFrame: Boolean,
                        replyProxy: JavaScriptReplyProxy,
                    ) {
                        onDownloadMessage(message.data)
                    }
                },
            )
            WebViewCompat.addWebMessageListener(
                wv, "MuseTokenBridge", MUSE_ORIGINS,
                object : WebViewCompat.WebMessageListener {
                    override fun onPostMessage(
                        view: WebView,
                        message: WebMessageCompat,
                        sourceOrigin: Uri,
                        isMainFrame: Boolean,
                        replyProxy: JavaScriptReplyProxy,
                    ) {
                        onTokenMessage(message.data)
                    }
                },
            )
        }

        wv.webViewClient = object : WebViewClient() {
            override fun onPageStarted(view: WebView, url: String, favicon: android.graphics.Bitmap?) {
                isMuseAi = isMuseHost(url)
                currentUrl = url
                refreshHostChip()
                loadState = getString(R.string.diag_state_loading)
                loading = true
                loadProgress = 0
                lastError = null
                showLoading()
            }

            override fun onPageFinished(view: WebView, url: String) {
                isMuseAi = isMuseHost(url)
                currentUrl = url
                refreshHostChip()
                loadState = getString(R.string.diag_state_done)
                loading = false
                loadProgress = 100
                hasLoadedPage = true
                hideOverlays()
                runJsProbe()
                if (isMuseAi) {
                    view.evaluateJavascript(JsPayloads.REPLY_WATCHER, null)
                    // 0.1.12: snapshot, not live. onPageFinished also
                    // fires on every in-session navigation, and the old
                    // 3 s + 8 s re-runs stacked a POST per finish — each
                    // one re-hitting the same failing server action.
                    // One run per open: the number is computed once,
                    // stored, and shown as-is until the next open (or
                    // an explicit Refresh token, which resets the flag).
                    if (!tokenSnapshotTaken) {
                        runTokenStatsOnce()
                    }
                }
            }

            override fun onReceivedError(
                view: WebView,
                request: WebResourceRequest,
                error: WebResourceError,
            ) {
                if (!request.isForMainFrame) return
                loading = false
                loadState = getString(R.string.diag_state_failed)
                lastError = "${error.description} (${error.errorCode})"
                showError(lastError!!)
            }

            override fun onReceivedHttpError(
                view: WebView,
                request: WebResourceRequest,
                errorResponse: WebResourceResponse,
            ) {
                if (!request.isForMainFrame) return
                loading = false
                loadState = getString(R.string.diag_state_failed)
                lastError = getString(
                    R.string.session_error_http,
                    errorResponse.statusCode,
                )
                showError(lastError!!)
            }

            override fun onReceivedSslError(
                view: WebView,
                handler: SslErrorHandler,
                error: SslError,
            ) {
                handler.cancel()
                loading = false
                loadState = getString(R.string.diag_state_failed)
                lastError = getString(R.string.session_error_ssl)
                showError(lastError!!)
            }

            override fun shouldOverrideUrlLoading(
                view: WebView,
                request: WebResourceRequest,
            ): Boolean {
                val url = request.url.toString()
                if (isMuseHost(url)) return false
                // 0.1.8: the login flow's Meta OAuth host stays in the
                // WebView too (see isLoginHost). Anything else off-site
                // still leaves it.
                if (isLoginHost(url)) return false
                // 0.1.5 (HIGH-1): off-site navigations leave the WebView.
                // A fake login page must never render fullscreen here
                // with no URL bar — it goes to the system browser
                // instead. Exception: before the first page has finished
                // loading, the initial load's redirect chain stays in
                // the WebView — the login/auth flow may pass through
                // other hosts on first load, and those hosts could not
                // be verified from the build VM (muse.ai is unreachable
                // there). The balloon's host chip shows where it is.
                if (!hasLoadedPage) return false
                openInBrowser(url)
                return true
            }

            override fun shouldInterceptRequest(
                view: WebView,
                request: WebResourceRequest,
            ): WebResourceResponse? {
                // 0.1.12: watch for the app's OWN fetchSubscriptionAction
                // call and capture its fresh Next-Action id. The
                // built-in default goes stale whenever Muse redeploys
                // (HTTP 409), and downloading JS bundles to rediscover
                // it errors on slow connections — the app already knows
                // the current id, so take it from its traffic instead.
                // The request is never modified or blocked (null =
                // proceed normally). The stats's own POST also passes
                // through here, so the built-in default and the id
                // already in use are ignored — only a NEW id triggers
                // a re-run, so this can't loop.
                if (request.method == "POST" && isMuseHost(request.url.toString())) {
                    val actionId = request.requestHeaders.entries
                        .firstOrNull { it.key.equals("Next-Action", ignoreCase = true) }
                        ?.value
                    if (actionId != null &&
                        actionId.length in 32..64 &&
                        actionId.all { it.isDigit() || it in 'a'..'f' || it in 'A'..'F' } &&
                        actionId != JsPayloads.DEFAULT_TOKEN_ACTION_ID &&
                        actionId != tokenActionId
                    ) {
                        tokenActionId = actionId
                        tokenActionSrc = "app"
                        // This runs on the WebView's network thread,
                        // never the UI thread — persist on a plain
                        // thread and re-run the stats via view.post.
                        Thread {
                            try {
                                store.setTokenActionId(slot, actionId)
                            } catch (_: Exception) {
                            }
                        }.start()
                        // 0.1.13: a fresh capture must not be
                        // swallowed by the in-flight guard — the
                        // running snapshot used a stale id, so clear
                        // the flag and re-run with the fresh one.
                        view.post {
                            tokenStatsRunning = false
                            runTokenStatsOnce()
                        }
                    }
                }
                return null
            }
        }

        wv.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView, newProgress: Int) {
                loadProgress = newProgress
                loading = newProgress < 100
                updateProgressBar()
            }

            override fun onShowFileChooser(
                view: WebView,
                filePathCallback: ValueCallback<Array<Uri>>,
                fileChooserParams: FileChooserParams,
            ): Boolean {
                fileChooserCallback?.onReceiveValue(null)
                fileChooserCallback = filePathCallback
                return try {
                    val intent = Intent(Intent.ACTION_GET_CONTENT).apply {
                        addCategory(Intent.CATEGORY_OPENABLE)
                        val types = fileChooserParams.acceptTypes
                            .filter { it.isNotBlank() }
                        type = types.firstOrNull() ?: "*/*"
                        if (types.size > 1) putExtra(Intent.EXTRA_MIME_TYPES, types.toTypedArray())
                        putExtra(
                            Intent.EXTRA_ALLOW_MULTIPLE,
                            fileChooserParams.mode == FileChooserParams.MODE_OPEN_MULTIPLE,
                        )
                    }
                    filePickerLauncher.launch(
                        Intent.createChooser(intent, getString(R.string.choose_file)),
                    )
                    true
                } catch (_: Exception) {
                    Toast.makeText(
                        this@SessionActivity,
                        R.string.cannot_open_file_picker,
                        Toast.LENGTH_SHORT,
                    ).show()
                    fileChooserCallback = null
                    false
                }
            }
        }

        wv.setDownloadListener(DownloadListener { url, userAgent, contentDisposition, mimeType, _ ->
            if (url.startsWith("blob:") || url.startsWith("data:")) {
                if (!isMuseAi) return@DownloadListener
                val name = URLUtil.guessFileName(url, contentDisposition, mimeType)
                wv.evaluateJavascript(JsPayloads.blobDownload(url, name), null)
            } else if (url.startsWith("http://") || url.startsWith("https://")) {
                enqueueDownload(url, userAgent, contentDisposition, mimeType)
            } else {
                Toast.makeText(
                    this,
                    R.string.cannot_download_file,
                    Toast.LENGTH_SHORT,
                ).show()
            }
        })

        wv.loadUrl(MUSE_URL)
        return wv
    }

    private fun isMuseHost(url: String): Boolean {
        val host = try {
            Uri.parse(url).host ?: return false
        } catch (_: Exception) {
            return false
        }
        return host == MUSE_HOST || host.endsWith(".$MUSE_HOST")
    }

    /**
     * Login-flow hosts that are NOT muse.ai but are a legitimate part
     * of signing in (0.1.8). Muse's login redirects muse.ai →
     * auth.muse.ai → auth.meta.com (Meta's OAuth); auth.meta.com is
     * Meta's real auth domain, not a third-party site. Without this
     * the flow left the WebView for the system browser mid-login
     * (user 9 Des 18:05 WIB) and the host chip showed a yellow
     * warning for a normal login step. These hosts stay in the
     * WebView for navigation and show no warning — but they are NOT
     * Muse hosts: no JS bridges, no token stats, no cookie
     * forwarding to them.
     */
    private fun isLoginHost(url: String): Boolean {
        val host = try {
            Uri.parse(url).host ?: return false
        } catch (_: Exception) {
            return false
        }
        return host == "auth.meta.com"
    }

    private fun hasSessionCookie(): Boolean {
        val cookie = try {
            CookieManager.getInstance().getCookie(MUSE_URL)
        } catch (_: Exception) {
            null
        }
        return !cookie.isNullOrBlank()
    }

    private fun refreshCookieFlag() {
        // Keep hasCookie fresh without a full reload: the Sesi tab and
        // the "Sesi Aktif" pill read this flag.
        val hasCookie = hasSessionCookie()
        val current = store.load(slot)
        if (current != null && current.hasCookie != hasCookie) {
            store.update { list ->
                list.map {
                    if (it.slot == slot) it.copy(hasCookie = hasCookie) else it
                }
            }
        }
    }

    private fun enqueueDownload(
        url: String,
        userAgent: String,
        contentDisposition: String?,
        mimeType: String,
    ) {
        // 0.1.5 (LOW-1): never download over cleartext, and only
        // forward the session cookie to muse.ai itself — the system
        // DownloadManager runs outside the app process and is not
        // covered by the app's usesCleartextTraffic=false.
        if (!url.startsWith("https://")) {
            Toast.makeText(this, R.string.download_failed, Toast.LENGTH_SHORT).show()
            return
        }
        try {
            val name = URLUtil.guessFileName(url, contentDisposition, mimeType)
            val request = DownloadManager.Request(Uri.parse(url)).apply {
                setMimeType(mimeType)
                addRequestHeader("User-Agent", userAgent)
                if (isMuseHost(url)) {
                    CookieManager.getInstance().getCookie(url)?.let {
                        addRequestHeader("Cookie", it)
                    }
                }
                setTitle(name)
                setNotificationVisibility(
                    DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED,
                )
                setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, name)
            }
            val dm = getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
            dm.enqueue(request)
            Toast.makeText(
                this,
                getString(R.string.download_started, name),
                Toast.LENGTH_SHORT,
            ).show()
        } catch (_: Exception) {
            Toast.makeText(this, R.string.download_failed, Toast.LENGTH_SHORT).show()
        }
    }

    private fun openInBrowser(url: String) {
        try {
            startActivity(
                Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                },
            )
        } catch (_: Exception) {
            Toast.makeText(this, R.string.cannot_open_file, Toast.LENGTH_SHORT).show()
        }
    }

    // -- Web message listeners (origin-bound, never read cookies/storage) -

    /** Reply-finished snippet from the page (WebMessageListener). */
    private fun onReplyMessage(data: String?) {
        if (!isMuseAi) return
        val snippet = data ?: return
        val account = store.load(slot) ?: return
        if (account.muted) return
        if (anySessionForeground) return // user is watching: no ping
        lifecycleScope.launch(Dispatchers.IO) {
            store.addUnread(slot)
            Handler(Looper.getMainLooper()).post {
                Notifier.postReplyDone(
                    this@SessionActivity,
                    slot,
                    account.name,
                    snippet,
                )
            }
        }
    }

    /** Blob download from the page: JSON {"b": base64, "n": name, "m": mime}. */
    private fun onDownloadMessage(data: String?) {
        if (!isMuseAi) return
        val json = try {
            JSONObject(data ?: return)
        } catch (_: Exception) {
            return
        }
        val base64 = json.optString("b").takeIf { it.isNotEmpty() } ?: return
        val fileName = json.optString("n").ifBlank { "download" }
        val mimeType = json.optString("m").ifBlank { "application/octet-stream" }
        lifecycleScope.launch(Dispatchers.IO) {
            val ok = writeDownload(base64, fileName, mimeType)
            Handler(Looper.getMainLooper()).post {
                Toast.makeText(
                    this@SessionActivity,
                    if (ok) getString(R.string.download_done, fileName)
                    else getString(R.string.download_failed),
                    Toast.LENGTH_SHORT,
                ).show()
            }
        }
    }

    /**
     * Token usage from the page. Two formats (the JS sends JSON):
     * - `{"used":27,"free":1250}` — usage % + free (referral) tokens left.
     * - `"27"` — plain usage % (old payload). Either value may be null
     *   in the JSON; a missing value leaves the stored one untouched.
     */
    /**
     * Token stats report from the page (0.1.8): absolute counts,
     * {"remaining":1000000000,"total":10000000000,"free":1250}.
     * No percent any more — the user wants real amounts ("1B/10B",
     * "200M"). A missing key leaves the stored value untouched.
     */
    /**
     * 0.1.12: run the token stats exactly once (snapshot). A run already
     * in flight is never stacked — overlapping POSTs to the same server
     * action are what kept re-producing the error. The in-flight flag
     * clears when the stats reports back, or after 20 s as a safety net
     * so one lost report can't block Refresh forever.
     */
    private fun runTokenStatsOnce() {
        val wv = webView ?: return
        if (isFinishing || isDestroyed || !isMuseAi) return
        if (tokenStatsRunning) return
        tokenStatsRunning = true
        tokenSnapshotTaken = true
        // 0.1.12: hand the stats the best known server-action id
        // first (captured from the app's own call, or a persisted
        // one — else the built-in default). evaluateJavascript
        // calls run in order, so the vars are set before the stats
        // reads them. The id is hex; the replace is a cheap guard
        // against a stray quote breaking the string.
        // 0.1.17: never inject a stored literal "null" as the id.
        val id = tokenActionId?.takeIf { it.isNotBlank() && it != "null" }
        val inject = if (id != null) {
            "window.__museActionId='${id.replace("'", "")}';window.__museActionSrc='$tokenActionSrc';"
        } else {
            "window.__museActionId=null;window.__museActionSrc='def';"
        }
        wv.evaluateJavascript(inject, null)
        wv.evaluateJavascript(JsPayloads.TOKEN_STATS, null)
        wv.postDelayed({ tokenStatsRunning = false }, 20_000L)
    }

    /**
     * Re-runs the token stats now (0.1.10, "Refresh token"): from the
     * dashboard broadcast while the session is open, or after page
     * load when opened with EXTRA_REFRESH_TOKENS. No-op off muse.ai
     * or after the activity is finishing — the stats only ever reads
     * the logged-in muse.ai page in this WebView.
     * 0.1.12: an explicit refresh is one fresh snapshot, never a stack
     * of runs — reset the flag so this one run is allowed, then run once.
     */
    private fun refreshTokens() {
        val wv = webView ?: return
        if (isFinishing || isDestroyed || !isMuseAi) return
        tokenSnapshotTaken = false
        tokenStatsRetried = false
        runTokenStatsOnce()
    }

    private fun onTokenMessage(data: String?) {
        if (!isMuseAi) return
        val trimmed = data?.trim() ?: return
        if (!trimmed.startsWith("{")) return
        // 0.1.12: the stats posts exactly one report per run — its
        // arrival ends this snapshot's in-flight window.
        tokenStatsRunning = false
        var remaining: Long? = null
        var total: Long? = null
        var free: Long? = null
        var freeTotal: Long? = null
        var freeLabel: String? = null
        var freeUsedPercent: Int? = null
        var actionId: String? = null
        var actionSrc: String? = null
        var debug: String? = null
        var raw: String? = null
        try {
            val o = JSONObject(trimmed)
            // 0.1.17 (user 9 Des 20:32 WIB: card showed "14% ·
            // null" and a "null" diagnostic line): JSONObject
            // .optString() returns the literal string "null" for
            // a JSON null value — NOT the fallback. Every optional
            // string must be guarded with isNull first, or a null
            // in the report becomes the string "null" and gets
            // stored (and even saved as the action id).
            val optStr = { key: String ->
                if (o.isNull(key)) null
                else o.optString(key, "").takeIf { it.isNotBlank() }
            }
            remaining = o.optLong("remaining", -1L).takeIf { it >= 0 }
            total = o.optLong("total", -1L).takeIf { it >= 0 }
            free = o.optLong("free", -1L).takeIf { it >= 0 }
            freeTotal = o.optLong("freeTotal", -1L).takeIf { it >= 0 }
            freeLabel = optStr("freeLabel")
            freeUsedPercent = o.optInt("freeUsedPct", -1).takeIf { it in 0..100 }
            actionId = optStr("actionId")
            actionSrc = optStr("actionSrc")
            debug = optStr("debug")
            raw = optStr("raw")
        } catch (_: Exception) {
            return
        }
        // 0.1.10: a debug-only message (no counts found) is still
        // stored, so the dashboard can show which layer failed.
        if (remaining == null && total == null && free == null && freeLabel == null && freeUsedPercent == null) {
            if (debug != null) {
                lifecycleScope.launch(Dispatchers.IO) {
                    // 0.1.16: a failed run must not wipe the raw
                    // values a successful run stored — the raw
                    // ("bal=...") is the evidence for the bonus
                    // mismatch, the L-debug is not.
                    val current = store.load(slot)?.tokenDebug
                    if (current?.startsWith("bal=") != true) {
                        store.setTokenDebug(slot, debug)
                    }
                }
            }
            // 0.1.18 (user 9 Des 20:47 WIB: data only loads after
            // opening Settings): a failed snapshot gets ONE retry
            // 30 s later. The chat page never calls
            // fetchSubscriptionAction itself, so the stats's only
            // route there is bundle discovery, and on a slow
            // connection the first attempt can time out. 0.1.29
            // reverts the 0.1.24 5x retry to this single retry.
            // runTokenStatsOnce no-ops if the session already
            // closed, so the delayed call is safe.
            if (!tokenStatsRetried) {
                tokenStatsRetried = true
                webView?.postDelayed({
                    tokenSnapshotTaken = false
                    runTokenStatsOnce()
                }, 30_000L)
            }
            // 0.1.19 (user 9 Des 21:02 WIB: STILL only loads after
            // opening Settings): a failed snapshot must not
            // consume the snapshot — clear the flag so the NEXT
            // in-session navigation (onPageFinished) re-runs the
            // stats. The stats keeps trying until it succeeds;
            // once it does, the flag stays set and it stops.
            tokenSnapshotTaken = false
            return
        }
        // Sanity: total can never be below remaining.
        if (remaining != null && total != null && total < remaining) total = null
        if (free != null && freeTotal != null && freeTotal < free) freeTotal = null
        lifecycleScope.launch(Dispatchers.IO) {
            store.setTokenUsage(slot, remaining, total, free, freeTotal, freeLabel, freeUsedPercent)
            // 0.1.16 TEMPORARY: keep the raw API numbers alongside
            // the counts so the bonus mismatch can be read off a
            // screenshot. (setTokenUsage clears tokenDebug when
            // counts arrive, so the raw string is stored after it,
            // in the same coroutine.)
            if (raw != null) store.setTokenDebug(slot, raw)
            // 0.1.16: persist the id that actually returned a
            // subscription (page / bundle discovery), so the next
            // run can use it directly. Never the built-in default
            // ('def') — saving that would overwrite a good id
            // with the stale one.
            if (actionId != null && actionSrc != null && actionSrc != "def") {
                store.setTokenActionId(slot, actionId)
            }
        }
    }

    private fun writeDownload(base64: String, fileName: String, mimeType: String): Boolean {
        // 0.1.5 (INFO-2): cap blob downloads at 50 MB so a hostile page
        // cannot OOM the session process with a giant base64 payload.
        // Base64 is ~4/3 of the raw size, so 50 MB is ~70M chars
        // before decoding; the decoded check below is authoritative.
        if (base64.length > 70_000_000) return false
        return try {
            val bytes = android.util.Base64.decode(base64, android.util.Base64.DEFAULT)
            if (bytes.size > 50 * 1024 * 1024) return false
            val safeName = fileName.replace(Regex("[\\\\/:*?\"<>|]"), "_")
                .ifBlank { "download" }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, safeName)
                    put(MediaStore.Downloads.MIME_TYPE, mimeType)
                    put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
                    put(MediaStore.Downloads.IS_PENDING, 1)
                }
                val resolver = contentResolver
                val uri = resolver.insert(
                    MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                    values,
                ) ?: return false
                resolver.openOutputStream(uri)?.use { it.write(bytes) }
                values.clear()
                values.put(MediaStore.Downloads.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
                true
            } else {
                @Suppress("DEPRECATION")
                val dir = Environment.getExternalStoragePublicDirectory(
                    Environment.DIRECTORY_DOWNLOADS,
                )
                if (!dir.exists()) dir.mkdirs()
                FileOutputStream(File(dir, safeName)).use { it.write(bytes) }
                true
            }
        } catch (_: Exception) {
            false
        }
    }
}
