# V2Camel — Cross-Platform Engineering Roadmap (`android/`, `windows/`, `mac/`)

This document defines the multi-platform engineering plan so **V2Camel** launches cleanly on **Android** first while keeping profile schemas, URI parsers, routing rules, and Fluent 2 design tokens consistent across **Windows** and **macOS** branches.

---

## 1. Shared Domain Strategy Across Platforms

To avoid duplicating complex protocol parsing and config generation across 3 codebases (`android/`, `windows/`, `mac/`):

1. **Canonical Profile & Config JSON Schema:**
   - Adopt [`protocols-spec.json`](./protocols-spec.json) + `v2rayNG`'s `ProfileItem` / `SubscriptionItem` / `RulesetItem` data models as the cross-platform interchange schema (enabling seamless backup/export between V2Camel Android, Windows, and macOS).
   - Support 100% of `v2rayNG` URI schemes (`vless://`, `vmess://`, `trojan://`, `ss://`, `hysteria2://`, `hy2://`, `wireguard://`, `masque://`, `socks://`, `socks4://`, `socks5://`, `http://`, `v2rayn://`) plus WireGuard `.conf` and raw Xray/v2fly JSON.
2. **Core Abstraction (`CoreEngineAdapter`):**
   - Every platform implements the same logical interface:
     - `start(configJson: String, mode: RunMode)` (`VPN_TUN`, `PROXY_ONLY`, `ROOT_SYSTEM`)
     - `stop()` / `reload(configJson: String)`
     - `queryTrafficStats(): List<OutboundTrafficStat>`
     - `measureDelay(url: String): Long`
     - `measureOutboundDelay(configJson: String, url: String): Long`
     - `querySysStats(): CoreSysStats`
     - `queryObservatoryStatus(): List<OutboundHealth>`
3. **Shared Fluent 2 Design Tokens:**
   - [`fluent2-tokens.json`](./fluent2-tokens.json) acts as the single source of truth for colors, radii, spacing, typography, and motion across Compose (Android), WinUI 3 (Windows), and SwiftUI/Desktop (macOS).

---

## 2. Platform Branch Specifications

### 2.1 Phase 1 — `android/`
- **Language & UI:** Kotlin + Jetpack Compose + Custom `V2CamelFluentTheme` (Fluent 2 tokens, optional `fluentui-android` / `fluent-system-icons`).
- **SDK & Build Baseline (matching `v2rayNG` 2.4.5):**
  - `minSdk = 24` (Android 7.0), `targetSdk = 37`, `compileSdk = 37.1`, Java 17/21 toolchain.
  - NDK `30.0.16248370` with 16 KB ELF page alignment (`-Wl,-z,max-page-size=16384`).
  - ABIs: `arm64-v8a`, `armeabi-v7a`, `x86_64`, `x86` (+ split APKs & universal APK).
  - Storage: Multi-process `MMKV` (`mmkv-static`) + encrypted/ZIP backup + WebDAV sync.
- **Networking Stack:**
  - `AndroidLibXrayLite` (or V2Camel fork adding `QuerySysStats` + `QueryObservatoryStatus`) compiled via `gomobile` → `libv2ray.aar` (`libgojni.so`).
  - `hev-socks5-tunnel` compiled with `-DPKGNAME=com/v2camel/android/service` → `libhev-socks5-tunnel.so` (JNI for VPN mode) + `libhevsockstun.so` (executable for optional Root mode).
  - Xray native `tun` inbound supported as toggle for Android 10+ per-app process routing (`ConnectivityManager.getConnectionOwnerUid`).
  - Optional `v2fly/v2ray-core` plugin/flavor for legacy `quic`/`h2` and `v2fly` v5 features (`vlite`, `meek`, `tlsmirror`).
- **System Integrations:**
  - `VpnService` (`SUPPORTS_ALWAYS_ON = true`), `NetworkMonitor` (handover recovery), `QSTileService` (Quick Settings Tile), Home Screen Widget, `BootReceiver`, Deep-link `v2camel://` + `v2rayng://` intent filters, CameraX + ZXing QR scanner, `WorkManager` periodic subscription updater.

### 2.2 Phase 2 — `windows/`
- **UI Framework:** **WinUI 3 (Windows App SDK)** in C#/.NET (native Fluent 2 Mica/Mica Alt/Acrylic, `NavigationView`, `SettingsExpander`, `InfoBar`, Tray Icon) — *or* C# Avalonia / Kotlin Compose Multiplatform if sharing UI code is prioritized over native WinUI 3 Mica.
- **Core Execution (following `2dust/v2rayN` architecture):**
  - Spawn & supervise `xray.exe` and `v2ray.exe` child processes (plus optional `sing-box.exe` for TUIC).
  - Communicate over Xray/v2fly **gRPC API** (`127.0.0.1:<apiPort>`) for `StatsService` (`QueryStats`, `GetSysStats`) and `ObservatoryService` (`GetOutboundStatus`)!
- **Traffic Capture Modes:**
  - **System Proxy mode:** Configure Windows Internet Settings (`WinINET` registry + `InternetSetOption` refresh) + local loopback exception for UWP apps.
  - **TUN mode (Global VPN):** Use **WinTUN** (`wintun.dll`, natively supported by Xray-core's `tun` inbound and `sing-box`), running with UAC elevation or a Windows Service helper so non-admin users can toggle TUN seamlessly.

### 2.3 Phase 3 — `mac/`
- **UI Framework:** **SwiftUI** (macOS native Menu Bar extra + main Fluent-2-tokenized window with `.ultraThinMaterial` vibrancy) — *or* Compose Multiplatform Desktop.
- **Core Execution:**
  - Bundle universal (`arm64` + `x86_64`) `xray` and `v2ray` binaries, controlled via local gRPC API for live stats/observatory/sys-stats.
- **Traffic Capture Modes:**
  - **System Proxy mode:** Manage macOS `networksetup` (`-setwebproxy`, `-setsecurewebproxy`, `-setsocksfirewallproxy`) on active interfaces.
  - **TUN mode (Global VPN):**
    - *App Store / Sandboxed path:* Apple `NetworkExtension` (`NEPacketTunnelProvider`) embedding a Go xcframework (`LibXray` / `hev-socks5-tunnel` over `utun` FD).
    - *Direct DMG / Developer ID path:* Privileged LaunchDaemon helper or `utun` via `xray` `tun` inbound (`root` helper) for maximum throughput without `NEPacketTunnelProvider`'s 50 MB memory cap!

---

## 3. Android Implementation Milestones (Recommended Sequence)

1. **M1 — Native & Core Foundation:** Build/integrate `libv2ray.aar` (`Xray-core` v26.11.9) and `hev-socks5-tunnel` (`libhev-socks5-tunnel.so`), set up MMKV storage, `CoreServiceManager`, `CoreVpnService`, `CoreProxyOnlyService`, and `NetworkMonitor`.
2. **M2 — Protocol & Config Engine:** Port & unit-test all URI parsers (`VlessFmt`, `VmessFmt`, `TrojanFmt`, `ShadowsocksFmt`, `Hysteria2Fmt`, `WireguardFmt`, `MasqueFmt`, `SocksFmt`, `V2rayNFmt`, `CustomFmt`), `CoreOutboundBuilder`, `CoreConfigContextBuilder`, `CoreConfigManager`, `SubscriptionInfoParser`, and routing/DNS presets.
3. **M3 — Telemetry & Diagnostics Pipeline:** Implement daemon `TelemetryAggregator` (outbound deltas + `TProxyGetStats` + screen-aware cadence), `RealPingWorkerService`, `SpeedtestManager` (exit IP/country/ASN), and extended Go bindings (`SysStats`, `ObservatoryStatus`).
4. **M4 — Fluent 2 Compose UI:** Build `V2CamelFluentTheme` from `fluent2-tokens.json` and implement the 4 core screens (Home Hero + Live Charts, Profiles + Two-Mode Editor, Routing/DNS/Diagnostics, Settings) + Quick Settings Tile & QR Scanner.
5. **M5 — Hardening & Device Verification:** Test cold start, duplicate start, stop-during-setup, Wi-Fi ↔ 5G handover, Always-On VPN reboot recovery, 16 KB page-size device boot, and battery/memory profiling in `:daemon`.

---

## 4. Technical Risks & Mitigations Register

| Risk | Platform | Impact | Mitigation |
| :--- | :--- | :--- | :--- |
| **VPN `:daemon` OOM / LMK Kill** | Android | Drops tunnel under heavy load | Default to `hev-socks5-tunnel` (C/lwIP uses far less heap than Go gVisor netstack); expose `SysStats` memory gauge; bound `RealPingWorkerService` concurrency. |
| **DNS Leaks or Private DNS Deadlock** | Android | Broken resolution or traffic leak | Include `v2rayNG`'s Private DNS host override map (`dns.cloudflare.com`, `dns.google`, etc.), enforce `route` + `dns-out` rule on port 53, and pre-resolve outbound domains (`resolveOutboundDomainsToHosts`). |
| **Wi-Fi ↔ Cellular Handover Hang** | Android | VPN stays "connected" with 0 throughput | Replicate `NetworkMonitor` (`requestNetwork` + 1s debounce + `setUnderlyingNetworks` + in-place `reloadCore()`). |
| **macOS `NEPacketTunnelProvider` 50 MB RAM Cap** | macOS | Network Extension crashes under Go GC | Use `GOMEMLIMIT` + `GOGC` tuning in Go core, or provide privileged LaunchDaemon `utun` mode for direct DMG distribution. |
| **Google Play `VpnService` Policy** | Android | Store rejection if FGS/VPN justification unclear | Declare `FOREGROUND_SERVICE_SPECIAL_USE` (`vpn` subtype) accurately, use `VpnService` strictly for user-initiated VPN/anti-censorship tunneling, and avoid deceptive background data collection. |
| **Xray-core vs v2fly Config Drift** | All | Old `quic`/`h2` URIs fail on Xray-core | Detect `network == "quic" | "h2"` on import; warn clearly with one-tap "Migrate to XHTTP" or "Run with v2fly Core" guidance. |
