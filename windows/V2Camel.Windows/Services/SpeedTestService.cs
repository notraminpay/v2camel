using System.Diagnostics;
using System.Net;
using V2Camel.Windows.Models;

namespace V2Camel.Windows.Services;

public static class SpeedTestService
{
    private sealed record ServerCandidate(
        string DisplayName,
        string Host,
        string PingUrl,
        string DownloadUrl,
        string? UploadUrl);

    private static readonly ServerCandidate[] RealNetCandidates =
    [
        new("Cloudflare Global Edge", "speed.cloudflare.com",
            "https://speed.cloudflare.com/__down?bytes=0",
            "https://speed.cloudflare.com/__down?bytes=25000000",
            "https://speed.cloudflare.com/__up")
    ];

    private static readonly ServerCandidate[] IranAccessCandidates =
    [
        new("ArvanCloud Mirror (Tehran)", "mirror.arvancloud.ir",
            "https://mirror.arvancloud.ir/",
            "https://mirror.arvancloud.ir/ubuntu/ls-lR.gz",
            "https://mirror.arvancloud.ir/"),
        new("IranServer Mirror (Iran)", "mirror.iranserver.com",
            "https://mirror.iranserver.com/",
            "https://mirror.iranserver.com/ubuntu/ls-lR.gz",
            "https://aparat.com/")
    ];

    public static (string Name, string Host) DefaultServerPreview(SpeedTestRoute route)
    {
        var first = route == SpeedTestRoute.RealNet ? RealNetCandidates[0] : IranAccessCandidates[0];
        return (first.DisplayName, first.Host);
    }

    public static async Task<SpeedTestProgress> RunTestAsync(
        SpeedTestRoute route,
        bool viaLocalProxy,
        int httpPort,
        Action<SpeedTestProgress> onProgress,
        CancellationToken ct)
    {
        using var handler = new SocketsHttpHandler
        {
            ConnectTimeout = TimeSpan.FromSeconds(6),
            UseProxy = viaLocalProxy,
            Proxy = viaLocalProxy ? new WebProxy($"http://{AppConstants.Loopback}:{httpPort}") : null
        };
        using var http = new HttpClient(handler) { Timeout = TimeSpan.FromSeconds(15) };
        http.DefaultRequestHeaders.UserAgent.ParseAdd("V2Camel/1.0");

        var candidates = route == SpeedTestRoute.RealNet ? RealNetCandidates : IranAccessCandidates;
        var serverName = candidates[0].DisplayName;
        var serverHost = candidates[0].Host;

        onProgress(new SpeedTestProgress
        {
            Phase = SpeedTestPhase.SelectingServer,
            ServerName = serverName,
            ServerHost = serverHost,
            PhaseProgress = 0.05
        });

        ServerCandidate? selected = null;
        string? edgePop = null;
        foreach (var cand in candidates)
        {
            ct.ThrowIfCancellationRequested();
            try
            {
                using var req = new HttpRequestMessage(HttpMethod.Head, cand.DownloadUrl);
                using var resp = await http.SendAsync(req, ct).ConfigureAwait(false);
                if ((int)resp.StatusCode < 400)
                {
                    if (resp.Headers.TryGetValues("cf-ray", out var rays))
                    {
                        var ray = rays.FirstOrDefault() ?? "";
                        var dash = ray.LastIndexOf('-');
                        if (dash >= 0 && dash + 1 < ray.Length)
                            edgePop = ray[(dash + 1)..].Trim().ToUpperInvariant();
                    }
                    selected = cand;
                    break;
                }
            }
            catch { }
        }

        if (selected is null)
        {
            var err = new SpeedTestProgress
            {
                Phase = SpeedTestPhase.Error,
                ServerName = serverName,
                ServerHost = serverHost,
                ErrorMessage = route == SpeedTestRoute.RealNet
                    ? "Unable to reach Cloudflare Global Edge. Check your connection or VPN."
                    : "Unable to reach IranAccess domestic mirror servers."
            };
            onProgress(err);
            return err;
        }

        serverName = string.IsNullOrEmpty(edgePop) ? selected.DisplayName : $"{selected.DisplayName} ({edgePop})";
        serverHost = selected.Host;

        // 1. Ping & Jitter (1 warm-up + 6 samples)
        onProgress(new SpeedTestProgress { Phase = SpeedTestPhase.Ping, ServerName = serverName, ServerHost = serverHost, PhaseProgress = 0.05 });
        var samples = new List<double>();
        for (int i = 0; i < 7; i++)
        {
            ct.ThrowIfCancellationRequested();
            try
            {
                var sep = selected.PingUrl.Contains('?') ? '&' : '?';
                var sw = Stopwatch.StartNew();
                using var resp = await http.GetAsync($"{selected.PingUrl}{sep}_t={Stopwatch.GetTimestamp()}", HttpCompletionOption.ResponseHeadersRead, ct).ConfigureAwait(false);
                sw.Stop();
                if (i > 0)
                {
                    samples.Add(sw.Elapsed.TotalMilliseconds);
                    onProgress(new SpeedTestProgress
                    {
                        Phase = SpeedTestPhase.Ping,
                        ServerName = serverName,
                        ServerHost = serverHost,
                        PingMs = Math.Round(samples.Average(), 1),
                        JitterMs = Math.Round(ComputeJitter(samples), 1),
                        PhaseProgress = i / 6.0
                    });
                }
            }
            catch { }
        }

        double? finalPing = samples.Count > 0 ? Math.Round(samples.Average(), 1) : null;
        double finalJitter = samples.Count >= 2 ? Math.Round(ComputeJitter(samples), 1) : 0.0;

        // 2. Download (4 parallel streams, 8s)
        var (dlAvg, dlPeak) = await RunDownloadAsync(http, selected.DownloadUrl, serverName, serverHost, finalPing, finalJitter, onProgress, ct).ConfigureAwait(false);

        // 3. Upload (2 parallel streams, 7s)
        double? ulAvg = null, ulPeak = null;
        if (!string.IsNullOrWhiteSpace(selected.UploadUrl))
            (ulAvg, ulPeak) = await RunUploadAsync(http, selected.UploadUrl, serverName, serverHost, finalPing, finalJitter, dlAvg, dlPeak, onProgress, ct).ConfigureAwait(false);

        var done = new SpeedTestProgress
        {
            Phase = SpeedTestPhase.Completed,
            ServerName = serverName,
            ServerHost = serverHost,
            PingMs = finalPing,
            JitterMs = finalJitter,
            CurrentMbps = 0,
            DownloadMbps = dlAvg,
            DownloadPeakMbps = dlPeak,
            UploadMbps = ulAvg,
            UploadPeakMbps = ulPeak,
            PhaseProgress = 1.0
        };
        onProgress(done);
        return done;
    }

    private static async Task<(double? Avg, double? Peak)> RunDownloadAsync(
        HttpClient http, string url, string serverName, string serverHost,
        double? ping, double jitter, Action<SpeedTestProgress> onProgress, CancellationToken ct)
    {
        const double durationSec = 8.0;
        long totalBytes = 0;
        double peakMbps = 0, smoothedMbps = 0;
        var sw = Stopwatch.StartNew();

        onProgress(new SpeedTestProgress { Phase = SpeedTestPhase.Download, ServerName = serverName, ServerHost = serverHost, PingMs = ping, JitterMs = jitter });

        using var phaseCts = CancellationTokenSource.CreateLinkedTokenSource(ct);
        phaseCts.CancelAfter(TimeSpan.FromSeconds(durationSec));
        var token = phaseCts.Token;

        var reporter = Task.Run(async () =>
        {
            long prevBytes = 0;
            double prevSec = 0;
            while (!token.IsCancellationRequested)
            {
                try { await Task.Delay(120, token).ConfigureAwait(false); } catch { break; }
                var nowSec = sw.Elapsed.TotalSeconds;
                var cur = Interlocked.Read(ref totalBytes);
                var dt = nowSec - prevSec;
                if (dt > 0.03)
                {
                    var inst = ((cur - prevBytes) * 8.0) / (dt * 1_000_000.0);
                    smoothedMbps = smoothedMbps <= 0.01 ? inst : (smoothedMbps * 0.65 + inst * 0.35);
                    if (nowSec > 0.6 && smoothedMbps > peakMbps) peakMbps = smoothedMbps;
                    var overall = nowSec > 0.25 ? (cur * 8.0) / (nowSec * 1_000_000.0) : smoothedMbps;
                    onProgress(new SpeedTestProgress
                    {
                        Phase = SpeedTestPhase.Download,
                        ServerName = serverName,
                        ServerHost = serverHost,
                        PingMs = ping,
                        JitterMs = jitter,
                        CurrentMbps = Math.Round(smoothedMbps, 2),
                        DownloadMbps = Math.Round(overall, 2),
                        DownloadPeakMbps = Math.Round(Math.Max(peakMbps, overall), 2),
                        PhaseProgress = Math.Clamp(nowSec / durationSec, 0, 1)
                    });
                    prevBytes = cur;
                    prevSec = nowSec;
                }
            }
        }, CancellationToken.None);

        var workers = Enumerable.Range(0, 4).Select(_ => Task.Run(async () =>
        {
            var buf = new byte[65536];
            while (!token.IsCancellationRequested)
            {
                try
                {
                    var sep = url.Contains('?') ? '&' : '?';
                    using var resp = await http.GetAsync($"{url}{sep}_r={Random.Shared.NextInt64()}", HttpCompletionOption.ResponseHeadersRead, token).ConfigureAwait(false);
                    if (!resp.IsSuccessStatusCode) break;
                    await using var stream = await resp.Content.ReadAsStreamAsync(token).ConfigureAwait(false);
                    while (!token.IsCancellationRequested)
                    {
                        var n = await stream.ReadAsync(buf, token).ConfigureAwait(false);
                        if (n <= 0) break;
                        Interlocked.Add(ref totalBytes, n);
                    }
                }
                catch (OperationCanceledException) { break; }
                catch { try { await Task.Delay(150, token).ConfigureAwait(false); } catch { break; } }
            }
        }, CancellationToken.None)).ToArray();

        await Task.WhenAll(workers).ConfigureAwait(false);
        await reporter.ConfigureAwait(false);
        ct.ThrowIfCancellationRequested();

        var finalBytes = Interlocked.Read(ref totalBytes);
        if (finalBytes <= 0) return (null, null);
        var avg = Math.Round((finalBytes * 8.0) / (Math.Max(0.1, sw.Elapsed.TotalSeconds) * 1_000_000.0), 2);
        return (avg, Math.Round(Math.Max(peakMbps, avg), 2));
    }

    private static async Task<(double? Avg, double? Peak)> RunUploadAsync(
        HttpClient http, string url, string serverName, string serverHost,
        double? ping, double jitter, double? dlAvg, double? dlPeak,
        Action<SpeedTestProgress> onProgress, CancellationToken ct)
    {
        const double durationSec = 7.0;
        var payload = new byte[2 * 1024 * 1024];
        Random.Shared.NextBytes(payload);
        long totalBytes = 0;
        double peakMbps = 0, smoothedMbps = 0;
        var sw = Stopwatch.StartNew();

        onProgress(new SpeedTestProgress
        {
            Phase = SpeedTestPhase.Upload,
            ServerName = serverName,
            ServerHost = serverHost,
            PingMs = ping,
            JitterMs = jitter,
            DownloadMbps = dlAvg,
            DownloadPeakMbps = dlPeak
        });

        using var phaseCts = CancellationTokenSource.CreateLinkedTokenSource(ct);
        phaseCts.CancelAfter(TimeSpan.FromSeconds(durationSec));
        var token = phaseCts.Token;

        var reporter = Task.Run(async () =>
        {
            long prevBytes = 0;
            double prevSec = 0;
            while (!token.IsCancellationRequested)
            {
                try { await Task.Delay(120, token).ConfigureAwait(false); } catch { break; }
                var nowSec = sw.Elapsed.TotalSeconds;
                var cur = Interlocked.Read(ref totalBytes);
                var dt = nowSec - prevSec;
                if (dt > 0.03)
                {
                    var inst = ((cur - prevBytes) * 8.0) / (dt * 1_000_000.0);
                    smoothedMbps = smoothedMbps <= 0.01 ? inst : (smoothedMbps * 0.65 + inst * 0.35);
                    if (nowSec > 0.6 && smoothedMbps > peakMbps) peakMbps = smoothedMbps;
                    var overall = nowSec > 0.25 ? (cur * 8.0) / (nowSec * 1_000_000.0) : smoothedMbps;
                    onProgress(new SpeedTestProgress
                    {
                        Phase = SpeedTestPhase.Upload,
                        ServerName = serverName,
                        ServerHost = serverHost,
                        PingMs = ping,
                        JitterMs = jitter,
                        CurrentMbps = Math.Round(smoothedMbps, 2),
                        DownloadMbps = dlAvg,
                        DownloadPeakMbps = dlPeak,
                        UploadMbps = Math.Round(overall, 2),
                        UploadPeakMbps = Math.Round(Math.Max(peakMbps, overall), 2),
                        PhaseProgress = Math.Clamp(nowSec / durationSec, 0, 1)
                    });
                    prevBytes = cur;
                    prevSec = nowSec;
                }
            }
        }, CancellationToken.None);

        var workers = Enumerable.Range(0, 2).Select(_ => Task.Run(async () =>
        {
            while (!token.IsCancellationRequested)
            {
                try
                {
                    var sep = url.Contains('?') ? '&' : '?';
                    using var content = new ByteArrayContent(payload);
                    using var resp = await http.PostAsync($"{url}{sep}_u={Random.Shared.NextInt64()}", content, token).ConfigureAwait(false);
                    Interlocked.Add(ref totalBytes, payload.Length);
                    if ((int)resp.StatusCode is 405 or 413) break;
                }
                catch (OperationCanceledException) { break; }
                catch { try { await Task.Delay(150, token).ConfigureAwait(false); } catch { break; } }
            }
        }, CancellationToken.None)).ToArray();

        await Task.WhenAll(workers).ConfigureAwait(false);
        await reporter.ConfigureAwait(false);
        ct.ThrowIfCancellationRequested();

        var finalBytes = Interlocked.Read(ref totalBytes);
        if (finalBytes <= 0) return (null, null);
        var avg = Math.Round((finalBytes * 8.0) / (Math.Max(0.1, sw.Elapsed.TotalSeconds) * 1_000_000.0), 2);
        return (avg, Math.Round(Math.Max(peakMbps, avg), 2));
    }

    private static double ComputeJitter(List<double> samples)
    {
        if (samples.Count < 2) return 0;
        double sum = 0;
        for (int i = 1; i < samples.Count; i++)
            sum += Math.Abs(samples[i] - samples[i - 1]);
        return sum / (samples.Count - 1);
    }
}
