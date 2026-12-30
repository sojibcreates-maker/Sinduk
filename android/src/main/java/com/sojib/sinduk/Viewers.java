package com.sojib.sinduk;

import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.text.Editable;
import android.text.Spannable;
import android.text.SpannableString;
import android.text.TextWatcher;
import android.text.style.BackgroundColorSpan;
import android.view.*;
import android.widget.*;

import java.io.*;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/** Built-in viewers: text / code with search, image with pinch zoom, APK info with install. */
final class Viewers {
    private Viewers() {}

    static void show(Main m, File f) {
        String n = f.getName();
        if (Fmt.ext(n).equals("apk")) apk(m, f, null);
        else if (Fmt.isImage(n)) image(m, f);
        else text(m, f);
    }
    static void text(Main m, File f) { TextViewer v = new TextViewer(m, f); m.push(v.build(), v); }
    static void image(Main m, File f) { ImageViewer v = new ImageViewer(m, f); m.push(v.build(), v); }

    static boolean looksText(File f) {
        try (InputStream in = new FileInputStream(f)) {
            byte[] b = new byte[4096]; int n = in.read(b); if (n <= 0) return true;
            for (int i = 0; i < n; i++) if (b[i] == 0) return false;
            return true;
        } catch (IOException e) { return false; }
    }

    // ------------------------------------------------------------ text
    static final class TextViewer implements Main.Screen {
        final Main m; final File f; String text; TextView body; ScrollView page; LinearLayout card; TextView count; EditText q;
        final List<Integer> hits = new ArrayList<>(); int cur = -1; boolean wrap;
        TextViewer(Main m, File f) { this.m = m; this.f = f; }
        public View build() {
            text = read(f);
            // fixed header (title + search), scrolling text below it
            LinearLayout outer = Ui.col(m); outer.setPadding(Ui.dp(16), Ui.topInset + Ui.dp(8), Ui.dp(16), 0);
            int lines = 1; for (int i = 0; i < text.length(); i++) if (text.charAt(i) == '\n') lines++;
            outer.addView(m.topBar(f.getName(), Engine.human(f.length()) + " · " + Fmt.bnDigits(String.valueOf(lines)) + " " + L.t("lines"),
                    Ui.circleBtn(m, "external-link", 19, 1.7f, v -> m.openWith(f, false)),
                    Ui.circleBtn(m, "share-2", 19, 1.7f, v -> FileShare.send(m, Collections.singletonList(f)))));
            LinearLayout sf = Ui.row(m); sf.setBackground(Ui.card(16)); sf.setPadding(Ui.dp(14), 0, Ui.dp(6), 0); sf.setMinimumHeight(Ui.dp(46));
            sf.addView(Ui.icon(m, "search", 19, 1.8f, Th.tx3));
            q = Ui.field(m, L.t("Find in text"), false);
            LinearLayout.LayoutParams qp = Ui.lpw(1); qp.leftMargin = Ui.dp(10); sf.addView(q, qp);
            count = Ui.t(m, "", 12, 600, Th.tx2); sf.addView(count);
            sf.addView(small("chevron-up", v -> step(-1))); sf.addView(small("chevron-down", v -> step(1)));
            q.addTextChangedListener(new TextWatcher() {
                public void beforeTextChanged(CharSequence s, int a, int c, int d) {} public void onTextChanged(CharSequence s, int a, int c, int d) {}
                public void afterTextChanged(Editable e) { search(e.toString()); }
            });
            q.setOnEditorActionListener((v, a, e) -> { step(1); return true; });
            outer.addView(sf, Ui.lpm(0, 14, 0, 0));
            card = Ui.cardCol(m, 24); card.setPadding(Ui.dp(14), Ui.dp(14), Ui.dp(14), Ui.dp(14));
            body = Ui.t(m, text, 12.5f, 400, Th.tx);
            body.setTypeface(Fmt.isCode(f.getName()) || !Ui.bangla(text) ? Typeface.MONOSPACE : Ui.tiro(m)); body.setTextIsSelectable(true); body.setLineSpacing(Ui.dp(2), 1);
            HorizontalScrollView hs = new HorizontalScrollView(m); hs.setHorizontalScrollBarEnabled(false); hs.addView(body);
            card.addView(hs);
            LinearLayout inner = Ui.col(m); inner.setPadding(0, Ui.dp(12), 0, Ui.bottomInset + Ui.dp(16));
            inner.addView(card);
            // the text scrolls under a fixed header: clip it to the scroll area so it never draws over the search bar
            page = new ScrollView(m) {
                @Override public void draw(android.graphics.Canvas c) { c.save(); c.clipRect(getScrollX(), getScrollY(), getScrollX() + getWidth(), getScrollY() + getHeight()); super.draw(c); c.restore(); }
            };
            outer.setClipChildren(true); page.setClipChildren(true); page.setVerticalScrollBarEnabled(false); page.setOverScrollMode(View.OVER_SCROLL_NEVER);
            page.addView(inner, new FrameLayout.LayoutParams(Ui.M, Ui.W));
            outer.addView(page, new LinearLayout.LayoutParams(Ui.M, 0, 1));
            return outer;
        }
        View small(String icon, View.OnClickListener l) {
            FrameLayout t = Ui.tile(m, icon, 34, 17, 0, Th.tx2, 18, 1.9f); t.setBackground(null);
            t.setLayoutParams(Ui.lp(Ui.dp(34), Ui.dp(34))); return Ui.click(t, 17, l);
        }
        void search(String s) {
            hits.clear(); cur = -1;
            Spannable sp = new SpannableString(text);
            if (!s.isEmpty()) {
                String lt = text.toLowerCase(Locale.ROOT), ls = s.toLowerCase(Locale.ROOT);
                for (int i = lt.indexOf(ls); i >= 0 && hits.size() < 5000; i = lt.indexOf(ls, i + Math.max(1, ls.length()))) hits.add(i);
                if (!hits.isEmpty()) cur = 0;
            }
            paint(sp, s.length());
        }
        void step(int d) {
            if (hits.isEmpty()) return;
            cur = (cur + d + hits.size()) % hits.size();
            paint(new SpannableString(text), q.getText().length());
        }
        void paint(Spannable sp, int len) {
            for (int i = 0; i < hits.size(); i++) sp.setSpan(new BackgroundColorSpan(i == cur ? (Th.dark ? 0xFFB7791F : 0xFFFCD34D) : (Th.dark ? 0x553D8BFF : 0x403D8BFF)), hits.get(i), hits.get(i) + len, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
            body.setText(sp);
            count.setText(hits.isEmpty() ? (q.getText().length() > 0 ? "0" : "") : Fmt.bnDigits((cur + 1) + "/" + hits.size()));
            if (cur >= 0) m.ui.post(() -> {
                android.text.Layout l = body.getLayout(); if (l == null) return;
                int line = l.getLineForOffset(hits.get(cur));
                page.smoothScrollTo(0, Math.max(0, card.getTop() + Ui.dp(14) + l.getLineTop(line) - Ui.dp(60)));
            });
        }
        static String read(File f) {
            try (InputStream in = new FileInputStream(f)) {
                byte[] b = new byte[(int) Math.min(f.length(), 1_000_000)]; int n = 0, r; while (n < b.length && (r = in.read(b, n, b.length - n)) > 0) n += r;
                int bin = 0; for (int i = 0; i < Math.min(n, 4000); i++) if (b[i] == 0) bin++;
                if (bin > 2) return L.t("Binary file. Use Open with to view it in another app.");
                String s = new String(b, 0, n, "UTF-8");
                return f.length() > n ? s + "\n…" : s;
            } catch (IOException e) { return String.valueOf(e.getMessage()); }
        }
    }

    // ------------------------------------------------------------ image
    static final class ImageViewer implements Main.Screen {
        final Main m; final File f;
        ImageViewer(Main m, File f) { this.m = m; this.f = f; }
        public View build() {
            LinearLayout b = Ui.col(m);
            BitmapFactory.Options o = new BitmapFactory.Options(); o.inJustDecodeBounds = true; BitmapFactory.decodeFile(f.getPath(), o);
            String dim = o.outWidth > 0 ? o.outWidth + " × " + o.outHeight + " · " : "";
            b.addView(m.topBar(f.getName(), dim + Engine.human(f.length()),
                    Ui.circleBtn(m, "external-link", 19, 1.7f, v -> m.openWith(f, false)),
                    Ui.circleBtn(m, "share-2", 19, 1.7f, v -> FileShare.send(m, Collections.singletonList(f)))));
            FrameLayout card = Ui.frame(m); card.setBackground(Ui.card(24)); card.setClipToOutline(true);
            Bitmap bm = decode(f);
            if (bm != null) {
                Zoom z = new Zoom(m, bm); card.addView(z, new FrameLayout.LayoutParams(Ui.M, Ui.M));
            } else card.addView(Ui.t(m, L.t("This image can't be shown"), 13, 500, Th.tx2), new FrameLayout.LayoutParams(Ui.W, Ui.W, Gravity.CENTER));
            int h = m.getResources().getDisplayMetrics().heightPixels - Ui.topInset - Ui.bottomInset - Ui.dp(130);
            b.addView(card, new LinearLayout.LayoutParams(Ui.M, Math.max(Ui.dp(320), h)));
            ((LinearLayout.LayoutParams) card.getLayoutParams()).topMargin = Ui.dp(14);
            TextView hint = Ui.t(m, L.t("Pinch or double-tap to zoom"), 11.5f, 400, Th.tx3); hint.setGravity(Gravity.CENTER);
            b.addView(hint, Ui.lpm(0, 10, 0, 0));
            b.setPadding(Ui.dp(16), Ui.topInset + Ui.dp(8), Ui.dp(16), Ui.bottomInset + Ui.dp(12));
            return b;
        }
        static Bitmap decode(File f) {
            BitmapFactory.Options o = new BitmapFactory.Options(); o.inJustDecodeBounds = true; BitmapFactory.decodeFile(f.getPath(), o);
            int s = 1; while (o.outWidth / s > 4096 || o.outHeight / s > 4096) s *= 2;
            o = new BitmapFactory.Options(); o.inSampleSize = s; return BitmapFactory.decodeFile(f.getPath(), o);
        }
    }

    /** Image view with pinch zoom, pan and double-tap. */
    static final class Zoom extends View {
        final Bitmap bm; final Matrix mx = new Matrix(); final Paint p = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG);
        float base = 1, scale = 1, tx, ty; final ScaleGestureDetector sg; final GestureDetector gd;
        Zoom(Context c, Bitmap bm) {
            super(c); this.bm = bm;
            sg = new ScaleGestureDetector(c, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
                @Override public boolean onScale(ScaleGestureDetector d) { zoomAt(d.getScaleFactor(), d.getFocusX(), d.getFocusY()); return true; }
            });
            gd = new GestureDetector(c, new GestureDetector.SimpleOnGestureListener() {
                @Override public boolean onScroll(MotionEvent a, MotionEvent b, float dx, float dy) { tx -= dx; ty -= dy; clamp(); invalidate(); return true; }
                @Override public boolean onDoubleTap(MotionEvent e) { if (scale > 1.05f) { scale = 1; fit(); } else zoomAt(2.5f, e.getX(), e.getY()); invalidate(); return true; }
                @Override public boolean onDown(MotionEvent e) { return true; }
            });
        }
        @Override protected void onSizeChanged(int w, int h, int ow, int oh) { fit(); }
        void fit() {
            float w = getWidth(), h = getHeight(); if (w <= 0) return;
            base = Math.min(w / bm.getWidth(), h / bm.getHeight()); scale = 1;
            tx = (w - bm.getWidth() * base) / 2; ty = (h - bm.getHeight() * base) / 2;
        }
        void zoomAt(float f, float fx, float fy) {
            float ns = Math.max(1, Math.min(8, scale * f)); f = ns / scale; scale = ns;
            tx = fx - (fx - tx) * f; ty = fy - (fy - ty) * f; clamp(); invalidate();
        }
        void clamp() {
            float w = bm.getWidth() * base * scale, h = bm.getHeight() * base * scale;
            tx = w <= getWidth() ? (getWidth() - w) / 2 : Math.min(0, Math.max(getWidth() - w, tx));
            ty = h <= getHeight() ? (getHeight() - h) / 2 : Math.min(0, Math.max(getHeight() - h, ty));
        }
        @Override public boolean onTouchEvent(MotionEvent e) {
            if (scale > 1.01f || e.getPointerCount() > 1) getParent().requestDisallowInterceptTouchEvent(true);
            sg.onTouchEvent(e); gd.onTouchEvent(e); return true;
        }
        @Override protected void onDraw(Canvas c) {
            mx.reset(); mx.postScale(base * scale, base * scale); mx.postTranslate(tx, ty);
            c.drawBitmap(bm, mx, p);
        }
    }

    // ------------------------------------------------------------ APK
    static final class ApkInfo { String label, pkg, version; long code; int minSdk = -1, targetSdk = -1; Drawable icon; }
    static ApkInfo apkInfo(Context c, File f) {
        try {
            PackageManager pm = c.getPackageManager();
            PackageInfo pi = pm.getPackageArchiveInfo(f.getPath(), 0);
            if (pi == null) return null;
            ApkInfo a = new ApkInfo(); a.pkg = pi.packageName; a.version = pi.versionName;
            a.code = Build.VERSION.SDK_INT >= 28 ? pi.getLongVersionCode() : pi.versionCode;
            ApplicationInfo ai = pi.applicationInfo;
            if (ai != null) {
                ai.sourceDir = f.getPath(); ai.publicSourceDir = f.getPath();
                try { a.label = String.valueOf(ai.loadLabel(pm)); } catch (Throwable ignore) {}
                try { a.icon = ai.loadIcon(pm); } catch (Throwable ignore) {}
                if (Build.VERSION.SDK_INT >= 24) a.minSdk = ai.minSdkVersion;
                a.targetSdk = ai.targetSdkVersion;
            }
            if (a.label == null || a.label.equals(a.pkg)) a.label = a.label == null ? f.getName() : a.label;
            return a;
        } catch (Throwable t) { return null; }
    }
    static String android(int sdk) {
        String[] v = {"", "1.0", "1.1", "1.5", "1.6", "2.0", "2.0.1", "2.1", "2.2", "2.3", "2.3.3", "3.0", "3.1", "3.2", "4.0", "4.0.3", "4.1", "4.2", "4.3", "4.4", "4.4W", "5.0", "5.1", "6", "7", "7.1", "8", "8.1", "9", "10", "11", "12", "12L", "13", "14", "15", "16"};
        return sdk > 0 && sdk < v.length ? "Android " + v[sdk] + " (API " + sdk + ")" : sdk > 0 ? "API " + sdk : "—";
    }

    /** APK info sheet with Install. archiveOpen: offers "Open as archive" (null hides it). */
    static void apk(final Main m, final File f, final Runnable archiveOpen) {
        final Runnable[] c = new Runnable[1];
        final LinearLayout b = Ui.col(m);
        b.addView(m.sheetHead(L.t("App package"), f.getName() + " · " + Engine.human(f.length()), c));
        final LinearLayout body = Ui.col(m); b.addView(body);
        TextView wait = Ui.t(m, L.t("Reading the app…"), 13, 500, Th.tx2); wait.setPadding(0, Ui.dp(16), 0, Ui.dp(16)); body.addView(wait);
        c[0] = m.sheet(b, false);
        new Thread(() -> {
            final ApkInfo a = apkInfo(m, f);
            m.ui.post(() -> {
                body.removeAllViews();
                LinearLayout head = Ui.row(m); head.setPadding(0, Ui.dp(14), 0, Ui.dp(4));
                FrameLayout ic = Ui.frame(m); ic.setBackground(Ui.round(Th.tone("green")[0], 18));
                if (a != null && a.icon != null) { ImageView iv = new ImageView(m); iv.setImageDrawable(a.icon); ic.addView(iv, new FrameLayout.LayoutParams(Ui.dp(44), Ui.dp(44), Gravity.CENTER)); }
                else ic.addView(Ui.icon(m, "package", 28, 1.7f, Th.tone("green")[1]), new FrameLayout.LayoutParams(Ui.W, Ui.W, Gravity.CENTER));
                head.addView(ic, Ui.lp(Ui.dp(60), Ui.dp(60)));
                LinearLayout tt = Ui.col(m); tt.setPadding(Ui.dp(14), 0, 0, 0);
                tt.addView(Ui.ell(Ui.t(m, a != null ? a.label : f.getName(), 17, 650, Th.tx)));
                TextView pk = Ui.ell(Ui.t(m, a != null ? a.pkg : L.t("Not a valid app package"), 12.5f, 400, Th.tx2)); LinearLayout.LayoutParams pp = Ui.lp(Ui.W, Ui.W); pp.topMargin = Ui.dp(4); tt.addView(pk, pp);
                head.addView(tt, Ui.lpw(1));
                body.addView(head);
                if (a != null) {
                    LinearLayout card = Ui.col(m); card.setBackground(Ui.round(Th.bg, 18)); card.setPadding(Ui.dp(14), Ui.dp(4), Ui.dp(14), Ui.dp(4));
                    Tools.kvRow(m, card, L.t("Version"), (a.version == null ? "—" : a.version) + " (" + a.code + ")");
                    Tools.kvRow(m, card, L.t("Needs"), android(a.minSdk));
                    Tools.kvRow(m, card, L.t("Made for"), android(a.targetSdk));
                    Tools.kvRow(m, card, L.t("Size"), Engine.human(f.length()));
                    body.addView(card, Ui.lpm(0, 12, 0, 0));
                    body.addView(Ui.btn(m, "download", L.t("Install"), 0, 50, 15, v -> { c[0].run(); Updater.install(m, f); }), Ui.lpm(0, 16, 0, 0));
                }
                LinearLayout r = Ui.row(m);
                r.addView(Ui.btn(m, "share-2", L.t("Share"), 1, 46, 14, v -> FileShare.send(m, Collections.singletonList(f))), new LinearLayout.LayoutParams(0, Ui.dp(46), 1));
                LinearLayout.LayoutParams op = new LinearLayout.LayoutParams(0, Ui.dp(46), 1); op.leftMargin = Ui.dp(10);
                r.addView(Ui.btn(m, "folder-open", L.t("Open as archive"), 1, 46, 14, v -> { c[0].run(); if (archiveOpen != null) archiveOpen.run(); else m.openArchive(f, null); }), op);
                body.addView(r, Ui.lpm(0, 10, 0, 0));
            });
        }, "apk").start();
    }
}
