<div align="center">

<img src="./v2camelicon.png" alt="V2Camel Logo" width="120" />

# V2Camel

**A cross-platform V2Ray / Xray VPN client built with Microsoft Fluent Design 2 — engineered for rock-solid connections, real-time telemetry, and effortless usability.**

[![License: GPL v3](https://img.shields.io/badge/License-GPLv3-blue.svg)](./LICENSE)
[![Android](https://img.shields.io/badge/Android-7.0%2B%20(API%2024)-3DDC84?logo=android&logoColor=white)](https://github.com/notraminpay/v2camel/tree/android)
[![Windows](https://img.shields.io/badge/Windows-Coming%20Soon-0078D4?logo=windows&logoColor=white)](https://github.com/notraminpay/v2camel/tree/windows)
[![macOS](https://img.shields.io/badge/macOS-Coming%20Soon-000000?logo=apple&logoColor=white)](https://github.com/notraminpay/v2camel/tree/mac)
[![Latest Release](https://img.shields.io/github/v/release/notraminpay/v2camel?label=Release&color=brightgreen)](https://github.com/notraminpay/v2camel/releases/latest)

</div>

---

## Downloads

> [!NOTE]
> Pre-built APK packages are published on the [**GitHub Releases**](https://github.com/notraminpay/v2camel/releases/latest) page. If you aren't sure which ABI your phone uses, pick **Universal** or **arm64-v8a** (most modern Android devices).

<div align="center">

| Platform | Download | Status |
| :--- | :---: | :--- |
| **Android** *(Universal / arm64-v8a / armeabi-v7a / x86_64)* | [![Download Android APK](https://img.shields.io/badge/Download-Android%20APK-3DDC84?style=for-the-badge&logo=android&logoColor=white)](https://github.com/notraminpay/v2camel/releases/latest) | **Available** (`v0.2.0` · Android 7.0+) |
| **Windows** *(x64 / ARM64)* | [![Windows Coming Soon](https://img.shields.io/badge/Windows-Coming%20Soon-0078D4?style=for-the-badge&logo=windows&logoColor=white)](https://github.com/notraminpay/v2camel/tree/windows) | Planned |
| **macOS** *(Apple Silicon / Intel)* | [![macOS Coming Soon](https://img.shields.io/badge/macOS-Coming%20Soon-555555?style=for-the-badge&logo=apple&logoColor=white)](https://github.com/notraminpay/v2camel/tree/mac) | Planned |

</div>

---

## Key Features

- **Powered by Xray-core (`AndroidLibXrayLite`)**: Broad protocol and transport support (VLESS, VMess, Trojan, Shadowsocks, WireGuard, REALITY, TLS/uTLS, WebSocket, gRPC, XHTTP, and more).
- **Stable Connection & Handover Recovery**: Foreground VPN service isolation (`hev-socks5-tunnel` + proxy-only mode), automatic `NetworkMonitor` handover recovery, and Quick Settings tile support.
- **Real-Time Telemetry & Diagnostics**: Live uplink/downlink throughput, real-ping latency testing, speed testing, and exit-IP resolution.
- **Routing & Subscriptions**: Built-in routing presets, GeoIP/GeoSite rulesets, and background subscription syncing with quota/expiry header parsing.
- **Fluent Design 2 UI**: Clean Jetpack Compose interface inspired by Microsoft Fluent 2 with light/dark theme support.

---

## Repository & Branch Structure

| Branch / Directory | Description |
| :--- | :--- |
| `main` | Shared documentation, architecture specs, design tokens, and cross-platform assets |
| [`android`](./android) | Android client (Kotlin, Jetpack Compose, `AndroidLibXrayLite`) |
| [`windows`](./windows) | Windows client *(planned)* |
| [`mac`](./mac) | macOS client *(planned)* |
| [`research/`](./research/README.md) | Engineering research, protocol specifications, Fluent 2 tokens, and telemetry specs |

---

## Build from Source (Android)

### Prerequisites
- **JDK 17**
- **Android Studio** (or Android SDK with `compileSdk 36`, `minSdk 24`)
- **PowerShell** (to fetch native dependencies)

### Steps

1. **Clone the repository** (use the `android` branch):
   ```bash
   git clone -b android https://github.com/notraminpay/v2camel.git
   cd v2camel
   ```

2. **Download native dependencies** (`libv2ray.aar`, `geoip.dat`, `geosite.dat` are excluded from Git):
   ```powershell
   .\android\scripts\fetch-native-deps.ps1
   ```

3. **Build the APK**:
   ```powershell
   cd android
   .\gradlew.bat assembleDebug
   ```
   *(For a release build, run `.\gradlew.bat assembleRelease`.)*

---

## License

This project is licensed under the **GNU General Public License v3.0 (GPLv3)** — see the [LICENSE](./LICENSE) file for full details.
