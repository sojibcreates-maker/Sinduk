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
                .putBoolean("askedNotif", true).putString("recents", recents()).commit();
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
}
