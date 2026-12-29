using System.Windows;
using System.Windows.Controls;
using System.Windows.Media;
using Sinduk.Core;
using Wpf.Ui.Controls;

namespace Sinduk.Dialogs;

/// <summary>Stand-alone window hosting a view (used by Explorer commands such as "Add to archive…").</summary>
public sealed class ToolWindow : FluentWindow
{
    public ToolWindow(string title, UserControl view)
    {
        Title = title + " — Sinduk";
        Width = 980; Height = 760;
        MinWidth = 720; MinHeight = 500;
        WindowStartupLocation = WindowStartupLocation.CenterScreen;
        ExtendsContentIntoTitleBar = true;
        WindowBackdropType = Settings.Current.Mica ? WindowBackdropType.Mica : WindowBackdropType.None;
        FontFamily = (FontFamily)Application.Current.Resources["AppFont"];
        try { Icon = new System.Windows.Media.Imaging.BitmapImage(new Uri("pack://application:,,,/Assets/sinduk.ico")); } catch { }
        var root = new DockPanel();
        var tb = new TitleBar { Title = Title, Icon = new ImageIcon { Source = new System.Windows.Media.Imaging.BitmapImage(new Uri("pack://application:,,,/Assets/sinduk.png")) } };
        DockPanel.SetDock(tb, Dock.Top);
        root.Children.Add(tb);
        root.Children.Add(view);
        Content = root;
        Loaded += (_, _) => App.ApplyTheme(this);
    }
}
