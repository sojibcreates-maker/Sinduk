using System.Diagnostics;
using System.Windows;
using System.Windows.Controls;
using Sinduk.Core;
using Sinduk.Dialogs;

namespace Sinduk.Views;

public partial class SettingsView : UserControl
{
    bool _loading = true;

    public SettingsView()
    {
        InitializeComponent();
        Defaults.Compact = true;
        var s = Settings.Current;
        foreach (ComboBoxItem i in LangBox.Items) if ((string)i.Tag == s.Language) LangBox.SelectedItem = i;
        ConfirmDelete.IsChecked = s.ConfirmDelete;
        foreach (ComboBoxItem i in OverwriteBox.Items) if ((string)i.Tag == s.Overwrite.ToString()) OverwriteBox.SelectedItem = i;
        KeepPaths.IsChecked = s.KeepPaths;
        OpenAfter.IsChecked = s.OpenFolderAfterExtract;
        SmartHere.IsChecked = s.ExtractToSubfolderSmart;
        DeleteArchive.IsChecked = s.DeleteArchiveAfterExtract;
        CtxMenu.IsChecked = SafeCheck(ShellIntegration.ContextMenuRegistered);
        Assoc.IsChecked = SafeCheck(ShellIntegration.AssociationsRegistered);
        (s.Theme switch { "Dark" => ThemeDark, "System" => ThemeSystem, _ => ThemeLight }).IsChecked = true;
        MicaSwitch.IsChecked = s.Mica;
        AutoUpdate.IsChecked = s.AutoCheckUpdates;
        UpdateVersionText();
        _loading = false;
    }

    static bool SafeCheck(Func<bool> f) { try { return f(); } catch { return false; } }

    Window? Owner => Window.GetWindow(this);

    void UpdateVersionText()
    {
        var last = Settings.Current.LastUpdateCheck;
        VersionText.Text = $"Sinduk v{Updater.CurrentVersionText}" + (last > DateTime.MinValue.AddYears(1) ? $" · last checked {last:dd MMM yyyy HH:mm}" : "");
    }

    void Persist()
    {
        if (_loading) return;
        var s = Settings.Current;
        s.ConfirmDelete = ConfirmDelete.IsChecked == true;
        s.Overwrite = Enum.TryParse<OverwriteMode>((OverwriteBox.SelectedItem as ComboBoxItem)?.Tag as string, out var m) ? m : OverwriteMode.Ask;
        s.KeepPaths = KeepPaths.IsChecked == true;
        s.OpenFolderAfterExtract = OpenAfter.IsChecked == true;
        s.ExtractToSubfolderSmart = SmartHere.IsChecked == true;
        s.DeleteArchiveAfterExtract = DeleteArchive.IsChecked == true;
        s.AutoCheckUpdates = AutoUpdate.IsChecked == true;
        Settings.Save();
    }

    void Save_Click(object sender, RoutedEventArgs e) => Persist();
    void Save_Changed(object sender, SelectionChangedEventArgs e) => Persist();

    void Lang_Changed(object sender, SelectionChangedEventArgs e)
    {
        if (_loading) return;
        var lang = (LangBox.SelectedItem as ComboBoxItem)?.Tag as string ?? "en";
        if (lang == Settings.Current.Language) return;
        Settings.Current.Language = lang;
        Settings.Save();
        if (MessageDialog.Ask(Owner, Strings.T("Language"), "Restart Sinduk now to switch the language?\nভাষা বদলাতে Sinduk আবার চালু করুন।", "Restart now", "Later") == 0)
        {
            Process.Start(new ProcessStartInfo(Environment.ProcessPath!) { UseShellExecute = true });
            Application.Current.Shutdown();
        }
    }

    void ClearRecent_Click(object sender, RoutedEventArgs e) { Settings.Current.Recent.Clear(); Settings.Save(); MainWindow.Instance?.Toast("Cleared", "Recent archives list is empty."); }

    void SaveDefaults_Click(object sender, RoutedEventArgs e)
    {
        var o = Defaults.Read();
        var cur = Settings.Current.Compression;
        cur.Format = o.Format; cur.Level = o.Level; cur.Method = o.Method; cur.Dictionary = o.Dictionary; cur.Solid = o.Solid; cur.Threads = o.Threads;
        Settings.Save();
        MainWindow.Instance?.Toast("Saved", "New compression defaults are in use.");
    }

    void ResetDefaults_Click(object sender, RoutedEventArgs e)
    {
        Settings.Current.Compression = new CompressOptions();
        Settings.Save();
        Defaults.Load(Settings.Current.Compression);
    }

    void CtxMenu_Click(object sender, RoutedEventArgs e)
    {
        try
        {
            if (CtxMenu.IsChecked == true) ShellIntegration.RegisterContextMenu(); else ShellIntegration.UnregisterContextMenu();
            Settings.Current.ContextMenu = CtxMenu.IsChecked == true; Settings.Save();
        }
        catch (Exception ex) { MessageDialog.Show(Owner, "Context menu", ex.Message, false); }
    }

    void Assoc_Click(object sender, RoutedEventArgs e)
    {
        try
        {
            if (Assoc.IsChecked == true) ShellIntegration.RegisterAssociations(); else ShellIntegration.UnregisterAssociations();
            Settings.Current.Associations = Assoc.IsChecked == true; Settings.Save();
        }
        catch (Exception ex) { MessageDialog.Show(Owner, "File associations", ex.Message, false); }
    }

    void DefaultApps_Click(object sender, RoutedEventArgs e) => Updater.OpenUrl("ms-settings:defaultapps");

    void Theme_Checked(object sender, RoutedEventArgs e)
    {
        if (_loading) return;
        Settings.Current.Theme = (string)((FrameworkElement)sender).Tag;
        Settings.Save();
        App.ApplyTheme(MainWindow.Instance);
    }

    void Mica_Click(object sender, RoutedEventArgs e)
    {
        Settings.Current.Mica = MicaSwitch.IsChecked == true;
        Settings.Save();
        if (MainWindow.Instance != null) MainWindow.Instance.WindowBackdropType = Settings.Current.Mica ? Wpf.Ui.Controls.WindowBackdropType.Mica : Wpf.Ui.Controls.WindowBackdropType.None;
        App.ApplyTheme(MainWindow.Instance);
    }

    async void CheckUpdates_Click(object sender, RoutedEventArgs e)
    {
        if (MainWindow.Instance != null) await MainWindow.Instance.CheckUpdatesAsync(silent: false);
        UpdateVersionText();
    }
}
