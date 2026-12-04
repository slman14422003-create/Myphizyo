package com.ast2012a.clinicalmaster;

import android.content.Context;
import android.content.SharedPreferences;

final class OcrSettings {
    static final int ENGINE_AUTO = 0;
    static final int ENGINE_TESS = 1;

    static final int LAYOUT_AUTO = 0;
    static final int LAYOUT_SINGLE_COLUMN = 1;
    static final int LAYOUT_MULTI_COLUMN = 2;
    static final int LAYOUT_SPARSE = 3;
    static final int LAYOUT_SINGLE_LINE = 4;

    static final int ROTATION_AUTO = -1;

    static final int ENHANCE_OFF = 0;
    static final int ENHANCE_LIGHT = 1;
    static final int ENHANCE_STANDARD = 2;
    static final int ENHANCE_STRONG = 3;

    static final int PROVIDER_OFFLINE_FIRST = 0;
    static final int PROVIDER_ONLINE_FIRST = 1;

    static final String LANG_AUTO = "auto";

    static final String[] LANG_CODES = {
            LANG_AUTO, "ara", "fas", "eng", "tur", "ara+eng", "fas+eng"
    };

    private static final String PREFS = "ocr_prefs";
    private static final String K_ENGINE = "engine";
    private static final String K_LANG = "default_lang";
    private static final String K_ENHANCE = "enhance";
    private static final String K_UNCERTAIN = "show_uncertain";
    private static final String K_AUTORUN = "auto_run";
    private static final String K_PROVIDER = "provider_order";
    private static final String K_PAREN = "term_parentheses";
    private static final String K_SIDE = "sheet_side_by_side";
    private static final String K_DOC_LANG = "doc_lang_";
    private static final String K_DOC_LAYOUT = "doc_layout_";

    private OcrSettings() {
    }

    private static SharedPreferences p(Context c) {
        return c.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    static int engine(Context c) {
        return p(c).getInt(K_ENGINE, ENGINE_AUTO) == ENGINE_TESS ? ENGINE_TESS : ENGINE_AUTO;
    }

    static void setEngine(Context c, int v) {
        p(c).edit().putInt(K_ENGINE, v).apply();
    }

    static String defaultLang(Context c) {
        return validLang(p(c).getString(K_LANG, LANG_AUTO));
    }

    static void setDefaultLang(Context c, String v) {
        p(c).edit().putString(K_LANG, validLang(v)).apply();
    }

    static String docLang(Context c, String hash) {
        String v = p(c).getString(K_DOC_LANG + hash, null);
        return v == null ? defaultLang(c) : validLang(v);
    }

    static boolean hasDocLang(Context c, String hash) {
        return p(c).contains(K_DOC_LANG + hash);
    }

    static void setDocLang(Context c, String hash, String lang) {
        p(c).edit().putString(K_DOC_LANG + hash, validLang(lang)).apply();
    }

    static int docLayout(Context c, String hash) {
        int v = p(c).getInt(K_DOC_LAYOUT + hash, LAYOUT_AUTO);
        return v < LAYOUT_AUTO || v > LAYOUT_SINGLE_LINE ? LAYOUT_AUTO : v;
    }

    static void setDocLayout(Context c, String hash, int layout) {
        p(c).edit().putInt(K_DOC_LAYOUT + hash, layout).apply();
    }

    static int enhance(Context c) {
        int v = p(c).getInt(K_ENHANCE, ENHANCE_STANDARD);
        return Math.max(ENHANCE_OFF, Math.min(ENHANCE_STRONG, v));
    }

    static void setEnhance(Context c, int v) {
        p(c).edit().putInt(K_ENHANCE, v).apply();
    }

    static boolean showUncertain(Context c) {
        return p(c).getBoolean(K_UNCERTAIN, true);
    }

    static void setShowUncertain(Context c, boolean v) {
        p(c).edit().putBoolean(K_UNCERTAIN, v).apply();
    }

    static boolean autoRun(Context c) {
        return p(c).getBoolean(K_AUTORUN, true);
    }

    static void setAutoRun(Context c, boolean v) {
        p(c).edit().putBoolean(K_AUTORUN, v).apply();
    }

    static int providerOrder(Context c) {
        return p(c).getInt(K_PROVIDER, PROVIDER_OFFLINE_FIRST) == PROVIDER_ONLINE_FIRST
                ? PROVIDER_ONLINE_FIRST : PROVIDER_OFFLINE_FIRST;
    }

    static void setProviderOrder(Context c, int v) {
        p(c).edit().putInt(K_PROVIDER, v).apply();
    }

    static boolean termParentheses(Context c) {
        return p(c).getBoolean(K_PAREN, false);
    }

    static void setTermParentheses(Context c, boolean v) {
        p(c).edit().putBoolean(K_PAREN, v).apply();
    }

    static boolean sideBySide(Context c, boolean fallback) {
        return p(c).getBoolean(K_SIDE, fallback);
    }

    static void setSideBySide(Context c, boolean v) {
        p(c).edit().putBoolean(K_SIDE, v).apply();
    }

    static String validLang(String v) {
        if (v == null) return LANG_AUTO;
        for (String s : LANG_CODES) if (s.equals(v)) return v;
        return LANG_AUTO;
    }

    static int langIndex(String v) {
        for (int i = 0; i < LANG_CODES.length; i++) if (LANG_CODES[i].equals(v)) return i;
        return 0;
    }

    static int langLabel(String code) {
        switch (code) {
            case "ara":
                return R.string.ocr_lang_ara;
            case "fas":
                return R.string.ocr_lang_fas;
            case "eng":
                return R.string.ocr_lang_eng;
            case "tur":
                return R.string.ocr_lang_tur;
            case "ara+eng":
                return R.string.ocr_lang_ara_eng;
            case "fas+eng":
                return R.string.ocr_lang_fas_eng;
            default:
                return R.string.ocr_lang_auto;
        }
    }

    static int layoutLabel(int layout) {
        switch (layout) {
            case LAYOUT_SINGLE_COLUMN:
                return R.string.ocr_layout_single;
            case LAYOUT_MULTI_COLUMN:
                return R.string.ocr_layout_multi;
            case LAYOUT_SPARSE:
                return R.string.ocr_layout_sparse;
            case LAYOUT_SINGLE_LINE:
                return R.string.ocr_layout_line;
            default:
                return R.string.ocr_layout_auto;
        }
    }

    static int enhanceLabel(int level) {
        switch (level) {
            case ENHANCE_OFF:
                return R.string.ocr_enh_off;
            case ENHANCE_LIGHT:
                return R.string.ocr_enh_light;
            case ENHANCE_STRONG:
                return R.string.ocr_enh_strong;
            default:
                return R.string.ocr_enh_standard;
        }
    }

    static void clearDocState(Context c, String hash) {
        p(c).edit().remove(K_DOC_LANG + hash).remove(K_DOC_LAYOUT + hash).apply();
    }
}
