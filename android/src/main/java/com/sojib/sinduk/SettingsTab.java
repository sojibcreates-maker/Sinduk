package com.sojib.sinduk;

import android.content.SharedPreferences;
import android.view.Gravity;
import android.view.View;
import android.widget.*;

import java.io.File;

/** Settings (mockup 05) and Developer page (mockup 06). */
final class SettingsTab {
    private SettingsTab() {}
    static String updateLine;

    static View build(final Main m) {
        final SharedPreferences p = Store.prefs(m);
        LinearLayout b = Ui.col(m);
        TextView h = Ui.t(m, L.t("Settings"), 26, 650, Th.tx); Ui.ls(h, -0.6f, 26); b.addView(h, Ui.lpm(4, 6, 4, 12));
        LinearLayout c = Ui.cardCol(m, 24); c.setPadding(Ui.dp(14), Ui.dp(14), Ui.dp(14), Ui.dp(14));
        LinearLayout tr = Ui.row(m); tr.addView(Ui.icon(m, "palette", 18, 1.8f, Th.acc));
        TextView tl = Ui.t(m, L.t("Theme"), 14, 600, Th.tx); LinearLayout.LayoutParams tlp = Ui.lp(Ui.W, Ui.W); tlp.leftMargin = Ui.dp(10); tr.addView(tl, tlp);
        c.addView(tr);
        c.addView(Ui.seg(m, new String[]{L.t("Light"), L.t("Dark"), L.t("System")}, new String[]{"sun", "moon", "smartphone"}, p.getInt("theme", 0), i -> {
            p.edit().putInt("theme", i).apply(); Th.apply(m); m.rebuild(); try { Widget.refresh(m); } catch (Throwable ignore) {}
        }), Ui.lpm(0, 10, 0, 0));
        LinearLayout lr = Ui.row(m); lr.addView(Ui.icon(m, "languages", 18, 1.8f, Th.acc));
        TextView ll = Ui.t(m, L.t("Language"), 14, 600, Th.tx); LinearLayout.LayoutParams llp = Ui.lpw(1); llp.leftMargin = Ui.dp(10); lr.addView(ll, llp);
        lr.addView(Ui.seg(m, new String[]{"English", "বাংলা"}, null, L.bn ? 1 : 0, i -> { p.edit().putString("lang", i == 1 ? "bn" : "en").apply(); L.apply(m); m.rebuild(); try { Widget.refresh(m); Widget.shortcuts(m); } catch (Throwable ignore) {} }), Ui.lp(Ui.dp(170), Ui.W));
        c.addView(lr, Ui.lpm(0, 14, 0, 0));
        b.addView(c);

        b.addView(HomeTab.section(m, L.t("Files"), null, null));
        LinearLayout f = Ui.cardCol(m, 24);
        si(m, f, "arrow-down-to-line", L.t("Extract to"), Store.pretty(m, Store.extractBase(m)), chev(m), "blue", v -> m.pickTree(u -> {
            File d = Tools.treeToFile(m, u);
            p.edit().putString("extractTo", d != null ? d.getAbsolutePath() : u.toString()).apply(); m.refreshTab();
        }));
        boolean all = Store.allFiles(m);
        TextView badge = all ? Ui.badge(m, L.t("Allowed"), Th.tone("okgreen")[0], Th.tone("okgreen")[1], 11, 8, 4, 8) : Ui.badge(m, L.t("Allow"), Th.acc, 0xFFFFFFFF, 11, 10, 5, 8);
        Ui.ls(badge, 0, 11);
        si(m, f, "hard-drive", L.t("All files access"), L.t("To open archives anywhere"), badge, "blue", v -> { if (!Store.allFiles(m)) m.requestAllFiles(); });
        final Ui.Toggle n = new Ui.Toggle(m, p.getBoolean("notif", true)); n.onChange = () -> p.edit().putBoolean("notif", n.on).apply();
        si(m, f, "bell", L.t("Progress notification"), L.t("Work continues in background"), n, "blue", null);
        final Ui.Toggle r = new Ui.Toggle(m, p.getBoolean("recentsOn", true)); r.onChange = () -> { p.edit().putBoolean("recentsOn", r.on).apply(); if (!r.on) Store.saveRecents(m, new java.util.ArrayList<>()); };
        si(m, f, "history", L.t("Remember recent archives"), null, r, "blue", null);
        final Ui.Toggle hid = new Ui.Toggle(m, p.getBoolean("showHidden", false)); hid.onChange = () -> p.edit().putBoolean("showHidden", hid.on).apply();
        si(m, f, "eye-off", L.t("Show hidden files"), L.t("Names that start with a dot"), hid, "blue", null);
        si(m, f, "languages", L.t("ZIP name encoding"), Tools.charsetLabel(p.getString("nameCharset", "auto")), chev(m), "blue", v -> Tools.encodingSheet(m, p.getString("nameCharset", "auto"), cs -> { p.edit().putString("nameCharset", cs).apply(); m.refreshTab(); }));
        b.addView(f);

        b.addView(HomeTab.section(m, L.t("Passwords"), null, null));
        LinearLayout pw = Ui.cardCol(m, 24);
        final Ui.Toggle rem = new Ui.Toggle(m, Vault.on(m)); rem.onChange = () -> p.edit().putBoolean("pwRemember", rem.on).apply();
        si(m, pw, "key-round", L.t("Remember passwords"), L.t("Encrypted with the Android Keystore"), rem, "blue", null);
        final Ui.Toggle au = new Ui.Toggle(m, Vault.auto(m)); au.onChange = () -> p.edit().putBoolean("pwAuto", au.on).apply();
        si(m, pw, "lock-open", L.t("Try saved passwords"), L.t("On every locked archive, before asking"), au, "blue", null);
        int saved = Vault.list(m).size();
        si(m, pw, "list", L.t("Saved passwords"), saved == 0 ? L.t("None yet") : L.f("%d saved", saved), chev(m), "blue", v -> PasswordsView.show(m));
        b.addView(pw);

        b.addView(HomeTab.section(m, L.t("Shortcuts"), null, null));
        LinearLayout sc = Ui.cardCol(m, 24);
        si(m, sc, "layers", L.t("Home screen widget"), L.t("Extract, Compress, Files and Find in one tap"), chev(m), "blue", v -> m.message(L.t("Home screen widget"), L.t("Touch and hold an empty spot on your home screen, tap Widgets, then drag Sinduk onto the screen. Touch and hold the Sinduk icon for quick shortcuts."), L.t("OK"), null));
        b.addView(sc);

        b.addView(HomeTab.section(m, L.t("About"), null, null));
        LinearLayout a = Ui.cardCol(m, 24);
        si(m, a, "refresh-cw", L.t("Check for updates"), updateLine != null ? updateLine : L.t("Version") + " " + BuildInfo.VERSION + " · " + L.t("up to date"), chev(m), "okgreen", v -> Updater.manual(m));
        si(m, a, "user", L.t("Developer"), "Md Sojib Hossain · " + L.t("links & support"), chev(m), "purple", v -> DevView.show(m));
        b.addView(a);
        return m.page(b, true);
    }
    static View chev(Main m) { return Ui.icon(m, "chevron-right", 18, 1.8f, Th.tx3); }

    static void si(Main m, LinearLayout card, String icon, String t, String s, View right, String tone, View.OnClickListener l) {
        LinearLayout r = Ui.row(m); r.setPadding(Ui.dp(14), Ui.dp(13), Ui.dp(14), Ui.dp(13));
        int[] tn = tone.equals("blue") ? new int[]{Th.accs, Th.acc} : Th.tone(tone);
        r.addView(Ui.tile(m, icon, 36, 12, tn[0], tn[1], 18, 1.8f));
        LinearLayout tt = Ui.col(m); tt.setPadding(Ui.dp(13), 0, Ui.dp(8), 0);
        tt.addView(Ui.t(m, t, 14, 560, Th.tx));
        if (s != null) { TextView st = Ui.ell(Ui.t(m, s, 12, 400, Th.tx2)); LinearLayout.LayoutParams p = Ui.lp(Ui.W, Ui.W); p.topMargin = Ui.dp(3); tt.addView(st, p); }
        r.addView(tt, Ui.lpw(1));
        r.addView(right);
        if (card.getChildCount() > 0) card.addView(HomeTab.divider(m));
        card.addView(r);
        if (l != null) Ui.click(r, 0, l);
    }
}

final class DevView implements Main.Screen {
    final Main m; DevView(Main m) { this.m = m; }
    static void show(Main m) { DevView d = new DevView(m); m.push(d.build(), d); }
    static final String REPO = "https://github.com/sojibcreates-maker/Sinduk";

    public View build() {
        LinearLayout b = Ui.col(m);
        LinearLayout top = Ui.row(m);
        top.addView(Ui.circleBtn(m, "chevron-left", 22, 1.8f, v -> m.onBackPressed()));
        TextView tt = Ui.t(m, L.t("Developer"), 17, 700, Th.tx); LinearLayout.LayoutParams tp = Ui.lp(Ui.W, Ui.W); tp.leftMargin = Ui.dp(10); top.addView(tt, tp);
        b.addView(top);
        // hero
        LinearLayout hero = Ui.col(m); hero.setBackground(new HomeTab.DropBg(28, true)); hero.setPadding(Ui.dp(18), Ui.dp(22), Ui.dp(18), Ui.dp(18));
        LinearLayout hr = Ui.row(m);
        TextView av = Ui.t(m, "SH", 22, 750, 0xFF0B5FC6); av.setGravity(Gravity.CENTER);
        av.setBackground(Ui.grad(0xFFFFFFFF, 0xFFDCE9FF, 31, android.graphics.drawable.GradientDrawable.Orientation.TL_BR));
        hr.addView(av, Ui.lp(Ui.dp(62), Ui.dp(62)));
        LinearLayout ht = Ui.col(m); ht.setPadding(Ui.dp(14), 0, 0, 0);
        TextView nm = Ui.t(m, L.bn ? "মো. সজীব হোসেন" : "Md Sojib Hossain", 19, 700, 0xFFFFFFFF); Ui.ls(nm, -0.2f, 19); ht.addView(nm);
        TextView mk = Ui.t(m, L.t("Maker of Sinduk"), 12.5f, 400, 0xD9FFFFFF); LinearLayout.LayoutParams mp = Ui.lp(Ui.W, Ui.W); mp.topMargin = Ui.dp(4); ht.addView(mk, mp);
        hr.addView(ht, Ui.lpw(1)); hero.addView(hr);
        LinearLayout bd = Ui.row(m);
        bd.addView(Ui.badge(m, L.t("Sinduk for Android") + " " + BuildInfo.VERSION, 0x2EFFFFFF, 0xFFFFFFFF, 11, 9, 5, 7));
        TextView b2 = Ui.badge(m, L.t("Open source · MIT"), 0x2EFFFFFF, 0xFFFFFFFF, 11, 9, 5, 7); LinearLayout.LayoutParams b2p = Ui.lp(Ui.W, Ui.W); b2p.leftMargin = Ui.dp(8); bd.addView(b2, b2p);
        hero.addView(bd, Ui.lpm(0, 16, 0, 0));
        b.addView(hero, Ui.lpm(0, 14, 0, 0));

        b.addView(HomeTab.section(m, L.t("Find me"), null, null));
        String[][] links = {
            {"facebook", "Facebook", "hossain.sojibs", "fb", "https://facebook.com/hossain.sojibs"},
            {"github", "GitHub", L.t("Projects & code"), "ink", "https://github.com/sojibcreates-maker"},
            {"globe", L.t("Website"), "sojib.is-a.dev", "teal", "https://sojib.is-a.dev"},
            {"mail", L.t("Email"), L.t("Write to me"), "rust", "mailto:sojibnothing3a@gmail.com?subject=Sinduk%20for%20Android"},
            {"bug", L.t("Report a bug"), L.t("GitHub issues"), "red", REPO + "/issues/new?labels=android&title=%5BAndroid%5D%20"},
            {"star", L.t("Rate Sinduk"), L.t("Star on GitHub"), "gold", REPO},
        };
        b.addView(grid(links));
        b.addView(HomeTab.section(m, L.t("Support Sinduk"), null, null));
        LinearLayout don = Ui.row(m);
        don.addView(donate("coffee", "Ko-fi", L.t("Buy a coffee"), 0xFFFF6A55, 0xFFE5484D, "https://ko-fi.com/sojibhossain"), new LinearLayout.LayoutParams(0, Ui.W, 1));
        LinearLayout.LayoutParams dp = new LinearLayout.LayoutParams(0, Ui.W, 1); dp.leftMargin = Ui.dp(10);
        don.addView(donate("heart", "SupportKori", L.t("From Bangladesh"), 0xFF16A34A, 0xFF0E7A50, "https://supportkori.com/sojib"), dp);
        b.addView(don);
        LinearLayout v = Ui.cardRow(m, 24); v.setPadding(Ui.dp(14), Ui.dp(12), Ui.dp(14), Ui.dp(12));
        int[] g = Th.tone("okgreen"); v.addView(Ui.tile(m, "refresh-cw", 36, 12, g[0], g[1], 18, 1.8f));
        LinearLayout vt = Ui.col(m); vt.setPadding(Ui.dp(12), 0, Ui.dp(8), 0);
        vt.addView(Ui.t(m, L.t("Version") + " " + BuildInfo.VERSION, 14, 600, Th.tx));
        TextView vs = Ui.t(m, L.t("7-Zip engine inside"), 12, 400, Th.tx2); LinearLayout.LayoutParams vsp = Ui.lp(Ui.W, Ui.W); vsp.topMargin = Ui.dp(3); vt.addView(vs, vsp);
        v.addView(vt, Ui.lpw(1));
        TextView cu = Ui.badge(m, L.t("Check updates"), Th.accs, Th.acc, 11.5f, 10, 6, 7); Ui.ls(cu, 0, 11.5f); v.addView(cu);
        Ui.click(cu, 7, x -> Updater.manual(m));
        b.addView(v, Ui.lpm(0, 12, 0, 0));
        TextView lic = Ui.t(m, L.t("7-Zip-JBinding (LGPL, 7-Zip by Igor Pavlov; unRAR restriction applies), Apache Commons Compress, XZ for Java, zip4j (Apache 2.0), zstd-jni (BSD). Icons: Lucide (ISC). Fonts: Inter, Tiro Bangla (OFL)."), 11, 400, Th.tx3);
        lic.setLineSpacing(Ui.dp(2), 1); b.addView(lic, Ui.lpm(6, 14, 6, 0));
        return m.page(b, false);
    }

    View grid(String[][] links) {
        LinearLayout g = Ui.col(m);
        for (int i = 0; i < links.length; i += 2) {
            LinearLayout r = Ui.row(m);
            for (int k = 0; k < 2 && i + k < links.length; k++) {
                final String[] l = links[i + k];
                LinearLayout t = Ui.cardRow(m, 20); t.setPadding(Ui.dp(10), Ui.dp(12), Ui.dp(10), Ui.dp(12));
                int[] tn = Th.tone(l[3]); t.addView(Ui.tile(m, l[0], 38, 13, tn[0], tn[1], 19, 1.8f));
                LinearLayout tt = Ui.col(m); tt.setPadding(Ui.dp(10), 0, 0, 0);
                tt.addView(Ui.ell(Ui.t(m, l[1], 14, 620, Th.tx)));
                TextView s = Ui.ell(Ui.t(m, l[2], 11.5f, 400, Th.tx2)); LinearLayout.LayoutParams sp = Ui.lp(Ui.W, Ui.W); sp.topMargin = Ui.dp(3); tt.addView(s, sp);
                t.addView(tt, Ui.lpw(1));
                Ui.click(t, 20, v -> m.openUrl(l[4]));
                LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, Ui.W, 1); if (k == 1) p.leftMargin = Ui.dp(10);
                r.addView(t, p);
            }
            LinearLayout.LayoutParams rp = Ui.lpm(0, i == 0 ? 0 : 10, 0, 0); g.addView(r, rp);
        }
        return g;
    }

    View donate(String icon, String title, String sub, int c1, int c2, final String url) {
        LinearLayout d = Ui.row(m); d.setBackground(Ui.grad(c1, c2, 22, android.graphics.drawable.GradientDrawable.Orientation.TL_BR)); d.setPadding(Ui.dp(14), Ui.dp(14), Ui.dp(14), Ui.dp(14));
        d.addView(Ui.tile(m, icon, 38, 13, 0x33FFFFFF, 0xFFFFFFFF, 19, 1.8f));
        LinearLayout tt = Ui.col(m); tt.setPadding(Ui.dp(10), 0, 0, 0);
        tt.addView(Ui.ell(Ui.t(m, title, 14, 650, 0xFFFFFFFF)));
        TextView s = Ui.ell(Ui.t(m, sub, 11.5f, 400, 0xE0FFFFFF)); LinearLayout.LayoutParams sp = Ui.lp(Ui.W, Ui.W); sp.topMargin = Ui.dp(3); tt.addView(s, sp);
        d.addView(tt, Ui.lpw(1));
        Ui.click(d, 22, v -> m.openUrl(url));
        return d;
    }
}

/** Saved passwords (Settings › Passwords). */
final class PasswordsView implements Main.Screen {
    final Main m; final java.util.Set<String> shown = new java.util.HashSet<>();
    PasswordsView(Main m) { this.m = m; }
    static void show(Main m) { PasswordsView v = new PasswordsView(m); m.push(v.build(), v); }
    public View build() {
        LinearLayout b = Ui.col(m);
        java.util.List<String> l = Vault.list(m);
        TextView clear = Ui.t(m, L.t("Delete all"), 13, 650, 0xFFC62828);
        Ui.click(clear, 8, v -> m.confirm(L.t("Delete all passwords?"), L.t("Saved passwords will be removed from this phone."), L.t("Delete"), true, () -> { Vault.clear(m); m.replaceTop(build(), this); }));
        LinearLayout top = m.topBar(L.t("Saved passwords"), L.t("Encrypted with the Android Keystore"));
        if (!l.isEmpty()) top.addView(clear);
        b.addView(top);
        LinearLayout c = Ui.cardCol(m, 24); c.setPadding(0, Ui.dp(2), 0, Ui.dp(2));
        for (final String pw : l) {
            if (c.getChildCount() > 0) c.addView(HomeTab.divider(m));
            LinearLayout r = Ui.row(m); r.setPadding(Ui.dp(14), Ui.dp(11), Ui.dp(10), Ui.dp(11));
            int[] t = Th.tone("violet"); r.addView(Ui.tile(m, "key-round", 38, 13, t[0], t[1], 19, 1.7f));
            boolean vis = shown.contains(pw);
            StringBuilder mask = new StringBuilder(); for (int i = 0; i < Math.min(12, pw.length()); i++) mask.append('•');
            TextView tv = Ui.ell(Ui.t(m, vis ? pw : mask.toString(), 14, 560, Th.tx)); LinearLayout.LayoutParams tp = Ui.lpw(1); tp.leftMargin = Ui.dp(13); r.addView(tv, tp);
            FrameLayout eye = Ui.tile(m, vis ? "eye-off" : "eye", 36, 18, 0, Th.tx2, 18, 1.8f); eye.setBackground(null);
            Ui.click(eye, 18, v -> { if (!shown.remove(pw)) shown.add(pw); m.replaceTop(build(), this); }); r.addView(eye);
            FrameLayout x = Ui.tile(m, "trash-2", 36, 18, 0, 0xFFC62828, 18, 1.8f); x.setBackground(null);
            Ui.click(x, 18, v -> { Vault.remove(m, pw); m.replaceTop(build(), this); }); r.addView(x);
            c.addView(r);
        }
        if (l.isEmpty()) {
            LinearLayout e = Ui.col(m); e.setGravity(Gravity.CENTER_HORIZONTAL); e.setPadding(Ui.dp(20), Ui.dp(26), Ui.dp(20), Ui.dp(26));
            int[] tn = Th.tone("violet"); e.addView(Ui.tile(m, "key-round", 52, 18, tn[0], tn[1], 26, 1.7f));
            e.addView(Ui.t(m, L.t("No saved passwords"), 15, 600, Th.tx), Ui.lpm(0, 12, 0, 0));
            TextView es = Ui.t(m, Vault.on(m) ? L.t("Passwords that open an archive are saved here") : L.t("Turn on Remember passwords in Settings"), 12.5f, 400, Th.tx2); es.setGravity(Gravity.CENTER); e.addView(es, Ui.lpm(0, 5, 0, 0));
            c.addView(e);
        }
        b.addView(c, Ui.lpm(0, 14, 0, 0));
        b.addView(Ui.btn(m, "plus", L.t("Add a password"), 1, 48, 14.5f, v -> m.prompt(L.t("Add a password"), L.t("Tried on locked archives"), "key-round", "", L.t("Save"), pw -> { Vault.add(m, pw); m.replaceTop(build(), this); })), Ui.lpm(0, 14, 0, 0));
        TextView note = Ui.t(m, L.t("The key lives in this phone's secure hardware. Passwords never leave the phone and are not backed up."), 12, 400, Th.tx2);
        note.setLineSpacing(Ui.dp(2), 1); b.addView(note, Ui.lpm(6, 14, 6, 0));
        return m.page(b, false);
    }
}
