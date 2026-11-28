package com.ast2012a.clinicalmaster;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Process;

import java.io.PrintWriter;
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
            ex.printStackTrace(new PrintWriter(sw));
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
}
