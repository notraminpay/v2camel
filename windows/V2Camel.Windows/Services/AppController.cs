using System.Collections.Concurrent;
using System.Net.NetworkInformation;
using V2Camel.Windows.Core;
using V2Camel.Windows.Models;

namespace V2Camel.Windows.Services;

/// <summary>
/// Central application state & VPN/proxy orchestrator for V2Camel Windows.
/// </summary>
public sealed class AppController : IDisposable
{
    public StorageService Storage { get; }
    public XrayCoreService CoreService { get; }
    public WindowsProxyService ProxyService { get; }
    private readonly XrayGrpcStatsClient _statsClient = new();

    public List<ProfileItem> Profiles { get; private set; }
    public List<SubscriptionItem> Subscriptions { get; private set; }
    public List<RulesetItem> RoutingRules { get; private set; }
    public AppSettings Settings { get; private set; }

    public ConnectionState ConnectionState { get; private set; } = ConnectionState.DISCONNECTED;
    public TelemetrySnapshot Telemetry { get; private set; } = new();
    public List<long> DownloadHistory { get; } = Enumerable.Repeat(0L, 48).ToList();
    public List<long> UploadHistory { get; } = Enumerable.Repeat(0L, 48).ToList();
    public ExitEndpointInfo? ExitEndpoint { get; private set; }
    public long? ActiveDelayMs { get; private set; }
    public bool IsCheckingIp { get; private set; }
    public bool IsPinging { get; private set; }
    public bool IsSyncingSubs { get; private set; }
    public string SelectedSubFilterId { get; set; } = "";
    public string XrayVersion { get; private set; } = "Checking…";

    public ConcurrentDictionary<string, long> PingResults { get; } = new();

    public event Action? StateChanged;
    public event Action<string, bool>? NotificationRequested;
    public event Action<ThemePreference>? ThemeChanged;

    private CancellationTokenSource? _telemetryCts;
    private DateTimeOffset _connectedAt;
    private long _sessionProxyUp, _sessionProxyDown, _sessionDirectUp, _sessionDirectDown, _sessionBlocked;

    public ProfileItem? SelectedProfile =>
        Profiles.FirstOrDefault(p => p.Id == Settings.SelectedProfileId) ?? Profiles.FirstOrDefault();

    public AppController()
    {
        Storage = new StorageService();
        CoreService = new XrayCoreService(Storage);
        ProxyService = new WindowsProxyService();

        Settings = Storage.LoadSettings();
        Profiles = Storage.LoadProfiles();
        Subscriptions = Storage.LoadSubscriptions();
        RoutingRules = Storage.LoadRules(Settings.RoutingPreset);

        CoreService.ProcessExited += _ =>
        {
            if (ConnectionState == ConnectionState.CONNECTED)
            {
                StopTelemetryLoop();
                ProxyService.DisableSystemProxy();
                ConnectionState = ConnectionState.DISCONNECTED;
                Notify("Xray-core exited unexpectedly. System proxy restored.", isError: true);
                RaiseStateChanged();
            }
        };

        _ = RefreshXrayVersionAsync();
    }

    public async Task RefreshXrayVersionAsync()
    {
        XrayVersion = await CoreService.GetXrayVersionAsync(Settings.CustomXrayPath).ConfigureAwait(false);
        RaiseStateChanged();
    }

    public List<ProfileItem> GetFilteredProfiles(string? search = null)
    {
        IEnumerable<ProfileItem> q = Profiles;
        if (!string.IsNullOrEmpty(SelectedSubFilterId))
            q = q.Where(p => p.SubscriptionId == SelectedSubFilterId);
        if (!string.IsNullOrWhiteSpace(search))
        {
            var term = search.Trim();
            q = q.Where(p =>
                p.DisplayTitle().Contains(term, StringComparison.OrdinalIgnoreCase) ||
                p.Server.Contains(term, StringComparison.OrdinalIgnoreCase) ||
                p.ConfigType.DisplayName().Contains(term, StringComparison.OrdinalIgnoreCase));
        }
        return q.ToList();
    }

    public async Task ToggleConnectAsync()
    {
        if (ConnectionState is ConnectionState.CONNECTED or ConnectionState.CONNECTING)
        {
            await DisconnectAsync().ConfigureAwait(false);
            return;
        }
        await ConnectAsync().ConfigureAwait(false);
    }

    public async Task ConnectAsync()
    {
        var profile = SelectedProfile;
        if (profile is null)
        {
            Notify("No config selected. Import a link or subscription first.", isError: true);
            return;
        }

        ConnectionState = ConnectionState.CONNECTING;
        RaiseStateChanged();

        var configJson = XrayConfigBuilder.BuildRuntimeConfig(profile, Settings, RoutingRules, Profiles);
        var (ok, err) = await CoreService.StartAsync(configJson, Settings.CustomXrayPath).ConfigureAwait(false);
        if (!ok)
        {
            ConnectionState = ConnectionState.DISCONNECTED;
            Notify(err ?? "Failed to start Xray-core.", isError: true);
            RaiseStateChanged();
            return;
        }

        if (Settings.RunMode == WindowsRunMode.SYSTEM_PROXY)
            ProxyService.EnableSystemProxy(AppConstants.Loopback, Settings.HttpPort);

        _connectedAt = DateTimeOffset.UtcNow;
        _sessionProxyUp = _sessionProxyDown = _sessionDirectUp = _sessionDirectDown = _sessionBlocked = 0;
        ResetSparkline();
        ConnectionState = ConnectionState.CONNECTED;
        StartTelemetryLoop();
        RaiseStateChanged();

        _ = RefreshExitIpAsync();
    }

    public Task DisconnectAsync()
    {
        ConnectionState = ConnectionState.DISCONNECTING;
        RaiseStateChanged();

        StopTelemetryLoop();
        ProxyService.DisableSystemProxy();
        CoreService.Stop();

        ActiveDelayMs = null;
        Telemetry = new TelemetrySnapshot();
        ConnectionState = ConnectionState.DISCONNECTED;
        RaiseStateChanged();
        return Task.CompletedTask;
    }

    public void SelectProfile(string profileId)
    {
        Settings = Settings with { SelectedProfileId = profileId };
        Storage.SaveSettings(Settings);
        RaiseStateChanged();

        if (ConnectionState == ConnectionState.CONNECTED)
            _ = ConnectAsync();
    }

    public async Task<int> ImportTextAsync(string? rawText)
    {
        var res = ConfigUriParser.ParseBatch(rawText);
        int added = 0;

        if (res.Profiles.Count > 0)
        {
            Profiles.InsertRange(0, res.Profiles);
            added += res.Profiles.Count;
            if (string.IsNullOrEmpty(Settings.SelectedProfileId))
            {
                Settings = Settings with { SelectedProfileId = res.Profiles[0].Id };
                Storage.SaveSettings(Settings);
            }
            Storage.SaveProfiles(Profiles);
        }

        foreach (var url in res.SubscriptionUrls)
        {
            await AddAndSyncSubscriptionAsync("Subscription", url).ConfigureAwait(false);
            added++;
        }

        if (added > 0)
            Notify($"Imported {res.Profiles.Count} config(s) and {res.SubscriptionUrls.Count} subscription(s).", isError: false);
        else
            Notify("No valid V2Ray/Xray links or subscriptions found.", isError: true);

        RaiseStateChanged();
        return added;
    }

    public void SaveProfile(ProfileItem profile)
    {
        var idx = Profiles.FindIndex(p => p.Id == profile.Id);
        if (idx >= 0) Profiles[idx] = profile;
        else Profiles.Insert(0, profile);

        if (string.IsNullOrEmpty(Settings.SelectedProfileId))
        {
            Settings = Settings with { SelectedProfileId = profile.Id };
            Storage.SaveSettings(Settings);
        }
        Storage.SaveProfiles(Profiles);
        RaiseStateChanged();
    }

    public void DeleteProfile(string id)
    {
        Profiles.RemoveAll(p => p.Id == id);
        if (Settings.SelectedProfileId == id)
        {
            Settings = Settings with { SelectedProfileId = Profiles.FirstOrDefault()?.Id };
            Storage.SaveSettings(Settings);
        }
        Storage.SaveProfiles(Profiles);
        RaiseStateChanged();
    }

    public async Task AddAndSyncSubscriptionAsync(string remarks, string url)
    {
        var sub = new SubscriptionItem
        {
            Remarks = string.IsNullOrWhiteSpace(remarks) ? "Subscription" : remarks.Trim(),
            Url = url.Trim()
        };
        Subscriptions.Add(sub);
        Storage.SaveSubscriptions(Subscriptions);
        RaiseStateChanged();
        await SyncSubscriptionAsync(sub).ConfigureAwait(false);
    }

    public async Task SyncAllSubscriptionsAsync()
    {
        if (IsSyncingSubs || Subscriptions.Count == 0) return;
        IsSyncingSubs = true;
        RaiseStateChanged();
        try
        {
            foreach (var sub in Subscriptions.ToList())
                await SyncSubscriptionAsync(sub).ConfigureAwait(false);
            Notify("Subscriptions updated.", isError: false);
        }
        finally
        {
            IsSyncingSubs = false;
            RaiseStateChanged();
        }
    }

    private async Task SyncSubscriptionAsync(SubscriptionItem sub)
    {
        var (items, usage, err) = await NetworkToolsService.FetchSubscriptionAsync(
            sub,
            viaLocalProxy: ConnectionState == ConnectionState.CONNECTED,
            httpPort: Settings.HttpPort).ConfigureAwait(false);

        if (err is not null)
        {
            Notify($"Failed to sync '{sub.Remarks}': {err}", isError: true);
            return;
        }

        Profiles.RemoveAll(p => p.SubscriptionId == sub.Id);
        Profiles.AddRange(items);
        var idx = Subscriptions.FindIndex(s => s.Id == sub.Id);
        if (idx >= 0)
        {
            Subscriptions[idx] = sub with
            {
                Remarks = !string.IsNullOrWhiteSpace(usage?.Title) && sub.Remarks == "Subscription" ? usage.Title : sub.Remarks,
                LastUpdatedMs = DateTimeOffset.UtcNow.ToUnixTimeMilliseconds(),
                UsageInfo = usage
            };
        }

        if (string.IsNullOrEmpty(Settings.SelectedProfileId) && items.Count > 0)
        {
            Settings = Settings with { SelectedProfileId = items[0].Id };
            Storage.SaveSettings(Settings);
        }

        Storage.SaveProfiles(Profiles);
        Storage.SaveSubscriptions(Subscriptions);
        RaiseStateChanged();
    }

    public void DeleteSubscription(string subId)
    {
        Subscriptions.RemoveAll(s => s.Id == subId);
        Profiles.RemoveAll(p => p.SubscriptionId == subId);
        if (SelectedSubFilterId == subId) SelectedSubFilterId = "";
        Storage.SaveSubscriptions(Subscriptions);
        Storage.SaveProfiles(Profiles);
        RaiseStateChanged();
    }

    public async Task PingVisibleConfigsAsync()
    {
        if (IsPinging) return;
        var list = GetFilteredProfiles();
        if (list.Count == 0) return;

        IsPinging = true;
        RaiseStateChanged();
        try
        {
            using var sem = new SemaphoreSlim(12);
            var tasks = list.Select(async p =>
            {
                await sem.WaitAsync().ConfigureAwait(false);
                try
                {
                    var ms = await NetworkToolsService.MeasureTcpPingAsync(p).ConfigureAwait(false);
                    PingResults[p.Id] = ms;
                }
                finally { sem.Release(); }
            });
            await Task.WhenAll(tasks).ConfigureAwait(false);
        }
        finally
        {
            IsPinging = false;
            RaiseStateChanged();
        }
    }

    public async Task PickFastestConfigAsync()
    {
        if (PingResults.IsEmpty)
            await PingVisibleConfigsAsync().ConfigureAwait(false);

        var fastest = GetFilteredProfiles()
            .Select(p => (Profile: p, Ping: PingResults.TryGetValue(p.Id, out var ms) ? ms : -1L))
            .Where(x => x.Ping > 0)
            .OrderBy(x => x.Ping)
            .FirstOrDefault();

        if (fastest.Profile is not null)
        {
            SelectProfile(fastest.Profile.Id);
            Notify($"Selected fastest: {fastest.Profile.DisplayTitle()} ({fastest.Ping} ms)", isError: false);
        }
        else
        {
            Notify("No reachable configs found.", isError: true);
        }
    }

    public void SortProfilesByPing()
    {
        Profiles = Profiles
            .OrderBy(p => PingResults.TryGetValue(p.Id, out var ms) && ms > 0 ? ms : long.MaxValue)
            .ToList();
        Storage.SaveProfiles(Profiles);
        RaiseStateChanged();
    }

    public int RemoveDuplicateProfiles()
    {
        var seen = new HashSet<ProfileItem>();
        var before = Profiles.Count;
        Profiles = Profiles.Where(p => seen.Add(p.DuplicateIdentity())).ToList();
        var removed = before - Profiles.Count;
        Storage.SaveProfiles(Profiles);
        Notify(removed > 0 ? $"Removed {removed} duplicate config(s)." : "No duplicates found.", isError: false);
        RaiseStateChanged();
        return removed;
    }

    public int RemoveUnreachableProfiles()
    {
        var before = Profiles.Count;
        Profiles = Profiles.Where(p => !PingResults.TryGetValue(p.Id, out var ms) || ms > 0).ToList();
        var removed = before - Profiles.Count;
        Storage.SaveProfiles(Profiles);
        Notify(removed > 0 ? $"Removed {removed} unreachable config(s)." : "No unreachable configs to remove.", isError: false);
        RaiseStateChanged();
        return removed;
    }

    public async Task RefreshExitIpAsync()
    {
        if (IsCheckingIp) return;
        IsCheckingIp = true;
        RaiseStateChanged();
        try
        {
            bool connected = ConnectionState == ConnectionState.CONNECTED;
            long delay = connected
                ? await NetworkToolsService.MeasureActiveProxyDelayAsync(Settings.DelayTestUrl, Settings.HttpPort).ConfigureAwait(false)
                : -1;
            ActiveDelayMs = delay > 0 ? delay : null;
            ExitEndpoint = await NetworkToolsService.FetchExitEndpointAsync(
                Settings.IpApiUrl, connected, Settings.HttpPort, delay).ConfigureAwait(false);
        }
        finally
        {
            IsCheckingIp = false;
            RaiseStateChanged();
        }
    }

    public void UpdateSettings(Func<AppSettings, AppSettings> updater)
    {
        var oldTheme = Settings.ThemePreference;
        Settings = updater(Settings);
        Storage.SaveSettings(Settings);
        if (oldTheme != Settings.ThemePreference)
            ThemeChanged?.Invoke(Settings.ThemePreference);
        RaiseStateChanged();
    }

    public void UpdateRoutingPreset(RoutingPreset preset)
    {
        Settings = Settings with { RoutingPreset = preset };
        RoutingRules = RoutingPresets.RulesFor(preset);
        Storage.SaveSettings(Settings);
        Storage.SaveRules(RoutingRules);
        RaiseStateChanged();
    }

    public void SaveRoutingRules(List<RulesetItem> rules)
    {
        RoutingRules = rules;
        Storage.SaveRules(rules);
        RaiseStateChanged();
    }

    private void StartTelemetryLoop()
    {
        StopTelemetryLoop();
        _telemetryCts = new CancellationTokenSource();
        var ct = _telemetryCts.Token;

        _ = Task.Run(async () =>
        {
            while (!ct.IsCancellationRequested && ConnectionState == ConnectionState.CONNECTED)
            {
                try
                {
                    await Task.Delay(1000, ct).ConfigureAwait(false);
                    var delta = await _statsClient.QueryAndResetAsync(Settings.ApiPort, ct).ConfigureAwait(false)
                        ?? new TrafficDelta(0, 0, 0, 0, 0);

                    _sessionProxyUp += delta.ProxyUp;
                    _sessionProxyDown += delta.ProxyDown;
                    _sessionDirectUp += delta.DirectUp;
                    _sessionDirectDown += delta.DirectDown;
                    _sessionBlocked += delta.Blocked;

                    var snap = new TelemetrySnapshot
                    {
                        ProxyUpBps = delta.ProxyUp,
                        ProxyDownBps = delta.ProxyDown,
                        DirectUpBps = delta.DirectUp,
                        DirectDownBps = delta.DirectDown,
                        SessionProxyUpBytes = _sessionProxyUp,
                        SessionProxyDownBytes = _sessionProxyDown,
                        SessionDirectUpBytes = _sessionDirectUp,
                        SessionDirectDownBytes = _sessionDirectDown,
                        SessionBlockedBytes = _sessionBlocked,
                        UptimeSeconds = (long)(DateTimeOffset.UtcNow - _connectedAt).TotalSeconds,
                        ActiveNetworkLabel = GetActiveNetworkLabel()
                    };

                    Telemetry = snap;
                    lock (DownloadHistory)
                    {
                        DownloadHistory.Add(snap.TotalDownBps);
                        if (DownloadHistory.Count > 48) DownloadHistory.RemoveAt(0);
                        UploadHistory.Add(snap.TotalUpBps);
                        if (UploadHistory.Count > 48) UploadHistory.RemoveAt(0);
                    }
                    RaiseStateChanged();
                }
                catch (OperationCanceledException) { break; }
                catch { }
            }
        }, CancellationToken.None);
    }

    private void StopTelemetryLoop()
    {
        _telemetryCts?.Cancel();
        _telemetryCts?.Dispose();
        _telemetryCts = null;
    }

    private void ResetSparkline()
    {
        lock (DownloadHistory)
        {
            DownloadHistory.Clear();
            UploadHistory.Clear();
            for (int i = 0; i < 48; i++)
            {
                DownloadHistory.Add(0);
                UploadHistory.Add(0);
            }
        }
    }

    private static string GetActiveNetworkLabel()
    {
        try
        {
            var active = NetworkInterface.GetAllNetworkInterfaces()
                .FirstOrDefault(n =>
                    n.OperationalStatus == OperationalStatus.Up &&
                    n.NetworkInterfaceType is NetworkInterfaceType.Wireless80211 or NetworkInterfaceType.Ethernet);
            return active?.NetworkInterfaceType switch
            {
                NetworkInterfaceType.Wireless80211 => "Wi-Fi",
                NetworkInterfaceType.Ethernet => "Ethernet",
                _ => "Online"
            };
        }
        catch
        {
            return "Online";
        }
    }

    public void Notify(string message, bool isError = false) => NotificationRequested?.Invoke(message, isError);
    private void RaiseStateChanged() => StateChanged?.Invoke();

    public void Dispose()
    {
        StopTelemetryLoop();
        ProxyService.DisableSystemProxy();
        CoreService.Dispose();
        _statsClient.Dispose();
    }
}
