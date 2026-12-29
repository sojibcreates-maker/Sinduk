using System.Windows;
using System.Windows.Controls;
using System.Windows.Input;
using System.Windows.Media;
using Sinduk.Core;
using Wpf.Ui.Controls;
using Button = Wpf.Ui.Controls.Button;
using TextBlock = System.Windows.Controls.TextBlock;
using TextBox = Wpf.Ui.Controls.TextBox;
using PasswordBox = Wpf.Ui.Controls.PasswordBox;

namespace Sinduk.Dialogs;

/// <summary>Builds small Fluent dialogs in code (keeps them light and fast to open).</summary>
public static class Dlg
{
    public static FluentWindow Window(Window? owner, string title, double width, UIElement body, out StackPanel buttons)
    {
        var w = new FluentWindow
        {
            Title = title,
            Width = width,
            SizeToContent = SizeToContent.Height,
            ResizeMode = ResizeMode.NoResize,
            WindowStartupLocation = owner != null ? WindowStartupLocation.CenterOwner : WindowStartupLocation.CenterScreen,
            ExtendsContentIntoTitleBar = true,
            WindowBackdropType = Settings.Current.Mica ? WindowBackdropType.Mica : WindowBackdropType.None,
            ShowInTaskbar = owner == null,
            FontFamily = (FontFamily)Application.Current.Resources["AppFont"],
        };
        try { w.Icon = new System.Windows.Media.Imaging.BitmapImage(new Uri("pack://application:,,,/Assets/sinduk.ico")); } catch { }
        if (owner != null && owner.IsVisible) w.Owner = owner;
        var root = new DockPanel();
        var tb = new TitleBar { Title = title, ShowMaximize = false, ShowMinimize = false, CanMaximize = false };
        DockPanel.SetDock(tb, Dock.Top);
        root.Children.Add(tb);
        buttons = new StackPanel { Orientation = Orientation.Horizontal, HorizontalAlignment = HorizontalAlignment.Right, Margin = new Thickness(0, 16, 0, 0) };
        var footer = new Border
        {
            Padding = new Thickness(20, 0, 20, 18),
            Child = buttons,
        };
        DockPanel.SetDock(footer, Dock.Bottom);
        root.Children.Add(footer);
        root.Children.Add(new Border { Padding = new Thickness(20, 4, 20, 0), Child = body });
        w.Content = root;
        return w;
    }

    public static Button Btn(string text, bool primary = false, SymbolRegular? icon = null)
    {
        var b = new Button
        {
            Content = text,
            Appearance = primary ? ControlAppearance.Primary : ControlAppearance.Secondary,
            Margin = new Thickness(8, 0, 0, 0),
            MinWidth = 96,
        };
        if (icon != null) b.Icon = new SymbolIcon { Symbol = icon.Value };
        return b;
    }

    public static TextBlock Text(string s, double size = 14, bool muted = false) => new()
    {
        Text = s,
        FontSize = size,
        TextWrapping = TextWrapping.Wrap,
        Foreground = (Brush)Application.Current.Resources[muted ? "TextFillColorSecondaryBrush" : "TextFillColorPrimaryBrush"],
        Margin = new Thickness(0, 0, 0, 6),
    };
}

public static class MessageDialog
{
    /// <summary>Shows a message with one or more buttons. Returns the index of the button pressed, or -1 when closed.</summary>
    public static int Ask(Window? owner, string title, string message, params string[] buttons)
    {
        var body = new StackPanel();
        body.Children.Add(Dlg.Text(message));
        var w = Dlg.Window(owner, title, 460, body, out var bar);
        int result = -1;
        for (int i = 0; i < buttons.Length; i++)
        {
            int idx = i;
            var b = Dlg.Btn(buttons[i], i == 0);
            b.Click += (_, _) => { result = idx; w.Close(); };
            bar.Children.Add(b);
        }
        w.ShowDialog();
        return result;
    }

    public static bool Show(Window? owner, string title, string message, bool yesNo)
    {
        if (yesNo) return Ask(owner, title, message, "Yes", "No") == 0;
        Ask(owner, title, message, Strings.T("OK"));
        return true;
    }
}

public static class PasswordDialog
{
    public static string? Ask(Window? owner, string archiveName, bool retry = false)
    {
        var body = new StackPanel();
        body.Children.Add(Dlg.Text(retry ? "The password was wrong. Try again:" : "This archive is encrypted. Enter its password:"));
        body.Children.Add(Dlg.Text(archiveName, 12, true));
        var pb = new PasswordBox { PlaceholderText = Strings.T("Password"), Margin = new Thickness(0, 8, 0, 0) };
        body.Children.Add(pb);
        var w = Dlg.Window(owner, Strings.T("Password"), 420, body, out var bar);
        string? res = null;
        var ok = Dlg.Btn(Strings.T("OK"), true);
        ok.IsDefault = true;
        ok.Click += (_, _) => { res = pb.Password; w.Close(); };
        var cancel = Dlg.Btn(Strings.T("Cancel"));
        cancel.IsCancel = true;
        cancel.Click += (_, _) => w.Close();
        bar.Children.Add(ok); bar.Children.Add(cancel);
        w.Loaded += (_, _) => { pb.Focus(); Keyboard.Focus(pb); };
        w.ShowDialog();
        return string.IsNullOrEmpty(res) ? null : res;
    }
}

public static class InputDialog
{
    public static string? Ask(Window? owner, string title, string label, string value)
    {
        var body = new StackPanel();
        body.Children.Add(Dlg.Text(label));
        var tb = new TextBox { Text = value, Margin = new Thickness(0, 6, 0, 0) };
        body.Children.Add(tb);
        var w = Dlg.Window(owner, title, 440, body, out var bar);
        string? res = null;
        var ok = Dlg.Btn(Strings.T("OK"), true); ok.IsDefault = true;
        ok.Click += (_, _) => { res = tb.Text; w.Close(); };
        var cancel = Dlg.Btn(Strings.T("Cancel")); cancel.IsCancel = true; cancel.Click += (_, _) => w.Close();
        bar.Children.Add(ok); bar.Children.Add(cancel);
        w.Loaded += (_, _) => { tb.Focus(); tb.SelectAll(); };
        w.ShowDialog();
        return string.IsNullOrWhiteSpace(res) ? null : res.Trim();
    }
}

public static class InfoDialog
{
    public static void Show(Window? owner, ArchiveInfo info)
    {
        var g = new Grid();
        g.ColumnDefinitions.Add(new ColumnDefinition { Width = new GridLength(150) });
        g.ColumnDefinitions.Add(new ColumnDefinition());
        var rows = new List<(string, string)>
        {
            ("Archive", Path.GetFileName(info.FilePath)),
            ("Location", Path.GetDirectoryName(info.FilePath) ?? ""),
            ("Format", info.Type),
            ("Archive size", $"{Format.Bytes(info.PhysicalSize)} ({info.PhysicalSize:N0} bytes)"),
            ("Unpacked size", $"{Format.Bytes(info.TotalSize)} ({info.TotalSize:N0} bytes)"),
            ("Ratio", info.TotalSize > 0 ? $"{info.PhysicalSize * 100.0 / info.TotalSize:0.0}%" : "—"),
            ("Files / folders", $"{info.FileCount:N0} / {info.FolderCount:N0}"),
            ("Method", string.IsNullOrEmpty(info.Method) ? string.Join(", ", info.Entries.Select(e => e.Method).Where(m => m.Length > 0).Distinct().Take(4)) : info.Method),
            ("Solid", info.Solid ? $"Yes ({info.Blocks} blocks)" : "No"),
            ("Encryption", info.Password != null && (info.AnyEncrypted || info.Type == "7z") ? (info.AnyEncrypted ? "Files encrypted" : "File names encrypted") : info.AnyEncrypted ? "Files encrypted" : "None"),
            ("Volumes", info.Volumes > 1 ? info.Volumes.ToString() : "Single"),
        };
        foreach (var kv in info.Props.Where(p => p.Key is "Headers Size" or "Characteristics" or "Offset" or "Code Page" or "Created"))
            rows.Add((kv.Key, kv.Value));
        var comment = info.Type.Equals("zip", StringComparison.OrdinalIgnoreCase) ? ZipComment.Read(info.FilePath) : info.Comment;
        if (!string.IsNullOrWhiteSpace(comment)) rows.Add(("Comment", comment));
        for (int i = 0; i < rows.Count; i++)
        {
            g.RowDefinitions.Add(new RowDefinition { Height = GridLength.Auto });
            var k = Dlg.Text(rows[i].Item1, 13, true); Grid.SetRow(k, i);
            var v = Dlg.Text(rows[i].Item2, 13); Grid.SetRow(v, i); Grid.SetColumn(v, 1);
            g.Children.Add(k); g.Children.Add(v);
        }
        var w = Dlg.Window(owner, "Archive info", 520, g, out var bar);
        var ok = Dlg.Btn(Strings.T("Close"), true); ok.IsCancel = true; ok.Click += (_, _) => w.Close();
        bar.Children.Add(ok);
        w.ShowDialog();
    }
}
