package com.ast2012a.clinicalmaster;

import android.app.Activity;
import android.app.Application;
import android.app.KeyguardManager;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.WindowManager;

/** قفل التطبيق (ببصمة/رمز الجهاز) ومنع لقطات الشاشة. اختياريان من الإعدادات. */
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
        return c.getSharedPreferences(Motion.PREFS, Context.MODE_PRIVATE).getBoolean(KEY_SECURE, false);
    }

    public static void setLockEnabled(Context c, boolean on) {
        c.getSharedPreferences(Motion.PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY_LOCK, on).apply();
        unlocked = true; // المستخدم داخل التطبيق الآن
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

    static void applySecure(Activity a) {
        if (isSecureEnabled(a) || a instanceof UnlockActivity) {
            a.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        } else {
            a.getWindow().clearFlags(WindowManager.LayoutParams.FLAG_SECURE);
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
                if (!unlocked && !(a instanceof UnlockActivity) && isLockEnabled(a) && isDeviceSecure(a)) {
                    Intent i = new Intent(a, UnlockActivity.class).addFlags(Intent.FLAG_ACTIVITY_NO_ANIMATION);
                    a.startActivity(i);
                }
            }

            @Override
            public void onActivityStopped(Activity a) {
                started = Math.max(0, started - 1);
                if (started == 0) leftAt = SystemClock.elapsedRealtime();
            }

            @Override public void onActivityResumed(Activity a) { }
            @Override public void onActivityPaused(Activity a) { }
            @Override public void onActivitySaveInstanceState(Activity a, Bundle b) { }
            @Override public void onActivityDestroyed(Activity a) { }
        });
    }
}
