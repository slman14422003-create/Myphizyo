package com.ast2012a.clinicalmaster;

import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.GridLayout;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.widget.SwitchCompat;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;

public class ComfortThemeActivity extends BaseActivity {
    private static final int[] FAMILY_NAMES = {R.string.cf_fam_calm, R.string.cf_fam_green, R.string.cf_fam_blue,
            R.string.cf_fam_violet, R.string.cf_fam_pink, R.string.cf_fam_warm};
    private static final int[][] FAMILY_HUES = {{}, {6, 7, 8, 9, 10, 11}, {12, 13, 14, 15, 16},
            {17, 18, 19, 20}, {21, 22, 23, 0}, {1, 2, 3, 4, 5}};
    private static final int BG = 0, CARD = 1, PRIMARY = 2, ON_PRIMARY = 3, STROKE = 5;

    private int family = 0;
    private int preset = ThemePalette.COMFORT[0];
    private int hue = 8, strength = 1, light = 1;

    private LinearLayout root, preview;
    private GridLayout swatches;
    private TextView title, previewTitle, previewButton, apply, strengthLabel, lightLabel, hueLabel;
    private final TextView[] chips = new TextView[FAMILY_NAMES.length];
    private SwitchCompat motion;
    private ImageButton back;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        int saved = ThemePalette.index(this);
        if ("custom".equals(ThemePalette.IDS[saved])) {
            int code = ThemePalette.custom(this);
            hue = code / 9;
            strength = code / 3 % 3;
            light = code % 3;
            preset = -1;
        } else {
            preset = saved;
        }
        if (b != null) {
            preset = b.getInt("preset", preset);
            hue = b.getInt("hue", hue);
            strength = b.getInt("strength", strength);
            light = b.getInt("light", light);
            family = b.getInt("family", family);
        }
        buildUi();
        fillSwatches();
        paint();
    }

    @Override
    protected void onSaveInstanceState(Bundle b) {
        super.onSaveInstanceState(b);
        b.putInt("preset", preset);
        b.putInt("hue", hue);
        b.putInt("strength", strength);
        b.putInt("light", light);
        b.putInt("family", family);
    }

    private int dp(float v) {
        return Ui.dp(this, v);
    }

    private GradientDrawable shape(int color, float radius, int stroke, int strokeDp) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(radius));
        if (strokeDp > 0) g.setStroke(dp(strokeDp), stroke);
        return g;
    }

    private TextView text(int res, float sp, boolean bold) {
        TextView t = new TextView(this);
        t.setText(res);
        t.setTextSize(sp);
        t.setTextColor(getColor(R.color.text_primary));
        t.setTextDirection(View.TEXT_DIRECTION_LOCALE);
        if (bold) t.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        return t;
    }

    private LinearLayout.LayoutParams row(int top) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(top);
        return lp;
    }

    private int[] code(int h) {
        android.content.res.Resources.Theme t = getResources().newTheme();
        t.setTo(getTheme());
        t.applyStyle(CustomStyles.ALL[h * 9 + strength * 3 + light], true);
        int[] attrs = {R.attr.cmBgDeep, R.attr.cmSurface2, R.attr.cmPrimary, R.attr.cmOnPrimary,
                R.attr.cmPrimaryContainer, R.attr.cmStroke};
        int[] out = new int[attrs.length];
        android.util.TypedValue tv = new android.util.TypedValue();
        for (int i = 0; i < attrs.length; i++) {
            out[i] = t.resolveAttribute(attrs[i], tv, true) ? tv.data : Color.GRAY;
        }
        return out;
    }

    private SeekBar slider(LinearLayout col, TextView label, int max, int value,
                           java.util.function.IntConsumer onChange) {
        col.addView(label, row(16));
        SeekBar bar = new SeekBar(this);
        bar.setMax(max);
        bar.setProgress(value);
        bar.setMinimumHeight(dp(48));
        bar.setContentDescription(label.getText());
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar s, int p, boolean fromUser) {
                if (fromUser) onChange.accept(p);
            }

            @Override
            public void onStartTrackingTouch(SeekBar s) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar s) {
            }
        });
        col.addView(bar, row(0));
        return bar;
    }

    private void buildUi() {
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(20), dp(8), dp(20), dp(16));

        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        back = new ImageButton(this);
        back.setImageResource(R.drawable.ic_arrow_back);
        back.setBackground(null);
        back.setContentDescription(getString(R.string.cf_back));
        back.setOnClickListener(v -> finish());
        top.addView(back, new LinearLayout.LayoutParams(dp(48), dp(48)));
        title = text(R.string.cf_title, 20f, true);
        top.addView(title, new LinearLayout.LayoutParams(0, -2, 1f));
        root.addView(top, row(0));

        preview = new LinearLayout(this);
        preview.setGravity(Gravity.CENTER_VERTICAL);
        preview.setPadding(dp(16), dp(14), dp(16), dp(14));
        previewTitle = text(R.string.cf_demo_title, 17f, true);
        preview.addView(previewTitle, new LinearLayout.LayoutParams(0, -2, 1f));
        previewButton = text(R.string.cf_demo_button, 16f, true);
        previewButton.setPadding(dp(24), dp(12), dp(24), dp(12));
        preview.addView(previewButton);
        root.addView(preview, row(10));

        ScrollView scroll = new ScrollView(this);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(col);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1f));

        GridLayout families = new GridLayout(this);
        families.setColumnCount(3);
        for (int i = 0; i < chips.length; i++) {
            final int f = i;
            chips[i] = text(FAMILY_NAMES[i], 15f, false);
            chips[i].setGravity(Gravity.CENTER);
            chips[i].setOnClickListener(v -> {
                family = f;
                fillSwatches();
                paint();
            });
            families.addView(chips[i], cell(dp(48)));
        }
        col.addView(families, row(12));

        swatches = new GridLayout(this);
        swatches.setColumnCount(4);
        col.addView(swatches, row(10));

        hueLabel = text(R.string.cf_free, 16f, false);
        SeekBar hueBar = slider(col, hueLabel, 23, hue, p -> {
            hue = p;
            preset = -1;
            fillSwatches();
            paint();
        });
        int[] rainbow = new int[13];
        for (int i = 0; i < rainbow.length; i++) rainbow[i] = Color.HSVToColor(new float[]{i * 30f % 360f, 0.45f, 0.8f});
        GradientDrawable track = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, rainbow);
        track.setCornerRadius(dp(8));
        hueBar.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        hueBar.setProgressDrawable(new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT));
        int side = dp(16);
        hueBar.setBackground(new android.graphics.drawable.InsetDrawable(track, side, dp(18), side, dp(18)));
        hueBar.setPadding(side, 0, side, 0);
        hueBar.setMinimumHeight(dp(48));

        strengthLabel = text(R.string.cf_strength, 16f, false);
        slider(col, strengthLabel, 2, strength, p -> {
            strength = p;
            preset = -1;
            fillSwatches();
            paint();
        });
        lightLabel = text(R.string.cf_light, 16f, false);
        slider(col, lightLabel, 2, light, p -> {
            light = p;
            preset = -1;
            fillSwatches();
            paint();
        });

        motion = new SwitchCompat(this);
        motion.setText(R.string.cf_motion);
        motion.setTextSize(16f);
        motion.setTextColor(getColor(R.color.text_primary));
        motion.setMinHeight(dp(52));
        motion.setChecked(Motion.isReduceMotion(this));
        motion.setOnCheckedChangeListener((v, on) -> getSharedPreferences(Motion.PREFS, MODE_PRIVATE)
                .edit().putBoolean(Motion.KEY_REDUCE_MOTION, on).apply());
        col.addView(motion, row(12));

        apply = text(R.string.cf_yes, 17f, true);
        apply.setGravity(Gravity.CENTER);
        apply.setMinHeight(dp(56));
        apply.setOnClickListener(v -> accept());
        root.addView(apply, row(10));

        setContentView(root);
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        ViewCompat.setOnApplyWindowInsetsListener(root, (v, insets) -> {
            androidx.core.graphics.Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            root.setPadding(dp(20), dp(8) + bars.top, dp(20), dp(16) + bars.bottom);
            return insets;
        });
        ViewCompat.requestApplyInsets(root);
    }

    private GridLayout.LayoutParams cell(int height) {
        GridLayout.LayoutParams lp = new GridLayout.LayoutParams(
                GridLayout.spec(GridLayout.UNDEFINED), GridLayout.spec(GridLayout.UNDEFINED, 1f));
        lp.width = 0;
        lp.height = height;
        lp.setMargins(dp(4), dp(4), dp(4), dp(4));
        return lp;
    }

    private void swatch(int color, boolean selected, String label, Runnable onPick) {
        View v = new View(this);
        v.setBackground(shape(color, 18, getColor(R.color.text_primary), selected ? 3 : 0));
        v.setContentDescription(label);
        v.setSelected(selected);
        v.setOnClickListener(x -> {
            onPick.run();
            fillSwatches();
            paint();
        });
        swatches.addView(v, cell(dp(56)));
    }

    private void fillSwatches() {
        swatches.removeAllViews();
        if (family == 0) {
            for (int p : ThemePalette.COMFORT) {
                swatch(ThemePalette.previewColor(this, p), preset == p,
                        getString(ThemePalette.nameRes(p)), () -> preset = p);
            }
            return;
        }
        int n = 1;
        for (int h : FAMILY_HUES[family]) {
            swatch(code(h)[PRIMARY], preset < 0 && hue == h,
                    getString(FAMILY_NAMES[family]) + " " + n++, () -> {
                        hue = h;
                        preset = -1;
                    });
        }
    }

    private void paint() {
        int[] c = preset < 0 ? code(hue) : ThemePalette.swatch(this, preset);
        root.setBackgroundColor(c[BG]);
        preview.setBackground(shape(c[CARD], 22, c[STROKE], 1));
        previewButton.setBackground(shape(c[PRIMARY], 16, 0, 0));
        previewButton.setTextColor(c[ON_PRIMARY]);
        apply.setBackground(shape(c[PRIMARY], 18, 0, 0));
        apply.setTextColor(c[ON_PRIMARY]);
        for (int i = 0; i < chips.length; i++) {
            chips[i].setBackground(shape(i == family ? c[PRIMARY] : c[CARD], 22, 0, 0));
            chips[i].setTextColor(i == family ? c[ON_PRIMARY] : getColor(R.color.text_primary));
            chips[i].setSelected(i == family);
        }
        back.setColorFilter(getColor(R.color.text_primary));
        getWindow().setStatusBarColor(c[BG]);
        getWindow().setNavigationBarColor(c[BG]);
        boolean lightBg = Color.luminance(c[BG]) > 0.5f;
        androidx.core.view.WindowInsetsControllerCompat ic = WindowCompat.getInsetsController(getWindow(), root);
        ic.setAppearanceLightStatusBars(lightBg);
        ic.setAppearanceLightNavigationBars(lightBg);
    }

    private void accept() {
        ThemePalette.setOption(this, ThemePalette.KEY_ACCENT, 0);
        ThemePalette.setOption(this, ThemePalette.KEY_TONE, 0);
        if (preset < 0) {
            ThemePalette.setOption(this, ThemePalette.KEY_CUSTOM, hue * 9 + strength * 3 + light);
            ThemePalette.setById(this, "custom");
        } else {
            ThemePalette.set(this, preset);
        }
        Toast.makeText(this, R.string.cf_applied, Toast.LENGTH_SHORT).show();
        finish();
    }
}
