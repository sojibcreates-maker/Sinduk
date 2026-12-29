using System.Text.Json;

namespace Sinduk.Core;

public sealed class AppSettings
{
    // General
    public string Language { get; set; } = "en";          // en | bn
    public bool ConfirmDelete { get; set; } = true;
    public bool OpenFolderAfterExtract { get; set; } = true;
    public int MaxRecent { get; set; } = 12;

    // Appearance
    public string Theme { get; set; } = "Light";            // Light | Dark | System
    public bool Mica { get; set; } = true;

    // Compression defaults
    public CompressOptions Compression { get; set; } = new();
    public List<CompressProfile> Profiles { get; set; } = new();

    // Extraction
    public OverwriteMode Overwrite { get; set; } = OverwriteMode.Ask;
    public bool KeepPaths { get; set; } = true;
    public bool ExtractToSubfolderSmart { get; set; } = true; // "Extract here" makes a folder when the archive has many top items
    public bool DeleteArchiveAfterExtract { get; set; }

    // Integration
    public bool ContextMenu { get; set; } = true;
    public bool Associations { get; set; } = false;

    // Updates
    public bool AutoCheckUpdates { get; set; } = true;
    public DateTime LastUpdateCheck { get; set; }

    // Backup
    public string BackupSource { get; set; } = "";
    public string BackupTarget { get; set; } = "";
    public int BackupKeep { get; set; } = 10;

    public List<RecentItem> Recent { get; set; } = new();
}

public static class Settings
{
    static readonly JsonSerializerOptions Opts = new() { WriteIndented = true };
    public static string Dir => Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.ApplicationData), "Sinduk");
    static string FilePath => Path.Combine(Dir, "settings.json");
    public static AppSettings Current { get; private set; } = new();

    public static void Load()
    {
        try
        {
            if (File.Exists(FilePath))
                Current = JsonSerializer.Deserialize<AppSettings>(File.ReadAllText(FilePath), Opts) ?? new AppSettings();
        }
        catch { Current = new AppSettings(); }
    }

    public static void Save()
    {
        try
        {
            Directory.CreateDirectory(Dir);
            var tmp = FilePath + ".tmp";
            File.WriteAllText(tmp, JsonSerializer.Serialize(Current, Opts));
            File.Move(tmp, FilePath, true);
        }
        catch { }
    }

    public static void AddRecent(string path)
    {
        var r = Current.Recent;
        r.RemoveAll(x => string.Equals(x.Path, path, StringComparison.OrdinalIgnoreCase));
        r.Insert(0, new RecentItem { Path = path, Opened = DateTime.Now });
        if (r.Count > Current.MaxRecent) r.RemoveRange(Current.MaxRecent, r.Count - Current.MaxRecent);
        Save();
    }
}
