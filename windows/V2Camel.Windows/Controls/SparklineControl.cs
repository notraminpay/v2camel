using Microsoft.UI.Xaml;
using Microsoft.UI.Xaml.Controls;
using Microsoft.UI.Xaml.Media;
using Microsoft.UI.Xaml.Shapes;
using V2Camel.Windows.Themes;
using Windows.Foundation;
using Windows.UI;

namespace V2Camel.Windows.Controls;

/// <summary>
/// Lightweight native WinUI 3 dual-series throughput sparkline (Download + Upload).
/// </summary>
public sealed class SparklineControl : UserControl
{
    private readonly Canvas _canvas = new() { Height = 64 };
    private IReadOnlyList<long> _down = [];
    private IReadOnlyList<long> _up = [];
    private FluentPalette _palette = FluentPalette.Light;

    public SparklineControl()
    {
        Height = 64;
        Content = _canvas;
        SizeChanged += (_, _) => Redraw();
    }

    public void Update(IReadOnlyList<long> download, IReadOnlyList<long> upload, FluentPalette palette)
    {
        _down = [.. download];
        _up = [.. upload];
        _palette = palette;
        Redraw();
    }

    private void Redraw()
    {
        _canvas.Children.Clear();
        double w = ActualWidth > 10 ? ActualWidth : 360;
        double h = 64;

        // Subtle baseline grid
        var gridBrush = new SolidColorBrush(Color.FromArgb(40, _palette.Stroke1.R, _palette.Stroke1.G, _palette.Stroke1.B));
        for (int i = 1; i <= 2; i++)
        {
            double y = h * i / 3.0;
            _canvas.Children.Add(new Line { X1 = 0, Y1 = y, X2 = w, Y2 = y, Stroke = gridBrush, StrokeThickness = 1 });
        }

        long maxVal = Math.Max(1024, Math.Max(_down.DefaultIfEmpty(0).Max(), _up.DefaultIfEmpty(0).Max()));
        DrawSeries(_down, maxVal, w, h, _palette.TelemetryDownload, fillArea: true);
        DrawSeries(_up, maxVal, w, h, _palette.TelemetryUpload, fillArea: false);
    }

    private void DrawSeries(IReadOnlyList<long> data, long maxVal, double w, double h, Color color, bool fillArea)
    {
        if (data.Count < 2) return;
        double step = w / (data.Count - 1);
        var pts = new PointCollection();

        for (int i = 0; i < data.Count; i++)
        {
            double norm = Math.Clamp((double)data[i] / maxVal, 0, 1);
            double x = i * step;
            double y = h - 4 - norm * (h - 10);
            pts.Add(new Point(x, y));
        }

        if (fillArea)
        {
            var areaPts = new PointCollection();
            areaPts.Add(new Point(0, h));
            foreach (var p in pts) areaPts.Add(p);
            areaPts.Add(new Point(w, h));
            _canvas.Children.Add(new Polygon
            {
                Points = areaPts,
                Fill = new LinearGradientBrush
                {
                    StartPoint = new Point(0, 0),
                    EndPoint = new Point(0, 1),
                    GradientStops =
                    {
                        new GradientStop { Color = Color.FromArgb(65, color.R, color.G, color.B), Offset = 0 },
                        new GradientStop { Color = Color.FromArgb(0, color.R, color.G, color.B), Offset = 1 }
                    }
                }
            });
        }

        _canvas.Children.Add(new Polyline
        {
            Points = pts,
            Stroke = new SolidColorBrush(color),
            StrokeThickness = 2,
            StrokeLineJoin = PenLineJoin.Round
        });
    }
}
