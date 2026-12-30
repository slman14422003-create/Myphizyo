package com.ast2012a.clinicalmaster;

import android.content.Context;

import java.util.Set;

final class OfflineProvider implements TranslationProvider {
    private static final long TIMEOUT_MS = 60000L;

    @Override
    public String id() {
        return "mlkit";
    }

    @Override
    public boolean online() {
        return false;
    }

    @Override
    public boolean usable(Context context, String source, String target) {
        if (!MlKitTranslate.available()) return false;
        if (source == null || target == null || source.equals("auto") || source.equals("und") || source.equals("other")) return false;
        Set<String> have = TranslationModels.downloadedCached();
        String s = MlKitTranslate.code(source);
        String t = MlKitTranslate.code(target);
        if (s == null || t == null) return false;
        return have.contains(s) && have.contains(t) && have.contains(MlKitTranslate.code("en"));
    }

    @Override
    public Out translate(String text, String source, String target, Control control) throws Failure {
        String r = MlKitTranslate.run(text, source, target, control, TIMEOUT_MS);
        return new Out(r.trim(), source);
    }

    @Override
    public void abort() {
    }
}
