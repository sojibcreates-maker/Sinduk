using System.Diagnostics;
using System.Windows;
using System.Windows.Controls;
using System.Windows.Shell;
using System.Windows.Threading;
using Sinduk.Core;
using Wpf.Ui.Controls;
using TextBlock = System.Windows.Controls.TextBlock;
using ProgressBar = System.Windows.Controls.ProgressBar;

namespace Sinduk.Dialogs;

/// <summary>Progress dialog with speed, elapsed time, ETA, pause/resume, cancel and taskbar progress.</summary>
public static class ProgressWindow
{
    public static async Task<EngineResult> RunAsync(Window? owner, string title, long totalBytes,
        Func<IProgress<ProgressInfo>, OperationControl, Task<EngineResult>> work)
    {
        var ctl = new OperationControl();
        var body = new StackPanel();
        var heading = Dlg.Text(title, 15);
        var file = Dlg.Text("Preparing…", 12, true);
        file.TextTrimming = TextTrimming.CharacterEllipsis;
        file.TextWrapping = TextWrapping.NoWrap;
        var bar = new ProgressBar { Height = 6, Minimum = 0, Maximum = 100, Margin = new Thickness(0, 8, 0, 10), IsIndeterminate = true };
        var stats = Dlg.Text("", 12, true);
        body.Children.Add(heading); body.Children.Add(file); body.Children.Add(bar); body.Children.Add(stats);

        var w = Dlg.Window(owner, "Sinduk", 480, body, out var buttons);
        w.TaskbarItemInfo = new TaskbarItemInfo { ProgressState = TaskbarItemProgressState.Indeterminate };
        var pause = Dlg.Btn(Strings.T("Pause"), false, SymbolRegular.Pause24);
        var cancel = Dlg.Btn(Strings.T("Cancel"), false, SymbolRegular.Dismiss24);
        buttons.Children.Add(pause); buttons.Children.Add(cancel);

        var sw = Stopwatch.StartNew();
        var pausedTime = TimeSpan.Zero; var pausedAt = TimeSpan.Zero;
        double lastPct = 0;
        bool finished = false;

        pause.Click += (_, _) =>
        {
            if (ctl.Paused)
            {
                ctl.Resume(); pausedTime += sw.Elapsed - pausedAt; pause.Content = Strings.T("Pause");
                w.TaskbarItemInfo.ProgressState = TaskbarItemProgressState.Normal;
            }
            else
            {
                ctl.Pause(); pausedAt = sw.Elapsed; pause.Content = Strings.T("Resume");
                w.TaskbarItemInfo.ProgressState = TaskbarItemProgressState.Paused;
            }
        };
        cancel.Click += (_, _) => { ctl.Cancel(); cancel.IsEnabled = false; file.Text = "Cancelling…"; };
        w.Closing += (_, e) => { if (!finished) { e.Cancel = true; ctl.Cancel(); } };

        var ownerTaskbar = owner?.TaskbarItemInfo;
        var timer = new DispatcherTimer { Interval = TimeSpan.FromMilliseconds(400) };
        timer.Tick += (_, _) =>
        {
            if (ctl.Paused) { stats.Text = "Paused"; return; }
            var active = sw.Elapsed - pausedTime;
            var s = $"{lastPct:0}%  ·  elapsed {Format.Duration(active)}";
            if (lastPct > 0.5)
            {
                var eta = TimeSpan.FromSeconds(active.TotalSeconds * (100 - lastPct) / lastPct);
                s += $"  ·  remaining {Format.Duration(eta)}";
                if (totalBytes > 0 && active.TotalSeconds > 0.3)
                    s += $"  ·  {Format.Bytes((long)(totalBytes * lastPct / 100 / active.TotalSeconds))}/s";
            }
            stats.Text = s;
        };

        var progress = new Progress<ProgressInfo>(p =>
        {
            lastPct = p.Percent;
            bar.IsIndeterminate = false;
            bar.Value = p.Percent;
            if (!ctl.Paused) w.TaskbarItemInfo.ProgressState = TaskbarItemProgressState.Normal;
            w.TaskbarItemInfo.ProgressValue = p.Percent / 100.0;
            if (ownerTaskbar != null) { ownerTaskbar.ProgressState = TaskbarItemProgressState.Normal; ownerTaskbar.ProgressValue = p.Percent / 100.0; }
            if (!string.IsNullOrEmpty(p.CurrentFile)) file.Text = (string.IsNullOrEmpty(p.Phase) ? "" : p.Phase + ": ") + p.CurrentFile;
            else if (!string.IsNullOrEmpty(p.Phase)) file.Text = p.Phase;
        });

        if (owner != null) owner.IsEnabled = false;
        w.Show();
        timer.Start();
        EngineResult res;
        try
        {
            res = await work(progress, ctl);
        }
        catch (Exception ex)
        {
            res = new EngineResult { ExitCode = 2, Error = "ERROR: " + ex.Message };
        }
        finally
        {
            timer.Stop();
            finished = true;
            if (owner != null) owner.IsEnabled = true;
            if (ownerTaskbar != null) ownerTaskbar.ProgressState = TaskbarItemProgressState.None;
            w.Close();
            owner?.Activate();
        }
        return res;
    }
}
