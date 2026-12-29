# Third-party notices

Sinduk Archiver is MIT-licensed (see LICENSE). It ships with the following components under their own licenses.

## 7-Zip (7z.exe, 7z.dll, 7z.sfx, 7zCon.sfx)
Copyright (C) 1999-2025 Igor Pavlov — https://www.7-zip.org

Licensed under the **GNU Lesser General Public License (LGPL) v2.1 or later**, plus the BSD 3-clause / BSD 2-clause
licenses for some parts and the **unRAR license restriction** for the RAR decompression code:

> The unRAR code may be used freely for extracting RAR archives, but it may not be used to develop a RAR (WinRAR)
> compatible archiver or to re-create the RAR compression algorithm.

Sinduk uses the unmodified official 7-Zip binaries as a separate program/library. The full license text is installed
as `7z\License.txt`. 7-Zip source code is available from https://www.7-zip.org/download.html. You may replace the
files in the `7z` folder with any compatible build of 7-Zip.

Sinduk cannot create RAR archives: RAR compression is proprietary to RARLAB.

## WPF-UI (lepoco/wpfui)
Copyright (c) Leszek Pomianowski and WPF UI Contributors — MIT License — https://github.com/lepoco/wpfui

## Tiro Bangla font
Copyright 2020 The Indigo Project Authors (https://github.com/TiroTypeworks/Indigo) — SIL Open Font License 1.1.

## .NET runtime
Copyright (c) .NET Foundation and Contributors — MIT License — https://github.com/dotnet/runtime
