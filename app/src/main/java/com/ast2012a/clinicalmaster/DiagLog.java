package com.ast2012a.clinicalmaster;

import android.app.Activity;
import android.app.ActivityManager;
import android.app.Application;
import android.app.ApplicationExitInfo;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.Process;
import android.os.StatFs;
import android.os.SystemClock;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Persistent, privacy-safe diagnostics log. Everything stays on the device: nothing here is ever sent
 * anywhere. Entries carry class names, stack traces and short messages only, never patient data.
 */
final class DiagLog {
    static final int INFO = 0;
    static final int WARN = 1;
    static final int ERROR = 2;
    static final int FATAL = 3;

    static final class Entry {
        long time;
        int level;
        String tag = "";
        String thread = "";
        String text = "";
    }

    private static final String DIR = "diag";
    private static final String CUR = "log.txt";
    private static final String OLD = "log.1.txt";
    private static final String TRAIL = "trail.txt";
    private static final String PREFS = "diag_prefs";
    private static final long MAX_BYTES = 160L * 1024L;
    private static final int MAX_MSG = 400;
    private static final int MAX_FRAMES = 28;
    private static final int TRAIL_SIZE = 30;
    private static final char SEP = '\u001e';
    private static final int BURST_LIMIT = 40;
    private static final long BURST_WINDOW_MS = 10_000L;

    private static final Object LOCK = new Object();
    private static final ArrayDeque<String> RING = new ArrayDeque<>();
    private static final AtomicLong lastTick = new AtomicLong(SystemClock.uptimeMillis());

    private static Context app;
    private static File dir;
    private static ExecutorService io;
    private static volatile boolean ready;
    private static volatile int started;
    private static long burstStart;
    private static int burstCount;
    private static String lastKey = "";
    private static long lastKeyAt;
    private static boolean trailDirty;
    private static Handler main;

    private DiagLog() {
    }

    // ------------------------------------------------------------------ setup

    static void init(Application a) {
        if (ready) return;
        try {
            app = a.getApplicationContext();
            dir = new File(app.getFilesDir(), DIR);
            if (!dir.isDirectory()) dir.mkdirs();
            main = new Handler(Looper.getMainLooper());
            io = Executors.newSingleThreadExecutor(r -> {
                Thread t = new Thread(r, "diag-io");
                t.setDaemon(true);
                return t;
            });
            ready = true;
            a.registerActivityLifecycleCallbacks(new Application.ActivityLifecycleCallbacks() {
                @Override
                public void onActivityCreated(Activity act, Bundle b) {
                    crumb("created " + act.getClass().getSimpleName() + (b != null ? " (restored)" : ""));
                }

                @Override
                public void onActivityStarted(Activity act) {
                    started++;
                    if (started == 1) {
                        lastTick.set(SystemClock.uptimeMillis());
                        startTicker();
                    }
                }

                @Override
                public void onActivityResumed(Activity act) {
                    crumb("resumed " + act.getClass().getSimpleName());
                    lastTick.set(SystemClock.uptimeMillis());
                }

                @Override
                public void onActivityPaused(Activity act) {
                    crumb("paused " + act.getClass().getSimpleName());
                }

                @Override
                public void onActivityStopped(Activity act) {
                    started = Math.max(0, started - 1);
                }

                @Override
                public void onActivitySaveInstanceState(Activity act, Bundle b) {
                }

                @Override
                public void onActivityDestroyed(Activity act) {
                    crumb("destroyed " + act.getClass().getSimpleName() + (act.isFinishing() ? " (finishing)" : ""));
                }
            });
            submit(() -> {
                try {
                    harvestExitReasons();
                } catch (Throwable ignored) {
                }
            });
            startStallWatch();
            i("app", "session start " + BuildConfig.VERSION_NAME + " api" + Build.VERSION.SDK_INT);
        } catch (Throwable ignored) {
            ready = false;
        }
    }

    // ------------------------------------------------------------------ public logging API

    static void i(String tag, String msg) {
        add(INFO, tag, msg, null);
    }

    static void w(String tag, String msg) {
        add(WARN, tag, msg, null);
    }

    static void w(String tag, String msg, Throwable t) {
        add(WARN, tag, msg, t);
    }

    static void e(String tag, String msg, Throwable t) {
        add(ERROR, tag, msg, t);
    }

    static void crumb(String what) {
        if (!ready) return;
        String line = new SimpleDateFormat("HH:mm:ss.SSS", Locale.ROOT).format(new Date()) + " " + clip(what, 120);
        synchronized (RING) {
            RING.addLast(line);
            while (RING.size() > TRAIL_SIZE) RING.removeFirst();
            trailDirty = true;
        }
        if (main != null) {
            main.removeCallbacks(trailFlush);
            main.postDelayed(trailFlush, 700L);
        }
    }

    /** Wraps a task so a failure is logged instead of killing the thread silently. */
    static Runnable wrap(final String tag, final Runnable r) {
        return () -> {
            try {
                r.run();
            } catch (Throwable t) {
                e(tag, "background task failed", t);
            }
        };
    }

    static void guard(String tag, Runnable r) {
        try {
            r.run();
        } catch (Throwable t) {
            e(tag, "guarded block failed", t);
        }
    }

    /** Called by the crash handler: written synchronously because the process is about to die. */
    static void fatal(Thread thread, Throwable t) {
        if (!ready) return;
        try {
            Entry en = build(FATAL, "crash", "uncaught exception", t, thread == null ? "?" : thread.getName());
            writeNow(en);
            flushTrailNow();
        } catch (Throwable ignored) {
        }
    }

    // ------------------------------------------------------------------ writing

    private static final Runnable trailFlush = () -> submit(DiagLog::flushTrailNow);

    private static void flushTrailNow() {
        ArrayList<String> copy;
        synchronized (RING) {
            if (!trailDirty) return;
            trailDirty = false;
            copy = new ArrayList<>(RING);
        }
        try {
            StringBuilder sb = new StringBuilder();
            for (String s : copy) sb.append(s).append('\n');
            File f = new File(dir, TRAIL);
            try (FileOutputStream out = new FileOutputStream(f, false)) {
                out.write(sb.toString().getBytes(StandardCharsets.UTF_8));
            }
        } catch (Throwable ignored) {
        }
    }

    private static void submit(Runnable r) {
        ExecutorService ex = io;
        if (ex == null) return;
        try {
            ex.execute(r);
        } catch (Throwable ignored) {
        }
    }

    private static void add(int level, String tag, String msg, Throwable t) {
        if (!ready) return;
        try {
            long now = SystemClock.elapsedRealtime();
            String key = tag + "|" + level + "|" + (t != null ? t.getClass().getName() : clip(msg, 60));
            synchronized (LOCK) {
                if (level < ERROR) {
                    if (now - burstStart > BURST_WINDOW_MS) {
                        burstStart = now;
                        burstCount = 0;
                    }
                    if (++burstCount > BURST_LIMIT) return;
                }
                if (key.equals(lastKey) && now - lastKeyAt < 2000L) return;
                lastKey = key;
                lastKeyAt = now;
            }
            final Entry en = build(level, tag, msg, t, Thread.currentThread().getName());
            submit(() -> writeNow(en));
        } catch (Throwable ignored) {
        }
    }

    private static Entry build(int level, String tag, String msg, Throwable t, String thread) {
        Entry en = new Entry();
        en.time = System.currentTimeMillis();
        en.level = level;
        en.tag = clip(tag, 24);
        en.thread = clip(thread, 28);
        StringBuilder sb = new StringBuilder();
        sb.append(clip(msg, MAX_MSG));
        if (t != null) {
            sb.append('\n');
            appendThrowable(sb, t);
        }
        if (level >= ERROR) {
            sb.append("\n-- memory: ").append(memoryLine());
            ArrayList<String> trail;
            synchronized (RING) {
                trail = new ArrayList<>(RING);
            }
            if (!trail.isEmpty()) {
                sb.append("\n-- last steps:");
                int from = Math.max(0, trail.size() - 10);
                for (int i = from; i < trail.size(); i++) sb.append("\n   ").append(trail.get(i));
            }
        }
        en.text = sb.toString();
        return en;
    }

    private static void appendThrowable(StringBuilder sb, Throwable t) {
        int depth = 0;
        int frames = 0;
        Throwable cur = t;
        while (cur != null && depth < 4) {
            sb.append(depth == 0 ? "" : "Caused by: ").append(cur.getClass().getName());
            String m = cur.getMessage();
            boolean echoesInput = cur instanceof org.json.JSONException || cur instanceof NumberFormatException;
            if (!echoesInput && m != null && !m.isEmpty()) sb.append(": ").append(clip(m, 200));
            sb.append('\n');
            StackTraceElement[] st = cur.getStackTrace();
            int limit = depth == 0 ? MAX_FRAMES : 8;
            for (int i = 0; i < st.length && i < limit && frames < MAX_FRAMES + 20; i++, frames++) {
                sb.append("    at ").append(st[i]).append('\n');
            }
            Throwable next = cur.getCause();
            cur = next == cur ? null : next;
            depth++;
        }
    }

    private static void writeNow(Entry en) {
        if (dir == null) return;
        synchronized (LOCK) {
            try {
                if (!dir.isDirectory()) dir.mkdirs();
                File cur = new File(dir, CUR);
                if (cur.length() > MAX_BYTES) {
                    File old = new File(dir, OLD);
                    if (old.exists()) old.delete();
                    cur.renameTo(old);
                }
                StringBuilder sb = new StringBuilder();
                sb.append(SEP).append(en.time).append('|').append(en.level).append('|')
                        .append(en.tag).append('|').append(en.thread).append('\n')
                        .append(en.text.replace(String.valueOf(SEP), " ")).append('\n');
                try (FileOutputStream out = new FileOutputStream(new File(dir, CUR), true)) {
                    out.write(sb.toString().getBytes(StandardCharsets.UTF_8));
                    if (en.level >= FATAL) out.getFD().sync();
                }
            } catch (Throwable ignored) {
            }
        }
    }

    // ------------------------------------------------------------------ reading

    static List<Entry> read() {
        ArrayList<Entry> all = new ArrayList<>();
        if (dir == null) return all;
        synchronized (LOCK) {
            parseInto(new File(dir, OLD), all);
            parseInto(new File(dir, CUR), all);
        }
        Collections.sort(all, (a, b) -> Long.compare(b.time, a.time));
        return all;
    }

    private static void parseInto(File f, List<Entry> out) {
        if (!f.isFile()) return;
        try (InputStream in = new FileInputStream(f)) {
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) != -1) bo.write(buf, 0, n);
            String all = new String(bo.toByteArray(), StandardCharsets.UTF_8);
            String[] parts = all.split(String.valueOf(SEP));
            for (String p : parts) {
                if (p.isEmpty()) continue;
                int nl = p.indexOf('\n');
                String head = nl < 0 ? p : p.substring(0, nl);
                String body = nl < 0 ? "" : p.substring(nl + 1).trim();
                String[] h = head.split("\\|", 4);
                if (h.length < 4) continue;
                Entry en = new Entry();
                try {
                    en.time = Long.parseLong(h[0]);
                    en.level = Integer.parseInt(h[1]);
                } catch (NumberFormatException e) {
                    continue;
                }
                en.tag = h[2];
                en.thread = h[3];
                en.text = body;
                out.add(en);
            }
        } catch (IOException ignored) {
        }
    }

    static int count(int minLevel) {
        int n = 0;
        for (Entry e : read()) if (e.level >= minLevel) n++;
        return n;
    }

    static void clear() {
        if (dir == null) return;
        synchronized (LOCK) {
            new File(dir, CUR).delete();
            new File(dir, OLD).delete();
        }
        i("diag", "log cleared by user");
    }

    static String levelName(int level) {
        switch (level) {
            case FATAL:
                return "CRASH";
            case ERROR:
                return "ERROR";
            case WARN:
                return "WARN";
            default:
                return "INFO";
        }
    }

    static String formatTime(long t) {
        return new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.ROOT).format(new Date(t));
    }

    static String exportText(Context c) {
        StringBuilder sb = new StringBuilder();
        sb.append("My Phizyo diagnostics\n");
        sb.append(healthText(c)).append('\n');
        sb.append("========================================\n");
        List<Entry> list = read();
        for (int i = list.size() - 1; i >= 0; i--) {
            Entry e = list.get(i);
            sb.append('[').append(formatTime(e.time)).append("] ").append(levelName(e.level)).append(' ')
                    .append(e.tag).append(" (").append(e.thread).append(")\n")
                    .append(e.text).append("\n\n");
        }
        return sb.toString();
    }

    static File exportFile(Context c) throws IOException {
        File out = new File(c.getCacheDir(), "reports");
        if (!out.isDirectory() && !out.mkdirs()) throw new IOException("mkdirs");
        File f = new File(out, "diag_" + new SimpleDateFormat("yyyyMMdd_HHmm", Locale.ROOT).format(new Date()) + ".txt");
        try (FileOutputStream os = new FileOutputStream(f)) {
            os.write(exportText(c).getBytes(StandardCharsets.UTF_8));
        }
        return f;
    }

    // ------------------------------------------------------------------ health

    static String memoryLine() {
        Runtime rt = Runtime.getRuntime();
        long used = (rt.totalMemory() - rt.freeMemory()) >> 20;
        long max = rt.maxMemory() >> 20;
        String sys = "";
        try {
            if (app != null) {
                ActivityManager am = (ActivityManager) app.getSystemService(Context.ACTIVITY_SERVICE);
                if (am != null) {
                    ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo();
                    am.getMemoryInfo(mi);
                    sys = " | device free " + (mi.availMem >> 20) + "MB" + (mi.lowMemory ? " (LOW)" : "");
                }
            }
        } catch (Throwable ignored) {
        }
        return "app " + used + "/" + max + "MB" + sys;
    }

    static long freeStorageMb(Context c) {
        try {
            StatFs fs = new StatFs(c.getFilesDir().getAbsolutePath());
            return fs.getAvailableBytes() >> 20;
        } catch (Throwable t) {
            return -1L;
        }
    }

    static String healthText(Context c) {
        StringBuilder sb = new StringBuilder();
        sb.append("App: ").append(BuildConfig.APPLICATION_ID).append(' ').append(BuildConfig.VERSION_NAME)
                .append(" (").append(BuildConfig.VERSION_CODE).append(")\n");
        sb.append("Device: ").append(Build.MANUFACTURER).append(' ').append(Build.MODEL)
                .append(" | Android ").append(Build.VERSION.RELEASE).append(" (API ").append(Build.VERSION.SDK_INT).append(")\n");
        sb.append("Memory: ").append(memoryLine()).append('\n');
        sb.append("Free storage: ").append(freeStorageMb(c)).append("MB\n");
        return sb.toString();
    }

    static long lastCrashTime(Context c) {
        try {
            return c.getSharedPreferences(CrashHandler.PREFS, Context.MODE_PRIVATE).getLong(CrashHandler.KEY_TIME, 0L);
        } catch (Throwable t) {
            return 0L;
        }
    }

    // ------------------------------------------------------------------ system exit reasons (native crash / ANR / OOM kill)

    private static void harvestExitReasons() {
        if (Build.VERSION.SDK_INT < 30 || app == null) return;
        ActivityManager am = (ActivityManager) app.getSystemService(Context.ACTIVITY_SERVICE);
        if (am == null) return;
        List<ApplicationExitInfo> list = am.getHistoricalProcessExitReasons(app.getPackageName(), 0, 8);
        if (list == null || list.isEmpty()) return;
        SharedPreferences sp = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        long seen = sp.getLong("exit_seen", 0L);
        long max = seen;
        String trail = readTrailFile();
        for (ApplicationExitInfo info : list) {
            long ts = info.getTimestamp();
            if (ts <= seen) continue;
            if (ts > max) max = ts;
            int reason = info.getReason();
            String name;
            int level = WARN;
            switch (reason) {
                case ApplicationExitInfo.REASON_CRASH_NATIVE:
                    name = "NATIVE CRASH (a native library such as the PDF engine or OCR crashed)";
                    level = ERROR;
                    break;
                case ApplicationExitInfo.REASON_ANR:
                    name = "ANR (the app stopped responding)";
                    level = ERROR;
                    break;
                case ApplicationExitInfo.REASON_LOW_MEMORY:
                    name = "KILLED FOR LOW MEMORY";
                    break;
                case ApplicationExitInfo.REASON_EXCESSIVE_RESOURCE_USAGE:
                    name = "KILLED FOR EXCESSIVE RESOURCE USE";
                    break;
                case ApplicationExitInfo.REASON_INITIALIZATION_FAILURE:
                    name = "INITIALIZATION FAILURE";
                    level = ERROR;
                    break;
                default:
                    continue;
            }
            StringBuilder sb = new StringBuilder();
            sb.append("Previous run ended: ").append(name).append('\n');
            sb.append("when: ").append(formatTime(ts)).append(" | importance: ").append(info.getImportance())
                    .append(" | pss: ").append(info.getPss() >> 10).append("MB | rss: ").append(info.getRss() >> 10).append("MB\n");
            String desc = info.getDescription();
            if (desc != null && !desc.isEmpty()) sb.append("detail: ").append(clip(desc, 300)).append('\n');
            if (reason == ApplicationExitInfo.REASON_ANR) {
                try (InputStream in = info.getTraceInputStream()) {
                    if (in != null) {
                        byte[] buf = new byte[6000];
                        int n = in.read(buf);
                        if (n > 0) sb.append("-- ANR trace (start)\n").append(new String(buf, 0, n, StandardCharsets.UTF_8)).append('\n');
                    }
                } catch (Throwable ignored) {
                }
            }
            if (!trail.isEmpty()) sb.append("-- last steps before it:\n").append(trail);
            Entry en = new Entry();
            en.time = ts;
            en.level = level;
            en.tag = "system";
            en.thread = "exit-info";
            en.text = sb.toString().trim();
            writeNow(en);
        }
        if (max > seen) sp.edit().putLong("exit_seen", max).apply();
    }

    private static String readTrailFile() {
        try {
            File f = new File(dir, TRAIL);
            if (!f.isFile() || f.length() > 16384) return "";
            try (InputStream in = new FileInputStream(f)) {
                ByteArrayOutputStream bo = new ByteArrayOutputStream();
                byte[] buf = new byte[4096];
                int n;
                while ((n = in.read(buf)) != -1) bo.write(buf, 0, n);
                String all = new String(bo.toByteArray(), StandardCharsets.UTF_8);
                String[] lines = all.split("\n");
                StringBuilder sb = new StringBuilder();
                for (int i = Math.max(0, lines.length - 10); i < lines.length; i++) {
                    if (!lines[i].isEmpty()) sb.append("   ").append(lines[i]).append('\n');
                }
                return sb.toString();
            }
        } catch (Throwable t) {
            return "";
        }
    }

    // ------------------------------------------------------------------ UI-thread stall watch

    private static final Runnable ticker = new Runnable() {
        @Override
        public void run() {
            lastTick.set(SystemClock.uptimeMillis());
            if (started > 0 && main != null) main.postDelayed(this, 400L);
        }
    };

    private static void startTicker() {
        if (main == null) return;
        main.removeCallbacks(ticker);
        main.post(ticker);
    }

    private static void startStallWatch() {
        Thread t = new Thread(() -> {
            try {
                Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND);
            } catch (Throwable ignored) {
            }
            long reportedTick = -1L;
            boolean bigReported = false;
            while (true) {
                try {
                    Thread.sleep(started > 0 ? 700L : 4000L);
                } catch (InterruptedException e) {
                    return;
                }
                if (started <= 0) continue;
                long tick = lastTick.get();
                long stall = SystemClock.uptimeMillis() - tick;
                if (stall < 1500L) {
                    bigReported = false;
                    continue;
                }
                if (tick != reportedTick) {
                    reportedTick = tick;
                    bigReported = false;
                    add(WARN, "ui-stall", "UI thread blocked for " + stall + "ms" + stack(8), null);
                } else if (stall > 5000L && !bigReported) {
                    bigReported = true;
                    add(ERROR, "ui-stall", "UI thread blocked for " + stall + "ms (ANR risk)" + stack(16), null);
                }
            }
        }, "diag-stall");
        t.setDaemon(true);
        t.start();
    }

    private static String stack(int frames) {
        try {
            StackTraceElement[] st = Looper.getMainLooper().getThread().getStackTrace();
            StringBuilder sb = new StringBuilder("\nmain thread at:");
            for (int i = 0; i < st.length && i < frames; i++) sb.append("\n    ").append(st[i]);
            return sb.toString();
        } catch (Throwable t) {
            return "";
        }
    }

    // ------------------------------------------------------------------ helpers

    static String clip(String s, int max) {
        if (s == null) return "";
        s = s.replace('\r', ' ');
        return s.length() <= max ? s : s.substring(0, max) + "…";
    }
}
