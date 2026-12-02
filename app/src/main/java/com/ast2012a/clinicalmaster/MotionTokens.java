package com.ast2012a.clinicalmaster;

import android.content.Context;
import android.view.animation.AccelerateInterpolator;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.Interpolator;
import android.view.animation.OvershootInterpolator;
import android.view.animation.PathInterpolator;

public final class MotionTokens {
    public static final int DUR_FAST = 150;
    public static final int DUR_NORMAL = 250;
    public static final int DUR_SLOW = 400;

    public static final int DUR_TRANSITION = 300;
    public static final int DUR_TRANSITION_EXIT = 250;
    public static final int DUR_TAB_ENTER = 240;
    public static final int DUR_TAB_EXIT = 200;
    public static final int DUR_REDUCED_FADE = 100;
    public static final int TRANSITION_SLIDE_DP = 30;
    public static final int TAB_SLIDE_DP = 24;

    public static final Interpolator ENTER = new DecelerateInterpolator(1.5f);
    public static final Interpolator EXIT = new AccelerateInterpolator(1.5f);
    public static final Interpolator CONFIRM = new OvershootInterpolator(1.6f);

    public static final Interpolator SMOOTH = new PathInterpolator(0.2f, 0f, 0f, 1f);
    public static final Interpolator SPRING = new OvershootInterpolator(0.9f);

    public static final Interpolator EMPHASIZED_DECELERATE = new PathInterpolator(0.05f, 0.7f, 0.1f, 1f);
    public static final Interpolator EMPHASIZED_ACCELERATE = new PathInterpolator(0.3f, 0f, 0.8f, 0.15f);

    public static final long STAGGER_STEP = 30L;
    public static final int MAX_STAGGERED = 6;
    public static final int ENTER_OFFSET_DP = 12;

    private MotionTokens() {}

    public static float enterOffsetPx(Context c) {
        return ENTER_OFFSET_DP * c.getResources().getDisplayMetrics().density;
    }
}
