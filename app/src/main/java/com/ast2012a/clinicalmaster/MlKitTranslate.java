package com.ast2012a.clinicalmaster;

import com.google.android.gms.tasks.Task;
import com.google.mlkit.common.MlKitException;
import com.google.mlkit.common.model.DownloadConditions;
import com.google.mlkit.common.model.RemoteModelManager;
import com.google.mlkit.nl.translate.TranslateLanguage;
import com.google.mlkit.nl.translate.TranslateRemoteModel;
import com.google.mlkit.nl.translate.Translation;
import com.google.mlkit.nl.translate.Translator;
import com.google.mlkit.nl.translate.TranslatorOptions;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

final class MlKitTranslate {
    interface Done {
        void onDone(boolean ok);
    }

    private static Boolean available;
    private static final Map<String, Translator> TRANSLATORS = new HashMap<>();
    private static final Map<String, String> ERRORS = new ConcurrentHashMap<>();

    private MlKitTranslate() {
    }

    static synchronized boolean available() {
        if (available == null) {
            try {
                Class.forName("com.google.mlkit.nl.translate.Translation");
                available = Boolean.TRUE;
            } catch (Throwable t) {
                available = Boolean.FALSE;
            }
        }
        return available;
    }

    static String code(String lang) {
        if (lang == null) return null;
        switch (lang) {
            case "ar":
                return TranslateLanguage.ARABIC;
            case "fa":
                return TranslateLanguage.PERSIAN;
            case "tr":
                return TranslateLanguage.TURKISH;
            case "en":
                return TranslateLanguage.ENGLISH;
            case "fr":
                return TranslateLanguage.FRENCH;
            case "de":
                return TranslateLanguage.GERMAN;
            case "es":
                return TranslateLanguage.SPANISH;
            case "it":
                return TranslateLanguage.ITALIAN;
            case "ru":
                return TranslateLanguage.RUSSIAN;
            case "hi":
                return TranslateLanguage.HINDI;
            case "ur":
                return TranslateLanguage.URDU;
            case "zh-CN":
                return TranslateLanguage.CHINESE;
            default:
                return null;
        }
    }

    static Set<String> downloaded() {
        Set<String> out = new HashSet<>();
        if (!available()) return out;
        try {
            Task<Set<TranslateRemoteModel>> t = RemoteModelManager.getInstance().getDownloadedModels(TranslateRemoteModel.class);
            Set<TranslateRemoteModel> set = com.google.android.gms.tasks.Tasks.await(t, 15, TimeUnit.SECONDS);
            for (TranslateRemoteModel m : set) out.add(m.getLanguage());
        } catch (Throwable ignored) {
        }
        return out;
    }

    static String lastError(String lang) {
        return ERRORS.get(lang);
    }

    private static String describe(Throwable e) {
        StringBuilder sb = new StringBuilder();
        if (e instanceof MlKitException) sb.append(((MlKitException) e).getErrorCode()).append(": ");
        String m = e.getMessage();
        if (m == null || m.isEmpty()) m = "unknown";
        m = m.replace('\n', ' ');
        if (m.length() > 120) m = m.substring(0, 120);
        sb.append(m);
        Throwable cause = e.getCause();
        if (cause != null && cause != e && cause.getMessage() != null) {
            String cm = cause.getMessage().replace('\n', ' ');
            if (cm.length() > 80) cm = cm.substring(0, 80);
            sb.append(" / ").append(cm);
        }
        return sb.toString();
    }

    static void download(String lang, Done done) {
        String c = code(lang);
        ERRORS.remove(lang);
        if (!available() || c == null) {
            ERRORS.put(lang, "unavailable");
            done.onDone(false);
            return;
        }
        try {
            TranslateRemoteModel model = new TranslateRemoteModel.Builder(c).build();
            RemoteModelManager.getInstance().download(model, new DownloadConditions.Builder().build())
                    .addOnSuccessListener(v -> done.onDone(true))
                    .addOnFailureListener(e -> {
                        ERRORS.put(lang, describe(e));
                        done.onDone(false);
                    });
        } catch (Throwable t) {
            ERRORS.put(lang, describe(t));
            done.onDone(false);
        }
    }

    static void delete(String lang, Done done) {
        String c = code(lang);
        if (!available() || c == null) {
            done.onDone(false);
            return;
        }
        try {
            TranslateRemoteModel model = new TranslateRemoteModel.Builder(c).build();
            RemoteModelManager.getInstance().deleteDownloadedModel(model)
                    .addOnSuccessListener(v -> done.onDone(true))
                    .addOnFailureListener(e -> done.onDone(false));
            closeAll();
        } catch (Throwable t) {
            done.onDone(false);
        }
    }

    static synchronized void closeAll() {
        for (Translator t : TRANSLATORS.values()) {
            try {
                t.close();
            } catch (Throwable ignored) {
            }
        }
        TRANSLATORS.clear();
    }

    private static synchronized Translator translator(String s, String t) {
        String key = s + ">" + t;
        Translator tr = TRANSLATORS.get(key);
        if (tr == null) {
            if (TRANSLATORS.size() >= 3) closeAll();
            tr = Translation.getClient(new TranslatorOptions.Builder().setSourceLanguage(s).setTargetLanguage(t).build());
            TRANSLATORS.put(key, tr);
        }
        return tr;
    }

    static String run(String text, String source, String target, TranslationProvider.Control control, long timeoutMs) throws TranslationProvider.Failure {
        String s = code(source);
        String t = code(target);
        if (s == null || t == null) throw new TranslationProvider.Failure(PdfTranslator.ERR_GENERIC);
        final String[] out = new String[1];
        final boolean[] ok = new boolean[1];
        final CountDownLatch latch = new CountDownLatch(1);
        try {
            translator(s, t).translate(text).addOnCompleteListener(task -> {
                if (task.isSuccessful()) {
                    out[0] = task.getResult();
                    ok[0] = true;
                }
                latch.countDown();
            });
            long end = System.currentTimeMillis() + timeoutMs;
            while (!latch.await(200, TimeUnit.MILLISECONDS)) {
                if (control != null && control.cancelled()) throw new TranslationProvider.Failure(PdfTranslator.ERR_GENERIC);
                if (System.currentTimeMillis() > end) throw new TranslationProvider.Failure(PdfTranslator.ERR_TIMEOUT);
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new TranslationProvider.Failure(PdfTranslator.ERR_GENERIC, e);
        } catch (TranslationProvider.Failure f) {
            throw f;
        } catch (Throwable e) {
            throw new TranslationProvider.Failure(PdfTranslator.ERR_GENERIC, e);
        }
        if (!ok[0] || out[0] == null || out[0].trim().isEmpty()) throw new TranslationProvider.Failure(PdfTranslator.ERR_GENERIC);
        return out[0];
    }
}
