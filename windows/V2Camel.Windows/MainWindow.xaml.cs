using Microsoft.UI.Windowing;
using Microsoft.UI.Xaml;
using Microsoft.UI.Xaml.Controls;
using Microsoft.UI.Xaml.Media;
using V2Camel.Windows.Models;
using V2Camel.Windows.Themes;
using V2Camel.Windows.Views;
using Windows.Graphics;

namespace V2Camel.Windows;

public sealed partial class MainWindow : Window
{
    public MainWindow()
    {
        InitializeComponent();
        ExtendsContentIntoTitleBar = true;
        SetTitleBar(AppTitleBar);

        AppWindow.Resize(new SizeInt32(1060, 740));
        try { AppWindow.SetIcon(Path.Combine(AppContext.BaseDirectory, "Assets", "V2Camel.ico")); } catch { }

        ApplyTheme(App.Controller.Settings.ThemePreference);
        App.Controller.ThemeChanged += pref => DispatcherQueue.TryEnqueue(() => ApplyTheme(pref));
        App.Controller.NotificationRequested += (msg, isErr) => DispatcherQueue.TryEnqueue(() => ShowInfoBar(msg, isErr));

        Closed += (_, _) => App.Controller.Dispose();

        NavView.SelectedItem = NavView.MenuItems[0];
        ContentFrame.Navigate(typeof(HomePage));
    }

    private void ApplyTheme(ThemePreference pref)
    {
        RootGrid.RequestedTheme = pref switch
        {
            ThemePreference.DARK => ElementTheme.Dark,
            ThemePreference.LIGHT or ThemePreference.SHOTORI => ElementTheme.Light,
            _ => ElementTheme.Default
        };

        if (pref == ThemePreference.SHOTORI)
            RootGrid.Background = new SolidColorBrush(FluentPalette.Shotori.Surface2);
        else
            RootGrid.Background = null; // Let native Windows 11 Mica shine through!
    }

    private void ShowInfoBar(string message, bool isError)
    {
        AppInfoBar.Severity = isError ? InfoBarSeverity.Error : InfoBarSeverity.Informational;
        AppInfoBar.Title = isError ? "V2Camel" : "Notice";
        AppInfoBar.Message = message;
        AppInfoBar.IsOpen = true;
    }

    private void NavView_SelectionChanged(NavigationView sender, NavigationViewSelectionChangedEventArgs args)
    {
        if (args.SelectedItemContainer?.Tag is not string tag) return;
        var pageType = tag switch
        {
            "home" => typeof(HomePage),
            "configs" => typeof(ConfigsPage),
            "speedtest" => typeof(SpeedTestPage),
            "settings" => typeof(SettingsPage),
            "about" => typeof(AboutPage),
            _ => typeof(HomePage)
        };
        if (ContentFrame.CurrentSourcePageType != pageType)
            ContentFrame.Navigate(pageType);
    }
}
