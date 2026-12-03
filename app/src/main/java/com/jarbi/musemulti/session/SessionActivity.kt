package com.jarbi.musemulti.session

import android.annotation.SuppressLint
import android.app.DownloadManager
import android.content.BroadcastReceiver
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.net.http.SslError
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.view.ViewConfiguration
import android.webkit.CookieManager
import android.webkit.DownloadListener
import android.webkit.JavascriptInterface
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
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.lifecycleScope
import com.jarbi.musemulti.R
import com.jarbi.musemulti.data.Account
import com.jarbi.musemulti.data.AccountStore
import com.jarbi.musemulti.data.SessionActivityExtras
import com.jarbi.musemulti.data.Slots
import com.jarbi.musemulti.js.JsPayloads
import com.jarbi.musemulti.notify.Notifier
import com.jarbi.musemulti.theme.MuseColors
import com.jarbi.musemulti.theme.MuseMultiTheme
import com.jarbi.musemulti.ui.AccountAvatar
import com.jarbi.musemulti.ui.DashboardActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Base session activity. One subclass per slot (see SessionSlots.kt);
 * each subclass runs in its own `:acc_XX` process with its own WebView
 * data directory, so sessions never mix.
 *
 * The session screen is a FULLSCREEN WebView — no URL bar. The only
 * chrome is a small floating balloon (see [SessionBalloon]): drag it
 * anywhere, tap it for the account menu (switch account, back to the
 * dashboard, reload). The balloon is the escape hatch, so it stays
 * on top of the loading and error states too.
 *
 * WebView failure handling (Bug 1, 0.1.2): the old build showed a
 * silent black screen when muse.ai failed to load. Three things
 * changed: (1) [shouldOverrideUrlLoading] no longer bounces server
 * redirects — muse.ai's first load goes through a redirect chain,
 * and bouncing it to the system browser left the WebView with
 * nothing loaded (black in dark mode); only a real user tap on an
 * off-site link opens the browser now. (2) Main-frame load errors
 * (network, HTTP, SSL) surface as a visible error view with the
 * real error and a Retry button instead of the WebView's blank
 * error page. (3) A loading overlay covers the WebView until the
 * first page finishes, so "not loaded yet" never looks like a
 * black hole.
 *
 * Security rules enforced here:
 * - Injected JS runs ONLY when the current host is muse.ai
 *   ([isMuseAi] is updated by the WebViewClient on every navigation).
 * - Bridges never read document.cookie / localStorage / sessionStorage;
 *   they only receive what the page sends (reply snippet, token %, file
 *   bytes). The cookie check below uses android.webkit.CookieManager
 *   from Kotlin, never injected JS.
 */
open class SessionActivity : ComponentActivity() {

    companion object {
        const val MUSE_URL = "https://muse.ai"
        const val MUSE_HOST = "muse.ai"

        /** True while any session activity is in the foreground. */
        @Volatile
        var anySessionForeground: Boolean = false
            private set
    }

    protected val slot: Int by lazy {
        intent.getIntExtra(SessionActivityExtras.EXTRA_SLOT, 0)
            .takeIf { it in 1..Slots.MAX_SLOTS } ?: 1
    }

    private lateinit var store: AccountStore
    private var webView: WebView? = null
    private var accountName by mutableStateOf("")
    private var accounts by mutableStateOf<List<Account>>(emptyList())
    private var loadProgress by mutableStateOf(0)
    private var loading by mutableStateOf(true)
    private var hasLoadedPage by mutableStateOf(false)
    private var loadError by mutableStateOf<String?>(null)

    /** Updated by the WebViewClient; gates ALL script injection. */
    @Volatile
    private var isMuseAi: Boolean = true

    private var fileChooserCallback: ValueCallback<Array<Uri>>? = null
    private var heartbeatJob: Job? = null
    private var closeReceiver: BroadcastReceiver? = null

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

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        store = AccountStore(this)
        refreshAccountState()
        Notifier.ensureChannel(this)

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
        val filter = IntentFilter(Slots.ACTION_CLOSE_SESSION)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(closeReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            @Suppress("DEPRECATION")
            registerReceiver(closeReceiver, filter)
        }

        setContent {
            MuseMultiTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background,
                ) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        // Fullscreen WebView — the whole screen.
                        AndroidView(
                            modifier = Modifier.fillMaxSize(),
                            factory = { ctx -> createWebView(ctx) },
                            onRelease = { wv ->
                                // Only destroy when the activity is really
                                // finishing; config changes reuse the view.
                                if (isFinishing) {
                                    wv.stopLoading()
                                    wv.destroy()
                                    webView = null
                                }
                            },
                        )
                        // Thin progress bar for later full navigations
                        // (after the first page has loaded).
                        if (loading && hasLoadedPage && loadError == null) {
                            LinearProgressIndicator(
                                progress = { (loadProgress / 100f).coerceIn(0f, 1f) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(3.dp)
                                    .align(Alignment.TopCenter),
                                color = MuseColors.Teal,
                                trackColor = MuseColors.SurfaceMuted,
                            )
                        }
                        // First load: a real loading state, not a void.
                        if (loading && !hasLoadedPage && loadError == null) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(MaterialTheme.colorScheme.background),
                                contentAlignment = Alignment.Center,
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    CircularProgressIndicator(color = MuseColors.Teal)
                                    Spacer(modifier = Modifier.height(12.dp))
                                    Text(
                                        text = getString(R.string.session_loading),
                                        fontSize = 14.sp,
                                        color = MuseColors.TextMuted,
                                    )
                                }
                            }
                        }
                        // Load failure: show what happened + Retry.
                        loadError?.let { error ->
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(MaterialTheme.colorScheme.background),
                                contentAlignment = Alignment.Center,
                            ) {
                                Column(
                                    modifier = Modifier.padding(24.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                ) {
                                    Icon(
                                        Icons.Filled.WarningAmber,
                                        contentDescription = null,
                                        tint = MuseColors.PinkDeep,
                                        modifier = Modifier.size(48.dp),
                                    )
                                    Spacer(modifier = Modifier.height(12.dp))
                                    Text(
                                        text = getString(R.string.session_error_title),
                                        fontSize = 18.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MuseColors.TextDark,
                                        textAlign = TextAlign.Center,
                                    )
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Text(
                                        text = error,
                                        fontSize = 14.sp,
                                        color = MuseColors.TextMuted,
                                        textAlign = TextAlign.Center,
                                    )
                                    Spacer(modifier = Modifier.height(16.dp))
                                    Button(
                                        onClick = { retryLoad() },
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = MuseColors.Teal,
                                            contentColor = Color.White,
                                        ),
                                        shape = RoundedCornerShape(50),
                                    ) {
                                        Icon(
                                            Icons.Filled.Refresh,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp),
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(text = getString(R.string.session_retry))
                                    }
                                }
                            }
                        }
                        // The balloon floats above everything — it is
                        // the only way back, so it never hides.
                        SessionBalloon(
                            accountName = accountName,
                            store = store,
                            accounts = accounts,
                            currentSlot = slot,
                            onSwitchAccount = { target -> switchAccount(target) },
                            onGoDashboard = { openAdd -> goDashboard(openAdd) },
                            onReload = { retryLoad() },
                        )
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        anySessionForeground = true
        webView?.onResume()
        refreshAccountState()
        heartbeatJob = lifecycleScope.launch {
            while (true) {
                delay(30_000)
                launch(Dispatchers.IO) { store.heartbeat(slot) }
            }
        }
    }

    override fun onPause() {
        super.onPause()
        anySessionForeground = false
        webView?.onPause()
        heartbeatJob?.cancel()
        lifecycleScope.launch(Dispatchers.IO) { refreshCookieFlag() }
    }

    override fun onDestroy() {
        closeReceiver?.let { unregisterReceiver(it) }
        closeReceiver = null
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
            }
        }
    }

    private fun retryLoad() {
        loadError = null
        loading = true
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

    // -- WebView -----------------------------------------------------------

    @SuppressLint("SetJavaScriptEnabled")
    private fun createWebView(context: Context): WebView {
        val wv = WebView(context)
        webView = wv
        // White base so an unloaded WebView never reads as a black hole
        // (in dark mode an empty WebView paints black).
        wv.setBackgroundColor(android.graphics.Color.WHITE)
        wv.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            databaseEnabled = true
            cacheMode = WebSettings.LOAD_DEFAULT
            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            setSupportMultipleWindows(false)
            // Keep the default user agent (sites break when it is spoofed).
        }
        CookieManager.getInstance().setAcceptCookie(true)
        CookieManager.getInstance().setAcceptThirdPartyCookies(wv, false)

        // Bridges: they check isMuseAi before doing anything.
        wv.addJavascriptInterface(ReplyBridge(), "MuseReplyBridge")
        wv.addJavascriptInterface(DownloadBridge(), "MuseDownloadBridge")
        wv.addJavascriptInterface(TokenBridge(), "MuseTokenBridge")

        wv.webViewClient = object : WebViewClient() {
            override fun onPageStarted(view: WebView, url: String, favicon: android.graphics.Bitmap?) {
                isMuseAi = isMuseHost(url)
                loading = true
                loadProgress = 0
                loadError = null
            }

            override fun onPageFinished(view: WebView, url: String) {
                isMuseAi = isMuseHost(url)
                loading = false
                loadProgress = 100
                hasLoadedPage = true
                if (isMuseAi) {
                    view.evaluateJavascript(JsPayloads.REPLY_WATCHER, null)
                    view.evaluateJavascript(JsPayloads.TOKEN_METER, null)
                }
            }

            override fun onReceivedError(
                view: WebView,
                request: WebResourceRequest,
                error: WebResourceError,
            ) {
                if (!request.isForMainFrame) return
                loading = false
                loadError = "${error.description} (${error.errorCode})"
            }

            override fun onReceivedHttpError(
                view: WebView,
                request: WebResourceRequest,
                errorResponse: WebResourceResponse,
            ) {
                if (!request.isForMainFrame) return
                loading = false
                loadError = getString(
                    R.string.session_error_http,
                    errorResponse.statusCode,
                )
            }

            override fun onReceivedSslError(
                view: WebView,
                handler: SslErrorHandler,
                error: SslError,
            ) {
                handler.cancel()
                loading = false
                loadError = getString(R.string.session_error_ssl)
            }

            override fun shouldOverrideUrlLoading(
                view: WebView,
                request: WebResourceRequest,
            ): Boolean {
                val url = request.url.toString()
                if (isMuseHost(url)) return false
                // Server redirects (the first load's redirect chain) and
                // non-gesture navigations stay in the WebView: bouncing
                // them to the system browser leaves the WebView with
                // nothing loaded. Only a real user tap on an off-site
                // link opens the system browser.
                if (request.isRedirect || !request.hasGesture()) return false
                openInBrowser(url)
                return true
            }
        }

        wv.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView, newProgress: Int) {
                loadProgress = newProgress
                loading = newProgress < 100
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
        try {
            val name = URLUtil.guessFileName(url, contentDisposition, mimeType)
            val request = DownloadManager.Request(Uri.parse(url)).apply {
                setMimeType(mimeType)
                addRequestHeader("User-Agent", userAgent)
                CookieManager.getInstance().getCookie(url)?.let {
                    addRequestHeader("Cookie", it)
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

    // -- JS bridges (host-gated, never read cookies/storage) ---------------

    inner class ReplyBridge {
        @JavascriptInterface
        fun onReplyDone(snippet: String) {
            if (!isMuseAi) return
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
    }

    inner class DownloadBridge {
        @JavascriptInterface
        fun saveFile(base64: String, fileName: String, mimeType: String) {
            if (!isMuseAi) return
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
    }

    inner class TokenBridge {
        @JavascriptInterface
        fun onTokenPercent(percent: Int) {
            if (!isMuseAi) return
            if (percent !in 0..100) return
            lifecycleScope.launch(Dispatchers.IO) {
                store.setTokenPercent(slot, percent)
            }
        }
    }

    private fun writeDownload(base64: String, fileName: String, mimeType: String): Boolean {
        return try {
            val bytes = android.util.Base64.decode(base64, android.util.Base64.DEFAULT)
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

/**
 * Floating session balloon. Same idea as the reference app's switch
 * pill (dark pill with the account name + "▾", top-right by default):
 * tap opens the account menu, drag moves it. The position is stored
 * as a fraction of the free area in SharedPreferences, so it survives
 * reopening the session and rotation.
 *
 * Drag vs tap follows the reference exactly: a press that moves past
 * the system touch slop is a drag, anything less is a tap.
 */
@Composable
private fun SessionBalloon(
    accountName: String,
    store: AccountStore,
    accounts: List<Account>,
    currentSlot: Int,
    onSwitchAccount: (Int) -> Unit,
    onGoDashboard: (Boolean) -> Unit,
    onReload: () -> Unit,
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    var menuOpen by remember { mutableStateOf(false) }
    var balloonSizePx by remember { mutableStateOf(IntSize.Zero) }

    val prefs = remember {
        context.getSharedPreferences("balloon_pos", Context.MODE_PRIVATE)
    }
    var frac by remember {
        mutableStateOf(
            Offset(
                prefs.getFloat("x_frac", 1f).coerceIn(0f, 1f),
                prefs.getFloat("y_frac", 0f).coerceIn(0f, 1f),
            ),
        )
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val marginPx = with(density) { 16.dp.toPx() }
        val maxW = with(density) { maxWidth.toPx() }
        val maxH = with(density) { maxHeight.toPx() }
        val maxX = (maxW - balloonSizePx.width - marginPx * 2).coerceAtLeast(0f)
        val maxY = (maxH - balloonSizePx.height - marginPx * 2).coerceAtLeast(0f)
        val offsetPx = Offset(
            marginPx + frac.x * maxX,
            marginPx + frac.y * maxY,
        )

        Box(
            modifier = Modifier
                .offset { IntOffset(offsetPx.x.roundToInt(), offsetPx.y.roundToInt()) }
                .onGloballyPositioned { balloonSizePx = it.size }
                .clip(RoundedCornerShape(50))
                .background(MuseColors.Ink.copy(alpha = 0.92f))
                .pointerInput(maxX, maxY) {
                    val slopPx = ViewConfiguration.get(context).scaledTouchSlop.toFloat()
                    // awaitPointerEventScope / awaitPointerEvent are
                    // members of the pointer-input scopes (no import).
                    // Up/cancel is detected with pressed, not with
                    // changedToUpOrCanceled (absent in Compose UI 1.7).
                    awaitPointerEventScope {
                        while (true) {
                            val down = awaitPointerEvent()
                            val downChange = down.changes.firstOrNull() ?: continue
                            if (!downChange.pressed || downChange.previousPressed) continue
                            val downPos = downChange.position
                            val startFrac = frac
                            var dragged = false
                            var done = false
                            while (!done) {
                                val event = awaitPointerEvent()
                                for (change in event.changes) {
                                    if (!change.pressed) {
                                        done = true
                                        break
                                    }
                                    val total = change.position - downPos
                                    if (!dragged &&
                                        (abs(total.x) > slopPx || abs(total.y) > slopPx)
                                    ) {
                                        dragged = true
                                    }
                                    if (dragged && maxX > 0f && maxY > 0f) {
                                        frac = Offset(
                                            ((marginPx + startFrac.x * maxX + total.x - marginPx) / maxX)
                                                .coerceIn(0f, 1f),
                                            ((marginPx + startFrac.y * maxY + total.y - marginPx) / maxY)
                                                .coerceIn(0f, 1f),
                                        )
                                        change.consume()
                                    }
                                }
                            }
                            if (dragged) {
                                prefs.edit()
                                    .putFloat("x_frac", frac.x)
                                    .putFloat("y_frac", frac.y)
                                    .apply()
                            } else {
                                menuOpen = true
                            }
                        }
                    }
                }
                .padding(horizontal = 12.dp, vertical = 8.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                // Avatar photo when set, else the account initials.
                val me = accounts.firstOrNull { it.slot == currentSlot }
                if (me != null) {
                    AccountAvatar(
                        account = me,
                        store = store,
                        size = 24.dp,
                        cornerRadius = 12.dp,
                        fontSize = 10,
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                }
                Text(
                    text = accountName,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    maxLines = 1,
                )
                Text(
                    text = " ▾",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                )
            }
            DropdownMenu(
                expanded = menuOpen,
                onDismissRequest = { menuOpen = false },
            ) {
                accounts.forEach { account ->
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = if (account.slot == currentSlot) {
                                    "✓ ${account.name}"
                                } else {
                                    account.name
                                },
                                fontWeight = if (account.slot == currentSlot) {
                                    FontWeight.Bold
                                } else {
                                    FontWeight.Normal
                                },
                            )
                        },
                        onClick = {
                            menuOpen = false
                            onSwitchAccount(account.slot)
                        },
                    )
                }
                if (accounts.isNotEmpty()) {
                    HorizontalDivider()
                }
                DropdownMenuItem(
                    text = { Text(text = "Muat ulang") },
                    onClick = {
                        menuOpen = false
                        onReload()
                    },
                )
                DropdownMenuItem(
                    text = { Text(text = "Kembali ke dashboard") },
                    onClick = {
                        menuOpen = false
                        onGoDashboard(false)
                    },
                )
                DropdownMenuItem(
                    text = { Text(text = "＋ Tambah akun") },
                    onClick = {
                        menuOpen = false
                        onGoDashboard(true)
                    },
                )
            }
        }
    }
}
