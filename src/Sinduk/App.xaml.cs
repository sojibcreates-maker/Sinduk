using System.Windows;
using System.Windows.Media;
using System.Windows.Threading;
using Sinduk.Core;
using Sinduk.Dialogs;
using Wpf.Ui.Appearance;
using Wpf.Ui.Controls;

namespace Sinduk;

public partial class App : Application
{
    public static string[] Args { get; private set; } = Array.Empty<string>();

    protected override async void OnStartup(StartupEventArgs e)
    {
        base.OnStartup(e);
        Args = e.Args;
        DispatcherUnhandledException += OnUnhandled;
        Settings.Load();
        ShellIntegration.WriteLanguage();

        // Maintenance switches used by the installer
        if (Args.Length > 0 && Args[0].StartsWith("--", StringComparison.Ordinal) && Args[0] != "--screenshot" && Args[0] != "--selftest")
        {
            RunMaintenance(Args);
            Shutdown(0);
            return;
        }

        ApplyFont();
        ApplyTheme();

        if (Args.Length > 0 && Args[0] == "--selftest")
        {
            var code = await SelfTest.RunAsync(Args.Skip(1).FirstOrDefault() ?? Path.Combine(Path.GetTempPath(), "sinduk-selftest.log"));
            Shutdown(code);
            return;
        }

        try
        {
            if (await CommandLine.TryHandleAsync(Args)) return; // command handled; it shuts down when finished
        }
        catch (Exception ex)
        {
            MessageDialog.Show(null, "Sinduk", ex.Message, false);
            Shutdown(1);
            return;
        }

        var w = new MainWindow();
        MainWindow = w;
        ShutdownMode = ShutdownMode.OnMainWindowClose;
        w.Show();
        if (Args.Length > 0 && Args[0] == "--screenshot")
        {
            await w.CaptureScreenshotsAsync(Args.Skip(1).FirstOrDefault() ?? ".", Args.Skip(2).FirstOrDefault());
            Shutdown(0);
        }
    }

    static void RunMaintenance(string[] args)
    {
        foreach (var a in args)
        {
            try
            {
                switch (a)
                {
                    case "--register":
                        ModernMenu.Log("--register: " + ShellIntegration.RegisterExplorerMenu(args.Contains("--force-modern")));
                        Settings.Current.ContextMenu = true;
                        break;
                    case "--trust-cert": ModernMenu.Log("--trust-cert: " + (ModernMenu.TrustCertificate() ? "ok" : ModernMenu.LastError)); break;
                    case "--assoc": ShellIntegration.RegisterAssociations(); Settings.Current.Associations = true; break;
                    case "--unregister": ShellIntegration.UnregisterExplorerMenu(removeCertificate: true); ShellIntegration.UnregisterAssociations(); break;
                }
            }
            catch (Exception ex) { ModernMenu.Log(a + " failed: " + ex); }
        }
        Settings.Save();
    }

    public static void ApplyFont()
    {
        var ff = new FontFamily(new Uri("pack://application:,,,/"), "Segoe UI Variable Text, Segoe UI, ./Assets/Fonts/#Tiro Bangla");
        Current.Resources["AppFont"] = ff;
        if (Strings.Bangla)
        {
            // Tiro Bangla ships Regular only: never let WPF synthesise bold for Bangla text.
            Current.Resources["TitleWeight"] = FontWeights.Normal;
            Current.Resources["StrongWeight"] = FontWeights.Normal;
        }
    }

    public static void ApplyTheme(Window? window = null)
    {
        var backdrop = Settings.Current.Mica ? WindowBackdropType.Mica : WindowBackdropType.None;
        var theme = Settings.Current.Theme switch
        {
            "Dark" => ApplicationTheme.Dark,
            "System" => ApplicationThemeManager.GetSystemTheme() == SystemTheme.Dark ? ApplicationTheme.Dark : ApplicationTheme.Light,
            _ => ApplicationTheme.Light,
        };
        ApplicationThemeManager.Apply(theme, backdrop, true);
        if (window != null)
        {
            if (Settings.Current.Theme == "System") SystemThemeWatcher.Watch(window, backdrop, true);
            else SystemThemeWatcher.UnWatch(window);
        }
    }

    void OnUnhandled(object sender, DispatcherUnhandledExceptionEventArgs e)
    {
        try
        {
            Directory.CreateDirectory(Settings.Dir);
            File.AppendAllText(Path.Combine(Settings.Dir, "error.log"), $"[{DateTime.Now:u}] {e.Exception}\n\n");
        }
        catch { }
        System.Windows.MessageBox.Show("Something went wrong:\n\n" + e.Exception.Message + "\n\nDetails were saved to %AppData%\\Sinduk\\error.log", "Sinduk Archiver",
            System.Windows.MessageBoxButton.OK, System.Windows.MessageBoxImage.Warning);
        e.Handled = true;
    }
}
