package com.v2camel.android.data.model

import kotlinx.serialization.Serializable
import java.util.UUID

@Serializable
data class ProfileItem(
    val id: String = UUID.randomUUID().toString(),
    val configType: ConfigType = ConfigType.VLESS,
    val subscriptionId: String = "",
    val addedTimeMs: Long = System.currentTimeMillis(),

    val remarks: String = "",
    val description: String? = null,
    val server: String = "",
    val serverPort: Int = 443,

    // Auth / protocol credentials
    val password: String = "", // UUID for VLESS/VMess, password for Trojan/SS/Hy2/SOCKS/HTTP
    val method: String? = null, // encryption for VLESS, security for VMess, cipher for SS
    val flow: String? = null, // xtls-rprx-vision, etc.
    val username: String? = null,

    // Transport
    val network: String = NetworkType.TCP.wireValue,
    val headerType: String? = null,
    val host: String? = null,
    val path: String? = null,
    val headers: String? = null,
    val seed: String? = null,
    val kcpMtu: Int? = null,
    val kcpTti: Int? = null,
    val grpcMode: String? = null,
    val serviceName: String? = null,
    val authority: String? = null,
    val xhttpMode: String? = null,
    val xhttpExtra: String? = null,
    val xdriveService: String? = null,
    val xdriveSecrets: String? = null,
    val xdriveExtra: String? = null,
    val finalMask: String? = null,

    // Security (TLS / REALITY)
    val security: String? = null, // "tls", "reality", or null/"none"
    val sni: String? = null,
    val alpn: String? = null,
    val fingerPrint: String? = null,
    val insecure: Boolean = false,
    val echConfigList: String? = null,
    val verifyPeerCertByName: String? = null,
    val pinnedCA256: String? = null,
    val publicKey: String? = null, // REALITY pbk / WireGuard & MASQUE peer pubkey
    val shortId: String? = null, // REALITY sid
    val spiderX: String? = null, // REALITY spx
    val mldsa65Verify: String? = null, // REALITY post-quantum verify key

    // WireGuard / MASQUE
    val secretKey: String? = null,
    val preSharedKey: String? = null,
    val localAddress: String? = null,
    val reserved: String? = null,
    val mtu: Int? = null,
    val remoteDNS: String? = null,

    // Hysteria2
    val obfs: String? = null,
    val obfsPassword: String? = null,
    val minPacketSize: String? = null,
    val maxPacketSize: String? = null,
    val portHopping: String? = null,
    val portHoppingInterval: String? = null,
    val bandwidthUp: String? = null,
    val bandwidthDown: String? = null,

    // PolicyGroup / ProxyChain
    val policyGroupStrategy: String? = null,
    val policyGroupSubscriptionId: String? = null,
    val policyGroupFilter: String? = null,
    val policyGroupFallbackTag: String? = null,
    val proxyChainProfileList: List<String>? = null,

    // Raw JSON for CUSTOM / CUSTOM_OUTBOUND
    val rawJson: String? = null,
) {
    fun isGeckoObfs(): Boolean =
        obfs.equals("gecko", ignoreCase = true) ||
            !minPacketSize.isNullOrBlank() ||
            !maxPacketSize.isNullOrBlank()

    fun displayTitle(): String = remarks.ifBlank { "$server:$serverPort" }

    fun transportBadge(): String {
        val net = NetworkType.fromWire(network).label
        val sec = when (security?.lowercase()) {
            "reality" -> "REALITY"
            "tls" -> "TLS"
            else -> null
        }
        val flowTag = if (flow?.contains("vision", ignoreCase = true) == true) "Vision" else null
        return listOfNotNull(net, sec, flowTag).joinToString(" · ")
    }

    /** Normalized identity for duplicate removal (ignores id, remarks, subscriptionId, addedTime). */
    fun duplicateIdentity(): ProfileItem = copy(
        id = "",
        subscriptionId = "",
        addedTimeMs = 0L,
        remarks = "",
        description = null,
    )
}
