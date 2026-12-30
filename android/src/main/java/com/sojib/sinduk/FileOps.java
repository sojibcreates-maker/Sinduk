package com.sojib.sinduk;

import java.io.*;
import java.util.*;

/** Storage file operations (copy, move, delete, folder size) with progress. Pure Java so it runs in JVM tests. */
final class FileOps {
    private FileOps() {}

    static final class Stat { long bytes; int files, folders; }
    /** Size of a file or folder tree. Stops early when cancel says so. */
    static Stat stat(File f, Engine.Prog cancel) {
        Stat s = new Stat(); walk(f, s, cancel, 0); return s;
    }
    private static void walk(File f, Stat s, Engine.Prog c, int depth) {
        if (c != null && c.cancelled()) return;
        if (f.isDirectory()) {
            if (depth > 0) s.folders++;
            File[] k = f.listFiles(); if (k == null || depth > 64) return;
            for (File x : k) walk(x, s, c, depth + 1);
        } else { s.files++; s.bytes += f.length(); }
    }

    static boolean inside(File child, File parent) {
        try { String c = child.getCanonicalPath(), p = parent.getCanonicalPath(); return c.equals(p) || c.startsWith(p + File.separator); }
        catch (IOException e) { return false; }
    }

    static File unique(File dir, String name) {
        File f = new File(dir, name); if (!f.exists()) return f;
        int dot = name.lastIndexOf('.'); boolean isDirLike = dot <= 0;
        String b = isDirLike ? name : name.substring(0, dot), e = isDirLike ? "" : name.substring(dot);
        for (int i = 2; ; i++) { File c = new File(dir, b + " (" + i + ")" + e); if (!c.exists()) return c; }
    }

    /** Copies or moves files / folders into destDir. conflict: Engine.OVERWRITE, SKIP or KEEP_BOTH. */
    static Engine.Result transfer(List<File> srcs, File destDir, boolean move, int conflict, Engine.Prog p) throws IOException {
        if (p == null) p = new Engine.NoProg();
        Engine.Result r = new Engine.Result();
        if (!destDir.isDirectory() && !destDir.mkdirs()) throw new IOException("Cannot open " + destDir);
        long total = 0; for (File f : srcs) total += stat(f, p).bytes; p.total(total);
        long[] done = {0}; byte[] buf = new byte[1 << 16];
        for (File s : srcs) {
            if (p.cancelled()) throw new Engine.Cancelled();
            if (s.isDirectory() && inside(destDir, s)) throw new IOException("Can't put a folder inside itself: " + s.getName());
            File t = new File(destDir, s.getName());
            if (t.getAbsoluteFile().equals(s.getAbsoluteFile())) {
                if (move) { r.skipped++; continue; }
                t = unique(destDir, s.getName());
            } else if (t.exists()) {
                if (conflict == Engine.SKIP) { r.skipped++; continue; }
                if (conflict == Engine.KEEP_BOTH) t = unique(destDir, s.getName());
                else if (t.isDirectory() != s.isDirectory()) Engine.deleteTree(t);
            }
            if (move && !t.exists() && s.renameTo(t)) { long b = stat(t, null).bytes; done[0] += b; p.done(done[0]); r.ok++; r.outputs.add(t.getAbsolutePath()); continue; }
            copyTree(s, t, conflict, p, done, buf, r);
            if (move) Engine.deleteTree(s);
            r.outputs.add(t.getAbsolutePath());
        }
        r.bytes = done[0];
        return r;
    }
    private static void copyTree(File s, File t, int conflict, Engine.Prog p, long[] done, byte[] buf, Engine.Result r) throws IOException {
        if (s.isDirectory()) {
            if (!t.isDirectory() && !t.mkdirs()) throw new IOException("Cannot create " + t.getName());
            File[] k = s.listFiles(); if (k != null) for (File c : k) {
                File ct = new File(t, c.getName());
                if (ct.exists() && !c.isDirectory()) { if (conflict == Engine.SKIP) { r.skipped++; continue; } if (conflict == Engine.KEEP_BOTH) ct = unique(t, c.getName()); }
                copyTree(c, ct, conflict, p, done, buf, r);
            }
            t.setLastModified(s.lastModified());
            return;
        }
        p.file(s.getName(), s.length(), 0);
        try (InputStream in = new FileInputStream(s); OutputStream o = new FileOutputStream(t)) {
            int n; while ((n = in.read(buf)) > 0) { o.write(buf, 0, n); done[0] += n; p.done(done[0]); p.pauseGate(); if (p.cancelled()) { o.close(); t.delete(); throw new Engine.Cancelled(); } }
        } catch (Engine.Cancelled c) { throw c; }
        catch (IOException e) { r.failed++; r.failedNames.add(s.getName() + " (" + e.getMessage() + ")"); p.file(s.getName(), s.length(), 2); throw e; }
        t.setLastModified(s.lastModified());
        r.ok++; p.file(s.getName(), s.length(), 1);
    }

    static Engine.Result delete(List<File> fs, Engine.Prog p) throws IOException {
        if (p == null) p = new Engine.NoProg();
        Engine.Result r = new Engine.Result(); int total = 0;
        for (File f : fs) total += Math.max(1, stat(f, p).files);
        p.total(total); long[] n = {0};
        for (File f : fs) { del(f, p, n, r); }
        return r;
    }
    private static void del(File f, Engine.Prog p, long[] n, Engine.Result r) throws IOException {
        if (p.cancelled()) throw new Engine.Cancelled();
        File[] k = f.isDirectory() ? f.listFiles() : null;
        if (k != null) for (File c : k) del(c, p, n, r);
        boolean file = !f.isDirectory();
        if (f.delete() || !f.exists()) { if (file) { r.ok++; n[0]++; p.done(n[0]); } }
        else { r.failed++; r.failedNames.add(f.getName()); }
    }

    /** All volumes that belong to an archive file (name.7z.001..., name.part1.rar..., name.z01...). */
    static List<File> volumesOf(File f) {
        List<File> out = new ArrayList<>();
        List<File> num = Engine.numberedVolumes(f);
        if (num != null) return num;
        String n = f.getName(), l = n.toLowerCase(Locale.ROOT); File dir = f.getParentFile();
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("(?i)(.+)\\.part0*1\\.rar$").matcher(n);
        if (m.matches() && dir != null) {
            File[] k = dir.listFiles(); if (k != null) for (File x : k) if (x.getName().matches("(?i)" + java.util.regex.Pattern.quote(m.group(1)) + "\\.part\\d+\\.rar")) out.add(x);
            Collections.sort(out); return out;
        }
        out.add(f);
        if (dir != null && (l.endsWith(".zip") || l.endsWith(".rar"))) {
            String base = n.substring(0, n.length() - 4); char c = l.endsWith(".zip") ? 'z' : 'r';
            for (int i = 0; i < 1000; i++) {
                File v = new File(dir, base + "." + c + String.format(Locale.ROOT, "%02d", i));
                if (!v.isFile()) { if (i > 0) break; else continue; }
                out.add(v);
            }
        }
        return out;
    }
}
