using System.Windows;
using System.Windows.Controls;
using Sinduk.Core;

namespace Sinduk.Views;

public partial class OptionsPanel : UserControl
{
    public static readonly (string key, string label)[] Formats =
    {
        ("7z", "7z — best compression"), ("zip", "ZIP — works everywhere"), ("tar", "TAR — no compression"),
        ("tar.gz", "TAR.GZ"), ("tar.bz2", "TAR.BZ2"), ("tar.xz", "TAR.XZ"),
        ("gz", "GZ — single file"), ("bz2", "BZ2 — single file"), ("xz", "XZ — single file"), ("wim", "WIM — Windows image"),
    };
    static readonly (int, string)[] Levels = { (0, "Store (no compression)"), (1, "Fastest"), (3, "Fast"), (5, "Normal"), (7, "Maximum"), (9, "Ultra") };
    static readonly string[] Dicts = { "", "64k", "1m", "4m", "16m", "32m", "64m", "128m", "256m", "512m", "1536m" };
    static readonly string[] Vols = { "", "10m", "100m", "700m", "1g", "2g", "4092m", "4480m" };

    bool _compact;
    public event EventHandler? FormatChanged;

    public OptionsPanel()
    {
        InitializeComponent();
        foreach (var f in Formats) FormatBox.Items.Add(new ComboBoxItem { Content = f.label, Tag = f.key });
        foreach (var l in Levels) LevelBox.Items.Add(new ComboBoxItem { Content = $"{l.Item2}", Tag = l.Item1 });
        foreach (var d in Dicts) DictBox.Items.Add(new ComboBoxItem { Content = d == "" ? "Auto" : d.ToUpperInvariant().Replace("M", " MB").Replace("K", " KB"), Tag = d });
        ThreadsBox.Items.Add(new ComboBoxItem { Content = $"Auto ({Environment.ProcessorCount})", Tag = 0 });
        for (int i = 1; i <= Math.Max(Environment.ProcessorCount, 2); i++) ThreadsBox.Items.Add(new ComboBoxItem { Content = i.ToString(), Tag = i });
        foreach (var v in Vols) VolumeBox.Items.Add(v == "" ? "No split" : v switch { "700m" => "700m (CD)", "4092m" => "4092m (FAT32)", "4480m" => "4480m (DVD)", _ => v });
        Load(Settings.Current.Compression);
    }

    /// <summary>Compact mode: only the compression defaults (used in Settings).</summary>
    public bool Compact
    {
        get => _compact;
        set
        {
            _compact = value;
            var vis = value ? Visibility.Collapsed : Visibility.Visible;
            SecurityPanel.Visibility = vis; ExtraPanel.Visibility = vis; SfxBox.Visibility = vis; DeleteBox.Visibility = vis;
            VolumeBox.Visibility = vis; VolLabel.Visibility = vis;
        }
    }

    public string FormatKey => (FormatBox.SelectedItem as ComboBoxItem)?.Tag as string ?? "7z";

    static void Select(ComboBox box, object tag)
    {
        foreach (ComboBoxItem i in box.Items)
            if (Equals(i.Tag, tag)) { box.SelectedItem = i; return; }
        if (box.Items.Count > 0 && box.SelectedIndex < 0) box.SelectedIndex = 0;
    }

    public void Load(CompressOptions o)
    {
        Select(FormatBox, o.Format);
        RefreshMethods();
        Select(MethodBox, o.Method);
        var lvl = Levels.Select(l => l.Item1).OrderBy(l => Math.Abs(l - o.Level)).First();
        Select(LevelBox, lvl);
        Select(DictBox, o.Dictionary);
        Select(ThreadsBox, o.Threads);
        SolidBox.IsChecked = o.Solid;
        SfxBox.IsChecked = o.Sfx;
        DeleteBox.IsChecked = o.DeleteAfter;
        EncNamesBox.IsChecked = o.EncryptNames;
        foreach (ComboBoxItem i in ZipEncBox.Items) if ((string)i.Tag == o.ZipEncryption) ZipEncBox.SelectedItem = i;
        VolumeBox.Text = string.IsNullOrEmpty(o.VolumeSize) ? "No split" : o.VolumeSize;
        ExcludeBox.Text = o.ExcludeMasks;
        CommentBox.Text = o.Comment;
        Pw1.Password = Pw2.Password = o.Password ?? "";
        UpdateEnabled();
    }

    public CompressOptions Read()
    {
        var vol = (VolumeBox.Text ?? "").Trim().Split(' ')[0].ToLowerInvariant();
        if (vol is "no" or "nosplit" or "") vol = "";
        return new CompressOptions
        {
            Format = FormatKey,
            Level = (LevelBox.SelectedItem as ComboBoxItem)?.Tag is int l ? l : 5,
            Method = (MethodBox.SelectedItem as ComboBoxItem)?.Tag as string ?? "",
            Dictionary = (DictBox.SelectedItem as ComboBoxItem)?.Tag as string ?? "",
            Threads = (ThreadsBox.SelectedItem as ComboBoxItem)?.Tag is int t ? t : 0,
            Solid = SolidBox.IsChecked == true,
            Sfx = SfxBox.IsChecked == true && SfxBox.IsEnabled,
            DeleteAfter = DeleteBox.IsChecked == true,
            EncryptNames = EncNamesBox.IsChecked == true,
            ZipEncryption = (ZipEncBox.SelectedItem as ComboBoxItem)?.Tag as string ?? "AES256",
            VolumeSize = vol,
            ExcludeMasks = ExcludeBox.Text ?? "",
            Comment = CommentBox.Text ?? "",
            Password = string.IsNullOrEmpty(Pw1.Password) ? null : Pw1.Password,
        };
    }

    /// <summary>Returns an error message when the options are not valid.</summary>
    public string? Validate()
    {
        if (Pw1.Password != Pw2.Password) return "The two passwords do not match.";
        var v = Read().VolumeSize;
        if (v.Length > 0 && !System.Text.RegularExpressions.Regex.IsMatch(v, @"^\d+[bkmg]?$")) return "Volume size should look like 100m, 700m, 4g or 1440k.";
        return null;
    }

    public void ClearSecrets() { Pw1.Password = ""; Pw2.Password = ""; }

    void RefreshMethods()
    {
        var f = FormatKey;
        var old = (MethodBox.SelectedItem as ComboBoxItem)?.Tag as string;
        MethodBox.Items.Clear();
        string[] m = f switch
        {
            "7z" => new[] { "LZMA2", "LZMA", "PPMd", "BZip2", "Deflate" },
            "zip" => new[] { "Deflate", "Deflate64", "BZip2", "LZMA", "PPMd" },
            "gz" or "tar.gz" => new[] { "Deflate" },
            "bz2" or "tar.bz2" => new[] { "BZip2" },
            "xz" or "tar.xz" => new[] { "LZMA2" },
            _ => Array.Empty<string>(),
        };
        MethodBox.Items.Add(new ComboBoxItem { Content = "Default", Tag = "" });
        foreach (var x in m) MethodBox.Items.Add(new ComboBoxItem { Content = x, Tag = x });
        Select(MethodBox, old ?? "");
    }

    void UpdateEnabled()
    {
        var f = FormatKey;
        bool is7z = f == "7z", isZip = f == "zip", tarLike = f is "tar" or "wim";
        SolidBox.IsEnabled = is7z;
        DictBox.IsEnabled = is7z;
        MethodBox.IsEnabled = !tarLike;
        LevelBox.IsEnabled = !tarLike;
        SfxBox.IsEnabled = is7z;
        SecurityPanel.IsEnabled = is7z || isZip;
        EncNamesBox.IsEnabled = is7z;
        ZipEncBox.Visibility = isZip ? Visibility.Visible : Visibility.Collapsed;
        CommentBox.IsEnabled = isZip; CommentLabel.Opacity = isZip ? 1 : 0.5;
        EncNote.Text = is7z ? "7z uses AES-256. With “Encrypt file names”, nobody can even see what is inside without the password."
                     : isZip ? "AES-256 is secure; ZipCrypto opens in Windows Explorer but is weak."
                     : "Passwords are available for 7z and ZIP only.";
        if (!is7z) SfxBox.IsChecked = false;
    }

    void Format_Changed(object sender, SelectionChangedEventArgs e)
    {
        if (!IsInitialized || MethodBox == null) return;
        RefreshMethods();
        UpdateEnabled();
        FormatChanged?.Invoke(this, EventArgs.Empty);
    }

    void Sfx_Changed(object sender, RoutedEventArgs e) => FormatChanged?.Invoke(this, EventArgs.Empty);
}
