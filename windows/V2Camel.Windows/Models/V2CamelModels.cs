using System.Text.Json.Serialization;

namespace V2Camel.Windows.Models;

public static class AppConstants
{
    public const string AppVersion = "1.0.0";
    public const string DefaultSubscriptionId = "__default__";

    public const string TagProxy = "proxy";
    public const string TagDirect = "direct";
    public const string TagBlock = "block";
    public const string TagDns = "dns-module";
    public const string TagDomesticDns = "domestic-dns";
    public const string TagDnsOut = "dns-out";
    public const string TagApi = "api";

    public const string Loopback = "127.0.0.1";
    public const int DefaultSocksPort = 10808;
    public const int DefaultHttpPort = 10809;
    public const int DefaultApiPort = 10085;
    public const int DefaultVpnMtu = 1500;
    public const int DefaultWireguardMtu = 1420;
    public const int DefaultLevel = 8;
    public const string DefaultSecurity = "auto";
    public const string DefaultRemoteDns = "https://cloudflare-dns.com/dns-query";
    public const string DefaultDomesticDns = "1.1.1.1";
    public const string DefaultDelayTestUrl = "https://www.gstatic.com/generate_204";
    public const string DefaultIpApiUrl = "https://api.ip.sb/geoip";
    public const string WireguardLocalV4 = "172.16.0.2/32";
    public const string WireguardLocalV6 = "2606:4700:110:8f81:d551:a0:532e:a2b3/128";
    public const string MasqueLocalV4 = "172.16.0.2/32";
    public const string MasqueLocalV6 = "2606:4700:110:8a36::2/128";

    public const string SchemeVless = "vless://";
    public const string SchemeVmess = "vmess://";
    public const string SchemeTrojan = "trojan://";
    public const string SchemeSs = "ss://";
    public const string SchemeHysteria2 = "hysteria2://";
    public const string SchemeHy2 = "hy2://";
    public const string SchemeWireguard = "wireguard://";
    public const string SchemeMasque = "masque://";
    public const string SchemeSocks = "socks://";
    public const string SchemeSocks4 = "socks4://";
    public const string SchemeSocks5 = "socks5://";
    public const string SchemeHttp = "http://";

    public static readonly Dictionary<string, string[]> PrivateDnsHosts = new(StringComparer.OrdinalIgnoreCase)
    {
        ["dns.google"] = ["8.8.8.8", "8.8.4.4", "2001:4860:4860::8888", "2001:4860:4860::8844"],
        ["one.one.one.one"] = ["1.1.1.1", "1.0.0.1", "2606:4700:4700::1111", "2606:4700:4700::1001"],
        ["1dot1dot1dot1.cloudflare-dns.com"] = ["1.1.1.1", "1.0.0.1"],
        ["cloudflare-dns.com"] = ["104.16.248.249", "104.16.249.249"],
        ["dns.cloudflare.com"] = ["162.159.61.8", "172.64.41.8"],
        ["dns.quad9.net"] = ["9.9.9.9", "149.112.112.112"],
        ["dns.alidns.com"] = ["223.5.5.5", "223.6.6.6"],
        ["doh.pub"] = ["1.12.12.12", "120.53.53.53"],
        ["dns.sb"] = ["45.11.45.11", "185.222.222.222"],
    };
}

[JsonConverter(typeof(JsonStringEnumConverter))]
public enum ConfigType
{
    VLESS,
    VMESS,
    TROJAN,
    SHADOWSOCKS,
    HYSTERIA2,
    WIREGUARD,
    MASQUE,
    SOCKS,
    HTTP,
    POLICYGROUP,
    PROXYCHAIN,
    CUSTOM,
    CUSTOM_OUTBOUND
}

[JsonConverter(typeof(JsonStringEnumConverter))]
public enum NetworkType
{
    TCP,
    XHTTP,
    WS,
    HTTP_UPGRADE,
    GRPC,
    KCP,
    HYSTERIA,
    MASQUE,
    XDRIVE,
    H2,
    QUIC
}

public static class EnumExtensions
{
    public static string DisplayName(this ConfigType type) => type switch
    {
        ConfigType.VLESS => "VLESS",
        ConfigType.VMESS => "VMess",
        ConfigType.TROJAN => "Trojan",
        ConfigType.SHADOWSOCKS => "Shadowsocks",
        ConfigType.HYSTERIA2 => "Hysteria2",
        ConfigType.WIREGUARD => "WireGuard",
        ConfigType.MASQUE => "MASQUE",
        ConfigType.SOCKS => "SOCKS",
        ConfigType.HTTP => "HTTP",
        ConfigType.POLICYGROUP => "Policy Group",
        ConfigType.PROXYCHAIN => "Proxy Chain",
        ConfigType.CUSTOM => "Custom JSON",
        ConfigType.CUSTOM_OUTBOUND => "Custom Outbound",
        _ => type.ToString()
    };

    public static string WireValue(this NetworkType net) => net switch
    {
        NetworkType.TCP => "tcp",
        NetworkType.XHTTP => "xhttp",
        NetworkType.WS => "ws",
        NetworkType.HTTP_UPGRADE => "httpupgrade",
        NetworkType.GRPC => "grpc",
        NetworkType.KCP => "kcp",
        NetworkType.HYSTERIA => "hysteria",
        NetworkType.MASQUE => "masque",
        NetworkType.XDRIVE => "xdrive",
        NetworkType.H2 => "h2",
        NetworkType.QUIC => "quic",
        _ => "tcp"
    };

    public static string Label(this NetworkType net) => net switch
    {
        NetworkType.TCP => "TCP",
        NetworkType.XHTTP => "XHTTP",
        NetworkType.WS => "WebSocket",
        NetworkType.HTTP_UPGRADE => "HTTPUpgrade",
        NetworkType.GRPC => "gRPC",
        NetworkType.KCP => "mKCP",
        NetworkType.HYSTERIA => "Hysteria2",
        NetworkType.MASQUE => "MASQUE",
        NetworkType.XDRIVE => "XDrive",
        NetworkType.H2 => "HTTP/2",
        NetworkType.QUIC => "QUIC",
        _ => "TCP"
    };

    public static NetworkType ParseNetworkWire(string? value)
    {
        var v = value?.Trim().ToLowerInvariant();
        return v switch
        {
            "raw" or "tcp" => NetworkType.TCP,
            "splithttp" or "xhttp" => NetworkType.XHTTP,
            "ws" or "websocket" => NetworkType.WS,
            "httpupgrade" => NetworkType.HTTP_UPGRADE,
            "grpc" => NetworkType.GRPC,
            "kcp" or "mkcp" => NetworkType.KCP,
            "hysteria" => NetworkType.HYSTERIA,
            "masque" => NetworkType.MASQUE,
            "xdrive" => NetworkType.XDRIVE,
            "h2" or "http" => NetworkType.H2,
            "quic" => NetworkType.QUIC,
            _ => NetworkType.TCP
        };
    }

    public static string? RegionCode(this RoutingPreset preset) => preset switch
    {
        RoutingPreset.BYPASS_IRAN => "ir",
        RoutingPreset.BYPASS_CHINA => "cn",
        RoutingPreset.BYPASS_RUSSIA => "ru",
        _ => null
    };

    public static string Label(this RoutingPreset preset) => preset switch
    {
        RoutingPreset.GLOBAL => "Global Proxy",
        RoutingPreset.BYPASS_IRAN => "Smart Bypass (Iran)",
        RoutingPreset.BYPASS_CHINA => "Smart Bypass (China)",
        RoutingPreset.BYPASS_RUSSIA => "Smart Bypass (Russia)",
        RoutingPreset.CUSTOM => "Custom Rules",
        _ => preset.ToString()
    };

    public static string Subtitle(this RoutingPreset preset) => preset switch
    {
        RoutingPreset.GLOBAL => "Tunnel all traffic except local LAN",
        RoutingPreset.BYPASS_IRAN => "Bypass LAN & Iranian sites/IPs directly",
        RoutingPreset.BYPASS_CHINA => "Bypass LAN & Chinese sites/IPs directly",
        RoutingPreset.BYPASS_RUSSIA => "Bypass LAN & Russian sites/IPs directly",
        RoutingPreset.CUSTOM => "Use your own domain, IP & process routing rules",
        _ => ""
    };

    public static string Label(this ThemePreference pref) => pref switch
    {
        ThemePreference.SYSTEM => "System Default",
        ThemePreference.LIGHT => "Light",
        ThemePreference.DARK => "Dark",
        ThemePreference.SHOTORI => "Shotori (Desert)",
        _ => "System Default"
    };

    public static string Label(this WindowsRunMode mode) => mode switch
    {
        WindowsRunMode.SYSTEM_PROXY => "System Proxy (Recommended)",
        WindowsRunMode.TUN => "TUN Mode (Global VPN · WinTUN)",
        WindowsRunMode.PROXY_ONLY => "Proxy Only (Local SOCKS5/HTTP)",
        _ => "System Proxy"
    };
}

[JsonConverter(typeof(JsonStringEnumConverter))]
public enum ConnectionState
{
    DISCONNECTED,
    CONNECTING,
    CONNECTED,
    DISCONNECTING
}

[JsonConverter(typeof(JsonStringEnumConverter))]
public enum ThemePreference
{
    SYSTEM,
    LIGHT,
    DARK,
    SHOTORI
}

[JsonConverter(typeof(JsonStringEnumConverter))]
public enum RoutingPreset
{
    GLOBAL,
    BYPASS_IRAN,
    BYPASS_CHINA,
    BYPASS_RUSSIA,
    CUSTOM
}

[JsonConverter(typeof(JsonStringEnumConverter))]
public enum WindowsRunMode
{
    SYSTEM_PROXY,
    TUN,
    PROXY_ONLY
}

public sealed record ProfileItem
{
    public string Id { get; init; } = Guid.NewGuid().ToString();
    public ConfigType ConfigType { get; init; } = ConfigType.VLESS;
    public string SubscriptionId { get; init; } = AppConstants.DefaultSubscriptionId;
    public long AddedTimeMs { get; init; } = DateTimeOffset.UtcNow.ToUnixTimeMilliseconds();

    public string Remarks { get; init; } = "";
    public string? Description { get; init; }
    public string Server { get; init; } = "";
    public int ServerPort { get; init; } = 443;

    public string Password { get; init; } = "";
    public string? Method { get; init; }
    public string? Flow { get; init; }
    public string? Username { get; init; }

    public string Network { get; init; } = "tcp";
    public string? HeaderType { get; init; }
    public string? Host { get; init; }
    public string? Path { get; init; }
    public string? Headers { get; init; }
    public string? Seed { get; init; }
    public int? KcpMtu { get; init; }
    public int? KcpTti { get; init; }
    public string? GrpcMode { get; init; }
    public string? ServiceName { get; init; }
    public string? Authority { get; init; }
    public string? XhttpMode { get; init; }
    public string? XhttpExtra { get; init; }
    public string? XdriveService { get; init; }
    public string? XdriveSecrets { get; init; }
    public string? XdriveExtra { get; init; }
    public string? FinalMask { get; init; }

    public string? Security { get; init; }
    public string? Sni { get; init; }
    public string? Alpn { get; init; }
    public string? FingerPrint { get; init; }
    public bool Insecure { get; init; }
    public string? EchConfigList { get; init; }
    public string? VerifyPeerCertByName { get; init; }
    public string? PinnedCA256 { get; init; }
    public string? PublicKey { get; init; }
    public string? ShortId { get; init; }
    public string? SpiderX { get; init; }
    public string? Mldsa65Verify { get; init; }

    public string? SecretKey { get; init; }
    public string? PreSharedKey { get; init; }
    public string? LocalAddress { get; init; }
    public string? Reserved { get; init; }
    public int? Mtu { get; init; }
    public string? RemoteDns { get; init; }

    public string? Obfs { get; init; }
    public string? ObfsPassword { get; init; }
    public string? MinPacketSize { get; init; }
    public string? MaxPacketSize { get; init; }
    public string? PortHopping { get; init; }
    public string? PortHoppingInterval { get; init; }
    public string? BandwidthUp { get; init; }
    public string? BandwidthDown { get; init; }

    public List<string>? ProxyChainProfileList { get; init; }
    public string? RawJson { get; init; }

    public bool IsGeckoObfs() =>
        string.Equals(Obfs, "gecko", StringComparison.OrdinalIgnoreCase) ||
        !string.IsNullOrWhiteSpace(MinPacketSize) ||
        !string.IsNullOrWhiteSpace(MaxPacketSize);

    public string DisplayTitle() =>
        string.IsNullOrWhiteSpace(Remarks) ? $"{Server}:{ServerPort}" : Remarks;

    public string TransportBadge()
    {
        var net = EnumExtensions.ParseNetworkWire(Network).Label();
        var sec = Security?.ToLowerInvariant() switch
        {
            "reality" => "REALITY",
            "tls" => "TLS",
            _ => null
        };
        var flowTag = Flow?.Contains("vision", StringComparison.OrdinalIgnoreCase) == true ? "Vision" : null;
        return string.Join(" · ", new[] { net, sec, flowTag }.Where(x => !string.IsNullOrEmpty(x)));
    }

    public ProfileItem DuplicateIdentity() => this with
    {
        Id = "",
        SubscriptionId = "",
        AddedTimeMs = 0,
        Remarks = "",
        Description = null
    };
}

public sealed record SubscriptionUsageInfo
{
    public long UploadBytes { get; init; }
    public long DownloadBytes { get; init; }
    public long TotalBytes { get; init; }
    public long ExpireUnixSeconds { get; init; }
    public string? Title { get; init; }
    public string? SupportUrl { get; init; }
    public string? WebPageUrl { get; init; }

    [JsonIgnore]
    public long UsedBytes => UploadBytes + DownloadBytes;

    [JsonIgnore]
    public double UsageFraction => TotalBytes > 0 ? Math.Clamp((double)UsedBytes / TotalBytes, 0.0, 1.0) : 0.0;
}

public sealed record SubscriptionItem
{
    public string Id { get; init; } = Guid.NewGuid().ToString();
    public string Remarks { get; init; } = "";
    public string Url { get; init; } = "";
    public bool Enabled { get; init; } = true;
    public long AddedTimeMs { get; init; } = DateTimeOffset.UtcNow.ToUnixTimeMilliseconds();
    public long LastUpdatedMs { get; init; }
    public bool AutoUpdate { get; init; }
    public string? UserAgent { get; init; }
    public SubscriptionUsageInfo? UsageInfo { get; init; }
}

public sealed record RulesetItem
{
    public string Id { get; init; } = Guid.NewGuid().ToString();
    public string Remarks { get; init; } = "";
    public string OutboundTag { get; init; } = AppConstants.TagProxy;
    public List<string> Domain { get; init; } = [];
    public List<string> Ip { get; init; } = [];
    public List<string> Process { get; init; } = [];
    public string? Port { get; init; }
    public string? Network { get; init; }
    public List<string> Protocol { get; init; } = [];
    public bool Enabled { get; init; } = true;
}

public sealed record TelemetrySnapshot
{
    public long TimestampMs { get; init; } = DateTimeOffset.UtcNow.ToUnixTimeMilliseconds();
    public long ProxyUpBps { get; init; }
    public long ProxyDownBps { get; init; }
    public long DirectUpBps { get; init; }
    public long DirectDownBps { get; init; }
    public long SessionProxyUpBytes { get; init; }
    public long SessionProxyDownBytes { get; init; }
    public long SessionDirectUpBytes { get; init; }
    public long SessionDirectDownBytes { get; init; }
    public long SessionBlockedBytes { get; init; }
    public long UptimeSeconds { get; init; }
    public string ActiveNetworkLabel { get; init; } = "";

    public long TotalDownBps => ProxyDownBps + DirectDownBps;
    public long TotalUpBps => ProxyUpBps + DirectUpBps;
    public long SessionProxyTotalBytes => SessionProxyUpBytes + SessionProxyDownBytes;
    public long SessionDirectTotalBytes => SessionDirectUpBytes + SessionDirectDownBytes;
    public long SessionTotalBytes => SessionProxyTotalBytes + SessionDirectTotalBytes + SessionBlockedBytes;
}

public sealed record ExitEndpointInfo
{
    public string IpAddress { get; init; } = "";
    public string CountryCode { get; init; } = "";
    public string CountryName { get; init; } = "";
    public string City { get; init; } = "";
    public string Isp { get; init; } = "";
    public long LatencyMs { get; init; } = -1;
    public long CheckedAtMs { get; init; } = DateTimeOffset.UtcNow.ToUnixTimeMilliseconds();

    public string LocationLabel()
    {
        var country = string.IsNullOrWhiteSpace(CountryName) ? CountryCode : CountryName;
        var parts = new[] { City, country }.Where(s => !string.IsNullOrWhiteSpace(s));
        return string.Join(", ", parts);
    }
}

public sealed record AppSettings
{
    public ThemePreference ThemePreference { get; init; } = ThemePreference.SYSTEM;
    public WindowsRunMode RunMode { get; init; } = WindowsRunMode.SYSTEM_PROXY;
    public RoutingPreset RoutingPreset { get; init; } = RoutingPreset.GLOBAL;
    public int SocksPort { get; init; } = AppConstants.DefaultSocksPort;
    public int HttpPort { get; init; } = AppConstants.DefaultHttpPort;
    public int ApiPort { get; init; } = AppConstants.DefaultApiPort;
    public int VpnMtu { get; init; } = AppConstants.DefaultVpnMtu;
    public bool AllowLan { get; init; }
    public bool Ipv6Enabled { get; init; }
    public bool PreferIpv6 { get; init; }
    public bool SniffingEnabled { get; init; } = true;
    public bool RouteOnly { get; init; }
    public bool LocalDnsEnabled { get; init; } = true;
    public bool FakeDnsEnabled { get; init; }
    public string RemoteDns { get; init; } = AppConstants.DefaultRemoteDns;
    public string DomesticDns { get; init; } = AppConstants.DefaultDomesticDns;
    public bool DnsValidateRegion { get; init; } = true;
    public string DomainStrategy { get; init; } = "IPIfNonMatch";
    public bool MuxEnabled { get; init; }
    public int MuxConcurrency { get; init; } = 8;
    public bool FragmentEnabled { get; init; }
    public string FragmentPackets { get; init; } = "tlshello";
    public string FragmentLength { get; init; } = "50-100";
    public string FragmentInterval { get; init; } = "10-20";
    public string LogLevel { get; init; } = "warning";
    public string DelayTestUrl { get; init; } = AppConstants.DefaultDelayTestUrl;
    public string IpApiUrl { get; init; } = AppConstants.DefaultIpApiUrl;
    public string? SelectedProfileId { get; init; }
    public string? CustomXrayPath { get; init; }
}

public enum SpeedTestRoute
{
    RealNet,
    IranAccess
}

public enum SpeedTestPhase
{
    Idle,
    SelectingServer,
    Ping,
    Download,
    Upload,
    Completed,
    Cancelled,
    Error
}

public sealed record SpeedTestProgress
{
    public SpeedTestPhase Phase { get; init; } = SpeedTestPhase.Idle;
    public string ServerName { get; init; } = "Cloudflare Global Edge";
    public string ServerHost { get; init; } = "speed.cloudflare.com";
    public double? PingMs { get; init; }
    public double? JitterMs { get; init; }
    public double CurrentMbps { get; init; }
    public double? DownloadMbps { get; init; }
    public double? DownloadPeakMbps { get; init; }
    public double? UploadMbps { get; init; }
    public double? UploadPeakMbps { get; init; }
    public double PhaseProgress { get; init; }
    public string? ErrorMessage { get; init; }
}
