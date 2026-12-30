package com.ast2012a.clinicalmaster;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.widget.Toast;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class PrivacyGuard {
    private static final Pattern PHONE_RUN = Pattern.compile("\\p{Nd}[\\p{Nd}\\s()\\-]{5,}\\p{Nd}");
    private static final int PHONE_TAIL = 7;
    private static volatile Context app;

    private PrivacyGuard() {
    }

    static void install(Context c) {
        app = c.getApplicationContext();
    }

    static boolean blocks(String text) {
        final Context c = app;
        if (c == null || text == null || text.trim().isEmpty() || !containsPatientData(c, text)) return false;
        new Handler(Looper.getMainLooper()).post(() ->
                Toast.makeText(c, R.string.privacy_blocked, Toast.LENGTH_LONG).show());
        return true;
    }

    private static boolean containsPatientData(Context c, String text) {
        String hay = " " + SearchNorm.norm(text) + " ";
        StringBuilder runs = new StringBuilder(" ");
        Matcher m = PHONE_RUN.matcher(text);
        while (m.find()) runs.append(digits(m.group())).append(' ');
        for (Patient p : PatientManager.loadPatients(c)) {
            String name = SearchNorm.norm(p.name);
            if (name.indexOf(' ') > 0 && hay.contains(" " + name + " ")) return true;
            String phone = digits(p.phone);
            if (phone.length() >= PHONE_TAIL
                    && runs.indexOf(phone.substring(phone.length() - PHONE_TAIL)) >= 0) return true;
        }
        return false;
    }

    private static String digits(String s) {
        StringBuilder b = new StringBuilder();
        if (s != null) {
            for (int i = 0; i < s.length(); i++) {
                int d = Character.digit(s.charAt(i), 10);
                if (d >= 0) b.append(d);
            }
        }
        return b.toString();
    }
}
