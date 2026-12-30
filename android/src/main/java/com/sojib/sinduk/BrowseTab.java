package com.sojib.sinduk;

import android.content.SharedPreferences;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.*;

import java.io.File;
import java.util.*;

/**
 * Storage file manager (Browse tab): roots, favourites, path bar, sort / filter / hidden files, folder sizes,
 * multi-select with copy, cut, paste, delete, rename, new folder, properties, checksums, compress and batch extract.
 * Needs All files access; explains it and offers the system picker otherwise.
 */
final class BrowseTab {
    final Main m;
    File dir;
    final Set<File> sel = new LinkedHashSet<>();
    List<File> shown = new ArrayList<>();
    ListView list; BaseAdapter adapter; LinearLayout bar, crumbs, roots; TextView pathSub;
    /** Copy / cut clipboard (kept while browsing other folders). */
    static final List<File> clip = new ArrayList<>(); static boolean clipMove;
    /** Folder sizes computed in the background. */
    static final Map<File, FileOps.Stat> sizes = Collections.synchronizedMap(new HashMap<>());
    final Set<File> sizing = new HashSet<>();

    BrowseTab(Main m) { this.m = m; dir = Store.root(); }

    SharedPreferences p() { return Store.prefs(m); }
    boolean showHidden() { return p().getBoolean("showHidden", false); }
    boolean folderSizes() { return p().getBoolean("folderSizes", false); }
    int sort() { return p().getInt("fmSort", 0); }
    boolean desc() { return p().getBoolean("fmDesc", false); }

    View build() {
        if (!Store.allFiles(m)) return noAccess();
        FrameLayout f = Ui.frame(m);
        list = new ListView(m);
        list.setDivider(null); list.setSelector(new android.graphics.drawable.ColorDrawable(0)); list.setClipToPadding(false); list.setVerticalScrollBarEnabled(false);
        list.setOverScrollMode(View.OVER_SCROLL_NEVER);
        list.setPadding(Ui.dp(16), 0, Ui.dp(16), m.navHeight() + Ui.dp(96));
        list.addHeaderView(header(), null, false);
        adapter = new Adapter(); list.setAdapter(adapter);
        f.addView(list, new FrameLayout.LayoutParams(Ui.M, Ui.M));
        bar = Ui.row(m);
        FrameLayout.LayoutParams bp = new FrameLayout.LayoutParams(Ui.M, Ui.dp(64), Gravity.BOTTOM); bp.setMargins(Ui.dp(12), 0, Ui.dp(12), m.navHeight() + Ui.dp(10));
        f.addView(bar, bp);
        load();
        return f;
    }

    View header() {
        LinearLayout h = Ui.col(m); h.setPadding(0, Ui.topInset + Ui.dp(8), 0, 0);
        LinearLayout tr = Ui.row(m);
        LinearLayout tt = Ui.col(m);
        TextView t = Ui.t(m, L.t("Browse"), 26, 650, Th.tx); Ui.ls(t, -0.6f, 26); tt.addView(t);
        pathSub = Ui.ell(Ui.t(m, "", 13, 400, Th.tx2)); LinearLayout.LayoutParams sp = Ui.lp(Ui.W, Ui.W); sp.topMargin = Ui.dp(5); tt.addView(pathSub, sp);
        tr.addView(tt, Ui.lpw(1));
        tr.addView(Ui.circleBtn(m, "search", 19, 1.8f, v -> SearchView.show(m, dir, SearchView.T_ALL)), Ui.lp(Ui.dp(40), Ui.dp(40)));
        LinearLayout.LayoutParams up = Ui.lp(Ui.dp(40), Ui.dp(40)); up.leftMargin = Ui.dp(8);
        tr.addView(Ui.circleBtn(m, "folder-up", 19, 1.8f, v -> up()), up);
        LinearLayout.LayoutParams mo = Ui.lp(Ui.dp(40), Ui.dp(40)); mo.leftMargin = Ui.dp(8);
        tr.addView(Ui.circleBtn(m, "ellipsis-vertical", 19, 1.8f, v -> folderMenu()), mo);
        h.addView(tr, Ui.lpm(4, 6, 0, 0));
        // quick roots + favourites
        roots = Ui.row(m);
        HorizontalScrollView rs = new HorizontalScrollView(m); rs.setHorizontalScrollBarEnabled(false); rs.setClipToPadding(false); rs.addView(roots);
        h.addView(rs, Ui.lpm(0, 14, 0, 0));
        crumbs = Ui.row(m);
        HorizontalScrollView hs = new HorizontalScrollView(m); hs.setHorizontalScrollBarEnabled(false); hs.addView(crumbs);
        h.addView(hs, Ui.lpm(4, 14, 4, 10));
        return h;
    }

    void drawRoots() {
        roots.removeAllViews();
        List<String[]> rs = new ArrayList<>(); // {label, path, icon}
        rs.add(new String[]{L.t("Internal storage"), Store.root().getAbsolutePath(), "smartphone"});
        rs.add(new String[]{L.t("Downloads"), Store.downloads().getAbsolutePath(), "download"});
        rs.add(new String[]{L.t("Documents"), new File(Store.root(), "Documents").getAbsolutePath(), "file-text"});
        for (File r : sdCards()) rs.add(new String[]{L.t("SD card") + (sdCards().size() > 1 ? " " + r.getName() : ""), r.getAbsolutePath(), "hard-drive"});
        for (String fav : favourites()) rs.add(new String[]{new File(fav).getName(), fav, "star"});
        String cur = dir.getAbsolutePath(); String best = null;
        for (String[] r : rs) if ((cur.equals(r[1]) || cur.startsWith(r[1] + "/")) && (best == null || r[1].length() > best.length())) best = r[1];
        for (final String[] r : rs) {
            boolean on = r[1].equals(best);
            LinearLayout ch = Ui.row(m); ch.setBackground(Ui.round(on ? Th.accs : Th.chip, 12)); ch.setPadding(Ui.dp(12), 0, Ui.dp(14), 0);
            ch.addView(Ui.icon(m, r[2], 15, 1.9f, on ? Th.acc : Th.tx2));
            TextView tv = Ui.t(m, r[0], 13, 550, on ? Th.acc : Th.tx); LinearLayout.LayoutParams tp = Ui.lp(Ui.W, Ui.W); tp.leftMargin = Ui.dp(6); ch.addView(tv, tp);
            Ui.click(ch, 12, v -> { File f = new File(r[1]); f.mkdirs(); dir = f; sel.clear(); load(); list.setSelection(0); });
            if (r[2].equals("star")) ch.setOnLongClickListener(v -> { m.confirm(L.t("Remove from favourites"), r[1], L.t("Remove"), true, () -> { toggleFav(new File(r[1])); load(); }); return true; });
            LinearLayout.LayoutParams p = Ui.lp(Ui.W, Ui.dp(34)); p.rightMargin = Ui.dp(8); roots.addView(ch, p);
        }
    }

    static List<File> sdCards() {
        List<File> r = new ArrayList<>();
        File[] s = new File("/storage").listFiles();
        if (s != null) for (File f : s) if (!f.getName().equals("emulated") && !f.getName().equals("self") && f.canRead()) r.add(f);
        return r;
    }
    static List<File> roots() { List<File> r = new ArrayList<>(); r.add(Store.root()); r.addAll(sdCards()); return r; }

    List<String> favourites() {
        List<String> out = new ArrayList<>();
        for (String s : p().getString("favs", "").split("\n")) if (!s.isEmpty()) out.add(s);
        return out;
    }
    boolean isFav(File f) { return favourites().contains(f.getAbsolutePath()); }
    void toggleFav(File f) {
        List<String> l = favourites(); String k = f.getAbsolutePath();
        if (!l.remove(k)) l.add(k);
        StringBuilder b = new StringBuilder(); for (String s : l) { if (b.length() > 0) b.append('\n'); b.append(s); }
        p().edit().putString("favs", b.toString()).apply();
    }

    Comparator<File> comparator() {
        Comparator<File> c;
        switch (sort()) {
            case 1: c = (a, b) -> Long.compare(size(b), size(a)); break;
            case 2: c = (a, b) -> { int x = Fmt.ext(a.getName()).compareTo(Fmt.ext(b.getName())); return x != 0 ? x : a.getName().compareToIgnoreCase(b.getName()); }; break;
            case 3: c = (a, b) -> Long.compare(b.lastModified(), a.lastModified()); break;
            default: c = (a, b) -> a.getName().compareToIgnoreCase(b.getName());
        }
        final Comparator<File> c2 = desc() ? c.reversed() : c;
        return (a, b) -> a.isDirectory() != b.isDirectory() ? (a.isDirectory() ? -1 : 1) : c2.compare(a, b);
    }
    long size(File f) { if (!f.isDirectory()) return f.length(); FileOps.Stat s = sizes.get(f); return s == null ? -1 : s.bytes; }

    void load() {
        File[] k = dir.listFiles();
        List<File> l = new ArrayList<>();
        boolean hid = showHidden();
        if (k != null) for (File f : k) if (hid || !f.getName().startsWith(".")) l.add(f);
        Collections.sort(l, comparator());
        shown = l;
        sel.retainAll(new HashSet<>(l));
        adapter.notifyDataSetChanged();
        pathSub.setText(Store.pretty(m, dir.getAbsolutePath()) + " · " + L.f("%d items", l.size()));
        Ui.font(pathSub, 400);
        drawRoots();
        crumbs.removeAllViews();
        crumbs.addView(Ui.icon(m, "hard-drive", 15, 1.8f, Th.tx2));
        List<File> chain = new ArrayList<>();
        for (File f = dir; f != null; f = f.getParentFile()) { chain.add(0, f); if (roots().contains(f)) break; }
        for (int i = 0; i < chain.size(); i++) {
            final File f = chain.get(i); boolean last = i == chain.size() - 1;
            if (i > 0) crumbs.addView(Ui.icon(m, "chevron-right", 14, 1.8f, Th.tx2));
            TextView c = Ui.t(m, i == 0 ? (f.equals(Store.root()) ? L.t("Storage") : f.getName()) : f.getName(), 12.5f, last ? 650 : 550, last ? Th.tx : Th.tx2);
            c.setPadding(Ui.dp(4), Ui.dp(2), Ui.dp(4), Ui.dp(2));
            if (!last) Ui.click(c, 6, v -> { dir = f; sel.clear(); load(); });
            else c.setOnLongClickListener(v -> { copyText(dir.getAbsolutePath()); return true; });
            crumbs.addView(c);
        }
        updateBar();
    }
    void copyText(String s) {
        ((android.content.ClipboardManager) m.getSystemService(android.content.Context.CLIPBOARD_SERVICE)).setPrimaryClip(android.content.ClipData.newPlainText("path", s));
        Ui.toast(m, L.t("Path copied"));
    }

    boolean up() {
        if (roots().contains(dir) || dir.getParentFile() == null) return false;
        File old = dir; dir = dir.getParentFile(); sel.clear(); load();
        int i = shown.indexOf(old); if (i >= 0) list.setSelection(i);
        return true;
    }

    // ------------------------------------------------------------ bottom bar
    void darkBar() {
        bar.setBackground(new Ui.CardBg(0xFF101828, 24, 3, false) { @Override public void draw(android.graphics.Canvas c) { android.graphics.RectF f = new android.graphics.RectF(getBounds()); if (!Th.dark) { s1.setColor(0xFF101828); s1.setShadowLayer(Ui.dp(14), 0, Ui.dp(12), 0x40101828); c.drawRoundRect(f, r, r, s1); } c.drawRoundRect(f, r, r, p); } });
        bar.setPadding(Ui.dp(18), 0, Ui.dp(8), 0);
    }
    void updateBar() {
        bar.removeAllViews();
        if (sel.isEmpty() && clip.isEmpty()) { bar.setVisibility(View.GONE); return; }
        bar.setVisibility(View.VISIBLE); darkBar();
        LinearLayout tt = Ui.col(m);
        if (sel.isEmpty()) {
            // paste mode
            tt.addView(Ui.ell(Ui.t(m, L.f(clipMove ? "%d to move" : "%d to copy", clip.size()), 14, 650, 0xFFFFFFFF)));
            TextView s = Ui.ell(Ui.t(m, L.t("Open a folder, then paste"), 11.5f, 400, 0xFF9AA6B8)); LinearLayout.LayoutParams sp = Ui.lp(Ui.W, Ui.W); sp.topMargin = Ui.dp(3); tt.addView(s, sp);
            bar.addView(tt, Ui.lpw(1));
            act("x", L.t("Cancel"), v -> { clip.clear(); updateBar(); });
            LinearLayout pb = Ui.btn(m, "clipboard-paste", L.t("Paste here"), 0, 44, 13.5f, v -> paste());
            ((Ui.PrimaryBg) pb.getBackground()).shadow = false; pb.setPadding(Ui.dp(16), 0, Ui.dp(16), 0);
            LinearLayout.LayoutParams cp = Ui.lp(Ui.W, Ui.dp(44)); cp.leftMargin = Ui.dp(4); bar.addView(pb, cp);
            return;
        }
        long size = 0; for (File f : sel) size += f.isDirectory() ? Math.max(0, size(f)) : f.length();
        tt.addView(Ui.ell(Ui.t(m, Fmt.bnDigits(String.valueOf(sel.size())) + " " + L.t("selected"), 14, 650, 0xFFFFFFFF)));
        TextView s = Ui.ell(Ui.t(m, Engine.human(size) + (hasDir() && !folderSizes() ? "+" : ""), 11.5f, 400, 0xFF9AA6B8)); LinearLayout.LayoutParams sp = Ui.lp(Ui.W, Ui.W); sp.topMargin = Ui.dp(3); tt.addView(s, sp);
        bar.addView(tt, Ui.lpw(1));
        act("copy", L.t("Copy"), v -> toClip(false));
        act("scissors", L.t("Cut"), v -> toClip(true));
        act("trash-2", L.t("Delete"), v -> deleteSel());
        act("ellipsis-vertical", L.t("More"), v -> selMenu());
    }
    boolean hasDir() { for (File f : sel) if (f.isDirectory()) return true; return false; }
    void act(String icon, String label, View.OnClickListener l) {
        LinearLayout a = Ui.col(m); a.setGravity(Gravity.CENTER_HORIZONTAL);
        a.addView(Ui.icon(m, icon, 20, 1.7f, 0xFFC9D2E0));
        TextView t = Ui.ell(Ui.t(m, label, 10.5f, 400, 0xFFC9D2E0)); LinearLayout.LayoutParams p = Ui.lp(Ui.W, Ui.W); p.topMargin = Ui.dp(4); a.addView(t, p);
        Ui.click(a, 14, l); bar.addView(a, Ui.lp(Ui.dp(54), Ui.W));
    }

    void tap(File f) {
        if (!sel.isEmpty()) { toggle(f); return; }
        if (f.isDirectory()) { dir = f; load(); list.setSelection(0); return; }
        m.openFile(f);
    }
    void toggle(File f) { if (!sel.remove(f)) sel.add(f); adapter.notifyDataSetChanged(); updateBar(); }

    // ------------------------------------------------------------ operations
    void toClip(boolean move) {
        clip.clear(); clip.addAll(sel); clipMove = move; sel.clear();
        Ui.toast(m, L.f(move ? "%d ready to move" : "%d ready to copy", clip.size()));
        load();
    }
    void paste() {
        final List<File> src = new ArrayList<>(clip); final boolean move = clipMove; final File to = dir;
        for (File f : src) if (f.isDirectory() && FileOps.inside(to, f)) { m.message(L.t("Failed"), L.t("A folder can't go inside itself."), L.t("OK"), null); return; }
        int conflicts = 0; for (File f : src) if (new File(to, f.getName()).exists() && !new File(to, f.getName()).equals(f)) conflicts++;
        Runnable go = () -> runTransfer(src, to, move, Store.prefs(m).getInt("pasteConflict", Engine.KEEP_BOTH));
        if (conflicts == 0) { go.run(); return; }
        final Runnable[] c = new Runnable[1];
        LinearLayout b = Ui.col(m);
        b.addView(m.sheetHead(L.t("Some names already exist"), L.f("%d items with the same name in this folder", conflicts), c));
        b.addView(m.label(L.t("If a file exists")));
        Ui.Flow chips = new Ui.Flow(m, 8, 8);
        String[] owl = {L.t("Overwrite"), L.t("Skip"), L.t("Keep both")};
        for (int i = 0; i < 3; i++) { final int k = i; TextView ch = Ui.chip(m, owl[i], i == Engine.KEEP_BOTH, 34, 14, 13); ch.setOnClickListener(v -> { c[0].run(); Store.prefs(m).edit().putInt("pasteConflict", k).apply(); runTransfer(src, to, move, k); }); chips.addView(ch); }
        b.addView(chips, Ui.lpm(0, 0, 0, 10));
        c[0] = m.sheet(b, false);
    }
    void runTransfer(final List<File> src, final File to, final boolean move, final int conflict) {
        Job j = new Job(move ? Job.MOVE : Job.COPY, src.size() == 1 ? src.get(0).getName() : L.f("%d items", src.size()), Store.pretty(m, to.getAbsolutePath()));
        j.outDir = to;
        j.body = job -> FileOps.transfer(src, to, move, conflict, job.prog);
        j.after = () -> m.ui.post(() -> { if (m.tab == 1 && m.stack.isEmpty()) load(); Tools.scan(m, to); });
        clip.clear(); sizes.clear();
        JobService.start(m, j);
        ProgressView.show(m, j);
    }
    void deleteSel() {
        final List<File> fs = new ArrayList<>(sel);
        int folders = 0; for (File f : fs) if (f.isDirectory()) folders++;
        String body = (fs.size() == 1 ? fs.get(0).getName() : L.f("%d items", fs.size())) + (folders > 0 ? " · " + L.f("%d folders with everything inside", folders) : "") + "\n" + L.t("Deleted files can't be brought back.");
        m.confirm(L.t("Delete for good?"), body, L.t("Delete"), true, () -> {
            Job j = new Job(Job.DELETE, fs.size() == 1 ? fs.get(0).getName() : L.f("%d items", fs.size()), Store.pretty(m, dir.getAbsolutePath()));
            j.body = job -> FileOps.delete(fs, job.prog);
            j.after = () -> m.ui.post(() -> { sizes.clear(); if (m.tab == 1 && m.stack.isEmpty()) load(); });
            sel.clear(); load();
            JobService.start(m, j);
        });
    }
    void rename(final File f) {
        m.prompt(L.t("Rename"), Store.pretty(m, f.getParent()), "pencil", f.getName(), L.t("Rename"), name -> {
            if (name.contains("/")) { Ui.toast(m, L.t("Names can't contain /")); return; }
            File t = new File(f.getParentFile(), name);
            if (t.exists()) { Ui.toast(m, L.t("A file or folder with this name already exists")); return; }
            if (!f.renameTo(t)) { m.message(L.t("Failed"), L.t("Couldn't rename it here."), L.t("OK"), null); return; }
            sel.clear(); load();
        });
    }
    void newFolder() {
        m.prompt(L.t("New folder"), Store.pretty(m, dir.getAbsolutePath()), "folder-plus", "", L.t("Create"), name -> {
            File t = new File(dir, name);
            if (name.contains("/") || t.exists()) { Ui.toast(m, L.t("A file or folder with this name already exists")); return; }
            if (!t.mkdirs()) { m.message(L.t("Failed"), L.t("Couldn't create a folder here."), L.t("OK"), null); return; }
            load();
        });
    }

    /** Menu for the folder you are in (ellipsis in the header). */
    void folderMenu() {
        final Runnable[] c = new Runnable[1];
        LinearLayout b = Ui.col(m);
        b.addView(m.sheetHead(dir.equals(Store.root()) ? L.t("Internal storage") : dir.getName(), Store.pretty(m, dir.getAbsolutePath()), c));
        b.addView(m.label(L.t("Sort by")));
        Ui.Flow f = new Ui.Flow(m, 8, 8);
        String[] k = {"Name", "Size", "Type", "Date"};
        for (int i = 0; i < 4; i++) {
            final int s = i; TextView ch = Ui.chip(m, L.t(k[i]) + (sort() == i ? (desc() ? " ▴" : " ▾") : ""), sort() == i, 34, 14, 13);
            ch.setOnClickListener(v -> { if (sort() == s) p().edit().putBoolean("fmDesc", !desc()).apply(); else p().edit().putInt("fmSort", s).putBoolean("fmDesc", false).apply(); c[0].run(); load(); });
            f.addView(ch);
        }
        b.addView(f);
        final Ui.Toggle hid = new Ui.Toggle(m, showHidden()); hid.onChange = () -> { p().edit().putBoolean("showHidden", hid.on).apply(); load(); };
        b.addView(CreateSheet.optRow(m, L.t("Show hidden files"), L.t("Names that start with a dot"), hid), Ui.lpm(0, 8, 0, 0));
        final Ui.Toggle fs = new Ui.Toggle(m, folderSizes()); fs.onChange = () -> { p().edit().putBoolean("folderSizes", fs.on).apply(); load(); };
        b.addView(CreateSheet.optRow(m, L.t("Folder sizes"), L.t("Counted in the background"), fs));
        LinearLayout card = Ui.col(m); card.setBackground(Ui.round(Th.bg, 18));
        Main.menuRow(m, card, "folder-plus", L.t("New folder"), "amber", null, () -> { c[0].run(); newFolder(); });
        Main.menuRow(m, card, "list-checks", L.t("Select all"), "teal", null, () -> { c[0].run(); sel.clear(); sel.addAll(shown); load(); });
        final boolean fav = isFav(dir);
        Main.menuRow(m, card, fav ? "star-off" : "star", fav ? L.t("Remove from favourites") : L.t("Add to favourites"), "gold", null, () -> { c[0].run(); toggleFav(dir); load(); });
        Main.menuRow(m, card, "badge-info", L.t("Properties"), "slate", null, () -> { c[0].run(); properties(dir); });
        b.addView(card, Ui.lpm(0, 10, 0, 0));
        c[0] = m.sheet(b, true);
    }

    /** Menu for the selection (More in the bar). */
    void selMenu() {
        final Runnable[] c = new Runnable[1];
        final List<File> fs = new ArrayList<>(sel);
        final List<File> arcs = new ArrayList<>(); for (File f : fs) if (f.isFile() && Engine.isArchiveName(f.getName())) arcs.add(f);
        final File one = fs.size() == 1 ? fs.get(0) : null;
        LinearLayout b = Ui.col(m);
        b.addView(m.sheetHead(one != null ? one.getName() : L.f("%d selected", fs.size()), Store.pretty(m, dir.getAbsolutePath()), c));
        LinearLayout card = Ui.col(m); card.setBackground(Ui.round(Th.bg, 18));
        Main.menuRow(m, card, "archive", L.t("Compress"), "green", L.t("7z, ZIP, TAR, ZST and more"), () -> { c[0].run(); m.clearPicked(); for (File f : fs) m.addFile(f); sel.clear(); load(); CreateSheet.show(m, null); });
        if (fs.size() > 1) Main.menuRow(m, card, "layers", L.t("Compress each separately"), "green", L.t("One archive per item"), () -> { c[0].run(); m.clearPicked(); for (File f : fs) m.addFile(f); sel.clear(); load(); CreateSheet.State s = new CreateSheet.State(); s.each = true; CreateSheet.preset = s; CreateSheet.show(m, null); });
        if (arcs.size() == 1) Main.menuRow(m, card, "arrow-down-to-line", L.t("Extract"), "blue", null, () -> { c[0].run(); sel.clear(); load(); Tools.extractWhole(m, null, arcs.get(0)); });
        if (arcs.size() > 1) Main.menuRow(m, card, "arrow-down-to-line", L.f("Extract %d archives", arcs.size()), "blue", L.t("One after another"), () -> { c[0].run(); sel.clear(); load(); Tools.batchSheet(m, arcs); });
        if (one != null) Main.menuRow(m, card, "pencil", L.t("Rename"), "teal", null, () -> { c[0].run(); rename(one); });
        List<File> files = new ArrayList<>(); for (File f : fs) if (f.isFile()) files.add(f);
        if (!files.isEmpty()) Main.menuRow(m, card, "share-2", L.t("Share"), "green", null, () -> { c[0].run(); FileShare.send(m, files); });
        if (one != null && one.isFile()) Main.menuRow(m, card, "external-link", L.t("Open with another app"), "blue", null, () -> { c[0].run(); m.openWith(one, false); });
        if (one != null && one.isFile()) Main.menuRow(m, card, "hash", L.t("Checksums"), "slate", "CRC32 · MD5 · SHA-1 · SHA-256", () -> { c[0].run(); Tools.checksums(m, one.getName(), one.length(), () -> new java.io.FileInputStream(one)); });
        if (arcs.size() == 1) Main.menuRow(m, card, "shield-check", L.t("Test archive"), "orange", null, () -> { c[0].run(); Tools.test(m, null, arcs.get(0), null); });
        if (arcs.size() == 1) Main.menuRow(m, card, "bandage", L.t("Repair archive"), "rust", L.t("Save every readable file"), () -> { c[0].run(); Tools.repair(m, arcs.get(0)); });
        if (one != null && one.isDirectory()) { final boolean fav = isFav(one); Main.menuRow(m, card, fav ? "star-off" : "star", fav ? L.t("Remove from favourites") : L.t("Add to favourites"), "gold", null, () -> { c[0].run(); toggleFav(one); sel.clear(); load(); }); }
        Main.menuRow(m, card, "badge-info", L.t("Properties"), "slate", null, () -> { c[0].run(); if (one != null) properties(one); else propertiesMany(fs); });
        Main.menuRow(m, card, "list-checks", L.t("Select all"), "teal", null, () -> { c[0].run(); sel.addAll(shown); load(); });
        b.addView(card, Ui.lpm(0, 14, 0, 0));
        c[0] = m.sheet(b, true);
    }

    void properties(final File f) {
        final Runnable[] c = new Runnable[1];
        LinearLayout b = Ui.col(m);
        String[] k = Fmt.kind(f.getName(), f.isDirectory(), false);
        b.addView(m.sheetHead(f.equals(Store.root()) ? L.t("Internal storage") : f.getName(), k[2], c));
        final LinearLayout card = Ui.col(m); card.setBackground(Ui.round(Th.bg, 18)); card.setPadding(Ui.dp(14), Ui.dp(4), Ui.dp(14), Ui.dp(4));
        Tools.kvRow(m, card, L.t("Where"), Store.pretty(m, f.getParent() == null ? "/" : f.getParent()));
        final TextView size = Ui.t(m, f.isDirectory() ? "…" : Engine.human(f.length()) + " (" + String.format(Locale.US, "%,d", f.length()) + " B)", 13.5f, 600, Th.tx);
        kvView(card, L.t("Size"), size);
        final TextView cnt = Ui.t(m, "…", 13.5f, 600, Th.tx);
        if (f.isDirectory()) kvView(card, L.t("Contains"), cnt);
        Tools.kvRow(m, card, L.t("Modified"), new java.text.SimpleDateFormat("d MMM yyyy, HH:mm", Locale.US).format(new Date(f.lastModified())));
        Tools.kvRow(m, card, L.t("Access"), (f.canRead() ? L.t("Read") : "—") + (f.canWrite() ? " · " + L.t("Write") : ""));
        Tools.kvRow(m, card, L.t("Hidden"), L.t(f.getName().startsWith(".") ? "Yes" : "No"));
        b.addView(card, Ui.lpm(0, 14, 0, 0));
        LinearLayout path = Ui.row(m); path.setBackground(Ui.round(Th.bg, 14)); path.setPadding(Ui.dp(12), Ui.dp(10), Ui.dp(12), Ui.dp(10));
        TextView pt = Ui.t(m, f.getAbsolutePath(), 12, 500, Th.tx2); path.addView(pt, Ui.lpw(1)); path.addView(Ui.icon(m, "copy", 16, 1.8f, Th.tx3));
        Ui.click(path, 14, v -> copyText(f.getAbsolutePath()));
        b.addView(path, Ui.lpm(0, 10, 0, 0));
        if (f.isFile()) b.addView(Ui.btn(m, "hash", L.t("Checksums"), 1, 46, 14, v -> { c[0].run(); Tools.checksums(m, f.getName(), f.length(), () -> new java.io.FileInputStream(f)); }), Ui.lpm(0, 12, 0, 0));
        c[0] = m.sheet(b, false);
        if (f.isDirectory()) new Thread(() -> {
            FileOps.Stat s = FileOps.stat(f, null); sizes.put(f, s);
            m.ui.post(() -> { Ui.setText(size, Engine.human(s.bytes), 600); Ui.setText(cnt, L.f("%d files, %d folders", s.files, s.folders), 600); });
        }, "props").start();
    }
    void propertiesMany(final List<File> fs) {
        final Runnable[] c = new Runnable[1];
        LinearLayout b = Ui.col(m);
        b.addView(m.sheetHead(L.f("%d selected", fs.size()), Store.pretty(m, dir.getAbsolutePath()), c));
        LinearLayout card = Ui.col(m); card.setBackground(Ui.round(Th.bg, 18)); card.setPadding(Ui.dp(14), Ui.dp(4), Ui.dp(14), Ui.dp(4));
        final TextView size = Ui.t(m, "…", 13.5f, 600, Th.tx), cnt = Ui.t(m, "…", 13.5f, 600, Th.tx);
        kvView(card, L.t("Size"), size); kvView(card, L.t("Contains"), cnt);
        b.addView(card, Ui.lpm(0, 14, 0, 0));
        c[0] = m.sheet(b, false);
        new Thread(() -> {
            long by = 0; int fi = 0, fo = 0;
            for (File f : fs) { FileOps.Stat s = FileOps.stat(f, null); by += s.bytes; fi += s.files; fo += s.folders + (f.isDirectory() ? 1 : 0); }
            final long B = by; final int F = fi, O = fo;
            m.ui.post(() -> { Ui.setText(size, Engine.human(B), 600); Ui.setText(cnt, L.f("%d files, %d folders", F, O), 600); });
        }, "props").start();
    }
    void kvView(LinearLayout card, String k, TextView v) {
        LinearLayout r = Ui.row(m); r.setPadding(0, Ui.dp(10), 0, Ui.dp(10));
        r.addView(Ui.t(m, k, 13, 500, Th.tx2), Ui.lpw(1)); v.setGravity(Gravity.END); r.addView(v);
        if (card.getChildCount() > 0) card.addView(HomeTab.divider(m));
        card.addView(r);
    }

    void measure(final File f) {
        if (sizing.contains(f) || sizes.containsKey(f)) return;
        sizing.add(f);
        new Thread(() -> {
            FileOps.Stat s = FileOps.stat(f, null); sizes.put(f, s);
            m.ui.post(() -> { sizing.remove(f); if (adapter != null) adapter.notifyDataSetChanged(); });
        }, "size").start();
    }

    View noAccess() {
        LinearLayout b = Ui.col(m);
        TextView t = Ui.t(m, L.t("Browse"), 26, 650, Th.tx); Ui.ls(t, -0.6f, 26); b.addView(t, Ui.lpm(4, 6, 4, 14));
        LinearLayout c = Ui.cardCol(m, 24); c.setPadding(Ui.dp(18), Ui.dp(18), Ui.dp(18), Ui.dp(18));
        c.addView(Ui.tile(m, "hard-drive", 48, 16, Th.accs, Th.acc, 24, 1.7f));
        c.addView(Ui.t(m, L.t("Allow all files access"), 17, 650, Th.tx), Ui.lpm(0, 14, 0, 0));
        TextView e = Ui.t(m, L.t("Sinduk needs All files access to open archives in any folder and save extracted files next to them. Nothing leaves your phone."), 13.5f, 400, Th.tx2);
        e.setLineSpacing(Ui.dp(3), 1); c.addView(e, Ui.lpm(0, 8, 0, 0));
        c.addView(Ui.btn(m, "shield-check", L.t("Allow"), 0, 48, 14.5f, v -> m.requestAllFiles()), Ui.lpm(0, 18, 0, 0));
        c.addView(Ui.btn(m, "folder-open", L.t("Pick files instead"), 1, 48, 14.5f, v -> m.pickFiles()), Ui.lpm(0, 10, 0, 0));
        b.addView(c);
        return m.page(b, true);
    }

    final class Adapter extends BaseAdapter {
        public int getCount() { return Math.max(1, shown.size()); }
        public Object getItem(int p) { return null; }
        public long getItemId(int p) { return p; }
        public View getView(int pos, View cv, ViewGroup parent) {
            if (shown.isEmpty()) {
                TextView t = Ui.t(m, L.t("Empty folder"), 13, 500, Th.tx2); t.setGravity(Gravity.CENTER); t.setPadding(0, Ui.dp(28), 0, Ui.dp(28)); t.setBackground(Ui.card(24)); return t;
            }
            Row r = cv != null && cv.getTag() instanceof Row ? (Row) cv.getTag() : new Row();
            r.bind(shown.get(pos), pos, shown.size());
            return r.root;
        }
    }
    final class Row {
        final LinearLayout root = Ui.col(m); final Ui.Check ck = new Ui.Check(m); final FrameLayout tile = Ui.frame(m); final Ui.IconView ic = Ui.icon(m, "file", 20, 1.7f, 0);
        final TextView name = Ui.ell(Ui.t(m, "", 14, 560, Th.tx)), sub = Ui.ell(Ui.t(m, "", 12, 400, Th.tx2)), size = Ui.t(m, "", 13, 600, Th.tx);
        final View line = new View(m); File f;
        Row() {
            root.setTag(this);
            line.setBackgroundColor(Th.ln); root.addView(line, new LinearLayout.LayoutParams(Ui.M, Math.max(1, Ui.dp(1))));
            LinearLayout in = Ui.row(m); in.setPadding(Ui.dp(14), Ui.dp(11), Ui.dp(14), Ui.dp(11));
            FrameLayout cb = Ui.frame(m); cb.addView(ck, new FrameLayout.LayoutParams(Ui.W, Ui.W, Gravity.CENTER)); in.addView(cb, Ui.lp(Ui.dp(22), Ui.dp(40)));
            cb.setOnClickListener(v -> toggle(f));
            tile.addView(ic, new FrameLayout.LayoutParams(Ui.W, Ui.W, Gravity.CENTER));
            LinearLayout.LayoutParams tp = Ui.lp(Ui.dp(40), Ui.dp(40)); tp.leftMargin = Ui.dp(13); in.addView(tile, tp);
            LinearLayout tt = Ui.col(m); tt.setPadding(Ui.dp(13), 0, Ui.dp(8), 0); tt.addView(name);
            LinearLayout.LayoutParams sp = Ui.lp(Ui.W, Ui.W); sp.topMargin = Ui.dp(4); tt.addView(sub, sp);
            in.addView(tt, Ui.lpw(1)); in.addView(size);
            root.addView(in);
            root.setOnClickListener(v -> tap(f)); root.setOnLongClickListener(v -> { toggle(f); return true; });
            Ui.ripple(root, 0);
        }
        void bind(File f, int pos, int count) {
            this.f = f;
            boolean s = sel.contains(f), cut = clipMove && clip.contains(f);
            int corners = (pos == 0 ? 1 : 0) | (pos == count - 1 ? 2 : 0);
            root.setBackground(new Ui.CardBg(s ? Th.sel : Th.card, 24, corners, false) { @Override public void draw(android.graphics.Canvas c) { c.drawPath(shape(new android.graphics.RectF(getBounds())), p); } });
            root.setAlpha(cut ? 0.5f : 1f);
            line.setVisibility(pos == 0 ? View.GONE : View.VISIBLE);
            ck.set(s);
            boolean d = f.isDirectory();
            String[] k = Fmt.kind(f.getName(), d, false); int[] t = Th.tone(k[1]);
            if (d && isFav(f)) { k = new String[]{"folder", "gold", k[2]}; t = Th.tone("gold"); }
            tile.setBackground(Ui.round(t[0], 14)); ic.set(k[0], t[1]);
            Ui.setText(name, f.getName(), 560);
            if (d) {
                String[] c = f.list(); int n = c == null ? 0 : c.length;
                Ui.setText(sub, L.t("Folder") + " · " + Fmt.bnDigits(String.valueOf(n)) + " " + L.t(n == 1 ? "item" : "items"), 400);
                if (folderSizes()) { FileOps.Stat st = sizes.get(f); if (st != null) size.setText(Engine.human(st.bytes)); else { size.setText("…"); measure(f); } }
                else size.setText("");
            }
            else { Ui.setText(sub, k[2] + " · " + Fmt.date(f.lastModified()), 400); size.setText(Engine.human(f.length())); }
        }
    }
}
