// ShellTest.exe — CI check for SindukShell.dll (the Windows 11 context menu handler).
// usage: ShellTest.exe <path\to\SindukShell.dll> <empty work folder>
// Loads the DLL the way COM does (DllGetClassObject), walks the "Sinduk" submenu for a folder and for a .zip,
// checks titles/visibility/icons, and invokes "Add to <name>.zip" and "Extract to <name>\" end to end
// (the DLL starts the installed Sinduk.exe). Also reports whether the packaged COM class activates by CLSID.
#ifndef UNICODE
#define UNICODE
#endif
#include <windows.h>
#include <shlobj.h>
#include <shobjidl.h>
#include <shlwapi.h>
#include <cstdio>
#include <string>
#include <vector>

static const CLSID CLSID_SindukExplorerCommand = { 0x7c3e5a21, 0x9f4b, 0x4d6e, { 0x8b, 0x1a, 0x2e, 0x5d, 0x6f, 0x7a, 0x8b, 0x9c } };
static int g_fail = 0;

static void Out(const std::wstring& s)
{
    int n = WideCharToMultiByte(CP_UTF8, 0, s.c_str(), (int)s.size(), nullptr, 0, nullptr, nullptr);
    std::string u(n, '\0');
    WideCharToMultiByte(CP_UTF8, 0, s.c_str(), (int)s.size(), &u[0], n, nullptr, nullptr);
    fwrite(u.data(), 1, u.size(), stdout);
    fputs("\n", stdout);
    fflush(stdout);
}
static void Check(bool ok, const std::wstring& what) { Out((ok ? L"PASS " : L"FAIL ") + what); if (!ok) g_fail++; }

static IShellItemArray* Items(const std::wstring& path)
{
    IShellItem* it = nullptr;
    if (FAILED(SHCreateItemFromParsingName(path.c_str(), nullptr, IID_PPV_ARGS(&it)))) return nullptr;
    IShellItemArray* arr = nullptr;
    SHCreateShellItemArrayFromShellItem(it, IID_PPV_ARGS(&arr));
    it->Release();
    return arr;
}

struct Entry { std::wstring title, icon; EXPCMDSTATE state; EXPCMDFLAGS flags; IExplorerCommand* cmd; };

static std::vector<Entry> List(IExplorerCommand* root, IShellItemArray* items)
{
    std::vector<Entry> v;
    IEnumExplorerCommand* e = nullptr;
    if (FAILED(root->EnumSubCommands(&e)) || !e) return v;
    IExplorerCommand* c = nullptr;
    ULONG got = 0;
    while (e->Next(1, &c, &got) == S_OK && got == 1)
    {
        Entry x{};
        LPWSTR t = nullptr, i = nullptr;
        if (c->GetTitle(items, &t) == S_OK && t) { x.title = t; CoTaskMemFree(t); }
        if (SUCCEEDED(c->GetIcon(items, &i)) && i) { x.icon = i; CoTaskMemFree(i); }
        c->GetState(items, TRUE, &x.state);
        c->GetFlags(&x.flags);
        x.cmd = c;
        v.push_back(x);
    }
    e->Release();
    return v;
}

static Entry* Find(std::vector<Entry>& v, const std::wstring& prefix)
{
    for (auto& x : v) if (x.title.rfind(prefix, 0) == 0) return &x;
    return nullptr;
}

static void Dump(const std::vector<Entry>& v)
{
    for (auto& x : v)
    {
        if (x.flags & ECF_ISSEPARATOR) { Out(L"   ----------"); continue; }
        std::wstring icon = x.icon;
        bool iconOk = true;
        if (!icon.empty())
        {
            std::wstring file = icon.substr(0, icon.find_last_of(L','));
            iconOk = GetFileAttributesW(file.c_str()) != INVALID_FILE_ATTRIBUTES;
        }
        Out(std::wstring(L"   ") + (x.state == ECS_HIDDEN ? L"[hidden] " : L"[shown]  ") + x.title + L"   icon=" + (icon.empty() ? L"(none)" : icon) + (iconOk ? L"" : L"  <-- MISSING"));
        if (!iconOk) g_fail++;
    }
}

static bool WaitFor(const std::wstring& path, int seconds)
{
    for (int i = 0; i < seconds * 4; i++) { if (GetFileAttributesW(path.c_str()) != INVALID_FILE_ATTRIBUTES) return true; Sleep(250); }
    return false;
}

int wmain(int argc, wchar_t** argv)
{
    if (argc < 3) { Out(L"usage: ShellTest.exe <SindukShell.dll> <workdir>"); return 2; }
    std::wstring dll = argv[1], work = argv[2];
    CoInitializeEx(nullptr, COINIT_APARTMENTTHREADED);

    HMODULE m = LoadLibraryW(dll.c_str());
    Check(m != nullptr, L"LoadLibrary " + dll);
    if (!m) return 1;
    typedef HRESULT(__stdcall * GetCO)(REFCLSID, REFIID, void**);
    auto get = (GetCO)GetProcAddress(m, "DllGetClassObject");
    Check(get != nullptr && GetProcAddress(m, "DllCanUnloadNow") != nullptr, L"exports DllGetClassObject + DllCanUnloadNow");
    if (!get) return 1;
    IClassFactory* f = nullptr;
    HRESULT hr = get(CLSID_SindukExplorerCommand, IID_IClassFactory, (void**)&f);
    Check(SUCCEEDED(hr) && f, L"DllGetClassObject(CLSID_SindukExplorerCommand)");
    if (!f) return 1;
    IExplorerCommand* root = nullptr;
    hr = f->CreateInstance(nullptr, IID_IExplorerCommand, (void**)&root);
    Check(SUCCEEDED(hr) && root, L"IClassFactory::CreateInstance -> IExplorerCommand");
    if (!root) return 1;

    // sample folder
    std::wstring folder = work + L"\\Photos";
    CreateDirectoryW(work.c_str(), nullptr);
    CreateDirectoryW(folder.c_str(), nullptr);
    {
        HANDLE h = CreateFileW((folder + L"\\a.txt").c_str(), GENERIC_WRITE, 0, nullptr, CREATE_ALWAYS, 0, nullptr);
        std::string data;
        for (int i = 0; i < 500; i++) data += "hello sinduk ";
        DWORD w; WriteFile(h, data.data(), (DWORD)data.size(), &w, nullptr); CloseHandle(h);
    }

    IShellItemArray* fItems = Items(folder);
    Check(fItems != nullptr, L"shell item array for folder");
    LPWSTR t = nullptr;
    root->GetTitle(fItems, &t);
    Check(t && wcscmp(t, L"Sinduk") == 0, std::wstring(L"root title = ") + (t ? t : L"(null)"));
    if (t) CoTaskMemFree(t);
    EXPCMDFLAGS fl = 0; root->GetFlags(&fl);
    Check((fl & ECF_HASSUBCOMMANDS) != 0, L"root has subcommands");
    EXPCMDSTATE st = ECS_HIDDEN; root->GetState(fItems, TRUE, &st);
    Check(st == ECS_ENABLED, L"root visible for a folder (Sinduk.exe found next to the DLL)");
    LPWSTR ri = nullptr; root->GetIcon(fItems, &ri);
    Check(ri != nullptr, std::wstring(L"root icon = ") + (ri ? ri : L"(none)"));
    if (ri) CoTaskMemFree(ri);

    Out(L"Menu for a folder:");
    auto fv = List(root, fItems);
    Dump(fv);
    Check(fv.size() == 9, L"9 sub-entries (incl. separator)");
    auto* addZip = Find(fv, L"Add to \"Photos.zip\"");
    Check(addZip && addZip->state == ECS_ENABLED, L"'Add to \"Photos.zip\"' shown for folder");
    auto* add7z = Find(fv, L"Add to \"Photos.7z\"");
    Check(add7z && add7z->state == ECS_ENABLED, L"'Add to \"Photos.7z\"' shown for folder");
    auto* exHere = Find(fv, L"Extract here");
    Check(exHere && exHere->state == ECS_HIDDEN, L"'Extract here' hidden for a folder");

    // invoke Add to Photos.zip
    std::wstring zip = work + L"\\Photos.zip";
    if (addZip)
    {
        hr = addZip->cmd->Invoke(fItems, nullptr);
        Check(SUCCEEDED(hr), L"Invoke 'Add to Photos.zip' (starts Sinduk.exe)");
        bool made = WaitFor(zip, 90);
        Check(made, L"Photos.zip created by Sinduk via the menu command");
        Sleep(3000); // let Sinduk finish writing
    }

    // archive selection
    IShellItemArray* zItems = Items(zip);
    if (zItems)
    {
        Out(L"Menu for Photos.zip:");
        auto zv = List(root, zItems);
        Dump(zv);
        auto* open = Find(zv, L"Open with Sinduk");
        Check(open && open->state == ECS_ENABLED, L"'Open with Sinduk' shown for .zip");
        auto* to = Find(zv, L"Extract to \"Photos\\\"");
        Check(to && to->state == ECS_ENABLED, L"'Extract to \"Photos\\\"' shown for .zip");
        auto* test = Find(zv, L"Test archive");
        Check(test && test->state == ECS_ENABLED, L"'Test archive' shown for .zip");
        auto* ask = Find(zv, L"Extract files");
        Check(ask && ask->state == ECS_ENABLED, L"'Extract files…' shown for .zip");
        // extract into a fresh folder: move the source away first
        MoveFileW(folder.c_str(), (work + L"\\Photos_src").c_str());
        if (to)
        {
            hr = to->cmd->Invoke(zItems, nullptr);
            Check(SUCCEEDED(hr), L"Invoke 'Extract to Photos\\'");
            bool ok = WaitFor(work + L"\\Photos\\Photos\\a.txt", 90) || WaitFor(work + L"\\Photos\\a.txt", 5);
            Check(ok, L"Photos\\…\\a.txt extracted by Sinduk via the menu command");
        }
        for (auto& x : zv) x.cmd->Release();
        zItems->Release();
    }

    // Bangla labels follow HKCU\Software\Sinduk Language
    HKEY k;
    if (RegCreateKeyExW(HKEY_CURRENT_USER, L"Software\\Sinduk", 0, nullptr, 0, KEY_ALL_ACCESS, nullptr, &k, nullptr) == ERROR_SUCCESS)
    {
        wchar_t old[16] = {}; DWORD cb = sizeof(old);
        bool had = RegGetValueW(k, nullptr, L"Language", RRF_RT_REG_SZ, nullptr, old, &cb) == ERROR_SUCCESS;
        RegSetValueExW(k, L"Language", 0, REG_SZ, (const BYTE*)L"bn", 6);
        LPWSTR bt = nullptr;
        root->GetTitle(fItems, &bt);
        Check(bt && wcscmp(bt, L"সিন্দুক") == 0, std::wstring(L"Bangla root title = ") + (bt ? bt : L""));
        if (bt) CoTaskMemFree(bt);
        Out(L"Menu for a folder (Bangla):");
        auto bv = List(root, fItems);
        Dump(bv);
        for (auto& x : bv) x.cmd->Release();
        if (had) RegSetValueExW(k, L"Language", 0, REG_SZ, (const BYTE*)old, (DWORD)((wcslen(old) + 1) * 2));
        else RegDeleteValueW(k, L"Language");
        RegCloseKey(k);
    }

    for (auto& x : fv) x.cmd->Release();
    if (fItems) fItems->Release();
    root->Release();
    f->Release();

    // Packaged COM: is the class reachable by CLSID now that the sparse package is registered? (informational)
    IExplorerCommand* viaCom = nullptr;
    hr = CoCreateInstance(CLSID_SindukExplorerCommand, nullptr, CLSCTX_INPROC_SERVER | CLSCTX_LOCAL_SERVER, IID_IExplorerCommand, (void**)&viaCom);
    wchar_t hx[32]; swprintf(hx, 32, L"0x%08X", (unsigned)hr);
    Out(std::wstring(L"INFO CoCreateInstance(CLSID) via package registration: ") + hx);
    if (viaCom)
    {
        LPWSTR vt = nullptr; viaCom->GetTitle(nullptr, &vt);
        Out(std::wstring(L"INFO   title through COM: ") + (vt ? vt : L"(null)"));
        if (vt) CoTaskMemFree(vt);
        viaCom->Release();
    }

    Out(g_fail == 0 ? L"ALL PASSED" : L"FAILURES: " + std::to_wstring(g_fail));
    CoUninitialize();
    return g_fail == 0 ? 0 : 1;
}
