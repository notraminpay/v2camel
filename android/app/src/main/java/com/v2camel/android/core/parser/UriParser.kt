package com.v2camel.android.core.parser

import com.v2camel.android.AppConfig
import com.v2camel.android.data.model.ConfigType
import com.v2camel.android.data.model.NetworkType
import com.v2camel.android.data.model.ProfileItem
import com.v2camel.android.util.FormatUtil
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.net.URI

/**
 * Pure-Kotlin bidirectional parser & URI exporter for all v2rayNG / Xray-core protocols.
 */
object UriParser {

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    data class BatchImportResult(
        val profiles: List<ProfileItem>,
        val subscriptionUrls: List<String>,
    )

    fun parseBatch(rawInput: String?, subscriptionId: String = AppConfig.DEFAULT_SUBSCRIPTION_ID): BatchImportResult {
        val text = rawInput?.trim().orEmpty()
        if (text.isEmpty()) return BatchImportResult(emptyList(), emptyList())

        // 1. Check WireGuard INI .conf file
        if (text.contains("[Interface]", ignoreCase = true) && text.contains("[Peer]", ignoreCase = true)) {
            val wg = parseWireguardConf(text)?.copy(subscriptionId = subscriptionId)
            return BatchImportResult(listOfNotNull(wg), emptyList())
        }

        // 2. Try Base64 decode first (standard subscription body)
        val decoded = FormatUtil.decodeBase64(text)
        val candidates = if (decoded.contains("://")) decoded else text

        val profiles = mutableListOf<ProfileItem>()
        val subUrls = mutableListOf<String>()

        candidates.lines()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .forEach { line ->
                when {
                    line.startsWith("https://", ignoreCase = true) -> subUrls.add(line)
                    line.startsWith("http://", ignoreCase = true) && !line.contains("@") -> subUrls.add(line)
                    else -> parseSingle(line)?.let { profiles.add(it.copy(subscriptionId = subscriptionId)) }
                }
            }

        // 3. Fallback: try raw Xray/V2Ray JSON config
        if (profiles.isEmpty() && text.startsWith("{") && text.endsWith("}")) {
            parseCustomJson(text)?.let { profiles.add(it.copy(subscriptionId = subscriptionId)) }
        }

        return BatchImportResult(profiles, subUrls)
    }

    fun parseSingle(rawLine: String): ProfileItem? {
        val line = rawLine.trim()
        if (line.isEmpty()) return null
        return runCatching {
            when {
                line.startsWith(AppConfig.SCHEME_VLESS, ignoreCase = true) -> parseVless(line)
                line.startsWith(AppConfig.SCHEME_VMESS, ignoreCase = true) -> parseVmess(line)
                line.startsWith(AppConfig.SCHEME_TROJAN, ignoreCase = true) -> parseTrojan(line)
                line.startsWith(AppConfig.SCHEME_SS, ignoreCase = true) -> parseShadowsocks(line)
                line.startsWith(AppConfig.SCHEME_HYSTERIA2, ignoreCase = true) ||
                    line.startsWith(AppConfig.SCHEME_HY2, ignoreCase = true) -> parseHysteria2(line)
                line.startsWith(AppConfig.SCHEME_WIREGUARD, ignoreCase = true) -> parseWireguardUri(line)
                line.startsWith(AppConfig.SCHEME_MASQUE, ignoreCase = true) -> parseMasque(line)
                line.startsWith(AppConfig.SCHEME_SOCKS, ignoreCase = true) ||
                    line.startsWith(AppConfig.SCHEME_SOCKS4, ignoreCase = true) ||
                    line.startsWith(AppConfig.SCHEME_SOCKS5, ignoreCase = true) -> parseSocks(line)
                line.startsWith(AppConfig.SCHEME_HTTP, ignoreCase = true) -> parseHttp(line)
                line.startsWith("{") && line.endsWith("}") -> parseCustomJson(line)
                else -> null
            }
        }.getOrNull()
    }

    fun toUri(profile: ProfileItem): String = when (profile.configType) {
        ConfigType.VLESS -> toVlessUri(profile)
        ConfigType.VMESS -> toVmessUri(profile)
        ConfigType.TROJAN -> toTrojanUri(profile)
        ConfigType.SHADOWSOCKS -> toShadowsocksUri(profile)
        ConfigType.HYSTERIA2 -> toHysteria2Uri(profile)
        ConfigType.WIREGUARD -> toWireguardUri(profile)
        ConfigType.MASQUE -> toMasqueUri(profile)
        ConfigType.SOCKS -> toSocksUri(profile)
        ConfigType.HTTP -> toHttpUri(profile)
        ConfigType.CUSTOM, ConfigType.CUSTOM_OUTBOUND -> profile.rawJson.orEmpty()
        else -> ""
    }

    // ---- VLESS ----
    private fun parseVless(str: String): ProfileItem? {
        val uri = URI(FormatUtil.fixIllegalUrl(str))
        val host = uri.host?.removeSurrounding("[", "]") ?: return null
        val port = uri.port.takeIf { it > 0 } ?: 443
        val params = parseQueryParams(uri.rawQuery)
        val base = ProfileItem(
            configType = ConfigType.VLESS,
            remarks = FormatUtil.decodeUriComponent(uri.rawFragment).ifBlank { "$host:$port" },
            server = host,
            serverPort = port,
            password = FormatUtil.decodeUriComponent(uri.rawUserInfo),
            method = params["encryption"]?.ifBlank { null } ?: "none",
        )
        return applyCommonQueryParams(base, params)
    }

    private fun toVlessUri(p: ProfileItem): String {
        val q = buildCommonQueryMap(p)
        q["encryption"] = p.method?.ifBlank { null } ?: "none"
        return buildUri(AppConfig.SCHEME_VLESS, p.password, p.server, p.serverPort, q, p.remarks)
    }

    // ---- VMess (v2 Base64 JSON + Standard URI) ----
    private fun parseVmess(str: String): ProfileItem? {
        if (str.contains("?") && str.contains("&")) {
            val uri = URI(FormatUtil.fixIllegalUrl(str))
            val host = uri.host?.removeSurrounding("[", "]") ?: return null
            val port = uri.port.takeIf { it > 0 } ?: 443
            val params = parseQueryParams(uri.rawQuery)
            val base = ProfileItem(
                configType = ConfigType.VMESS,
                remarks = FormatUtil.decodeUriComponent(uri.rawFragment).ifBlank { "$host:$port" },
                server = host,
                serverPort = port,
                password = FormatUtil.decodeUriComponent(uri.rawUserInfo),
                method = AppConfig.DEFAULT_SECURITY,
            )
            return applyCommonQueryParams(base, params)
        }

        val payload = FormatUtil.decodeBase64(str.substringAfter("://"))
        if (payload.isBlank()) return null
        val obj = json.parseToJsonElement(payload).jsonObject
        val add = obj["add"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: return null
        val port = obj["port"]?.jsonPrimitive?.contentOrNull?.toIntOrNull()
            ?: obj["port"]?.jsonPrimitive?.intOrNull ?: return null
        val id = obj["id"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: return null
        val net = NetworkType.fromWire(obj["net"]?.jsonPrimitive?.contentOrNull).wireValue
        val type = obj["type"]?.jsonPrimitive?.contentOrNull
        val host = obj["host"]?.jsonPrimitive?.contentOrNull
        val path = obj["path"]?.jsonPrimitive?.contentOrNull
        val tls = obj["tls"]?.jsonPrimitive?.contentOrNull?.takeIf { it == "tls" || it == "reality" }

        return ProfileItem(
            configType = ConfigType.VMESS,
            remarks = obj["ps"]?.jsonPrimitive?.contentOrNull?.ifBlank { null } ?: "$add:$port",
            server = add,
            serverPort = port,
            password = id,
            method = obj["scy"]?.jsonPrimitive?.contentOrNull?.ifBlank { null } ?: AppConfig.DEFAULT_SECURITY,
            network = net,
            headerType = type,
            host = if (net == NetworkType.GRPC.wireValue) null else host,
            path = if (net == NetworkType.GRPC.wireValue || net == NetworkType.KCP.wireValue) null else path,
            seed = if (net == NetworkType.KCP.wireValue) path else null,
            grpcMode = if (net == NetworkType.GRPC.wireValue) type else null,
            serviceName = if (net == NetworkType.GRPC.wireValue) path else null,
            authority = if (net == NetworkType.GRPC.wireValue) host else null,
            security = tls,
            sni = obj["sni"]?.jsonPrimitive?.contentOrNull?.ifBlank { null },
            fingerPrint = obj["fp"]?.jsonPrimitive?.contentOrNull?.ifBlank { null },
            alpn = obj["alpn"]?.jsonPrimitive?.contentOrNull?.ifBlank { null },
            insecure = obj["insecure"]?.jsonPrimitive?.contentOrNull == "1",
            verifyPeerCertByName = obj["vcn"]?.jsonPrimitive?.contentOrNull?.ifBlank { null },
            pinnedCA256 = obj["pcs"]?.jsonPrimitive?.contentOrNull?.ifBlank { null },
        )
    }

    private fun toVmessUri(p: ProfileItem): String {
        val net = NetworkType.fromWire(p.network)
        val pathVal = when (net) {
            NetworkType.KCP -> p.seed.orEmpty()
            NetworkType.GRPC -> p.serviceName.orEmpty()
            else -> p.path.orEmpty()
        }
        val hostVal = if (net == NetworkType.GRPC) p.authority.orEmpty() else p.host.orEmpty()
        val typeVal = if (net == NetworkType.GRPC) p.grpcMode.orEmpty() else p.headerType.orEmpty()
        val map = linkedMapOf(
            "v" to "2",
            "ps" to p.remarks,
            "add" to p.server,
            "port" to p.serverPort.toString(),
            "id" to p.password,
            "aid" to "0",
            "scy" to (p.method ?: AppConfig.DEFAULT_SECURITY),
            "net" to net.wireValue,
            "type" to typeVal,
            "host" to hostVal,
            "path" to pathVal,
            "tls" to (p.security.orEmpty()),
            "sni" to p.sni.orEmpty(),
            "alpn" to p.alpn.orEmpty(),
            "fp" to p.fingerPrint.orEmpty(),
            "insecure" to if (p.insecure) "1" else "0",
        )
        val jsonStr = "{" + map.entries.joinToString(",") { (k, v) ->
            "\"$k\":\"${v.replace("\\", "\\\\").replace("\"", "\\\"")}\""
        } + "}"
        return AppConfig.SCHEME_VMESS + FormatUtil.encodeBase64(jsonStr)
    }

    // ---- Trojan ----
    private fun parseTrojan(str: String): ProfileItem? {
        val uri = URI(FormatUtil.fixIllegalUrl(str))
        val host = uri.host?.removeSurrounding("[", "]") ?: return null
        val port = uri.port.takeIf { it > 0 } ?: 443
        val params = parseQueryParams(uri.rawQuery)
        val base = ProfileItem(
            configType = ConfigType.TROJAN,
            remarks = FormatUtil.decodeUriComponent(uri.rawFragment).ifBlank { "$host:$port" },
            server = host,
            serverPort = port,
            password = FormatUtil.decodeUriComponent(uri.rawUserInfo),
            security = "tls",
        )
        return if (params.isEmpty()) base else applyCommonQueryParams(base, params).let {
            if (params["security"].isNullOrBlank()) it.copy(security = "tls") else it
        }
    }

    private fun toTrojanUri(p: ProfileItem): String =
        buildUri(AppConfig.SCHEME_TROJAN, p.password, p.server, p.serverPort, buildCommonQueryMap(p), p.remarks)

    // ---- Shadowsocks (SIP002 + Legacy) ----
    private fun parseShadowsocks(str: String): ProfileItem? {
        // Try SIP002
        val sip002 = runCatching {
            val uri = URI(FormatUtil.fixIllegalUrl(str))
            val host = uri.host?.removeSurrounding("[", "]")?.takeIf { it.isNotBlank() } ?: return@runCatching null
            val port = uri.port.takeIf { it > 0 } ?: return@runCatching null
            val rawUser = uri.rawUserInfo?.takeIf { it.isNotBlank() } ?: return@runCatching null
            val userDecoded = if (rawUser.contains(":")) FormatUtil.decodeUriComponent(rawUser)
            else FormatUtil.decodeBase64(rawUser)
            val parts = userDecoded.split(":", limit = 2)
            if (parts.size != 2) return@runCatching null

            val params = parseQueryParams(uri.rawQuery)
            var network = NetworkType.TCP.wireValue
            var headerType: String? = null
            var obfsHost: String? = null
            var obfsPath: String? = null
            val plugin = params["plugin"]
            if (plugin?.contains("obfs=http") == true) {
                val kv = plugin.split(";").mapNotNull {
                    val p = it.split("=", limit = 2)
                    if (p.size == 2) p[0] to p[1] else null
                }.toMap()
                network = NetworkType.TCP.wireValue
                headerType = "http"
                obfsHost = kv["obfs-host"]
                obfsPath = kv["path"]
            }

            ProfileItem(
                configType = ConfigType.SHADOWSOCKS,
                remarks = FormatUtil.decodeUriComponent(uri.rawFragment).ifBlank { "$host:$port" },
                server = host,
                serverPort = port,
                method = parts[0],
                password = parts[1],
                network = network,
                headerType = headerType,
                host = obfsHost,
                path = obfsPath,
            )
        }.getOrNull()
        if (sip002 != null) return sip002

        // Legacy ss://base64(method:pass@host:port)#remark
        var body = str.substringAfter("://")
        var remark = ""
        val hashIdx = body.indexOf('#')
        if (hashIdx >= 0) {
            remark = FormatUtil.decodeUriComponent(body.substring(hashIdx + 1))
            body = body.substring(0, hashIdx)
        }
        val decoded = FormatUtil.decodeBase64(body)
        val match = Regex("""^(.+?):(.*)@(.+?):(\d+)/?$""").matchEntire(decoded) ?: return null
        val host = match.groupValues[3].removeSurrounding("[", "]")
        val port = match.groupValues[4].toIntOrNull() ?: return null
        return ProfileItem(
            configType = ConfigType.SHADOWSOCKS,
            remarks = remark.ifBlank { "$host:$port" },
            server = host,
            serverPort = port,
            method = match.groupValues[1].lowercase(),
            password = match.groupValues[2],
        )
    }

    private fun toShadowsocksUri(p: ProfileItem): String {
        val creds = FormatUtil.encodeBase64("${p.method.orEmpty()}:${p.password}", urlSafeNoPad = true)
        return buildUri(AppConfig.SCHEME_SS, creds, p.server, p.serverPort, emptyMap(), p.remarks, encodeUser = false)
    }

    // ---- Hysteria2 ----
    private fun parseHysteria2(str: String): ProfileItem? {
        val uri = URI(FormatUtil.fixIllegalUrl(str))
        val host = uri.host?.removeSurrounding("[", "]") ?: return null
        val port = uri.port.takeIf { it > 0 } ?: 443
        val params = parseQueryParams(uri.rawQuery)
        val obfs = params["obfs"]?.takeIf { !it.equals("none", ignoreCase = true) }
        val minPkt = params["minPacketSize"]
        val maxPkt = params["maxPacketSize"]
        val isGecko = obfs.equals("gecko", ignoreCase = true) || !minPkt.isNullOrBlank() || !maxPkt.isNullOrBlank()

        val base = ProfileItem(
            configType = ConfigType.HYSTERIA2,
            remarks = FormatUtil.decodeUriComponent(uri.rawFragment).ifBlank { "$host:$port" },
            server = host,
            serverPort = port,
            password = FormatUtil.decodeUriComponent(uri.rawUserInfo),
            network = NetworkType.HYSTERIA.wireValue,
            security = params["security"]?.ifBlank { null } ?: "tls",
            obfs = obfs,
            obfsPassword = params["obfs-password"],
            minPacketSize = if (isGecko) minPkt ?: "512" else null,
            maxPacketSize = if (isGecko) maxPkt ?: "1200" else null,
            portHopping = params["mport"],
            pinnedCA256 = params["pinSHA256"] ?: params["pcs"],
        )
        return applyCommonQueryParams(base, params).copy(
            network = NetworkType.HYSTERIA.wireValue,
            security = params["security"]?.ifBlank { null } ?: "tls",
            pinnedCA256 = params["pinSHA256"] ?: params["pcs"],
        )
    }

    private fun toHysteria2Uri(p: ProfileItem): String {
        val q = linkedMapOf<String, String>()
        p.sni?.takeIf { it.isNotBlank() }?.let { q["sni"] = it }
        q["insecure"] = if (p.insecure) "1" else "0"
        if (!p.obfsPassword.isNullOrBlank() && !p.obfs.equals("none", ignoreCase = true)) {
            q["obfs"] = if (p.isGeckoObfs()) "gecko" else "salamander"
            q["obfs-password"] = p.obfsPassword
            if (p.isGeckoObfs()) {
                p.minPacketSize?.let { q["minPacketSize"] = it }
                p.maxPacketSize?.let { q["maxPacketSize"] = it }
            }
        }
        p.portHopping?.takeIf { it.isNotBlank() }?.let { q["mport"] = it }
        p.pinnedCA256?.takeIf { it.isNotBlank() }?.let { q["pinSHA256"] = it }
        return buildUri(AppConfig.SCHEME_HYSTERIA2, p.password, p.server, p.serverPort, q, p.remarks)
    }

    // ---- WireGuard (URI + .conf INI) ----
    private fun parseWireguardUri(str: String): ProfileItem? {
        val uri = URI(FormatUtil.fixIllegalUrl(str))
        val host = uri.host?.removeSurrounding("[", "]") ?: return null
        val port = uri.port.takeIf { it > 0 } ?: 51820
        val params = parseQueryParams(uri.rawQuery)
        return ProfileItem(
            configType = ConfigType.WIREGUARD,
            remarks = FormatUtil.decodeUriComponent(uri.rawFragment).ifBlank { "$host:$port" },
            server = host,
            serverPort = port,
            secretKey = FormatUtil.decodeUriComponent(uri.rawUserInfo),
            publicKey = params["publickey"],
            preSharedKey = params["presharedkey"]?.ifBlank { null },
            localAddress = params["address"],
            mtu = params["mtu"]?.toIntOrNull() ?: AppConfig.DEFAULT_WIREGUARD_MTU,
            remoteDNS = params["dns"],
            reserved = params["reserved"] ?: "0,0,0",
            finalMask = params["fm"] ?: params["finalmask"] ?: params["finalMask"],
        )
    }

    fun parseWireguardConf(conf: String): ProfileItem? {
        val iface = mutableMapOf<String, String>()
        val peer = mutableMapOf<String, String>()
        var section = ""
        conf.lines().forEach { raw ->
            val line = raw.trim()
            if (line.isEmpty() || line.startsWith("#")) return@forEach
            when {
                line.equals("[Interface]", ignoreCase = true) -> section = "I"
                line.equals("[Peer]", ignoreCase = true) -> section = "P"
                else -> {
                    val kv = line.split("=", limit = 2)
                    if (kv.size == 2) {
                        val k = kv[0].trim().lowercase()
                        val v = kv[1].trim()
                        if (section == "I") iface[k] = v else if (section == "P") peer[k] = v
                    }
                }
            }
        }
        val endpoint = peer["endpoint"]?.takeIf { it.isNotBlank() } ?: return null
        val (host, portStr) = if (endpoint.startsWith("[")) {
            endpoint.substringAfter("[").substringBefore("]") to endpoint.substringAfter("]").removePrefix(":")
        } else {
            endpoint.substringBeforeLast(":") to endpoint.substringAfterLast(":")
        }
        val port = portStr.toIntOrNull() ?: 51820
        return ProfileItem(
            configType = ConfigType.WIREGUARD,
            remarks = "WireGuard $host",
            server = host,
            serverPort = port,
            secretKey = iface["privatekey"],
            publicKey = peer["publickey"],
            preSharedKey = peer["presharedkey"],
            localAddress = iface["address"],
            mtu = iface["mtu"]?.toIntOrNull() ?: AppConfig.DEFAULT_WIREGUARD_MTU,
            remoteDNS = iface["dns"],
            reserved = peer["reserved"] ?: "0,0,0",
            finalMask = peer["finalmask"] ?: peer["fm"] ?: iface["finalmask"] ?: iface["fm"],
        )
    }

    private fun toWireguardUri(p: ProfileItem): String {
        val q = linkedMapOf<String, String>()
        p.publicKey?.let { q["publickey"] = it }
        p.localAddress?.let { q["address"] = it.replace(" ", "") }
        p.mtu?.let { q["mtu"] = it.toString() }
        p.preSharedKey?.takeIf { it.isNotBlank() }?.let { q["presharedkey"] = it }
        p.remoteDNS?.takeIf { it.isNotBlank() }?.let { q["dns"] = it.replace(" ", "") }
        p.reserved?.takeIf { it.isNotBlank() }?.let { q["reserved"] = it.replace(" ", "") }
        p.finalMask?.takeIf { it.isNotBlank() }?.let { q["fm"] = it }
        return buildUri(AppConfig.SCHEME_WIREGUARD, p.secretKey.orEmpty(), p.server, p.serverPort, q, p.remarks)
    }

    // ---- MASQUE ----
    private fun parseMasque(str: String): ProfileItem? {
        val uri = URI(FormatUtil.fixIllegalUrl(str))
        val host = uri.host?.removeSurrounding("[", "]") ?: return null
        val port = uri.port.takeIf { it > 0 } ?: 443
        val params = parseQueryParams(uri.rawQuery)
        val alpn = params["alpn"]?.trim()?.ifBlank { null } ?: "h3"
        if (alpn != "h2" && alpn != "h3") return null
        return ProfileItem(
            configType = ConfigType.MASQUE,
            remarks = FormatUtil.decodeUriComponent(uri.rawFragment).ifBlank { "$host:$port" },
            server = host,
            serverPort = port,
            secretKey = FormatUtil.decodeUriComponent(uri.rawUserInfo),
            publicKey = params["publickey"],
            network = NetworkType.MASQUE.wireValue,
            security = "tls",
            alpn = alpn,
            sni = params["sni"],
            host = params["host"],
            path = params["path"],
            headers = params["headers"],
            localAddress = params["address"],
            remoteDNS = params["dns"],
            insecure = false,
        )
    }

    private fun toMasqueUri(p: ProfileItem): String {
        val q = linkedMapOf<String, String>()
        q["alpn"] = p.alpn?.ifBlank { null } ?: "h3"
        p.sni?.takeIf { it.isNotBlank() }?.let { q["sni"] = it }
        p.host?.takeIf { it.isNotBlank() }?.let { q["host"] = it }
        p.path?.takeIf { it.isNotBlank() }?.let { q["path"] = it }
        p.publicKey?.takeIf { it.isNotBlank() }?.let { q["publickey"] = it }
        p.localAddress?.takeIf { it.isNotBlank() }?.let { q["address"] = it }
        p.remoteDNS?.takeIf { it.isNotBlank() }?.let { q["dns"] = it }
        p.headers?.takeIf { it.isNotBlank() }?.let { q["headers"] = it }
        return buildUri(AppConfig.SCHEME_MASQUE, p.secretKey.orEmpty(), p.server, p.serverPort, q, p.remarks)
    }

    // ---- SOCKS / HTTP ----
    private fun parseSocks(str: String): ProfileItem? = parseSimpleAuthProxy(str, ConfigType.SOCKS)
    private fun parseHttp(str: String): ProfileItem? = parseSimpleAuthProxy(str, ConfigType.HTTP)

    private fun parseSimpleAuthProxy(str: String, type: ConfigType): ProfileItem? {
        val uri = URI(FormatUtil.fixIllegalUrl(str))
        val host = uri.host?.removeSurrounding("[", "]")?.takeIf { it.isNotBlank() } ?: return null
        val port = uri.port.takeIf { it > 0 } ?: return null
        var user: String? = null
        var pass = ""
        val rawUser = uri.rawUserInfo
        if (!rawUser.isNullOrBlank()) {
            val decoded = if (rawUser.contains(":")) FormatUtil.decodeUriComponent(rawUser)
            else FormatUtil.decodeBase64(rawUser)
            val parts = decoded.split(":", limit = 2)
            if (parts.size == 2) {
                user = parts[0]
                pass = parts[1]
            }
        }
        return ProfileItem(
            configType = type,
            remarks = FormatUtil.decodeUriComponent(uri.rawFragment).ifBlank { "$host:$port" },
            server = host,
            serverPort = port,
            username = user,
            password = pass,
        )
    }

    private fun toSocksUri(p: ProfileItem): String {
        val creds = if (!p.username.isNullOrBlank()) FormatUtil.encodeBase64("${p.username}:${p.password}", true) else ""
        return buildUri(AppConfig.SCHEME_SOCKS, creds, p.server, p.serverPort, emptyMap(), p.remarks, encodeUser = false)
    }

    private fun toHttpUri(p: ProfileItem): String {
        val creds = if (!p.username.isNullOrBlank()) "${p.username}:${p.password}" else ""
        return buildUri(AppConfig.SCHEME_HTTP, creds, p.server, p.serverPort, emptyMap(), p.remarks, encodeUser = false)
    }

    // ---- Custom JSON ----
    private fun parseCustomJson(raw: String): ProfileItem? {
        val obj = runCatching { json.parseToJsonElement(raw).jsonObject }.getOrNull() ?: return null
        if (!obj.containsKey("outbounds")) return null
        val remarks = (obj["remarks"]?.jsonPrimitive?.contentOrNull)?.ifBlank { null } ?: "Custom Config"
        return ProfileItem(
            configType = ConfigType.CUSTOM,
            remarks = remarks,
            server = "custom",
            serverPort = 0,
            rawJson = raw,
        )
    }

    // ---- Shared URI helpers ----
    fun parseQueryParams(rawQuery: String?): Map<String, String> {
        if (rawQuery.isNullOrBlank()) return emptyMap()
        return rawQuery.split("&")
            .filter { it.contains("=") }
            .associate { pair ->
                val (k, v) = pair.split("=", limit = 2)
                k to FormatUtil.decodeUriComponent(v)
            }
    }

    private fun applyCommonQueryParams(base: ProfileItem, q: Map<String, String>): ProfileItem {
        val sec = q["security"]?.lowercase()?.takeIf { it == "tls" || it == "reality" }
        val insecure = listOf("insecure", "allowInsecure", "allow_insecure").any { q[it] == "1" || q[it].equals("true", true) }
        val net = NetworkType.fromWire(q["type"]).wireValue
        return base.copy(
            network = net,
            headerType = q["headerType"]?.ifBlank { null },
            host = q["host"]?.ifBlank { null },
            path = q["path"]?.ifBlank { null },
            seed = q["seed"]?.ifBlank { null },
            kcpMtu = q["mtu"]?.toIntOrNull(),
            kcpTti = q["tti"]?.toIntOrNull(),
            grpcMode = q["mode"]?.ifBlank { null },
            serviceName = q["serviceName"]?.ifBlank { null },
            authority = q["authority"]?.ifBlank { null },
            xhttpMode = q["mode"]?.ifBlank { null },
            xhttpExtra = q["extra"]?.ifBlank { null },
            finalMask = q["fm"]?.ifBlank { null },
            security = sec,
            insecure = insecure,
            sni = q["sni"]?.ifBlank { null },
            fingerPrint = q["fp"]?.ifBlank { null },
            alpn = q["alpn"]?.ifBlank { null },
            echConfigList = q["ech"]?.ifBlank { null },
            verifyPeerCertByName = q["vcn"]?.ifBlank { null },
            pinnedCA256 = q["pcs"]?.ifBlank { null } ?: base.pinnedCA256,
            publicKey = q["pbk"]?.ifBlank { null } ?: base.publicKey,
            shortId = q["sid"]?.ifBlank { null },
            spiderX = q["spx"]?.ifBlank { null },
            mldsa65Verify = q["pqv"]?.ifBlank { null },
            flow = q["flow"]?.ifBlank { null },
        )
    }

    private fun buildCommonQueryMap(p: ProfileItem): LinkedHashMap<String, String> {
        val q = linkedMapOf<String, String>()
        q["type"] = NetworkType.fromWire(p.network).wireValue
        q["security"] = p.security?.ifBlank { null } ?: "none"
        p.sni?.takeIf { it.isNotBlank() }?.let { q["sni"] = it }
        p.alpn?.takeIf { it.isNotBlank() }?.let { q["alpn"] = it }
        p.fingerPrint?.takeIf { it.isNotBlank() }?.let { q["fp"] = it }
        p.echConfigList?.takeIf { it.isNotBlank() }?.let { q["ech"] = it }
        p.verifyPeerCertByName?.takeIf { it.isNotBlank() }?.let { q["vcn"] = it }
        p.pinnedCA256?.takeIf { it.isNotBlank() }?.let { q["pcs"] = it }
        p.publicKey?.takeIf { it.isNotBlank() }?.let { q["pbk"] = it }
        p.shortId?.takeIf { it.isNotBlank() }?.let { q["sid"] = it }
        p.spiderX?.takeIf { it.isNotBlank() }?.let { q["spx"] = it }
        p.mldsa65Verify?.takeIf { it.isNotBlank() }?.let { q["pqv"] = it }
        p.flow?.takeIf { it.isNotBlank() }?.let { q["flow"] = it }
        p.finalMask?.takeIf { it.isNotBlank() }?.let { q["fm"] = it }
        if (p.security == "tls") q["insecure"] = if (p.insecure) "1" else "0"

        when (NetworkType.fromWire(p.network)) {
            NetworkType.TCP -> {
                p.headerType?.takeIf { it.isNotBlank() && it != "none" }?.let { q["headerType"] = it }
                p.host?.takeIf { it.isNotBlank() }?.let { q["host"] = it }
                p.path?.takeIf { it.isNotBlank() }?.let { q["path"] = it }
            }
            NetworkType.WS, NetworkType.HTTP_UPGRADE -> {
                p.host?.takeIf { it.isNotBlank() }?.let { q["host"] = it }
                p.path?.takeIf { it.isNotBlank() }?.let { q["path"] = it }
            }
            NetworkType.XHTTP -> {
                p.host?.takeIf { it.isNotBlank() }?.let { q["host"] = it }
                p.path?.takeIf { it.isNotBlank() }?.let { q["path"] = it }
                p.xhttpMode?.takeIf { it.isNotBlank() }?.let { q["mode"] = it }
                p.xhttpExtra?.takeIf { it.isNotBlank() }?.let { q["extra"] = it }
            }
            NetworkType.GRPC -> {
                p.serviceName?.takeIf { it.isNotBlank() }?.let { q["serviceName"] = it }
                p.authority?.takeIf { it.isNotBlank() }?.let { q["authority"] = it }
                p.grpcMode?.takeIf { it.isNotBlank() }?.let { q["mode"] = it }
            }
            NetworkType.KCP -> {
                p.headerType?.takeIf { it.isNotBlank() }?.let { q["headerType"] = it }
                p.seed?.takeIf { it.isNotBlank() }?.let { q["seed"] = it }
                p.kcpMtu?.let { q["mtu"] = it.toString() }
                p.kcpTti?.let { q["tti"] = it.toString() }
            }
            else -> {}
        }
        return q
    }

    private fun buildUri(
        scheme: String,
        userInfo: String,
        host: String,
        port: Int,
        query: Map<String, String>,
        remarks: String,
        encodeUser: Boolean = true,
    ): String {
        val userPart = if (userInfo.isNotEmpty()) {
            (if (encodeUser) FormatUtil.encodeUriComponent(userInfo) else userInfo) + "@"
        } else ""
        val queryStr = if (query.isNotEmpty()) {
            "?" + query.entries.joinToString("&") { (k, v) -> "$k=${FormatUtil.encodeUriComponent(v)}" }
        } else ""
        val frag = if (remarks.isNotBlank()) "#${FormatUtil.encodeUriComponent(remarks)}" else ""
        return "$scheme$userPart${FormatUtil.formatHostForUri(host)}:$port$queryStr$frag"
    }
}
