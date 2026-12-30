package com.sojib.sinduk;

import android.Manifest;
import android.content.ContentResolver;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.os.ParcelFileDescriptor;
import android.os.StatFs;
import android.provider.DocumentsContract;
import android.provider.MediaStore;
import android.provider.OpenableColumns;
import org.json.JSONArray;
import org.json.JSONObject;

import java.io.*;
import java.nio.channels.FileChannel;
import java.util.*;

/** Preferences, recents, storage access (files and Storage Access Framework). */
final class Store {
    private Store() {}
    static SharedPreferences prefs(Context c) { return c.getSharedPreferences("sinduk", 0); }

    // ------------------------------------------------------------ permission
    static Boolean forceAllFiles; // screenshot tests
    static boolean allFiles(Context c) {
        if (forceAllFiles != null) return forceAllFiles;
        try {
        if (Build.VERSION.SDK_INT >= 30) return Environment.isExternalStorageManager();
        return c.checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED;
        } catch (Throwable t) { return false; }
    }
    static File root() { return Environment.getExternalStorageDirectory(); }
    static File downloads() { return Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS); }

    /** Extract base: a folder path (all files access) or a tree uri string ("tree:" prefix). */
    static String extractBase(Context c) {
        String s = prefs(c).getString("extractTo", null);
        if (s == null) s = new File(downloads(), "Sinduk").getAbsolutePath();
        return s;
    }
    static String pretty(Context c, String base) {
        if (base.startsWith("content:")) {
            try { String id = DocumentsContract.getTreeDocumentId(Uri.parse(base)); int i = id.indexOf(':'); String p = i >= 0 ? id.substring(i + 1) : id; return p.isEmpty() ? L.t("Storage") : p.replace("/", " › "); } catch (Exception e) { return L.t("Chosen folder"); }
        }
        String r = root().getAbsolutePath();
        String p = base.startsWith(r) ? base.substring(r.length()) : base;
        if (p.startsWith("/")) p = p.substring(1);
        return p.isEmpty() ? L.t("Internal storage") : p.replace("/", " › ");
    }

    // ------------------------------------------------------------ uri helpers
    static String name(Context c, Uri u) {
        if ("file".equals(u.getScheme())) return new File(u.getPath()).getName();
        try (Cursor cur = c.getContentResolver().query(u, new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (cur != null && cur.moveToFirst() && cur.getString(0) != null) return cur.getString(0);
        } catch (Exception ignore) {}
        String s = u.getLastPathSegment(); if (s == null) return "archive"; int i = s.lastIndexOf('/'); return i >= 0 ? s.substring(i + 1) : s;
    }
    static long size(Context c, Uri u) {
        if ("file".equals(u.getScheme())) return new File(u.getPath()).length();
        try (Cursor cur = c.getContentResolver().query(u, new String[]{OpenableColumns.SIZE}, null, null, null)) {
            if (cur != null && cur.moveToFirst() && !cur.isNull(0)) return cur.getLong(0);
        } catch (Exception ignore) {}
        return -1;
    }
    static long mtime(Context c, Uri u) {
        try (Cursor cur = c.getContentResolver().query(u, new String[]{DocumentsContract.Document.COLUMN_LAST_MODIFIED}, null, null, null)) {
            if (cur != null && cur.moveToFirst() && !cur.isNull(0)) return cur.getLong(0);
        } catch (Exception ignore) {}
        return System.currentTimeMillis();
    }

    /** Best effort: the real file behind a uri when this app can read it directly (gives volumes + speed). */
    static File fileFor(Context c, Uri u) {
        if (u == null) return null;
        if ("file".equals(u.getScheme())) return new File(u.getPath());
        if (!"content".equals(u.getScheme())) return null;
        try {
            String auth = u.getAuthority();
            if (DocumentsContract.isDocumentUri(c, u)) {
                String id = DocumentsContract.getDocumentId(u);
                if ("com.android.externalstorage.documents".equals(auth)) {
                    int i = id.indexOf(':'); String vol = id.substring(0, i), path = id.substring(i + 1);
                    File f = "primary".equalsIgnoreCase(vol) ? new File(root(), path) : new File("/storage/" + vol, path);
                    if (f.canRead()) return f;
                } else if ("com.android.providers.downloads.documents".equals(auth) && id.startsWith("raw:")) {
                    File f = new File(id.substring(4)); if (f.canRead()) return f;
                }
            }
            if (allFiles(c) && ("media".equals(auth) || (auth != null && auth.endsWith(".fileprovider") == false && auth.contains("media")))) {
                try (Cursor cur = c.getContentResolver().query(u, new String[]{MediaStore.MediaColumns.DATA}, null, null, null)) {
                    if (cur != null && cur.moveToFirst() && cur.getString(0) != null) { File f = new File(cur.getString(0)); if (f.canRead()) return f; }
                }
            }
            String path = u.getPath();
            if (path != null && allFiles(c)) {
                for (String marker : new String[]{"/storage/", "/sdcard/"}) {
                    int i = path.indexOf(marker);
                    if (i >= 0) { File f = new File(path.substring(i)); if (f.isFile() && f.canRead()) return f; }
                }
            }
        } catch (Exception ignore) {}
        return null;
    }

    /** An archive source for a uri; copies to cache when the provider gives a non-seekable pipe. */
    static Engine.Src src(final Context c, final Uri u) throws IOException {
        File f = fileFor(c, u);
        if (f != null && f.canRead()) return new Engine.FileSrc(f);
        final String name = name(c, u);
        final ContentResolver cr = c.getContentResolver();
        ParcelFileDescriptor pfd = cr.openFileDescriptor(u, "r");
        if (pfd == null) throw new FileNotFoundException(name);
        long st = pfd.getStatSize();
        pfd.close();
        if (st > 0) {
            return new Engine.Src() {
                public String name() { return name; }
                public long length() { return Math.max(0, size(c, u)); }
                public FileChannel channel() throws IOException {
                    ParcelFileDescriptor p = cr.openFileDescriptor(u, "r");
                    return new ParcelFileDescriptor.AutoCloseInputStream(p).getChannel();
                }
                public InputStream stream() throws IOException { return cr.openInputStream(u); }
            };
        }
        File dir = new File(c.getCacheDir(), "in"); dir.mkdirs();
        File out = new File(dir, name);
        try (InputStream in = cr.openInputStream(u); OutputStream o = new FileOutputStream(out)) { copy(in, o); }
        return new Engine.FileSrc(out);
    }

    static void copy(InputStream in, OutputStream o) throws IOException { byte[] b = new byte[1 << 16]; int n; while ((n = in.read(b)) > 0) o.write(b, 0, n); }

    // ------------------------------------------------------------ SAF tree destinations
    static Uri treeDoc(Context c, Uri tree, String rel, boolean create, boolean dir) throws IOException {
        ContentResolver cr = c.getContentResolver();
        Uri cur = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree));
        if (rel.isEmpty()) return cur;
        String[] parts = rel.split("/");
        for (int i = 0; i < parts.length; i++) {
            boolean last = i == parts.length - 1;
            Uri found = child(c, tree, cur, parts[i]);
            if (found == null) {
                if (!create) return null;
                found = DocumentsContract.createDocument(cr, cur, last && !dir ? "application/octet-stream" : DocumentsContract.Document.MIME_TYPE_DIR, parts[i]);
                if (found == null) throw new IOException("Cannot create " + parts[i]);
            }
            cur = found;
        }
        return cur;
    }
    static Uri child(Context c, Uri tree, Uri parent, String name) {
        Uri kids = DocumentsContract.buildChildDocumentsUriUsingTree(tree, DocumentsContract.getDocumentId(parent));
        try (Cursor cur = c.getContentResolver().query(kids, new String[]{DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME}, null, null, null)) {
            while (cur != null && cur.moveToNext()) if (name.equals(cur.getString(1))) return DocumentsContract.buildDocumentUriUsingTree(tree, cur.getString(0));
        } catch (Exception ignore) {}
        return null;
    }

    static final class TreeDest implements Engine.Dest {
        final Context c; final Uri tree; final String base; final Map<String, Uri> known = new HashMap<>();
        TreeDest(Context c, Uri tree, String base) { this.c = c; this.tree = tree; this.base = base; }
        String full(String rel) { return base.isEmpty() ? rel : base + "/" + rel; }
        public OutputStream create(String rel, long mtime) throws IOException {
            Uri u = treeDoc(c, tree, full(rel), true, false);
            return c.getContentResolver().openOutputStream(u, "wt");
        }
        public void mkdir(String rel) throws IOException { treeDoc(c, tree, full(rel), true, true); }
        public boolean exists(String rel) { try { return treeDoc(c, tree, full(rel), false, false) != null; } catch (IOException e) { return false; } }
        public void delete(String rel) { try { Uri u = treeDoc(c, tree, full(rel), false, false); if (u != null) DocumentsContract.deleteDocument(c.getContentResolver(), u); } catch (Exception ignore) {} }
    }

    static Engine.VolFactory treeFactory(final Context c, final Uri tree, final String base) {
        return new Engine.VolFactory() {
            public FileChannel open(String name) throws IOException {
                Uri u = treeDoc(c, tree, base.isEmpty() ? name : base + "/" + name, true, false);
                ParcelFileDescriptor p = c.getContentResolver().openFileDescriptor(u, "rw");
                return new ParcelFileDescriptor.AutoCloseOutputStream(p).getChannel();
            }
            public void delete(String name) { try { Uri u = treeDoc(c, tree, base.isEmpty() ? name : base + "/" + name, false, false); if (u != null) DocumentsContract.deleteDocument(c.getContentResolver(), u); } catch (Exception ignore) {} }
        };
    }

    /** Destination for extracting `archiveName` using the extract setting. Returns {Dest, description}. */
    static Object[] extractDest(Context c, String base, String folder) throws IOException {
        if (base.startsWith("content:")) {
            Uri tree = Uri.parse(base);
            return new Object[]{new TreeDest(c, tree, folder), pretty(c, base) + (folder.isEmpty() ? "" : " › " + folder)};
        }
        File d = folder.isEmpty() ? new File(base) : new File(base, folder);
        if (!d.isDirectory() && !d.mkdirs()) throw new IOException("Cannot create " + d);
        return new Object[]{new Engine.FileDest(d), pretty(c, d.getAbsolutePath()), d};
    }

    static String uniqueFolder(String base, String folder) {
        if (base.startsWith("content:")) return folder;
        if (!new File(base, folder).exists()) return folder;
        for (int i = 2; ; i++) { String f = folder + " (" + i + ")"; if (!new File(base, f).exists()) return f; }
    }

    // ------------------------------------------------------------ recents
    static final class Recent { String key, name, format; long size, time; int files; boolean locked; }
    static List<Recent> recents(Context c) {
        List<Recent> out = new ArrayList<>();
        try {
            JSONArray a = new JSONArray(prefs(c).getString("recents", "[]"));
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i); Recent r = new Recent();
                r.key = o.getString("k"); r.name = o.getString("n"); r.format = o.optString("f", "?"); r.size = o.optLong("s"); r.time = o.optLong("t"); r.files = o.optInt("c"); r.locked = o.optBoolean("l");
                out.add(r);
            }
        } catch (Exception ignore) {}
        return out;
    }
    static void addRecent(Context c, String key, Engine.Arc a) {
        if (!prefs(c).getBoolean("recentsOn", true)) return;
        List<Recent> l = recents(c);
        for (Iterator<Recent> it = l.iterator(); it.hasNext(); ) if (it.next().key.equals(key)) it.remove();
        Recent r = new Recent(); r.key = key; r.name = a.name; r.format = a.format; r.size = a.phySize; r.time = System.currentTimeMillis(); r.files = a.files; r.locked = a.anyEncrypted || a.headersEncrypted;
        l.add(0, r);
        saveRecents(c, l.subList(0, Math.min(40, l.size())));
    }
    static void saveRecents(Context c, List<Recent> l) {
        JSONArray a = new JSONArray();
        try { for (Recent r : l) a.put(new JSONObject().put("k", r.key).put("n", r.name).put("f", r.format).put("s", r.size).put("t", r.time).put("c", r.files).put("l", r.locked)); } catch (Exception ignore) {}
        prefs(c).edit().putString("recents", a.toString()).apply();
    }

    // ------------------------------------------------------------ storage card
    static final class Usage { long total, used, media = -1, archives = -1; }
    static Usage usage(Context c) {
        Usage u = new Usage();
        try { StatFs s = new StatFs(root().getAbsolutePath()); u.total = s.getTotalBytes(); u.used = u.total - s.getAvailableBytes(); } catch (Exception ignore) {}
        if (allFiles(c)) {
            try {
                ContentResolver cr = c.getContentResolver(); Uri files = MediaStore.Files.getContentUri("external");
                u.media = sum(cr, files, MediaStore.Files.FileColumns.MEDIA_TYPE + " IN (1,2,3)", null);
                StringBuilder sel = new StringBuilder(); List<String> args = new ArrayList<>();
                for (String e : new String[]{"zip", "rar", "7z", "tar", "gz", "tgz", "xz", "bz2", "iso", "001"}) { if (sel.length() > 0) sel.append(" OR "); sel.append(MediaStore.MediaColumns.DISPLAY_NAME).append(" LIKE ?"); args.add("%." + e); }
                u.archives = sum(cr, files, sel.toString(), args.toArray(new String[0]));
            } catch (Exception ignore) {}
        }
        return u;
    }
    static long sum(ContentResolver cr, Uri u, String sel, String[] args) {
        long t = 0;
        try (Cursor cur = cr.query(u, new String[]{MediaStore.MediaColumns.SIZE}, sel, args, null)) { while (cur != null && cur.moveToNext()) t += cur.getLong(0); }
        return t;
    }

    /** Archives on storage (Find archives). */
    static List<File> findArchives(Context c, String q) {
        List<File> out = new ArrayList<>();
        if (!allFiles(c)) return out;
        try (Cursor cur = c.getContentResolver().query(MediaStore.Files.getContentUri("external"), new String[]{MediaStore.MediaColumns.DATA}, null, null, MediaStore.MediaColumns.DATE_MODIFIED + " DESC")) {
            while (cur != null && cur.moveToNext()) {
                String p = cur.getString(0); if (p == null) continue;
                File f = new File(p);
                if (Engine.isArchiveName(f.getName()) && (q == null || q.isEmpty() || f.getName().toLowerCase(Locale.ROOT).contains(q.toLowerCase(Locale.ROOT)))) out.add(f);
                if (out.size() >= 300) break;
            }
        } catch (Exception ignore) {}
        return out;
    }

    static String ago(long t) {
        long d = (System.currentTimeMillis() - t) / 1000;
        if (d < 60) return L.bn ? "এইমাত্র" : "Just now";
        if (d < 3600) return L.bn ? (d / 60) + " মিনিট আগে" : (d / 60) + "m ago";
        if (d < 86400) return L.bn ? (d / 3600) + " ঘণ্টা আগে" : (d / 3600) + "h ago";
        if (d < 172800) return L.bn ? "গতকাল" : "Yesterday";
        return new java.text.SimpleDateFormat("d MMM", Locale.US).format(new Date(t));
    }
}
