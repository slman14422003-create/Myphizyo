package com.ast2012a.clinicalmaster;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.content.res.Resources;

import androidx.appcompat.app.AppCompatDelegate;
import androidx.core.os.LocaleListCompat;

import java.util.Locale;

public final class LocaleManager {

    public static final String LANG_SYSTEM = "system";
    public static final String LANG_AR = "ar";
    public static final String LANG_EN = "en";

    public static final String LANG_FA = "fa";
    public static final String LANG_TR = "tr";

    private static final String PREFS = "settings_prefs";
    private static final String KEY_LANGUAGE = "app_language";

    private LocaleManager() {
    }

    /** اللغة المختارة: أول تشغيل بدون اختيار = لغة الجهاز تلقائيًا. */
    public static String get(Context context) {
        SharedPreferences p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        String value = p.getString(KEY_LANGUAGE, LANG_SYSTEM);
        if (supported(value)) return value;
        return LANG_SYSTEM;
    }

    public static void set(Context context, String language) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().putString(KEY_LANGUAGE, language).apply();
        apply(language);
    }

    /**
     * اللغة الفعلية التي تُعرض: التطبيق يدعم العربية والإنجليزية فقط، فلغة الجهاز التلقائية
     * تتحول إلى العربية إذا كان الجهاز بالعربية، وإلى الإنجليزية لأي لغة أخرى (بدل الوقوع
     * على العربية الافتراضية لمن جهازه بالفرنسية أو غيرها).
     */
    public static String effective(String language) {
        if (supported(language)) return language;
        Locale sys = Resources.getSystem().getConfiguration().getLocales().get(0);
        return supported(sys.getLanguage()) ? sys.getLanguage() : LANG_EN;
    }

    public static void applySaved(Context context) {
        String eff = effective(get(context));
        LocaleListCompat wanted = LocaleListCompat.forLanguageTags(eff);
        if (!AppCompatDelegate.getApplicationLocales().equals(wanted)) {
            apply(get(context));
        } else {
            Locale.setDefault(Locale.forLanguageTag(eff));
        }
    }

    static String current() {
        Context app = ClinicalMasterApp.appContext();
        return app == null ? Locale.getDefault().getLanguage() : effective(get(app));
    }

    static void syncDefault() {
        Locale.setDefault(Locale.forLanguageTag(current()));
    }

    public static Context wrap(Context base) {
        Locale locale = Locale.forLanguageTag(effective(get(base)));
        Locale.setDefault(locale);
        Configuration config = new Configuration(base.getResources().getConfiguration());
        config.setLocale(locale);
        config.setLayoutDirection(locale);
        return base.createConfigurationContext(config);
    }

    private static boolean supported(String code) {
        return LANG_AR.equals(code) || LANG_EN.equals(code) || LANG_FA.equals(code) || LANG_TR.equals(code);
    }

    public static int labelRes(String language) {
        if (LANG_FA.equals(language)) return R.string.ui_language_persian;
        if (LANG_TR.equals(language)) return R.string.ui_language_turkish;
        if (LANG_EN.equals(language)) return R.string.ui_language_english;
        if (LANG_SYSTEM.equals(language)) return R.string.ui_language_system;
        return R.string.ui_language_arabic;
    }

    private static void apply(String language) {
        String eff = effective(language);
        Locale.setDefault(Locale.forLanguageTag(eff));
        AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(eff));
    }
}
