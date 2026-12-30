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

        final boolean[] delAfter = {false};
        if (src.file() != null && idx == null) {
            delAfter[0] = Store.prefs(m).getBoolean("delAfter", false);
            final Ui.Toggle dt = new Ui.Toggle(m, delAfter[0]); dt.onChange = () -> delAfter[0] = dt.on;
            b.addView(CreateSheet.optRow(m, L.t("Delete archive after extracting"), L.t("Only when every file came out fine"), dt));
        }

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
            Store.prefs(m).edit().putInt("overwrite", ow[0]).putBoolean("delAfter", delAfter[0]).apply();
            String folder = folderOn[0] ? Store.uniqueFolder(base[0], folderName) : "";
            startExtract(m, a, src, idx, strip, base[0], folder, ow[0], delAfter[0]);
        });
        b.addView(go, Ui.lpm(0, 18, 0, 0));
        c[0] = m.sheet(b, false);
    }

    static void startExtract(final Main m, final Engine.Arc a, final Engine.Src src, final int[] idx, final String strip, final String base, final String folder, final int ow) {
        startExtract(m, a, src, idx, strip, base, folder, ow, false);
    }
    static void startExtract(final Main m, final Engine.Arc a, final Engine.Src src, final int[] idx, final String strip, final String base, final String folder, final int ow, final boolean deleteAfter) {
        final Object[] d;
        try { d = Store.extractDest(m, base, folder); }
        catch (IOException e) {
            if (!Store.allFiles(m) && !base.startsWith("content:")) {
                m.message(L.t("All files access"), L.t("Sinduk needs All files access to open archives in any folder and save extracted files next to them. Nothing leaves your phone."), L.t("Allow"), m::requestAllFiles);
            } else m.message(L.t("Failed"), e.getMessage(), "OK", null);
            return;
        }
        final String pw = a.password(); final String cs = a.nameCharset;
        Job j = new Job(Job.EXTRACT, a.name, (String) d[1]);
        if (d.length > 2) j.outDir = (File) d[2];
        Set<Integer> sel = null; if (idx != null) { sel = new HashSet<>(); for (int i : idx) sel.add(i); }
        for (Engine.Entry e : a.entries) if (!e.dir && (sel == null || sel.contains(e.index))) { j.planned.add(new String[]{e.path, String.valueOf(e.size)}); j.filesTotal++; j.total += e.size; }
        j.body = job -> {
            Engine.Result r;
            try (Engine.Arc x = Engine.Arc.open(src, pw, cs)) { r = x.extract(idx, (Engine.Dest) d[0], strip, ow, job.prog); }
            if (deleteAfter && r.success() && src.file() != null) for (File v : FileOps.volumesOf(src.file())) v.delete();
            return r;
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
        Job j = new Job(Job.TEST, a.name, a.format + " · " + L.f("%d files", a.files));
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
            {L.t("Format"), a.format + (a.multiVolume ? " · " + L.t("multi-volume") : "")},
            {L.t("Original size"), Engine.human(a.totalSize)},
            {L.t("Packed size"), Engine.human(packed)},
            {L.t("Archive file"), Engine.human(a.phySize)},
            {L.t("Ratio"), ratio},
            {L.t("Method"), a.method == null ? "—" : a.method},
            {L.t("Solid"), L.t(a.solid ? "Yes" : "No")},
            {L.t("Encryption"), a.headersEncrypted ? L.t("AES-256 · file names hidden") : a.anyEncrypted ? L.t("Encrypted files") : L.t("None")},
            {L.t("Name encoding"), a.nameCharset != null ? a.nameCharset : "UTF-8"},
            {L.t("Files"), Fmt.bnDigits(String.valueOf(a.files))},
            {L.t("Folders"), Fmt.bnDigits(String.valueOf(a.folders))},
        };
        for (int i = 0; i < rows.length; i++) {
            if (i == 8 && !a.format.equals("ZIP")) continue;
            kvRow(m, card, rows[i][0], rows[i][1]);
        }
        b.addView(card, Ui.lpm(0, 14, 0, 0));
        if (a.comment != null && !a.comment.trim().isEmpty()) {
            b.addView(m.label(L.t("Comment")));
            TextView t = Ui.t(m, a.comment.trim(), 13, 400, Th.tx); t.setBackground(Ui.round(Th.bg, 14)); t.setPadding(Ui.dp(12), Ui.dp(10), Ui.dp(12), Ui.dp(10)); b.addView(t);
        }
        c[0] = m.sheet(b, false);
    }

    static void kvRow(Main m, LinearLayout card, String k, String v) {
        LinearLayout r = Ui.row(m); r.setPadding(0, Ui.dp(10), 0, Ui.dp(10));
        r.addView(Ui.t(m, k, 13, 500, Th.tx2), Ui.lpw(1));
        TextView t = Ui.t(m, v, 13.5f, 600, Th.tx); t.setGravity(Gravity.END); t.setMaxWidth(Ui.dp(210)); r.addView(t);
        if (card.getChildCount() > 0) card.addView(HomeTab.divider(m));
        card.addView(r);
    }

    // ------------------------------------------------------------ edit inside archives
    /** Runs archive edits as a job; reopens the archive (at dirAfter) when done. */
    static void startEdit(final Main m, final File arc, final String pw, final String charset, final List<Engine.Edit> edits, final String dirAfter) {
        Job j = new Job(Job.EDIT, arc.getName(), Store.pretty(m, arc.getParent()));
        for (Engine.Edit e : edits) if (e.items != null) for (Engine.Item i : e.items) if (!i.dir) { j.planned.add(new String[]{i.path, String.valueOf(i.size)}); j.filesTotal++; }
        j.body = job -> {
            File work = new File(m.getCacheDir(), "edit-work-" + System.currentTimeMillis());
            try { return Engine.edit(arc, pw, charset, edits, work, job.prog); } finally { Engine.deleteTree(work); }
        };
        j.outDir = arc;
        j.after = () -> m.ui.post(() -> {
            // swap the archive view for the updated archive
            for (int i = m.stack.size() - 1; i >= 0; i--) {
                Object t = m.stack.get(i).getTag();
                if (t instanceof ProgressView && i == m.stack.size() - 1) continue;
                if (t instanceof ArchiveView && ((ArchiveView) t).src.file() != null && ((ArchiveView) t).src.file().equals(arc)) {
                    while (m.stack.size() > i) { if (!m.pop()) break; }
                    m.openArchive(null, arc, pw, charset, dirAfter);
                    break;
                }
            }
        });
        JobService.start(m, j);
        Ui.toast(m, L.t("Updating archive") + "…");
    }

    // ------------------------------------------------------------ repair
    static void repair(final Main m, final File f) { repair(m, null, f); }
    static void repair(final Main m, final Uri u, final File f) {
        final String name = f != null ? f.getName() : Store.name(m, u);
        final String base = Store.extractBase(m);
        final String folder = Store.uniqueFolder(base, baseName(name) + "_repaired");
        final Object[] d;
        try { d = Store.extractDest(m, base, folder); } catch (IOException e) { m.message(L.t("Failed"), e.getMessage(), L.t("OK"), null); return; }
        Job j = new Job(Job.REPAIR, name, (String) d[1]);
        if (d.length > 2) j.outDir = (File) d[2];
        j.body = job -> { Engine.Src src = f != null ? new Engine.FileSrc(f) : Store.src(m, u); Engine.Result r = Engine.salvage(src, null, (Engine.Dest) d[0], job.prog); job.repairFailed = r.failed; r.failed = 0; if (r.ok == 0) throw new IOException(L.t("Nothing could be saved from this archive")); return r; };
        final File out = j.outDir;
        j.after = () -> { if (out != null) scan(m, out); };
        JobService.start(m, j);
        ProgressView.show(m, j);
    }

    // ------------------------------------------------------------ checksums
    /** Sheet with CRC32 / MD5 / SHA-1 / SHA-256; tap a value to copy it, paste a hash to compare. */
    static void checksums(final Main m, final String name, final long size, final Engine.Opener open) {
        final Runnable[] c = new Runnable[1];
        LinearLayout b = Ui.col(m);
        b.addView(m.sheetHead(L.t("Checksums"), name + " · " + Engine.human(size), c));
        final LinearLayout card = Ui.col(m); card.setBackground(Ui.round(Th.bg, 18)); card.setPadding(Ui.dp(14), Ui.dp(4), Ui.dp(14), Ui.dp(4));
        final String[] keys = {"CRC32", "MD5", "SHA-1", "SHA-256"};
        final TextView[] vals = new TextView[4];
        for (int i = 0; i < 4; i++) {
            LinearLayout r = Ui.col(m); r.setPadding(0, Ui.dp(10), 0, Ui.dp(10));
            LinearLayout top = Ui.row(m);
            top.addView(Ui.t(m, keys[i], 12, 650, Th.tx2), Ui.lpw(1));
            top.addView(Ui.icon(m, "copy", 15, 1.8f, Th.tx3));
            r.addView(top);
            vals[i] = Ui.t(m, "…", 12.5f, 500, Th.tx); vals[i].setTypeface(android.graphics.Typeface.MONOSPACE); vals[i].setTextIsSelectable(false);
            r.addView(vals[i], Ui.lpm(0, 5, 0, 0));
            final int k = i;
            Ui.click(r, 0, v -> { String t = vals[k].getText().toString(); if (t.length() < 8) return; ((android.content.ClipboardManager) m.getSystemService(android.content.Context.CLIPBOARD_SERVICE)).setPrimaryClip(android.content.ClipData.newPlainText(keys[k], t)); Ui.toast(m, keys[k] + " " + L.t("copied")); });
            if (i > 0) card.addView(HomeTab.divider(m));
            card.addView(r);
        }
        b.addView(card, Ui.lpm(0, 14, 0, 0));
        b.addView(m.label(L.t("Compare with")));
        LinearLayout f = Ui.fieldBox(m); f.addView(Ui.icon(m, "hash", 19, 1.7f, Th.tx2));
        final EditText cmp = Ui.field(m, L.t("Paste a checksum"), false); LinearLayout.LayoutParams cp = Ui.lpw(1); cp.leftMargin = Ui.dp(10); f.addView(cmp, cp);
        final TextView match = Ui.t(m, "", 12, 650, Th.tx2); f.addView(match);
        b.addView(f);
        cmp.addTextChangedListener(new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence x, int a, int b2, int d) {} public void onTextChanged(CharSequence x, int a, int b2, int d) {}
            public void afterTextChanged(android.text.Editable e) {
                String q = e.toString().trim(); if (q.isEmpty()) { match.setText(""); return; }
                for (int i = 0; i < 4; i++) if (vals[i].getText().toString().equalsIgnoreCase(q)) { Ui.setText(match, "✓ " + keys[i], 650); match.setTextColor(Th.dark ? 0xFF5BC883 : 0xFF15803D); return; }
                Ui.setText(match, L.t("No match"), 650); match.setTextColor(0xFFC62828);
            }
        });
        c[0] = m.sheet(b, false);
        new Thread(() -> {
            try (java.io.InputStream in = open.open()) {
                final String[] h = Engine.hashes(new java.io.BufferedInputStream(in, 1 << 16), null);
                m.ui.post(() -> { for (int i = 0; i < 4; i++) vals[i].setText(h[i]); });
            } catch (final Throwable e) { m.ui.post(() -> vals[0].setText(String.valueOf(e.getMessage()))); }
        }, "hash").start();
    }

    // ------------------------------------------------------------ ZIP comment
    static void commentSheet(final Main m, final ArchiveView av) {
        final File f = av.src.file(); if (f == null) return;
        final Runnable[] c = new Runnable[1];
        LinearLayout b = Ui.col(m);
        b.addView(m.sheetHead(L.t("Archive comment"), av.a.name, c));
        LinearLayout box = Ui.col(m); box.setBackground(Ui.roundStroke(Th.card, 16, Th.ln, 1.2f)); box.setPadding(Ui.dp(14), Ui.dp(12), Ui.dp(14), Ui.dp(12));
        final EditText e = Ui.field(m, L.t("Write a comment for this ZIP"), false);
        e.setSingleLine(false); e.setMinLines(4); e.setMaxLines(10); e.setGravity(Gravity.TOP); e.setText(av.a.comment == null ? "" : av.a.comment);
        box.addView(e);
        b.addView(box, Ui.lpm(0, 14, 0, 0));
        b.addView(Ui.btn(m, "check", L.t("Save comment"), 0, 50, 15, v -> {
            final String text = e.getText().toString();
            c[0].run();
            final View loading = m.loadingOverlay();
            new Thread(() -> {
                try { Engine.setZipComment(f, text); m.ui.post(() -> { m.root.removeView(loading); m.pop(); m.openArchive(null, f, av.a.password(), av.charset, av.dir); }); }
                catch (Throwable t) { m.ui.post(() -> { m.root.removeView(loading); m.message(L.t("Failed"), String.valueOf(t.getMessage()), L.t("OK"), null); }); }
            }).start();
        }), Ui.lpm(0, 16, 0, 0));
        c[0] = m.sheet(b, false);
    }

    // ------------------------------------------------------------ name encoding
    static String charsetLabel(String cs) {
        switch (cs) {
            case "auto": return L.t("Automatic"); case "UTF-8": return "UTF-8"; case "CP866": return L.t("Russian DOS") + " · CP866"; case "windows-1251": return L.t("Russian Windows") + " · CP1251";
            case "GBK": return L.t("Chinese") + " · GBK"; case "Shift_JIS": return L.t("Japanese") + " · Shift-JIS"; case "EUC-KR": return L.t("Korean") + " · EUC-KR";
            case "Big5": return L.t("Chinese Traditional") + " · Big5"; case "CP437": return L.t("Western DOS") + " · CP437"; default: return cs;
        }
    }
    static void encodingSheet(final Main m, String current, final java.util.function.Consumer<String> pick) {
        final Runnable[] c = new Runnable[1];
        LinearLayout b = Ui.col(m);
        b.addView(m.sheetHead(L.t("File name encoding"), L.t("Fixes garbled names in ZIPs made on older Windows PCs"), c));
        LinearLayout card = Ui.col(m); card.setBackground(Ui.round(Th.bg, 18));
        for (final String cs : Engine.NAME_CHARSETS) {
            LinearLayout r = Ui.row(m); r.setPadding(Ui.dp(14), Ui.dp(12), Ui.dp(14), Ui.dp(12));
            r.addView(Ui.t(m, charsetLabel(cs), 14, 560, Th.tx), Ui.lpw(1));
            if (cs.equals(current)) r.addView(Ui.icon(m, "check", 18, 2.2f, Th.acc));
            if (card.getChildCount() > 0) card.addView(HomeTab.divider(m));
            card.addView(r); Ui.click(r, 0, v -> { c[0].run(); pick.accept(cs); });
        }
        b.addView(card, Ui.lpm(0, 14, 0, 0));
        c[0] = m.sheet(b, true);
    }

    // ------------------------------------------------------------ batch extract
    /** Extract several archives at once: one queued job per archive. */
    static void batchSheet(final Main m, final List<File> arcs) {
        final Runnable[] c = new Runnable[1];
        LinearLayout b = Ui.col(m);
        long size = 0; for (File f : arcs) size += f.length();
        b.addView(m.sheetHead(L.t("Extract archives"), L.f("%d archives", arcs.size()) + " · " + Engine.human(size), c));
        final int[] where = {Store.prefs(m).getInt("batchWhere", 0)};
        b.addView(m.label(L.t("Extract to")));
        final Ui.Flow fl = new Ui.Flow(m, 8, 8);
        final String[] wl = {L.t("Next to each archive"), Store.pretty(m, Store.extractBase(m))};
        final Runnable[] draw = new Runnable[1];
        draw[0] = () -> { fl.removeAllViews(); for (int i = 0; i < 2; i++) { final int k = i; TextView ch = Ui.chip(m, wl[i], where[0] == i, 34, 14, 13); ch.setOnClickListener(v -> { where[0] = k; draw[0].run(); }); fl.addView(ch); } };
        draw[0].run(); b.addView(fl);
        final Ui.Toggle own = new Ui.Toggle(m, Store.prefs(m).getBoolean("batchOwn", true));
        b.addView(CreateSheet.optRow(m, L.t("Each into its own folder"), L.t("Folder named after the archive"), own));
        final Ui.Toggle del = new Ui.Toggle(m, false);
        b.addView(CreateSheet.optRow(m, L.t("Delete archives after extracting"), L.t("Only when every file came out fine"), del));
        LinearLayout note = Ui.row(m); note.setBackground(Ui.round(Th.accs, 14)); note.setPadding(Ui.dp(12), Ui.dp(10), Ui.dp(12), Ui.dp(10));
        note.addView(Ui.icon(m, "list-ordered", 16, 1.9f, Th.acc));
        TextView nt = Ui.t(m, L.t("They run one after another in the background. Locked archives try your saved passwords."), 11.5f, 400, Th.tx2); nt.setLineSpacing(Ui.dp(2), 1);
        LinearLayout.LayoutParams np = Ui.lpw(1); np.leftMargin = Ui.dp(8); note.addView(nt, np);
        b.addView(note, Ui.lpm(0, 8, 0, 0));
        b.addView(Ui.btn(m, "arrow-down-to-line", L.f("Extract %d archives", arcs.size()), 0, 50, 15, v -> {
            c[0].run();
            Store.prefs(m).edit().putInt("batchWhere", where[0]).putBoolean("batchOwn", own.on).apply();
            startBatch(m, arcs, where[0] == 0, own.on, del.on);
        }), Ui.lpm(0, 16, 0, 0));
        c[0] = m.sheet(b, false);
    }
    static void startBatch(final Main m, List<File> arcs, boolean nextTo, boolean ownFolder, boolean deleteAfter) {
        Job first = null;
        for (final File f : arcs) {
            final String base = nextTo && f.getParentFile() != null && f.getParentFile().canWrite() ? f.getParent() : Store.extractBase(m);
            final String folder = ownFolder ? Store.uniqueFolder(base, baseName(f.getName())) : "";
            final Object[] d;
            try { d = Store.extractDest(m, base, folder); } catch (IOException e) { continue; }
            Job j = new Job(Job.EXTRACT, f.getName(), (String) d[1]);
            if (d.length > 2) j.outDir = (File) d[2];
            j.body = job -> {
                Engine.Src src = new Engine.FileSrc(f); String cs = Store.prefs(m).getString("nameCharset", "auto");
                Engine.Arc x;
                try { x = Engine.Arc.open(src, null, cs); }
                catch (Engine.NeedPassword e) { String pw = Vault.tryAll(m, src, cs); if (pw == null) throw e; x = Engine.Arc.open(src, pw, cs); }
                try {
                    if ((x.anyEncrypted) && x.password() == null) { String pw = Vault.tryAll(m, src, cs); if (pw != null) x.setPassword(pw); }
                    job.total = x.totalSize; job.filesTotal = x.files;
                    Engine.Result r = x.extract(null, (Engine.Dest) d[0], "", Engine.KEEP_BOTH, job.prog);
                    if (deleteAfter && r.success()) for (File v : FileOps.volumesOf(f)) v.delete();
                    return r;
                } finally { x.close(); }
            };
            final File out = j.outDir;
            j.after = () -> { if (out != null) scan(m, out); };
            JobService.start(m, j);
            if (first == null) first = j;
        }
        if (first != null) ActivityView.show(m);
    }
}
