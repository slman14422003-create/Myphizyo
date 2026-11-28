package com.ast2012a.clinicalmaster;

import android.app.AlarmManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/**
 * Receives the reminder alarm and the system events that require re-setting it:
 * reboot, app update, clock/time-zone changes, and a change of the exact-alarm permission.
 */
public class SessionReminderReceiver extends BroadcastReceiver {

    @Override
    public void onReceive(Context context, Intent intent) {
        String action = intent == null ? null : intent.getAction();
        if (action == null) return;
        // an unofficial copy must not post patient notifications
        if (!IntegrityGuard.isTrusted(context)) return;
        long now = System.currentTimeMillis();
        try {
            if (SessionReminder.ACTION_FIRE.equals(action)) {
                ReminderEngine.processDue(context, now, ReminderEngine.CATCH_UP_MS);
            } else if (Intent.ACTION_BOOT_COMPLETED.equals(action)) {
                // alerts that came due while the phone was off still arrive (within the catch-up window)
                ReminderEngine.processDue(context, now, ReminderEngine.CATCH_UP_MS);
            } else if (Intent.ACTION_TIME_CHANGED.equals(action)
                    || Intent.ACTION_TIMEZONE_CHANGED.equals(action)) {
                // the clock moved: do not replay or skip anything, just plan again from now
                ReminderConfig.setLastProcessed(context, now);
            } else if (Intent.ACTION_MY_PACKAGE_REPLACED.equals(action)
                    || AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED.equals(action)) {
                // nothing to fire, only re-set the alarm below
            }
        } catch (Throwable ignored) {
            // never crash the app because of a reminder
        } finally {
            try {
                ReminderEngine.reschedule(context);
            } catch (Throwable ignored) {
            }
        }
    }
}
