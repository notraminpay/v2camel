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

public sealed partial class ConfigsPage : Page
{
    private AppController Controller => App.Controller;

    public ConfigsPage()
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
        var visible = Controller.GetFilteredProfiles(SearchBox.Text);
        CountSubtitle.Text = $"{visible.Count} config(s) · {Controller.Subscriptions.Count} subscription(s)";
        SyncSubsButton.IsEnabled = !Controller.IsSyncingSubs && Controller.Subscriptions.Count > 0;
        PingAllButton.IsEnabled = !Controller.IsPinging && visible.Count > 0;

        // Subscription filter chips + quota
        SubFilterPanel.Children.Clear();
        SubFilterPanel.Children.Add(MakeSubChip("All Configs", "", null, p));
        foreach (var sub in Controller.Subscriptions)
            SubFilterPanel.Children.Add(MakeSubChip(sub.Remarks, sub.Id, sub, p));

        // Profiles list
        ProfilesListPanel.Children.Clear();
        if (visible.Count == 0)
        {
            ProfilesListPanel.Children.Add(new Border
            {
                Background = p.Brush(p.Surface1),
                BorderBrush = p.Brush(p.Stroke2),
                BorderThickness = new Thickness(1),
                CornerRadius = new CornerRadius(10),
                Padding = new Thickness(24),
                Child = new TextBlock
                {
                    Text = "No matching configs. Paste a share link, add a subscription, or create one manually.",
                    Foreground = p.Brush(p.TextTertiary),
                    HorizontalAlignment = HorizontalAlignment.Center
                }
            });
            return;
        }

        foreach (var item in visible)
        {
            bool selected = item.Id == Controller.SelectedProfile?.Id;
            long? ping = Controller.PingResults.TryGetValue(item.Id, out var ms) ? ms : null;
            ProfilesListPanel.Children.Add(BuildProfileCard(item, selected, ping, p));
        }
    }

    private Border MakeSubChip(string title, string subId, SubscriptionItem? sub, FluentPalette p)
    {
        bool active = Controller.SelectedSubFilterId == subId;
        var stack = new StackPanel { Spacing = 4 };
        var top = new StackPanel { Orientation = Orientation.Horizontal, Spacing = 8 };
        top.Children.Add(new TextBlock
        {
            Text = title,
            FontSize = 12,
            FontWeight = Microsoft.UI.Text.FontWeights.SemiBold,
            Foreground = p.Brush(active ? p.BrandFg : p.TextPrimary),
            VerticalAlignment = VerticalAlignment.Center
        });
        if (sub is not null)
        {
            var delBtn = new Button
            {
                Content = new FontIcon { Glyph = "\uE711", FontSize = 10 },
                Padding = new Thickness(4, 2, 4, 2),
                Background = p.Brush(Color.FromArgb(0, 0, 0, 0)),
                BorderThickness = new Thickness(0)
            };
            delBtn.Click += (_, _) => Controller.DeleteSubscription(sub.Id);
            top.Children.Add(delBtn);
        }
        stack.Children.Add(top);

        if (sub?.UsageInfo is { TotalBytes: > 0 } u)
        {
            stack.Children.Add(new ProgressBar
            {
                Value = u.UsageFraction * 100.0,
                Maximum = 100,
                Width = 140,
                Height = 4
            });
            stack.Children.Add(new TextBlock
            {
                Text = $"{FormatUtil.FormatBytes(u.UsedBytes)} / {FormatUtil.FormatBytes(u.TotalBytes)} · {FormatUtil.FormatExpiry(u.ExpireUnixSeconds)}",
                FontSize = 10,
                Foreground = p.Brush(p.TextTertiary)
            });
        }

        var btn = new Button
        {
            Content = stack,
            Padding = new Thickness(12, 6, 12, 6),
            Background = p.Brush(active ? p.BrandTint : p.Surface1),
            BorderBrush = p.Brush(active ? p.BrandBg : p.Stroke2),
            BorderThickness = new Thickness(1),
            CornerRadius = new CornerRadius(8)
        };
        btn.Click += (_, _) =>
        {
            Controller.SelectedSubFilterId = subId;
            Render();
        };
        return new Border { Child = btn };
    }

    private Border BuildProfileCard(ProfileItem item, bool selected, long? pingMs, FluentPalette p)
    {
        var grid = new Grid { ColumnSpacing = 12 };
        grid.ColumnDefinitions.Add(new ColumnDefinition { Width = new GridLength(1, GridUnitType.Star) });
        grid.ColumnDefinitions.Add(new ColumnDefinition { Width = GridLength.Auto });
        grid.ColumnDefinitions.Add(new ColumnDefinition { Width = GridLength.Auto });

        var left = new StackPanel { Spacing = 4 };
        left.Children.Add(new TextBlock
        {
            Text = item.DisplayTitle(),
            FontSize = 14,
            FontWeight = Microsoft.UI.Text.FontWeights.SemiBold,
            Foreground = p.Brush(p.TextPrimary),
            TextTrimming = TextTrimming.CharacterEllipsis
        });

        var badges = new StackPanel { Orientation = Orientation.Horizontal, Spacing = 6 };
        badges.Children.Add(MakeCapsule(item.ConfigType.DisplayName(), p.BrandTint, p.BrandFg));
        badges.Children.Add(MakeCapsule(item.TransportBadge(), p.Surface3, p.TextSecondary));
        badges.Children.Add(new TextBlock
        {
            Text = $"{item.Server}:{item.ServerPort}",
            FontSize = 11,
            Foreground = p.Brush(p.TextTertiary),
            VerticalAlignment = VerticalAlignment.Center
        });
        left.Children.Add(badges);
        Grid.SetColumn(left, 0);

        if (pingMs.HasValue)
        {
            var (bg, fg) = pingMs.Value switch
            {
                <= 0 => (p.DangerBg, p.DangerFg),
                < 140 => (p.SuccessBg, p.SuccessFg),
                < 300 => (p.WarningBg, p.WarningFg),
                _ => (p.DangerBg, p.DangerFg)
            };
            var pingBadge = MakeCapsule(pingMs.Value > 0 ? $"{pingMs.Value} ms" : "Timeout", bg, fg);
            pingBadge.VerticalAlignment = VerticalAlignment.Center;
            Grid.SetColumn(pingBadge, 1);
            grid.Children.Add(pingBadge);
        }

        var actions = new StackPanel { Orientation = Orientation.Horizontal, Spacing = 4, VerticalAlignment = VerticalAlignment.Center };
        var selectBtn = new Button
        {
            Content = selected ? "Active" : "Select",
            Padding = new Thickness(10, 4, 10, 4),
            IsEnabled = !selected
        };
        selectBtn.Click += (_, _) => Controller.SelectProfile(item.Id);

        var copyBtn = new Button { Content = new FontIcon { Glyph = "\uE8C8", FontSize = 13 }, Padding = new Thickness(8, 6, 8, 6) };
        ToolTipService.SetToolTip(copyBtn, "Copy URI");
        copyBtn.Click += (_, _) =>
        {
            var uri = ConfigUriParser.ToUri(item);
            if (!string.IsNullOrEmpty(uri))
            {
                var pkg = new DataPackage();
                pkg.SetText(uri);
                Clipboard.SetContent(pkg);
                Controller.Notify("Copied config URI.");
            }
        };

        var editBtn = new Button { Content = new FontIcon { Glyph = "\uE70F", FontSize = 13 }, Padding = new Thickness(8, 6, 8, 6) };
        ToolTipService.SetToolTip(editBtn, "Edit Config");
        editBtn.Click += async (_, _) => await ShowProfileEditorAsync(item);

        var delBtn = new Button { Content = new FontIcon { Glyph = "\uE74D", FontSize = 13 }, Padding = new Thickness(8, 6, 8, 6) };
        ToolTipService.SetToolTip(delBtn, "Delete");
        delBtn.Click += (_, _) => Controller.DeleteProfile(item.Id);

        actions.Children.Add(selectBtn);
        actions.Children.Add(copyBtn);
        actions.Children.Add(editBtn);
        actions.Children.Add(delBtn);
        Grid.SetColumn(actions, 2);

        grid.Children.Add(left);
        grid.Children.Add(actions);

        return new Border
        {
            Background = p.Brush(selected ? p.BrandTint : p.Surface1),
            BorderBrush = p.Brush(selected ? p.BrandBg : p.Stroke2),
            BorderThickness = new Thickness(1),
            CornerRadius = new CornerRadius(10),
            Padding = new Thickness(14, 10, 14, 10),
            Child = grid
        };
    }

    private static Border MakeCapsule(string text, Color bg, Color fg) => new()
    {
        Background = new SolidColorBrush(bg),
        CornerRadius = new CornerRadius(6),
        Padding = new Thickness(7, 2, 7, 2),
        Child = new TextBlock { Text = text, FontSize = 11, FontWeight = Microsoft.UI.Text.FontWeights.SemiBold, Foreground = new SolidColorBrush(fg) }
    };

    private async Task ShowProfileEditorAsync(ProfileItem? existing)
    {
        var item = existing ?? new ProfileItem { ConfigType = ConfigType.VLESS, ServerPort = 443, Network = "tcp", Security = "tls" };
        var typeCombo = new ComboBox { Header = "Protocol", HorizontalAlignment = HorizontalAlignment.Stretch };
        var editableTypes = new[] { ConfigType.VLESS, ConfigType.VMESS, ConfigType.TROJAN, ConfigType.SHADOWSOCKS, ConfigType.HYSTERIA2, ConfigType.WIREGUARD, ConfigType.SOCKS, ConfigType.HTTP };
        foreach (var t in editableTypes) typeCombo.Items.Add(t.DisplayName());
        typeCombo.SelectedIndex = Math.Max(0, Array.IndexOf(editableTypes, item.ConfigType));

        var remarksBox = new TextBox { Header = "Remarks", Text = item.Remarks };
        var serverBox = new TextBox { Header = "Server Address", Text = item.Server };
        var portBox = new TextBox { Header = "Port", Text = item.ServerPort.ToString() };
        var passBox = new TextBox { Header = "UUID / Password", Text = item.Password };
        var netBox = new TextBox { Header = "Transport (tcp, ws, xhttp, grpc, httpupgrade)", Text = item.Network };
        var secBox = new TextBox { Header = "Security (none, tls, reality)", Text = item.Security ?? "none" };
        var sniBox = new TextBox { Header = "SNI", Text = item.Sni ?? "" };
        var pathBox = new TextBox { Header = "Path / ServiceName", Text = item.Path ?? item.ServiceName ?? "" };
        var hostBox = new TextBox { Header = "Host / Authority", Text = item.Host ?? item.Authority ?? "" };
        var flowBox = new TextBox { Header = "Flow (e.g. xtls-rprx-vision)", Text = item.Flow ?? "" };
        var pbkBox = new TextBox { Header = "REALITY Public Key (pbk)", Text = item.PublicKey ?? "" };
        var sidBox = new TextBox { Header = "REALITY Short ID (sid)", Text = item.ShortId ?? "" };
        var fpBox = new TextBox { Header = "uTLS Fingerprint", Text = item.FingerPrint ?? "chrome" };

        var advPanel = new StackPanel { Spacing = 8 };
        advPanel.Children.Add(netBox);
        advPanel.Children.Add(secBox);
        advPanel.Children.Add(sniBox);
        advPanel.Children.Add(hostBox);
        advPanel.Children.Add(pathBox);
        advPanel.Children.Add(flowBox);
        advPanel.Children.Add(fpBox);
        advPanel.Children.Add(pbkBox);
        advPanel.Children.Add(sidBox);

        var root = new StackPanel { Spacing = 8, Width = 440 };
        root.Children.Add(typeCombo);
        root.Children.Add(remarksBox);
        root.Children.Add(serverBox);
        root.Children.Add(portBox);
        root.Children.Add(passBox);
        root.Children.Add(new Expander { Header = "Advanced Transport & TLS / REALITY", HorizontalAlignment = HorizontalAlignment.Stretch, Content = advPanel });

        var dlg = new ContentDialog
        {
            Title = existing is null ? "Add Manual Config" : "Edit Config",
            Content = new ScrollViewer { Content = root, MaxHeight = 480 },
            PrimaryButtonText = "Save",
            CloseButtonText = "Cancel",
            DefaultButton = ContentDialogButton.Primary,
            XamlRoot = XamlRoot
        };

        if (await dlg.ShowAsync() == ContentDialogResult.Primary)
        {
            var chosenType = editableTypes[Math.Max(0, typeCombo.SelectedIndex)];
            var net = EnumExtensions.ParseNetworkWire(netBox.Text).WireValue();
            var sec = secBox.Text.Trim().ToLowerInvariant();
            var updated = item with
            {
                ConfigType = chosenType,
                Remarks = remarksBox.Text.Trim(),
                Server = serverBox.Text.Trim(),
                ServerPort = int.TryParse(portBox.Text, out var port) && port > 0 ? port : 443,
                Password = passBox.Text.Trim(),
                Network = net,
                Security = sec is "tls" or "reality" ? sec : null,
                Sni = string.IsNullOrWhiteSpace(sniBox.Text) ? null : sniBox.Text.Trim(),
                Host = net == "grpc" ? null : (string.IsNullOrWhiteSpace(hostBox.Text) ? null : hostBox.Text.Trim()),
                Authority = net == "grpc" ? (string.IsNullOrWhiteSpace(hostBox.Text) ? null : hostBox.Text.Trim()) : null,
                Path = net == "grpc" ? null : (string.IsNullOrWhiteSpace(pathBox.Text) ? null : pathBox.Text.Trim()),
                ServiceName = net == "grpc" ? (string.IsNullOrWhiteSpace(pathBox.Text) ? null : pathBox.Text.Trim()) : null,
                Flow = string.IsNullOrWhiteSpace(flowBox.Text) ? null : flowBox.Text.Trim(),
                FingerPrint = string.IsNullOrWhiteSpace(fpBox.Text) ? null : fpBox.Text.Trim(),
                PublicKey = string.IsNullOrWhiteSpace(pbkBox.Text) ? null : pbkBox.Text.Trim(),
                ShortId = string.IsNullOrWhiteSpace(sidBox.Text) ? null : sidBox.Text.Trim()
            };
            Controller.SaveProfile(updated);
        }
    }

    private async void ImportClipboard_Click(object sender, RoutedEventArgs e)
    {
        try
        {
            var data = Clipboard.GetContent();
            if (data.Contains(StandardDataFormats.Text))
                await Controller.ImportTextAsync(await data.GetTextAsync());
        }
        catch { }
    }

    private async void AddSubscription_Click(object sender, RoutedEventArgs e)
    {
        var remarksBox = new TextBox { Header = "Name", PlaceholderText = "My Subscription" };
        var urlBox = new TextBox { Header = "Subscription URL", PlaceholderText = "https://..." };
        var panel = new StackPanel { Spacing = 10, Width = 400 };
        panel.Children.Add(remarksBox);
        panel.Children.Add(urlBox);

        var dlg = new ContentDialog
        {
            Title = "Add Subscription",
            Content = panel,
            PrimaryButtonText = "Add & Sync",
            CloseButtonText = "Cancel",
            DefaultButton = ContentDialogButton.Primary,
            XamlRoot = XamlRoot
        };
        if (await dlg.ShowAsync() == ContentDialogResult.Primary && !string.IsNullOrWhiteSpace(urlBox.Text))
            await Controller.AddAndSyncSubscriptionAsync(remarksBox.Text, urlBox.Text);
    }

    private async void AddManual_Click(object sender, RoutedEventArgs e) => await ShowProfileEditorAsync(null);
    private async void SyncSubs_Click(object sender, RoutedEventArgs e) => await Controller.SyncAllSubscriptionsAsync();
    private async void PingAll_Click(object sender, RoutedEventArgs e) => await Controller.PingVisibleConfigsAsync();
    private void SortByPing_Click(object sender, RoutedEventArgs e) => Controller.SortProfilesByPing();
    private void RemoveDuplicates_Click(object sender, RoutedEventArgs e) => Controller.RemoveDuplicateProfiles();
    private void RemoveUnreachable_Click(object sender, RoutedEventArgs e) => Controller.RemoveUnreachableProfiles();
    private void SearchBox_TextChanged(object sender, TextChangedEventArgs e) => Render();
}
