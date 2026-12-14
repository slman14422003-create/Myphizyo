package com.ast2012a.clinicalmaster;

import android.animation.ArgbEvaluator;
import android.animation.ValueAnimator;
import android.content.Intent;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.ColorUtils;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsControllerCompat;

/**
 * Splash with three timelines: the full intro (first launch), a quick one (returning users) and a
 * still one (reduce motion / system animations off). The background starts on the exact colour the
 * system splash shows and drifts into the theme tint, so there is no colour jump at the handoff.
 * Everything animated here is transform, alpha or a single background colour.
 */
public class SplashActivity extends AppCompatActivity {
    private static final long FULL_REVEAL_MS = 1700;
    private static final long FULL_NAVIGATE_MS = 2500;
    private static final long QUICK_REVEAL_MS = 900;
    private static final long QUICK_NAVIGATE_MS = 1250;
    private static final long STILL_NAVIGATE_MS = 700;
    private static final long BG_SHIFT_MS = 600;
    private static final long EXIT_MS = 260;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private Runnable navigateRunnable;
    private SplashMarkView mark;
    private View root;
    private View center;
    private View footer;
    private ValueAnimator bgAnim;
    private int startBg;
    private int currentBg;
    private boolean leaving;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_splash);

        mark = findViewById(R.id.splash_mark);
        root = findViewById(R.id.splash_root);
        center = findViewById(R.id.splash_center);
        footer = findViewById(R.id.splash_footer);
        final View title = findViewById(R.id.splash_title);
        final View rights = findViewById(R.id.splash_rights);
        final View author = findViewById(R.id.splash_author);
        final View rule = findViewById(R.id.splash_rule);

        int primary = ThemePalette.previewColor(this, ThemePalette.index(this));
        mark.setAccent(primary);
        startBg = getColor(R.color.bg_deep_1);
        final int splashBg = ColorUtils.blendARGB(startBg, primary, 0.10f);

        boolean lightBars = ColorUtils.calculateLuminance(splashBg) > 0.5;
        WindowInsetsControllerCompat bars = WindowCompat.getInsetsController(getWindow(), root);
        bars.setAppearanceLightStatusBars(lightBars);
        bars.setAppearanceLightNavigationBars(lightBars);

        if (title instanceof TextView) {
            TextView tv = (TextView) title;
            tv.setTextColor(ColorUtils.blendARGB(getColor(R.color.text_primary), primary, 0.25f));
            tv.setLetterSpacing(0.02f);
        }
        GradientDrawable ruleBg = new GradientDrawable();
        ruleBg.setCornerRadius(Ui.dp(this, 1));
        ruleBg.setColor(ColorUtils.setAlphaComponent(primary, 170));
        rule.setBackground(ruleBg);
        if (author instanceof TextView) {
            ((TextView) author).setTextColor(ColorUtils.blendARGB(
                    getColor(R.color.text_secondary), primary, 0.45f));
        }

        boolean still = Motion.transitionMode(this) != Motion.MODE_FULL;
        boolean returning = OnboardingActivity.isDone(this) && Ownership.isAccepted(this);
        long navigateAt;

        if (still) {
            applyBackground(splashBg, true);
            mark.showStatic();
            title.setAlpha(1f);
            rule.setAlpha(1f);
            author.setAlpha(1f);
            rights.setAlpha(0.9f);
            navigateAt = STILL_NAVIGATE_MS;
        } else {
            applyBackground(startBg, true);
            shiftBackground(splashBg);
            float dy = getResources().getDisplayMetrics().density * 18f;
            if (returning) {
                mark.play(QUICK_REVEAL_MS);
                rule.setScaleX(0f);
                View[] group = {title, author, rights};
                float[] alpha = {1f, 1f, 0.9f};
                for (int i = 0; i < group.length; i++) {
                    group[i].setTranslationY(dy * 0.5f);
                    group[i].animate().alpha(alpha[i]).translationY(0f).setStartDelay(560)
                            .setDuration(380).setInterpolator(new DecelerateInterpolator(1.8f)).start();
                }
                rule.animate().alpha(1f).scaleX(1f).setStartDelay(560).setDuration(380)
                        .setInterpolator(new DecelerateInterpolator()).start();
                navigateAt = QUICK_NAVIGATE_MS;
            } else {
                mark.play(FULL_REVEAL_MS);
                title.setTranslationY(dy);
                title.setScaleX(0.94f);
                title.animate().alpha(1f).translationY(0f).scaleX(1f).setStartDelay(1000)
                        .setDuration(650).setInterpolator(new DecelerateInterpolator(1.8f)).start();
                rule.setScaleX(0f);
                rule.animate().alpha(1f).scaleX(1f).setStartDelay(1300).setDuration(500)
                        .setInterpolator(new DecelerateInterpolator()).start();
                author.setTranslationY(dy * 0.5f);
                author.animate().alpha(1f).translationY(0f).setStartDelay(1450).setDuration(550)
                        .setInterpolator(new DecelerateInterpolator()).start();
                rights.setTranslationY(dy * 0.4f);
                rights.animate().alpha(0.9f).translationY(0f).setStartDelay(1600).setDuration(550)
                        .setInterpolator(new DecelerateInterpolator()).start();
                navigateAt = FULL_NAVIGATE_MS;
            }
        }

        navigateRunnable = this::goToMain;
        handler.postDelayed(navigateRunnable, navigateAt);
        root.setOnClickListener(v -> {
            handler.removeCallbacks(navigateRunnable);
            goToMain();
        });
    }

    /** One background colour for the content root and both system bars (the window sits behind it). */
    private void applyBackground(int color, boolean window) {
        currentBg = color;
        root.setBackgroundColor(color);
        getWindow().setStatusBarColor(color);
        getWindow().setNavigationBarColor(color);
        if (window) getWindow().setBackgroundDrawable(new ColorDrawable(color));
    }

    private void shiftBackground(int to) {
        bgAnim = ValueAnimator.ofObject(new ArgbEvaluator(), currentBg, to);
        bgAnim.setDuration(BG_SHIFT_MS);
        bgAnim.setInterpolator(MotionTokens.CALM);
        bgAnim.addUpdateListener(a -> applyBackground((Integer) a.getAnimatedValue(), false));
        bgAnim.start();
    }

    private void goToMain() {
        if (isFinishing() || leaving) return;
        leaving = true;
        if (bgAnim != null) bgAnim.cancel();
        if (Motion.transitionMode(this) != Motion.MODE_FULL) {
            openNext();
            return;
        }
        // calm exit: the splash colour settles into the app background while the content rises and fades
        bgAnim = ValueAnimator.ofObject(new ArgbEvaluator(), currentBg, startBg);
        bgAnim.setDuration(EXIT_MS);
        bgAnim.setInterpolator(MotionTokens.CALM);
        bgAnim.addUpdateListener(a -> applyBackground((Integer) a.getAnimatedValue(), false));
        bgAnim.start();

        float rise = -getResources().getDisplayMetrics().density * 12f;
        footer.animate().alpha(0f).translationY(rise).setDuration(EXIT_MS)
                .setInterpolator(MotionTokens.SMOOTH).withLayer().start();
        center.animate().alpha(0f).translationY(rise).setDuration(EXIT_MS)
                .setInterpolator(MotionTokens.SMOOTH).withLayer()
                .withEndAction(this::openNext).start();
    }

    private void openNext() {
        if (isFinishing()) return;
        startActivity(nextScreen());
        Motion.fade(this);
        finish();
    }

    private Intent nextScreen() {
        if (!OnboardingActivity.isDone(this)) return new Intent(this, OnboardingActivity.class);
        if (!Ownership.isAccepted(this)) {
            return new Intent(this, OnboardingActivity.class)
                    .putExtra(OnboardingActivity.EXTRA_TERMS_ONLY, true);
        }
        return new Intent(this, MainActivity.class);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (navigateRunnable != null) handler.removeCallbacks(navigateRunnable);
        if (bgAnim != null) bgAnim.cancel();
        if (center != null) center.animate().cancel();
        if (footer != null) footer.animate().cancel();
        if (mark != null) mark.stop();
    }
}
