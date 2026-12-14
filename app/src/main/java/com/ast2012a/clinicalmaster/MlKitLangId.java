package com.ast2012a.clinicalmaster;

import com.google.android.gms.tasks.Tasks;
import com.google.mlkit.nl.languageid.LanguageIdentification;
import com.google.mlkit.nl.languageid.LanguageIdentifier;

import java.util.concurrent.TimeUnit;

final class MlKitLangId {
    private static LanguageIdentifier client;
    private static Boolean available;

    private MlKitLangId() {
    }

    static synchronized boolean available() {
        if (available == null) {
            try {
                Class.forName("com.google.mlkit.nl.languageid.LanguageIdentification");
                available = Boolean.TRUE;
            } catch (Throwable t) {
                available = Boolean.FALSE;
            }
        }
        return available;
    }

    static synchronized String identify(String text) {
        if (!available() || text == null || text.trim().length() < 8) return "und";
        try {
            if (client == null) client = LanguageIdentification.getClient();
            String r = Tasks.await(client.identifyLanguage(text), 10, TimeUnit.SECONDS);
            return r == null ? "und" : r;
        } catch (Throwable t) {
            return "und";
        }
    }

    static synchronized void release() {
        if (client != null) {
            try {
                client.close();
            } catch (Throwable ignored) {
            }
            client = null;
        }
    }
}
