package com.sojib.sinduk;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.view.View;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowLooper;

import java.io.File;
import java.io.FileOutputStream;
import java.util.*;

/** Renders the real app screens at 1080x2400 (360x800dp @3x, like the mockups) into PNGs. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, qualifiers = "w360dp-h800dp-xxhdpi", application = android.app.Application.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@org.robolectric.annotation.ConscryptMode(org.robolectric.annotation.ConscryptMode.Mode.OFF)
public class UiTest {
    static final String OUT = System.getProperty("shots", "/tmp/sinduk-shots");

    static void shot(Main a, String name) throws Exception {
        ShadowLooper.idleMainLooper();
        View v = a.root;
        v.measure(View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(2400, View.MeasureSpec.EXACTLY));
        v.layout(0, 0, 1080, 2400);
        Bitmap b = Bitmap.createBitmap(1080, 2400, Bitmap.Config.ARGB_8888);
        v.draw(new Canvas(b));
        new File(OUT).mkdirs();
        try (FileOutputStream o = new FileOutputStream(OUT + "/" + name + ".png")) { b.compress(Bitmap.CompressFormat.PNG, 100, o); }
        System.out.println("shot " + name);
    }

    static Main start(boolean dark, String lang) {
        android.content.Context c = org.robolectric.RuntimeEnvironment.getApplication();
        c.getSharedPreferences("sinduk", 0).edit().putInt("theme", dark ? 1 : 0).putString("lang", lang).putLong("updCheck", System.currentTimeMillis())
                .putBoolean("askedNotif", true).putString("recents", recents()).putString("extractTo", new File(Store.root(), "Download/Sinduk").getAbsolutePath()).commit();
        Main.anim = false; Main.lockInsets = true; Store.forceAllFiles = true;
        Ui.topInset = 108; Ui.bottomInset = 48; // 36dp status bar + 16dp gesture bar at 3x, like the mockup frame
        HomeTab.usage = new Store.Usage(); HomeTab.usageAt = System.currentTimeMillis();
        HomeTab.usage.total = 128_000_000_000L; HomeTab.usage.used = 82_400_000_000L; HomeTab.usage.media = 51_200_000_000L; HomeTab.usage.archives = 4_200_000_000L;
        Main a = Robolectric.buildActivity(Main.class).setup().get();
        a.rebuild();
        return a;
    }
    static String recents() {
        long now = System.currentTimeMillis();
        return "[{\"k\":\"/sdcard/Download/Project-Backup.rar\",\"n\":\"Project-Backup.rar\",\"f\":\"RAR5\",\"s\":1202590843,\"t\":" + (now - 2 * 3600_000L) + ",\"c\":248,\"l\":false},"
             + "{\"k\":\"/sdcard/Download/Holiday-2026.7z\",\"n\":\"Holiday-2026.7z\",\"f\":\"7Z\",\"s\":432013312,\"t\":" + (now - 26 * 3600_000L) + ",\"c\":86,\"l\":true},"
             + "{\"k\":\"/sdcard/Download/fonts.zip\",\"n\":\"fonts.zip\",\"f\":\"ZIP\",\"s\":8812000,\"t\":" + (now - 50 * 3600_000L) + ",\"c\":12,\"l\":false}]";
    }

    /** A real archive with the mockup's file list, made by the app's own engine. */
    static File sampleArchive() throws Exception {
        File dir = new File(System.getProperty("java.io.tmpdir"), "sinduk-sample-" + System.nanoTime());
        File root = new File(dir, "src/release");
        String[][] files = {{"assets/logo.png", "900000"}, {"assets/splash.png", "1200000"}, {"docs/guide.md", "30000"}, {"cover-final.png", "500000"},
                {"intro-teaser.mp4", "3800000"}, {"README.md", "6144"}, {"build.gradle.kts", "3072"}, {"theme-loop.wav", "810000"}, {"keystore.properties", "1024"}};
        Random r = new Random(7);
        for (String[] f : files) {
            File x = new File(root, f[0]); x.getParentFile().mkdirs();
            int n = Integer.parseInt(f[1]); byte[] b = new byte[n];
            boolean text = f[0].endsWith(".md") || f[0].endsWith(".kts") || f[0].endsWith(".properties");
            if (text) { byte[] line = "Sinduk keeps your files safe. সিন্দুক\n".getBytes("UTF-8"); for (int i = 0; i < n; i++) b[i] = line[i % line.length]; }
            else { r.nextBytes(b); for (int i = 0; i < n / 12; i++) b[r.nextInt(n)] = 0; }
            try (FileOutputStream o = new FileOutputStream(x)) { o.write(b); }
        }
        List<Engine.Item> items = new ArrayList<>(); Engine.collect(root, "", items);
        Engine.Opts o = new Engine.Opts(); o.format = "zip"; o.level = 7;
        File out = new File(dir, "out"); out.mkdirs();
        Engine.create(items, o, Engine.dirFactory(out), "Project-Backup.zip", null);
        return new File(out, "Project-Backup.zip");
    }

    @Test public void screens() throws Exception {
        Main a = start(false, "en");
        shot(a, "01-home");

        // archive browser on a real archive
        File arc = sampleArchive();
        Engine.Arc x = Engine.Arc.open(new Engine.FileSrc(arc), null);
        System.out.println("sample archive " + x.format + " files=" + x.files + " engine=" + Engine.ready);
        ArchiveView av = new ArchiveView(a, x, new Engine.FileSrc(arc), arc.getAbsolutePath());
        a.push(av.build(), av);
        av.dir = "release"; av.sel.add("release/cover-final.png"); av.sel.add("release/intro-teaser.mp4"); av.refresh();
        shot(a, "02-browse-archive");
        Tools.info(a, x); shot(a, "12-archive-info"); a.closeSheet();
        Tools.extractSheet(a, x, new Engine.FileSrc(arc), x.expand(av.sel), "release/"); shot(a, "13-extract-sheet"); a.closeSheet();
        a.closeAll();

        // create sheet over the Create tab
        File pics = new File(System.getProperty("java.io.tmpdir"), "Camera"); pics.mkdirs();
        a.clearPicked();
        for (int i = 1; i <= 4; i++) { File f = new File(pics, "IMG_2026120" + i + ".jpg"); try (FileOutputStream o = new FileOutputStream(f)) { o.write(new byte[200_000 * i]); } a.addFile(f); }
        File docs = new File(System.getProperty("java.io.tmpdir"), "Documents"); docs.mkdirs();
        for (String n : new String[]{"tickets.pdf", "itinerary.docx"}) { File f = new File(docs, n); try (FileOutputStream o = new FileOutputStream(f)) { o.write(new byte[90_000]); } a.addFile(f); }
        a.showTab(2);
        shot(a, "10-create-tab");
        CreateSheet.State s = new CreateSheet.State(); s.name = "Holiday-2026"; s.fmt = 0; s.level = 3; s.password = "secret-pass"; s.encNames = true; s.split = 2;
        CreateSheet.preset = s; CreateSheet.show(a, null);
        shot(a, "03-create-sheet");
        a.closeSheet();

        // progress (a job in the middle of its work)
        Job j = new Job(Job.EXTRACT, "Project-Backup.rar", "Download › Project-Backup");
        j.total = 1_975_684_956L; j.done = (long) (j.total * 0.64); j.filesTotal = 248; j.filesDone = 162;
        j.start = System.currentTimeMillis() - 31_000; j.state = Job.RUNNING;
        j.planned.addAll(Collections.nCopies(162, new String[]{"x", "1"}));
        j.planned.add(new String[]{"cover-final.png", "5033164"}); j.planned.add(new String[]{"intro-teaser.mp4", "40055603"}); j.planned.add(new String[]{"theme-loop.wav", "8493465"});
        j.lines.add(new Object[]{"release/cover-final.png", 5033164L, 1, 5033164L, 0L});
        j.lines.add(new Object[]{"release/intro-teaser.mp4", 40055603L, 0, 28439478L, 0L});
        j.filesDone = 163;
        ProgressView.show(a, j);
        shot(a, "04-extract-progress");
        j.state = Job.DONE; j.done = j.total; j.filesDone = 248; j.end = j.start + 49_000; j.outDir = new File("/sdcard/Download/Project-Backup");
        j.result = new Engine.Result(); j.result.ok = 248; j.result.bytes = j.total;
        ShadowLooper.idleMainLooper(400, java.util.concurrent.TimeUnit.MILLISECONDS);
        shot(a, "14-extract-done");
        a.closeAll();

        a.showTab(4); shot(a, "05-settings");
        DevView.show(a); shot(a, "06-developer"); a.closeAll();
        a.showTab(3); shot(a, "09-tools");
        File demo = new File(System.getProperty("java.io.tmpdir"), "storage-demo"); for (String n : new String[]{"Android", "DCIM", "Documents", "Download", "Movies", "Music", "Pictures"}) new File(demo, n).mkdirs();
        for (String n : new String[]{"Project-Backup.rar", "Holiday-2026.7z", "fonts.zip", "notes.txt"}) try (FileOutputStream o = new FileOutputStream(new File(demo, n))) { o.write(new byte[4096]); }
        if (a.browse == null) a.browse = new BrowseTab(a); a.browse.dir = demo;
        a.showTab(1); shot(a, "08-browse-storage");
        Store.forceAllFiles = false; a.refreshTab(); shot(a, "16-browse-no-access"); Store.forceAllFiles = true;

        Main d = start(true, "en");
        shot(d, "07-home-dark");
        Main bn = start(false, "bn");
        shot(bn, "11-home-bangla");
        bn.showTab(4); shot(bn, "15-settings-bangla");
    }

    static Job waitJob() throws Exception {
        Job j = JobService.history.get(0);
        for (int i = 0; i < 600 && !j.finished(); i++) { Thread.sleep(100); ShadowLooper.idleMainLooper(); }
        ShadowLooper.idleMainLooper();
        return j;
    }

    /** Runs real jobs through Tools / CreateSheet / JobService (plain worker thread, notifications off). */
    @Test public void jobs() throws Exception {
        Main a = start(false, "en");
        File base = new File(System.getProperty("java.io.tmpdir"), "sinduk-out-" + System.nanoTime()); base.mkdirs();
        a.getSharedPreferences("sinduk", 0).edit().putBoolean("notif", false).putString("extractTo", base.getAbsolutePath()).commit();
        File arc = sampleArchive();
        Engine.Arc x = Engine.Arc.open(new Engine.FileSrc(arc), null);
        Tools.startExtract(a, x, new Engine.FileSrc(arc), null, "", base.getAbsolutePath(), "Project-Backup", Engine.KEEP_BOTH);
        Job j = waitJob();
        System.out.println("extract job state=" + j.state + " files=" + j.filesDone + "/" + j.filesTotal + " err=" + j.error);
        org.junit.Assert.assertEquals(Job.DONE, j.state);
        org.junit.Assert.assertTrue(new File(base, "Project-Backup/release/intro-teaser.mp4").isFile());
        shot(a, "17-real-extract-running");
        a.closeAll();

        // compress the extracted folder to 7z with password + hidden names, split in 1 MB volumes
        a.clearPicked(); a.addFile(new File(base, "Project-Backup/release"));
        CreateSheet.State s = new CreateSheet.State(); s.name = "Packed"; s.fmt = 0; s.level = 2; s.password = "pw-123"; s.encNames = true; s.split = 4; s.customSplit = 1 << 20;
        CreateSheet.start(a, s, null, null);
        j = waitJob();
        System.out.println("create job state=" + j.state + " outputs=" + (j.result == null ? null : j.result.outputs) + " err=" + j.error);
        org.junit.Assert.assertEquals(Job.DONE, j.state);
        File first = new File(base, "Project-Backup/Packed.7z.001");
        org.junit.Assert.assertTrue(first.isFile());
        try { Engine.Arc.open(new Engine.FileSrc(first), null); org.junit.Assert.fail("names should be hidden"); } catch (Engine.NeedPassword e) { }
        Engine.Arc y = Engine.Arc.open(new Engine.FileSrc(first), "pw-123");
        org.junit.Assert.assertEquals(9, y.files);
        a.closeAll();

        // test + convert the split 7z to zip
        Tools.startTest(a, y);
        j = waitJob(); System.out.println("test job state=" + j.state + " ok=" + (j.result == null ? -1 : j.result.ok));
        org.junit.Assert.assertEquals(Job.DONE, j.state);
        a.closeAll();
        CreateSheet.State c = new CreateSheet.State(); c.name = "Converted"; c.fmt = 1; c.level = 2; c.password = ""; c.split = 0;
        CreateSheet.start(a, c, y, new Engine.FileSrc(first));
        j = waitJob(); System.out.println("convert job state=" + j.state + " err=" + j.error);
        org.junit.Assert.assertEquals(Job.DONE, j.state);
        Engine.Arc z = Engine.Arc.open(new Engine.FileSrc(new File(base, "Project-Backup/Converted.zip")), null);
        org.junit.Assert.assertEquals(9, z.files);
        org.junit.Assert.assertTrue(z.test(null).success());
    }

    // ------------------------------------------------------------ v1.1 screens
    static void idle(int ms) throws Exception { for (int i = 0; i < ms / 50; i++) { Thread.sleep(50); ShadowLooper.idleMainLooper(); } }
    static File demoStorage() throws Exception {
        File demo = Store.root(); demo.mkdirs(); // shows as "Internal storage" like on a phone
        for (String n : new String[]{"Android", "DCIM", "Documents", "Download", "Movies", "Music", "Pictures", "Projects"}) new File(demo, n).mkdirs();
        String[][] f = {{"Project-Backup.rar", "1202590"}, {"Holiday-2026.7z", "432013"}, {"fonts.zip", "88120"}, {"notes.txt", "4096"}, {"Sinduk-Android-v1.1.apk", "5200000"}, {"logs.tar.zst", "120000"}, {"cover.png", "500000"}};
        for (String[] x : f) try (FileOutputStream o = new FileOutputStream(new File(demo, x[0]))) { o.write(new byte[Integer.parseInt(x[1])]); }
        for (int i = 0; i < 6; i++) try (FileOutputStream o = new FileOutputStream(new File(demo, "Projects/file" + i + ".bin"))) { o.write(new byte[300_000 * (i + 1)]); }
        try (FileOutputStream o = new FileOutputStream(new File(demo, "Documents/report.pdf"))) { o.write(new byte[90_000]); }
        return demo;
    }
    static File textFile() throws Exception {
        File f = new File(System.getProperty("java.io.tmpdir"), "build.gradle.kts");
        StringBuilder b = new StringBuilder();
        b.append("plugins {\n    id(\"com.android.application\")\n}\n\nandroid {\n    namespace = \"com.sojib.sinduk\"\n    compileSdk = 34\n    defaultConfig {\n        minSdk = 24\n        targetSdk = 34\n        versionCode = 2\n        versionName = \"1.1\"\n    }\n}\n\n");
        b.append("dependencies {\n    implementation(\"com.github.luben:zstd-jni:1.5.6-3@aar\")\n    implementation(\"net.lingala.zip4j:zip4j:2.11.5\")\n    implementation(\"org.apache.commons:commons-compress:1.24.0\")\n}\n");
        for (int i = 0; i < 30; i++) b.append("// sinduk line ").append(i).append(": archive, extract, compress\n");
        try (FileOutputStream o = new FileOutputStream(f)) { o.write(b.toString().getBytes("UTF-8")); }
        return f;
    }
    static File imageFile() throws Exception {
        File f = new File(System.getProperty("java.io.tmpdir"), "cover-final.png");
        Bitmap b = Bitmap.createBitmap(900, 600, Bitmap.Config.ARGB_8888); Canvas c = new Canvas(b);
        android.graphics.Paint p = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        p.setShader(new android.graphics.LinearGradient(0, 0, 900, 600, 0xFF1F78E6, 0xFF0A4796, android.graphics.Shader.TileMode.CLAMP)); c.drawRect(0, 0, 900, 600, p); p.setShader(null);
        p.setColor(0x33FFFFFF); c.drawCircle(700, 120, 260, p); p.setColor(0xFFFFFFFF); p.setTextSize(90); c.drawText("Sinduk 1.1", 80, 340, p);
        try (FileOutputStream o = new FileOutputStream(f)) { b.compress(Bitmap.CompressFormat.PNG, 100, o); }
        return f;
    }

    @Test public void v11Light() throws Exception { v11(0); }
    @Test public void v11Dark() throws Exception { v11(1); }
    @Test public void v11Bangla() throws Exception { v11(2); }
    void v11(int only) throws Exception {
        Vault.testList = new ArrayList<>(Arrays.asList("holiday-2026", "s3cret-পাস", "work#2025"));
        for (int mode = only; mode == only; mode++) {
            boolean dark = mode == 1; String lang = mode == 2 ? "bn" : "en"; String sfx = mode == 0 ? "" : mode == 1 ? "-dark" : "-bangla";
            Main a = start(dark, lang);
            a.getSharedPreferences("sinduk", 0).edit().putBoolean("pwRemember", true).putString("favs", "").putBoolean("folderSizes", false).commit();
            File demo = demoStorage();
            a.getSharedPreferences("sinduk", 0).edit().putString("favs", new File(demo, "Projects").getAbsolutePath()).commit();
            if (a.browse == null) a.browse = new BrowseTab(a);
            a.browse.dir = demo; BrowseTab.clip.clear();
            a.showTab(1);
            a.browse.sel.add(new File(demo, "Holiday-2026.7z")); a.browse.sel.add(new File(demo, "fonts.zip")); a.browse.load();
            shot(a, "20-files-selection" + sfx);
            a.browse.selMenu(); shot(a, "21-files-more" + sfx); a.closeSheet();
            if (mode == 0) {
                a.browse.sel.clear(); a.browse.load();
                a.browse.folderMenu(); shot(a, "22-files-folder-menu"); a.closeSheet();
                a.browse.properties(new File(demo, "Projects")); idle(600); shot(a, "23-properties"); a.closeSheet();
                BrowseTab.clip.add(new File(demo, "notes.txt")); BrowseTab.clip.add(new File(demo, "cover.png")); BrowseTab.clipMove = false;
                a.browse.dir = new File(demo, "Documents"); a.browse.load(); shot(a, "24-paste-bar"); BrowseTab.clip.clear();
                a.getSharedPreferences("sinduk", 0).edit().putBoolean("folderSizes", true).commit();
                a.browse.dir = demo; a.browse.load(); idle(800); a.browse.load(); shot(a, "25-folder-sizes");
                a.getSharedPreferences("sinduk", 0).edit().putBoolean("folderSizes", false).commit();
                a.browse.sel.clear(); a.browse.sel.add(new File(demo, "notes.txt")); a.browse.load();
                a.browse.deleteSel(); shot(a, "29-delete-confirm"); a.closeSheet();
                a.browse.rename(new File(demo, "notes.txt")); shot(a, "28-rename"); a.closeSheet();
                a.browse.sel.clear(); a.browse.load();
                Tools.batchSheet(a, Arrays.asList(new File(demo, "Holiday-2026.7z"), new File(demo, "fonts.zip"), new File(demo, "Project-Backup.rar"))); shot(a, "36-batch-extract"); a.closeSheet();
                SearchView sv = new SearchView(a, demo, SearchView.T_ARCHIVES); a.push(sv.build(), sv); idle(1500); shot(a, "26-search-filters"); a.closeAll();
                Tools.checksums(a, "notes.txt", 4096, () -> new java.io.FileInputStream(new File(demo, "notes.txt"))); idle(800); shot(a, "30-checksums"); a.closeSheet();
            }
            // archive with v1.1 menu
            File arc = sampleArchive();
            Engine.Arc x = Engine.Arc.open(new Engine.FileSrc(arc), null);
            ArchiveView av = new ArchiveView(a, x, new Engine.FileSrc(arc), arc.getAbsolutePath());
            a.push(av.build(), av);
            av.dir = "release"; av.refresh();
            av.more(); shot(a, "27-archive-menu" + sfx); a.closeSheet();
            av.sel.add("release/README.md"); av.refresh();
            av.more(); shot(a, "31-archive-menu-selection" + sfx); a.closeSheet();
            if (mode == 0) {
                Tools.commentSheet(a, av); shot(a, "32-zip-comment"); a.closeSheet();
                Tools.encodingSheet(a, "auto", cs -> {}); shot(a, "33-name-encoding"); a.closeSheet();
                av.newFolder(); shot(a, "34-archive-new-folder"); a.closeSheet();
                Tools.extractSheet(a, x, new Engine.FileSrc(arc), null, ""); shot(a, "38-extract-sheet-delete-after"); a.closeSheet();
            }
            a.closeAll();
            // viewers
            Viewers.text(a, textFile()); ShadowLooper.idleMainLooper();
            Viewers.TextViewer tv = (Viewers.TextViewer) a.stack.get(a.stack.size() - 1).getTag();
            tv.q.setText("sdk"); idle(200); tv.step(1); idle(300);
            shot(a, "35-text-viewer-search" + sfx); a.closeAll();
            if (mode != 2) { Viewers.image(a, imageFile()); idle(200); shot(a, "37-image-viewer" + sfx); a.closeAll(); }
            File apk = new File(System.getProperty("apk", "/nonexistent"));
            if (mode == 0 && apk.isFile()) { Viewers.apk(a, apk, null); idle(2500); shot(a, "39-apk-info"); a.closeSheet(); }
            // create sheet: new formats + one archive per item
            a.clearPicked(); for (File f : new File(demo, "Projects").listFiles()) a.addFile(f);
            a.showTab(2);
            CreateSheet.State s = new CreateSheet.State(); s.name = "Projects"; s.fmt = 6; s.level = 3; s.each = true; CreateSheet.preset = s; CreateSheet.show(a, null);
            shot(a, "40-create-zst-each" + sfx); a.closeSheet(); a.clearPicked();
            // settings: passwords + encoding + widget
            a.showTab(4); ShadowLooper.idleMainLooper();
            ((android.widget.ScrollView) a.tabView).scrollTo(0, 100000);
            shotNoLayoutReset(a, "41-settings-v11" + sfx);
            PasswordsView.show(a); shot(a, "42-saved-passwords" + sfx); a.closeAll();
            if (mode == 0) {
                // queue in Activity
                JobService.history.clear();
                Job q1 = new Job(Job.EXTRACT, "Holiday-2026.7z", "Download › Holiday-2026"); q1.state = Job.RUNNING; q1.total = 100; q1.done = 42; q1.start = System.currentTimeMillis() - 4000;
                Job q2 = new Job(Job.EXTRACT, "fonts.zip", "Download › fonts"); Job q3 = new Job(Job.EDIT, "Project-Backup.zip", "Download"); q3.state = Job.DONE;
                Job q4 = new Job(Job.COPY, "3 items", "Documents"); q4.state = Job.DONE; Job q5 = new Job(Job.REPAIR, "old-photos.zip", "Download › old-photos_repaired"); q5.state = Job.DONE;
                JobService.history.addAll(Arrays.asList(q2, q1, q3, q4, q5));
                ActivityView.show(a); shot(a, "43-activity-queue"); a.closeAll(); JobService.history.clear();
                // widget
                float d = a.getResources().getDisplayMetrics().density;
                Bitmap w = Bitmap.createBitmap(Math.round(330 * d), Math.round(92 * d), Bitmap.Config.ARGB_8888); Canvas c = new Canvas(w);
                android.graphics.Paint p = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG); p.setColor(Th.card);
                c.drawRoundRect(new android.graphics.RectF(0, 0, w.getWidth(), w.getHeight()), 24 * d, 24 * d, p);
                for (int i = 0; i < 4; i++) { Bitmap btn = Widget.button(a, Widget.BTN[i][1], Widget.BTN[i][2], L.t(Widget.BTN[i][3]), d); c.drawBitmap(btn, 6 * d + i * (318 * d / 4) + (318 * d / 4 - btn.getWidth()) / 2, 9 * d, null); }
                new File(OUT).mkdirs(); try (FileOutputStream o = new FileOutputStream(OUT + "/44-widget.png")) { w.compress(Bitmap.CompressFormat.PNG, 100, o); }
                Bitmap ic = Widget.shortcutIcon(a, "arrow-down-to-line", "blue"); try (FileOutputStream o = new FileOutputStream(OUT + "/45-shortcut-icon.png")) { ic.compress(Bitmap.CompressFormat.PNG, 100, o); }
                // repair result screen
                Job r = new Job(Job.REPAIR, "old-photos.zip", "Download › old-photos_repaired"); r.state = Job.DONE; r.total = r.done = 52_000_000; r.filesTotal = r.filesDone = 41; r.start = System.currentTimeMillis() - 9000; r.end = System.currentTimeMillis();
                r.result = new Engine.Result(); r.result.ok = 38; r.repairFailed = 3; r.outDir = new File("/sdcard/Download/old-photos_repaired");
                ProgressView.show(a, r); idle(400); shot(a, "46-repair-done"); a.closeAll();
            }
        }
    }
    static void shotNoLayoutReset(Main a, String name) throws Exception {
        ShadowLooper.idleMainLooper();
        View v = a.root;
        v.measure(View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(2400, View.MeasureSpec.EXACTLY));
        v.layout(0, 0, 1080, 2400);
        ((android.widget.ScrollView) a.tabView).scrollTo(0, 100000);
        Bitmap b = Bitmap.createBitmap(1080, 2400, Bitmap.Config.ARGB_8888);
        v.draw(new Canvas(b));
        new File(OUT).mkdirs();
        try (FileOutputStream o = new FileOutputStream(OUT + "/" + name + ".png")) { b.compress(Bitmap.CompressFormat.PNG, 100, o); }
        System.out.println("shot " + name);
    }

    /** Real v1.1 jobs through the UI code paths: edit inside an archive, copy / move / delete, batch extract, repair. */
    @Test public void jobsV11() throws Exception {
        Main a = start(false, "en");
        File base = new File(System.getProperty("java.io.tmpdir"), "sinduk-v11-" + System.nanoTime()); base.mkdirs();
        a.getSharedPreferences("sinduk", 0).edit().putBoolean("notif", false).putString("extractTo", base.getAbsolutePath()).commit();
        JobService.history.clear();
        File arc = sampleArchive(); File work = new File(base, "Project-Backup.zip"); java.nio.file.Files.copy(arc.toPath(), work.toPath());
        // edit inside: add + rename + delete
        File extra = new File(base, "added.txt"); try (FileOutputStream o = new FileOutputStream(extra)) { o.write("new".getBytes()); }
        List<Engine.Item> add = new ArrayList<>(); Engine.collect(extra, "release/docs", add);
        Tools.startEdit(a, work, null, "auto", Arrays.asList(Engine.Edit.add(add), Engine.Edit.rename("release/README.md", "READ-ME.md"), Engine.Edit.delete("release/intro-teaser.mp4")), "release");
        Job j = waitJob(); System.out.println("edit job " + j.state + " " + j.error);
        org.junit.Assert.assertEquals(Job.DONE, j.state);
        Set<String> paths = new HashSet<>(); try (Engine.Arc x = Engine.Arc.open(new Engine.FileSrc(work), null)) { for (Engine.Entry e : x.entries) paths.add(e.path); }
        org.junit.Assert.assertTrue(paths.contains("release/docs/added.txt")); org.junit.Assert.assertTrue(paths.contains("release/READ-ME.md")); org.junit.Assert.assertFalse(paths.contains("release/intro-teaser.mp4"));
        a.closeAll();
        // file manager copy, move, delete
        File demo = demoStorage(); if (a.browse == null) a.browse = new BrowseTab(a);
        a.browse.dir = new File(demo, "Documents"); a.showTab(1);
        a.browse.runTransfer(Arrays.asList(new File(demo, "notes.txt"), new File(demo, "Projects")), new File(demo, "Documents"), false, Engine.KEEP_BOTH);
        j = waitJob(); org.junit.Assert.assertEquals(Job.DONE, j.state); org.junit.Assert.assertTrue(new File(demo, "Documents/Projects/file5.bin").isFile());
        a.closeAll();
        a.browse.runTransfer(Collections.singletonList(new File(demo, "cover.png")), new File(demo, "Pictures"), true, Engine.KEEP_BOTH);
        j = waitJob(); org.junit.Assert.assertEquals(Job.DONE, j.state); org.junit.Assert.assertTrue(new File(demo, "Pictures/cover.png").isFile()); org.junit.Assert.assertFalse(new File(demo, "cover.png").exists());
        a.closeAll();
        // batch extract two real archives next to themselves, deleting them after
        File b1 = new File(demo, "one.zip"), b2 = new File(demo, "two.zip"); java.nio.file.Files.copy(arc.toPath(), b1.toPath()); java.nio.file.Files.copy(arc.toPath(), b2.toPath());
        Tools.startBatch(a, Arrays.asList(b1, b2), true, true, true);
        for (int i = 0; i < 600; i++) { boolean busy = false; for (Job x : JobService.history) if (!x.finished()) busy = true; if (!busy) break; Thread.sleep(100); ShadowLooper.idleMainLooper(); }
        org.junit.Assert.assertTrue(new File(demo, "one/release/README.md").isFile()); org.junit.Assert.assertTrue(new File(demo, "two/release/README.md").isFile());
        org.junit.Assert.assertFalse(b1.exists()); org.junit.Assert.assertFalse(b2.exists());
        a.closeAll();
        // repair a truncated zip
        byte[] all = java.nio.file.Files.readAllBytes(arc.toPath()); File cut = new File(base, "damaged.zip");
        try (FileOutputStream o = new FileOutputStream(cut)) { o.write(all, 0, all.length - 200); }
        Tools.repair(a, cut); j = waitJob(); System.out.println("repair job " + j.state + " ok=" + (j.result == null ? -1 : j.result.ok) + " err=" + j.error);
        org.junit.Assert.assertEquals(Job.DONE, j.state); org.junit.Assert.assertTrue(new File(base, "damaged_repaired/release/README.md").isFile());
        shot(a, "47-real-repair-done");
        a.closeAll();
        // delete
        a.browse.sel.clear(); a.browse.sel.add(new File(demo, "Movies")); a.browse.sel.add(new File(demo, "Music"));
        Job dj = new Job(Job.DELETE, "2 items", "x"); final List<File> del = new ArrayList<>(a.browse.sel); dj.body = jb -> FileOps.delete(del, jb.prog); JobService.start(a, dj);
        j = waitJob(); org.junit.Assert.assertEquals(Job.DONE, j.state); org.junit.Assert.assertFalse(new File(demo, "Movies").exists());
        // passwords: saved ones open a locked archive
        Vault.testList = new ArrayList<>(Arrays.asList("x", "pw-123"));
        a.getSharedPreferences("sinduk", 0).edit().putBoolean("pwAuto", true).commit();
        a.clearPicked(); a.addFile(new File(base, "added.txt"));
        Engine.Opts o = new Engine.Opts(); o.format = "7z"; o.password = "pw-123"; o.encryptNames = true; List<Engine.Item> it = new ArrayList<>(); Engine.collect(extra, "", it);
        Engine.create(it, o, Engine.dirFactory(base), "locked.7z", null);
        org.junit.Assert.assertEquals("pw-123", Vault.tryAll(a, new Engine.FileSrc(new File(base, "locked.7z")), "auto"));
    }
}
