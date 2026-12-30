package com.sojib.sinduk;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ShortcutInfo;
import android.content.pm.ShortcutManager;
import android.graphics.*;
import android.graphics.drawable.Icon;
import android.os.Build;
import android.text.TextPaint;
import android.widget.RemoteViews;

import java.util.ArrayList;
import java.util.List;

/**
 * Home-screen widget (Extract / Compress / Browse / Find) and launcher app shortcuts. Each button is drawn as a bitmap
 * with the app's own Lucide icons and fonts (Inter, or Tiro Bangla regular in Bangla), so it matches the app.
 */
public class Widget extends AppWidgetProvider {
    static final String A_EXTRACT = "com.sojib.sinduk.EXTRACT", A_COMPRESS = "com.sojib.sinduk.COMPRESS", A_BROWSE = "com.sojib.sinduk.BROWSE", A_SEARCH = "com.sojib.sinduk.SEARCH";
    static final String[][] BTN = {
        {A_EXTRACT, "arrow-down-to-line", "blue", "Extract"},
        {A_COMPRESS, "archive", "green", "Compress"},
        {A_BROWSE, "folder-open", "amber", "Files"},
        {A_SEARCH, "scan-search", "violet", "Find"},
    };
    static final int[] IDS = {R.id.w1, R.id.w2, R.id.w3, R.id.w4};

    @Override public void onUpdate(Context c, AppWidgetManager wm, int[] ids) { update(c, wm, ids); }

    static void refresh(Context c) {
        AppWidgetManager wm = AppWidgetManager.getInstance(c);
        int[] ids = wm.getAppWidgetIds(new ComponentName(c, Widget.class));
        if (ids != null && ids.length > 0) update(c, wm, ids);
    }

    static void update(Context c, AppWidgetManager wm, int[] ids) {
        Th.apply(c); L.apply(c);
        float d = c.getResources().getDisplayMetrics().density;
        RemoteViews rv = new RemoteViews(c.getPackageName(), R.layout.widget);
        rv.setInt(R.id.wroot, "setBackgroundResource", Th.dark ? R.drawable.widget_bg_dark : R.drawable.widget_bg);
        for (int i = 0; i < BTN.length; i++) {
            rv.setImageViewBitmap(IDS[i], button(c, BTN[i][1], BTN[i][2], L.t(BTN[i][3]), d));
            rv.setContentDescription(IDS[i], L.t(BTN[i][3]));
            Intent in = new Intent(c, Main.class).setAction(BTN[i][0]).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            rv.setOnClickPendingIntent(IDS[i], PendingIntent.getActivity(c, 20 + i, in, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT));
        }
        wm.updateAppWidget(ids, rv);
    }

    /** One widget button: pastel tile with the icon and the label under it (76 x 74 dp). */
    static Bitmap button(Context c, String icon, String tone, String label, float d) {
        int w = Math.round(76 * d), h = Math.round(74 * d);
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(b);
        int[] t = Th.tone(tone);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG); p.setColor(t[0]);
        float box = 42 * d, x = (w - box) / 2f, y = 6 * d;
        cv.drawRoundRect(new RectF(x, y, x + box, y + box), 14 * d, 14 * d, p);
        Ic.draw(cv, icon, w / 2f, y + box / 2f, 21 * d, 1.7f, t[1]);
        TextPaint tp = new TextPaint(Paint.ANTI_ALIAS_FLAG); tp.setColor(Th.tx); tp.setTextAlign(Paint.Align.CENTER);
        boolean bn = Ui.bangla(label);
        tp.setTypeface(bn ? Ui.tiro(c) : Ui.inter(c, 560)); tp.setTextSize((bn ? 13f : 12.5f) * d);
        cv.drawText(label, w / 2f, y + box + 18 * d, tp);
        return b;
    }

    /** Round icon for launcher shortcuts. */
    static Bitmap shortcutIcon(Context c, String icon, String tone) {
        float d = c.getResources().getDisplayMetrics().density; int s = Math.round(48 * d);
        Bitmap b = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888); Canvas cv = new Canvas(b);
        boolean dk = Th.dark; Th.set(false); int[] t = Th.tone(tone); Th.set(dk);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG); p.setColor(t[0]); cv.drawCircle(s / 2f, s / 2f, s / 2f, p);
        Ic.draw(cv, icon, s / 2f, s / 2f, 24 * d, 1.9f, t[1]);
        return b;
    }

    /** Dynamic launcher shortcuts in the app's language. */
    static void shortcuts(Context c) {
        if (Build.VERSION.SDK_INT < 25) return;
        ShortcutManager sm = c.getSystemService(ShortcutManager.class); if (sm == null) return;
        String[][] sc = {{"extract", A_EXTRACT, "arrow-down-to-line", "blue", "Extract archive"}, {"compress", A_COMPRESS, "archive", "green", "Compress files"},
                {"browse", A_BROWSE, "folder-open", "amber", "Browse storage"}, {"find", A_SEARCH, "scan-search", "violet", "Find archives"}};
        List<ShortcutInfo> l = new ArrayList<>();
        for (String[] s : sc) {
            Intent in = new Intent(c, Main.class).setAction(s[1]).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP);
            l.add(new ShortcutInfo.Builder(c, s[0]).setShortLabel(L.t(s[4])).setLongLabel(L.t(s[4])).setIcon(Icon.createWithBitmap(shortcutIcon(c, s[2], s[3]))).setIntent(in).build());
        }
        try { sm.setDynamicShortcuts(l); } catch (Throwable ignore) {}
    }
}
