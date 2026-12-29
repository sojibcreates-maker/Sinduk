package com.sojib.sinduk;

import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;
import android.view.View;
import android.widget.*;
import org.json.JSONArray;
import org.json.JSONObject;

import java.io.*;
import java.net.HttpURLConnection;
import java.net.URL;

/**
 * Built-in updater. Reads GitHub releases of sojibcreates-maker/Sinduk, keeps only tags "android-vX.Y"
 * (the Windows app uses "vX.Y.Z" tags), and installs asset Sinduk-Android-vX.Y.apk.
 */
final class Updater {
    private Updater() {}
    static final class Rel { String version, notes, apkUrl, page; long size; }

    static int cmp(String a, String b) {
        String[] x = a.split("\\."), y = b.split("\\.");
        for (int i = 0; i < Math.max(x.length, y.length); i++) {
            int p = i < x.length ? num(x[i]) : 0, q = i < y.length ? num(y[i]) : 0;
            if (p != q) return Integer.compare(p, q);
        }
        return 0;
    }
    static int num(String s) { try { return Integer.parseInt(s.replaceAll("\\D.*", "")); } catch (Exception e) { return 0; } }

    /** Newest android release, or null. Network call: run off the UI thread. */
    static Rel latest() throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL("https://api.github.com/repos/" + BuildInfo.REPO + "/releases?per_page=30").openConnection();
        c.setRequestProperty("Accept", "application/vnd.github+json"); c.setRequestProperty("User-Agent", "Sinduk-Android/" + BuildInfo.VERSION);
        c.setConnectTimeout(12000); c.setReadTimeout(15000);
        if (c.getResponseCode() != 200) throw new IOException("GitHub answered " + c.getResponseCode());
        String body; try (InputStream in = c.getInputStream()) { ByteArrayOutputStream o = new ByteArrayOutputStream(); Store.copy(in, o); body = o.toString("UTF-8"); }
        return pick(body);
    }
    static Rel pick(String json) {
        try {
            JSONArray a = new JSONArray(json); Rel best = null;
            for (int i = 0; i < a.length(); i++) {
                JSONObject r = a.getJSONObject(i);
                String tag = r.optString("tag_name");
                if (!tag.startsWith("android-v") || r.optBoolean("draft") || r.optBoolean("prerelease")) continue;
                String v = tag.substring("android-v".length());
                if (best != null && cmp(v, best.version) <= 0) continue;
                JSONArray as = r.optJSONArray("assets"); String url = null; long size = 0;
                if (as != null) for (int k = 0; k < as.length(); k++) {
                    JSONObject x = as.getJSONObject(k); String n = x.optString("name");
                    if (n.equals("Sinduk-Android-v" + v + ".apk") || (url == null && n.endsWith(".apk"))) { url = x.optString("browser_download_url"); size = x.optLong("size"); }
                }
                if (url == null) continue;
                Rel rel = new Rel(); rel.version = v; rel.notes = r.optString("body"); rel.apkUrl = url; rel.size = size; rel.page = r.optString("html_url"); best = rel;
            }
            return best;
        } catch (Exception e) { return null; }
    }

    static void autoCheck(final Main m) {
        long last = Store.prefs(m).getLong("updCheck", 0);
        if (System.currentTimeMillis() - last < 24 * 3600 * 1000L) return;
        new Thread(() -> {
            try {
                Rel r = latest();
                Store.prefs(m).edit().putLong("updCheck", System.currentTimeMillis()).apply();
                if (r != null && cmp(r.version, BuildInfo.VERSION) > 0 && !r.version.equals(Store.prefs(m).getString("updSkip", ""))) m.ui.post(() -> sheet(m, r));
            } catch (Exception ignore) {}
        }, "update").start();
    }

    static void manual(final Main m) {
        final View loading = m.loadingOverlay();
        new Thread(() -> {
            try {
                Rel r = latest();
                Store.prefs(m).edit().putLong("updCheck", System.currentTimeMillis()).apply();
                m.ui.post(() -> {
                    m.root.removeView(loading);
                    if (r != null && cmp(r.version, BuildInfo.VERSION) > 0) sheet(m, r);
                    else { SettingsTab.updateLine = "Version " + BuildInfo.VERSION + " · " + L.t("up to date"); Ui.toast(m, (L.bn ? "সর্বশেষ সংস্করণ চলছে " : "You have the latest version ") + BuildInfo.VERSION); if (m.tab == 4 && m.stack.isEmpty()) m.refreshTab(); }
                });
            } catch (final Exception e) { m.ui.post(() -> { m.root.removeView(loading); Ui.toast(m, (L.bn ? "আপডেট দেখা গেল না: " : "Couldn't check: ") + e.getMessage()); }); }
        }, "update").start();
    }

    static void sheet(final Main m, final Rel r) {
        final Runnable[] c = new Runnable[1];
        LinearLayout b = Ui.col(m);
        b.addView(m.sheetHead(L.t("Update available"), "Sinduk " + r.version + (r.size > 0 ? " · " + Engine.human(r.size) : "") + (L.bn ? " · এখন " : " · you have ") + BuildInfo.VERSION, c));
        b.addView(m.label(L.t("What's new")));
        String notes = r.notes == null || r.notes.trim().isEmpty() ? "—" : r.notes.replace("\r", "").replaceAll("(?m)^#+\\s*", "").replaceAll("\\*\\*", "").trim();
        if (notes.length() > 1500) notes = notes.substring(0, 1500) + "…";
        TextView t = Ui.t(m, notes, 13, 400, Th.tx); t.setLineSpacing(Ui.dp(3), 1); t.setBackground(Ui.round(Th.bg, 16)); t.setPadding(Ui.dp(14), Ui.dp(12), Ui.dp(14), Ui.dp(12));
        b.addView(t);
        final Ui.Bar bar = new Ui.Bar(m, 6); bar.setVisibility(View.GONE); b.addView(bar, Ui.lpm(0, 14, 0, 0));
        final TextView st = Ui.t(m, "", 12, 500, Th.tx2); b.addView(st, Ui.lpm(0, 6, 0, 0));
        final LinearLayout go = Ui.btn(m, "download", L.t("Download & install"), 0, 50, 15, null);
        go.setOnClickListener(v -> { go.setEnabled(false); go.setAlpha(0.6f); download(m, r, bar, st, go); });
        b.addView(go, Ui.lpm(0, 12, 0, 0));
        LinearLayout later = Ui.btn(m, null, L.t("Later"), 1, 46, 14, v -> { Store.prefs(m).edit().putString("updSkip", r.version).apply(); c[0].run(); });
        b.addView(later, Ui.lpm(0, 10, 0, 0));
        c[0] = m.sheet(b, false);
    }

    static void download(final Main m, final Rel r, final Ui.Bar bar, final TextView st, final View go) {
        bar.setVisibility(View.VISIBLE); bar.set(0);
        new Thread(() -> {
            try {
                File dir = new File(m.getCacheDir(), "updates"); dir.mkdirs();
                File out = new File(dir, "Sinduk-Android-v" + r.version + ".apk");
                HttpURLConnection c = (HttpURLConnection) new URL(r.apkUrl).openConnection();
                c.setInstanceFollowRedirects(true); c.setRequestProperty("User-Agent", "Sinduk-Android/" + BuildInfo.VERSION);
                long total = c.getContentLengthLong() > 0 ? c.getContentLengthLong() : r.size;
                try (InputStream in = c.getInputStream(); OutputStream o = new FileOutputStream(out)) {
                    byte[] buf = new byte[1 << 16]; long done = 0; int n; long lastUi = 0;
                    while ((n = in.read(buf)) > 0) {
                        o.write(buf, 0, n); done += n;
                        if (System.currentTimeMillis() - lastUi > 150) { lastUi = System.currentTimeMillis(); final long d = done; m.ui.post(() -> { bar.set(total > 0 ? d / (float) total : 0); st.setText(Engine.human(d) + (total > 0 ? " / " + Engine.human(total) : "")); }); }
                    }
                }
                if (total > 0 && out.length() != total) throw new IOException("Download incomplete");
                m.ui.post(() -> { bar.set(1); st.setText(L.bn ? "ইনস্টল হচ্ছে…" : "Opening installer…"); install(m, out); go.setEnabled(true); go.setAlpha(1); });
            } catch (final Exception e) { m.ui.post(() -> { st.setText((L.bn ? "ডাউনলোড ব্যর্থ: " : "Download failed: ") + e.getMessage()); go.setEnabled(true); go.setAlpha(1); }); }
        }, "update-dl").start();
    }

    static void install(Main m, File apk) {
        if (Build.VERSION.SDK_INT >= 26 && !m.getPackageManager().canRequestPackageInstalls()) {
            Ui.toast(m, L.bn ? "সিন্দুককে অ্যাপ ইনস্টল করার অনুমতি দিন, তারপর আবার চাপুন" : "Allow Sinduk to install apps, then tap again");
            try { m.startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + m.getPackageName()))); } catch (Exception ignore) {}
            return;
        }
        Intent i = new Intent(Intent.ACTION_VIEW).setDataAndType(FileShare.uri(apk), "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
        try { m.startActivity(i); } catch (Exception e) { Ui.toast(m, String.valueOf(e.getMessage())); }
    }
}
