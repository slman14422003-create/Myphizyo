package com.ast2012a.clinicalmaster;

import android.app.Activity;
import android.os.StatFs;
import android.text.format.Formatter;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import android.app.Dialog;

final class OcrTranslateSettings {
    private final Activity a;
    private final TextView engineSub;
    private final TextView langSub;
    private final TextView enhSub;
    private final TextView uncertainSub;
    private final TextView autoSub;
    private final TextView modelsSub;
    private final TextView providerSub;
    private final TextView parenSub;
    private final TextView clearTrSub;
    private final TextView clearOcrSub;
    private final com.google.android.material.materialswitch.MaterialSwitch uncertainSw;
    private final com.google.android.material.materialswitch.MaterialSwitch autoSw;
    private final com.google.android.material.materialswitch.MaterialSwitch parenSw;
    private LinearLayout modelRows;
    private TextView modelFooter;
    private Dialog modelDialog;

    OcrTranslateSettings(Activity activity) {
        a = activity;
        engineSub = a.findViewById(R.id.s_engine_sub);
        langSub = a.findViewById(R.id.s_lang_sub);
        enhSub = a.findViewById(R.id.s_enh_sub);
        uncertainSub = a.findViewById(R.id.s_uncertain_sub);
        autoSub = a.findViewById(R.id.s_autorun_sub);
        modelsSub = a.findViewById(R.id.s_models_sub);
        providerSub = a.findViewById(R.id.s_provider_sub);
        parenSub = a.findViewById(R.id.s_paren_sub);
        clearTrSub = a.findViewById(R.id.s_clear_tr_sub);
        clearOcrSub = a.findViewById(R.id.s_clear_ocr_sub);
        uncertainSw = a.findViewById(R.id.s_uncertain_switch);
        autoSw = a.findViewById(R.id.s_autorun_switch);
        parenSw = a.findViewById(R.id.s_paren_switch);
        a.findViewById(R.id.s_engine).setOnClickListener(v -> chooseEngine());
        a.findViewById(R.id.s_lang).setOnClickListener(v -> chooseLang());
        a.findViewById(R.id.s_enh).setOnClickListener(v -> chooseEnhance());
        a.findViewById(R.id.s_uncertain).setOnClickListener(v -> {
            OcrSettings.setShowUncertain(a, !OcrSettings.showUncertain(a));
            refresh();
        });
        a.findViewById(R.id.s_autorun).setOnClickListener(v -> {
            OcrSettings.setAutoRun(a, !OcrSettings.autoRun(a));
            refresh();
        });
        a.findViewById(R.id.s_models).setOnClickListener(v -> showModels());
        a.findViewById(R.id.s_provider).setOnClickListener(v -> chooseProvider());
        a.findViewById(R.id.s_paren).setOnClickListener(v -> {
            OcrSettings.setTermParentheses(a, !OcrSettings.termParentheses(a));
            refresh();
        });
        a.findViewById(R.id.s_clear_tr).setOnClickListener(v -> confirmClear(true));
        a.findViewById(R.id.s_clear_ocr).setOnClickListener(v -> confirmClear(false));
    }

    void attach() {
        TranslationModels.setListener(this::onModelsChanged);
        TranslationModels.refresh();
        refresh();
    }

    void detach() {
        TranslationModels.setListener(null);
        if (modelDialog != null) {
            try {
                modelDialog.dismiss();
            } catch (RuntimeException ignored) {
            }
            modelDialog = null;
        }
    }

    private String size(long bytes) {
        return Formatter.formatShortFileSize(a, bytes);
    }

    private void onModelsChanged() {
        refresh();
        if (modelRows != null && modelDialog != null && modelDialog.isShowing()) fillModelRows();
    }

    private void refresh() {
        engineSub.setText(OcrSettings.engine(a) == OcrSettings.ENGINE_TESS ? R.string.set_engine_tess : R.string.set_engine_auto);
        langSub.setText(OcrSettings.langLabel(OcrSettings.defaultLang(a)));
        enhSub.setText(OcrSettings.enhanceLabel(OcrSettings.enhance(a)));
        uncertainSub.setText(R.string.set_uncertain_sub);
        autoSub.setText(R.string.set_autorun_sub);
        uncertainSw.setChecked(OcrSettings.showUncertain(a));
        autoSw.setChecked(OcrSettings.autoRun(a));
        parenSw.setChecked(OcrSettings.termParentheses(a));
        parenSub.setText(R.string.set_paren_sub);
        if (TranslationModels.supported()) {
            modelsSub.setText(a.getString(R.string.set_models_sub, TranslationModels.installedCount(), TranslationModels.LANGS.length));
        } else {
            modelsSub.setText(R.string.set_models_missing);
        }
        providerSub.setText(OcrSettings.providerOrder(a) == OcrSettings.PROVIDER_ONLINE_FIRST
                ? R.string.set_provider_online : R.string.set_provider_offline);
        clearTrSub.setText(a.getString(R.string.set_clear_tr_sub, size(TranslationCache.bytes(a))));
        clearOcrSub.setText(a.getString(R.string.set_clear_ocr_sub, size(OcrEngine.cacheBytes(a))));
    }

    private void chooseEngine() {
        String[] items = {a.getString(R.string.set_engine_auto), a.getString(R.string.set_engine_tess)};
        new ClaudeDialog(a)
                .setTitle(a.getString(R.string.set_engine_title))
                .setSingleChoiceItems(items, OcrSettings.engine(a) == OcrSettings.ENGINE_TESS ? 1 : 0, (d, w) -> {
                    OcrSettings.setEngine(a, w == 1 ? OcrSettings.ENGINE_TESS : OcrSettings.ENGINE_AUTO);
                    refresh();
                })
                .show();
    }

    private void chooseLang() {
        String[] items = new String[OcrSettings.LANG_CODES.length];
        for (int i = 0; i < items.length; i++) items[i] = a.getString(OcrSettings.langLabel(OcrSettings.LANG_CODES[i]));
        new ClaudeDialog(a)
                .setTitle(a.getString(R.string.set_lang_title))
                .setSingleChoiceItems(items, OcrSettings.langIndex(OcrSettings.defaultLang(a)), (d, w) -> {
                    OcrSettings.setDefaultLang(a, OcrSettings.LANG_CODES[w]);
                    refresh();
                })
                .show();
    }

    private void chooseEnhance() {
        String[] items = new String[4];
        for (int i = 0; i < 4; i++) items[i] = a.getString(OcrSettings.enhanceLabel(i));
        new ClaudeDialog(a)
                .setTitle(a.getString(R.string.set_enh_title))
                .setSingleChoiceItems(items, OcrSettings.enhance(a), (d, w) -> {
                    OcrSettings.setEnhance(a, w);
                    refresh();
                })
                .show();
    }

    private void chooseProvider() {
        String[] items = {a.getString(R.string.set_provider_offline), a.getString(R.string.set_provider_online)};
        new ClaudeDialog(a)
                .setTitle(a.getString(R.string.set_provider_title))
                .setMessage(a.getString(R.string.set_provider_note))
                .setSingleChoiceItems(items, OcrSettings.providerOrder(a) == OcrSettings.PROVIDER_ONLINE_FIRST ? 1 : 0, (d, w) -> {
                    OcrSettings.setProviderOrder(a, w == 1 ? OcrSettings.PROVIDER_ONLINE_FIRST : OcrSettings.PROVIDER_OFFLINE_FIRST);
                    refresh();
                })
                .show();
    }

    private void confirmClear(final boolean translation) {
        new ClaudeDialog(a)
                .setTitle(a.getString(translation ? R.string.set_clear_tr_title : R.string.set_clear_ocr_title))
                .setMessage(a.getString(translation ? R.string.set_clear_tr_confirm : R.string.set_clear_ocr_confirm))
                .setPositiveButton(a.getString(R.string.pdft_delete), (d, w) -> {
                    if (translation) TranslationCache.clear(a);
                    else OcrEngine.clearAll(a);
                    refresh();
                    Toast.makeText(a, R.string.set_cleared, Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton(a.getString(R.string.ui_language_cancel), null)
                .setDestructive(true)
                .show();
    }

    private void showModels() {
        if (!TranslationModels.supported()) {
            Toast.makeText(a, R.string.set_models_missing, Toast.LENGTH_LONG).show();
            return;
        }
        LinearLayout col = new LinearLayout(a);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(Ui.dp(a, 20), Ui.dp(a, 4), Ui.dp(a, 20), Ui.dp(a, 8));
        modelRows = new LinearLayout(a);
        modelRows.setOrientation(LinearLayout.VERTICAL);
        col.addView(modelRows);
        modelFooter = new TextView(a);
        modelFooter.setTextColor(a.getColor(R.color.text_secondary));
        modelFooter.setTextSize(12.5f);
        modelFooter.setPadding(0, Ui.dp(a, 10), 0, 0);
        modelFooter.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START);
        col.addView(modelFooter);
        fillModelRows();
        modelDialog = new ClaudeDialog(a)
                .setTitle(a.getString(R.string.set_models_title))
                .setView(col)
                .setNegativeButton(a.getString(R.string.ocr_close), null)
                .show();
        TranslationModels.refresh();
    }

    private void fillModelRows() {
        modelRows.removeAllViews();
        for (final String lang : TranslationModels.LANGS) {
            LinearLayout r = new LinearLayout(a);
            r.setOrientation(LinearLayout.HORIZONTAL);
            r.setGravity(Gravity.CENTER_VERTICAL);
            r.setMinimumHeight(Ui.dp(a, 52));
            LinearLayout text = new LinearLayout(a);
            text.setOrientation(LinearLayout.VERTICAL);
            TextView name = new TextView(a);
            name.setText(PdfSelectionUi.langName(lang));
            name.setTextColor(a.getColor(R.color.text_primary));
            name.setTextSize(15.5f);
            name.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START);
            TextView st = new TextView(a);
            st.setTextColor(a.getColor(R.color.text_secondary));
            st.setTextSize(12.5f);
            st.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START);
            text.addView(name);
            text.addView(st);
            r.addView(text, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            TextView act = new TextView(a);
            act.setTextColor(Ui.attr(a, R.attr.cmPrimary));
            act.setTypeface(act.getTypeface(), android.graphics.Typeface.BOLD);
            act.setPadding(Ui.dp(a, 10), Ui.dp(a, 8), Ui.dp(a, 4), Ui.dp(a, 8));
            boolean busy = TranslationModels.busy(lang);
            boolean has = TranslationModels.has(lang);
            if (busy) {
                st.setText(R.string.set_models_working);
                act.setText("");
            } else if (has) {
                st.setText(a.getString(R.string.set_models_installed, size(TranslationModels.APPROX_BYTES)));
                act.setText(R.string.pdft_delete);
                act.setOnClickListener(v -> confirmDelete(lang));
            } else {
                boolean failedNow = TranslationModels.failed(lang);
                String detail = failedNow ? TranslationModels.error(lang) : null;
                String line = a.getString(failedNow ? R.string.set_models_failed : R.string.set_models_off,
                        size(TranslationModels.APPROX_BYTES));
                st.setText(detail == null ? line : line + "\n" + detail);
                act.setText(R.string.pdft_download);
                act.setOnClickListener(v -> confirmDownload(lang));
            }
            r.addView(act);
            modelRows.addView(r);
        }
        modelFooter.setText(a.getString(R.string.set_models_footer, size(freeBytes())));
    }

    private long freeBytes() {
        try {
            StatFs fs = new StatFs(a.getFilesDir().getAbsolutePath());
            return fs.getAvailableBytes();
        } catch (RuntimeException e) {
            return 0L;
        }
    }

    private void confirmDownload(final String lang) {
        boolean needEn = !"en".equals(lang) && !TranslationModels.has("en");
        String msg = a.getString(R.string.set_models_confirm, PdfSelectionUi.langName(lang), size(TranslationModels.APPROX_BYTES))
                + (needEn ? "\n\n" + a.getString(R.string.set_models_need_en) : "");
        new ClaudeDialog(a)
                .setTitle(a.getString(R.string.set_models_title))
                .setMessage(msg)
                .setPositiveButton(a.getString(R.string.pdft_download), (d, w) -> {
                    TranslationModels.download(lang);
                    if (!"en".equals(lang) && !TranslationModels.has("en")) TranslationModels.download("en");
                })
                .setNegativeButton(a.getString(R.string.ui_language_cancel), null)
                .show();
    }

    private void confirmDelete(final String lang) {
        new ClaudeDialog(a)
                .setTitle(a.getString(R.string.set_models_title))
                .setMessage(a.getString(R.string.set_models_delete_confirm, PdfSelectionUi.langName(lang)))
                .setPositiveButton(a.getString(R.string.pdft_delete), (d, w) -> TranslationModels.delete(lang))
                .setNegativeButton(a.getString(R.string.ui_language_cancel), null)
                .setDestructive(true)
                .show();
    }
}
