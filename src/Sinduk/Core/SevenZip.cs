using System.Diagnostics;
using System.Globalization;
using System.Runtime.InteropServices;
using System.Text;
using System.Text.RegularExpressions;

namespace Sinduk.Core;

public sealed class ProgressInfo
{
    public double Percent { get; set; }
    public string CurrentFile { get; set; } = "";
    public string Phase { get; set; } = "";
}

public sealed class EngineResult
{
    public int ExitCode { get; set; }
    public string Output { get; set; } = "";
    public string Error { get; set; } = "";
    public bool Cancelled { get; set; }
    public bool Ok => ExitCode == 0 || ExitCode == 1;
    public bool WrongPassword =>
        Error.Contains("Wrong password", StringComparison.OrdinalIgnoreCase) ||
        Error.Contains("Can not open encrypted archive", StringComparison.OrdinalIgnoreCase) ||
        Output.Contains("Wrong password", StringComparison.OrdinalIgnoreCase);
    public string Message
    {
        get
        {
            if (Cancelled) return "Cancelled.";
            var lines = (Error + "\n" + Output).Split('\n')
                .Select(l => l.Trim())
                .Where(l => l.StartsWith("ERROR", StringComparison.OrdinalIgnoreCase) || l.Contains("Wrong password") ||
                            l.StartsWith("Can not", StringComparison.OrdinalIgnoreCase) || l.StartsWith("WARNING", StringComparison.OrdinalIgnoreCase) ||
                            l.Contains("Data Error") || l.Contains("CRC Failed") || l.Contains("Unexpected end") || l.StartsWith("Sub items Errors"))
                .Distinct().Take(12).ToList();
            if (lines.Count == 0 && !string.IsNullOrWhiteSpace(Error)) lines.Add(Error.Trim());
            return lines.Count == 0 ? (Ok ? "Everything is OK." : $"7-Zip engine exit code {ExitCode}.") : string.Join("\n", lines);
        }
    }
}

/// <summary>Pause/resume/cancel handle for a running engine process.</summary>
public sealed class OperationControl
{
    internal Process? Proc;
    public CancellationTokenSource Cts { get; } = new();
    public bool Paused { get; private set; }

    [DllImport("ntdll.dll")] static extern int NtSuspendProcess(IntPtr h);
    [DllImport("ntdll.dll")] static extern int NtResumeProcess(IntPtr h);

    public void Pause() { try { if (Proc is { HasExited: false }) { NtSuspendProcess(Proc.Handle); Paused = true; } } catch { } }
    public void Resume() { try { if (Proc is { HasExited: false }) { NtResumeProcess(Proc.Handle); } } catch { } Paused = false; }
    public void Cancel() { if (Paused) Resume(); Cts.Cancel(); }
}

/// <summary>Thin, robust wrapper around the bundled 7-Zip engine (7z.exe + 7z.dll, LGPL).</summary>
public static class SevenZip
{
    // A dummy password guarantees 7-Zip never waits for console input on encrypted items;
    // the result reports "Wrong password" and the UI asks the user.
    const string NoPassword = "sinduk~no~password~0x1";

    public static string EngineDir => Path.Combine(AppContext.BaseDirectory, "7z");
    public static string ExePath => Path.Combine(EngineDir, "7z.exe");
    public static string SfxModule => Path.Combine(EngineDir, "7z.sfx");
    public static bool Available => File.Exists(ExePath);

    public static readonly string[] ReadableExtensions =
    {
        ".7z", ".zip", ".rar", ".tar", ".gz", ".tgz", ".bz2", ".tbz2", ".xz", ".txz", ".lzma", ".z", ".taz", ".iso", ".img", ".cab", ".wim", ".swm", ".esd",
        ".lzh", ".lha", ".arj", ".cpio", ".rpm", ".deb", ".dmg", ".hfs", ".vhd", ".vhdx", ".vmdk", ".msi", ".chm", ".xar", ".pkg", ".squashfs", ".udf",
        ".jar", ".apk", ".xpi", ".epub", ".zipx", ".001", ".zst", ".tzst", ".lz", ".lz4", ".sfx"
    };

    public static bool LooksLikeArchive(string path)
    {
        var e = Path.GetExtension(path);
        if (ReadableExtensions.Contains(e, StringComparer.OrdinalIgnoreCase)) return true;
        return Regex.IsMatch(path, @"\.(r\d\d|\d{3}|part\d+\.rar)$", RegexOptions.IgnoreCase);
    }

    static readonly Regex Pct = new(@"^\s*(\d{1,3})%(?:\s+\d+)?(?:\s+[+\-URTA=]\s+(.*))?", RegexOptions.Compiled);

    public static async Task<EngineResult> RunAsync(IEnumerable<string> args, IProgress<ProgressInfo>? progress = null,
        OperationControl? control = null, string? workDir = null, bool captureOutput = true, Action<string>? onLine = null)
    {
        if (!Available) return new EngineResult { ExitCode = 2, Error = "7-Zip engine not found next to Sinduk.exe (" + ExePath + "). Please reinstall Sinduk." };
        var psi = new ProcessStartInfo(ExePath)
        {
            UseShellExecute = false,
            CreateNoWindow = true,
            RedirectStandardOutput = true,
            RedirectStandardError = true,
            RedirectStandardInput = true,
            StandardOutputEncoding = Encoding.UTF8,
            StandardErrorEncoding = Encoding.UTF8,
            WorkingDirectory = workDir ?? Environment.CurrentDirectory,
        };
        // switches must come before "--"; the console charset switch goes right after the command
        bool first = true;
        foreach (var a in args)
        {
            psi.ArgumentList.Add(a);
            if (first) { psi.ArgumentList.Add("-sccUTF-8"); first = false; }
        }

        var proc = new Process { StartInfo = psi };
        var outSb = new StringBuilder();
        var errSb = new StringBuilder();
        var result = new EngineResult();
        proc.Start();
        try { proc.StandardInput.Close(); } catch { }
        if (control != null) control.Proc = proc;
        try { proc.PriorityClass = ProcessPriorityClass.BelowNormal; } catch { }

        var errTask = Task.Run(async () =>
        {
            var s = await proc.StandardError.ReadToEndAsync();
            lock (errSb) errSb.Append(s);
        });

        var outTask = Task.Run(async () =>
        {
            var reader = proc.StandardOutput;
            var buf = new char[8192];
            var seg = new StringBuilder();
            int n;
            while ((n = await reader.ReadAsync(buf, 0, buf.Length)) > 0)
            {
                for (int i = 0; i < n; i++)
                {
                    char c = buf[i];
                    if (c == '\r' || c == '\n' || c == '\b')
                    {
                        if (seg.Length > 0) { Handle(seg.ToString(), c != '\b'); seg.Clear(); }
                        if (c == '\n' && captureOutput) outSb.Append('\n');
                    }
                    else seg.Append(c);
                }
            }
            if (seg.Length > 0) Handle(seg.ToString(), true);
        });

        void Handle(string s, bool fullLine)
        {
            var m = Pct.Match(s);
            if (m.Success)
            {
                progress?.Report(new ProgressInfo { Percent = Math.Min(100, int.Parse(m.Groups[1].Value)), CurrentFile = m.Groups[2].Success ? m.Groups[2].Value.Trim() : "" });
                return;
            }
            if (string.IsNullOrWhiteSpace(s)) return;
            if (captureOutput) outSb.Append(s);
            if (fullLine) onLine?.Invoke(s);
        }

        var token = control?.Cts.Token ?? CancellationToken.None;
        try
        {
            await proc.WaitForExitAsync(token);
        }
        catch (OperationCanceledException)
        {
            try { proc.Kill(true); } catch { }
            result.Cancelled = true;
            try { await proc.WaitForExitAsync(); } catch { }
        }
        try { await Task.WhenAll(outTask, errTask).WaitAsync(TimeSpan.FromSeconds(5)); } catch { }
        result.ExitCode = result.Cancelled ? 255 : proc.ExitCode;
        result.Output = outSb.ToString();
        lock (errSb) result.Error = errSb.ToString();
        proc.Dispose();
        return result;
    }

    static string Pw(string? p) => "-p" + (string.IsNullOrEmpty(p) ? NoPassword : p);

    // ------------------------------------------------------------------ List
    public static async Task<(ArchiveInfo? info, EngineResult res)> ListAsync(string archive, string? password = null, CancellationToken ct = default)
    {
        var ctl = new OperationControl();
        using var reg = ct.Register(() => ctl.Cancel());
        var res = await RunAsync(new[] { "l", "-slt", Pw(password), "--", archive }, null, ctl);
        if (!res.Ok && !res.Output.Contains("----------")) return (null, res);
        var info = Parse(res.Output, archive);
        info.Password = password;
        return (info, res);
    }

    public static ArchiveInfo Parse(string output, string archive)
    {
        var info = new ArchiveInfo { FilePath = archive };
        var lines = output.Split('\n');
        int i = 0;
        // archive properties block after "--"
        for (; i < lines.Length; i++) if (lines[i].TrimEnd() == "--") { i++; break; }
        for (; i < lines.Length; i++)
        {
            var l = lines[i].TrimEnd('\r');
            if (l.StartsWith("----------")) { i++; break; }
            var eq = l.IndexOf(" = ", StringComparison.Ordinal);
            if (eq > 0) info.Props[l[..eq].Trim()] = l[(eq + 3)..];
        }
        info.Type = info.Props.GetValueOrDefault("Type", "");
        info.Method = info.Props.GetValueOrDefault("Method", "");
        info.Solid = info.Props.GetValueOrDefault("Solid", "") == "+";
        info.Comment = info.Props.GetValueOrDefault("Comment", "");
        if (int.TryParse(info.Props.GetValueOrDefault("Blocks", ""), out var bl)) info.Blocks = bl;
        if (int.TryParse(info.Props.GetValueOrDefault("Volumes", ""), out var vo)) info.Volumes = vo;
        if (long.TryParse(info.Props.GetValueOrDefault("Physical Size", ""), out var ps)) info.PhysicalSize = ps;
        else if (File.Exists(archive)) info.PhysicalSize = new FileInfo(archive).Length;

        var cur = new Dictionary<string, string>(StringComparer.OrdinalIgnoreCase);
        void Flush()
        {
            if (!cur.TryGetValue("Path", out var p) || p.Length == 0) { cur.Clear(); return; }
            var e = new ArchiveEntry { Path = p.Replace('/', '\\').TrimEnd('\\') };
            e.Name = e.Path.Contains('\\') ? e.Path[(e.Path.LastIndexOf('\\') + 1)..] : e.Path;
            var attr = cur.GetValueOrDefault("Attributes", "");
            e.IsFolder = cur.GetValueOrDefault("Folder", "") == "+" || attr.StartsWith("D");
            e.Attributes = attr;
            long.TryParse(cur.GetValueOrDefault("Size", ""), out var sz); e.Size = sz;
            long.TryParse(cur.GetValueOrDefault("Packed Size", ""), out var pk); e.Packed = pk;
            var mod = cur.GetValueOrDefault("Modified", "");
            if (mod.Length >= 19 && DateTime.TryParseExact(mod[..19], "yyyy-MM-dd HH:mm:ss", CultureInfo.InvariantCulture, DateTimeStyles.None, out var dt)) e.Modified = dt;
            e.Crc = cur.GetValueOrDefault("CRC", "");
            e.Encrypted = cur.GetValueOrDefault("Encrypted", "") == "+";
            e.Method = cur.GetValueOrDefault("Method", "");
            info.Entries.Add(e);
            cur.Clear();
        }
        for (; i < lines.Length; i++)
        {
            var l = lines[i].TrimEnd('\r');
            if (l.Length == 0) { Flush(); continue; }
            var eq = l.IndexOf(" = ", StringComparison.Ordinal);
            if (eq > 0) cur[l[..eq].Trim()] = l[(eq + 3)..];
            else if (l.EndsWith(" =")) cur[l[..^2].Trim()] = "";
        }
        Flush();

        // single-stream formats (gz/xz/bz2) may have an empty path
        if (info.Entries.Count == 0 && info.Props.Count > 0 && (info.Type is "gzip" or "xz" or "bzip2" or "lzma"))
            info.Entries.Add(new ArchiveEntry { Path = Path.GetFileNameWithoutExtension(archive), Name = Path.GetFileNameWithoutExtension(archive) });

        // In solid archives only the first file of each block carries the packed size; per-file values are meaningless.
        if (info.Solid) foreach (var e in info.Entries) e.Packed = 0;
        foreach (var e in info.Entries)
        {
            if (e.IsFolder) info.FolderCount++;
            else { info.FileCount++; info.TotalSize += e.Size; info.TotalPacked += e.Packed; }
            if (e.Encrypted) info.AnyEncrypted = true;
        }
        if (info.TotalPacked == 0) info.TotalPacked = info.PhysicalSize;
        return info;
    }

    // --------------------------------------------------------------- Extract
    public static Task<EngineResult> ExtractAsync(string archive, ExtractOptions o, IProgress<ProgressInfo>? progress, OperationControl? ctl)
    {
        var args = new List<string> { o.KeepPaths ? "x" : "e", "-bsp1", "-bb0", "-y", Pw(o.Password), "-o" + o.OutputDir,
            o.Overwrite switch { OverwriteMode.Overwrite => "-aoa", OverwriteMode.Skip => "-aos", OverwriteMode.RenameExisting => "-aot", _ => "-aou" } };
        args.Add("--");
        args.Add(archive);
        if (o.Items != null) args.AddRange(o.Items);
        return RunAsync(args, progress, ctl);
    }

    /// <summary>Converts selected archive entries into 7-Zip item arguments (folders include their contents).</summary>
    public static List<string> ItemArgs(IEnumerable<ArchiveEntry> items)
    {
        var l = new List<string>();
        foreach (var e in items)
        {
            l.Add(e.Path);
            if (e.IsFolder) l.Add(e.Path + "\\*");
        }
        return l;
    }

    // ------------------------------------------------------------------ Test
    public static Task<EngineResult> TestAsync(string archive, string? password, IProgress<ProgressInfo>? progress, OperationControl? ctl) =>
        RunAsync(new[] { "t", "-bsp1", "-bb1", Pw(password), "--", archive }, progress, ctl);

    // ---------------------------------------------------------------- Delete
    public static Task<EngineResult> DeleteAsync(string archive, IEnumerable<ArchiveEntry> items, string? password, IProgress<ProgressInfo>? progress, OperationControl? ctl)
    {
        var args = new List<string> { "d", "-bsp1", "-bb0", "-y", Pw(password), "--", archive };
        args.AddRange(ItemArgs(items));
        return RunAsync(args, progress, ctl);
    }

    // ---------------------------------------------------------------- Rename
    public static Task<EngineResult> RenameAsync(string archive, ArchiveInfo info, ArchiveEntry item, string newName, string? password, IProgress<ProgressInfo>? progress, OperationControl? ctl)
    {
        var parent = item.Path.Contains('\\') ? item.Path[..item.Path.LastIndexOf('\\')] + "\\" : "";
        var newPath = parent + newName;
        var args = new List<string> { "rn", "-bsp1", "-bb0", "-y", Pw(password), "--", archive };
        if (!item.Virtual) { args.Add(item.Path); args.Add(newPath); }
        if (item.IsFolder)
        {
            foreach (var e in info.Entries.Where(e => e.Path.StartsWith(item.Path + "\\", StringComparison.OrdinalIgnoreCase)))
            { args.Add(e.Path); args.Add(newPath + e.Path[item.Path.Length..]); }
        }
        return RunAsync(args, progress, ctl);
    }

    // ------------------------------------------------------------------ Add
    public static string TypeSwitch(string format) => format.ToLowerInvariant() switch
    {
        "zip" => "zip", "tar" => "tar", "gz" => "gzip", "bz2" => "bzip2", "xz" => "xz", "wim" => "wim", _ => "7z"
    };

    public static List<string> CompressionSwitches(string format, CompressOptions o)
    {
        var f = format.ToLowerInvariant();
        var a = new List<string> { "-t" + TypeSwitch(f) };
        if (f is "tar" or "wim") return a;
        a.Add("-mx=" + Math.Clamp(o.Level, 0, 9));
        if (f == "7z")
        {
            if (!string.IsNullOrWhiteSpace(o.Method) && o.Level > 0) a.Add("-m0=" + o.Method);
            if (!string.IsNullOrWhiteSpace(o.Dictionary) && o.Level > 0 && o.Method is "" or "LZMA2" or "LZMA") a.Add("-md=" + o.Dictionary);
            a.Add(o.Solid ? "-ms=on" : "-ms=off");
        }
        else if (f == "zip")
        {
            if (!string.IsNullOrWhiteSpace(o.Method) && o.Level > 0) a.Add("-mm=" + o.Method);
        }
        if (f is "7z" or "zip" or "xz" or "bz2")
            a.Add(o.Threads > 0 ? "-mmt=" + o.Threads : "-mmt=on");
        if (!string.IsNullOrEmpty(o.Password) && f is "7z" or "zip")
        {
            a.Add("-p" + o.Password);
            if (f == "7z" && o.EncryptNames) a.Add("-mhe=on");
            if (f == "zip") a.Add("-mem=" + (o.ZipEncryption == "ZipCrypto" ? "ZipCrypto" : "AES256"));
        }
        return a;
    }

    static IEnumerable<string> Excludes(string masks) =>
        masks.Split(new[] { ';', ',', '\n' }, StringSplitOptions.RemoveEmptyEntries | StringSplitOptions.TrimEntries).Select(m => "-xr!" + m);

    /// <summary>Create (or update) an archive. Handles tar.* two-step, SFX, comment and volumes.</summary>
    public static async Task<EngineResult> CreateAsync(string archivePath, IList<string> inputs, CompressOptions o, IProgress<ProgressInfo>? progress, OperationControl? ctl)
    {
        var f = o.Format.ToLowerInvariant();
        if (o.Sfx) f = "7z";
        string workDir = Path.GetDirectoryName(Path.GetFullPath(inputs[0])) ?? Environment.CurrentDirectory;

        if (f is "tar.gz" or "tar.bz2" or "tar.xz")
        {
            var tmpDir = Directory.CreateTempSubdirectory("sinduk-tar-").FullName;
            var baseName = Path.GetFileName(archivePath);
            baseName = baseName[..baseName.LastIndexOf('.')];          // name.tar
            if (!baseName.EndsWith(".tar", StringComparison.OrdinalIgnoreCase)) baseName += ".tar";
            var tarPath = Path.Combine(tmpDir, baseName);
            try
            {
                var p1 = new Progress<ProgressInfo>(p => progress?.Report(new ProgressInfo { Percent = p.Percent * 0.4, CurrentFile = p.CurrentFile, Phase = "Packing TAR" }));
                var a1 = new List<string> { "a", "-ttar", "-bsp1", "-bb0", "-y", "-ssw" };
                a1.AddRange(Excludes(o.ExcludeMasks));
                a1.Add("--"); a1.Add(tarPath); a1.AddRange(inputs);
                var r1 = await RunAsync(a1, p1, ctl, workDir);
                if (!r1.Ok || r1.Cancelled) return r1;
                var inner = f[4..];
                var p2 = new Progress<ProgressInfo>(p => progress?.Report(new ProgressInfo { Percent = 40 + p.Percent * 0.6, CurrentFile = p.CurrentFile, Phase = "Compressing" }));
                var a2 = new List<string> { "a", "-bsp1", "-bb0", "-y" };
                a2.AddRange(CompressionSwitches(inner, o));
                if (!string.IsNullOrWhiteSpace(o.VolumeSize)) a2.Add("-v" + o.VolumeSize);
                if (File.Exists(archivePath)) File.Delete(archivePath);
                a2.Add("--"); a2.Add(archivePath); a2.Add(tarPath);
                var r2 = await RunAsync(a2, p2, ctl, tmpDir);
                if (r2.Ok && !r2.Cancelled && o.DeleteAfter) DeleteInputs(inputs);
                return r2;
            }
            finally { try { Directory.Delete(tmpDir, true); } catch { } }
        }

        if (f is "gz" or "bz2" or "xz" && (inputs.Count != 1 || Directory.Exists(inputs[0])))
            return new EngineResult { ExitCode = 2, Error = $"ERROR: .{f} can hold only one file. Choose TAR.{f.ToUpperInvariant()} to pack folders or several files." };

        var target = o.Sfx ? Path.Combine(Path.GetTempPath(), "sinduk-sfx-" + Guid.NewGuid().ToString("N") + ".7z") : archivePath;
        var args = new List<string> { "a", "-bsp1", "-bb0", "-y", "-ssw" };
        args.AddRange(CompressionSwitches(f, o));
        if (!string.IsNullOrWhiteSpace(o.VolumeSize) && !o.Sfx) args.Add("-v" + o.VolumeSize);
        if (o.DeleteAfter) args.Add("-sdel");
        if (o.StoreFullPaths) args.Add("-spf2");
        args.AddRange(Excludes(o.ExcludeMasks));
        args.Add("--");
        args.Add(target);
        args.AddRange(inputs);
        var res = await RunAsync(args, progress, ctl, workDir);
        if (!res.Ok || res.Cancelled) { if (o.Sfx) TryDelete(target); return res; }

        if (o.Sfx)
        {
            try
            {
                if (!File.Exists(SfxModule)) return new EngineResult { ExitCode = 2, Error = "ERROR: SFX module 7z.sfx is missing." };
                using (var outF = File.Create(archivePath))
                {
                    using (var m = File.OpenRead(SfxModule)) await m.CopyToAsync(outF);
                    using (var a = File.OpenRead(target)) await a.CopyToAsync(outF);
                }
            }
            finally { TryDelete(target); }
        }
        if (f == "zip" && !string.IsNullOrWhiteSpace(o.Comment) && string.IsNullOrWhiteSpace(o.VolumeSize))
        {
            try { ZipComment.Write(archivePath, o.Comment); }
            catch (Exception ex) { res.Error += "\nWARNING: could not write ZIP comment: " + ex.Message; }
        }
        return res;
    }

    /// <summary>Add files to an existing archive, optionally into a folder inside it.</summary>
    public static async Task<EngineResult> AddToAsync(string archive, IList<string> files, string innerFolder, ArchiveInfo info, IProgress<ProgressInfo>? progress, OperationControl? ctl)
    {
        var fmt = info.Type.ToLowerInvariant() switch { "zip" => "zip", "tar" => "tar", "wim" => "wim", _ => "7z" };
        var o = new CompressOptions { Format = fmt, Level = 5, Password = info.Password, EncryptNames = info.Props.GetValueOrDefault("Encrypted", "") == "+" || info.Type == "7z" && info.Password != null };
        string? staging = null;
        var inputs = files;
        string workDir = Path.GetDirectoryName(files[0])!;
        if (!string.IsNullOrEmpty(innerFolder))
        {
            staging = Directory.CreateTempSubdirectory("sinduk-add-").FullName;
            var dest = Path.Combine(staging, innerFolder);
            Directory.CreateDirectory(dest);
            foreach (var f in files)
            {
                if (Directory.Exists(f)) CopyDir(f, Path.Combine(dest, Path.GetFileName(f)));
                else File.Copy(f, Path.Combine(dest, Path.GetFileName(f)), true);
            }
            inputs = new List<string> { innerFolder.Split('\\')[0] };
            workDir = staging;
        }
        try
        {
            var args = new List<string> { "a", "-bsp1", "-bb0", "-y", "-ssw" };
            args.AddRange(CompressionSwitches(fmt, o));
            args.RemoveAll(a => a.StartsWith("-ms=") || a.StartsWith("-mx="));
            args.Add("--"); args.Add(archive); args.AddRange(inputs);
            return await RunAsync(args, progress, ctl, workDir);
        }
        finally { if (staging != null) try { Directory.Delete(staging, true); } catch { } }
    }

    // ------------------------------------------------------------- Benchmark
    public static Task<EngineResult> BenchmarkAsync(int threads, string dict, Action<string> onLine, OperationControl ctl)
    {
        var a = new List<string> { "b" };
        if (threads > 0) a.Add("-mmt" + threads);
        if (!string.IsNullOrEmpty(dict)) a.Add("-md" + dict);
        return RunAsync(a, null, ctl, null, true, onLine);
    }

    // ---------------------------------------------------------------- helpers
    public static void CopyDir(string src, string dst)
    {
        Directory.CreateDirectory(dst);
        foreach (var f in Directory.GetFiles(src)) File.Copy(f, Path.Combine(dst, Path.GetFileName(f)), true);
        foreach (var d in Directory.GetDirectories(src)) CopyDir(d, Path.Combine(dst, Path.GetFileName(d)));
    }

    static void DeleteInputs(IEnumerable<string> inputs)
    {
        foreach (var i in inputs)
        {
            try
            {
                if (Directory.Exists(i)) Directory.Delete(i, true);
                else if (File.Exists(i)) File.Delete(i);
            }
            catch { }
        }
    }

    public static void TryDelete(string p) { try { if (File.Exists(p)) File.Delete(p); } catch { } }

    public static string DefaultExtension(CompressOptions o) => o.Sfx ? ".exe" : "." + o.Format.ToLowerInvariant();

    /// <summary>Strips archive extensions (incl. .tar.gz, .part1.rar, .7z.001) to get a base name.</summary>
    public static string BaseName(string archive)
    {
        var n = Path.GetFileName(archive);
        n = Regex.Replace(n, @"\.(part\d+\.rar|7z\.\d{3}|zip\.\d{3}|\d{3})$", "", RegexOptions.IgnoreCase);
        n = Regex.Replace(n, @"\.tar\.(gz|bz2|xz|zst|lz)$", "", RegexOptions.IgnoreCase);
        var e = Path.GetExtension(n);
        if (e.Length > 0 && e.Length <= 6) n = n[..^e.Length];
        return n.Length == 0 ? "archive" : n;
    }

    public static string UniquePath(string path)
    {
        if (!File.Exists(path) && !Directory.Exists(path)) return path;
        var dir = Path.GetDirectoryName(path)!;
        var name = Path.GetFileName(path);
        string ext = "";
        foreach (var multi in new[] { ".tar.gz", ".tar.bz2", ".tar.xz" })
            if (name.EndsWith(multi, StringComparison.OrdinalIgnoreCase)) { ext = name[^multi.Length..]; name = name[..^multi.Length]; break; }
        if (ext == "") { ext = Path.GetExtension(name); name = Path.GetFileNameWithoutExtension(name); }
        for (int i = 2; ; i++)
        {
            var p = Path.Combine(dir, $"{name} ({i}){ext}");
            if (!File.Exists(p) && !Directory.Exists(p)) return p;
        }
    }
}
