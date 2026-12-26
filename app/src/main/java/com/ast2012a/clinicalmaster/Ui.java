package com.ast2012a.clinicalmaster;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ObjectAnimator;
import android.animation.PropertyValuesHolder;
import android.animation.ValueAnimator;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.os.Build;
import android.os.PersistableBundle;
import android.os.SystemClock;
import android.provider.Settings;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.Interpolator;
import android.view.animation.PathInterpolator;
import android.widget.TextView;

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

    private static final Interpolator ENTER = new PathInterpolator(0.16f, 1f, 0.3f, 1f);

    private static final Interpolator EXIT = new PathInterpolator(0.4f, 0f, 1f, 1f);

    private static final float MIN_PRESS_SCALE = 0.94f;
    private static final float MAX_PRESS_SCALE = 0.98f;

    public static void applyPressFeedback(final View view) {
        if (view == null) return;
        view.setTag(R.id.tag_press_fx, Boolean.TRUE);
        view.setOnTouchListener((v, event) -> {
            if (!Motion.animationsEnabled(v.getContext())) return false;
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    PressFx.down(v);
                    break;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    PressFx.up(v);
                    break;
                default:
                    break;
            }
            return false;
        });
    }

    static float pressScaleFor(View v) {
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
        Spring.on(view).cancel();
        if (!Motion.animationsEnabled(view.getContext())) {
            tick(view);
            return;
        }
        view.setScaleX(0.8f);
        view.setScaleY(0.8f);
        Spring.on(view)
                .scaleX(1f)
                .scaleY(1f)
                .spring(0.42f, 0.5f)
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

    public static void fadeInPlain(final View view, long durationMs) {
        if (view == null) return;
        Spring.on(view).cancel();
        view.setAlpha(0f);
        view.setTranslationY(0f);
        view.setVisibility(View.VISIBLE);
        Spring.on(view)
                .alpha(1f)
                .setDuration(durationMs)
                .setInterpolator(STANDARD)
                .start();
    }

    private static final int STAGGER_MAX_DELAYED = 8;
    private static final long STAGGER_STEP_MS = 60L;
    private static final long STAGGER_DURATION_MS = 480L;
    private static final long COUNT_UP_MS = 750L;
    private static final long SLIDE_HALF_MS = 160L;

    /** True when the system animator scale is 0 or the in-app reduce-motion toggle is on. */
    public static boolean reduceMotion(Context c) {
        try {
            float scale = Settings.Global.getFloat(c.getContentResolver(),
                    Settings.Global.ANIMATOR_DURATION_SCALE, 1f);
            if (scale == 0f) return true;
        } catch (Exception ignored) {
        }
        return Motion.isReduceMotion(c);
    }

    public static void stagger(ViewGroup g) {
        if (g == null || reduceMotion(g.getContext())) return;
        float dy = dp(g.getContext(), 14);
        int n = 0;
        for (int i = 0; i < g.getChildCount() && n < STAGGER_MAX_DELAYED; i++) {
            final View child = g.getChildAt(i);
            if (child.getVisibility() != View.VISIBLE) continue;
            Spring.on(child).cancel();
            child.setAlpha(0f);
            child.setTranslationY(dy);
            Spring.on(child)
                    .alpha(1f)
                    .translationY(0f)
                    .setStartDelay(n * STAGGER_STEP_MS)
                    .setDuration(STAGGER_DURATION_MS)
                    .setInterpolator(ENTER)
                    .withEndAction(() -> Spring.on(child).setStartDelay(0))
                    .start();
            n++;
        }
    }

    public static void countUp(final TextView t, int to) {
        if (t == null) return;
        Object running = t.getTag(R.id.tag_count_anim);
        if (running instanceof androidx.dynamicanimation.animation.SpringAnimation) ((androidx.dynamicanimation.animation.SpringAnimation) running).cancel();
        t.setTag(R.id.tag_count_anim, null);
        Object last = t.getTag(R.id.tag_count_to);
        boolean same = last instanceof Integer && ((Integer) last) == to;
        t.setTag(R.id.tag_count_to, to);
        final String finalText = String.valueOf(to);
        if (to <= 0 || same || reduceMotion(t.getContext())) {
            t.setText(finalText);
            return;
        }
        androidx.dynamicanimation.animation.SpringAnimation sa = Spring.value(0f, to, 0.75f, 1f,
                x -> t.setText(String.valueOf(Math.round(x))), () -> t.setText(finalText));
        t.setTag(R.id.tag_count_anim, sa);
    }

    /**
     * Slides {@code v} out, runs {@code swap}, then slides the new content in (two halves of 110ms).
     * {@code direction} > 0 means moving to a later item; the side is mirrored in RTL.
     */
    public static void slideSwap(final View v, int direction, final Runnable swap) {
        if (v == null) {
            swap.run();
            return;
        }
        final Context ctx = v.getContext();
        boolean busy = v.getTag(R.id.tag_slide_busy) != null;
        if (busy || direction == 0 || reduceMotion(ctx) || !v.isAttachedToWindow() || v.getWidth() == 0) {
            Spring.on(v).cancel();
            v.setTranslationX(0f);
            v.setAlpha(1f);
            swap.run();
            return;
        }
        v.setTag(R.id.tag_slide_busy, Boolean.TRUE);
        boolean rtl = v.getLayoutDirection() == View.LAYOUT_DIRECTION_RTL;
        final float side = (rtl ? -1f : 1f) * (direction > 0 ? 1f : -1f);
        final float dist = dp(ctx, 56);

        Spring.value(0f, 1f, 0.22f, 1f, p -> {
            v.setTranslationX(-side * dist * p);
            v.setAlpha(1f - p);
        }, () -> {
            swap.run();
            Spring.value(0f, 1f, 0.34f, 0.9f, q -> {
                v.setTranslationX(side * dist * (1f - q));
                v.setAlpha(Math.max(0f, Math.min(1f, q)));
            }, () -> {
                v.setTranslationX(0f);
                v.setAlpha(1f);
                v.setTag(R.id.tag_slide_busy, null);
            });
        });
    }

    /** Copies text and marks the clip as sensitive so the system hides it from clipboard previews (Android 13+). */
    static void copySensitive(Context c, String label, CharSequence text) {
        ClipboardManager cm = (ClipboardManager) c.getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm == null) return;
        ClipData clip = ClipData.newPlainText(label, text);
        if (Build.VERSION.SDK_INT >= 33) {
            PersistableBundle extras = new PersistableBundle();
            extras.putBoolean("android.content.extra.IS_SENSITIVE", true);
            clip.getDescription().setExtras(extras);
        }
        cm.setPrimaryClip(clip);
    }

    /** Keeps a bottom action bar clear of the gesture / navigation bar by adding the inset to its bottom padding. */
    static void padForNavBar(final View bar) {
        if (bar == null) return;
        final int basePad = bar.getPaddingBottom();
        androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(bar, (v, insets) -> {
            int bottom = insets.getInsets(androidx.core.view.WindowInsetsCompat.Type.systemBars()).bottom;
            v.setPadding(v.getPaddingLeft(), v.getPaddingTop(), v.getPaddingRight(), basePad + bottom);
            return insets;
        });
        androidx.core.view.ViewCompat.requestApplyInsets(bar);
    }

    public static void hapticConfirm(android.view.View v) {
        hapticFor(v, android.os.Build.VERSION.SDK_INT >= 30 ? android.view.HapticFeedbackConstants.CONFIRM : android.view.HapticFeedbackConstants.VIRTUAL_KEY);
    }

    public static void hapticDelete(android.view.View v) {
        hapticFor(v, android.view.HapticFeedbackConstants.VIRTUAL_KEY);
    }

    public static void hapticTick(android.view.View v) {
        hapticFor(v, android.view.HapticFeedbackConstants.CLOCK_TICK);
    }

    private static void hapticFor(android.view.View v, int kind) {
        if (v == null) return;
        android.content.Context c = v.getContext();
        if (Motion.isReduceMotion(c)) return;
        if (android.provider.Settings.System.getInt(c.getContentResolver(),
                android.provider.Settings.System.HAPTIC_FEEDBACK_ENABLED, 1) == 0) return;
        v.performHapticFeedback(kind);
    }
}
