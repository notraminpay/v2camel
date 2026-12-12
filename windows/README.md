# V2Camel for Windows (Native WinUI 3 · Fluent Design 2 · MSIX)

A native, super-lightweight Windows 11 V2Ray/Xray VPN client built with **WinUI 3 (Windows App SDK)**, **Fluent Design 2 (Mica)**, and **MSIX** packaging.

## Architecture Highlights

- **Native WinUI 3 + MSIX Packaging**: True native DirectX/Composition XAML UI with Windows 11 `MicaBackdrop`, custom title bar, Fluent 2 `NavigationView`, and `Package.appxmanifest` (including `v2camel://` and `v2rayng://` protocol handlers).
- **Super Lightweight (Zero UI / gRPC Bloat)**:
  - Only `Microsoft.WindowsAppSDK` and `Microsoft.Windows.SDK.BuildTools` NuGet dependencies.
  - Built-in zero-dependency HTTP/2 gRPC `StatsService/QueryStats` client (~100 lines of C# Protobuf varint decoding) for real-time `proxy` / `direct` / `block` telemetry.
  - Native Win32 `JobObject` (`JOB_OBJECT_LIMIT_KILL_ON_JOB_CLOSE`) supervises `xray.exe` so no orphan core processes ever remain.
  - Native Win32 `WinINET` (`wininet.dll`) system proxy manager saves and restores original Windows proxy settings automatically on disconnect or exit.
- **Full V2Camel Feature Parity**:
  - 3-state vector **Camel Mascot** (`Sitting` / `Standing` / `Walking`)
  - 4 Fluent 2 themes: `System Default`, `Light`, `Dark`, and **`Shotori` (Warm Desert)**
  - Full protocol & URI parser: `VLESS` (XTLS-Vision, REALITY, MLDSA65, XHTTP), `VMess`, `Trojan`, `Shadowsocks`, `Hysteria2` (Salamander, Gecko, Port Hopping, Brutal), `WireGuard` (URI + `.conf`), `MASQUE`, `SOCKS`, `HTTP`, and Custom JSON
  - Subscriptions with panel quota (`Subscription-Userinfo`) progress bars & expiry countdown
  - Routing presets (`Global`, `Smart Bypass Iran / China / Russia`, `Custom Rules`), DoH DNS & FakeDNS, FinalMask fragmentation, Mux.Cool
  - Built-in **Speed Test** (`RealNet` Cloudflare Global Edge + `IranAccess` domestic mirrors)

## Quick Start

1. **Optional — Pre-bundle `xray.exe` & Geo Assets** (or download directly inside the app under *Settings → Download Xray-core*):
   ```powershell
   powershell -ExecutionPolicy Bypass -File .\scripts\fetch-xray-windows.ps1
   ```
2. **Build**:
   ```powershell
   dotnet build .\V2Camel.Windows\V2Camel.Windows.csproj -c Release -p:Platform=x64
   ```
3. **Run (Unpackaged Debug/Release or MSIX Package)**:
   - Open `V2Camel.Windows\V2Camel.Windows.csproj` in Visual Studio 2022+ (with *Windows application development* workload) to deploy & debug as an MSIX package directly, or build an `.msix` bundle via `dotnet publish`.
