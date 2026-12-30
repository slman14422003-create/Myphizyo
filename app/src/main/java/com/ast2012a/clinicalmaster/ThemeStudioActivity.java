package com.ast2012a.clinicalmaster;

import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;

public class ThemeStudioActivity extends BaseActivity {
    private static final String STATE_SCROLL = "studio_scroll";
    private ScrollView scroll;
    private LinearLayout column;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Ui.attr(this, R.attr.cmBgDeep));
        root.addView(header(), new LinearLayout.LayoutParams(-1, dp(72)));

        scroll = new ScrollView(this);
        column = new LinearLayout(this);
        column.setOrientation(LinearLayout.VERTICAL);
        column.setPadding(dp(16), 0, dp(16), dp(24));
        scroll.addView(column);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1f));

        buildPalettes();
        buildAccents();
        chips(R.string.ts_mode, modeLabels(), currentMode(), i -> {
            String[] modes = {ThemeManager.MODE_SYSTEM, ThemeManager.MODE_LIGHT, ThemeManager.MODE_DARK};
            ThemeManager.setMode(this, modes[i]);
        });
        option(R.string.ts_tone, ThemePalette.KEY_TONE, ThemePalette.TONES.length,
                R.string.ts_default, R.string.ts_tone_pure, R.string.ts_tone_gray, R.string.ts_tone_tint);
        option(R.string.ts_edge, ThemePalette.KEY_EDGE, ThemePalette.EDGES.length,
                R.string.ts_default, R.string.ts_edge_strong, R.string.ts_edge_none);
        option(R.string.ts_font, ThemePalette.KEY_FONT, ThemePalette.FONTS.length,
                R.string.ts_font_normal, R.string.ts_font_small, R.string.ts_font_large, R.string.ts_font_xlarge);

        TextView reset = chip(getString(R.string.ts_reset), false);
        reset.setOnClickListener(v -> {
            ThemePalette.reset(this);
            recreate();
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(20);
        column.addView(reset, lp);

        setContentView(root);
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        ViewCompat.setOnApplyWindowInsetsListener(root, (v, insets) -> {
            androidx.core.graphics.Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            return insets;
        });
        if (state != null) {
            final int y = state.getInt(STATE_SCROLL, 0);
            scroll.post(() -> scroll.scrollTo(0, y));
        }
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        if (scroll != null) out.putInt(STATE_SCROLL, scroll.getScrollY());
    }

    private int dp(float v) {
        return Ui.dp(this, v);
    }

    private View header() {
        FrameLayout bar = new FrameLayout(this);
        TextView title = text(getString(R.string.ts_title), 20, true);
        title.setGravity(Gravity.CENTER);
        bar.addView(title, new FrameLayout.LayoutParams(-1, -1));
        ImageView back = new ImageView(this);
        back.setImageResource(R.drawable.ic_arrow_back);
        back.setColorFilter(getColor(R.color.text_primary));
        back.setBackgroundResource(R.drawable.bg_icon_button);
        back.setPadding(dp(12), dp(12), dp(12), dp(12));
        back.setContentDescription(getString(R.string.ui_cancel));
        back.setOnClickListener(v -> finish());
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(dp(48), dp(48),
                Gravity.START | Gravity.CENTER_VERTICAL);
        lp.setMarginStart(dp(12));
        bar.addView(back, lp);
        return bar;
    }

    private TextView text(CharSequence s, float sp, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(getColor(R.color.text_primary));
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }

    private LinearLayout section(int title) {
        TextView t = text(getString(title), 15, true);
        t.setTextColor(Ui.attr(this, R.attr.cmPrimary));
        LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(-1, -2);
        tl.topMargin = dp(18);
        tl.bottomMargin = dp(8);
        column.addView(t, tl);
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackgroundResource(R.drawable.bg_dialog_card);
        card.setPadding(dp(10), dp(10), dp(10), dp(10));
        column.addView(card, new LinearLayout.LayoutParams(-1, -2));
        return card;
    }

    private LinearLayout row(LinearLayout card) {
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.HORIZONTAL);
        card.addView(r, new LinearLayout.LayoutParams(-1, -2));
        return r;
    }

    private View dot(int color, boolean selected) {
        FrameLayout f = new FrameLayout(this);
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.OVAL);
        g.setColor(color);
        if (selected) g.setStroke(dp(3), getColor(R.color.text_primary));
        View v = new View(this);
        v.setBackground(g);
        f.addView(v, new FrameLayout.LayoutParams(dp(40), dp(40), Gravity.CENTER));
        return f;
    }

    private void buildPalettes() {
        LinearLayout card = section(R.string.ts_palette);
        int selected = ThemePalette.index(this);
        LinearLayout r = null;
        int n = 0;
        for (int i = 0; i < ThemePalette.IDS.length; i++) {
            if (!ThemePalette.available(i)) continue;
            if (n % 4 == 0) r = row(card);
            final int index = i;
            LinearLayout cell = new LinearLayout(this);
            cell.setOrientation(LinearLayout.VERTICAL);
            cell.setGravity(Gravity.CENTER_HORIZONTAL);
            cell.setPadding(0, dp(8), 0, dp(8));
            cell.addView(dot(ThemePalette.previewColor(this, i), i == selected),
                    new LinearLayout.LayoutParams(-1, dp(44)));
            TextView name = text(getString(ThemePalette.nameRes(i)), 11, i == selected);
            name.setGravity(Gravity.CENTER);
            name.setMaxLines(1);
            cell.addView(name, new LinearLayout.LayoutParams(-1, -2));
            cell.setContentDescription(getString(ThemePalette.nameRes(i)));
            cell.setOnClickListener(v -> {
                ThemePalette.setOption(this, ThemePalette.KEY_ACCENT, 0);
                ThemePalette.set(this, index);
                recreate();
            });
            r.addView(cell, new LinearLayout.LayoutParams(0, -2, 1f));
            n++;
        }
        for (; n % 4 != 0; n++) r.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1f));
    }

    private void buildAccents() {
        LinearLayout card = section(R.string.ts_accent);
        int selected = ThemePalette.option(this, ThemePalette.KEY_ACCENT, ThemePalette.ACCENTS.length);
        LinearLayout r = null;
        int n = 0;
        for (int i = 1; i < ThemePalette.ACCENTS.length; i++, n++) {
            if (n % 6 == 0) r = row(card);
            final int index = i;
            View d = dot(ThemePalette.accentColor(this, i), i == selected);
            d.setOnClickListener(v -> {
                ThemePalette.setOption(this, ThemePalette.KEY_ACCENT, index == selected ? 0 : index);
                recreate();
            });
            r.addView(d, new LinearLayout.LayoutParams(0, dp(52), 1f));
        }
    }

    private interface Pick {
        void pick(int index);
    }

    private TextView chip(String label, boolean on) {
        TextView t = text(label, 13, on);
        t.setGravity(Gravity.CENTER);
        t.setMinHeight(dp(44));
        t.setPadding(dp(4), dp(8), dp(4), dp(8));
        t.setBackgroundResource(on ? R.drawable.bg_pill_accent : R.drawable.bg_pill_outline);
        if (on) t.setTextColor(ColorStateList.valueOf(Ui.attr(this, R.attr.cmOnPrimary)));
        return t;
    }

    private void chips(int title, int[] labels, int selected, Pick pick) {
        LinearLayout r = row(section(title));
        for (int i = 0; i < labels.length; i++) {
            final int index = i;
            TextView t = chip(getString(labels[i]), i == selected);
            t.setOnClickListener(v -> {
                if (index == selected) return;
                pick.pick(index);
                recreate();
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1f);
            lp.setMargins(dp(3), 0, dp(3), 0);
            r.addView(t, lp);
        }
    }

    private void option(int title, String key, int count, int... labels) {
        chips(title, labels, ThemePalette.option(this, key, count),
                i -> ThemePalette.setOption(this, key, i));
    }

    private int[] modeLabels() {
        return new int[]{R.string.ui_follow_device, R.string.ts_mode_light, R.string.ts_mode_dark};
    }

    private int currentMode() {
        String m = ThemeManager.getCurrentMode(this);
        return ThemeManager.MODE_LIGHT.equals(m) ? 1 : ThemeManager.MODE_DARK.equals(m) ? 2 : 0;
    }
}
