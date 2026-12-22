<div align="center">

<img src="app/src/main/res/drawable-nodpi/ic_launcher_art.png" width="120" alt="Ikon MiruProxy">

# MiruProxy

Proxy API key AI untuk Android, khusus penerjemahan light novel, web novel, dan manga.

**[⬇ Download APK terbaru (v1.0.1)](https://github.com/ranarth/MiruProxy/releases/download/v1.0.1/MiruProxy-v1.0.1.apk)** · [Semua release](https://github.com/ranarth/MiruProxy/releases)

</div>

## 📸 Tampilan

<img src="docs/images/ui-showcase.png" alt="Tampilan MiruProxy: Home, API Playground, Activity Logs, dan Settings dalam tema Dark dan Light">

Tampilannya mengikuti design system **"Pastel Magical Library"** — palet lavender pastel, maskot pembaca dan kucing tidur, tema Light / Dark / System, dengan font Mulish, Commissioner, dan Source Code Pro yang dibundel di aplikasi.

## ✨ Fitur

- **Banyak API key**: Gemini, OpenAI, DeepSeek, OpenRouter, Anthropic, atau server OpenAI-compatible/custom.
- **Primary + fallback model** berurutan, timeout per model, cache, dan pemecahan chunk.
- **Proxy lokal/LAN**: mode Lokal (`127.0.0.1`) atau LAN (IP Wi-Fi perangkat), berjalan sebagai foreground service — tidak perlu server terpisah.
- **Automatic Port Selection**: kalau port pilihan sedang dipakai, aplikasi otomatis mencoba port fallback 8788–8799, lalu port bebas dari OS. Endpoint yang ditampilkan selalu port yang benar-benar aktif.
- **API Playground**: uji terjemahan cepat langsung dari aplikasi, lengkap dengan Auto Detect bahasa sumber.
- **Activity Logs** gaya terminal dengan filter berwarna: Success, Failed, Timeout, Cache, dan Fallback. RPM/RPD di log hanya counter lokal.
- Antarmuka **Bahasa Indonesia dan Inggris**.
- API key dienkripsi dengan Android Keystore; semua request proxy mewajibkan token.

## 📱 Persyaratan

Android 8.0 (API 26) ke atas, orientasi portrait.

## 🚀 Instalasi

1. Unduh APK dari halaman [Releases](https://github.com/ranarth/MiruProxy/releases).
2. Izinkan "Install unknown apps" untuk aplikasi yang membuka file APK.
3. Pasang, lalu buka MiruProxy.

> Catatan: v1.0.0 ditandatangani debug key, sedangkan v1.0.1 ke atas release-signed. Kalau sebelumnya memasang v1.0.0, uninstall dulu sebelum memasang v1.0.1.

## ⚙️ Konfigurasi Provider

1. Home → Add API Key → pilih provider, isi key.
2. Models → Fetch → Set Primary, tambahkan fallback.
3. Server lokal (mis. 9Router di Termux): provider Custom, Base URL `http://127.0.0.1:PORT/v1`.
4. Advanced Input (opsional): `{"headers":{"HTTP-Referer":"..."},"body":{"temperature":0.3}}`.

## ▶️ Menjalankan

1. Nyalakan Proxy di Home.
2. Salin Endpoint dan Token dari Beranda ke aplikasi pembaca (token diisi sebagai API key).
3. Bila proxy mati sendiri, set baterai aplikasi ke "Tanpa batasan".

## 🔒 Keamanan

- Default hanya bind ke loopback. Mode LAN bind ke `0.0.0.0` memakai HTTP tanpa enkripsi: pakai hanya di Wi-Fi tepercaya.
- Semua request proxy mewajibkan token.
- HTTP tanpa TLS hanya diizinkan ke localhost.
- Backup Android dimatikan; key tidak ditulis ke log.

## 🛠️ Teknologi

Kotlin 2.0, Jetpack Compose, Material 3, Coroutines, DataStore, Gson, `HttpURLConnection`.
Font dibundel di `res/font/` (lisensi OFL di `assets/licenses/`).
`core/` adalah Kotlin murni (bisa dites di JVM), `app/` lapisan Android, `legacy/` proxy lama.

## 🧪 Development

Butuh JDK 17 dan Android SDK 35.

```bash
./gradlew :core:test
./gradlew assembleDebug
./gradlew assembleRelease
```

APK release: `app/build/outputs/apk/release/app-release.apk`.

## 📦 Release (GitHub Actions)

```bash
git tag v1.0.1
git push origin v1.0.1
```

`versionName` mengikuti tag, `versionCode` mengikuti nomor run workflow.

### Signing

Buat keystore sekali, simpan cadangannya, jangan di-commit:

```bash
keytool -genkeypair -v -keystore miru.jks -alias miru -keyalg RSA -keysize 4096 -validity 10000
base64 -w0 miru.jks > miru.b64
```

Di repo: Settings → Secrets and variables → Actions, tambahkan `SIGNING_KEYSTORE_BASE64` (isi `miru.b64`),
`SIGNING_STORE_PASSWORD`, `SIGNING_KEY_ALIAS` (`miru`), `SIGNING_KEY_PASSWORD`.
Tanpa secret ini APK ditandatangani debug key dan namanya berakhiran `-debugsigned`.

---

<div align="center">

Built by **Ranarth** 🌸

</div>
