using System.Diagnostics;
using System.Windows;
using System.Windows.Controls;
using System.Windows.Input;
using System.Windows.Media.Imaging;
using Microsoft.Win32;
using Sinduk.Core;
using Sinduk.Dialogs;

namespace Sinduk.Views;

public partial class BrowseView : UserControl
{
    ArchiveInfo? _info;
    string _archive = "";
    string _folder = "";                    // current folder inside archive ("" = root)
    Dictionary<string, List<ArchiveEntry>> _children = new(StringComparer.OrdinalIgnoreCase);
    Point _dragStart;
    bool _dragging;
    int _previewVersion;

    static readonly HashSet<string> Writable = new(StringComparer.OrdinalIgnoreCase) { "7z", "zip", "tar", "wim" };

    public BrowseView() { InitializeComponent(); }

    Window? Owner => Window.GetWindow(this);

    public async Task OpenAsync(string path, string? password = null)
    {
        Busy.Visibility = Visibility.Visible;
        try
        {
            var info = await Ops.OpenAsync(Owner, path, password);
            if (info == null) return;
            _archive = path;
            _info = info;
            Settings.AddRecent(path);
            Build();
            ArchiveName.Text = Path.GetFileName(path);
            SearchBox.Text = "";
            Navigate("");
            EmptyState.Visibility = Visibility.Collapsed;
            ArchivePane.Visibility = Visibility.Visible;
        }
        finally { Busy.Visibility = Visibility.Collapsed; }
    }

    async Task ReloadAsync()
    {
        if (_info == null) return;
        var keep = _folder;
        var (info, res) = await SevenZip.ListAsync(_archive, _info.Password);
        if (info == null) { MessageDialog.Show(Owner, "Cannot read archive", res.Message, false); return; }
        info.Password = _info.Password;
        _info = info;
        Build();
        Navigate(_children.ContainsKey(keep) ? keep : "");
    }

    void Build()
    {
        var map = new Dictionary<string, List<ArchiveEntry>>(StringComparer.OrdinalIgnoreCase) { [""] = new() };
        var folders = new Dictionary<string, ArchiveEntry>(StringComparer.OrdinalIgnoreCase);
        foreach (var e in _info!.Entries.Where(e => e.IsFolder)) folders[e.Path] = e;

        ArchiveEntry EnsureFolder(string p)
        {
            if (folders.TryGetValue(p, out var f)) return f;
            var name = p.Contains('\\') ? p[(p.LastIndexOf('\\') + 1)..] : p;
            f = new ArchiveEntry { Path = p, Name = name, IsFolder = true, Virtual = true };
            folders[p] = f;
            return f;
        }

        foreach (var e in _info.Entries)
        {
            var parts = e.Path.Split('\\');
            // make sure every ancestor exists and accumulate sizes
            string acc = "";
            for (int i = 0; i < parts.Length - 1; i++)
            {
                acc = i == 0 ? parts[0] : acc + "\\" + parts[i];
                var f = EnsureFolder(acc);
                if (!e.IsFolder) { f.Size += e.Size; f.Packed += e.Packed; }
            }
        }
        foreach (var f in folders.Values)
        {
            var parent = f.Path.Contains('\\') ? f.Path[..f.Path.LastIndexOf('\\')] : "";
            if (!map.TryGetValue(parent, out var l)) map[parent] = l = new();
            l.Add(f);
            if (!map.ContainsKey(f.Path)) map[f.Path] = new();
        }
        foreach (var e in _info.Entries.Where(e => !e.IsFolder))
        {
            var parent = e.Path.Contains('\\') ? e.Path[..e.Path.LastIndexOf('\\')] : "";
            if (!map.TryGetValue(parent, out var l)) map[parent] = l = new();
            l.Add(e);
        }
        foreach (var l in map.Values)
            l.Sort((a, b) => a.IsFolder != b.IsFolder ? (a.IsFolder ? -1 : 1) : string.Compare(a.Name, b.Name, StringComparison.CurrentCultureIgnoreCase));
        _children = map;

        var i2 = _info;
        var ratio = i2.TotalSize > 0 ? $" · ratio {i2.PhysicalSize * 100.0 / i2.TotalSize:0}%" : "";
        ArchiveMeta.Text = $"{i2.Type.ToUpperInvariant()} · {Format.Bytes(i2.PhysicalSize)} → {Format.Bytes(i2.TotalSize)}{ratio} · {i2.FileCount:N0} files"
                           + (i2.Solid ? " · solid" : "") + (i2.AnyEncrypted || i2.Password != null ? " · encrypted" : "")
                           + (Writable.Contains(i2.Type) ? "" : " · read-only");
    }

    void Navigate(string folder)
    {
        _folder = folder;
        PathCol.Visibility = Visibility.Collapsed;
        FileGrid.ItemsSource = _children.TryGetValue(folder, out var l) ? l : new List<ArchiveEntry>();
        var crumbs = new List<Tuple<string, string>> { Tuple.Create(Path.GetFileName(_archive), "") };
        string acc = "";
        if (folder.Length > 0)
            foreach (var p in folder.Split('\\'))
            {
                acc = acc.Length == 0 ? p : acc + "\\" + p;
                crumbs.Add(Tuple.Create(p, acc));
            }
        Crumbs.ItemsSource = crumbs;
        UpdateStatus();
    }

    void UpdateStatus()
    {
        var items = FileGrid.ItemsSource as IList<ArchiveEntry> ?? new List<ArchiveEntry>();
        var sel = FileGrid.SelectedItems.Cast<ArchiveEntry>().ToList();
        Status.Text = sel.Count > 0
            ? $"{sel.Count:N0} selected · {Format.Bytes(sel.Sum(s => s.Size))}"
            : $"{items.Count:N0} items · {Format.Bytes(items.Sum(s => s.Size))}";
    }

    List<ArchiveEntry> Selected() => FileGrid.SelectedItems.Cast<ArchiveEntry>().ToList();

    // --------------------------------------------------------------- events
    async void OpenBtn_Click(object sender, RoutedEventArgs e) { if (HomeView.PickArchive() is { } p) await OpenAsync(p); }

    void Close_Click(object sender, RoutedEventArgs e)
    {
        _info = null; _archive = "";
        FileGrid.ItemsSource = null;
        ArchivePane.Visibility = Visibility.Collapsed;
        EmptyState.Visibility = Visibility.Visible;
    }

    void Up_Click(object sender, RoutedEventArgs e) => GoUp();
    void GoUp()
    {
        if (SearchBox.Text.Length > 0) { SearchBox.Text = ""; return; }
        if (_folder.Length == 0) return;
        Navigate(_folder.Contains('\\') ? _folder[.._folder.LastIndexOf('\\')] : "");
    }

    void Crumb_Click(object sender, RoutedEventArgs e)
    {
        if (sender is FrameworkElement { Tag: string p }) { SearchBox.Text = ""; Navigate(p); }
    }

    void Search_Changed(object sender, TextChangedEventArgs e)
    {
        if (_info == null) return;
        var q = SearchBox.Text.Trim();
        if (q.Length == 0) { Navigate(_folder); return; }
        bool wild = q.Contains('*') || q.Contains('?');
        System.Text.RegularExpressions.Regex? rx = wild
            ? new("^" + System.Text.RegularExpressions.Regex.Escape(q).Replace("\\*", ".*").Replace("\\?", ".") + "$", System.Text.RegularExpressions.RegexOptions.IgnoreCase)
            : null;
        var res = _info.Entries.Where(x => !x.IsFolder && (rx?.IsMatch(x.Name) ?? x.Path.Contains(q, StringComparison.OrdinalIgnoreCase))).Take(20000).ToList();
        PathCol.Visibility = Visibility.Visible;
        FileGrid.ItemsSource = res;
        Status.Text = $"{res.Count:N0} match(es) for “{q}”";
    }

    async void Grid_DoubleClick(object sender, MouseButtonEventArgs e)
    {
        if (e.OriginalSource is DependencyObject d && FindParent<System.Windows.Controls.Primitives.DataGridColumnHeader>(d) != null) return;
        await OpenSelectedAsync();
    }

    async Task OpenSelectedAsync()
    {
        if (FileGrid.SelectedItem is not ArchiveEntry item) return;
        if (item.IsFolder) { SearchBox.Text = ""; Navigate(item.Path); return; }
        var dir = Ops.TempDir("open");
        var o = new ExtractOptions { OutputDir = dir, Items = new[] { item.Path }, Overwrite = OverwriteMode.Overwrite, KeepPaths = false, Password = _info!.Password };
        if (!await Ops.ExtractAsync(Owner, _archive, o, _info)) return;
        _info.Password ??= o.Password;
        var file = Path.Combine(dir, item.Name);
        if (!File.Exists(file)) return;
        if (SevenZip.LooksLikeArchive(file) && !file.EndsWith(".exe", StringComparison.OrdinalIgnoreCase)) { await OpenAsync(file); return; }
        try { Process.Start(new ProcessStartInfo(file) { UseShellExecute = true }); }
        catch (Exception ex) { MessageDialog.Show(Owner, "Cannot open file", ex.Message, false); }
    }

    async void CtxOpen_Click(object sender, RoutedEventArgs e) => await OpenSelectedAsync();

    async void Grid_KeyDown(object sender, KeyEventArgs e)
    {
        if (e.Key == Key.Enter) { e.Handled = true; await OpenSelectedAsync(); }
        else if (e.Key == Key.Back) { e.Handled = true; GoUp(); }
        else if (e.Key == Key.Delete) { e.Handled = true; Delete_Click(sender, e); }
        else if (e.Key == Key.F2) { e.Handled = true; Rename_Click(sender, e); }
        else if (e.Key == Key.F && Keyboard.Modifiers == ModifierKeys.Control) { e.Handled = true; SearchBox.Focus(); }
    }

    void SelectAll_Click(object sender, RoutedEventArgs e) => FileGrid.SelectAll();

    void CopyPath_Click(object sender, RoutedEventArgs e)
    {
        var s = string.Join(Environment.NewLine, Selected().Select(x => x.Path));
        if (s.Length > 0) try { Clipboard.SetText(s); } catch { }
    }

    async void Extract_Click(object sender, RoutedEventArgs e)
    {
        if (_info == null) return;
        var sel = Selected();
        var d = new OpenFolderDialog
        {
            Title = sel.Count > 0 ? $"Extract {sel.Count} selected item(s) to" : "Extract all to",
            InitialDirectory = Path.GetDirectoryName(_archive),
        };
        if (d.ShowDialog() != true) return;
        var target = sel.Count == 0 ? Path.Combine(d.FolderName, SevenZip.BaseName(_archive)) : d.FolderName;
        if (sel.Count == 0 && MessageDialog.Ask(Owner, "Extract all", $"Extract into a new folder?\n\n{target}", "New folder", "Directly into " + Path.GetFileName(d.FolderName)) == 1)
            target = d.FolderName;
        var o = Ops.NewOptions(target);
        o.Password = _info.Password;
        if (sel.Count > 0) o.Items = SevenZip.ItemArgs(sel);
        if (await Ops.ExtractAsync(Owner, _archive, o, _info)) _info.Password ??= o.Password;
    }

    async void Test_Click(object sender, RoutedEventArgs e) { if (_info != null) await Ops.TestAsync(Owner, _archive); }
    void Info_Click(object sender, RoutedEventArgs e) { if (_info != null) InfoDialog.Show(Owner, _info); }

    bool CheckWritable()
    {
        if (_info == null) return false;
        if (Writable.Contains(_info.Type) && _info.Volumes <= 1) return true;
        MessageDialog.Show(Owner, "Read-only archive",
            $"{_info.Type.ToUpperInvariant()} archives can be opened and extracted, but not changed. RAR creation and editing is proprietary to RARLAB.\n\nUse Tools › Convert to turn it into 7z or ZIP first.", false);
        return false;
    }

    async void Add_Click(object sender, RoutedEventArgs e)
    {
        var d = new OpenFileDialog { Title = "Add files to archive", Multiselect = true };
        if (d.ShowDialog() == true) await AddFilesAsync(d.FileNames);
    }

    async Task AddFilesAsync(IList<string> files)
    {
        if (!CheckWritable() || files.Count == 0) return;
        var where = _folder.Length == 0 ? "the root" : "“" + _folder + "”";
        if (MessageDialog.Ask(Owner, "Add to archive", $"Add {files.Count} item(s) to {where} of {Path.GetFileName(_archive)}?", "Add", Strings.T("Cancel")) != 0) return;
        var res = await ProgressWindow.RunAsync(Owner, "Adding to " + Path.GetFileName(_archive), files.Sum(Ops.SizeOf),
            (p, c) => SevenZip.AddToAsync(_archive, files, _folder, _info!, p, c));
        if (!res.Ok && !res.Cancelled) MessageDialog.Show(Owner, "Could not add files", res.Message, false);
        await ReloadAsync();
    }

    async void Delete_Click(object sender, RoutedEventArgs e)
    {
        var sel = Selected();
        if (sel.Count == 0 || !CheckWritable()) return;
        if (Settings.Current.ConfirmDelete &&
            MessageDialog.Ask(Owner, "Delete from archive", $"Permanently delete {sel.Count} item(s) from {Path.GetFileName(_archive)}?", Strings.T("Delete"), Strings.T("Cancel")) != 0) return;
        var res = await ProgressWindow.RunAsync(Owner, "Deleting from " + Path.GetFileName(_archive), 0,
            (p, c) => SevenZip.DeleteAsync(_archive, sel, _info!.Password, p, c));
        if (!res.Ok && !res.Cancelled) MessageDialog.Show(Owner, "Could not delete", res.Message, false);
        await ReloadAsync();
    }

    async void Rename_Click(object sender, RoutedEventArgs e)
    {
        if (FileGrid.SelectedItem is not ArchiveEntry item || !CheckWritable()) return;
        var name = InputDialog.Ask(Owner, Strings.T("Rename"), "New name:", item.Name);
        if (name == null || name == item.Name) return;
        if (name.IndexOfAny(Path.GetInvalidFileNameChars()) >= 0) { MessageDialog.Show(Owner, Strings.T("Rename"), "The name contains characters Windows does not allow.", false); return; }
        var res = await ProgressWindow.RunAsync(Owner, "Renaming", 0, (p, c) => SevenZip.RenameAsync(_archive, _info!, item, name, _info!.Password, p, c));
        if (!res.Ok && !res.Cancelled) MessageDialog.Show(Owner, "Could not rename", res.Message, false);
        await ReloadAsync();
    }

    // ----------------------------------------------------------- drag & drop
    void OnDragOver(object sender, DragEventArgs e)
    {
        e.Effects = _dragging ? DragDropEffects.None : DragDropEffects.Copy;
        e.Handled = true;
    }

    async void OnDrop(object sender, DragEventArgs e)
    {
        e.Handled = true;
        if (_dragging || e.Data.GetData(DataFormats.FileDrop) is not string[] files || files.Length == 0) return;
        if (_info == null || (files.Length == 1 && SevenZip.LooksLikeArchive(files[0]) && File.Exists(files[0])))
        {
            if (files.Length == 1 && File.Exists(files[0]) && SevenZip.LooksLikeArchive(files[0])) await OpenAsync(files[0]);
            else MainWindow.Instance?.ShowCreate(files);
            return;
        }
        await AddFilesAsync(files);
    }

    void Grid_MouseDown(object sender, MouseButtonEventArgs e) => _dragStart = e.GetPosition(null);

    void Grid_MouseMove(object sender, MouseEventArgs e)
    {
        if (e.LeftButton != MouseButtonState.Pressed || _dragging || _info == null) return;
        var pos = e.GetPosition(null);
        if (Math.Abs(pos.X - _dragStart.X) < SystemParameters.MinimumHorizontalDragDistance * 2 &&
            Math.Abs(pos.Y - _dragStart.Y) < SystemParameters.MinimumVerticalDragDistance * 2) return;
        if (e.OriginalSource is DependencyObject d && FindParent<DataGridRow>(d) == null) return;
        var sel = Selected();
        if (sel.Count == 0) return;
        _dragging = true;
        try
        {
            Mouse.OverrideCursor = Cursors.Wait;
            var dir = Ops.TempDir("drag");
            var o = new ExtractOptions { OutputDir = dir, Items = SevenZip.ItemArgs(sel), Overwrite = OverwriteMode.Overwrite, KeepPaths = true, Password = _info.Password };
            var res = Task.Run(() => SevenZip.ExtractAsync(_archive, o, null, null)).GetAwaiter().GetResult();
            Mouse.OverrideCursor = null;
            if (!res.Ok)
            {
                MessageDialog.Show(Owner, "Drag out failed", res.WrongPassword ? "This archive needs a password. Use Extract first." : res.Message, false);
                return;
            }
            var paths = sel.Select(s => Path.Combine(dir, s.Path)).Where(p => File.Exists(p) || Directory.Exists(p)).ToArray();
            if (paths.Length == 0) return;
            var data = new DataObject(DataFormats.FileDrop, paths);
            DragDrop.DoDragDrop(FileGrid, data, DragDropEffects.Copy | DragDropEffects.Move);
        }
        finally { Mouse.OverrideCursor = null; _dragging = false; }
    }

    /// <summary>Used by the CI screenshot run: select a text file and show the preview pane.</summary>
    public async Task DemoPreviewAsync()
    {
        if (FileGrid.ItemsSource is not IList<ArchiveEntry> items) return;
        var f = items.FirstOrDefault(x => !x.IsFolder && Format.IsText(x.Name));
        if (f == null) return;
        FileGrid.SelectedItem = f;
        PreviewToggle.IsChecked = true;
        await Task.Delay(2500);
    }

    // --------------------------------------------------------------- preview
    void PreviewToggle_Changed(object sender, RoutedEventArgs e)
    {
        bool on = PreviewToggle.IsChecked == true;
        PreviewCol.Width = on ? new GridLength(300) : new GridLength(0);
        var v = on ? Visibility.Collapsed : Visibility.Visible;
        CrcCol.Visibility = v; EncCol.Visibility = v; MethodCol.Visibility = v;
        if (PreviewToggle.IsChecked == true) _ = UpdatePreviewAsync();
    }

    void ClosePreview_Click(object sender, RoutedEventArgs e) => PreviewToggle.IsChecked = false;

    void Grid_SelectionChanged(object sender, SelectionChangedEventArgs e)
    {
        UpdateStatus();
        if (PreviewToggle.IsChecked == true) _ = UpdatePreviewAsync();
    }

    async Task UpdatePreviewAsync()
    {
        var v = ++_previewVersion;
        PreviewImage.Visibility = Visibility.Collapsed; PreviewText.Visibility = Visibility.Collapsed; PreviewNote.Visibility = Visibility.Visible;
        if (FileGrid.SelectedItem is not ArchiveEntry item || item.IsFolder || _info == null) { PreviewTitle.Text = Strings.T("Preview"); PreviewNote.Text = "Select a text or image file to preview it."; return; }
        PreviewTitle.Text = item.Name;
        bool img = Format.IsImage(item.Name), txt = Format.IsText(item.Name);
        if (!img && !txt) { PreviewNote.Text = $"{item.Type}\n{item.SizeText}\nModified {item.ModifiedText}\nCRC {item.Crc}\n\nNo preview for this type. Double-click to open."; return; }
        if (item.Size > (img ? 40 : 4) * 1024 * 1024) { PreviewNote.Text = "File is too large to preview."; return; }
        if (item.Encrypted && _info.Password == null) { PreviewNote.Text = "Encrypted — open or extract once to enter the password."; return; }
        PreviewNote.Text = "Loading…";
        await Task.Delay(150);
        if (v != _previewVersion) return;
        var dir = Ops.TempDir("preview");
        var o = new ExtractOptions { OutputDir = dir, Items = new[] { item.Path }, Overwrite = OverwriteMode.Overwrite, KeepPaths = false, Password = _info.Password };
        var res = await Task.Run(() => SevenZip.ExtractAsync(_archive, o, null, null));
        if (v != _previewVersion) return;
        var file = Path.Combine(dir, item.Name);
        if (!res.Ok || !File.Exists(file)) { PreviewNote.Text = "Preview unavailable."; return; }
        try
        {
            if (img)
            {
                var bmp = new BitmapImage();
                bmp.BeginInit(); bmp.CacheOption = BitmapCacheOption.OnLoad; bmp.UriSource = new Uri(file); bmp.DecodePixelWidth = 600; bmp.EndInit(); bmp.Freeze();
                PreviewImage.Source = bmp; PreviewImage.Visibility = Visibility.Visible;
            }
            else
            {
                var text = await File.ReadAllTextAsync(file);
                PreviewText.Text = text.Length > 200_000 ? text[..200_000] + "\n…" : text;
                PreviewText.Visibility = Visibility.Visible;
            }
            PreviewNote.Visibility = Visibility.Collapsed;
        }
        catch { PreviewNote.Text = "Preview unavailable."; }
    }

    static T? FindParent<T>(DependencyObject d) where T : DependencyObject
    {
        while (d != null)
        {
            if (d is T t) return t;
            d = d is System.Windows.Media.Visual or System.Windows.Media.Media3D.Visual3D ? System.Windows.Media.VisualTreeHelper.GetParent(d) : LogicalTreeHelper.GetParent(d);
        }
        return null;
    }
}
