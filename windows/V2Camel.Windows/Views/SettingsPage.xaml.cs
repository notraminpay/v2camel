using Microsoft.UI.Xaml;
using Microsoft.UI.Xaml.Controls;
using V2Camel.Windows.Models;
using V2Camel.Windows.Services;
using V2Camel.Windows.Themes;

namespace V2Camel.Windows.Views;

public sealed partial class SettingsPage : Page
{
    private bool _loading;
    private AppController Controller => App.Controller;

    public SettingsPage()
    {
        InitializeComponent();
        Loaded += (_, _) =>
        {
            Controller.StateChanged += OnStateChanged;
            ActualThemeChanged += (_, _) => ApplyTheme();
            SyncFromSettings();
            ApplyTheme();
        };
        Unloaded += (_, _) => Controller.StateChanged -= OnStateChanged;
    }

    private void OnStateChanged() => DispatcherQueue.TryEnqueue(() =>
    {
        XrayStatusText.Text = Controller.XrayVersion;
        ApplyTheme();
    });

    private void ApplyTheme()
    {
        var p = FluentPalette.Resolve(Controller.Settings.ThemePreference, ActualTheme);
        foreach (var b in new[] { CardAppearance, CardEngine, CardRouting, CardPerf })
        {
            b.Background = p.Brush(p.Surface1);
            b.BorderBrush = p.Brush(p.Stroke2);
        }
    }

    private void SyncFromSettings()
    {
        _loading = true;
        var s = Controller.Settings;
        ThemeCombo.SelectedIndex = (int)s.ThemePreference;
        RunModeCombo.SelectedIndex = (int)s.RunMode;
        RoutingCombo.SelectedIndex = (int)s.RoutingPreset;
        RoutingSubtitle.Text = s.RoutingPreset.Subtitle();
        SocksPortBox.Value = s.SocksPort;
        HttpPortBox.Value = s.HttpPort;
        ApiPortBox.Value = s.ApiPort;
        AllowLanToggle.IsOn = s.AllowLan;
        Ipv6Toggle.IsOn = s.Ipv6Enabled;
        RemoteDnsBox.Text = s.RemoteDns;
        DomesticDnsBox.Text = s.DomesticDns;
        SniffingToggle.IsOn = s.SniffingEnabled;
        FakeDnsToggle.IsOn = s.FakeDnsEnabled;
        FragmentToggle.IsOn = s.FragmentEnabled;
        MuxToggle.IsOn = s.MuxEnabled;
        XrayStatusText.Text = Controller.XrayVersion;
        _loading = false;
    }

    private void ThemeCombo_SelectionChanged(object sender, SelectionChangedEventArgs e)
    {
        if (_loading || ThemeCombo.SelectedIndex < 0) return;
        Controller.UpdateSettings(s => s with { ThemePreference = (ThemePreference)ThemeCombo.SelectedIndex });
    }

    private void RunModeCombo_SelectionChanged(object sender, SelectionChangedEventArgs e)
    {
        if (_loading || RunModeCombo.SelectedIndex < 0) return;
        Controller.UpdateSettings(s => s with { RunMode = (WindowsRunMode)RunModeCombo.SelectedIndex });
    }

    private void RoutingCombo_SelectionChanged(object sender, SelectionChangedEventArgs e)
    {
        if (_loading || RoutingCombo.SelectedIndex < 0) return;
        var preset = (RoutingPreset)RoutingCombo.SelectedIndex;
        RoutingSubtitle.Text = preset.Subtitle();
        Controller.UpdateRoutingPreset(preset);
    }

    private void Ports_ValueChanged(NumberBox sender, NumberBoxValueChangedEventArgs args)
    {
        if (_loading || double.IsNaN(SocksPortBox.Value) || double.IsNaN(HttpPortBox.Value) || double.IsNaN(ApiPortBox.Value)) return;
        Controller.UpdateSettings(s => s with
        {
            SocksPort = (int)SocksPortBox.Value,
            HttpPort = (int)HttpPortBox.Value,
            ApiPort = (int)ApiPortBox.Value
        });
    }

    private void Toggles_Changed(object sender, RoutedEventArgs e)
    {
        if (_loading) return;
        Controller.UpdateSettings(s => s with
        {
            AllowLan = AllowLanToggle.IsOn,
            Ipv6Enabled = Ipv6Toggle.IsOn,
            SniffingEnabled = SniffingToggle.IsOn,
            FakeDnsEnabled = FakeDnsToggle.IsOn,
            FragmentEnabled = FragmentToggle.IsOn,
            MuxEnabled = MuxToggle.IsOn
        });
    }

    private void DnsBoxes_LostFocus(object sender, RoutedEventArgs e)
    {
        if (_loading) return;
        Controller.UpdateSettings(s => s with
        {
            RemoteDns = string.IsNullOrWhiteSpace(RemoteDnsBox.Text) ? AppConstants.DefaultRemoteDns : RemoteDnsBox.Text.Trim(),
            DomesticDns = string.IsNullOrWhiteSpace(DomesticDnsBox.Text) ? AppConstants.DefaultDomesticDns : DomesticDnsBox.Text.Trim()
        });
    }

    private async void DownloadXrayButton_Click(object sender, RoutedEventArgs e)
    {
        DownloadXrayButton.IsEnabled = false;
        DownloadXrayButton.Content = "Downloading…";
        var prog = new Progress<string>(msg => DispatcherQueue.TryEnqueue(() => XrayStatusText.Text = msg));
        var (ok, msg) = await Controller.CoreService.DownloadLatestXrayAsync(prog);
        Controller.Notify(msg, isError: !ok);
        await Controller.RefreshXrayVersionAsync();
        DownloadXrayButton.Content = "Download Xray-core";
        DownloadXrayButton.IsEnabled = true;
    }
}
