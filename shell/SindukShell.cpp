// SindukShell.dll — Windows 11 top-level ("modern") File Explorer context menu for Sinduk Archiver.
// Implements IExplorerCommand (a "Sinduk" submenu) and is registered through a sparse MSIX identity package
// (desktop4:FileExplorerContextMenus + com:SurrogateServer, see AppxManifest.xml). Plain C++/Win32, no WRL/ATL.
//
// Layout on disk (installer / portable folder):
//   <app>\Sinduk.exe
//   <app>\shell\<version>\<arch>\SindukShell.dll   (this file; arch = x64 | arm64)
//   <app>\shell\<version>\icons\*.ico
// The DLL finds Sinduk.exe by walking up from its own folder, and starts it with the same command line the classic
// registry verbs use (open / x --here / x --folder / x --ask / t / a --dialog / a --fmt zip|7z).
// The menu language follows HKCU\Software\Sinduk "Language" (en | bn), written by Sinduk when the language changes.

#ifndef UNICODE
#define UNICODE
#endif
#define WIN32_LEAN_AND_MEAN
#include <windows.h>
#include <shlobj.h>
#include <shobjidl.h>
#include <shlwapi.h>
#include <initializer_list>
#include <new>
#include <string>
#include <vector>

// {7C3E5A21-9F4B-4D6E-8B1A-2E5D6F7A8B9C}
extern "C" const CLSID CLSID_SindukExplorerCommand = { 0x7c3e5a21, 0x9f4b, 0x4d6e, { 0x8b, 0x1a, 0x2e, 0x5d, 0x6f, 0x7a, 0x8b, 0x9c } };

static HMODULE g_module = nullptr;
static LONG g_objects = 0;
static LONG g_locks = 0;

// ------------------------------------------------------------------------------------------------ helpers

static std::wstring ModuleDir()
{
    wchar_t buf[MAX_PATH * 2] = {};
    GetModuleFileNameW(g_module, buf, ARRAYSIZE(buf));
    std::wstring p(buf);
    auto s = p.find_last_of(L"\\/");
    return s == std::wstring::npos ? std::wstring() : p.substr(0, s);
}

static bool FileExists(const std::wstring& p)
{
    DWORD a = GetFileAttributesW(p.c_str());
    return a != INVALID_FILE_ATTRIBUTES && !(a & FILE_ATTRIBUTE_DIRECTORY);
}

static std::wstring ExePath()
{
    std::wstring d = ModuleDir();
    for (int i = 0; i < 5 && !d.empty(); i++)
    {
        std::wstring c = d + L"\\Sinduk.exe";
        if (FileExists(c)) return c;
        auto s = d.find_last_of(L'\\');
        if (s == std::wstring::npos) break;
        d = d.substr(0, s);
    }
    return std::wstring();
}

static std::wstring IconPath(const wchar_t* name)
{
    // icons live next to the arch folder: shell\<ver>\icons
    std::wstring d = ModuleDir();
    auto s = d.find_last_of(L'\\');
    std::wstring up = s == std::wstring::npos ? d : d.substr(0, s);
    std::wstring a = up + L"\\icons\\" + name + L".ico";
    if (FileExists(a)) return a;
    std::wstring b = d + L"\\icons\\" + name + L".ico";
    if (FileExists(b)) return b;
    return std::wstring();
}

static bool Bangla()
{
    wchar_t v[16] = {};
    DWORD cb = sizeof(v);
    if (RegGetValueW(HKEY_CURRENT_USER, L"Software\\Sinduk", L"Language", RRF_RT_REG_SZ, nullptr, v, &cb) == ERROR_SUCCESS)
        return _wcsicmp(v, L"bn") == 0;
    return false;
}

static const wchar_t* const kArchiveExt[] = {
    L".7z", L".zip", L".rar", L".tar", L".gz", L".tgz", L".bz2", L".tbz2", L".tbz", L".xz", L".txz", L".lzma", L".z", L".taz", L".iso",
    L".img", L".cab", L".wim", L".swm", L".esd", L".lzh", L".lha", L".arj", L".cpio", L".rpm", L".deb", L".dmg", L".hfs", L".vhd",
    L".vhdx", L".vmdk", L".msi", L".chm", L".xar", L".pkg", L".squashfs", L".udf", L".jar", L".apk", L".xpi", L".epub", L".zipx",
    L".001", L".zst", L".tzst", L".lz", L".lz4", L".sfx", L".r00", L".cbz", L".cbr", L".cb7", L".appx", L".msix", L".nupkg", L".whl",
};

static bool IsArchivePath(const std::wstring& path)
{
    const wchar_t* ext = PathFindExtensionW(path.c_str());
    if (!ext || !*ext) return false;
    for (auto e : kArchiveExt) if (_wcsicmp(ext, e) == 0) return true;
    // split volumes: name.7z.002, name.r01, name.part2.rar
    if (wcslen(ext) == 4 && iswdigit(ext[1]) && iswdigit(ext[2]) && iswdigit(ext[3])) return true;
    if (wcslen(ext) == 4 && (ext[1] == L'r' || ext[1] == L'R') && iswdigit(ext[2]) && iswdigit(ext[3])) return true;
    return false;
}

static std::wstring FileName(const std::wstring& p)
{
    std::wstring t = p;
    while (t.size() > 3 && (t.back() == L'\\' || t.back() == L'/')) t.pop_back();
    auto s = t.find_last_of(L"\\/");
    return s == std::wstring::npos ? t : t.substr(s + 1);
}

static std::wstring ParentDir(const std::wstring& p)
{
    std::wstring t = p;
    while (t.size() > 3 && (t.back() == L'\\' || t.back() == L'/')) t.pop_back();
    auto s = t.find_last_of(L"\\/");
    return s == std::wstring::npos ? std::wstring() : t.substr(0, s);
}

static bool EndsWithI(const std::wstring& s, const wchar_t* suf)
{
    size_t n = wcslen(suf);
    return s.size() >= n && _wcsicmp(s.c_str() + s.size() - n, suf) == 0;
}

// Same rule as SevenZip.BaseName in the app: name.part1.rar / name.7z.001 / name.tar.gz -> name
static std::wstring ArchiveBaseName(const std::wstring& path)
{
    std::wstring n = FileName(path);
    // strip volume suffixes
    const wchar_t* ext = PathFindExtensionW(n.c_str());
    if (ext && wcslen(ext) == 4 && iswdigit(ext[1]) && iswdigit(ext[2]) && iswdigit(ext[3]))
    {
        n = n.substr(0, n.size() - 4);
    }
    else if (EndsWithI(n, L".rar"))
    {
        std::wstring s = n.substr(0, n.size() - 4);
        auto d = s.find_last_of(L'.');
        if (d != std::wstring::npos && _wcsnicmp(s.c_str() + d, L".part", 5) == 0)
        {
            bool digits = s.size() > d + 5;
            for (size_t i = d + 5; i < s.size(); i++) if (!iswdigit(s[i])) digits = false;
            if (digits) n = s.substr(0, d) + L".rar";
        }
    }
    for (auto t : { L".tar.gz", L".tar.bz2", L".tar.xz", L".tar.zst", L".tar.lz" })
        if (EndsWithI(n, t)) { n = n.substr(0, n.size() - wcslen(t)); return n.empty() ? L"archive" : n; }
    const wchar_t* e = PathFindExtensionW(n.c_str());
    size_t el = e ? wcslen(e) : 0;
    if (el > 0 && el <= 6) n = n.substr(0, n.size() - el);
    return n.empty() ? std::wstring(L"archive") : n;
}

struct Selection
{
    std::vector<std::wstring> paths;
    bool allFiles = true;    // every item is a file system file (not a folder)
    bool allArchives = true; // every item is a file with an archive extension
};

static Selection Read(IShellItemArray* items)
{
    Selection s;
    if (!items) { s.allFiles = s.allArchives = false; return s; }
    DWORD count = 0;
    if (FAILED(items->GetCount(&count)) || count == 0) { s.allFiles = s.allArchives = false; return s; }
    for (DWORD i = 0; i < count; i++)
    {
        IShellItem* it = nullptr;
        if (FAILED(items->GetItemAt(i, &it)) || !it) continue;
        PWSTR p = nullptr;
        if (SUCCEEDED(it->GetDisplayName(SIGDN_FILESYSPATH, &p)) && p)
        {
            std::wstring path(p);
            CoTaskMemFree(p);
            DWORD a = GetFileAttributesW(path.c_str());
            bool dir = a != INVALID_FILE_ATTRIBUTES && (a & FILE_ATTRIBUTE_DIRECTORY);
            if (dir) { s.allFiles = false; s.allArchives = false; }
            else if (!IsArchivePath(path)) s.allArchives = false;
            s.paths.push_back(path);
        }
        it->Release();
    }
    if (s.paths.empty()) { s.allFiles = s.allArchives = false; }
    return s;
}

// Name used for "Add to <name>.zip": one item -> its name (files without extension); several -> parent folder name.
static std::wstring AddName(const Selection& s)
{
    if (s.paths.empty()) return L"archive";
    if (s.paths.size() == 1)
    {
        const std::wstring& p = s.paths[0];
        DWORD a = GetFileAttributesW(p.c_str());
        std::wstring n = FileName(p);
        if (a != INVALID_FILE_ATTRIBUTES && (a & FILE_ATTRIBUTE_DIRECTORY)) return n.empty() ? L"archive" : n;
        const wchar_t* e = PathFindExtensionW(n.c_str());
        if (e && *e && e != n.c_str()) n = n.substr(0, n.size() - wcslen(e));
        return n.empty() ? std::wstring(L"archive") : n;
    }
    std::wstring parent = FileName(ParentDir(s.paths[0]));
    if (parent.empty() || parent.back() == L':') return L"archive";
    return parent;
}

static std::wstring Quote(const std::wstring& a)
{
    // CommandLineToArgvW-compatible quoting
    std::wstring r = L"\"";
    size_t bs = 0;
    for (wchar_t c : a)
    {
        if (c == L'\\') { bs++; continue; }
        if (c == L'"') { r.append(bs * 2 + 1, L'\\'); r += L'"'; bs = 0; continue; }
        r.append(bs, L'\\'); bs = 0; r += c;
    }
    r.append(bs * 2, L'\\');
    r += L'"';
    return r;
}

static HRESULT Launch(const std::wstring& args, const std::vector<std::wstring>& paths)
{
    std::wstring exe = ExePath();
    if (exe.empty()) return HRESULT_FROM_WIN32(ERROR_FILE_NOT_FOUND);
    std::wstring cmd = Quote(exe) + L" " + args;
    size_t total = cmd.size();
    for (auto& p : paths) total += p.size() + 3;
    if (total < 30000)
    {
        for (auto& p : paths) { cmd += L" "; cmd += Quote(p); }
    }
    else
    {
        // very large selections: hand the list over in a UTF-8 text file (Sinduk reads and deletes it)
        wchar_t tmp[MAX_PATH] = {}, file[MAX_PATH] = {};
        GetTempPathW(MAX_PATH, tmp);
        GetTempFileNameW(tmp, L"snd", 0, file);
        HANDLE h = CreateFileW(file, GENERIC_WRITE, 0, nullptr, CREATE_ALWAYS, FILE_ATTRIBUTE_TEMPORARY, nullptr);
        if (h == INVALID_HANDLE_VALUE) return HRESULT_FROM_WIN32(GetLastError());
        for (auto& p : paths)
        {
            std::wstring line = p + L"\n";
            int n = WideCharToMultiByte(CP_UTF8, 0, line.c_str(), (int)line.size(), nullptr, 0, nullptr, nullptr);
            std::string u(n, '\0');
            WideCharToMultiByte(CP_UTF8, 0, line.c_str(), (int)line.size(), &u[0], n, nullptr, nullptr);
            DWORD w = 0;
            WriteFile(h, u.data(), (DWORD)u.size(), &w, nullptr);
        }
        CloseHandle(h);
        cmd += L" --list " + Quote(file);
    }
    std::wstring cwd = paths.empty() ? std::wstring() : ParentDir(paths[0]);
    STARTUPINFOW si = { sizeof(si) };
    PROCESS_INFORMATION pi = {};
    std::vector<wchar_t> buf(cmd.begin(), cmd.end());
    buf.push_back(0);
    if (!CreateProcessW(exe.c_str(), buf.data(), nullptr, nullptr, FALSE, CREATE_UNICODE_ENVIRONMENT, nullptr,
                        cwd.empty() ? nullptr : cwd.c_str(), &si, &pi))
        return HRESULT_FROM_WIN32(GetLastError());
    AllowSetForegroundWindow(pi.dwProcessId);
    CloseHandle(pi.hThread);
    CloseHandle(pi.hProcess);
    return S_OK;
}

// ------------------------------------------------------------------------------------------------ commands

enum class Cmd { Root, Open, ExtractHere, ExtractTo, ExtractAsk, Test, Separator, Add, AddZip, Add7z };

struct CmdInfo { Cmd id; const wchar_t* icon; bool archiveOnly; GUID guid; };

static const CmdInfo kCmds[] = {
    { Cmd::Open,        L"",              true,  { 0x7c3e5a21, 0x9f4b, 0x4d6e, { 0x8b, 0x1a, 0x2e, 0x5d, 0x6f, 0x7a, 0x8b, 0x01 } } },
    { Cmd::ExtractHere, L"extract-here",  true,  { 0x7c3e5a21, 0x9f4b, 0x4d6e, { 0x8b, 0x1a, 0x2e, 0x5d, 0x6f, 0x7a, 0x8b, 0x02 } } },
    { Cmd::ExtractTo,   L"extract-to",    true,  { 0x7c3e5a21, 0x9f4b, 0x4d6e, { 0x8b, 0x1a, 0x2e, 0x5d, 0x6f, 0x7a, 0x8b, 0x03 } } },
    { Cmd::ExtractAsk,  L"extract-files", true,  { 0x7c3e5a21, 0x9f4b, 0x4d6e, { 0x8b, 0x1a, 0x2e, 0x5d, 0x6f, 0x7a, 0x8b, 0x04 } } },
    { Cmd::Test,        L"test",          true,  { 0x7c3e5a21, 0x9f4b, 0x4d6e, { 0x8b, 0x1a, 0x2e, 0x5d, 0x6f, 0x7a, 0x8b, 0x05 } } },
    { Cmd::Separator,   L"",              true,  { 0x7c3e5a21, 0x9f4b, 0x4d6e, { 0x8b, 0x1a, 0x2e, 0x5d, 0x6f, 0x7a, 0x8b, 0x06 } } },
    { Cmd::Add,         L"add",           false, { 0x7c3e5a21, 0x9f4b, 0x4d6e, { 0x8b, 0x1a, 0x2e, 0x5d, 0x6f, 0x7a, 0x8b, 0x07 } } },
    { Cmd::AddZip,      L"add-zip",       false, { 0x7c3e5a21, 0x9f4b, 0x4d6e, { 0x8b, 0x1a, 0x2e, 0x5d, 0x6f, 0x7a, 0x8b, 0x08 } } },
    { Cmd::Add7z,       L"add-7z",        false, { 0x7c3e5a21, 0x9f4b, 0x4d6e, { 0x8b, 0x1a, 0x2e, 0x5d, 0x6f, 0x7a, 0x8b, 0x09 } } },
};

static std::wstring Title(Cmd id, IShellItemArray* items)
{
    bool bn = Bangla();
    switch (id)
    {
    case Cmd::Root: return bn ? L"সিন্দুক" : L"Sinduk";
    case Cmd::Open: return bn ? L"সিন্দুক দিয়ে খুলুন" : L"Open with Sinduk";
    case Cmd::ExtractHere: return bn ? L"এখানে এক্সট্র্যাক্ট করুন" : L"Extract here";
    case Cmd::ExtractTo:
    {
        Selection s = Read(items);
        std::wstring name = s.paths.size() == 1 ? ArchiveBaseName(s.paths[0]) : std::wstring(L"*");
        return bn ? (L"\"" + name + L"\\\" ফোল্ডারে এক্সট্র্যাক্ট করুন") : (L"Extract to \"" + name + L"\\\"");
    }
    case Cmd::ExtractAsk: return bn ? L"ফাইল এক্সট্র্যাক্ট করুন…" : L"Extract files…";
    case Cmd::Test: return bn ? L"আর্কাইভ পরীক্ষা করুন" : L"Test archive";
    case Cmd::Add: return bn ? L"আর্কাইভে যোগ করুন…" : L"Add to archive…";
    case Cmd::AddZip:
    case Cmd::Add7z:
    {
        Selection s = Read(items);
        std::wstring n = AddName(s) + (id == Cmd::AddZip ? L".zip" : L".7z");
        return bn ? (L"\"" + n + L"\"-এ যোগ করুন") : (L"Add to \"" + n + L"\"");
    }
    default: return L"";
    }
}

static std::wstring Args(Cmd id)
{
    switch (id)
    {
    case Cmd::Open: return L"open";
    case Cmd::ExtractHere: return L"x --here";
    case Cmd::ExtractTo: return L"x --folder";
    case Cmd::ExtractAsk: return L"x --ask";
    case Cmd::Test: return L"t";
    case Cmd::Add: return L"a --dialog";
    case Cmd::AddZip: return L"a --fmt zip";
    case Cmd::Add7z: return L"a --fmt 7z";
    default: return L"";
    }
}

static HRESULT DupString(const std::wstring& s, LPWSTR* out)
{
    if (!out) return E_POINTER;
    return SHStrDupW(s.c_str(), out);
}

class SubCommand;
class CommandEnum;

class ExplorerCommandBase : public IExplorerCommand
{
protected:
    LONG _ref = 1;
public:
    ExplorerCommandBase() { InterlockedIncrement(&g_objects); }
    virtual ~ExplorerCommandBase() { InterlockedDecrement(&g_objects); }
    IFACEMETHODIMP QueryInterface(REFIID riid, void** ppv) override
    {
        if (!ppv) return E_POINTER;
        if (riid == IID_IUnknown || riid == IID_IExplorerCommand) { *ppv = static_cast<IExplorerCommand*>(this); AddRef(); return S_OK; }
        *ppv = nullptr;
        return E_NOINTERFACE;
    }
    IFACEMETHODIMP_(ULONG) AddRef() override { return InterlockedIncrement(&_ref); }
    IFACEMETHODIMP_(ULONG) Release() override { LONG r = InterlockedDecrement(&_ref); if (r == 0) delete this; return r; }
    IFACEMETHODIMP GetToolTip(IShellItemArray*, LPWSTR* tip) override { if (tip) *tip = nullptr; return E_NOTIMPL; }
};

class SubCommand final : public ExplorerCommandBase
{
    CmdInfo _info;
public:
    explicit SubCommand(const CmdInfo& i) : _info(i) {}
    IFACEMETHODIMP GetTitle(IShellItemArray* items, LPWSTR* name) override
    {
        if (_info.id == Cmd::Separator) { if (name) *name = nullptr; return S_FALSE; }
        return DupString(Title(_info.id, items), name);
    }
    IFACEMETHODIMP GetIcon(IShellItemArray*, LPWSTR* icon) override
    {
        if (!icon) return E_POINTER;
        *icon = nullptr;
        std::wstring p;
        if (_info.id == Cmd::Open) { std::wstring exe = ExePath(); if (!exe.empty()) p = exe + L",0"; }
        else if (_info.icon && *_info.icon) { p = IconPath(_info.icon); if (!p.empty()) p += L",0"; }
        if (p.empty()) return E_NOTIMPL;
        return DupString(p, icon);
    }
    IFACEMETHODIMP GetCanonicalName(GUID* g) override { if (!g) return E_POINTER; *g = _info.guid; return S_OK; }
    IFACEMETHODIMP GetState(IShellItemArray* items, BOOL, EXPCMDSTATE* state) override
    {
        if (!state) return E_POINTER;
        if (_info.archiveOnly)
        {
            Selection s = Read(items);
            *state = s.allArchives ? ECS_ENABLED : ECS_HIDDEN;
            // "Open with Sinduk" opens one archive at a time
            if (_info.id == Cmd::Open && s.paths.size() != 1) *state = ECS_HIDDEN;
        }
        else *state = ECS_ENABLED;
        return S_OK;
    }
    IFACEMETHODIMP Invoke(IShellItemArray* items, IBindCtx*) override
    {
        Selection s = Read(items);
        if (s.paths.empty()) return E_INVALIDARG;
        return Launch(Args(_info.id), s.paths);
    }
    IFACEMETHODIMP GetFlags(EXPCMDFLAGS* flags) override
    {
        if (!flags) return E_POINTER;
        *flags = _info.id == Cmd::Separator ? ECF_ISSEPARATOR : ECF_DEFAULT;
        return S_OK;
    }
    IFACEMETHODIMP EnumSubCommands(IEnumExplorerCommand** e) override { if (e) *e = nullptr; return E_NOTIMPL; }
};

class CommandEnum final : public IEnumExplorerCommand
{
    LONG _ref = 1;
    ULONG _pos = 0;
public:
    CommandEnum() { InterlockedIncrement(&g_objects); }
    ~CommandEnum() { InterlockedDecrement(&g_objects); }
    IFACEMETHODIMP QueryInterface(REFIID riid, void** ppv) override
    {
        if (!ppv) return E_POINTER;
        if (riid == IID_IUnknown || riid == IID_IEnumExplorerCommand) { *ppv = static_cast<IEnumExplorerCommand*>(this); AddRef(); return S_OK; }
        *ppv = nullptr;
        return E_NOINTERFACE;
    }
    IFACEMETHODIMP_(ULONG) AddRef() override { return InterlockedIncrement(&_ref); }
    IFACEMETHODIMP_(ULONG) Release() override { LONG r = InterlockedDecrement(&_ref); if (r == 0) delete this; return r; }
    IFACEMETHODIMP Next(ULONG celt, IExplorerCommand** out, ULONG* fetched) override
    {
        if (!out) return E_POINTER;
        ULONG n = 0;
        while (n < celt && _pos < ARRAYSIZE(kCmds))
        {
            auto* c = new (std::nothrow) SubCommand(kCmds[_pos]);
            if (!c) break;
            out[n++] = c;
            _pos++;
        }
        if (fetched) *fetched = n;
        return n == celt ? S_OK : S_FALSE;
    }
    IFACEMETHODIMP Skip(ULONG celt) override { _pos = (_pos + celt > (ULONG)ARRAYSIZE(kCmds)) ? (ULONG)ARRAYSIZE(kCmds) : _pos + celt; return _pos < ARRAYSIZE(kCmds) ? S_OK : S_FALSE; }
    IFACEMETHODIMP Reset() override { _pos = 0; return S_OK; }
    IFACEMETHODIMP Clone(IEnumExplorerCommand** e) override
    {
        if (!e) return E_POINTER;
        auto* c = new (std::nothrow) CommandEnum();
        if (!c) return E_OUTOFMEMORY;
        c->_pos = _pos;
        *e = c;
        return S_OK;
    }
};

class RootCommand final : public ExplorerCommandBase
{
public:
    IFACEMETHODIMP GetTitle(IShellItemArray* items, LPWSTR* name) override { return DupString(Title(Cmd::Root, items), name); }
    IFACEMETHODIMP GetIcon(IShellItemArray*, LPWSTR* icon) override
    {
        if (!icon) return E_POINTER;
        *icon = nullptr;
        std::wstring exe = ExePath();
        if (exe.empty()) return E_NOTIMPL;
        return DupString(exe + L",0", icon);
    }
    IFACEMETHODIMP GetCanonicalName(GUID* g) override { if (!g) return E_POINTER; *g = CLSID_SindukExplorerCommand; return S_OK; }
    IFACEMETHODIMP GetState(IShellItemArray* items, BOOL, EXPCMDSTATE* state) override
    {
        if (!state) return E_POINTER;
        if (ExePath().empty()) { *state = ECS_HIDDEN; return S_OK; } // app folder moved or deleted
        Selection s = Read(items);
        *state = s.paths.empty() ? ECS_HIDDEN : ECS_ENABLED;
        return S_OK;
    }
    IFACEMETHODIMP Invoke(IShellItemArray*, IBindCtx*) override { return E_NOTIMPL; }
    IFACEMETHODIMP GetFlags(EXPCMDFLAGS* flags) override { if (!flags) return E_POINTER; *flags = ECF_HASSUBCOMMANDS; return S_OK; }
    IFACEMETHODIMP EnumSubCommands(IEnumExplorerCommand** e) override
    {
        if (!e) return E_POINTER;
        *e = new (std::nothrow) CommandEnum();
        return *e ? S_OK : E_OUTOFMEMORY;
    }
};

// ------------------------------------------------------------------------------------------------ class factory

class Factory final : public IClassFactory
{
    LONG _ref = 1;
public:
    IFACEMETHODIMP QueryInterface(REFIID riid, void** ppv) override
    {
        if (!ppv) return E_POINTER;
        if (riid == IID_IUnknown || riid == IID_IClassFactory) { *ppv = static_cast<IClassFactory*>(this); AddRef(); return S_OK; }
        *ppv = nullptr;
        return E_NOINTERFACE;
    }
    IFACEMETHODIMP_(ULONG) AddRef() override { return InterlockedIncrement(&_ref); }
    IFACEMETHODIMP_(ULONG) Release() override { LONG r = InterlockedDecrement(&_ref); if (r == 0) delete this; return r; }
    IFACEMETHODIMP CreateInstance(IUnknown* outer, REFIID riid, void** ppv) override
    {
        if (!ppv) return E_POINTER;
        *ppv = nullptr;
        if (outer) return CLASS_E_NOAGGREGATION;
        auto* c = new (std::nothrow) RootCommand();
        if (!c) return E_OUTOFMEMORY;
        HRESULT hr = c->QueryInterface(riid, ppv);
        c->Release();
        return hr;
    }
    IFACEMETHODIMP LockServer(BOOL lock) override { if (lock) InterlockedIncrement(&g_locks); else InterlockedDecrement(&g_locks); return S_OK; }
};

extern "C" BOOL WINAPI DllMain(HINSTANCE inst, DWORD reason, LPVOID)
{
    if (reason == DLL_PROCESS_ATTACH) { g_module = inst; DisableThreadLibraryCalls(inst); }
    return TRUE;
}

extern "C" HRESULT __stdcall DllGetClassObject(REFCLSID clsid, REFIID riid, void** ppv)
{
    if (!ppv) return E_POINTER;
    *ppv = nullptr;
    if (clsid != CLSID_SindukExplorerCommand) return CLASS_E_CLASSNOTAVAILABLE;
    auto* f = new (std::nothrow) Factory();
    if (!f) return E_OUTOFMEMORY;
    HRESULT hr = f->QueryInterface(riid, ppv);
    f->Release();
    return hr;
}

extern "C" HRESULT __stdcall DllCanUnloadNow()
{
    return (g_objects == 0 && g_locks == 0) ? S_OK : S_FALSE;
}
