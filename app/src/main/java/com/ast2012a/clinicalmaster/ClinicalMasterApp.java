package com.ast2012a.clinicalmaster;

import android.app.Application;
import android.content.Context;

public class ClinicalMasterApp extends Application {
    private static Application instance;

    public static Application get() {
        return instance;
    }

    private static int startedActivities = 0;

    static Context appContext() {
        return instance;
    }

    private static void guard(Runnable r) {
        try {
            r.run();
        } catch (Throwable ignored) {
        }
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
        DiagLog.init(this);
        PrivacyGuard.install(this);
        // each hook is isolated: a failure in one must not abort the whole launch
        CrashHandler.install(this);
        guard(() -> Motion.install(this));
        guard(() -> Perf.install(this));
        IntegrityGuard.install(this);
        Ownership.installGate(this);
        guard(() -> AppLock.install(this));
        guard(() -> SelectionBar.install(this));
        guard(() -> SafeLoop.install(this));
        guard(() -> ThemeManager.applySavedTheme(this));
        // reading and decrypting the patient file for reminders must not delay the first frame
        new Thread(() -> guard(() -> {
            if (IntegrityGuard.isTrusted(this)) SessionReminder.schedule(this);
        }), "reminder-schedule").start();
        new Thread(() -> guard(() -> {
            if (IntegrityGuard.isTrusted(this)) NoteReminders.rescheduleAll(this);
        }), "note-reminders").start();
        guard(() -> ThemePalette.install(this));
        guard(() -> AutoBackup.runDaily(this));
        new Thread(() -> TempCleanup.run(this), "cache-clean").start();
        new Thread(() -> guard(() -> NoteMedia.sealAll(this)), "image-seal").start();
    }
}
