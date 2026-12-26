package com.ast2012a.clinicalmaster;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.materialswitch.MaterialSwitch;

/** Quick settings sheet opened from the gear on a Library capsule. Only real, existing settings. */
final class LibrarySheet {
    private LibrarySheet() {}

    static void show(Activity a, String key, int titleRes) {
        LinearLayout box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackgroundResource(R.drawable.bg_dialog_card);
        int p = Ui.dp(a, 18);
        box.setPadding(p, p, p, p);
        TextView h = text(a, a.getString(R.string.lib_set_title, a.getString(titleRes)), 18f, true);
        h.setPadding(0, 0, 0, Ui.dp(a, 6));
        box.addView(h, new LinearLayout.LayoutParams(-1, -2));
        final BottomSheetDialog[] ref = new BottomSheetDialog[1];

        if ("search".equals(key)) {
            box.addView(action(a, a.getString(R.string.usearch_synonyms), () -> {
                ref[0].dismiss();
                SynonymsUi.show(a, () -> { });
            }));
            box.addView(action(a, a.getString(R.string.usearch_reindex), () -> {
                SearchIndex.rebuildAll(a.getApplicationContext());
                Toast.makeText(a, R.string.usearch_index_starting, Toast.LENGTH_SHORT).show();
                ref[0].dismiss();
            }));
        } else if ("notes".equals(key)) {
            box.addView(action(a, a.getString(R.string.ui_notifications), () -> {
                ref[0].dismiss();
                a.startActivity(new Intent(a, NotificationSettingsActivity.class));
                Motion.forward(a);
            }));
        } else if ("pdf".equals(key)) {
            final SharedPreferences prefs = a.getSharedPreferences("pdf_reader", Context.MODE_PRIVATE);
            TextView lab = text(a, a.getString(R.string.lib_pdf_mode), 13f, true);
            lab.setPadding(0, Ui.dp(a, 14), 0, Ui.dp(a, 8));
            box.addView(lab);
            box.addView(modeChips(a, prefs));
            box.addView(toggle(a, a.getString(R.string.lib_pdf_paged), prefs, "paged"));
            box.addView(toggle(a, a.getString(R.string.lib_pdf_spread), prefs, "spread"));
            TextView note = text(a, a.getString(R.string.lib_pdf_note), 12f, false);
            note.setAlpha(0.65f);
            note.setPadding(0, Ui.dp(a, 12), 0, 0);
            box.addView(note);
        }
        ref[0] = PdfPanels.sheet(a, box);
    }

    private static TextView text(Context c, CharSequence s, float sp, boolean bold) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(sp);
        t.setTypeface(null, bold ? Typeface.BOLD : Typeface.NORMAL);
        t.setTextColor(Ui.attr(c, android.R.attr.textColorPrimary));
        return t;
    }

    private static View action(Context c, String label, Runnable run) {
        LinearLayout row = new LinearLayout(c);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setBackgroundResource(R.drawable.bg_card_elevated);
        int pad = Ui.dp(c, 14);
        row.setPadding(pad, pad, pad, pad);
        row.addView(text(c, label, 14f, true), new LinearLayout.LayoutParams(0, -2, 1f));
        ImageView ch = new ImageView(c);
        ch.setImageResource(R.drawable.ic_chevron_end);
        ch.setImageTintList(ColorStateList.valueOf(Ui.attr(c, R.attr.cmPrimary)));
        row.addView(ch, new LinearLayout.LayoutParams(Ui.dp(c, 18), Ui.dp(c, 18)));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = Ui.dp(c, 10);
        row.setLayoutParams(lp);
        row.setClickable(true);
        row.setOnClickListener(v -> run.run());
        Ui.applyPressFeedback(row);
        return row;
    }

    private static View toggle(Context c, String label, SharedPreferences prefs, String key) {
        LinearLayout row = new LinearLayout(c);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = Ui.dp(c, 10);
        row.setLayoutParams(lp);
        row.addView(text(c, label, 14f, true), new LinearLayout.LayoutParams(0, -2, 1f));
        MaterialSwitch sw = new MaterialSwitch(c);
        sw.setChecked(prefs.getBoolean(key, false));
        sw.setOnCheckedChangeListener((b, on) -> prefs.edit().putBoolean(key, on).apply());
        row.addView(sw);
        return row;
    }

    /** page_mode: -1 = auto (follow system), 0 = normal, 1 = night, 2 = warm. */
    private static View modeChips(Context c, SharedPreferences prefs) {
        final int[] values = {-1, 0, 1, 2};
        final int[] labels = {R.string.lib_mode_auto, R.string.pdfv_mode_normal,
                R.string.pdfv_mode_night, R.string.pdfv_mode_warm};
        final TextView[] chips = new TextView[4];
        LinearLayout row = new LinearLayout(c);
        row.setOrientation(LinearLayout.HORIZONTAL);
        final int primary = Ui.attr(c, R.attr.cmPrimary);
        final int normal = Ui.attr(c, android.R.attr.textColorPrimary);
        for (int i = 0; i < 4; i++) {
            final int idx = i;
            TextView t = text(c, c.getString(labels[i]), 13f, false);
            t.setGravity(Gravity.CENTER);
            t.setPadding(Ui.dp(c, 4), Ui.dp(c, 10), Ui.dp(c, 4), Ui.dp(c, 10));
            t.setBackgroundResource(R.drawable.bg_pill_outline);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1f);
            lp.setMarginEnd(Ui.dp(c, 6));
            chips[i] = t;
            t.setOnClickListener(v -> {
                prefs.edit().putInt("page_mode", values[idx]).apply();
                paint(chips, idx, primary, normal);
            });
            Ui.applyPressFeedback(t);
            row.addView(t, lp);
        }
        int cur = prefs.getInt("page_mode", -1);
        int sel = 0;
        for (int i = 0; i < 4; i++) if (values[i] == cur) sel = i;
        paint(chips, sel, primary, normal);
        return row;
    }

    private static void paint(TextView[] chips, int sel, int on, int off) {
        for (int i = 0; i < chips.length; i++) {
            chips[i].setTextColor(i == sel ? on : off);
            chips[i].setTypeface(null, i == sel ? Typeface.BOLD : Typeface.NORMAL);
            chips[i].setSelected(i == sel);
        }
    }
}
