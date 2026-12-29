using System.Windows;
using System.Windows.Controls;
using System.Windows.Media;
using System.Windows.Media.Imaging;
using Sinduk.Core;
using Sinduk.Dialogs;
using Sinduk.Views;
using Wpf.Ui.Controls;

namespace Sinduk;

public partial class MainWindow : FluentWindow
{
    readonly Dictionary<string, UserControl> _views = new();
    public static MainWindow? Instance { get; private set; }

    public MainWindow()
    {
        Instance = this;
        InitializeComponent();
        VersionLabel.Text = "Archiver · v" + Updater.CurrentVersionText;
        if (!Settings.Current.Mica) WindowBackdropType = WindowBackdropType.None;
        Loaded += OnLoaded;
        DragEnter += (_, e) => { if (e.Data.GetDataPresent(DataFormats.FileDrop) && !(Host.Content is BrowseView)) DropOverlay.Visibility = Visibility.Visible; };
        DragLeave += (_, _) => DropOverlay.Visibility = Visibility.Collapsed;
        Drop += OnDrop;
        Closed += (_, _) => Ops.CleanTemp();
    }

    async void OnLoaded(object sender, RoutedEventArgs e)
    {
        App.ApplyTheme(this);
        if (CommandLine.PendingOpen is { } open && File.Exists(open))
        {
            CommandLine.PendingOpen = null;
            await OpenArchive(open);
        }
        else if (CommandLine.PendingTool is { } t)
        {
            CommandLine.PendingTool = null;
            if (t.tool == "create") ShowCreate(t.path.Split('\n', StringSplitOptions.RemoveEmptyEntries));
            else { Navigate("tools"); (Host.Content as ToolsView)?.ShowTool(t.tool, t.path); }
        }
        else NavHome.IsChecked = true;

        if (App.Args.FirstOrDefault() != "--screenshot" && Updater.DueForCheck())
        {
            await Task.Delay(2500);
            _ = CheckUpdatesAsync(silent: true);
        }
    }

    void Nav_Checked(object sender, RoutedEventArgs e)
    {
        if (sender is RadioButton { Tag: string key }) ShowView(key);
    }

    UserControl Get(string key)
    {
        if (_views.TryGetValue(key, out var v)) return v;
        v = key switch
        {
            "browse" => new BrowseView(),
            "create" => new CreateView(null),
            "extract" => new ExtractView(null),
            "tools" => new ToolsView(),
            "settings" => new SettingsView(),
            "developer" => new DeveloperView(),
            _ => new HomeView(),
        };
        _views[key] = v;
        return v;
    }

    void ShowView(string key)
    {
        var v = Get(key);
        if (v is HomeView h) h.Refresh();
        Host.Content = v;
    }

    public void Navigate(string key)
    {
        var rb = key switch
        {
            "browse" => NavBrowse, "create" => NavCreate, "extract" => NavExtract, "tools" => NavTools,
            "settings" => NavSettings, "developer" => NavDeveloper, _ => NavHome,
        };
        if (rb.IsChecked == true) ShowView(key); else rb.IsChecked = true;
    }

    public async Task OpenArchive(string path, string? password = null)
    {
        Navigate("browse");
        await ((BrowseView)Get("browse")).OpenAsync(path, password);
    }

    public void ShowCreate(IEnumerable<string> files)
    {
        Navigate("create");
        ((CreateView)Get("create")).SetInputs(files);
    }

    public void ShowExtract(string archive)
    {
        Navigate("extract");
        ((ExtractView)Get("extract")).SetArchive(archive);
    }

    async void OnDrop(object sender, DragEventArgs e)
    {
        DropOverlay.Visibility = Visibility.Collapsed;
        if (e.Data.GetData(DataFormats.FileDrop) is not string[] files || files.Length == 0) return;
        if (Host.Content is BrowseView or CreateView) return; // they handle drops themselves
        await HandleDroppedAsync(files);
    }

    public async Task HandleDroppedAsync(string[] files)
    {
        if (files.Length == 1 && File.Exists(files[0]) && SevenZip.LooksLikeArchive(files[0])) await OpenArchive(files[0]);
        else ShowCreate(files);
    }

    public void Toast(string title, string message, bool error = false)
    {
        try
        {
            var sb = new Snackbar(SnackbarHost)
            {
                Title = title,
                Content = message,
                Appearance = error ? ControlAppearance.Danger : ControlAppearance.Success,
                Timeout = TimeSpan.FromSeconds(4),
                Icon = new SymbolIcon { Symbol = error ? SymbolRegular.ErrorCircle24 : SymbolRegular.CheckmarkCircle24 },
            };
            sb.Show();
        }
        catch { }
    }

    public async Task CheckUpdatesAsync(bool silent)
    {
        try
        {
            var u = await Updater.GetLatestAsync();
            Settings.Current.LastUpdateCheck = DateTime.Now;
            Settings.Save();
            if (u == null || !Updater.IsNewer(u))
            {
                if (!silent) MessageDialog.Show(this, Strings.T("Updates"), $"You have the latest version (v{Updater.CurrentVersionText}).", false);
                return;
            }
            var choice = MessageDialog.Ask(this, "Update available",
                $"Sinduk v{u.Version.ToString(3)} is available (you have v{Updater.CurrentVersionText}).\n\n{Trim(u.Notes)}",
                "Download and install", "Release page", "Later");
            if (choice == 1) { Updater.OpenUrl(u.PageUrl); return; }
            if (choice != 0) return;
            if (u.InstallerUrl == null) { Updater.OpenUrl(u.PageUrl); return; }
            string? file = null;
            await ProgressWindow.RunAsync(this, "Downloading Sinduk " + u.Version.ToString(3), u.Size, async (p, c) =>
            {
                file = await Updater.DownloadAsync(u, new Progress<double>(v => ((IProgress<ProgressInfo>)p).Report(new ProgressInfo { Percent = v, Phase = "Downloading installer" })), c.Cts.Token);
                return new EngineResult();
            });
            if (file != null && File.Exists(file))
            {
                Updater.RunInstaller(file);
                Application.Current.Shutdown();
            }
        }
        catch (Exception ex)
        {
            if (!silent) MessageDialog.Show(this, Strings.T("Updates"), "Could not check for updates:\n" + ex.Message, false);
        }
    }

    static string Trim(string notes) => notes.Length > 600 ? notes[..600] + "…" : notes;

    // ---------------------------------------------------------------- CI screenshots
    public async Task CaptureScreenshotsAsync(string outDir, string? sampleArchive)
    {
        Directory.CreateDirectory(outDir);
        WindowBackdropType = WindowBackdropType.None;
        Background = (Brush)Application.Current.Resources["ApplicationBackgroundBrush"];
        Width = 1180; Height = 760;
        await Task.Delay(800);
        async Task Shot(string name)
        {
            await Dispatcher.InvokeAsync(() => { }, System.Windows.Threading.DispatcherPriority.ApplicationIdle);
            await Task.Delay(700);
            var el = (FrameworkElement)Content;
            var dpi = VisualTreeHelper.GetDpi(this);
            var rtb = new RenderTargetBitmap((int)(el.ActualWidth * dpi.DpiScaleX), (int)(el.ActualHeight * dpi.DpiScaleY), dpi.PixelsPerInchX, dpi.PixelsPerInchY, PixelFormats.Pbgra32);
            var dv = new DrawingVisual();
            using (var dc = dv.RenderOpen())
            {
                dc.DrawRectangle(Background ?? Brushes.White, null, new Rect(0, 0, el.ActualWidth, el.ActualHeight));
                dc.DrawRectangle(new VisualBrush(el), null, new Rect(0, 0, el.ActualWidth, el.ActualHeight));
            }
            rtb.Render(dv);
            var enc = new PngBitmapEncoder();
            enc.Frames.Add(BitmapFrame.Create(rtb));
            await using var fs = File.Create(Path.Combine(outDir, name + ".png"));
            enc.Save(fs);
        }
        Navigate("home"); await Shot("01-home");
        if (sampleArchive != null && File.Exists(sampleArchive))
        {
            await OpenArchive(sampleArchive);
            await Shot("02-browse");
            await ((BrowseView)Get("browse")).DemoPreviewAsync();
            await Shot("02b-browse-preview");
        }
        Navigate("create"); await Shot("03-create");
        Navigate("extract"); await Shot("04-extract");
        Navigate("tools"); await Shot("05-tools");
        Navigate("settings"); await Shot("06-settings");
        Navigate("developer"); await Shot("07-developer");
        Wpf.Ui.Appearance.ApplicationThemeManager.Apply(Wpf.Ui.Appearance.ApplicationTheme.Dark, WindowBackdropType.None, true);
        Background = (Brush)Application.Current.Resources["ApplicationBackgroundBrush"];
        if (sampleArchive != null && File.Exists(sampleArchive)) { Navigate("browse"); await Shot("08-dark-browse"); }
        Navigate("home"); await Shot("09-dark-home");
    }
}
