using System.Windows;
using System.Windows.Controls;
using Microsoft.Win32;
using Sinduk.Core;

namespace Sinduk.Views;

public partial class HomeView : UserControl
{
    public HomeView()
    {
        InitializeComponent();
        var h = DateTime.Now.Hour;
        Greeting.Text = Strings.Bangla ? "সিন্দুকে স্বাগতম" : (h < 12 ? "Good morning" : h < 18 ? "Good afternoon" : "Good evening") + " — welcome to Sinduk";
    }

    public void Refresh()
    {
        var items = Settings.Current.Recent.Where(r => File.Exists(r.Path)).ToList();
        RecentList.ItemsSource = items;
        NoRecent.Visibility = items.Count == 0 ? Visibility.Visible : Visibility.Collapsed;
    }

    static MainWindow Main => MainWindow.Instance!;

    public static string? PickArchive(string title = "Open archive")
    {
        var d = new OpenFileDialog
        {
            Title = title,
            Filter = "Archives|" + string.Join(";", SevenZip.ReadableExtensions.Select(e => "*" + e)) + ";*.r00;*.part1.rar|All files|*.*",
        };
        return d.ShowDialog() == true ? d.FileName : null;
    }

    async void Open_Click(object sender, RoutedEventArgs e) { if (PickArchive() is { } p) await Main.OpenArchive(p); }
    void Create_Click(object sender, RoutedEventArgs e) => Main.Navigate("create");
    void Extract_Click(object sender, RoutedEventArgs e) { if (PickArchive("Choose an archive to extract") is { } p) Main.ShowExtract(p); }
    async void Test_Click(object sender, RoutedEventArgs e) { if (PickArchive("Choose an archive to test") is { } p) await Ops.TestAsync(Main, p); }
    void Backup_Click(object sender, RoutedEventArgs e) { Main.Navigate("tools"); (Main.Host.Content as ToolsView)?.ShowTool("backup", ""); }
    void ClearRecent_Click(object sender, RoutedEventArgs e) { Settings.Current.Recent.Clear(); Settings.Save(); Refresh(); }
    async void Recent_Click(object sender, RoutedEventArgs e) { if (sender is FrameworkElement { Tag: string p }) await Main.OpenArchive(p); }

    void DropZone_Click(object sender, System.Windows.Input.MouseButtonEventArgs e)
    {
        var d = new OpenFileDialog { Title = "Choose files or an archive", Multiselect = true };
        if (d.ShowDialog() == true) _ = Main.HandleDroppedAsync(d.FileNames);
    }

    async void DropZone_Drop(object sender, DragEventArgs e)
    {
        DashRect.Opacity = 0.6;
        e.Handled = true;
        Main.DropOverlay.Visibility = Visibility.Collapsed;
        if (e.Data.GetData(DataFormats.FileDrop) is string[] f && f.Length > 0) await Main.HandleDroppedAsync(f);
    }
    void DropZone_DragEnter(object sender, DragEventArgs e) => DashRect.Opacity = 1;
    void DropZone_DragLeave(object sender, DragEventArgs e) => DashRect.Opacity = 0.6;
}
