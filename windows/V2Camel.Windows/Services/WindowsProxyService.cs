using System.Runtime.InteropServices;
using Microsoft.Win32;

namespace V2Camel.Windows.Services;

/// <summary>
/// Native WinINET System Proxy manager. Saves and restores the user's original proxy state.
/// </summary>
public sealed class WindowsProxyService
{
    private const string InternetSettingsKey = @"Software\Microsoft\Windows\CurrentVersion\Internet Settings";
    private const int InternetOptionSettingsChanged = 39;
    private const int InternetOptionRefresh = 37;
    private const string DefaultBypass = "localhost;127.*;10.*;172.16.*;172.17.*;172.18.*;172.19.*;172.20.*;172.21.*;172.22.*;172.23.*;172.24.*;172.25.*;172.26.*;172.27.*;172.28.*;172.29.*;172.30.*;172.31.*;192.168.*;<local>";

    private bool _hasBackup;
    private int _prevEnable;
    private string? _prevServer;
    private string? _prevOverride;
    private bool _isActive;

    [DllImport("wininet.dll", SetLastError = true)]
    private static extern bool InternetSetOption(nint hInternet, int dwOption, nint lpBuffer, int dwBufferLength);

    public bool IsActive => _isActive;

    public void EnableSystemProxy(string host, int httpPort)
    {
        try
        {
            using var key = Registry.CurrentUser.OpenSubKey(InternetSettingsKey, writable: true);
            if (key is null) return;

            if (!_hasBackup)
            {
                _prevEnable = Convert.ToInt32(key.GetValue("ProxyEnable", 0));
                _prevServer = key.GetValue("ProxyServer") as string;
                _prevOverride = key.GetValue("ProxyOverride") as string;
                _hasBackup = true;
            }

            key.SetValue("ProxyEnable", 1, RegistryValueKind.DWord);
            key.SetValue("ProxyServer", $"{host}:{httpPort}", RegistryValueKind.String);
            key.SetValue("ProxyOverride", DefaultBypass, RegistryValueKind.String);

            NotifySystemProxyChanged();
            _isActive = true;
        }
        catch
        {
            // Ignore registry permission edge cases
        }
    }

    public void DisableSystemProxy()
    {
        if (!_isActive && !_hasBackup) return;
        try
        {
            using var key = Registry.CurrentUser.OpenSubKey(InternetSettingsKey, writable: true);
            if (key is not null)
            {
                key.SetValue("ProxyEnable", _hasBackup ? _prevEnable : 0, RegistryValueKind.DWord);
                if (_hasBackup && _prevServer is not null)
                    key.SetValue("ProxyServer", _prevServer, RegistryValueKind.String);
                else
                    key.DeleteValue("ProxyServer", throwOnMissingValue: false);

                if (_hasBackup && _prevOverride is not null)
                    key.SetValue("ProxyOverride", _prevOverride, RegistryValueKind.String);
            }
            NotifySystemProxyChanged();
        }
        catch
        {
        }
        finally
        {
            _isActive = false;
            _hasBackup = false;
        }
    }

    private static void NotifySystemProxyChanged()
    {
        InternetSetOption(nint.Zero, InternetOptionSettingsChanged, nint.Zero, 0);
        InternetSetOption(nint.Zero, InternetOptionRefresh, nint.Zero, 0);
    }
}
