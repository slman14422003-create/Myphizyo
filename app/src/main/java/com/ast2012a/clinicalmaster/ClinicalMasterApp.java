package com.ast2012a.clinicalmaster;

import android.app.Application;
import android.content.Context;

public class ClinicalMasterApp extends Application {
    private static Application instance;

    public static Application get() {
        return instance;
    }

    private static int startedActivities = 0;

    static boolean isInForeground() {
        return startedActivities > 0;
    }

    static Context appContext() {
        return instance;
    }

    @Override
    protected void attachBaseContext(Context base) {
        super.attachBaseContext(LocaleManager.wrap(base));
    }

    @Override
    public void onCreate() {
        super.onCreate();
        instance = this;
        LocaleManager.applySaved(this);
        registerActivityLifecycleCallbacks(new ActivityLifecycleCallbacks() {
            @Override public void onActivityStarted(android.app.Activity a) { startedActivities++; }
            @Override public void onActivityStopped(android.app.Activity a) { startedActivities = Math.max(0, startedActivities - 1); }
            @Override public void onActivityCreated(android.app.Activity a, android.os.Bundle b) { LocaleManager.syncDefault(); }
            @Override public void onActivityResumed(android.app.Activity a) { LocaleManager.syncDefault(); }
            @Override public void onActivityPaused(android.app.Activity a) { }
            @Override public void onActivitySaveInstanceState(android.app.Activity a, android.os.Bundle b) { }
            @Override public void onActivityDestroyed(android.app.Activity a) { }
        });
        Motion.install(this);

        IntegrityGuard.install(this);
        Ownership.installGate(this);
        AppLock.install(this);
        SelectionBar.install(this);
        CrashHandler.install(this);
        SafeLoop.install(this);
        ThemeManager.applySavedTheme(this);

        try {
            if (IntegrityGuard.isTrusted(this)) SessionReminder.schedule(this);
        } catch (Throwable ignored) {
        }

        ThemePalette.install(this);
        AutoBackup.runDaily(this);
        new Thread(() -> {
            try {
                java.io.File[] old = new java.io.File(getCacheDir(), "backup_share").listFiles();
                if (old != null) for (java.io.File f : old) f.delete();
                java.io.File[] stage = new java.io.File(getCacheDir(), "restore_stage").listFiles();
                if (stage != null) for (java.io.File f : stage) f.delete();
            } catch (Throwable ignored) {
            }
        }, "cache-clean").start();
    }
}
