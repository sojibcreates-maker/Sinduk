package com.sojib.sinduk;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import java.util.HashMap;
import java.util.Map;

/** Draws Lucide outline icons (stroke, round caps) from IcData path strings. */
final class Ic {
    private static final Map<String, Path> cache = new HashMap<>();
    private static Map<String, String> data;

    static synchronized Path path(String name) {
        Path p = cache.get(name);
        if (p != null) return p;
        if (data == null) { data = new HashMap<>(); for (String[] e : IcData.ALL) data.put(e[0], e[1]); }
        String d = data.get(name);
        if (d == null) d = data.get("file");
        p = parse(d);
        cache.put(name, p);
        return p;
    }

    static Path parse(String d) {
        Path p = new Path();
        int i = 0, n = d.length();
        float[] a = new float[6];
        while (i < n) {
            char c = d.charAt(i++);
            int need = c == 'M' || c == 'L' ? 2 : c == 'C' ? 6 : c == 'Q' ? 4 : 0;
            for (int k = 0; k < need; k++) {
                while (i < n && (d.charAt(i) == ' ' || d.charAt(i) == ',')) i++;
                int s = i;
                if (i < n && (d.charAt(i) == '-' || d.charAt(i) == '+')) i++;
                while (i < n && (Character.isDigit(d.charAt(i)) || d.charAt(i) == '.' || d.charAt(i) == 'e')) i++;
                a[k] = Float.parseFloat(d.substring(s, i));
            }
            switch (c) {
                case 'M': p.moveTo(a[0], a[1]); break;
                case 'L': p.lineTo(a[0], a[1]); break;
                case 'C': p.cubicTo(a[0], a[1], a[2], a[3], a[4], a[5]); break;
                case 'Q': p.quadTo(a[0], a[1], a[2], a[3]); break;
                case 'Z': p.close(); break;
                default: break;
            }
        }
        return p;
    }

    private static final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    static { paint.setStyle(Paint.Style.STROKE); paint.setStrokeCap(Paint.Cap.ROUND); paint.setStrokeJoin(Paint.Join.ROUND); }

    /** Draws icon centred at (cx, cy) with the given pixel size; sw is the stroke width in 24-grid units. */
    static void draw(Canvas c, String name, float cx, float cy, float size, float sw, int color) {
        synchronized (paint) {
            float s = size / 24f;
            c.save();
            c.translate(cx - size / 2f, cy - size / 2f);
            c.scale(s, s);
            paint.setColor(color);
            paint.setStrokeWidth(sw);
            c.drawPath(path(name), paint);
            c.restore();
        }
    }
}
