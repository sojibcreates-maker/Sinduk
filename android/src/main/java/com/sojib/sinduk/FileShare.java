package com.sojib.sinduk;

import android.content.ClipData;
import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;
import android.webkit.MimeTypeMap;

import java.io.File;
import java.io.FileNotFoundException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Minimal FileProvider: serves files the app explicitly grants (share, APK install). Not exported. */
public class FileShare extends ContentProvider {
    static final String AUTH = "com.sojib.sinduk.files";

    static Uri uri(File f) { return new Uri.Builder().scheme("content").authority(AUTH).appendPath("f").appendPath(f.getAbsolutePath()).build(); }
    static File file(Uri u) { List<String> s = u.getPathSegments(); return s.size() < 2 ? null : new File(s.get(1)); }
    static String mime(String name) {
        String e = Fmt.ext(name); if (e.equals("apk")) return "application/vnd.android.package-archive";
        String t = MimeTypeMap.getSingleton().getMimeTypeFromExtension(e.toLowerCase(Locale.ROOT));
        return t == null ? "application/octet-stream" : t;
    }

    static void send(Context c, List<File> files) {
        Intent i;
        if (files.size() == 1) {
            Uri u = uri(files.get(0));
            i = new Intent(Intent.ACTION_SEND).setType(mime(files.get(0).getName())).putExtra(Intent.EXTRA_STREAM, u);
            i.setClipData(ClipData.newRawUri(files.get(0).getName(), u));
        } else {
            ArrayList<Uri> us = new ArrayList<>(); for (File f : files) us.add(uri(f));
            i = new Intent(Intent.ACTION_SEND_MULTIPLE).setType("*/*").putParcelableArrayListExtra(Intent.EXTRA_STREAM, us);
            ClipData cd = ClipData.newRawUri("files", us.get(0)); for (int k = 1; k < us.size(); k++) cd.addItem(new ClipData.Item(us.get(k))); i.setClipData(cd);
        }
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        c.startActivity(Intent.createChooser(i, null).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION));
    }

    @Override public boolean onCreate() { return true; }
    @Override public String getType(Uri u) { File f = file(u); return f == null ? null : mime(f.getName()); }
    @Override public ParcelFileDescriptor openFile(Uri u, String mode) throws FileNotFoundException {
        File f = file(u); if (f == null || !f.isFile()) throw new FileNotFoundException(String.valueOf(u));
        // files opened for editing from inside an archive may be written back by the other app
        boolean editable = false;
        try { editable = f.getCanonicalPath().startsWith(new File(getContext().getCacheDir(), "edit").getCanonicalPath() + File.separator); } catch (java.io.IOException ignore) {}
        if (editable && mode != null && mode.contains("w")) return ParcelFileDescriptor.open(f, ParcelFileDescriptor.parseMode(mode));
        return ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY);
    }
    @Override public Cursor query(Uri u, String[] proj, String sel, String[] args, String sort) {
        File f = file(u); if (f == null) return null;
        String[] cols = proj == null ? new String[]{OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE} : proj;
        MatrixCursor c = new MatrixCursor(cols); Object[] row = new Object[cols.length];
        for (int i = 0; i < cols.length; i++) row[i] = OpenableColumns.DISPLAY_NAME.equals(cols[i]) ? f.getName() : OpenableColumns.SIZE.equals(cols[i]) ? f.length() : null;
        c.addRow(row); return c;
    }
    @Override public Uri insert(Uri u, ContentValues v) { return null; }
    @Override public int delete(Uri u, String s, String[] a) { return 0; }
    @Override public int update(Uri u, ContentValues v, String s, String[] a) { return 0; }
}
