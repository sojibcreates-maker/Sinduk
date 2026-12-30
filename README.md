<p align="center"><img src="src/Sinduk/Assets/sinduk.png" width="112" alt="Sinduk icon"></p>

<h1 align="center">Sinduk Archiver · সিন্দুক</h1>

<p align="center">
A modern, fast and free archive manager for Windows 11 — a cleaner alternative to WinRAR, powered by the 7-Zip engine.<br>
<a href="https://github.com/sojibcreates-maker/Sinduk/releases/latest"><b>⬇ Download the latest release</b></a>
</p>

<p align="center">
<img src="docs/screenshots/home.png" width="49%" alt="Home"> <img src="docs/screenshots/browse.png" width="49%" alt="Browse an archive">
<img src="docs/screenshots/create.png" width="49%" alt="Create archive"> <img src="docs/screenshots/dark.png" width="49%" alt="Dark theme">
</p>


## 📱 Sinduk for Android

The same archiver for phones (Android 7.0+), in the same light/dark design — now a full file manager too: open RAR/RAR5, ZIP, 7z, TAR, ISO, DMG, VHD, CAB, DEB, RPM, ZST and 40+ formats, create 7z, ZIP, TAR, TAR.GZ, TAR.XZ, TAR.BZ2, TAR.ZST, TAR.LZ4, ZST and LZ4, and change files inside 7z / ZIP / TAR archives.

**[⬇ Download Sinduk-Android-v1.1.apk](https://github.com/sojibcreates-maker/Sinduk/releases/download/android-v1.1/Sinduk-Android-v1.1.apk)** · [release notes](https://github.com/sojibcreates-maker/Sinduk/releases/tag/android-v1.1) · 1.0 users get it from Settings › Check for updates

<p align="center">
<img src="docs/screenshots/android/home.png" width="24%" alt="Android home"> <img src="docs/screenshots/android/archive.png" width="24%" alt="Archive browser">
<img src="docs/screenshots/android/create.png" width="24%" alt="New archive"> <img src="docs/screenshots/android/dark.png" width="24%" alt="Dark theme">
</p>
<p align="center">
<img src="docs/screenshots/android/files.png" width="24%" alt="File manager"> <img src="docs/screenshots/android/edit-archive.png" width="24%" alt="Edit inside an archive">
<img src="docs/screenshots/android/search.png" width="24%" alt="Storage search"> <img src="docs/screenshots/android/bangla.png" width="24%" alt="Bangla">
</p>

- **Open & browse:** sizes, packed size and ratio per file, search (also `*.pdf` wildcards), sort, multi-select, share, extract selected or all; archive info sheet.
- **Edit inside archives (1.1):** add files or folders, delete, rename, new folder in 7z, ZIP and the TAR family — password, hidden names and ZIP comment are kept. **Open with another app** and Sinduk offers to put the changed file back.
- **Extract:** to Download › Sinduk or any folder, optional own folder, overwrite / skip / keep both, optional delete-archive-after; passwords, encrypted names, split `.001` sets and multi-volume RAR. **Batch:** many archives at once in a background queue.
- **Create:** 7z, ZIP, TAR, TAR.GZ, TAR.XZ, TAR.BZ2, TAR.ZST, TAR.LZ4, ZST, LZ4; Store → Ultra; AES-256 for 7z and ZIP; hidden names for 7z; split volumes; each item to its own archive; delete originals.
- **File manager (1.1):** copy / cut / paste, delete, rename, new folder, select all, sort, hidden files, folder sizes, properties, favourites, quick roots (Internal, Downloads, Documents, SD card), storage search with type / size / folder filters.
- **Tools:** Test, Convert, Repair (salvage readable files into `name_repaired`), checksums (CRC32 / MD5 / SHA-1 / SHA-256), ZIP comment, ZIP name encoding (auto, UTF-8, CP866, CP1251, GBK, Shift-JIS…), optional password manager encrypted with the Android Keystore that tries saved passwords automatically.
- **Viewers:** text / code with search, images with zoom, APK info and install (also from inside archives).
- Jobs run in a foreground service with a progress notification (pause / cancel / queue). Home-screen widget and launcher shortcuts. **Open with** from any file manager, **Share → Sinduk** to compress.
- Full English and বাংলা UI (Tiro Bangla), Light / Dark / System theme, built-in updater (checks `android-v*` releases once a day), Developer page with links and support.
- Honest limits: RAR can't be created (closed format). Editing rewrites the archive (needs space for one extra copy) and works for 7z / ZIP / TAR only. With "Encrypt file names" on, the 7z level stays Normal (7-Zip-JBinding limitation).
- Source: [`android/`](android) — plain Java, no Gradle; `android/build.sh` builds and signs the APK, `android/test/run.sh` runs the engine tests, `android/robo/run.sh` renders the screenshots and runs UI job tests with Robolectric.


---

## English

**Sinduk** (Bangla *সিন্দুক*, “treasure chest”) opens, extracts and creates archives in a light, minimal Windows 11 design with Mica, rounded cards and Fluent icons.

### Download
| File | What it is |
|---|---|
| `Sinduk-x.y.z-setup.exe` | Installer. Per-user by default. Adds the Explorer right-click menu (on Windows 11 directly in the top-level menu: Windows asks for admin permission once to trust Sinduk's menu certificate); optional file associations. |
| `Sinduk-x.y.z-portable-x64.zip` | Portable. Unzip anywhere and run `Sinduk.exe`. |

Requirements: Windows 10 1809+ or Windows 11, x64. The .NET runtime is bundled — nothing else to install.
The app is not code-signed yet, so SmartScreen may say “Windows protected your PC”: click **More info → Run anyway**.

### Features
**Open & browse**
- File-manager view of any archive: breadcrumb path, sortable list with size, packed size, ratio, modified date, CRC, encryption and method.
- Instant search/filter inside the archive (text or wildcards like `*.pdf`), text and image preview pane.
- Drag files **into** the archive to add them, drag items **out** to Explorer to extract them, double-click to open a file (nested archives open in Sinduk).
- Virtualized list — archives with hundreds of thousands of entries stay smooth.
- Add, delete and rename files inside 7z, ZIP, TAR and WIM archives.

**Extract** — every format the 7-Zip engine reads: RAR/RAR5, ZIP, 7z, TAR, GZ, BZ2, XZ, LZMA, ISO, UDF, CAB, WIM, LZH/LHA, ARJ, CPIO, RPM, DEB, DMG, HFS, VHD/VHDX, VMDK, MSI, CHM, XAR, SquashFS, ZIPX, split `.001` sets and multi-volume RAR (`.part1.rar`, `.r00`).
- Extract here (smart: makes a folder when an archive would spill many items), extract to `name\`, or to any folder.
- Overwrite modes: ask, overwrite, skip, keep both (rename new or existing). Keep or flatten folder paths.
- Password prompt with retry; optional “delete archive after extraction” and “open folder when done”.

**Create** — 7z, ZIP, TAR, TAR.GZ, TAR.BZ2, TAR.XZ, GZ, BZ2, XZ, WIM.
- Compression level (Store → Ultra), method (LZMA2, LZMA, PPMd, BZip2, Deflate, Deflate64…), dictionary size, solid mode, CPU threads.
- **AES-256** encryption, with **encrypted file names** for 7z; AES-256 or ZipCrypto for ZIP.
- Split to volumes (presets for e-mail, CD, DVD, FAT32 or any custom size).
- **Self-extracting EXE** (7z SFX), delete files after archiving, ZIP archive comment, exclude masks (`*.tmp; node_modules`).
- Saved compression profiles plus built-ins (Fast ZIP, Ultra 7z, Secure 7z, E-mail split).

**Tools**
- **Test** one or many archives (CRC check without writing to disk).
- **Repair / recover**: salvages every readable file from a damaged archive into a clean `name_repaired` archive.
- **Convert** RAR/ZIP/7z/TAR/ISO… to 7z, ZIP, TAR, TAR.GZ or TAR.XZ, optionally adding a new password.
- **Find** files inside all archives in a folder (with subfolders).
- **Benchmark** (7-Zip LZMA benchmark, MIPS rating).
- **Quick backup** of a folder to a dated archive, keeping only the newest N copies.
- **Archive info**: format, sizes, ratio, method, solid blocks, encryption, file and folder counts, comment.

**Windows integration**
- Explorer right-click menu — on Windows 11 **directly in the top-level menu** (native `IExplorerCommand` handler, x64 + ARM64, registered with a signed sparse MSIX package), on Windows 10 and under *Show more options* as classic verbs: *Open with Sinduk*, *Extract here*, *Extract to "name\"*, *Extract files…*, *Test archive*, *Add to archive…*, *Add to "name.zip"*, *Add to "name.7z"* (with icons; Bangla labels when the UI is Bangla). Selecting many files gives one archive. Portable: *Settings › Integration › Add to Explorer menu*.
- File associations toggle (Settings › Integration) and a shortcut to Windows *Default apps*.
- Progress window with speed, elapsed time, ETA, **pause/resume**, cancel, and taskbar progress.
- Command line: `Sinduk.exe a --dialog <files>`, `a --fmt zip|7z <files>`, `x --here|--folder|--ask <archives>`, `t <archives>`, `open <archive>`.
- Daily automatic update check against GitHub Releases plus manual *Check for updates*; one click downloads and runs the new installer.

**Design** — Light theme by default, Dark and *Follow Windows*, Mica on/off, left navigation (Home, Browse, Create, Extract, Tools, Settings, Developer), optional **Bangla interface** using the bundled Tiro Bangla font (regular weight only).

### Honest limits
- **RAR archives can be opened and extracted but not created or edited** — RAR compression is proprietary to RARLAB.
- **ZST (Zstandard)** is not supported by the official 7-Zip engine used by the Windows app, so there `.zst` can be neither created nor reliably opened (Sinduk for Android 1.1 does support ZST).
- *Repair* recovers readable files; it cannot rebuild data that is physically lost (that needs RAR recovery records).
- The Windows 11 menu package is signed with Sinduk's own self-signed certificate (trusted in `LocalMachine\TrustedPeople` by the installer, removed on uninstall), not a commercial code-signing certificate. Under *Show more options* Sinduk can appear twice (classic fallback + Windows 11 handler).

### Build from source
```powershell
# Windows, .NET 8 SDK. Put 7z.exe, 7z.dll and 7z.sfx from 7-Zip into .\engine first.
dotnet publish src/Sinduk/Sinduk.csproj -c Release -r win-x64 --self-contained -o publish
ISCC /DAppVer=1.0.1 /DSrcDir=%CD%\publish /DOutDir=%CD%\artifacts installer\Sinduk.iss
```
GitHub Actions (`.github/workflows/build.yml`) does all of this, runs an engine self-test, takes screenshots, builds the installer and portable ZIP, and publishes a release for every `v*` tag.

### Developer
**Md Sojib Hossain**
- Facebook: https://facebook.com/hossain.sojibs
- GitHub: https://github.com/sojibcreates-maker
- Website: https://sojib.is-a.dev
- Email: sojibnothing3a@gmail.com
- Donate: [Ko-fi](https://ko-fi.com/sojibhossain) · [SupportKori](https://supportkori.com/sojib)
- [Report a bug](https://github.com/sojibcreates-maker/Sinduk/issues/new) · [⭐ Star on GitHub](https://github.com/sojibcreates-maker/Sinduk)

### License
Sinduk's source code: **MIT** (see `LICENSE`).
Bundled 7-Zip engine (`7z.exe`, `7z.dll`, `7z.sfx`): **GNU LGPL** with the unRAR restriction, © Igor Pavlov — see `THIRD-PARTY-NOTICES.md`.

---

## বাংলা

**সিন্দুক (Sinduk)** উইন্ডোজ ১১-এর জন্য একটি আধুনিক, দ্রুত ও ফ্রি আর্কাইভ সফটওয়্যার — WinRAR-এর সহজ, সুন্দর বিকল্প। ভেতরে কাজ করে বিশ্বস্ত 7-Zip ইঞ্জিন।

### ডাউনলোড
[সর্বশেষ রিলিজ](https://github.com/sojibcreates-maker/Sinduk/releases/latest) থেকে নামান:
- `Sinduk-x.y.z-setup.exe` — ইনস্টলার (অ্যাডমিন লাগে না, রাইট-ক্লিক মেনু যোগ করে)।
- `Sinduk-x.y.z-portable-x64.zip` — পোর্টেবল, আনজিপ করে `Sinduk.exe` চালান।

উইন্ডোজ “Windows protected your PC” দেখালে **More info → Run anyway** চাপুন (অ্যাপটি এখনো কোড-সাইন করা নয়)।

### যা যা পারে
- **খুলুন ও দেখুন:** RAR/RAR5, ZIP, 7z, TAR, GZ, BZ2, XZ, ISO, CAB, WIM, LZH, ARJ, DMG, VHD সহ ৩০টির বেশি ফরম্যাট; ভেতরে খোঁজা, প্রিভিউ, টেনে এনে যোগ ও টেনে বাইরে নেওয়া।
- **এক্সট্র্যাক্ট:** এখানে, “নাম\” ফোল্ডারে বা যেকোনো ফোল্ডারে; পাসওয়ার্ড, মাল্টি-ভলিউম, ওভাররাইট অপশন।
- **তৈরি:** 7z, ZIP, TAR, TAR.GZ/BZ2/XZ; AES-256 পাসওয়ার্ড (ফাইলের নামসহ লুকানো), ভলিউমে ভাগ, সেলফ-এক্সট্র্যাক্টিং EXE, ZIP মন্তব্য, বাদ দেওয়ার মাস্ক, সেভ করা প্রোফাইল।
- **টুলস:** পরীক্ষা, মেরামত, রূপান্তর, একাধিক আর্কাইভে খোঁজা, বেঞ্চমার্ক, দ্রুত ব্যাকআপ।
- **উইন্ডোজের সাথে মিলে:** রাইট-ক্লিক মেনু, ফাইল অ্যাসোসিয়েশন, টাস্কবারে প্রগ্রেস, বিরতি/বাতিল, স্বয়ংক্রিয় আপডেট।
- **ডিজাইন:** হালকা (লাইট) থিম ডিফল্ট, ডার্ক মোড, Mica, আর চাইলে বাংলা ইন্টারফেস (Tiro Bangla ফন্টে)।

### অ্যান্ড্রয়েড
ফোনের জন্য সিন্দুক (Android 7.0+), এখন পুরো ফাইল ম্যানেজারসহ: RAR/RAR5, ZIP, 7z, TAR, ISO, DMG, VHD, CAB, DEB, RPM, ZST সহ ৪০+ ফরম্যাট খোলা ও এক্সট্র্যাক্ট; 7z / ZIP / TAR.GZ / TAR.XZ / TAR.BZ2 / TAR.ZST / TAR.LZ4 / ZST / LZ4 তৈরি (AES-256 পাসওয়ার্ড, নাম লুকানো, ভলিউমে ভাগ)। ১.১-এ নতুন: 7z / ZIP / TAR আর্কাইভের ভেতরে ফাইল যোগ, মোছা, নাম বদল; কপি-কাট-পেস্টসহ ফাইল ম্যানেজার; একসাথে অনেক আর্কাইভ এক্সট্র্যাক্ট; মেরামত, চেকসাম, ZIP মন্তব্য, নামের এনকোডিং; কি-স্টোরে সুরক্ষিত পাসওয়ার্ড ম্যানেজার; টেক্সট, ছবি ও APK ভিউয়ার; হোম স্ক্রিন উইজেট; আর পুরো অ্যাপ বাংলায়।
**[⬇ Sinduk-Android-v1.1.apk ডাউনলোড](https://github.com/sojibcreates-maker/Sinduk/releases/download/android-v1.1/Sinduk-Android-v1.1.apk)** — ইনস্টলের সময় “Install unknown apps” অনুমতি দিন। ১.০ থাকলে সেটিংস › আপডেট দেখুন।

### সীমাবদ্ধতা
RAR খোলা ও এক্সট্র্যাক্ট করা যায়, কিন্তু RAR তৈরি করা যায় না (ফরম্যাটটি RARLAB-এর মালিকানাধীন)। উইন্ডোজ সংস্করণে ZST ফরম্যাট এখনো সমর্থিত নয় (অ্যান্ড্রয়েডে আছে)।

### ডেভেলপার
**মো. সজীব হোসেন (Md Sojib Hossain)** — [Facebook](https://facebook.com/hossain.sojibs) · [GitHub](https://github.com/sojibcreates-maker) · [ওয়েবসাইট](https://sojib.is-a.dev) · sojibnothing3a@gmail.com
সাপোর্ট করতে চাইলে: [Ko-fi](https://ko-fi.com/sojibhossain) · [SupportKori](https://supportkori.com/sojib)
