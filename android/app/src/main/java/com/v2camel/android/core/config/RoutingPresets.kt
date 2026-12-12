package com.v2camel.android.core.config

import com.v2camel.android.AppConfig
import com.v2camel.android.data.model.RoutingPreset
import com.v2camel.android.data.model.RulesetItem

object RoutingPresets {

    fun rulesFor(preset: RoutingPreset): List<RulesetItem> = when (preset) {
        RoutingPreset.GLOBAL -> listOf(
            RulesetItem(id = "block_udp443", remarks = "Block QUIC (UDP 443)", outboundTag = AppConfig.TAG_BLOCK, port = "443", network = "udp"),
            RulesetItem(id = "direct_lan_ip", remarks = "Bypass Private LAN IPs", outboundTag = AppConfig.TAG_DIRECT, ip = listOf("geoip:private")),
            RulesetItem(id = "direct_lan_dom", remarks = "Bypass Private LAN Domains", outboundTag = AppConfig.TAG_DIRECT, domain = listOf("geosite:private")),
        )

        RoutingPreset.BYPASS_IRAN -> listOf(
            RulesetItem(id = "block_udp443", remarks = "Block QUIC (UDP 443)", outboundTag = AppConfig.TAG_BLOCK, port = "443", network = "udp"),
            RulesetItem(id = "direct_lan_ip", remarks = "Bypass Private LAN IPs", outboundTag = AppConfig.TAG_DIRECT, ip = listOf("geoip:private")),
            RulesetItem(id = "direct_lan_dom", remarks = "Bypass Private LAN Domains", outboundTag = AppConfig.TAG_DIRECT, domain = listOf("geosite:private")),
            RulesetItem(id = "direct_ir_dom", remarks = "Bypass Iran Domains", outboundTag = AppConfig.TAG_DIRECT, domain = listOf("domain:ir", "geosite:category-ir")),
            RulesetItem(id = "direct_ir_ip", remarks = "Bypass Iran IPs", outboundTag = AppConfig.TAG_DIRECT, ip = listOf("geoip:ir")),
        )

        RoutingPreset.BYPASS_CHINA -> listOf(
            RulesetItem(id = "block_udp443", remarks = "Block QUIC (UDP 443)", outboundTag = AppConfig.TAG_BLOCK, port = "443", network = "udp"),
            RulesetItem(id = "proxy_google", remarks = "Proxy Google", outboundTag = AppConfig.TAG_PROXY, domain = listOf("geosite:google")),
            RulesetItem(id = "direct_lan_ip", remarks = "Bypass Private LAN IPs", outboundTag = AppConfig.TAG_DIRECT, ip = listOf("geoip:private")),
            RulesetItem(id = "direct_lan_dom", remarks = "Bypass Private LAN Domains", outboundTag = AppConfig.TAG_DIRECT, domain = listOf("geosite:private")),
            RulesetItem(id = "direct_cn_ip", remarks = "Bypass China IPs", outboundTag = AppConfig.TAG_DIRECT, ip = listOf("geoip:cn")),
            RulesetItem(id = "direct_cn_dom", remarks = "Bypass China Domains", outboundTag = AppConfig.TAG_DIRECT, domain = listOf("geosite:cn")),
        )

        RoutingPreset.BYPASS_RUSSIA -> listOf(
            RulesetItem(id = "block_udp443", remarks = "Block QUIC (UDP 443)", outboundTag = AppConfig.TAG_BLOCK, port = "443", network = "udp"),
            RulesetItem(id = "direct_lan_ip", remarks = "Bypass Private LAN IPs", outboundTag = AppConfig.TAG_DIRECT, ip = listOf("geoip:private")),
            RulesetItem(id = "direct_lan_dom", remarks = "Bypass Private LAN Domains", outboundTag = AppConfig.TAG_DIRECT, domain = listOf("geosite:private")),
            RulesetItem(id = "direct_ru_dom", remarks = "Bypass Russia Domains", outboundTag = AppConfig.TAG_DIRECT, domain = listOf("domain:ru", "geosite:category-ru")),
            RulesetItem(id = "direct_ru_ip", remarks = "Bypass Russia IPs", outboundTag = AppConfig.TAG_DIRECT, ip = listOf("geoip:ru")),
        )

        RoutingPreset.CUSTOM -> listOf(
            RulesetItem(id = "direct_lan_ip", remarks = "Bypass Private LAN IPs", outboundTag = AppConfig.TAG_DIRECT, ip = listOf("geoip:private")),
            RulesetItem(id = "direct_lan_dom", remarks = "Bypass Private LAN Domains", outboundTag = AppConfig.TAG_DIRECT, domain = listOf("geosite:private")),
        )
    }
}
