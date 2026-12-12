using V2Camel.Windows.Models;

namespace V2Camel.Windows.Core;

public static class RoutingPresets
{
    public static List<RulesetItem> RulesFor(RoutingPreset preset) => preset switch
    {
        RoutingPreset.GLOBAL =>
        [
            new RulesetItem { Id = "block_udp443", Remarks = "Block QUIC (UDP 443)", OutboundTag = AppConstants.TagBlock, Port = "443", Network = "udp" },
            new RulesetItem { Id = "direct_lan_ip", Remarks = "Bypass Private LAN IPs", OutboundTag = AppConstants.TagDirect, Ip = ["geoip:private"] },
            new RulesetItem { Id = "direct_lan_dom", Remarks = "Bypass Private LAN Domains", OutboundTag = AppConstants.TagDirect, Domain = ["geosite:private"] },
        ],
        RoutingPreset.BYPASS_IRAN =>
        [
            new RulesetItem { Id = "block_udp443", Remarks = "Block QUIC (UDP 443)", OutboundTag = AppConstants.TagBlock, Port = "443", Network = "udp" },
            new RulesetItem { Id = "direct_lan_ip", Remarks = "Bypass Private LAN IPs", OutboundTag = AppConstants.TagDirect, Ip = ["geoip:private"] },
            new RulesetItem { Id = "direct_lan_dom", Remarks = "Bypass Private LAN Domains", OutboundTag = AppConstants.TagDirect, Domain = ["geosite:private"] },
            new RulesetItem { Id = "direct_ir_dom", Remarks = "Bypass Iran Domains", OutboundTag = AppConstants.TagDirect, Domain = ["domain:ir", "geosite:category-ir"] },
            new RulesetItem { Id = "direct_ir_ip", Remarks = "Bypass Iran IPs", OutboundTag = AppConstants.TagDirect, Ip = ["geoip:ir"] },
        ],
        RoutingPreset.BYPASS_CHINA =>
        [
            new RulesetItem { Id = "block_udp443", Remarks = "Block QUIC (UDP 443)", OutboundTag = AppConstants.TagBlock, Port = "443", Network = "udp" },
            new RulesetItem { Id = "proxy_google", Remarks = "Proxy Google", OutboundTag = AppConstants.TagProxy, Domain = ["geosite:google"] },
            new RulesetItem { Id = "direct_lan_ip", Remarks = "Bypass Private LAN IPs", OutboundTag = AppConstants.TagDirect, Ip = ["geoip:private"] },
            new RulesetItem { Id = "direct_lan_dom", Remarks = "Bypass Private LAN Domains", OutboundTag = AppConstants.TagDirect, Domain = ["geosite:private"] },
            new RulesetItem { Id = "direct_cn_ip", Remarks = "Bypass China IPs", OutboundTag = AppConstants.TagDirect, Ip = ["geoip:cn"] },
            new RulesetItem { Id = "direct_cn_dom", Remarks = "Bypass China Domains", OutboundTag = AppConstants.TagDirect, Domain = ["geosite:cn"] },
        ],
        RoutingPreset.BYPASS_RUSSIA =>
        [
            new RulesetItem { Id = "block_udp443", Remarks = "Block QUIC (UDP 443)", OutboundTag = AppConstants.TagBlock, Port = "443", Network = "udp" },
            new RulesetItem { Id = "direct_lan_ip", Remarks = "Bypass Private LAN IPs", OutboundTag = AppConstants.TagDirect, Ip = ["geoip:private"] },
            new RulesetItem { Id = "direct_lan_dom", Remarks = "Bypass Private LAN Domains", OutboundTag = AppConstants.TagDirect, Domain = ["geosite:private"] },
            new RulesetItem { Id = "direct_ru_dom", Remarks = "Bypass Russia Domains", OutboundTag = AppConstants.TagDirect, Domain = ["domain:ru", "geosite:category-ru"] },
            new RulesetItem { Id = "direct_ru_ip", Remarks = "Bypass Russia IPs", OutboundTag = AppConstants.TagDirect, Ip = ["geoip:ru"] },
        ],
        _ =>
        [
            new RulesetItem { Id = "direct_lan_ip", Remarks = "Bypass Private LAN IPs", OutboundTag = AppConstants.TagDirect, Ip = ["geoip:private"] },
            new RulesetItem { Id = "direct_lan_dom", Remarks = "Bypass Private LAN Domains", OutboundTag = AppConstants.TagDirect, Domain = ["geosite:private"] },
        ]
    };
}
