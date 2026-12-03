# MuseKing

Aplikasi Android untuk menjalankan beberapa akun [Muse](https://muse.ai) dalam
satu aplikasi. Tiap akun login di **proses Android-nya sendiri** dengan
direktori data WebView sendiri, jadi cookie/sesi antar akun tidak pernah
bercampur.

> Dibuat dari nol (clean-room) sebagai pengganti MuseMultiAccount — bukan
> fork dan bukan salinan kodenya.
>
> Versi saat ini: **0.1.5**.

## Download

APK terbaru: **[MuseKing 0.1.5](https://github.com/fjrspl99/muse-king/releases/download/v0.1.5/MuseKing-0.1.5.apk)** — atau lihat semua rilis di [halaman Releases](https://github.com/fjrspl99/muse-king/releases). APK ini debug-signed; izinkan instalasi dari sumber tidak dikenal saat memasang.

## Fitur

- **Dashboard** (Jetpack Compose + Material 3): kartu akun dengan avatar
  foto/inisial, pill status sesi, badge, dan waktu terakhir dibuka.
  Hero card gradasi biru royal → biru soft dengan garis putih tipis.
- **Avatar akun**: tiap akun bisa pakai foto profil sendiri (pilih dari
  galeri lewat photo picker, tanpa izin storage; foto disalin ke
  penyimpanan internal, maks 512px). Tanpa foto, tetap tampil inisial.
  Foto di balloon sesi tampil **bulat penuh**.
- **Multi-akun**: sampai 10 slot akun. Tambah, ubah nama, hapus. Menghapus
  akun ikut menghapus direktori data WebView-nya (`app_webview_<slot>`) —
  sesi benar-benar logout.
- **Sesi terisolasi per proses**: tiap akun jalan di proses `:acc_01` …
  `:acc_10` (`WebView.setDataDirectorySuffix()` di `Application.onCreate()`).
- **Sesi fullscreen + balloon**: layar sesi adalah WebView fullscreen
  tanpa URL bar. Balloon mengambang (pill gelap foto bulat + nama akun +
  "▾") bisa diseret ke mana saja; tap balloon membuka menu ganti akun
  (➤ = akun aktif), Menu Utama, ＋ Tambah akun, dan Muat ulang. Posisi
  balloon tersimpan antar sesi.
- **Notifikasi balasan selesai**: saat Muse selesai menjawab di akun yang
  sedang tidak dibuka, muncul notifikasi per akun (bisa di-mute per akun).
- **Token meter**: persentase pemakaian token dari panel Settings → General
  (best-effort; kalau tidak bisa dibaca, tampil "—").
- **Download**: lewat DownloadManager dengan cookie sesi; file `blob:`/`data:`
  lewat bridge JS ke aplikasi lalu disimpan ke folder Downloads.
- **Tab Sesi & Pengaturan**: Sesi = daftar sesi dengan aksi Buka/Tutup;
  Pengaturan = ganti bahasa aplikasi (Bahasa Indonesia, English, 中文, 日本語)
  dan info versi. Bottom nav: Akun / Sesi / Pengaturan.
- **Empat bahasa**: Bahasa Indonesia, English, 中文, 日本語 — berlaku ke seluruh
  aplikasi termasuk menu balloon.
- **Branding King Jarbi**: logo hero + ikon launcher (tulisan "Muse" +
  "— KING —", tanpa mahkota, latar biru royal).

## Keamanan

- `android:allowBackup="false"` (cookie sesi tidak bisa diambil lewat backup).
- Script yang di-inject ke halaman **hanya** jalan kalau host-nya `muse.ai`.
- Bridge JS tidak pernah membaca `document.cookie` / `localStorage`.
- Tanpa cleartext traffic; `PendingIntent.FLAG_IMMUTABLE`.
- **0.1.5 (hasil pentest WebView)**: balloon sesi menampilkan chip host
  (muse.ai = biru, host lain = kuning + "⚠") dan semua navigasi keluar
  muse.ai dilempar ke browser sistem (kecuali redirect chain di load
  pertama); bridge JS diganti `WebMessageListener` yang terikat asal
  `https://muse.ai` saja; muse.ai di-certificate-pinning; download
  menolak non-https dan hanya mengirim cookie ke muse.ai; notifikasi
  balasan disembunyikan dari lock screen; broadcast tutup-sesi dikunci
  permission signature; akses `file://` dimatikan; download bridge
  dibatasi 50 MB.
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
    i18n/                        # LocaleHelper (ganti bahasa)
    theme/                       # warna + tema Material 3 (krem/biru/emas)
    ui/                          # DashboardActivity (+ Avatar)
    session/                     # SessionActivity + balloon sesi
    js/                          # payload JS (reply watcher, token meter)
    notify/                      # channel + pengiriman notifikasi
  res/
    drawable/                    # logo hero (ikon Ayaha), ikon launcher, notifikasi
    font/                        # Fauna Pro (lihat lisensi di bawah)
    mipmap-*/                    # launcher icon per densitas
    values/ values-en/ values-zh/ # strings Indonesia / Inggris / Tionghoa
branding/                        # aset logo sumber (PNG + skrip pembuatnya)
```

## Lisensi font

- **Fauna Pro** (1001fonts, free for commercial use) di
  `app/src/main/res/font/fauna_pro_demo_regular.otf` — dipakai untuk
  subtitle "KINGJARBI" dan subheading "— KING —" di ikon launcher.
- **Ayaha** (Pedro Teixeira Foundry, via FontSpace) — dipakai hanya untuk
  me-render kata "Muse" di ikon launcher lewat FontSpace render API;
  file font-nya **tidak** dibundel di aplikasi (demo/personal-use).
- **Graen Metal** (Nirmana Visual) sudah **dihapus** dari aplikasi di
  0.1.3c dan tidak dipakai di mana pun lagi.
