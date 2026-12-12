package com.v2camel.android.data.model

import com.v2camel.android.AppConfig
import kotlinx.serialization.Serializable

@Serializable
enum class ConfigType(val displayName: String, val uriScheme: String) {
    VLESS("VLESS", AppConfig.SCHEME_VLESS),
    VMESS("VMess", AppConfig.SCHEME_VMESS),
    TROJAN("Trojan", AppConfig.SCHEME_TROJAN),
    SHADOWSOCKS("Shadowsocks", AppConfig.SCHEME_SS),
    HYSTERIA2("Hysteria2", AppConfig.SCHEME_HYSTERIA2),
    WIREGUARD("WireGuard", AppConfig.SCHEME_WIREGUARD),
    MASQUE("MASQUE", AppConfig.SCHEME_MASQUE),
    SOCKS("SOCKS", AppConfig.SCHEME_SOCKS),
    HTTP("HTTP", AppConfig.SCHEME_HTTP),
    POLICYGROUP("Policy Group", ""),
    PROXYCHAIN("Proxy Chain", ""),
    CUSTOM("Custom JSON", ""),
    CUSTOM_OUTBOUND("Custom Outbound", "");

    fun isComplex(): Boolean = this == CUSTOM || this == POLICYGROUP || this == PROXYCHAIN
}

@Serializable
enum class NetworkType(val wireValue: String, val label: String) {
    TCP("tcp", "TCP"),
    XHTTP("xhttp", "XHTTP"),
    WS("ws", "WebSocket"),
    HTTP_UPGRADE("httpupgrade", "HTTPUpgrade"),
    GRPC("grpc", "gRPC"),
    KCP("kcp", "mKCP"),
    HYSTERIA("hysteria", "Hysteria2"),
    MASQUE("masque", "MASQUE"),
    XDRIVE("xdrive", "XDrive"),
    H2("h2", "HTTP/2"),
    QUIC("quic", "QUIC");

    companion object {
        fun fromWire(value: String?): NetworkType {
            val v = value?.trim()?.lowercase() ?: return TCP
            return when (v) {
                "raw", "tcp" -> TCP
                "splithttp", "xhttp" -> XHTTP
                "ws", "websocket" -> WS
                "httpupgrade" -> HTTP_UPGRADE
                "grpc" -> GRPC
                "kcp", "mkcp" -> KCP
                "hysteria" -> HYSTERIA
                "masque" -> MASQUE
                "xdrive" -> XDRIVE
                "h2", "http" -> H2
                "quic" -> QUIC
                else -> TCP
            }
        }
    }
}

@Serializable
enum class ConnectionState {
    /** Resting — Sitting Camel */
    DISCONNECTED,
    /** Handshaking or Handover — Standing Camel */
    CONNECTING,
    /** Active Tunnel — Walking Camel */
    CONNECTED,
    /** Stopping */
    DISCONNECTING,
}

@Serializable
enum class ThemePreference(val label: String) {
    SYSTEM("System Default"),
    LIGHT("Light"),
    DARK("Dark"),
    SHOTORI("Shotori"),
}

@Serializable
enum class RoutingPreset(val label: String, val subtitle: String, val regionCode: String?) {
    GLOBAL("Global Proxy", "Tunnel all traffic except local LAN", null),
    BYPASS_IRAN("Smart Bypass (Iran)", "Bypass LAN & Iranian sites/IPs directly", "ir"),
    BYPASS_CHINA("Smart Bypass (China)", "Bypass LAN & Chinese sites/IPs directly", "cn"),
    BYPASS_RUSSIA("Smart Bypass (Russia)", "Bypass LAN & Russian sites/IPs directly", "ru"),
    CUSTOM("Custom Rules", "Use your own domain, IP & app routing rules", null),
}

@Serializable
enum class RunMode(val label: String, val description: String) {
    VPN("VPN Mode", "Captures all device traffic via Android VpnService"),
    PROXY_ONLY("Proxy Only", "Exposes local SOCKS5/HTTP proxy without VPN slot"),
}

@Serializable
enum class BalancerStrategy(val wireValue: String) {
    LEAST_PING("leastPing"),
    LEAST_LOAD("leastLoad"),
    RANDOM("random"),
    ROUND_ROBIN("roundRobin"),
}
