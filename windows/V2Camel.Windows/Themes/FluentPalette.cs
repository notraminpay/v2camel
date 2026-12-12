using Microsoft.UI;
using Microsoft.UI.Xaml;
using Microsoft.UI.Xaml.Media;
using V2Camel.Windows.Models;
using Windows.UI;

namespace V2Camel.Windows.Themes;

public sealed record FluentPalette(
    bool IsDark,
    Color Surface1,
    Color Surface2,
    Color Surface3,
    Color Stroke1,
    Color Stroke2,
    Color TextPrimary,
    Color TextSecondary,
    Color TextTertiary,
    Color BrandBg,
    Color BrandTint,
    Color BrandFg,
    Color SuccessBg,
    Color SuccessFg,
    Color WarningBg,
    Color WarningFg,
    Color DangerBg,
    Color DangerFg,
    Color ConnectedCardBg,
    Color ConnectedCardBorder,
    Color TelemetryDownload,
    Color TelemetryUpload,
    Color TelemetryDirect,
    Color TelemetryBlocked,
    Color CamelConnected,
    Color CamelConnecting,
    Color CamelIdle,
    Color CamelDune)
{
    private static Color Hex(uint argb) => Color.FromArgb(
        (byte)(argb >> 24), (byte)(argb >> 16), (byte)(argb >> 8), (byte)argb);

    public static readonly FluentPalette Light = new(
        IsDark: false,
        Surface1: Hex(0xE6FFFFFF),
        Surface2: Hex(0xFFF7F8FA),
        Surface3: Hex(0xFFF0F2F5),
        Stroke1: Hex(0xFFD0D7DE),
        Stroke2: Hex(0xFFE4E8EE),
        TextPrimary: Hex(0xFF1F2328),
        TextSecondary: Hex(0xFF424A53),
        TextTertiary: Hex(0xFF656D76),
        BrandBg: Hex(0xFF0078D4),
        BrandTint: Hex(0xFFEBF5FF),
        BrandFg: Hex(0xFF0067B8),
        SuccessBg: Hex(0xFFECF9EE),
        SuccessFg: Hex(0xFF107C10),
        WarningBg: Hex(0xFFFFF6EB),
        WarningFg: Hex(0xFFBC4B09),
        DangerBg: Hex(0xFFFDF1F2),
        DangerFg: Hex(0xFFC50F1F),
        ConnectedCardBg: Hex(0xE6F1FBF2),
        ConnectedCardBorder: Hex(0xFFB7E4BD),
        TelemetryDownload: Hex(0xFF0078D4),
        TelemetryUpload: Hex(0xFF038387),
        TelemetryDirect: Hex(0xFF8764B8),
        TelemetryBlocked: Hex(0xFFC50F1F),
        CamelConnected: Hex(0xFF0078D4),
        CamelConnecting: Hex(0xFFD97706),
        CamelIdle: Hex(0xFF8C7A6B),
        CamelDune: Hex(0xFFEAE3D9));

    public static readonly FluentPalette Dark = new(
        IsDark: true,
        Surface1: Hex(0xCC24272B),
        Surface2: Hex(0xFF16181B),
        Surface3: Hex(0xFF2B2F35),
        Stroke1: Hex(0xFF4A5058),
        Stroke2: Hex(0xFF343940),
        TextPrimary: Hex(0xFFF5F7FA),
        TextSecondary: Hex(0xFFD0D5DC),
        TextTertiary: Hex(0xFF9AA2AC),
        BrandBg: Hex(0xFF2886DE),
        BrandTint: Hex(0xFF132C44),
        BrandFg: Hex(0xFF62AEFA),
        SuccessBg: Hex(0xFF112C15),
        SuccessFg: Hex(0xFF54C75C),
        WarningBg: Hex(0xFF33200B),
        WarningFg: Hex(0xFFF59E0B),
        DangerBg: Hex(0xFF3A1217),
        DangerFg: Hex(0xFFF87171),
        ConnectedCardBg: Hex(0xCC17271B),
        ConnectedCardBorder: Hex(0xFF284D30),
        TelemetryDownload: Hex(0xFF479EF5),
        TelemetryUpload: Hex(0xFF4FD1C5),
        TelemetryDirect: Hex(0xFFB4A0FF),
        TelemetryBlocked: Hex(0xFFF87171),
        CamelConnected: Hex(0xFF479EF5),
        CamelConnecting: Hex(0xFFF59E0B),
        CamelIdle: Hex(0xFF9C8D7E),
        CamelDune: Hex(0xFF2D3138));

    public static readonly FluentPalette Shotori = new(
        IsDark: false,
        Surface1: Hex(0xF0FFFDF8),
        Surface2: Hex(0xFFF9F2E7),
        Surface3: Hex(0xFFF1E5D3),
        Stroke1: Hex(0xFFD5BF9F),
        Stroke2: Hex(0xFFE7D8C2),
        TextPrimary: Hex(0xFF2D1E12),
        TextSecondary: Hex(0xFF57402D),
        TextTertiary: Hex(0xFF7D634B),
        BrandBg: Hex(0xFFB86B28),
        BrandTint: Hex(0xFFF8EBDD),
        BrandFg: Hex(0xFF9E561B),
        SuccessBg: Hex(0xFFEAF5EB),
        SuccessFg: Hex(0xFF237A32),
        WarningBg: Hex(0xFFFFF2DF),
        WarningFg: Hex(0xFFC2640A),
        DangerBg: Hex(0xFFFCEEEB),
        DangerFg: Hex(0xFFB83227),
        ConnectedCardBg: Hex(0xF0EEF7EC),
        ConnectedCardBorder: Hex(0xFFB5DBB4),
        TelemetryDownload: Hex(0xFFB86B28),
        TelemetryUpload: Hex(0xFF2E7D6F),
        TelemetryDirect: Hex(0xFF8C5A3C),
        TelemetryBlocked: Hex(0xFFB83227),
        CamelConnected: Hex(0xFF2E7D32),
        CamelConnecting: Hex(0xFFD4801E),
        CamelIdle: Hex(0xFFC18A46),
        CamelDune: Hex(0xFFE5CFAF));

    public static FluentPalette Resolve(ThemePreference pref, ElementTheme actualTheme) => pref switch
    {
        ThemePreference.SHOTORI => Shotori,
        ThemePreference.DARK => Dark,
        ThemePreference.LIGHT => Light,
        _ => actualTheme == ElementTheme.Dark ? Dark : Light
    };

    public SolidColorBrush Brush(Color c) => new(c);
}
