package com.ast2012a.clinicalmaster;

import android.os.Handler;
import android.os.Looper;

import java.util.Collections;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

final class TranslationModels {
    static final String[] LANGS = {"ar", "fa", "tr", "en"};
    static final long APPROX_BYTES = 30L * 1024 * 1024;

    interface Listener {
        void onChanged();
    }

    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final ExecutorService POOL = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "tr-models");
        t.setDaemon(true);
        return t;
    });
    private static final Set<String> BUSY = Collections.synchronizedSet(new HashSet<>());
    private static final Set<String> FAILED = Collections.synchronizedSet(new HashSet<>());
    private static volatile Set<String> cache = new HashSet<>();
    private static volatile long cachedAt;
    private static volatile Listener listener;

    private TranslationModels() {
    }

    static void setListener(Listener l) {
        listener = l;
    }

    private static void notifyChanged() {
        final Listener l = listener;
        if (l != null) MAIN.post(l::onChanged);
    }

    static boolean supported() {
        return MlKitTranslate.available();
    }

    static Set<String> downloadedCached() {
        long now = System.currentTimeMillis();
        if (now - cachedAt > 8000L) {
            cache = MlKitTranslate.downloaded();
            cachedAt = now;
        }
        return cache;
    }

    static void refresh() {
        POOL.execute(() -> {
            cache = MlKitTranslate.downloaded();
            cachedAt = System.currentTimeMillis();
            notifyChanged();
        });
    }

    static boolean has(String lang) {
        String c = MlKitTranslate.code(lang);
        return c != null && cache.contains(c);
    }

    static boolean busy(String lang) {
        return BUSY.contains(lang);
    }

    static boolean failed(String lang) {
        return FAILED.contains(lang);
    }

    static String error(String lang) {
        return MlKitTranslate.lastError(lang);
    }

    static int installedCount() {
        int n = 0;
        for (String l : LANGS) if (has(l)) n++;
        return n;
    }

    static void download(String lang) {
        if (!BUSY.add(lang)) return;
        FAILED.remove(lang);
        notifyChanged();
        MlKitTranslate.download(lang, ok -> {
            BUSY.remove(lang);
            if (!ok) FAILED.add(lang);
            cachedAt = 0L;
            refresh();
        });
    }

    static void delete(String lang) {
        if (!BUSY.add(lang)) return;
        notifyChanged();
        MlKitTranslate.delete(lang, ok -> {
            BUSY.remove(lang);
            cachedAt = 0L;
            refresh();
        });
    }

    static void deleteAll() {
        for (String l : LANGS) if (has(l)) delete(l);
    }
}
