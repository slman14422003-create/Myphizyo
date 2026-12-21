package com.ast2012a.clinicalmaster;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Process;

import java.io.StringWriter;

public final class CrashHandler implements Thread.UncaughtExceptionHandler {
    static final String PREFS = "crash_prefs";
    static final String KEY_TRACE = "last_crash_trace";
    static final String KEY_TIME = "last_crash_time";

    private final Context appContext;
    private final Thread.UncaughtExceptionHandler previous;

    private CrashHandler(Context ctx, Thread.UncaughtExceptionHandler previous) {
        this.appContext = ctx.getApplicationContext();
        this.previous = previous;
    }

    static void install(Context ctx) {
        Thread.UncaughtExceptionHandler current = Thread.getDefaultUncaughtExceptionHandler();
        if (current instanceof CrashHandler) return;
        Thread.setDefaultUncaughtExceptionHandler(new CrashHandler(ctx, current));
    }

    @Override
    public void uncaughtException(Thread thread, Throwable ex) {
        if (thread != null && "FinalizerWatchdogDaemon".equals(thread.getName())
                && ex instanceof java.util.concurrent.TimeoutException) {
            return;
        }
        if (isRecoverableBackground(thread, ex)) {
            DiagLog.e("background", "worker thread failed; app kept running", ex);
            return;
        }
        DiagLog.fatal(thread, ex);
        boolean loop = false;
        try {
            SharedPreferences cp = appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
            long now = System.currentTimeMillis();
            long first = cp.getLong("burst_start", 0L);
            int count = cp.getInt("burst_count", 0);
            if (now - first > 20_000L) {
                first = now;
                count = 0;
            }
            count++;
            cp.edit().putLong("burst_start", first).putInt("burst_count", count).commit();
            loop = count > 3;
        } catch (Throwable ignored) {
        }
        try {
            StringWriter sw = new StringWriter();
            sw.append(summary(thread, ex));
            appendSafe(sw, ex);
            SharedPreferences.Editor editor = appContext
                    .getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit();
            editor.putString(KEY_TRACE, sw.toString());
            editor.putLong(KEY_TIME, System.currentTimeMillis());
            editor.commit();

            if (!loop) {
                Intent intent = new Intent(appContext, CrashActivity.class);
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
                appContext.startActivity(intent);
            }
        } catch (Throwable ignored) {
        }
        Process.killProcess(Process.myPid());
        System.exit(10);
    }

    /**
     * A failure on one of our own worker threads (render, OCR, text, I/O pools) must not take the whole
     * app down. The error is logged and the thread ends; executors replace it on the next task.
     */
    private static boolean isRecoverableBackground(Thread thread, Throwable ex) {
        if (thread == null || thread == android.os.Looper.getMainLooper().getThread()) return false;
        String n = thread.getName() == null ? "" : thread.getName();
        boolean ours = n.startsWith("pdf-") || n.startsWith("ocr") || n.startsWith("pool-")
                || n.startsWith("Thread-") || n.startsWith("diag-") || n.startsWith("reminder") || n.startsWith("cache-");
        if (!ours) return false;
        if (ex instanceof VirtualMachineError && !(ex instanceof OutOfMemoryError)) return false;
        try {
            SharedPreferences cp = appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
            long now = System.currentTimeMillis();
            long first = cp.getLong("bg_start", 0L);
            int count = cp.getInt("bg_count", 0);
            if (now - first > 30_000L) {
                first = now;
                count = 0;
            }
            count++;
            cp.edit().putLong("bg_start", first).putInt("bg_count", count).apply();
            return count <= 8;
        } catch (Throwable t) {
            return false;
        }
    }

    private static void appendSafe(StringWriter sw, Throwable ex) {
        Throwable t = ex;
        int guard = 0;
        while (t != null && guard < 10) {
            sw.append(guard == 0 ? "" : "Caused by: ").append(t.getClass().getName()).append('\n');
            for (StackTraceElement e : t.getStackTrace()) sw.append("\tat ").append(e.toString()).append('\n');
            Throwable next = t.getCause();
            t = next == t ? null : next;
            guard++;
        }
    }

    private static String summary(Thread thread, Throwable ex) {
        StringBuilder b = new StringBuilder();
        try {
            Throwable root = ex;
            int guard = 0;
            while (root.getCause() != null && root.getCause() != root && guard++ < 20) root = root.getCause();
            b.append("ROOT CAUSE: ").append(root.getClass().getName());
            b.append('\n');
            StackTraceElement[] st = root.getStackTrace();
            int shown = 0;
            for (int i = 0; st != null && i < st.length && shown < 3; i++) {
                if (st[i].getClassName().startsWith("com.ast2012a") || shown == 0 && i == st.length - 1) {
                    b.append("AT: ").append(st[i]).append('\n');
                    shown++;
                }
            }
            if (shown == 0 && st != null && st.length > 0) b.append("AT: ").append(st[0]).append('\n');
            b.append("THREAD: ").append(thread == null ? "?" : thread.getName()).append('\n');
            b.append("DEVICE: ").append(android.os.Build.MANUFACTURER).append(' ').append(android.os.Build.MODEL)
                    .append(" | Android ").append(android.os.Build.VERSION.RELEASE)
                    .append(" (API ").append(android.os.Build.VERSION.SDK_INT).append(")\n");
            b.append("APP: ").append(BuildConfig.APPLICATION_ID).append(' ').append(BuildConfig.VERSION_NAME)
                    .append(" (").append(BuildConfig.VERSION_CODE).append(")\n");
            Runtime rt = Runtime.getRuntime();
            b.append("MEMORY: used ").append((rt.totalMemory() - rt.freeMemory()) >> 20).append("MB / max ")
                    .append(rt.maxMemory() >> 20).append("MB\n");
            b.append("----------------------------------------\n");
        } catch (Throwable ignored) {
        }
        return b.toString();
    }
}
