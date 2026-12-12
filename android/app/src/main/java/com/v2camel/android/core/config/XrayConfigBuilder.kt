package com.v2camel.android.core.config

import com.v2camel.android.AppConfig
import com.v2camel.android.data.model.ConfigType
import com.v2camel.android.data.model.NetworkType
import com.v2camel.android.data.model.ProfileItem
import com.v2camel.android.data.model.RoutingPreset
import com.v2camel.android.data.model.RulesetItem
import com.v2camel.android.data.model.RunMode
import com.v2camel.android.util.FormatUtil
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

/**
 * Pure-Kotlin Xray-core JSON configuration generator.
 * Produces full runtime configs (VPN/TUN or Proxy-Only) and trimmed configs for batch Real-Ping.
 */
object XrayConfigBuilder {

    private val prettyJson = Json { prettyPrint = true; ignoreUnknownKeys = true; isLenient = true }
    private val compactJson = Json { prettyPrint = false; ignoreUnknownKeys = true; isLenient = true }

    data class BuildOptions(
        val runMode: RunMode = RunMode.VPN,
        val useHevTun: Boolean = false,
        val vpnMtu: Int = AppConfig.DEFAULT_VPN_MTU,
        val socksPort: Int = AppConfig.DEFAULT_SOCKS_PORT,
        val proxySharing: Boolean = false,
        val ipv6Enabled: Boolean = false,
        val preferIpv6: Boolean = false,
        val sniffingEnabled: Boolean = true,
        val routeOnly: Boolean = false,
        val localDnsEnabled: Boolean = true,
        val fakeDnsEnabled: Boolean = false,
        val remoteDns: String = AppConfig.DEFAULT_REMOTE_DNS,
        val domesticDns: String = AppConfig.DEFAULT_DOMESTIC_DNS,
        val dnsValidateRegion: Boolean = true,
        val dnsServeStale: Boolean = false,
        val dnsParallelQuery: Boolean = false,
        val customDnsHosts: String = "",
        val routingPreset: RoutingPreset = RoutingPreset.GLOBAL,
        val routingRules: List<RulesetItem> = emptyList(),
        val domainStrategy: String = "IPIfNonMatch",
        val muxEnabled: Boolean = false,
        val muxConcurrency: Int = 8,
        val fragmentEnabled: Boolean = false,
        val fragmentPackets: String = "tlshello",
        val fragmentLength: String = "50-100",
        val fragmentInterval: String = "10-20",
        val logLevel: String = "warning",
        val speedStatsEnabled: Boolean = true,
        val allProfiles: List<ProfileItem> = emptyList(),
    )

    fun buildRuntimeConfig(profile: ProfileItem, options: BuildOptions): String {
        if (profile.configType == ConfigType.CUSTOM) {
            return postProcessCustomConfig(profile.rawJson.orEmpty(), options)
        }

        val needXrayTun = options.runMode == RunMode.VPN && !options.useHevTun
        val outbounds = buildOutboundsArray(profile, options)

        val root = buildJsonObject {
            if (options.speedStatsEnabled) {
                put("stats", buildJsonObject {})
            }
            put("log", buildJsonObject {
                put("loglevel", options.logLevel)
            })
            put("policy", buildJsonObject {
                put("levels", buildJsonObject {
                    put(AppConfig.DEFAULT_LEVEL.toString(), buildJsonObject {
                        put("handshake", 4)
                        put("connIdle", 300)
                        put("uplinkOnly", 1)
                        put("downlinkOnly", 1)
                    })
                })
                if (options.speedStatsEnabled) {
                    put("system", buildJsonObject {
                        put("statsOutboundUplink", true)
                        put("statsOutboundDownlink", true)
                    })
                }
            })
            put("inbounds", buildInboundsArray(options, needXrayTun))
            put("outbounds", outbounds)
            if (options.localDnsEnabled && options.fakeDnsEnabled) {
                put("fakedns", buildJsonArray {
                    add(buildJsonObject {
                        put("ipPool", "198.18.0.0/15")
                        put("poolSize", 65535)
                    })
                })
            }
            put("dns", buildDnsObject(options))
            put("routing", buildRoutingObject(options, needXrayTun))
        }

        return prettyJson.encodeToString(JsonObject.serializer(), root)
    }

    /** Trimmed headless config for fast concurrent Real-Ping via Libv2ray.measureOutboundDelay(). */
    fun buildSpeedtestConfig(profile: ProfileItem, options: BuildOptions = BuildOptions()): String {
        if (profile.configType == ConfigType.CUSTOM) {
            return profile.rawJson.orEmpty()
        }
        val primaryOutbound = buildOutbound(profile, AppConfig.TAG_PROXY, options)
        val root = buildJsonObject {
            put("log", buildJsonObject { put("loglevel", "none") })
            put("outbounds", buildJsonArray {
                add(primaryOutbound)
                add(buildJsonObject {
                    put("tag", AppConfig.TAG_DIRECT)
                    put("protocol", "freedom")
                })
            })
        }
        return compactJson.encodeToString(JsonObject.serializer(), root)
    }

    private fun postProcessCustomConfig(raw: String, options: BuildOptions): String {
        val parsed = runCatching { compactJson.parseToJsonElement(raw).jsonObject }.getOrNull() ?: return raw
        val map = parsed.toMutableMap()
        if (options.speedStatsEnabled) {
            map.putIfAbsent("stats", buildJsonObject {})
            if (!map.containsKey("policy")) {
                map["policy"] = buildJsonObject {
                    put("system", buildJsonObject {
                        put("statsOutboundUplink", true)
                        put("statsOutboundDownlink", true)
                    })
                }
            }
        }
        val needXrayTun = options.runMode == RunMode.VPN && !options.useHevTun
        if (needXrayTun) {
            val existingInbounds = map["inbounds"]?.jsonArray?.toMutableList() ?: mutableListOf()
            val hasTun = existingInbounds.any {
                runCatching { it.jsonObject["protocol"]?.jsonPrimitive?.content == "tun" }.getOrDefault(false)
            }
            if (!hasTun) {
                existingInbounds.add(buildTunInbound(options))
                map["inbounds"] = JsonArray(existingInbounds)
            }
        }
        return prettyJson.encodeToString(JsonObject.serializer(), JsonObject(map))
    }

    private fun buildInboundsArray(options: BuildOptions, needXrayTun: Boolean): JsonArray = buildJsonArray {
        add(buildJsonObject {
            put("tag", "socks")
            put("port", options.socksPort)
            put("listen", if (options.proxySharing) "0.0.0.0" else AppConfig.LOOPBACK)
            put("protocol", "socks")
            put("settings", buildJsonObject {
                put("auth", "noauth")
                put("udp", true)
                put("userLevel", AppConfig.DEFAULT_LEVEL)
            })
            put("sniffing", buildSniffingObject(options))
        })
        if (needXrayTun) {
            add(buildTunInbound(options))
        }
    }

    private fun buildTunInbound(options: BuildOptions): JsonObject = buildJsonObject {
        put("tag", "tun")
        put("protocol", "tun")
        put("settings", buildJsonObject {
            put("name", "xray0")
            put("MTU", options.vpnMtu)
            put("userLevel", AppConfig.DEFAULT_LEVEL)
        })
        put("sniffing", buildSniffingObject(options))
    }

    private fun buildSniffingObject(options: BuildOptions): JsonObject = buildJsonObject {
        val enabled = options.sniffingEnabled || options.fakeDnsEnabled
        put("enabled", enabled)
        put("routeOnly", options.routeOnly)
        put("destOverride", buildJsonArray {
            if (options.sniffingEnabled) {
                add("http")
                add("tls")
                add("quic")
            }
            if (options.fakeDnsEnabled) {
                add("fakedns")
            }
        })
    }

    private fun buildOutboundsArray(profile: ProfileItem, options: BuildOptions): JsonArray = buildJsonArray {
        if (profile.configType == ConfigType.PROXYCHAIN && !profile.proxyChainProfileList.isNullOrEmpty()) {
            val hops = profile.proxyChainProfileList.mapNotNull { remark ->
                options.allProfiles.firstOrNull { it.remarks == remark }
            }
            if (hops.isNotEmpty()) {
                hops.forEachIndexed { idx, hop ->
                    val tag = if (idx == 0) AppConfig.TAG_PROXY else "${AppConfig.TAG_PROXY}-hop-$idx"
                    val dialerTag = if (idx + 1 < hops.size) "${AppConfig.TAG_PROXY}-hop-${idx + 1}" else null
                    add(buildOutbound(hop, tag, options, dialerProxyTag = dialerTag))
                }
            } else {
                add(buildOutbound(profile, AppConfig.TAG_PROXY, options))
            }
        } else {
            add(buildOutbound(profile, AppConfig.TAG_PROXY, options))
        }

        // Direct (freedom) with Happy Eyeballs
        add(buildJsonObject {
            put("tag", AppConfig.TAG_DIRECT)
            put("protocol", "freedom")
            put("streamSettings", buildJsonObject {
                put("sockopt", buildJsonObject {
                    put("domainStrategy", "UseIP")
                    put("happyEyeballs", buildJsonObject {
                        put("prioritizeIPv6", options.preferIpv6)
                        put("tryDelayMs", 250)
                        put("interleave", 2)
                    })
                })
            })
        })

        // Block (blackhole)
        add(buildJsonObject {
            put("tag", AppConfig.TAG_BLOCK)
            put("protocol", "blackhole")
            put("settings", buildJsonObject {
                put("response", buildJsonObject { put("type", "http") })
            })
        })

        // DNS outbound when local DNS interception is enabled
        if (options.localDnsEnabled) {
            add(buildJsonObject {
                put("tag", AppConfig.TAG_DNS_OUT)
                put("protocol", "dns")
            })
        }
    }

    fun buildOutbound(
        profile: ProfileItem,
        tag: String,
        options: BuildOptions,
        dialerProxyTag: String? = null,
    ): JsonObject {
        if (profile.configType == ConfigType.CUSTOM_OUTBOUND && !profile.rawJson.isNullOrBlank()) {
            val parsed = runCatching { compactJson.parseToJsonElement(profile.rawJson).jsonObject }.getOrNull()
            if (parsed != null) {
                return JsonObject(parsed + ("tag" to JsonPrimitive(tag)))
            }
        }

        val net = NetworkType.fromWire(profile.network)
        val protocol = when (profile.configType) {
            ConfigType.HYSTERIA2 -> "hysteria"
            else -> profile.configType.name.lowercase()
        }

        return buildJsonObject {
            put("tag", tag)
            put("protocol", protocol)
            put("settings", buildOutboundSettings(profile, options))
            if (profile.configType != ConfigType.WIREGUARD || !profile.finalMask.isNullOrBlank() || dialerProxyTag != null) {
                put("streamSettings", buildStreamSettings(profile, options, dialerProxyTag))
            }
            put("mux", buildMuxObject(profile, net, options))
        }
    }

    private fun buildOutboundSettings(p: ProfileItem, options: BuildOptions): JsonObject = when (p.configType) {
        ConfigType.VLESS -> buildJsonObject {
            put("vnext", buildJsonArray {
                add(buildJsonObject {
                    put("address", p.server)
                    put("port", p.serverPort)
                    put("users", buildJsonArray {
                        add(buildJsonObject {
                            put("id", p.password)
                            put("encryption", p.method?.ifBlank { null } ?: "none")
                            val flow = if (NetworkType.fromWire(p.network) == NetworkType.XDRIVE) null else p.flow
                            flow?.takeIf { it.isNotBlank() }?.let { put("flow", it) }
                            put("level", AppConfig.DEFAULT_LEVEL)
                        })
                    })
                })
            })
        }

        ConfigType.VMESS -> buildJsonObject {
            put("vnext", buildJsonArray {
                add(buildJsonObject {
                    put("address", p.server)
                    put("port", p.serverPort)
                    put("users", buildJsonArray {
                        add(buildJsonObject {
                            put("id", p.password)
                            put("security", p.method?.ifBlank { null } ?: AppConfig.DEFAULT_SECURITY)
                            put("level", AppConfig.DEFAULT_LEVEL)
                        })
                    })
                })
            })
        }

        ConfigType.TROJAN -> buildJsonObject {
            put("servers", buildJsonArray {
                add(buildJsonObject {
                    put("address", p.server)
                    put("port", p.serverPort)
                    put("password", p.password)
                    p.flow?.takeIf { it.isNotBlank() }?.let { put("flow", it) }
                    put("level", AppConfig.DEFAULT_LEVEL)
                })
            })
        }

        ConfigType.SHADOWSOCKS -> buildJsonObject {
            put("servers", buildJsonArray {
                add(buildJsonObject {
                    put("address", p.server)
                    put("port", p.serverPort)
                    put("method", p.method?.ifBlank { null } ?: "aes-256-gcm")
                    put("password", p.password)
                    put("level", AppConfig.DEFAULT_LEVEL)
                })
            })
        }

        ConfigType.HYSTERIA2 -> buildJsonObject {
            put("address", p.server)
            put("port", p.serverPort)
            put("version", 2)
        }

        ConfigType.WIREGUARD -> buildJsonObject {
            put("secretKey", p.secretKey.orEmpty())
            val addrs = (p.localAddress?.split(",")?.map { it.trim() }?.filter { it.isNotEmpty() }
                ?.ifEmpty { null } ?: listOf(AppConfig.WIREGUARD_LOCAL_V4, AppConfig.WIREGUARD_LOCAL_V6))
                .filter { options.ipv6Enabled || !it.contains(":") }
                .ifEmpty { listOf(AppConfig.WIREGUARD_LOCAL_V4) }
            put("address", buildJsonArray { addrs.forEach { add(it) } })
            put("mtu", p.mtu ?: AppConfig.DEFAULT_WIREGUARD_MTU)
            p.reserved?.split(",")?.mapNotNull { it.trim().toIntOrNull() }?.takeIf { it.isNotEmpty() }?.let { res ->
                put("reserved", buildJsonArray { res.forEach { add(it) } })
            }
            put("peers", buildJsonArray {
                add(buildJsonObject {
                    put("publicKey", p.publicKey.orEmpty())
                    p.preSharedKey?.takeIf { it.isNotBlank() }?.let { put("preSharedKey", it) }
                    put("endpoint", "${FormatUtil.formatHostForUri(p.server)}:${p.serverPort}")
                })
            })
        }

        ConfigType.MASQUE -> buildJsonObject {
            put("address", p.server)
            put("port", p.serverPort)
        }

        ConfigType.SOCKS, ConfigType.HTTP -> buildJsonObject {
            put("servers", buildJsonArray {
                add(buildJsonObject {
                    put("address", p.server)
                    put("port", p.serverPort)
                    if (!p.username.isNullOrBlank()) {
                        put("users", buildJsonArray {
                            add(buildJsonObject {
                                put("user", p.username)
                                put("pass", p.password)
                            })
                        })
                    }
                })
            })
        }

        else -> buildJsonObject {}
    }

    private fun buildStreamSettings(p: ProfileItem, options: BuildOptions, dialerProxyTag: String?): JsonObject {
        val net = when (p.configType) {
            ConfigType.HYSTERIA2 -> NetworkType.HYSTERIA
            ConfigType.MASQUE -> NetworkType.MASQUE
            else -> NetworkType.fromWire(p.network)
        }
        val sec = when (p.configType) {
            ConfigType.MASQUE -> "tls"
            else -> p.security?.lowercase()?.takeIf { it == "tls" || it == "reality" }
        }
        val sni = p.sni?.takeIf { it.isNotBlank() }
            ?: p.host?.takeIf { it.isNotBlank() && !FormatUtil.isPureIpAddress(it) }
            ?: p.authority?.takeIf { it.isNotBlank() && !FormatUtil.isPureIpAddress(it) }
            ?: p.server.takeIf { !FormatUtil.isPureIpAddress(it) }

        return buildJsonObject {
            if (p.configType != ConfigType.WIREGUARD) {
                put("network", net.wireValue)
            }
            sec?.let { put("security", it) }

            when (net) {
                NetworkType.TCP -> put("tcpSettings", buildJsonObject {
                    put("header", buildJsonObject {
                        if (p.headerType == "http") {
                            put("type", "http")
                            put("request", buildJsonObject {
                                put("version", "1.1")
                                put("method", "GET")
                                put("path", buildJsonArray {
                                    (p.path?.split(",")?.map { it.trim() }?.filter { it.isNotEmpty() }?.ifEmpty { null }
                                        ?: listOf("/")).forEach { add(it) }
                                })
                                put("headers", buildJsonObject {
                                    p.host?.split(",")?.map { it.trim() }?.filter { it.isNotEmpty() }?.takeIf { it.isNotEmpty() }?.let { hosts ->
                                        put("Host", buildJsonArray { hosts.forEach { add(it) } })
                                    }
                                    put("Connection", buildJsonArray { add("keep-alive") })
                                })
                            })
                        } else {
                            put("type", "none")
                        }
                    })
                })

                NetworkType.WS -> put("wsSettings", buildJsonObject {
                    put("path", p.path?.ifBlank { null } ?: "/")
                    p.host?.takeIf { it.isNotBlank() }?.let { put("host", it) }
                })

                NetworkType.HTTP_UPGRADE -> put("httpupgradeSettings", buildJsonObject {
                    put("path", p.path?.ifBlank { null } ?: "/")
                    p.host?.takeIf { it.isNotBlank() }?.let { put("host", it) }
                })

                NetworkType.XHTTP -> put("xhttpSettings", buildJsonObject {
                    put("path", p.path?.ifBlank { null } ?: "/")
                    p.host?.takeIf { it.isNotBlank() }?.let { put("host", it) }
                    p.xhttpMode?.takeIf { it.isNotBlank() }?.let { put("mode", it) }
                    p.xhttpExtra?.takeIf { it.isNotBlank() }?.let { extra ->
                        runCatching { compactJson.parseToJsonElement(extra) }.getOrNull()?.let { put("extra", it) }
                    }
                })

                NetworkType.GRPC -> put("grpcSettings", buildJsonObject {
                    put("serviceName", p.serviceName.orEmpty())
                    p.authority?.takeIf { it.isNotBlank() }?.let { put("authority", it) }
                    put("multiMode", p.grpcMode == "multi")
                    put("idle_timeout", 60)
                    put("health_check_timeout", 20)
                })

                NetworkType.KCP -> put("kcpSettings", buildJsonObject {
                    put("mtu", p.kcpMtu ?: 1350)
                    put("tti", p.kcpTti ?: 50)
                    put("uplinkCapacity", 12)
                    put("downlinkCapacity", 100)
                    put("congestion", false)
                    put("readBufferSize", 1)
                    put("writeBufferSize", 1)
                })

                NetworkType.HYSTERIA -> put("hysteriaSettings", buildJsonObject {
                    put("version", 2)
                    put("auth", p.password)
                })

                NetworkType.MASQUE -> put("masqueSettings", buildJsonObject {
                    p.host?.takeIf { it.isNotBlank() }?.let { put("host", it) }
                    p.path?.takeIf { it.isNotBlank() }?.let { put("path", it) }
                    if (!p.secretKey.isNullOrBlank() || !p.publicKey.isNullOrBlank()) {
                        val addrs = (p.localAddress?.split(",")?.map { it.trim() }?.filter { it.isNotEmpty() }
                            ?.ifEmpty { null } ?: listOf(AppConfig.MASQUE_LOCAL_V4, AppConfig.MASQUE_LOCAL_V6))
                            .filter { options.ipv6Enabled || !it.contains(":") }
                            .ifEmpty { listOf(AppConfig.MASQUE_LOCAL_V4) }
                        put("warp", buildJsonObject {
                            put("privateKey", p.secretKey.orEmpty())
                            put("publicKey", p.publicKey.orEmpty())
                            put("address", buildJsonArray { addrs.forEach { add(it) } })
                        })
                    }
                })

                NetworkType.XDRIVE -> put("xdriveSettings", buildJsonObject {
                    put("service", p.xdriveService?.ifBlank { null } ?: "google-drive")
                    p.path?.takeIf { it.isNotBlank() }?.let { put("remoteFolder", it) }
                    p.xdriveSecrets?.split(",")?.map { it.trim() }?.filter { it.isNotEmpty() }?.takeIf { it.isNotEmpty() }?.let { secs ->
                        put("secrets", buildJsonArray { secs.forEach { add(it) } })
                    }
                })

                else -> {}
            }

            // Security settings
            if (sec == "tls") {
                put("tlsSettings", buildJsonObject {
                    val allowInsecure = p.insecure && p.pinnedCA256.isNullOrBlank() && p.configType != ConfigType.MASQUE
                    put("allowInsecure", allowInsecure)
                    sni?.let { put("serverName", it) }
                    p.fingerPrint?.takeIf { it.isNotBlank() }?.let { put("fingerprint", it) }
                    val alpnList = when (p.configType) {
                        ConfigType.HYSTERIA2 -> listOf("h3")
                        ConfigType.MASQUE -> listOf(p.alpn?.ifBlank { null } ?: "h3")
                        else -> p.alpn?.split(",")?.map { it.trim() }?.filter { it.isNotEmpty() }
                    }
                    if (!alpnList.isNullOrEmpty()) {
                        put("alpn", buildJsonArray { alpnList.forEach { add(it) } })
                    }
                    p.echConfigList?.takeIf { it.isNotBlank() }?.let { put("echConfigList", it) }
                    p.verifyPeerCertByName?.takeIf { it.isNotBlank() }?.let { put("verifyPeerCertByName", it) }
                    p.pinnedCA256?.takeIf { it.isNotBlank() }?.let { put("pinnedPeerCertSha256", it) }
                })
            } else if (sec == "reality") {
                put("realitySettings", buildJsonObject {
                    sni?.let { put("serverName", it) }
                    put("fingerprint", p.fingerPrint?.ifBlank { null } ?: "chrome")
                    p.publicKey?.takeIf { it.isNotBlank() }?.let { put("publicKey", it) }
                    p.shortId?.takeIf { it.isNotBlank() }?.let { put("shortId", it) }
                    p.spiderX?.takeIf { it.isNotBlank() }?.let { put("spiderX", it) }
                    p.mldsa65Verify?.takeIf { it.isNotBlank() }?.let { put("mldsa65Verify", it) }
                })
            }

            // FinalMask (explicit JSON, Hysteria2 salamander/udphop/brutal, KCP mkcp-legacy, or global fragment/noise)
            buildFinalMask(p, net, sec, options, dialerProxyTag)?.let { put("finalmask", it) }

            // Sockopt
            if (dialerProxyTag != null) {
                put("sockopt", buildJsonObject {
                    put("dialerProxy", dialerProxyTag)
                })
            }
        }
    }

    private fun buildFinalMask(
        p: ProfileItem,
        net: NetworkType,
        sec: String?,
        options: BuildOptions,
        dialerProxyTag: String?,
    ): JsonElement? {
        p.finalMask?.takeIf { it.isNotBlank() }?.let { custom ->
            runCatching { compactJson.parseToJsonElement(custom) }.getOrNull()?.let { return it }
        }

        if (net == NetworkType.HYSTERIA) {
            return buildJsonObject {
                put("udp", buildJsonArray {
                    if (!p.obfsPassword.isNullOrBlank() && !p.obfs.equals("none", ignoreCase = true)) {
                        add(buildJsonObject {
                            put("type", "salamander")
                            put("settings", buildJsonObject {
                                put("password", p.obfsPassword)
                                if (p.isGeckoObfs()) {
                                    put("packetSize", "${p.minPacketSize ?: "512"}-${p.maxPacketSize ?: "1200"}")
                                }
                            })
                        })
                    }
                    if (!p.portHopping.isNullOrBlank()) {
                        add(buildJsonObject {
                            put("type", "udphop")
                            put("settings", buildJsonObject {
                                put("mode", "intervallocal,intervalremote")
                                put("interval", p.portHoppingInterval?.ifBlank { null } ?: "30")
                                put("remotePorts", p.portHopping)
                            })
                        })
                    }
                })
                if (!p.bandwidthUp.isNullOrBlank() || !p.bandwidthDown.isNullOrBlank()) {
                    put("quicParams", buildJsonObject {
                        put("congestion", "brutal")
                        p.bandwidthUp?.takeIf { it.isNotBlank() }?.let { put("brutalUp", it) }
                        p.bandwidthDown?.takeIf { it.isNotBlank() }?.let { put("brutalDown", it) }
                    })
                }
            }
        }

        if (net == NetworkType.KCP) {
            return buildJsonObject {
                put("udp", buildJsonArray {
                    add(buildJsonObject {
                        put("type", "mkcp-legacy")
                        p.seed?.takeIf { it.isNotBlank() }?.let {
                            put("settings", buildJsonObject { put("value", it) })
                        }
                    })
                    val hdr = p.headerType?.takeIf { it.isNotBlank() && it != "none" }
                    if (hdr != null) {
                        add(buildJsonObject {
                            put("type", "mkcp-legacy")
                            put("settings", buildJsonObject {
                                put("header", if (hdr == "wechat-video") "wechat" else hdr)
                            })
                        })
                    }
                })
            }
        }

        if (options.fragmentEnabled && (sec == "tls" || sec == "reality") && dialerProxyTag == null) {
            val pkts = if (sec == "reality" && options.fragmentPackets == "tlshello") "1-3" else options.fragmentPackets
            return buildJsonObject {
                put("tcp", buildJsonArray {
                    add(buildJsonObject {
                        put("type", "fragment")
                        put("settings", buildJsonObject {
                            put("packets", pkts)
                            put("length", options.fragmentLength)
                            put("delay", options.fragmentInterval)
                            put("maxSplit", "10")
                        })
                    })
                })
            }
        }

        return null
    }

    private fun buildMuxObject(p: ProfileItem, net: NetworkType, options: BuildOptions): JsonObject {
        if (net == NetworkType.XDRIVE) {
            return buildJsonObject {
                put("enabled", true)
                put("concurrency", options.muxConcurrency.coerceAtLeast(1))
                put("xudpConcurrency", 8)
                put("xudpProxyUDP443", "reject")
            }
        }
        val muxUnsupported = p.configType !in setOf(ConfigType.VLESS, ConfigType.VMESS) ||
            net == NetworkType.XHTTP ||
            (p.configType == ConfigType.VLESS && !p.flow.isNullOrBlank())

        return if (options.muxEnabled && !muxUnsupported) {
            buildJsonObject {
                put("enabled", true)
                put("concurrency", options.muxConcurrency)
                put("xudpConcurrency", 8)
                put("xudpProxyUDP443", "reject")
            }
        } else {
            buildJsonObject {
                put("enabled", false)
                put("concurrency", -1)
            }
        }
    }

    private fun buildDnsObject(options: BuildOptions): JsonObject {
        val remoteList = options.remoteDns.split(",").map { it.trim() }.filter { it.isNotEmpty() }
            .ifEmpty { listOf(AppConfig.DEFAULT_REMOTE_DNS) }
        val domesticList = options.domesticDns.split(",").map { it.trim() }.filter { it.isNotEmpty() }
            .ifEmpty { listOf(AppConfig.DEFAULT_DOMESTIC_DNS) }
        val enabledRules = options.routingRules.filter { it.enabled }
        val directDomains = enabledRules.filter { it.outboundTag == AppConfig.TAG_DIRECT }.flatMap { it.domain }.distinct()
        val blockedDomains = enabledRules.filter { it.outboundTag == AppConfig.TAG_BLOCK }.flatMap { it.domain }.distinct()

        return buildJsonObject {
            put("tag", AppConfig.TAG_DNS)
            put("disableFallbackIfMatch", true)
            if (options.dnsServeStale) put("serveStale", true)
            if (options.dnsParallelQuery) put("enableParallelQuery", true)
            put("hosts", buildJsonObject {
                blockedDomains.forEach { put(it, AppConfig.LOOPBACK) }
                AppConfig.PRIVATE_DNS_HOSTS.forEach { (host, ips) ->
                    put(host, buildJsonArray { ips.forEach { add(it) } })
                }
                options.customDnsHosts.split(",").forEach { entry ->
                    val parts = entry.split(":", limit = 2)
                    if (parts.size == 2 && parts[0].isNotBlank() && parts[1].isNotBlank()) {
                        put(parts[0].trim(), parts[1].trim())
                    }
                }
            })
            put("servers", buildJsonArray {
                if (options.localDnsEnabled && options.fakeDnsEnabled) {
                    add("fakedns")
                }
                if (directDomains.isNotEmpty()) {
                    val region = options.routingPreset.regionCode
                    domesticList.forEach { addr ->
                        add(buildJsonObject {
                            put("address", addr)
                            put("domains", buildJsonArray { directDomains.forEach { add(it) } })
                            if (options.dnsValidateRegion && !region.isNullOrBlank()) {
                                put("expectIPs", buildJsonArray { add("geoip:$region") })
                            }
                            put("skipFallback", true)
                            put("tag", AppConfig.TAG_DOMESTIC_DNS)
                        })
                    }
                }
                remoteList.forEach { add(it) }
            })
        }
    }

    private fun buildRoutingObject(options: BuildOptions, needXrayTun: Boolean): JsonObject = buildJsonObject {
        put("domainStrategy", options.domainStrategy)
        put("rules", buildJsonArray {
            if (options.localDnsEnabled && options.runMode == RunMode.VPN) {
                add(buildJsonObject {
                    put("inboundTag", buildJsonArray { add(if (needXrayTun) "tun" else "socks") })
                    put("port", "53")
                    put("outboundTag", AppConfig.TAG_DNS_OUT)
                })
            }
            add(buildJsonObject {
                put("inboundTag", buildJsonArray { add(AppConfig.TAG_DOMESTIC_DNS) })
                put("outboundTag", AppConfig.TAG_DIRECT)
            })
            options.routingRules.filter { it.enabled }.forEach { r ->
                add(buildJsonObject {
                    put("outboundTag", r.outboundTag.ifBlank { AppConfig.TAG_PROXY })
                    if (r.domain.isNotEmpty()) put("domain", buildJsonArray { r.domain.forEach { add(it) } })
                    if (r.ip.isNotEmpty()) put("ip", buildJsonArray { r.ip.forEach { add(it) } })
                    if (r.protocol.isNotEmpty()) put("protocol", buildJsonArray { r.protocol.forEach { add(it) } })
                    r.port?.takeIf { it.isNotBlank() }?.let { put("port", it) }
                    r.network?.takeIf { it.isNotBlank() }?.let { put("network", it) }
                })
            }
            add(buildJsonObject {
                put("inboundTag", buildJsonArray { add(AppConfig.TAG_DNS) })
                put("outboundTag", AppConfig.TAG_PROXY)
            })
        })
    }
}
