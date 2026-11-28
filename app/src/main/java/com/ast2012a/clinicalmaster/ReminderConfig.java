package com.ast2012a.clinicalmaster;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.Locale;

/**
 * Stores the user's reminder settings (same prefs file and master key as before, so
 * existing users keep their 8:00 morning reminder until they change something).
 */
final class ReminderConfig {

    private ReminderConfig() {}

    static final String PREFS = "settings_prefs";
    static final String KEY_ENABLED = "notif_enabled";

    private static final String K_COUNT = "rem_count";
    private static final String[] K_SLOT = {"rem_t1", "rem_t2", "rem_t3"};
    private static final String K_BEFORE_ON = "rem_before_on";
    private static final String K_BEFORE_MIN = "rem_before_min";
    private static final String K_DAYS = "rem_days";
    private static final String K_QUIET_ON = "rem_quiet_on";
    private static final String K_QUIET_START = "rem_quiet_start";
    private static final String K_QUIET_END = "rem_quiet_end";
    private static final String K_TYPE_TODAY = "rem_type_today";
    private static final String K_TYPE_OVERDUE = "rem_type_overdue";
    private static final String K_TYPE_INACTIVE = "rem_type_inactive";
    private static final String K_LAST = "rem_last_processed";
    private static final String K_SENT_OVERDUE_DAY = "rem_sent_overdue_day";
    private static final String K_SENT_INACTIVE_DAY = "rem_sent_inactive_day";

    static final int[] BEFORE_CHOICES = {15, 30, 60};
    private static final int[] DEFAULT_SLOTS = {8 * 60, 13 * 60, 18 * 60};

    static SharedPreferences sp(Context ctx) {
        return ctx.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    /** Settings as the planner needs them. {@code enabled} also requires the notification permission. */
    static ReminderPlanner.Config load(Context ctx) {
        SharedPreferences p = sp(ctx);
        ReminderPlanner.Config c = new ReminderPlanner.Config();
        c.enabled = SessionReminder.isEnabled(ctx);
        c.count = clamp(p.getInt(K_COUNT, 1), 1, 3);
        for (int i = 0; i < 3; i++) c.slotMin[i] = clamp(p.getInt(K_SLOT[i], DEFAULT_SLOTS[i]), 0, 1439);
        c.beforeOn = p.getBoolean(K_BEFORE_ON, false);
        c.beforeMin = p.getInt(K_BEFORE_MIN, 30);
        if (c.beforeMin != 15 && c.beforeMin != 30 && c.beforeMin != 60) c.beforeMin = 30;
        c.daysMask = p.getInt(K_DAYS, 0x7F) & 0x7F;
        c.quietOn = p.getBoolean(K_QUIET_ON, false);
        c.quietStart = clamp(p.getInt(K_QUIET_START, 22 * 60), 0, 1439);
        c.quietEnd = clamp(p.getInt(K_QUIET_END, 7 * 60), 0, 1439);
        c.typeToday = p.getBoolean(K_TYPE_TODAY, true);
        c.typeOverdue = p.getBoolean(K_TYPE_OVERDUE, false);
        c.typeInactive = p.getBoolean(K_TYPE_INACTIVE, false);
        return c;
    }

    /** Writes every field (the settings screen edits a Config and saves it here). */
    static void save(Context ctx, ReminderPlanner.Config c) {
        SharedPreferences.Editor e = sp(ctx).edit();
        e.putInt(K_COUNT, clamp(c.count, 1, 3));
        for (int i = 0; i < 3; i++) e.putInt(K_SLOT[i], clamp(c.slotMin[i], 0, 1439));
        e.putBoolean(K_BEFORE_ON, c.beforeOn);
        e.putInt(K_BEFORE_MIN, c.beforeMin);
        e.putInt(K_DAYS, c.daysMask & 0x7F);
        e.putBoolean(K_QUIET_ON, c.quietOn);
        e.putInt(K_QUIET_START, c.quietStart);
        e.putInt(K_QUIET_END, c.quietEnd);
        e.putBoolean(K_TYPE_TODAY, c.typeToday);
        e.putBoolean(K_TYPE_OVERDUE, c.typeOverdue);
        e.putBoolean(K_TYPE_INACTIVE, c.typeInactive);
        e.apply();
    }

    static boolean masterOn(Context ctx) {
        return sp(ctx).getBoolean(KEY_ENABLED, false);
    }

    static void setMasterOn(Context ctx, boolean on) {
        sp(ctx).edit().putBoolean(KEY_ENABLED, on).apply();
    }

    static long lastProcessed(Context ctx) {
        return sp(ctx).getLong(K_LAST, 0L);
    }

    static void setLastProcessed(Context ctx, long ms) {
        sp(ctx).edit().putLong(K_LAST, ms).apply();
    }

    /** Once-per-day guard for the overdue (type 1) and inactive (type 2) alerts. */
    static boolean alreadySentToday(Context ctx, int type, int dayKey) {
        return sp(ctx).getInt(type == 1 ? K_SENT_OVERDUE_DAY : K_SENT_INACTIVE_DAY, -1) == dayKey;
    }

    static void markSentToday(Context ctx, int type, int dayKey) {
        sp(ctx).edit().putInt(type == 1 ? K_SENT_OVERDUE_DAY : K_SENT_INACTIVE_DAY, dayKey).apply();
    }

    static int clamp(int v, int lo, int hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    /** 12-hour clock with Latin digits and localized AM/PM, e.g. "8:00 AM" / "8:00 ص". */
    static String timeLabel(Context ctx, int minutesOfDay) {
        int h24 = (minutesOfDay / 60) % 24;
        int m = minutesOfDay % 60;
        int h = h24 % 12;
        if (h == 0) h = 12;
        return String.format(Locale.US, "%d:%02d", h, m) + " "
                + ctx.getString(h24 < 12 ? R.string.rm_am : R.string.rm_pm);
    }

    /** One-line state for the Settings row, e.g. "On · 8:00 AM, 6:00 PM". */
    static String summary(Context ctx) {
        ReminderPlanner.Config c = load(ctx);
        if (!c.enabled) return ctx.getString(R.string.rm_summary_off);
        StringBuilder t = new StringBuilder();
        for (int i = 0; i < c.count; i++) {
            if (i > 0) t.append(ctx.getString(R.string.rm_list_sep));
            t.append(timeLabel(ctx, c.slotMin[i]));
        }
        if (c.beforeOn && c.typeToday) t.append(ctx.getString(R.string.rm_summary_before, c.beforeMin));
        return ctx.getString(R.string.rm_summary_on, t.toString());
    }
}
