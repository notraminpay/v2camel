using System.Net;
using System.Text;
using System.Text.RegularExpressions;

namespace V2Camel.Windows.Core;

public static partial class FormatUtil
{
    public static string FormatSpeed(long bytesPerSec)
    {
        var b = Math.Max(0, bytesPerSec);
        return b switch
        {
            < 1024 => $"{b} B/s",
            < 1024 * 1024 => $"{b / 1024.0:0.0} KB/s",
            < 1024L * 1024 * 1024 => $"{b / (1024.0 * 1024.0):0.00} MB/s",
            _ => $"{b / (1024.0 * 1024.0 * 1024.0):0.00} GB/s"
        };
    }

    public static string FormatBytes(long bytes)
    {
        var b = Math.Max(0, bytes);
        return b switch
        {
            < 1024 => $"{b} B",
            < 1024 * 1024 => $"{b / 1024.0:0.0} KB",
            < 1024L * 1024 * 1024 => $"{b / (1024.0 * 1024.0):0.00} MB",
            _ => $"{b / (1024.0 * 1024.0 * 1024.0):0.00} GB"
        };
    }

    public static string FormatDuration(long totalSeconds)
    {
        var s = Math.Max(0, totalSeconds);
        var h = s / 3600;
        var m = (s % 3600) / 60;
        var sec = s % 60;
        return h > 0 ? $"{h:00}:{m:00}:{sec:00}" : $"{m:00}:{sec:00}";
    }

    public static string FormatExpiry(long expireUnixSeconds)
    {
        if (expireUnixSeconds <= 0) return "No expiry";
        var now = DateTimeOffset.UtcNow.ToUnixTimeSeconds();
        var diff = expireUnixSeconds - now;
        if (diff <= 0) return "Expired";
        var days = diff / 86400;
        return days >= 1 ? $"{days}d left" : $"{Math.Max(1, diff / 3600)}h left";
    }

    public static string CountryCodeToFlag(string? countryCode)
    {
        if (string.IsNullOrWhiteSpace(countryCode)) return "";
        var code = countryCode.Trim().ToUpperInvariant();
        if (code.Length != 2 || code[0] is < 'A' or > 'Z' || code[1] is < 'A' or > 'Z') return "";
        return char.ConvertFromUtf32(0x1F1E6 + (code[0] - 'A')) +
               char.ConvertFromUtf32(0x1F1E6 + (code[1] - 'A'));
    }

    public static string DecodeBase64(string? raw)
    {
        if (string.IsNullOrWhiteSpace(raw)) return "";
        var cleaned = raw.Trim().Replace('-', '+').Replace('_', '/').Replace("\r", "").Replace("\n", "");
        var mod = cleaned.Length % 4;
        if (mod > 0) cleaned = cleaned.PadRight(cleaned.Length + (4 - mod), '=');
        try
        {
            return Encoding.UTF8.GetString(Convert.FromBase64String(cleaned));
        }
        catch
        {
            return "";
        }
    }

    public static string EncodeBase64(string text, bool urlSafeNoPad = false)
    {
        var b64 = Convert.ToBase64String(Encoding.UTF8.GetBytes(text));
        return urlSafeNoPad ? b64.Replace('+', '-').Replace('/', '_').TrimEnd('=') : b64;
    }

    public static string DecodeUriComponent(string? value)
    {
        if (string.IsNullOrEmpty(value)) return "";
        try
        {
            return Uri.UnescapeDataString(value.Replace("+", "%20"));
        }
        catch
        {
            return value;
        }
    }

    public static string EncodeUriComponent(string? value) =>
        string.IsNullOrEmpty(value) ? "" : Uri.EscapeDataString(value);

    public static string FixIllegalUrl(string url) =>
        url.Replace(" ", "%20").Replace("|", "%7C");

    public static string FormatHostForUri(string host)
    {
        var h = host.Trim();
        return h.Contains(':') && !h.StartsWith('[') ? $"[{h}]" : h;
    }

    public static bool IsPureIpAddress(string? host) =>
        !string.IsNullOrWhiteSpace(host) && IPAddress.TryParse(host.Trim().Trim('[', ']'), out _);

    [GeneratedRegex(@"[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}")]
    private static partial Regex UuidRegex();

    [GeneratedRegex(@"(?i)(password|secretKey|privateKey|pbk|auth)=([^&\s""]+)")]
    private static partial Regex SecretParamRegex();

    public static string RedactSecrets(string input)
    {
        var s = UuidRegex().Replace(input, "<uuid-redacted>");
        return SecretParamRegex().Replace(s, "$1=<redacted>");
    }
}
