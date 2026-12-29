using System.Diagnostics;
using System.Net.Http;
using System.Reflection;
using System.Text.Json;

namespace Sinduk.Core;

public sealed class UpdateInfo
{
    public Version Version { get; set; } = new(0, 0);
    public string Tag { get; set; } = "";
    public string Notes { get; set; } = "";
    public string? InstallerUrl { get; set; }
    public string PageUrl { get; set; } = "";
    public long Size { get; set; }
}

public static class Updater
{
    public const string Repo = "sojibcreates-maker/Sinduk";
    public static string RepoUrl => "https://github.com/" + Repo;

    public static Version CurrentVersion
    {
        get
        {
            var v = Assembly.GetExecutingAssembly().GetName().Version ?? new Version(1, 0, 0);
            return new Version(v.Major, v.Minor, Math.Max(0, v.Build));
        }
    }

    public static string CurrentVersionText => CurrentVersion.ToString(3);

    static HttpClient NewClient()
    {
        var h = new HttpClient { Timeout = TimeSpan.FromSeconds(30) };
        h.DefaultRequestHeaders.UserAgent.ParseAdd("Sinduk/" + CurrentVersionText);
        h.DefaultRequestHeaders.Accept.ParseAdd("application/vnd.github+json");
        return h;
    }

    public static async Task<UpdateInfo?> GetLatestAsync()
    {
        using var h = NewClient();
        var json = await h.GetStringAsync($"https://api.github.com/repos/{Repo}/releases/latest");
        using var doc = JsonDocument.Parse(json);
        var r = doc.RootElement;
        var tag = r.GetProperty("tag_name").GetString() ?? "";
        if (!Version.TryParse(tag.TrimStart('v', 'V'), out var v)) return null;
        var info = new UpdateInfo
        {
            Version = new Version(v.Major, v.Minor, Math.Max(0, v.Build)),
            Tag = tag,
            Notes = r.TryGetProperty("body", out var b) ? b.GetString() ?? "" : "",
            PageUrl = r.TryGetProperty("html_url", out var u) ? u.GetString() ?? RepoUrl : RepoUrl,
        };
        foreach (var a in r.GetProperty("assets").EnumerateArray())
        {
            var name = a.GetProperty("name").GetString() ?? "";
            if (name.EndsWith("-setup.exe", StringComparison.OrdinalIgnoreCase))
            {
                info.InstallerUrl = a.GetProperty("browser_download_url").GetString();
                info.Size = a.GetProperty("size").GetInt64();
            }
        }
        return info;
    }

    public static bool IsNewer(UpdateInfo u) => u.Version > CurrentVersion;

    /// <summary>True when the daily automatic check should run.</summary>
    public static bool DueForCheck() =>
        Settings.Current.AutoCheckUpdates && (DateTime.Now - Settings.Current.LastUpdateCheck).TotalHours >= 24;

    public static async Task<string> DownloadAsync(UpdateInfo u, IProgress<double> progress, CancellationToken ct)
    {
        if (u.InstallerUrl == null) throw new InvalidOperationException("No installer in the latest release.");
        using var h = NewClient();
        h.Timeout = TimeSpan.FromMinutes(30);
        using var resp = await h.GetAsync(u.InstallerUrl, HttpCompletionOption.ResponseHeadersRead, ct);
        resp.EnsureSuccessStatusCode();
        var total = resp.Content.Headers.ContentLength ?? u.Size;
        var path = Path.Combine(Path.GetTempPath(), $"Sinduk-{u.Version.ToString(3)}-setup.exe");
        await using var src = await resp.Content.ReadAsStreamAsync(ct);
        await using var dst = File.Create(path);
        var buf = new byte[1 << 16];
        long done = 0; int n;
        while ((n = await src.ReadAsync(buf, ct)) > 0)
        {
            await dst.WriteAsync(buf.AsMemory(0, n), ct);
            done += n;
            if (total > 0) progress.Report(done * 100.0 / total);
        }
        return path;
    }

    public static void RunInstaller(string path)
    {
        Process.Start(new ProcessStartInfo(path, "/SILENT /SUPPRESSMSGBOXES /NORESTART /CLOSEAPPLICATIONS /relaunch=1") { UseShellExecute = true });
    }

    public static void OpenUrl(string url)
    {
        try { Process.Start(new ProcessStartInfo(url) { UseShellExecute = true }); } catch { }
    }
}
