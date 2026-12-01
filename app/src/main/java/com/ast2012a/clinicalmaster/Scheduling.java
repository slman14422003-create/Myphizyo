package com.ast2012a.clinicalmaster;

import android.content.Context;

import java.util.Calendar;
import java.util.List;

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

    /** Another patient whose appointment or weekly slot is within WINDOW_MIN of {@code time}. */
    static Patient findConflict(Context ctx, long time, String excludeId) {
        long now = System.currentTimeMillis();
        int minute = minuteOfDay(time);
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(time);
        int dow = c.get(Calendar.DAY_OF_WEEK);
        long day = Fmt.startOfDay(time);
        List<Patient> all = PatientManager.loadPatients(ctx);
        for (Patient p : all) {
            if (p.id != null && p.id.equals(excludeId)) continue;
            if (p.nextAppointment > now && Fmt.startOfDay(p.nextAppointment) == day
                    && minuteOfDay(p.nextAppointment) != 0
                    && Math.abs(minuteOfDay(p.nextAppointment) - minute) < WINDOW_MIN) {
                return p;
            }
            if (p.hasSchedule() && p.sessionTimeMin >= 0 && p.hasSessionDay(dow)
                    && (p.scheduleEnd == 0 || day <= p.scheduleEnd)
                    && Math.abs(p.sessionTimeMin - minute) < WINDOW_MIN) {
                return p;
            }
        }
        return null;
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
