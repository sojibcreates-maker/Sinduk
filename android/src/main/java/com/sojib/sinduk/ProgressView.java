package com.sojib.sinduk;

import android.view.Gravity;
import android.view.View;
import android.widget.*;

import java.io.File;
import java.util.List;

/** Live progress screen (mockup 04). The work runs in JobService; this only watches it. */
final class ProgressView implements Main.Screen {
    final Main m; final Job j;
    Ui.Ring ring; TextView pct, files, speed, remain, elapsed, title, sub, name, where, err; LinearLayout lines, buttons; boolean alive;
    int lastState = -1;

    ProgressView(Main m, Job j) { this.m = m; this.j = j; }
    static void show(Main m, Job j) { ProgressView p = new ProgressView(m, j); m.push(p.build(), p); }

    @Override public View build() {
        LinearLayout b = Ui.col(m);
        LinearLayout top = m.topBar(j.verb(), L.t("Keeps running in the background"));
        title = (TextView) ((LinearLayout) top.getChildAt(1)).getChildAt(0);
        sub = (TextView) ((LinearLayout) top.getChildAt(1)).getChildAt(1);
        title.setTextSize(android.util.TypedValue.COMPLEX_UNIT_DIP, 16 * Ui.FS); Ui.font(title, 650);
        b.addView(top);
        LinearLayout card = Ui.cardCol(m, 24); card.setPadding(Ui.dp(18), Ui.dp(16), Ui.dp(18), Ui.dp(16));
        FrameLayout rf = Ui.frame(m);
        ring = new Ui.Ring(m); rf.addView(ring, new FrameLayout.LayoutParams(Ui.M, Ui.M));
        LinearLayout c = Ui.col(m); c.setGravity(Gravity.CENTER);
        LinearLayout pr = Ui.row(m); pr.setGravity(Gravity.BOTTOM);
        pct = Ui.t(m, "0", 42, 700, Th.tx); Ui.ls(pct, -1.5f, 42); pr.addView(pct);
        TextView ps = Ui.t(m, "%", 22, 700, Th.tx2); ps.setPadding(0, 0, 0, Ui.dp(4)); pr.addView(ps);
        c.addView(pr);
        files = Ui.t(m, "", 12, 400, Th.tx2); LinearLayout.LayoutParams fp = Ui.lp(Ui.W, Ui.W); fp.topMargin = Ui.dp(4); c.addView(files, fp);
        rf.addView(c, new FrameLayout.LayoutParams(Ui.M, Ui.M));
        LinearLayout.LayoutParams rp = Ui.lp(Ui.dp(170), Ui.dp(170)); rp.gravity = Gravity.CENTER_HORIZONTAL; card.addView(rf, rp);
        name = Ui.ell(Ui.t(m, j.title, 16, 650, Th.tx)); name.setGravity(Gravity.CENTER); card.addView(name, Ui.lpm(0, 14, 0, 0));
        where = Ui.ell(Ui.t(m, (j.type == Job.TEST || j.type == Job.DELETE || j.type == Job.EDIT ? "" : L.t("to") + " ") + (j.where == null ? "" : j.where), 12.5f, 400, Th.tx2)); where.setGravity(Gravity.CENTER); card.addView(where, Ui.lpm(0, 5, 0, 0));
        LinearLayout st = Ui.row(m); st.setBackground(Ui.round(Th.bg, 18)); st.setPadding(Ui.dp(4), Ui.dp(12), Ui.dp(4), Ui.dp(12));
        speed = kv(st, L.t("Speed")); st.addView(Ui.vline(m, 30)); remain = kv(st, L.t("Remaining")); st.addView(Ui.vline(m, 30)); elapsed = kv(st, L.t("Elapsed"));
        card.addView(st, Ui.lpm(0, 16, 0, 0));
        lines = Ui.col(m); card.addView(lines, Ui.lpm(0, 8, 0, 0));
        err = Ui.t(m, "", 12.5f, 500, 0xFFC62828); err.setVisibility(View.GONE); card.addView(err, Ui.lpm(0, 8, 0, 0));
        buttons = Ui.row(m); card.addView(buttons, Ui.lpm(0, 14, 0, 0));
        b.addView(card, Ui.lpm(0, 12, 0, 0));
        ScrollView s = m.page(b, false);
        alive = true; tick();
        return s;
    }
    TextView kv(LinearLayout st, String k) {
        LinearLayout c = Ui.col(m); c.setGravity(Gravity.CENTER_HORIZONTAL);
        TextView v = Ui.t(m, "—", 16, 700, Th.tx); c.addView(v);
        TextView kt = Ui.t(m, k, 11.5f, 400, Th.tx2); LinearLayout.LayoutParams p = Ui.lp(Ui.W, Ui.W); p.topMargin = Ui.dp(5); c.addView(kt, p);
        st.addView(c, Ui.lpw(1)); return v;
    }

    void tick() {
        if (!alive) return;
        update();
        if (!j.finished()) m.ui.postDelayed(this::tick, 250);
    }

    void update() {
        float f = j.fraction();
        ring.set(f);
        pct.setText(String.valueOf(Math.round(f * 100)));
        int done = Math.min(j.filesDone, j.filesTotal);
        files.setText(j.filesTotal > 0 ? L.f("%d of %d files", done, j.filesTotal) : Engine.human(j.done)); Ui.font(files, 400);
        long sp = j.speed(); speed.setText(sp > 0 ? Engine.human(sp) + "/s" : "—");
        long r = j.remainingMs(); remain.setText(j.finished() ? "0:00" : r >= 0 ? Fmt.clock(r) : "—");
        elapsed.setText(Fmt.clock(j.elapsedMs()));
        // lines
        lines.removeAllViews();
        List<Object[]> vis = j.visibleLines();
        for (int i = 0; i < vis.size(); i++) {
            Object[] l = vis.get(i);
            String path = (String) l[0]; long size = (Long) l[1]; int state = (Integer) l[2]; long fd = (Long) l[3];
            LinearLayout row = Ui.row(m); row.setPadding(0, Ui.dp(9), 0, Ui.dp(9));
            String nm = path.substring(path.lastIndexOf('/') + 1);
            String[] k = Fmt.kind(nm, false, false); int[] t = Th.tone(k[1]);
            row.addView(Ui.icon(m, k[0], 18, 1.7f, t[1]));
            TextView n = Ui.ell(Ui.t(m, nm, 13, 550, Th.tx)); LinearLayout.LayoutParams np = Ui.lpw(1); np.leftMargin = Ui.dp(10); np.rightMargin = Ui.dp(10); row.addView(n, np);
            row.addView(Ui.t(m, Engine.human(size), 12, 400, Th.tx2));
            View right;
            if (state == 1) right = Ui.icon(m, "circle-check-big", 17, 2, Th.dark ? 0xFF5BC883 : 0xFF15803D);
            else if (state == 2) right = Ui.icon(m, "circle-x", 17, 2, 0xFFC62828);
            else if (state == 0) right = Ui.t(m, (size > 0 ? Math.min(99, Math.round(fd * 100.0 / size)) : 0) + "%", 12, 650, Th.acc);
            else right = Ui.t(m, L.t("Waiting"), 12, 400, Th.tx3);
            LinearLayout.LayoutParams rp = Ui.lp(Ui.W, Ui.W); rp.leftMargin = Ui.dp(10); row.addView(right, rp);
            if (i > 0) lines.addView(HomeTab.divider(m));
            lines.addView(row);
        }
        if (j.state != lastState) { lastState = j.state; drawButtons(); }
    }

    void drawButtons() {
        buttons.removeAllViews();
        if (!j.finished()) {
            boolean paused = j.state == Job.PAUSED;
            title.setText(paused ? L.t("Paused") : j.state == Job.QUEUED ? L.t("Waiting in queue") : j.verb()); Ui.font(title, 650);
            LinearLayout p = Ui.btn(m, paused ? "play" : "pause", L.t(paused ? "Resume" : "Pause"), 1, 44, 14, v -> { j.pause(j.state != Job.PAUSED); JobService.fire(); lastState = -1; update(); });
            buttons.addView(p, new LinearLayout.LayoutParams(0, Ui.dp(44), 1));
            LinearLayout c = Ui.btn(m, "x", L.t("Cancel"), 2, 44, 14, v -> j.cancelNow());
            LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(0, Ui.dp(44), 1); cp.leftMargin = Ui.dp(10); buttons.addView(c, cp);
            return;
        }
        boolean ok = j.state == Job.DONE;
        ring.color2 = ok ? (Th.dark ? 0xFF5BC883 : 0xFF16A34A) : j.state == Job.CANCELLED ? Th.tx3 : 0xFFDC2626;
        ring.set(1); pct.setText(ok ? "100" : String.valueOf(Math.round(j.fraction() * 100)));
        String head = ok ? (j.type == Job.TEST ? L.t("No errors found") : L.t("Done")) : L.t(j.state == Job.CANCELLED ? "Cancelled" : "Failed");
        title.setText(head); Ui.font(title, 650);
        sub.setText(ok && j.result != null ? resultLine() : j.state == Job.CANCELLED ? "" : L.t("Failed")); Ui.font(sub, 400);
        if (j.error != null && !ok) { Ui.setText(err, L.err(j.error), 500); err.setVisibility(View.VISIBLE); }
        if (ok && j.outDir != null && j.type != Job.TEST && j.type != Job.EDIT) {
            LinearLayout o = Ui.btn(m, "folder-open", L.t("Open folder"), 1, 44, 14, v -> openFolder());
            buttons.addView(o, new LinearLayout.LayoutParams(0, Ui.dp(44), 1));
        }
        LinearLayout d = Ui.btn(m, "check", L.t("Done"), 0, 44, 14, v -> m.onBackPressed());
        LinearLayout.LayoutParams dp = new LinearLayout.LayoutParams(0, Ui.dp(44), 1); if (buttons.getChildCount() > 0) dp.leftMargin = Ui.dp(10); buttons.addView(d, dp);
    }
    String resultLine() {
        Engine.Result r = j.result;
        switch (j.type) {
            case Job.TEST: return L.f("%d files OK", r.ok);
            case Job.EXTRACT: return L.f("%d files", r.ok) + (r.skipped > 0 ? " · " + L.f("%d skipped", r.skipped) : "") + " · " + Engine.human(r.bytes);
            case Job.REPAIR: return L.f("%d files saved", r.ok) + (j.repairFailed > 0 ? " · " + L.f("%d damaged", j.repairFailed) : "");
            case Job.COPY: case Job.MOVE: return L.f("%d files", r.ok) + (r.skipped > 0 ? " · " + L.f("%d skipped", r.skipped) : "") + " · " + Engine.human(r.bytes);
            case Job.DELETE: return L.f("%d files", r.ok);
            case Job.EDIT: return j.title + " · " + Engine.human(r.bytes);
            default: return (r.outputs.size() > 1 ? L.f("%d volumes", r.outputs.size()) + " · " : "") + Engine.human(r.bytes);
        }
    }
    void openFolder() {
        File d = j.outDir; if (d == null) return;
        if (d.isFile()) d = d.getParentFile();
        m.closeAll();
        if (m.browse == null) m.browse = new BrowseTab(m);
        m.browse.dir = d; m.showTab(1);
    }

    @Override public void closed() { alive = false; }
}
