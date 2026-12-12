# V2Camel

A cross-platform V2Ray/Xray VPN client built with **Microsoft Fluent Design 2**, focused on stable connections, real-time telemetry/visibility, and a clean user experience across **Android**, **Windows**, and **macOS**.

---

## Repository Structure & Branches

| Path / Branch | Purpose |
| :--- | :--- |
| `main` | Shared documentation, architecture specs, design tokens, and cross-platform assets |
| `android` (`android/`) | Android client (Kotlin / Jetpack Compose + `AndroidLibXrayLite`) |
| `windows` (`windows/`) | Windows client *(planned)* |
| `mac` (`mac/`) | macOS client *(planned)* |
| `research/` | Engineering research, protocol matrices, Fluent 2 design tokens, and telemetry specs (see [research/README.md](./research/README.md)) |

---

## Getting Started (Android)

1. **Fetch native dependencies** (`libv2ray.aar`, `geoip.dat`, `geosite.dat` are excluded from Git):
   ```powershell
   .\android\scripts\fetch-native-deps.ps1
   ```
2. Open `android/` in **Android Studio** (or build via Gradle):
   ```powershell
   cd android
   .\gradlew.bat assembleDebug
   ```

---

## Documentation

- [Engineering Research & Architecture Dossier](./research/README.md)
- [Cross-Platform Roadmap](./research/cross-platform-roadmap.md)
- [Fluent Design 2 System](./research/fluent2-design-system.md)
