package com.sojib.sinduk;

import android.media.MediaScannerConnection;
import android.net.Uri;
import android.provider.DocumentsContract;
import android.view.Gravity;
import android.view.View;
import android.widget.*;

import java.io.File;
import java.io.IOException;
import java.util.*;

/** Operations that start jobs: extract, test, convert, create, plus the extract and info sheets. */
final class Tools {
    private Tools() {}

    interface Opened { void got(Engine.Arc a, Engine.Src src); }

    /** Opens an archive off the UI thread (asking for a password if needed) and hands it over. */
    static void open(final Main m, final Uri u, final File f, final String pw, final Opened then) {
        final View loading = m.loadingOverlay();
        new Thread(() -> {
            try {
                Engine.Src src = f != null ? new Engine.FileSrc(f) : Store.src(m, u);
                Engine.Arc a = Engine.Arc.open(src, pw);
                m.ui.post(() -> { m.root.removeView(loading); Store.addRecent(m, f != null ? f.getAbsolutePath() : u.toString(), a); then.got(a, src); });
            } catch (Engine.NeedPassword e) {
                m.ui.post(() -> { m.root.removeView(loading); m.askPassword(L.t("This archive is locked"), f != null ? f.getName() : Store.name(m, u), e.wrong, p -> open(m, u, f, p, then)); });
            } catch (Throwable e) {
                m.ui.post(() -> { m.root.removeView(loading); m.message(L.t("Failed"), String.valueOf(e.getMessage()), "OK", null); });
            }
        }, "open").start();
    }

    static void extractWhole(Main m, Uri u, File f) { open(m, u, f, null, (a, src) -> extractSheet(m, a, src, null, "")); }
    static void test(Main m, Uri u, File f, Engine.Arc already) {
        if (already != null) { startTest(m, already); return; }
        open(m, u, f, null, (a, src) -> startTest(m, a));
    }
    static void convert(Main m, Uri u, File f) { open(m, u, f, null, (a, src) -> CreateSheet.convert(m, a, src)); }

    static String baseName(String n) {
        String l = n.toLowerCase(Locale.ROOT);
        for (String e : new String[]{".tar.gz", ".tar.xz", ".tar.bz2", ".7z.001", ".zip.001"}) if (l.endsWith(e)) return n.substring(0, n.length() - e.length());
        if (l.matches(".+\\.part0*1\\.rar$")) return n.substring(0, l.lastIndexOf(".part"));
        int d = n.lastIndexOf('.'); return d > 0 ? n.substring(0, d) : n;
    }

    /** Is everything inside one top-level folder? Then no extra folder is needed. */
    static boolean singleTop(Engine.Arc a, String strip) {
        String top = null;
        for (Engine.Entry e : a.entries) {
            String p = e.path; if (!strip.isEmpty()) { if (!p.startsWith(strip)) continue; p = p.substring(strip.length()); }
            int i = p.indexOf('/'); String t = i < 0 ? p : p.substring(0, i);
            if (i < 0 && !e.dir) return false;
            if (top == null) top = t; else if (!top.equals(t)) return false;
        }
        return top != null;
    }

    static File treeToFile(Main m, Uri tree) {
        if (!Store.allFiles(m)) return null;
        try {
            String id = DocumentsContract.getTreeDocumentId(tree);
            if (!"com.android.externalstorage.documents".equals(tree.getAuthority())) return null;
            int i = id.indexOf(':'); String vol = id.substring(0, i), p = id.substring(i + 1);
            File f = "primary".equalsIgnoreCase(vol) ? new File(Store.root(), p) : new File("/storage/" + vol, p);
            return f.isDirectory() ? f : null;
        } catch (Exception e) { return null; }
    }

    /** Extract options sheet. idx null = everything. */
    static void extractSheet(final Main m, final Engine.Arc a, final Engine.Src src, final int[] idx, final String strip) {
        final Runnable[] c = new Runnable[1];
        long size = 0; int n = 0;
        Set<Integer> sel = null; if (idx != null) { sel = new HashSet<>(); for (int i : idx) sel.add(i); }
        for (Engine.Entry e : a.entries) if (!e.dir && (sel == null || sel.contains(e.index))) { size += e.size; n++; }
        LinearLayout b = Ui.col(m);
        b.addView(m.sheetHead(L.t("Extract"), n + " " + L.t("items") + " · " + Engine.human(size) + " · " + a.name, c));

        final String[] base = {Store.extractBase(m)};
        final boolean[] folderOn = {!(idx == null && singleTop(a, strip))};
        final String folderName = baseName(a.name);
        b.addView(m.label(L.t("Extract to")));
        LinearLayout dest = Ui.fieldBox(m);
        dest.addView(Ui.icon(m, "folder-open", 19, 1.7f, Th.acc));
        final TextView where = Ui.ell(Ui.t(m, "", 14, 550, Th.tx)); LinearLayout.LayoutParams wp = Ui.lpw(1); wp.leftMargin = Ui.dp(10); dest.addView(where, wp);
        TextView change = Ui.t(m, L.bn ? "বদলান" : "Change", 13, 650, Th.acc); dest.addView(change);
        b.addView(dest);
        final Runnable showWhere = () -> where.setText(Store.pretty(m, base[0]) + (folderOn[0] ? " › " + folderName : ""));
        showWhere.run();
        Ui.click(change, 10, v -> m.pickTree(u -> { File f = treeToFile(m, u); base[0] = f != null ? f.getAbsolutePath() : u.toString(); showWhere.run(); }));

        LinearLayout opt = Ui.row(m); opt.setPadding(0, Ui.dp(12), 0, Ui.dp(4));
        LinearLayout ot = Ui.col(m);
        ot.addView(Ui.t(m, L.bn ? "আলাদা ফোল্ডারে রাখুন" : "Put files in a new folder", 14, 560, Th.tx));
        TextView os = Ui.t(m, folderName, 11.5f, 400, Th.tx2); LinearLayout.LayoutParams op = Ui.lp(Ui.W, Ui.W); op.topMargin = Ui.dp(2); ot.addView(os, op);
        opt.addView(ot, Ui.lpw(1));
        final Ui.Toggle tg = new Ui.Toggle(m, folderOn[0]); tg.onChange = () -> { folderOn[0] = tg.on; showWhere.run(); };
        opt.addView(tg); b.addView(opt);

        b.addView(m.label(L.t("If a file exists")));
        final int[] ow = {Store.prefs(m).getInt("overwrite", Engine.KEEP_BOTH)};
        final Ui.Flow chips = new Ui.Flow(m, 8, 8);
        final String[] owl = {L.t("Overwrite"), L.t("Skip"), L.t("Keep both")};
        final Runnable[] drawChips = new Runnable[1];
        drawChips[0] = () -> {
            chips.removeAllViews();
            for (int i = 0; i < 3; i++) { final int k = i; TextView ch = Ui.chip(m, owl[i], ow[0] == i, 34, 14, 13); ch.setOnClickListener(v -> { ow[0] = k; drawChips[0].run(); }); chips.addView(ch); }
        };
        drawChips[0].run();
        b.addView(chips);

        LinearLayout go = Ui.btn(m, "arrow-down-to-line", L.t("Extract"), 0, 50, 15, v -> {
            c[0].run();
            Store.prefs(m).edit().putInt("overwrite", ow[0]).apply();
            String folder = folderOn[0] ? Store.uniqueFolder(base[0], folderName) : "";
            startExtract(m, a, src, idx, strip, base[0], folder, ow[0]);
        });
        b.addView(go, Ui.lpm(0, 18, 0, 0));
        c[0] = m.sheet(b, false);
    }

    static void startExtract(final Main m, final Engine.Arc a, final Engine.Src src, final int[] idx, final String strip, final String base, final String folder, final int ow) {
        final Object[] d;
        try { d = Store.extractDest(m, base, folder); }
        catch (IOException e) {
            if (!Store.allFiles(m) && !base.startsWith("content:")) {
                m.message(L.t("All files access"), L.t("Sinduk needs All files access to open archives in any folder and save extracted files next to them. Nothing leaves your phone."), L.t("Allow"), m::requestAllFiles);
            } else m.message(L.t("Failed"), e.getMessage(), "OK", null);
            return;
        }
        final String pw = a.password();
        Job j = new Job(Job.EXTRACT, a.name, (String) d[1]);
        if (d.length > 2) j.outDir = (File) d[2];
        Set<Integer> sel = null; if (idx != null) { sel = new HashSet<>(); for (int i : idx) sel.add(i); }
        for (Engine.Entry e : a.entries) if (!e.dir && (sel == null || sel.contains(e.index))) { j.planned.add(new String[]{e.path, String.valueOf(e.size)}); j.filesTotal++; j.total += e.size; }
        j.body = job -> {
            try (Engine.Arc x = Engine.Arc.open(src, pw)) { return x.extract(idx, (Engine.Dest) d[0], strip, ow, job.prog); }
        };
        final File out = j.outDir;
        j.after = () -> { if (out != null) scan(m, out); };
        JobService.start(m, j);
        ProgressView.show(m, j);
    }

    static void scan(Main m, File dir) {
        List<String> files = new ArrayList<>(); walk(dir, files, 2000);
        if (!files.isEmpty()) MediaScannerConnection.scanFile(m.getApplicationContext(), files.toArray(new String[0]), null, null);
    }
    static void walk(File f, List<String> out, int max) {
        if (out.size() >= max) return;
        if (f.isDirectory()) { File[] k = f.listFiles(); if (k != null) for (File c : k) walk(c, out, max); }
        else out.add(f.getAbsolutePath());
    }

    static void startTest(final Main m, final Engine.Arc a) {
        Job j = new Job(Job.TEST, a.name, a.format + " · " + a.files + " files");
        for (Engine.Entry e : a.entries) if (!e.dir) { j.planned.add(new String[]{e.path, String.valueOf(e.size)}); j.filesTotal++; j.total += e.size; }
        final Engine.Src src = a.src; final String pw = a.password();
        j.body = job -> { try (Engine.Arc x = Engine.Arc.open(src, pw)) { return x.test(job.prog); } };
        JobService.start(m, j);
        ProgressView.show(m, j);
    }

    /** Info sheet: format, sizes, ratio, method, solid, encryption, counts, comment. */
    static void info(final Main m, Engine.Arc a) {
        final Runnable[] c = new Runnable[1];
        LinearLayout b = Ui.col(m);
        b.addView(m.sheetHead(L.t("Archive info"), a.name, c));
        LinearLayout card = Ui.col(m); card.setBackground(Ui.round(Th.bg, 18)); card.setPadding(Ui.dp(14), Ui.dp(4), Ui.dp(14), Ui.dp(4));
        long packed = a.packedTotal > 0 ? a.packedTotal : a.phySize;
        String ratio = a.totalSize > 0 ? Math.round(packed * 100.0 / a.totalSize) + "%" : "—";
        String[][] rows = {
            {"Format", a.format + (a.multiVolume ? " · multi-volume" : "")},
            {"Original size", Engine.human(a.totalSize)},
            {"Packed size", Engine.human(packed)},
            {"Archive file", Engine.human(a.phySize)},
            {"Ratio", ratio},
            {"Method", a.method == null ? "—" : a.method},
            {"Solid", a.solid ? "Yes" : "No"},
            {"Encryption", a.headersEncrypted ? "AES-256 · file names hidden" : a.anyEncrypted ? "Encrypted files" : "None"},
            {"Files", String.valueOf(a.files)},
            {"Folders", String.valueOf(a.folders)},
        };
        for (int i = 0; i < rows.length; i++) {
            LinearLayout r = Ui.row(m); r.setPadding(0, Ui.dp(10), 0, Ui.dp(10));
            r.addView(Ui.t(m, rows[i][0], 13, 500, Th.tx2), Ui.lpw(1));
            TextView v = Ui.t(m, rows[i][1], 13.5f, 600, Th.tx); v.setGravity(Gravity.END); r.addView(v);
            if (i > 0) card.addView(HomeTab.divider(m));
            card.addView(r);
        }
        b.addView(card, Ui.lpm(0, 14, 0, 0));
        if (a.comment != null && !a.comment.trim().isEmpty()) {
            b.addView(m.label("Comment"));
            TextView t = Ui.t(m, a.comment.trim(), 13, 400, Th.tx); t.setBackground(Ui.round(Th.bg, 14)); t.setPadding(Ui.dp(12), Ui.dp(10), Ui.dp(12), Ui.dp(10)); b.addView(t);
        }
        c[0] = m.sheet(b, false);
    }
}
