package com.ast2012a.clinicalmaster;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

final class OcrDialogs {
    interface RerunCallback {
        void run(OcrEngine.Options options);
    }

    interface RegionActions {
        void onSearch(String text);

        void onTranslate(String text);
    }

    private static final int[] ROTATIONS = {OcrSettings.ROTATION_AUTO, 0, 90, 180, 270};

    private OcrDialogs() {
    }

    private static int dp(Context c, float v) {
        return Math.round(v * c.getResources().getDisplayMetrics().density);
    }

    private static TextView label(Context c, int res) {
        TextView t = new TextView(c);
        t.setText(res);
        t.setTextColor(c.getResources().getColor(R.color.text_primary));
        t.setTextSize(13f);
        t.setPadding(0, dp(c, 12), 0, dp(c, 2));
        return t;
    }

    private static Spinner spinner(Context c, String[] items, int selected) {
        Spinner s = new Spinner(c);
        ArrayAdapter<String> a = new ArrayAdapter<>(c, android.R.layout.simple_spinner_dropdown_item, items);
        s.setAdapter(a);
        s.setSelection(Math.max(0, Math.min(items.length - 1, selected)));
        return s;
    }

    static void showRerun(Activity a, String hash, int page, RerunCallback cb) {
        String[] langs = new String[OcrSettings.LANG_CODES.length];
        for (int i = 0; i < langs.length; i++) langs[i] = a.getString(OcrSettings.langLabel(OcrSettings.LANG_CODES[i]));
        String[] layouts = new String[5];
        for (int i = 0; i < 5; i++) layouts[i] = a.getString(OcrSettings.layoutLabel(i));
        String[] rots = {a.getString(R.string.ocr_rot_auto), "0\u00b0", "90\u00b0", "180\u00b0", "270\u00b0"};
        String[] enh = new String[4];
        for (int i = 0; i < 4; i++) enh[i] = a.getString(OcrSettings.enhanceLabel(i));
        Spinner sl = spinner(a, langs, OcrSettings.langIndex(OcrSettings.docLang(a, hash)));
        Spinner sy = spinner(a, layouts, OcrSettings.docLayout(a, hash));
        Spinner sr = spinner(a, rots, 0);
        Spinner se = spinner(a, enh, OcrSettings.enhance(a));
        LinearLayout col = new LinearLayout(a);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(a, 24), dp(a, 4), dp(a, 24), dp(a, 8));
        col.addView(label(a, R.string.ocr_rerun_lang));
        col.addView(sl, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        col.addView(label(a, R.string.ocr_rerun_layout));
        col.addView(sy, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        col.addView(label(a, R.string.ocr_rerun_rotation));
        col.addView(sr, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        col.addView(label(a, R.string.ocr_rerun_enhance));
        col.addView(se, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        ScrollView sv = new ScrollView(a);
        sv.addView(col);
        new ClaudeDialog(a)
                .setTitle(a.getString(R.string.ocr_rerun_title, page + 1))
                .setView(sv)
                .setPositiveButton(a.getString(R.string.ocr_run), (d, w) -> {
                    OcrEngine.Options o = OcrEngine.Options.forDoc(a, hash);
                    o.lang = OcrSettings.LANG_CODES[sl.getSelectedItemPosition()];
                    o.layout = sy.getSelectedItemPosition();
                    o.rotation = ROTATIONS[sr.getSelectedItemPosition()];
                    o.enhance = se.getSelectedItemPosition();
                    OcrSettings.setDocLang(a, hash, o.lang);
                    OcrSettings.setDocLayout(a, hash, o.layout);
                    cb.run(o);
                })
                .setNegativeButton(a.getString(R.string.ocr_close), null)
                .show();
    }

    static void showRegion(Activity a, String text, RegionActions actions) {
        if (text == null || text.trim().isEmpty()) {
            Toast.makeText(a, R.string.ocr_region_empty, Toast.LENGTH_SHORT).show();
            return;
        }
        final String clean = text.trim();
        TextView tv = new TextView(a);
        tv.setText(clean);
        tv.setTextIsSelectable(true);
        tv.setTextColor(a.getResources().getColor(R.color.text_primary));
        tv.setTextSize(15f);
        tv.setTextDirection(View.TEXT_DIRECTION_FIRST_STRONG);
        tv.setPadding(dp(a, 24), dp(a, 8), dp(a, 24), dp(a, 8));
        ScrollView sv = new ScrollView(a);
        sv.addView(tv);
        new ClaudeDialog(a)
                .setTitle(a.getString(R.string.ocr_region_title))
                .setView(sv)
                .setPositiveButton(a.getString(R.string.ocr_copy), (d, w) -> {
                    ClipboardManager cm = (ClipboardManager) a.getSystemService(Context.CLIPBOARD_SERVICE);
                    if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("ocr", clean));
                    Toast.makeText(a, R.string.ocr_copied, Toast.LENGTH_SHORT).show();
                })
                .setNeutralButton(a.getString(R.string.ocr_translate), (d, w) -> actions.onTranslate(clean))
                .setNegativeButton(a.getString(R.string.ocr_search), (d, w) -> actions.onSearch(clean))
                .show();
    }
}
