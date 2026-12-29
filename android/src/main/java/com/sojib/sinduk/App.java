package com.sojib.sinduk;

import android.app.Application;
import java.io.File;
import java.io.FileWriter;
import java.io.PrintWriter;

/** Loads the 7-Zip engine early and keeps a crash log (files/crash.txt). */
public class App extends Application {
    @Override public void onCreate() {
        super.onCreate();
        final Thread.UncaughtExceptionHandler def = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((t, e) -> {
            try (PrintWriter w = new PrintWriter(new FileWriter(new File(getFilesDir(), "crash.txt")))) { e.printStackTrace(w); } catch (Exception ignore) {}
            if (def != null) def.uncaughtException(t, e);
        });
        new Thread(Engine::init, "7z-init").start();
    }
}
