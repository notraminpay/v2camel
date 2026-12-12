using Microsoft.UI.Xaml;
using Microsoft.Windows.AppLifecycle;
using V2Camel.Windows.Services;
using Windows.ApplicationModel.Activation;
using LaunchActivatedEventArgs = Microsoft.UI.Xaml.LaunchActivatedEventArgs;

namespace V2Camel.Windows;

public partial class App : Application
{
    public static AppController Controller { get; } = new();
    private Window? _window;

    public App()
    {
        InitializeComponent();
        AppDomain.CurrentDomain.ProcessExit += (_, _) => Controller.Dispose();
    }

    protected override void OnLaunched(LaunchActivatedEventArgs args)
    {
        _window = new MainWindow();
        _window.Activate();

        // Handle v2camel:// or v2rayng:// protocol launch arguments if present
        try
        {
            var activated = AppInstance.GetCurrent().GetActivatedEventArgs();
            if (activated.Kind == ExtendedActivationKind.Protocol &&
                activated.Data is IProtocolActivatedEventArgs proto &&
                proto.Uri is not null)
            {
                var q = Core.ConfigUriParser.ParseQueryParams(proto.Uri.Query);
                if (q.TryGetValue("url", out var importUrl) && !string.IsNullOrWhiteSpace(importUrl))
                    _ = Controller.ImportTextAsync(importUrl);
            }
        }
        catch { }
    }
}
