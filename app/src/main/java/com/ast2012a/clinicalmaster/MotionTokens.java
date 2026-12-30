package com.ast2012a.clinicalmaster;

import android.content.Context;
import android.view.animation.Interpolator;
import android.view.animation.OvershootInterpolator;
import android.view.animation.PathInterpolator;

public final class MotionTokens {
    public static final int DUR_FAST = 200;
    public static final int DUR_NORMAL = 300;
    public static final int DUR_SLOW = 400;

    public static final int DUR_TRANSITION = 360;
    public static final int DUR_TRANSITION_EXIT = 260;
    public static final int DUR_TAB_ENTER = 300;
    public static final int DUR_TAB_EXIT = 240;
    public static final int DUR_REDUCED_FADE = 100;
    public static final int TRANSITION_SLIDE_DP = 36;
    public static final int TAB_SLIDE_DP = 22;

    public static final int DUR_TAP_OUT = 90;
    public static final int DUR_PRESS_IN = 110;
    public static final int DUR_SMALL_IN = 130;
    public static final int DUR_SMALL = 160;
    public static final int DUR_MICRO_OUT = 170;
    public static final int DUR_QUICK = 220;
    public static final int DUR_PAGE_INDICATOR = 220;
    public static final int DUR_MICRO = 220;
    public static final int DUR_SPLASH_STEP = 380;
    public static final int DUR_STEP = 360;
    public static final int DUR_SPLASH_RULE = 500;
    public static final int DUR_SPLASH_TEXT = 550;
    public static final int DUR_THEME_FADE = 380;
    public static final int DUR_MOVE = 420;
    public static final int DUR_SPLASH_EXIT = 650;
    public static final int DUR_ENTER_LONG = 480;
    public static final int DUR_INTRO = 1100;
    public static final int DUR_AMBIENT = 1800;
    public static final int DUR_IDLE = 2600;

    public static final Interpolator ENTER = new PathInterpolator(0.16f, 1f, 0.3f, 1f);
    public static final Interpolator EXIT = new PathInterpolator(0.4f, 0f, 0.7f, 0.2f);
    public static final Interpolator CONFIRM = new OvershootInterpolator(1.1f);

    public static final Interpolator SMOOTH = new PathInterpolator(0.22f, 1f, 0.36f, 1f);
    public static final Interpolator SPRING = new OvershootInterpolator(0.9f);
    public static final Interpolator CALM = new PathInterpolator(0.25f, 0.1f, 0.25f, 1f);

    public static final Interpolator EMPHASIZED_DECELERATE = new PathInterpolator(0.16f, 1f, 0.3f, 1f);
    public static final Interpolator EMPHASIZED_ACCELERATE = new PathInterpolator(0.4f, 0f, 0.7f, 0.2f);

    public static final float DAMPING_CALM = 0.85f;
    public static final float DAMPING_PRESS_RELEASE = 0.7f;
    public static final float DAMPING_ACTION_PRESS = 0.78f;

    public static final long STAGGER_STEP = 35L;
    public static final int MAX_STAGGERED = 7;
    public static final int ENTER_OFFSET_DP = 16;

    public static final int PRESS_DOWN_MS = 120;
    public static final int PRESS_UP_MS = 260;

    private MotionTokens() {}

    public static float enterOffsetPx(Context c) {
        return ENTER_OFFSET_DP * c.getResources().getDisplayMetrics().density;
    }
}
