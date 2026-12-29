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
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Create tab: what will be packed, then the New archive sheet. */
final class CreateTab {
    private CreateTab() {}
    static View build(final Main m) {
        LinearLayout b = Ui.col(m);
        TextView t = Ui.t(m, L.t("Create"), 26, 650, Th.tx); Ui.ls(t, -0.6f, 26); b.addView(t, Ui.lpm(4, 6, 4, 0));
        TextView s = Ui.t(m, "7z · ZIP · TAR · TAR.GZ · TAR.XZ · TAR.BZ2", 13, 400, Th.tx2); b.addView(s, Ui.lpm(4, 5, 4, 14));
        LinearLayout acts = Ui.row(m);
        LinearLayout add = Ui.btn(m, "file-plus-2", L.t("Add files"), 1, 46, 14, v -> m.pickFiles());
        acts.addView(add, new LinearLayout.LayoutParams(0, Ui.dp(46), 1));
        LinearLayout br = Ui.btn(m, "hard-drive", L.t("Browse storage"), 1, 46, 14, v -> m.showTab(1));
        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(0, Ui.dp(46), 1); bp.leftMargin = Ui.dp(10); acts.addView(br, bp);
        b.addView(acts);
        b.addView(HomeTab.section(m, (L.bn ? "যা প্যাক হবে" : "To pack") + (m.pickedTop() > 0 ? " · " + m.pickedTop() : ""), m.pickedTop() > 0 ? L.t("Clear") : null, v -> { m.clearPicked(); m.refreshTab(); }));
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
        row(m, c, "arrow-down-to-line", "blue", L.t("Extract archive"), L.bn ? "সব ফাইল একটি ফোল্ডারে" : "Everything into a folder", () -> m.pickArchive(u -> Tools.extractWhole(m, u, null)));
        row(m, c, "shield-check", "orange", L.t("Test archive"), L.bn ? "ডিস্কে না লিখে CRC যাচাই" : "CRC check without writing files", () -> m.pickArchive(u -> Tools.test(m, u, null, null)));
        row(m, c, "refresh-cw", "violet", L.t("Convert archive"), "RAR, ZIP, 7z, ISO… → 7z, ZIP, TAR", () -> m.pickArchive(u -> Tools.convert(m, u, null)));
        row(m, c, "badge-info", "teal", L.t("Archive info"), L.bn ? "ফরম্যাট, সাইজ, অনুপাত, এনক্রিপশন" : "Format, sizes, ratio, encryption", () -> m.pickArchive(u -> Tools.open(m, u, null, null, (a, src) -> Tools.info(m, a))));
        row(m, c, "archive", "green", L.t("Compress"), L.bn ? "7z / ZIP তে AES-256 পাসওয়ার্ড" : "AES-256 passwords for 7z and ZIP", () -> { m.showTab(2); m.pickFiles(); });
        row(m, c, "scan-search", "blue", L.t("Find archives"), L.bn ? "ফোনের সব আর্কাইভ" : "Every archive on this phone", () -> FindView.show(m));
        b.addView(c);
        TextView note = Ui.t(m, L.bn ? "RAR শুধু খোলা ও এক্সট্র্যাক্ট করা যায় — RAR একটি বন্ধ ফরম্যাট, তাই কেউই বৈধভাবে RAR বানাতে পারে না।" : "RAR can be opened and extracted, not created: RAR is a closed format that only WinRAR may write.", 12, 400, Th.tx2);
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

/** Archives on the phone (search icon). */
final class FindView implements Main.Screen {
    final Main m; LinearLayout results; String q = "";
    FindView(Main m) { this.m = m; }
    static void show(Main m) { FindView f = new FindView(m); m.push(f.build(), f); }
    public View build() {
        LinearLayout b = Ui.col(m);
        b.addView(m.topBar(L.t("Find archives"), Store.allFiles(m) ? "ZIP · RAR · 7z · TAR · ISO" : L.t("All files access")));
        LinearLayout sf = Ui.row(m); sf.setBackground(Ui.card(16)); sf.setPadding(Ui.dp(14), 0, Ui.dp(14), 0); sf.setMinimumHeight(Ui.dp(46));
        sf.addView(Ui.icon(m, "search", 19, 1.8f, Th.tx3));
        EditText e = Ui.field(m, L.t("Find archives"), false); LinearLayout.LayoutParams ep = Ui.lpw(1); ep.leftMargin = Ui.dp(10); sf.addView(e, ep);
        e.addTextChangedListener(new TextWatcher() { public void beforeTextChanged(CharSequence s, int a, int b2, int c) {} public void onTextChanged(CharSequence s, int a, int b2, int c) {} public void afterTextChanged(Editable s) { q = s.toString().trim(); load(); } });
        b.addView(sf, Ui.lpm(0, 14, 0, 0));
        results = Ui.cardCol(m, 24); results.setPadding(0, Ui.dp(2), 0, Ui.dp(2));
        b.addView(results, Ui.lpm(0, 12, 0, 0));
        if (!Store.allFiles(m)) {
            b.addView(Ui.btn(m, "shield-check", L.t("Allow all files access"), 0, 48, 14, v -> m.requestAllFiles()), Ui.lpm(0, 14, 0, 0));
            b.addView(Ui.btn(m, "folder-open", L.t("Pick an archive"), 1, 48, 14, v -> m.pickArchive(u -> m.openArchive(u, null))), Ui.lpm(0, 10, 0, 0));
        }
        load();
        return m.page(b, false);
    }
    void load() {
        final String query = q;
        new Thread(() -> {
            final List<File> l = Store.findArchives(m, query);
            m.ui.post(() -> {
                if (!query.equals(q)) return;
                results.removeAllViews();
                for (int i = 0; i < Math.min(150, l.size()); i++) {
                    final File f = l.get(i);
                    if (i > 0) results.addView(HomeTab.divider(m));
                    LinearLayout r = Ui.row(m); r.setPadding(Ui.dp(14), Ui.dp(11), Ui.dp(14), Ui.dp(11));
                    int[] t = Th.tone("violet"); r.addView(Ui.tile(m, "file-archive", 40, 14, t[0], t[1], 20, 1.7f));
                    LinearLayout tt = Ui.col(m); tt.setPadding(Ui.dp(13), 0, Ui.dp(8), 0);
                    tt.addView(Ui.ell(Ui.t(m, f.getName(), 14, 560, Th.tx)));
                    TextView s = Ui.ell(Ui.t(m, Store.pretty(m, f.getParent()), 12, 400, Th.tx2)); LinearLayout.LayoutParams sp = Ui.lp(Ui.W, Ui.W); sp.topMargin = Ui.dp(4); tt.addView(s, sp);
                    r.addView(tt, Ui.lpw(1)); r.addView(Ui.t(m, Engine.human(f.length()), 13, 600, Th.tx));
                    Ui.click(r, 0, v -> m.openArchive(f, null));
                    results.addView(r);
                }
                if (l.isEmpty()) { TextView e = Ui.t(m, L.bn ? "কোনো আর্কাইভ পাওয়া যায়নি" : "No archives found", 13, 500, Th.tx2); e.setGravity(Gravity.CENTER); e.setPadding(0, Ui.dp(26), 0, Ui.dp(26)); results.addView(e); }
            });
        }).start();
    }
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
            String icon = j.type == Job.EXTRACT ? "arrow-down-to-line" : j.type == Job.CREATE ? "archive" : j.type == Job.TEST ? "shield-check" : "refresh-cw";
            String tone = j.state == Job.FAILED ? "red" : j.type == Job.EXTRACT ? "blue" : j.type == Job.CREATE ? "green" : j.type == Job.TEST ? "orange" : "violet";
            int[] t = Th.tone(tone); r.addView(Ui.tile(m, icon, 40, 14, t[0], t[1], 20, 1.7f));
            LinearLayout tt = Ui.col(m); tt.setPadding(Ui.dp(13), 0, Ui.dp(8), 0);
            tt.addView(Ui.ell(Ui.t(m, j.title, 14, 560, Th.tx)));
            String st = j.finished() ? L.t(j.state == Job.DONE ? "Done" : j.state == Job.CANCELLED ? "Cancelled" : "Failed") : j.verb() + " · " + Math.round(j.fraction() * 100) + "%";
            TextView s = Ui.ell(Ui.t(m, st, 12, 400, Th.tx2)); LinearLayout.LayoutParams sp = Ui.lp(Ui.W, Ui.W); sp.topMargin = Ui.dp(4); tt.addView(s, sp);
            r.addView(tt, Ui.lpw(1));
            Ui.click(r, 0, v -> ProgressView.show(m, j));
            c.addView(r);
        }
        if (l.isEmpty()) { TextView e = Ui.t(m, L.bn ? "এখনো কোনো কাজ হয়নি" : "Nothing yet. Extract or compress something.", 13, 500, Th.tx2); e.setGravity(Gravity.CENTER); e.setPadding(Ui.dp(14), Ui.dp(28), Ui.dp(14), Ui.dp(28)); c.addView(e); }
        b.addView(c, Ui.lpm(0, 14, 0, 0));
        return m.page(b, false);
    }
}

/** Text / image preview of one extracted file. */
final class PreviewView implements Main.Screen {
    final Main m; final File f;
    PreviewView(Main m, File f) { this.m = m; this.f = f; }
    static void show(Main m, File f) { PreviewView p = new PreviewView(m, f); m.push(p.build(), p); }
    public View build() {
        LinearLayout b = Ui.col(m);
        b.addView(m.topBar(f.getName(), Engine.human(f.length()), Ui.circleBtn(m, "share-2", 19, 1.7f, v -> FileShare.send(m, Collections.singletonList(f)))));
        LinearLayout card = Ui.cardCol(m, 24); card.setPadding(Ui.dp(14), Ui.dp(14), Ui.dp(14), Ui.dp(14));
        Bitmap bm = Fmt.isImage(f.getName()) ? decode(f) : null;
        if (bm != null) {
            ImageView iv = new ImageView(m); iv.setImageBitmap(bm); iv.setAdjustViewBounds(true); iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
            card.addView(iv, new LinearLayout.LayoutParams(Ui.M, Ui.W));
        } else {
            TextView t = Ui.t(m, readText(f), 12.5f, 400, Th.tx);
            t.setTypeface(Typeface.MONOSPACE); t.setTextIsSelectable(true); t.setLineSpacing(Ui.dp(2), 1);
            HorizontalScrollView hs = new HorizontalScrollView(m); hs.addView(t);
            card.addView(hs);
        }
        b.addView(card, Ui.lpm(0, 14, 0, 0));
        return m.page(b, false);
    }
    static Bitmap decode(File f) {
        BitmapFactory.Options o = new BitmapFactory.Options(); o.inJustDecodeBounds = true; BitmapFactory.decodeFile(f.getPath(), o);
        int s = 1; while (o.outWidth / s > 2048 || o.outHeight / s > 2048) s *= 2;
        o = new BitmapFactory.Options(); o.inSampleSize = s; return BitmapFactory.decodeFile(f.getPath(), o);
    }
    static String readText(File f) {
        try (InputStream in = new FileInputStream(f)) {
            byte[] b = new byte[(int) Math.min(f.length(), 200_000)]; int n = 0, r; while (n < b.length && (r = in.read(b, n, b.length - n)) > 0) n += r;
            int bin = 0; for (int i = 0; i < Math.min(n, 4000); i++) if (b[i] == 0) bin++;
            if (bin > 2) return "Binary file — use Share or Extract to open it in another app.";
            String s = new String(b, 0, n, "UTF-8");
            return f.length() > n ? s + "\n…" : s;
        } catch (IOException e) { return String.valueOf(e.getMessage()); }
    }
}
