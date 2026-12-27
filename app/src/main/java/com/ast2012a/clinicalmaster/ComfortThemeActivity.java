package com.ast2012a.clinicalmaster;

import android.animation.ArgbEvaluator;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.dynamicanimation.animation.SpringAnimation;

/**
 * Finds a colour scheme that feels comfortable. Soft palettes change on their own, with a live preview;
 * "Comfortable" applies the palette to the whole app, "Not comfortable" moves on to another one.
 */
public class ComfortThemeActivity extends BaseActivity {
    private static final long CYCLE_MS = 5200L;
    private static final int N_COLORS = 8;
    private static final int BG = 0, CARD = 1, PRIMARY = 2, ON_PRIMARY = 3, CONTAINER = 4, STROKE = 5, SURFACE3 = 6, ON_CONTAINER = 7;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final boolean[] rejected = new boolean[ThemePalette.IDS.length];
    private final ArgbEvaluator evaluator = new ArgbEvaluator();
    private int pos = 0;
    private int[] shown;
    private boolean paused = false;
    private SpringAnimation blend;

    private FrameLayout root;
    private ImageButton closeBtn;
    private TextView title, sub, nameView, pauseBtn, demoTitle, demoBody, chip, demoButton, yesBtn, noBtn;
    private LinearLayout hero, card, dots;
    private final View[] dot = new View[ThemePalette.COMFORT.length];
    private int textPrimary, textSecondary;

    private final Runnable cycle = new Runnable() {
        @Override
        public void run() {
            if (paused) return;
            advance();
        }
    };

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        textPrimary = getColor(R.color.text_primary);
        textSecondary = getColor(R.color.text_secondary);
        buildUi();
        shown = ThemePalette.swatch(this, ThemePalette.COMFORT[0]);
        paint(shown);
        updateLabels();
        schedule();
    }

    @Override
    protected void onResume() {
        super.onResume();
        schedule();
    }

    @Override
    protected void onPause() {
        super.onPause();
        handler.removeCallbacks(cycle);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        handler.removeCallbacksAndMessages(null);
        if (blend != null) blend.cancel();
    }

    private void schedule() {
        handler.removeCallbacks(cycle);
        if (!paused) handler.postDelayed(cycle, CYCLE_MS);
    }

    private int dp(float v) {
        return Ui.dp(this, v);
    }

    private GradientDrawable shape(int color, float radiusDp, int stroke) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(radiusDp));
        if (stroke != 0) g.setStroke(dp(1), stroke);
        return g;
    }

    private TextView text(String s, float sp, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextDirection(View.TEXT_DIRECTION_LOCALE);
        if (bold) t.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        return t;
    }

    private void buildUi() {
        root = new FrameLayout(this);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setGravity(Gravity.CENTER_HORIZONTAL);
        col.setPadding(dp(20), dp(64), dp(20), dp(20));
        root.addView(col, new FrameLayout.LayoutParams(-1, -1));

        title = text(getString(R.string.cf_title), 22f, true);
        title.setGravity(Gravity.CENTER);
        col.addView(title, new LinearLayout.LayoutParams(-1, -2));

        sub = text(getString(R.string.cf_sub), 14f, false);
        sub.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams subLp = new LinearLayout.LayoutParams(-1, -2);
        subLp.topMargin = dp(8);
        col.addView(sub, subLp);

        LinearLayout stage = new LinearLayout(this);
        stage.setOrientation(LinearLayout.VERTICAL);
        stage.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams stageLp = new LinearLayout.LayoutParams(-1, 0, 1f);
        col.addView(stage, stageLp);

        hero = new LinearLayout(this);
        hero.setOrientation(LinearLayout.VERTICAL);
        hero.setPadding(dp(18), dp(16), dp(18), dp(16));
        demoTitle = text(getString(R.string.cf_demo_title), 18f, true);
        hero.addView(demoTitle, new LinearLayout.LayoutParams(-1, -2));
        stage.addView(hero, new LinearLayout.LayoutParams(-1, -2));

        card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(18), dp(16), dp(18), dp(16));
        demoBody = text(getString(R.string.cf_demo_body), 15f, false);
        card.addView(demoBody, new LinearLayout.LayoutParams(-1, -2));
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        chip = text(getString(R.string.cf_demo_chip), 13f, true);
        chip.setPadding(dp(14), dp(7), dp(14), dp(7));
        row.addView(chip, new LinearLayout.LayoutParams(-2, -2));
        View spacer = new View(this);
        row.addView(spacer, new LinearLayout.LayoutParams(0, 1, 1f));
        demoButton = text(getString(R.string.cf_demo_button), 14f, true);
        demoButton.setGravity(Gravity.CENTER);
        demoButton.setPadding(dp(18), dp(10), dp(18), dp(10));
        row.addView(demoButton, new LinearLayout.LayoutParams(-2, -2));
        LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(-1, -2);
        rowLp.topMargin = dp(14);
        card.addView(row, rowLp);
        LinearLayout.LayoutParams cardLp = new LinearLayout.LayoutParams(-1, -2);
        cardLp.topMargin = dp(12);
        stage.addView(card, cardLp);

        nameView = text("", 17f, true);
        nameView.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams nameLp = new LinearLayout.LayoutParams(-1, -2);
        nameLp.topMargin = dp(22);
        stage.addView(nameView, nameLp);

        dots = new LinearLayout(this);
        dots.setGravity(Gravity.CENTER);
        for (int i = 0; i < dot.length; i++) {
            dot[i] = new View(this);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(8), dp(8));
            lp.setMargins(dp(4), 0, dp(4), 0);
            dots.addView(dot[i], lp);
        }
        LinearLayout.LayoutParams dotsLp = new LinearLayout.LayoutParams(-1, -2);
        dotsLp.topMargin = dp(12);
        stage.addView(dots, dotsLp);

        LinearLayout buttons = new LinearLayout(this);
        buttons.setOrientation(LinearLayout.HORIZONTAL);
        noBtn = text(getString(R.string.cf_no), 16f, true);
        noBtn.setGravity(Gravity.CENTER);
        noBtn.setMinHeight(dp(54));
        noBtn.setClickable(true);
        noBtn.setOnClickListener(v -> reject());
        LinearLayout.LayoutParams noLp = new LinearLayout.LayoutParams(0, -2, 1f);
        noLp.setMarginEnd(dp(6));
        buttons.addView(noBtn, noLp);
        yesBtn = text(getString(R.string.cf_yes), 16f, true);
        yesBtn.setGravity(Gravity.CENTER);
        yesBtn.setMinHeight(dp(54));
        yesBtn.setClickable(true);
        yesBtn.setOnClickListener(v -> accept());
        LinearLayout.LayoutParams yesLp = new LinearLayout.LayoutParams(0, -2, 1f);
        yesLp.setMarginStart(dp(6));
        buttons.addView(yesBtn, yesLp);
        col.addView(buttons, new LinearLayout.LayoutParams(-1, -2));

        pauseBtn = text(getString(R.string.cf_pause), 14f, false);
        pauseBtn.setGravity(Gravity.CENTER);
        pauseBtn.setPadding(dp(12), dp(12), dp(12), dp(4));
        pauseBtn.setClickable(true);
        pauseBtn.setOnClickListener(v -> togglePause());
        col.addView(pauseBtn, new LinearLayout.LayoutParams(-1, -2));

        closeBtn = new ImageButton(this);
        closeBtn.setImageResource(R.drawable.ic_arrow_back);
        closeBtn.setBackground(null);
        closeBtn.setContentDescription(getString(R.string.ui_language_cancel));
        closeBtn.setOnClickListener(v -> finish());
        FrameLayout.LayoutParams closeLp = new FrameLayout.LayoutParams(dp(48), dp(48), Gravity.TOP | Gravity.START);
        closeLp.topMargin = dp(8);
        closeLp.setMarginStart(dp(8));
        root.addView(closeBtn, closeLp);

        setContentView(root);
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        ViewCompat.setOnApplyWindowInsetsListener(root, (v, insets) -> {
            androidx.core.graphics.Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            col.setPadding(dp(20), dp(64) + bars.top, dp(20), dp(20) + bars.bottom);
            FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) closeBtn.getLayoutParams();
            lp.topMargin = dp(8) + bars.top;
            closeBtn.setLayoutParams(lp);
            return insets;
        });
        ViewCompat.requestApplyInsets(root);
    }

    private void paint(int[] c) {
        shown = c;
        root.setBackgroundColor(c[BG]);
        hero.setBackground(shape(c[PRIMARY], 20, 0));
        demoTitle.setTextColor(c[ON_PRIMARY]);
        card.setBackground(shape(c[CARD], 20, c[STROKE]));
        demoBody.setTextColor(textPrimary);
        chip.setBackground(shape(c[CONTAINER], 20, 0));
        chip.setTextColor(c[ON_CONTAINER]);
        demoButton.setBackground(shape(c[PRIMARY], 22, 0));
        demoButton.setTextColor(c[ON_PRIMARY]);
        yesBtn.setBackground(shape(c[PRIMARY], 27, 0));
        yesBtn.setTextColor(c[ON_PRIMARY]);
        noBtn.setBackground(shape(c[CARD], 27, c[STROKE]));
        noBtn.setTextColor(textPrimary);
        title.setTextColor(textPrimary);
        sub.setTextColor(textSecondary);
        nameView.setTextColor(c[PRIMARY]);
        pauseBtn.setTextColor(textSecondary);
        closeBtn.setColorFilter(textPrimary);
        for (int i = 0; i < dot.length; i++) {
            dot[i].setBackground(shape(i == pos ? c[PRIMARY] : c[STROKE], 4, 0));
        }
        getWindow().setStatusBarColor(c[BG]);
        getWindow().setNavigationBarColor(c[BG]);
        boolean lightBg = Color.luminance(c[BG]) > 0.5f;
        androidx.core.view.WindowInsetsControllerCompat ic = WindowCompat.getInsetsController(getWindow(), root);
        ic.setAppearanceLightStatusBars(lightBg);
        ic.setAppearanceLightNavigationBars(lightBg);
    }

    private void updateLabels() {
        nameView.setText(ThemePalette.nameRes(ThemePalette.COMFORT[pos]));
        for (int i = 0; i < dot.length; i++) {
            View d = dot[i];
            Spring.on(d).scaleX(i == pos ? 1.6f : 1f).scaleY(i == pos ? 1.6f : 1f).spring(0.34f, 0.7f).start();
            d.setBackground(shape(i == pos ? shown[PRIMARY] : shown[STROKE], 4, 0));
        }
        pauseBtn.setText(paused ? R.string.cf_resume : R.string.cf_pause);
    }

    /** Moves to palette {@code index} of the comfort list, blending every colour on one spring. */
    private void show(int index) {
        pos = index;
        final int[] target = ThemePalette.swatch(this, ThemePalette.COMFORT[pos]);
        final int[] start = shown == null ? target : shown.clone();
        if (blend != null) blend.cancel();
        updateLabels();
        if (!Motion.animationsEnabled(this)) {
            paint(target);
            return;
        }
        blend = Spring.value(0f, 1f, 0.85f, 1f, p -> {
            float f = Math.max(0f, Math.min(1f, p));
            int[] cur = new int[N_COLORS];
            for (int i = 0; i < N_COLORS; i++) cur[i] = (Integer) evaluator.evaluate(f, start[i], target[i]);
            paint(cur);
        }, () -> paint(target));
        Spring.on(hero).scaleX(0.98f).scaleY(0.98f).spring(0.2f, 1f).withEndAction(() ->
                Spring.on(hero).scaleX(1f).scaleY(1f).spring(0.5f, 0.6f).start()).start();
    }

    private int nextIndex(int from) {
        int n = ThemePalette.COMFORT.length;
        for (int k = 1; k <= n; k++) {
            int i = (from + k) % n;
            if (!rejected[ThemePalette.COMFORT[i]]) return i;
        }
        return -1;
    }

    private void advance() {
        int next = nextIndex(pos);
        if (next < 0) {
            Toast.makeText(this, R.string.cf_none_left, Toast.LENGTH_LONG).show();
            java.util.Arrays.fill(rejected, false);
            next = (pos + 1) % ThemePalette.COMFORT.length;
        }
        show(next);
        schedule();
    }

    private void reject() {
        rejected[ThemePalette.COMFORT[pos]] = true;
        advance();
    }

    private void accept() {
        ThemePalette.setOption(this, ThemePalette.KEY_ACCENT, 0);
        ThemePalette.set(this, ThemePalette.COMFORT[pos]);
        Toast.makeText(this, R.string.cf_applied, Toast.LENGTH_SHORT).show();
        finish();
    }

    private void togglePause() {
        paused = !paused;
        updateLabels();
        schedule();
    }
}
