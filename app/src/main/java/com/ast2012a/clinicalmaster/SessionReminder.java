package com.ast2012a.clinicalmaster;

import android.Manifest;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Build;

import androidx.core.content.ContextCompat;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

final class SessionReminder {
    private SessionReminder() {}

    static final String ACTION_FIRE = "com.ast2012a.clinicalmaster.action.SESSION_REMINDER";

    static final String EXTRA_SHOW_TODAY = "show_today_reminder";

    static boolean isEnabled(Context ctx) {
        SharedPreferences sp = ctx.getApplicationContext().getSharedPreferences(
                ReminderConfig.PREFS, Context.MODE_PRIVATE);
        if (!sp.getBoolean(ReminderConfig.KEY_ENABLED, false)) return false;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            return ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS)
                    == PackageManager.PERMISSION_GRANTED;
        }
        return true;
    }

    static void schedule(Context ctx) {
        ReminderEngine.reschedule(ctx);
    }

    static void cancel(Context ctx) {
        ReminderEngine.cancel(ctx);
    }

    static final class Entry {
        final String id;
        final String name;

        final int minutes;

        Entry(String id, String name, int minutes) {
            this.id = id;
            this.name = name;
            this.minutes = minutes;
        }
    }

    static List<Entry> patientsToday(Context ctx, long now) {
        return patientsOnDay(PatientManager.loadPatients(ctx), Fmt.startOfDay(now));
    }

    static List<Entry> patientsOnDay(List<Patient> patients, long dayStartMs) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(dayStartMs);
        int dow = c.get(Calendar.DAY_OF_WEEK);
        long start = dayStartMs;
        Calendar endCal = Calendar.getInstance();
        endCal.setTimeInMillis(dayStartMs);
        endCal.add(Calendar.DAY_OF_YEAR, 1);
        long end = endCal.getTimeInMillis();

        List<Entry> out = new ArrayList<>();
        for (Patient p : patients) {
            boolean manualToday = p.nextAppointment >= start && p.nextAppointment < end;
            boolean scheduledToday = p.hasSessionDay(dow)
                    && (p.scheduleEnd == 0 || dayStartMs <= p.scheduleEnd);
            if (!manualToday && !scheduledToday) continue;

            boolean doneToday = false;
            for (Patient.Session s : p.sessions) {
                if (s.date >= start && s.date < end) {
                    doneToday = true;
                    break;
                }
            }
            if (doneToday) continue;

            int minutes = -1;
            if (manualToday) {
                Calendar m = Calendar.getInstance();
                m.setTimeInMillis(p.nextAppointment);
                minutes = m.get(Calendar.HOUR_OF_DAY) * 60 + m.get(Calendar.MINUTE);
            } else if (p.sessionTimeMin >= 0) {
                minutes = p.sessionTimeMin;
            }
            out.add(new Entry(p.id, p.displayName(), minutes));
        }
        Collections.sort(out, new Comparator<Entry>() {
            @Override
            public int compare(Entry a, Entry b) {
                int ma = a.minutes < 0 ? Integer.MAX_VALUE : a.minutes;
                int mb = b.minutes < 0 ? Integer.MAX_VALUE : b.minutes;
                if (ma != mb) return Integer.compare(ma, mb);
                return a.name.compareTo(b.name);
            }
        });
        return out;
    }
}
