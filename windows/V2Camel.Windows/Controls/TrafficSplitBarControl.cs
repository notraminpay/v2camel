using Microsoft.UI.Xaml;
using Microsoft.UI.Xaml.Controls;
using Microsoft.UI.Xaml.Media;
using V2Camel.Windows.Core;
using V2Camel.Windows.Themes;

namespace V2Camel.Windows.Controls;

public sealed class TrafficSplitBarControl : UserControl
{
    private readonly Grid _barGrid = new() { Height = 6, CornerRadius = new CornerRadius(3) };
    private readonly Border _proxySeg = new();
    private readonly Border _directSeg = new();
    private readonly Border _blockSeg = new();
    private readonly TextBlock _legend = new() { FontSize = 11, Margin = new Thickness(0, 6, 0, 0) };

    public TrafficSplitBarControl()
    {
        _barGrid.ColumnDefinitions.Add(new ColumnDefinition { Width = new GridLength(1, GridUnitType.Star) });
        _barGrid.ColumnDefinitions.Add(new ColumnDefinition { Width = new GridLength(0, GridUnitType.Star) });
        _barGrid.ColumnDefinitions.Add(new ColumnDefinition { Width = new GridLength(0, GridUnitType.Star) });

        Grid.SetColumn(_proxySeg, 0);
        Grid.SetColumn(_directSeg, 1);
        Grid.SetColumn(_blockSeg, 2);

        _barGrid.Children.Add(_proxySeg);
        _barGrid.Children.Add(_directSeg);
        _barGrid.Children.Add(_blockSeg);

        var stack = new StackPanel();
        stack.Children.Add(_barGrid);
        stack.Children.Add(_legend);
        Content = stack;
    }

    public void Update(long proxyBytes, long directBytes, long blockedBytes, FluentPalette palette)
    {
        long total = proxyBytes + directBytes + blockedBytes;
        _barGrid.Background = new SolidColorBrush(palette.Surface3);
        _proxySeg.Background = new SolidColorBrush(palette.TelemetryDownload);
        _directSeg.Background = new SolidColorBrush(palette.TelemetryDirect);
        _blockSeg.Background = new SolidColorBrush(palette.TelemetryBlocked);
        _legend.Foreground = new SolidColorBrush(palette.TextTertiary);

        if (total <= 0)
        {
            _barGrid.ColumnDefinitions[0].Width = new GridLength(0, GridUnitType.Star);
            _barGrid.ColumnDefinitions[1].Width = new GridLength(0, GridUnitType.Star);
            _barGrid.ColumnDefinitions[2].Width = new GridLength(0, GridUnitType.Star);
            _legend.Text = "Proxy 0 B  ·  Direct 0 B  ·  Blocked 0 B";
            return;
        }

        _barGrid.ColumnDefinitions[0].Width = new GridLength(Math.Max(0.01, (double)proxyBytes / total), GridUnitType.Star);
        _barGrid.ColumnDefinitions[1].Width = new GridLength(Math.Max(0.0, (double)directBytes / total), GridUnitType.Star);
        _barGrid.ColumnDefinitions[2].Width = new GridLength(Math.Max(0.0, (double)blockedBytes / total), GridUnitType.Star);
        _legend.Text = $"Proxy {FormatUtil.FormatBytes(proxyBytes)}  ·  Direct {FormatUtil.FormatBytes(directBytes)}  ·  Blocked {FormatUtil.FormatBytes(blockedBytes)}";
    }
}
