package com.sojib.sinduk;

import android.net.Uri;
import android.provider.DocumentsContract;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.*;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.*;

/** "New archive" bottom sheet (mockup 03); also used for Convert. */
final class CreateSheet {
    private CreateSheet() {}
    static final String[] FMT = Engine.FORMATS;
    static final String[] FMT_LABEL = {"7z", "ZIP", "TAR", "TAR.GZ", "TAR.XZ", "TAR.BZ2", "TAR.ZST", "TAR.LZ4", "ZST", "LZ4"};
    static final int[] LEVELS = {0, 1, 5, 7, 9};
    static final String[] LEVEL_SHORT = {"Store", "Fast", "Normal", "Max", "Ultra"};
    static final String[] LEVEL_LONG = {"Store", "Fast", "Normal", "Maximum", "Ultra"};
    static final long[] SPLITS = {0, 100L << 20, 700L << 20, 4000L << 20, -1};
    static final String[] SPLIT_LABEL = {"None", "100 MB", "700 MB", "4 GB", "Custom"};
    static boolean pwFormat(String f) { return f.equals("7z") || f.equals("zip"); }

    /** Used by screenshot tests to open the sheet in a given state. */
    static State preset;
    static final class State {
        String name; int fmt; int level; String password = ""; boolean encNames = true; int split; long customSplit; boolean deleteOrig; boolean showPw; boolean each;
    }

    static void show(Main m, Engine.Arc convertFrom) { open(m, null, null); }
    static void convert(Main m, Engine.Arc a, Engine.Src src) { open(m, a, src); }

    static void open(final Main m, final Engine.Arc conv, final Engine.Src convSrc) {
        if (conv == null && m.picked.isEmpty()) { m.pickFiles(); return; }
        final State s = preset != null ? preset : new State();
        boolean pre = preset != null; preset = null;
        android.content.SharedPreferences p = Store.prefs(m);
        if (!pre || s.name == null) { if (!pre) { s.fmt = Math.min(FMT.length - 1, p.getInt("fmt", 0)); s.level = p.getInt("level", 2); s.split = 0; } }
        if (conv != null) { s.name = Tools.baseName(conv.name); if (FMT[s.fmt].equals(Fmt.ext(conv.name))) s.fmt = conv.format.equals("7Z") ? 1 : 0; }
        else if (s.name == null) s.name = defaultName(m);
        final Runnable[] closer = new Runnable[1];
        final LinearLayout body = Ui.col(m);
        final Runnable[] draw = new Runnable[1];
        draw[0] = () -> { body.removeAllViews(); fill(m, body, s, conv, convSrc, closer, draw[0]); };
        draw[0].run();
        closer[0] = m.sheet(body, true);
    }

    static String defaultName(Main m) {
        if (m.pickedTop() == 1) {
            String n = !m.pickedFiles.isEmpty() ? m.pickedFiles.get(0).getName() : m.picked.get(0).path;
            File f = !m.pickedFiles.isEmpty() ? m.pickedFiles.get(0) : null;
            return f != null && f.isDirectory() ? n : Tools.baseName(n);
        }
        if (!m.pickedFiles.isEmpty() && m.pickedFiles.get(0).getParentFile() != null) return m.pickedFiles.get(0).getParentFile().getName();
        return "Archive-" + new SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(new Date());
    }

    static void fill(final Main m, final LinearLayout b, final State s, final Engine.Arc conv, final Engine.Src convSrc, final Runnable[] closer, final Runnable redraw) {
        boolean tar = !pwFormat(FMT[s.fmt]);
        boolean single = Engine.singleStream(FMT[s.fmt]);
        if (single && conv == null && m.pickedTop() == 1 && s.name != null && !m.pickedFiles.isEmpty() && m.pickedFiles.get(0).isFile() && s.name.equals(Tools.baseName(m.pickedFiles.get(0).getName()))) s.name = m.pickedFiles.get(0).getName();
        String sub;
        if (conv != null) sub = conv.name + " · " + L.f("%d files", conv.files) + " · " + Engine.human(conv.totalSize);
        else {
            int n = m.pickedTop();
            sub = Fmt.bnDigits(String.valueOf(n)) + " " + L.t("items") + " · " + Engine.human(m.pickedSize()) + (m.pickedFrom.isEmpty() ? "" : " · " + join(m.pickedFrom, 2));
        }
        b.addView(m.sheetHead(conv != null ? L.t("Convert archive") : L.t("New archive"), sub, closer));

        b.addView(m.label(L.t("Archive name")));
        LinearLayout nf = Ui.fieldBox(m);
        nf.addView(Ui.icon(m, "file-archive", 19, 1.7f, Th.acc));
        final EditText name = Ui.field(m, "", false); name.setText(s.name);
        name.addTextChangedListener(new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence x, int a, int c, int d) {} public void onTextChanged(CharSequence x, int a, int c, int d) {}
            public void afterTextChanged(android.text.Editable e) { s.name = e.toString(); }
        });
        LinearLayout.LayoutParams np = Ui.lpw(1); np.leftMargin = Ui.dp(10); nf.addView(name, np);
        nf.addView(Ui.t(m, "." + FMT[s.fmt], 14, 600, Th.tx3));
        b.addView(nf);
        if (s.each) { nf.setAlpha(0.45f); name.setEnabled(false); }

        b.addView(m.label(L.t("Format")));
        Ui.Flow fl = new Ui.Flow(m, 8, 8);
        for (int i = 0; i < FMT.length; i++) {
            final int k = i;
            TextView ch = Ui.chip(m, FMT_LABEL[i], s.fmt == i, 34, 14, 13);
            ch.setOnClickListener(v -> { s.fmt = k; if (!pwFormat(FMT[k])) s.password = ""; redraw.run(); });
            fl.addView(ch);
        }
        b.addView(fl);

        LinearLayout lh = Ui.row(m); lh.setPadding(Ui.dp(2), Ui.dp(14), Ui.dp(2), Ui.dp(2));
        lh.addView(Ui.t(m, L.t("Compression level"), 12, 600, Th.tx2), Ui.lpw(1));
        final TextView lv = Ui.t(m, FMT[s.fmt].equals("tar") ? "—" : L.t(LEVEL_LONG[s.level]), 12, 700, Th.acc); lh.addView(lv);
        b.addView(lh);
        final Ui.Slider sl = new Ui.Slider(m, 5, s.level);
        final LinearLayout labels = Ui.row(m);
        Runnable lab = () -> {
            labels.removeAllViews();
            for (int i = 0; i < 5; i++) {
                if (i > 0) labels.addView(new View(m), new LinearLayout.LayoutParams(0, 1, 1));
                labels.addView(Ui.t(m, L.t(LEVEL_SHORT[i]), 11, i == s.level ? 700 : 550, i == s.level ? Th.acc : Th.tx3));
            }
        };
        lab.run();
        sl.on = v -> { s.level = v; Ui.setText(lv, L.t(LEVEL_LONG[v]), 700); lab.run(); };
        LinearLayout.LayoutParams slp = Ui.lpm(6, 4, 6, 0); b.addView(sl, slp);
        b.addView(labels, Ui.lpm(0, 3, 0, 0));
        if (FMT[s.fmt].equals("tar")) { sl.setEnabled(false); sl.setAlpha(0.4f); labels.setAlpha(0.4f); }

        b.addView(m.label(L.t("Password")));
        LinearLayout pf = Ui.fieldBox(m);
        pf.addView(Ui.icon(m, "key-round", 19, 1.7f, Th.tx2));
        final EditText pw = Ui.field(m, tar ? L.t("No password in this format. Use 7z or ZIP") : L.t("Optional"), !s.showPw);
        pw.setText(s.password); pw.setEnabled(!tar);
        if (!s.showPw) { pw.setLetterSpacing(s.password.isEmpty() ? 0 : 0.2f); }
        pw.addTextChangedListener(new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence x, int a, int c, int d) {} public void onTextChanged(CharSequence x, int a, int c, int d) {}
            public void afterTextChanged(android.text.Editable e) { s.password = e.toString(); if (!s.showPw) pw.setLetterSpacing(s.password.isEmpty() ? 0 : 0.2f); }
        });
        LinearLayout.LayoutParams pp = Ui.lpw(1); pp.leftMargin = Ui.dp(10); pf.addView(pw, pp);
        Ui.IconView eye = Ui.icon(m, "eye", 19, 1.7f, Th.tx2);
        Ui.click(eye, 12, v -> { s.showPw = !s.showPw; pw.setTransformationMethod(s.showPw ? null : android.text.method.PasswordTransformationMethod.getInstance()); pw.setLetterSpacing(s.showPw || s.password.isEmpty() ? 0 : 0.2f); pw.setSelection(pw.length()); });
        pf.addView(eye);
        if (tar) pf.setAlpha(0.5f);
        b.addView(pf);

        boolean is7z = FMT[s.fmt].equals("7z");
        final Ui.Toggle enc = new Ui.Toggle(m, s.encNames && is7z);
        enc.onChange = () -> s.encNames = enc.on;
        View encRow = optRow(m, L.t("Encrypt file names"), is7z ? L.t("Hide the file list without the password") : L.t("Only 7z can hide names"), enc);
        if (!is7z) { encRow.setAlpha(0.45f); enc.setEnabled(false); }
        b.addView(encRow);

        TextView spl = m.label(L.t("Split into volumes")); spl.setPadding(Ui.dp(2), Ui.dp(4), Ui.dp(2), Ui.dp(7)); b.addView(spl);
        Ui.Flow sf = new Ui.Flow(m, 7, 7);
        for (int i = 0; i < SPLITS.length; i++) {
            final int k = i;
            String lbl = i == 4 && s.customSplit > 0 ? Engine.human(s.customSplit) : L.t(SPLIT_LABEL[i]);
            TextView ch = Ui.chip(m, lbl, s.split == i, 32, 10, 12);
            if (s.split == i) ch.setCompoundDrawables(null, null, null, null);
            ch.setOnClickListener(v -> { if (k == 4) custom(m, s, redraw); else { s.split = k; redraw.run(); } });
            sf.addView(ch);
        }
        b.addView(sf);

        if (conv == null && m.pickedTop() > 1) {
            final Ui.Toggle each = new Ui.Toggle(m, s.each);
            each.onChange = () -> { s.each = each.on; redraw.run(); };
            View eachRow = optRow(m, L.t("Each item to its own archive"), s.each ? L.f("%d archives, named after each item", m.pickedTop()) : L.t("Instead of one archive for everything"), each);
            eachRow.setPadding(0, Ui.dp(12), 0, Ui.dp(0));
            b.addView(eachRow);
        }

        final Ui.Toggle del = new Ui.Toggle(m, s.deleteOrig);
        del.onChange = () -> s.deleteOrig = del.on;
        View delRow = optRow(m, conv != null ? L.t("Delete the old archive after converting") : L.t("Delete originals after packing"), null, del);
        delRow.setPadding(0, Ui.dp(12), 0, Ui.dp(9));
        b.addView(delRow);

        LinearLayout note = Ui.row(m); note.setGravity(Gravity.TOP); note.setBackground(Ui.round(Th.accs, 14)); note.setPadding(Ui.dp(12), Ui.dp(10), Ui.dp(12), Ui.dp(10));
        LinearLayout.LayoutParams ip = Ui.lp(Ui.W, Ui.W); ip.topMargin = Ui.dp(1); note.addView(Ui.icon(m, "shield-check", 16, 1.9f, Th.acc), ip);
        String nt = single ? L.t("ZST and LZ4 pack one file. For several files use TAR.ZST or TAR.LZ4, or turn on each item to its own archive.")
                : tar ? L.t("TAR formats have no encryption. RAR is extract-only: it is a closed format.")
                : L.t("AES-256 encryption. RAR is extract-only: it is a closed format.");
        if (is7z && s.encNames && !s.password.isEmpty()) nt += " " + L.t("With hidden names the 7z level stays Normal.");
        TextView ntv = Ui.t(m, nt, 11.5f, 400, Th.tx2); ntv.setLineSpacing(Ui.dp(2), 1);
        LinearLayout.LayoutParams ntp = Ui.lpw(1); ntp.leftMargin = Ui.dp(8); note.addView(ntv, ntp);
        b.addView(note);

        LinearLayout go = Ui.btn(m, conv != null ? "refresh-cw" : "archive", conv != null ? L.t("Convert") : L.t("Create archive"), 0, 50, 15, v -> {
            String n = s.name.trim().replaceAll("[\\\\/:*?\"<>|]", "_");
            if (n.isEmpty() && !s.each) { Ui.toast(m, L.t("Archive name")); return; }
            if (Engine.singleStream(FMT[s.fmt]) && conv == null && !s.each && (m.picked.size() != 1 || m.picked.get(0).dir)) {
                m.message(FMT_LABEL[s.fmt], L.t("ZST and LZ4 pack one file. For several files use TAR.ZST or TAR.LZ4, or turn on each item to its own archive."), L.t("OK"), null); return;
            }
            if (Engine.singleStream(FMT[s.fmt]) && conv != null && conv.files != 1) { m.message(FMT_LABEL[s.fmt], L.t("ZST and LZ4 pack one file. For several files use TAR.ZST or TAR.LZ4, or turn on each item to its own archive."), L.t("OK"), null); return; }
            s.name = n;
            Store.prefs(m).edit().putInt("fmt", s.fmt).putInt("level", s.level).apply();
            closer[0].run();
            start(m, s, conv, convSrc);
        });
        b.addView(go, Ui.lpm(0, 12, 0, 16));
    }

    static View optRow(Main m, String title, String sub, View right) {
        LinearLayout r = Ui.row(m); r.setPadding(0, Ui.dp(9), 0, Ui.dp(9));
        LinearLayout tt = Ui.col(m);
        tt.addView(Ui.t(m, title, 14, 560, Th.tx));
        if (sub != null) { TextView st = Ui.t(m, sub, 11.5f, 400, Th.tx2); LinearLayout.LayoutParams p = Ui.lp(Ui.W, Ui.W); p.topMargin = Ui.dp(3); tt.addView(st, p); }
        r.addView(tt, Ui.lpw(1)); r.addView(right);
        return r;
    }
    static String join(List<String> l, int max) { StringBuilder b = new StringBuilder(); for (int i = 0; i < Math.min(max, l.size()); i++) { if (i > 0) b.append(", "); b.append(l.get(i)); } if (l.size() > max) b.append(" +").append(l.size() - max); return b.toString(); }

    static void custom(final Main m, final State s, final Runnable redraw) {
        final Runnable[] c = new Runnable[1];
        LinearLayout b = Ui.col(m);
        b.addView(m.sheetHead(L.bn ? "ভলিউমের সাইজ" : "Volume size", L.bn ? "মেগাবাইটে" : "In megabytes (MB)", c));
        LinearLayout f = Ui.fieldBox(m);
        final EditText e = Ui.field(m, "250", false); e.setInputType(InputType.TYPE_CLASS_NUMBER);
        f.addView(e, Ui.lpw(1)); f.addView(Ui.t(m, "MB", 14, 600, Th.tx3));
        b.addView(f, Ui.lpm(0, 14, 0, 0));
        b.addView(Ui.btn(m, null, "OK", 0, 48, 15, v -> {
            try { long mb = Long.parseLong(e.getText().toString().trim()); if (mb > 0) { s.customSplit = mb << 20; s.split = 4; } } catch (Exception ignore) {}
            c[0].run(); redraw.run();
        }), Ui.lpm(0, 14, 0, 0));
        c[0] = m.sheet(b, false);
    }

    // ------------------------------------------------------------ run
    static void start(final Main m, final State s, final Engine.Arc conv, final Engine.Src convSrc) {
        final Engine.Opts o = new Engine.Opts();
        o.format = FMT[s.fmt]; o.level = o.format.equals("tar") ? 0 : LEVELS[s.level];
        o.password = o.supportsPassword() && !s.password.isEmpty() ? s.password : null;
        o.encryptNames = o.format.equals("7z") && s.encNames;
        o.split = s.split == 4 ? s.customSplit : SPLITS[s.split];

        // where to save: next to the originals when possible, else the extract folder
        String outBase = Store.extractBase(m);
        File near = null;
        if (conv != null && convSrc.file() != null) near = convSrc.file().getParentFile();
        else if (conv == null && !m.pickedFiles.isEmpty() && m.pickedUris.isEmpty()) near = m.pickedFiles.get(0).getParentFile();
        if (near != null && near.canWrite()) outBase = near.getAbsolutePath();
        final Engine.VolFactory fac;
        String fileName = s.name + "." + o.format;
        final String where;
        if (outBase.startsWith("content:")) {
            fac = Store.treeFactory(m, Uri.parse(outBase), "");
            where = Store.pretty(m, outBase) + " › " + fileName;
        } else {
            File dir = new File(outBase);
            if (!dir.isDirectory() && !dir.mkdirs()) {
                m.message(L.t("All files access"), L.t("Sinduk needs All files access to open archives in any folder and save extracted files next to them. Nothing leaves your phone."), L.t("Allow"), m::requestAllFiles);
                return;
            }
            String test = o.split > 0 ? fileName + ".001" : fileName;
            for (int i = 2; new File(dir, test).exists(); i++) { fileName = s.name + " (" + i + ")." + o.format; test = o.split > 0 ? fileName + ".001" : fileName; }
            fac = Engine.dirFactory(dir);
            where = Store.pretty(m, dir.getAbsolutePath()) + " › " + fileName;
        }
        final String outName = fileName;
        final File outDir = outBase.startsWith("content:") ? null : new File(outBase);
        final boolean del = s.deleteOrig;

        if (o.password != null) Vault.remember(m, o.password);
        Job j;
        if (conv == null && s.each) {
            // one archive per picked item, queued one after another
            Job first = null;
            List<Object[]> groups = new ArrayList<>(); // {name, items, File or Uri}
            for (File f : m.pickedFiles) { List<Engine.Item> it = new ArrayList<>(); Engine.collect(f, "", it); groups.add(new Object[]{Engine.singleStream(o.format) || f.isDirectory() ? f.getName() : Tools.baseName(f.getName()), it, f}); }
            for (int k = 0; k < m.pickedUris.size(); k++) { Engine.Item it = CreateTab.itemFor(m, k); groups.add(new Object[]{Engine.singleStream(o.format) ? it.path : Tools.baseName(it.path), Collections.singletonList(it), m.pickedUris.get(k)}); }
            for (Object[] g : groups) {
                @SuppressWarnings("unchecked") final List<Engine.Item> items = (List<Engine.Item>) g[1];
                if (Engine.singleStream(o.format) && (items.size() != 1 || items.get(0).dir)) continue;
                String gn = ((String) g[0]).replaceAll("[\\\\/:*?\"<>|]", "_") + "." + o.format;
                final Engine.VolFactory gf; final String gw;
                if (outBase.startsWith("content:")) { gf = Store.treeFactory(m, Uri.parse(outBase), ""); gw = Store.pretty(m, outBase) + " › " + gn; }
                else {
                    File dir = new File(outBase); String base = gn.substring(0, gn.length() - o.format.length() - 1);
                    for (int i = 2; new File(dir, o.split > 0 ? gn + ".001" : gn).exists(); i++) gn = base + " (" + i + ")." + o.format;
                    gf = Engine.dirFactory(dir); gw = Store.pretty(m, dir.getAbsolutePath()) + " › " + gn;
                }
                final String name = gn; final Object src = g[2];
                Job gj = new Job(Job.CREATE, name, gw);
                for (Engine.Item it : items) if (!it.dir) { gj.planned.add(new String[]{it.path, String.valueOf(it.size)}); gj.filesTotal++; gj.total += it.size; }
                gj.body = job -> Engine.create(items, o, gf, name, job.prog);
                gj.after = () -> {
                    if (del) { if (src instanceof File) ArchiveView.deleteTree((File) src); else try { DocumentsContract.deleteDocument(m.getContentResolver(), (Uri) src); } catch (Exception ignore) {} }
                    if (outDir != null) Tools.scan(m, new File(outDir, name));
                };
                gj.outDir = outDir;
                JobService.start(m, gj);
                if (first == null) first = gj;
            }
            m.clearPicked();
            if (first != null) ActivityView.show(m);
            return;
        }
        if (conv == null) {
            final List<Engine.Item> items = new ArrayList<>(m.picked);
            final List<File> files = new ArrayList<>(m.pickedFiles); final List<Uri> uris = new ArrayList<>(m.pickedUris);
            j = new Job(Job.CREATE, outName, where);
            for (Engine.Item it : items) if (!it.dir) { j.planned.add(new String[]{it.path, String.valueOf(it.size)}); j.filesTotal++; j.total += it.size; }
            j.body = job -> Engine.create(items, o, fac, outName, job.prog);
            j.after = () -> {
                if (del) { for (File f : files) ArchiveView.deleteTree(f); for (Uri u : uris) try { DocumentsContract.deleteDocument(m.getContentResolver(), u); } catch (Exception ignore) {} }
                if (outDir != null) Tools.scan(m, new File(outDir, outName));
            };
            m.clearPicked();
        } else {
            final String pw = conv.password(); final String cs = conv.nameCharset;
            j = new Job(Job.CONVERT, outName, where);
            for (Engine.Entry e : conv.entries) if (!e.dir) { j.planned.add(new String[]{e.path, String.valueOf(e.size)}); j.filesTotal++; }
            j.total = conv.totalSize * 2;
            j.body = job -> {
                File tmp = new File(m.getCacheDir(), "convert-" + System.currentTimeMillis()); tmp.mkdirs();
                try {
                    Engine.Prog first = shifted(job, 0);
                    try (Engine.Arc x = Engine.Arc.open(convSrc, pw, cs)) { Engine.Result r = x.extract(null, new Engine.FileDest(tmp), "", Engine.OVERWRITE, first); if (!r.success()) return r; }
                    List<Engine.Item> items = new ArrayList<>(); File[] k = tmp.listFiles(); if (k != null) { Arrays.sort(k); for (File c : k) Engine.collect(c, "", items); }
                    synchronized (job.lines) { job.lines.clear(); } job.filesDone = 0;
                    return Engine.create(items, o, fac, outName, shifted(job, conv.totalSize));
                } finally { ArchiveView.deleteTree(tmp); }
            };
            j.after = () -> { if (del && convSrc.file() != null) convSrc.file().delete(); if (outDir != null) Tools.scan(m, new File(outDir, outName)); };
        }
        j.outDir = outDir;
        JobService.start(m, j);
        ProgressView.show(m, j);
    }

    /** Progress reporter that adds a fixed offset (two-phase convert). */
    static Engine.Prog shifted(final Job j, final long base) {
        return new Engine.Prog() {
            public void total(long b) {}
            public void done(long b) { j.prog.done(base + b); }
            public void file(String p, long sz, int st) { j.prog.file(p, sz, st); }
            public boolean cancelled() { return j.prog.cancelled(); }
            public void pauseGate() { j.prog.pauseGate(); }
        };
    }
}
