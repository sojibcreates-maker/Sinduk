using System.Text;

namespace Sinduk.Core;

/// <summary>Headless engine test used by CI: create, list, test, extract, encrypt, rename, delete, convert, SFX.</summary>
public static class SelfTest
{
    public static async Task<int> RunAsync(string logPath)
    {
        var log = new StringBuilder();
        int failures = 0;
        void Check(string name, bool ok, string detail = "")
        {
            log.AppendLine($"{(ok ? "PASS" : "FAIL")}  {name} {detail}");
            if (!ok) failures++;
        }
        var root = Path.Combine(Path.GetTempPath(), "sinduk-selftest-" + Guid.NewGuid().ToString("N")[..6]);
        try
        {
            var src = Path.Combine(root, "src", "Data");
            Directory.CreateDirectory(Path.Combine(src, "sub"));
            File.WriteAllText(Path.Combine(src, "hello.txt"), string.Concat(Enumerable.Repeat("Hello Sinduk! সিন্দুক ", 2000)));
            File.WriteAllText(Path.Combine(src, "sub", "notes.md"), "# notes\n" + new string('x', 5000));
            File.WriteAllBytes(Path.Combine(src, "sub", "rand.bin"), Enumerable.Range(0, 300_000).Select(i => (byte)(i * 7919 % 251)).ToArray());
            File.WriteAllText(Path.Combine(src, "skip.tmp"), "temp");
            Check("engine present", SevenZip.Available, SevenZip.ExePath);

            foreach (var fmt in new[] { "7z", "zip", "tar", "tar.gz", "tar.xz", "tar.bz2" })
            {
                var arc = Path.Combine(root, "out", "data." + fmt);
                Directory.CreateDirectory(Path.GetDirectoryName(arc)!);
                var r = await SevenZip.CreateAsync(arc, new[] { src }, new CompressOptions { Format = fmt, Level = 5, ExcludeMasks = "*.tmp" }, null, null);
                Check($"create {fmt}", r.Ok && File.Exists(arc), r.Message);
                var (info, lr) = await SevenZip.ListAsync(arc);
                bool listed = info != null && (fmt.StartsWith("tar.") ? info.Entries.Count >= 1 : info.Entries.Any(e => e.Path.EndsWith("notes.md")) && !info.Entries.Any(e => e.Name == "skip.tmp"));
                Check($"list {fmt}", listed, info == null ? lr.Message : $"{info.Entries.Count} entries, type {info.Type}");
                if (!listed) log.AppendLine(lr.Output.Length > 2000 ? lr.Output[..2000] : lr.Output);
                var t = await SevenZip.TestAsync(arc, null, null, null);
                Check($"test {fmt}", t.ExitCode == 0, t.Message);
            }

            // encryption with hidden names
            var enc = Path.Combine(root, "out", "secret.7z");
            var er = await SevenZip.CreateAsync(enc, new[] { src }, new CompressOptions { Format = "7z", Password = "pässwörd", EncryptNames = true }, null, null);
            Check("create encrypted 7z", er.Ok, er.Message);
            var (_, nolist) = await SevenZip.ListAsync(enc);
            Check("encrypted list needs password", nolist.WrongPassword, nolist.Message);
            var (einfo, _) = await SevenZip.ListAsync(enc, "pässwörd");
            Check("encrypted list with password", einfo != null && einfo.Entries.Count > 0);
            var ex = Path.Combine(root, "extract-enc");
            var xr = await SevenZip.ExtractAsync(enc, new ExtractOptions { OutputDir = ex, Password = "pässwörd" }, null, null);
            Check("extract encrypted", xr.Ok && File.Exists(Path.Combine(ex, "Data", "hello.txt")), xr.Message);
            var wr = await SevenZip.ExtractAsync(enc, new ExtractOptions { OutputDir = ex + "2", Password = "wrong" }, null, null);
            Check("wrong password detected", wr.WrongPassword, wr.Message);

            // zip AES + comment
            var zipc = Path.Combine(root, "out", "comment.zip");
            var zr = await SevenZip.CreateAsync(zipc, new[] { src }, new CompressOptions { Format = "zip", Password = "abc", Comment = "Made with Sinduk" }, null, null);
            Check("zip AES + comment", zr.Ok && ZipComment.Read(zipc) == "Made with Sinduk", ZipComment.Read(zipc));
            var zt = await SevenZip.TestAsync(zipc, "abc", null, null);
            Check("zip with comment still valid", zt.ExitCode == 0, zt.Message);

            // rename + delete inside 7z
            var a7 = Path.Combine(root, "out", "data.7z");
            var (i7, _) = await SevenZip.ListAsync(a7);
            var note = i7!.Entries.First(e => e.Name == "notes.md");
            var rn = await SevenZip.RenameAsync(a7, i7, note, "renamed.md", null, null, null);
            var (i7b, _) = await SevenZip.ListAsync(a7);
            Check("rename inside archive", rn.Ok && i7b!.Entries.Any(e => e.Name == "renamed.md"), rn.Message);
            var del = await SevenZip.DeleteAsync(a7, i7b!.Entries.Where(e => e.Name == "rand.bin"), null, null, null);
            var (i7c, _) = await SevenZip.ListAsync(a7);
            Check("delete inside archive", del.Ok && !i7c!.Entries.Any(e => e.Name == "rand.bin"), del.Message);

            // add into subfolder of existing archive
            var extra = Path.Combine(root, "extra.txt"); File.WriteAllText(extra, "extra");
            var add = await SevenZip.AddToAsync(a7, new[] { extra }, "Data\\sub", i7c!, null, null);
            var (i7d, _) = await SevenZip.ListAsync(a7);
            Check("add into archive folder", add.Ok && i7d!.Entries.Any(e => e.Path.Equals("Data\\sub\\extra.txt", StringComparison.OrdinalIgnoreCase)), add.Message);

            // volumes
            var vol = Path.Combine(root, "out", "split.7z");
            var vr = await SevenZip.CreateAsync(vol, new[] { src }, new CompressOptions { Format = "7z", Level = 0, VolumeSize = "100k" }, null, null);
            Check("split volumes", vr.Ok && File.Exists(vol + ".001") && File.Exists(vol + ".002"), vr.Message);
            var vt = await SevenZip.TestAsync(vol + ".001", null, null, null);
            Check("test multi-volume", vt.ExitCode == 0, vt.Message);

            // SFX
            var sfx = Path.Combine(root, "out", "self.exe");
            var sr = await SevenZip.CreateAsync(sfx, new[] { src }, new CompressOptions { Format = "7z", Sfx = true }, null, null);
            Check("self-extracting exe", sr.Ok && File.Exists(sfx) && new FileInfo(sfx).Length > 100_000, sr.Message);

            // extract with selection and no paths
            var sel = Path.Combine(root, "extract-sel");
            var sx = await SevenZip.ExtractAsync(Path.Combine(root, "out", "data.zip"), new ExtractOptions { OutputDir = sel, KeepPaths = false, Items = new[] { "Data\\sub\\notes.md" } }, null, null);
            Check("extract selected file", sx.Ok && File.Exists(Path.Combine(sel, "notes.md")), sx.Message);

            // benchmark (short)
            var ctl = new OperationControl();
            int lines = 0;
            var bt = SevenZip.BenchmarkAsync(1, "22", _ => lines++, ctl);
            await Task.WhenAny(bt, Task.Delay(8000));
            ctl.Cancel();
            await bt;
            Check("benchmark produces output", lines > 3, lines + " lines");

            Check("base name", SevenZip.BaseName(@"C:\a\movie.part1.rar") == "movie" && SevenZip.BaseName("x.tar.gz") == "x" && SevenZip.BaseName("y.7z.001") == "y");
        }
        catch (Exception e)
        {
            log.AppendLine("EXCEPTION " + e);
            failures++;
        }
        finally
        {
            try { Directory.Delete(root, true); } catch { }
        }
        log.AppendLine(failures == 0 ? "ALL PASSED" : $"{failures} FAILURE(S)");
        File.WriteAllText(logPath, log.ToString(), Encoding.UTF8);
        return failures == 0 ? 0 : 1;
    }
}
