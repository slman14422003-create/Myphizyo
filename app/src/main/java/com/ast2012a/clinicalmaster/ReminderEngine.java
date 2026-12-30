package com.ast2012a.clinicalmaster;

import android.app.AlarmManager;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;

final class ReminderEngine {
    private ReminderEngine() {}

    static final String CH_TODAY = "session_reminders";
    static final String CH_BEFORE = "session_before";
    static final String CH_PAYMENTS = "payment_reminders";
    static final String CH_INACTIVE = "inactive_patients";
    static final String CH_NOTES = "note_reminders";

    private static final int REQUEST_CODE = 7301;
    private static final int ID_TODAY = 2001;
    private static final int ID_PAYMENTS = 2002;
    private static final int ID_INACTIVE = 2003;
    private static final int ID_BEFORE_BASE = 3000;

    private static final int HORIZON_DAYS = 8;
    static final long CATCH_UP_MS = 3L * 60 * 60 * 1000;
    private static final long INACTIVE_MS = 14L * 24 * 60 * 60 * 1000;

    private static PendingIntent alarmIntent(Context ctx) {
        Intent i = new Intent(ctx, SessionReminderReceiver.class).setAction(SessionReminder.ACTION_FIRE);
        return PendingIntent.getBroadcast(ctx, REQUEST_CODE, i,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    static boolean canExact(Context ctx) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true;
        AlarmManager am = (AlarmManager) ctx.getSystemService(Context.ALARM_SERVICE);
        return am != null && am.canScheduleExactAlarms();
    }

    static void cancel(Context ctxIn) {
        Context ctx = ctxIn.getApplicationContext();
        AlarmManager am = (AlarmManager) ctx.getSystemService(Context.ALARM_SERVICE);
        if (am != null) am.cancel(alarmIntent(ctx));
    }

    static void reschedule(Context ctxIn) {
        Context ctx = ctxIn.getApplicationContext();
        AlarmManager am = (AlarmManager) ctx.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return;
        ReminderPlanner.Config c = ReminderConfig.load(ctx);
        if (!c.enabled || !c.anyType()) {
            am.cancel(alarmIntent(ctx));
            return;
        }
        long now = System.currentTimeMillis();
        if (ReminderConfig.lastProcessed(ctx) == 0L) ReminderConfig.setLastProcessed(ctx, now);
        long after = Math.max(now, ReminderConfig.lastProcessed(ctx));

        ReminderPlanner.Event next = ReminderPlanner.next(c, source(PatientManager.loadPatients(ctx)), after, HORIZON_DAYS);
        if (next == null) {
            am.cancel(alarmIntent(ctx));
            return;
        }
        PendingIntent pi = alarmIntent(ctx);
        try {
            if (canExact(ctx)) {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next.at, pi);
            } else {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next.at, pi);
            }
        } catch (SecurityException e) {
            try {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next.at, pi);
            } catch (SecurityException ignored) {
            }
        }
    }

    static void onSettingsChanged(Context ctx) {
        ReminderConfig.setLastProcessed(ctx, System.currentTimeMillis());
        reschedule(ctx);
    }

    private static ReminderPlanner.AppointmentSource source(final List<Patient> patients) {
        return new ReminderPlanner.AppointmentSource() {
            @Override
            public List<ReminderPlanner.Appt> on(long dayStartMs) {
                List<ReminderPlanner.Appt> out = new ArrayList<>();
                for (SessionReminder.Entry e : SessionReminder.patientsOnDay(patients, dayStartMs)) {
                    out.add(new ReminderPlanner.Appt(e.id, e.name, e.minutes));
                }
                return out;
            }
        };
    }

    static void processDue(Context ctxIn, long now, long catchUpMs) {
        Context ctx = ctxIn.getApplicationContext();
        ReminderPlanner.Config c = ReminderConfig.load(ctx);
        long last = ReminderConfig.lastProcessed(ctx);
        long from = Math.max(last, now - catchUpMs);
        long to = now + 5000;
        if (c.enabled && c.anyType()) {
            List<Patient> patients = PatientManager.loadPatients(ctx);
            List<ReminderPlanner.Event> due = ReminderPlanner.plan(c, source(patients), from, to);
            Context lc = LocaleManager.wrap(ctx);
            for (ReminderPlanner.Event e : due) {
                try {
                    if (e.kind == ReminderPlanner.KIND_BEFORE) fireBefore(ctx, lc, c, e, now);
                    else fireSlot(ctx, lc, c, patients, now);
                } catch (RuntimeException ignored) {
                }
            }
        }
        ReminderConfig.setLastProcessed(ctx, to);
    }

    private static int dayKey(long now) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(now);
        return c.get(Calendar.YEAR) * 1000 + c.get(Calendar.DAY_OF_YEAR);
    }

    private static void fireSlot(Context ctx, Context lc, ReminderPlanner.Config c, List<Patient> patients, long now) {
        if (c.typeToday) {
            List<SessionReminder.Entry> today = SessionReminder.patientsOnDay(patients, Fmt.startOfDay(now));
            if (!today.isEmpty()) postToday(ctx, lc, today, now);
        }
        int key = dayKey(now);
        if (c.typeOverdue && !ReminderConfig.alreadySentToday(ctx, 1, key)) {
            ReminderConfig.markSentToday(ctx, 1, key);
            postOverdue(ctx, lc, patients, now);
        }
        if (c.typeInactive && !ReminderConfig.alreadySentToday(ctx, 2, key)) {
            ReminderConfig.markSentToday(ctx, 2, key);
            postInactive(ctx, lc, patients, now);
        }
    }

    private static void fireBefore(Context ctx, Context lc, ReminderPlanner.Config c, ReminderPlanner.Event e, long now) {
        if (e.sessionAt <= now) return;
        ensureChannel(lc, CH_BEFORE, R.string.rm_ch_before_name, R.string.rm_ch_before_desc);
        String title = lc.getString(R.string.rm_before_title, c.beforeMin);
        String text = lc.getString(R.string.rm_before_text, e.name,
                ReminderConfig.timeLabel(lc, minutesOfDay(e.sessionAt)));
        int id = ID_BEFORE_BASE + ((e.patientId == null ? 0 : e.patientId.hashCode()) & 0x3FF);
        notify(ctx, CH_BEFORE, id, title, text, text, openToday(ctx, id), now);
    }

    private static int minutesOfDay(long ms) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(ms);
        return c.get(Calendar.HOUR_OF_DAY) * 60 + c.get(Calendar.MINUTE);
    }

    private static void postToday(Context ctx, Context lc, List<SessionReminder.Entry> today, long now) {
        ensureChannel(lc, CH_TODAY, R.string.rm_ch_today_name, R.string.rm_ch_today_desc);
        String title;
        String text;
        if (today.size() == 1) {
            SessionReminder.Entry e = today.get(0);
            title = lc.getString(R.string.rm_today_title_one);
            text = e.minutes >= 0
                    ? lc.getString(R.string.rm_today_text_one_at, e.name, ReminderConfig.timeLabel(lc, e.minutes))
                    : lc.getString(R.string.rm_today_text_one, e.name);
        } else {
            title = lc.getString(R.string.rm_today_title_many, today.size());
            List<String> names = new ArrayList<>();
            for (SessionReminder.Entry e : today) names.add(e.name);
            text = lc.getString(R.string.rm_today_text_many, join(lc, names, 4));
        }
        StringBuilder big = new StringBuilder(text);
        if (today.size() > 1) {
            big.append("\n");
            for (SessionReminder.Entry e : today) {
                big.append("\n\u2022 ").append(e.name);
                if (e.minutes >= 0) big.append(" \u2014 ").append(ReminderConfig.timeLabel(lc, e.minutes));
            }
        }
        notify(ctx, CH_TODAY, ID_TODAY, title, text, big.toString(), openToday(ctx, ID_TODAY), now);
    }

    private static void postOverdue(Context ctx, Context lc, List<Patient> patients, long now) {
        List<String> names = new ArrayList<>();
        for (Patient p : patients) {
            if (p.balance() > 0.005) names.add(p.displayName());
        }
        if (names.isEmpty()) return;
        ensureChannel(lc, CH_PAYMENTS, R.string.rm_ch_payments_name, R.string.rm_ch_payments_desc);
        String text = lc.getString(R.string.rm_pay_text, join(lc, names, 4));
        notify(ctx, CH_PAYMENTS, ID_PAYMENTS, lc.getString(R.string.rm_pay_title, names.size()), text, text,
                openPatients(ctx, ID_PAYMENTS), now);
    }

    private static void postInactive(Context ctx, Context lc, List<Patient> patients, long now) {
        List<String> names = new ArrayList<>();
        for (Patient p : patients) {
            if (now - p.lastActivity() >= INACTIVE_MS) names.add(p.displayName());
        }
        if (names.isEmpty()) return;
        ensureChannel(lc, CH_INACTIVE, R.string.rm_ch_inactive_name, R.string.rm_ch_inactive_desc);
        String text = lc.getString(R.string.rm_inactive_text, join(lc, names, 4));
        notify(ctx, CH_INACTIVE, ID_INACTIVE, lc.getString(R.string.rm_inactive_title, names.size()), text, text,
                openPatients(ctx, ID_INACTIVE), now);
    }

    private static String join(Context lc, List<String> names, int max) {
        StringBuilder sb = new StringBuilder();
        String sep = lc.getString(R.string.rm_list_sep);
        for (int i = 0; i < names.size() && i < max; i++) {
            if (i > 0) sb.append(sep);
            sb.append(names.get(i));
        }
        if (names.size() > max) sb.append(sep).append(lc.getString(R.string.rm_and_more, names.size() - max));
        return sb.toString();
    }

    static void ensureChannel(Context lc, String id, int nameRes, int descRes) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return;
        NotificationManager nm = lc.getSystemService(NotificationManager.class);
        if (nm == null) return;
        NotificationChannel ch = new NotificationChannel(id, lc.getString(nameRes), NotificationManager.IMPORTANCE_HIGH);
        ch.setDescription(lc.getString(descRes));
        ch.setLockscreenVisibility(android.app.Notification.VISIBILITY_PRIVATE);
        nm.createNotificationChannel(ch);
    }

    static void ensureAllChannels(Context ctx) {
        Context lc = LocaleManager.wrap(ctx.getApplicationContext());
        ensureChannel(lc, CH_TODAY, R.string.rm_ch_today_name, R.string.rm_ch_today_desc);
        ensureChannel(lc, CH_BEFORE, R.string.rm_ch_before_name, R.string.rm_ch_before_desc);
        ensureChannel(lc, CH_PAYMENTS, R.string.rm_ch_payments_name, R.string.rm_ch_payments_desc);
        ensureChannel(lc, CH_INACTIVE, R.string.rm_ch_inactive_name, R.string.rm_ch_inactive_desc);
        ensureChannel(lc, CH_NOTES, R.string.note_ch_name, R.string.note_ch_desc);
    }

    static void postNote(Context ctxIn, String id, String title) {
        Context ctx = ctxIn.getApplicationContext();
        Context lc = LocaleManager.wrap(ctx);
        ensureChannel(lc, CH_NOTES, R.string.note_ch_name, R.string.note_ch_desc);
        int number = 0x40000000 | (id.hashCode() & 0x3FFFFFFF);
        Intent open = new Intent(ctx, NotesActivity.class)
                .setData(android.net.Uri.fromParts("note", id, null))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP
                        | Intent.FLAG_ACTIVITY_SINGLE_TOP)
                .putExtra(NoteReminders.EXTRA_ID, id);
        PendingIntent content = PendingIntent.getActivity(ctx, number, open,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        notify(ctx, CH_NOTES, number, lc.getString(R.string.note_notif_title), title, title,
                content, System.currentTimeMillis());
    }

    private static PendingIntent openToday(Context ctx, int requestCode) {
        Intent open = new Intent(ctx, MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP)
                .putExtra(SessionReminder.EXTRA_SHOW_TODAY, true);
        return PendingIntent.getActivity(ctx, requestCode, open,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    private static PendingIntent openPatients(Context ctx, int requestCode) {
        Intent open = new Intent(ctx, PatientsActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        return PendingIntent.getActivity(ctx, requestCode, open,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    private static android.app.Notification publicVersion(Context ctx, String channel) {
        Context lc = LocaleManager.wrap(ctx.getApplicationContext());
        return new NotificationCompat.Builder(ctx, channel)
                .setSmallIcon(R.drawable.ic_stat_pulse)
                .setContentTitle(lc.getString(R.string.app_name))
                .setContentText(lc.getString(R.string.notif_public_text))
                .build();
    }

    private static void notify(Context ctx, String channel, int id, String title, String text, String big,
                               PendingIntent content, long when) {
        NotificationCompat.Builder b = new NotificationCompat.Builder(ctx, channel)
                .setSmallIcon(R.drawable.ic_stat_pulse)
                .setContentTitle(title)
                .setContentText(text)
                .setStyle(new NotificationCompat.BigTextStyle().bigText(big))
                .setCategory(NotificationCompat.CATEGORY_REMINDER)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setContentIntent(content)
                .setAutoCancel(true)
                .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
                .setPublicVersion(publicVersion(ctx, channel))
                .setWhen(when);
        try {
            NotificationManagerCompat.from(ctx).notify(id, b.build());
        } catch (SecurityException ignored) {
        }
    }
}
