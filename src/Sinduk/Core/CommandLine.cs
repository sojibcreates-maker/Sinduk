using System.Windows;
using Sinduk.Dialogs;
using Sinduk.Views;

namespace Sinduk.Core;

/// <summary>
/// Command line used by the Explorer context menu:
///   Sinduk.exe open "file"            open archive in the browser
///   Sinduk.exe a --dialog files...    Add to archive… dialog
///   Sinduk.exe a --fmt zip files...   quick add to "name.zip" (also 7z)
///   Sinduk.exe x --here|--folder|--ask archives...
///   Sinduk.exe t archives...          test
///   Sinduk.exe convert archive        open Tools › Convert
/// </summary>
public static class CommandLine
{
    public static string? PendingOpen { get; set; }
    public static (string tool, string path)? PendingTool { get; set; }

    public static async Task<bool> TryHandleAsync(string[] args)
    {
        if (args.Length == 0) return false;
        var verb = args[0].ToLowerInvariant();
        var flags = args.Skip(1).Where(a => a.StartsWith("--")).ToList();
        var fmtIdx = Array.IndexOf(args, "--fmt");
        string? fmt = fmtIdx >= 0 && fmtIdx + 1 < args.Length ? args[fmtIdx + 1] : null;
        var paths = args.Skip(1).Where((a, i) => !a.StartsWith("--") && !(fmtIdx >= 0 && i + 1 == fmtIdx + 1)).Select(p => p.Trim('"')).ToList();

        switch (verb)
        {
            case "open":
                PendingOpen = paths.FirstOrDefault();
                return false;
            case "convert":
                PendingTool = ("convert", paths.FirstOrDefault() ?? "");
                return false;
            case "a":
            case "x":
            case "t":
                break;
            default:
                if (File.Exists(args[0]) || Directory.Exists(args[0]))
                {
                    if (File.Exists(args[0]) && SevenZip.LooksLikeArchive(args[0])) { PendingOpen = args[0]; return false; }
                    PendingTool = ("create", string.Join("\n", args.Where(a => File.Exists(a) || Directory.Exists(a))));
                }
                return false;
        }

        if (paths.Count == 0) return false;
        var all = await Collector.CollectAsync(verb + " " + string.Join(" ", flags) + " " + fmt, paths);
        if (all == null) { Application.Current.Shutdown(0); return true; }

        try
        {
            switch (verb)
            {
                case "a" when flags.Contains("--dialog"):
                {
                    var win = new ToolWindow("Add to archive", new CreateView(all, standalone: true));
                    win.ShowDialog();
                    break;
                }
                case "a":
                {
                    var o = Settings.Current.Compression.Clone();
                    o.Format = fmt is "zip" or "7z" or "tar" ? fmt : "7z";
                    o.Password = null; o.VolumeSize = ""; o.Sfx = false; o.DeleteAfter = false; o.Comment = "";
                    var target = Ops.SuggestName(all, o.Format);
                    if (await Ops.CreateAsync(null, target, all, o)) Ops.Reveal(target);
                    break;
                }
                case "x":
                    foreach (var a in all.Where(File.Exists))
                    {
                        if (flags.Contains("--here")) await Ops.ExtractHereAsync(null, a);
                        else if (flags.Contains("--ask"))
                        {
                            var win = new ToolWindow("Extract", new ExtractView(a, standalone: true));
                            win.ShowDialog();
                        }
                        else await Ops.ExtractToNamedFolderAsync(null, a);
                    }
                    break;
                case "t":
                    foreach (var a in all.Where(File.Exists)) await Ops.TestAsync(null, a);
                    break;
            }
        }
        finally
        {
            Application.Current.Shutdown(0);
        }
        return true;
    }
}
