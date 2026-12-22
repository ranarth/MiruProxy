<div align="center">

<img src="app/src/main/res/drawable-nodpi/ic_launcher_art.png" width="120" alt="MiruProxy icon">

# MiruProxy

An AI API key proxy for Android, built for translating light novels, web novels, and manga.

**[Download the latest APK (v1.0.1)](https://github.com/ranarth/MiruProxy/releases/download/v1.0.1/MiruProxy-v1.0.1.apk)** · [All releases](https://github.com/ranarth/MiruProxy/releases)

English · [Bahasa Indonesia](README.id.md)

</div>

## Screenshots

<img src="docs/images/ui-showcase.png" alt="MiruProxy screens: Home, API Playground, Activity Logs, and Settings in Dark and Light themes">

The interface follows the **"Pastel Magical Library"** design system: a pastel lavender palette, a reading mascot and a sleeping kitten, Light / Dark / System themes, and the Mulish, Commissioner, and Source Code Pro fonts bundled with the app.

## Features

- **Multiple API keys**: Gemini, OpenAI, DeepSeek, OpenRouter, Anthropic, or any OpenAI-compatible/custom server.
- **Primary + fallback models** in order, per-model timeout, cache, and chunk splitting.
- **Local/LAN proxy**: Local mode (`127.0.0.1`) or LAN mode (the device's Wi-Fi IP), running as a foreground service, so no separate server is needed.
- **Automatic Port Selection**: if the preferred port is taken, the app automatically tries the fallback range 8788-8799, then a free port from the OS. The displayed endpoint always shows the port that is actually active.
- **API Playground**: test translations right inside the app, with source language Auto Detect.
- **Activity Logs** in terminal style with color-coded filters: Success, Failed, Timeout, Cache, and Fallback. RPM/RPD in the logs are local counters only.
- Interface in **English and Indonesian**.
- API keys are encrypted with the Android Keystore; every proxy request requires a token.

## Requirements

Android 8.0 (API 26) or newer, portrait orientation.

## Installation

1. Download the APK from the [Releases](https://github.com/ranarth/MiruProxy/releases) page.
2. Allow "Install unknown apps" for the app you open the APK with.
3. Install it, then open MiruProxy.

> Note: v1.0.0 was signed with a debug key, while v1.0.1 and later are release-signed. If you installed v1.0.0 before, uninstall it first before installing v1.0.1.

## Provider Configuration

1. Home → Add API Key → pick a provider and enter the key.
2. Models → Fetch → Set Primary, then add fallbacks.
3. Local server (e.g. 9Router in Termux): use the Custom provider with Base URL `http://127.0.0.1:PORT/v1`.
4. Advanced Input (optional): `{"headers":{"HTTP-Referer":"..."},"body":{"temperature":0.3}}`.

## Usage

1. Turn on the Proxy on Home.
2. Copy the Endpoint and Token from Home into your reading app (the token goes in as the API key).
3. If the proxy stops on its own, set the app's battery usage to "Unrestricted".

## Security

- Binds to loopback by default. LAN mode binds to `0.0.0.0` over unencrypted HTTP: only use it on trusted Wi-Fi.
- Every proxy request requires the token.
- Plain HTTP without TLS is only allowed to localhost.
- Android backup is disabled; keys are never written to the logs.

## Development

Requires JDK 17 and Android SDK 35.

```bash
./gradlew :core:test
./gradlew assembleDebug
./gradlew assembleRelease
```

Release APK: `app/build/outputs/apk/release/app-release.apk`.

## Release (GitHub Actions)

```bash
git tag v1.0.1
git push origin v1.0.1
```

`versionName` follows the tag, `versionCode` follows the workflow run number.

---

<div align="center">

Built by **Ranarth**

</div>
