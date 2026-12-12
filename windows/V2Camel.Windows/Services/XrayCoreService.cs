using System.Diagnostics;
using System.IO.Compression;
using System.Runtime.InteropServices;
using System.Text.Json.Nodes;
using V2Camel.Windows.Models;

namespace V2Camel.Windows.Services;

/// <summary>
/// Supervises xray.exe using a Win32 Job Object (JOB_OBJECT_LIMIT_KILL_ON_JOB_CLOSE) so no orphan core processes ever remain.
/// </summary>
public sealed class XrayCoreService : IDisposable
{
    private readonly StorageService _storage;
    private readonly object _sync = new();
    private readonly LinkedList<string> _logs = new();
    private const int MaxLogLines = 400;

    private Process? _process;
    private nint _jobHandle;

    public event Action<string>? LogReceived;
    public event Action<int>? ProcessExited;

    public bool IsRunning
    {
        get
        {
            lock (_sync) return _process is { HasExited: false };
        }
    }

    public XrayCoreService(StorageService storage)
    {
        _storage = storage;
        _jobHandle = CreateKillOnCloseJobObject();
    }

    public string? FindXrayExecutable(string? customPath = null)
    {
        var candidates = new List<string?>
        {
            customPath,
            Path.Combine(AppContext.BaseDirectory, "CoreBinaries", "xray.exe"),
            Path.Combine(_storage.CoreBinariesDirectory, "xray.exe"),
            Path.Combine(AppContext.BaseDirectory, "xray.exe")
        };

        foreach (var path in candidates)
        {
            if (!string.IsNullOrWhiteSpace(path) && File.Exists(path))
                return path;
        }
        return null;
    }

    public async Task<string> GetXrayVersionAsync(string? customPath = null)
    {
        var exe = FindXrayExecutable(customPath);
        if (exe is null) return "Not installed (click Download Xray-core)";

        try
        {
            using var p = new Process
            {
                StartInfo = new ProcessStartInfo
                {
                    FileName = exe,
                    Arguments = "version",
                    RedirectStandardOutput = true,
                    UseShellExecute = false,
                    CreateNoWindow = true
                }
            };
            p.Start();
            var line = await p.StandardOutput.ReadLineAsync().ConfigureAwait(false);
            await p.WaitForExitAsync().ConfigureAwait(false);
            return string.IsNullOrWhiteSpace(line) ? "Xray-core (installed)" : line.Trim();
        }
        catch
        {
            return "Xray-core (error reading version)";
        }
    }

    public async Task<(bool Success, string Message)> DownloadLatestXrayAsync(IProgress<string>? progress = null, CancellationToken ct = default)
    {
        try
        {
            using var http = new HttpClient { Timeout = TimeSpan.FromMinutes(3) };
            http.DefaultRequestHeaders.UserAgent.ParseAdd("V2Camel-Windows/1.0");

            progress?.Report("Checking latest XTLS/Xray-core release…");
            var releaseJson = await http.GetStringAsync("https://api.github.com/repos/XTLS/Xray-core/releases/latest", ct).ConfigureAwait(false);
            var root = JsonNode.Parse(releaseJson)?.AsObject();
            var tag = root?["tag_name"]?.GetValue<string>() ?? "latest";
            var assets = root?["assets"]?.AsArray();

            var archAsset = RuntimeInformation.ProcessArchitecture == Architecture.Arm64
                ? "Xray-windows-arm64-v8a.zip"
                : "Xray-windows-64.zip";

            string? downloadUrl = null;
            if (assets is not null)
            {
                foreach (var a in assets)
                {
                    var name = a?["name"]?.GetValue<string>();
                    if (string.Equals(name, archAsset, StringComparison.OrdinalIgnoreCase))
                    {
                        downloadUrl = a?["browser_download_url"]?.GetValue<string>();
                        break;
                    }
                }
            }

            if (string.IsNullOrWhiteSpace(downloadUrl))
                return (false, $"Could not find {archAsset} in Xray-core release {tag}.");

            progress?.Report($"Downloading Xray-core {tag} ({archAsset})…");
            var zipPath = Path.Combine(Path.GetTempPath(), $"v2camel-{archAsset}");
            await using (var stream = await http.GetStreamAsync(downloadUrl, ct).ConfigureAwait(false))
            await using (var fs = File.Create(zipPath))
            {
                await stream.CopyToAsync(fs, ct).ConfigureAwait(false);
            }

            progress?.Report("Extracting xray.exe & geo assets…");
            Directory.CreateDirectory(_storage.CoreBinariesDirectory);
            ZipFile.ExtractToDirectory(zipPath, _storage.CoreBinariesDirectory, overwriteFiles: true);
            File.Delete(zipPath);

            AppendLog($"[V2Camel] Installed Xray-core {tag} to {_storage.CoreBinariesDirectory}");
            return (true, $"Installed Xray-core {tag}");
        }
        catch (Exception ex)
        {
            return (false, $"Download failed: {ex.Message}");
        }
    }

    public async Task<(bool Success, string? Error)> StartAsync(string configJson, string? customXrayPath = null)
    {
        Stop();

        var exe = FindXrayExecutable(customXrayPath);
        if (exe is null)
            return (false, "Xray-core (xray.exe) not found. Go to Settings → Core Engine and click 'Download Xray-core'.");

        var configPath = _storage.RuntimeConfigPath;
        await File.WriteAllTextAsync(configPath, configJson).ConfigureAwait(false);

        var assetDir = Path.GetDirectoryName(exe) ?? _storage.CoreBinariesDirectory;
        var psi = new ProcessStartInfo
        {
            FileName = exe,
            Arguments = $"run -c \"{configPath}\"",
            WorkingDirectory = assetDir,
            RedirectStandardOutput = true,
            RedirectStandardError = true,
            UseShellExecute = false,
            CreateNoWindow = true
        };
        psi.Environment["XRAY_LOCATION_ASSET"] = assetDir;

        var proc = new Process { StartInfo = psi, EnableRaisingEvents = true };
        proc.OutputDataReceived += (_, e) => { if (!string.IsNullOrEmpty(e.Data)) AppendLog(e.Data); };
        proc.ErrorDataReceived += (_, e) => { if (!string.IsNullOrEmpty(e.Data)) AppendLog(e.Data); };
        proc.Exited += (_, _) =>
        {
            int code = -1;
            try { code = proc.ExitCode; } catch { }
            AppendLog($"[V2Camel] Xray-core exited (code {code})");
            ProcessExited?.Invoke(code);
        };

        try
        {
            if (!proc.Start())
                return (false, "Failed to launch xray.exe process.");

            if (_jobHandle != nint.Zero)
                AssignProcessToJobObject(_jobHandle, proc.Handle);

            proc.BeginOutputReadLine();
            proc.BeginErrorReadLine();

            lock (_sync) _process = proc;
            AppendLog($"[V2Camel] Started Xray-core (PID {proc.Id})");

            // Brief startup health check so immediate config/port errors surface cleanly
            await Task.Delay(350).ConfigureAwait(false);
            if (proc.HasExited)
            {
                var recent = GetLogsSnapshot().TakeLast(4);
                return (false, $"Xray-core stopped immediately: {string.Join(" | ", recent)}");
            }

            return (true, null);
        }
        catch (Exception ex)
        {
            proc.Dispose();
            return (false, ex.Message);
        }
    }

    public void Stop()
    {
        Process? proc;
        lock (_sync)
        {
            proc = _process;
            _process = null;
        }
        if (proc is null) return;

        try
        {
            if (!proc.HasExited)
            {
                proc.Kill(entireProcessTree: true);
                proc.WaitForExit(1500);
            }
        }
        catch { }
        finally
        {
            proc.Dispose();
            AppendLog("[V2Camel] Stopped Xray-core");
        }
    }

    public IReadOnlyList<string> GetLogsSnapshot()
    {
        lock (_sync) return [.. _logs];
    }

    public void ClearLogs()
    {
        lock (_sync) _logs.Clear();
    }

    public void AppendLog(string line)
    {
        var stamped = $"[{DateTime.Now:HH:mm:ss}] {line}";
        lock (_sync)
        {
            _logs.AddLast(stamped);
            while (_logs.Count > MaxLogLines) _logs.RemoveFirst();
        }
        LogReceived?.Invoke(stamped);
    }

    public void Dispose()
    {
        Stop();
        if (_jobHandle != nint.Zero)
        {
            CloseHandle(_jobHandle);
            _jobHandle = nint.Zero;
        }
    }

    #region Win32 Job Object P/Invoke

    private const uint JobObjectLimitKillOnJobClose = 0x2000;
    private const int JobObjectExtendedLimitInformation = 9;

    [StructLayout(LayoutKind.Sequential)]
    private struct JOBOBJECT_BASIC_LIMIT_INFORMATION
    {
        public long PerProcessUserTimeLimit;
        public long PerJobUserTimeLimit;
        public uint LimitFlags;
        public nuint MinimumWorkingSetSize;
        public nuint MaximumWorkingSetSize;
        public uint ActiveProcessLimit;
        public nuint Affinity;
        public uint PriorityClass;
        public uint SchedulingClass;
    }

    [StructLayout(LayoutKind.Sequential)]
    private struct IO_COUNTERS
    {
        public ulong ReadOperationCount;
        public ulong WriteOperationCount;
        public ulong OtherOperationCount;
        public ulong ReadTransferCount;
        public ulong WriteTransferCount;
        public ulong OtherTransferCount;
    }

    [StructLayout(LayoutKind.Sequential)]
    private struct JOBOBJECT_EXTENDED_LIMIT_INFORMATION
    {
        public JOBOBJECT_BASIC_LIMIT_INFORMATION BasicLimitInformation;
        public IO_COUNTERS IoInfo;
        public nuint ProcessMemoryLimit;
        public nuint JobMemoryLimit;
        public nuint PeakProcessMemoryUsed;
        public nuint PeakJobMemoryUsed;
    }

    [DllImport("kernel32.dll", CharSet = CharSet.Unicode)]
    private static extern nint CreateJobObject(nint lpJobAttributes, string? lpName);

    [DllImport("kernel32.dll", SetLastError = true)]
    private static extern bool SetInformationJobObject(nint hJob, int infoType, ref JOBOBJECT_EXTENDED_LIMIT_INFORMATION lpJobObjectInfo, uint cbJobObjectInfoLength);

    [DllImport("kernel32.dll", SetLastError = true)]
    private static extern bool AssignProcessToJobObject(nint hJob, nint hProcess);

    [DllImport("kernel32.dll", SetLastError = true)]
    private static extern bool CloseHandle(nint hObject);

    private static nint CreateKillOnCloseJobObject()
    {
        var handle = CreateJobObject(nint.Zero, null);
        if (handle == nint.Zero) return nint.Zero;
        var info = new JOBOBJECT_EXTENDED_LIMIT_INFORMATION
        {
            BasicLimitInformation = new JOBOBJECT_BASIC_LIMIT_INFORMATION
            {
                LimitFlags = JobObjectLimitKillOnJobClose
            }
        };
        SetInformationJobObject(handle, JobObjectExtendedLimitInformation, ref info, (uint)Marshal.SizeOf<JOBOBJECT_EXTENDED_LIMIT_INFORMATION>());
        return handle;
    }

    #endregion
}
