using System.Windows;
using System.Windows.Controls;
using Microsoft.Win32;
using Sinduk.Core;
using Sinduk.Dialogs;

namespace Sinduk.Views;

public partial class ExtractView : UserControl
{
    readonly bool _standalone;

    public ExtractView(string? archive, bool standalone = false)
    {
        InitializeComponent();
        _standalone = standalone;
        foreach (ComboBoxItem i in OverwriteBox.Items)
            if ((string)i.Tag == Settings.Current.Overwrite.ToString()) OverwriteBox.SelectedItem = i;
        KeepPathsBox.IsChecked = Settings.Current.KeepPaths;
        OpenAfterBox.IsChecked = Settings.Current.OpenFolderAfterExtract;
        DeleteAfterBox.IsChecked = Settings.Current.DeleteArchiveAfterExtract;
        if (standalone)
        {
            CancelBtn.Visibility = Visibility.Visible;
            BrowseBtn.Visibility = Visibility.Collapsed;
            Root.Margin = new Thickness(22, 10, 22, 18);
        }
        if (archive != null) SetArchive(archive);
    }

    Window? Owner => Window.GetWindow(this);

    public void SetArchive(string path)
    {
        ArchiveBox.Text = path;
        UpdateDest();
        _ = SummarizeAsync(path);
    }

    async Task SummarizeAsync(string path)
    {
        ArchiveSummary.Text = File.Exists(path) ? "Reading…" : "";
        if (!File.Exists(path)) return;
        var (info, res) = await SevenZip.ListAsync(path);
        if (ArchiveBox.Text != path) return;
        if (info == null)
            ArchiveSummary.Text = res.WrongPassword ? "Encrypted archive — the file list is protected by a password." : "Not a readable archive.";
        else
            ArchiveSummary.Text = $"{info.Type.ToUpperInvariant()} · {info.FileCount:N0} files · {Format.Bytes(info.PhysicalSize)} → {Format.Bytes(info.TotalSize)}" + (info.AnyEncrypted ? " · encrypted" : "");
    }

    void UpdateDest()
    {
        var a = ArchiveBox.Text.Trim();
        if (a.Length == 0 || ModeCustom.IsChecked == true) return;
        var dir = Path.GetDirectoryName(a) ?? "";
        DestBox.Text = ModeNamed.IsChecked == true ? Path.Combine(dir, SevenZip.BaseName(a)) : dir;
    }

    void Mode_Changed(object sender, RoutedEventArgs e) { if (IsInitialized && DestBox != null) UpdateDest(); }
    void ArchiveBox_LostFocus(object sender, RoutedEventArgs e) { UpdateDest(); _ = SummarizeAsync(ArchiveBox.Text.Trim()); }

    void PickArchive_Click(object sender, RoutedEventArgs e) { if (HomeView.PickArchive() is { } p) SetArchive(p); }

    void PickDest_Click(object sender, RoutedEventArgs e)
    {
        var d = new OpenFolderDialog { Title = "Extract to" };
        if (Directory.Exists(DestBox.Text)) d.InitialDirectory = DestBox.Text;
        if (d.ShowDialog() == true) { ModeCustom.IsChecked = true; DestBox.Text = d.FolderName; }
    }

    void OnDragOver(object sender, DragEventArgs e) { e.Effects = DragDropEffects.Copy; e.Handled = true; }
    void OnDrop(object sender, DragEventArgs e)
    {
        e.Handled = true;
        if (MainWindow.Instance != null) MainWindow.Instance.DropOverlay.Visibility = Visibility.Collapsed;
        if (e.Data.GetData(DataFormats.FileDrop) is string[] f && f.Length > 0 && File.Exists(f[0])) SetArchive(f[0]);
    }

    async void BrowseIt_Click(object sender, RoutedEventArgs e)
    {
        if (File.Exists(ArchiveBox.Text) && MainWindow.Instance != null) await MainWindow.Instance.OpenArchive(ArchiveBox.Text);
    }

    void Cancel_Click(object sender, RoutedEventArgs e) => Owner?.Close();

    async void Extract_Click(object sender, RoutedEventArgs e)
    {
        var a = ArchiveBox.Text.Trim();
        if (!File.Exists(a)) { MessageDialog.Show(Owner, "Choose an archive", "Pick an archive to extract first.", false); return; }
        var dest = DestBox.Text.Trim();
        if (dest.Length == 0) { UpdateDest(); dest = DestBox.Text.Trim(); }
        var o = new ExtractOptions
        {
            OutputDir = dest,
            KeepPaths = KeepPathsBox.IsChecked == true,
            Overwrite = Enum.TryParse<OverwriteMode>((OverwriteBox.SelectedItem as ComboBoxItem)?.Tag as string, out var m) ? m : OverwriteMode.Ask,
            Password = string.IsNullOrEmpty(PwBox.Password) ? null : PwBox.Password,
        };
        // per-run choices for open-folder / delete-archive
        var s = Settings.Current;
        var (openOld, delOld) = (s.OpenFolderAfterExtract, s.DeleteArchiveAfterExtract);
        s.OpenFolderAfterExtract = OpenAfterBox.IsChecked == true;
        s.DeleteArchiveAfterExtract = DeleteAfterBox.IsChecked == true;
        ExtractBtn.IsEnabled = false;
        try
        {
            var ok = await Ops.ExtractAsync(Owner, a, o, null, showDone: true);
            PwBox.Password = "";
            if (ok && _standalone) Owner?.Close();
        }
        finally
        {
            s.OpenFolderAfterExtract = openOld; s.DeleteArchiveAfterExtract = delOld;
            ExtractBtn.IsEnabled = true;
        }
    }
}
