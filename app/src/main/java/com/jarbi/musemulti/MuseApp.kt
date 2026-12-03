package com.jarbi.musemulti

import android.app.Application
import android.content.Context
import android.webkit.WebView
import com.jarbi.musemulti.i18n.LocaleHelper

/**
 * Application class. Its one job is per-process WebView isolation:
 * before ANY WebView is created in a `:acc_XX` process, the data
 * directory suffix is set to that slot's suffix, so each account's
 * cookies / cache / localStorage live in `app_webview_acc_XX` and can
 * never leak into another account's session.
 *
 * The main process never creates a WebView, so it keeps the default
 * directory (and never calls setDataDirectorySuffix).
 */
class MuseApp : Application() {

    // Language: wrap the application context so app-wide resources
    // (notifications, toasts from services) use the saved language.
    // Activities wrap their own base context as well.
    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(LocaleHelper.wrap(base))
    }

    override fun onCreate() {
        super.onCreate()
        val processName = Application.getProcessName()
        // e.g. "com.jarbi.musemulti:acc_03" -> suffix "acc_03"
        val suffix = processName.substringAfter(":", missingDelimiterValue = "")
        if (suffix.startsWith("acc_")) {
            try {
                WebView.setDataDirectorySuffix(suffix)
            } catch (_: IllegalStateException) {
                // Already set (or a WebView was created first). The suffix
                // can only be set once per process; a second call is a
                // no-op for our purposes.
            }
        }
    }
}
