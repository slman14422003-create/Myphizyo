package com.ast2012a.clinicalmaster;

import android.content.Context;
import android.view.animation.AccelerateInterpolator;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.Interpolator;
import android.view.animation.OvershootInterpolator;
import android.view.animation.PathInterpolator;

/**
 * Calm / soft motion profile for a clinical app: slightly longer durations, small offsets,
 * almost no overshoot. Everything animated with these tokens uses transform and alpha only.
 */
public final class MotionTokens {
    public static final int DUR_FAST = 220;
    public static final int DUR_NORMAL = 400;
    public static final int DUR_SLOW = 620;

    public static final int DUR_TRANSITION = 500;
    public static final int DUR_TRANSITION_EXIT = 380;
    public static final int DUR_TAB_ENTER = 380;
    public static final int DUR_TAB_EXIT = 280;
    public static final int DUR_REDUCED_FADE = 100;
    public static final int TRANSITION_SLIDE_DP = 32;
    public static final int TAB_SLIDE_DP = 20;

    public static final Interpolator ENTER = new PathInterpolator(0.16f, 1f, 0.3f, 1f);
    public static final Interpolator EXIT = new PathInterpolator(0.4f, 0f, 0.7f, 0.2f);
    public static final Interpolator CONFIRM = new OvershootInterpolator(0.7f);

    public static final Interpolator SMOOTH = new PathInterpolator(0.22f, 1f, 0.36f, 1f);
    public static final Interpolator SPRING = new OvershootInterpolator(0.35f);
    public static final Interpolator CALM = new PathInterpolator(0.25f, 0.1f, 0.25f, 1f);

    public static final Interpolator EMPHASIZED_DECELERATE = new PathInterpolator(0.16f, 1f, 0.3f, 1f);
    public static final Interpolator EMPHASIZED_ACCELERATE = new PathInterpolator(0.4f, 0f, 0.7f, 0.2f);

    /** Spring damping ratios (1.0 = no bounce). Used by SpringAnimation in the navigation bar. */
    public static final float DAMPING_CALM = 0.92f;
    public static final float DAMPING_PRESS_RELEASE = 0.82f;
    public static final float DAMPING_ACTION_PRESS = 0.9f;

    public static final long STAGGER_STEP = 55L;
    public static final int MAX_STAGGERED = 6;
    public static final int ENTER_OFFSET_DP = 14;

    /** Press feedback: shrink fast, release a little slower with a soft landing. */
    public static final int PRESS_DOWN_MS = 150;
    public static final int PRESS_UP_MS = 340;

    private MotionTokens() {}

    public static float enterOffsetPx(Context c) {
        return ENTER_OFFSET_DP * c.getResources().getDisplayMetrics().density;
    }
}
