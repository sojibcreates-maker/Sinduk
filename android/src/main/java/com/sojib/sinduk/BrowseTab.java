package com.sojib.sinduk;

import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.*;

import java.io.File;
import java.util.*;

/** Storage browser (Browse tab). Needs All files access; explains it and offers the system picker otherwise. */
final class BrowseTab {
    final Main m;
    File dir;
    final Set<File> sel = new LinkedHashSet<>();
    List<File> shown = new ArrayList<>();
    ListView list; BaseAdapter adapter; LinearLayout bar, crumbs; TextView pathSub;
    boolean showHidden;

    BrowseTab(Main m) { this.m = m; dir = Store.root(); }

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
        tr.addView(Ui.circleBtn(m, "search", 19, 1.8f, v -> FindView.show(m)), Ui.lp(Ui.dp(40), Ui.dp(40)));
        LinearLayout.LayoutParams up = Ui.lp(Ui.dp(40), Ui.dp(40)); up.leftMargin = Ui.dp(8);
        tr.addView(Ui.circleBtn(m, "folder-up", 19, 1.8f, v -> up()), up);
        h.addView(tr, Ui.lpm(4, 6, 0, 0));
        // storage roots
        LinearLayout roots = Ui.row(m);
        List<File> rs = roots();
        for (final File r : rs) {
            boolean on = dir.getAbsolutePath().startsWith(r.getAbsolutePath());
            TextView ch = Ui.chip(m, r.equals(Store.root()) ? L.t("Internal storage") : "SD · " + r.getName(), false, 34, 14, 13);
            if (on) { ch.setBackground(Ui.round(Th.accs, 12)); ch.setTextColor(Th.acc); }
            ch.setOnClickListener(v -> { dir = r; sel.clear(); m.refreshTab(); });
            LinearLayout.LayoutParams p = Ui.lp(Ui.W, Ui.W); p.rightMargin = Ui.dp(8); roots.addView(ch, p);
        }
        TextView dl = Ui.chip(m, "Download", false, 34, 14, 13); dl.setOnClickListener(v -> { dir = Store.downloads(); sel.clear(); m.refreshTab(); }); roots.addView(dl);
        h.addView(roots, Ui.lpm(0, 14, 0, 0));
        crumbs = Ui.row(m);
        HorizontalScrollView hs = new HorizontalScrollView(m); hs.setHorizontalScrollBarEnabled(false); hs.addView(crumbs);
        h.addView(hs, Ui.lpm(4, 14, 4, 10));
        return h;
    }

    static List<File> roots() {
        List<File> r = new ArrayList<>(); r.add(Store.root());
        File[] s = new File("/storage").listFiles();
        if (s != null) for (File f : s) if (!f.getName().equals("emulated") && !f.getName().equals("self") && f.canRead()) r.add(f);
        return r;
    }

    void load() {
        File[] k = dir.listFiles();
        List<File> l = new ArrayList<>();
        if (k != null) for (File f : k) if (showHidden || !f.getName().startsWith(".")) l.add(f);
        Collections.sort(l, (a, b) -> a.isDirectory() != b.isDirectory() ? (a.isDirectory() ? -1 : 1) : a.getName().compareToIgnoreCase(b.getName()));
        shown = l;
        adapter.notifyDataSetChanged();
        pathSub.setText(Store.pretty(m, dir.getAbsolutePath()));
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
            crumbs.addView(c);
        }
        updateBar();
    }

    boolean up() {
        if (roots().contains(dir) || dir.getParentFile() == null) return false;
        dir = dir.getParentFile(); sel.clear(); load(); return true;
    }

    void updateBar() {
        bar.removeAllViews();
        if (sel.isEmpty()) { bar.setVisibility(View.GONE); return; }
        bar.setVisibility(View.VISIBLE);
        bar.setBackground(Ui.round(0xFF101828, 24));
        bar.setPadding(Ui.dp(18), 0, Ui.dp(10), 0);
        long size = 0; for (File f : sel) size += f.isDirectory() ? 0 : f.length();
        LinearLayout tt = Ui.col(m);
        tt.addView(Ui.t(m, sel.size() + " " + L.t("selected"), 14, 650, 0xFFFFFFFF));
        TextView s = Ui.t(m, Engine.human(size) + (hasDir() ? "+" : ""), 11.5f, 400, 0xFF9AA6B8); LinearLayout.LayoutParams sp = Ui.lp(Ui.W, Ui.W); sp.topMargin = Ui.dp(3); tt.addView(s, sp);
        bar.addView(tt, Ui.lpw(1));
        act("x", L.t("Clear"), v -> { sel.clear(); load(); });
        act("share-2", L.t("Share"), v -> { List<File> fs = new ArrayList<>(); for (File f : sel) if (f.isFile()) fs.add(f); if (!fs.isEmpty()) FileShare.send(m, fs); });
        LinearLayout c = Ui.btn(m, "archive", L.t("Compress"), 0, 44, 13.5f, v -> {
            m.clearPicked(); for (File f : sel) m.addFile(f); sel.clear(); load();
            CreateSheet.show(m, null);
        });
        ((Ui.PrimaryBg) c.getBackground()).shadow = false; c.setPadding(Ui.dp(16), 0, Ui.dp(16), 0);
        LinearLayout.LayoutParams cp = Ui.lp(Ui.W, Ui.dp(44)); cp.leftMargin = Ui.dp(4); bar.addView(c, cp);
    }
    boolean hasDir() { for (File f : sel) if (f.isDirectory()) return true; return false; }
    void act(String icon, String label, View.OnClickListener l) {
        LinearLayout a = Ui.col(m); a.setGravity(Gravity.CENTER_HORIZONTAL);
        a.addView(Ui.icon(m, icon, 20, 1.7f, 0xFFC9D2E0));
        TextView t = Ui.t(m, label, 10.5f, 400, 0xFFC9D2E0); LinearLayout.LayoutParams p = Ui.lp(Ui.W, Ui.W); p.topMargin = Ui.dp(4); a.addView(t, p);
        Ui.click(a, 14, l); bar.addView(a, Ui.lp(Ui.dp(56), Ui.W));
    }

    void tap(File f) {
        if (!sel.isEmpty()) { toggle(f); return; }
        if (f.isDirectory()) { dir = f; load(); list.setSelection(0); return; }
        if (Engine.isArchiveName(f.getName())) { m.openArchive(f, null); return; }
        toggle(f);
    }
    void toggle(File f) { if (!sel.remove(f)) sel.add(f); adapter.notifyDataSetChanged(); updateBar(); }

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
            boolean s = sel.contains(f);
            int corners = (pos == 0 ? 1 : 0) | (pos == count - 1 ? 2 : 0);
            root.setBackground(new Ui.CardBg(s ? Th.sel : Th.card, 24, corners, false) { @Override public void draw(android.graphics.Canvas c) { c.drawPath(shape(new android.graphics.RectF(getBounds())), p); } });
            line.setVisibility(pos == 0 ? View.GONE : View.VISIBLE);
            ck.set(s);
            boolean d = f.isDirectory();
            String[] k = Fmt.kind(f.getName(), d, false); int[] t = Th.tone(k[1]);
            tile.setBackground(Ui.round(t[0], 14)); ic.set(k[0], t[1]);
            Ui.setText(name, f.getName(), 560);
            if (d) { String[] c = f.list(); Ui.setText(sub, L.t("Folder") + " · " + (c == null ? 0 : c.length) + " " + L.t(c != null && c.length == 1 ? "item" : "items"), 400); size.setText(""); }
            else { Ui.setText(sub, k[2] + " · " + Fmt.date(f.lastModified()), 400); size.setText(Engine.human(f.length())); }
        }
    }
}
