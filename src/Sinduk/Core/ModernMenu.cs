using System.ComponentModel;
using System.Diagnostics;
using System.Runtime.InteropServices;
using System.Security.Cryptography.X509Certificates;
using System.Security.Principal;
using System.Text;

namespace Sinduk.Core;

/// <summary>
/// Windows 11 top-level File Explorer context menu.
/// Sinduk ships a signed sparse MSIX ("identity package", no files inside) that declares an IExplorerCommand handler
/// (shell\&lt;version&gt;\&lt;arch&gt;\SindukShell.dll). Registering it = trusting its self-signed certificate once
/// (LocalMachine\TrustedPeople, needs one administrator prompt) + Add-AppxPackage -ExternalLocation &lt;Sinduk folder&gt; (per user).
/// Windows 10 keeps the classic registry verbs only (see ShellIntegration).
/// </summary>
public static class ModernMenu
{
    public const string PackageName = "MdSojibHossain.SindukArchiver.ShellMenu";
    public const string Publisher = "CN=Sinduk Archiver - Md Sojib Hossain";

    public static string AppDir => AppContext.BaseDirectory.TrimEnd('\\');
    public static string ShellRoot => Path.Combine(AppDir, "shell");
    public static string ShellDir => Path.Combine(ShellRoot, Updater.CurrentVersionText);
    static string Arch => RuntimeInformation.OSArchitecture == Architecture.Arm64 ? "arm64" : "x64";
    public static string MsixPath => Path.Combine(ShellDir, $"Sinduk-ShellMenu-{Arch}.msix");
    public static string CerPath => Path.Combine(ShellDir, "sinduk-shell.cer");
    public static string LogPath => Path.Combine(Settings.Dir, "shell-menu.log");

    /// <summary>Windows 11 (build 22000+) shows packaged IExplorerCommand handlers in its top-level menu.</summary>
    public static bool IsWindows11 => Environment.OSVersion.Version.Major >= 10 && Environment.OSVersion.Version.Build >= 22000;
    public static bool FilesPresent => File.Exists(MsixPath) && File.Exists(CerPath);
    public static string LastError { get; private set; } = "";

    // ------------------------------------------------------------------ status

    [StructLayout(LayoutKind.Sequential, CharSet = CharSet.Unicode)]
    struct PACKAGE_ID
    {
        public uint reserved;
        public uint processorArchitecture;
        public ulong version;
        public string name;
        public string publisher;
        public string? resourceId;
        public string? publisherId;
    }

    [DllImport("kernel32.dll", CharSet = CharSet.Unicode)]
    static extern int PackageFamilyNameFromId(ref PACKAGE_ID packageId, ref uint packageFamilyNameLength, StringBuilder? packageFamilyName);

    [DllImport("kernel32.dll", CharSet = CharSet.Unicode)]
    static extern int GetPackagesByPackageFamily(string packageFamilyName, ref uint count, IntPtr packageFullNames, ref uint bufferLength, IntPtr buffer);

    public static string FamilyName()
    {
        var id = new PACKAGE_ID { name = PackageName, publisher = Publisher, processorArchitecture = 11 /* neutral */ };
        uint len = 0;
        PackageFamilyNameFromId(ref id, ref len, null);
        var sb = new StringBuilder((int)Math.Max(len, 128));
        len = (uint)sb.Capacity;
        return PackageFamilyNameFromId(ref id, ref len, sb) == 0 ? sb.ToString() : "";
    }

    /// <summary>True when the menu package is registered for the current user.</summary>
    public static bool IsRegistered()
    {
        try
        {
            var fam = FamilyName();
            if (fam.Length == 0) return false;
            uint count = 0, buf = 0;
            int rc = GetPackagesByPackageFamily(fam, ref count, IntPtr.Zero, ref buf, IntPtr.Zero);
            return (rc == 0 || rc == 122 /* ERROR_INSUFFICIENT_BUFFER */) && count > 0;
        }
        catch { return false; }
    }

    static X509Certificate2? ShippedCert()
    {
        try { return File.Exists(CerPath) ? new X509Certificate2(CerPath) : null; } catch { return null; }
    }

    public static bool CertTrusted()
    {
        var c = ShippedCert();
        if (c == null) return false;
        try
        {
            using var store = new X509Store(StoreName.TrustedPeople, StoreLocation.LocalMachine);
            store.Open(OpenFlags.ReadOnly | OpenFlags.OpenExistingOnly);
            return store.Certificates.Find(X509FindType.FindByThumbprint, c.Thumbprint, false).Count > 0;
        }
        catch { return false; }
    }

    static bool IsElevated()
    {
        try { using var id = WindowsIdentity.GetCurrent(); return new WindowsPrincipal(id).IsInRole(WindowsBuiltInRole.Administrator); }
        catch { return false; }
    }

    // ------------------------------------------------------------------ actions

    /// <summary>Trust the menu certificate (LocalMachine\TrustedPeople). Asks for administrator permission once when not elevated.</summary>
    public static bool TrustCertificate()
    {
        var c = ShippedCert();
        if (c == null) { LastError = "The menu certificate (sinduk-shell.cer) is missing."; return false; }
        if (CertTrusted()) return true;
        // .NET store API instead of the Cert: drive (that provider fails to load when PSModulePath comes from PowerShell 7)
        var script = $@"$ErrorActionPreference = 'Stop'
$s = New-Object System.Security.Cryptography.X509Certificates.X509Store('TrustedPeople', 'LocalMachine')
$s.Open('ReadWrite')
foreach ($old in @($s.Certificates)) {{ if ($old.Subject -eq {Q(Publisher)} -and $old.Thumbprint -ne {Q(c.Thumbprint)}) {{ $s.Remove($old) }} }}
$s.Add((New-Object System.Security.Cryptography.X509Certificates.X509Certificate2({Q(CerPath)})))
$s.Close()
'trusted'";
        var rc = PowerShell(script, elevate: true, out var output);
        Log($"trust certificate {c.Thumbprint}: exit {rc} {output}");
        if (rc == 1223) { LastError = "Administrator permission was declined, so Windows 11's top-level menu was not added (the classic menu still works)."; return false; }
        if (!CertTrusted()) { LastError = "Could not trust the menu certificate. " + output.Trim(); return false; }
        return true;
    }

    /// <summary>Register the Windows 11 top-level menu for the current user. Returns false (with LastError) when it could not.</summary>
    public static bool Install(bool force = false)
    {
        LastError = "";
        try
        {
            if (!IsWindows11 && !force) { LastError = "Windows 10: Sinduk uses the classic right-click menu."; Log(LastError); return false; }
            if (!FilesPresent) { LastError = "The Windows 11 menu files are missing from " + ShellDir; Log(LastError); return false; }
            if (!TrustCertificate()) return false;
            CleanOldVersions();
            var add = $@"$ErrorActionPreference = 'Stop'
$p = Get-AppxPackage -Name {Q(PackageName)}
if ($p -and $p.InstallLocation -and ($p.InstallLocation.TrimEnd('\') -ne {Q(AppDir)})) {{ Remove-AppxPackage -Package $p.PackageFullName }}
try {{ Add-AppxPackage -Path {Q(MsixPath)} -ExternalLocation {Q(AppDir)} -ForceUpdateFromAnyVersion }}
catch {{ Add-AppxPackage -Path {Q(MsixPath)} -ExternalLocation {Q(AppDir)} -ForceUpdateFromAnyVersion -ForceApplicationShutdown }}
$p = Get-AppxPackage -Name {Q(PackageName)}
if (-not $p) {{ throw 'package not registered' }}
'registered ' + $p.PackageFullName + ' at ' + $p.InstallLocation";
            var rc = PowerShell(add, elevate: false, out var output);
            Log($"Add-AppxPackage {MsixPath} -ExternalLocation {AppDir}: exit {rc} {output}");
            if (rc != 0 || !IsRegistered()) { LastError = "Windows refused the menu package: " + Short(output); return false; }
            Notify();
            return true;
        }
        catch (Exception ex) { LastError = ex.Message; Log("install failed: " + ex); return false; }
    }

    /// <summary>Remove the Windows 11 menu for this user; optionally also distrust the certificate (full uninstall).</summary>
    public static void Uninstall(bool removeCertificate)
    {
        try
        {
            var rm = $@"Get-AppxPackage -Name {Q(PackageName)} | Remove-AppxPackage -ErrorAction SilentlyContinue
if (Get-AppxPackage -Name {Q(PackageName)}) {{ 'still registered' }} else {{ 'removed' }}";
            var rc = PowerShell(rm, elevate: false, out var output);
            Log($"Remove-AppxPackage: exit {rc} {output}");
            if (removeCertificate)
            {
                bool any;
                try
                {
                    using var store = new X509Store(StoreName.TrustedPeople, StoreLocation.LocalMachine);
                    store.Open(OpenFlags.ReadOnly | OpenFlags.OpenExistingOnly);
                    any = store.Certificates.Find(X509FindType.FindBySubjectDistinguishedName, Publisher, false).Count > 0;
                }
                catch { any = false; }
                if (any)
                {
                    var del = $@"$s = New-Object System.Security.Cryptography.X509Certificates.X509Store('TrustedPeople', 'LocalMachine')
$s.Open('ReadWrite')
foreach ($c in @($s.Certificates)) {{ if ($c.Subject -eq {Q(Publisher)}) {{ $s.Remove($c) }} }}
$s.Close()
'removed'";
                    var rc2 = PowerShell(del, elevate: true, out var o2);
                    Log($"remove certificate: exit {rc2} {o2}");
                }
            }
            MoveLoadedDllsAside(all: true);
            Notify();
        }
        catch (Exception ex) { Log("uninstall failed: " + ex); }
    }

    /// <summary>Delete shell\&lt;old version&gt; folders; a DLL still loaded by Explorer is moved to %TEMP% (allowed while loaded) instead.</summary>
    static void CleanOldVersions()
    {
        try
        {
            if (!Directory.Exists(ShellRoot)) return;
            foreach (var d in Directory.GetDirectories(ShellRoot))
            {
                if (string.Equals(Path.GetFileName(d), Updater.CurrentVersionText, StringComparison.OrdinalIgnoreCase)) continue;
                MoveDllsAside(d);
                try { Directory.Delete(d, true); } catch { }
            }
        }
        catch { }
    }

    static void MoveLoadedDllsAside(bool all)
    {
        try { if (Directory.Exists(ShellRoot)) MoveDllsAside(ShellRoot); } catch { }
    }

    static void MoveDllsAside(string dir)
    {
        foreach (var f in Directory.GetFiles(dir, "SindukShell.dll", SearchOption.AllDirectories))
        {
            try { File.Delete(f); continue; } catch { }
            try
            {
                var trash = Path.Combine(Path.GetTempPath(), "Sinduk", "old-shell");
                Directory.CreateDirectory(trash);
                File.Move(f, Path.Combine(trash, Guid.NewGuid().ToString("N") + ".dll"));
            }
            catch { }
        }
    }

    // ------------------------------------------------------------------ helpers

    static string Q(string s) => "'" + s.Replace("'", "''") + "'";
    static string Short(string s) { s = s.Trim(); return s.Length > 400 ? s[..400] + "…" : s; }

    /// <summary>Runs a Windows PowerShell 5.1 script hidden. elevate = ask for administrator rights (UAC) unless already elevated.
    /// Returns the exit code (1223 when the UAC prompt was declined).</summary>
    static int PowerShell(string script, bool elevate, out string output)
    {
        var outFile = Path.Combine(Path.GetTempPath(), "sinduk-ps-" + Guid.NewGuid().ToString("N") + ".txt");
        // Windows PowerShell 5.1 with its own module path (a PowerShell 7 PSModulePath inherited from the parent breaks Appx/Security modules)
        var wrapped = $@"$ProgressPreference = 'SilentlyContinue'
$env:PSModulePath = [Environment]::GetFolderPath('MyDocuments') + '\WindowsPowerShell\Modules;' + $env:ProgramFiles + '\WindowsPowerShell\Modules;' + $env:SystemRoot + '\System32\WindowsPowerShell\v1.0\Modules'
Import-Module Appx -ErrorAction SilentlyContinue
try {{ & {{ {script} }} *>&1 | Out-File -FilePath {Q(outFile)} -Encoding utf8; exit 0 }}
catch {{ ($_ | Out-String) | Out-File -FilePath {Q(outFile)} -Encoding utf8 -Append; exit 1 }}";
        var enc = Convert.ToBase64String(Encoding.Unicode.GetBytes(wrapped));
        var exe = Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.Windows), @"System32\WindowsPowerShell\v1.0\powershell.exe");
        if (!File.Exists(exe)) exe = "powershell.exe";
        var psi = new ProcessStartInfo(exe, $"-NoProfile -NonInteractive -ExecutionPolicy Bypass -WindowStyle Hidden -EncodedCommand {enc}")
        {
            CreateNoWindow = true,
            WindowStyle = ProcessWindowStyle.Hidden,
            UseShellExecute = false,
        };
        if (elevate && !IsElevated()) { psi.UseShellExecute = true; psi.Verb = "runas"; } // (environment cannot be set with ShellExecute)
        else psi.Environment.Remove("PSModulePath");
        try
        {
            using var p = Process.Start(psi)!;
            if (!p.WaitForExit(180_000)) { try { p.Kill(); } catch { } output = "timed out"; return -1; }
            output = File.Exists(outFile) ? File.ReadAllText(outFile) : "";
            return p.ExitCode;
        }
        catch (Win32Exception ex) when (ex.NativeErrorCode == 1223) { output = "UAC declined"; return 1223; }
        catch (Exception ex) { output = ex.Message; return -1; }
        finally { try { File.Delete(outFile); } catch { } }
    }

    public static void Log(string line)
    {
        try
        {
            Directory.CreateDirectory(Settings.Dir);
            File.AppendAllText(LogPath, $"[{DateTime.Now:yyyy-MM-dd HH:mm:ss}] {line.Trim()}\r\n");
        }
        catch { }
    }

    [DllImport("shell32.dll")] static extern void SHChangeNotify(int wEventId, uint uFlags, IntPtr dwItem1, IntPtr dwItem2);
    static void Notify() { try { SHChangeNotify(0x08000000, 0, IntPtr.Zero, IntPtr.Zero); } catch { } }
}
