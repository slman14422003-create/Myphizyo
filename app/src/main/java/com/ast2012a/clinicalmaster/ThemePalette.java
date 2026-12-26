package com.ast2012a.clinicalmaster;

import android.app.Activity;
import android.app.Application;
import android.content.Context;
import android.content.res.Resources;
import android.os.Build;
import android.os.Bundle;
import android.util.TypedValue;

public final class ThemePalette {
    public static final String[] IDS = {"teal", "ocean", "emerald", "violet", "rose", "graphite", "device",
            "paper", "mist", "sage", "sand", "lavender", "blush", "stone", "peach"};
    private static final int[] STYLES = {R.style.Pal_Teal, R.style.Pal_Ocean, R.style.Pal_Emerald,
            R.style.Pal_Violet, R.style.Pal_Rose, R.style.Pal_Graphite, R.style.Pal_Device,
            R.style.Pal_Paper, R.style.Pal_Mist, R.style.Pal_Sage, R.style.Pal_Sand,
            R.style.Pal_Lavender, R.style.Pal_Blush, R.style.Pal_Stone, R.style.Pal_Peach};
    private static final int[] NAMES = {R.string.pal_teal, R.string.pal_ocean, R.string.pal_emerald,
            R.string.pal_violet, R.string.pal_rose, R.string.pal_graphite, R.string.pal_device,
            R.string.pal_paper, R.string.pal_mist, R.string.pal_sage, R.string.pal_sand,
            R.string.pal_lavender, R.string.pal_blush, R.string.pal_stone, R.string.pal_peach};
    /** Soft, low-saturation palettes offered by the comfort finder (indices into IDS). */
    public static final int[] COMFORT = {7, 8, 9, 10, 11, 12, 13, 14};

    private ThemePalette() { }

    public static boolean available(int i) {
        return !"device".equals(IDS[i]) || Build.VERSION.SDK_INT >= 31;
    }

    public static int index(Context c) {
        String id = c.getSharedPreferences("settings_prefs", Context.MODE_PRIVATE).getString("palette", "teal");
        for (int i = 0; i < IDS.length; i++) if (IDS[i].equals(id) && available(i)) return i;
        return 0;
    }

    private static int version = 0;
    private static final java.util.WeakHashMap<Activity, Integer> BUILT_WITH = new java.util.WeakHashMap<>();

    public static void set(Context c, int i) {
        c.getSharedPreferences("settings_prefs", Context.MODE_PRIVATE).edit().putString("palette", IDS[i]).apply();
        version++;
    }

    public static int nameRes(int i) { return NAMES[i]; }

    public static void setById(Context c, String id) {
        for (int i = 0; i < IDS.length; i++) if (IDS[i].equals(id)) { set(c, i); return; }
    }

    /** Colours of palette {@code i} for the current day/night mode: bg, card, primary, onPrimary, container, stroke, text. */
    public static int[] swatch(Context c, int i) {
        Resources.Theme t = c.getResources().newTheme();
        t.setTo(c.getTheme());
        t.applyStyle(STYLES[i], true);
        int[] attrs = {R.attr.cmBgDeep, R.attr.cmSurface2, R.attr.cmPrimary, R.attr.cmOnPrimary,
                R.attr.cmPrimaryContainer, R.attr.cmStroke, R.attr.cmSurface3, R.attr.cmOnPrimaryContainer};
        int[] out = new int[attrs.length];
        TypedValue tv = new TypedValue();
        for (int k = 0; k < attrs.length; k++) {
            out[k] = t.resolveAttribute(attrs[k], tv, true) ? tv.data : 0xFF808080;
        }
        return out;
    }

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
