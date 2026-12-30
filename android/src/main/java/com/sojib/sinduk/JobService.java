package com.sojib.sinduk;

import android.app.*;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;

import java.util.ArrayList;
import java.util.LinkedList;
import java.util.List;

/** Foreground service that runs archive jobs one after another with a progress notification (Pause / Cancel). */
public class JobService extends Service {
    static final String CH = "work", CH_DONE = "done";
    static final LinkedList<Job> queue = new LinkedList<>();
    static final List<Job> history = new ArrayList<>();
    static volatile Job current;
    static int nextId = 1;
    static Thread worker;
    static final Handler main = new Handler(Looper.getMainLooper());
    static final List<Runnable> listeners = new ArrayList<>();

    static void channels(Context c) {
        if (Build.VERSION.SDK_INT < 26) return;
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        NotificationChannel a = new NotificationChannel(CH, "Progress", NotificationManager.IMPORTANCE_LOW); a.setShowBadge(false);
        NotificationChannel b = new NotificationChannel(CH_DONE, "Finished", NotificationManager.IMPORTANCE_DEFAULT);
        nm.createNotificationChannel(a); nm.createNotificationChannel(b);
    }

    /** Queues a job. Runs inside the foreground service when notifications are on, else on a plain thread. */
    static void start(Context c, Job j) {
        synchronized (queue) { j.id = nextId++; queue.add(j); history.add(0, j); if (history.size() > 30) history.remove(history.size() - 1); }
        Context app = c.getApplicationContext();
        if (Store.prefs(c).getBoolean("notif", true)) {
            Intent i = new Intent(app, JobService.class);
            try { if (Build.VERSION.SDK_INT >= 26) app.startForegroundService(i); else app.startService(i); }
            catch (Exception e) { runLoop(app, null); }
        } else runLoop(app, null);
    }

    static synchronized void runLoop(final Context app, final JobService svc) {
        if (worker != null && worker.isAlive()) return;
        worker = new Thread(() -> {
            while (true) {
                Job j;
                synchronized (queue) { j = queue.poll(); }
                if (j == null) break;
                current = j; j.state = Job.RUNNING; j.start = System.currentTimeMillis();
                fire();
                try { j.result = j.body.run(j); j.state = j.result == null || j.result.success() ? Job.DONE : Job.FAILED; if (j.result != null && !j.result.success() && j.error == null) j.error = describe(j.result); }
                catch (Engine.Cancelled e) { j.state = Job.CANCELLED; }
                catch (Engine.NeedPassword e) { j.state = Job.FAILED; j.error = L.t(e.wrong ? "Wrong password" : "Enter password"); }
                catch (Throwable e) { j.state = j.cancel ? Job.CANCELLED : Job.FAILED; j.error = e.getMessage() == null ? e.toString() : e.getMessage(); }
                j.end = System.currentTimeMillis();
                if (j.state == Job.DONE && j.after != null) try { j.after.run(); } catch (Throwable ignore) {}
                if (svc != null) svc.finished(j);
                fire();
            }
            current = null;
            if (svc != null) main.post(() -> { svc.stopForeground(true); svc.stopSelf(); });
        }, "sinduk-job");
        worker.start();
    }
    static String describe(Engine.Result r) {
        if (r.wrongPassword) return L.t("Wrong password");
        StringBuilder sb = new StringBuilder(L.f("%d file(s) failed", r.failed));
        for (int i = 0; i < Math.min(3, r.failedNames.size()); i++) sb.append("\n").append(r.failedNames.get(i));
        return sb.toString();
    }
    static void fire() { main.post(() -> { for (Runnable r : new ArrayList<>(listeners)) r.run(); }); }

    // ------------------------------------------------------------ service
    final Handler h = new Handler(Looper.getMainLooper());
    final Runnable tick = new Runnable() { public void run() { Job j = current; if (j != null) post(j); h.postDelayed(this, 700); } };

    @Override public IBinder onBind(Intent i) { return null; }
    @Override public int onStartCommand(Intent i, int flags, int id) {
        channels(this);
        String a = i == null ? null : i.getAction();
        Job j = current;
        if ("pause".equals(a) && j != null) { j.pause(j.state != Job.PAUSED); post(j); fire(); return START_NOT_STICKY; }
        if ("cancel".equals(a) && j != null) { j.cancelNow(); return START_NOT_STICKY; }
        Notification n = build(j != null ? j : peek());
        if (Build.VERSION.SDK_INT >= 29) startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC); else startForeground(1, n);
        runLoop(getApplicationContext(), this);
        h.removeCallbacks(tick); h.post(tick);
        return START_NOT_STICKY;
    }
    static int queued() { synchronized (queue) { return queue.size(); } }
    static Job peek() { synchronized (queue) { return queue.peek(); } }
    @Override public void onDestroy() { h.removeCallbacks(tick); super.onDestroy(); }

    void post(Job j) { getSystemService(NotificationManager.class).notify(1, build(j)); }

    PendingIntent act(String a) {
        Intent i = new Intent(this, JobService.class).setAction(a);
        return PendingIntent.getService(this, a.hashCode(), i, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }
    PendingIntent openApp(Job j) {
        Intent i = new Intent(this, Main.class).setAction("show-job").addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        if (j != null) i.putExtra("job", j.id);
        return PendingIntent.getActivity(this, 7, i, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }

    Notification build(Job j) {
        Notification.Builder b = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(this, CH) : new Notification.Builder(this);
        b.setSmallIcon(R.drawable.ic_stat).setOngoing(true).setOnlyAlertOnce(true).setShowWhen(false).setContentIntent(openApp(j)).setColor(0xFF0B67D0);
        if (j == null) return b.setContentTitle(L.bn ? "সিন্দুক" : "Sinduk").setContentText(L.t("Starting…")).build();
        int pct = Math.round(j.fraction() * 100);
        String sub = j.state == Job.PAUSED ? L.t("Paused") : j.verb();
        long rem = j.remainingMs();
        String text = Engine.human(j.done) + " / " + Engine.human(j.total) + (rem >= 0 && j.state == Job.RUNNING ? " · " + Fmt.left(rem) : "");
        int q = queued();
        b.setContentTitle(j.title).setContentText(text).setSubText(sub + " · " + pct + "%" + (q > 0 ? " · " + L.f("%d waiting", q) : "")).setProgress(100, pct, j.total <= 0);
        b.addAction(new Notification.Action.Builder(null, L.t(j.state == Job.PAUSED ? "Resume" : "Pause"), act("pause")).build());
        b.addAction(new Notification.Action.Builder(null, L.t("Cancel"), act("cancel")).build());
        return b.build();
    }

    void finished(Job j) {
        if (j.state == Job.CANCELLED) return;
        Notification.Builder b = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(this, CH_DONE) : new Notification.Builder(this);
        String t = j.state == Job.DONE ? j.title + " · " + L.t("Done") : j.title + " · " + L.t("Failed");
        String txt = j.state == Job.DONE ? (j.where != null ? j.where : "") : (j.error == null ? "" : j.error.split("\n")[0]);
        b.setSmallIcon(R.drawable.ic_stat).setContentTitle(t).setContentText(txt).setAutoCancel(true).setContentIntent(openApp(j)).setColor(0xFF0B67D0);
        getSystemService(NotificationManager.class).notify(100 + j.id, b.build());
    }
}
