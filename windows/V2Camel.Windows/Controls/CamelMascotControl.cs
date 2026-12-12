using System.Diagnostics;
using Microsoft.UI;
using Microsoft.UI.Xaml;
using Microsoft.UI.Xaml.Controls;
using Microsoft.UI.Xaml.Media;
using Microsoft.UI.Xaml.Shapes;
using V2Camel.Windows.Models;
using V2Camel.Windows.Themes;
using Windows.Foundation;
using Windows.UI;
using PathShape = Microsoft.UI.Xaml.Shapes.Path;

namespace V2Camel.Windows.Controls;

/// <summary>
/// Pure native WinUI 3 vector mascot for V2Camel (zero external dependencies):
/// - DISCONNECTED: Sitting Camel (folded legs, calm resting silhouette with gentle breath)
/// - CONNECTING / DISCONNECTING: Standing Camel (alert upright posture with Fluent pulse ring)
/// - CONNECTED: Walking Camel (smooth 4-leg stride + desert dune horizon scroll + breeze streaks)
/// </summary>
public sealed class CamelMascotControl : UserControl
{
    private readonly Canvas _canvas = new() { Width = 220, Height = 124 };
    private readonly Stopwatch _clock = Stopwatch.StartNew();
    private ConnectionState _state = ConnectionState.DISCONNECTED;
    private FluentPalette _palette = FluentPalette.Light;
    private bool _subscribed;

    public CamelMascotControl()
    {
        Width = 220;
        Height = 124;
        Content = _canvas;
        Loaded += (_, _) => StartAnimation();
        Unloaded += (_, _) => StopAnimation();
    }

    public void Update(ConnectionState state, FluentPalette palette)
    {
        _state = state;
        _palette = palette;
        RenderFrame();
    }

    private void StartAnimation()
    {
        if (_subscribed) return;
        _subscribed = true;
        CompositionTarget.Rendering += OnRendering;
        RenderFrame();
    }

    private void StopAnimation()
    {
        if (!_subscribed) return;
        _subscribed = false;
        CompositionTarget.Rendering -= OnRendering;
    }

    private void OnRendering(object? sender, object e) => RenderFrame();

    private void RenderFrame()
    {
        _canvas.Children.Clear();

        double w = 220, h = 124;
        double groundY = h * 0.84;
        double t = _clock.Elapsed.TotalSeconds;

        double walkPhase = (t / 0.90) * (2.0 * Math.PI);
        double breath = 0.5 - 0.5 * Math.Cos((t / 2.2) * Math.PI * 2.0);
        double pulse = 0.25 + 0.75 * ((t % 1.1) / 1.1);

        Color bodyColor = _state switch
        {
            ConnectionState.CONNECTED => _palette.CamelConnected,
            ConnectionState.CONNECTING or ConnectionState.DISCONNECTING => _palette.CamelConnecting,
            _ => _palette.CamelIdle
        };
        Color haloColor = _state switch
        {
            ConnectionState.CONNECTED => _palette.SuccessFg,
            ConnectionState.CONNECTING or ConnectionState.DISCONNECTING => _palette.WarningFg,
            _ => _palette.Stroke1
        };
        Color duneColor = _palette.CamelDune;

        double cx = w * 0.50;
        double cy = h * 0.48;

        // 1. Background Fluent Aura / Pulse Ring
        if (_state is ConnectionState.CONNECTING or ConnectionState.DISCONNECTING)
        {
            AddCircle(cx, cy, h * (0.28 + pulse * 0.30), WithAlpha(haloColor, (byte)((1.0 - pulse) * 72)));
            AddCircle(cx, cy, h * 0.36, WithAlpha(haloColor, 26));
        }
        else if (_state == ConnectionState.CONNECTED)
        {
            AddCircle(cx, cy, h * 0.42, WithAlpha(haloColor, 28));
            double shift = ((walkPhase % (2 * Math.PI)) / (2 * Math.PI)) * (w * 0.16);
            var streakBrush = new SolidColorBrush(WithAlpha(bodyColor, 62));
            AddLine(w * 0.10 - shift * 0.4, h * 0.38, w * 0.22 - shift * 0.4, h * 0.38, streakBrush, 2.2);
            AddLine(w * 0.06 - shift * 0.6, h * 0.50, w * 0.16 - shift * 0.6, h * 0.50, streakBrush, 1.8);
        }
        else
        {
            AddCircle(cx, cy + h * 0.06, h * 0.36, WithAlpha(duneColor, 115));
        }

        // 2. Desert Dune Horizon
        DrawDuneHorizon(w, groundY, duneColor, _state == ConnectionState.CONNECTED ? walkPhase : 0.0);

        // 3. Camel Pose
        switch (_state)
        {
            case ConnectionState.DISCONNECTED:
                DrawSittingCamel(w, h, groundY, bodyColor, breath);
                break;
            case ConnectionState.CONNECTING:
            case ConnectionState.DISCONNECTING:
                DrawStandingCamel(w, h, groundY, bodyColor, breath);
                break;
            case ConnectionState.CONNECTED:
                DrawWalkingCamel(w, h, groundY, bodyColor, walkPhase);
                break;
        }
    }

    private void DrawDuneHorizon(double w, double groundY, Color color, double phase)
    {
        double shift = Math.Sin(phase) * (w * 0.015);
        var fig = new PathFigure { StartPoint = new Point(w * 0.06, groundY + 4), IsClosed = false };
        fig.Segments.Add(new QuadraticBezierSegment { Point1 = new Point(w * 0.30 + shift, groundY - 7), Point2 = new Point(w * 0.54, groundY + 1) });
        fig.Segments.Add(new QuadraticBezierSegment { Point1 = new Point(w * 0.76 - shift, groundY + 6), Point2 = new Point(w * 0.94, groundY + 2) });
        var geo = new PathGeometry();
        geo.Figures.Add(fig);
        _canvas.Children.Add(new PathShape
        {
            Data = geo,
            Stroke = new SolidColorBrush(color),
            StrokeThickness = 3,
            StrokeStartLineCap = PenLineCap.Round,
            StrokeEndLineCap = PenLineCap.Round
        });
    }

    private void DrawSittingCamel(double w, double h, double groundY, Color color, double breath)
    {
        double breatheOffset = breath * 1.8;
        double baseY = groundY - 2;
        var legBrush = new SolidColorBrush(WithAlpha(color, 218));

        var g = new PathGeometry();
        var rear = new PathFigure { StartPoint = new Point(w * 0.34, baseY - 12), IsClosed = false };
        rear.Segments.Add(new LineSegment { Point = new Point(w * 0.30, baseY - 2) });
        rear.Segments.Add(new LineSegment { Point = new Point(w * 0.42, baseY) });
        var front = new PathFigure { StartPoint = new Point(w * 0.57, baseY - 11), IsClosed = false };
        front.Segments.Add(new LineSegment { Point = new Point(w * 0.62, baseY - 2) });
        front.Segments.Add(new LineSegment { Point = new Point(w * 0.52, baseY) });
        g.Figures.Add(rear);
        g.Figures.Add(front);

        _canvas.Children.Add(new PathShape
        {
            Data = g,
            Stroke = legBrush,
            StrokeThickness = 4.2,
            StrokeStartLineCap = PenLineCap.Round,
            StrokeEndLineCap = PenLineCap.Round,
            StrokeLineJoin = PenLineJoin.Round
        });

        DrawCamelBodyAndHead(w * 0.28, baseY - 8 - breatheOffset, Math.Min(w / 196.0, h / 112.0), color, breatheOffset * 0.5);
    }

    private void DrawStandingCamel(double w, double h, double groundY, Color color, double breath)
    {
        double bellyY = groundY - 29 - (breath * 1.0);
        var frontBrush = new SolidColorBrush(color);
        var backBrush = new SolidColorBrush(WithAlpha(color, 174));

        AddLine(w * 0.37, bellyY + 2, w * 0.36, groundY, backBrush, 4.5);
        AddLine(w * 0.58, bellyY + 2, w * 0.59, groundY, backBrush, 4.5);
        AddLine(w * 0.33, bellyY, w * 0.33, groundY, frontBrush, 4.5);
        AddLine(w * 0.55, bellyY, w * 0.55, groundY, frontBrush, 4.5);

        DrawCamelBodyAndHead(w * 0.27, bellyY, Math.Min(w / 196.0, h / 112.0), color, -1.5 + breath * 1.2);
    }

    private void DrawWalkingCamel(double w, double h, double groundY, Color color, double phase)
    {
        double bob = Math.Abs(Math.Sin(phase)) * 2.2;
        double bellyY = groundY - 29 - bob;
        double stride = 9.5;
        double lift = 4.5;

        var frontBrush = new SolidColorBrush(color);
        var backBrush = new SolidColorBrush(WithAlpha(color, 166));
        double s1 = Math.Sin(phase);
        double s2 = Math.Sin(phase + Math.PI);

        void DrawLeg(double hipX, double swing, Brush brush)
        {
            double footX = hipX + swing * stride;
            double footY = groundY - Math.Max(0, -swing) * lift;
            double kneeX = (hipX + footX) * 0.5 + swing * 2.0;
            double kneeY = (bellyY + footY) * 0.5;
            var fig = new PathFigure { StartPoint = new Point(hipX, bellyY + 1), IsClosed = false };
            fig.Segments.Add(new QuadraticBezierSegment { Point1 = new Point(kneeX, kneeY), Point2 = new Point(footX, footY) });
            var geo = new PathGeometry();
            geo.Figures.Add(fig);
            _canvas.Children.Add(new PathShape
            {
                Data = geo,
                Stroke = brush,
                StrokeThickness = 4.5,
                StrokeStartLineCap = PenLineCap.Round,
                StrokeEndLineCap = PenLineCap.Round,
                StrokeLineJoin = PenLineJoin.Round
            });
        }

        DrawLeg(w * 0.37, s2, backBrush);
        DrawLeg(w * 0.58, s1, backBrush);
        DrawLeg(w * 0.33, s1, frontBrush);
        DrawLeg(w * 0.55, s2, frontBrush);

        DrawCamelBodyAndHead(w * 0.27, bellyY, Math.Min(w / 196.0, h / 112.0), color, Math.Sin(phase * 2.0) * 1.6);
    }

    private void DrawCamelBodyAndHead(double ox, double by, double u, Color color, double headBob)
    {
        var fig = new PathFigure { StartPoint = new Point(ox + 4 * u, by - 6 * u), IsClosed = true };
        fig.Segments.Add(new BezierSegment { Point1 = new Point(ox + 8 * u, by - 26 * u), Point2 = new Point(ox + 20 * u, by - 38 * u), Point3 = new Point(ox + 32 * u, by - 38 * u) });
        fig.Segments.Add(new BezierSegment { Point1 = new Point(ox + 44 * u, by - 38 * u), Point2 = new Point(ox + 50 * u, by - 22 * u), Point3 = new Point(ox + 58 * u, by - 20 * u) });
        fig.Segments.Add(new BezierSegment { Point1 = new Point(ox + 67 * u, by - 18 * u), Point2 = new Point(ox + 70 * u, by - 38 * u + headBob), Point3 = new Point(ox + 77 * u, by - 43 * u + headBob) });
        fig.Segments.Add(new BezierSegment { Point1 = new Point(ox + 82 * u, by - 46 * u + headBob), Point2 = new Point(ox + 91 * u, by - 44 * u + headBob), Point3 = new Point(ox + 92 * u, by - 38 * u + headBob) });
        fig.Segments.Add(new BezierSegment { Point1 = new Point(ox + 92 * u, by - 34 * u + headBob), Point2 = new Point(ox + 86 * u, by - 33 * u + headBob), Point3 = new Point(ox + 81 * u, by - 33 * u + headBob) });
        fig.Segments.Add(new BezierSegment { Point1 = new Point(ox + 76 * u, by - 24 * u + headBob * 0.4), Point2 = new Point(ox + 73 * u, by - 6 * u), Point3 = new Point(ox + 61 * u, by + 2 * u) });
        fig.Segments.Add(new BezierSegment { Point1 = new Point(ox + 46 * u, by + 6 * u), Point2 = new Point(ox + 20 * u, by + 6 * u), Point3 = new Point(ox + 7 * u, by + 1 * u) });

        var geo = new PathGeometry();
        geo.Figures.Add(fig);
        _canvas.Children.Add(new PathShape { Data = geo, Fill = new SolidColorBrush(color) });

        // Ear
        AddCircle(ox + 77.5 * u, by - 44.5 * u + headBob, 2.6 * u, color);
        // Eye highlight
        AddCircle(ox + 83.5 * u, by - 39.5 * u + headBob, 1.6 * u, Color.FromArgb(230, 255, 255, 255));

        // Tail
        var tailFig = new PathFigure { StartPoint = new Point(ox + 5 * u, by - 6 * u), IsClosed = false };
        tailFig.Segments.Add(new QuadraticBezierSegment { Point1 = new Point(ox - 4 * u, by - 2 * u), Point2 = new Point(ox - 2 * u, by + 7 * u) });
        var tailGeo = new PathGeometry();
        tailGeo.Figures.Add(tailFig);
        _canvas.Children.Add(new PathShape
        {
            Data = tailGeo,
            Stroke = new SolidColorBrush(color),
            StrokeThickness = 2.6 * u,
            StrokeStartLineCap = PenLineCap.Round,
            StrokeEndLineCap = PenLineCap.Round
        });
    }

    private void AddCircle(double cx, double cy, double r, Color fill)
    {
        var el = new Ellipse { Width = r * 2, Height = r * 2, Fill = new SolidColorBrush(fill) };
        Canvas.SetLeft(el, cx - r);
        Canvas.SetTop(el, cy - r);
        _canvas.Children.Add(el);
    }

    private void AddLine(double x1, double y1, double x2, double y2, Brush stroke, double thickness)
    {
        _canvas.Children.Add(new Line
        {
            X1 = x1, Y1 = y1, X2 = x2, Y2 = y2,
            Stroke = stroke,
            StrokeThickness = thickness,
            StrokeStartLineCap = PenLineCap.Round,
            StrokeEndLineCap = PenLineCap.Round
        });
    }

    private static Color WithAlpha(Color c, byte a) => Color.FromArgb(a, c.R, c.G, c.B);
}
