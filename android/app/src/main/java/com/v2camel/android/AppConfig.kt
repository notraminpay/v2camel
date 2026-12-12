package com.v2camel.android

object AppConfig {
    const val TAG = "V2Camel"
    const val PACKAGE_NAME = BuildConfig.APPLICATION_ID

    const val DEFAULT_SUBSCRIPTION_ID = "__default__"

    // Broadcast actions (explicitly scoped to PACKAGE_NAME)
    const val ACTION_DAEMON_CMD = "$PACKAGE_NAME.action.DAEMON_CMD"
    const val ACTION_UI_EVENT = "$PACKAGE_NAME.action.UI_EVENT"

    // IPC Message keys
    const val EXTRA_KEY = "key"
    const val EXTRA_PAYLOAD = "payload"
    const val EXTRA_REQUEST_ID = "req_id"

    const val MSG_QUERY_STATE = 1
    const val MSG_STOP_SERVICE = 2
    const val MSG_RESTART_SERVICE = 3
    const val MSG_MEASURE_ACTIVE_DELAY = 4
    const val MSG_SET_UI_FOREGROUND = 5
    const val MSG_REFRESH_EXIT_IP = 6

    const val EVT_STATE_CHANGED = 101
    const val EVT_START_ERROR = 102
    const val EVT_TELEMETRY = 103
    const val EVT_ACTIVE_DELAY = 104
    const val EVT_EXIT_IP = 105
    const val EVT_LOG_LINE = 106

    // Notification
    const val NOTIF_CHANNEL_ID = "v2camel_vpn_channel_v1"
    const val NOTIF_ID = 1001

    // Outbound tags
    const val TAG_PROXY = "proxy"
    const val TAG_DIRECT = "direct"
    const val TAG_BLOCK = "block"
    const val TAG_DNS = "dns-module"
    const val TAG_DOMESTIC_DNS = "domestic-dns"
    const val TAG_DNS_OUT = "dns-out"
    const val TAG_BALANCER = "balancer-main"

    val BUILTIN_OUTBOUND_TAGS = setOf(TAG_PROXY, TAG_DIRECT, TAG_BLOCK)

    // Defaults
    const val LOOPBACK = "127.0.0.1"
    const val DEFAULT_SOCKS_PORT = 10808
    const val DEFAULT_VPN_MTU = 1500
    const val DEFAULT_WIREGUARD_MTU = 1420
    const val DEFAULT_LEVEL = 8
    const val DEFAULT_SECURITY = "auto"
    const val DEFAULT_REMOTE_DNS = "https://cloudflare-dns.com/dns-query"
    const val DEFAULT_DOMESTIC_DNS = "1.1.1.1"
    const val DEFAULT_VPN_DNS = "1.1.1.1"
    const val DEFAULT_DELAY_TEST_URL = "https://www.gstatic.com/generate_204"
    const val FALLBACK_DELAY_TEST_URL = "https://www.google.com/generate_204"
    const val DEFAULT_IP_API_URL = "https://api.ip.sb/geoip"
    const val DEFAULT_REAL_PING_CONCURRENCY = 12
    const val WIREGUARD_LOCAL_V4 = "172.16.0.2/32"
    const val WIREGUARD_LOCAL_V6 = "2606:4700:110:8f81:d551:a0:532e:a2b3/128"
    const val WIREGUARD_DEFAULT_DNS = "1.1.1.1,1.0.0.1"
    const val MASQUE_LOCAL_V4 = "172.16.0.2/32"
    const val MASQUE_LOCAL_V6 = "2606:4700:110:8a36::2/128"

    // Geo files
    const val GEOSITE_DAT = "geosite.dat"
    const val GEOIP_DAT = "geoip.dat"

    // Protocol URI schemes
    const val SCHEME_VLESS = "vless://"
    const val SCHEME_VMESS = "vmess://"
    const val SCHEME_TROJAN = "trojan://"
    const val SCHEME_SS = "ss://"
    const val SCHEME_HYSTERIA2 = "hysteria2://"
    const val SCHEME_HY2 = "hy2://"
    const val SCHEME_WIREGUARD = "wireguard://"
    const val SCHEME_MASQUE = "masque://"
    const val SCHEME_SOCKS = "socks://"
    const val SCHEME_SOCKS4 = "socks4://"
    const val SCHEME_SOCKS5 = "socks5://"
    const val SCHEME_HTTP = "http://"
    const val SCHEME_V2RAYN = "v2rayn://"

    // Non-LAN IPv4 routes for VPN LAN bypass (excludes RFC1918 / loopback / link-local)
    val ROUTED_IP_LIST = listOf(
        "0.0.0.0/5", "8.0.0.0/7", "11.0.0.0/8", "12.0.0.0/6", "16.0.0.0/4",
        "32.0.0.0/3", "64.0.0.0/2", "128.0.0.0/3", "160.0.0.0/5", "168.0.0.0/6",
        "172.0.0.0/12", "172.32.0.0/11", "172.64.0.0/10", "172.128.0.0/9",
        "173.0.0.0/8", "174.0.0.0/7", "176.0.0.0/4", "192.0.0.0/9",
        "192.128.0.0/11", "192.160.0.0/13", "192.169.0.0/16", "192.170.0.0/15",
        "192.172.0.0/14", "192.176.0.0/12", "192.192.0.0/10", "193.0.0.0/8",
        "194.0.0.0/7", "196.0.0.0/6", "200.0.0.0/5", "208.0.0.0/4", "240.0.0.0/4"
    )

    // Built-in Android Private DNS host overrides to avoid bootstrap DNS deadlocks
    val PRIVATE_DNS_HOSTS: Map<String, List<String>> = mapOf(
        "dns.google" to listOf("8.8.8.8", "8.8.4.4", "2001:4860:4860::8888", "2001:4860:4860::8844"),
        "one.one.one.one" to listOf("1.1.1.1", "1.0.0.1", "2606:4700:4700::1111", "2606:4700:4700::1001"),
        "1dot1dot1dot1.cloudflare-dns.com" to listOf("1.1.1.1", "1.0.0.1"),
        "cloudflare-dns.com" to listOf("104.16.248.249", "104.16.249.249"),
        "dns.cloudflare.com" to listOf("162.159.61.8", "172.64.41.8"),
        "dns.quad9.net" to listOf("9.9.9.9", "149.112.112.112"),
        "dns.alidns.com" to listOf("223.5.5.5", "223.6.6.6"),
        "doh.pub" to listOf("1.12.12.12", "120.53.53.53"),
        "dot.pub" to listOf("1.12.12.12", "120.53.53.53"),
        "dns.sb" to listOf("45.11.45.11", "185.222.222.222"),
    )
}
