using System.Globalization;
using V2Camel.Windows.Models;

namespace V2Camel.Windows.Core;

public static class SubscriptionHeaderParser
{
    private const long MillisThreshold = 100_000_000_000L;
    private static readonly HashSet<string> SafeSchemes = ["http", "https", "tg"];

    public static SubscriptionUsageInfo? Parse(
        string? userInfoHeader,
        string? profileTitleHeader,
        string? supportUrlHeader,
        string? webPageUrlHeader,
        string? fallbackUrl = null)
    {
        var fields = ParseFields(userInfoHeader);
        var title = DecodeTitle(profileTitleHeader);
        var support = SanitizeUrl(supportUrlHeader);
        var webPage = SanitizeUrl(webPageUrlHeader) ?? SanitizeUrl(fallbackUrl);

        if (fields is null && title is null && support is null && string.IsNullOrWhiteSpace(webPageUrlHeader))
            return null;

        long rawExpire = fields is not null && fields.TryGetValue("expire", out var exp) ? exp : 0L;
        long expireSec = rawExpire >= MillisThreshold ? rawExpire / 1000L : rawExpire;

        return new SubscriptionUsageInfo
        {
            UploadBytes = fields is not null && fields.TryGetValue("upload", out var up) ? up : 0L,
            DownloadBytes = fields is not null && fields.TryGetValue("download", out var dl) ? dl : 0L,
            TotalBytes = fields is not null && fields.TryGetValue("total", out var tot) ? tot : 0L,
            ExpireUnixSeconds = expireSec,
            Title = title,
            SupportUrl = support,
            WebPageUrl = webPage
        };
    }

    private static Dictionary<string, long>? ParseFields(string? header)
    {
        if (string.IsNullOrWhiteSpace(header)) return null;
        var map = new Dictionary<string, long>(StringComparer.OrdinalIgnoreCase);
        foreach (var part in header.Split(';'))
        {
            var idx = part.IndexOf('=');
            if (idx <= 0) continue;
            var k = part[..idx].Trim().ToLowerInvariant();
            var vRaw = part[(idx + 1)..].Trim();
            if (long.TryParse(vRaw, NumberStyles.Integer, CultureInfo.InvariantCulture, out var num))
                map[k] = Math.Max(0, num);
            else if (double.TryParse(vRaw, NumberStyles.Float, CultureInfo.InvariantCulture, out var dbl) && double.IsFinite(dbl))
                map[k] = Math.Max(0, (long)dbl);
        }
        return map.Count > 0 ? map : null;
    }

    private static string? DecodeTitle(string? raw)
    {
        var v = raw?.Trim() ?? "";
        if (v.Length == 0) return null;
        string decoded = v.StartsWith("base64:", StringComparison.OrdinalIgnoreCase)
            ? FormatUtil.DecodeBase64(v[7..])
            : v.Contains('%') ? FormatUtil.DecodeUriComponent(v) : v;
        decoded = decoded.Trim();
        return decoded.Length == 0 ? null : decoded[..Math.Min(decoded.Length, 100)];
    }

    private static string? SanitizeUrl(string? raw)
    {
        var v = raw?.Trim() ?? "";
        if (v.Length == 0 || v.Length > 2048) return null;
        if (!Uri.TryCreate(v, UriKind.Absolute, out var uri)) return null;
        if (!SafeSchemes.Contains(uri.Scheme.ToLowerInvariant())) return null;
        if (uri.Scheme != "tg" && string.IsNullOrWhiteSpace(uri.Host)) return null;
        return v;
    }
}
