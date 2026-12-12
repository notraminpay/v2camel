# V2Camel — Protocol, Transport, Security & Routing Matrix

This document records **every protocol, transport, security mechanism, URI share format, routing strategy, DNS feature, and subscription convention** verified in `2dust/v2rayNG`, `XTLS/Xray-core`, and `v2fly/v2ray-core`.

---

## 1. Proxy Protocols (Outbounds & Config Types)

From `v2rayNG` `EConfigType.kt`, `CoreOutboundBuilder.kt`, `Xray-core/proxy/`, and `v2fly/v2ray-core/proxy/`:

| Config Type | URI Scheme(s) | Core Protocol | Primary Core | Key Fields & Capabilities |
| :--- | :--- | :--- | :--- | :--- |
| **VLESS** | `vless://` | `vless` | Xray / v2fly | UUID (`id`), `flow` (`xtls-rprx-vision`, `xtls-rprx-vision-udp443`), `encryption` (`none` or Xray native post-quantum encryption e.g. `mlkem768x25519plus`), level, mux (disabled if `flow` is set or `xhttp`). |
| **VMess** | `vmess://` (Base64 JSON v2 QR OR standard URI `vmess://uuid@host:port?...`) | `vmess` | Xray / v2fly | UUID (`id`), `security` (`auto`, `aes-128-gcm`, `chacha20-poly1305`, `none`, `zero`), `alterId` (legacy, `0` AEAD standard). |
| **Trojan** | `trojan://` | `trojan` | Xray / v2fly | `password`, optional `flow`, defaults to `tcp` + `tls` when query is empty. |
| **Shadowsocks** | `ss://` (SIP002 & Legacy Base64) | `shadowsocks` | Xray / v2fly | `method` (AEAD: `aes-128-gcm`, `aes-256-gcm`, `chacha20-ietf-poly1305`, `xchacha20-ietf-poly1305`, `none`; **SS-2022**: `2022-blake3-aes-128-gcm`, `2022-blake3-aes-256-gcm`, `2022-blake3-chacha20-poly1305`), `password`, SIP002 `plugin=obfs-local;obfs=http;...` mapping to TCP HTTP header. |
| **Hysteria2** | `hysteria2://`, `hy2://` | `hysteria` (v2) | Xray / v2fly | `password` (auth), QUIC over TLS 1.3 (`alpn=h3`), `obfs` (`salamander` or `gecko` with `minPacketSize`/`maxPacketSize`), UDP port hopping (`mport` + `portHoppingInterval` via `udphop` finalmask), `brutal` congestion (`upmbps`/`downmbps`), `pinSHA256`/`pcs` cert pinning. |
| **WireGuard** | `wireguard://` + `.conf` INI (`[Interface]`/`[Peer]`) | `wireguard` | Xray / v2fly | `secretKey` (private key), `publicKey` (peer), `preSharedKey`, `address` (IPv4/IPv6 CIDR), `mtu` (default `1420`), `remoteDNS`, `reserved` (`0,0,0` 3-byte client ID), optional `finalmask` (`fm`). |
| **MASQUE** | `masque://` | `masque` | Xray-core | HTTP/3 (`h3`, default) or HTTP/2 (`h2`) IP-tunneling over HTTPS/CONNECT-IP; supports `host`, `path`, custom JSON `headers`, Cloudflare WARP (`secretKey`/`publicKey`/`address`), `remoteDNS`, strict TLS (no `insecure`). |
| **SOCKS** | `socks://`, `socks4://`, `socks5://` | `socks` | Xray / v2fly | `address`, `port`, optional `username`/`password`. |
| **HTTP** | `http://` | `http` | Xray / v2fly | `address`, `port`, optional `username`/`password`. |
| **CUSTOM** | Raw JSON | Any valid core JSON | Xray / v2fly | Full user-supplied core JSON; `CoreConfigManager` injects `stats`/`policy`, replaces `routing.rules[].process` package names with UIDs (if Xray TUN + `routeOnly`), and injects `tun` inbound if missing. |
| **CUSTOM_OUTBOUND** | Raw JSON fragment | Any core outbound JSON | Xray / v2fly | Single outbound JSON object used as primary or routing target. |
| **POLICYGROUP** | `v2rayn://` (`ConfigType=101`) or UI-created | Balancer (`routing.balancers`) | Xray / v2fly | Dynamic multi-server balancer over a subscription and/or regex `filter`: `leastPing` (Observatory), `leastLoad` (BurstObservatory), `random`, `roundRobin`, plus `fallbackTag`. |
| **PROXYCHAIN** | `v2rayn://` (`ConfigType=102`) or UI-created / Sub `prevProfile`+`nextProfile` | Chained `sockopt.dialerProxy` | Xray / v2fly | Multi-hop chaining: hop `N` dials through hop `N-1` via `streamSettings.sockopt.dialerProxy`. |
| **TUIC** *(Future / Desktop)* | `tuic://` | `tuic` (via `sing-box` on desktop) | Note | Commented out in `v2rayNG` `EConfigType.kt` because Xray-core does not implement TUIC natively. Planned for Windows/macOS `sing-box` optional core if desired. |
| **v2fly-only Extras** | v5 JSON / Custom | `vlite` (UDP/TCP), `freedom`, `blackhole`, `dns`, `dokodemo`, `loopback` | v2fly-core | Available when running the `v2fly` core engine. |

---

## 2. Transport Layers (`streamSettings.network`)

| Transport | `v2rayNG` `NetworkType` | Core Status | Parameters & Engineering Notes |
| :--- | :--- | :--- | :--- |
| **RAW / TCP** | `tcp` | Xray & v2fly | `header.type`: `"none"` or `"http"` (fake HTTP GET request with custom `Host`, `path`, mobile Chrome `User-Agent`). |
| **XHTTP (SplitHTTP)** | `xhttp` | **Xray-core only** | Modern replacement for WS/HTTPUpgrade/H2/QUIC. Fields: `host`, `path`, `mode` (`auto`, `packet-up`, `stream-up`, `stream-one`), `extra` (JSON: `xmux`, `downloadSettings`, `headers`, `scMaxEachPostBytes`, etc.). Mux is always disabled for `xhttp`. |
| **WebSocket** | `ws` | Xray (deprecated warning) & v2fly | `host`, `path` (supports `?ed=2048` early data), `headers`, `maxEarlyData`, `useBrowserForwarding`. |
| **HTTPUpgrade** | `httpupgrade` | Xray (deprecated warning) & v2fly | `host`, `path`, `acceptProxyProtocol`. Lighter than WS over HTTP/1.1 upgrade. |
| **gRPC** | `grpc` | Xray (deprecated warning) & v2fly | `serviceName`, `authority`, `multiMode` (`mode=multi` vs `gun`), `idle_timeout` (`60`), `health_check_timeout` (`20`). |
| **mKCP** | `kcp` | Xray & v2fly | `mtu` (1350), `tti` (50), `uplinkCapacity`, `downlinkCapacity`, `congestion`. **Important Xray change:** `v2rayNG` maps KCP `seed` and `headerType` (`none`, `srtp`, `utp`, `wechat-video`→`wechat`, `dtls`, `wireguard`, `dns`) into `streamSettings.finalmask.udp` (`type = "mkcp-legacy"`). |
| **Hysteria** | `hysteria` | Xray-core | Built-in transport for Hysteria v2 (`hysteriaSettings.version = 2`, `auth`), paired with `finalmask.udp` (`salamander` / `gecko`, `udphop`) and `finalmask.quicParams` (`congestion = "brutal"`, `brutalUp`, `brutalDown`). |
| **MASQUE** | `masque` | Xray-core | `masqueSettings` (`host`, `path`, `headers`, `warp` keys/addresses) over `h3` or `h2`. |
| **XDrive** | `xdrive` | Xray-core | Tunnels proxy streams through cloud storage (`service`: `"google-drive"` or `"s3"`, `remoteFolder`, `secrets`, `segmentBytes`, `pollIntervalMs`, `s3`, `xmux`). **Mandatory constraint:** Xray refuses `xdrive` unless `Mux.Cool` (`mux.enabled = true`, positive `concurrency`, `xudpProxyUDP443 != "skip"`) is enabled and VLESS `flow` is `null`. |
| **HTTP/2 (`h2`/`http`)** | `h2` / `http` | **v2fly only** (Removed in Xray-core) | `host` (string list), `path`. On Xray-core, guide users to migrate to `xhttp` (`stream-one` H2) or route to `v2fly` core. |
| **QUIC (`quic`)** | Commented in `v2rayNG` | **v2fly only** (Removed in Xray-core) | `quicSecurity`, `key`, `header.type`. Supported only if `v2fly` core is active. |
| **v2fly-only Transports** | Custom JSON | **v2fly only** | `domainsocket`, `dtls`, `meek`, `mekya`, `gdocsviewer`, `rrpit`, `tlsmirror`. |

---

## 3. Transport Security & Anti-Censorship (`security` & `finalmask`)

### 3.1 TLS (`security = "tls"`)
- `serverName` (`sni`): Auto-falls back to `host` / `authority` / `server` if domain name.
- `alpn`: Comma-separated list (e.g., `h2,http/1.1` or `h3`).
- `fingerprint` (`fp`): uTLS browser TLS fingerprint (`chrome`, `firefox`, `safari`, `ios`, `android`, `edge`, `360`, `qq`, `random`, `randomized`).
- `allowInsecure` (`insecure` / `allowInsecure` / `allow_insecure`): Forced `false` when `pinnedPeerCertSha256` is set or on `MASQUE`.
- `echConfigList` (`ech`) + `echSockopt`: Encrypted Client Hello support.
- `verifyPeerCertByName` (`vcn`): Verify certificate SAN against an alternate hostname.
- `pinnedPeerCertSha256` (`pcs` / `pinSHA256`): Leaf cert SHA-256 pinning (can be probed using `Libv2ray.fetchTlsCertSha256` / `fetchQuicCertSha256`).
- `useSystemCA`, `curvePreferences`, `rejectUnknownSni`, `minVersion`, `maxVersion`.

### 3.2 REALITY (`security = "reality"`) — Xray-core
- Supported over `tcp`/`raw`, `xhttp` (`splithttp`), and `grpc`.
- `publicKey` (`pbk`): X25519 server public key.
- `shortId` (`sid`): Hex short ID.
- `spiderX` (`spx`): Crawler initial path/query.
- `fingerprint` (`fp`): Required uTLS client fingerprint (rejects `unsafe` / `hellogolang`).
- `mldsa65Verify` (`pqv`): Post-quantum ML-DSA-65 signature verification key (base64 raw URL, 1952 bytes decoded).

### 3.3 FinalMask (`streamSettings.finalmask` / URI `fm=`) — Xray-core
A composable TCP/UDP packet-transformation pipeline executed beneath the transport:
- **TCP masks:**
  - `fragment`: Splits ClientHello/TCP packets (`packets`: `"tlshello"` or `"1-3"` for REALITY, `length`: `"50-100"`, `delay`: `"10-20"`, `maxSplit`: `"10"`).
  - `header/custom`: Custom TCP header obfuscation.
  - `sudoku`, `proxyprotocol`, `filter`.
- **UDP masks:**
  - `noise`: Sends randomized UDP decoy packets before session (`rand`, `delay`, `reset`, `packetSize`).
  - `salamander` / Gecko (`packetSize`: `"512-1200"`): Hysteria2 UDP payload obfuscation.
  - `udphop`: UDP port hopping (`mode`: `"intervallocal,intervalremote"`, `interval`: e.g. `"30"` or `"10-30"`, `remotePorts`: `"10000-20000"`).
  - `mkcp-legacy`, `mkcp/original`, `mkcp/aes128gcm`, `mkcp/header` (`dns`, `dtls`, `srtp`, `utp`, `wechat`, `wireguard`).
  - `xdns` (DNS tunneling), `xicmp` (ICMP tunneling), `xmc`, `realm`.
- **QUIC params (`quicParams`):** `congestion` (`"brutal"`, `"bbr"`, `"reno"`, `"force-brutal"`), `brutalUp`, `brutalDown`.

---

## 4. URI Share-Link & Batch Import Specification

`AngConfigManager.importBatchConfig()` processes clipboard/QR/subscription payloads in this exact order:
1. Try Base64 decoding (`Utils.decode`) → parse line-by-line; if 0 profiles, try plain text line-by-line; if still 0, try parsing as Custom JSON (`V2rayConfig` or array of configs).
2. Also scan lines (both plain and Base64-decoded) for `http://` / `https://` subscription URLs (`parseBatchSubscription`) and trigger subscription update if found.
3. Special batch format: `v2rayn://` lines (`V2rayNFmt.parse`) carry Base64-encoded JSON `V2rayNShareItem` objects with `IndexId`, `ConfigType` (1..10, 101, 102), `ProtoExtraObj`, and `TransportExtraObj`—preserving `POLICYGROUP` (`101`) and `PROXYCHAIN` (`102`) member relationships!

### Standard URI Query Keys (`FmtBase.kt`)
- **Transport:** `type`, `headerType`, `host`, `path`, `seed`, `mtu`, `tti`, `quicSecurity`, `key`, `mode`, `serviceName`, `authority`, `extra`, `fm`
- **Security:** `security` (`tls` | `reality` | `none`), `sni`, `fp`, `alpn`, `ech`, `vcn`, `pcs`, `insecure` / `allowInsecure` / `allow_insecure`, `pbk`, `sid`, `spx`, `pqv`, `flow`
- **Protocol-specific:** `encryption` (VLESS), `plugin` (SS SIP002), `obfs`, `obfs-password`, `minPacketSize`, `maxPacketSize`, `mport`, `pinSHA256` (Hysteria2), `publickey`, `presharedkey`, `address`, `dns`, `reserved` (WireGuard), `headers` (MASQUE)

---

## 5. DNS, Routing & Subscriptions

### 5.1 DNS Architecture (`CoreConfigManager.configureDns` & `configureLocalDns`)
- **DNS Modes:**
  - `PREF_LOCAL_DNS_ENABLED`: Intercepts UDP port `53` from `socks` (HEV/Root) or `tun` (Xray TUN) inbound → routes to `outboundTag: "dns-out"` (`protocol: "dns"`).
  - `PREF_FAKE_DNS_ENABLED`: Prepends `"fakedns"` server for routed non-blocked domains and adds `"fakedns"` to `inbound.sniffing.destOverride` (`http`, `tls`, `quic`, `fakedns`).
- **Split DNS (`remoteDns` vs `domesticDns`):**
  - Direct domains route DNS queries to `domesticDns` (`tag = "domestic-dns"`, `skipFallback = true`) and are forced out `TAG_DIRECT` (`routing` rule at index 0).
  - Regional validation (`PREF_DNS_VALIDATE_REGION`, default `true`): Uses `expectIPs: ["geoip:<region>"]` on domestic DNS for regional geosites, falling back to `remoteDns` if polluted.
  - All remaining queries hit `remoteDns` (e.g., `https://cloudflare-dns.com/dns-query`), routed out `TAG_PROXY` (or active `POLICYGROUP` balancer).
  - Built-in Android Private DNS host resolution map (`dns.google`, `dns.cloudflare.com`, `dns.quad9.net`, `dns.alidns.com`, etc.) + `googleapis.cn -> googleapis.com` + blocked domain → `127.0.0.1` + user custom `dns.hosts`.
  - Options: `serveStale`, `enableParallelQuery`.

### 5.2 Routing Architecture
- **Domain Strategies:** `AsIs` (default), `IPIfNonMatch`, `IPOnDemand`.
- **Geo Asset Sources (`PREF_GEO_FILES_SOURCES`):** `Loyalsoldier/v2ray-rules-dat`, `runetfreedom/russia-v2ray-rules-dat`, `FDeghy/Iran-v2ray-rules` + lightweight `geoip-only-cn-private.dat` (`ext:geoip-only-cn-private.dat:cn` / `:private`).
- **Preset Rulesets:** `custom_routing_white` (bypass LAN + CN), `custom_routing_white_iran` (bypass LAN + `.ir`/`category-ir`/`geoip:ir`), `custom_routing_white_russia` (bypass LAN + RU), `custom_routing_black` (proxy only specific rules), `custom_routing_global` (proxy all except LAN + UDP/443 block).
- **Per-App / Process Rules:**
  - OS-level via `VpnService.Builder.addAllowedApplication` / `addDisallowedApplication` (works in all TUN modes).
  - Core-level via `rule.process` (requires Xray `tun` inbound + `routeOnly = true` + Android 10+ `ConnectivityManager.getConnectionOwnerUid`).

### 5.3 Subscriptions (`SubscriptionInfoParser.kt` & `SubscriptionUpdater.kt`)
- **HTTP Headers Parsed:**
  - `Subscription-Userinfo`: `upload=<bytes>; download=<bytes>; total=<bytes>; expire=<unix_sec_or_ms>`
  - `Profile-Title`: plain, URL-encoded, or `base64:<encoded>`
  - `Support-Url`: validated `http://`, `https://`, or `tg://`
  - `Profile-Web-Page-Url`: panel dashboard URL (defaults to subscription URL if omitted)
- **Background Sync:** WorkManager (`RemoteWorkManager`) periodic task (`>= 15 min` minimum constraint, default `1440 min` = 24h) with `NetworkType.CONNECTED`, optional auto-test, auto-remove invalid, and auto-sort after update.
