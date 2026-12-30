# Sinduk for Android

Package `com.sojib.sinduk` · minSdk 24 · targetSdk 34 · plain Java, no Gradle.

| Path | What |
|---|---|
| `src/main/java/com/sojib/sinduk/Engine.java` | Archive engine (no android.* — unit-testable): 7-Zip-JBinding for reading everything and writing 7z, zip4j for ZIP/AES-256, Commons Compress + XZ for the TAR family, split volumes, cancel/pause hooks. |
| `Main.java`, `*Tab.java`, `ArchiveView`, `CreateSheet`, `ProgressView`, `Screens.java` | UI built in code from the approved mockups (Lucide icons in `IcData.java`, Inter + Tiro Bangla in `assets/fonts`). |
| `JobService.java`, `Job.java` | Foreground service with progress notification, pause / cancel, a queue of jobs. |
| `FileOps.java` | Copy / move / delete / folder size for the file manager (pure Java, tested in JVM). |
| `BrowseTab.java` | File manager: roots, favourites, sort / hidden / folder sizes, copy-cut-paste, rename, properties. |
| `Viewers.java` | Text viewer with search, image viewer with zoom, APK info + install. |
| `Vault.java` | Optional password manager (AES-GCM key in the Android Keystore). |
| `Widget.java` | Home-screen widget and dynamic launcher shortcuts (buttons drawn with the app's own icons and fonts). |
| `Updater.java` | Checks GitHub releases tagged `android-v*` and installs `Sinduk-Android-vX.Y.apk`. |
| `build.sh` | aapt2 → javac → d8 → zipalign → apksigner. Needs `A` (Android tools dir) and `D` (dependency jars + extracted 7-Zip-JBinding-4Android AAR in `D/a`). |
| `test/run.sh` | JVM engine tests: round trips of every format, passwords, split, corruption, RAR fixtures (`EngineTest`) and v1.1 features — ZST/LZ4, CPIO/DEB, edit inside archives, ZIP name encodings, repair, checksums, ZIP comment, saved passwords, file operations (`EngineV11Test`). |
| `robo/run.sh` | Robolectric (native graphics) screenshots of the real screens at 1080×2400 plus real jobs through the UI code (one JVM per test method; `METHODS="v11Light"` runs one). |
| `tools/gen_icons.py` | Regenerates `IcData.java` from the Lucide SVGs in `tools/icons`. |
| `tools/i18n_audit.py` | Lists UI strings without a Bangla translation in `L.java` (should print 0 real misses). |

Dependencies: `sevenzipjbinding-4android` 16.02-2.01 (AAR, arm64-v8a / armeabi-v7a / x86_64 natives), `zstd-jni` 1.5.6-3 (AAR, extracted to `D/zaar`; the desktop jar is used by the tests), `commons-compress` 1.24.0, `xz` 1.10, `zip4j` 2.11.5.
Releases: tag `android-vX.Y`, asset `Sinduk-Android-vX.Y.apk`, published with `make_latest=false` so the Windows updater (which reads `releases/latest`) keeps getting `vX.Y.Z` releases.
