package com.ast2012a.clinicalmaster;

import android.content.ActivityNotFoundException;
import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.view.WindowManager;

import java.util.concurrent.RejectedExecutionException;

final class SafeLoop {
    private static final int MAX_SWALLOWED = 6;
    private static final long WINDOW_MS = 10_000L;

    private static boolean installed;
    private static int swallowed;
    private static long windowStart;

    private SafeLoop() {
    }

    static void install(Context ctx) {
        if (installed) return;
        installed = true;
        final Context app = ctx.getApplicationContext();
        new Handler(Looper.getMainLooper()).post(() -> {
            while (true) {
                try {
                    Looper.loop();
                    return;
                } catch (Throwable t) {
                    if (!isHarmless(t) || tooMany()) {
                        if (t instanceof Error) throw (Error) t;
                        if (t instanceof RuntimeException) throw (RuntimeException) t;
                        throw new RuntimeException(t);
                    }
                    remember(app, t);
                }
            }
        });
    }

    private static boolean tooMany() {
        long now = System.currentTimeMillis();
        if (now - windowStart > WINDOW_MS) {
            windowStart = now;
            swallowed = 0;
        }
        swallowed++;
        return swallowed > MAX_SWALLOWED;
    }

    static boolean isHarmless(Throwable t) {
        if (t instanceof WindowManager.BadTokenException) return true;
        if (t instanceof ActivityNotFoundException) return true;
        if (t instanceof RejectedExecutionException) return true;
        if (t instanceof IllegalStateException) {
            String m = t.getMessage() == null ? "" : t.getMessage();
            return m.contains("after onSaveInstanceState")
                    || m.contains("has already been added")
                    || m.contains("not attached to a window manager")
                    || m.contains("Activity has been destroyed");
        }
        if (t instanceof IllegalArgumentException) {
            String m = t.getMessage() == null ? "" : t.getMessage();
            return m.contains("not attached to window manager") || m.contains("View=");
        }
        return false;
    }

    private static void remember(Context app, Throwable t) {
        DiagLog.w("swallowed", "harmless UI exception ignored", t);
        try {
            app.getSharedPreferences(CrashHandler.PREFS, Context.MODE_PRIVATE).edit()
                    .putString("last_swallowed", t.getClass().getName() + ": " + t.getMessage())
                    .putLong("last_swallowed_time", System.currentTimeMillis())
                    .apply();
        } catch (Throwable ignored) {
        }
    }
}
