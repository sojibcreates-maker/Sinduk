package com.sojib.sinduk;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.*;
import android.graphics.drawable.*;
import android.os.Build;
import android.text.InputType;
import android.util.TypedValue;
import android.view.*;
import android.widget.*;

/** Small view toolkit that reproduces the approved mockups (CSS px == dp). */
final class Ui {
    private Ui() {}
    static float D = 3f, FS = 1f;
    static int topInset, bottomInset;

    static void init(Context c) {
        D = c.getResources().getDisplayMetrics().density;
        FS = Math.min(1.15f, c.getResources().getConfiguration().fontScale);
    }
    static int dp(float v) { return Math.round(v * D); }

    // ------------------------------------------------------------ fonts
    private static final android.util.SparseArray<Typeface> inter = new android.util.SparseArray<>();
    private static Typeface tiro;
    static Typeface inter(Context c, int w) {
        Typeface t = inter.get(w);
        if (t != null) return t;
        try {
            if (Build.VERSION.SDK_INT >= 26) t = new Typeface.Builder(c.getAssets(), "fonts/Inter.ttf").setFontVariationSettings("'wght' " + w).build();
            else t = Typeface.createFromAsset(c.getAssets(), "fonts/Inter.ttf");
        } catch (Throwable e) { t = Typeface.create(Typeface.SANS_SERIF, w >= 600 ? Typeface.BOLD : Typeface.NORMAL); }
        if (t == null) t = Typeface.SANS_SERIF;
        inter.put(w, t);
        return t;
    }
    static Typeface tiro(Context c) {
        if (tiro == null) try { tiro = Typeface.createFromAsset(c.getAssets(), "fonts/TiroBangla-Regular.ttf"); } catch (Throwable e) { tiro = Typeface.SERIF; }
        return tiro;
    }
    static boolean bangla(CharSequence s) {
        if (s == null) return false;
        for (int i = 0; i < s.length(); i++) { char ch = s.charAt(i); if (ch >= '\u0980' && ch <= '\u09FF') return true; }
        return false;
    }
    /** Applies Inter (with weight) or Tiro Bangla regular (never bold) depending on the text. */
    static void font(TextView v, int w) {
        Context c = v.getContext();
        if (bangla(v.getText())) { v.setTypeface(tiro(c)); v.getPaint().setFakeBoldText(false); }
        else {
            v.setTypeface(inter(c, w));
            if (Build.VERSION.SDK_INT < 26 && w >= 600) v.getPaint().setFakeBoldText(true);
            if (Build.VERSION.SDK_INT >= 21) v.setFontFeatureSettings("'cv11', 'ss01'");
        }
    }

    static TextView t(Context c, CharSequence s, float size, int w, int color) {
        TextView v = new TextView(c);
        v.setText(s);
        v.setTextSize(TypedValue.COMPLEX_UNIT_DIP, size * FS * (bangla(s) ? 1.06f : 1f));
        v.setTextColor(color);
        v.setIncludeFontPadding(false);
        font(v, w);
        return v;
    }
    static TextView ell(TextView v) { v.setSingleLine(true); v.setEllipsize(android.text.TextUtils.TruncateAt.END); return v; }
    static TextView ls(TextView v, float px, float size) { v.setLetterSpacing(px / size); return v; }
    static void setText(TextView v, CharSequence s, int w) { v.setText(s); font(v, w); }

    // ------------------------------------------------------------ layout
    static LinearLayout row(Context c) { LinearLayout l = new LinearLayout(c); l.setOrientation(LinearLayout.HORIZONTAL); l.setGravity(Gravity.CENTER_VERTICAL); l.setClipChildren(false); l.setClipToPadding(false); return l; }
    /** Vertical layout. Children added without params fill the width, except in a centred or end-aligned column where they wrap. */
    static LinearLayout col(Context c) {
        LinearLayout l = new LinearLayout(c) {
            @Override protected LayoutParams generateDefaultLayoutParams() {
                int g = Gravity.getAbsoluteGravity(getGravity(), getLayoutDirection()) & Gravity.HORIZONTAL_GRAVITY_MASK;
                return new LayoutParams(g == Gravity.CENTER_HORIZONTAL || g == Gravity.RIGHT ? W : M, W);
            }
        };
        l.setOrientation(LinearLayout.VERTICAL); l.setClipChildren(false); l.setClipToPadding(false); return l;
    }
    static FrameLayout frame(Context c) { FrameLayout f = new FrameLayout(c); f.setClipChildren(false); f.setClipToPadding(false); return f; }
    static LinearLayout.LayoutParams lp(int w, int h) { return new LinearLayout.LayoutParams(w, h); }
    static LinearLayout.LayoutParams lpw(float weight) { return new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, weight); }
    static final int M = ViewGroup.LayoutParams.MATCH_PARENT, W = ViewGroup.LayoutParams.WRAP_CONTENT;
    static LinearLayout.LayoutParams lpm(int l, int t, int r, int b) { LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(M, W); p.setMargins(dp(l), dp(t), dp(r), dp(b)); return p; }
    static <T extends View> T add(ViewGroup g, T v) { g.addView(v); return v; }
    static <T extends View> T add(ViewGroup g, T v, ViewGroup.LayoutParams p) { g.addView(v, p); return v; }
    static View space(Context c, float w, float h) { View v = new View(c); v.setLayoutParams(new LinearLayout.LayoutParams(w < 0 ? 0 : dp(w), dp(h), w < 0 ? 1 : 0)); return v; }
    static View vline(Context c, float h) { View v = new View(c); v.setBackgroundColor(Th.ln); v.setLayoutParams(new LinearLayout.LayoutParams(dp(1), dp(h))); return v; }

    // ------------------------------------------------------------ drawables
    static GradientDrawable round(int color, float r) { GradientDrawable g = new GradientDrawable(); g.setColor(color); g.setCornerRadius(dp(r)); return g; }
    static GradientDrawable roundStroke(int color, float r, int stroke, float sw) { GradientDrawable g = round(color, r); g.setStroke(Math.max(1, dp(sw)), stroke); return g; }
    static GradientDrawable grad(int a, int b, float r, GradientDrawable.Orientation o) { GradientDrawable g = new GradientDrawable(o, new int[]{a, b}); g.setCornerRadius(dp(r)); return g; }

    /** White card with the mockup's soft double shadow (light) or 1px border (dark). corners: 1 top, 2 bottom, 3 all, 0 none. */
    static class CardBg extends Drawable {
        final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG), s1 = new Paint(Paint.ANTI_ALIAS_FLAG), s2 = new Paint(Paint.ANTI_ALIAS_FLAG), b = new Paint(Paint.ANTI_ALIAS_FLAG);
        final float r; final int corners; boolean shadow;
        CardBg(int color, float radius, int corners, boolean shadow) {
            r = dp(radius); this.corners = corners; this.shadow = shadow && !Th.dark;
            p.setColor(color);
            s1.setColor(color); s1.setShadowLayer(dp(10), 0, dp(6), 0x0D101828);
            s2.setColor(color); s2.setShadowLayer(dp(1), 0, dp(1), 0x0A101828);
            b.setStyle(Paint.Style.STROKE); b.setStrokeWidth(Math.max(1, dp(1))); b.setColor(Th.ln);
        }
        Path shape(RectF f) {
            Path path = new Path();
            float t = (corners & 1) != 0 ? r : 0, bo = (corners & 2) != 0 ? r : 0;
            path.addRoundRect(f, new float[]{t, t, t, t, bo, bo, bo, bo}, Path.Direction.CW);
            return path;
        }
        @Override public void draw(Canvas c) {
            RectF f = new RectF(getBounds());
            Path sh = shape(f);
            if (shadow && corners == 3) { c.drawPath(sh, s1); c.drawPath(sh, s2); }
            c.drawPath(sh, p);
            if (Th.dark && corners == 3) { RectF in = new RectF(f); in.inset(b.getStrokeWidth() / 2, b.getStrokeWidth() / 2); c.drawPath(shape(in), b); }
        }
        @Override public void getOutline(Outline o) { if (corners == 3) o.setRoundRect(getBounds(), r); else super.getOutline(o); }
        @Override public void setAlpha(int a) {} @Override public void setColorFilter(ColorFilter cf) {} @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }
    static Drawable card(float r) { return new CardBg(Th.card, r, 3, true); }
    static LinearLayout cardCol(Context c, float r) { LinearLayout l = col(c); l.setBackground(card(r)); return l; }
    static LinearLayout cardRow(Context c, float r) { LinearLayout l = row(c); l.setBackground(card(r)); return l; }

    /** Soft blue glow behind every screen (radial gradients of the mockup body). */
    static final class GlowBg extends Drawable {
        final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        @Override public void draw(Canvas c) {
            Rect b = getBounds(); c.drawColor(Th.bg);
            float w = b.width(), h = Math.max(b.height(), dp(600)), vh = dp(800);
            drawEllipse(c, w * 0.85f, -0.05f * vh, w * 1.2f, vh * 0.45f, Th.glow1, 0.6f);
            if (!Th.dark) drawEllipse(c, -0.1f * w, 0.10f * vh, w * 0.8f, vh * 0.35f, Th.glow2, 0.7f);
        }
        void drawEllipse(Canvas c, float cx, float cy, float rx, float ry, int col, float stop) {
            RadialGradient g = new RadialGradient(0, 0, 1, new int[]{col, col & 0x00FFFFFF}, new float[]{0, stop}, Shader.TileMode.CLAMP);
            Matrix m = new Matrix(); m.setScale(rx, ry); m.postTranslate(cx, cy); g.setLocalMatrix(m);
            p.setShader(g); c.drawRect(getBounds(), p); p.setShader(null);
        }
        @Override public void setAlpha(int a) {} @Override public void setColorFilter(ColorFilter cf) {} @Override public int getOpacity() { return PixelFormat.OPAQUE; }
    }

    static void ripple(View v, float radius) {
        if (Build.VERSION.SDK_INT < 23) return;
        GradientDrawable mask = round(0xFFFFFFFF, radius);
        v.setForeground(new RippleDrawable(ColorStateList.valueOf(Th.dark ? 0x22FFFFFF : 0x14000000), null, mask));
        v.setClickable(true);
    }
    static <T extends View> T click(T v, float radius, View.OnClickListener l) { ripple(v, radius); v.setOnClickListener(l); return v; }

    // ------------------------------------------------------------ icon + tile
    static final class IconView extends View {
        String name; int color; float sw, size;
        IconView(Context c, String name, float sizeDp, float sw, int color) { super(c); this.name = name; this.size = sizeDp; this.sw = sw; this.color = color; }
        void set(String n, int col) { name = n; color = col; invalidate(); }
        void color(int col) { color = col; invalidate(); }
        @Override protected void onMeasure(int w, int h) { setMeasuredDimension(resolveSize(dp(size), w), resolveSize(dp(size), h)); }
        @Override protected void onDraw(Canvas c) { Ic.draw(c, name, getWidth() / 2f, getHeight() / 2f, dp(size), sw, color); }
    }
    static IconView icon(Context c, String n, float size, float sw, int color) { return new IconView(c, n, size, sw, color); }

    static FrameLayout tile(Context c, String icon, float box, float radius, int bg, int fg, float isz, float sw) {
        FrameLayout f = new FrameLayout(c);
        f.setBackground(round(bg, radius));
        IconView iv = icon(c, icon, isz, sw, fg);
        f.addView(iv, new FrameLayout.LayoutParams(W, W, Gravity.CENTER));
        f.setLayoutParams(new LinearLayout.LayoutParams(dp(box), dp(box)));
        return f;
    }
    /** Round 40dp white button with an icon (top bars). */
    static FrameLayout circleBtn(Context c, String icon, float isz, float sw, View.OnClickListener l) {
        FrameLayout f = tile(c, icon, 40, 20, Th.card, Th.tx, isz, sw);
        return click(f, 20, l);
    }

    // ------------------------------------------------------------ controls
    static final class Toggle extends View {
        boolean on; final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG); Runnable onChange;
        Toggle(Context c, boolean on) { super(c); this.on = on; setOnClickListener(v -> { this.on = !this.on; invalidate(); if (onChange != null) onChange.run(); }); }
        @Override protected void onMeasure(int w, int h) { setMeasuredDimension(dp(44), dp(26)); }
        @Override protected void onDraw(Canvas c) {
            float w = getWidth(), h = getHeight(); p.clearShadowLayer();
            p.setColor(on ? Th.acc : Th.tog); c.drawRoundRect(new RectF(0, 0, w, h), h / 2, h / 2, p);
            float cx = on ? w - dp(13) : dp(13);
            p.setColor(0xFFFFFFFF); p.setShadowLayer(dp(1.5f), 0, dp(1), 0x33000000);
            c.drawCircle(cx, h / 2, dp(10), p); p.clearShadowLayer();
        }
    }

    /** Segmented control. */
    static LinearLayout seg(Context c, String[] labels, String[] icons, int sel, java.util.function.IntConsumer on) {
        LinearLayout s = row(c); s.setBackground(round(Th.chip, 14)); s.setPadding(dp(3), dp(3), dp(3), dp(3));
        for (int i = 0; i < labels.length; i++) {
            final int k = i;
            LinearLayout it = row(c); it.setGravity(Gravity.CENTER);
            boolean act = i == sel;
            if (act) it.setBackground(new CardBg(Th.card, 11, 3, false) { { s2.setShadowLayer(dp(1.5f), 0, dp(1), 0x1A101828); } @Override public void draw(Canvas cv) { cv.drawRoundRect(new RectF(getBounds()), r, r, s2); } });
            if (icons != null && icons[i] != null) { add(it, icon(c, icons[i], 15, 1.9f, act ? Th.tx : Th.tx2)); add(it, space(c, 6, 1)); }
            TextView tv = t(c, labels[i], bangla(labels[i]) ? 15 : 13, 560, act ? Th.tx : Th.tx2); add(it, tv);
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, dp(34), 1); if (i > 0) p.leftMargin = dp(2);
            s.addView(it, p);
            click(it, 11, v -> on.accept(k));
        }
        return s;
    }

    static TextView chip(Context c, String label, boolean on, float h, float padH, float size) {
        TextView v = t(c, label, size, 550, on ? 0xFFFFFFFF : Th.tx);
        v.setGravity(Gravity.CENTER); v.setPadding(dp(padH), 0, dp(padH), 0);
        v.setBackground(round(on ? Th.acc : Th.chip, 12));
        v.setMinHeight(dp(h)); v.setHeight(dp(h));
        if (on) { Drawable d = new IconDrawable("check", 14, 2.4f, 0xFFFFFFFF); d.setBounds(0, 0, dp(14), dp(14)); v.setCompoundDrawables(d, null, null, null); v.setCompoundDrawablePadding(dp(6)); }
        ripple(v, 12);
        return v;
    }
    static final class IconDrawable extends Drawable {
        final String n; final float size, sw; int color;
        IconDrawable(String n, float size, float sw, int color) { this.n = n; this.size = size; this.sw = sw; this.color = color; }
        @Override public void draw(Canvas c) { Rect b = getBounds(); Ic.draw(c, n, b.exactCenterX(), b.exactCenterY(), dp(size), sw, color); }
        @Override public int getIntrinsicWidth() { return dp(size); } @Override public int getIntrinsicHeight() { return dp(size); }
        @Override public void setAlpha(int a) {} @Override public void setColorFilter(ColorFilter cf) {} @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

    /** Flex-wrap container for chips (mockup flex-wrap gap). */
    static final class Flow extends ViewGroup {
        final int gap, vgap;
        Flow(Context c, float gap, float vgap) { super(c); this.gap = dp(gap); this.vgap = dp(vgap); }
        @Override protected void onMeasure(int ws, int hs) {
            int w = MeasureSpec.getSize(ws), x = 0, y = 0, lineH = 0;
            for (int i = 0; i < getChildCount(); i++) {
                View ch = getChildAt(i); ch.measure(MeasureSpec.makeMeasureSpec(w, MeasureSpec.AT_MOST), MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED));
                if (x > 0 && x + ch.getMeasuredWidth() > w) { x = 0; y += lineH + vgap; lineH = 0; }
                x += ch.getMeasuredWidth() + gap; lineH = Math.max(lineH, ch.getMeasuredHeight());
            }
            setMeasuredDimension(w, y + lineH);
        }
        @Override protected void onLayout(boolean ch, int l, int t, int r, int b) {
            int w = r - l, x = 0, y = 0, lineH = 0;
            for (int i = 0; i < getChildCount(); i++) {
                View v = getChildAt(i);
                if (x > 0 && x + v.getMeasuredWidth() > w) { x = 0; y += lineH + vgap; lineH = 0; }
                v.layout(x, y, x + v.getMeasuredWidth(), y + v.getMeasuredHeight());
                x += v.getMeasuredWidth() + gap; lineH = Math.max(lineH, v.getMeasuredHeight());
            }
        }
    }

    /** Primary gradient button or tonal button. kind: 0 primary, 1 tonal, 2 danger, 3 white-on-blue, 4 glass-on-blue */
    static LinearLayout btn(Context c, String icon, String label, int kind, float h, float size, View.OnClickListener l) {
        LinearLayout b = row(c); b.setGravity(Gravity.CENTER);
        int fg;
        switch (kind) {
            case 0: b.setBackground(new PrimaryBg(h / 2)); fg = 0xFFFFFFFF; break;
            case 1: b.setBackground(round(Th.accs, h / 2)); fg = Th.acc; break;
            case 2: b.setBackground(round(Th.dark ? 0xFF2E1517 : 0xFFFDECEC, h / 2)); fg = Th.dark ? 0xFFF87171 : 0xFFC62828; break;
            case 3: b.setBackground(round(0xFFFFFFFF, h / 2)); fg = 0xFF0B5FC6; break;
            default: b.setBackground(round(0x29FFFFFF, h / 2)); fg = 0xFFFFFFFF; break;
        }
        if (icon != null) { add(b, icon(c, icon, size + 3.5f, 2f, fg)); add(b, space(c, 8, 1)); }
        add(b, t(c, label, size, kind == 3 ? 650 : 600, fg));
        b.setMinimumHeight(dp(h));
        click(b, h / 2, l);
        return b;
    }
    static final class PrimaryBg extends Drawable {
        final float r; final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG), sh = new Paint(Paint.ANTI_ALIAS_FLAG); boolean shadow = true;
        PrimaryBg(float r) { this.r = dp(r); }
        @Override public void draw(Canvas c) {
            RectF f = new RectF(getBounds());
            int a = Th.dark ? 0xFF4F92F7 : 0xFF1A74E0, b = Th.dark ? 0xFF2F78E6 : 0xFF0B62C8;
            if (shadow && !Th.dark) { sh.setColor(b); sh.setShadowLayer(dp(8), 0, dp(6), 0x470B67D0); c.drawRoundRect(f, r, r, sh); }
            p.setShader(new LinearGradient(0, f.top, 0, f.bottom, a, b, Shader.TileMode.CLAMP));
            c.drawRoundRect(f, r, r, p);
        }
        @Override public void setAlpha(int a) {} @Override public void setColorFilter(ColorFilter cf) {} @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

    /** Five-stop compression level slider. */
    static final class Slider extends View {
        int stop; final int n; final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG); java.util.function.IntConsumer on;
        Slider(Context c, int n, int stop) { super(c); this.n = n; this.stop = stop; }
        @Override protected void onMeasure(int w, int h) { setMeasuredDimension(MeasureSpec.getSize(w), dp(28)); }
        float x(int i) { float pad = dp(11); return pad + (getWidth() - 2 * pad) * i / (n - 1f); }
        @Override protected void onDraw(Canvas c) {
            float cy = dp(14.5f), th = dp(5);
            p.setShader(null); p.setColor(Th.chip); c.drawRoundRect(new RectF(dp(0), cy - th / 2, getWidth(), cy + th / 2), th / 2, th / 2, p);
            float fx = x(stop);
            p.setShader(new LinearGradient(0, 0, fx, 0, 0xFF5AA0FF, Th.acc, Shader.TileMode.CLAMP));
            c.drawRoundRect(new RectF(0, cy - th / 2, fx, cy + th / 2), th / 2, th / 2, p); p.setShader(null);
            p.setColor(0xFFFFFFFF); p.setShadowLayer(dp(4), 0, dp(2), 0x590B67D0); c.drawCircle(fx, cy, dp(11), p); p.clearShadowLayer();
            p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(dp(2)); p.setColor(Th.acc); c.drawCircle(fx, cy, dp(10), p); p.setStyle(Paint.Style.FILL);
        }
        @Override public boolean onTouchEvent(MotionEvent e) {
            if (e.getAction() == MotionEvent.ACTION_DOWN) getParent().requestDisallowInterceptTouchEvent(true);
            int best = 0; float bd = 1e9f; for (int i = 0; i < n; i++) { float d = Math.abs(e.getX() - x(i)); if (d < bd) { bd = d; best = i; } }
            if (best != stop) { stop = best; invalidate(); if (on != null) on.accept(stop); }
            return true;
        }
    }

    /** Gradient progress ring (extract progress screen). */
    static final class Ring extends View {
        float v; int color2 = 0; final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        Ring(Context c) { super(c); p.setStyle(Paint.Style.STROKE); p.setStrokeCap(Paint.Cap.ROUND); }
        void set(float f) { v = Math.max(0, Math.min(1, f)); invalidate(); }
        @Override protected void onDraw(Canvas c) {
            float s = Math.min(getWidth(), getHeight()), sw = s * 12f / 190f, r = s * 84f / 190f, cx = getWidth() / 2f, cy = getHeight() / 2f;
            p.setStrokeWidth(sw); p.setShader(null); p.setColor(Th.dark ? 0xFF232B38 : 0xFFE6ECF5);
            c.drawCircle(cx, cy, r, p);
            if (v <= 0) return;
            int a = color2 != 0 ? color2 : 0xFF5AA0FF, b = color2 != 0 ? color2 : Th.acc;
            p.setShader(new LinearGradient(cx - r, cy - r, cx + r, cy + r, a, b, Shader.TileMode.CLAMP));
            c.drawArc(new RectF(cx - r, cy - r, cx + r, cy + r), -90, 360 * v, false, p);
            p.setShader(null);
        }
    }

    /** Thin progress or stacked storage bar. */
    static final class Bar extends View {
        float[] parts = {0}; int[] colors = {0}; boolean gradient = true; float h = 8; final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        Bar(Context c, float h) { super(c); this.h = h; }
        void set(float f) { parts = new float[]{f}; gradient = true; invalidate(); }
        void stack(float[] f, int[] col) { parts = f; colors = col; gradient = false; invalidate(); }
        @Override protected void onMeasure(int w, int hs) { setMeasuredDimension(MeasureSpec.getSize(w), dp(h)); }
        @Override protected void onDraw(Canvas c) {
            float w = getWidth(), hh = getHeight(), r = hh / 2;
            Path clip = new Path(); clip.addRoundRect(new RectF(0, 0, w, hh), r, r, Path.Direction.CW);
            c.save(); c.clipPath(clip);
            p.setShader(null); p.setColor(Th.chip); c.drawRect(0, 0, w, hh, p);
            float x = 0;
            for (int i = 0; i < parts.length; i++) {
                float pw = w * Math.max(0, Math.min(1, parts[i]));
                if (gradient) { p.setShader(new LinearGradient(0, 0, Math.max(1, pw), 0, 0xFF5AA0FF, Th.acc, Shader.TileMode.CLAMP)); c.drawRoundRect(new RectF(x, 0, x + pw, hh), r, r, p); p.setShader(null); }
                else { p.setColor(colors[i]); c.drawRect(x, 0, x + pw, hh, p); }
                x += pw;
            }
            c.restore();
        }
    }

    /** 22dp checkbox. */
    static final class Check extends View {
        boolean on; final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        Check(Context c) { super(c); }
        void set(boolean v) { on = v; invalidate(); }
        @Override protected void onMeasure(int w, int h) { setMeasuredDimension(dp(22), dp(22)); }
        @Override protected void onDraw(Canvas c) {
            RectF f = new RectF(dp(0.8f), dp(0.8f), getWidth() - dp(0.8f), getHeight() - dp(0.8f)); float r = dp(7);
            if (on) { p.setStyle(Paint.Style.FILL); p.setColor(Th.acc); c.drawRoundRect(f, r, r, p); Ic.draw(c, "check", getWidth() / 2f, getHeight() / 2f, dp(14), 3, 0xFFFFFFFF); }
            else { p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(dp(1.6f)); p.setColor(Th.dark ? 0xFF4A5363 : 0xFFC5CCD8); c.drawRoundRect(f, r, r, p); }
        }
    }

    static TextView badge(Context c, String s, int bg, int fg, float size, float padH, float padV, float r) {
        TextView v = t(c, s, size, 700, fg); ls(v, 0.3f, size);
        v.setBackground(round(bg, r)); v.setPadding(dp(padH), dp(padV), dp(padH), dp(padV));
        return v;
    }

    static EditText field(Context c, String hint, boolean password) {
        EditText e = new EditText(c);
        e.setBackground(null); e.setPadding(0, 0, 0, 0); e.setTextColor(Th.tx); e.setHintTextColor(Th.tx3);
        e.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14 * FS); e.setTypeface(inter(c, 550)); e.setHint(hint); e.setSingleLine(true);
        if (password) { e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD); e.setTypeface(inter(c, 550)); }
        return e;
    }
    /** Rounded bordered field container (46dp). */
    static LinearLayout fieldBox(Context c) {
        LinearLayout f = row(c); f.setBackground(roundStroke(Th.card, 16, Th.ln, 1.2f)); f.setPadding(dp(14), 0, dp(14), 0);
        f.setMinimumHeight(dp(46)); return f;
    }

    static void toast(Context c, String s) { Toast.makeText(c, s, Toast.LENGTH_SHORT).show(); }
}
