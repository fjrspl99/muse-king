![MuseKing — Multi-Profile Containers for Muse](branding/museking-github-banner.png)

# MuseKing - Multi Muse Account Manager

An Android app for running multiple [Muse](https://muse.ai) accounts in
one app. Each account logs in in **its own Android process** with its own
WebView data directory, so cookies/sessions never mix between accounts.

> Built from scratch (clean-room) as a replacement for MuseMultiAccount — not
> a fork and not a copy of its code.
>
> Current version: **0.1.35**.

## Download

Latest APK: **[MuseKing 0.1.35](https://github.com/fjrspl99/muse-king/releases/download/v0.1.35/MuseKing-0.1.35.apk)** — or see all releases on the [Releases page](https://github.com/fjrspl99/muse-king/releases). This APK is debug-signed; allow installation from unknown sources when installing.

## Screenshot

<img src="branding/museking-phone-mockup.png" width="360" alt="MuseKing dashboard on Android">

## Features

- **Dashboard** (Jetpack Compose + Material 3): account cards with photo/initial
  avatars, session status pills, badges, and last-opened time.
  Hero card with a royal blue → soft blue gradient and a thin white line.
- **Account avatars**: each account can use its own profile photo (picked from
  the gallery via the photo picker, no storage permission needed; photos are
  copied to internal storage, max 512px). Without a photo, initials are shown.
  The photo in the session balloon is **fully circular**.
- **Multi-account**: up to 10 account slots. Add, rename, delete. Deleting an
  account also deletes its WebView data directory (`app_webview_<slot>`) —
  the session is truly logged out.
- **Per-process isolated sessions**: each account runs in its own process
  `:acc_01` … `:acc_10` (`WebView.setDataDirectorySuffix()` in
  `Application.onCreate()`).
- **Fullscreen session + balloon**: the session screen is a fullscreen WebView
  without a URL bar. The floating balloon (dark pill with circular photo +
  account name + "▾") can be dragged anywhere; tapping the balloon opens the
  account-switch menu (➤ = active account), Main Menu, ＋ Add account, and
  Reload. The balloon position is saved across sessions.
- **Reply-finished notifications**: when Muse finishes answering in an account
  that is not currently open, a per-account notification appears (can be muted
  per account).
- **Token stats**: two lines per account — weekly free tokens
  ("Weekly Used » 4%") and additional tokens ("Used 0% • 1B tokens left"),
  in 4 languages (best-effort; shows "—" when it cannot be read).
- **Downloads**: via DownloadManager with the session cookie; `blob:`/`data:`
  files go through a JS bridge to the app and are saved to the Downloads folder.
- **Sessions & Settings tabs**: Sessions = list of sessions with Open/Close
  actions; Settings = change the app language (Bahasa Indonesia, English, 中文,
  日本語) and version info. Bottom nav: Accounts / Sessions / Settings.
- **Four languages**: Bahasa Indonesia, English, 中文, 日本語 — applies to the
  whole app including the balloon menu.
- **King Jarbi branding**: hero logo + launcher icon (the word "Muse" +
  "— KING —", no crown, royal blue background).

## Security

- `android:allowBackup="false"` (session cookies cannot be taken via backup).
- Injected scripts only run when the host is `muse.ai`.
- The JS bridge never reads `document.cookie` / `localStorage`.
- No cleartext traffic; `PendingIntent.FLAG_IMMUTABLE`.
- **0.1.5 (WebView pentest results)**: the session balloon shows a host chip
  (muse.ai = blue, other hosts = amber + "⚠") and all navigation leaving
  muse.ai is sent to the system browser (except the redirect chain on first
  load); the JS bridge was replaced with a `WebMessageListener` bound to
  origin `https://muse.ai` only; muse.ai is certificate-pinned; downloads
  reject non-https and only send cookies to muse.ai; reply notifications are
  hidden from the lock screen; the close-session broadcast is locked behind a
  signature permission; `file://` access is disabled; the download bridge is
  capped at 50 MB.
- Permissions only `INTERNET` + `POST_NOTIFICATIONS`
  (+ `WRITE_EXTERNAL_STORAGE` maxSdk 28 for downloads on old Android).

## How to build

Prerequisites: **JDK 17** and the **Android SDK** (command-line tools) with
`platforms;android-35` and `build-tools;35.0.0` installed, then:

```sh
./gradlew assembleDebug
```

The built APK is at `app/build/outputs/apk/debug/app-debug.apk`.

If building on a machine without Android Studio, install the SDK first:

```sh
# example: SDK in ~/android-sdk
sdkmanager "platform-tools" "platforms;android-35" "build-tools;35.0.0"
```

Then point Gradle at that SDK via `local.properties`:

```properties
sdk.dir=/home/<user>/android-sdk
```

## Project structure

```
app/src/main/
  AndroidManifest.xml            # 1 dashboard + 10 session activities (:acc_01..10)
  java/com/jarbi/musemulti/
    MuseApp.kt                   # setDataDirectorySuffix per process
    data/                        # Account + AccountStore (JSON in filesDir)
    i18n/                        # LocaleHelper (language switching)
    theme/                       # Material 3 colors + theme (cream/blue/gold)
    ui/                          # DashboardActivity (+ Avatar)
    session/                     # SessionActivity + session balloon
    js/                          # JS payloads (reply watcher, token stats)
    notify/                      # notification channel + delivery
  res/
    drawable/                    # hero logo (Ayaha icon), launcher icon, notification
    font/                        # Fauna Pro (see license below)
    mipmap-*/                    # launcher icon per density
    values/ values-en/ values-zh/ values-ja/ # strings Indonesian / English / Chinese / Japanese
branding/                        # source logo assets (PNGs + generator scripts)
```

## Font licenses

- **Fauna Pro** (1001fonts, free for commercial use) in
  `app/src/main/res/font/fauna_pro_demo_regular.otf` — used for the
  "KINGJARBI" subtitle and the "— KING —" subheading on the launcher icon.
- **Ayaha** (Pedro Teixeira Foundry, via FontSpace) — used only to
  render the word "Muse" on the launcher icon through the FontSpace render API;
  the font file itself is **not** bundled in the app (demo/personal-use).
- **Graen Metal** (Nirmana Visual) was **removed** from the app in
  0.1.3c and is no longer used anywhere.
