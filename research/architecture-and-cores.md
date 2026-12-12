# V2Camel — Core Architecture & Networking Engine Research

This document captures the verified runtime architecture of `2dust/v2rayNG`, `2dust/AndroidLibXrayLite`, `heiher/hev-socks5-tunnel`, `XTLS/Xray-core`, and `v2fly/v2ray-core`, together with engineering recommendations for **V2Camel**.

---

## 1. High-Level Android Runtime Architecture (Derived from `v2rayNG`)

`v2rayNG` achieves high stability and low overhead by separating the **UI process** from the **background VPN/Core daemon process** and running the Go networking core **in-process via gomobile AAR + C/JNI `hev-socks5-tunnel`** rather than spawning external Go binaries (which are restricted on modern Android SELinux/W^X policies and harder to lifecycle-manage).

```
┌────────────────────────────────────────────────────────────────────────────┐
│ UI Process (MainApplication)                                               │
│  - Jetpack Compose UI (Fluent 2)                                           │
│  - ViewModels + StateFlow                                                  │
│  - MMKV multi-process storage (config, profiles, subscriptions, rulesets)  │
│  - RealPingWorkerService / WorkManager (background batch tests & sub sync) │
└───────────────────────┬─────────────────────────────────▲──────────────────┘
                        │ Explicit Intents (ComponentName) │ Broadcasts (ANG_PACKAGE)
                        │ + OrderedBroadcast ACK           │ + ConnectionTestResult
┌───────────────────────▼─────────────────────────────────┴──────────────────┐
│ Daemon Process (:daemon)                                                   │
│                                                                            │
│  ┌──────────────────┐  ┌──────────────────────┐  ┌──────────────────────┐  │
│  │ CoreVpnService   │  │ CoreProxyOnlyService │  │ CoreRootService      │  │
│  │ (VpnService FGS) │  │ (SOCKS/HTTP FGS)     │  │ (iptables+utun FGS)  │  │
│  └────────┬─────────┘  └──────────┬───────────┘  └──────────┬───────────┘  │
│           └───────────────────────┼─────────────────────────┘              │
│                                   ▼                                        │
│  ┌──────────────────────────────────────────────────────────────────────┐  │
│  │ CoreServiceManager                                                   │  │
│  │  - NetworkMonitor (ConnectivityManager.requestNetwork handover)      │  │
│  │  - CoreConfigContextBuilder → CoreConfigManager → CoreOutboundBuilder│  │
│  │  - NotificationManager (live speed polling every 3s, screen-aware)   │  │
│  │  - XrayProcessFinder (Android Q+ UID lookup via ConnectivityManager) │  │
│  └───────────────┬─────────────────────────────────────┬────────────────┘  │
│                  │ JNI (gomobile Seq)                  │ JNI / Root Exec   │
│                  ▼                                     ▼                   │
│  ┌──────────────────────────────┐     ┌─────────────────────────────────┐  │
│  │ libv2ray.aar (libgojni.so)   │     │ hev-socks5-tunnel               │  │
│  │ (AndroidLibXrayLite)         │     │  - VPN: libhev-socks5-tunnel.so │  │
│  │  - Xray-core v26.11.9        │     │  - Root: libhevsockstun.so      │  │
│  │  - CoreController            │     │  - lwIP TCP/UDP → SOCKS5 :10808 │  │
│  │  - Stats / Delay / CertProbe │     └─────────────────────────────────┘  │
│  └──────────────────────────────┘                                          │
└────────────────────────────────────────────────────────────────────────────┘
```

### Critical Process & Lifecycle Invariants (from `v2rayNG` `service/AGENTS.md`)
1. **Single Source of Truth in `:daemon`:** Never let the UI process assume connection state from a cached boolean. On UI attach (`MSG_REGISTER_CLIENT`), query the daemon and have it reply with `MSG_STATE_RUNNING` or `MSG_STATE_NOT_RUNNING`. Use ordered broadcasts (`resultCode = Activity.RESULT_OK`) when the caller needs to distinguish "handled by daemon" from "daemon dead".
2. **Foreground-First Contract:** In `onStartCommand()` of `CoreVpnService`, `CoreProxyOnlyService`, and `CoreRootService`, call `ensureForeground()` **before** reading config, opening sockets, or launching coroutines—otherwise Android 12+ throws `ForegroundServiceDidNotStartInTimeException`.
3. **Always-On VPN Support:** `CoreVpnService` must handle `intent == null` or `intent.action == VpnService.SERVICE_INTERFACE` (OS-initiated Always-On restart), clearing any stale start-lock left by a killed process and rebuilding config from MMKV without requiring UI process state.
4. **Idempotent Start & Atomic Teardown:**
   - Guard concurrent `onStartCommand` calls with an `AtomicBoolean` lock (`tryLockStart`) or active setup `Job` check.
   - On setup failure, release TUN FD, stop `tun2socks`, stop core, cancel notification, and call `stopSelf()` returning `START_NOT_STICKY` to avoid OS crash-restart loops.
   - On teardown, mark `isStopping = true`, unregister `NetworkMonitor` first, stop `tun2socks` / remove root iptables rules **before** closing the core listener (prevents traffic blackholing/leaks), and close `ParcelFileDescriptor` once with a small grace drain (`~100ms` or async join) so the status-bar VPN key icon disappears cleanly.
5. **Multi-Process Shared Storage:** `v2rayNG` uses `com.tencent:mmkv-static` in multi-process mode so `:daemon`, `:tasks`, and the UI process share profiles, subscriptions, routing rulesets, and settings safely without `SharedPreferences` race conditions.

---

## 2. Two Packet-Capture Modes on Android: `hev-socks5-tunnel` vs Xray `tun` Inbound

`v2rayNG` supports **two** TUN engines in VPN mode (`SettingsManager.isUsingHevTun()`):

| Aspect | `hev-socks5-tunnel` (Default: `PREF_USE_HEV_TUNNEL = true`) | Xray Native `tun` Inbound (`PREF_USE_HEV_TUNNEL = false`) |
| :--- | :--- | :--- |
| **How packets flow** | `VpnService` TUN FD → `libhev-socks5-tunnel.so` (C + lwIP) → Local SOCKS5 (`127.0.0.1:10808`, UDP enabled) → Xray `socks` inbound | `VpnService` TUN FD (`tunFd` passed via `xray.tun.fd` env var) → Xray `tun` inbound (`gVisor` / netstack) directly inside Go |
| **Performance & Memory** | Extremely fast C/lwIP stack, lower Go GC pressure, lower battery & RAM on mobile | Pure Go stack inside Xray; slightly higher Go heap/GC usage under heavy concurrent flows |
| **Per-App Routing inside Xray Rules** | **Not supported** (`canUseProcessRouting()` returns `false` when HEV is active, because HEV terminates sockets into local loopback SOCKS5, hiding original app UID from Xray unless Android VPN `addAllowedApplication`/`addDisallowedApplication` is used) | **Supported on Android 10+ (API 29+)** when `routeOnly` sniffing is enabled: Xray calls `ProcessFinder.findProcessByConnection()` → `ConnectivityManager.getConnectionOwnerUid()` to match `rule.process` (converted from package names to UIDs by `PackageUidResolver`) |
| **DNS Routing** | HEV forwards UDP/53 into SOCKS5; `CoreConfigManager` inserts a high-priority rule `inboundTag=["socks"], port="53" → outboundTag="dns-out"` when Local DNS is on | `CoreConfigManager` inserts `inboundTag=["tun"], port="53" → outboundTag="dns-out"` when Local DNS is on |
| **Tunnel Stats** | Exposes `TProxyGetStats()` returning `[tx_packets, tx_bytes, rx_packets, rx_bytes]` | Stats come from Xray's `StatsManager` counters |

### Crucial Build Note for `hev-socks5-tunnel`
In `heiher/hev-socks5-tunnel/src/hev-jni.c`, the JNI registration binds to `STR(PKGNAME) "/" STR(CLSNAME)` (default `hev/htproxy/TProxyService`). `v2rayNG`'s `compile-hevtun.sh` compiles with:
```bash
APP_CFLAGS="-O3 -DPKGNAME=com/v2ray/ang/service"
APP_LDFLAGS="-Wl,--build-id=none -Wl,--hash-style=gnu"
```
And for 16 KB Android 15/16 page-size compatibility:
```makefile
LOCAL_LDFLAGS += -Wl,-z,max-page-size=16384
LOCAL_LDFLAGS += -Wl,-z,common-page-size=16384
```
**V2Camel Engineering Decision:** Either compile `hev-socks5-tunnel` with `-DPKGNAME=com/v2camel/android/service` matching V2Camel's `TProxyService` class, AND keep the 16 KB page-size linker flags + all 4 ABIs (`arm64-v8a`, `armeabi-v7a`, `x86_64`, `x86`).

---

## 3. Native Bridge: `2dust/AndroidLibXrayLite`

`AndroidLibXrayLite` wraps `XTLS/Xray-core` with `golang.org/x/mobile` (`gomobile bind`) to produce `libv2ray.aar` (`libgojni.so` + Java bindings in package `libv2ray`).

### Exported APIs (Verified in `libv2ray_*.go`)
1. `InitCoreEnv(envPath: String, key: String)`:
   - Sets `xray.location.asset` and `xray.location.cert` to `envPath` (where `geoip.dat`, `geosite.dat`, `geoip-only-cn-private.dat` live).
   - Sets `xray.xudp.basekey` to a device-derived key for XUDP GlobalID encryption.
   - Installs a fallback `corefilesystem.NewFileReader` via `golang.org/x/mobile/asset` (`mobasset.Open`).
2. `NewCoreController(handler: CoreCallbackHandler) -> CoreController`:
   - `CoreCallbackHandler`: `startup(): Long`, `shutdown(): Long`, `onEmitStatus(code: Long, msg: String?): Long`.
3. `CoreController.startLoop(configContent: String, tunFd: Int)` / `stopLoop()`:
   - Loads JSON config via `coreserial.LoadJSONConfig`, sets `xray.tun.fd` env var, instantiates `core.New(config)` and calls `instance.Start()`.
   - `stopLoop()` cancels active delay probes, waits for `probes.Wait()`, closes `instance`, and triggers `Shutdown()`.
4. `CoreController.queryAllOutboundTrafficStats() -> String`:
   - Iterates `corestats.Manager.VisitCounters` for `outbound>>><tag>>>>traffic>>><uplink|downlink>`, atomically reads & resets each counter (`counter.Set(0)`), and returns `"tag,direction,value;..."`.
5. `CoreController.measureDelay(url: String) -> Long` & `Libv2ray.measureOutboundDelay(configJson: String, url: String) -> Long`:
   - `measureDelay`: Measures HTTP GET RTT (2 attempts, takes minimum, 12s total timeout, 6s TLS handshake timeout, expects HTTP `200` or `204`, default `https://www.google.com/generate_204`) through the **running** core.
   - `measureOutboundDelay`: Spins up a stripped headless `core.Instance` (only `OutboundConfig`, `DispatcherConfig`, `LogConfig`, `Inbound = nil`) for batch real-ping testing without touching the active VPN!
6. `CoreController.registerProcessFinder(finder: ProcessFinder)`:
   - Registers `corenet.RegisterAndroidProcessFinder` callback for Xray `tun` inbound per-app UID lookup.
7. `Libv2ray.fetchTlsCertSha256(requestJson: String) -> String` & `fetchQuicCertSha256(requestJson: String) -> String`:
   - Performs TLS (TCP) or QUIC (`h3`, TLS 1.3) handshake with `InsecureSkipVerify: true` to extract peer leaf certificate SHA-256 hex for pinning (`pcs` / `pinSHA256`).
8. `Libv2ray.reconcileBrowserDialer(dialerAddr: String)`:
   - Connects Xray's `browser_dialer` transport helper to an Android local HTTP/WebView dialer (`DialerNativeService` / `DialerWebviewService`).
9. `Libv2ray.checkVersionX() -> String`:
   - Returns `"Lib v40, Xray-core v..."`.

### Opportunity for V2Camel Core Fork (`AndroidLibV2Camel` / `libv2camel`)
To power V2Camel's **Great Monitoring & Telemetry** pillar without slowing down the data plane, V2Camel can extend `AndroidLibXrayLite` with clean, zero-allocation Go bindings for:
- `QuerySysStats()` → JSON/packed string from `runtime.MemStats` / `runtime.NumGoroutine()` + core uptime.
- `QueryObservatoryStatus()` → reads `observatory.Observer` state (per-outbound `alive`, `delay`, `last_error_reason`, `last_seen_time`, `last_try_time`) when using PolicyGroup balancers.
- `QueryInboundTrafficStats()` → optional inbound counter breakdown.
- Structured log ring-buffer callback or channel (avoiding scraping Android `logcat` subprocesses).

---

## 4. Network Handover & Connection Stability Engineering

A major cause of VPN "frozen connection" bugs on mobile is **make-before-break network handover** (e.g., walking out of Wi-Fi onto LTE/5G, or vice versa). `v2rayNG`'s `NetworkMonitor.kt` solves this cleanly on Android P+ (API 28+):

1. **Why `registerDefaultNetworkCallback` fails:** `ConnectivityManager.registerDefaultNetworkCallback` returns the app's own `VpnService` interface once connected, creating a blind spot.
2. **Solution:** Request the physical underlying internet network with `NetworkRequest.Builder().addCapability(NET_CAPABILITY_INTERNET).addCapability(NET_CAPABILITY_NOT_RESTRICTED).build()` via `connectivity.requestNetwork(request, callback)` (requires `CHANGE_NETWORK_STATE`).
3. **Two actions on network change:**
   - Immediately call `VpnService.setUnderlyingNetworks(arrayOf(network))` so Android updates meteredness/system indicators.
   - If `previous != null && previous != network`, debounce for `1000 ms` and trigger an **in-place core reload** (`coreController.stopLoop()` → rebuild config so outbound server domains re-resolve on the new network → `coreController.startLoop(tunFd)`) while keeping `VpnService`, `mInterface`, and foreground notification alive!
4. **Socket Protection:** In `VpnService` mode, Xray's upstream sockets must be protected via `VpnService.protect(fd)` (or `builder.addDisallowedApplication(packageName)` when not in per-app allowlist mode) to prevent routing loops. Note: `v2rayNG` excludes itself via `addDisallowedApplication(APPLICATION_ID)` when per-app proxy is off or in bypass mode, and removes itself in allowlist mode. (Wait: in allowlist mode where self is excluded from `addAllowedApplication`, the app's own sockets bypass the VPN interface automatically!)
5. **Happy Eyeballs & Outbound Pre-Resolution:** `CoreConfigManager.resolveOutboundDomainsToHosts()` can pre-resolve outbound server hostnames into `dns.hosts` and set `sockopt.domainStrategy = "UseIP"` + `happyEyeballs` (`prioritizeIPv6`, `interleave = 2`, `tryDelayMs = 250`) to eliminate bootstrap DNS deadlocks and speed up dual-stack connects.

---

## 5. Dual-Core Strategy: `XTLS/Xray-core` vs `v2fly/v2ray-core`

The user requested supporting every protocol and method of `v2rayNG` and referencing both `v2fly/v2ray-core` and `XTLS/Xray-core`. Inspection of both codebases reveals an important divergence:

| Feature / Protocol / Transport | `XTLS/Xray-core` (v26.11.9) | `v2fly/v2ray-core` (v5.57.2) | V2Camel Strategy |
| :--- | :--- | :--- | :--- |
| **VLESS + XTLS-Vision (`xtls-rprx-vision`)** | **Full native support** + post-quantum VLESS Encryption | Basic VLESS; **no XTLS-Vision**, no VLESS Encryption | **Xray-core primary** |
| **REALITY (+ MLDSA65 post-quantum verify)** | **Full native support** (over TCP/RAW, XHTTP, gRPC) | **Not supported** | **Xray-core primary** |
| **XHTTP / SplitHTTP (`xhttp`)** | **Full native support** (stream-one, packet-up, stream-up, H2/H3, xmux) | **Not supported** | **Xray-core primary** |
| **MASQUE (`masque://`, Cloudflare WARP)** | **Full native support** | **Not supported** | **Xray-core primary** |
| **XDrive (`xdrive`: Google Drive / S3)** | **Full native support** | **Not supported** | **Xray-core primary** |
| **FinalMask (`fragment`, `noise`, `sudoku`, `xdns`, `xicmp`, `xmc`, `salamander`, `gecko`, `udphop`, `realm`)** | **Full native support** | **Not supported** | **Xray-core primary** |
| **Hysteria2 (`hysteria2://`, `hy2://`)** | **Supported** (via `hysteria` protocol + `finalmask` salamander/udphop/brutal) | **Supported** (`proxy/hysteria2`) | **Xray-core primary** |
| **WireGuard, Shadowsocks 2022, VMess, Trojan, SOCKS, HTTP** | **Supported** | **Supported** | **Xray-core primary** |
| **Legacy `h2`/`http` transport & `quic` transport** | **REMOVED** (`PrintRemovedFeatureError` in `transport_internet.go`) | **Still supported** (`transport/internet/http`, `quic`) | Map or offer `v2fly` fallback / warn user on import |
| **v2fly-exclusive protocols/transports (`vlite`, `dtls`, `domainsocket`, `meek`/`mekya`/`gdocsviewer`, `tlsmirror`, `rrpit`)** | **Not supported** | **Supported** (mostly developer preview / v5cfg) | Support via **optional/pluggable v2fly-core engine** (especially easy on Windows/macOS child-process architecture; on Android via optional plugin AAR or build flavor to avoid doubling APK size with two Go runtimes!) |

### Recommended Core Packaging Architecture for V2Camel
- **Android:**
  - Ship **Xray-core** (`libv2ray.aar` / `libv2camel.aar`) as the **default built-in core** (matches `v2rayNG`'s primary distribution, covers 99%+ of real-world configs including VLESS-REALITY-Vision, XHTTP, Hysteria2, WireGuard, MASQUE, XDrive, FinalMask, VMess, Trojan, SS/SS-2022, SOCKS, HTTP).
  - Support **v2fly/v2ray-core** cleanly via a **pluggable Core Adapter interface (`CoreEngineAdapter`)**:
    - On **Android**, package `v2fly` as an optional downloadable core plugin / split APK module or secondary `.aar` flavor (`v2fly` mode) so base APK size stays compact (`~20–30 MB` per ABI instead of `~55+ MB`), while allowing users with legacy `quic`/`h2` or `v2fly` v5 JSON (`vlite`, `meek`, `tlsmirror`) to run `v2ray-core`.
    - Note `v2rayNG`'s own handling: `Utils.isXray()` switches small differences such as `HTTP` inbound (`v2fly` uses separate `socks` + `http` inbound ports `10808` and `10809`; `Xray-core` handles HTTP CONNECT on the single mixed `socks` inbound or shares port).
- **Windows & macOS:**
  - Following `2dust/v2rayN`'s proven decoupled pattern, bundle or auto-manage standalone `xray` and `v2ray` executables (and optionally `sing-box` in future) behind the same `CoreEngineAdapter` interface, making dual-core (`Xray-core` + `v2fly/v2ray-core`) zero-friction on desktop!
