package com.ast2012a.clinicalmaster;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;

import org.json.JSONArray;
import org.json.JSONObject;

final class NoteReminders {
    static final String ACTION_FIRE = "com.ast2012a.clinicalmaster.action.NOTE_REMINDER";
    static final String EXTRA_ID = "note_id";
    private static final String PREFS = "note_reminders";
    private static final long STALE_MS = 7L * 24 * 60 * 60 * 1000;

    private NoteReminders() {
    }

    private static SharedPreferences fired(Context c) {
        return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    private static PendingIntent alarm(Context c, String id) {
        Intent i = new Intent(c, SessionReminderReceiver.class)
                .setAction(ACTION_FIRE)
                .setData(Uri.fromParts("note", id, null))
                .putExtra(EXTRA_ID, id);
        return PendingIntent.getBroadcast(c, 0, i,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    static void arm(Context context, String id, long at) {
        Context c = context.getApplicationContext();
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return;
        PendingIntent pi = alarm(c, id);
        am.cancel(pi);
        if (at <= 0 || fired(c).getLong(id, 0) == at || at < System.currentTimeMillis() - STALE_MS) return;
        try {
            if (ReminderEngine.canExact(c)) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi);
            else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi);
        } catch (SecurityException e) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi);
        }
    }

    static void rescheduleAll(Context c) {
        JSONArray all = NotesActivity.load(c);
        for (int i = 0; i < all.length(); i++) {
            JSONObject n = all.optJSONObject(i);
            if (n != null && n.optLong("r") > 0) arm(c, n.optString("id"), n.optLong("r"));
        }
    }

    static void fire(Context c, String id) {
        if (id == null) return;
        JSONArray all = NotesActivity.load(c);
        for (int i = 0; i < all.length(); i++) {
            JSONObject n = all.optJSONObject(i);
            if (n == null || !id.equals(n.optString("id"))) continue;
            long at = n.optLong("r");
            if (at <= 0 || at > System.currentTimeMillis() + 60000 || fired(c).getLong(id, 0) == at) return;
            fired(c).edit().putLong(id, at).apply();
            ReminderEngine.postNote(c, id, n.optString("t"));
            return;
        }
    }
}
