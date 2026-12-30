package com.sojib.sinduk;

import android.content.Intent;
import android.graphics.Typeface;
import android.net.Uri;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.*;

import java.io.*;
import java.util.*;

/** Archive browser (mockup 02): stats, search, sort, breadcrumb, multi-select, preview, share, extract. */
final class ArchiveView implements Main.Screen {
    final Main m; final Engine.Arc a; final Engine.Src src; final String key;
    String dir = ""; String query = ""; int sort = 0; boolean desc; String charset;
    /** Files handed to another app for editing: file -> {path inside archive, last modified, length}. */
    final Map<File, Object[]> watches = new LinkedHashMap<>();
    final Set<String> sel = new LinkedHashSet<>();
    final Map<String, List<Node>> tree = new HashMap<>();
    final Map<String, Node> dirs = new HashMap<>();
    List<Node> shown = new ArrayList<>();
    ListView list; Adapter adapter; FrameLayout rootView; LinearLayout bar; TextView selCount; LinearLayout crumbs; TextView sortBadge;

    static final class Node { String name, path; boolean dir, locked; long size, packed, mtime; int count; Engine.Entry e; }

    ArchiveView(Main m, Engine.Arc a, Engine.Src src, String key) { this.m = m; this.a = a; this.src = src; this.key = key; index(); }

    void index() {
        dirs.put("", new Node());
        for (Engine.Entry e : a.entries) {
            String[] parts = e.path.split("/");
            String parent = "";
            for (int i = 0; i < parts.length - 1; i++) { String p = parent.isEmpty() ? parts[i] : parent + "/" + parts[i]; dir(p, parts[i], parent); parent = p; }
            if (e.dir) { Node d = dir(e.path, parts[parts.length - 1], parent); d.mtime = e.mtime; continue; }
            Node n = new Node(); n.name = parts[parts.length - 1]; n.path = e.path; n.size = e.size; n.packed = e.packed; n.mtime = e.mtime; n.e = e; n.locked = e.encrypted;
            kids(parent).add(n);
            String p = parent;
            while (true) { Node d = dirs.get(p); d.size += e.size; d.packed += Math.max(0, e.packed); if (p.isEmpty()) break; int s = p.lastIndexOf('/'); p = s < 0 ? "" : p.substring(0, s); }
        }
        for (Map.Entry<String, List<Node>> k : tree.entrySet()) { Node d = dirs.get(k.getKey()); if (d != null) d.count = k.getValue().size(); }
    }
    List<Node> kids(String p) { List<Node> l = tree.get(p); if (l == null) { l = new ArrayList<>(); tree.put(p, l); } return l; }
    Node dir(String path, String name, String parent) {
        Node d = dirs.get(path);
        if (d == null) { d = new Node(); d.dir = true; d.name = name; d.path = path; dirs.put(path, d); kids(parent).add(d); }
        return d;
    }

    // ------------------------------------------------------------ view
    @Override public View build() {
        rootView = Ui.frame(m);
        rootView.setBackground(new Ui.GlowBg());
        list = new ListView(m);
        list.setDivider(null); list.setSelector(new android.graphics.drawable.ColorDrawable(0)); list.setClipToPadding(false); list.setVerticalScrollBarEnabled(false);
        list.setPadding(Ui.dp(16), 0, Ui.dp(16), Ui.bottomInset + Ui.dp(112));
        list.setOverScrollMode(View.OVER_SCROLL_NEVER);
        list.addHeaderView(header(), null, false);
        adapter = new Adapter(); list.setAdapter(adapter);
        rootView.addView(list, new FrameLayout.LayoutParams(Ui.M, Ui.M));
        bar = Ui.row(m); rootView.addView(bar, barLp());
        refresh();
        return rootView;
    }
    FrameLayout.LayoutParams barLp() { FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(Ui.M, Ui.dp(68), Gravity.BOTTOM); p.setMargins(Ui.dp(12), 0, Ui.dp(12), Ui.bottomInset + Ui.dp(28)); return p; }

    View header() {
        LinearLayout h = Ui.col(m); h.setPadding(0, Ui.topInset + Ui.dp(4), 0, 0);
        String sub = a.format + (a.solid ? " · " + L.t("solid") : "") + (a.headersEncrypted || a.anyEncrypted ? " · " + L.t("locked") : "") + " · " + L.f("%d files", a.files);
        h.addView(m.topBar(a.name, sub, Ui.circleBtn(m, "info", 20, 1.7f, v -> Tools.info(m, a)), Ui.circleBtn(m, "ellipsis-vertical", 20, 1.8f, v -> more())));
        // stats
        LinearLayout st = Ui.cardRow(m, 24); st.setPadding(Ui.dp(2), Ui.dp(2), Ui.dp(2), Ui.dp(2));
        long packed = a.packedTotal > 0 ? a.packedTotal : a.phySize;
        int saved = a.totalSize > 0 ? (int) Math.max(0, Math.round(100 - packed * 100.0 / a.totalSize)) : 0;
        stat(st, Engine.human(a.totalSize), L.t("Original"), Th.tx);
        st.addView(Ui.vline(m, 34));
        stat(st, Engine.human(packed), L.t("Packed"), Th.tx);
        st.addView(Ui.vline(m, 34));
        stat(st, saved + "%", L.t("Saved"), Th.dark ? 0xFF5BC883 : 0xFF15803D);
        h.addView(st, Ui.lpm(0, 14, 0, 0));
        // search
        LinearLayout sf = Ui.row(m); sf.setBackground(Ui.card(16)); sf.setPadding(Ui.dp(14), 0, Ui.dp(10), 0); sf.setMinimumHeight(Ui.dp(46));
        sf.addView(Ui.icon(m, "search", 19, 1.8f, Th.tx3));
        EditText q = Ui.field(m, L.t("Search in archive"), false);
        LinearLayout.LayoutParams qp = Ui.lpw(1); qp.leftMargin = Ui.dp(10); sf.addView(q, qp);
        q.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a1, int b, int c) {} public void onTextChanged(CharSequence s, int a1, int b, int c) {}
            public void afterTextChanged(Editable e) { query = e.toString().trim(); refresh(); }
        });
        sortBadge = Ui.badge(m, sortLabel(), Th.chip, Th.tx2, 10, 7, 3, 7);
        sortBadge.setTextSize(android.util.TypedValue.COMPLEX_UNIT_DIP, 12.5f * Ui.FS); sortBadge.setPadding(Ui.dp(9), Ui.dp(5), Ui.dp(9), Ui.dp(5)); Ui.ls(sortBadge, 0, 12);
        Ui.click(sortBadge, 7, v -> sortSheet());
        sf.addView(sortBadge);
        h.addView(sf, Ui.lpm(0, 12, 0, 0));
        // breadcrumb + selected
        LinearLayout br = Ui.row(m);
        crumbs = Ui.row(m);
        HorizontalScrollView hs = new HorizontalScrollView(m); hs.setHorizontalScrollBarEnabled(false); hs.addView(crumbs);
        br.addView(hs, Ui.lpw(1));
        selCount = Ui.t(m, "", 12.5f, 650, Th.acc); br.addView(selCount);
        Ui.click(selCount, 8, v -> { if (sel.isEmpty()) selectAll(); else sel.clear(); refresh(); });
        h.addView(br, Ui.lpm(4, 16, 4, 10));
        return h;
    }
    void stat(LinearLayout st, String v, String k, int color) {
        LinearLayout s = Ui.col(m); s.setPadding(Ui.dp(12), Ui.dp(10), Ui.dp(12), Ui.dp(10));
        s.addView(Ui.t(m, v, 15, 700, color));
        TextView kt = Ui.t(m, k, 11, 400, Th.tx2); LinearLayout.LayoutParams p = Ui.lp(Ui.W, Ui.W); p.topMargin = Ui.dp(4); s.addView(kt, p);
        st.addView(s, Ui.lpw(1));
    }

    String sortLabel() { return L.t(new String[]{"Name", "Size", "Type", "Date"}[sort]) + (desc ? " ▴" : " ▾"); }

    void refresh() {
        // shown list
        List<Node> l;
        if (!query.isEmpty()) {
            l = new ArrayList<>(); String q = query.toLowerCase(Locale.ROOT);
            boolean glob = q.contains("*") || q.contains("?");
            String rx = glob ? q.replace(".", "\\.").replace("*", ".*").replace("?", ".") : null;
            for (List<Node> k : tree.values()) for (Node n : k) { String nm = n.name.toLowerCase(Locale.ROOT); if (glob ? nm.matches(rx) : nm.contains(q)) l.add(n); }
        } else l = new ArrayList<>(tree.containsKey(dir) ? tree.get(dir) : Collections.<Node>emptyList());
        Comparator<Node> cmp;
        switch (sort) {
            case 1: cmp = (x, y) -> Long.compare(y.size, x.size); break;
            case 2: cmp = (x, y) -> Fmt.ext(x.name).compareTo(Fmt.ext(y.name)); break;
            case 3: cmp = (x, y) -> Long.compare(y.mtime, x.mtime); break;
            default: cmp = (x, y) -> x.name.compareToIgnoreCase(y.name);
        }
        final Comparator<Node> c2 = desc ? cmp.reversed() : cmp;
        Collections.sort(l, (x, y) -> x.dir != y.dir ? (x.dir ? -1 : 1) : c2.compare(x, y));
        shown = l;
        adapter.notifyDataSetChanged();
        // breadcrumb
        crumbs.removeAllViews();
        crumbs.addView(Ui.icon(m, "archive", 15, 1.8f, Th.tx2));
        String bn = Tools.baseName(a.name);
        crumb(bn, "", dir.isEmpty() && query.isEmpty());
        if (!query.isEmpty()) { crumbs.addView(Ui.icon(m, "chevron-right", 14, 1.8f, Th.tx2)); crumb("\"" + query + "\"", null, true); }
        else if (!dir.isEmpty()) {
            String[] p = dir.split("/"); String acc = "";
            for (int i = 0; i < p.length; i++) { acc = acc.isEmpty() ? p[i] : acc + "/" + p[i]; crumbs.addView(Ui.icon(m, "chevron-right", 14, 1.8f, Th.tx2)); crumb(p[i], acc, i == p.length - 1); }
        }
        selCount.setText(sel.isEmpty() ? L.t("Select all") : Fmt.bnDigits(String.valueOf(sel.size())) + " " + L.t("selected"));
        updateBar();
    }
    void crumb(String t, final String path, boolean last) {
        TextView v = Ui.t(m, t, 12.5f, last ? 650 : 550, last ? Th.tx : Th.tx2); v.setPadding(Ui.dp(4), Ui.dp(2), Ui.dp(4), Ui.dp(2));
        if (path != null && !last) Ui.click(v, 6, x -> { dir = path; refresh(); });
        crumbs.addView(v);
    }

    void selectAll() { for (Node n : shown) sel.add(n.path); }

    long selSize() { long s = 0; for (String p : sel) { Node d = dirs.get(p); if (d != null && d.dir) s += d.size; else for (Engine.Entry e : a.entries) if (e.path.equals(p)) { s += e.size; break; } } return s; }
    Node single() {
        if (sel.size() != 1) return null; String p = sel.iterator().next();
        for (List<Node> k : tree.values()) for (Node n : k) if (n.path.equals(p) && !n.dir) return n;
        return null;
    }

    void updateBar() {
        bar.removeAllViews();
        bar.setBackground(new Ui.CardBg(0xFF101828, 26, 3, false) { @Override public void draw(android.graphics.Canvas c) { android.graphics.RectF f = new android.graphics.RectF(getBounds()); if (!Th.dark) { s1.setColor(0xFF101828); s1.setShadowLayer(Ui.dp(17), 0, Ui.dp(16), 0x47101828); c.drawRoundRect(f, r, r, s1); } c.drawRoundRect(f, r, r, p); } });
        bar.setPadding(Ui.dp(18), 0, Ui.dp(10), 0);
        LinearLayout tt = Ui.col(m);
        boolean any = !sel.isEmpty();
        tt.addView(Ui.ell(Ui.t(m, any ? Fmt.bnDigits(String.valueOf(sel.size())) + " " + L.t("items") : L.t("All") + " · " + L.f("%d files", a.files), 14, 650, 0xFFFFFFFF)));
        TextView s = Ui.t(m, Engine.human(any ? selSize() : a.totalSize), 11.5f, 400, 0xFF9AA6B8); LinearLayout.LayoutParams sp = Ui.lp(Ui.W, Ui.W); sp.topMargin = Ui.dp(3); tt.addView(s, sp);
        bar.addView(tt, Ui.lpw(1));
        if (any) {
            final Node one = single();
            barAct("eye", L.t("Preview"), one != null && (Fmt.isImage(one.name) || Fmt.isText(one.name) || one.size < 512 * 1024), v -> preview(one));
            barAct("share-2", L.t("Share"), true, v -> share());
        } else {
            barAct("info", L.t("Info"), true, v -> Tools.info(m, a));
            barAct("shield-check", L.t("Test"), true, v -> Tools.startTest(m, a));
        }
        LinearLayout ex = Ui.btn(m, "arrow-down-to-line", any ? L.t("Extract") : L.t("Extract all"), 0, 46, 13.5f, v -> extract());
        ((Ui.PrimaryBg) ex.getBackground()).shadow = false;
        ex.setPadding(Ui.dp(16), 0, Ui.dp(16), 0);
        LinearLayout.LayoutParams ep = Ui.lp(Ui.W, Ui.dp(46)); ep.leftMargin = Ui.dp(4); bar.addView(ex, ep);
    }
    void barAct(String icon, String label, boolean enabled, View.OnClickListener l) {
        LinearLayout a1 = Ui.col(m); a1.setGravity(Gravity.CENTER_HORIZONTAL);
        a1.addView(Ui.icon(m, icon, 20, 1.7f, 0xFFC9D2E0));
        TextView t = Ui.t(m, label, 10.5f, 400, 0xFFC9D2E0); LinearLayout.LayoutParams p = Ui.lp(Ui.W, Ui.W); p.topMargin = Ui.dp(4); a1.addView(t, p);
        a1.setAlpha(enabled ? 1f : 0.4f);
        if (enabled) Ui.click(a1, 14, l);
        bar.addView(a1, Ui.lp(Ui.dp(58), Ui.W));
    }

    void tap(Node n) {
        if (n.dir) { dir = n.path; query = ""; refresh(); list.setSelection(0); return; }
        if (Fmt.isImage(n.name) || Fmt.isText(n.name) || Fmt.ext(n.name).equals("apk")) { preview(n); return; }
        toggle(n);
    }
    void toggle(Node n) { if (!sel.remove(n.path)) sel.add(n.path); refresh(); }

    boolean up() { if (!query.isEmpty() || dir.isEmpty()) return false; int s = dir.lastIndexOf('/'); dir = s < 0 ? "" : dir.substring(0, s); refresh(); return true; }

    void extract() {
        if (sel.isEmpty()) { Tools.extractSheet(m, a, src, null, ""); return; }
        int[] idx = a.expand(sel);
        Tools.extractSheet(m, a, src, idx, query.isEmpty() && !dir.isEmpty() ? dir + "/" : "");
    }

    boolean editable() { return src.file() != null && Engine.editFormat(a) != null && !a.multiVolume; }

    void more() {
        final Runnable[] c = new Runnable[1];
        LinearLayout b = Ui.col(m);
        b.addView(m.sheetHead(a.name, a.format + " · " + Engine.human(a.phySize), c));
        final Node one = single();
        final boolean ed = editable();
        if (!sel.isEmpty()) {
            b.addView(m.label(L.f("%d selected", sel.size())));
            LinearLayout sc = Ui.col(m); sc.setBackground(Ui.round(Th.bg, 18));
            if (one != null) menuRow(sc, "external-link", L.t("Open with another app"), "blue", ed ? L.t("Changes can go back into the archive") : null, () -> { c[0].run(); openWith(one); });
            if (one != null && Fmt.ext(one.name).equals("apk")) menuRow(sc, "package", L.t("App info and install"), "green", null, () -> { c[0].run(); preview(one); });
            if (one != null) menuRow(sc, "hash", L.t("Checksums"), "slate", "CRC32 · MD5 · SHA-1 · SHA-256", () -> { c[0].run(); checksums(one); });
            if (ed && sel.size() == 1) menuRow(sc, "pencil", L.t("Rename"), "teal", null, () -> { c[0].run(); rename(sel.iterator().next()); });
            if (ed) menuRow(sc, "trash-2", L.t("Delete from archive"), "red", null, () -> { c[0].run(); deleteSel(); });
            menuRow(sc, "share-2", L.t("Share"), "green", null, () -> { c[0].run(); share(); });
            b.addView(sc);
            b.addView(m.label(L.t("Archive")));
        }
        LinearLayout card = Ui.col(m); card.setBackground(Ui.round(Th.bg, 18));
        if (ed) {
            menuRow(card, "file-plus-2", L.t("Add files"), "green", L.t("Into") + " " + (dir.isEmpty() ? "/" : dir), () -> { c[0].run(); addFiles(); });
            menuRow(card, "folder-input", L.t("Add a folder"), "amber", null, () -> { c[0].run(); addFolder(); });
            menuRow(card, "folder-plus", L.t("New folder"), "amber", null, () -> { c[0].run(); newFolder(); });
        }
        menuRow(card, "shield-check", L.t("Test archive"), "orange", null, () -> { c[0].run(); Tools.startTest(m, a); });
        menuRow(card, "refresh-cw", L.t("Convert archive"), "violet", null, () -> { c[0].run(); CreateSheet.convert(m, a, src); });
        menuRow(card, "arrow-down-to-line", L.t("Extract all"), "blue", null, () -> { c[0].run(); Tools.extractSheet(m, a, src, null, ""); });
        menuRow(card, "list-checks", L.t("Select all"), "teal", null, () -> { c[0].run(); selectAll(); refresh(); });
        if (a.format.equals("ZIP") && src.file() != null && !a.multiVolume) menuRow(card, "message-square-text", L.t("Archive comment"), "slate", a.comment == null || a.comment.trim().isEmpty() ? L.t("None yet") : a.comment.trim().split("\n")[0], () -> { c[0].run(); Tools.commentSheet(m, this); });
        if (a.format.equals("ZIP")) menuRow(card, "languages", L.t("File name encoding"), "purple", Tools.charsetLabel(charset == null ? "auto" : charset) + (a.nameCharset != null ? " → " + a.nameCharset : ""), () -> { c[0].run(); Tools.encodingSheet(m, charset == null ? "auto" : charset, cs -> reopen(cs)); });
        if (src.file() != null) menuRow(card, "bandage", L.t("Repair archive"), "rust", L.t("Save every readable file"), () -> { c[0].run(); Tools.repair(m, src.file()); });
        if (src.file() != null) menuRow(card, "share-2", L.t("Share archive"), "green", null, () -> { c[0].run(); FileShare.send(m, Collections.singletonList(src.file())); });
        menuRow(card, "badge-info", L.t("Archive info"), "slate", null, () -> { c[0].run(); Tools.info(m, a); });
        b.addView(card, Ui.lpm(0, sel.isEmpty() ? 14 : 0, 0, 0));
        if (!ed && src.file() != null && Engine.editFormat(a) == null) {
            TextView n = Ui.t(m, L.t("This format is read-only. Convert it to 7z or ZIP to change files inside."), 11.5f, 400, Th.tx3); n.setLineSpacing(Ui.dp(2), 1);
            b.addView(n, Ui.lpm(4, 10, 4, 0));
        }
        c[0] = m.sheet(b, true);
    }
    void reopen(String cs) { m.openArchive(src.file() == null ? Uri.parse(key) : null, src.file(), a.password(), cs, dir); }

    // ------------------------------------------------------------ edit inside the archive
    void edit(List<Engine.Edit> ops) {
        withPassword(() -> Tools.startEdit(m, src.file(), a.password(), charset, ops, dir));
    }
    String target(String name) { return dir.isEmpty() ? name : dir + "/" + name; }
    void addFiles() {
        m.pickAny(us -> {
            List<Engine.Item> items = new ArrayList<>();
            for (Uri u : us) {
                File f = Store.fileFor(m, u);
                if (f != null && f.canRead()) { Engine.collect(f, dir, items); continue; }
                final Uri uu = u; String n = Store.name(m, u);
                items.add(new Engine.Item(target(n), false, Math.max(0, Store.size(m, u)), Store.mtime(m, u), () -> m.getContentResolver().openInputStream(uu), null));
            }
            if (!items.isEmpty()) confirmAdd(items);
        });
    }
    void addFolder() {
        m.pickTree(u -> {
            File f = Tools.treeToFile(m, u);
            if (f == null) { m.message(L.t("All files access"), L.t("Adding a folder needs All files access."), L.t("Allow"), m::requestAllFiles); return; }
            List<Engine.Item> items = new ArrayList<>(); Engine.collect(f, dir, items); confirmAdd(items);
        });
    }
    void confirmAdd(List<Engine.Item> items) {
        long size = 0; int n = 0; Set<String> exist = new HashSet<>(); for (Engine.Entry e : a.entries) exist.add(e.path);
        int replace = 0; for (Engine.Item i : items) { if (!i.dir) { size += i.size; n++; } if (!i.dir && exist.contains(i.path)) replace++; }
        String body = L.f("%d files", n) + " · " + Engine.human(size) + " → " + a.name + (dir.isEmpty() ? "" : " › " + dir.replace("/", " › "))
                + (replace > 0 ? "\n" + L.f("%d files with the same name will be replaced.", replace) : "");
        m.confirm(L.t("Add to archive"), body, L.t("Add"), false, () -> edit(Collections.singletonList(Engine.Edit.add(items))));
    }
    void newFolder() {
        m.prompt(L.t("New folder"), a.name + (dir.isEmpty() ? "" : " › " + dir.replace("/", " › ")), "folder-plus", "", L.t("Create"), name -> {
            if (name.contains("/") || dirs.containsKey(target(name))) { Ui.toast(m, L.t("A file or folder with this name already exists")); return; }
            edit(Collections.singletonList(Engine.Edit.mkdir(target(name))));
        });
    }
    void rename(final String path) {
        int s = path.lastIndexOf('/'); String old = s < 0 ? path : path.substring(s + 1);
        m.prompt(L.t("Rename"), path, "pencil", old, L.t("Rename"), name -> {
            if (name.equals(old)) return;
            if (name.contains("/")) { Ui.toast(m, L.t("Names can't contain /")); return; }
            sel.clear();
            edit(Collections.singletonList(Engine.Edit.rename(path, name)));
        });
    }
    void deleteSel() {
        final List<String> ps = new ArrayList<>(sel);
        int[] idx = a.expand(ps); int files = 0; for (int i : idx) { Engine.Entry e = a.byIndex(i); if (e != null && !e.dir) files++; }
        m.confirm(L.t("Delete from archive"), L.f("%d files will be removed from %s. This can't be undone.", files, a.name), L.t("Delete"), true, () -> {
            List<Engine.Edit> ops = new ArrayList<>(); for (String p : ps) ops.add(Engine.Edit.delete(p));
            sel.clear(); edit(ops);
        });
    }

    // ------------------------------------------------------------ open with another app, then update the archive
    void openWith(final Node n) {
        withPassword(() -> {
            final View loading = m.loadingOverlay();
            new Thread(() -> {
                try {
                    File d = new File(new File(m.getCacheDir(), "edit"), String.valueOf(System.currentTimeMillis())); d.mkdirs();
                    File f = new File(d, n.name);
                    synchronized (a) { try (OutputStream o = new BufferedOutputStream(new FileOutputStream(f))) { a.extractTo(n.e, o, null); } }
                    final boolean ed = editable();
                    m.ui.post(() -> {
                        m.root.removeView(loading);
                        if (ed) watches.put(f, new Object[]{n.path, f.lastModified(), f.length()});
                        m.openWith(f, ed);
                    });
                } catch (Engine.NeedPassword e) {
                    m.ui.post(() -> { m.root.removeView(loading); a.setPassword(null); m.askPassword(L.t("This archive is locked"), a.name, true, pw -> { a.setPassword(pw); openWith(n); }); });
                } catch (Throwable e) { m.ui.post(() -> { m.root.removeView(loading); m.message(L.t("Failed"), String.valueOf(e.getMessage()), L.t("OK"), null); }); }
            }).start();
        });
    }
    @Override public void resumed() {
        for (final Map.Entry<File, Object[]> w : new ArrayList<>(watches.entrySet())) {
            final File f = w.getKey(); final Object[] v = w.getValue();
            if (!f.isFile()) { watches.remove(f); continue; }
            if (f.lastModified() == (Long) v[1] && f.length() == (Long) v[2]) continue;
            v[1] = f.lastModified(); v[2] = f.length();
            final String path = (String) v[0];
            m.confirm(L.t("File changed"), L.f("%s was changed in another app. Put the new version into the archive?", f.getName()), L.t("Update archive"), false, () -> {
                watches.remove(f);
                edit(Collections.singletonList(Engine.Edit.add(Collections.singletonList(new Engine.Item(path, false, f.length(), f.lastModified(), () -> new FileInputStream(f), f)))));
            });
            return;
        }
    }
    void checksums(final Node n) {
        withPassword(() -> {
            final File d = new File(m.getCacheDir(), "hash"); 
            Tools.checksums(m, n.name, n.size, () -> {
                deleteTree(d); d.mkdirs(); File f = new File(d, n.name);
                synchronized (a) { try (OutputStream o = new BufferedOutputStream(new FileOutputStream(f))) { a.extractTo(n.e, o, null); } }
                return new FileInputStream(f);
            });
        });
    }

    void menuRow(LinearLayout card, String icon, String label, String tone, Runnable r) { menuRow(card, icon, label, tone, null, r); }
    void menuRow(LinearLayout card, String icon, String label, String tone, String sub, Runnable r) {
        LinearLayout row = Ui.row(m); row.setPadding(Ui.dp(14), Ui.dp(11), Ui.dp(14), Ui.dp(11));
        int[] t = Th.tone(tone); row.addView(Ui.tile(m, icon, 36, 12, t[0], t[1], 18, 1.8f));
        LinearLayout tt = Ui.col(m); tt.setPadding(Ui.dp(13), 0, Ui.dp(8), 0);
        tt.addView(Ui.t(m, label, 14, 560, Th.tx));
        if (sub != null) { TextView st = Ui.ell(Ui.t(m, sub, 11.5f, 400, Th.tx2)); LinearLayout.LayoutParams sp = Ui.lp(Ui.W, Ui.W); sp.topMargin = Ui.dp(3); tt.addView(st, sp); }
        row.addView(tt, Ui.lpw(1));
        row.addView(Ui.icon(m, "chevron-right", 18, 1.8f, Th.tx3));
        if (card.getChildCount() > 0) card.addView(HomeTab.divider(m));
        card.addView(row); Ui.click(row, 0, v -> r.run());
    }

    void sortSheet() {
        final Runnable[] c = new Runnable[1];
        LinearLayout b = Ui.col(m);
        b.addView(m.sheetHead(L.t("Sort by"), null, c));
        Ui.Flow f = new Ui.Flow(m, 8, 8);
        String[] k = {"Name", "Size", "Type", "Date"};
        for (int i = 0; i < 4; i++) { final int s = i; TextView ch = Ui.chip(m, L.t(k[i]), sort == i, 34, 14, 13); ch.setOnClickListener(v -> { if (sort == s) desc = !desc; else { sort = s; desc = false; } sortBadge.setText(sortLabel()); refresh(); c[0].run(); }); f.addView(ch); }
        LinearLayout.LayoutParams p = Ui.lpm(0, 14, 0, 6); b.addView(f, p);
        c[0] = m.sheet(b, false);
    }

    // ------------------------------------------------------------ preview + share
    void withPassword(Runnable r) {
        if (a.anyEncrypted && a.password() == null) { m.askPassword(L.t("This archive is locked"), a.name, false, pw -> { a.setPassword(pw); r.run(); }); }
        else r.run();
    }
    void preview(final Node n) {
        if (n == null) return;
        withPassword(() -> {
            final View loading = m.loadingOverlay();
            new Thread(() -> {
                try {
                    File dir = new File(m.getCacheDir(), "preview"); deleteTree(dir); dir.mkdirs();
                    File f = new File(dir, n.name);
                    synchronized (a) { try (OutputStream o = new BufferedOutputStream(new FileOutputStream(f))) { a.extractTo(n.e, o, null); } }
                    m.ui.post(() -> { m.root.removeView(loading); if (Fmt.ext(f.getName()).equals("apk")) Viewers.apk(m, f, null); else Viewers.show(m, f); });
                } catch (Engine.NeedPassword e) {
                    m.ui.post(() -> { m.root.removeView(loading); a.setPassword(null); m.askPassword(L.t("This archive is locked"), a.name, true, pw -> { a.setPassword(pw); preview(n); }); });
                } catch (Throwable e) { m.ui.post(() -> { m.root.removeView(loading); m.message(L.t("Failed"), String.valueOf(e.getMessage()), "OK", null); }); }
            }).start();
        });
    }
    void share() {
        withPassword(() -> {
            final View loading = m.loadingOverlay();
            final int[] idx = a.expand(sel);
            new Thread(() -> {
                try {
                    File dir = new File(m.getCacheDir(), "share"); deleteTree(dir); dir.mkdirs();
                    String strip = query.isEmpty() && !this.dir.isEmpty() ? this.dir + "/" : "";
                    Engine.Result r;
                    synchronized (a) { r = a.extract(idx, new Engine.FileDest(dir), strip, Engine.OVERWRITE, null); }
                    List<File> files = new ArrayList<>(); List<String> all = new ArrayList<>(); Tools.walk(dir, all, 500); for (String s : all) files.add(new File(s));
                    m.ui.post(() -> { m.root.removeView(loading); if (!files.isEmpty()) FileShare.send(m, files); });
                } catch (Engine.NeedPassword e) {
                    m.ui.post(() -> { m.root.removeView(loading); a.setPassword(null); m.askPassword(L.t("This archive is locked"), a.name, true, pw -> { a.setPassword(pw); share(); }); });
                } catch (Throwable e) { m.ui.post(() -> { m.root.removeView(loading); m.message(L.t("Failed"), String.valueOf(e.getMessage()), "OK", null); }); }
            }).start();
        });
    }
    static void deleteTree(File f) { Engine.deleteTree(f); }

    @Override public void closed() { a.close(); }
    @Override public boolean back() { return up(); }

    // ------------------------------------------------------------ rows
    final class Adapter extends BaseAdapter {
        public int getCount() { return Math.max(1, shown.size()); }
        public Object getItem(int p) { return shown.isEmpty() ? null : shown.get(p); }
        public long getItemId(int p) { return p; }
        public View getView(int pos, View cv, ViewGroup parent) {
            if (shown.isEmpty()) {
                TextView t = Ui.t(m, query.isEmpty() ? L.t("Empty folder") : L.t("Nothing found"), 13, 500, Th.tx2);
                t.setGravity(Gravity.CENTER); t.setPadding(0, Ui.dp(28), 0, Ui.dp(28)); t.setBackground(Ui.card(24)); return t;
            }
            final Node n = shown.get(pos);
            Row r = cv instanceof LinearLayout && cv.getTag() instanceof Row ? (Row) cv.getTag() : new Row();
            r.bind(n, pos, shown.size());
            return r.root;
        }
    }
    final class Row {
        final LinearLayout root = Ui.row(m); final Ui.Check ck = new Ui.Check(m); final FrameLayout tile = Ui.frame(m); final Ui.IconView ic = Ui.icon(m, "file", 20, 1.7f, 0);
        final TextView name = Ui.ell(Ui.t(m, "", 14, 560, Th.tx)), sub = Ui.ell(Ui.t(m, "", 12, 400, Th.tx2)), size = Ui.ell(Ui.t(m, "", 13, 600, Th.tx)), ratio = Ui.ell(Ui.t(m, "", 11, 400, Th.tx2));
        final View line = new View(m); Node n;
        Row() {
            LinearLayout outer = Ui.col(m);
            root.setTag(this);
            LinearLayout inner = Ui.row(m); inner.setPadding(Ui.dp(14), Ui.dp(12), Ui.dp(14), Ui.dp(12));
            FrameLayout ckBox = Ui.frame(m); ckBox.addView(ck, new FrameLayout.LayoutParams(Ui.W, Ui.W, Gravity.CENTER));
            inner.addView(ckBox, Ui.lp(Ui.dp(22), Ui.dp(40)));
            ckBox.setOnClickListener(v -> toggle(n));
            tile.addView(ic, new FrameLayout.LayoutParams(Ui.W, Ui.W, Gravity.CENTER));
            LinearLayout.LayoutParams tp = Ui.lp(Ui.dp(40), Ui.dp(40)); tp.leftMargin = Ui.dp(13); inner.addView(tile, tp);
            LinearLayout tt = Ui.col(m); tt.setPadding(Ui.dp(13), 0, Ui.dp(8), 0);
            tt.addView(name); LinearLayout.LayoutParams sp = Ui.lp(Ui.W, Ui.W); sp.topMargin = Ui.dp(4); tt.addView(sub, sp);
            inner.addView(tt, Ui.lpw(1));
            LinearLayout right = Ui.col(m); right.setGravity(Gravity.END);
            right.addView(size); LinearLayout.LayoutParams rp = Ui.lp(Ui.W, Ui.W); rp.topMargin = Ui.dp(4); right.addView(ratio, rp);
            inner.addView(right);
            root.setOrientation(LinearLayout.VERTICAL);
            line.setBackgroundColor(Th.ln);
            root.addView(line, new LinearLayout.LayoutParams(Ui.M, Math.max(1, Ui.dp(1))));
            root.addView(inner);
            root.setOnClickListener(v -> tap(n));
            root.setOnLongClickListener(v -> { toggle(n); return true; });
            Ui.ripple(root, 0);
        }
        void bind(Node n, int pos, int count) {
            this.n = n;
            boolean s = sel.contains(n.path);
            int corners = (pos == 0 ? 1 : 0) | (pos == count - 1 ? 2 : 0);
            root.setBackground(new Ui.CardBg(s ? Th.sel : Th.card, 24, corners == 3 ? 3 : corners, false) {
                @Override public void draw(android.graphics.Canvas c) { android.graphics.RectF f = new android.graphics.RectF(getBounds()); c.drawPath(shape(f), p); }
            });
            line.setVisibility(pos == 0 ? View.GONE : View.VISIBLE);
            ck.set(s);
            String[] k = Fmt.kind(n.name, n.dir, false);
            int[] t = Th.tone(k[1]);
            tile.setBackground(Ui.round(t[0], 14)); ic.set(k[0], t[1]);
            Ui.setText(name, n.name, 560);
            if (n.locked) {
                android.graphics.drawable.Drawable d = new Ui.IconDrawable("lock", 12, 2, Th.tx3); d.setBounds(0, 0, Ui.dp(12), Ui.dp(12));
                name.setCompoundDrawables(null, null, d, null); name.setCompoundDrawablePadding(Ui.dp(4));
            } else name.setCompoundDrawables(null, null, null, null);
            String subt;
            if (n.dir) subt = L.t("Folder") + " · " + n.count + " " + L.t(n.count == 1 ? "item" : "items");
            else if (!query.isEmpty()) { int i = n.path.lastIndexOf('/'); subt = i < 0 ? "/" : n.path.substring(0, i); }
            else if (n.locked) subt = L.t("Locked") + " · AES";
            else subt = k[2] + (n.mtime > 0 ? " · " + Fmt.date(n.mtime) : "");
            Ui.setText(sub, subt, 400);
            size.setText(Engine.human(n.size));
            if (!n.dir && n.packed > 0 && n.size > 0) { Ui.setText(ratio, L.f("%d%% ratio", Math.round(n.packed * 100.0 / n.size)), 400); ratio.setVisibility(View.VISIBLE); }
            else if (!n.dir && n.locked) { ratio.setText("—"); ratio.setVisibility(View.VISIBLE); }
            else ratio.setVisibility(View.INVISIBLE);
            if (n.dir) ratio.setVisibility(View.GONE);
        }
    }
}
