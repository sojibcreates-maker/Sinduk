using System.Diagnostics;
using System.Windows;
using Sinduk.Dialogs;

namespace Sinduk.Core;

/// <summary>High-level operations with UI: password prompts, overwrite questions, progress and result messages.</summary>
public static class Ops
{
    public static async Task<ArchiveInfo?> OpenAsync(Window? owner, string archive, string? password = null, bool quiet = false)
    {
        bool retry = false;
        while (true)
        {
            var (info, res) = await SevenZip.ListAsync(archive, password);
            if (info != null && res.Ok) return info;
            if (res.WrongPassword)
            {
                password = PasswordDialog.Ask(owner, Path.GetFileName(archive), retry);
                if (password == null) return null;
                retry = true;
                continue;
            }
            if (info != null && info.Entries.Count > 0) return info; // partial listing (damaged archive) is still useful
            if (!quiet) MessageDialog.Show(owner, "Cannot open archive", Path.GetFileName(archive) + "\n\n" + res.Message, false);
            return null;
        }
    }

    /// <summary>Prompts for a password up-front when entries are encrypted and none is known.</summary>
    static string? EnsurePassword(Window? owner, ArchiveInfo? info, string archive, string? password)
    {
        if (password == null && info != null && info.AnyEncrypted)
            return PasswordDialog.Ask(owner, Path.GetFileName(archive)) ?? "";
        return password;
    }

    public static async Task<bool> ExtractAsync(Window? owner, string archive, ExtractOptions o, ArchiveInfo? info = null, bool showDone = false)
    {
        info ??= await OpenAsync(owner, archive, o.Password);
        if (info == null) return false;
        o.Password = EnsurePassword(owner, info, archive, o.Password ?? info.Password);
        if (o.Password == "") return false;

        // Overwrite: ask once when needed
        if (o.Overwrite == OverwriteMode.Ask)
        {
            o.Overwrite = OverwriteMode.RenameNew;
            if (Directory.Exists(o.OutputDir))
            {
                var items = info.Entries.Where(e => !e.IsFolder && (o.Items == null || o.Items.Any(i => e.Path.Equals(i, StringComparison.OrdinalIgnoreCase) || e.Path.StartsWith(i.TrimEnd('*').TrimEnd('\\') + "\\", StringComparison.OrdinalIgnoreCase))));
                int conflicts = items.Take(5000).Count(e => File.Exists(Path.Combine(o.OutputDir, o.KeepPaths ? e.Path : e.Name)));
                if (conflicts > 0)
                {
                    var c = MessageDialog.Ask(owner, "Files already exist",
                        $"{conflicts:N0} file(s) already exist in\n{o.OutputDir}\n\nWhat should Sinduk do?",
                        "Overwrite", "Skip existing", "Keep both", Strings.T("Cancel"));
                    if (c is 3 or -1) return false;
                    o.Overwrite = c switch { 0 => OverwriteMode.Overwrite, 1 => OverwriteMode.Skip, _ => OverwriteMode.RenameNew };
                }
            }
        }

        Directory.CreateDirectory(o.OutputDir);
        var total = info.TotalSize;
        while (true)
        {
            var res = await ProgressWindow.RunAsync(owner, "Extracting " + Path.GetFileName(archive), total,
                (p, c) => SevenZip.ExtractAsync(archive, o, p, c));
            if (res.Cancelled) return false;
            if (res.WrongPassword)
            {
                var pw = PasswordDialog.Ask(owner, Path.GetFileName(archive), true);
                if (pw == null) return false;
                o.Password = pw; o.Overwrite = OverwriteMode.Overwrite;
                continue;
            }
            if (!res.Ok)
            {
                MessageDialog.Show(owner, "Extraction finished with errors", res.Message, false);
                return false;
            }
            if (res.ExitCode == 1) MessageDialog.Show(owner, "Extraction finished with warnings", res.Message, false);
            if (Settings.Current.DeleteArchiveAfterExtract && o.Items == null && res.ExitCode == 0)
                SevenZip.TryDelete(archive);
            if (Settings.Current.OpenFolderAfterExtract) OpenFolder(o.OutputDir);
            else if (showDone) MessageDialog.Show(owner, "Done", "Extracted to\n" + o.OutputDir, false);
            return true;
        }
    }

    /// <summary>"Extract here": straight into the archive's folder, or into "name\" when the archive has many top-level items (smart mode).</summary>
    public static async Task<bool> ExtractHereAsync(Window? owner, string archive)
    {
        var info = await OpenAsync(owner, archive);
        if (info == null) return false;
        var dir = Path.GetDirectoryName(Path.GetFullPath(archive))!;
        var tops = info.Entries.Select(e => e.Path.Split('\\')[0]).Distinct(StringComparer.OrdinalIgnoreCase).Count();
        if (Settings.Current.ExtractToSubfolderSmart && tops > 1) dir = Path.Combine(dir, SevenZip.BaseName(archive));
        return await ExtractAsync(owner, archive, NewOptions(dir), info);
    }

    public static Task<bool> ExtractToNamedFolderAsync(Window? owner, string archive) =>
        ExtractAsync(owner, archive, NewOptions(Path.Combine(Path.GetDirectoryName(Path.GetFullPath(archive))!, SevenZip.BaseName(archive))));

    public static ExtractOptions NewOptions(string dir) => new()
    {
        OutputDir = dir,
        Overwrite = Settings.Current.Overwrite,
        KeepPaths = Settings.Current.KeepPaths,
    };

    public static async Task<bool> TestAsync(Window? owner, string archive, bool showOk = true)
    {
        var info = await OpenAsync(owner, archive);
        if (info == null) return false;
        var pw = EnsurePassword(owner, info, archive, info.Password);
        if (pw == "") return false;
        while (true)
        {
            var res = await ProgressWindow.RunAsync(owner, "Testing " + Path.GetFileName(archive), info.TotalSize, (p, c) => SevenZip.TestAsync(archive, pw, p, c));
            if (res.Cancelled) return false;
            if (res.WrongPassword)
            {
                pw = PasswordDialog.Ask(owner, Path.GetFileName(archive), true);
                if (pw == null) return false;
                continue;
            }
            if (res.ExitCode == 0)
            {
                if (showOk) MessageDialog.Show(owner, "Test passed", $"{Path.GetFileName(archive)}\n\nNo errors found in {info.FileCount:N0} file(s), {Format.Bytes(info.TotalSize)}.", false);
                return true;
            }
            MessageDialog.Show(owner, "Test found problems", Path.GetFileName(archive) + "\n\n" + res.Message, false);
            return false;
        }
    }

    public static async Task<bool> CreateAsync(Window? owner, string archivePath, IList<string> inputs, CompressOptions o)
    {
        if (inputs.Count == 0) return false;
        long total = 0;
        try { total = inputs.Sum(SizeOf); } catch { }
        if (File.Exists(archivePath) && !string.IsNullOrEmpty(o.VolumeSize)) SevenZip.TryDelete(archivePath);
        var res = await ProgressWindow.RunAsync(owner, "Creating " + Path.GetFileName(archivePath), total,
            (p, c) => SevenZip.CreateAsync(archivePath, inputs, o, p, c));
        if (res.Cancelled)
        {
            SevenZip.TryDelete(archivePath);
            return false;
        }
        if (!res.Ok)
        {
            MessageDialog.Show(owner, "Could not create the archive", res.Message, false);
            return false;
        }
        if (res.ExitCode == 1 || res.Error.Contains("WARNING")) MessageDialog.Show(owner, "Archive created with warnings", res.Message, false);
        return true;
    }

    public static long SizeOf(string path)
    {
        if (File.Exists(path)) return new FileInfo(path).Length;
        if (!Directory.Exists(path)) return 0;
        long s = 0;
        foreach (var f in Directory.EnumerateFiles(path, "*", new EnumerationOptions { RecurseSubdirectories = true, IgnoreInaccessible = true }))
            try { s += new FileInfo(f).Length; } catch { }
        return s;
    }

    /// <summary>Suggested archive path for a set of inputs: same folder, named after the single item or the parent folder.</summary>
    public static string SuggestName(IList<string> inputs, string format, bool sfx = false)
    {
        var first = Path.GetFullPath(inputs[0].TrimEnd('\\'));
        var dir = Path.GetDirectoryName(first) ?? Environment.GetFolderPath(Environment.SpecialFolder.Desktop);
        string name = inputs.Count == 1
            ? (Directory.Exists(first) ? Path.GetFileName(first) : Path.GetFileNameWithoutExtension(first))
            : (Path.GetFileName(dir) is { Length: > 0 } d ? d : "archive");
        var ext = sfx ? ".exe" : "." + format;
        if (format is "gz" or "bz2" or "xz" && inputs.Count == 1 && File.Exists(first)) name = Path.GetFileName(first);
        return SevenZip.UniquePath(Path.Combine(dir, name + ext));
    }

    public static void OpenFolder(string dir)
    {
        try { Process.Start(new ProcessStartInfo("explorer.exe", $"\"{dir}\"") { UseShellExecute = true }); } catch { }
    }

    public static void Reveal(string file)
    {
        try { Process.Start(new ProcessStartInfo("explorer.exe", $"/select,\"{file}\"") { UseShellExecute = true }); } catch { }
    }

    public static string TempDir(string tag)
    {
        var d = Path.Combine(Path.GetTempPath(), "Sinduk", tag + "-" + Guid.NewGuid().ToString("N")[..8]);
        Directory.CreateDirectory(d);
        return d;
    }

    public static void CleanTemp()
    {
        try
        {
            var root = Path.Combine(Path.GetTempPath(), "Sinduk");
            if (!Directory.Exists(root)) return;
            foreach (var d in Directory.GetDirectories(root))
                if (Directory.GetLastWriteTime(d) < DateTime.Now.AddHours(-12)) try { Directory.Delete(d, true); } catch { }
        }
        catch { }
    }
}
