using Microsoft.UI.Xaml;
using Microsoft.UI.Xaml.Controls;
using V2Camel.Windows.Models;
using V2Camel.Windows.Services;
using V2Camel.Windows.Themes;

namespace V2Camel.Windows.Views;

public sealed partial class SpeedTestPage : Page
{
    private CancellationTokenSource? _cts;
    private SpeedTestRoute _route = SpeedTestRoute.RealNet;
    private bool _running;

    public SpeedTestPage()
    {
        InitializeComponent();
        Loaded += (_, _) =>
        {
            ApplyTheme();
            ActualThemeChanged += (_, _) => ApplyTheme();
        };
        Unloaded += (_, _) => _cts?.Cancel();
    }

    private void ApplyTheme()
    {
        var p = FluentPalette.Resolve(App.Controller.Settings.ThemePreference, ActualTheme);
        foreach (var b in new[] { GaugeCard, PingCard, JitterCard, DlCard, UlCard })
        {
            b.Background = p.Brush(p.Surface1);
            b.BorderBrush = p.Brush(p.Stroke2);
        }
        PhaseTag.Foreground = p.Brush(p.BrandFg);
        DlValText.Foreground = p.Brush(p.TelemetryDownload);
        UlValText.Foreground = p.Brush(p.TelemetryUpload);
    }

    private void RouteSelector_SelectionChanged(object sender, SelectionChangedEventArgs e)
    {
        if (ServerSubtitle is null) return;
        _route = RouteSelector.SelectedIndex == 1 ? SpeedTestRoute.IranAccess : SpeedTestRoute.RealNet;
        var (name, host) = SpeedTestService.DefaultServerPreview(_route);
        ServerSubtitle.Text = $"{name} · {host}";
    }

    private async void StartStopButton_Click(object sender, RoutedEventArgs e)
    {
        if (_running)
        {
            _cts?.Cancel();
            return;
        }

        _running = true;
        RouteSelector.IsEnabled = false;
        StartStopButton.Content = "Cancel Test";
        _cts = new CancellationTokenSource();

        try
        {
            bool useProxy = App.Controller.ConnectionState == ConnectionState.CONNECTED;
            await SpeedTestService.RunTestAsync(
                _route,
                viaLocalProxy: useProxy,
                httpPort: App.Controller.Settings.HttpPort,
                onProgress: prog => DispatcherQueue.TryEnqueue(() => RenderProgress(prog)),
                ct: _cts.Token);
        }
        catch (OperationCanceledException)
        {
            PhaseTag.Text = "CANCELLED";
            PhaseDesc.Text = "Speed test cancelled.";
            PhaseProgress.Value = 0;
        }
        finally
        {
            _running = false;
            RouteSelector.IsEnabled = true;
            StartStopButton.Content = "Start Speed Test";
        }
    }

    private void RenderProgress(SpeedTestProgress prog)
    {
        ServerSubtitle.Text = $"{prog.ServerName} · {prog.ServerHost}";
        PhaseTag.Text = prog.Phase.ToString().ToUpperInvariant();
        PhaseDesc.Text = prog.ErrorMessage ?? prog.Phase switch
        {
            SpeedTestPhase.SelectingServer => "Selecting best server…",
            SpeedTestPhase.Ping => "Measuring latency & jitter…",
            SpeedTestPhase.Download => "Testing download speed (4 streams)…",
            SpeedTestPhase.Upload => "Testing upload speed (2 streams)…",
            SpeedTestPhase.Completed => "Speed test completed",
            _ => "Ready"
        };
        LiveMbpsText.Text = $"{prog.CurrentMbps:0.00}";
        PhaseProgress.Value = prog.PhaseProgress * 100.0;

        PingValText.Text = prog.PingMs.HasValue ? $"{prog.PingMs:0.0} ms" : "—";
        JitterValText.Text = prog.JitterMs.HasValue ? $"{prog.JitterMs:0.0} ms" : "—";
        DlValText.Text = prog.DownloadMbps.HasValue ? $"{prog.DownloadMbps:0.00} Mbps" : "—";
        DlPeakText.Text = prog.DownloadPeakMbps.HasValue ? $"Peak {prog.DownloadPeakMbps:0.00} Mbps" : "";
        UlValText.Text = prog.UploadMbps.HasValue ? $"{prog.UploadMbps:0.00} Mbps" : "—";
        UlPeakText.Text = prog.UploadPeakMbps.HasValue ? $"Peak {prog.UploadPeakMbps:0.00} Mbps" : "";
    }
}
