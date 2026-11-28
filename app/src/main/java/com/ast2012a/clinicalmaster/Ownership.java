package com.ast2012a.clinicalmaster;

import android.app.Activity;
import android.app.Application;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;

/**
 * Terms acceptance and the ownership notice.
 *
 * Raise TERMS_VERSION whenever the terms text changes: every user who accepted an older
 * version is asked to accept again (SplashActivity, MainActivity and the central gate in
 * ClinicalMasterApp all check isAccepted()).
 */
public final class Ownership {

    public static final int TERMS_VERSION = 1;

    private static final String PREFS = "terms_prefs";
    private static final String KEY_VERSION = "accepted_version";
    private static final String KEY_DATE = "accepted_at";

    private Ownership() {
    }

    private static SharedPreferences prefs(Context c) {
        return c.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    /** true only if the user accepted exactly the current terms version. */
    public static boolean isAccepted(Context c) {
        return prefs(c).getInt(KEY_VERSION, 0) == TERMS_VERSION;
    }

    public static void accept(Context c) {
        prefs(c).edit()
                .putInt(KEY_VERSION, TERMS_VERSION)
                .putLong(KEY_DATE, System.currentTimeMillis())
                .apply();
    }

    /** Millis of the last acceptance, or 0 if never accepted. */
    public static long acceptedAt(Context c) {
        return prefs(c).getLong(KEY_DATE, 0L);
    }

    /** Appends the ownership notice to any text the app shares. */
    public static String withFooter(Context c, String text) {
        String t = text == null ? "" : text.trim();
        String footer = c.getString(R.string.rights_footer);
        return t.isEmpty() ? footer : t + "\n\n" + footer;
    }

    /**
     * Central gate: no screen except the intro, the terms and the safety screens opens before the
     * current terms version is accepted (covers shortcuts and "Open with" PDF launches too).
     */
    public static void installGate(Application app) {
        app.registerActivityLifecycleCallbacks(new Application.ActivityLifecycleCallbacks() {
            @Override
            public void onActivityCreated(Activity a, Bundle b) {
                if (a.isFinishing() || isExempt(a) || isAccepted(a)) return;
                a.startActivity(new Intent(a, OnboardingActivity.class)
                        .putExtra(OnboardingActivity.EXTRA_TERMS_ONLY, true)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
                a.finish();
            }

            @Override public void onActivityStarted(Activity a) { }
            @Override public void onActivityResumed(Activity a) { }
            @Override public void onActivityPaused(Activity a) { }
            @Override public void onActivityStopped(Activity a) { }
            @Override public void onActivitySaveInstanceState(Activity a, Bundle b) { }
            @Override public void onActivityDestroyed(Activity a) { }
        });
    }

    private static boolean isExempt(Activity a) {
        return a instanceof RestoreActivity || a instanceof SplashActivity || a instanceof OnboardingActivity
                || a instanceof TermsActivity || a instanceof UnofficialCopyActivity
                || a instanceof UnlockActivity || a instanceof CrashActivity;
    }
}
