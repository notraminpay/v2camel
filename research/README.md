# V2Camel — Engineering Research & Architecture Dossier

> **Phase:** Research & Technical Specification (Pre-Implementation)
> **Target Platforms:** Android (Phase 1) → Windows & macOS (Phase 2)
> **Core Baseline:** `2dust/v2rayNG` (v2.4.5 / master), `XTLS/Xray-core` (v26.11.9), `v2fly/v2ray-core` (v5.57.2)
> **Design System:** Microsoft Fluent Design 2 (`fluent2.microsoft.design`, `microsoft/fluentui-android` v0.3.17, WinUI 3 / Fluent 2 tokens)

---

## 1. Product Vision & Three Core Pillars

**V2Camel** is a multi-platform V2Ray/Xray VPN client designed to combine **2dust/v2rayNG**-grade protocol coverage and performance with a modern, approachable **Fluent Design 2** interface and first-class telemetry.

| Pillar | Engineering Objective |
| :--- | :--- |
| **1. Stable & Powerful Connection** | Full protocol/transport parity with `v2rayNG` + `Xray-core` (+ optional `v2fly` compatibility), zero-drop network handover recovery (`NetworkMonitor`), high-throughput packet forwarding (`hev-socks5-tunnel` JNI + Xray `tun` fallback for per-app routing), proper foreground `:daemon` process isolation, and automatic observatory/balancer failover. |
| **2. Great Monitoring & Data Visibility** | Real-time uplink/downlink throughput (split by `proxy` vs `direct` vs `block`), TUN packet counters (`hev-socks5-tunnel`), core runtime health (`SysStats`: goroutines, memory, GC, uptime), live latency/real-ping/exit-IP diagnostics, per-app/per-domain rule visibility, and subscription quota/expiry tracking—without draining battery when the screen is off. |
| **3. Beauty & Usability (Fluent Design 2)** | Clean 3-tier Fluent 2 Design Token system (Global → Alias/Semantic → Control), light/dark neutral surfaces with 1px stroke hierarchy, subtle dual-layer elevation, smooth physics-based motion, and progressive disclosure: simple one-tap Connect & human-readable health cards for everyday users, plus full Pro inspection for power users. |

---

## 2. Research Index

| File | Format | Contents |
| :--- | :--- | :--- |
| [`architecture-and-cores.md`](./architecture-and-cores.md) | Markdown | Android multi-process VPN architecture (`v2rayNG`), `AndroidLibXrayLite` gomobile bridge, `hev-socks5-tunnel` vs Xray TUN, `Xray-core` vs `v2fly/v2ray-core` capability diff, root/proxy-only modes, and stability patterns. |
| [`protocol-and-feature-matrix.md`](./protocol-and-feature-matrix.md) | Markdown | Exhaustive specification of every protocol, transport, security/stealth layer (TLS, uTLS, ECH, REALITY, MLDSA65, FinalMask), URI share-link syntax, DNS/FakeDNS, routing rules, PolicyGroups, ProxyChains, and subscriptions. |
| [`protocols-spec.json`](./protocols-spec.json) | JSON | Machine-readable schema of supported protocols, transports, security modes, URI query parameters, and core compatibility flags (`xray` vs `v2fly`) for parser/validator code generation. |
| [`monitoring-and-telemetry.md`](./monitoring-and-telemetry.md) | Markdown | Telemetry data pipeline, `Xray-core` Stats & Observatory APIs, `hev-socks5-tunnel` packet stats, real-ping concurrency design, IP/Geo diagnostics, and UX dashboard layouts. |
| [`monitoring-metrics.json`](./monitoring-metrics.json) | JSON | Machine-readable catalog of every metric, source API, polling cadence, unit, and UI widget binding. |
| [`fluent2-design-system.md`](./fluent2-design-system.md) | Markdown | Microsoft Fluent 2 architecture for Android Jetpack Compose (and future Windows/macOS alignment), evaluation of `microsoft/fluentui-android` vs `compose-fluent-ui` vs custom token layer, and V2Camel screen/UX blueprints. |
| [`fluent2-tokens.json`](./fluent2-tokens.json) | JSON | Fluent 2 Global & Alias design tokens (Light/Dark colors, typography ramp, corner radius, spacing, elevation, motion curves) ready to translate into Kotlin/Compose, WinUI, and SwiftUI. |
| [`cross-platform-roadmap.md`](./cross-platform-roadmap.md) | Markdown | Architecture for `android/`, `windows/`, and `mac/` branches, shared schema strategy, platform-specific TUN/proxy mechanics, build/NDK/ABI requirements, and risk register. |

---

## 3. Verified Baseline Versions (Snapshot: December 2026)

| Component | Verified Version / Revision | Source Repository |
| :--- | :--- | :--- |
| **v2rayNG** | `2.4.5` (versionCode `765`, `master` branch) / `2.3.15` latest tag | `2dust/v2rayNG` |
| **AndroidLibXrayLite** | `libVersion = 40`, Go `1.27`, `xray-core v1.260327.1-0.20261109052709-676eaf66f8f0` | `2dust/AndroidLibXrayLite` |
| **Xray-core** | `v26.11.9` | `XTLS/Xray-core` |
| **v2ray-core** | `5.57.2` (`master` `core.go`) / `v5.53.0` latest tag | `v2fly/v2ray-core` |
| **hev-socks5-tunnel** | Submodule JNI (`libhev-socks5-tunnel.so`) + Root exec (`libhevsockstun.so`) | `heiher/hev-socks5-tunnel` |
| **Fluent UI Android** | `0.3.17` (`FluentUIAndroid`, Compose v2 + XML v1) | `microsoft/fluentui-android` |
| **Compose Fluent UI** | `0.1.0` (Compose Multiplatform community library) | `compose-fluent/compose-fluent-ui` |
| **Android Toolchain (v2rayNG ref)** | AGP `9.5.3`, Kotlin `2.5.0`, Compose BOM `2026.12.00`, `minSdk 24`, `compileSdk 37.1`, `targetSdk 37`, NDK `30.0.16248370` | `V2rayNG/gradle/libs.versions.toml` & `app/build.gradle.kts` |
