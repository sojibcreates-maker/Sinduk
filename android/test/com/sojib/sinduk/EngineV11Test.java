package com.sojib.sinduk;

import org.apache.commons.compress.archivers.ar.ArArchiveEntry;
import org.apache.commons.compress.archivers.ar.ArArchiveOutputStream;
import org.apache.commons.compress.archivers.cpio.CpioArchiveEntry;
import org.apache.commons.compress.archivers.cpio.CpioArchiveOutputStream;
import org.apache.commons.compress.archivers.zip.ZipArchiveEntry;
import org.apache.commons.compress.archivers.zip.ZipArchiveOutputStream;
import org.junit.BeforeClass;
import org.junit.Test;

import java.io.*;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.*;
import static org.junit.Assert.*;

/** v1.1 engine features: ZST / LZ4, extract-only formats, edit inside archives, name encodings, repair, checksums, comments, saved passwords. */
public class EngineV11Test {
    static File work, src;

    @BeforeClass public static void setup() throws Exception {
        work = Files.createTempDirectory("sinduk11").toFile();
        src = new File(work, "src/Box"); new File(src, "docs").mkdirs(); new File(src, "empty").mkdirs();
        EngineTest.write(new File(src, "README.md"), "# Sinduk 1.1\nসিন্দুক\n".repeat(300).getBytes(StandardCharsets.UTF_8));
        EngineTest.write(new File(src, "docs/notes.txt"), "notes ".repeat(4000).getBytes(StandardCharsets.UTF_8));
        byte[] bin = new byte[400_000]; new Random(5).nextBytes(bin); EngineTest.write(new File(src, "photo.bin"), bin);
        assertTrue(Engine.init());
    }
    static byte[] read(File f) throws IOException { return Files.readAllBytes(f.toPath()); }
    static List<Engine.Item> items() { List<Engine.Item> l = new ArrayList<>(); Engine.collect(src, "", l); return l; }
    static File make(String fmt, String pw, boolean hidden, String name) throws IOException {
        File out = new File(work, "o-" + System.nanoTime()); out.mkdirs();
        Engine.Opts o = new Engine.Opts(); o.format = fmt; o.password = pw; o.encryptNames = hidden; o.level = 5;
        Engine.create(items(), o, Engine.dirFactory(out), name, null);
        return new File(out, name);
    }
    static File extract(File arc, String pw, String cs) throws IOException {
        File d = new File(work, "x-" + System.nanoTime()); d.mkdirs();
        try (Engine.Arc a = Engine.Arc.open(new Engine.FileSrc(arc), pw, cs)) {
            Engine.Result r = a.extract(null, new Engine.FileDest(d), "", Engine.OVERWRITE, null);
            assertTrue("extract " + r.failedNames, r.success());
        }
        return d;
    }
    static Set<String> paths(File arc, String pw) throws IOException {
        Set<String> s = new TreeSet<>();
        try (Engine.Arc a = Engine.Arc.open(new Engine.FileSrc(arc), pw)) { for (Engine.Entry e : a.entries) s.add(e.path + (e.dir ? "/" : "")); }
        return s;
    }

    // ------------------------------------------------------------ formats
    @Test public void singleZstAndLz4() throws Exception {
        for (String fmt : new String[]{"zst", "lz4"}) {
            File out = new File(work, "single-" + fmt); out.mkdirs();
            List<Engine.Item> one = Collections.singletonList(Engine.Item.of(new File(src, "photo.bin"), "photo.bin"));
            for (int level : new int[]{0, 5, 9}) {
                Engine.Opts o = new Engine.Opts(); o.format = fmt; o.level = level;
                Engine.Result r = Engine.create(one, o, Engine.dirFactory(out), "photo.bin." + fmt, null);
                File f = new File(out, "photo.bin." + fmt);
                try (Engine.Arc a = Engine.Arc.open(new Engine.FileSrc(f), null)) {
                    assertEquals(fmt.toUpperCase(), a.format); assertEquals(1, a.files); assertEquals("photo.bin", a.entries.get(0).path); assertEquals(400_000, a.entries.get(0).size);
                    assertTrue(a.test(null).success());
                }
                assertArrayEquals(read(new File(src, "photo.bin")), read(new File(extract(f, null, null), "photo.bin")));
                System.out.println(fmt + " level " + level + " -> " + r.bytes + " bytes");
            }
            // several files refuse
            Engine.Opts o = new Engine.Opts(); o.format = fmt;
            try { Engine.create(items(), o, Engine.dirFactory(out), "many." + fmt, null); fail("should refuse several files"); } catch (IOException expected) {}
        }
    }

    @Test public void tarZstAndTarLz4() throws Exception {
        for (String fmt : new String[]{"tar.zst", "tar.lz4"}) {
            File f = make(fmt, null, false, "Box." + fmt);
            try (Engine.Arc a = Engine.Arc.open(new Engine.FileSrc(f), null)) { assertEquals(fmt.toUpperCase(), a.format); assertEquals(3, a.files); assertTrue(a.test(null).success()); }
            File d = extract(f, null, null);
            assertArrayEquals(read(new File(src, "photo.bin")), read(new File(d, "Box/photo.bin")));
            assertTrue(new File(d, "Box/empty").isDirectory());
        }
    }

    @Test public void extractOnlyCpioAndDeb() throws Exception {
        File cpio = new File(work, "pack.cpio");
        try (CpioArchiveOutputStream o = new CpioArchiveOutputStream(new FileOutputStream(cpio))) {
            byte[] b = "cpio data".getBytes(StandardCharsets.UTF_8);
            CpioArchiveEntry e = new CpioArchiveEntry("dir/hello.txt"); e.setSize(b.length); e.setMode(0100644); o.putArchiveEntry(e); o.write(b); o.closeArchiveEntry();
        }
        File deb = new File(work, "pkg.deb");
        try (ArArchiveOutputStream o = new ArArchiveOutputStream(new FileOutputStream(deb))) {
            byte[] v = "2.0\n".getBytes(StandardCharsets.UTF_8);
            o.putArchiveEntry(new ArArchiveEntry("debian-binary", v.length)); o.write(v); o.closeArchiveEntry();
            byte[] c = "control".getBytes(StandardCharsets.UTF_8);
            o.putArchiveEntry(new ArArchiveEntry("control.txt", c.length)); o.write(c); o.closeArchiveEntry();
        }
        try (Engine.Arc a = Engine.Arc.open(new Engine.FileSrc(cpio), null)) { assertEquals("CPIO", a.format); assertEquals(1, a.files); }
        assertEquals("cpio data", new String(read(new File(extract(cpio, null, null), "dir/hello.txt")), StandardCharsets.UTF_8));
        try (Engine.Arc a = Engine.Arc.open(new Engine.FileSrc(deb), null)) { assertEquals("DEB", a.format); assertEquals(1, a.files); /* 7-Zip hides the debian-binary marker */ }
        assertEquals("control", new String(read(new File(extract(deb, null, null), "control.txt")), StandardCharsets.UTF_8));
        for (String n : new String[]{"a.dmg", "b.vhd", "c.cpio", "d.rpm", "e.deb", "f.cab", "g.arj", "h.lzh", "i.wim", "j.chm", "k.tar.zst", "l.zst", "m.lz4", "n.tar.lz4", "o.squashfs", "p.xar", "q.msi"})
            assertTrue(n, Engine.isArchiveName(n));
        assertFalse(Engine.isArchiveName("app.apk"));
    }

    // ------------------------------------------------------------ edit inside archives
    void editRoundTrip(String fmt, String pw, boolean hidden) throws Exception {
        File f = make(fmt, pw, hidden, "Box." + fmt);
        File extra = new File(work, "extra-" + System.nanoTime()); EngineTest.write(new File(extra, "new.txt"), "added later".getBytes(StandardCharsets.UTF_8));
        EngineTest.write(new File(extra, "pics/a.jpg"), new byte[]{1, 2, 3});
        List<Engine.Item> add = new ArrayList<>(); Engine.collect(new File(extra, "new.txt"), "Box/docs", add); Engine.collect(new File(extra, "pics"), "Box", add);
        List<Engine.Edit> ops = Arrays.asList(Engine.Edit.add(add), Engine.Edit.delete("Box/photo.bin"), Engine.Edit.rename("Box/README.md", "READ-ME.md"),
                Engine.Edit.mkdir("Box/new folder"), Engine.Edit.rename("Box/pics", "images"));
        final long[] last = {0}; final long[] tot = {0};
        Engine.Prog p = new Engine.NoProg() { public void total(long b) { tot[0] = b; } public void done(long b) { last[0] = Math.max(last[0], b); } };
        Engine.edit(f, pw, null, ops, new File(work, "edit-" + System.nanoTime()), p);
        assertTrue("progress reported", last[0] > 0 && tot[0] > 0);
        Set<String> ps = paths(f, pw);
        System.out.println(fmt + " edited: " + ps);
        assertTrue(ps.contains("Box/docs/new.txt")); assertTrue(ps.contains("Box/images/a.jpg")); assertTrue(ps.contains("Box/READ-ME.md"));
        assertTrue(ps.contains("Box/new folder/")); assertTrue(ps.contains("Box/empty/"));
        assertFalse(ps.contains("Box/photo.bin")); assertFalse(ps.contains("Box/README.md")); assertFalse(ps.contains("Box/pics/a.jpg"));
        File d = extract(f, pw, null);
        assertEquals("added later", new String(read(new File(d, "Box/docs/new.txt")), StandardCharsets.UTF_8));
        assertArrayEquals(read(new File(src, "README.md")), read(new File(d, "Box/READ-ME.md")));
        if (pw != null) try { Engine.Arc a = Engine.Arc.open(new Engine.FileSrc(f), null); if (hidden) fail("names must stay hidden"); a.close(); } catch (Engine.NeedPassword e) { assertTrue(hidden); }
        if (hidden) try (Engine.Arc a = Engine.Arc.open(new Engine.FileSrc(f), pw)) { assertTrue(a.headersEncrypted); }
        if (pw != null && !hidden) try (Engine.Arc a = Engine.Arc.open(new Engine.FileSrc(f), pw)) { assertTrue(a.anyEncrypted); }
        assertFalse(new File(f.getParentFile(), "." + f.getName() + ".sinduk-new").exists());
    }
    @Test public void edit7z() throws Exception { editRoundTrip("7z", null, false); editRoundTrip("7z", "pw-7z", true); }
    @Test public void editZip() throws Exception { editRoundTrip("zip", null, false); editRoundTrip("zip", "pw-zip", false); }
    @Test public void editTarFamily() throws Exception { for (String f : new String[]{"tar", "tar.gz", "tar.xz", "tar.bz2", "tar.zst", "tar.lz4"}) editRoundTrip(f, null, false); }
    @Test public void editRefusals() throws Exception {
        File f = make("zip", null, false, "Refuse.zip");
        try { Engine.edit(f, null, null, Collections.singletonList(Engine.Edit.rename("Box/README.md", "docs")), new File(work, "e1"), null); fail("rename onto existing"); } catch (IOException expected) {}
        try { Engine.edit(f, null, null, Collections.singletonList(Engine.Edit.delete("Box/nothing")), new File(work, "e2"), null); fail("delete missing"); } catch (IOException expected) {}
        assertEquals(paths(make("zip", null, false, "Refuse2.zip"), null), paths(f, null)); // untouched after failures
        File rar = new File(System.getProperty("fixtures"), "rar5.rar");
        File copy = new File(work, "copy.rar"); Files.copy(rar.toPath(), copy.toPath());
        try { Engine.edit(copy, null, null, Collections.singletonList(Engine.Edit.mkdir("x")), new File(work, "e3"), null); fail("rar is read-only"); } catch (IOException e) { assertTrue(e.getMessage(), e.getMessage().contains("can't be changed")); }
    }

    // ------------------------------------------------------------ name encodings
    static File legacyZip(String name, String cs, String[] names) throws IOException {
        File f = new File(work, name);
        try (ZipArchiveOutputStream z = new ZipArchiveOutputStream(f)) {
            z.setEncoding(cs); z.setUseLanguageEncodingFlag(false); z.setCreateUnicodeExtraFields(ZipArchiveOutputStream.UnicodeExtraFieldPolicy.NEVER);
            for (String n : names) { ZipArchiveEntry e = new ZipArchiveEntry(n); byte[] b = ("content of " + n).getBytes(StandardCharsets.UTF_8); e.setSize(b.length); z.putArchiveEntry(e); z.write(b); z.closeArchiveEntry(); }
        }
        return f;
    }
    void checkNames(File zip, String cs, String[] names, String expectCs) throws IOException {
        try (Engine.Arc a = Engine.Arc.open(new Engine.FileSrc(zip), null, cs)) {
            Set<String> got = new TreeSet<>(); for (Engine.Entry e : a.entries) if (!e.dir) got.add(e.path);
            assertEquals(zip.getName() + " via " + cs, new TreeSet<>(Arrays.asList(names)), got);
            assertEquals(expectCs, a.nameCharset);
        }
        File d = extract(zip, null, cs);
        for (String n : names) assertEquals("content of " + n, new String(read(new File(d, n)), StandardCharsets.UTF_8));
    }
    @Test public void zipNameEncodings() throws Exception {
        String[] zh = {"文档/中文文件.txt", "报告.txt", "a.txt"}, ja = {"テスト/ファイル.txt", "データ.txt"}, ru866 = {"Привет/документ.txt", "Отчет.txt"}, ru1251 = {"Документы/письмо.txt", "Заметки.txt"};
        File fzh = legacyZip("zh.zip", "GBK", zh), fja = legacyZip("ja.zip", "Shift_JIS", ja), f866 = legacyZip("ru866.zip", "CP866", ru866), f1251 = legacyZip("ru1251.zip", "windows-1251", ru1251);
        checkNames(fzh, "GBK", zh, "GBK"); checkNames(fja, "Shift_JIS", ja, "Shift_JIS"); checkNames(f866, "CP866", ru866, "CP866"); checkNames(f1251, "windows-1251", ru1251, "windows-1251");
        checkNames(fzh, "auto", zh, "GBK"); checkNames(fja, "auto", ja, "Shift_JIS"); checkNames(f866, "auto", ru866, "CP866"); checkNames(f1251, null, ru1251, "windows-1251");
        String[] u = {"বাংলা/ফাইল.txt", "plain.txt"};
        checkNames(legacyZip("utf8-noflag.zip", "UTF-8", u), "auto", u, "UTF-8");
        // flagged UTF-8 zips are left alone
        File flagged = make("zip", null, false, "flagged.zip");
        try (Engine.Arc a = Engine.Arc.open(new Engine.FileSrc(flagged), null, "GBK")) { assertNull(a.nameCharset); }
    }

    // ------------------------------------------------------------ repair
    @Test public void repairTruncatedZipAndTarGz() throws Exception {
        File z = make("zip", null, false, "Broken.zip");
        byte[] all = read(z); File cut = new File(work, "Broken-cut.zip");
        try (FileOutputStream o = new FileOutputStream(cut)) { o.write(all, 0, all.length - 300); } // central directory gone
        boolean opened; try { Engine.Arc.open(new Engine.FileSrc(cut), null).close(); opened = true; } catch (IOException e) { opened = false; }
        File d = new File(work, "Broken_repaired"); d.mkdirs();
        Engine.Result r = Engine.salvage(new Engine.FileSrc(cut), null, new Engine.FileDest(d), null);
        System.out.println("zip salvage opened=" + opened + " ok=" + r.ok + " failed=" + r.failed + " " + r.failedNames);
        assertEquals(3, r.ok);
        assertArrayEquals(read(new File(src, "photo.bin")), read(new File(d, "Box/photo.bin")));

        File t = make("tar.gz", null, false, "Broken.tar.gz");
        byte[] tb = read(t); File tcut = new File(work, "Broken-cut.tar.gz");
        try (FileOutputStream o = new FileOutputStream(tcut)) { o.write(tb, 0, tb.length * 2 / 3); }
        File d2 = new File(work, "Broken_tar_repaired"); d2.mkdirs();
        Engine.Result r2 = Engine.salvage(new Engine.FileSrc(tcut), null, new Engine.FileDest(d2), null);
        System.out.println("tar.gz salvage ok=" + r2.ok + " failed=" + r2.failed + " " + r2.failedNames);
        assertTrue(r2.ok >= 1); assertTrue(r2.failed >= 1);

        // a 7z with damaged data: salvage keeps what is readable and reports the rest
        File s7 = make("7z", null, false, "Broken.7z");
        byte[] sb = read(s7); for (int i = 200; i < 260; i++) sb[i] ^= 0x5A;
        File s7b = new File(work, "Broken-bad.7z"); Files.write(s7b.toPath(), sb);
        File d3 = new File(work, "Broken_7z_repaired"); d3.mkdirs();
        Engine.Result r3 = Engine.salvage(new Engine.FileSrc(s7b), null, new Engine.FileDest(d3), null);
        System.out.println("7z salvage ok=" + r3.ok + " failed=" + r3.failed);
        assertTrue(r3.failed >= 1);
    }

    // ------------------------------------------------------------ checksums, comments, passwords
    @Test public void checksums() throws Exception {
        String[] h = Engine.hashes(new ByteArrayInputStream("abc".getBytes(StandardCharsets.US_ASCII)), null);
        assertEquals("352441C2", h[0]);
        assertEquals("900150983cd24fb0d6963f7d28e17f72", h[1]);
        assertEquals("a9993e364706816aba3e25717850c26c9cd0d89d", h[2]);
        assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", h[3]);
        String[] e = Engine.hashes(new ByteArrayInputStream(new byte[0]), null);
        assertEquals("00000000", e[0]); assertEquals("e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855", e[3]);
    }
    @Test public void zipComment() throws Exception {
        File z = make("zip", null, false, "Commented.zip");
        assertEquals("", Engine.zipComment(z));
        Engine.setZipComment(z, "Sinduk মন্তব্য\nline 2");
        assertEquals("Sinduk মন্তব্য\nline 2", Engine.zipComment(z));
        try (Engine.Arc a = Engine.Arc.open(new Engine.FileSrc(z), null)) { assertEquals(3, a.files); assertTrue(a.test(null).success()); }
        Engine.edit(z, null, null, Collections.singletonList(Engine.Edit.mkdir("Box/kept")), new File(work, "ec"), null);
        assertEquals("comment survives edit", "Sinduk মন্তব্য\nline 2", Engine.zipComment(z));
    }
    @Test public void savedPasswordsAreTried() throws Exception {
        File a = make("7z", "right-one", true, "Locked.7z"), b = make("zip", "zip-pw", false, "Locked.zip"), c = make("7z", "solid-pw", false, "Locked2.7z");
        List<String> saved = Arrays.asList("nope", "zip-pw", "right-one", "solid-pw");
        assertEquals("right-one", Engine.findPassword(new Engine.FileSrc(a), null, saved));
        assertEquals("zip-pw", Engine.findPassword(new Engine.FileSrc(b), null, saved));
        assertEquals("solid-pw", Engine.findPassword(new Engine.FileSrc(c), null, saved));
        assertNull(Engine.findPassword(new Engine.FileSrc(a), null, Arrays.asList("x", "y")));
    }

    // ------------------------------------------------------------ file manager operations
    @Test public void fileOps() throws Exception {
        File a = new File(work, "fm/a"), b = new File(work, "fm/b"); a.mkdirs(); b.mkdirs();
        EngineTest.write(new File(a, "one.txt"), "1".getBytes()); EngineTest.write(new File(a, "sub/two.txt"), "22".getBytes());
        EngineTest.write(new File(b, "one.txt"), "old".getBytes());
        Engine.Result r = FileOps.transfer(Arrays.asList(new File(a, "one.txt"), new File(a, "sub")), b, false, Engine.KEEP_BOTH, null);
        assertTrue(new File(b, "one (2).txt").isFile()); assertEquals("old", new String(read(new File(b, "one.txt")))); assertTrue(new File(b, "sub/two.txt").isFile());
        FileOps.transfer(Collections.singletonList(new File(a, "one.txt")), b, false, Engine.OVERWRITE, null);
        assertEquals("1", new String(read(new File(b, "one.txt"))));
        File c = new File(work, "fm/c"); c.mkdirs();
        FileOps.transfer(Collections.singletonList(new File(a, "sub")), c, true, Engine.KEEP_BOTH, null);
        assertFalse(new File(a, "sub").exists()); assertTrue(new File(c, "sub/two.txt").isFile());
        try { FileOps.transfer(Collections.singletonList(c), new File(c, "sub"), false, Engine.KEEP_BOTH, null); fail("folder into itself"); } catch (IOException expected) {}
        FileOps.Stat st = FileOps.stat(b, null); assertEquals(3, st.files); assertEquals(1, st.folders);
        r = FileOps.delete(Arrays.asList(b, c), null);
        assertFalse(b.exists()); assertFalse(c.exists()); assertEquals(4, r.ok);
        File v = new File(work, "vols"); v.mkdirs();
        for (String n : new String[]{"x.part1.rar", "x.part2.rar", "x.part3.rar", "y.7z.001", "y.7z.002", "z.zip", "z.z01"}) EngineTest.write(new File(v, n), new byte[1]);
        assertEquals(3, FileOps.volumesOf(new File(v, "x.part1.rar")).size()); assertEquals(2, FileOps.volumesOf(new File(v, "y.7z.001")).size()); assertEquals(2, FileOps.volumesOf(new File(v, "z.zip")).size());
    }
}
