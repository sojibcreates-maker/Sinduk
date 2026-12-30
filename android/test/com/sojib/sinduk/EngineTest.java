package com.sojib.sinduk;

import org.junit.BeforeClass;
import org.junit.Test;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.*;
import static org.junit.Assert.*;

/** JVM round-trip tests of the archive engine: create, list, extract, passwords, test, split volumes, convert. */
public class EngineTest {
    static File work, src;

    @BeforeClass public static void setup() throws Exception {
        work = Files.createTempDirectory("sinduk").toFile();
        src = new File(work, "src/Holiday-2026"); new File(src, "docs/deep").mkdirs(); new File(src, "empty").mkdirs();
        write(new File(src, "README.md"), "# Sinduk\nহ্যালো সিন্দুক\n".repeat(200).getBytes(StandardCharsets.UTF_8));
        write(new File(src, "docs/notes.txt"), "plain text ".repeat(5000).getBytes(StandardCharsets.UTF_8));
        Random r = new Random(42); byte[] bin = new byte[700_000]; r.nextBytes(bin); write(new File(src, "photo.bin"), bin);
        write(new File(src, "docs/deep/বাংলা ফাইল.txt"), "Bangla name".getBytes(StandardCharsets.UTF_8));
        write(new File(src, "docs/zero.txt"), new byte[0]);
        assertTrue("7-Zip native init: " + Engine.initError, Engine.init());
    }
    static void write(File f, byte[] b) throws IOException { f.getParentFile().mkdirs(); try (FileOutputStream o = new FileOutputStream(f)) { o.write(b); } }

    static List<Engine.Item> items() { List<Engine.Item> l = new ArrayList<>(); Engine.collect(src, "", l); return l; }

    static File make(String fmt, String pw, boolean encNames, long split, int level) throws IOException {
        File out = new File(work, "out-" + fmt + (pw != null ? "-pw" : "") + (encNames ? "-en" : "") + (split > 0 ? "-split" : "") + "-" + level); out.mkdirs();
        Engine.Opts o = new Engine.Opts(); o.format = fmt; o.password = pw; o.encryptNames = encNames; o.split = split; o.level = level;
        Engine.Result r = Engine.create(items(), o, Engine.dirFactory(out), "Holiday-2026." + fmt, new Engine.NoProg());
        assertTrue(r.outputs.size() >= 1);
        System.out.println(fmt + " pw=" + (pw != null) + " split=" + split + " -> " + r.outputs + " " + r.bytes + " bytes");
        return new File(out, r.outputs.get(0));
    }

    static void verifyTree(File dir) throws IOException {
        File root = new File(dir, "Holiday-2026");
        for (String p : new String[]{"README.md", "docs/notes.txt", "photo.bin", "docs/deep/বাংলা ফাইল.txt", "docs/zero.txt"}) {
            File a = new File(src, p), b = new File(root, p);
            assertTrue("missing " + b, b.isFile());
            assertArrayEquals("content " + p, Files.readAllBytes(a.toPath()), Files.readAllBytes(b.toPath()));
        }
        assertTrue("empty dir kept", new File(root, "empty").isDirectory());
    }

    static File extractAll(File arc, String pw) throws IOException {
        File dest = new File(work, "x-" + arc.getName() + "-" + System.nanoTime()); dest.mkdirs();
        try (Engine.Arc a = Engine.Arc.open(new Engine.FileSrc(arc), pw)) {
            Engine.Result r = a.extract(null, new Engine.FileDest(dest), "", Engine.OVERWRITE, new Engine.NoProg());
            assertTrue("extract ok " + r.failedNames, r.success());
            assertEquals(5, r.ok);
            assertTrue(a.test(new Engine.NoProg()).success());
        }
        return dest;
    }

    @Test public void roundTripAllFormats() throws Exception {
        for (String f : Engine.FORMATS) {
            if (Engine.singleStream(f)) continue;
            for (int level : new int[]{0, 5, 9}) {
                File a = make(f, null, false, 0, level);
                try (Engine.Arc arc = Engine.Arc.open(new Engine.FileSrc(a), null)) {
                    assertEquals(f + " files", 5, arc.files);
                    assertTrue(f + " folders", arc.folders >= 4);
                    System.out.println("  open " + a.getName() + " format=" + arc.format + " total=" + arc.totalSize + " packed=" + arc.packedTotal + " solid=" + arc.solid);
                }
                verifyTree(extractAll(a, null));
            }
        }
    }

    @Test public void sevenZipPasswordWithEncryptedNames() throws Exception {
        File a = make("7z", "s3cret-পাস", true, 0, 5);
        try { Engine.Arc.open(new Engine.FileSrc(a), null); fail("should need password"); } catch (Engine.NeedPassword e) { assertFalse(e.wrong); }
        try { Engine.Arc.open(new Engine.FileSrc(a), "wrong"); fail("wrong password accepted"); } catch (Engine.NeedPassword e) { assertTrue(e.wrong); }
        try (Engine.Arc arc = Engine.Arc.open(new Engine.FileSrc(a), "s3cret-পাস")) { assertTrue(arc.headersEncrypted); assertEquals(5, arc.files); }
        verifyTree(extractAll(a, "s3cret-পাস"));
    }

    @Test public void sevenZipPasswordContentOnly() throws Exception {
        File a = make("7z", "pw123", false, 0, 5);
        try (Engine.Arc arc = Engine.Arc.open(new Engine.FileSrc(a), null)) {
            assertTrue(arc.anyEncrypted); assertFalse(arc.headersEncrypted);
            File d = new File(work, "nopw"); d.mkdirs();
            try { arc.extract(null, new Engine.FileDest(d), "", Engine.OVERWRITE, null); fail("extract without password"); } catch (Engine.NeedPassword e) { }
            arc.setPassword("bad");
            try { arc.extract(null, new Engine.FileDest(d), "", Engine.OVERWRITE, null); fail("bad password"); } catch (Engine.NeedPassword e) { assertTrue(e.wrong); }
        }
        verifyTree(extractAll(a, "pw123"));
    }

    @Test public void zipAes256() throws Exception {
        File a = make("zip", "zip-pass", false, 0, 7);
        try (Engine.Arc arc = Engine.Arc.open(new Engine.FileSrc(a), null)) {
            assertTrue(arc.anyEncrypted);
            String m = null; for (Engine.Entry e : arc.entries) if (!e.dir) m = e.method;
            System.out.println("zip method " + m); assertTrue("AES method: " + m, m != null && m.contains("AES"));
        }
        verifyTree(extractAll(a, "zip-pass"));
        // zip4j can read it back too (independent implementation)
        net.lingala.zip4j.ZipFile z = new net.lingala.zip4j.ZipFile(a, "zip-pass".toCharArray());
        File d = new File(work, "z4"); z.extractAll(d.getPath()); verifyTree(d);
    }

    @Test public void splitVolumes() throws Exception {
        for (String f : new String[]{"7z", "zip", "tar.gz"}) {
            File a = make(f, f.equals("7z") ? "v" : null, false, 100_000, 0);
            assertTrue(a.getName().endsWith(".001"));
            File[] vols = a.getParentFile().listFiles(); assertTrue(f + " several volumes", vols.length >= 7);
            for (File v : vols) assertTrue(v.length() <= 100_000);
            File dest = new File(work, "xs-" + f); dest.mkdirs();
            try (Engine.Arc arc = Engine.Arc.open(new Engine.FileSrc(a), f.equals("7z") ? "v" : null)) {
                System.out.println("split " + f + " opened as " + arc.format + " multi=" + arc.multiVolume + " files=" + arc.files);
                assertEquals(5, arc.files);
                assertTrue(arc.extract(null, new Engine.FileDest(dest), "", Engine.OVERWRITE, null).success());
            }
            verifyTree(dest);
        }
    }

    @Test public void selectedExtractWithStripAndOverwriteModes() throws Exception {
        File a = make("7z", null, false, 0, 5);
        File dest = new File(work, "sel"); dest.mkdirs();
        try (Engine.Arc arc = Engine.Arc.open(new Engine.FileSrc(a), null)) {
            int[] idx = arc.expand(Collections.singletonList("Holiday-2026/docs"));
            assertEquals(5, idx.length); // docs, deep, notes, zero, bangla
            Engine.Result r = arc.extract(idx, new Engine.FileDest(dest), "Holiday-2026/", Engine.OVERWRITE, null);
            assertEquals(3, r.ok);
            assertTrue(new File(dest, "docs/deep/বাংলা ফাইল.txt").isFile());
            r = arc.extract(idx, new Engine.FileDest(dest), "Holiday-2026/", Engine.SKIP, null); assertEquals(3, r.skipped);
            r = arc.extract(idx, new Engine.FileDest(dest), "Holiday-2026/", Engine.KEEP_BOTH, null); assertEquals(3, r.ok);
            assertTrue(new File(dest, "docs/notes (1).txt").isFile());
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            Engine.Entry readme = null; for (Engine.Entry e : arc.entries) if (e.path.endsWith("README.md")) readme = e;
            arc.extractTo(readme, bo, null);
            assertArrayEquals(Files.readAllBytes(new File(src, "README.md").toPath()), bo.toByteArray());
        }
    }

    @Test public void testDetectsCorruption() throws Exception {
        for (String f : new String[]{"7z", "zip", "tar.gz"}) {
            File a = make(f, null, false, 0, 0);
            File bad = new File(a.getParentFile(), "bad-" + a.getName());
            byte[] b = Files.readAllBytes(a.toPath());
            int at = f.equals("tar.gz") ? b.length / 2 : indexOf(b, "plain text plain text".getBytes(StandardCharsets.UTF_8));
            assertTrue(at > 0);
            for (int i = 0; i < 50; i++) b[at + 100 + i] ^= 0x5A;
            write(bad, b);
            boolean flagged;
            try (Engine.Arc arc = Engine.Arc.open(new Engine.FileSrc(bad), null)) { Engine.Result r = arc.test(null); flagged = !r.success(); System.out.println("corrupt " + f + " -> " + r.failedNames); }
            catch (IOException e) { flagged = true; System.out.println("corrupt " + f + " -> " + e.getMessage()); }
            assertTrue(f + " corruption detected", flagged);
        }
    }
    static int indexOf(byte[] h, byte[] n) { outer: for (int i = 0; i + n.length <= h.length; i++) { for (int j = 0; j < n.length; j++) if (h[i + j] != n[j]) continue outer; return i; } return -1; }

    @Test public void cancelStopsAndCleansUp() throws Exception {
        File out = new File(work, "cancel"); out.mkdirs();
        Engine.Opts o = new Engine.Opts(); o.format = "zip";
        final int[] calls = {0};
        Engine.Prog p = new Engine.NoProg() { public boolean cancelled() { return ++calls[0] > 3; } };
        try { Engine.create(items(), o, Engine.dirFactory(out), "c.zip", p); fail("not cancelled"); } catch (Engine.Cancelled e) { }
        assertEquals("partial output removed", 0, out.listFiles().length);
    }

    @Test public void convertRarFixture() throws Exception {
        // RAR5 + RAR4 fixtures from libarchive's test suite (see robo/fetch notes); skipped when absent
        for (String n : new String[]{"rar5.rar", "rar4.rar"}) {
            File f = new File(System.getProperty("fixtures", "/tmp/sinduk-fixtures"), n);
            if (!f.isFile()) { System.out.println("no fixture " + f); continue; }
            try (Engine.Arc arc = Engine.Arc.open(new Engine.FileSrc(f), null)) {
                System.out.println(n + " -> " + arc.format + " files=" + arc.files + " size=" + arc.totalSize);
                assertTrue(arc.format.startsWith("RAR"));
                File tmp = new File(work, "conv-" + n); tmp.mkdirs();
                assertTrue(arc.extract(null, new Engine.FileDest(tmp), "", Engine.OVERWRITE, null).success());
                List<Engine.Item> l = new ArrayList<>(); File[] k = tmp.listFiles(); for (File c : k) Engine.collect(c, "", l);
                Engine.Opts o = new Engine.Opts(); o.format = "7z";
                File out = new File(work, "conv-out-" + n); out.mkdirs();
                Engine.Result r = Engine.create(l, o, Engine.dirFactory(out), "converted.7z", null);
                try (Engine.Arc c2 = Engine.Arc.open(new Engine.FileSrc(new File(out, r.outputs.get(0))), null)) { assertEquals(arc.files, c2.files); assertTrue(c2.test(null).success()); }
            }
        }
    }

    @Test public void levelIsApplied() throws Exception {
        long store = make("7z", null, false, 0, 0).length(), ultra = make("7z", null, false, 0, 9).length();
        System.out.println("7z store=" + store + " ultra=" + ultra);
        assertTrue("level 0 stores (bigger than ultra)", store > ultra + 50_000);
        long zs = make("zip", null, false, 0, 0).length(), zu = make("zip", null, false, 0, 9).length();
        assertTrue("zip store bigger", zs > zu + 50_000);
    }

    @Test public void names() {
        assertTrue(Engine.isArchiveName("a.rar")); assertTrue(Engine.isArchiveName("x.tar.gz")); assertTrue(Engine.isArchiveName("y.7z.001"));
        assertTrue(Engine.isArchiveName("v.part1.rar")); assertFalse(Engine.isArchiveName("y.7z.002")); assertFalse(Engine.isArchiveName("pic.jpg"));
        assertEquals("1.84 GB", Engine.human(1_975_684_956L)); assertEquals("412 MB", Engine.human(432_013_312L)); assertEquals("6 KB", Engine.human(6144));
    }
}
