package com.sojib.sinduk;

import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.*;

import java.util.Calendar;
import java.util.List;

/** Home (mockup 01 / 07). */
final class HomeTab {
    private HomeTab() {}
    static Store.Usage usage; static long usageAt;

    static View build(final Main m) {
        LinearLayout b = Ui.col(m);
        // header
        LinearLayout h = Ui.row(m);
        ImageView logo = new ImageView(m); logo.setImageResource(R.drawable.logo);
        h.addView(logo, Ui.lp(Ui.dp(36), Ui.dp(36)));
        LinearLayout tt = Ui.col(m); tt.setPadding(Ui.dp(10), 0, 0, 0);
        TextView name = Ui.t(m, "Sinduk", 19, 700, Th.tx); Ui.ls(name, -0.3f, 19); tt.addView(name);
        TextView bn = Ui.t(m, "সিন্দুক আর্কাইভার", 12.5f, 400, Th.tx2); LinearLayout.LayoutParams bp = Ui.lp(Ui.W, Ui.W); bp.topMargin = Ui.dp(1); tt.addView(bn, bp);
        h.addView(tt, Ui.lpw(1));
        h.addView(Ui.circleBtn(m, "search", 19, 1.8f, v -> FindView.show(m)), Ui.lp(Ui.dp(40), Ui.dp(40)));
        LinearLayout.LayoutParams sp = Ui.lp(Ui.dp(40), Ui.dp(40)); sp.leftMargin = Ui.dp(8);
        h.addView(Ui.circleBtn(m, "bell", 19, 1.8f, v -> ActivityView.show(m)), sp);
        b.addView(h);

        // greeting
        LinearLayout g = Ui.col(m);
        int hr = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
        String gr = hr < 5 ? "Good night" : hr < 12 ? "Good morning" : hr < 17 ? "Good afternoon" : hr < 22 ? "Good evening" : "Good night";
        TextView h1 = Ui.t(m, L.t(gr), 26, 650, Th.tx); Ui.ls(h1, -0.6f, 26); g.addView(h1);
        TextView sub = Ui.t(m, L.t("RAR, ZIP, 7z, TAR, ISO and 30+ formats"), 13, 400, Th.tx2); LinearLayout.LayoutParams subp = Ui.lp(Ui.W, Ui.W); subp.topMargin = Ui.dp(5); g.addView(sub, subp);
        b.addView(g, Ui.lpm(4, 12, 4, 12));

        // blue drop card
        LinearLayout drop = Ui.col(m);
        drop.setBackground(new DropBg());
        drop.setPadding(Ui.dp(16), Ui.dp(16), Ui.dp(16), Ui.dp(16));
        LinearLayout inner = Ui.row(m);
        GradientDrawable dash = new GradientDrawable(); dash.setCornerRadius(Ui.dp(20)); dash.setStroke(Math.max(1, Ui.dp(1.5f)), 0x73FFFFFF, Ui.dp(4.5f), Ui.dp(3f));
        inner.setBackground(dash); inner.setPadding(Ui.dp(14), Ui.dp(13), Ui.dp(14), Ui.dp(13));
        inner.addView(Ui.tile(m, "file-up", 48, 16, 0x2EFFFFFF, 0xFFFFFFFF, 24, 1.7f));
        LinearLayout it = Ui.col(m); it.setPadding(Ui.dp(14), 0, 0, 0);
        it.addView(Ui.t(m, L.t("Open or compress files"), 16, 650, 0xFFFFFFFF));
        TextView isub = Ui.t(m, L.t("Archives open, files get packed"), 12.5f, 400, 0xD9FFFFFF); LinearLayout.LayoutParams ip = Ui.lp(Ui.W, Ui.W); ip.topMargin = Ui.dp(4); it.addView(isub, ip);
        inner.addView(it, Ui.lpw(1));
        drop.addView(inner);
        LinearLayout btns = Ui.row(m);
        LinearLayout pick = Ui.btn(m, "folder-open", L.t("Pick files"), 3, 40, 13.5f, v -> m.pickFiles());
        pick.setPadding(Ui.dp(16), 0, Ui.dp(16), 0);
        btns.addView(pick, Ui.lp(Ui.W, Ui.dp(40)));
        LinearLayout brw = Ui.btn(m, "hard-drive", L.t("Browse storage"), 4, 40, 13.5f, v -> m.showTab(1));
        brw.setPadding(Ui.dp(14), 0, Ui.dp(14), 0);
        LinearLayout.LayoutParams bwp = Ui.lp(Ui.W, Ui.dp(40)); bwp.leftMargin = Ui.dp(8); btns.addView(brw, bwp);
        LinearLayout.LayoutParams btp = Ui.lpm(0, 12, 0, 0); drop.addView(btns, btp);
        b.addView(drop);

        // quick actions
        LinearLayout qa = Ui.cardRow(m, 24); qa.setPadding(Ui.dp(6), Ui.dp(2), Ui.dp(6), Ui.dp(2));
        String[][] acts = {{"arrow-down-to-line", "Extract", "blue"}, {"archive", "Compress", "green"}, {"shield-check", "Test", "orange"}, {"refresh-cw", "Convert", "violet"}};
        for (final String[] a : acts) {
            LinearLayout q = Ui.col(m); q.setGravity(Gravity.CENTER_HORIZONTAL); q.setPadding(0, Ui.dp(12), 0, Ui.dp(10));
            int[] tone = Th.tone(a[2]);
            q.addView(Ui.tile(m, a[0], 42, 14, tone[0], tone[1], 21, 1.7f));
            TextView ql = Ui.t(m, L.t(a[1]), 12.5f, 560, Th.tx); LinearLayout.LayoutParams qp = Ui.lp(Ui.W, Ui.W); qp.topMargin = Ui.dp(8); q.addView(ql, qp);
            qa.addView(q, Ui.lpw(1));
            Ui.click(q, 18, v -> quick(m, a[1]));
        }
        b.addView(qa, Ui.lpm(0, 12, 0, 0));

        // recents
        List<Store.Recent> rec = Store.recents(m);
        b.addView(section(m, L.t("Recent archives"), rec.size() > 2 ? L.t("See all") : null, v -> RecentsView.show(m)));
        LinearLayout rc = Ui.cardCol(m, 24); rc.setPadding(0, Ui.dp(2), 0, Ui.dp(2));
        if (rec.isEmpty()) {
            LinearLayout e = Ui.row(m); e.setPadding(Ui.dp(14), Ui.dp(14), Ui.dp(14), Ui.dp(14));
            int[] t = Th.tone("blue"); e.addView(Ui.tile(m, "history", 42, 14, t[0], t[1], 20, 1.7f));
            LinearLayout et = Ui.col(m); et.setPadding(Ui.dp(13), 0, 0, 0);
            et.addView(Ui.t(m, L.t("No recent archives yet"), 14, 560, Th.tx));
            TextView es = Ui.t(m, L.t("Archives you open show up here"), 12, 400, Th.tx2); LinearLayout.LayoutParams ep = Ui.lp(Ui.W, Ui.W); ep.topMargin = Ui.dp(3); et.addView(es, ep);
            e.addView(et, Ui.lpw(1)); rc.addView(e);
        }
        for (int i = 0; i < Math.min(2, rec.size()); i++) {
            if (i > 0) rc.addView(divider(m));
            rc.addView(recentRow(m, rec.get(i)));
        }
        b.addView(rc);

        // storage
        b.addView(storageCard(m), Ui.lpm(0, 12, 0, 0));
        return m.page(b, true);
    }

    static View divider(Context c) { View d = new View(c); d.setBackgroundColor(Th.ln); d.setLayoutParams(new LinearLayout.LayoutParams(Ui.M, Math.max(1, Ui.dp(1)))); return d; }

    static LinearLayout section(Main m, String title, String link, View.OnClickListener l) {
        LinearLayout s = Ui.row(m);
        TextView t = Ui.t(m, title, 13, 600, Th.tx2); Ui.ls(t, 0.1f, 13); s.addView(t, Ui.lpw(1));
        if (link != null) { TextView a = Ui.t(m, link, 12.5f, 600, Th.acc); s.addView(a); Ui.click(a, 8, l); }
        s.setLayoutParams(Ui.lpm(4, 16, 4, 10));
        return s;
    }

    static View recentRow(final Main m, final Store.Recent r) {
        LinearLayout row = Ui.row(m); row.setPadding(Ui.dp(14), Ui.dp(12), Ui.dp(14), Ui.dp(12));
        int[] t = Th.tone(Fmt.archiveTone(r.format));
        row.addView(Ui.tile(m, "file-archive", 42, 14, t[0], t[1], 20, 1.7f));
        LinearLayout tt = Ui.col(m); tt.setPadding(Ui.dp(13), 0, Ui.dp(8), 0);
        tt.addView(Ui.ell(Ui.t(m, r.name, 14, 560, Th.tx)));
        String meta = Engine.human(r.size) + " · " + L.f("%d files", r.files) + (r.locked ? " · " + L.t("locked") : "");
        TextView s = Ui.ell(Ui.t(m, meta, 12, 400, Th.tx2)); LinearLayout.LayoutParams sp = Ui.lp(Ui.W, Ui.W); sp.topMargin = Ui.dp(3); tt.addView(s, sp);
        row.addView(tt, Ui.lpw(1));
        LinearLayout right = Ui.col(m); right.setGravity(Gravity.END);
        right.addView(Ui.badge(m, r.format, t[0], t[1], 10, 7, 3, 7));
        TextView w = Ui.t(m, Store.ago(r.time), 11, 400, Th.tx2); LinearLayout.LayoutParams wp = Ui.lp(Ui.W, Ui.W); wp.topMargin = Ui.dp(6); right.addView(w, wp);
        row.addView(right);
        Ui.click(row, 0, v -> m.openKey(r.key));
        return row;
    }

    static View storageCard(final Main m) {
        LinearLayout c = Ui.cardCol(m, 24); c.setPadding(Ui.dp(16), Ui.dp(13), Ui.dp(16), Ui.dp(13));
        LinearLayout r = Ui.row(m);
        r.addView(Ui.tile(m, "smartphone", 38, 12, Th.accs, Th.acc, 19, 1.7f));
        LinearLayout tt = Ui.col(m); tt.setPadding(Ui.dp(12), 0, 0, 0);
        tt.addView(Ui.t(m, L.t("Internal storage"), 14, 600, Th.tx));
        final TextView used = Ui.t(m, "…", 12, 400, Th.tx2); LinearLayout.LayoutParams up = Ui.lp(Ui.W, Ui.W); up.topMargin = Ui.dp(3); tt.addView(used, up);
        r.addView(tt, Ui.lpw(1));
        final TextView pct = Ui.t(m, "", 15, 700, Th.tx); r.addView(pct);
        c.addView(r);
        final Ui.Bar bar = new Ui.Bar(m, 8); c.addView(bar, Ui.lpm(0, 10, 0, 0));
        final LinearLayout legend = Ui.row(m); c.addView(legend, Ui.lpm(0, 10, 0, 0));
        Runnable fill = () -> {
            Store.Usage u = usage; if (u == null || u.total <= 0) return;
            used.setText(Engine.human(u.used) + (L.bn ? " ব্যবহৃত, মোট " : " used of ") + Engine.human(u.total));
            pct.setText(Math.round(u.used * 100.0 / u.total) + "%");
            legend.removeAllViews();
            int violet = 0xFF8B5CF6, amber = 0xFFF59E0B;
            if (u.media >= 0 && u.archives >= 0) {
                long other = Math.max(0, u.used - u.media - u.archives);
                bar.stack(new float[]{u.media / (float) u.total, u.archives / (float) u.total, other / (float) u.total}, new int[]{Th.acc, violet, amber});
                dot(m, legend, Th.acc, L.t("Media"));
                dot(m, legend, violet, L.t("Archives") + " " + Engine.human(u.archives));
                dot(m, legend, amber, L.t("Other"));
            } else {
                bar.stack(new float[]{u.used / (float) u.total}, new int[]{Th.acc});
                dot(m, legend, Th.acc, Engine.human(u.total - u.used) + (L.bn ? " খালি" : " free"));
            }
        };
        if (usage != null) fill.run();
        if (usage == null || System.currentTimeMillis() - usageAt > 60000) {
            new Thread(() -> { Store.Usage u = Store.usage(m); usage = u; usageAt = System.currentTimeMillis(); m.ui.post(fill); }).start();
        }
        return c;
    }
    static void dot(Context c, LinearLayout l, int color, String s) {
        LinearLayout d = Ui.row(c);
        View v = new View(c); v.setBackground(Ui.round(color, 4)); d.addView(v, Ui.lp(Ui.dp(8), Ui.dp(8)));
        TextView t = Ui.t(c, s, 11.5f, 400, Th.tx2); LinearLayout.LayoutParams p = Ui.lp(Ui.W, Ui.W); p.leftMargin = Ui.dp(5); d.addView(t, p);
        LinearLayout.LayoutParams dp = Ui.lp(Ui.W, Ui.W); if (l.getChildCount() > 0) dp.leftMargin = Ui.dp(14); l.addView(d, dp);
    }

    static void quick(final Main m, String what) {
        switch (what) {
            case "Extract": m.pickArchive(u -> Tools.extractWhole(m, u, null)); break;
            case "Compress": m.showTab(2); m.pickFiles(); break;
            case "Test": m.pickArchive(u -> Tools.test(m, u, null, null)); break;
            default: m.pickArchive(u -> Tools.convert(m, u, null)); break;
        }
    }

    /** Gradient card with glow and coloured shadow (the mockup's .drop / .hero). */
    static final class DropBg extends Drawable {
        final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG), sh = new Paint(Paint.ANTI_ALIAS_FLAG);
        final float r; final int[] cols; final float[] stops; final boolean hero;
        DropBg() { this(28, false); }
        DropBg(float radius, boolean hero) {
            r = Ui.dp(radius); this.hero = hero;
            if (Th.dark) { cols = new int[]{0xFF2563C9, 0xFF1A4A9A, 0xFF143A7A}; stops = new float[]{0, .6f, 1}; }
            else { cols = hero ? new int[]{0xFF1F78E6, 0xFF0B5FC6, 0xFF0A4796} : new int[]{0xFF1F78E6, 0xFF0B5FC6, 0xFF0A4FA8}; stops = new float[]{0, .55f, 1}; }
        }
        @Override public void draw(Canvas c) {
            RectF f = new RectF(getBounds());
            if (!Th.dark) { sh.setColor(0xFF0B5FC6); sh.setShadowLayer(Ui.dp(15), 0, Ui.dp(14), hero ? 0x400B5FC6 : 0x470B5FC6); c.drawRoundRect(f, r, r, sh); }
            float d = (float) Math.hypot(f.width(), f.height());
            p.setShader(new LinearGradient(f.left, f.top, f.left + d * 0.7071f, f.top + d * 0.7071f * (hero ? 1.19f : 1f), cols, stops, Shader.TileMode.CLAMP));
            c.drawRoundRect(f, r, r, p);
            c.save(); Path clip = new Path(); clip.addRoundRect(f, r, r, Path.Direction.CW); c.clipPath(clip);
            float gr = Ui.dp(hero ? 100 : 95), cx = f.right + Ui.dp(hero ? 50 : 40) - gr, cy = f.top - Ui.dp(hero ? 60 : 50) + gr;
            p.setShader(new RadialGradient(cx, cy, gr, new int[]{0x38FFFFFF, 0x00FFFFFF}, new float[]{0, .7f}, Shader.TileMode.CLAMP));
            c.drawCircle(cx, cy, gr, p); p.setShader(null);
            c.restore();
        }
        @Override public void setAlpha(int a) {} @Override public void setColorFilter(ColorFilter cf) {} @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }
}
