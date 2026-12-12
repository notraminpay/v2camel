using System.Diagnostics;
using System.Runtime.InteropServices;
using Microsoft.UI.Xaml;
using Microsoft.UI.Xaml.Controls;
using V2Camel.Windows.Models;
using V2Camel.Windows.Themes;
using Windows.ApplicationModel.DataTransfer;

namespace V2Camel.Windows.Views;

public sealed partial class AboutPage : Page
{
    public AboutPage()
    {
        InitializeComponent();
        Loaded += (_, _) =>
        {
            ApplyTheme();
            CoreVersionText.Text = $"Xray-core: {App.Controller.XrayVersion}";
            ActualThemeChanged += (_, _) => ApplyTheme();
        };
    }

    private void ApplyTheme()
    {
        var p = FluentPalette.Resolve(App.Controller.Settings.ThemePreference, ActualTheme);
        AboutHero.Background = p.Brush(p.Surface1);
        AboutHero.BorderBrush = p.Brush(p.Stroke2);
        DiagCard.Background = p.Brush(p.Surface1);
        DiagCard.BorderBrush = p.Brush(p.Stroke2);
    }

    private void CopyDiag_Click(object sender, RoutedEventArgs e)
    {
        var c = App.Controller;
        var summary =
            $"V2Camel Windows v{AppConstants.AppVersion}\n" +
            $"OS: {RuntimeInformation.OSDescription} ({RuntimeInformation.ProcessArchitecture})\n" +
            $"Xray-core: {c.XrayVersion}\n" +
            $"RunMode: {c.Settings.RunMode}\n" +
            $"Routing: {c.Settings.RoutingPreset}\n" +
            $"Profiles: {c.Profiles.Count} | Subscriptions: {c.Subscriptions.Count}\n" +
            $"State: {c.ConnectionState}";
        var pkg = new DataPackage();
        pkg.SetText(summary);
        Clipboard.SetContent(pkg);
        c.Notify("Diagnostic summary copied.");
    }

    private void OpenDataFolder_Click(object sender, RoutedEventArgs e)
    {
        try
        {
            Process.Start(new ProcessStartInfo
            {
                FileName = App.Controller.Storage.DataDirectory,
                UseShellExecute = true
            });
        }
        catch { }
    }
}
