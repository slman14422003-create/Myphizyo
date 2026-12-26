package com.ast2012a.clinicalmaster;

import android.content.Context;

import java.util.Calendar;

/** Conflict detection between patients' appointments and weekly plans. */
final class Scheduling {
    static final int WINDOW_MIN = 45;

    private Scheduling() {
    }

    private static int minuteOfDay(long millis) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(millis);
        return c.get(Calendar.HOUR_OF_DAY) * 60 + c.get(Calendar.MINUTE);
    }

    /** Another patient who shares a weekday and a close time with the proposed weekly plan. */
    static Patient findWeeklyConflict(Context ctx, int daysMask, int timeMin, String excludeId) {
        if (daysMask == 0 || timeMin < 0) return null;
        for (Patient p : PatientManager.loadPatients(ctx)) {
            if (p.id != null && p.id.equals(excludeId)) continue;
            if (!p.hasSchedule() || p.sessionTimeMin < 0) continue;
            if ((p.sessionDaysMask & daysMask) == 0) continue;
            if (p.scheduleEnd > 0 && p.scheduleEnd < Fmt.startOfDay(System.currentTimeMillis())) continue;
            if (Math.abs(p.sessionTimeMin - timeMin) < WINDOW_MIN) return p;
        }
        return null;
    }
}
