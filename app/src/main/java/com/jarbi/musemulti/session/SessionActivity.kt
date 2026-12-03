package com.jarbi.musemulti.session

import android.annotation.SuppressLint
import android.app.DownloadManager
import android.content.BroadcastReceiver
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.webkit.CookieManager
import android.webkit.DownloadListener
import android.webkit.JavascriptInterface
import android.webkit.URLUtil
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.jarbi.musemulti.R
import com.jarbi.musemulti.data.AccountStore
import com.jarbi.musemulti.data.SessionActivityExtras
import com.jarbi.musemulti.data.Slots
import com.jarbi.musemulti.js.JsPayloads
import com.jarbi.musemulti.notify.Notifier
import com.jarbi.musemulti.theme.MuseColors
import com.jarbi.musemulti.theme.MuseMultiTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import java.io.FileOutputStream

/**
 * Base session activity. One subclass per slot (see SessionSlots.kt);
 * each subclass runs in its own `:acc_XX` process with its own WebView
 * data directory, so sessions never mix.
 *
 * Security rules enforced here:
 * - Injected JS runs ONLY when the current host is muse.ai
 *   ([isMuseAi] is updated by the WebViewClient on every navigation).
 * - Bridges never read document.cookie / localStorage / sessionStorage;
 *   they only receive what the page sends (reply snippet, token %, file
 *   bytes). The cookie check below uses android.webkit.CookieManager
 *   from Kotlin, never injected JS.
 * - Navigation off muse.ai opens the system browser instead of staying
 *   in the session WebView (the URL bar always shows where you are).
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
    private var currentUrl by mutableStateOf(MUSE_URL)
    private var loadProgress by mutableStateOf(0)
    private var loading by mutableStateOf(false)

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
        accountName = store.load(slot)?.name ?: "Muse $slot"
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
                    Column(modifier = Modifier.fillMaxSize()) {
                        UrlBar(
                            accountName = accountName,
                            url = currentUrl,
                            onClose = { finish() },
                            onRefresh = { webView?.reload() },
                            onOpenInBrowser = { openInBrowser(currentUrl) },
                            onCopyUrl = { copyUrl(currentUrl) },
                        )
                        if (loading && loadProgress in 1..99) {
                            LinearProgressIndicator(
                                progress = { loadProgress / 100f },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(3.dp),
                                color = MuseColors.Teal,
                                trackColor = MuseColors.SurfaceMuted,
                            )
                        }
                        AndroidView(
                            modifier = Modifier
                                .fillMaxSize()
                                .weight(1f),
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
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        anySessionForeground = true
        webView?.onResume()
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
                currentUrl = url
                isMuseAi = isMuseHost(url)
                loading = true
                loadProgress = 0
            }

            override fun onPageFinished(view: WebView, url: String) {
                currentUrl = url
                isMuseAi = isMuseHost(url)
                loading = false
                loadProgress = 100
                if (isMuseAi) {
                    view.evaluateJavascript(JsPayloads.REPLY_WATCHER, null)
                    view.evaluateJavascript(JsPayloads.TOKEN_METER, null)
                }
            }

            override fun shouldOverrideUrlLoading(
                view: WebView,
                request: WebResourceRequest,
            ): Boolean {
                val url = request.url.toString()
                // Stay inside muse.ai; everything else opens in the
                // system browser so the session WebView never renders an
                // untrusted page with the account's cookies.
                return if (isMuseHost(url)) {
                    false
                } else {
                    openInBrowser(url)
                    true
                }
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

    private fun copyUrl(url: String) {
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("URL", url))
        Toast.makeText(this, R.string.url_copied, Toast.LENGTH_SHORT).show()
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

/** URL bar: domain + lock, always visible above the WebView. */
@androidx.compose.runtime.Composable
private fun UrlBar(
    accountName: String,
    url: String,
    onClose: () -> Unit,
    onRefresh: () -> Unit,
    onOpenInBrowser: () -> Unit,
    onCopyUrl: () -> Unit,
) {
    val uri = runCatching { Uri.parse(url) }.getOrNull()
    val host = uri?.host ?: url
    val secure = uri?.scheme == "https"
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(MuseColors.Cream)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onClose, modifier = Modifier.size(40.dp)) {
            Icon(
                Icons.Filled.Close,
                contentDescription = "Tutup",
                tint = MuseColors.TextDark,
            )
        }
        Box(
            modifier = Modifier
                .weight(1f)
                .clip(RoundedCornerShape(20.dp))
                .background(Color.White)
                .clickable { onCopyUrl() }
                .padding(horizontal = 12.dp, vertical = 8.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    if (secure) Icons.Filled.Lock else Icons.Filled.WarningAmber,
                    contentDescription = if (secure) "HTTPS" else "Tidak aman",
                    tint = if (secure) MuseColors.Teal else MuseColors.PinkDeep,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Column {
                    Text(
                        text = accountName,
                        fontSize = 11.sp,
                        color = MuseColors.TextMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = host,
                        fontSize = 14.sp,
                        color = MuseColors.TextDark,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        IconButton(onClick = onRefresh, modifier = Modifier.size(40.dp)) {
            Icon(
                Icons.Filled.Refresh,
                contentDescription = "Muat ulang",
                tint = MuseColors.TextDark,
            )
        }
        IconButton(onClick = onOpenInBrowser, modifier = Modifier.size(40.dp)) {
            Icon(
                Icons.Filled.OpenInNew,
                contentDescription = "Buka di browser",
                tint = MuseColors.TextDark,
            )
        }
    }
}
