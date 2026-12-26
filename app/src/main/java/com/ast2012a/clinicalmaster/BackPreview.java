package com.ast2012a.clinicalmaster;

import android.os.Build;
import android.view.View;

import androidx.activity.BackEventCompat;
import androidx.activity.OnBackPressedCallback;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;

final class BackPreview extends OnBackPressedCallback {
    private static final float SCALE_DROP = 0.06f;
    private static final float SHIFT_DP = 24f;

    private final AppCompatActivity activity;

    private BackPreview(AppCompatActivity activity) {
        super(true);
        this.activity = activity;
    }

    static void attach(AppCompatActivity a) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return;
        if (a.isTaskRoot() || !Motion.animationsEnabled(a)) return;
        a.getOnBackPressedDispatcher().addCallback(a, new BackPreview(a));
    }

    @Override
    public void handleOnBackProgressed(@NonNull BackEventCompat event) {
        View content = activity.findViewById(android.R.id.content);
        if (content == null) return;
        float p = event.getProgress();
        float dir = event.getSwipeEdge() == BackEventCompat.EDGE_LEFT ? 1f : -1f;
        content.setScaleX(1f - SCALE_DROP * p);
        content.setScaleY(1f - SCALE_DROP * p);
        content.setTranslationX(dir * Ui.dp(activity, SHIFT_DP) * p);
    }

    @Override
    public void handleOnBackCancelled() {
        View content = activity.findViewById(android.R.id.content);
        if (content == null) return;
        Spring.on(content).scaleX(1f).scaleY(1f).translationX(0f).spring(0.3f, 1f).start();
    }

    @Override
    public void handleOnBackPressed() {
        activity.finish();
        if (!activity.isFinishing()) handleOnBackCancelled();
    }
}
