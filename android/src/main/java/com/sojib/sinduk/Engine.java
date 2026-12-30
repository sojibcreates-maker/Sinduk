package com.sojib.sinduk;

import net.sf.sevenzipjbinding.*;
import net.sf.sevenzipjbinding.impl.OutItemFactory;
import org.apache.commons.compress.archivers.tar.TarArchiveEntry;
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream;
import org.apache.commons.compress.archivers.tar.TarArchiveOutputStream;
import org.apache.commons.compress.compressors.bzip2.BZip2CompressorInputStream;
import org.apache.commons.compress.compressors.bzip2.BZip2CompressorOutputStream;
import org.apache.commons.compress.compressors.gzip.GzipCompressorInputStream;
import org.apache.commons.compress.compressors.gzip.GzipCompressorOutputStream;
import org.apache.commons.compress.compressors.gzip.GzipParameters;
import org.apache.commons.compress.compressors.xz.XZCompressorInputStream;
import org.apache.commons.compress.compressors.xz.XZCompressorOutputStream;
import org.apache.commons.compress.compressors.lz4.BlockLZ4CompressorOutputStream;
import org.apache.commons.compress.compressors.lz4.FramedLZ4CompressorInputStream;
import org.apache.commons.compress.compressors.lz4.FramedLZ4CompressorOutputStream;
import org.apache.commons.compress.archivers.zip.ZipArchiveEntry;
import org.apache.commons.compress.archivers.zip.ZipArchiveInputStream;
import org.apache.commons.compress.archivers.zip.ZipFile;
import org.apache.commons.compress.archivers.zip.UnicodePathExtraField;
import com.github.luben.zstd.ZstdInputStream;
import com.github.luben.zstd.ZstdOutputStream;
import net.lingala.zip4j.io.outputstream.ZipOutputStream;
import net.lingala.zip4j.model.ZipParameters;
import net.lingala.zip4j.model.enums.AesKeyStrength;
import net.lingala.zip4j.model.enums.CompressionLevel;
import net.lingala.zip4j.model.enums.CompressionMethod;
import net.lingala.zip4j.model.enums.EncryptionMethod;

import java.io.*;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.*;
import java.security.MessageDigest;
import java.util.zip.CRC32;
import java.util.*;

/**
 * Sinduk archive engine. Pure Java (no android.*) so it runs in JVM tests.
 * Reading: 7-Zip-JBinding (RAR, RAR5, 7z, ZIP, ISO, CAB, ...) and Commons Compress for TAR.GZ/XZ/BZ2 streams.
 * Writing: 7z via 7-Zip-JBinding, ZIP via zip4j (AES-256), TAR family via Commons Compress + xz-java.
 */
public final class Engine {
    private Engine() {}

    static volatile boolean ready; static volatile String initError;

    /** Loads the native 7-Zip library (Android .so first, then the desktop platform jar used by tests). */
    public static synchronized boolean init() {
        if (ready) return true;
        try { System.loadLibrary("7-Zip-JBinding"); SevenZip.initLoadedLibraries(); ready = true; return true; } catch (Throwable t) { initError = String.valueOf(t); }
        try { SevenZip.initSevenZipFromPlatformJAR(); ready = true; initError = null; } catch (Throwable t) { initError = String.valueOf(t); }
        return ready;
    }

    // ------------------------------------------------------------------ progress
    public interface Prog {
        void total(long bytes);
        void done(long bytes);
        /** state: 0 started, 1 ok, 2 failed */
        void file(String path, long size, int state);
        boolean cancelled();
        void pauseGate();
    }
    public static class NoProg implements Prog {
        public void total(long b) {} public void done(long b) {} public void file(String p, long s, int st) {}
        public boolean cancelled() { return false; } public void pauseGate() {}
    }
    public static final class Cancelled extends IOException { public Cancelled() { super("Cancelled"); } }
    public static final class NeedPassword extends IOException { public final boolean wrong; public NeedPassword(boolean wrong) { super(wrong ? "Wrong password" : "Password needed"); this.wrong = wrong; } }

    static void check(Prog p) throws SevenZipException {
        if (p == null) return;
        p.pauseGate();
        if (p.cancelled()) throw new SevenZipException("Cancelled");
    }

    // ------------------------------------------------------------------ sources
    /** Something an archive can be read from. */
    public abstract static class Src {
        public abstract String name();
        public abstract long length();
        public abstract FileChannel channel() throws IOException;
        public File file() { return null; }
        public InputStream stream() throws IOException { return java.nio.channels.Channels.newInputStream(channel()); }
    }
    public static final class FileSrc extends Src {
        final File f; public FileSrc(File f) { this.f = f; }
        public String name() { return f.getName(); }
        public long length() { return f.length(); }
        public FileChannel channel() throws IOException { return new RandomAccessFile(f, "r").getChannel(); }
        public File file() { return f; }
        public InputStream stream() throws IOException { return new FileInputStream(f); }
    }
    /** Seekable 7-Zip stream on a FileChannel (positional reads, works for file descriptors from Android providers). */
    static final class ChanIn implements IInStream {
        final FileChannel ch; long pos; final long len;
        ChanIn(FileChannel ch) throws IOException { this.ch = ch; this.len = ch.size(); }
        public synchronized long seek(long off, int org) {
            pos = org == SEEK_SET ? off : org == SEEK_CUR ? pos + off : len + off; return pos;
        }
        public synchronized int read(byte[] b) throws SevenZipException {
            if (pos >= len) return 0;
            try { int n = ch.read(ByteBuffer.wrap(b), pos); if (n <= 0) return 0; pos += n; return n; }
            catch (IOException e) { throw new SevenZipException("Read error", e); }
        }
        public void close() throws IOException { ch.close(); }
    }
    /** Several files (.001, .002, ...) read as one stream. */
    static final class JoinedIn implements IInStream {
        final List<FileChannel> chs = new ArrayList<>(); final long[] starts; final long len; long pos;
        JoinedIn(List<File> files) throws IOException {
            starts = new long[files.size()]; long s = 0;
            for (int i = 0; i < files.size(); i++) { starts[i] = s; FileChannel c = new RandomAccessFile(files.get(i), "r").getChannel(); chs.add(c); s += c.size(); }
            len = s;
        }
        public synchronized long seek(long off, int org) { pos = org == SEEK_SET ? off : org == SEEK_CUR ? pos + off : len + off; return pos; }
        public synchronized int read(byte[] b) throws SevenZipException {
            if (pos >= len) return 0;
            int v = starts.length - 1; while (v > 0 && starts[v] > pos) v--;
            try {
                long inVol = pos - starts[v]; FileChannel c = chs.get(v);
                int want = (int) Math.min(b.length, c.size() - inVol);
                int n = c.read(ByteBuffer.wrap(b, 0, want), inVol); if (n <= 0) return 0; pos += n; return n;
            } catch (IOException e) { throw new SevenZipException("Read error", e); }
        }
        InputStream asStream() {
            return new InputStream() {
                public int read() throws IOException { byte[] one = new byte[1]; int n = read(one, 0, 1); return n <= 0 ? -1 : one[0] & 255; }
                public int read(byte[] b, int o, int l) throws IOException { byte[] t = new byte[l]; int n = JoinedIn.this.read(t); if (n == 0) return -1; System.arraycopy(t, 0, b, o, n); return n; }
            };
        }
        public void close() throws IOException { for (FileChannel c : chs) c.close(); }
    }

    /** Lists name.001, name.002 ... next to a .001 file (null when f is not a numbered volume). */
    static List<File> numberedVolumes(File f) {
        if (f == null) return null;
        String n = f.getName();
        if (!n.matches("(?i).+\\.0*1$") || n.toLowerCase(Locale.ROOT).matches(".+\\.r0*1$")) return null;
        int dot = n.lastIndexOf('.'); String base = n.substring(0, dot); int width = n.length() - dot - 1;
        List<File> out = new ArrayList<>();
        for (int i = 1; i < 100000; i++) {
            File v = new File(f.getParentFile(), base + "." + String.format(Locale.ROOT, "%0" + width + "d", i));
            if (!v.isFile()) break; out.add(v);
        }
        return out.isEmpty() ? null : out;
    }

    // ------------------------------------------------------------------ model
    public static final class Entry {
        public int index; public String path; public boolean dir, encrypted;
        public long size, packed = -1, mtime; public Integer crc; public String method;
        public String name() { int i = path.lastIndexOf('/'); return i < 0 ? path : path.substring(i + 1); }
    }
    public static final class Result {
        public int ok, failed, skipped; public long bytes; public boolean wrongPassword; public final List<String> failedNames = new ArrayList<>();
        public final List<String> outputs = new ArrayList<>();
        public final Set<String> okPaths = new HashSet<>();
        public boolean success() { return failed == 0 && !wrongPassword; }
    }

    /** Where extracted files go. Paths use '/'. */
    public interface Dest {
        OutputStream create(String rel, long mtime) throws IOException;
        void mkdir(String rel) throws IOException;
        boolean exists(String rel);
        void delete(String rel);
    }
    public static final class FileDest implements Dest {
        public final File root; public FileDest(File root) { this.root = root; }
        File f(String rel) throws IOException {
            File f = new File(root, rel);
            String r = root.getCanonicalPath(), c = f.getCanonicalPath();
            if (!c.equals(r) && !c.startsWith(r + File.separator)) throw new IOException("Unsafe path: " + rel);
            return f;
        }
        public OutputStream create(String rel, long mtime) throws IOException {
            final File f = f(rel); File p = f.getParentFile(); if (p != null && !p.isDirectory() && !p.mkdirs()) throw new IOException("Cannot create " + p);
            return new FilterOutputStream(new FileOutputStream(f)) {
                public void write(byte[] b, int o, int l) throws IOException { out.write(b, o, l); }
                public void close() throws IOException { super.close(); if (mtime > 0) f.setLastModified(mtime); }
            };
        }
        public void mkdir(String rel) throws IOException { File f = f(rel); if (!f.isDirectory() && !f.mkdirs()) throw new IOException("Cannot create " + f); }
        public boolean exists(String rel) { return new File(root, rel).exists(); }
        public void delete(String rel) { new File(root, rel).delete(); }
    }
    public static final int OVERWRITE = 0, SKIP = 1, KEEP_BOTH = 2;

    static String cleanPath(String p) {
        if (p == null) return "";
        p = p.replace('\\', '/');
        StringBuilder sb = new StringBuilder();
        for (String s : p.split("/")) {
            if (s.isEmpty() || s.equals(".") || s.equals("..")) continue;
            if (sb.length() > 0) sb.append('/');
            sb.append(s.replace(":", "_"));
        }
        return sb.toString();
    }
    static String uniqueName(Dest d, String rel) {
        if (!d.exists(rel)) return rel;
        int slash = rel.lastIndexOf('/'); String dir = slash < 0 ? "" : rel.substring(0, slash + 1), n = rel.substring(slash + 1);
        int dot = n.lastIndexOf('.'); String b = dot > 0 ? n.substring(0, dot) : n, e = dot > 0 ? n.substring(dot) : "";
        for (int i = 1; ; i++) { String c = dir + b + " (" + i + ")" + e; if (!d.exists(c)) return c; }
    }

    // ------------------------------------------------------------------ reading
    public static final class Arc implements Closeable {
        public String format = "?"; public boolean solid, anyEncrypted, headersEncrypted, multiVolume; public long phySize, totalSize, packedTotal = -1;
        public int files, folders; public String comment, method;
        public final List<Entry> entries = new ArrayList<>();
        public final String name;
        IInArchive in; Closeable inStream; String password; final Src src; int cc; // 0 = 7-Zip, 1 gz, 2 xz, 3 bz2, 4 plain tar
        List<File> vols; String effName;
        final List<Closeable> extra = new ArrayList<>();

        Arc(Src s) { src = s; name = s.name(); }
        public String password() { return password; }
        public void setPassword(String pw) { password = pw; }

        public static Arc open(Src s, String pw) throws IOException { return open(s, pw, null); }
        /** charset: ZIP file name encoding for names without the UTF-8 flag (null or "auto" = detect). */
        public static Arc open(Src s, String pw, String charset) throws IOException {
            Arc a = new Arc(s); a.password = pw;
            a.vols = numberedVolumes(s.file());
            a.effName = a.vols != null ? s.name().substring(0, s.name().lastIndexOf('.')) : s.name();
            a.multiVolume = a.vols != null && a.vols.size() > 1;
            a.cc = streamCode(a.effName);
            if (a.cc >= 7) { a.listSingle(); return a; }
            if (a.cc != 0) { a.listTar(); return a; }
            if (!init()) throw new IOException("7-Zip engine unavailable: " + initError);
            a.open7();
            if ("ZIP".equals(a.format) && a.vols == null) a.fixZipNames(charset);
            return a;
        }

        InputStream tarStream() throws IOException {
            InputStream raw = new BufferedInputStream(vols != null ? new JoinedIn(vols).asStream() : src.stream(), 1 << 16);
            switch (cc) {
                case 1: return new GzipCompressorInputStream(raw, true);
                case 2: return new XZCompressorInputStream(raw);
                case 3: return new BZip2CompressorInputStream(raw, true);
                case 5: case 7: return new BufferedInputStream(new ZstdInputStream(raw), 1 << 16);
                case 6: case 8: return new FramedLZ4CompressorInputStream(raw, true);
                default: return raw;
            }
        }
        void listTar() throws IOException {
            format = cc == 1 ? "TAR.GZ" : cc == 2 ? "TAR.XZ" : cc == 3 ? "TAR.BZ2" : cc == 5 ? "TAR.ZST" : cc == 6 ? "TAR.LZ4" : "TAR"; solid = cc != 4;
            phySize = 0; if (vols != null) for (File v : vols) phySize += v.length(); else phySize = src.length();
            method = cc == 1 ? "Deflate" : cc == 2 ? "LZMA2" : cc == 3 ? "BZip2" : cc == 5 ? "Zstandard" : cc == 6 ? "LZ4" : "Store";
            try (TarArchiveInputStream t = new TarArchiveInputStream(tarStream(), "UTF-8")) {
                TarArchiveEntry te; int i = 0;
                while ((te = t.getNextTarEntry()) != null) {
                    Entry e = new Entry(); e.index = i++; e.path = cleanPath(te.getName()); e.dir = te.isDirectory(); e.size = te.getSize(); e.mtime = te.getModTime().getTime();
                    if (e.path.isEmpty()) continue; add(e);
                }
            }
            packedTotal = phySize;
        }
        /** A single compressed file (.zst / .lz4): one entry, size counted by decompressing when small enough. */
        void listSingle() throws IOException {
            format = cc == 7 ? "ZST" : "LZ4"; method = cc == 7 ? "Zstandard" : "LZ4";
            phySize = 0; if (vols != null) for (File v : vols) phySize += v.length(); else phySize = src.length();
            Entry e = new Entry(); e.index = 0; String n = effName; int d = n.lastIndexOf('.'); e.path = cleanPath(d > 0 ? n.substring(0, d) : n + "_");
            e.mtime = src.file() != null ? src.file().lastModified() : 0;
            if (phySize <= (256L << 20)) {
                try (InputStream in = tarStream()) { byte[] b = new byte[1 << 16]; long t = 0; int k; while ((k = in.read(b)) > 0) t += k; e.size = t; }
            }
            e.packed = phySize; add(e); packedTotal = phySize;
        }

        /** Name encoding actually used for ZIP names without the UTF-8 flag (null = 7-Zip's own decoding). */
        public String nameCharset;
        /**
         * 7-Zip decodes ZIP names that lack the UTF-8 flag with the DOS code page, which garbles Chinese, Japanese,
         * Russian... names. Re-reads the raw names from the central directory (same order as 7-Zip's items) and
         * decodes them with the chosen charset, or a detected one.
         */
        void fixZipNames(String charset) {
            if (charset != null && (charset.isEmpty() || charset.equals("7z"))) return;
            try (ZipFile z = new ZipFile(src.channel(), name, "CP437", false)) {
                List<ZipArchiveEntry> l = Collections.list(z.getEntries());
                if (l.size() != in.getNumberOfItems()) return;
                List<byte[]> raws = new ArrayList<>();
                for (ZipArchiveEntry ze : l) if (needsDecode(ze)) raws.add(ze.getRawName());
                if (raws.isEmpty()) return;
                String cs = charset == null || charset.equals("auto") ? detectCharset(raws) : charset;
                if (cs == null || !Charset.isSupported(cs)) return;
                Map<Integer, Entry> map = indexMap();
                for (int i = 0; i < l.size(); i++) {
                    ZipArchiveEntry ze = l.get(i); Entry e = map.get(i);
                    if (e == null || !needsDecode(ze)) continue;
                    String p = cleanPath(new String(ze.getRawName(), cs));
                    if (!p.isEmpty()) e.path = p;
                }
                nameCharset = cs;
            } catch (Throwable ignore) {}
        }
        static boolean needsDecode(ZipArchiveEntry ze) {
            if (ze.getGeneralPurposeBit().usesUTF8ForNames()) return false;
            if (ze.getExtraField(UnicodePathExtraField.UPATH_ID) != null) return false;
            byte[] r = ze.getRawName(); if (r == null) return false;
            for (byte b : r) if (b < 0) return true;
            return false;
        }

        void add(Entry e) { entries.add(e); if (e.dir) folders++; else { files++; totalSize += e.size; } if (e.encrypted) anyEncrypted = true; }

        final class OpenCb implements IArchiveOpenCallback, ICryptoGetTextPassword, IArchiveOpenVolumeCallback {
            boolean asked, joined; String volName;
            public void setTotal(Long a, Long b) {} public void setCompleted(Long a, Long b) {}
            public String cryptoGetTextPassword() throws SevenZipException { asked = true; if (password == null) throw new SevenZipException("password"); return password; }
            public Object getProperty(PropID id) { return id == PropID.NAME ? volName : null; }
            public IInStream getStream(String fn) throws SevenZipException {
                File base = src.file(); if (base == null || joined) return null;
                try {
                    File f = new File(fn); if (!f.isAbsolute()) f = new File(base.getParentFile(), fn);
                    if (!f.isFile()) return null;
                    volName = f.getAbsolutePath();
                    RandomAccessFile r = new RandomAccessFile(f, "r"); extra.add(r); multiVolume |= !f.equals(base);
                    return new ChanIn(r.getChannel());
                } catch (IOException e) { return null; }
            }
        }

        void open7() throws IOException {
            IInStream st;
            if (vols != null && vols.size() > 0) { JoinedIn j = new JoinedIn(vols); st = j; inStream = j; multiVolume = vols.size() > 1; phySize = j.len; }
            else { ChanIn c = new ChanIn(src.channel()); st = c; inStream = c; phySize = c.len; }
            OpenCb cb = new OpenCb(); cb.volName = vols != null ? new File(src.file().getParentFile(), effName).getAbsolutePath() : src.file() != null ? src.file().getAbsolutePath() : src.name();
            cb.joined = vols != null;
            try { in = SevenZip.openInArchive(null, st, cb); }
            catch (SevenZipException e) {
                closeQuiet();
                if (cb.asked) throw new NeedPassword(password != null);
                throw new IOException("Cannot open " + src.name() + ": not an archive or damaged", e);
            }
            headersEncrypted = cb.asked;
            ArchiveFormat f = null; try { f = in.getArchiveFormat(); } catch (Throwable ignore) {}
            format = f != null ? fmtName(f) : extFormat(effName);
            if (format.equals("AR") && effName.toLowerCase(Locale.ROOT).endsWith(".deb")) format = "DEB";
            Object so = in.getArchiveProperty(PropID.SOLID); solid = Boolean.TRUE.equals(so);
            try { comment = in.getStringArchiveProperty(PropID.COMMENT); } catch (Throwable ignore) {}
            int n = in.getNumberOfItems(); long packed = 0; boolean havePacked = false;
            for (int i = 0; i < n; i++) {
                Entry e = new Entry(); e.index = i;
                String p = in.getStringProperty(i, PropID.PATH);
                if (p == null || p.isEmpty()) { String nm = effName; int d = nm.lastIndexOf('.'); p = d > 0 ? nm.substring(0, d) : nm + "_"; }
                e.path = cleanPath(p);
                e.dir = Boolean.TRUE.equals(in.getProperty(i, PropID.IS_FOLDER));
                Object sz = in.getProperty(i, PropID.SIZE); e.size = sz instanceof Number ? ((Number) sz).longValue() : 0;
                Object pk = in.getProperty(i, PropID.PACKED_SIZE); if (pk instanceof Number) { e.packed = ((Number) pk).longValue(); packed += e.packed; havePacked = true; }
                Object mt = in.getProperty(i, PropID.LAST_MODIFICATION_TIME); if (mt instanceof Date) e.mtime = ((Date) mt).getTime();
                e.encrypted = Boolean.TRUE.equals(in.getProperty(i, PropID.ENCRYPTED));
                Object crc = in.getProperty(i, PropID.CRC); if (crc instanceof Integer) e.crc = (Integer) crc;
                try { e.method = in.getStringProperty(i, PropID.METHOD); } catch (Throwable ignore) {}
                if (method == null && e.method != null && !e.dir) method = e.method;
                if (e.path.isEmpty()) continue;
                add(e);
            }
            packedTotal = havePacked && packed > 0 ? packed : phySize;
            if (format.equals("RAR5") || format.equals("RAR")) { /* keep */ }
        }

        static String fmtName(ArchiveFormat f) {
            switch (f) {
                case SEVEN_ZIP: return "7Z"; case ZIP: return "ZIP"; case RAR: return "RAR"; case RAR5: return "RAR5"; case TAR: return "TAR";
                case GZIP: return "GZ"; case BZIP2: return "BZ2"; case ISO: return "ISO"; case UDF: return "UDF"; case CAB: return "CAB"; case LZMA: return "LZMA";
                case SPLIT: return "SPLIT"; case CHM: return "CHM"; case NSIS: return "NSIS"; case HFS: return "HFS"; case LZH: return "LZH"; case ARJ: return "ARJ";
                case CPIO: return "CPIO"; case RPM: return "RPM"; case AR: return "AR"; case WIM: return "WIM"; case XAR: return "XAR"; case FAT: return "FAT"; case NTFS: return "NTFS"; case Z: return "Z";
                default: return f.name().replace('_', ' ');
            }
        }

        /** Format label from the file extension when 7-Zip-JBinding has no enum value for it (DMG, VHD, ...). */
        static String extFormat(String n) {
            String e = n.toLowerCase(Locale.ROOT); int d = e.lastIndexOf('.'); e = d < 0 ? "" : e.substring(d + 1);
            if (e.equals("deb")) return "DEB"; if (e.equals("msi")) return "MSI"; if (e.equals("squashfs")) return "SquashFS";
            return e.isEmpty() ? "?" : e.toUpperCase(Locale.ROOT);
        }

        Entry byIndex(int idx) { for (Entry e : entries) if (e.index == idx) return e; return null; }
        Map<Integer, Entry> indexMap() { Map<Integer, Entry> m = new HashMap<>(); for (Entry e : entries) m.put(e.index, e); return m; }

        /** Paths of the selected entries plus every entry below selected folders. */
        public int[] expand(Collection<String> paths) {
            List<Integer> out = new ArrayList<>();
            for (Entry e : entries) for (String p : paths) if (e.path.equals(p) || e.path.startsWith(p + "/")) { out.add(e.index); break; }
            int[] r = new int[out.size()]; for (int i = 0; i < r.length; i++) r[i] = out.get(i); Arrays.sort(r); return r;
        }

        /** Extract. idx null = all. strip = folder prefix removed from paths (e.g. "release/"). */
        public Result extract(int[] idx, Dest dest, String strip, int overwrite, Prog p) throws IOException {
            return run(idx, dest, strip == null ? "" : strip, overwrite, p, false);
        }
        public Result test(Prog p) throws IOException { return run(null, null, "", OVERWRITE, p, true); }

        Result run(int[] idx, Dest dest, String strip, int overwrite, Prog p, boolean test) throws IOException {
            if (p == null) p = new NoProg();
            Result r = new Result();
            long total = 0; Set<Integer> sel = null;
            if (idx != null) { sel = new HashSet<>(); for (int i : idx) sel.add(i); }
            for (Entry e : entries) if (!e.dir && (sel == null || sel.contains(e.index))) total += e.size;
            p.total(total);
            if (cc >= 7) return runSingle(dest, strip, overwrite, p, test, r);
            if (cc != 0) return runTar(sel, dest, strip, overwrite, p, test, r);
            XCb cb = new XCb(dest, strip, overwrite, p, test, r, total);
            int[] items = idx; if (items == null) { items = new int[entries.size()]; for (int i = 0; i < items.length; i++) items[i] = entries.get(i).index; }
            try { in.extract(items, test, cb); }
            catch (SevenZipException e) {
                cb.closeCur(); if (p.cancelled()) throw new Cancelled(); if (cb.needPw) throw new NeedPassword(false);
                if (!salvage) throw new IOException(msg(e), e);
                r.failed++; r.failedNames.add(msg(e));
            }
            cb.closeCur();
            if (cb.needPw) throw new NeedPassword(false);
            if (r.wrongPassword) throw new NeedPassword(true);
            return r;
        }

        /** Salvage mode: keep going after errors instead of throwing (Repair). */
        boolean salvage;

        Result runSingle(Dest dest, String strip, int ow, Prog p, boolean test, Result r) throws IOException {
            Entry e = entries.get(0); byte[] buf = new byte[1 << 16];
            String rel = e.path; OutputStream os = null;
            p.file(e.path, e.size, 0);
            try (InputStream in = tarStream()) {
                if (!test) {
                    if (dest.exists(rel)) { if (ow == SKIP) { r.skipped++; return r; } if (ow == KEEP_BOTH) rel = uniqueName(dest, rel); }
                    os = new BufferedOutputStream(dest.create(rel, e.mtime), 1 << 16);
                }
                long done = 0; int n;
                while ((n = in.read(buf)) > 0) {
                    if (os != null) os.write(buf, 0, n);
                    done += n; r.bytes += n; p.done(done);
                    p.pauseGate(); if (p.cancelled()) throw new Cancelled();
                }
                r.ok++; r.okPaths.add(e.path); p.file(e.path, e.size, 1);
            } catch (Cancelled c) { throw c; }
            catch (IOException ex) { r.failed++; r.failedNames.add(e.path + " (" + ex.getMessage() + ")"); p.file(e.path, e.size, 2); if (!salvage && test) return r; }
            finally { if (os != null) try { os.close(); } catch (IOException ignore) {} }
            return r;
        }

        static String msg(Throwable e) { String m = e.getMessage(); return m == null ? e.toString() : m.split("\n")[0]; }

        final class XCb implements IArchiveExtractCallback, ICryptoGetTextPassword {
            final Dest dest; final String strip; final int ow; final Prog p; final boolean test; final Result r; final long total;
            final Map<Integer, Entry> map = indexMap(); Entry cur; OutputStream os; String curRel; long base, curDone; boolean needPw;
            XCb(Dest d, String s, int ow, Prog p, boolean t, Result r, long total) { dest = d; strip = s; this.ow = ow; this.p = p; test = t; this.r = r; this.total = total; }
            public String cryptoGetTextPassword() throws SevenZipException { if (password == null) { needPw = true; throw new SevenZipException("password"); } return password; }
            public void setTotal(long t) {}
            public void setCompleted(long c) throws SevenZipException { check(p); }
            void closeCur() { if (os != null) { try { os.close(); } catch (IOException ignore) {} os = null; } }
            public ISequentialOutStream getStream(int index, ExtractAskMode mode) throws SevenZipException {
                closeCur(); cur = map.get(index); curRel = null; curDone = 0;
                check(p);
                if (cur == null) return null;
                if (mode == ExtractAskMode.SKIP) { cur = null; return null; }
                if (cur.dir) {
                    if (!test && dest != null) { String rel = rel(cur.path); if (!rel.isEmpty()) try { dest.mkdir(rel); } catch (IOException e) { throw new SevenZipException(e.getMessage()); } }
                    return null;
                }
                p.file(cur.path, cur.size, 0);
                if (test || mode != ExtractAskMode.EXTRACT) return data -> { curDone += data.length; p.done(base + curDone); return data.length; };
                String rel = rel(cur.path); if (rel.isEmpty()) rel = cur.name();
                if (dest.exists(rel)) {
                    if (ow == SKIP) { r.skipped++; cur = null; return null; }
                    if (ow == KEEP_BOTH) rel = uniqueName(dest, rel);
                }
                try { os = new BufferedOutputStream(dest.create(rel, cur.mtime), 1 << 16); curRel = rel; }
                catch (IOException e) { throw new SevenZipException("Cannot write " + rel + ": " + e.getMessage()); }
                final OutputStream o = os;
                return data -> {
                    try { o.write(data); } catch (IOException e) { throw new SevenZipException("Write failed: " + e.getMessage()); }
                    curDone += data.length; r.bytes += data.length; p.done(base + curDone); return data.length;
                };
            }
            String rel(String path) { String x = path; if (!strip.isEmpty() && x.startsWith(strip)) x = x.substring(strip.length()); return cleanPath(x); }
            public void prepareOperation(ExtractAskMode m) {}
            public void setOperationResult(ExtractOperationResult res) throws SevenZipException {
                closeCur();
                if (cur == null || cur.dir) return;
                base += cur.size;
                if (res == ExtractOperationResult.OK) { r.ok++; r.okPaths.add(cur.path); p.file(cur.path, cur.size, 1); }
                else {
                    r.failed++; r.failedNames.add(cur.path + " (" + res + ")"); p.file(cur.path, cur.size, 2);
                    if (res == ExtractOperationResult.WRONG_PASSWORD || (cur.encrypted && (res == ExtractOperationResult.CRCERROR || res == ExtractOperationResult.DATAERROR))) r.wrongPassword = true;
                    if (curRel != null && dest != null && r.wrongPassword) dest.delete(curRel);
                }
                p.done(base);
            }
        }

        Result runTar(Set<Integer> sel, Dest dest, String strip, int ow, Prog p, boolean test, Result r) throws IOException {
            long base = 0; byte[] buf = new byte[1 << 16];
            try (TarArchiveInputStream t = new TarArchiveInputStream(tarStream(), "UTF-8")) {
                TarArchiveEntry te; int i = -1;
                Map<String, Entry> byPath = new HashMap<>(); for (Entry e : entries) byPath.put(e.path, e);
                while ((te = t.getNextTarEntry()) != null) {
                    String path = cleanPath(te.getName()); if (path.isEmpty()) continue; i++;
                    Entry e = byPath.get(path); if (e == null) continue;
                    if (sel != null && !sel.contains(e.index)) continue;
                    try { check(p); } catch (SevenZipException x) { throw new Cancelled(); }
                    String rel = path; if (!strip.isEmpty() && rel.startsWith(strip)) rel = cleanPath(rel.substring(strip.length()));
                    if (e.dir) { if (!test && !rel.isEmpty()) dest.mkdir(rel); continue; }
                    p.file(path, e.size, 0);
                    OutputStream os = null;
                    if (!test) {
                        if (dest.exists(rel)) { if (ow == SKIP) { r.skipped++; continue; } if (ow == KEEP_BOTH) rel = uniqueName(dest, rel); }
                        os = new BufferedOutputStream(dest.create(rel, e.mtime), 1 << 16);
                    }
                    long done = 0; int n;
                    try {
                        while ((n = t.read(buf)) > 0) {
                            if (os != null) os.write(buf, 0, n);
                            done += n; r.bytes += n; p.done(base + done);
                            if ((done & 0xFFFFF) < n) { try { check(p); } catch (SevenZipException x) { throw new Cancelled(); } }
                        }
                        r.ok++; r.okPaths.add(path); p.file(path, e.size, 1);
                    } catch (Cancelled c) { throw c; }
                    catch (IOException ex) { r.failed++; r.failedNames.add(path + " (" + ex.getMessage() + ")"); p.file(path, e.size, 2); throw ex; }
                    finally { if (os != null) try { os.close(); } catch (IOException ignore) {} }
                    base += e.size;
                }
            } catch (Cancelled c) { throw c; }
            catch (IOException ex) { if (r.failed == 0) { r.failed++; r.failedNames.add(ex.getMessage()); } }
            return r;
        }

        /** Streams one entry (for preview and share). */
        public void extractTo(Entry e, OutputStream out, Prog p) throws IOException {
            if (cc >= 7) { try (InputStream in = tarStream()) { copy(in, out); } return; }
            if (cc != 0) {
                try (TarArchiveInputStream t = new TarArchiveInputStream(tarStream(), "UTF-8")) {
                    TarArchiveEntry te; byte[] b = new byte[1 << 16];
                    while ((te = t.getNextTarEntry()) != null) if (cleanPath(te.getName()).equals(e.path)) { int n; while ((n = t.read(b)) > 0) out.write(b, 0, n); return; }
                }
                throw new FileNotFoundException(e.path);
            }
            final OutputStream o = out; final boolean[] needPw = {false};
            final ExtractOperationResult[] res = {null};
            IArchiveExtractCallback cb = new SingleCb(e, o, res, needPw, p);
            try { in.extract(new int[]{e.index}, false, cb); }
            catch (SevenZipException x) { if (needPw[0]) throw new NeedPassword(false); throw new IOException(msg(x), x); }
            if (needPw[0]) throw new NeedPassword(false);
            if (res[0] != ExtractOperationResult.OK) { if (e.encrypted) throw new NeedPassword(true); throw new IOException("Extraction failed: " + res[0]); }
        }
        final class SingleCb implements IArchiveExtractCallback, ICryptoGetTextPassword {
            final Entry e; final OutputStream o; final ExtractOperationResult[] res; final boolean[] needPw; final Prog p;
            SingleCb(Entry e, OutputStream o, ExtractOperationResult[] res, boolean[] needPw, Prog p) { this.e = e; this.o = o; this.res = res; this.needPw = needPw; this.p = p; }
            public String cryptoGetTextPassword() throws SevenZipException { if (password == null) { needPw[0] = true; throw new SevenZipException("password"); } return password; }
            public ISequentialOutStream getStream(int i, ExtractAskMode m) { if (m != ExtractAskMode.EXTRACT) return null; return d -> { try { o.write(d); } catch (IOException x) { throw new SevenZipException(x.getMessage()); } return d.length; }; }
            public void prepareOperation(ExtractAskMode m) {}
            public void setOperationResult(ExtractOperationResult r) { res[0] = r; }
            public void setTotal(long t) {} public void setCompleted(long c) throws SevenZipException { check(p); }
        }

        void closeQuiet() {
            try { if (in != null) in.close(); } catch (Throwable ignore) {}
            try { if (inStream != null) inStream.close(); } catch (Throwable ignore) {}
            for (Closeable c : extra) try { c.close(); } catch (Throwable ignore) {}
            in = null; inStream = null; extra.clear();
        }
        public void close() { closeQuiet(); }
    }

    // ------------------------------------------------------------------ writing
    public interface Opener { InputStream open() throws IOException; }
    public static final class Item {
        public final String path; public final boolean dir; public final long size, mtime; public final Opener opener; public final File file;
        public Item(String path, boolean dir, long size, long mtime, Opener o, File file) { this.path = cleanPath(path); this.dir = dir; this.size = size; this.mtime = mtime; this.opener = o; this.file = file; }
        public static Item of(File f, String path) { return new Item(path, f.isDirectory(), f.isDirectory() ? 0 : f.length(), f.lastModified(), () -> new FileInputStream(f), f); }
    }
    /** Adds f (and everything under it when it is a folder) using its own name as the top path. */
    public static void collect(File f, String prefix, List<Item> out) {
        String p = prefix.isEmpty() ? f.getName() : prefix + "/" + f.getName();
        out.add(Item.of(f, p));
        if (f.isDirectory()) { File[] k = f.listFiles(); if (k != null) { Arrays.sort(k); for (File c : k) collect(c, p, out); } }
    }

    public static final String[] FORMATS = {"7z", "zip", "tar", "tar.gz", "tar.xz", "tar.bz2", "tar.zst", "tar.lz4", "zst", "lz4"};
    /** Formats that hold exactly one file (no folder structure). */
    public static boolean singleStream(String fmt) { return fmt.equals("zst") || fmt.equals("lz4"); }
    public static final class Opts {
        public String format = "7z"; public int level = 5; public String password; public boolean encryptNames; public long split; public int threads = Math.max(1, Math.min(4, Runtime.getRuntime().availableProcessors()));
        public boolean supportsPassword() { return format.equals("7z") || format.equals("zip"); }
    }
    /** Opens a volume (file) for writing; channel must be readable+writable+seekable. */
    public interface VolFactory { FileChannel open(String name) throws IOException; void delete(String name); }
    public static VolFactory dirFactory(final File dir) {
        return new VolFactory() {
            public FileChannel open(String name) throws IOException { File f = new File(dir, name); dir.mkdirs(); RandomAccessFile r = new RandomAccessFile(f, "rw"); r.setLength(0); return r.getChannel(); }
            public void delete(String name) { new File(dir, name).delete(); }
        };
    }

    /** Seekable output split into fixed-size volumes (name.001, name.002, ... like 7-Zip's -v switch). */
    public static final class VolOut implements IOutStream, Closeable {
        final VolFactory f; final String name; final long split; final List<FileChannel> vols = new ArrayList<>(); final List<String> names = new ArrayList<>();
        long pos, size; public long written;
        public VolOut(VolFactory f, String name, long split) { this.f = f; this.name = name; this.split = split; }
        String volName(int i) { return split > 0 ? name + String.format(Locale.ROOT, ".%03d", i + 1) : name; }
        FileChannel vol(int i) throws IOException { while (vols.size() <= i) { String n = volName(vols.size()); vols.add(f.open(n)); names.add(n); } return vols.get(i); }
        public synchronized int write(byte[] b) throws SevenZipException { try { writeAt(b, 0, b.length); } catch (IOException e) { throw new SevenZipException("Write failed: " + e.getMessage()); } return b.length; }
        void writeAt(byte[] b, int off, int len) throws IOException {
            while (len > 0) {
                int v = split > 0 ? (int) (pos / split) : 0; long inVol = split > 0 ? pos % split : pos;
                int n = split > 0 ? (int) Math.min(len, split - inVol) : len;
                FileChannel c = vol(v); ByteBuffer bb = ByteBuffer.wrap(b, off, n);
                long at = inVol; while (bb.hasRemaining()) at += c.write(bb, at);
                pos += n; off += n; len -= n; written += n; if (pos > size) size = pos;
            }
        }
        public synchronized long seek(long off, int org) { pos = org == SEEK_SET ? off : org == SEEK_CUR ? pos + off : size + off; return pos; }
        public synchronized void setSize(long s) throws SevenZipException {
            size = s;
            try {
                if (split <= 0) { vol(0).truncate(s); return; }
                int last = (int) Math.max(0, (s - 1) / split);
                for (int i = 0; i < vols.size(); i++) { if (i < last) continue; if (i == last) vols.get(i).truncate(s - (long) last * split); }
                while (vols.size() > last + 1) { FileChannel c = vols.remove(vols.size() - 1); c.close(); f.delete(names.remove(names.size() - 1)); }
            } catch (IOException e) { throw new SevenZipException(e.getMessage()); }
        }
        public OutputStream stream() {
            return new OutputStream() {
                public void write(int b) throws IOException { writeAt(new byte[]{(byte) b}, 0, 1); }
                public void write(byte[] b, int o, int l) throws IOException { synchronized (VolOut.this) { writeAt(b, o, l); } }
            };
        }
        public List<String> names() { return names; }
        public void close() throws IOException { for (FileChannel c : vols) c.close(); }
        public void abort() { try { close(); } catch (IOException ignore) {} for (String n : names) f.delete(n); }
    }

    public static String fileName(String base, String format) { return base + "." + format; }

    /** Creates an archive. Returns the created file names (one, or volumes). */
    public static Result create(List<Item> items, Opts o, VolFactory out, String fileName, Prog p) throws IOException {
        if (p == null) p = new NoProg();
        long total = 0; for (Item i : items) if (!i.dir) total += i.size;
        p.total(total);
        Result r = new Result();
        VolOut vo = new VolOut(out, fileName, o.split);
        boolean ok = false;
        try {
            switch (o.format) {
                case "7z": create7z(items, o, vo, p, r); break;
                case "zip": createZip(items, o, vo, p, r); break;
                case "zst": case "lz4": createSingle(items, o, vo, p, r); break;
                default: createTar(items, o, vo, p, r);
            }
            ok = true;
        } finally {
            if (ok) vo.close(); else vo.abort();
        }
        r.outputs.addAll(vo.names());
        r.bytes = vo.size;
        return r;
    }

    static void create7z(final List<Item> items, final Opts o, VolOut vo, final Prog p, final Result r) throws IOException {
        if (!init()) throw new IOException("7-Zip engine unavailable: " + initError);
        IOutCreateArchive7z a = SevenZip.openOutArchive7z();
        try {
            // 7-Zip-JBinding applies each setting with its own SetProperties call and 7-Zip resets all
            // properties on every call, so only ONE setting survives. Header encryption wins when asked for;
            // the level then stays at 7-Zip's default (Normal). Solid mode and threads are 7-Zip defaults.
            if (o.password != null && o.encryptNames) a.setHeaderEncryption(true); else a.setLevel(o.level);
            CreateCb cb = new CreateCb(items, o.password, p, r);
            try { a.createArchive(vo, items.size(), cb); }
            catch (SevenZipException e) { cb.closeCur(); if (p.cancelled()) throw new Cancelled(); throw new IOException(Arc.msg(e), e); }
            cb.closeCur();
        } finally { a.close(); }
    }
    static final class CreateCb implements IOutCreateCallback<IOutItem7z>, ICryptoGetTextPassword {
        final List<Item> items; final String pw; final Prog p; final Result r; InputStream cur; int curIdx = -1;
        CreateCb(List<Item> items, String pw, Prog p, Result r) { this.items = items; this.pw = pw; this.p = p; this.r = r; }
        public String cryptoGetTextPassword() { return pw; }
        public void setOperationResult(boolean ok) { if (curIdx >= 0 && curIdx < items.size()) { Item i = items.get(curIdx); if (!i.dir) { if (ok) r.ok++; else r.failed++; p.file(i.path, i.size, ok ? 1 : 2); } } }
        public IOutItem7z getItemInformation(int i, OutItemFactory<IOutItem7z> f) {
            Item it = items.get(i); IOutItem7z o = f.createOutItem();
            o.setPropertyPath(it.path); o.setPropertyIsDir(it.dir); o.setDataSize(it.dir ? 0L : it.size);
            if (it.mtime > 0) o.setPropertyLastModificationTime(new Date(it.mtime));
            return o;
        }
        void closeCur() { if (cur != null) try { cur.close(); } catch (IOException ignore) {} cur = null; }
        public ISequentialInStream getStream(int i) throws SevenZipException {
            closeCur(); curIdx = i; Item it = items.get(i);
            if (it.dir) return null;
            p.file(it.path, it.size, 0);
            try { cur = new BufferedInputStream(it.opener.open(), 1 << 16); } catch (IOException e) { throw new SevenZipException("Cannot read " + it.path + ": " + e.getMessage()); }
            final InputStream s = cur;
            return new ISequentialInStream() {
                public int read(byte[] b) throws SevenZipException { try { int n = s.read(b); return n < 0 ? 0 : n; } catch (IOException e) { throw new SevenZipException("Read failed: " + e.getMessage()); } }
                public void close() {}
            };
        }
        public void setTotal(long t) {}
        public void setCompleted(long c) throws SevenZipException { p.done(c); check(p); }
    }

    static void pump(Item it, OutputStream os, Prog p, long[] base, byte[] buf) throws IOException {
        p.file(it.path, it.size, 0);
        long done = 0;
        try (InputStream in = it.opener.open()) {
            int n;
            while ((n = in.read(buf)) > 0) {
                os.write(buf, 0, n); done += n; p.done(base[0] + done);
                p.pauseGate(); if (p.cancelled()) throw new Cancelled();
            }
        }
        base[0] += Math.max(done, it.size);
        p.file(it.path, it.size, 1);
    }

    static void createZip(List<Item> items, Opts o, VolOut vo, Prog p, Result r) throws IOException {
        char[] pw = o.password == null ? null : o.password.toCharArray();
        byte[] buf = new byte[1 << 16]; long[] base = {0};
        CompressionLevel[] lv = {CompressionLevel.NO_COMPRESSION, CompressionLevel.FASTEST, CompressionLevel.FASTER, CompressionLevel.FAST, CompressionLevel.MEDIUM_FAST, CompressionLevel.NORMAL, CompressionLevel.HIGHER, CompressionLevel.MAXIMUM, CompressionLevel.PRE_ULTRA, CompressionLevel.ULTRA};
        try (ZipOutputStream z = pw == null ? new ZipOutputStream(new BufferedOutputStream(vo.stream(), 1 << 16)) : new ZipOutputStream(new BufferedOutputStream(vo.stream(), 1 << 16), pw)) {
            for (Item it : items) {
                ZipParameters zp = new ZipParameters();
                zp.setFileNameInZip(it.dir ? it.path + "/" : it.path);
                zp.setCompressionMethod(o.level == 0 || it.dir ? CompressionMethod.STORE : CompressionMethod.DEFLATE);
                zp.setCompressionLevel(lv[Math.max(0, Math.min(9, o.level))]);
                if (it.mtime > 0) zp.setLastModifiedFileTime(it.mtime);
                if (!it.dir) zp.setEntrySize(it.size);
                if (pw != null && !it.dir && it.size > 0) { zp.setEncryptFiles(true); zp.setEncryptionMethod(EncryptionMethod.AES); zp.setAesKeyStrength(AesKeyStrength.KEY_STRENGTH_256); }
                z.putNextEntry(zp);
                if (!it.dir) { pump(it, z, p, base, buf); r.ok++; }
                z.closeEntry();
            }
        }
    }

    static int zstdLevel(int level) { int[] m = {1, 1, 2, 3, 4, 3, 6, 12, 15, 19}; return m[Math.max(0, Math.min(9, level))]; }
    static OutputStream zstdOut(OutputStream raw, int level, int threads) throws IOException {
        ZstdOutputStream z = new ZstdOutputStream(raw, zstdLevel(level)); z.setChecksum(true);
        if (threads > 1) try { z.setWorkers(threads); } catch (Throwable ignore) {}
        return z;
    }
    static OutputStream lz4Out(OutputStream raw, int level) throws IOException {
        FramedLZ4CompressorOutputStream.Parameters ps = new FramedLZ4CompressorOutputStream.Parameters(FramedLZ4CompressorOutputStream.BlockSize.M4, true, false, false,
                level >= 7 ? BlockLZ4CompressorOutputStream.createParameterBuilder().tunedForCompressionRatio().build() : BlockLZ4CompressorOutputStream.createParameterBuilder().tunedForSpeed().build());
        return new FramedLZ4CompressorOutputStream(raw, ps);
    }

    /** .zst / .lz4 of a single file. */
    static void createSingle(List<Item> items, Opts o, VolOut vo, Prog p, Result r) throws IOException {
        Item one = null; for (Item i : items) if (!i.dir) { if (one != null) throw new IOException(o.format.toUpperCase(Locale.ROOT) + " holds one file. Use TAR." + o.format.toUpperCase(Locale.ROOT) + " for several files."); one = i; }
        if (one == null) throw new IOException("Nothing to compress");
        OutputStream raw = new BufferedOutputStream(vo.stream(), 1 << 16);
        try (OutputStream c = o.format.equals("zst") ? zstdOut(raw, o.level, o.threads) : lz4Out(raw, o.level)) { pump(one, c, p, new long[]{0}, new byte[1 << 16]); r.ok++; }
    }

    static void createTar(List<Item> items, Opts o, VolOut vo, Prog p, Result r) throws IOException {
        OutputStream raw = new BufferedOutputStream(vo.stream(), 1 << 16), c;
        switch (o.format) {
            case "tar.zst": c = zstdOut(raw, o.level, o.threads); break;
            case "tar.lz4": c = lz4Out(raw, o.level); break;
            case "tar.gz": { GzipParameters gp = new GzipParameters(); gp.setCompressionLevel(Math.max(1, Math.min(9, o.level))); c = new GzipCompressorOutputStream(raw, gp); break; }
            case "tar.xz": c = new XZCompressorOutputStream(raw, Math.min(6, o.level)); break; // presets above 6 need too much memory on phones
            case "tar.bz2": c = new BZip2CompressorOutputStream(raw, Math.max(1, Math.min(9, o.level))); break;
            default: c = raw;
        }
        byte[] buf = new byte[1 << 16]; long[] base = {0};
        try (TarArchiveOutputStream t = new TarArchiveOutputStream(c, "UTF-8")) {
            t.setLongFileMode(TarArchiveOutputStream.LONGFILE_GNU); t.setBigNumberMode(TarArchiveOutputStream.BIGNUMBER_STAR);
            for (Item it : items) {
                TarArchiveEntry e = new TarArchiveEntry(it.dir ? it.path + "/" : it.path);
                if (!it.dir) e.setSize(it.size);
                if (it.mtime > 0) e.setModTime(it.mtime / 1000 * 1000); // whole seconds: no PAX headers
                t.putArchiveEntry(e);
                if (!it.dir) { pump(it, t, p, base, buf); r.ok++; }
                t.closeArchiveEntry();
            }
            t.finish();
        }
    }

    // ------------------------------------------------------------ v1.1 tools
    /** 0 = 7-Zip, 1 tar.gz, 2 tar.xz, 3 tar.bz2, 4 tar, 5 tar.zst, 6 tar.lz4, 7 zst, 8 lz4. */
    static int streamCode(String name) {
        String ln = name.toLowerCase(Locale.ROOT);
        if (ln.endsWith(".tar.gz") || ln.endsWith(".tgz")) return 1;
        if (ln.endsWith(".tar.xz") || ln.endsWith(".txz")) return 2;
        if (ln.endsWith(".tar.bz2") || ln.endsWith(".tbz2") || ln.endsWith(".tbz")) return 3;
        if (ln.endsWith(".tar")) return 4;
        if (ln.endsWith(".tar.zst") || ln.endsWith(".tzst") || ln.endsWith(".tar.zstd")) return 5;
        if (ln.endsWith(".tar.lz4") || ln.endsWith(".tlz4")) return 6;
        if (ln.endsWith(".zst") || ln.endsWith(".zstd")) return 7;
        if (ln.endsWith(".lz4")) return 8;
        return 0;
    }

    public static void copy(InputStream in, OutputStream o) throws IOException { byte[] b = new byte[1 << 16]; int n; while ((n = in.read(b)) > 0) o.write(b, 0, n); }

    /** Encodings offered for ZIP names. "auto" detects. */
    public static final String[] NAME_CHARSETS = {"auto", "UTF-8", "CP866", "windows-1251", "GBK", "Shift_JIS", "EUC-KR", "Big5", "CP437"};

    /** Guesses the code page of ZIP names written without the UTF-8 flag. Null when nothing fits. */
    public static String detectCharset(List<byte[]> raws) {
        if (decodesAll(raws, "UTF-8")) return "UTF-8";
        String best = null; int bestScore = Integer.MIN_VALUE;
        for (String cs : new String[]{"GBK", "Shift_JIS", "CP866", "windows-1251", "EUC-KR", "Big5", "CP437"}) {
            if (!Charset.isSupported(cs) || !decodesAll(raws, cs)) continue;
            int sc = 0;
            for (byte[] r : raws) sc += score(new String(r, Charset.forName(cs)), r, cs);
            if (sc > bestScore) { bestScore = sc; best = cs; }
        }
        return best;
    }
    static boolean decodesAll(List<byte[]> raws, String cs) {
        CharsetDecoder d = Charset.forName(cs).newDecoder().onMalformedInput(CodingErrorAction.REPORT).onUnmappableCharacter(CodingErrorAction.REPORT);
        for (byte[] r : raws) { try { d.reset(); d.decode(ByteBuffer.wrap(r)); } catch (CharacterCodingException e) { return false; } }
        return true;
    }
    /**
     * How natural a decoded name looks. GBK and Shift_JIS also look at which code rows the bytes use: real Chinese and
     * Japanese names mostly use the common (level 1) rows, text in another code page lands in rare rows.
     */
    static int score(String s, byte[] raw, String cs) {
        int sc = 0;
        if (cs.equals("GBK")) {
            for (int i = 0; i < raw.length; i++) {
                int b = raw[i] & 255; if (b < 0x80) continue;
                int t = i + 1 < raw.length ? raw[i + 1] & 255 : 0; i++;
                if (b >= 0xB0 && b <= 0xD7 && t >= 0xA1) sc += 6; else if (b >= 0xD8 && b <= 0xF7 && t >= 0xA1) sc += 1; else if (b >= 0xA1 && b <= 0xA9) sc -= 2; else sc -= 1;
            }
            return sc;
        }
        if (cs.equals("Shift_JIS")) {
            for (int i = 0; i < raw.length; i++) {
                int b = raw[i] & 255; if (b < 0x80) continue;
                if (b >= 0xA1 && b <= 0xDF) { sc -= 3; continue; }            // half-width katakana: rare in names
                i++;
                if (b == 0x82 || b == 0x83) sc += 8; else if (b >= 0x88 && b <= 0x9F) sc += 5; else if (b >= 0xE0 && b <= 0xEA) sc += 1; else sc -= 1;
            }
            return sc;
        }
        char prev = ' ';
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c < 0x80) { prev = c; continue; }
            if (c >= 0x3040 && c <= 0x30FF) sc += 4;
            else if (c >= 0x4E00 && c <= 0x9FFF) sc += 2;
            else if (c >= 0xAC00 && c <= 0xD7AF) sc += 5;
            else if (c >= 0x0430 && c <= 0x044F) sc += 3;
            else if (c >= 0x0410 && c <= 0x042F) sc += Character.isLetter(prev) && Character.isLowerCase(prev) ? -2 : 2;
            else if (c == 0x0401 || c == 0x0451) sc += 1;
            else if (c >= 0x2500 && c <= 0x259F) sc -= 4;
            else if (c >= 0x00A0 && c <= 0x00FF) sc -= 2;
            else if (c >= 0xE000 && c <= 0xF8FF) sc -= 6;
            else sc -= 3;
            prev = c;
        }
        return sc;
    }

    /** CRC32, MD5, SHA-1, SHA-256 of a stream (hex). */
    public static String[] hashes(InputStream in, Prog p) throws IOException {
        try {
            CRC32 crc = new CRC32(); MessageDigest md5 = MessageDigest.getInstance("MD5"), sha1 = MessageDigest.getInstance("SHA-1"), sha256 = MessageDigest.getInstance("SHA-256");
            byte[] b = new byte[1 << 16]; int n; long done = 0;
            while ((n = in.read(b)) > 0) {
                crc.update(b, 0, n); md5.update(b, 0, n); sha1.update(b, 0, n); sha256.update(b, 0, n);
                done += n; if (p != null) { p.done(done); p.pauseGate(); if (p.cancelled()) throw new Cancelled(); }
            }
            return new String[]{String.format(Locale.ROOT, "%08X", crc.getValue()), hex(md5.digest()), hex(sha1.digest()), hex(sha256.digest())};
        } catch (java.security.NoSuchAlgorithmException e) { throw new IOException(e); }
    }
    static String hex(byte[] d) { StringBuilder sb = new StringBuilder(); for (byte x : d) sb.append(String.format(Locale.ROOT, "%02x", x & 255)); return sb.toString(); }

    /** ZIP archive comment (zip4j). */
    public static String zipComment(File f) throws IOException {
        try (net.lingala.zip4j.ZipFile z = new net.lingala.zip4j.ZipFile(f)) { String c = z.getComment(); return c == null ? "" : c; }
    }
    public static void setZipComment(File f, String comment) throws IOException {
        try (net.lingala.zip4j.ZipFile z = new net.lingala.zip4j.ZipFile(f)) { z.setComment(comment == null ? "" : comment); }
    }

    /** First password of the list that opens the archive and decrypts a file, or null. */
    public static String findPassword(Src src, String charset, List<String> pws) {
        for (String pw : pws) {
            if (pw == null || pw.isEmpty()) continue;
            try (Arc a = Arc.open(src, pw, charset)) {
                if (!a.anyEncrypted && !a.headersEncrypted) return null;
                Entry small = null;
                for (Entry e : a.entries) if (!e.dir && e.encrypted && (small == null || e.size < small.size)) small = e;
                if (small != null) a.extractTo(small, new OutputStream() { public void write(int b) {} public void write(byte[] b, int o, int l) {} }, null);
                return pw;
            } catch (IOException e) { /* wrong: next */ }
        }
        return null;
    }

    /** Prog that adds a fixed offset (multi-phase work). */
    static Prog offset(final Prog p, final long base) {
        return new Prog() {
            public void total(long b) {}
            public void done(long b) { p.done(base + b); }
            public void file(String path, long size, int st) { p.file(path, size, st); }
            public boolean cancelled() { return p.cancelled(); }
            public void pauseGate() { p.pauseGate(); }
        };
    }
    static Prog quiet(final Prog p) {
        return new Prog() {
            public void total(long b) {} public void done(long b) {} public void file(String a, long s, int st) {}
            public boolean cancelled() { return p.cancelled(); } public void pauseGate() { p.pauseGate(); }
        };
    }

    // ------------------------------------------------------------ repair (salvage)
    /** Extracts every readable file of a damaged archive into dest. Throws only for cancel / password / unknown data. */
    public static Result salvage(Src src, String pw, Dest dest, Prog p) throws IOException {
        if (p == null) p = new NoProg();
        Arc a;
        try { a = Arc.open(src, pw); }
        catch (NeedPassword e) { throw e; }
        catch (IOException e) { a = null; }
        if (a != null) {
            try {
                a.salvage = true;
                Result r;
                try { r = a.extract(null, dest, "", KEEP_BOTH, p); }
                catch (Cancelled | NeedPassword c) { throw c; }
                catch (IOException e) { r = new Result(); r.failed++; r.failedNames.add(e.getMessage()); }
                if (a.cc == 0 && r.failed > 0) {
                    int tries = 0;
                    for (Entry e : a.entries) {
                        if (e.dir || r.okPaths.contains(e.path) || tries++ > 2000) continue;
                        if (p.cancelled()) throw new Cancelled();
                        try { Result one = a.extract(new int[]{e.index}, dest, "", OVERWRITE, quiet(p)); if (one.ok > 0) { r.ok += one.ok; r.okPaths.add(e.path); } }
                        catch (Cancelled c) { throw c; } catch (IOException ignore) {}
                    }
                    r.failedNames.clear(); r.failed = 0;
                    for (Entry e : a.entries) if (!e.dir && !r.okPaths.contains(e.path)) { r.failed++; if (r.failedNames.size() < 50) r.failedNames.add(e.path); }
                }
                return r;
            } finally { a.close(); }
        }
        Result r = new Result();
        byte[] head = new byte[4];
        try (InputStream in = src.stream()) { int n = in.read(head); if (n < 4) head = new byte[4]; }
        int cc = streamCode(src.name());
        if (head[0] == 'P' && head[1] == 'K') { zipStreamSalvage(src, dest, p, r); return r; }
        if (cc >= 1 && cc <= 6) { Arc t = new Arc(src); t.cc = cc; t.salvage = true; tarStreamSalvage(t, dest, p, r); return r; }
        throw new IOException("Not a supported archive or too damaged to read");
    }

    /** Reads ZIP local headers front to back, so files before a damaged or missing central directory still come out. */
    static void zipStreamSalvage(Src src, Dest dest, Prog p, Result r) throws IOException {
        byte[] buf = new byte[1 << 16];
        try (ZipArchiveInputStream z = new ZipArchiveInputStream(new BufferedInputStream(src.stream(), 1 << 16), "UTF-8", true, true)) {
            ZipArchiveEntry e;
            while (true) {
                try { e = z.getNextZipEntry(); } catch (IOException ex) { r.failed++; r.failedNames.add("(" + ex.getMessage() + ")"); break; }
                if (e == null) break;
                String rel = cleanPath(e.getName()); if (rel.isEmpty()) continue;
                if (e.isDirectory()) { dest.mkdir(rel); continue; }
                if (!z.canReadEntryData(e)) { r.failed++; r.failedNames.add(rel + " (encrypted or unsupported)"); continue; }
                p.file(rel, Math.max(0, e.getSize()), 0);
                String out = dest.exists(rel) ? uniqueName(dest, rel) : rel;
                boolean ok = false;
                try (OutputStream o = new BufferedOutputStream(dest.create(out, e.getTime()), 1 << 16)) {
                    int n; while ((n = z.read(buf)) > 0) { o.write(buf, 0, n); r.bytes += n; p.done(r.bytes); p.pauseGate(); if (p.cancelled()) throw new Cancelled(); }
                    ok = true;
                } catch (Cancelled c) { throw c; } catch (IOException ex) { r.failed++; r.failedNames.add(rel + " (" + ex.getMessage() + ")"); }
                if (ok) { r.ok++; r.okPaths.add(rel); p.file(rel, e.getSize(), 1); } else { p.file(rel, e.getSize(), 2); break; }
            }
        }
    }
    static void tarStreamSalvage(Arc t, Dest dest, Prog p, Result r) throws IOException {
        byte[] buf = new byte[1 << 16];
        try (TarArchiveInputStream in = new TarArchiveInputStream(t.tarStream(), "UTF-8")) {
            TarArchiveEntry e;
            while (true) {
                try { e = in.getNextTarEntry(); } catch (IOException ex) { r.failed++; r.failedNames.add("(" + ex.getMessage() + ")"); break; }
                if (e == null) break;
                String rel = cleanPath(e.getName()); if (rel.isEmpty()) continue;
                if (e.isDirectory()) { dest.mkdir(rel); continue; }
                p.file(rel, e.getSize(), 0);
                String out = dest.exists(rel) ? uniqueName(dest, rel) : rel;
                long got = 0; boolean ok = false;
                try (OutputStream o = new BufferedOutputStream(dest.create(out, e.getModTime().getTime()), 1 << 16)) {
                    int n; while ((n = in.read(buf)) > 0) { o.write(buf, 0, n); got += n; r.bytes += n; p.done(r.bytes); if (p.cancelled()) throw new Cancelled(); }
                    ok = got == e.getSize();
                } catch (Cancelled c) { throw c; } catch (IOException ex) { r.failedNames.add(rel + " (" + ex.getMessage() + ")"); }
                if (ok) { r.ok++; r.okPaths.add(rel); p.file(rel, e.getSize(), 1); } else { r.failed++; p.file(rel, e.getSize(), 2); break; }
            }
        } catch (Cancelled c) { throw c; } catch (IOException ex) { r.failed++; r.failedNames.add(ex.getMessage()); }
    }

    // ------------------------------------------------------------ edit inside archives (rewrite)
    public static final class Edit {
        public static final int ADD = 0, DELETE = 1, RENAME = 2, MKDIR = 3;
        public final int kind; public final String path, to; public final List<Item> items;
        Edit(int k, String path, String to, List<Item> items) { kind = k; this.path = cleanPath(path); this.to = to; this.items = items; }
        /** items carry their full path inside the archive; an existing file with the same path is replaced. */
        public static Edit add(List<Item> items) { return new Edit(ADD, "", null, items); }
        public static Edit delete(String path) { return new Edit(DELETE, path, null, null); }
        /** Renames path to newName (same folder). */
        public static Edit rename(String path, String newName) { return new Edit(RENAME, path, newName, null); }
        public static Edit mkdir(String path) { return new Edit(MKDIR, path, null, null); }
    }

    /** Format string for Opts when an opened archive can be rewritten, else null. */
    public static String editFormat(Arc a) {
        switch (a.format) {
            case "7Z": return "7z"; case "ZIP": return "zip"; case "TAR": return "tar"; case "TAR.GZ": return "tar.gz"; case "TAR.XZ": return "tar.xz";
            case "TAR.BZ2": return "tar.bz2"; case "TAR.ZST": return "tar.zst"; case "TAR.LZ4": return "tar.lz4";
            default: return null;
        }
    }

    /**
     * Changes an archive file in place: unpacks it into work/, applies the edits, packs it again with the same
     * format and password (and hidden names for 7z), then swaps the new file in. The original stays untouched on failure.
     */
    public static Result edit(File arcFile, String pw, String charset, List<Edit> edits, File work, Prog p) throws IOException {
        if (p == null) p = new NoProg();
        File x = new File(work, "x"); deleteTree(x); if (!x.mkdirs()) throw new IOException("Cannot create " + x);
        String fmt; boolean hidden, locked; String comment = null;
        try {
            try (Arc a = Arc.open(new FileSrc(arcFile), pw, charset)) {
                if (a.multiVolume || a.vols != null) throw new IOException("Split archives can't be edited");
                fmt = editFormat(a);
                if (fmt == null) throw new IOException(a.format + " archives can't be changed. Editing works for 7z, ZIP and TAR archives.");
                hidden = a.headersEncrypted; locked = a.anyEncrypted || a.headersEncrypted;
                if (locked && pw == null) throw new NeedPassword(false);
                long add = 0; for (Edit e : edits) if (e.items != null) for (Item i : e.items) if (!i.dir) add += i.size;
                p.total(a.totalSize * 2 + add);
                Result r1 = a.extract(null, new FileDest(x), "", OVERWRITE, p);
                if (!r1.success()) throw new IOException("Some files could not be read: " + (r1.failedNames.isEmpty() ? "" : r1.failedNames.get(0)));
                if (fmt.equals("zip")) try { comment = zipComment(arcFile); } catch (Throwable ignore) {}
                p = offset(p, a.totalSize);
            }
            Map<String, Item> added = new LinkedHashMap<>();
            for (Edit e : edits) {
                switch (e.kind) {
                    case Edit.DELETE: {
                        File f = new File(x, e.path); boolean inAdded = removePrefix(added, e.path);
                        if (!f.exists() && !inAdded) throw new IOException("Not found: " + e.path);
                        deleteTree(f); break;
                    }
                    case Edit.RENAME: {
                        String nn = e.to == null ? "" : e.to.trim();
                        if (nn.isEmpty() || nn.contains("/") || nn.contains("\\") || nn.equals(".") || nn.equals("..")) throw new IOException("Invalid name: " + nn);
                        int s = e.path.lastIndexOf('/'); String np = (s < 0 ? "" : e.path.substring(0, s + 1)) + nn;
                        File f = new File(x, e.path), t = new File(x, np);
                        if (t.exists() || added.containsKey(np)) throw new IOException("Already exists: " + nn);
                        if (!f.exists() && !added.containsKey(e.path) && !hasPrefix(added, e.path)) throw new IOException("Not found: " + e.path);
                        if (f.exists() && !f.renameTo(t)) throw new IOException("Cannot rename " + e.path);
                        Map<String, Item> moved = new LinkedHashMap<>();
                        for (Map.Entry<String, Item> it : added.entrySet()) {
                            String k = it.getKey(); Item v = it.getValue();
                            if (k.equals(e.path) || k.startsWith(e.path + "/")) { String nk = np + k.substring(e.path.length()); moved.put(nk, new Item(nk, v.dir, v.size, v.mtime, v.opener, v.file)); }
                            else moved.put(k, v);
                        }
                        added = moved; break;
                    }
                    case Edit.MKDIR: { File f = new File(x, e.path); if (!f.isDirectory() && !f.mkdirs()) throw new IOException("Cannot create " + e.path); break; }
                    default: for (Item i : e.items) { added.put(i.path, i); File old = new File(x, i.path); if (old.isFile() && !i.dir) old.delete(); }
                }
            }
            Map<String, Item> all = new LinkedHashMap<>();
            File[] kids = x.listFiles(); List<Item> base = new ArrayList<>();
            if (kids != null) { Arrays.sort(kids); for (File k : kids) collect(k, "", base); }
            for (Item i : base) all.put(i.path, i);
            for (Item i : added.values()) {
                String par = i.path; int s;
                while ((s = par.lastIndexOf('/')) > 0) { par = par.substring(0, s); if (!all.containsKey(par)) all.put(par, new Item(par, true, 0, i.mtime, null, null)); }
                all.put(i.path, i);
            }
            Opts o = new Opts(); o.format = fmt; o.level = 5; o.password = locked ? pw : null; o.encryptNames = hidden && fmt.equals("7z");
            File dir = arcFile.getParentFile(); String tmpName = "." + arcFile.getName() + ".sinduk-new";
            File neu = new File(dir, tmpName); neu.delete();
            Result r;
            try { r = create(new ArrayList<>(all.values()), o, dirFactory(dir), tmpName, p); }
            catch (IOException e) { neu.delete(); throw e; }
            File bak = new File(dir, "." + arcFile.getName() + ".sinduk-old");
            bak.delete();
            if (!arcFile.renameTo(bak)) { neu.delete(); throw new IOException("Cannot replace " + arcFile.getName()); }
            if (!neu.renameTo(arcFile)) { bak.renameTo(arcFile); neu.delete(); throw new IOException("Cannot replace " + arcFile.getName()); }
            bak.delete();
            if (comment != null && !comment.isEmpty()) try { setZipComment(arcFile, comment); } catch (Throwable ignore) {}
            r.outputs.clear(); r.outputs.add(arcFile.getName());
            return r;
        } finally { deleteTree(x); }
    }
    static boolean removePrefix(Map<String, Item> m, String p) {
        boolean any = false;
        for (Iterator<String> it = m.keySet().iterator(); it.hasNext(); ) { String k = it.next(); if (k.equals(p) || k.startsWith(p + "/")) { it.remove(); any = true; } }
        return any;
    }
    static boolean hasPrefix(Map<String, Item> m, String p) { for (String k : m.keySet()) if (k.startsWith(p + "/")) return true; return false; }
    public static void deleteTree(File f) { File[] k = f.isDirectory() ? f.listFiles() : null; if (k != null) for (File c : k) deleteTree(c); f.delete(); }

    // ------------------------------------------------------------------ helpers
    static final String[] ARCHIVE_EXT = {"zip", "7z", "rar", "tar", "gz", "tgz", "bz2", "tbz2", "tbz", "xz", "txz", "lzma", "iso", "cab", "arj", "lzh", "lha", "wim", "swm", "esd",
            "cpio", "rpm", "deb", "dmg", "jar", "xpi", "z", "taz", "udf", "vhd", "vhdx", "vmdk", "vdi", "qcow", "qcow2", "chm", "chi", "chq", "chw", "hxs", "lit", "msi", "msp", "squashfs", "cramfs",
            "001", "zipx", "ar", "xar", "pkg", "hfs", "img", "fat", "ntfs", "mbr", "gpt", "nsis", "zst", "zstd", "tzst", "lz4", "tlz4", "ihex", "aar", "war", "ear", "ipa"};
    public static boolean isArchiveName(String n) {
        String l = n.toLowerCase(Locale.ROOT);
        if (l.matches(".+\\.part0*1\\.rar$")) return true;
        if (l.matches(".+\\.(r\\d\\d|\\d{3})$") && !l.endsWith(".001")) return false;
        int d = l.lastIndexOf('.'); if (d < 0) return false;
        String e = l.substring(d + 1);
        for (String x : ARCHIVE_EXT) if (x.equals(e)) return true;
        return false;
    }
    public static String human(long b) {
        if (b < 1024) return b + " B";
        String[] u = {"KB", "MB", "GB", "TB"}; double v = b; int i = -1;
        do { v /= 1024; i++; } while (v >= 1000 && i < u.length - 1);
        String s = v >= 100 ? String.format(Locale.US, "%.0f", v) : v >= 10 ? String.format(Locale.US, "%.1f", v) : String.format(Locale.US, "%.2f", v);
        if (s.indexOf('.') >= 0) { s = s.replaceAll("0+$", ""); if (s.endsWith(".")) s = s.substring(0, s.length() - 1); }
        return s + " " + u[i];
    }
}
