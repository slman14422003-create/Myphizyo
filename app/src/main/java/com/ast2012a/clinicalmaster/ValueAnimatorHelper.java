package com.ast2012a.clinicalmaster;

import android.view.View;

final class ValueAnimatorHelper {
    private ValueAnimatorHelper() {
    }

    static void fade(View v) {
        if (!TreeKit.animOn(v.getContext())) return;
        v.setAlpha(0.35f);
        v.animate().alpha(1f).setDuration(MotionTokens.DUR_NORMAL).start();
    }
}
