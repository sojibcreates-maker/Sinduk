package com.sojib.sinduk;

import android.Manifest;
import android.app.Activity;
import android.content.ClipData;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.*;
import android.view.animation.DecelerateInterpolator;
import android.widget.*;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

/** Single activity: five tabs, full-screen overlays (archive, progress, developer...) and bottom sheets. */
public class Main extends Activity {
    static final int REQ_PICK_FILES = 1, REQ_PICK_ARCHIVE = 2, REQ_TREE = 3, REQ_PERM = 4, REQ_ALLFILES = 5, REQ_PICK_FOLDER_FILES = 6, REQ_PICK_ANY = 7;
    final Handler ui = new Handler(Looper.getMainLooper());
    /** Screenshot tests turn these off: no animations, fixed insets. */
    static boolean anim = true, lockInsets = false;
    FrameLayout root, content, overlays, sheets;
    LinearLayout nav;
    int tab = 0;
    final ArrayList<View> stack = new ArrayList<>();
    final ArrayList<Runnable> sheetClosers = new ArrayList<>();
    View tabView;
    /** Items waiting on the Create tab. */
    final List<Engine.Item> picked = new ArrayList<>();
    final List<String> pickedFrom = new ArrayList<>();
    final List<Uri> pickedUris = new ArrayList<>();
    final List<File> pickedFiles = new ArrayList<>();
    BrowseTab browse;
    java.util.function.Consumer<Uri> archivePicked; // tool waiting for an archive
    java.util.function.Consumer<Uri> treePicked;
    java.util.function.Consumer<List<Uri>> anyPicked;
    Runnable jobListener = this::onJobChange;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        Th.apply(this); L.apply(this); Ui.init(this);
        JobService.channels(this);
        Window w = getWindow();
        w.setStatusBarColor(0); w.setNavigationBarColor(0);
        if (Build.VERSION.SDK_INT >= 28) w.getAttributes().layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
        build();
        JobService.listeners.add(jobListener);
        handle(getIntent());
        ui.postDelayed(() -> Updater.autoCheck(this), 1500);
        ui.postDelayed(() -> { try { Widget.shortcuts(this); Widget.refresh(this); } catch (Throwable ignore) {} }, 800);
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != 0 && !Store.prefs(this).getBoolean("askedNotif", false)) {
            Store.prefs(this).edit().putBoolean("askedNotif", true).apply();
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 9);
        }
    }
    @Override protected void onDestroy() { JobService.listeners.remove(jobListener); super.onDestroy(); }
    @Override public void onConfigurationChanged(android.content.res.Configuration c) {
        super.onConfigurationChanged(c);
        boolean was = Th.dark; Th.apply(this); Ui.init(this);
        if (was != Th.dark) rebuild(); else refreshTab();
    }
    @Override protected void onNewIntent(Intent i) { super.onNewIntent(i); handle(i); }
    @Override protected void onResume() {
        super.onResume();
        if (stack.isEmpty() && (tab == 0 || tab == 1 || tab == 4)) refreshTab();
        if (!stack.isEmpty()) { Object t = stack.get(stack.size() - 1).getTag(); if (t instanceof Screen) ((Screen) t).resumed(); }
    }

    void systemBars() {
        int f = View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION;
        if (!Th.dark) { f |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR; if (Build.VERSION.SDK_INT >= 26) f |= View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR; }
        getWindow().getDecorView().setSystemUiVisibility(f);
    }

    void build() {
        systemBars();
        root = Ui.frame(this);
        root.setBackground(new Ui.GlowBg());
        content = Ui.frame(this);
        root.addView(content, new FrameLayout.LayoutParams(Ui.M, Ui.M));
        nav = buildNav();
        root.addView(nav, new FrameLayout.LayoutParams(Ui.M, Ui.W, Gravity.BOTTOM));
        overlays = Ui.frame(this); root.addView(overlays, new FrameLayout.LayoutParams(Ui.M, Ui.M));
        sheets = Ui.frame(this); root.addView(sheets, new FrameLayout.LayoutParams(Ui.M, Ui.M));
        root.setOnApplyWindowInsetsListener((v, in) -> {
            if (lockInsets) return in;
            int t = in.getSystemWindowInsetTop(), bo = in.getSystemWindowInsetBottom();
            if (t != Ui.topInset || bo != Ui.bottomInset) { Ui.topInset = t; Ui.bottomInset = bo; ui.post(this::rebuild); }
            return in;
        });
        setContentView(root);
        showTab(tab);
    }

    /** Rebuilds everything (theme, language or insets changed). Keeps tab and overlays that can rebuild. */
    void rebuild() {
        List<View> keep = new ArrayList<>(stack);
        root.removeAllViews();
        stack.clear(); sheetClosers.clear();
        content = Ui.frame(this); root.addView(content, new FrameLayout.LayoutParams(Ui.M, Ui.M));
        root.setBackground(new Ui.GlowBg());
        nav = buildNav(); root.addView(nav, new FrameLayout.LayoutParams(Ui.M, Ui.W, Gravity.BOTTOM));
        overlays = Ui.frame(this); root.addView(overlays, new FrameLayout.LayoutParams(Ui.M, Ui.M));
        sheets = Ui.frame(this); root.addView(sheets, new FrameLayout.LayoutParams(Ui.M, Ui.M));
        systemBars();
        showTab(tab);
        for (View v : keep) { Object t = v.getTag(); if (t instanceof Screen) push(((Screen) t).build(), (Screen) t); }
    }
    /** A full-screen overlay that can rebuild itself. */
    interface Screen { View build(); default void closed() {} default boolean back() { return false; } default void resumed() {} }

    // ------------------------------------------------------------ nav
    static final String[] NAV_ICONS = {"house", "folder-open", "file-plus-2", "wrench", "settings"};
    static final String[] NAV_LABELS = {"Home", "Browse", "Create", "Tools", "Settings"};

    LinearLayout buildNav() {
        LinearLayout n = Ui.row(this);
        n.setGravity(Gravity.TOP);
        n.setBackground(new android.graphics.drawable.Drawable() {
            final android.graphics.Paint p = new android.graphics.Paint();
            public void draw(android.graphics.Canvas c) { p.setColor(Th.nav); c.drawRect(getBounds(), p); p.setColor(Th.ln); c.drawRect(0, 0, getBounds().width(), Math.max(1, Ui.dp(1)), p); }
            public void setAlpha(int a) {} public void setColorFilter(android.graphics.ColorFilter f) {} public int getOpacity() { return android.graphics.PixelFormat.TRANSLUCENT; }
        });
        n.setPadding(0, Ui.dp(10), 0, Math.max(Ui.dp(14), Ui.bottomInset + Ui.dp(8)));
        n.setClickable(true);
        for (int i = 0; i < 5; i++) {
            final int k = i; boolean on = i == tab;
            LinearLayout it = Ui.col(this); it.setGravity(Gravity.CENTER_HORIZONTAL);
            FrameLayout pill = Ui.frame(this);
            if (on) pill.setBackground(Ui.round(Th.accs, 15));
            pill.addView(Ui.icon(this, NAV_ICONS[i], 21, on ? 2f : 1.7f, on ? Th.acc : Th.tx2), new FrameLayout.LayoutParams(Ui.W, Ui.W, Gravity.CENTER));
            it.addView(pill, new LinearLayout.LayoutParams(Ui.dp(56), Ui.dp(30)));
            TextView tv = Ui.t(this, L.t(NAV_LABELS[i]), 11.5f, on ? 650 : 500, on ? Th.tx : Th.tx2);
            LinearLayout.LayoutParams tp = Ui.lp(Ui.W, Ui.W); tp.topMargin = Ui.dp(4); it.addView(tv, tp);
            n.addView(it, new LinearLayout.LayoutParams(0, Ui.W, 1));
            Ui.click(it, 16, v -> { if (tab != k || !stack.isEmpty()) { closeAll(); showTab(k); } });
        }
        return n;
    }

    void showTab(int i) {
        tab = i;
        int idx = root.indexOfChild(nav); root.removeView(nav); nav = buildNav(); root.addView(nav, idx, new FrameLayout.LayoutParams(Ui.M, Ui.W, Gravity.BOTTOM));
        refreshTab();
    }
    void refreshTab() {
        content.removeAllViews();
        switch (tab) {
            case 0: tabView = HomeTab.build(this); break;
            case 1: if (browse == null) browse = new BrowseTab(this); tabView = browse.build(); break;
            case 2: tabView = CreateTab.build(this); break;
            case 3: tabView = ToolsTab.build(this); break;
            default: tabView = SettingsTab.build(this);
        }
        content.addView(tabView, new FrameLayout.LayoutParams(Ui.M, Ui.M));
    }
    int navHeight() { return Ui.dp(10 + 30 + 4 + 14) + Math.max(Ui.dp(14), Ui.bottomInset + Ui.dp(8)) + Ui.dp(6); }

    /** Vertical scroll page with the mockup's 16dp side padding; bottom padding clears the nav bar. */
    ScrollView page(LinearLayout body, boolean withNav) {
        ScrollView s = new ScrollView(this);
        s.setClipToPadding(false); s.setVerticalScrollBarEnabled(false); s.setOverScrollMode(View.OVER_SCROLL_NEVER);
        body.setPadding(Ui.dp(16), Ui.topInset + Ui.dp(8), Ui.dp(16), (withNav ? navHeight() : Ui.bottomInset) + Ui.dp(16));
        s.addView(body, new FrameLayout.LayoutParams(Ui.M, Ui.W));
        return s;
    }

    // ------------------------------------------------------------ overlays
    void push(View v, Screen s) {
        v.setTag(s);
        if (v.getBackground() == null) v.setBackground(new Ui.GlowBg());
        v.setClickable(true);
        overlays.addView(v, new FrameLayout.LayoutParams(Ui.M, Ui.M));
        stack.add(v);
        if (anim) { v.setAlpha(0f); v.setTranslationX(Ui.dp(40)); } else return;
        v.animate().alpha(1).translationX(0).setDuration(200).setInterpolator(new DecelerateInterpolator()).start();
    }
    void replaceTop(View v, Screen s) {
        if (!stack.isEmpty()) { View old = stack.remove(stack.size() - 1); overlays.removeView(old); }
        v.setTag(s); if (v.getBackground() == null) v.setBackground(new Ui.GlowBg()); v.setClickable(true);
        overlays.addView(v, new FrameLayout.LayoutParams(Ui.M, Ui.M)); stack.add(v);
    }
    boolean pop() {
        if (stack.isEmpty()) return false;
        final View v = stack.remove(stack.size() - 1);
        Object t = v.getTag(); if (t instanceof Screen) ((Screen) t).closed();
        if (anim) v.animate().alpha(0).translationX(Ui.dp(40)).setDuration(160).withEndAction(() -> overlays.removeView(v)).start(); else overlays.removeView(v);
        if (stack.isEmpty() && (tab == 0 || tab == 2)) refreshTab();
        return true;
    }
    void closeAll() { closeSheet(); while (!stack.isEmpty()) { View v = stack.remove(stack.size() - 1); Object t = v.getTag(); if (t instanceof Screen) ((Screen) t).closed(); overlays.removeView(v); } }

    /** Top bar used by overlays: back button, title + subtitle, optional right buttons. */
    LinearLayout topBar(String title, String sub, View... right) {
        LinearLayout r = Ui.row(this);
        r.addView(Ui.circleBtn(this, "chevron-left", 22, 1.8f, v -> onBackPressed()));
        LinearLayout tt = Ui.col(this); tt.setPadding(Ui.dp(12), 0, Ui.dp(4), 0);
        TextView tv = Ui.ell(Ui.t(this, title, 17, 700, Th.tx)); Ui.ls(tv, -0.2f, 17); tt.addView(tv);
        if (sub != null) { TextView s = Ui.ell(Ui.t(this, sub, 12, 400, Th.tx2)); LinearLayout.LayoutParams p = Ui.lp(Ui.W, Ui.W); p.topMargin = Ui.dp(3); tt.addView(s, p); }
        r.addView(tt, Ui.lpw(1));
        for (View v : right) { LinearLayout.LayoutParams p = Ui.lp(Ui.dp(40), Ui.dp(40)); p.leftMargin = Ui.dp(8); r.addView(v, p); }
        return r;
    }

    // ------------------------------------------------------------ sheets
    /** Bottom sheet over a dimmed screen. Returns a closer. */
    Runnable sheet(View body, boolean tall) {
        final FrameLayout layer = Ui.frame(this);
        View dim = new View(this); dim.setBackgroundColor(0x6B0A0F19);
        layer.addView(dim, new FrameLayout.LayoutParams(Ui.M, Ui.M));
        LinearLayout sh = Ui.col(this);
        sh.setBackground(new Ui.CardBg(Th.card, 30, 1, false));
        sh.setPadding(Ui.dp(20), Ui.dp(10), Ui.dp(20), Ui.bottomInset + Ui.dp(16));
        View handle = new View(this); handle.setBackground(Ui.round(Th.handle, 2));
        LinearLayout.LayoutParams hp = Ui.lp(Ui.dp(40), Ui.dp(4)); hp.gravity = Gravity.CENTER_HORIZONTAL; hp.bottomMargin = Ui.dp(10);
        sh.addView(handle, hp);
        ScrollView sc = new ScrollView(this); sc.setVerticalScrollBarEnabled(false); sc.setOverScrollMode(View.OVER_SCROLL_NEVER); sc.setClipToPadding(false);
        sc.addView(body);
        sh.addView(sc, new LinearLayout.LayoutParams(Ui.M, Ui.W));
        FrameLayout.LayoutParams sp = new FrameLayout.LayoutParams(Ui.M, Ui.W, Gravity.BOTTOM);
        if (tall) sp.topMargin = Ui.topInset + Ui.dp(22);
        layer.addView(sh, sp);
        sh.setClickable(true);
        sheets.addView(layer, new FrameLayout.LayoutParams(Ui.M, Ui.M));
        final Runnable[] close = new Runnable[1];
        close[0] = () -> {
            sheetClosers.remove(close[0]);
            if (!anim) { sheets.removeView(layer); hideKeyboard(); return; }
            sh.animate().translationY(sh.getHeight()).setDuration(180).start();
            dim.animate().alpha(0).setDuration(180).withEndAction(() -> sheets.removeView(layer)).start();
            hideKeyboard();
        };
        dim.setOnClickListener(v -> close[0].run());
        sheetClosers.add(close[0]);
        if (!anim) return close[0];
        dim.setAlpha(0); dim.animate().alpha(1).setDuration(200).start();
        sh.setTranslationY(Ui.dp(600)); sh.animate().translationY(0).setDuration(240).setInterpolator(new DecelerateInterpolator(1.6f)).start();
        return close[0];
    }
    boolean closeSheet() { if (sheetClosers.isEmpty()) return false; sheetClosers.get(sheetClosers.size() - 1).run(); return true; }
    void hideKeyboard() { View f = getCurrentFocus(); if (f != null) ((android.view.inputmethod.InputMethodManager) getSystemService(INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(f.getWindowToken(), 0); }

    /** Sheet header: big title + subtitle + close X. */
    LinearLayout sheetHead(String title, String sub, Runnable[] closer) {
        LinearLayout r = Ui.row(this);
        LinearLayout tt = Ui.col(this);
        TextView t = Ui.t(this, title, 20, 700, Th.tx); Ui.ls(t, -0.3f, 20); tt.addView(t);
        if (sub != null) { TextView s = Ui.t(this, sub, 12.5f, 400, Th.tx2); LinearLayout.LayoutParams p = Ui.lp(Ui.W, Ui.W); p.topMargin = Ui.dp(5); tt.addView(s, p); }
        r.addView(tt, Ui.lpw(1));
        FrameLayout x = Ui.tile(this, "x", 38, 19, Th.chip, Th.tx, 19, 1.9f);
        Ui.click(x, 19, v -> { if (closer[0] != null) closer[0].run(); });
        r.addView(x);
        return r;
    }
    /** Row of a menu card: tinted tile, title, optional subtitle, chevron. */
    static void menuRow(Main m, LinearLayout card, String icon, String label, String tone, String sub, Runnable r) {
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
    TextView label(String s) { TextView l = Ui.t(this, s, 12, 600, Th.tx2); l.setPadding(Ui.dp(2), Ui.dp(12), Ui.dp(2), Ui.dp(7)); return l; }

    /** Simple message sheet with one or two buttons. */
    void message(String title, String body, String ok, Runnable onOk) {
        final Runnable[] c = new Runnable[1];
        LinearLayout b = Ui.col(this);
        b.addView(sheetHead(title, null, c));
        TextView t = Ui.t(this, L.err(body), 14, 400, Th.tx2); t.setLineSpacing(Ui.dp(3), 1); t.setPadding(0, Ui.dp(12), 0, Ui.dp(16)); b.addView(t);
        b.addView(Ui.btn(this, null, ok, 0, 48, 15, v -> { c[0].run(); if (onOk != null) onOk.run(); }), Ui.lpm(0, 0, 0, 0));
        c[0] = sheet(b, false);
    }

    /** Sheet asking to confirm an action (danger = red button). */
    void confirm(String title, String body, String ok, boolean danger, Runnable onOk) {
        final Runnable[] c = new Runnable[1];
        LinearLayout b = Ui.col(this);
        b.addView(sheetHead(title, null, c));
        TextView t = Ui.t(this, body, 14, 400, Th.tx2); t.setLineSpacing(Ui.dp(3), 1); t.setPadding(0, Ui.dp(12), 0, Ui.dp(16)); b.addView(t);
        LinearLayout r = Ui.row(this);
        r.addView(Ui.btn(this, null, L.t("Cancel"), 1, 48, 15, v -> c[0].run()), new LinearLayout.LayoutParams(0, Ui.dp(48), 1));
        LinearLayout.LayoutParams op = new LinearLayout.LayoutParams(0, Ui.dp(48), 1); op.leftMargin = Ui.dp(10);
        r.addView(Ui.btn(this, danger ? "trash-2" : null, ok, danger ? 2 : 0, 48, 15, v -> { c[0].run(); onOk.run(); }), op);
        b.addView(r);
        c[0] = sheet(b, false);
    }

    /** Sheet with one text field (rename, new folder...). */
    void prompt(String title, String sub, String icon, String value, String ok, java.util.function.Consumer<String> done) {
        final Runnable[] c = new Runnable[1];
        LinearLayout b = Ui.col(this);
        b.addView(sheetHead(title, sub, c));
        LinearLayout f = Ui.fieldBox(this);
        f.addView(Ui.icon(this, icon, 19, 1.7f, Th.acc));
        final EditText e = Ui.field(this, "", false); e.setText(value == null ? "" : value);
        LinearLayout.LayoutParams ep = Ui.lpw(1); ep.leftMargin = Ui.dp(10); f.addView(e, ep);
        b.addView(f, Ui.lpm(0, 14, 0, 0));
        Runnable go = () -> { String v = e.getText().toString().trim(); if (v.isEmpty()) return; c[0].run(); done.accept(v); };
        b.addView(Ui.btn(this, "check", ok, 0, 50, 15, v -> go.run()), Ui.lpm(0, 16, 0, 0));
        e.setOnEditorActionListener((v, a, ev) -> { go.run(); return true; });
        c[0] = sheet(b, false);
        e.requestFocus();
        if (value != null) { int dot = value.lastIndexOf('.'); e.setSelection(0, dot > 0 ? dot : value.length()); }
        ui.postDelayed(() -> ((android.view.inputmethod.InputMethodManager) getSystemService(INPUT_METHOD_SERVICE)).showSoftInput(e, 0), 250);
    }

    /** Password sheet. */
    void askPassword(String title, String sub, boolean wrong, java.util.function.Consumer<String> done) {
        final Runnable[] c = new Runnable[1];
        LinearLayout b = Ui.col(this);
        b.addView(sheetHead(title, sub, c));
        b.addView(label(wrong ? L.t("Wrong password") : L.t("Password")));
        if (wrong) ((TextView) b.getChildAt(b.getChildCount() - 1)).setTextColor(0xFFC62828);
        LinearLayout f = Ui.fieldBox(this);
        f.addView(Ui.icon(this, "key-round", 19, 1.7f, Th.tx2));
        final EditText e = Ui.field(this, L.t("Enter password"), true);
        LinearLayout.LayoutParams ep = Ui.lpw(1); ep.leftMargin = Ui.dp(10); f.addView(e, ep);
        final Ui.IconView eye = Ui.icon(this, "eye", 19, 1.7f, Th.tx2);
        Ui.click(eye, 12, v -> { boolean hidden = e.getTransformationMethod() != null; e.setTransformationMethod(hidden ? null : android.text.method.PasswordTransformationMethod.getInstance()); e.setSelection(e.length()); });
        f.addView(eye);
        b.addView(f);
        LinearLayout.LayoutParams bp = Ui.lpm(0, 16, 0, 0);
        b.addView(Ui.btn(this, "lock-open", L.t("Open"), 0, 50, 15, v -> { String pw = e.getText().toString(); if (pw.isEmpty()) return; c[0].run(); done.accept(pw); }), bp);
        e.setOnEditorActionListener((v, a, ev) -> { String pw = e.getText().toString(); if (!pw.isEmpty()) { c[0].run(); done.accept(pw); } return true; });
        c[0] = sheet(b, false);
        e.requestFocus();
        ui.postDelayed(() -> ((android.view.inputmethod.InputMethodManager) getSystemService(INPUT_METHOD_SERVICE)).showSoftInput(e, 0), 250);
    }

    // ------------------------------------------------------------ back
    @Override public void onBackPressed() {
        if (closeSheet()) return;
        if (!stack.isEmpty()) { Object t = stack.get(stack.size() - 1).getTag(); if (t instanceof Screen && ((Screen) t).back()) return; }
        if (pop()) return;
        if (tab != 1 || browse == null || !browse.up()) {
            if (tab != 0) { showTab(0); return; }
            super.onBackPressed();
        }
    }

    // ------------------------------------------------------------ intents
    void handle(Intent i) {
        if (i == null) return;
        String a = i.getAction();
        if (Intent.ACTION_VIEW.equals(a) && i.getData() != null) { ui.post(() -> openArchive(i.getData(), null)); }
        else if (Intent.ACTION_SEND.equals(a) || Intent.ACTION_SEND_MULTIPLE.equals(a)) {
            List<Uri> us = new ArrayList<>();
            if (Intent.ACTION_SEND.equals(a)) { Uri u = i.getParcelableExtra(Intent.EXTRA_STREAM); if (u != null) us.add(u); }
            else { ArrayList<Uri> l = i.getParcelableArrayListExtra(Intent.EXTRA_STREAM); if (l != null) us.addAll(l); }
            if (i.getClipData() != null && us.isEmpty()) { ClipData cd = i.getClipData(); for (int k = 0; k < cd.getItemCount(); k++) if (cd.getItemAt(k).getUri() != null) us.add(cd.getItemAt(k).getUri()); }
            if (!us.isEmpty()) {
                if (us.size() == 1 && Engine.isArchiveName(Store.name(this, us.get(0)))) { ui.post(() -> openArchive(us.get(0), null)); return; }
                clearPicked(); addUris(us); ui.post(() -> { showTab(2); CreateSheet.show(this, null); });
            }
        } else if (Widget.A_EXTRACT.equals(a)) { ui.post(() -> { closeAll(); pickArchive(u -> Tools.extractWhole(this, u, null)); });
        } else if (Widget.A_COMPRESS.equals(a)) { ui.post(() -> { closeAll(); showTab(2); pickFiles(); });
        } else if (Widget.A_BROWSE.equals(a)) { ui.post(() -> { closeAll(); showTab(1); });
        } else if (Widget.A_SEARCH.equals(a)) { ui.post(() -> { closeAll(); SearchView.show(this, null, SearchView.T_ARCHIVES); });
        } else if ("show-job".equals(a)) {
            int id = i.getIntExtra("job", -1);
            for (Job j : JobService.history) if (j.id == id) { ui.post(() -> ProgressView.show(this, j)); break; }
        }
    }

    // ------------------------------------------------------------ picked items (create)
    void clearPicked() { picked.clear(); pickedFrom.clear(); pickedUris.clear(); pickedFiles.clear(); }
    void addUris(List<Uri> us) {
        for (Uri u : us) {
            File f = Store.fileFor(this, u);
            if (f != null && f.canRead()) { addFile(f); continue; }
            try { getContentResolver().takePersistableUriPermission(u, Intent.FLAG_GRANT_READ_URI_PERMISSION); } catch (Exception ignore) {}
            final Uri uu = u; String n = Store.name(this, u);
            picked.add(new Engine.Item(n, false, Math.max(0, Store.size(this, u)), Store.mtime(this, u), () -> getContentResolver().openInputStream(uu), null));
            pickedUris.add(u);
            String from = u.getAuthority() != null && u.getAuthority().contains("media") ? L.t("Gallery") : L.t("Files");
            if (!pickedFrom.contains(from)) pickedFrom.add(from);
        }
    }
    void addFile(File f) {
        for (File x : pickedFiles) if (x.equals(f)) return;
        pickedFiles.add(f);
        Engine.collect(f, "", picked);
        String from = f.getParentFile() == null ? L.t("Storage") : f.getParentFile().getName();
        if (!pickedFrom.contains(from)) pickedFrom.add(from);
    }
    long pickedSize() { long s = 0; for (Engine.Item i : picked) if (!i.dir) s += i.size; return s; }
    int pickedTop() { return pickedFiles.size() + pickedUris.size(); }

    // ------------------------------------------------------------ pickers + permissions
    void pickFiles() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*").putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
        try { startActivityForResult(i, REQ_PICK_FILES); } catch (Exception e) { Ui.toast(this, L.t("No file picker found")); }
    }
    /** System picker for any files (several), handed to the callback. */
    void pickAny(java.util.function.Consumer<List<Uri>> then) {
        anyPicked = then;
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*").putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
        try { startActivityForResult(i, REQ_PICK_ANY); } catch (Exception e) { Ui.toast(this, L.t("No file picker found")); }
    }
    void pickArchive(java.util.function.Consumer<Uri> then) {
        archivePicked = then;
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*");
        try { startActivityForResult(i, REQ_PICK_ARCHIVE); } catch (Exception e) { Ui.toast(this, L.t("No file picker found")); }
    }
    void pickTree(java.util.function.Consumer<Uri> then) {
        treePicked = then;
        try { startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE), REQ_TREE); } catch (Exception e) { Ui.toast(this, L.t("No folder picker found")); }
    }
    void requestAllFiles() {
        if (Build.VERSION.SDK_INT >= 30) {
            try { startActivityForResult(new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:" + getPackageName())), REQ_ALLFILES); }
            catch (Exception e) { startActivityForResult(new Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION), REQ_ALLFILES); }
        } else requestPermissions(new String[]{Manifest.permission.READ_EXTERNAL_STORAGE, Manifest.permission.WRITE_EXTERNAL_STORAGE}, REQ_PERM);
    }
    @Override public void onRequestPermissionsResult(int r, String[] p, int[] g) { if (r == REQ_PERM) rebuild(); }

    @Override protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req == REQ_ALLFILES) { rebuild(); return; }
        if (res != RESULT_OK || data == null) return;
        if (req == REQ_PICK_FILES) {
            List<Uri> us = new ArrayList<>();
            if (data.getClipData() != null) for (int k = 0; k < data.getClipData().getItemCount(); k++) us.add(data.getClipData().getItemAt(k).getUri());
            else if (data.getData() != null) us.add(data.getData());
            if (us.isEmpty()) return;
            if (us.size() == 1 && Engine.isArchiveName(Store.name(this, us.get(0))) && tab != 2) { openArchive(us.get(0), null); return; }
            addUris(us);
            if (tab != 2) showTab(2); else refreshTab();
            CreateSheet.show(this, null);
        } else if (req == REQ_PICK_ANY) {
            List<Uri> us = new ArrayList<>();
            if (data.getClipData() != null) for (int k = 0; k < data.getClipData().getItemCount(); k++) us.add(data.getClipData().getItemAt(k).getUri());
            else if (data.getData() != null) us.add(data.getData());
            if (!us.isEmpty() && anyPicked != null) { java.util.function.Consumer<List<Uri>> c = anyPicked; anyPicked = null; c.accept(us); }
        } else if (req == REQ_PICK_ARCHIVE && data.getData() != null) {
            Uri u = data.getData();
            try { getContentResolver().takePersistableUriPermission(u, Intent.FLAG_GRANT_READ_URI_PERMISSION); } catch (Exception ignore) {}
            if (archivePicked != null) { java.util.function.Consumer<Uri> c = archivePicked; archivePicked = null; c.accept(u); }
            else openArchive(u, null);
        } else if (req == REQ_TREE && data.getData() != null) {
            Uri u = data.getData();
            try { getContentResolver().takePersistableUriPermission(u, Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION); } catch (Exception ignore) {}
            if (treePicked != null) { java.util.function.Consumer<Uri> c = treePicked; treePicked = null; c.accept(u); }
        }
    }

    // ------------------------------------------------------------ archives
    /** Opens an archive from a uri (or file) on a worker thread, asks for a password when needed. */
    void openArchive(Uri u, String pw) { openArchive(u, null, pw); }
    void openArchive(File f, String pw) { openArchive(null, f, pw); }
    void openArchive(final Uri u, final File f, final String pw) { openArchive(u, f, pw, null, null); }
    /**
     * Opens an archive on a worker thread. Locked archives first try the saved passwords, then ask.
     * charset: ZIP name encoding (null = the Settings default). dirAfter: folder to show (after an edit).
     */
    void openArchive(final Uri u, final File f, final String pw, final String charset, final String dirAfter) {
        final String key = f != null ? f.getAbsolutePath() : u.toString();
        final String cs = charset != null ? charset : Store.prefs(this).getString("nameCharset", "auto");
        final View loading = loadingOverlay();
        new Thread(() -> {
            Engine.Src src = null;
            try {
                src = f != null ? new Engine.FileSrc(f) : Store.src(this, u);
                String use = pw;
                Engine.Arc a;
                try { a = Engine.Arc.open(src, use, cs); }
                catch (Engine.NeedPassword np) {
                    String found = pw == null ? Vault.tryAll(this, src, cs) : null;
                    if (found == null) throw np;
                    use = found; a = Engine.Arc.open(src, use, cs);
                }
                if (a.anyEncrypted && !a.headersEncrypted && use == null) {
                    String found = Vault.tryAll(this, src, cs); if (found != null) a.setPassword(found);
                }
                if (pw != null) Vault.remember(this, pw);
                final Engine.Src fs = src; final Engine.Arc fa = a;
                ui.post(() -> {
                    root.removeView(loading);
                    Store.addRecent(this, key, fa);
                    ArchiveView av = new ArchiveView(this, fa, fs, key);
                    av.charset = cs;
                    if (dirAfter != null && av.dirs.containsKey(dirAfter)) av.dir = dirAfter;
                    if (dirAfter != null && !stack.isEmpty() && stack.get(stack.size() - 1).getTag() instanceof ArchiveView) replaceTop(av.build(), av); else push(av.build(), av);
                });
            } catch (Engine.NeedPassword e) {
                ui.post(() -> { root.removeView(loading); askPassword(L.t("This archive is locked"), f != null ? f.getName() : Store.name(this, u), e.wrong, p -> openArchive(u, f, p, charset, dirAfter)); });
            } catch (final Throwable e) {
                final File file = f != null ? f : (src != null ? src.file() : null);
                ui.post(() -> {
                    root.removeView(loading);
                    String msg = L.err(e.getMessage() == null ? e.toString() : e.getMessage());
                    if (file != null && Engine.isArchiveName(file.getName())) confirm(L.t("Failed"), msg + "\n\n" + L.t("Repair can save the readable files of a damaged archive."), L.t("Repair"), false, () -> Tools.repair(this, file));
                    else message(L.t("Failed"), msg, L.t("OK"), null);
                });
            }
        }, "open").start();
    }
    /** Re-open a recent archive by its key (path or uri). */
    void openKey(String key) {
        if (key.startsWith("/")) openArchive(new File(key), null); else openArchive(Uri.parse(key), null);
    }

    View loadingOverlay() {
        FrameLayout f = Ui.frame(this); f.setBackgroundColor(Th.dark ? 0x66000000 : 0x33FFFFFF); f.setClickable(true);
        ProgressBar p = new ProgressBar(this); p.setIndeterminateTintList(android.content.res.ColorStateList.valueOf(Th.acc));
        f.addView(p, new FrameLayout.LayoutParams(Ui.dp(44), Ui.dp(44), Gravity.CENTER));
        root.addView(f, new FrameLayout.LayoutParams(Ui.M, Ui.M));
        return f;
    }

    void onJobChange() {
        if (stack.isEmpty() && tab == 0) refreshTab();
    }

    /** Opens a storage file: folders and archives in Sinduk, images / text / APKs in the built-in viewers, the rest in another app. */
    void openFile(File f) {
        String n = f.getName();
        if (f.isDirectory()) { if (browse == null) browse = new BrowseTab(this); closeAll(); browse.dir = f; showTab(1); return; }
        if (Fmt.ext(n).equals("apk")) { Viewers.apk(this, f, null); return; }
        if (Engine.isArchiveName(n)) { openArchive(f, null); return; }
        if (Fmt.isImage(n)) { Viewers.image(this, f); return; }
        if (Fmt.isText(n) || (f.length() < (1 << 20) && Viewers.looksText(f))) { Viewers.text(this, f); return; }
        openWith(f, false);
    }
    /** Hands a file to another app (ACTION_VIEW). write = the app may change it. */
    void openWith(File f, boolean write) {
        Intent i = new Intent(Intent.ACTION_VIEW).setDataAndType(FileShare.uri(f), FileShare.mime(f.getName()))
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | (write ? Intent.FLAG_GRANT_WRITE_URI_PERMISSION : 0));
        try { startActivity(Intent.createChooser(i, L.t("Open with")).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | (write ? Intent.FLAG_GRANT_WRITE_URI_PERMISSION : 0))); }
        catch (Exception e) { Ui.toast(this, L.t("No app can open this file")); }
    }

    void openUrl(String url) {
        try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url))); } catch (Exception e) { Ui.toast(this, url); }
    }
}
