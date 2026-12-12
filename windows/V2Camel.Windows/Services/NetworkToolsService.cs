using System.Diagnostics;
using System.Net;
using System.Net.Sockets;
using System.Text.Json.Nodes;
using V2Camel.Windows.Core;
using V2Camel.Windows.Models;

namespace V2Camel.Windows.Services;

public static class NetworkToolsService
{
    public static async Task<ExitEndpointInfo?> FetchExitEndpointAsync(
        string apiUrl,
        bool viaLocalProxy,
        int httpPort,
        long latencyMs = -1,
        CancellationToken ct = default)
    {
        try
        {
            using var handler = new SocketsHttpHandler
            {
                ConnectTimeout = TimeSpan.FromSeconds(6),
                UseProxy = viaLocalProxy,
                Proxy = viaLocalProxy ? new WebProxy($"http://{AppConstants.Loopback}:{httpPort}") : null
            };
            using var http = new HttpClient(handler) { Timeout = TimeSpan.FromSeconds(8) };
            http.DefaultRequestHeaders.UserAgent.ParseAdd("V2Camel/1.0");

            var body = await http.GetStringAsync(apiUrl, ct).ConfigureAwait(false);
            var obj = JsonNode.Parse(body)?.AsObject();
            if (obj is null) return null;

            string GetFirst(params string[] keys)
            {
                foreach (var k in keys)
                {
                    if (obj.TryGetPropertyValue(k, out var n) && n is not null)
                    {
                        var s = n.GetValue<string>();
                        if (!string.IsNullOrWhiteSpace(s)) return s;
                    }
                }
                return "";
            }

            var ip = GetFirst("ip", "clientIp", "ip_addr", "query");
            var cc = GetFirst("country_code", "countryCode");
            if (string.IsNullOrWhiteSpace(ip) && string.IsNullOrWhiteSpace(cc)) return null;

            return new ExitEndpointInfo
            {
                IpAddress = ip,
                CountryCode = cc,
                CountryName = GetFirst("country", "country_name"),
                City = GetFirst("city"),
                Isp = GetFirst("isp", "organization", "org"),
                LatencyMs = latencyMs,
                CheckedAtMs = DateTimeOffset.UtcNow.ToUnixTimeMilliseconds()
            };
        }
        catch
        {
            return null;
        }
    }

    /// <summary>Measures real HTTP 204 RTT through the active local proxy.</summary>
    public static async Task<long> MeasureActiveProxyDelayAsync(string testUrl, int httpPort, CancellationToken ct = default)
    {
        try
        {
            using var handler = new SocketsHttpHandler
            {
                ConnectTimeout = TimeSpan.FromSeconds(5),
                UseProxy = true,
                Proxy = new WebProxy($"http://{AppConstants.Loopback}:{httpPort}")
            };
            using var http = new HttpClient(handler) { Timeout = TimeSpan.FromSeconds(6) };
            var sw = Stopwatch.StartNew();
            using var resp = await http.GetAsync(testUrl, ct).ConfigureAwait(false);
            sw.Stop();
            return (int)resp.StatusCode is >= 200 and < 400 ? Math.Max(1, sw.ElapsedMilliseconds) : -1;
        }
        catch
        {
            return -1;
        }
    }

    /// <summary>Fast concurrent TCP handshake ping for batch config reachability checks.</summary>
    public static async Task<long> MeasureTcpPingAsync(ProfileItem profile, CancellationToken ct = default)
    {
        if (string.IsNullOrWhiteSpace(profile.Server) || profile.ServerPort <= 0) return -1;
        try
        {
            using var cts = CancellationTokenSource.CreateLinkedTokenSource(ct);
            cts.CancelAfter(TimeSpan.FromSeconds(4));
            using var client = new TcpClient();
            var sw = Stopwatch.StartNew();
            await client.ConnectAsync(profile.Server, profile.ServerPort, cts.Token).ConfigureAwait(false);
            sw.Stop();
            return Math.Max(1, sw.ElapsedMilliseconds);
        }
        catch
        {
            return -1;
        }
    }

    public static async Task<(List<ProfileItem> Profiles, SubscriptionUsageInfo? Usage, string? Error)> FetchSubscriptionAsync(
        SubscriptionItem sub,
        bool viaLocalProxy,
        int httpPort,
        CancellationToken ct = default)
    {
        try
        {
            using var handler = new SocketsHttpHandler
            {
                ConnectTimeout = TimeSpan.FromSeconds(10),
                UseProxy = viaLocalProxy,
                Proxy = viaLocalProxy ? new WebProxy($"http://{AppConstants.Loopback}:{httpPort}") : null
            };
            using var http = new HttpClient(handler) { Timeout = TimeSpan.FromSeconds(20) };
            http.DefaultRequestHeaders.UserAgent.ParseAdd(string.IsNullOrWhiteSpace(sub.UserAgent) ? "v2rayNG/2.4.5 V2Camel/1.0" : sub.UserAgent);

            using var resp = await http.GetAsync(sub.Url, ct).ConfigureAwait(false);
            if (!resp.IsSuccessStatusCode)
                return ([], null, $"HTTP {(int)resp.StatusCode}");

            string? Header(string name) =>
                resp.Headers.TryGetValues(name, out var vals) ? vals.FirstOrDefault() : null;

            var usage = SubscriptionHeaderParser.Parse(
                Header("Subscription-Userinfo"),
                Header("Profile-Title"),
                Header("Support-Url"),
                Header("Profile-Web-Page-Url"),
                sub.Url);

            var body = await resp.Content.ReadAsStringAsync(ct).ConfigureAwait(false);
            var parsed = ConfigUriParser.ParseBatch(body, sub.Id);
            return (parsed.Profiles, usage, null);
        }
        catch (Exception ex)
        {
            return ([], null, ex.Message);
        }
    }
}
