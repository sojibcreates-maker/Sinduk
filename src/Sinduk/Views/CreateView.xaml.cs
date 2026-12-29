using System.Collections.ObjectModel;
using System.Windows;
using System.Windows.Controls;
using Microsoft.Win32;
using Sinduk.Core;
using Sinduk.Dialogs;

namespace Sinduk.Views;

public sealed class InputItem
{
    public string Path { get; init; } = "";
    public string Name => System.IO.Path.GetFileName(Path.TrimEnd('\\')) is { Length: > 0 } n ? n : Path;
    public Wpf.Ui.Controls.SymbolRegular Icon => Directory.Exists(Path) ? Wpf.Ui.Controls.SymbolRegular.Folder24 : Format.IconFor(Path);
}

public partial class CreateView : UserControl
{
    readonly ObservableCollection<InputItem> _items = new();
    readonly bool _standalone;
    bool _userEditedTarget;

    public CreateView(IEnumerable<string>? inputs, bool standalone = false)
    {
        InitializeComponent();
        _standalone = standalone;
        FilesList.ItemsSource = _items;
        _items.CollectionChanged += (_, _) => UpdateSummary();
        Options.FormatChanged += (_, _) => FixExtension();
        TargetBox.TextChanged += (_, _) => { if (TargetBox.IsKeyboardFocusWithin) _userEditedTarget = true; };
        LoadProfiles();
        if (standalone)
        {
            CancelBtn.Visibility = Visibility.Visible;
            Root.Margin = new Thickness(22, 10, 22, 18);
        }
        if (inputs != null) SetInputs(inputs);
        UpdateSummary();
    }

    Window? Owner => Window.GetWindow(this);

    public void SetInputs(IEnumerable<string> paths)
    {
        _items.Clear();
        AddPaths(paths);
        _userEditedTarget = false;
        SuggestTarget();
    }

    void AddPaths(IEnumerable<string> paths)
    {
        foreach (var p in paths)
            if ((File.Exists(p) || Directory.Exists(p)) && !_items.Any(i => string.Equals(i.Path, p, StringComparison.OrdinalIgnoreCase)))
                _items.Add(new InputItem { Path = Path.GetFullPath(p) });
        if (!_userEditedTarget) SuggestTarget();
    }

    void SuggestTarget()
    {
        if (_items.Count == 0) return;
        var o = Options.Read();
        TargetBox.Text = Ops.SuggestName(_items.Select(i => i.Path).ToList(), o.Format, o.Sfx);
    }

    void FixExtension()
    {
        var t = TargetBox.Text.Trim();
        if (t.Length == 0) { SuggestTarget(); return; }
        var o = Options.Read();
        var baseName = t;
        foreach (var ext in new[] { ".tar.gz", ".tar.bz2", ".tar.xz" })
            if (baseName.EndsWith(ext, StringComparison.OrdinalIgnoreCase)) { baseName = baseName[..^ext.Length]; goto done; }
        if (Path.HasExtension(baseName) && Path.GetExtension(baseName).Length <= 5) baseName = baseName[..^Path.GetExtension(baseName).Length];
        done:
        TargetBox.Text = baseName + SevenZip.DefaultExtension(o);
    }

    void UpdateSummary()
    {
        FilesEmpty.Visibility = _items.Count == 0 ? Visibility.Visible : Visibility.Collapsed;
        if (_items.Count == 0) { FilesSummary.Text = "Nothing added yet"; return; }
        int files = _items.Count(i => File.Exists(i.Path)), folders = _items.Count - files;
        FilesSummary.Text = $"{files} file(s), {folders} folder(s)";
        _ = Task.Run(() => _items.ToList().Sum(i => Ops.SizeOf(i.Path))).ContinueWith(t =>
        {
            if (t.IsCompletedSuccessfully) Dispatcher.Invoke(() => FilesSummary.Text = $"{files} file(s), {folders} folder(s) · {Format.Bytes(t.Result)}");
        });
    }

    void AddFiles_Click(object sender, RoutedEventArgs e)
    {
        var d = new OpenFileDialog { Multiselect = true, Title = "Add files" };
        if (d.ShowDialog() == true) AddPaths(d.FileNames);
    }

    void AddFolder_Click(object sender, RoutedEventArgs e)
    {
        var d = new OpenFolderDialog { Multiselect = true, Title = "Add folders" };
        if (d.ShowDialog() == true) AddPaths(d.FolderNames);
    }

    void Remove_Click(object sender, RoutedEventArgs e)
    {
        foreach (var i in FilesList.SelectedItems.Cast<InputItem>().ToList()) _items.Remove(i);
    }

    void FilesList_KeyDown(object sender, System.Windows.Input.KeyEventArgs e)
    {
        if (e.Key == System.Windows.Input.Key.Delete) Remove_Click(sender, e);
    }

    void OnDragOver(object sender, DragEventArgs e) { e.Effects = DragDropEffects.Copy; e.Handled = true; }
    void OnDrop(object sender, DragEventArgs e)
    {
        e.Handled = true;
        if (MainWindow.Instance != null) MainWindow.Instance.DropOverlay.Visibility = Visibility.Collapsed;
        if (e.Data.GetData(DataFormats.FileDrop) is string[] f) AddPaths(f);
    }

    void BrowseTarget_Click(object sender, RoutedEventArgs e)
    {
        var o = Options.Read();
        var ext = SevenZip.DefaultExtension(o);
        var d = new SaveFileDialog
        {
            Title = "Save archive as",
            Filter = $"{ext.TrimStart('.').ToUpperInvariant()} archive|*{ext}|All files|*.*",
            FileName = Path.GetFileName(TargetBox.Text),
            InitialDirectory = Path.GetDirectoryName(TargetBox.Text) is { Length: > 0 } dir && Directory.Exists(dir) ? dir : null,
        };
        if (d.ShowDialog() == true) { TargetBox.Text = d.FileName; _userEditedTarget = true; }
    }

    // -------------------------------------------------------------- profiles
    void LoadProfiles()
    {
        ProfileBox.Items.Clear();
        ProfileBox.Items.Add(new ComboBoxItem { Content = "Defaults (from Settings)", Tag = null });
        foreach (var p in Settings.Current.Profiles) ProfileBox.Items.Add(new ComboBoxItem { Content = p.Name, Tag = p });
        ProfileBox.Items.Add(new ComboBoxItem { Content = "Built-in: Fast ZIP", Tag = new CompressProfile { Name = "Fast ZIP", Options = new CompressOptions { Format = "zip", Level = 1 } } });
        ProfileBox.Items.Add(new ComboBoxItem { Content = "Built-in: Ultra 7z", Tag = new CompressProfile { Name = "Ultra 7z", Options = new CompressOptions { Format = "7z", Level = 9, Dictionary = "256m", Solid = true } } });
        ProfileBox.Items.Add(new ComboBoxItem { Content = "Built-in: Secure 7z (encrypted)", Tag = new CompressProfile { Name = "Secure 7z", Options = new CompressOptions { Format = "7z", Level = 7, EncryptNames = true } } });
        ProfileBox.Items.Add(new ComboBoxItem { Content = "Built-in: Email split (25 MB ZIP)", Tag = new CompressProfile { Name = "Email split", Options = new CompressOptions { Format = "zip", Level = 5, VolumeSize = "24m" } } });
        ProfileBox.SelectedIndex = 0;
    }

    void Profile_Changed(object sender, SelectionChangedEventArgs e)
    {
        if (ProfileBox.SelectedItem is not ComboBoxItem item) return;
        var o = item.Tag is CompressProfile p ? p.Options : Settings.Current.Compression;
        Options.Load(o);
        if (TargetBox != null) FixExtension();
    }

    void SaveProfile_Click(object sender, RoutedEventArgs e)
    {
        var name = InputDialog.Ask(Owner, Strings.T("Save profile"), "Profile name:", "My profile");
        if (name == null) return;
        var o = Options.Read();
        o.Password = null; // never store passwords
        Settings.Current.Profiles.RemoveAll(p => p.Name.Equals(name, StringComparison.OrdinalIgnoreCase));
        Settings.Current.Profiles.Add(new CompressProfile { Name = name, Options = o });
        Settings.Save();
        LoadProfiles();
        foreach (ComboBoxItem i in ProfileBox.Items) if ((i.Tag as CompressProfile)?.Name == name) ProfileBox.SelectedItem = i;
    }

    void DeleteProfile_Click(object sender, RoutedEventArgs e)
    {
        if ((ProfileBox.SelectedItem as ComboBoxItem)?.Tag is CompressProfile p && Settings.Current.Profiles.Remove(p))
        {
            Settings.Save();
            LoadProfiles();
        }
    }

    void Cancel_Click(object sender, RoutedEventArgs e) => Owner?.Close();

    async void Create_Click(object sender, RoutedEventArgs e)
    {
        if (_items.Count == 0) { MessageDialog.Show(Owner, "Nothing to archive", "Add some files or folders first.", false); return; }
        if (Options.Validate() is { } err) { MessageDialog.Show(Owner, "Check the options", err, false); return; }
        var target = TargetBox.Text.Trim();
        if (target.Length == 0) { SuggestTarget(); target = TargetBox.Text; }
        try { target = Path.GetFullPath(target); } catch { MessageDialog.Show(Owner, "Archive name", "That archive path is not valid.", false); return; }
        var o = Options.Read();
        if (File.Exists(target))
        {
            var c = MessageDialog.Ask(Owner, "Archive exists", $"{Path.GetFileName(target)} already exists.", "Replace", "Add to it", Strings.T("Cancel"));
            if (c is 2 or -1) return;
            if (c == 0) SevenZip.TryDelete(target);
        }
        if (o.DeleteAfter && MessageDialog.Ask(Owner, "Delete originals?", "The original files will be deleted after the archive is created successfully.", "Continue", Strings.T("Cancel")) != 0) return;
        Directory.CreateDirectory(Path.GetDirectoryName(target)!);
        CreateBtn.IsEnabled = false;
        try
        {
            if (await Ops.CreateAsync(Owner, target, _items.Select(i => i.Path).ToList(), o))
            {
                Options.ClearSecrets();
                var found = File.Exists(target) ? target : Directory.GetFiles(Path.GetDirectoryName(target)!, Path.GetFileName(target) + ".*").FirstOrDefault() ?? target;
                if (_standalone) { Ops.Reveal(found); Owner?.Close(); return; }
                var size = File.Exists(found) ? Format.Bytes(new FileInfo(found).Length) : "";
                var choice = MessageDialog.Ask(Owner, "Archive created", $"{Path.GetFileName(found)}  {size}", "Show in folder", "Open in Sinduk", Strings.T("Close"));
                if (choice == 0) Ops.Reveal(found);
                else if (choice == 1 && MainWindow.Instance != null && !o.Sfx) await MainWindow.Instance.OpenArchive(found, o.Password);
                if (o.DeleteAfter) _items.Clear();
            }
        }
        finally { CreateBtn.IsEnabled = true; }
    }
}
