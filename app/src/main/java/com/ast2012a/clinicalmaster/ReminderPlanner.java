package com.ast2012a.clinicalmaster;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/**
 * Pure planning logic for reminders (no Android classes, so it can be unit-tested on the JVM).
 * Given the user's settings and a source of appointments, it lists every alert that should
 * fire inside a time window. ReminderEngine fires them and schedules the next alarm.
 */
final class ReminderPlanner {

    private ReminderPlanner() {}

    static final int KIND_SLOT = 1;    // daily alert at a user-chosen time
    static final int KIND_BEFORE = 2;  // alert N minutes before a session

    /** Immutable-by-convention copy of the user's reminder settings. */
    static final class Config {
        boolean enabled;
        /** Alerts per day: 1, 2 or 3. */
        int count = 1;
        /** Minutes since midnight for alert 1..3. */
        int[] slotMin = {8 * 60, 13 * 60, 18 * 60};
        boolean beforeOn;
        /** 15, 30 or 60. */
        int beforeMin = 30;
        /** Bit (Calendar.DAY_OF_WEEK - 1) per allowed weekday. */
        int daysMask = 0x7F;
        boolean quietOn;
        int quietStart = 22 * 60;
        int quietEnd = 7 * 60;
        boolean typeToday = true;
        boolean typeOverdue;
        boolean typeInactive;

        boolean anyType() {
            return typeToday || typeOverdue || typeInactive;
        }
    }

    static final class Appt {
        final String patientId;
        final String name;
        /** Minutes since midnight of the appointment day. */
        final int minutes;

        Appt(String patientId, String name, int minutes) {
            this.patientId = patientId;
            this.name = name;
            this.minutes = minutes;
        }
    }

    /** Supplies the sessions that happen on the day starting at dayStartMs. */
    interface AppointmentSource {
        List<Appt> on(long dayStartMs);
    }

    static final class Event {
        final long at;
        final int kind;
        /** 0..2 for KIND_SLOT. */
        final int slot;
        final String patientId;
        final String name;
        /** Appointment start (millis) for KIND_BEFORE. */
        final long sessionAt;

        Event(long at, int kind, int slot, String patientId, String name, long sessionAt) {
            this.at = at;
            this.kind = kind;
            this.slot = slot;
            this.patientId = patientId;
            this.name = name;
            this.sessionAt = sessionAt;
        }
    }

    static boolean isQuiet(Config c, int minuteOfDay) {
        if (!c.quietOn || c.quietStart == c.quietEnd) return false;
        if (c.quietStart < c.quietEnd) return minuteOfDay >= c.quietStart && minuteOfDay < c.quietEnd;
        return minuteOfDay >= c.quietStart || minuteOfDay < c.quietEnd;
    }

    private static boolean allowed(Config c, Calendar when) {
        return (c.daysMask & (1 << (when.get(Calendar.DAY_OF_WEEK) - 1))) != 0;
    }

    private static boolean passes(Config c, long at) {
        Calendar cal = Calendar.getInstance();
        cal.setTimeInMillis(at);
        int minute = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE);
        return allowed(c, cal) && !isQuiet(c, minute);
    }

    private static long dayStart(long ms) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(ms);
        c.set(Calendar.HOUR_OF_DAY, 0);
        c.set(Calendar.MINUTE, 0);
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
        return c.getTimeInMillis();
    }

    private static long at(long dayStartMs, int minuteOfDay) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(dayStartMs);
        c.set(Calendar.HOUR_OF_DAY, minuteOfDay / 60);
        c.set(Calendar.MINUTE, minuteOfDay % 60);
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
        return c.getTimeInMillis();
    }

    /** All events with fromExclusive < time <= toInclusive, sorted by time. */
    static List<Event> plan(Config c, AppointmentSource src, long fromExclusive, long toInclusive) {
        List<Event> out = new ArrayList<>();
        if (c == null || !c.enabled || !c.anyType() || toInclusive <= fromExclusive) return out;

        // start one day early: a "before session" alert can fall on the previous day
        Calendar cur = Calendar.getInstance();
        cur.setTimeInMillis(dayStart(fromExclusive));
        cur.add(Calendar.DAY_OF_YEAR, -1);
        long end = dayStart(toInclusive) + 36L * 3600 * 1000;

        int guard = 0;
        while (cur.getTimeInMillis() <= end && guard++ < 40) {
            long day = cur.getTimeInMillis();

            int n = Math.max(1, Math.min(3, c.count));
            for (int i = 0; i < n; i++) {
                long t = at(day, c.slotMin[i]);
                if (t > fromExclusive && t <= toInclusive && passes(c, t)) {
                    out.add(new Event(t, KIND_SLOT, i, null, null, 0));
                }
            }

            if (c.beforeOn && c.typeToday && src != null) {
                List<Appt> list = src.on(day);
                if (list != null) {
                    for (Appt a : list) {
                        if (a.minutes < 0) continue;
                        long start = at(day, a.minutes);
                        long t = start - c.beforeMin * 60_000L;
                        if (t > fromExclusive && t <= toInclusive && passes(c, t)) {
                            out.add(new Event(t, KIND_BEFORE, 0, a.patientId, a.name, start));
                        }
                    }
                }
            }
            cur.add(Calendar.DAY_OF_YEAR, 1);
        }

        Collections.sort(out, new Comparator<Event>() {
            @Override
            public int compare(Event a, Event b) {
                int r = Long.compare(a.at, b.at);
                if (r != 0) return r;
                return Integer.compare(a.kind, b.kind);
            }
        });
        return out;
    }

    /** First event strictly after `after`, searching up to `days` days ahead; null if none. */
    static Event next(Config c, AppointmentSource src, long after, int days) {
        List<Event> list = plan(c, src, after, after + days * 86_400_000L);
        return list.isEmpty() ? null : list.get(0);
    }
}
