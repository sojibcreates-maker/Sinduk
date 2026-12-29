using System.Windows;
using System.Windows.Controls;
using Sinduk.Core;

namespace Sinduk.Views;

public partial class DeveloperView : UserControl
{
    public DeveloperView()
    {
        InitializeComponent();
        VersionText.Text = $"Sinduk Archiver v{Updater.CurrentVersionText} · .NET {Environment.Version} · {(Environment.Is64BitProcess ? "x64" : "x86")}";
    }

    void Link_Click(object sender, RoutedEventArgs e)
    {
        if (sender is FrameworkElement { Tag: string url }) Updater.OpenUrl(url);
    }

    async void Update_Click(object sender, RoutedEventArgs e)
    {
        if (MainWindow.Instance != null) await MainWindow.Instance.CheckUpdatesAsync(false);
    }

    void Licenses_Click(object sender, RoutedEventArgs e)
    {
        var f = Path.Combine(AppContext.BaseDirectory, "THIRD-PARTY-NOTICES.txt");
        Updater.OpenUrl(File.Exists(f) ? f : "https://github.com/sojibcreates-maker/Sinduk/blob/main/THIRD-PARTY-NOTICES.md");
    }
}
