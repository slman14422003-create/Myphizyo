package com.ast2012a.clinicalmaster;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.app.Activity;
import android.app.Application;
import android.content.Context;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.StrictMode;
import android.view.FrameMetrics;
import android.view.View;
import android.view.Window;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Arrays;
import java.util.Date;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

final class Perf {
    static volatile boolean ON;
    private static final String PREFS = "perf_prefs";
    private static final String KEY_ON = "anim_log";
    private static final String DIR = "diag";
    private static final String CUR = "anim_log.txt";
    private static final String OLD = "anim_log.1.txt";
    private static final long MAX_BYTES = 4L * 1024L * 1024L;
    private static final long SLOW_FRAME_NS = 24_000_000L;
    private static final Set<String> SKIP = new HashSet<>(Arrays.asList(
            "Spring", "Perf"));
    private static final Map<Activity, Window.OnFrameMetricsAvailableListener> LISTENERS = new WeakHashMap<>();
    private static final ExecutorService IO = Executors.newSingleThreadExecutor();
    private static final SimpleDateFormat STAMP = new SimpleDateFormat("HH:mm:ss.SSS", Locale.ROOT);
    private static volatile String screen = "-";
    private static volatile File dir;

    private static long lastVsync;
    private static long lastTotal;

    private Perf() {}

    static void install(Application app) {
        Context c = app.getApplicationContext();
        dir = new File(c.getFilesDir(), DIR);
        ON = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_ON, false);
        if (BuildConfig.DEBUG) {
            StrictMode.setThreadPolicy(new StrictMode.ThreadPolicy.Builder()
                    .detectDiskReads()
                    .detectDiskWrites()
                    .detectNetwork()
                    .penaltyLog()
                    .build());
        }
        app.registerActivityLifecycleCallbacks(new Application.ActivityLifecycleCallbacks() {
            @Override public void onActivityCreated(Activity a, Bundle b) { }
            @Override public void onActivityStarted(Activity a) { }
            @Override public void onActivityResumed(Activity a) { attach(a); }
            @Override public void onActivityPaused(Activity a) { detach(a); }
            @Override public void onActivityStopped(Activity a) { }
            @Override public void onActivitySaveInstanceState(Activity a, Bundle b) { }
            @Override public void onActivityDestroyed(Activity a) { LISTENERS.remove(a); }
        });
    }

    static void setEnabled(Context c, boolean on) {
        c.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().putBoolean(KEY_ON, on).apply();
        ON = on;
        write("SESSION " + (on ? "on" : "off") + " | " + deviceLine());
    }

    private static String deviceLine() {
        return "model " + Build.MODEL + " android " + Build.VERSION.RELEASE + " app " + BuildConfig.VERSION_NAME;
    }

    private static void attach(final Activity a) {
        screen = a.getClass().getSimpleName();
        if (!ON || LISTENERS.containsKey(a)) return;
        final String name = a.getClass().getSimpleName();
        Window.OnFrameMetricsAvailableListener l = (w, m, dropped) -> {
            if (!ON) return;
            long total = m.getMetric(FrameMetrics.TOTAL_DURATION);
            long vsync = android.os.Build.VERSION.SDK_INT >= 26
                    ? m.getMetric(FrameMetrics.VSYNC_TIMESTAMP) : System.nanoTime() / 8_000_000L;
            if (vsync == lastVsync && total == lastTotal) return;
            lastVsync = vsync;
            lastTotal = total;
            if (total > SLOW_FRAME_NS) {
                write("FRAME " + name + " | " + (total / 1_000_000L) + "ms | dropped " + dropped);
            }
        };
        LISTENERS.put(a, l);
        a.getWindow().addOnFrameMetricsAvailableListener(l, new Handler(Looper.getMainLooper()));
    }

    private static void detach(Activity a) {
        Window.OnFrameMetricsAvailableListener l = LISTENERS.remove(a);
        if (l != null) a.getWindow().removeOnFrameMetricsAvailableListener(l);
    }

    static void anim(String kind, String what, long ms) {
        if (!ON) return;
        write(kind + " | " + screen + " | " + what + " | " + ms + "ms | " + site());
    }

    static void end(String kind, String what, long t0) {
        if (!ON) return;
        write("END " + kind + " | " + screen + " | " + what + " | "
                + ((System.nanoTime() - t0) / 1_000_000L) + "ms");
    }

    static void hook(Animator a, final String where) {
        if (!ON || a == null) return;
        a.addListener(new AnimatorListenerAdapter() {
            private long t0;

            @Override public void onAnimationStart(Animator x) {
                t0 = System.nanoTime();
                write("START VA | " + screen + " | " + where + " | " + x.getDuration() + "ms");
            }

            @Override public void onAnimationEnd(Animator x) {
                write("END VA | " + screen + " | " + where + " | " + ((System.nanoTime() - t0) / 1_000_000L) + "ms");
            }

            @Override public void onAnimationCancel(Animator x) {
                write("CANCEL VA | " + screen + " | " + where);
            }
        });
    }

    static String label(View v) {
        String cls = v.getClass().getSimpleName();
        try {
            return cls + "#" + v.getResources().getResourceEntryName(v.getId());
        } catch (Exception e) {
            return cls;
        }
    }

    static File exportFile(Context c) throws IOException {
        File d = new File(c.getFilesDir(), DIR);
        File cur = new File(d, CUR);
        File old = new File(d, OLD);
        if (!cur.isFile() && !old.isFile()) throw new IOException("empty");
        File out = new File(c.getCacheDir(), "reports");
        if (!out.isDirectory() && !out.mkdirs()) throw new IOException("mkdirs");
        File f = new File(out, "anim_" + new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.ROOT).format(new Date()) + ".txt");
        try (FileOutputStream os = new FileOutputStream(f)) {
            os.write(("Myphizyo motion log\n" + deviceLine() + "\n\n").getBytes(StandardCharsets.UTF_8));
            if (old.isFile()) copy(old, os);
            if (cur.isFile()) copy(cur, os);
        }
        return f;
    }

    static void clear(Context c) {
        final File d = new File(c.getFilesDir(), DIR);
        IO.execute(() -> {
            new File(d, CUR).delete();
            new File(d, OLD).delete();
        });
    }

    private static void copy(File from, FileOutputStream os) throws IOException {
        try (FileInputStream in = new FileInputStream(from)) {
            byte[] buf = new byte[65536];
            int n;
            while ((n = in.read(buf)) > 0) os.write(buf, 0, n);
        }
    }

    private static void write(final String line) {
        final long now = System.currentTimeMillis();
        final File d = dir;
        if (d == null) return;
        IO.execute(() -> {
            try {
                if (!d.isDirectory() && !d.mkdirs()) return;
                File cur = new File(d, CUR);
                if (cur.length() > MAX_BYTES) {
                    File old = new File(d, OLD);
                    if (old.exists()) old.delete();
                    cur.renameTo(old);
                }
                String s = STAMP.format(new Date(now)) + " " + line + "\n";
                try (FileOutputStream os = new FileOutputStream(cur, true)) {
                    os.write(s.getBytes(StandardCharsets.UTF_8));
                }
            } catch (Throwable ignored) {
            }
        });
    }

    private static String site() {
        for (StackTraceElement e : new Throwable().getStackTrace()) {
            String cn = e.getClassName();
            if (!cn.startsWith("com.ast2012a.clinicalmaster.")) continue;
            String s = cn.substring(cn.lastIndexOf('.') + 1).split("\\$")[0];
            if (SKIP.contains(s)) continue;
            return s + "." + e.getMethodName() + ":" + e.getLineNumber();
        }
        return "?";
    }
}
