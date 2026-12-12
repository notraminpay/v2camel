using Microsoft.UI.Xaml;
using Microsoft.UI.Xaml.Controls;
using Microsoft.UI.Xaml.Media;
using V2Camel.Windows.Core;
using V2Camel.Windows.Models;
using V2Camel.Windows.Services;
using V2Camel.Windows.Themes;
using Windows.ApplicationModel.DataTransfer;
using Windows.UI;

namespace V2Camel.Windows.Views;

public sealed partial class HomePage : Page
{
    private AppController Controller => App.Controller;

    public HomePage()
    {
        InitializeComponent();
        Loaded += (_, _) =>
        {
            Controller.StateChanged += OnStateChanged;
            ActualThemeChanged += (_, _) => Render();
            Render();
        };
        Unloaded += (_, _) => Controller.StateChanged -= OnStateChanged;
    }

    private void OnStateChanged() => DispatcherQueue.TryEnqueue(Render);

    private void Render()
    {
        var p = FluentPalette.Resolve(Controller.Settings.ThemePreference, ActualTheme);
        var state = Controller.ConnectionState;
        bool isConnected = state == ConnectionState.CONNECTED;

        // Hero Card
        HeroCard.Background = p.Brush(isConnected ? p.ConnectedCardBg : p.Surface1);
        HeroCard.BorderBrush = p.Brush(isConnected ? p.ConnectedCardBorder : p.Stroke2);
        HeroTitle.Foreground = p.Brush(p.TextPrimary);
        ActiveProfileSubtitle.Foreground = p.Brush(p.TextTertiary);
        ActiveProfileSubtitle.Text = Controller.SelectedProfile?.DisplayTitle() ?? "No config selected";

        var statusFg = state switch
        {
            ConnectionState.CONNECTED => p.SuccessFg,
            ConnectionState.CONNECTING or ConnectionState.DISCONNECTING => p.WarningFg,
            _ => p.TextTertiary
        };
        var statusBg = state switch
        {
            ConnectionState.CONNECTED => p.SuccessBg,
            ConnectionState.CONNECTING or ConnectionState.DISCONNECTING => p.WarningBg,
            _ => p.Surface3
        };
        StatusPill.Background = p.Brush(statusBg);
        StatusDot.Fill = p.Brush(statusFg);
        StatusText.Foreground = p.Brush(statusFg);
        StatusText.Text = state switch
        {
            ConnectionState.CONNECTED => $"Connected · {FormatUtil.FormatDuration(Controller.Telemetry.UptimeSeconds)}",
            ConnectionState.CONNECTING => "Connecting…",
            ConnectionState.DISCONNECTING => "Disconnecting…",
            _ => "Disconnected · Resting"
        };

        CamelMascot.Update(state, p);

        // Badges
        BadgesPanel.Children.Clear();
        if (Controller.SelectedProfile is { } active)
        {
            BadgesPanel.Children.Add(MakePill(active.ConfigType.DisplayName(), p.BrandTint, p.BrandFg));
            BadgesPanel.Children.Add(MakePill(active.TransportBadge(), p.Surface3, p.TextSecondary));
            BadgesPanel.Children.Add(MakePill(Controller.Settings.RunMode switch
            {
                WindowsRunMode.SYSTEM_PROXY => "System Proxy",
                WindowsRunMode.TUN => "WinTUN",
                _ => "Proxy Only"
            }, p.Surface3, p.TextSecondary));
            if (isConnected && !string.IsNullOrWhiteSpace(Controller.Telemetry.ActiveNetworkLabel))
                BadgesPanel.Children.Add(MakePill(Controller.Telemetry.ActiveNetworkLabel, p.Surface3, p.TextSecondary));
        }

        // Connect CTA
        var ctaBg = state switch
        {
            ConnectionState.CONNECTED => p.DangerFg,
            ConnectionState.CONNECTING or ConnectionState.DISCONNECTING => p.WarningFg,
            _ => p.BrandBg
        };
        ConnectButton.Background = p.Brush(ctaBg);
        ConnectButton.Foreground = p.Brush(Color.FromArgb(255, 255, 255, 255));
        ConnectButton.IsEnabled = state != ConnectionState.DISCONNECTING;
        ConnectButtonText.Text = state switch
        {
            ConnectionState.CONNECTED => "Disconnect",
            ConnectionState.CONNECTING => "Cancel Connection",
            ConnectionState.DISCONNECTING => "Disconnecting…",
            _ => "Connect"
        };

        // Exit IP Card
        IpCard.Background = p.Brush(p.Surface1);
        IpCard.BorderBrush = p.Brush(p.Stroke2);
        FlagContainer.Background = p.Brush(p.BrandTint);
        var flag = FormatUtil.CountryCodeToFlag(Controller.ExitEndpoint?.CountryCode);
        FlagText.Text = string.IsNullOrEmpty(flag) ? "🌐" : flag;
        ExitIpText.Foreground = p.Brush(p.TextPrimary);
        ExitIpText.Text = Controller.IsCheckingIp
            ? "Checking IP…"
            : (string.IsNullOrWhiteSpace(Controller.ExitEndpoint?.IpAddress) ? "Click refresh to check IP" : Controller.ExitEndpoint!.IpAddress);
        ExitLocationText.Foreground = p.Brush(p.TextTertiary);
        var loc = Controller.ExitEndpoint?.LocationLabel() ?? "";
        var isp = Controller.ExitEndpoint?.Isp ?? "";
        var locLine = string.Join(" · ", new[] { loc, isp }.Where(s => !string.IsNullOrWhiteSpace(s)));
        ExitLocationText.Text = string.IsNullOrWhiteSpace(locLine)
            ? (isConnected ? "Protected Exit" : "Direct Network")
            : locLine;

        if (isConnected && Controller.ActiveDelayMs is > 0)
        {
            ActiveDelayPill.Visibility = Visibility.Visible;
            var (bg, fg) = PingColors(Controller.ActiveDelayMs.Value, p);
            ActiveDelayPill.Background = p.Brush(bg);
            ActiveDelayText.Foreground = p.Brush(fg);
            ActiveDelayText.Text = $"{Controller.ActiveDelayMs.Value} ms";
        }
        else
        {
            ActiveDelayPill.Visibility = Visibility.Collapsed;
        }
        RefreshIpButton.IsEnabled = !Controller.IsCheckingIp;

        // Telemetry Card
        TelemetryCard.Background = p.Brush(p.Surface1);
        TelemetryCard.BorderBrush = p.Brush(p.Stroke2);
        TelemetryIcon.Foreground = p.Brush(p.TelemetryDownload);
        TelemetryTitle.Foreground = p.Brush(p.TextPrimary);
        DownLabel.Foreground = p.Brush(p.TextTertiary);
        UpLabel.Foreground = p.Brush(p.TextTertiary);
        SessionLabel.Foreground = p.Brush(p.TextTertiary);

        DownSpeedText.Foreground = p.Brush(p.TelemetryDownload);
        DownSpeedText.Text = $"↓ {FormatUtil.FormatSpeed(Controller.Telemetry.TotalDownBps)}";
        UpSpeedText.Foreground = p.Brush(p.TelemetryUpload);
        UpSpeedText.Text = $"↑ {FormatUtil.FormatSpeed(Controller.Telemetry.TotalUpBps)}";
        SessionBytesText.Foreground = p.Brush(p.TextPrimary);
        SessionBytesText.Text = FormatUtil.FormatBytes(Controller.Telemetry.SessionTotalBytes);

        lock (Controller.DownloadHistory)
        {
            Sparkline.Update(Controller.DownloadHistory, Controller.UploadHistory, p);
        }
        TrafficSplit.Update(
            Controller.Telemetry.SessionProxyTotalBytes,
            Controller.Telemetry.SessionDirectTotalBytes,
            Controller.Telemetry.SessionBlockedBytes,
            p);

        // Quick Configs Card
        ConfigsCard.Background = p.Brush(p.Surface1);
        ConfigsCard.BorderBrush = p.Brush(p.Stroke2);
        var visible = Controller.GetFilteredProfiles();
        ConfigsHeaderTitle.Foreground = p.Brush(p.TextPrimary);
        ConfigsHeaderTitle.Text = $"Available Configs ({visible.Count})";
        ConfigsHeaderSub.Foreground = p.Brush(p.TextTertiary);
        PingAllText.Text = Controller.IsPinging ? "Pinging…" : "Ping";
        PingAllButton.IsEnabled = !Controller.IsPinging && visible.Count > 0;
        FastestButton.IsEnabled = visible.Count > 0;

        EmptyConfigsPanel.Visibility = visible.Count == 0 ? Visibility.Visible : Visibility.Collapsed;
        QuickConfigsList.Children.Clear();
        foreach (var profile in visible.Take(8))
        {
            bool selected = profile.Id == Controller.SelectedProfile?.Id;
            long? ping = Controller.PingResults.TryGetValue(profile.Id, out var ms) ? ms : null;
            QuickConfigsList.Children.Add(BuildQuickConfigRow(profile, selected, ping, p));
        }
    }

    private Border BuildQuickConfigRow(ProfileItem profile, bool selected, long? pingMs, FluentPalette p)
    {
        var row = new Grid { ColumnSpacing = 10 };
        row.ColumnDefinitions.Add(new ColumnDefinition { Width = GridLength.Auto });
        row.ColumnDefinitions.Add(new ColumnDefinition { Width = new GridLength(1, GridUnitType.Star) });
        row.ColumnDefinitions.Add(new ColumnDefinition { Width = GridLength.Auto });

        var indicator = new Border
        {
            Width = 18,
            Height = 18,
            CornerRadius = new CornerRadius(9),
            Background = selected ? p.Brush(p.BrandBg) : p.Brush(Color.FromArgb(0, 0, 0, 0)),
            BorderBrush = p.Brush(selected ? p.BrandBg : p.Stroke1),
            BorderThickness = new Thickness(1.5),
            VerticalAlignment = VerticalAlignment.Center,
            Child = selected ? new FontIcon { Glyph = "\uE73E", FontSize = 10, Foreground = p.Brush(Color.FromArgb(255, 255, 255, 255)) } : null
        };
        Grid.SetColumn(indicator, 0);

        var textStack = new StackPanel { Spacing = 1 };
        textStack.Children.Add(new TextBlock
        {
            Text = profile.DisplayTitle(),
            FontSize = 13,
            FontWeight = Microsoft.UI.Text.FontWeights.SemiBold,
            Foreground = p.Brush(p.TextPrimary),
            TextTrimming = TextTrimming.CharacterEllipsis
        });
        textStack.Children.Add(new TextBlock
        {
            Text = $"{profile.ConfigType.DisplayName()} · {profile.TransportBadge()}",
            FontSize = 11,
            Foreground = p.Brush(p.TextTertiary),
            TextTrimming = TextTrimming.CharacterEllipsis
        });
        Grid.SetColumn(textStack, 1);

        row.Children.Add(indicator);
        row.Children.Add(textStack);

        if (pingMs.HasValue)
        {
            var (bg, fg) = PingColors(pingMs.Value, p);
            var badge = MakePill(pingMs.Value > 0 ? $"{pingMs.Value} ms" : "Timeout", bg, fg);
            badge.VerticalAlignment = VerticalAlignment.Center;
            Grid.SetColumn(badge, 2);
            row.Children.Add(badge);
        }

        var btn = new Button
        {
            Content = row,
            HorizontalAlignment = HorizontalAlignment.Stretch,
            HorizontalContentAlignment = HorizontalAlignment.Stretch,
            Padding = new Thickness(10, 8, 10, 8),
            Background = p.Brush(selected ? p.BrandTint : p.Surface2),
            BorderBrush = p.Brush(selected ? p.BrandBg : p.Stroke2),
            BorderThickness = new Thickness(1),
            CornerRadius = new CornerRadius(8)
        };
        btn.Click += (_, _) => Controller.SelectProfile(profile.Id);

        return new Border { Child = btn };
    }

    private static Border MakePill(string text, Color bg, Color fg) => new()
    {
        Background = new SolidColorBrush(bg),
        CornerRadius = new CornerRadius(10),
        Padding = new Thickness(8, 3, 8, 3),
        Child = new TextBlock
        {
            Text = text,
            FontSize = 11,
            FontWeight = Microsoft.UI.Text.FontWeights.SemiBold,
            Foreground = new SolidColorBrush(fg)
        }
    };

    private static (Color Bg, Color Fg) PingColors(long ms, FluentPalette p) => ms switch
    {
        <= 0 => (p.DangerBg, p.DangerFg),
        < 140 => (p.SuccessBg, p.SuccessFg),
        < 300 => (p.WarningBg, p.WarningFg),
        _ => (p.DangerBg, p.DangerFg)
    };

    private async void ConnectButton_Click(object sender, RoutedEventArgs e) => await Controller.ToggleConnectAsync();
    private async void RefreshIpButton_Click(object sender, RoutedEventArgs e) => await Controller.RefreshExitIpAsync();
    private async void PingAllButton_Click(object sender, RoutedEventArgs e) => await Controller.PingVisibleConfigsAsync();
    private async void FastestButton_Click(object sender, RoutedEventArgs e) => await Controller.PickFastestConfigAsync();

    private async void ImportClipboardButton_Click(object sender, RoutedEventArgs e)
    {
        try
        {
            var data = Clipboard.GetContent();
            if (data.Contains(StandardDataFormats.Text))
            {
                var text = await data.GetTextAsync();
                await Controller.ImportTextAsync(text);
            }
        }
        catch { }
    }

    private async void OpenLogsButton_Click(object sender, RoutedEventArgs e)
    {
        var logs = Controller.CoreService.GetLogsSnapshot();
        var text = logs.Count == 0 ? "No Xray-core logs yet." : string.Join(Environment.NewLine, logs);
        var box = new TextBox
        {
            Text = text,
            IsReadOnly = true,
            AcceptsReturn = true,
            TextWrapping = TextWrapping.Wrap,
            FontFamily = new FontFamily("Cascadia Mono, Consolas"),
            FontSize = 12,
            Height = 360,
            Width = 540
        };
        ScrollViewer.SetVerticalScrollBarVisibility(box, ScrollBarVisibility.Auto);

        var dlg = new ContentDialog
        {
            Title = "Live Core Logs & Diagnostics",
            Content = box,
            PrimaryButtonText = "Copy (Redacted)",
            SecondaryButtonText = "Clear",
            CloseButtonText = "Close",
            XamlRoot = XamlRoot
        };
        var res = await dlg.ShowAsync();
        if (res == ContentDialogResult.Primary)
        {
            var pkg = new DataPackage();
            pkg.SetText(FormatUtil.RedactSecrets(text));
            Clipboard.SetContent(pkg);
            Controller.Notify("Copied logs (secrets redacted).");
        }
        else if (res == ContentDialogResult.Secondary)
        {
            Controller.CoreService.ClearLogs();
        }
    }
}
