package com.ast2012a.clinicalmaster;

import android.app.Activity;
import android.app.Application;
import android.app.KeyguardManager;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.WindowManager;

public final class AppLock {
    public static final String KEY_LOCK = "app_lock";
    public static final String KEY_SECURE = "block_screenshots";
    private static final long RELOCK_AFTER_MS = 30_000L;

    private static int started = 0;
    private static long leftAt = 0;
    private static boolean unlocked = false;

    private AppLock() {
    }

    public static boolean isLockEnabled(Context c) {
        return c.getSharedPreferences(Motion.PREFS, Context.MODE_PRIVATE).getBoolean(KEY_LOCK, false);
    }

    public static boolean isSecureEnabled(Context c) {
        return c.getSharedPreferences(Motion.PREFS, Context.MODE_PRIVATE).getBoolean(KEY_SECURE, true);
    }

    public static void setLockEnabled(Context c, boolean on) {
        c.getSharedPreferences(Motion.PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY_LOCK, on).apply();
        unlocked = true;
    }

    public static void setSecureEnabled(Activity a, boolean on) {
        a.getSharedPreferences(Motion.PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY_SECURE, on).apply();
        applySecure(a);
    }

    public static boolean isDeviceSecure(Context c) {
        KeyguardManager km = (KeyguardManager) c.getSystemService(Context.KEYGUARD_SERVICE);
        return km != null && km.isDeviceSecure();
    }

    static void markUnlocked() {
        unlocked = true;
    }

    static void blockOverlays(android.view.Window w) {
        if (w == null) return;
        w.getDecorView().setFilterTouchesWhenObscured(true);
        if (android.os.Build.VERSION.SDK_INT >= 31) {
            try {
                w.setHideOverlayWindows(true);
            } catch (SecurityException ignored) {
            }
        }
    }

    static void applySecure(Activity a) {
        blockOverlays(a.getWindow());
        if (isSecureEnabled(a) || a instanceof UnlockActivity) {
            a.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        } else {
            a.getWindow().clearFlags(WindowManager.LayoutParams.FLAG_SECURE);
        }
        if (android.os.Build.VERSION.SDK_INT >= 33) {
            try {
                a.setRecentsScreenshotEnabled(!(isLockEnabled(a) && isDeviceSecure(a)));
            } catch (Throwable ignored) {
            }
        }
    }

    private static void noPersonalizedLearning(android.view.View v) {
        if (v instanceof android.widget.EditText) {
            android.widget.EditText e = (android.widget.EditText) v;
            int o = e.getImeOptions();
            int flag = android.view.inputmethod.EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING;
            if ((o & flag) == 0) e.setImeOptions(o | flag);
        } else if (v instanceof android.view.ViewGroup) {
            android.view.ViewGroup g = (android.view.ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) noPersonalizedLearning(g.getChildAt(i));
        }
    }

    static boolean isLocked(Context c) {
        return !unlocked && isLockEnabled(c);
    }

    private static boolean needsUnlock(Activity a) {
        return !unlocked && !(a instanceof UnlockActivity) && !(a instanceof DebugBlockActivity)
                && !a.isFinishing() && isLockEnabled(a);
    }

    private static void concealUntilUnlocked(Activity a, boolean conceal) {
        try {
            android.view.View d = a.getWindow().getDecorView();
            d.setVisibility(conceal ? android.view.View.INVISIBLE : android.view.View.VISIBLE);
        } catch (Throwable ignored) {
        }
    }

    public static void install(Application app) {
        app.registerActivityLifecycleCallbacks(new Application.ActivityLifecycleCallbacks() {
            @Override
            public void onActivityCreated(Activity a, Bundle b) {
                applySecure(a);
            }

            @Override
            public void onActivityStarted(Activity a) {
                if (started == 0 && leftAt > 0
                        && SystemClock.elapsedRealtime() - leftAt > RELOCK_AFTER_MS) {
                    unlocked = false;
                }
                started++;
                applySecure(a);
                if (needsUnlock(a)) {
                    concealUntilUnlocked(a, true);
                    Intent i = new Intent(a, UnlockActivity.class).addFlags(Intent.FLAG_ACTIVITY_NO_ANIMATION);
                    a.startActivity(i);
                }
            }

            @Override
            public void onActivityStopped(Activity a) {
                started = Math.max(0, started - 1);
                if (started == 0) leftAt = SystemClock.elapsedRealtime();
            }

            @Override
            public void onActivityResumed(Activity a) {
                if (unlocked && !(a instanceof UnlockActivity)) concealUntilUnlocked(a, false);
                try {
                    android.view.View d = a.getWindow().getDecorView();
                    d.post(() -> noPersonalizedLearning(d));
                } catch (Throwable ignored) {
                }
            }
            @Override public void onActivityPaused(Activity a) { }
            @Override public void onActivitySaveInstanceState(Activity a, Bundle b) { }
            @Override public void onActivityDestroyed(Activity a) { }
        });
    }
}
