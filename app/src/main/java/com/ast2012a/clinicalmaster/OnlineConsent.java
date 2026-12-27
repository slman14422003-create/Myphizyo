package com.ast2012a.clinicalmaster;

import android.app.Activity;
import android.content.Context;

final class OnlineConsent {
    private static final String PREFS = "online_consent";
    private static final String KEY = "translate_online";
    private static volatile boolean declinedThisSession;

    private OnlineConsent() {
    }

    static boolean granted(Context c) {
        return c.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY, false);
    }

    private static void grant(Context c) {
        c.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY, true).apply();
    }

    static void ensure(Activity a, Runnable proceed) {
        if (granted(a) || declinedThisSession || a.isFinishing() || a.isDestroyed()) {
            proceed.run();
            return;
        }
        android.app.Dialog dialog = new ClaudeDialog(a)
                .setTitle(a.getString(R.string.online_consent_title))
                .setMessage(a.getString(R.string.online_consent_msg))
                .setPositiveButton(a.getString(R.string.online_consent_allow), (d, w) -> {
                    grant(a);
                    proceed.run();
                })
                .setNegativeButton(a.getString(R.string.online_consent_deny), (d, w) -> {
                    declinedThisSession = true;
                    proceed.run();
                })
                .show();
        dialog.setOnCancelListener(d -> {
            declinedThisSession = true;
            proceed.run();
        });
    }
}
