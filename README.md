# MiruProxy

Proxy API key AI untuk Android, khusus penerjemahan light novel, web novel, dan manga.

## Features
- Banyak API key: Gemini, OpenAI, DeepSeek, OpenRouter, Anthropic, atau server OpenAI-compatible.
- Primary + fallback model berurutan, timeout per model, cache, pemecahan chunk.
- Proxy dengan endpoint otomatis: mode Lokal (`127.0.0.1`) atau LAN (IP Wi-Fi perangkat), port bisa diubah.
- Antarmuka Bahasa Indonesia dan Inggris.
- Uji terjemahan cepat, log gaya terminal per batch. RPM/RPD di log hanya counter lokal.
- Tema Light / Dark / System. API key dienkripsi dengan Android Keystore.

## Technology Stack
Kotlin 2.0, Jetpack Compose, Material 3, Coroutines, DataStore, Gson, `HttpURLConnection`.
Tampilan mengikuti design system "Pastel Magical Library": font Mulish, Commissioner, dan Source Code Pro dimuat sebagai downloadable Google Fonts lewat Google Play services (tanpa Play services/internet, teks memakai font sistem).
`core/` adalah Kotlin murni (bisa dites di JVM), `app/` lapisan Android, `legacy/` proxy lama.
Server proxy berjalan di dalam aplikasi sebagai foreground service; tidak perlu server terpisah.

## Android Requirements
Android 8.0 (API 26) ke atas, orientasi portrait.

## Installation
Unduh APK dari halaman Releases, lalu izinkan "Install unknown apps".

## Development Setup
JDK 17 dan Android SDK 35.

## API Provider Configuration
1. Home → Add API Key → pilih provider, isi key.
2. Models → Fetch → Set Primary, tambahkan fallback.
3. Server lokal (mis. 9Router di Termux): provider Custom, Base URL `http://127.0.0.1:PORT/v1`.
4. Advanced Input (opsional): `{"headers":{"HTTP-Referer":"..."},"body":{"temperature":0.3}}`.

## Running
1. Nyalakan Proxy Lokal di Home.
2. Salin Endpoint dan Token dari Beranda ke aplikasi pembaca (token diisi sebagai API key).
3. Bila proxy mati sendiri, set baterai aplikasi ke "Tanpa batasan".

## Security
- Default hanya bind ke loopback. Mode LAN bind ke `0.0.0.0` memakai HTTP tanpa enkripsi: pakai hanya di Wi-Fi tepercaya.
- Semua request proxy mewajibkan token.
- HTTP tanpa TLS hanya diizinkan ke localhost.
- Backup Android dimatikan; key tidak ditulis ke log.

## Testing
`./gradlew :core:test`

## Build
`./gradlew assembleDebug` atau `./gradlew assembleRelease`.
APK release: `app/build/outputs/apk/release/app-release.apk`.

## Release (GitHub Actions)
```bash
git tag v1.0.0
git push origin v1.0.0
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
Tanpa secret ini APK ditandatangani debug key dan release ditandai pre-release.

## Repository
https://github.com/ranarth/MiruProxy
