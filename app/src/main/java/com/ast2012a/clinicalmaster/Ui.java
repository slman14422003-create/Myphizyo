package com.ast2012a.clinicalmaster;

import android.content.Context;
import android.os.SystemClock;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.animation.Interpolator;
import android.view.animation.PathInterpolator;

public final class Ui {
    private Ui() {}

    public static int attr(Context context, int attrRes) {
        android.util.TypedValue tv = new android.util.TypedValue();
        context.getTheme().resolveAttribute(attrRes, tv, true);
        return tv.resourceId != 0 ? context.getColor(tv.resourceId) : tv.data;
    }

    public static int dp(Context context, float value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }

    private static final Interpolator STANDARD = new PathInterpolator(0.4f, 0f, 0.2f, 1f);

    private static final Interpolator ENTER = new PathInterpolator(0f, 0f, 0.2f, 1f);

    private static final Interpolator EXIT = new PathInterpolator(0.4f, 0f, 1f, 1f);

    private static final float MIN_PRESS_SCALE = 0.94f;
    private static final float MAX_PRESS_SCALE = 0.98f;

    public static void applyPressFeedback(final View view) {
        if (view == null) return;
        view.setOnTouchListener((v, event) -> {
            if (!Motion.animationsEnabled(v.getContext())) return false;
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    v.animate().cancel();
                    float target = pressScaleFor(v);
                    v.animate()
                            .scaleX(target)
                            .scaleY(target)
                            .setDuration(MotionTokens.DUR_FAST)
                            .setInterpolator(MotionTokens.ENTER)
                            .start();
                    break;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    v.animate().cancel();
                    v.animate()
                            .scaleX(1f)
                            .scaleY(1f)
                            .setDuration(MotionTokens.DUR_FAST)
                            .setInterpolator(MotionTokens.ENTER)
                            .start();
                    break;
                default:
                    break;
            }

            return false;
        });
    }

    private static float pressScaleFor(View v) {
        int size = Math.max(v.getWidth(), v.getHeight());
        if (size <= 0) return MIN_PRESS_SCALE;
        float shrinkPx = dp(v.getContext(), 10);
        float scale = 1f - (shrinkPx / size);
        if (scale < MIN_PRESS_SCALE) scale = MIN_PRESS_SCALE;
        if (scale > MAX_PRESS_SCALE) scale = MAX_PRESS_SCALE;
        return scale;
    }

    public static void popAnimation(final View view) {
        if (view == null) return;
        view.animate().cancel();
        if (!Motion.animationsEnabled(view.getContext())) {
            tick(view);
            return;
        }
        view.setScaleX(0.6f);
        view.setScaleY(0.6f);
        view.animate()
                .scaleX(1f)
                .scaleY(1f)
                .setDuration(MotionTokens.DUR_NORMAL)
                .setInterpolator(MotionTokens.CONFIRM)
                .start();
        tick(view);
    }

    public static void tick(View view) {
        if (view == null) return;
        try {
            view.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK);
        } catch (Exception ignored) {
        }
    }

    private static final long CLICK_GUARD_MS = 500;
    private static long lastGuardedClickAt = 0;

    public static boolean isDoubleClick() {
        long now = SystemClock.elapsedRealtime();
        if (now - lastGuardedClickAt < CLICK_GUARD_MS) return true;
        lastGuardedClickAt = now;
        return false;
    }

    public static void fadeIn(final View view, long durationMs) {
        if (view == null) return;
        view.animate().cancel();
        view.setAlpha(0f);
        view.setTranslationY(dp(view.getContext(), 8));
        view.setVisibility(View.VISIBLE);
        view.animate()
                .alpha(1f)
                .translationY(0f)
                .setDuration(durationMs)
                .setInterpolator(ENTER)
                .start();
    }

    public static void fadeInPlain(final View view, long durationMs) {
        if (view == null) return;
        view.animate().cancel();
        view.setAlpha(0f);
        view.setTranslationY(0f);
        view.setVisibility(View.VISIBLE);
        view.animate()
                .alpha(1f)
                .setDuration(durationMs)
                .setInterpolator(STANDARD)
                .start();
    }
}
