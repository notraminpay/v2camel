using System.Text.Json;
using System.Text.Json.Nodes;
using V2Camel.Windows.Models;

namespace V2Camel.Windows.Core;

public static class XrayConfigBuilder
{
    private static readonly JsonSerializerOptions PrettyOptions = new() { WriteIndented = true };

    public static string BuildRuntimeConfig(
        ProfileItem profile,
        AppSettings settings,
        IReadOnlyList<RulesetItem> routingRules,
        IReadOnlyList<ProfileItem> allProfiles)
    {
        if (profile.ConfigType == ConfigType.CUSTOM)
            return PostProcessCustomConfig(profile.RawJson ?? "", settings);

        bool needTun = settings.RunMode == WindowsRunMode.TUN;
        var root = new JsonObject
        {
            ["stats"] = new JsonObject(),
            ["api"] = new JsonObject
            {
                ["tag"] = AppConstants.TagApi,
                ["services"] = new JsonArray("StatsService")
            },
            ["log"] = new JsonObject
            {
                ["loglevel"] = settings.LogLevel
            },
            ["policy"] = new JsonObject
            {
                ["levels"] = new JsonObject
                {
                    [AppConstants.DefaultLevel.ToString()] = new JsonObject
                    {
                        ["handshake"] = 4,
                        ["connIdle"] = 300,
                        ["uplinkOnly"] = 1,
                        ["downlinkOnly"] = 1
                    }
                },
                ["system"] = new JsonObject
                {
                    ["statsOutboundUplink"] = true,
                    ["statsOutboundDownlink"] = true
                }
            },
            ["inbounds"] = BuildInbounds(settings, needTun),
            ["outbounds"] = BuildOutbounds(profile, settings, allProfiles),
            ["dns"] = BuildDns(settings, routingRules),
            ["routing"] = BuildRouting(settings, routingRules, needTun)
        };

        if (settings.LocalDnsEnabled && settings.FakeDnsEnabled)
        {
            root["fakedns"] = new JsonArray
            {
                new JsonObject
                {
                    ["ipPool"] = "198.18.0.0/15",
                    ["poolSize"] = 65535
                }
            };
        }

        return root.ToJsonString(PrettyOptions);
    }

    private static string PostProcessCustomConfig(string raw, AppSettings settings)
    {
        try
        {
            var obj = JsonNode.Parse(raw)?.AsObject();
            if (obj is null) return raw;
            obj["stats"] ??= new JsonObject();
            return obj.ToJsonString(PrettyOptions);
        }
        catch
        {
            return raw;
        }
    }

    private static JsonArray BuildInbounds(AppSettings settings, bool needTun)
    {
        var listen = settings.AllowLan ? "0.0.0.0" : AppConstants.Loopback;
        var arr = new JsonArray
        {
            new JsonObject
            {
                ["tag"] = "socks",
                ["port"] = settings.SocksPort,
                ["listen"] = listen,
                ["protocol"] = "socks",
                ["settings"] = new JsonObject
                {
                    ["auth"] = "noauth",
                    ["udp"] = true,
                    ["userLevel"] = AppConstants.DefaultLevel
                },
                ["sniffing"] = BuildSniffing(settings)
            },
            new JsonObject
            {
                ["tag"] = "http",
                ["port"] = settings.HttpPort,
                ["listen"] = listen,
                ["protocol"] = "http",
                ["settings"] = new JsonObject
                {
                    ["allowTransparent"] = false,
                    ["userLevel"] = AppConstants.DefaultLevel
                },
                ["sniffing"] = BuildSniffing(settings)
            },
            new JsonObject
            {
                ["tag"] = AppConstants.TagApi,
                ["port"] = settings.ApiPort,
                ["listen"] = AppConstants.Loopback,
                ["protocol"] = "dokodemo-door",
                ["settings"] = new JsonObject
                {
                    ["address"] = AppConstants.Loopback
                }
            }
        };

        if (needTun)
        {
            arr.Add(new JsonObject
            {
                ["tag"] = "tun",
                ["protocol"] = "tun",
                ["settings"] = new JsonObject
                {
                    ["name"] = "v2camel0",
                    ["MTU"] = settings.VpnMtu,
                    ["userLevel"] = AppConstants.DefaultLevel
                },
                ["sniffing"] = BuildSniffing(settings)
            });
        }

        return arr;
    }

    private static JsonObject BuildSniffing(AppSettings settings)
    {
        var enabled = settings.SniffingEnabled || settings.FakeDnsEnabled;
        var dest = new JsonArray();
        if (settings.SniffingEnabled)
        {
            dest.Add("http");
            dest.Add("tls");
            dest.Add("quic");
        }
        if (settings.FakeDnsEnabled) dest.Add("fakedns");
        return new JsonObject
        {
            ["enabled"] = enabled,
            ["routeOnly"] = settings.RouteOnly,
            ["destOverride"] = dest
        };
    }

    private static JsonArray BuildOutbounds(ProfileItem profile, AppSettings settings, IReadOnlyList<ProfileItem> allProfiles)
    {
        var arr = new JsonArray();
        if (profile.ConfigType == ConfigType.PROXYCHAIN && profile.ProxyChainProfileList is { Count: > 0 })
        {
            var hops = profile.ProxyChainProfileList
                .Select(r => allProfiles.FirstOrDefault(x => x.Remarks == r))
                .Where(x => x is not null)
                .Cast<ProfileItem>()
                .ToList();
            if (hops.Count > 0)
            {
                for (int i = 0; i < hops.Count; i++)
                {
                    var tag = i == 0 ? AppConstants.TagProxy : $"{AppConstants.TagProxy}-hop-{i}";
                    var dialer = i + 1 < hops.Count ? $"{AppConstants.TagProxy}-hop-{i + 1}" : null;
                    arr.Add(BuildOutbound(hops[i], tag, settings, dialer));
                }
            }
            else
            {
                arr.Add(BuildOutbound(profile, AppConstants.TagProxy, settings));
            }
        }
        else
        {
            arr.Add(BuildOutbound(profile, AppConstants.TagProxy, settings));
        }

        arr.Add(new JsonObject
        {
            ["tag"] = AppConstants.TagDirect,
            ["protocol"] = "freedom",
            ["streamSettings"] = new JsonObject
            {
                ["sockopt"] = new JsonObject
                {
                    ["domainStrategy"] = "UseIP",
                    ["happyEyeballs"] = new JsonObject
                    {
                        ["prioritizeIPv6"] = settings.PreferIpv6,
                        ["tryDelayMs"] = 250,
                        ["interleave"] = 2
                    }
                }
            }
        });

        arr.Add(new JsonObject
        {
            ["tag"] = AppConstants.TagBlock,
            ["protocol"] = "blackhole",
            ["settings"] = new JsonObject
            {
                ["response"] = new JsonObject { ["type"] = "http" }
            }
        });

        if (settings.LocalDnsEnabled)
        {
            arr.Add(new JsonObject
            {
                ["tag"] = AppConstants.TagDnsOut,
                ["protocol"] = "dns"
            });
        }

        return arr;
    }

    private static JsonObject BuildOutbound(ProfileItem p, string tag, AppSettings settings, string? dialerProxyTag = null)
    {
        if (p.ConfigType == ConfigType.CUSTOM_OUTBOUND && !string.IsNullOrWhiteSpace(p.RawJson))
        {
            try
            {
                var parsed = JsonNode.Parse(p.RawJson)?.AsObject();
                if (parsed is not null)
                {
                    parsed["tag"] = tag;
                    return parsed;
                }
            }
            catch { }
        }

        var net = EnumExtensions.ParseNetworkWire(p.Network);
        var protocol = p.ConfigType == ConfigType.HYSTERIA2 ? "hysteria" : p.ConfigType.ToString().ToLowerInvariant();
        var obj = new JsonObject
        {
            ["tag"] = tag,
            ["protocol"] = protocol,
            ["settings"] = BuildOutboundSettings(p, settings)
        };
        if (p.ConfigType != ConfigType.WIREGUARD || !string.IsNullOrWhiteSpace(p.FinalMask) || dialerProxyTag is not null)
            obj["streamSettings"] = BuildStreamSettings(p, settings, dialerProxyTag);
        obj["mux"] = BuildMux(p, net, settings);
        return obj;
    }

    private static JsonObject BuildOutboundSettings(ProfileItem p, AppSettings settings) => p.ConfigType switch
    {
        ConfigType.VLESS => new JsonObject
        {
            ["vnext"] = new JsonArray
            {
                new JsonObject
                {
                    ["address"] = p.Server,
                    ["port"] = p.ServerPort,
                    ["users"] = new JsonArray
                    {
                        BuildVlessUser(p)
                    }
                }
            }
        },
        ConfigType.VMESS => new JsonObject
        {
            ["vnext"] = new JsonArray
            {
                new JsonObject
                {
                    ["address"] = p.Server,
                    ["port"] = p.ServerPort,
                    ["users"] = new JsonArray
                    {
                        new JsonObject
                        {
                            ["id"] = p.Password,
                            ["security"] = string.IsNullOrWhiteSpace(p.Method) ? AppConstants.DefaultSecurity : p.Method,
                            ["level"] = AppConstants.DefaultLevel
                        }
                    }
                }
            }
        },
        ConfigType.TROJAN => new JsonObject
        {
            ["servers"] = new JsonArray { BuildTrojanServer(p) }
        },
        ConfigType.SHADOWSOCKS => new JsonObject
        {
            ["servers"] = new JsonArray
            {
                new JsonObject
                {
                    ["address"] = p.Server,
                    ["port"] = p.ServerPort,
                    ["method"] = string.IsNullOrWhiteSpace(p.Method) ? "aes-256-gcm" : p.Method,
                    ["password"] = p.Password,
                    ["level"] = AppConstants.DefaultLevel
                }
            }
        },
        ConfigType.HYSTERIA2 => new JsonObject
        {
            ["address"] = p.Server,
            ["port"] = p.ServerPort,
            ["version"] = 2
        },
        ConfigType.WIREGUARD => BuildWireguardSettings(p, settings),
        ConfigType.MASQUE => new JsonObject
        {
            ["address"] = p.Server,
            ["port"] = p.ServerPort
        },
        ConfigType.SOCKS or ConfigType.HTTP => BuildSimpleProxySettings(p),
        _ => new JsonObject()
    };

    private static JsonObject BuildVlessUser(ProfileItem p)
    {
        var u = new JsonObject
        {
            ["id"] = p.Password,
            ["encryption"] = string.IsNullOrWhiteSpace(p.Method) ? "none" : p.Method,
            ["level"] = AppConstants.DefaultLevel
        };
        if (EnumExtensions.ParseNetworkWire(p.Network) != NetworkType.XDRIVE && !string.IsNullOrWhiteSpace(p.Flow))
            u["flow"] = p.Flow;
        return u;
    }

    private static JsonObject BuildTrojanServer(ProfileItem p)
    {
        var s = new JsonObject
        {
            ["address"] = p.Server,
            ["port"] = p.ServerPort,
            ["password"] = p.Password,
            ["level"] = AppConstants.DefaultLevel
        };
        if (!string.IsNullOrWhiteSpace(p.Flow)) s["flow"] = p.Flow;
        return s;
    }

    private static JsonObject BuildWireguardSettings(ProfileItem p, AppSettings settings)
    {
        var rawAddrs = p.LocalAddress?.Split(',', StringSplitOptions.RemoveEmptyEntries | StringSplitOptions.TrimEntries)
            .ToList() ?? [AppConstants.WireguardLocalV4, AppConstants.WireguardLocalV6];
        var addrs = rawAddrs.Where(a => settings.Ipv6Enabled || !a.Contains(':')).ToList();
        if (addrs.Count == 0) addrs.Add(AppConstants.WireguardLocalV4);

        var peer = new JsonObject
        {
            ["publicKey"] = p.PublicKey ?? "",
            ["endpoint"] = $"{FormatUtil.FormatHostForUri(p.Server)}:{p.ServerPort}"
        };
        if (!string.IsNullOrWhiteSpace(p.PreSharedKey)) peer["preSharedKey"] = p.PreSharedKey;

        var obj = new JsonObject
        {
            ["secretKey"] = p.SecretKey ?? "",
            ["address"] = new JsonArray(addrs.Select(a => (JsonNode)a).ToArray()),
            ["mtu"] = p.Mtu ?? AppConstants.DefaultWireguardMtu,
            ["peers"] = new JsonArray { peer }
        };
        var res = p.Reserved?.Split(',', StringSplitOptions.RemoveEmptyEntries | StringSplitOptions.TrimEntries)
            .Select(s => int.TryParse(s, out var n) ? (int?)n : null)
            .Where(n => n.HasValue)
            .Select(n => (JsonNode)n!.Value)
            .ToArray();
        if (res is { Length: > 0 }) obj["reserved"] = new JsonArray(res);
        return obj;
    }

    private static JsonObject BuildSimpleProxySettings(ProfileItem p)
    {
        var srv = new JsonObject
        {
            ["address"] = p.Server,
            ["port"] = p.ServerPort
        };
        if (!string.IsNullOrWhiteSpace(p.Username))
        {
            srv["users"] = new JsonArray
            {
                new JsonObject { ["user"] = p.Username, ["pass"] = p.Password }
            };
        }
        return new JsonObject { ["servers"] = new JsonArray { srv } };
    }

    private static JsonObject BuildStreamSettings(ProfileItem p, AppSettings settings, string? dialerProxyTag)
    {
        var net = p.ConfigType switch
        {
            ConfigType.HYSTERIA2 => NetworkType.HYSTERIA,
            ConfigType.MASQUE => NetworkType.MASQUE,
            _ => EnumExtensions.ParseNetworkWire(p.Network)
        };
        var sec = p.ConfigType == ConfigType.MASQUE
            ? "tls"
            : p.Security?.ToLowerInvariant() is "tls" or "reality" ? p.Security.ToLowerInvariant() : null;

        var sni = FirstNonBlank(
            p.Sni,
            !FormatUtil.IsPureIpAddress(p.Host) ? p.Host : null,
            !FormatUtil.IsPureIpAddress(p.Authority) ? p.Authority : null,
            !FormatUtil.IsPureIpAddress(p.Server) ? p.Server : null);

        var stream = new JsonObject();
        if (p.ConfigType != ConfigType.WIREGUARD) stream["network"] = net.WireValue();
        if (sec is not null) stream["security"] = sec;

        switch (net)
        {
            case NetworkType.TCP:
                var header = new JsonObject { ["type"] = p.HeaderType == "http" ? "http" : "none" };
                if (p.HeaderType == "http")
                {
                    var paths = (p.Path ?? "/").Split(',', StringSplitOptions.RemoveEmptyEntries | StringSplitOptions.TrimEntries);
                    var reqHeaders = new JsonObject { ["Connection"] = new JsonArray("keep-alive") };
                    if (!string.IsNullOrWhiteSpace(p.Host))
                        reqHeaders["Host"] = new JsonArray(p.Host.Split(',', StringSplitOptions.RemoveEmptyEntries | StringSplitOptions.TrimEntries).Select(h => (JsonNode)h).ToArray());
                    header["request"] = new JsonObject
                    {
                        ["version"] = "1.1",
                        ["method"] = "GET",
                        ["path"] = new JsonArray((paths.Length > 0 ? paths : ["/"]).Select(x => (JsonNode)x).ToArray()),
                        ["headers"] = reqHeaders
                    };
                }
                stream["tcpSettings"] = new JsonObject { ["header"] = header };
                break;

            case NetworkType.WS:
                var ws = new JsonObject { ["path"] = string.IsNullOrWhiteSpace(p.Path) ? "/" : p.Path };
                if (!string.IsNullOrWhiteSpace(p.Host)) ws["host"] = p.Host;
                stream["wsSettings"] = ws;
                break;

            case NetworkType.HTTP_UPGRADE:
                var hu = new JsonObject { ["path"] = string.IsNullOrWhiteSpace(p.Path) ? "/" : p.Path };
                if (!string.IsNullOrWhiteSpace(p.Host)) hu["host"] = p.Host;
                stream["httpupgradeSettings"] = hu;
                break;

            case NetworkType.XHTTP:
                var xh = new JsonObject { ["path"] = string.IsNullOrWhiteSpace(p.Path) ? "/" : p.Path };
                if (!string.IsNullOrWhiteSpace(p.Host)) xh["host"] = p.Host;
                if (!string.IsNullOrWhiteSpace(p.XhttpMode)) xh["mode"] = p.XhttpMode;
                if (!string.IsNullOrWhiteSpace(p.XhttpExtra))
                {
                    try { xh["extra"] = JsonNode.Parse(p.XhttpExtra); } catch { }
                }
                stream["xhttpSettings"] = xh;
                break;

            case NetworkType.GRPC:
                var grpc = new JsonObject
                {
                    ["serviceName"] = p.ServiceName ?? "",
                    ["multiMode"] = p.GrpcMode == "multi",
                    ["idle_timeout"] = 60,
                    ["health_check_timeout"] = 20
                };
                if (!string.IsNullOrWhiteSpace(p.Authority)) grpc["authority"] = p.Authority;
                stream["grpcSettings"] = grpc;
                break;

            case NetworkType.KCP:
                stream["kcpSettings"] = new JsonObject
                {
                    ["mtu"] = p.KcpMtu ?? 1350,
                    ["tti"] = p.KcpTti ?? 50,
                    ["uplinkCapacity"] = 12,
                    ["downlinkCapacity"] = 100,
                    ["congestion"] = false,
                    ["readBufferSize"] = 1,
                    ["writeBufferSize"] = 1
                };
                break;

            case NetworkType.HYSTERIA:
                stream["hysteriaSettings"] = new JsonObject
                {
                    ["version"] = 2,
                    ["auth"] = p.Password
                };
                break;

            case NetworkType.MASQUE:
                var mq = new JsonObject();
                if (!string.IsNullOrWhiteSpace(p.Host)) mq["host"] = p.Host;
                if (!string.IsNullOrWhiteSpace(p.Path)) mq["path"] = p.Path;
                if (!string.IsNullOrWhiteSpace(p.SecretKey) || !string.IsNullOrWhiteSpace(p.PublicKey))
                {
                    var addrs = (p.LocalAddress?.Split(',', StringSplitOptions.RemoveEmptyEntries | StringSplitOptions.TrimEntries).ToList()
                        ?? [AppConstants.MasqueLocalV4, AppConstants.MasqueLocalV6])
                        .Where(a => settings.Ipv6Enabled || !a.Contains(':')).ToList();
                    if (addrs.Count == 0) addrs.Add(AppConstants.MasqueLocalV4);
                    mq["warp"] = new JsonObject
                    {
                        ["privateKey"] = p.SecretKey ?? "",
                        ["publicKey"] = p.PublicKey ?? "",
                        ["address"] = new JsonArray(addrs.Select(a => (JsonNode)a).ToArray())
                    };
                }
                stream["masqueSettings"] = mq;
                break;
        }

        if (sec == "tls")
        {
            var tls = new JsonObject
            {
                ["allowInsecure"] = p.Insecure && string.IsNullOrWhiteSpace(p.PinnedCA256) && p.ConfigType != ConfigType.MASQUE
            };
            if (sni is not null) tls["serverName"] = sni;
            if (!string.IsNullOrWhiteSpace(p.FingerPrint)) tls["fingerprint"] = p.FingerPrint;
            var alpnList = p.ConfigType switch
            {
                ConfigType.HYSTERIA2 => ["h3"],
                ConfigType.MASQUE => [string.IsNullOrWhiteSpace(p.Alpn) ? "h3" : p.Alpn],
                _ => p.Alpn?.Split(',', StringSplitOptions.RemoveEmptyEntries | StringSplitOptions.TrimEntries)
            };
            if (alpnList is { Length: > 0 })
                tls["alpn"] = new JsonArray(alpnList.Select(a => (JsonNode)a).ToArray());
            if (!string.IsNullOrWhiteSpace(p.EchConfigList)) tls["echConfigList"] = p.EchConfigList;
            if (!string.IsNullOrWhiteSpace(p.VerifyPeerCertByName)) tls["verifyPeerCertByName"] = p.VerifyPeerCertByName;
            if (!string.IsNullOrWhiteSpace(p.PinnedCA256)) tls["pinnedPeerCertSha256"] = p.PinnedCA256;
            stream["tlsSettings"] = tls;
        }
        else if (sec == "reality")
        {
            var reality = new JsonObject
            {
                ["fingerprint"] = string.IsNullOrWhiteSpace(p.FingerPrint) ? "chrome" : p.FingerPrint
            };
            if (sni is not null) reality["serverName"] = sni;
            if (!string.IsNullOrWhiteSpace(p.PublicKey)) reality["publicKey"] = p.PublicKey;
            if (!string.IsNullOrWhiteSpace(p.ShortId)) reality["shortId"] = p.ShortId;
            if (!string.IsNullOrWhiteSpace(p.SpiderX)) reality["spiderX"] = p.SpiderX;
            if (!string.IsNullOrWhiteSpace(p.Mldsa65Verify)) reality["mldsa65Verify"] = p.Mldsa65Verify;
            stream["realitySettings"] = reality;
        }

        var fm = BuildFinalMask(p, net, sec, settings, dialerProxyTag);
        if (fm is not null) stream["finalmask"] = fm;

        if (dialerProxyTag is not null)
            stream["sockopt"] = new JsonObject { ["dialerProxy"] = dialerProxyTag };

        return stream;
    }

    private static JsonNode? BuildFinalMask(ProfileItem p, NetworkType net, string? sec, AppSettings settings, string? dialerProxyTag)
    {
        if (!string.IsNullOrWhiteSpace(p.FinalMask))
        {
            try { return JsonNode.Parse(p.FinalMask); } catch { }
        }

        if (net == NetworkType.HYSTERIA)
        {
            var udp = new JsonArray();
            if (!string.IsNullOrWhiteSpace(p.ObfsPassword) && !string.Equals(p.Obfs, "none", StringComparison.OrdinalIgnoreCase))
            {
                var st = new JsonObject { ["password"] = p.ObfsPassword };
                if (p.IsGeckoObfs()) st["packetSize"] = $"{p.MinPacketSize ?? "512"}-{p.MaxPacketSize ?? "1200"}";
                udp.Add(new JsonObject { ["type"] = "salamander", ["settings"] = st });
            }
            if (!string.IsNullOrWhiteSpace(p.PortHopping))
            {
                udp.Add(new JsonObject
                {
                    ["type"] = "udphop",
                    ["settings"] = new JsonObject
                    {
                        ["mode"] = "intervallocal,intervalremote",
                        ["interval"] = string.IsNullOrWhiteSpace(p.PortHoppingInterval) ? "30" : p.PortHoppingInterval,
                        ["remotePorts"] = p.PortHopping
                    }
                });
            }
            var fm = new JsonObject { ["udp"] = udp };
            if (!string.IsNullOrWhiteSpace(p.BandwidthUp) || !string.IsNullOrWhiteSpace(p.BandwidthDown))
            {
                var qp = new JsonObject { ["congestion"] = "brutal" };
                if (!string.IsNullOrWhiteSpace(p.BandwidthUp)) qp["brutalUp"] = p.BandwidthUp;
                if (!string.IsNullOrWhiteSpace(p.BandwidthDown)) qp["brutalDown"] = p.BandwidthDown;
                fm["quicParams"] = qp;
            }
            return fm;
        }

        if (settings.FragmentEnabled && sec is "tls" or "reality" && dialerProxyTag is null)
        {
            var pkts = sec == "reality" && settings.FragmentPackets == "tlshello" ? "1-3" : settings.FragmentPackets;
            return new JsonObject
            {
                ["tcp"] = new JsonArray
                {
                    new JsonObject
                    {
                        ["type"] = "fragment",
                        ["settings"] = new JsonObject
                        {
                            ["packets"] = pkts,
                            ["length"] = settings.FragmentLength,
                            ["delay"] = settings.FragmentInterval,
                            ["maxSplit"] = "10"
                        }
                    }
                }
            };
        }

        return null;
    }

    private static JsonObject BuildMux(ProfileItem p, NetworkType net, AppSettings settings)
    {
        bool unsupported = p.ConfigType is not (ConfigType.VLESS or ConfigType.VMESS) ||
            net == NetworkType.XHTTP ||
            (p.ConfigType == ConfigType.VLESS && !string.IsNullOrWhiteSpace(p.Flow));

        return settings.MuxEnabled && !unsupported
            ? new JsonObject
            {
                ["enabled"] = true,
                ["concurrency"] = settings.MuxConcurrency,
                ["xudpConcurrency"] = 8,
                ["xudpProxyUDP443"] = "reject"
            }
            : new JsonObject { ["enabled"] = false, ["concurrency"] = -1 };
    }

    private static JsonObject BuildDns(AppSettings settings, IReadOnlyList<RulesetItem> routingRules)
    {
        var remoteList = settings.RemoteDns.Split(',', StringSplitOptions.RemoveEmptyEntries | StringSplitOptions.TrimEntries);
        if (remoteList.Length == 0) remoteList = [AppConstants.DefaultRemoteDns];
        var domesticList = settings.DomesticDns.Split(',', StringSplitOptions.RemoveEmptyEntries | StringSplitOptions.TrimEntries);
        if (domesticList.Length == 0) domesticList = [AppConstants.DefaultDomesticDns];

        var enabledRules = routingRules.Where(r => r.Enabled).ToList();
        var directDomains = enabledRules.Where(r => r.OutboundTag == AppConstants.TagDirect).SelectMany(r => r.Domain).Distinct().ToList();
        var blockedDomains = enabledRules.Where(r => r.OutboundTag == AppConstants.TagBlock).SelectMany(r => r.Domain).Distinct().ToList();

        var hosts = new JsonObject();
        foreach (var bd in blockedDomains) hosts[bd] = AppConstants.Loopback;
        foreach (var kv in AppConstants.PrivateDnsHosts)
            hosts[kv.Key] = new JsonArray(kv.Value.Select(ip => (JsonNode)ip).ToArray());

        var servers = new JsonArray();
        if (settings.LocalDnsEnabled && settings.FakeDnsEnabled) servers.Add("fakedns");
        if (directDomains.Count > 0)
        {
            var region = settings.RoutingPreset.RegionCode();
            foreach (var addr in domesticList)
            {
                var srv = new JsonObject
                {
                    ["address"] = addr,
                    ["domains"] = new JsonArray(directDomains.Select(d => (JsonNode)d).ToArray()),
                    ["skipFallback"] = true,
                    ["tag"] = AppConstants.TagDomesticDns
                };
                if (settings.DnsValidateRegion && !string.IsNullOrWhiteSpace(region))
                    srv["expectIPs"] = new JsonArray($"geoip:{region}");
                servers.Add(srv);
            }
        }
        foreach (var r in remoteList) servers.Add(r);

        return new JsonObject
        {
            ["tag"] = AppConstants.TagDns,
            ["disableFallbackIfMatch"] = true,
            ["hosts"] = hosts,
            ["servers"] = servers
        };
    }

    private static JsonObject BuildRouting(AppSettings settings, IReadOnlyList<RulesetItem> routingRules, bool needTun)
    {
        var rules = new JsonArray
        {
            new JsonObject
            {
                ["inboundTag"] = new JsonArray(AppConstants.TagApi),
                ["outboundTag"] = AppConstants.TagApi
            }
        };

        if (settings.LocalDnsEnabled && needTun)
        {
            rules.Add(new JsonObject
            {
                ["inboundTag"] = new JsonArray("tun"),
                ["port"] = "53",
                ["outboundTag"] = AppConstants.TagDnsOut
            });
        }

        rules.Add(new JsonObject
        {
            ["inboundTag"] = new JsonArray(AppConstants.TagDomesticDns),
            ["outboundTag"] = AppConstants.TagDirect
        });

        foreach (var r in routingRules.Where(x => x.Enabled))
        {
            var rule = new JsonObject
            {
                ["outboundTag"] = string.IsNullOrWhiteSpace(r.OutboundTag) ? AppConstants.TagProxy : r.OutboundTag
            };
            if (r.Domain.Count > 0) rule["domain"] = new JsonArray(r.Domain.Select(d => (JsonNode)d).ToArray());
            if (r.Ip.Count > 0) rule["ip"] = new JsonArray(r.Ip.Select(i => (JsonNode)i).ToArray());
            if (r.Protocol.Count > 0) rule["protocol"] = new JsonArray(r.Protocol.Select(p => (JsonNode)p).ToArray());
            if (!string.IsNullOrWhiteSpace(r.Port)) rule["port"] = r.Port;
            if (!string.IsNullOrWhiteSpace(r.Network)) rule["network"] = r.Network;
            rules.Add(rule);
        }

        rules.Add(new JsonObject
        {
            ["inboundTag"] = new JsonArray(AppConstants.TagDns),
            ["outboundTag"] = AppConstants.TagProxy
        });

        return new JsonObject
        {
            ["domainStrategy"] = settings.DomainStrategy,
            ["rules"] = rules
        };
    }

    private static string? FirstNonBlank(params string?[] candidates) =>
        candidates.FirstOrDefault(s => !string.IsNullOrWhiteSpace(s));
}
