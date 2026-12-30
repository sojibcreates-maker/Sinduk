using Microsoft.Win32;
using System.Runtime.InteropServices;

namespace Sinduk.Core;

/// <summary>Per-user (HKCU) Explorer context menu and file association registration. No admin rights needed.</summary>
public static class ShellIntegration
{
    const string Classes = @"Software\Classes";
    const string ProgId = "Sinduk.Archive";

    public static readonly string[] AssocExtensions =
    { ".7z", ".zip", ".rar", ".tar", ".gz", ".tgz", ".bz2", ".xz", ".txz", ".iso", ".cab", ".wim", ".lzh", ".arj", ".001", ".zst", ".lzma", ".cpio", ".deb", ".rpm" };

    /// <summary>Extensions that get the archive part of the classic menu (Open / Extract / Test). Everything 7-Zip reads.</summary>
    public static IEnumerable<string> ArchiveMenuExtensions =>
        SevenZip.ReadableExtensions.Concat(AssocExtensions).Concat(new[] { ".r00", ".tbz", ".cbz", ".cbr", ".cb7" })
            .Select(e => e.ToLowerInvariant()).Distinct();

    static string Exe => Environment.ProcessPath ?? Path.Combine(AppContext.BaseDirectory, "Sinduk.exe");

    [DllImport("shell32.dll")] static extern void SHChangeNotify(int wEventId, uint uFlags, IntPtr dwItem1, IntPtr dwItem2);

    static string? IconFile(string name)
    {
        var p = Path.Combine(ModernMenu.ShellDir, "icons", name + ".ico");
        return File.Exists(p) ? p : null;
    }

    static void Verb(RegistryKey parent, string key, string label, string args, string? icon = null)
    {
        using var k = parent.CreateSubKey(key);
        k.SetValue("MUIVerb", label);
        if (icon != null) k.SetValue("Icon", icon);
        using var c = k.CreateSubKey("command");
        c.SetValue("", $"\"{Exe}\" {args}");
    }

    static void Cascade(string basePath, bool forArchive)
    {
        using var root = Registry.CurrentUser.CreateSubKey($@"{Classes}\{basePath}\shell\Sinduk");
        root.SetValue("MUIVerb", Strings.Bangla ? "সিন্দুক" : "Sinduk");
        root.SetValue("Icon", Exe + ",0");
        root.SetValue("SubCommands", "");
        bool bn = Strings.Bangla;
        // rebuild the submenu so entries from older versions never linger
        try { root.DeleteSubKeyTree("shell", false); } catch { }
        using var shell = root.CreateSubKey("shell");
        if (forArchive)
        {
            Verb(shell, "01open", bn ? "সিন্দুক দিয়ে খুলুন" : "Open with Sinduk", "open \"%1\"", Exe + ",0");
            Verb(shell, "02here", bn ? "এখানে এক্সট্র্যাক্ট করুন" : "Extract here", "x --here \"%1\"", IconFile("extract-here"));
            Verb(shell, "03to", bn ? "\"নাম\\\" ফোল্ডারে এক্সট্র্যাক্ট করুন" : "Extract to \"name\\\"", "x --folder \"%1\"", IconFile("extract-to"));
            Verb(shell, "04ask", bn ? "ফাইল এক্সট্র্যাক্ট করুন…" : "Extract files…", "x --ask \"%1\"", IconFile("extract-files"));
            Verb(shell, "05test", bn ? "আর্কাইভ পরীক্ষা করুন" : "Test archive", "t \"%1\"", IconFile("test"));
            Verb(shell, "06conv", bn ? "আর্কাইভ রূপান্তর…" : "Convert archive…", "convert \"%1\"");
        }
        Verb(shell, "10add", bn ? "আর্কাইভে যোগ করুন…" : "Add to archive…", "a --dialog \"%1\"", IconFile("add"));
        Verb(shell, "11zip", bn ? "একই নামে .zip-এ যোগ করুন" : "Add to \"name.zip\"", "a --fmt zip \"%1\"", IconFile("add-zip"));
        Verb(shell, "12sz", bn ? "একই নামে .7z-এ যোগ করুন" : "Add to \"name.7z\"", "a --fmt 7z \"%1\"", IconFile("add-7z"));
    }

    public static void RegisterContextMenu()
    {
        Cascade("*", false);
        Cascade("Directory", false);
        // Archive types: SystemFileAssociations\.ext comes before "*" in Explorer's lookup order, so for an archive this
        // full menu (Open/Extract/Test + Add) replaces the add-only "*" one (same verb name "Sinduk").
        foreach (var ext in ArchiveMenuExtensions) Cascade($@"SystemFileAssociations\{ext}", true);
        WriteLanguage();
        Notify();
    }

    public static void UnregisterContextMenu()
    {
        var cu = Registry.CurrentUser;
        Try(() => cu.DeleteSubKeyTree($@"{Classes}\*\shell\Sinduk", false));
        Try(() => cu.DeleteSubKeyTree($@"{Classes}\Directory\shell\Sinduk", false));
        foreach (var ext in ArchiveMenuExtensions) Try(() => cu.DeleteSubKeyTree($@"{Classes}\SystemFileAssociations\{ext}\shell\Sinduk", false));
        Notify();
    }

    /// <summary>The Windows 11 menu handler (SindukShell.dll) reads the UI language from here.</summary>
    public static void WriteLanguage()
    {
        try { using var k = Registry.CurrentUser.CreateSubKey(@"Software\Sinduk"); k.SetValue("Language", Settings.Current.Language == "bn" ? "bn" : "en"); } catch { }
    }

    /// <summary>Classic verbs everywhere, plus the Windows 11 top-level menu when possible. Returns a one-line status for the UI.</summary>
    public static string RegisterExplorerMenu(bool forceModern = false)
    {
        RegisterContextMenu();
        if (!ModernMenu.IsWindows11 && !forceModern) return "Added to the right-click menu.";
        return ModernMenu.Install(forceModern)
            ? "Added to the Windows 11 right-click menu (and to “Show more options”)."
            : "Added under “Show more options”. Windows 11 top menu: " + ModernMenu.LastError;
    }

    public static void UnregisterExplorerMenu(bool removeCertificate)
    {
        UnregisterContextMenu();
        if (removeCertificate || ModernMenu.IsRegistered()) ModernMenu.Uninstall(removeCertificate);
    }

    public static bool ContextMenuRegistered()
    {
        using var k = Registry.CurrentUser.OpenSubKey($@"{Classes}\*\shell\Sinduk");
        return k != null;
    }

    public static void RegisterAssociations()
    {
        var cu = Registry.CurrentUser;
        using (var p = cu.CreateSubKey($@"{Classes}\{ProgId}"))
        {
            p.SetValue("", "Archive (Sinduk)");
            using (var i = p.CreateSubKey("DefaultIcon")) i.SetValue("", Exe + ",0");
            using (var c = p.CreateSubKey(@"shell\open\command")) c.SetValue("", $"\"{Exe}\" open \"%1\"");
        }
        using (var app = cu.CreateSubKey($@"{Classes}\Applications\Sinduk.exe"))
        {
            app.SetValue("FriendlyAppName", "Sinduk Archiver");
            using (var c = app.CreateSubKey(@"shell\open\command")) c.SetValue("", $"\"{Exe}\" open \"%1\"");
            using var st = app.CreateSubKey("SupportedTypes");
            foreach (var e in AssocExtensions) st.SetValue(e, "");
        }
        foreach (var ext in AssocExtensions)
        {
            using var k = cu.CreateSubKey($@"{Classes}\{ext}\OpenWithProgids");
            k.SetValue(ProgId, Array.Empty<byte>(), RegistryValueKind.None);
            // Become the default only where no other program has claimed the type for this user.
            using var e = cu.CreateSubKey($@"{Classes}\{ext}");
            if (e.GetValue("") is not string cur || string.IsNullOrEmpty(cur) || cur == ProgId) e.SetValue("", ProgId);
        }
        // Registered application capabilities so Sinduk shows in Settings > Default apps
        using (var cap = cu.CreateSubKey(@"Software\Sinduk\Capabilities"))
        {
            cap.SetValue("ApplicationName", "Sinduk Archiver");
            cap.SetValue("ApplicationDescription", "Modern archive manager");
            using var fa = cap.CreateSubKey("FileAssociations");
            foreach (var ext in AssocExtensions) fa.SetValue(ext, ProgId);
        }
        using (var ra = cu.CreateSubKey(@"Software\RegisteredApplications")) ra.SetValue("Sinduk", @"Software\Sinduk\Capabilities");
        Notify();
    }

    public static void UnregisterAssociations()
    {
        var cu = Registry.CurrentUser;
        foreach (var ext in AssocExtensions)
        {
            Try(() => { using var k = cu.OpenSubKey($@"{Classes}\{ext}\OpenWithProgids", true); k?.DeleteValue(ProgId, false); });
            Try(() => { using var e = cu.OpenSubKey($@"{Classes}\{ext}", true); if (e?.GetValue("") as string == ProgId) e.DeleteValue("", false); });
        }
        Try(() => cu.DeleteSubKeyTree($@"{Classes}\{ProgId}", false));
        Try(() => cu.DeleteSubKeyTree($@"{Classes}\Applications\Sinduk.exe", false));
        Try(() => cu.DeleteSubKeyTree(@"Software\Sinduk\Capabilities", false));
        Try(() => { using var ra = cu.OpenSubKey(@"Software\RegisteredApplications", true); ra?.DeleteValue("Sinduk", false); });
        Notify();
    }

    public static bool AssociationsRegistered()
    {
        using var k = Registry.CurrentUser.OpenSubKey($@"{Classes}\{ProgId}");
        return k != null;
    }

    static void Notify() { try { SHChangeNotify(0x08000000, 0, IntPtr.Zero, IntPtr.Zero); } catch { } }
    static void Try(Action a) { try { a(); } catch { } }
}
