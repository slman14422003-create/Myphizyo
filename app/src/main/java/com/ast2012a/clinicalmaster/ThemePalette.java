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
            "paper", "mist", "sage", "sand", "lavender", "blush", "stone", "peach",
            "amber", "sunset", "crimson", "sky", "indigo", "lime", "gold", "orchid", "coffee", "turquoise", "navy", "mint", "custom"};
    private static final int[] STYLES = {R.style.Pal_Teal, R.style.Pal_Ocean, R.style.Pal_Emerald,
            R.style.Pal_Violet, R.style.Pal_Rose, R.style.Pal_Graphite, R.style.Pal_Device,
            R.style.Pal_Paper, R.style.Pal_Mist, R.style.Pal_Sage, R.style.Pal_Sand,
            R.style.Pal_Lavender, R.style.Pal_Blush, R.style.Pal_Stone, R.style.Pal_Peach,
            R.style.Pal_Amber, R.style.Pal_Sunset, R.style.Pal_Crimson, R.style.Pal_Sky, R.style.Pal_Indigo, R.style.Pal_Lime, R.style.Pal_Gold, R.style.Pal_Orchid, R.style.Pal_Coffee, R.style.Pal_Turquoise, R.style.Pal_Navy, R.style.Pal_Mint, R.style.Pal_Sage};
    private static final int[] NAMES = {R.string.pal_teal, R.string.pal_ocean, R.string.pal_emerald,
            R.string.pal_violet, R.string.pal_rose, R.string.pal_graphite, R.string.pal_device,
            R.string.pal_paper, R.string.pal_mist, R.string.pal_sage, R.string.pal_sand,
            R.string.pal_lavender, R.string.pal_blush, R.string.pal_stone, R.string.pal_peach,
            R.string.pal_amber, R.string.pal_sunset, R.string.pal_crimson, R.string.pal_sky, R.string.pal_indigo, R.string.pal_lime, R.string.pal_gold, R.string.pal_orchid, R.string.pal_coffee, R.string.pal_turquoise, R.string.pal_navy, R.string.pal_mint, R.string.pal_custom};
    /** Soft, low-saturation palettes offered by the comfort finder (indices into IDS). */
    public static final int[] COMFORT = {7, 8, 9, 10, 11, 12, 13, 14};

    private ThemePalette() { }

    static final String KEY_ACCENT = "theme_accent";
    static final String KEY_TONE = "theme_tone";
    static final String KEY_EDGE = "theme_edge";
    static final String KEY_FONT = "theme_font";
    static final int[] ACCENTS = {0, R.style.Acc_Teal, R.style.Acc_Blue, R.style.Acc_Green, R.style.Acc_Violet,
            R.style.Acc_Pink, R.style.Acc_Red, R.style.Acc_Orange, R.style.Acc_Yellow, R.style.Acc_Sky,
            R.style.Acc_Indigo, R.style.Acc_Lime, R.style.Acc_Purple};
    static final int[] TONES = {0, R.style.Tone_Black, R.style.Tone_Dim, R.style.Tone_Navy};
    static final int[] EDGES = {0, R.style.Edge_Strong, R.style.Edge_None};
    static final float[] FONTS = {1f, 0.9f, 1.1f, 1.2f};

    static int option(Context c, String key, int count) {
        int v = c.getSharedPreferences("settings_prefs", Context.MODE_PRIVATE).getInt(key, 0);
        return v >= 0 && v < count ? v : 0;
    }

    static void setOption(Context c, String key, int value) {
        c.getSharedPreferences("settings_prefs", Context.MODE_PRIVATE).edit().putInt(key, value).apply();
        version++;
    }

    static void reset(Context c) {
        c.getSharedPreferences("settings_prefs", Context.MODE_PRIVATE).edit()
                .remove(KEY_ACCENT).remove(KEY_TONE).remove(KEY_EDGE).remove(KEY_FONT).apply();
        set(c, 0);
    }

    static float fontFactor(Context c) {
        return FONTS[option(c, KEY_FONT, FONTS.length)];
    }

    private static void overlay(Context c, Resources.Theme t) {
        int[] styles = {ACCENTS[option(c, KEY_ACCENT, ACCENTS.length)],
                TONES[option(c, KEY_TONE, TONES.length)], EDGES[option(c, KEY_EDGE, EDGES.length)]};
        for (int s : styles) if (s != 0) t.applyStyle(s, true);
    }

    static int accentColor(Context c, int accent) {
        Resources.Theme t = c.getResources().newTheme();
        t.setTo(c.getTheme());
        if (ACCENTS[accent] != 0) t.applyStyle(ACCENTS[accent], true);
        else t.applyStyle(style(c, index(c)), true);
        TypedValue tv = new TypedValue();
        t.resolveAttribute(R.attr.cmPrimary, tv, true);
        return tv.data;
    }

    static final String KEY_CUSTOM = "theme_custom";

    static int custom(Context c) {
        return option(c, KEY_CUSTOM, CustomStyles.ALL.length);
    }

    private static int style(Context c, int i) {
        return "custom".equals(IDS[i]) ? CustomStyles.ALL[custom(c)] : STYLES[i];
    }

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
        t.applyStyle(style(c, i), true);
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
        t.applyStyle(style(c, i), true);
        TypedValue tv = new TypedValue();
        t.resolveAttribute(R.attr.cmPrimary, tv, true);
        return tv.data;
    }

    public static void apply(Activity a) {
        if (a instanceof SplashActivity) return;
        a.getTheme().applyStyle(style(a, index(a)), true);
        overlay(a, a.getTheme());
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
