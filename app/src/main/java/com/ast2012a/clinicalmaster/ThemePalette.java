package com.ast2012a.clinicalmaster;

import android.app.Activity;
import android.app.Application;
import android.content.Context;
import android.content.res.Resources;
import android.os.Build;
import android.os.Bundle;
import android.util.TypedValue;

/** Color palettes: persisted choice, applied as a style overlay to every activity. */
public final class ThemePalette {
    public static final String[] IDS = {"terracotta", "ocean", "emerald", "violet", "rose", "graphite", "device"};
    private static final int[] STYLES = {R.style.Pal_Terracotta, R.style.Pal_Ocean, R.style.Pal_Emerald,
            R.style.Pal_Violet, R.style.Pal_Rose, R.style.Pal_Graphite, R.style.Pal_Device};
    private static final int[] NAMES = {R.string.pal_terracotta, R.string.pal_ocean, R.string.pal_emerald,
            R.string.pal_violet, R.string.pal_rose, R.string.pal_graphite, R.string.pal_device};

    private ThemePalette() { }

    public static boolean available(int i) {
        return !"device".equals(IDS[i]) || Build.VERSION.SDK_INT >= 31;
    }

    public static int index(Context c) {
        String id = c.getSharedPreferences("settings_prefs", Context.MODE_PRIVATE).getString("palette", "terracotta");
        for (int i = 0; i < IDS.length; i++) if (IDS[i].equals(id) && available(i)) return i;
        return 0;
    }

    /** Bumped on every palette change; screens built with an older value recreate when they come back. */
    private static int version = 0;
    private static final java.util.WeakHashMap<Activity, Integer> BUILT_WITH = new java.util.WeakHashMap<>();

    public static void set(Context c, int i) {
        c.getSharedPreferences("settings_prefs", Context.MODE_PRIVATE).edit().putString("palette", IDS[i]).apply();
        version++;
    }

    public static int nameRes(int i) { return NAMES[i]; }

    /** Resolves the palette's primary color for preview swatches (light or dark per current config). */
    public static int previewColor(Context c, int i) {
        Resources.Theme t = c.getResources().newTheme();
        t.setTo(c.getTheme());
        t.applyStyle(STYLES[i], true);
        TypedValue tv = new TypedValue();
        t.resolveAttribute(R.attr.cmPrimary, tv, true);
        return tv.data;
    }

    public static void apply(Activity a) {
        if (a instanceof SplashActivity) return;
        a.getTheme().applyStyle(STYLES[index(a)], true);
        BUILT_WITH.put(a, version);
    }

    public static void install(Application app) {
        app.registerActivityLifecycleCallbacks(new Application.ActivityLifecycleCallbacks() {
            @Override public void onActivityPreCreated(Activity a, Bundle b) { apply(a); }
            @Override public void onActivityCreated(Activity a, Bundle b) {
                if (Build.VERSION.SDK_INT < 29) apply(a);
            }
            @Override public void onActivityStarted(Activity a) { }
            @Override public void onActivityResumed(Activity a) {
                Integer built = BUILT_WITH.get(a);
                if (built != null && built != version && !a.isFinishing()) a.recreate();
            }
            @Override public void onActivityPaused(Activity a) { }
            @Override public void onActivityStopped(Activity a) { }
            @Override public void onActivitySaveInstanceState(Activity a, Bundle b) { }
            @Override public void onActivityDestroyed(Activity a) { }
        });
    }
}
