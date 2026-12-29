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

The same archiver for phones (Android 7.0+), in the same light/dark design: open RAR/RAR5, ZIP, 7z, TAR, ISO and 30+ formats, and create 7z, ZIP, TAR, TAR.GZ, TAR.XZ and TAR.BZ2 with AES-256 passwords.

**[⬇ Download Sinduk-Android-v1.0.apk](https://github.com/sojibcreates-maker/Sinduk/releases/download/android-v1.0/Sinduk-Android-v1.0.apk)** · [release notes](https://github.com/sojibcreates-maker/Sinduk/releases/tag/android-v1.0)

<p align="center">
<img src="docs/screenshots/android/home.png" width="24%" alt="Android home"> <img src="docs/screenshots/android/archive.png" width="24%" alt="Archive browser">
<img src="docs/screenshots/android/create.png" width="24%" alt="New archive"> <img src="docs/screenshots/android/dark.png" width="24%" alt="Dark theme">
</p>

- **Open & browse:** sizes, packed size and ratio per file, search (also `*.pdf` wildcards), sort, multi-select, text/image preview, share, extract selected or all; archive info sheet.
- **Extract:** to Download › Sinduk or any folder, optional own folder, overwrite / skip / keep both; passwords, encrypted file names, split `.001` sets and multi-volume RAR.
- **Create:** 7z, ZIP, TAR, TAR.GZ, TAR.XZ, TAR.BZ2; Store → Ultra levels; AES-256 for 7z and ZIP; hidden file names for 7z; split volumes (100 MB, 700 MB, 4 GB or custom); delete originals.
- **Test, Convert, Find archives** on the phone; jobs run in a foreground service with a progress notification (pause / cancel) and a live progress screen.
- **Open with** from any file manager, **Share → Sinduk** to compress, **All files access** (with a plain explanation) or the system file picker as fallback.
- English and বাংলা labels (Tiro Bangla), Light / Dark / System theme, built-in updater (checks `android-v*` releases once a day), Developer page with links and support.
- Honest limits: RAR can't be created (closed format). With "Encrypt file names" on, the 7z level stays Normal (a 7-Zip-JBinding limitation). TAR formats have no encryption.
- Source: [`android/`](android) — plain Java, no Gradle; `android/build.sh` builds and signs the APK, `android/test/run.sh` runs the engine round-trip tests, `android/robo/run.sh` renders the screenshots with Robolectric.


---

## English

**Sinduk** (Bangla *সিন্দুক*, “treasure chest”) opens, extracts and creates archives in a light, minimal Windows 11 design with Mica, rounded cards and Fluent icons.

### Download
| File | What it is |
|---|---|
| `Sinduk-x.y.z-setup.exe` | Installer. No admin needed (per-user by default). Adds the Explorer right-click menu; optional file associations. |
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
- Explorer right-click menu (on Windows 11 under *Show more options*): *Add to archive…*, *Add to .zip*, *Add to .7z*, *Extract here*, *Extract to folder (name\)*, *Extract files…*, *Test archive*, *Convert archive…*, *Open with Sinduk*. Selecting many files gives one archive.
- File associations toggle (Settings › Integration) and a shortcut to Windows *Default apps*.
- Progress window with speed, elapsed time, ETA, **pause/resume**, cancel, and taskbar progress.
- Command line: `Sinduk.exe a --dialog <files>`, `a --fmt zip|7z <files>`, `x --here|--folder|--ask <archives>`, `t <archives>`, `open <archive>`.
- Daily automatic update check against GitHub Releases plus manual *Check for updates*; one click downloads and runs the new installer.

**Design** — Light theme by default, Dark and *Follow Windows*, Mica on/off, left navigation (Home, Browse, Create, Extract, Tools, Settings, Developer), optional **Bangla interface** using the bundled Tiro Bangla font (regular weight only).

### Honest limits
- **RAR archives can be opened and extracted but not created or edited** — RAR compression is proprietary to RARLAB.
- **ZST (Zstandard)** is not supported by the official 7-Zip engine used here, so `.zst` can be neither created nor reliably opened.
- *Repair* recovers readable files; it cannot rebuild data that is physically lost (that needs RAR recovery records).
- The Explorer menu uses classic shell verbs; Windows 11 shows them under *Show more options*.

### Build from source
```powershell
# Windows, .NET 8 SDK. Put 7z.exe, 7z.dll and 7z.sfx from 7-Zip into .\engine first.
dotnet publish src/Sinduk/Sinduk.csproj -c Release -r win-x64 --self-contained -o publish
ISCC /DAppVer=1.0.0 /DSrcDir=%CD%\publish /DOutDir=%CD%\artifacts installer\Sinduk.iss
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
ফোনের জন্য সিন্দুক (Android 7.0+): RAR/RAR5, ZIP, 7z, TAR, ISO সহ ৩০+ ফরম্যাট খোলা ও এক্সট্র্যাক্ট, আর 7z / ZIP / TAR.GZ / TAR.XZ / TAR.BZ2 তৈরি (AES-256 পাসওয়ার্ড, নাম লুকানো, ভলিউমে ভাগ)। ব্যাকগ্রাউন্ডে নোটিফিকেশনসহ কাজ চলে, থামানো ও বাতিল করা যায়; বাংলা লেবেল, লাইট/ডার্ক থিম, নিজে নিজে আপডেট।
**[⬇ Sinduk-Android-v1.0.apk ডাউনলোড](https://github.com/sojibcreates-maker/Sinduk/releases/download/android-v1.0/Sinduk-Android-v1.0.apk)** — ইনস্টলের সময় “Install unknown apps” অনুমতি দিন।

### সীমাবদ্ধতা
RAR খোলা ও এক্সট্র্যাক্ট করা যায়, কিন্তু RAR তৈরি করা যায় না (ফরম্যাটটি RARLAB-এর মালিকানাধীন)। ZST ফরম্যাট সমর্থিত নয়।

### ডেভেলপার
**মো. সজীব হোসেন (Md Sojib Hossain)** — [Facebook](https://facebook.com/hossain.sojibs) · [GitHub](https://github.com/sojibcreates-maker) · [ওয়েবসাইট](https://sojib.is-a.dev) · sojibnothing3a@gmail.com
সাপোর্ট করতে চাইলে: [Ko-fi](https://ko-fi.com/sojibhossain) · [SupportKori](https://supportkori.com/sojib)
