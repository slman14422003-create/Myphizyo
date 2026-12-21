package com.ast2012a.clinicalmaster;

import android.app.AlarmManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

public class SessionReminderReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        String action = intent == null ? null : intent.getAction();
        if (action == null) return;

        if (!IntegrityGuard.isTrusted(context)) return;
        long now = System.currentTimeMillis();
        try {
            if (NoteReminders.ACTION_FIRE.equals(action)) {
                NoteReminders.fire(context, intent.getStringExtra(NoteReminders.EXTRA_ID));
            } else if (!SessionReminder.ACTION_FIRE.equals(action)) {
                NoteReminders.rescheduleAll(context);
            }
        } catch (Throwable ignored) {
        }
        try {
            if (SessionReminder.ACTION_FIRE.equals(action)) {
                ReminderEngine.processDue(context, now, ReminderEngine.CATCH_UP_MS);
            } else if (Intent.ACTION_BOOT_COMPLETED.equals(action)) {
                ReminderEngine.processDue(context, now, ReminderEngine.CATCH_UP_MS);
            } else if (Intent.ACTION_TIME_CHANGED.equals(action)
                    || Intent.ACTION_TIMEZONE_CHANGED.equals(action)) {
                ReminderConfig.setLastProcessed(context, now);
            } else if (Intent.ACTION_MY_PACKAGE_REPLACED.equals(action)
                    || AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED.equals(action)) {
            }
        } catch (Throwable ignored) {
        } finally {
            try {
                ReminderEngine.reschedule(context);
            } catch (Throwable ignored) {
            }
        }
    }
}
