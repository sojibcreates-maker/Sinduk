package com.sojib.sinduk;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Typeface;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.widget.*;

import java.io.*;
import java.util.*;

/** Create tab: what will be packed, then the New archive sheet. */
final class CreateTab {
    private CreateTab() {}
    static View build(final Main m) {
        LinearLayout b = Ui.col(m);
        TextView t = Ui.t(m, L.t("Create"), 26, 650, Th.tx); Ui.ls(t, -0.6f, 26); b.addView(t, Ui.lpm(4, 6, 4, 0));
        TextView s = Ui.t(m, "7z · ZIP · TAR · GZ · XZ · BZ2 · ZST · LZ4", 13, 400, Th.tx2); b.addView(s, Ui.lpm(4, 5, 4, 14));
        LinearLayout acts = Ui.row(m);
        LinearLayout add = Ui.btn(m, "file-plus-2", L.t("Add files"), 1, 46, 14, v -> m.pickFiles());
        acts.addView(add, new LinearLayout.LayoutParams(0, Ui.dp(46), 1));
        LinearLayout br = Ui.btn(m, "hard-drive", L.t("Browse storage"), 1, 46, 14, v -> m.showTab(1));
        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(0, Ui.dp(46), 1); bp.leftMargin = Ui.dp(10); acts.addView(br, bp);
        b.addView(acts);
        b.addView(HomeTab.section(m, L.t("To pack") + (m.pickedTop() > 0 ? " · " + Fmt.bnDigits(String.valueOf(m.pickedTop())) : ""), m.pickedTop() > 0 ? L.t("Clear") : null, v -> { m.clearPicked(); m.refreshTab(); }));
        LinearLayout card = Ui.cardCol(m, 24); card.setPadding(0, Ui.dp(2), 0, Ui.dp(2));
        if (m.pickedTop() == 0) {
            LinearLayout e = Ui.col(m); e.setGravity(Gravity.CENTER_HORIZONTAL); e.setPadding(Ui.dp(20), Ui.dp(26), Ui.dp(20), Ui.dp(26));
            int[] tn = Th.tone("green"); e.addView(Ui.tile(m, "archive", 52, 18, tn[0], tn[1], 26, 1.7f));
            e.addView(Ui.t(m, L.t("Nothing selected yet"), 15, 600, Th.tx), Ui.lpm(0, 12, 0, 0));
            TextView es = Ui.t(m, L.t("Pick files or folders to pack into an archive"), 12.5f, 400, Th.tx2); es.setGravity(Gravity.CENTER); e.addView(es, Ui.lpm(0, 5, 0, 0));
            card.addView(e);
        } else {
            int i = 0;
            for (File f : m.pickedFiles) { if (i++ > 0) card.addView(HomeTab.divider(m)); card.addView(itemRow(m, f.getName(), f.isDirectory(), f.isDirectory() ? -1 : f.length())); if (i >= 30) break; }
            for (int k = 0; k < m.pickedUris.size() && i < 30; k++) { if (i++ > 0) card.addView(HomeTab.divider(m)); Engine.Item it = itemFor(m, k); card.addView(itemRow(m, it.path, false, it.size)); }
        }
        b.addView(card);
        if (m.pickedTop() > 0) b.addView(Ui.btn(m, "archive", L.t("Continue"), 0, 50, 15, v -> CreateSheet.show(m, null)), Ui.lpm(0, 16, 0, 0));
        return m.page(b, true);
    }
    static Engine.Item itemFor(Main m, int uriIndex) {
        int seen = 0;
        for (Engine.Item it : m.picked) if (it.file == null) { if (seen == uriIndex) return it; seen++; }
        return m.picked.get(0);
    }
    static View itemRow(Main m, String name, boolean dir, long size) {
        LinearLayout r = Ui.row(m); r.setPadding(Ui.dp(14), Ui.dp(11), Ui.dp(14), Ui.dp(11));
        String[] k = Fmt.kind(name, dir, false); int[] t = Th.tone(k[1]);
        r.addView(Ui.tile(m, k[0], 40, 14, t[0], t[1], 20, 1.7f));
        LinearLayout tt = Ui.col(m); tt.setPadding(Ui.dp(13), 0, Ui.dp(8), 0);
        tt.addView(Ui.ell(Ui.t(m, name, 14, 560, Th.tx)));
        TextView s = Ui.t(m, k[2], 12, 400, Th.tx2); LinearLayout.LayoutParams sp = Ui.lp(Ui.W, Ui.W); sp.topMargin = Ui.dp(4); tt.addView(s, sp);
        r.addView(tt, Ui.lpw(1));
        if (size >= 0) r.addView(Ui.t(m, Engine.human(size), 13, 600, Th.tx));
        return r;
    }
}

/** Tools tab. */
final class ToolsTab {
    private ToolsTab() {}
    static View build(final Main m) {
        LinearLayout b = Ui.col(m);
        TextView t = Ui.t(m, L.t("Tools"), 26, 650, Th.tx); Ui.ls(t, -0.6f, 26); b.addView(t, Ui.lpm(4, 6, 4, 0));
        TextView s = Ui.t(m, L.t("RAR, ZIP, 7z, TAR, ISO and 30+ formats"), 13, 400, Th.tx2); b.addView(s, Ui.lpm(4, 5, 4, 14));
        LinearLayout c = Ui.cardCol(m, 24); c.setPadding(0, Ui.dp(2), 0, Ui.dp(2));
        row(m, c, "arrow-down-to-line", "blue", L.t("Extract archive"), L.t("Everything into a folder"), () -> m.pickArchive(u -> Tools.extractWhole(m, u, null)));
        row(m, c, "layers", "blue", L.t("Extract several archives"), L.t("A queue that runs in the background"), () -> m.pickAny(us -> {
            List<File> fs = new ArrayList<>(); for (android.net.Uri u : us) { File f = Store.fileFor(m, u); if (f != null && f.canRead()) fs.add(f); }
            if (fs.isEmpty()) { m.message(L.t("All files access"), L.t("Extracting several archives needs All files access."), L.t("Allow"), m::requestAllFiles); return; }
            Tools.batchSheet(m, fs);
        }));
        row(m, c, "shield-check", "orange", L.t("Test archive"), L.t("CRC check without writing files"), () -> m.pickArchive(u -> Tools.test(m, u, null, null)));
        row(m, c, "bandage", "rust", L.t("Repair archive"), L.t("Save every readable file of a damaged archive"), () -> m.pickArchive(u -> Tools.repair(m, u, Store.fileFor(m, u))));
        row(m, c, "refresh-cw", "violet", L.t("Convert archive"), "RAR, ZIP, 7z, ISO… → 7z, ZIP, TAR, ZST", () -> m.pickArchive(u -> Tools.convert(m, u, null)));
        row(m, c, "badge-info", "teal", L.t("Archive info"), L.t("Format, sizes, ratio, encryption"), () -> m.pickArchive(u -> Tools.open(m, u, null, null, (a, src) -> Tools.info(m, a))));
        row(m, c, "hash", "slate", L.t("Checksums"), "CRC32 · MD5 · SHA-1 · SHA-256", () -> m.pickArchive(u -> Tools.checksums(m, Store.name(m, u), Math.max(0, Store.size(m, u)), () -> m.getContentResolver().openInputStream(u))));
        row(m, c, "archive", "green", L.t("Compress"), L.t("AES-256 passwords for 7z and ZIP"), () -> { m.showTab(2); m.pickFiles(); });
        row(m, c, "scan-search", "blue", L.t("Find archives"), L.t("Every archive on this phone"), () -> SearchView.show(m, null, SearchView.T_ARCHIVES));
        b.addView(c);
        TextView note = Ui.t(m, L.t("RAR can be opened and extracted, not created: RAR is a closed format that only WinRAR may write."), 12, 400, Th.tx2);
        note.setLineSpacing(Ui.dp(2), 1); b.addView(note, Ui.lpm(6, 14, 6, 0));
        return m.page(b, true);
    }
    static void row(Main m, LinearLayout c, String icon, String tone, String title, String sub, Runnable r) {
        LinearLayout row = Ui.row(m); row.setPadding(Ui.dp(14), Ui.dp(13), Ui.dp(14), Ui.dp(13));
        int[] t = Th.tone(tone); row.addView(Ui.tile(m, icon, 42, 14, t[0], t[1], 21, 1.7f));
        LinearLayout tt = Ui.col(m); tt.setPadding(Ui.dp(13), 0, Ui.dp(8), 0);
        tt.addView(Ui.t(m, title, 14.5f, 600, Th.tx));
        TextView s = Ui.t(m, sub, 12, 400, Th.tx2); LinearLayout.LayoutParams sp = Ui.lp(Ui.W, Ui.W); sp.topMargin = Ui.dp(4); tt.addView(s, sp);
        row.addView(tt, Ui.lpw(1));
        row.addView(Ui.icon(m, "chevron-right", 18, 1.8f, Th.tx3));
        if (c.getChildCount() > 0) c.addView(HomeTab.divider(m));
        c.addView(row); Ui.click(row, 0, v -> r.run());
    }
}

/** All recent archives. */
final class RecentsView implements Main.Screen {
    final Main m; RecentsView(Main m) { this.m = m; }
    static void show(Main m) { RecentsView r = new RecentsView(m); m.push(r.build(), r); }
    public View build() {
        LinearLayout b = Ui.col(m);
        TextView clear = Ui.t(m, L.t("Clear"), 13, 650, Th.acc);
        Ui.click(clear, 8, v -> { Store.saveRecents(m, new ArrayList<>()); m.replaceTop(build(), this); });
        LinearLayout top = m.topBar(L.t("Recent archives"), null);
        top.addView(clear);
        b.addView(top);
        List<Store.Recent> l = Store.recents(m);
        LinearLayout c = Ui.cardCol(m, 24); c.setPadding(0, Ui.dp(2), 0, Ui.dp(2));
        for (int i = 0; i < l.size(); i++) { if (i > 0) c.addView(HomeTab.divider(m)); c.addView(HomeTab.recentRow(m, l.get(i))); }
        if (l.isEmpty()) { TextView e = Ui.t(m, L.t("No recent archives yet"), 13, 500, Th.tx2); e.setGravity(Gravity.CENTER); e.setPadding(0, Ui.dp(28), 0, Ui.dp(28)); c.addView(e); }
        b.addView(c, Ui.lpm(0, 14, 0, 0));
        return m.page(b, false);
    }
}

/** Storage search with filters: name, type, size, this folder or all storage. */
final class SearchView implements Main.Screen {
    static final int T_ALL = 0, T_ARCHIVES = 1, T_IMAGES = 2, T_VIDEO = 3, T_AUDIO = 4, T_DOCS = 5, T_APPS = 6;
    static final String[] TYPES = {"All", "Archives", "Images", "Videos", "Audio", "Documents", "Apps"};
    static final long[] SIZES = {0, 1L << 20, 100L << 20, 1L << 30};
    static final String[] SIZE_LABEL = {"Any size", "> 1 MB", "> 100 MB", "> 1 GB"};
    final Main m; final File folder; int type, size; boolean here; String q = "";
    LinearLayout results; TextView status; LinearLayout filters; volatile int gen;
    SearchView(Main m, File folder, int type) { this.m = m; this.folder = folder; this.type = type; here = folder != null && !folder.equals(Store.root()); }
    static void show(Main m, File folder, int type) { SearchView v = new SearchView(m, folder, type); m.push(v.build(), v); }
    public View build() {
        LinearLayout b = Ui.col(m);
        b.addView(m.topBar(type == T_ARCHIVES && folder == null ? L.t("Find archives") : L.t("Search"), Store.allFiles(m) ? (here ? Store.pretty(m, folder.getAbsolutePath()) : L.t("All storage")) : L.t("All files access")));
        LinearLayout sf = Ui.row(m); sf.setBackground(Ui.card(16)); sf.setPadding(Ui.dp(14), 0, Ui.dp(14), 0); sf.setMinimumHeight(Ui.dp(46));
        sf.addView(Ui.icon(m, "search", 19, 1.8f, Th.tx3));
        EditText e = Ui.field(m, L.t("File name, or *.pdf"), false); LinearLayout.LayoutParams ep = Ui.lpw(1); ep.leftMargin = Ui.dp(10); sf.addView(e, ep);
        e.setText(q);
        e.addTextChangedListener(new TextWatcher() { public void beforeTextChanged(CharSequence s, int a, int b2, int c) {} public void onTextChanged(CharSequence s, int a, int b2, int c) {} public void afterTextChanged(Editable s) { q = s.toString().trim(); load(); } });
        b.addView(sf, Ui.lpm(0, 14, 0, 0));
        filters = Ui.col(m); b.addView(filters, Ui.lpm(0, 12, 0, 0)); drawFilters();
        status = Ui.t(m, "", 12, 500, Th.tx2); b.addView(status, Ui.lpm(4, 12, 4, 8));
        results = Ui.cardCol(m, 24); results.setPadding(0, Ui.dp(2), 0, Ui.dp(2));
        b.addView(results);
        if (!Store.allFiles(m)) {
            b.addView(Ui.btn(m, "shield-check", L.t("Allow all files access"), 0, 48, 14, v -> m.requestAllFiles()), Ui.lpm(0, 14, 0, 0));
            b.addView(Ui.btn(m, "folder-open", L.t("Pick an archive"), 1, 48, 14, v -> m.pickArchive(u -> m.openArchive(u, null))), Ui.lpm(0, 10, 0, 0));
        }
        load();
        return m.page(b, false);
    }
    void drawFilters() {
        filters.removeAllViews();
        Ui.Flow t = new Ui.Flow(m, 7, 7);
        for (int i = 0; i < TYPES.length; i++) { final int k = i; TextView ch = Ui.chip(m, L.t(TYPES[i]), type == i, 32, 12, 12.5f); if (type == i) ch.setCompoundDrawables(null, null, null, null); ch.setOnClickListener(v -> { type = k; drawFilters(); load(); }); t.addView(ch); }
        filters.addView(t);
        Ui.Flow z = new Ui.Flow(m, 7, 7);
        for (int i = 0; i < SIZES.length; i++) { final int k = i; TextView ch = Ui.chip(m, L.t(SIZE_LABEL[i]), size == i, 32, 12, 12.5f); if (size == i) ch.setCompoundDrawables(null, null, null, null); ch.setOnClickListener(v -> { size = k; drawFilters(); load(); }); z.addView(ch); }
        if (folder != null && !folder.equals(Store.root())) {
            for (int i = 0; i < 2; i++) { final boolean h = i == 0; TextView ch = Ui.chip(m, h ? L.t("This folder") : L.t("All storage"), here == h, 32, 12, 12.5f); if (here == h) ch.setCompoundDrawables(null, null, null, null); ch.setOnClickListener(v -> { here = h; drawFilters(); load(); }); z.addView(ch); }
        }
        filters.addView(z, Ui.lpm(0, 8, 0, 0));
    }
    static boolean typeOk(String n, int type) {
        switch (type) {
            case T_ARCHIVES: return Engine.isArchiveName(n);
            case T_IMAGES: return Fmt.isImage(n);
            case T_VIDEO: return Fmt.isVideo(n);
            case T_AUDIO: return Fmt.isAudio(n);
            case T_DOCS: { String e = Fmt.ext(n); return Fmt.isText(n) || e.equals("pdf") || e.startsWith("doc") || e.startsWith("xls") || e.startsWith("ppt") || e.equals("odt") || e.equals("ods") || e.equals("epub") || e.equals("rtf"); }
            case T_APPS: return Fmt.ext(n).equals("apk") || Fmt.ext(n).equals("apks") || Fmt.ext(n).equals("xapk");
            default: return true;
        }
    }
    void load() {
        final int g = ++gen; final String query = q.toLowerCase(Locale.ROOT); final int ty = type; final long min = SIZES[size];
        final File root = here && folder != null ? folder : Store.root();
        final boolean hidden = Store.prefs(m).getBoolean("showHidden", false);
        results.removeAllViews(); status.setText(L.t("Searching…")); Ui.font(status, 500);
        if (!Store.allFiles(m)) { status.setText(""); return; }
        final String rx = query.contains("*") || query.contains("?") ? query.replace(".", "\\.").replace("*", ".*").replace("?", ".") : null;
        new Thread(() -> {
            final List<File> found = new ArrayList<>(); ArrayDeque<File> dq = new ArrayDeque<>(); dq.add(root); long last = System.currentTimeMillis(); int seen = 0;
            while (!dq.isEmpty() && g == gen && found.size() < 500) {
                File d = dq.poll(); File[] k = d.listFiles(); if (k == null) continue;
                for (File f : k) {
                    String n = f.getName(); if (!hidden && n.startsWith(".")) continue;
                    if (f.isDirectory()) { String p = f.getAbsolutePath(); if (!p.endsWith("/Android/data") && !p.endsWith("/Android/obb")) dq.add(f); if (ty == T_ALL && min == 0 && match(n, query, rx)) found.add(f); continue; }
                    seen++;
                    if (f.length() >= min && typeOk(n, ty) && match(n, query, rx)) found.add(f);
                }
                if (System.currentTimeMillis() - last > 400) { last = System.currentTimeMillis(); final List<File> snap = new ArrayList<>(found); m.ui.post(() -> show(g, snap, false)); }
            }
            m.ui.post(() -> show(g, found, true));
        }, "search").start();
    }
    static boolean match(String n, String q, String rx) { if (q.isEmpty()) return true; String l = n.toLowerCase(Locale.ROOT); return rx != null ? l.matches(rx) : l.contains(q); }
    void show(int g, List<File> l, boolean done) {
        if (g != gen) return;
        Collections.sort(l, (a, b) -> Long.compare(b.lastModified(), a.lastModified()));
        results.removeAllViews();
        Ui.setText(status, done ? L.f("%d found", l.size()) + (l.size() >= 500 ? " · " + L.t("showing the first 500") : "") : L.t("Searching…") + " " + L.f("%d found", l.size()), 500);
        for (int i = 0; i < Math.min(200, l.size()); i++) {
            final File f = l.get(i);
            if (i > 0) results.addView(HomeTab.divider(m));
            LinearLayout r = Ui.row(m); r.setPadding(Ui.dp(14), Ui.dp(11), Ui.dp(14), Ui.dp(11));
            String[] k = Fmt.kind(f.getName(), f.isDirectory(), false); int[] t = Th.tone(k[1]); r.addView(Ui.tile(m, k[0], 40, 14, t[0], t[1], 20, 1.7f));
            LinearLayout tt = Ui.col(m); tt.setPadding(Ui.dp(13), 0, Ui.dp(8), 0);
            tt.addView(Ui.ell(Ui.t(m, f.getName(), 14, 560, Th.tx)));
            TextView s = Ui.ell(Ui.t(m, Store.pretty(m, f.getParent()), 12, 400, Th.tx2)); LinearLayout.LayoutParams sp = Ui.lp(Ui.W, Ui.W); sp.topMargin = Ui.dp(4); tt.addView(s, sp);
            r.addView(tt, Ui.lpw(1)); if (f.isFile()) r.addView(Ui.t(m, Engine.human(f.length()), 13, 600, Th.tx));
            Ui.click(r, 0, v -> m.openFile(f));
            r.setOnLongClickListener(v -> { if (m.browse == null) m.browse = new BrowseTab(m); m.closeAll(); m.browse.dir = f.getParentFile(); m.browse.sel.clear(); m.browse.sel.add(f); m.showTab(1); return true; });
            results.addView(r);
        }
        if (l.isEmpty() && done) { TextView e = Ui.t(m, L.t("Nothing found"), 13, 500, Th.tx2); e.setGravity(Gravity.CENTER); e.setPadding(0, Ui.dp(26), 0, Ui.dp(26)); results.addView(e); }
        results.setVisibility(l.isEmpty() && !done ? View.GONE : View.VISIBLE);
    }
    @Override public void closed() { gen++; }
}

/** Kept for old callers: opens the storage search on archives. */
final class FindView {
    private FindView() {}
    static void show(Main m) { SearchView.show(m, null, SearchView.T_ARCHIVES); }
}

/** Recent jobs (bell icon). */
final class ActivityView implements Main.Screen {
    final Main m; ActivityView(Main m) { this.m = m; }
    static void show(Main m) { ActivityView a = new ActivityView(m); m.push(a.build(), a); }
    public View build() {
        LinearLayout b = Ui.col(m);
        b.addView(m.topBar(L.t("Activity"), L.t("Keeps running in the background")));
        LinearLayout c = Ui.cardCol(m, 24); c.setPadding(0, Ui.dp(2), 0, Ui.dp(2));
        List<Job> l = new ArrayList<>(JobService.history);
        for (int i = 0; i < l.size(); i++) {
            final Job j = l.get(i);
            if (i > 0) c.addView(HomeTab.divider(m));
            LinearLayout r = Ui.row(m); r.setPadding(Ui.dp(14), Ui.dp(12), Ui.dp(14), Ui.dp(12));
            String icon = j.icon(); int[] t = Th.tone(j.tone()); r.addView(Ui.tile(m, icon, 40, 14, t[0], t[1], 20, 1.7f));
            LinearLayout tt = Ui.col(m); tt.setPadding(Ui.dp(13), 0, Ui.dp(8), 0);
            tt.addView(Ui.ell(Ui.t(m, j.title, 14, 560, Th.tx)));
            String st = j.finished() ? L.t(j.state == Job.DONE ? "Done" : j.state == Job.CANCELLED ? "Cancelled" : "Failed") : j.state == Job.QUEUED ? L.t("Waiting in queue") : j.verb() + " · " + Fmt.bnDigits(String.valueOf(Math.round(j.fraction() * 100))) + "%";
            TextView s = Ui.ell(Ui.t(m, st, 12, 400, Th.tx2)); LinearLayout.LayoutParams sp = Ui.lp(Ui.W, Ui.W); sp.topMargin = Ui.dp(4); tt.addView(s, sp);
            r.addView(tt, Ui.lpw(1));
            Ui.click(r, 0, v -> ProgressView.show(m, j));
            c.addView(r);
        }
        if (l.isEmpty()) { TextView e = Ui.t(m, L.t("Nothing yet. Extract or compress something."), 13, 500, Th.tx2); e.setGravity(Gravity.CENTER); e.setPadding(Ui.dp(14), Ui.dp(28), Ui.dp(14), Ui.dp(28)); c.addView(e); }
        b.addView(c, Ui.lpm(0, 14, 0, 0));
        final ScrollView page = m.page(b, false);
        if (!JobService.history.isEmpty()) page.postDelayed(new Runnable() { public void run() { if (m.stack.isEmpty() || m.stack.get(m.stack.size() - 1).getTag() != ActivityView.this) return; boolean busy = false; for (Job j : JobService.history) if (!j.finished()) busy = true; if (busy) { m.replaceTop(build(), ActivityView.this); } } }, 1500);
        return page;
    }
}

/** Text / image preview of one extracted file (kept for callers; the viewers live in Viewers). */
final class PreviewView {
    private PreviewView() {}
    static void show(Main m, File f) { Viewers.show(m, f); }
}
