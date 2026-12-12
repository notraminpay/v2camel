# V2Camel — Microsoft Fluent Design 2 UI/UX Engineering Spec

V2Camel's third core pillar is **beauty, clarity, and usability built on Microsoft Fluent Design 2**, starting on **Android (Jetpack Compose)** and extending cleanly to **Windows (WinUI 3 / Fluent 2)** and **macOS (SwiftUI / Compose Multiplatform)**.

---

## 1. Fluent 2 Design Foundations & Token Architecture

Fluent 2 (`fluent2.microsoft.design`) organizes every visual property into a **3-tier Design Token hierarchy** rather than hardcoded values:

1. **Global Tokens:** Context-free primitives (raw color ramps, spacing increments on a 4dp grid, corner radii, font sizes/weights, shadow blur/offset values).
2. **Alias (Semantic) Tokens:** Intent-driven mappings (`neutralBackground1`, `neutralBackground2`, `brandBackground1`, `neutralForeground1`, `neutralStroke1`, `statusSuccessBackground1`, `statusDangerForeground1`) that automatically resolve for **Light**, **Dark**, and **High Contrast** modes.
3. **Control Tokens:** Component-level bindings (e.g., `ButtonTokens`, `CardTokens`, `PillTokens`) pulling from Alias tokens so component styling stays consistent across screens and platforms.

### Core Fluent 2 Aesthetic Rules for V2Camel
- **Calm Neutral Canvas + Purposeful Brand Accent:** Use layered neutral surfaces (`#FAFAFA` / `#FFFFFF` on Light; `#141414` / `#1F1F1F` / `#292929` on Dark) so live telemetry colors (connected emerald, throughput blue/teal, warning amber, error red) carry clear semantic meaning rather than visual noise.
- **Stroke + Subtle Elevation Hierarchy:** Unlike Material Design's heavy drop shadows, Fluent 2 defines depth through **surface luminosity steps + crisp 1dp hairline strokes** (`neutralStroke2` `#E0E0E0` light / `#3D3D3D` dark) paired with restrained two-part shadows (key + ambient) on elevated flyouts, sheets, and dialogs (`4dp`, `8dp`, `16dp`).
- **Standardized Corner Radii:**
  - `2dp` (`Small`): Compact badges, protocol micro-tags (`VLESS`, `REALITY`, `H3`).
  - `4dp` (`Medium`): Inputs, dropdowns, compact buttons, list row highlights.
  - `8dp` (`Large`): Standard cards (server cards, telemetry cards, settings groups).
  - `12dp` (`XLarge`): Hero Connect card, modal dialogs, bottom sheets.
  - `Circle / Pill (50%)`: Status pills, connect toggle / FAB, filter chips, switches.
- **Typography Scale (Android: Roboto / variable sans with tabular numerals `tnum` for live speeds & ping):**
  - `Display / Title 1` (`28sp` SemiBold) for hero connection status & primary speed readouts
  - `Title 2` (`20sp` SemiBold) for screen headers & card titles
  - `Body 1 Strong` (`14sp` SemiBold) for server names & primary labels
  - `Body 1` (`14sp` Regular) for descriptions
  - `Caption 1 / 2` (`12sp` / `10sp`) for protocol badges, timestamps, and axis labels
  - **Rule:** Always apply `fontFeatureSettings = "tnum"` on latency (`42 ms`), speed (`12.4 MB/s`), and quota numbers so live updates never cause horizontal jitter!
- **Fluent 2 Motion:** Fast, physics-inspired ease-out enters (`150–250ms` cubic-bezier `(0.0, 0.0, 0.2, 1.0)`), crisp micro-interactions (`100ms`), and smooth state transitions on the Hero Connect ring/pill.

---

## 2. Android Implementation Options: Library Evaluation

| Option | Details & Verified Status | Verdict for V2Camel |
| :--- | :--- | :--- |
| **1. `microsoft/fluentui-android` (Official)** | Latest `v0.3.17` (`FluentUIAndroid`, Maven `com.microsoft.fluentui:*`). Includes Compose v2 modules (`fluentui_core` `0.3.12`, `fluentui_controls`, `fluentui_drawer`, `fluentui_listitem`, `fluentui_progress`, `fluentui_topappbars`, `fluentui_notification`, `fluentui_icons`) with `FluentTheme`, `AliasTokens`, `ControlTokens`. | **Good for tokens & standard controls** (`ListItem`, `BottomSheet`, `PillTabs`, `AppBar`, `Button`), though built around Microsoft 365 styling and brings legacy transitive dependencies (`appcompat`, `material`). |
| **2. `compose-fluent/compose-fluent-ui` (Community KMP)** | Latest `v0.1.0` (`io.github.compose-fluent:fluent:v0.1.0`). Targets Android, Desktop (Windows/macOS/Linux), iOS, Wasm. Provides `Mica`, `MicaAlt`, `Acrylic`, `Expander`, `NavigationView`, `InfoBar`, `CommandBar`. | **Great reference / optional desktop KMP bridge**, but explicitly marked *experimental* (`v0.1.0`) with APIs subject to breaking changes. |
| **3. Custom `V2CamelFluentTheme` (Recommended Hybrid)** | Implement our own clean `CompositionLocal`-backed Fluent 2 token system (`V2CamelFluentTheme` modeled directly on Fluent 2 official tokens in [`fluent2-tokens.json`](./fluent2-tokens.json)) atop `androidx.compose.foundation` + `material3` (for system edge-to-edge/IME/accessibility interop) + Fluent System Icons (`com.microsoft.design:fluent-system-icons`). Optionally pair with `fluentui_core` / `fluentui_icons` or keep 100% zero-bloat Compose! | **Recommended for V2Camel.** Gives pixel-exact Fluent 2 parity across Android, Windows (WinUI 3), and macOS without fighting experimental library bugs or Office-specific assumptions, while keeping APK size minimal. |

---

## 3. V2Camel UX & Information Architecture (Easy to Use & Understand)

`v2rayNG` exposes raw technical fields up front, which intimidates non-expert users. **V2Camel** uses **Progressive Disclosure**:

### Top-Level Navigation (4 Clean Destinations)
On mobile: **Fluent Bottom Navigation Bar** (or **Navigation Rail / Left NavigationView** on tablets, Windows, and macOS):
1. **Home (Connect & Live Monitor)**
   - **Hero Connection Card:** One-tap Connect button with animated Fluent ring/pulse, clear plain-English status (`Protected via Germany • VLESS Reality`), session timer, and current network badge (`Wi-Fi` / `5G`).
   - **Live Telemetry Card:** Real-time `↓ Download` / `↑ Upload` speeds + 60s sparkline graph + Latency (`42 ms`) + Exit IP (`185.x.x.x`) + Traffic Split bar (`Proxy` vs `Direct` vs `Blocked`).
   - **Quick Server Switcher Pill:** Shows active profile + subscription quota bar; tap opens a Fluent Bottom Sheet (`ServerPickerSheet`) with instant search, group pills, and one-tap "Test All & Pick Fastest".
2. **Profiles (Servers & Subscriptions)**
   - **Import Action Bar:** Paste from Clipboard, Scan QR, Add Manually, Add Subscription, Import `.conf` / JSON.
   - **Subscription Group Cards:** Show subscription title, `Used / Total GB` Fluent ProgressBar, expiry countdown, last updated time, and refresh button.
   - **Readable Server Cards:** Instead of cryptic raw strings, show:
     - Server Remark + Country/Tag
     - Clean **Protocol Capsule** (`VLESS`, `VMess`, `Hysteria2`, `WireGuard`, `MASQUE`, `Trojan`, `SS-2022`)
     - Clean **Security/Transport Pill** (`REALITY • Vision`, `XHTTP • TLS`, `QUIC • Salamander`)
     - Color-coded **Latency Pill** (Emerald `<120ms`, Amber `120–300ms`, Red `>300ms / Timeout`)
   - **Two-Mode Server Editor:**
     - *Essential View:* Host, Port, Auth/UUID, Remarks, TLS/SNI.
     - *Advanced / Pro Accordion (`Expander`):* `xhttp` extra JSON, `finalmask` (`fm`), `mldsa65Verify`, `echConfigList`, `pinnedCA256` auto-fetcher, `xdrive` S3/Drive config, `BrowserDialerMode`.
3. **Traffic & Rules (Routing, DNS & Diagnostics)**
   - **Plain-Language Routing Mode Cards:**
     - *Smart Bypass (Recommended):* Bypass LAN & domestic sites (`white` / `white_iran` / `white_russia`), block ads/UDP-443.
     - *Global Proxy:* Tunnel everything except LAN.
     - *Custom Rules:* Visual rule builder (`Domain` / `IP` / `App (Xray TUN)` → `Proxy` / `Direct` / `Block` / `PolicyGroup`).
   - **Per-App Proxy Picker:** Clean search + toggle (`Bypass Selected` vs `Proxy Only Selected`) with app icons.
   - **DNS Summary Card:** Shows active `Remote DNS` (DoH), `Domestic DNS`, `FakeDNS` toggle, and `Region Validation` status with plain explanations.
   - **Live Diagnostics & Logs Tab:** One-tap connectivity self-test, TUN/Core memory stats, and filterable live core logs.
4. **Settings**
   - Grouped into Fluent 2 Settings Cards: *Connection Engine* (`hev-socks5-tunnel` vs `Xray TUN` with clear note explaining per-app rules tradeoff, `IPv6`, `MTU`, `Core Engine`), *Performance & Anti-Censorship* (`Mux.Cool`, `Fragment/Noise`, `Happy Eyeballs`), *Appearance* (Light / Dark / System, Accent color), *Backup & Sync* (Local ZIP + WebDAV), *About*.

---

## 4. Cross-Platform Fluent 2 Mapping (Android → Windows → macOS)

| UI Element | Android (Jetpack Compose) | Windows 11 (WinUI 3) | macOS (SwiftUI / Desktop) |
| :--- | :--- | :--- | :--- |
| **Window Material** | Layered Neutral Surface + optional RenderEffect blur on sheets (API 31+) | **Mica / Mica Alt** (`MicaBackdrop`) + **Acrylic** flyouts | **NSVisualEffectView / `.ultraThinMaterial`** Vibrancy |
| **Top-Level Nav** | Bottom Navigation Bar (Compact) / Navigation Rail (Tablet) | `NavigationView` (Left Compact/Expanded) | Sidebar `NavigationSplitView` |
| **Expandable Advanced Settings** | Fluent Card Accordion (`AnimatedVisibility`) | `SettingsExpander` / `Expander` | `DisclosureGroup` styled with Fluent tokens |
| **Feedback Banner** | Fluent `InfoBar` / Banner Card (`Info`, `Success`, `Warning`, `Error`) | WinUI `InfoBar` | Fluent-styled Banner view |
| **Token Source** | [`fluent2-tokens.json`](./fluent2-tokens.json) → `FluentTheme` | [`fluent2-tokens.json`](./fluent2-tokens.json) → `ThemeResources` | [`fluent2-tokens.json`](./fluent2-tokens.json) → `FluentTokens` |
