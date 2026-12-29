using System.Collections.ObjectModel;
using System.ComponentModel;
using System.Text.RegularExpressions;
using System.Windows;
using System.Windows.Controls;
using Microsoft.Win32;
using Sinduk.Core;
using Sinduk.Dialogs;

namespace Sinduk.Views;

public sealed class TestRow : INotifyPropertyChanged
{
    string _result = "Waiting";
    public string Path { get; init; } = "";
    public string Name => System.IO.Path.GetFileName(Path);
    public string Result { get => _result; set { _result = value; PropertyChanged?.Invoke(this, new(nameof(Result))); } }
    public event PropertyChangedEventHandler? PropertyChanged;
}

public partial class ToolsView : UserControl
{
    readonly ObservableCollection<TestRow> _tests = new();
    readonly ObservableCollection<FindResult> _found = new();
    CancellationTokenSource? _findCts;
    OperationControl? _bench;

    public ToolsView()
    {
        InitializeComponent();
        TestGrid.ItemsSource = _tests;
        FindGrid.ItemsSource = _found;
        BenchThreads.Items.Add(new ComboBoxItem { Content = "Auto", Tag = 0 });
        for (int i = 1; i <= Environment.ProcessorCount; i++) BenchThreads.Items.Add(new ComboBoxItem { Content = i.ToString(), Tag = i });
        BenchThreads.SelectedIndex = 0;
        BackupSrc.Text = Settings.Current.BackupSource;
        BackupDst.Text = Settings.Current.BackupTarget;
        foreach (ComboBoxItem i in BackupKeep.Items) if ((string)i.Tag == Settings.Current.BackupKeep.ToString()) BackupKeep.SelectedItem = i;
        if (BackupKeep.SelectedIndex < 0) BackupKeep.SelectedIndex = 2;
        FindFolder.Text = Environment.GetFolderPath(Environment.SpecialFolder.UserProfile) is { } up ? Path.Combine(up, "Downloads") : "";
        TabTest.IsChecked = true;
    }

    Window? Owner => Window.GetWindow(this);

    public void ShowTool(string tool, string path)
    {
        var rb = tool switch { "repair" => TabRepair, "convert" => TabConvert, "find" => TabFind, "benchmark" => TabBench, "backup" => TabBackup, _ => TabTest };
        rb.IsChecked = true;
        if (string.IsNullOrEmpty(path)) return;
        if (tool == "convert") ConvertBox.Text = path;
        else if (tool == "repair") RepairBox.Text = path;
        else if (tool == "test") _tests.Add(new TestRow { Path = path });
    }

    void Tab_Checked(object sender, RoutedEventArgs e)
    {
        if (!IsInitialized || PageTest == null) return;
        var key = (string)((FrameworkElement)sender).Tag;
        PageTest.Visibility = key == "test" ? Visibility.Visible : Visibility.Collapsed;
        PageRepair.Visibility = key == "repair" ? Visibility.Visible : Visibility.Collapsed;
        PageConvert.Visibility = key == "convert" ? Visibility.Visible : Visibility.Collapsed;
        PageFind.Visibility = key == "find" ? Visibility.Visible : Visibility.Collapsed;
        PageBench.Visibility = key == "benchmark" ? Visibility.Visible : Visibility.Collapsed;
        PageBackup.Visibility = key == "backup" ? Visibility.Visible : Visibility.Collapsed;
        if (key == "backup") RefreshBackups();
    }

    static string[] PickArchives(string title)
    {
        var d = new OpenFileDialog { Title = title, Multiselect = true, Filter = "Archives|" + string.Join(";", SevenZip.ReadableExtensions.Select(e => "*" + e)) + "|All files|*.*" };
        return d.ShowDialog() == true ? d.FileNames : Array.Empty<string>();
    }

    // ------------------------------------------------------------------ TEST
    void TestAdd_Click(object sender, RoutedEventArgs e)
    {
        foreach (var f in PickArchives("Archives to test")) if (!_tests.Any(t => t.Path == f)) _tests.Add(new TestRow { Path = f });
    }

    void TestGrid_Drop(object sender, DragEventArgs e)
    {
        e.Handled = true;
        if (e.Data.GetData(DataFormats.FileDrop) is string[] f)
            foreach (var p in f.Where(File.Exists)) _tests.Add(new TestRow { Path = p });
    }

    async void TestRun_Click(object sender, RoutedEventArgs e)
    {
        if (_tests.Count == 0) TestAdd_Click(sender, e);
        foreach (var t in _tests.ToList())
        {
            t.Result = "Testing…";
            var info = await Ops.OpenAsync(Owner, t.Path, null, quiet: true);
            if (info == null) { t.Result = "✖ Cannot open (not an archive, damaged, or password not given)"; continue; }
            string? pw = info.Password;
            if (pw == null && info.AnyEncrypted) pw = PasswordDialog.Ask(Owner, t.Name);
            var res = await ProgressWindow.RunAsync(Owner, "Testing " + t.Name, info.TotalSize, (p, c) => SevenZip.TestAsync(t.Path, pw, p, c));
            t.Result = res.Cancelled ? "Cancelled" : res.ExitCode == 0 ? $"✔ OK — {info.FileCount:N0} files, {Format.Bytes(info.TotalSize)}"
                     : res.WrongPassword ? "✖ Wrong password" : "✖ " + res.Message.Replace("\n", " · ");
        }
    }

    // ---------------------------------------------------------------- REPAIR
    void RepairPick_Click(object sender, RoutedEventArgs e) { if (PickArchives("Damaged archive").FirstOrDefault() is { } p) RepairBox.Text = p; }

    async void Repair_Click(object sender, RoutedEventArgs e)
    {
        var src = RepairBox.Text.Trim();
        if (!File.Exists(src)) { RepairPick_Click(sender, e); src = RepairBox.Text.Trim(); if (!File.Exists(src)) return; }
        var info = await Ops.OpenAsync(Owner, src, null, quiet: true);
        var tmp = Ops.TempDir("repair");
        try
        {
            var o = new ExtractOptions { OutputDir = tmp, Overwrite = OverwriteMode.Overwrite, KeepPaths = true, Password = info?.Password };
            var r1 = await ProgressWindow.RunAsync(Owner, "Reading what can be recovered", info?.TotalSize ?? 0, (p, c) => SevenZip.ExtractAsync(src, o, p, c));
            if (r1.Cancelled) return;
            var files = Directory.GetFiles(tmp, "*", SearchOption.AllDirectories);
            if (files.Length == 0) { RepairResult.Text = "Nothing could be recovered from this archive.\n" + r1.Message; return; }
            var isZip = src.EndsWith(".zip", StringComparison.OrdinalIgnoreCase) || info?.Type == "zip";
            var target = SevenZip.UniquePath(Path.Combine(Path.GetDirectoryName(src)!, SevenZip.BaseName(src) + "_repaired" + (isZip ? ".zip" : ".7z")));
            var inputs = Directory.GetFileSystemEntries(tmp).ToList();
            var co = new CompressOptions { Format = isZip ? "zip" : "7z", Level = 5, Password = info?.Password };
            if (await Ops.CreateAsync(Owner, target, inputs, co))
            {
                var total = info?.FileCount ?? 0;
                RepairResult.Text = $"Recovered {files.Length:N0}" + (total > 0 ? $" of {total:N0}" : "") + $" file(s) into {Path.GetFileName(target)}." +
                                    (r1.ExitCode == 0 ? " The original had no errors." : "\nProblems found: " + r1.Message.Replace("\n", " · "));
                Ops.Reveal(target);
            }
        }
        finally { try { Directory.Delete(tmp, true); } catch { } }
    }

    // --------------------------------------------------------------- CONVERT
    void ConvertPick_Click(object sender, RoutedEventArgs e) { var f = PickArchives("Archives to convert"); if (f.Length > 0) ConvertBox.Text = string.Join(";", f); }

    async void Convert_Click(object sender, RoutedEventArgs e)
    {
        var sources = ConvertBox.Text.Split(';', StringSplitOptions.RemoveEmptyEntries | StringSplitOptions.TrimEntries).Where(File.Exists).ToList();
        if (sources.Count == 0) { ConvertPick_Click(sender, e); sources = ConvertBox.Text.Split(';', StringSplitOptions.RemoveEmptyEntries).Where(File.Exists).ToList(); if (sources.Count == 0) return; }
        var fmt = (ConvertFormat.SelectedItem as ComboBoxItem)?.Content as string ?? "7z";
        var level = int.Parse((string)((ConvertLevel.SelectedItem as ComboBoxItem)?.Tag ?? "5"));
        var log = new List<string>();
        foreach (var src in sources)
        {
            var info = await Ops.OpenAsync(Owner, src);
            if (info == null) { log.Add($"✖ {Path.GetFileName(src)}: cannot open"); continue; }
            var tmp = Ops.TempDir("convert");
            try
            {
                var o = new ExtractOptions { OutputDir = tmp, Overwrite = OverwriteMode.Overwrite, KeepPaths = true, Password = info.Password };
                if (!await Ops.ExtractAsync(Owner, src, o, info)) { log.Add($"✖ {Path.GetFileName(src)}: extraction failed"); continue; }
                var target = SevenZip.UniquePath(Path.Combine(Path.GetDirectoryName(src)!, SevenZip.BaseName(src) + "." + fmt));
                var co = new CompressOptions { Format = fmt, Level = level, Password = string.IsNullOrEmpty(ConvertPw.Password) ? null : ConvertPw.Password };
                var inputs = Directory.GetFileSystemEntries(tmp).ToList();
                if (inputs.Count == 0) { log.Add($"✖ {Path.GetFileName(src)}: archive is empty"); continue; }
                if (await Ops.CreateAsync(Owner, target, inputs, co))
                {
                    log.Add($"✔ {Path.GetFileName(src)} → {Path.GetFileName(target)} ({Format.Bytes(info.PhysicalSize)} → {Format.Bytes(new FileInfo(target).Length)})");
                    if (ConvertDelete.IsChecked == true) SevenZip.TryDelete(src);
                }
                else log.Add($"✖ {Path.GetFileName(src)}: could not create {fmt}");
            }
            finally { try { Directory.Delete(tmp, true); } catch { } }
        }
        ConvertResult.Text = string.Join("\n", log);
    }

    // ------------------------------------------------------------------ FIND
    void FindPick_Click(object sender, RoutedEventArgs e)
    {
        var d = new OpenFolderDialog { Title = "Folder to search" };
        if (d.ShowDialog() == true) FindFolder.Text = d.FolderName;
    }

    async void Find_Click(object sender, RoutedEventArgs e)
    {
        if (_findCts != null) { _findCts.Cancel(); return; }
        var folder = FindFolder.Text.Trim();
        if (!Directory.Exists(folder)) { FindStatus.Text = "Choose a folder first."; return; }
        var q = FindNameBox.Text.Trim();
        Regex? rx = q.Length == 0 ? null : new Regex("^" + Regex.Escape(q.Contains('*') || q.Contains('?') ? q : "*" + q + "*").Replace("\\*", ".*").Replace("\\?", ".") + "$", RegexOptions.IgnoreCase);
        var masks = FindMask.Text.Split(';', StringSplitOptions.RemoveEmptyEntries | StringSplitOptions.TrimEntries);
        _found.Clear();
        _findCts = new CancellationTokenSource();
        var ct = _findCts.Token;
        FindBtn.Content = Strings.T("Cancel");
        int scanned = 0;
        try
        {
            var opts = new EnumerationOptions { RecurseSubdirectories = FindRecursive.IsChecked == true, IgnoreInaccessible = true };
            var archives = await Task.Run(() => masks.SelectMany(m => Directory.EnumerateFiles(folder, m, opts)).Distinct().ToList(), ct);
            foreach (var a in archives)
            {
                if (ct.IsCancellationRequested) break;
                scanned++;
                FindStatus.Text = $"Searching {scanned}/{archives.Count}: {Path.GetFileName(a)}";
                var (info, _) = await SevenZip.ListAsync(a, null, ct);
                if (info == null) continue;
                foreach (var en in info.Entries.Where(x => !x.IsFolder && (rx == null || rx.IsMatch(x.Name))))
                    _found.Add(new FindResult { Archive = a, Path = en.Path, Size = en.Size, Modified = en.Modified });
            }
            FindStatus.Text = $"{_found.Count:N0} file(s) found in {scanned:N0} archive(s)" + (ct.IsCancellationRequested ? " (stopped)" : "");
        }
        catch (OperationCanceledException) { FindStatus.Text = "Stopped."; }
        catch (Exception ex) { FindStatus.Text = ex.Message; }
        finally { _findCts = null; FindBtn.Content = Strings.T("Find"); }
    }

    async void FindGrid_DoubleClick(object sender, System.Windows.Input.MouseButtonEventArgs e)
    {
        if (FindGrid.SelectedItem is FindResult r && MainWindow.Instance != null) await MainWindow.Instance.OpenArchive(r.Archive);
    }

    // ------------------------------------------------------------- BENCHMARK
    async void Bench_Click(object sender, RoutedEventArgs e)
    {
        if (_bench != null) { _bench.Cancel(); return; }
        _bench = new OperationControl();
        BenchBtn.Content = "Stop";
        BenchLog.Text = ""; BenchComp.Text = BenchDecomp.Text = BenchTotal.Text = "…";
        var threads = (BenchThreads.SelectedItem as ComboBoxItem)?.Tag is int t ? t : 0;
        var dict = (BenchDict.SelectedItem as ComboBoxItem)?.Tag as string ?? "";
        try
        {
            await SevenZip.BenchmarkAsync(threads, dict, line => Dispatcher.Invoke(() =>
            {
                BenchLog.AppendText(line + Environment.NewLine);
                BenchLog.ScrollToEnd();
                ParseBench(line);
            }), _bench);
        }
        finally { _bench = null; BenchBtn.Content = Strings.T("Start"); }
    }

    void ParseBench(string line)
    {
        var l = line.Trim();
        if (l.StartsWith("Avr:"))
        {
            var halves = l[4..].Split('|');
            var c = halves[0].Split(' ', StringSplitOptions.RemoveEmptyEntries);
            if (c.Length >= 3) BenchComp.Text = c[2] + " MIPS";
            if (halves.Length > 1)
            {
                var d = halves[1].Split(' ', StringSplitOptions.RemoveEmptyEntries);
                if (d.Length >= 3) BenchDecomp.Text = d[2] + " MIPS";
            }
        }
        else if (l.StartsWith("Tot:"))
        {
            var p = l[4..].Split(' ', StringSplitOptions.RemoveEmptyEntries);
            if (p.Length >= 3) BenchTotal.Text = p[2] + " MIPS";
        }
    }

    // ---------------------------------------------------------------- BACKUP
    void BackupSrc_Click(object sender, RoutedEventArgs e) { var d = new OpenFolderDialog { Title = "Folder to back up" }; if (d.ShowDialog() == true) BackupSrc.Text = d.FolderName; }
    void BackupDst_Click(object sender, RoutedEventArgs e) { var d = new OpenFolderDialog { Title = "Save backups to" }; if (d.ShowDialog() == true) { BackupDst.Text = d.FolderName; RefreshBackups(); } }

    IEnumerable<FileInfo> ExistingBackups()
    {
        var src = BackupSrc.Text.Trim().TrimEnd('\\');
        var dst = BackupDst.Text.Trim();
        if (src.Length == 0 || !Directory.Exists(dst)) return Enumerable.Empty<FileInfo>();
        var name = Path.GetFileName(src);
        var rx = new Regex("^" + Regex.Escape(name) + @"_\d{4}-\d{2}-\d{2}_\d{4,6}\.(7z|zip)$", RegexOptions.IgnoreCase);
        return new DirectoryInfo(dst).EnumerateFiles().Where(f => rx.IsMatch(f.Name)).OrderByDescending(f => f.Name);
    }

    void RefreshBackups()
    {
        var list = ExistingBackups().Select(f => Tuple.Create(f.Name, Format.Bytes(f.Length) + "  ·  " + f.LastWriteTime.ToString("dd MMM yyyy HH:mm"))).ToList();
        BackupList.ItemsSource = list;
        BackupNone.Visibility = list.Count == 0 ? Visibility.Visible : Visibility.Collapsed;
    }

    async void Backup_Click(object sender, RoutedEventArgs e)
    {
        var src = BackupSrc.Text.Trim().TrimEnd('\\');
        var dst = BackupDst.Text.Trim();
        if (!Directory.Exists(src)) { MessageDialog.Show(Owner, Strings.T("Quick backup"), "Choose the folder to back up.", false); return; }
        if (dst.Length == 0) { MessageDialog.Show(Owner, Strings.T("Quick backup"), "Choose where to save backups.", false); return; }
        if (Path.GetFullPath(dst).StartsWith(Path.GetFullPath(src) + "\\", StringComparison.OrdinalIgnoreCase))
        { MessageDialog.Show(Owner, Strings.T("Quick backup"), "The backup folder cannot be inside the folder being backed up.", false); return; }
        Directory.CreateDirectory(dst);
        var fmt = (BackupFormat.SelectedItem as ComboBoxItem)?.Content as string ?? "7z";
        var keep = int.Parse((string)((BackupKeep.SelectedItem as ComboBoxItem)?.Tag ?? "10"));
        Settings.Current.BackupSource = src; Settings.Current.BackupTarget = dst; Settings.Current.BackupKeep = keep; Settings.Save();
        var target = Path.Combine(dst, $"{Path.GetFileName(src)}_{DateTime.Now:yyyy-MM-dd_HHmmss}.{fmt}");
        var o = Settings.Current.Compression.Clone();
        o.Format = fmt; o.Sfx = false; o.VolumeSize = ""; o.DeleteAfter = false; o.Comment = "";
        o.Password = string.IsNullOrEmpty(BackupPw.Password) ? null : BackupPw.Password;
        if (await Ops.CreateAsync(Owner, target, new List<string> { src }, o))
        {
            if (keep > 0) foreach (var old in ExistingBackups().Skip(keep)) try { old.Delete(); } catch { }
            RefreshBackups();
            MainWindow.Instance?.Toast("Backup complete", Path.GetFileName(target));
        }
    }
}
