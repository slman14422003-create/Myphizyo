package com.ast2012a.clinicalmaster;

import android.animation.ObjectAnimator;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.animation.DecelerateInterpolator;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.ColorUtils;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsControllerCompat;

public class SplashActivity extends AppCompatActivity {
    private static final long REVEAL_MS = 1700;
    private static final long AUTO_NAVIGATE_DELAY_MS = 2400;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private Runnable navigateRunnable;
    private SplashMarkView mark;
    private boolean leaving;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_splash);

        mark = findViewById(R.id.splash_mark);
        View title = findViewById(R.id.splash_title);
        View rights = findViewById(R.id.splash_rights);
        View author = findViewById(R.id.splash_author);
        View rule = findViewById(R.id.splash_rule);
        final View root = findViewById(R.id.splash_root);

        int primary = ThemePalette.previewColor(this, ThemePalette.index(this));
        mark.setAccent(primary);
        int splashBg = androidx.core.graphics.ColorUtils.blendARGB(
                getColor(R.color.bg_deep_1), primary, 0.10f);
        root.setBackgroundColor(splashBg);
        getWindow().setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(splashBg));
        getWindow().setStatusBarColor(splashBg);
        getWindow().setNavigationBarColor(splashBg);
        boolean lightBars = ColorUtils.calculateLuminance(splashBg) > 0.5;
        WindowInsetsControllerCompat bars = WindowCompat.getInsetsController(getWindow(), root);
        bars.setAppearanceLightStatusBars(lightBars);
        bars.setAppearanceLightNavigationBars(lightBars);
        if (title instanceof android.widget.TextView) {
            ((android.widget.TextView) title).setTextColor(androidx.core.graphics.ColorUtils.blendARGB(
                    getColor(R.color.text_primary), primary, 0.25f));
        }
        android.graphics.drawable.GradientDrawable ruleBg = new android.graphics.drawable.GradientDrawable();
        ruleBg.setCornerRadius(Ui.dp(this, 1));
        ruleBg.setColor(androidx.core.graphics.ColorUtils.setAlphaComponent(primary, 170));
        rule.setBackground(ruleBg);
        if (author instanceof android.widget.TextView) {
            ((android.widget.TextView) author).setTextColor(androidx.core.graphics.ColorUtils.blendARGB(
                    getColor(R.color.text_secondary), primary, 0.45f));
        }
        mark.play(REVEAL_MS);
        float dy = getResources().getDisplayMetrics().density * 18f;
        title.setTranslationY(dy);
        title.animate().alpha(1f).translationY(0f).setStartDelay(1000).setDuration(650)
                .setInterpolator(new DecelerateInterpolator(1.8f)).start();
        if (title instanceof android.widget.TextView) {
            ObjectAnimator sp = ObjectAnimator.ofFloat(title, "letterSpacing", 0.32f, 0.02f);
            sp.setStartDelay(1000);
            sp.setDuration(900);
            sp.setInterpolator(new DecelerateInterpolator(1.6f));
            sp.start();
        }

        rule.setScaleX(0f);
        rule.animate().alpha(1f).scaleX(1f).setStartDelay(1300).setDuration(500)
                .setInterpolator(new DecelerateInterpolator()).start();
        author.setTranslationY(dy * 0.5f);
        author.animate().alpha(1f).translationY(0f).setStartDelay(1450).setDuration(550)
                .setInterpolator(new DecelerateInterpolator()).start();
        rights.setTranslationY(dy * 0.4f);
        rights.animate().alpha(0.9f).translationY(0f).setStartDelay(1600).setDuration(550)
                .setInterpolator(new DecelerateInterpolator()).start();

        navigateRunnable = this::goToMain;
        handler.postDelayed(navigateRunnable, AUTO_NAVIGATE_DELAY_MS);
        root.setOnClickListener(v -> {
            handler.removeCallbacks(navigateRunnable);
            goToMain();
        });
    }

    private void goToMain() {
        if (isFinishing() || leaving) return;
        leaving = true;
        final View root = findViewById(R.id.splash_root);
        root.animate().alpha(0f).scaleX(1.05f).scaleY(1.05f).setDuration(240)
                .setInterpolator(new DecelerateInterpolator())
                .withEndAction(() -> {
                    if (isFinishing()) return;
                    startActivity(nextScreen());
                    Motion.fade(this);
                    finish();
                }).start();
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
        if (mark != null) mark.stop();
    }
}
