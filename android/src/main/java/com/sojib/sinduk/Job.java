package com.sojib.sinduk;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

/** One extract / create / test / convert operation and its live progress. */
final class Job {
    static final int EXTRACT = 0, CREATE = 1, TEST = 2, CONVERT = 3, EDIT = 4, COPY = 5, MOVE = 6, DELETE = 7, REPAIR = 8;
    static final int RUNNING = 0, PAUSED = 1, DONE = 2, FAILED = 3, CANCELLED = 4, QUEUED = 5;

    interface Body { Engine.Result run(Job j) throws Exception; }

    final int type; final String title; String where; File outDir; Body body; Runnable after;
    volatile long total, done, start, pausedAt, pausedTotal, end;
    volatile int filesTotal, filesDone, state = QUEUED;
    volatile boolean cancel;
    volatile int repairFailed;
    volatile String message, error;
    Engine.Result result;
    final List<String[]> planned = new ArrayList<>(); // {path, size}
    final List<Object[]> lines = new ArrayList<>();   // {path, size(Long), state(Integer 0 run,1 ok,2 fail), fileDone(Long)}
    final Object lock = new Object();
    int id;

    Job(int type, String title, String where) { this.type = type; this.title = title; this.where = where; }

    String verb() {
        switch (type) {
            case EXTRACT: return L.t("Extracting"); case CREATE: return L.t("Compressing"); case TEST: return L.t("Testing"); case CONVERT: return L.t("Converting");
            case EDIT: return L.t("Updating archive"); case COPY: return L.t("Copying"); case MOVE: return L.t("Moving"); case DELETE: return L.t("Deleting"); default: return L.t("Repairing");
        }
    }
    String icon() {
        switch (type) {
            case EXTRACT: return "arrow-down-to-line"; case CREATE: return "archive"; case TEST: return "shield-check"; case CONVERT: return "refresh-cw";
            case EDIT: return "file-pen"; case COPY: return "copy"; case MOVE: return "scissors"; case DELETE: return "trash-2"; default: return "bandage";
        }
    }
    String tone() {
        if (state == FAILED) return "red";
        switch (type) { case EXTRACT: return "blue"; case CREATE: return "green"; case TEST: return "orange"; case CONVERT: return "violet"; case EDIT: return "teal"; case DELETE: return "red"; case REPAIR: return "rust"; default: return "amber"; }
    }

    boolean finished() { return state == DONE || state == FAILED || state == CANCELLED; }

    float fraction() { return total <= 0 ? (finished() ? 1 : 0) : Math.min(1f, done / (float) total); }

    long elapsedMs() {
        long now = end > 0 ? end : System.currentTimeMillis();
        long p = pausedTotal + (state == PAUSED && pausedAt > 0 ? now - pausedAt : 0);
        return start == 0 ? 0 : Math.max(0, now - start - p);
    }
    long speed() { long e = elapsedMs(); return e < 300 ? 0 : (long) (done * 1000.0 / e); }
    long remainingMs() { long s = speed(); return s <= 0 ? -1 : (long) ((total - done) * 1000.0 / s); }

    void pause(boolean p) {
        synchronized (lock) {
            if (finished()) return;
            if (p && state == RUNNING) { state = PAUSED; pausedAt = System.currentTimeMillis(); }
            else if (!p && state == PAUSED) { pausedTotal += System.currentTimeMillis() - pausedAt; pausedAt = 0; state = RUNNING; lock.notifyAll(); }
        }
    }
    void cancelNow() { cancel = true; synchronized (lock) { lock.notifyAll(); } }

    /** Up to three lines: last finished, current, next waiting (like the mockup). */
    List<Object[]> visibleLines() {
        List<Object[]> out = new ArrayList<>();
        synchronized (lines) {
            int n = lines.size();
            Object[] cur = n > 0 ? lines.get(n - 1) : null;
            for (int i = n - 2; i >= 0 && out.size() < 1; i--) out.add(lines.get(i));
            if (cur != null) out.add(cur);
            int next = filesDone + (cur != null && (Integer) cur[2] == 0 ? 1 : 0);
            while (out.size() < 3 && next < planned.size()) { String[] p = planned.get(next++); out.add(new Object[]{p[0], Long.parseLong(p[1]), -1, 0L}); }
        }
        return out;
    }

    final Engine.Prog prog = new Engine.Prog() {
        public void total(long b) { total = b; }
        public void done(long b) {
            done = b;
            synchronized (lines) { int n = lines.size(); if (n > 0 && (Integer) lines.get(n - 1)[2] == 0) { Object[] l = lines.get(n - 1); long base = (Long) l[4]; l[3] = Math.max(0, b - base); } }
        }
        public void file(String path, long size, int st) {
            synchronized (lines) {
                int n = lines.size();
                if (st == 0) { lines.add(new Object[]{path, size, 0, 0L, done}); if (lines.size() > 64) lines.remove(0); }
                else {
                    for (int i = n - 1; i >= 0; i--) if (lines.get(i)[0].equals(path)) { lines.get(i)[2] = st; lines.get(i)[3] = size; break; }
                    filesDone++;
                }
            }
        }
        public boolean cancelled() { return cancel; }
        public void pauseGate() {
            synchronized (lock) { while (state == PAUSED && !cancel) try { lock.wait(500); } catch (InterruptedException e) { return; } }
        }
    };
}
