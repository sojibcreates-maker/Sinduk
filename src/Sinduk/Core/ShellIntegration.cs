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

    static string Exe => Environment.ProcessPath ?? Path.Combine(AppContext.BaseDirectory, "Sinduk.exe");

    [DllImport("shell32.dll")] static extern void SHChangeNotify(int wEventId, uint uFlags, IntPtr dwItem1, IntPtr dwItem2);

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
        root.SetValue("MUIVerb", forArchive ? "Sinduk" : "Sinduk");
        root.SetValue("Icon", Exe + ",0");
        root.SetValue("SubCommands", "");
        using var shell = root.CreateSubKey("shell");
        if (forArchive)
        {
            Verb(shell, "01open", "Open with Sinduk", "open \"%1\"", Exe + ",0");
            Verb(shell, "02here", "Extract here", "x --here \"%1\"");
            Verb(shell, "03to", "Extract to folder (name\\)", "x --folder \"%1\"");
            Verb(shell, "04ask", "Extract files…", "x --ask \"%1\"");
            Verb(shell, "05test", "Test archive", "t \"%1\"");
            Verb(shell, "06conv", "Convert archive…", "convert \"%1\"");
        }
        Verb(shell, "10add", "Add to archive…", "a --dialog \"%1\"");
        Verb(shell, "11zip", "Add to .zip (same name)", "a --fmt zip \"%1\"");
        Verb(shell, "12sz", "Add to .7z (same name)", "a --fmt 7z \"%1\"");
    }

    public static void RegisterContextMenu()
    {
        Cascade("*", false);
        Cascade("Directory", false);
        foreach (var ext in AssocExtensions) Cascade($@"SystemFileAssociations\{ext}", true);
        // Archives also get the generic "*" menu; hide its add-only copy for archive types by giving archives priority labels.
        Notify();
    }

    public static void UnregisterContextMenu()
    {
        var cu = Registry.CurrentUser;
        Try(() => cu.DeleteSubKeyTree($@"{Classes}\*\shell\Sinduk", false));
        Try(() => cu.DeleteSubKeyTree($@"{Classes}\Directory\shell\Sinduk", false));
        foreach (var ext in AssocExtensions) Try(() => cu.DeleteSubKeyTree($@"{Classes}\SystemFileAssociations\{ext}\shell\Sinduk", false));
        Notify();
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
