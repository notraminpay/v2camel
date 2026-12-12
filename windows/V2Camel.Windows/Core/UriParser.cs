using System.Text.Json;
using System.Text.Json.Nodes;
using System.Text.RegularExpressions;
using V2Camel.Windows.Models;

namespace V2Camel.Windows.Core;

public sealed record BatchImportResult(List<ProfileItem> Profiles, List<string> SubscriptionUrls);

public static partial class ConfigUriParser
{
    public static BatchImportResult ParseBatch(string? rawInput, string subscriptionId = AppConstants.DefaultSubscriptionId)
    {
        var text = rawInput?.Trim() ?? "";
        if (text.Length == 0) return new BatchImportResult([], []);

        if (text.Contains("[Interface]", StringComparison.OrdinalIgnoreCase) &&
            text.Contains("[Peer]", StringComparison.OrdinalIgnoreCase))
        {
            var wg = ParseWireguardConf(text);
            return wg is not null
                ? new BatchImportResult([wg with { SubscriptionId = subscriptionId }], [])
                : new BatchImportResult([], []);
        }

        var decoded = FormatUtil.DecodeBase64(text);
        var candidates = decoded.Contains("://", StringComparison.Ordinal) ? decoded : text;

        var profiles = new List<ProfileItem>();
        var subUrls = new List<string>();
        var seen = new HashSet<string>(StringComparer.Ordinal);

        foreach (var rawLine in candidates.Split(['\r', '\n'], StringSplitOptions.RemoveEmptyEntries))
        {
            var line = rawLine.Trim();
            if (line.Length == 0 || !seen.Add(line)) continue;

            if (line.StartsWith("https://", StringComparison.OrdinalIgnoreCase))
            {
                subUrls.Add(line);
            }
            else if (line.StartsWith("http://", StringComparison.OrdinalIgnoreCase) && !line.Contains('@'))
            {
                subUrls.Add(line);
            }
            else
            {
                var p = ParseSingle(line);
                if (p is not null)
                    profiles.Add(p with { SubscriptionId = subscriptionId });
            }
        }

        if (profiles.Count == 0 && text.StartsWith('{') && text.EndsWith('}'))
        {
            var custom = ParseCustomJson(text);
            if (custom is not null)
                profiles.Add(custom with { SubscriptionId = subscriptionId });
        }

        return new BatchImportResult(profiles, subUrls);
    }

    public static ProfileItem? ParseSingle(string rawLine)
    {
        var line = rawLine.Trim();
        if (line.Length == 0) return null;
        try
        {
            if (line.StartsWith(AppConstants.SchemeVless, StringComparison.OrdinalIgnoreCase)) return ParseVless(line);
            if (line.StartsWith(AppConstants.SchemeVmess, StringComparison.OrdinalIgnoreCase)) return ParseVmess(line);
            if (line.StartsWith(AppConstants.SchemeTrojan, StringComparison.OrdinalIgnoreCase)) return ParseTrojan(line);
            if (line.StartsWith(AppConstants.SchemeSs, StringComparison.OrdinalIgnoreCase)) return ParseShadowsocks(line);
            if (line.StartsWith(AppConstants.SchemeHysteria2, StringComparison.OrdinalIgnoreCase) ||
                line.StartsWith(AppConstants.SchemeHy2, StringComparison.OrdinalIgnoreCase)) return ParseHysteria2(line);
            if (line.StartsWith(AppConstants.SchemeWireguard, StringComparison.OrdinalIgnoreCase)) return ParseWireguardUri(line);
            if (line.StartsWith(AppConstants.SchemeMasque, StringComparison.OrdinalIgnoreCase)) return ParseMasque(line);
            if (line.StartsWith(AppConstants.SchemeSocks, StringComparison.OrdinalIgnoreCase) ||
                line.StartsWith(AppConstants.SchemeSocks4, StringComparison.OrdinalIgnoreCase) ||
                line.StartsWith(AppConstants.SchemeSocks5, StringComparison.OrdinalIgnoreCase)) return ParseSimpleAuthProxy(line, ConfigType.SOCKS);
            if (line.StartsWith(AppConstants.SchemeHttp, StringComparison.OrdinalIgnoreCase)) return ParseSimpleAuthProxy(line, ConfigType.HTTP);
            if (line.StartsWith('{') && line.EndsWith('}')) return ParseCustomJson(line);
        }
        catch
        {
            // Malformed URI ignored safely
        }
        return null;
    }

    public static string ToUri(ProfileItem profile) => profile.ConfigType switch
    {
        ConfigType.VLESS => ToVlessUri(profile),
        ConfigType.VMESS => ToVmessUri(profile),
        ConfigType.TROJAN => ToTrojanUri(profile),
        ConfigType.SHADOWSOCKS => ToShadowsocksUri(profile),
        ConfigType.HYSTERIA2 => ToHysteria2Uri(profile),
        ConfigType.WIREGUARD => ToWireguardUri(profile),
        ConfigType.MASQUE => ToMasqueUri(profile),
        ConfigType.SOCKS => ToSocksUri(profile),
        ConfigType.HTTP => ToHttpUri(profile),
        ConfigType.CUSTOM or ConfigType.CUSTOM_OUTBOUND => profile.RawJson ?? "",
        _ => ""
    };

    private static ProfileItem? ParseVless(string str)
    {
        var uri = new Uri(FormatUtil.FixIllegalUrl(str));
        var host = uri.Host.Trim('[', ']');
        if (string.IsNullOrEmpty(host)) return null;
        var port = uri.Port > 0 ? uri.Port : 443;
        var q = ParseQueryParams(uri.Query);
        var frag = FormatUtil.DecodeUriComponent(uri.Fragment.TrimStart('#'));
        var p = new ProfileItem
        {
            ConfigType = ConfigType.VLESS,
            Remarks = string.IsNullOrWhiteSpace(frag) ? $"{host}:{port}" : frag,
            Server = host,
            ServerPort = port,
            Password = FormatUtil.DecodeUriComponent(uri.UserInfo),
            Method = GetNonBlank(q, "encryption") ?? "none"
        };
        return ApplyCommonQueryParams(p, q);
    }

    private static string ToVlessUri(ProfileItem p)
    {
        var q = BuildCommonQueryMap(p);
        q["encryption"] = string.IsNullOrWhiteSpace(p.Method) ? "none" : p.Method;
        return BuildUri(AppConstants.SchemeVless, p.Password, p.Server, p.ServerPort, q, p.Remarks);
    }

    private static ProfileItem? ParseVmess(string str)
    {
        if (str.Contains('?') && str.Contains('&'))
        {
            var uri = new Uri(FormatUtil.FixIllegalUrl(str));
            var host = uri.Host.Trim('[', ']');
            if (string.IsNullOrEmpty(host)) return null;
            var port = uri.Port > 0 ? uri.Port : 443;
            var q = ParseQueryParams(uri.Query);
            var frag = FormatUtil.DecodeUriComponent(uri.Fragment.TrimStart('#'));
            var p = new ProfileItem
            {
                ConfigType = ConfigType.VMESS,
                Remarks = string.IsNullOrWhiteSpace(frag) ? $"{host}:{port}" : frag,
                Server = host,
                ServerPort = port,
                Password = FormatUtil.DecodeUriComponent(uri.UserInfo),
                Method = AppConstants.DefaultSecurity
            };
            return ApplyCommonQueryParams(p, q);
        }

        var payload = FormatUtil.DecodeBase64(str[(str.IndexOf("://", StringComparison.Ordinal) + 3)..]);
        if (string.IsNullOrWhiteSpace(payload)) return null;
        var obj = JsonNode.Parse(payload)?.AsObject();
        if (obj is null) return null;

        var add = GetJsonStr(obj, "add");
        var id = GetJsonStr(obj, "id");
        var portStr = GetJsonStr(obj, "port");
        if (string.IsNullOrWhiteSpace(add) || string.IsNullOrWhiteSpace(id) || !int.TryParse(portStr, out var vmessPort))
            return null;

        var net = EnumExtensions.ParseNetworkWire(GetJsonStr(obj, "net")).WireValue();
        var type = GetJsonStr(obj, "type");
        var hostVal = GetJsonStr(obj, "host");
        var pathVal = GetJsonStr(obj, "path");
        var tlsRaw = GetJsonStr(obj, "tls");
        var tls = tlsRaw is "tls" or "reality" ? tlsRaw : null;

        return new ProfileItem
        {
            ConfigType = ConfigType.VMESS,
            Remarks = string.IsNullOrWhiteSpace(GetJsonStr(obj, "ps")) ? $"{add}:{vmessPort}" : GetJsonStr(obj, "ps")!,
            Server = add,
            ServerPort = vmessPort,
            Password = id,
            Method = string.IsNullOrWhiteSpace(GetJsonStr(obj, "scy")) ? AppConstants.DefaultSecurity : GetJsonStr(obj, "scy"),
            Network = net,
            HeaderType = type,
            Host = net == "grpc" ? null : hostVal,
            Path = net is "grpc" or "kcp" ? null : pathVal,
            Seed = net == "kcp" ? pathVal : null,
            GrpcMode = net == "grpc" ? type : null,
            ServiceName = net == "grpc" ? pathVal : null,
            Authority = net == "grpc" ? hostVal : null,
            Security = tls,
            Sni = NullIfBlank(GetJsonStr(obj, "sni")),
            FingerPrint = NullIfBlank(GetJsonStr(obj, "fp")),
            Alpn = NullIfBlank(GetJsonStr(obj, "alpn")),
            Insecure = GetJsonStr(obj, "insecure") == "1",
            VerifyPeerCertByName = NullIfBlank(GetJsonStr(obj, "vcn")),
            PinnedCA256 = NullIfBlank(GetJsonStr(obj, "pcs"))
        };
    }

    private static string ToVmessUri(ProfileItem p)
    {
        var net = EnumExtensions.ParseNetworkWire(p.Network);
        var pathVal = net switch
        {
            NetworkType.KCP => p.Seed ?? "",
            NetworkType.GRPC => p.ServiceName ?? "",
            _ => p.Path ?? ""
        };
        var hostVal = net == NetworkType.GRPC ? (p.Authority ?? "") : (p.Host ?? "");
        var typeVal = net == NetworkType.GRPC ? (p.GrpcMode ?? "") : (p.HeaderType ?? "");
        var obj = new JsonObject
        {
            ["v"] = "2",
            ["ps"] = p.Remarks,
            ["add"] = p.Server,
            ["port"] = p.ServerPort.ToString(),
            ["id"] = p.Password,
            ["aid"] = "0",
            ["scy"] = p.Method ?? AppConstants.DefaultSecurity,
            ["net"] = net.WireValue(),
            ["type"] = typeVal,
            ["host"] = hostVal,
            ["path"] = pathVal,
            ["tls"] = p.Security ?? "",
            ["sni"] = p.Sni ?? "",
            ["alpn"] = p.Alpn ?? "",
            ["fp"] = p.FingerPrint ?? "",
            ["insecure"] = p.Insecure ? "1" : "0"
        };
        return AppConstants.SchemeVmess + FormatUtil.EncodeBase64(obj.ToJsonString());
    }

    private static ProfileItem? ParseTrojan(string str)
    {
        var uri = new Uri(FormatUtil.FixIllegalUrl(str));
        var host = uri.Host.Trim('[', ']');
        if (string.IsNullOrEmpty(host)) return null;
        var port = uri.Port > 0 ? uri.Port : 443;
        var q = ParseQueryParams(uri.Query);
        var frag = FormatUtil.DecodeUriComponent(uri.Fragment.TrimStart('#'));
        var p = new ProfileItem
        {
            ConfigType = ConfigType.TROJAN,
            Remarks = string.IsNullOrWhiteSpace(frag) ? $"{host}:{port}" : frag,
            Server = host,
            ServerPort = port,
            Password = FormatUtil.DecodeUriComponent(uri.UserInfo),
            Security = "tls"
        };
        if (q.Count == 0) return p;
        var merged = ApplyCommonQueryParams(p, q);
        return string.IsNullOrWhiteSpace(GetNonBlank(q, "security")) ? merged with { Security = "tls" } : merged;
    }

    private static string ToTrojanUri(ProfileItem p) =>
        BuildUri(AppConstants.SchemeTrojan, p.Password, p.Server, p.ServerPort, BuildCommonQueryMap(p), p.Remarks);

    [GeneratedRegex(@"^(.+?):(.*)@(.+?):(\d+)/?$")]
    private static partial Regex LegacySsRegex();

    private static ProfileItem? ParseShadowsocks(string str)
    {
        try
        {
            var uri = new Uri(FormatUtil.FixIllegalUrl(str));
            var host = uri.Host.Trim('[', ']');
            if (!string.IsNullOrEmpty(host) && uri.Port > 0 && !string.IsNullOrWhiteSpace(uri.UserInfo))
            {
                var userDecoded = uri.UserInfo.Contains(':')
                    ? FormatUtil.DecodeUriComponent(uri.UserInfo)
                    : FormatUtil.DecodeBase64(uri.UserInfo);
                var parts = userDecoded.Split(':', 2);
                if (parts.Length == 2)
                {
                    var q = ParseQueryParams(uri.Query);
                    string? headerType = null, obfsHost = null, obfsPath = null;
                    if (q.TryGetValue("plugin", out var plugin) && plugin.Contains("obfs=http", StringComparison.OrdinalIgnoreCase))
                    {
                        var kv = plugin.Split(';')
                            .Select(s => s.Split('=', 2))
                            .Where(a => a.Length == 2)
                            .ToDictionary(a => a[0], a => a[1], StringComparer.OrdinalIgnoreCase);
                        headerType = "http";
                        kv.TryGetValue("obfs-host", out obfsHost);
                        kv.TryGetValue("path", out obfsPath);
                    }
                    var frag = FormatUtil.DecodeUriComponent(uri.Fragment.TrimStart('#'));
                    return new ProfileItem
                    {
                        ConfigType = ConfigType.SHADOWSOCKS,
                        Remarks = string.IsNullOrWhiteSpace(frag) ? $"{host}:{uri.Port}" : frag,
                        Server = host,
                        ServerPort = uri.Port,
                        Method = parts[0],
                        Password = parts[1],
                        Network = "tcp",
                        HeaderType = headerType,
                        Host = obfsHost,
                        Path = obfsPath
                    };
                }
            }
        }
        catch { }

        var body = str[(str.IndexOf("://", StringComparison.Ordinal) + 3)..];
        var remark = "";
        var hashIdx = body.IndexOf('#');
        if (hashIdx >= 0)
        {
            remark = FormatUtil.DecodeUriComponent(body[(hashIdx + 1)..]);
            body = body[..hashIdx];
        }
        var decoded = FormatUtil.DecodeBase64(body);
        var m = LegacySsRegex().Match(decoded);
        if (!m.Success || !int.TryParse(m.Groups[4].Value, out var port)) return null;
        var h = m.Groups[3].Value.Trim('[', ']');
        return new ProfileItem
        {
            ConfigType = ConfigType.SHADOWSOCKS,
            Remarks = string.IsNullOrWhiteSpace(remark) ? $"{h}:{port}" : remark,
            Server = h,
            ServerPort = port,
            Method = m.Groups[1].Value.ToLowerInvariant(),
            Password = m.Groups[2].Value
        };
    }

    private static string ToShadowsocksUri(ProfileItem p)
    {
        var creds = FormatUtil.EncodeBase64($"{p.Method ?? ""}:{p.Password}", urlSafeNoPad: true);
        return BuildUri(AppConstants.SchemeSs, creds, p.Server, p.ServerPort, [], p.Remarks, encodeUser: false);
    }

    private static ProfileItem? ParseHysteria2(string str)
    {
        var uri = new Uri(FormatUtil.FixIllegalUrl(str));
        var host = uri.Host.Trim('[', ']');
        if (string.IsNullOrEmpty(host)) return null;
        var port = uri.Port > 0 ? uri.Port : 443;
        var q = ParseQueryParams(uri.Query);
        var obfs = GetNonBlank(q, "obfs");
        if (string.Equals(obfs, "none", StringComparison.OrdinalIgnoreCase)) obfs = null;
        var minPkt = GetNonBlank(q, "minPacketSize");
        var maxPkt = GetNonBlank(q, "maxPacketSize");
        var isGecko = string.Equals(obfs, "gecko", StringComparison.OrdinalIgnoreCase) || minPkt is not null || maxPkt is not null;
        var frag = FormatUtil.DecodeUriComponent(uri.Fragment.TrimStart('#'));

        var p = new ProfileItem
        {
            ConfigType = ConfigType.HYSTERIA2,
            Remarks = string.IsNullOrWhiteSpace(frag) ? $"{host}:{port}" : frag,
            Server = host,
            ServerPort = port,
            Password = FormatUtil.DecodeUriComponent(uri.UserInfo),
            Network = "hysteria",
            Security = GetNonBlank(q, "security") ?? "tls",
            Obfs = obfs,
            ObfsPassword = GetNonBlank(q, "obfs-password"),
            MinPacketSize = isGecko ? (minPkt ?? "512") : null,
            MaxPacketSize = isGecko ? (maxPkt ?? "1200") : null,
            PortHopping = GetNonBlank(q, "mport"),
            PinnedCA256 = GetNonBlank(q, "pinSHA256") ?? GetNonBlank(q, "pcs")
        };
        return ApplyCommonQueryParams(p, q) with
        {
            Network = "hysteria",
            Security = GetNonBlank(q, "security") ?? "tls",
            PinnedCA256 = GetNonBlank(q, "pinSHA256") ?? GetNonBlank(q, "pcs")
        };
    }

    private static string ToHysteria2Uri(ProfileItem p)
    {
        var q = new Dictionary<string, string>();
        if (!string.IsNullOrWhiteSpace(p.Sni)) q["sni"] = p.Sni;
        q["insecure"] = p.Insecure ? "1" : "0";
        if (!string.IsNullOrWhiteSpace(p.ObfsPassword) && !string.Equals(p.Obfs, "none", StringComparison.OrdinalIgnoreCase))
        {
            q["obfs"] = p.IsGeckoObfs() ? "gecko" : "salamander";
            q["obfs-password"] = p.ObfsPassword;
            if (p.IsGeckoObfs())
            {
                if (!string.IsNullOrWhiteSpace(p.MinPacketSize)) q["minPacketSize"] = p.MinPacketSize;
                if (!string.IsNullOrWhiteSpace(p.MaxPacketSize)) q["maxPacketSize"] = p.MaxPacketSize;
            }
        }
        if (!string.IsNullOrWhiteSpace(p.PortHopping)) q["mport"] = p.PortHopping;
        if (!string.IsNullOrWhiteSpace(p.PinnedCA256)) q["pinSHA256"] = p.PinnedCA256;
        return BuildUri(AppConstants.SchemeHysteria2, p.Password, p.Server, p.ServerPort, q, p.Remarks);
    }

    private static ProfileItem? ParseWireguardUri(string str)
    {
        var uri = new Uri(FormatUtil.FixIllegalUrl(str));
        var host = uri.Host.Trim('[', ']');
        if (string.IsNullOrEmpty(host)) return null;
        var port = uri.Port > 0 ? uri.Port : 51820;
        var q = ParseQueryParams(uri.Query);
        var frag = FormatUtil.DecodeUriComponent(uri.Fragment.TrimStart('#'));
        return new ProfileItem
        {
            ConfigType = ConfigType.WIREGUARD,
            Remarks = string.IsNullOrWhiteSpace(frag) ? $"{host}:{port}" : frag,
            Server = host,
            ServerPort = port,
            SecretKey = FormatUtil.DecodeUriComponent(uri.UserInfo),
            PublicKey = GetNonBlank(q, "publickey"),
            PreSharedKey = GetNonBlank(q, "presharedkey"),
            LocalAddress = GetNonBlank(q, "address"),
            Mtu = int.TryParse(GetNonBlank(q, "mtu"), out var mtu) ? mtu : AppConstants.DefaultWireguardMtu,
            RemoteDns = GetNonBlank(q, "dns"),
            Reserved = GetNonBlank(q, "reserved") ?? "0,0,0",
            FinalMask = GetNonBlank(q, "fm") ?? GetNonBlank(q, "finalmask") ?? GetNonBlank(q, "finalMask")
        };
    }

    public static ProfileItem? ParseWireguardConf(string conf)
    {
        var iface = new Dictionary<string, string>(StringComparer.OrdinalIgnoreCase);
        var peer = new Dictionary<string, string>(StringComparer.OrdinalIgnoreCase);
        var section = "";
        foreach (var raw in conf.Split(['\r', '\n']))
        {
            var line = raw.Trim();
            if (line.Length == 0 || line.StartsWith('#')) continue;
            if (line.Equals("[Interface]", StringComparison.OrdinalIgnoreCase)) section = "I";
            else if (line.Equals("[Peer]", StringComparison.OrdinalIgnoreCase)) section = "P";
            else
            {
                var kv = line.Split('=', 2);
                if (kv.Length == 2)
                {
                    if (section == "I") iface[kv[0].Trim()] = kv[1].Trim();
                    else if (section == "P") peer[kv[0].Trim()] = kv[1].Trim();
                }
            }
        }
        if (!peer.TryGetValue("Endpoint", out var endpoint) || string.IsNullOrWhiteSpace(endpoint)) return null;
        string host, portStr;
        if (endpoint.StartsWith('['))
        {
            var close = endpoint.IndexOf(']');
            host = endpoint[1..close];
            portStr = endpoint[(close + 1)..].TrimStart(':');
        }
        else
        {
            var colon = endpoint.LastIndexOf(':');
            host = colon > 0 ? endpoint[..colon] : endpoint;
            portStr = colon > 0 ? endpoint[(colon + 1)..] : "51820";
        }
        return new ProfileItem
        {
            ConfigType = ConfigType.WIREGUARD,
            Remarks = $"WireGuard {host}",
            Server = host,
            ServerPort = int.TryParse(portStr, out var port) ? port : 51820,
            SecretKey = iface.GetValueOrDefault("PrivateKey"),
            PublicKey = peer.GetValueOrDefault("PublicKey"),
            PreSharedKey = peer.GetValueOrDefault("PresharedKey"),
            LocalAddress = iface.GetValueOrDefault("Address"),
            Mtu = int.TryParse(iface.GetValueOrDefault("MTU"), out var mtu) ? mtu : AppConstants.DefaultWireguardMtu,
            RemoteDns = iface.GetValueOrDefault("DNS"),
            Reserved = peer.GetValueOrDefault("Reserved") ?? "0,0,0",
            FinalMask = peer.GetValueOrDefault("FinalMask") ?? peer.GetValueOrDefault("fm") ?? iface.GetValueOrDefault("FinalMask")
        };
    }

    private static string ToWireguardUri(ProfileItem p)
    {
        var q = new Dictionary<string, string>();
        if (!string.IsNullOrWhiteSpace(p.PublicKey)) q["publickey"] = p.PublicKey;
        if (!string.IsNullOrWhiteSpace(p.LocalAddress)) q["address"] = p.LocalAddress.Replace(" ", "");
        if (p.Mtu.HasValue) q["mtu"] = p.Mtu.Value.ToString();
        if (!string.IsNullOrWhiteSpace(p.PreSharedKey)) q["presharedkey"] = p.PreSharedKey;
        if (!string.IsNullOrWhiteSpace(p.RemoteDns)) q["dns"] = p.RemoteDns.Replace(" ", "");
        if (!string.IsNullOrWhiteSpace(p.Reserved)) q["reserved"] = p.Reserved.Replace(" ", "");
        if (!string.IsNullOrWhiteSpace(p.FinalMask)) q["fm"] = p.FinalMask;
        return BuildUri(AppConstants.SchemeWireguard, p.SecretKey ?? "", p.Server, p.ServerPort, q, p.Remarks);
    }

    private static ProfileItem? ParseMasque(string str)
    {
        var uri = new Uri(FormatUtil.FixIllegalUrl(str));
        var host = uri.Host.Trim('[', ']');
        if (string.IsNullOrEmpty(host)) return null;
        var port = uri.Port > 0 ? uri.Port : 443;
        var q = ParseQueryParams(uri.Query);
        var alpn = GetNonBlank(q, "alpn") ?? "h3";
        if (alpn is not ("h2" or "h3")) return null;
        var frag = FormatUtil.DecodeUriComponent(uri.Fragment.TrimStart('#'));
        return new ProfileItem
        {
            ConfigType = ConfigType.MASQUE,
            Remarks = string.IsNullOrWhiteSpace(frag) ? $"{host}:{port}" : frag,
            Server = host,
            ServerPort = port,
            SecretKey = FormatUtil.DecodeUriComponent(uri.UserInfo),
            PublicKey = GetNonBlank(q, "publickey"),
            Network = "masque",
            Security = "tls",
            Alpn = alpn,
            Sni = GetNonBlank(q, "sni"),
            Host = GetNonBlank(q, "host"),
            Path = GetNonBlank(q, "path"),
            Headers = GetNonBlank(q, "headers"),
            LocalAddress = GetNonBlank(q, "address"),
            RemoteDns = GetNonBlank(q, "dns")
        };
    }

    private static string ToMasqueUri(ProfileItem p)
    {
        var q = new Dictionary<string, string> { ["alpn"] = string.IsNullOrWhiteSpace(p.Alpn) ? "h3" : p.Alpn };
        if (!string.IsNullOrWhiteSpace(p.Sni)) q["sni"] = p.Sni;
        if (!string.IsNullOrWhiteSpace(p.Host)) q["host"] = p.Host;
        if (!string.IsNullOrWhiteSpace(p.Path)) q["path"] = p.Path;
        if (!string.IsNullOrWhiteSpace(p.PublicKey)) q["publickey"] = p.PublicKey;
        if (!string.IsNullOrWhiteSpace(p.LocalAddress)) q["address"] = p.LocalAddress;
        if (!string.IsNullOrWhiteSpace(p.RemoteDns)) q["dns"] = p.RemoteDns;
        if (!string.IsNullOrWhiteSpace(p.Headers)) q["headers"] = p.Headers;
        return BuildUri(AppConstants.SchemeMasque, p.SecretKey ?? "", p.Server, p.ServerPort, q, p.Remarks);
    }

    private static ProfileItem? ParseSimpleAuthProxy(string str, ConfigType type)
    {
        var uri = new Uri(FormatUtil.FixIllegalUrl(str));
        var host = uri.Host.Trim('[', ']');
        if (string.IsNullOrEmpty(host) || uri.Port <= 0) return null;
        string? user = null;
        string pass = "";
        if (!string.IsNullOrWhiteSpace(uri.UserInfo))
        {
            var decoded = uri.UserInfo.Contains(':')
                ? FormatUtil.DecodeUriComponent(uri.UserInfo)
                : FormatUtil.DecodeBase64(uri.UserInfo);
            var parts = decoded.Split(':', 2);
            if (parts.Length == 2)
            {
                user = parts[0];
                pass = parts[1];
            }
        }
        var frag = FormatUtil.DecodeUriComponent(uri.Fragment.TrimStart('#'));
        return new ProfileItem
        {
            ConfigType = type,
            Remarks = string.IsNullOrWhiteSpace(frag) ? $"{host}:{uri.Port}" : frag,
            Server = host,
            ServerPort = uri.Port,
            Username = user,
            Password = pass
        };
    }

    private static string ToSocksUri(ProfileItem p)
    {
        var creds = !string.IsNullOrWhiteSpace(p.Username)
            ? FormatUtil.EncodeBase64($"{p.Username}:{p.Password}", urlSafeNoPad: true)
            : "";
        return BuildUri(AppConstants.SchemeSocks, creds, p.Server, p.ServerPort, [], p.Remarks, encodeUser: false);
    }

    private static string ToHttpUri(ProfileItem p)
    {
        var creds = !string.IsNullOrWhiteSpace(p.Username) ? $"{p.Username}:{p.Password}" : "";
        return BuildUri(AppConstants.SchemeHttp, creds, p.Server, p.ServerPort, [], p.Remarks, encodeUser: false);
    }

    private static ProfileItem? ParseCustomJson(string raw)
    {
        try
        {
            var obj = JsonNode.Parse(raw)?.AsObject();
            if (obj is null || !obj.ContainsKey("outbounds")) return null;
            var remarks = GetJsonStr(obj, "remarks");
            return new ProfileItem
            {
                ConfigType = ConfigType.CUSTOM,
                Remarks = string.IsNullOrWhiteSpace(remarks) ? "Custom Config" : remarks,
                Server = "custom",
                ServerPort = 0,
                RawJson = raw
            };
        }
        catch
        {
            return null;
        }
    }

    public static Dictionary<string, string> ParseQueryParams(string? rawQuery)
    {
        var result = new Dictionary<string, string>(StringComparer.OrdinalIgnoreCase);
        if (string.IsNullOrWhiteSpace(rawQuery)) return result;
        var q = rawQuery.TrimStart('?');
        foreach (var pair in q.Split('&', StringSplitOptions.RemoveEmptyEntries))
        {
            var idx = pair.IndexOf('=');
            if (idx <= 0) continue;
            result[pair[..idx]] = FormatUtil.DecodeUriComponent(pair[(idx + 1)..]);
        }
        return result;
    }

    private static ProfileItem ApplyCommonQueryParams(ProfileItem baseItem, Dictionary<string, string> q)
    {
        var secRaw = GetNonBlank(q, "security")?.ToLowerInvariant();
        var sec = secRaw is "tls" or "reality" ? secRaw : null;
        var insecure = new[] { "insecure", "allowInsecure", "allow_insecure" }
            .Any(k => q.TryGetValue(k, out var v) && (v == "1" || v.Equals("true", StringComparison.OrdinalIgnoreCase)));
        var net = EnumExtensions.ParseNetworkWire(GetNonBlank(q, "type")).WireValue();

        return baseItem with
        {
            Network = net,
            HeaderType = GetNonBlank(q, "headerType"),
            Host = GetNonBlank(q, "host"),
            Path = GetNonBlank(q, "path"),
            Seed = GetNonBlank(q, "seed"),
            KcpMtu = int.TryParse(GetNonBlank(q, "mtu"), out var mtu) ? mtu : null,
            KcpTti = int.TryParse(GetNonBlank(q, "tti"), out var tti) ? tti : null,
            GrpcMode = GetNonBlank(q, "mode"),
            ServiceName = GetNonBlank(q, "serviceName"),
            Authority = GetNonBlank(q, "authority"),
            XhttpMode = GetNonBlank(q, "mode"),
            XhttpExtra = GetNonBlank(q, "extra"),
            FinalMask = GetNonBlank(q, "fm"),
            Security = sec,
            Insecure = insecure,
            Sni = GetNonBlank(q, "sni"),
            FingerPrint = GetNonBlank(q, "fp"),
            Alpn = GetNonBlank(q, "alpn"),
            EchConfigList = GetNonBlank(q, "ech"),
            VerifyPeerCertByName = GetNonBlank(q, "vcn"),
            PinnedCA256 = GetNonBlank(q, "pcs") ?? baseItem.PinnedCA256,
            PublicKey = GetNonBlank(q, "pbk") ?? baseItem.PublicKey,
            ShortId = GetNonBlank(q, "sid"),
            SpiderX = GetNonBlank(q, "spx"),
            Mldsa65Verify = GetNonBlank(q, "pqv"),
            Flow = GetNonBlank(q, "flow")
        };
    }

    private static Dictionary<string, string> BuildCommonQueryMap(ProfileItem p)
    {
        var net = EnumExtensions.ParseNetworkWire(p.Network);
        var q = new Dictionary<string, string>
        {
            ["type"] = net.WireValue(),
            ["security"] = string.IsNullOrWhiteSpace(p.Security) ? "none" : p.Security
        };
        AddIfNonBlank(q, "sni", p.Sni);
        AddIfNonBlank(q, "alpn", p.Alpn);
        AddIfNonBlank(q, "fp", p.FingerPrint);
        AddIfNonBlank(q, "ech", p.EchConfigList);
        AddIfNonBlank(q, "vcn", p.VerifyPeerCertByName);
        AddIfNonBlank(q, "pcs", p.PinnedCA256);
        AddIfNonBlank(q, "pbk", p.PublicKey);
        AddIfNonBlank(q, "sid", p.ShortId);
        AddIfNonBlank(q, "spx", p.SpiderX);
        AddIfNonBlank(q, "pqv", p.Mldsa65Verify);
        AddIfNonBlank(q, "flow", p.Flow);
        AddIfNonBlank(q, "fm", p.FinalMask);
        if (p.Security == "tls") q["insecure"] = p.Insecure ? "1" : "0";

        switch (net)
        {
            case NetworkType.TCP:
                if (!string.IsNullOrWhiteSpace(p.HeaderType) && p.HeaderType != "none") q["headerType"] = p.HeaderType;
                AddIfNonBlank(q, "host", p.Host);
                AddIfNonBlank(q, "path", p.Path);
                break;
            case NetworkType.WS or NetworkType.HTTP_UPGRADE:
                AddIfNonBlank(q, "host", p.Host);
                AddIfNonBlank(q, "path", p.Path);
                break;
            case NetworkType.XHTTP:
                AddIfNonBlank(q, "host", p.Host);
                AddIfNonBlank(q, "path", p.Path);
                AddIfNonBlank(q, "mode", p.XhttpMode);
                AddIfNonBlank(q, "extra", p.XhttpExtra);
                break;
            case NetworkType.GRPC:
                AddIfNonBlank(q, "serviceName", p.ServiceName);
                AddIfNonBlank(q, "authority", p.Authority);
                AddIfNonBlank(q, "mode", p.GrpcMode);
                break;
            case NetworkType.KCP:
                if (!string.IsNullOrWhiteSpace(p.HeaderType) && p.HeaderType != "none") q["headerType"] = p.HeaderType;
                AddIfNonBlank(q, "seed", p.Seed);
                if (p.KcpMtu.HasValue) q["mtu"] = p.KcpMtu.Value.ToString();
                if (p.KcpTti.HasValue) q["tti"] = p.KcpTti.Value.ToString();
                break;
        }
        return q;
    }

    private static string BuildUri(
        string scheme, string userInfo, string host, int port,
        Dictionary<string, string> query, string remarks, bool encodeUser = true)
    {
        var userPart = string.IsNullOrEmpty(userInfo)
            ? ""
            : (encodeUser ? FormatUtil.EncodeUriComponent(userInfo) : userInfo) + "@";
        var queryStr = query.Count > 0
            ? "?" + string.Join("&", query.Select(kv => $"{kv.Key}={FormatUtil.EncodeUriComponent(kv.Value)}"))
            : "";
        var frag = !string.IsNullOrWhiteSpace(remarks) ? $"#{FormatUtil.EncodeUriComponent(remarks)}" : "";
        return $"{scheme}{userPart}{FormatUtil.FormatHostForUri(host)}:{port}{queryStr}{frag}";
    }

    private static string? GetNonBlank(Dictionary<string, string> q, string key) =>
        q.TryGetValue(key, out var v) && !string.IsNullOrWhiteSpace(v) ? v : null;

    private static void AddIfNonBlank(Dictionary<string, string> q, string key, string? value)
    {
        if (!string.IsNullOrWhiteSpace(value)) q[key] = value;
    }

    private static string? GetJsonStr(JsonObject obj, string key)
    {
        if (!obj.TryGetPropertyValue(key, out var node) || node is null) return null;
        return node.GetValueKind() switch
        {
            JsonValueKind.String => node.GetValue<string>(),
            JsonValueKind.Number => node.ToJsonString(),
            _ => null
        };
    }

    private static string? NullIfBlank(string? s) => string.IsNullOrWhiteSpace(s) ? null : s;
}
