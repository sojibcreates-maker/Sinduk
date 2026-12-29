using System.Collections.ObjectModel;

namespace Sinduk.Core;

public sealed class ArchiveEntry
{
    public string Path { get; set; } = "";          // full path inside archive, '\' separated
    public string Name { get; set; } = "";
    public bool IsFolder { get; set; }
    public long Size { get; set; }
    public long Packed { get; set; }
    public DateTime? Modified { get; set; }
    public string Crc { get; set; } = "";
    public bool Encrypted { get; set; }
    public string Method { get; set; } = "";
    public string Attributes { get; set; } = "";
    public bool Virtual { get; set; }                // folder implied by children

    public string Type => IsFolder ? "Folder" : (System.IO.Path.GetExtension(Name).TrimStart('.').ToUpperInvariant() is { Length: > 0 } e ? e + " file" : "File");
    public string SizeText => IsFolder && Size == 0 ? "" : Format.Bytes(Size);
    public string PackedText => Packed == 0 && Size > 0 ? "" : IsFolder && Packed == 0 ? "" : Format.Bytes(Packed);
    public string RatioText => Size > 0 && Packed > 0 ? $"{Packed * 100.0 / Size:0}%" : "";
    public string ModifiedText => Modified?.ToString("yyyy-MM-dd HH:mm") ?? "";
    public Wpf.Ui.Controls.SymbolRegular Icon => IsFolder ? Wpf.Ui.Controls.SymbolRegular.Folder24 : Format.IconFor(Name);
    public string LockText => Encrypted ? "Yes" : "";
}

public sealed class ArchiveInfo
{
    public string FilePath { get; set; } = "";
    public string Type { get; set; } = "";
    public long PhysicalSize { get; set; }
    public string Method { get; set; } = "";
    public bool Solid { get; set; }
    public int Blocks { get; set; }
    public bool HeadersEncrypted { get; set; }
    public bool AnyEncrypted { get; set; }
    public int Volumes { get; set; }
    public string Comment { get; set; } = "";
    public int FileCount { get; set; }
    public int FolderCount { get; set; }
    public long TotalSize { get; set; }
    public long TotalPacked { get; set; }
    public Dictionary<string, string> Props { get; } = new(StringComparer.OrdinalIgnoreCase);
    public List<ArchiveEntry> Entries { get; } = new();
    public string? Password { get; set; }
}

public enum OverwriteMode { Ask, Overwrite, Skip, RenameNew, RenameExisting }

public sealed class ExtractOptions
{
    public string OutputDir { get; set; } = "";
    public OverwriteMode Overwrite { get; set; } = OverwriteMode.RenameNew;
    public bool KeepPaths { get; set; } = true;
    public string? Password { get; set; }
    public IList<string>? Items { get; set; }        // archive paths to extract (null = all)
    public bool Recursive { get; set; } = true;
}

public sealed class CompressOptions
{
    public string Format { get; set; } = "7z";       // 7z, zip, tar, tar.gz, tar.bz2, tar.xz, gz, bz2, xz, wim
    public int Level { get; set; } = 5;               // 0..9
    public string Method { get; set; } = "";          // "" = default
    public string Dictionary { get; set; } = "";      // e.g. "64m"; "" = default
    public bool Solid { get; set; } = true;
    public int Threads { get; set; } = 0;             // 0 = auto
    public string? Password { get; set; }
    public bool EncryptNames { get; set; } = true;
    public string ZipEncryption { get; set; } = "AES256";
    public string VolumeSize { get; set; } = "";      // e.g. "100m"; "" = none
    public bool Sfx { get; set; }
    public bool DeleteAfter { get; set; }
    public string Comment { get; set; } = "";
    public string ExcludeMasks { get; set; } = "";    // "*.tmp; thumbs.db"
    public bool StoreFullPaths { get; set; }
    public CompressOptions Clone() => (CompressOptions)MemberwiseClone();
}

public sealed class CompressProfile
{
    public string Name { get; set; } = "";
    public CompressOptions Options { get; set; } = new();
    public override string ToString() => Name;
}

public sealed class RecentItem
{
    public string Path { get; set; } = "";
    public DateTime Opened { get; set; }
    public string Name => System.IO.Path.GetFileName(Path);
    public string Folder => System.IO.Path.GetDirectoryName(Path) ?? "";
    public string When => Opened.ToString("dd MMM, HH:mm");
}

public sealed class FindResult
{
    public string Archive { get; set; } = "";
    public string Path { get; set; } = "";
    public long Size { get; set; }
    public DateTime? Modified { get; set; }
    public string ArchiveName => System.IO.Path.GetFileName(Archive);
    public string SizeText => Format.Bytes(Size);
    public string ModifiedText => Modified?.ToString("yyyy-MM-dd HH:mm") ?? "";
}

public static class Format
{
    public static string Bytes(long b)
    {
        if (b < 1024) return b + " B";
        string[] u = { "KB", "MB", "GB", "TB", "PB" };
        double v = b; int i = -1;
        do { v /= 1024; i++; } while (v >= 1024 && i < u.Length - 1);
        return v.ToString(v >= 100 ? "0" : v >= 10 ? "0.0" : "0.00") + " " + u[i];
    }

    public static string Duration(TimeSpan t) =>
        t.TotalHours >= 1 ? $"{(int)t.TotalHours}:{t.Minutes:00}:{t.Seconds:00}" : $"{t.Minutes:00}:{t.Seconds:00}";

    static readonly HashSet<string> Img = new(StringComparer.OrdinalIgnoreCase) { ".png", ".jpg", ".jpeg", ".gif", ".bmp", ".webp", ".ico", ".tif", ".tiff", ".svg" };
    static readonly HashSet<string> Arc = new(StringComparer.OrdinalIgnoreCase) { ".zip", ".7z", ".rar", ".tar", ".gz", ".bz2", ".xz", ".iso", ".cab", ".zst", ".tgz", ".wim" };
    static readonly HashSet<string> Code = new(StringComparer.OrdinalIgnoreCase) { ".cs", ".js", ".ts", ".py", ".java", ".c", ".cpp", ".h", ".json", ".xml", ".html", ".css", ".kt", ".go", ".rs", ".xaml", ".yml", ".yaml" };
    static readonly HashSet<string> Media = new(StringComparer.OrdinalIgnoreCase) { ".mp3", ".wav", ".flac", ".ogg", ".m4a", ".mp4", ".mkv", ".avi", ".mov", ".webm" };

    public static Wpf.Ui.Controls.SymbolRegular IconFor(string name)
    {
        var e = System.IO.Path.GetExtension(name);
        if (Img.Contains(e)) return Wpf.Ui.Controls.SymbolRegular.Image24;
        if (Arc.Contains(e)) return Wpf.Ui.Controls.SymbolRegular.Archive24;
        if (Code.Contains(e)) return Wpf.Ui.Controls.SymbolRegular.Code24;
        if (Media.Contains(e)) return Wpf.Ui.Controls.SymbolRegular.MusicNote224;
        if (e.Equals(".exe", StringComparison.OrdinalIgnoreCase) || e.Equals(".msi", StringComparison.OrdinalIgnoreCase)) return Wpf.Ui.Controls.SymbolRegular.AppGeneric24;
        if (e.Equals(".pdf", StringComparison.OrdinalIgnoreCase)) return Wpf.Ui.Controls.SymbolRegular.DocumentPdf24;
        return Wpf.Ui.Controls.SymbolRegular.Document24;
    }

    public static bool IsImage(string name) => Img.Contains(System.IO.Path.GetExtension(name)) && !name.EndsWith(".svg", StringComparison.OrdinalIgnoreCase);
    public static readonly HashSet<string> TextExt = new(StringComparer.OrdinalIgnoreCase)
    { ".txt", ".md", ".log", ".ini", ".cfg", ".conf", ".csv", ".bat", ".cmd", ".ps1", ".sh", ".sql", ".nfo", ".diz", ".gitignore", ".toml", ".properties", ".srt",
      ".cs", ".js", ".ts", ".py", ".java", ".c", ".cpp", ".h", ".json", ".xml", ".html", ".htm", ".css", ".kt", ".go", ".rs", ".xaml", ".yml", ".yaml", ".csproj", ".sln", ".php", ".rb", ".lua" };
    public static bool IsText(string name) => TextExt.Contains(System.IO.Path.GetExtension(name));
}
