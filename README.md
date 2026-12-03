# MuseKing

Aplikasi Android untuk menjalankan beberapa akun [Muse](https://muse.ai) dalam
satu aplikasi. Tiap akun login di **proses Android-nya sendiri** dengan
direktori data WebView sendiri, jadi cookie/sesi antar akun tidak pernah
bercampur.

> Dibuat dari nol (clean-room) sebagai pengganti MuseMultiAccount — bukan
> fork dan bukan salinan kodenya.

## Fitur

- **Dashboard** (Jetpack Compose + Material 3): kartu akun dengan avatar
  foto/inisial, pill status sesi, badge, dan waktu terakhir dibuka.
- **Avatar akun**: tiap akun bisa pakai foto profil sendiri (pilih dari
  galeri lewat photo picker, tanpa izin storage; foto disalin ke
  penyimpanan internal, maks 512px). Tanpa foto, tetap tampil inisial.
- **Multi-akun**: sampai 10 slot akun. Tambah, ubah nama, hapus. Menghapus
  akun ikut menghapus direktori data WebView-nya (`app_webview_<slot>`) —
  sesi benar-benar logout.
- **Sesi terisolasi per proses**: tiap akun jalan di proses `:acc_01` …
  `:acc_10` (`WebView.setDataDirectorySuffix()` di `Application.onCreate()`).
- **Sesi fullscreen + balloon**: layar sesi adalah WebView fullscreen
  tanpa URL bar. Balloon mengambang (pill gelap nama akun + "▾") bisa
  diseret ke mana saja; tap balloon membuka menu ganti akun, kembali
  ke dashboard, dan muat ulang. Posisi balloon tersimpan antar sesi.
- **Notifikasi balasan selesai**: saat Muse selesai menjawab di akun yang
  sedang tidak dibuka, muncul notifikasi per akun (bisa di-mute per akun).
- **Token meter**: persentase pemakaian token dari panel Settings → General
  (best-effort; kalau tidak bisa dibaca, tampil "—").
- **Download**: lewat DownloadManager dengan cookie sesi; file `blob:`/`data:`
  lewat bridge JS ke aplikasi lalu disimpan ke folder Downloads.
- **Tab Monitor & Sesi**: Monitor = ringkasan kesehatan tiap akun (sesi,
  cookie, terakhir dibuka); Sesi = daftar sesi dengan aksi Buka/Tutup.
- **Branding King Jarbi**: logo hero + ikon launcher bermahkota emas.

## Keamanan

- `android:allowBackup="false"` (cookie sesi tidak bisa diambil lewat backup).
- Script yang di-inject ke halaman **hanya** jalan kalau host-nya `muse.ai`.
- Bridge JS tidak pernah membaca `document.cookie` / `localStorage`.
- Tanpa cleartext traffic; `PendingIntent.FLAG_IMMUTABLE`.
- Izin hanya `INTERNET` + `POST_NOTIFICATIONS`
  (+ `WRITE_EXTERNAL_STORAGE` maxSdk 28 untuk download di Android lama).

## Cara build

Prasyarat: **JDK 17** dan **Android SDK** (command-line tools) dengan
`platforms;android-35` dan `build-tools;35.0.0` terinstal, lalu:

```sh
./gradlew assembleDebug
```

APK hasil build ada di `app/build/outputs/apk/debug/app-debug.apk`.

Kalau build di mesin tanpa Android Studio, instal SDK-nya dulu:

```sh
# contoh: SDK di ~/android-sdk
sdkmanager "platform-tools" "platforms;android-35" "build-tools;35.0.0"
```

Lalu arahkan Gradle ke SDK tersebut lewat `local.properties`:

```properties
sdk.dir=/home/<user>/android-sdk
```

## Struktur proyek

```
app/src/main/
  AndroidManifest.xml            # 1 dashboard + 10 activity sesi (:acc_01..10)
  java/com/jarbi/musemulti/
    MuseApp.kt                   # setDataDirectorySuffix per proses
    data/                        # Account + AccountStore (JSON di filesDir)
    theme/                       # warna + tema Material 3 (krem/teal/emas)
    ui/                          # DashboardActivity (+ Avatar)
    session/                     # SessionActivity + balloon sesi
    js/                          # payload JS (reply watcher, token meter)
    notify/                      # channel + pengiriman notifikasi
  res/
    drawable/                    # logo hero (v6), ikon launcher, notifikasi
    font/                        # Graen Metal (lihat lisensi di bawah)
    mipmap-*/                    # launcher icon per densitas
branding/                        # aset logo sumber (PNG + skrip pembuatnya)
```

## Lisensi font

Font **Graen Metal** oleh Nirmana Visual (1001fonts) di `branding/fonts/` dan
`app/src/main/res/font/` adalah **FREE for personal use / demo version**.
Aplikasi ini untuk penggunaan pribadi, jadi lisensi gratisnya cukup. Versi
lengkap (komersial): <https://www.nirmanavisual.com>.
