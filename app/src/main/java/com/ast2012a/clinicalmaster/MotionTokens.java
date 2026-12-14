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
    public static final int DUR_FAST = 160;
    public static final int DUR_NORMAL = 280;
    public static final int DUR_SLOW = 420;

    public static final int DUR_TRANSITION = 340;
    public static final int DUR_TRANSITION_EXIT = 260;
    public static final int DUR_TAB_ENTER = 260;
    public static final int DUR_TAB_EXIT = 200;
    public static final int DUR_REDUCED_FADE = 100;
    public static final int TRANSITION_SLIDE_DP = 24;
    public static final int TAB_SLIDE_DP = 16;

    public static final Interpolator ENTER = new DecelerateInterpolator(1.5f);
    public static final Interpolator EXIT = new AccelerateInterpolator(1.5f);
    public static final Interpolator CONFIRM = new OvershootInterpolator(0.7f);

    public static final Interpolator SMOOTH = new PathInterpolator(0.2f, 0f, 0f, 1f);
    public static final Interpolator SPRING = new OvershootInterpolator(0.35f);
    public static final Interpolator CALM = new PathInterpolator(0.25f, 0.1f, 0.25f, 1f);

    public static final Interpolator EMPHASIZED_DECELERATE = new PathInterpolator(0.05f, 0.7f, 0.1f, 1f);
    public static final Interpolator EMPHASIZED_ACCELERATE = new PathInterpolator(0.3f, 0f, 0.8f, 0.15f);

    /** Spring damping ratios (1.0 = no bounce). Used by SpringAnimation in the navigation bar. */
    public static final float DAMPING_CALM = 0.88f;
    public static final float DAMPING_PRESS_RELEASE = 0.78f;
    public static final float DAMPING_ACTION_PRESS = 0.9f;

    public static final long STAGGER_STEP = 36L;
    public static final int MAX_STAGGERED = 6;
    public static final int ENTER_OFFSET_DP = 10;

    /** Press feedback: shrink fast, release a little slower with a soft landing. */
    public static final int PRESS_DOWN_MS = 130;
    public static final int PRESS_UP_MS = 240;

    private MotionTokens() {}

    public static float enterOffsetPx(Context c) {
        return ENTER_OFFSET_DP * c.getResources().getDisplayMetrics().density;
    }
}
