using System.Text.Json;
using V2Camel.Windows.Core;
using V2Camel.Windows.Models;

namespace V2Camel.Windows.Services;

public sealed class StorageService
{
    private static readonly JsonSerializerOptions JsonOptions = new()
    {
        WriteIndented = true,
        PropertyNameCaseInsensitive = true
    };

    private readonly string _dataDir;
    private readonly string _profilesPath;
    private readonly string _subsPath;
    private readonly string _rulesPath;
    private readonly string _settingsPath;

    public string DataDirectory => _dataDir;
    public string CoreBinariesDirectory => Path.Combine(_dataDir, "bin");
    public string RuntimeConfigPath => Path.Combine(_dataDir, "runtime-config.json");

    public StorageService()
    {
        _dataDir = Path.Combine(
            Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData),
            "V2Camel");
        Directory.CreateDirectory(_dataDir);
        Directory.CreateDirectory(CoreBinariesDirectory);

        _profilesPath = Path.Combine(_dataDir, "profiles.json");
        _subsPath = Path.Combine(_dataDir, "subscriptions.json");
        _rulesPath = Path.Combine(_dataDir, "rules.json");
        _settingsPath = Path.Combine(_dataDir, "settings.json");
    }

    public List<ProfileItem> LoadProfiles() => LoadJson<List<ProfileItem>>(_profilesPath) ?? [];
    public void SaveProfiles(List<ProfileItem> items) => SaveJson(_profilesPath, items);

    public List<SubscriptionItem> LoadSubscriptions() => LoadJson<List<SubscriptionItem>>(_subsPath) ?? [];
    public void SaveSubscriptions(List<SubscriptionItem> items) => SaveJson(_subsPath, items);

    public List<RulesetItem> LoadRules(RoutingPreset preset) =>
        LoadJson<List<RulesetItem>>(_rulesPath) ?? RoutingPresets.RulesFor(preset);

    public void SaveRules(List<RulesetItem> items) => SaveJson(_rulesPath, items);

    public AppSettings LoadSettings() => LoadJson<AppSettings>(_settingsPath) ?? new AppSettings();
    public void SaveSettings(AppSettings settings) => SaveJson(_settingsPath, settings);

    private static T? LoadJson<T>(string path)
    {
        try
        {
            if (!File.Exists(path)) return default;
            var json = File.ReadAllText(path);
            return JsonSerializer.Deserialize<T>(json, JsonOptions);
        }
        catch
        {
            return default;
        }
    }

    private static void SaveJson<T>(string path, T value)
    {
        try
        {
            var tmp = path + ".tmp";
            File.WriteAllText(tmp, JsonSerializer.Serialize(value, JsonOptions));
            File.Move(tmp, path, overwrite: true);
        }
        catch
        {
            // Avoid crashing UI on transient IO errors
        }
    }
}
