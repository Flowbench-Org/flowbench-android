<div align="center">

**English** · [简体中文](README_zh.md)

<br>

<a href="https://flowbench.org/android">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="./app/src/main/res/drawable-nodpi/flowbench_logo_dark.png">
    <source media="(prefers-color-scheme: light)" srcset="./app/src/main/res/drawable-nodpi/flowbench_logo.png">
    <img src="./app/src/main/res/drawable-nodpi/flowbench_logo.png" alt="FlowBench Android Logo" width="120" height="120">
  </picture>
</a>

<h1>FlowBench Android</h1>

<p><strong>Material 3 Companion App for FlowBench Desktop.</strong></p>

<p>
  <a href="https://github.com/Flowbench-Org/flowbench-android/releases/latest"><img src="https://img.shields.io/badge/Platform-Android%208.0%2B-3DDC84?logo=android&logoColor=white" alt="Platform Android 8.0+"></a>
  <a href="https://github.com/Flowbench-Org/flowbench-android/releases/latest"><img src="https://img.shields.io/github/v/release/Flowbench-Org/flowbench-android?color=3DDC84" alt="Release"></a>
  <img src="https://img.shields.io/badge/UI-Jetpack%20Compose%20%7C%20Material%203-0B57D0" alt="Jetpack Compose Material 3">
  <a href="https://github.com/Flowbench-Org/FlowBench"><img src="https://img.shields.io/badge/Desktop-FlowBench-blue" alt="FlowBench Desktop"></a>
  <a href="LICENSE"><img src="https://img.shields.io/badge/License-MIT-orange" alt="License MIT"></a>
</p>

<p>
  <a href="https://github.com/Flowbench-Org/flowbench-android/releases/latest">Download</a> ·
  <a href="https://flowbench.org/android">Website</a> ·
  <a href="#screenshots">Screenshots</a> ·
  <a href="#features">Features</a> ·
  <a href="PLUGINS.md">Plugins</a> ·
  <a href="#install-end-users">Install</a> ·
  <a href="https://github.com/Flowbench-Org/FlowBench">Desktop</a>
</p>

</div>

---

## Introduction

**FlowBench Android** is the official Material 3 / Material You companion app for [**FlowBench Desktop**](https://github.com/Flowbench-Org/FlowBench). It connects directly to your Windows PC over your local network (LAN) or a virtual LAN (such as **Tailscale**, **ZeroTier**, or **WireGuard**), letting you monitor your PC and connected server agents in real time and remotely start, pause, resume, or stop authorized tests from your phone.

> ⚠️ **Notice & Disclaimer**: FlowBench Android is strictly a **monitor and remote-control companion** — it includes **no local load-testing engine** and **no tunneling / NAT-traversal service**. All tests run on your desktop PC or its connected server agents under FlowBench Desktop's legal-compliance framework (authorized targets only).

## Screenshots

<p align="center">
  <img src="./docs/screenshots/overview.png" width="24%" alt="Overview">
  <img src="./docs/screenshots/local-test.png" width="24%" alt="Local test">
  <img src="./docs/screenshots/collab.png" width="24%" alt="Collaborative test">
  <img src="./docs/screenshots/servers.png" width="24%" alt="Server agents">
</p>

<p align="center">
  <img src="./docs/screenshots/monitor.png" width="24%" alt="Monitor">
  <img src="./docs/screenshots/plugins.png" width="24%" alt="Installed plugins">
  <img src="./docs/screenshots/marketplace.png" width="24%" alt="Plugin marketplace">
  <img src="./docs/screenshots/settings.png" width="24%" alt="Settings and devices">
</p>

## Features

| Module | Description |
|--------|-------------|
| 🧭 **Setup Wizard & Offline QR Pairing** | Guided 3-step onboarding with built-in **CameraX + ZXing** offline QR scanner (no Google Play Services required), flashlight toggle, gallery QR image import, manual IP/port/code entry, multi-PC switching, and automatic failover across saved LAN & Tailscale candidate IPs |
| 📊 **Overview** | Live PC stress task progress & controls, real-time CPU / RAM / upload & download speed / TCP connections / process count, Server Agents summary with quick Pause All / Resume All / Stop All buttons, latency indicator, and view-only / revoked status banners |
| ⚡ **Tasks** | Live telemetry (Sent / Success / Failed / Live QPS / Avg Latency / Active Threads / Total Sent Traffic), per-target live breakdown, read-only PC test plan with target authorization progress, latest summary report (Avg / P50 / P90 / P99 latency & error breakdown), and collaborative session broadcast stop |
| 🖥️ **Server Agents** | Searchable server list (name, ID, hostname, OS, online/job state), Select All / Select Filtered / Online-Only selection, All-Servers Aggregate telemetry (combined progress, total sent traffic, total QPS, success rate, weighted avg latency, combined server bandwidth), batch & per-node Start / Pause / Resume / Stop, and one-tap jump to node monitor |
| 📈 **Live Monitor** | Switch between your PC and any connected server agent (with inline search and full picker sheet), selectable `1 min` / `5 min` / `15 min` time windows, pause/resume chart toggle, live CPU & Memory trend chart and Network Upload/Download throughput chart |
| 🧩 **Plugins & Marketplace** | Extensible sandboxed **HTML/JS WebView page plugins** (`.html` / `.zip` / `.fbplugin`, automatic Material You CSS theming + permission-gated `window.FlowBench` SDK + in-app console) and instant **JSON language packs** (`.json`), with local file import and SHA-256-verified Plugin Marketplace. See [`PLUGINS.md`](PLUGINS.md) |
| ⚙️ **Settings & Desktop Utilities** | Manage multiple paired PCs, configurable polling interval (`1s` / `1.5s` / `3s` / `5s`), System / Light / Dark themes, **Android 12+ Material You Dynamic Color**, Auto / 中文 / English language switcher, bring desktop window to front, view desktop audit logs, remote PC shutdown (10s countdown with cancel, gated by desktop permission), and **GitHub Releases in-app updater** (GitHub flavor) |

## Security & Compliance

- **Monitor & Remote Control Only**: No load generator runs on Android. Target configuration and written legal authorization remain exclusively on FlowBench Desktop.
- **Compliance Enforcement**: High-rate tasks (`> 500 QPS`) trigger a double-confirmation dialog on Android matching desktop policy.
- **Desktop-Controlled Permissions**:
  - **View-Only Mode**: Turning off remote control on the PC immediately restricts the phone to read-only monitoring.
  - **Remote PC Shutdown**: Explicitly gated by a separate desktop toggle (`Allow remote PC shutdown`) and uses a 10-second cancellable countdown.
- **Per-Device Token Auth**: Short-lived pairing codes (5-minute TTL) exchange for a per-device Bearer token stored as a SHA-256 hash on the PC; individual devices can be revoked anytime from Desktop.
- **Direct LAN / Virtual LAN Only**: Communicates directly over your LAN or Tailscale/ZeroTier/WireGuard network with zero third-party relay servers.

## Install (End Users)

> **FlowBench Android is not yet listed in the official F-Droid repository.** With some exceptions, [F-Droid’s inclusion policy](https://f-droid.org/en/docs/Inclusion_Policy/) calls for at least six months of active public development. The project builds and signs the `-fdroid.apk` on GitHub Releases. This build requires manual updates.

1. Download the latest `FlowBench-Android-v<version>.apk` from [**GitHub Releases**](https://github.com/Flowbench-Org/flowbench-android/releases/latest). Choose the file without the `-fdroid` suffix for in-app updates.
2. Install the APK on your Android device (**Android 8.0 / API 26 or higher**; allow installing from unknown sources if prompted).
3. Pair with **FlowBench Desktop**:
   - Open **FlowBench** on your Windows PC and go to **Mobile Companion (手机互联)** in the sidebar.
   - Enable **Mobile Companion Service** (default port `18765`), and click **Allow in Windows Firewall** if needed.
   - Make sure your phone and PC are on the **same LAN** or the same **Tailscale / ZeroTier / WireGuard** network.
   - Open **FlowBench** on Android and scan the QR code displayed on your PC (or import a screenshot / enter the IP, port, and pairing code manually).

4. **In-App Updates**: On the GitHub Releases build, go to **Settings → App Updates** (or enable **Auto-check on startup**) to detect new GitHub Releases, verify SHA-256 checksums, download the APK with live progress, and launch the Android installer directly (with a browser download fallback).

## Permissions

| Permission | Purpose |
|------------|---------|
| `INTERNET` | Communicate directly with paired FlowBench Desktop PCs over LAN / Tailscale (and query GitHub Releases for updates in the `github` flavor) |
| `ACCESS_NETWORK_STATE` | Check local network connectivity before probing candidate PC addresses |
| `CAMERA` *(optional)* | Scan the pairing QR code on your PC (not required if using gallery import or manual entry) |
| `REQUEST_INSTALL_PACKAGES` *(`github` flavor only)* | Launch Android's package installer after downloading a verified update APK from GitHub Releases (omitted from the `fdroid` flavor) |

## Build from Source & Distribution Flavors (Developers)

Requirements: **JDK 17** and **Android SDK** (`compileSdk 35`, `minSdk 26`).

Two distribution flavors share the same application ID (`com.flowbench.companion`) and disable Google's `DependencyInfoBlock` (`dependenciesInfo.includeInApk = false`) for F-Droid & reproducible builds:

- **`github`** *(default)*: Includes GitHub Releases update checking, SHA-256-verified in-app APK downloader, and `REQUEST_INSTALL_PACKAGES`.
- **`fdroid`**: Omits the self-updater and the `REQUEST_INSTALL_PACKAGES` permission. For now, download updates manually from GitHub Releases.

```powershell
# Run unit tests and build debug APK (github flavor)
.\gradlew.bat testGithubDebugUnitTest assembleGithubDebug
# Output: app\build\outputs\apk\github\debug\app-github-debug.apk
```

To build a **signed release APK**, create a gitignored `keystore.properties` in the project root (or set environment variables `FLOWBENCH_KEYSTORE_PATH`, `FLOWBENCH_KEYSTORE_PASSWORD`, `FLOWBENCH_KEY_ALIAS`, `FLOWBENCH_KEY_PASSWORD`):

```properties
storeFile=C:/path/to/flowbench-android-release.jks
storePassword=your-store-password
keyAlias=flowbench
keyPassword=your-key-password
```

Then run:

```powershell
# GitHub Releases build (with in-app updater)
.\gradlew.bat testGithubDebugUnitTest assembleGithubRelease
# Output: app\build\outputs\apk\github\release\app-github-release.apk

# F-Droid build (without self-updater / REQUEST_INSTALL_PACKAGES)
.\gradlew.bat testFdroidDebugUnitTest assembleFdroidRelease
# Output: app\build\outputs\apk\fdroid\release\app-fdroid-release.apk
```

F-Droid store metadata lives under `fastlane/metadata/android/`, and a ready-to-submit `fdroiddata` recipe draft is provided in [`fdroid/com.flowbench.companion.yml`](fdroid/com.flowbench.companion.yml).

## Tech Stack

- **Language**: Kotlin 2.0
- **UI**: Jetpack Compose + Material 3 (Material You Dynamic Color, Edge-to-Edge)
- **Networking**: OkHttp 4 + Kotlin Coroutines + `kotlinx.serialization`
- **Offline QR Scanner**: AndroidX CameraX + ZXing Core (no Play Services dependency)
- **Testing**: JUnit 4 + `kotlinx-coroutines-test` + OkHttp MockWebServer

---

## License

[MIT License](LICENSE)
