package com.ast2012a.clinicalmaster;

import android.app.Activity;
import android.app.ActivityOptions;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Rect;
import android.os.Bundle;
import android.view.View;
import android.view.Window;

import androidx.activity.ComponentActivity;
import androidx.activity.OnBackPressedCallback;
import androidx.annotation.Nullable;

import com.google.android.material.transition.platform.Hold;
import com.google.android.material.transition.platform.MaterialContainerTransform;
import com.google.android.material.transition.platform.MaterialContainerTransformSharedElementCallback;

import java.util.Map;
import java.util.WeakHashMap;

final class ContainerTransition {
    static final String EXTRA_NAME = "ct_name";

    private static final int ACTIVE = 1;
    private static final int RETURNING = 2;
    private static final Map<Activity, Integer> STATE = new WeakHashMap<>();

    private ContainerTransition() {
    }

    static boolean isActive(Activity a) {
        return STATE.containsKey(a);
    }

    private static String nameOf(Activity a) {
        Intent i = a.getIntent();
        return i == null ? null : i.getStringExtra(EXTRA_NAME);
    }

    private static Hold hold() {
        Hold h = new Hold();
        h.setDuration(MotionTokens.DUR_TRANSITION);
        h.excludeTarget(android.R.id.statusBarBackground, true);
        h.excludeTarget(android.R.id.navigationBarBackground, true);
        return h;
    }

    /** Source screen: call before super.onCreate. Keeps the screen still while the container transforms. */
    static void prepareSource(Activity a) {
        Window w = a.getWindow();
        w.requestFeature(Window.FEATURE_ACTIVITY_TRANSITIONS);
        w.setExitTransition(hold());
        w.setReenterTransition(hold());
        a.setExitSharedElementCallback(new MaterialContainerTransformSharedElementCallback());
    }

    /** Destination screen: call before super.onCreate. */
    static void prepareDestination(ComponentActivity a) {
        if (nameOf(a) == null || !Motion.animationsEnabled(a)) return;
        a.getWindow().requestFeature(Window.FEATURE_ACTIVITY_TRANSITIONS);
        a.setEnterSharedElementCallback(new MaterialContainerTransformSharedElementCallback());
    }

    /** Destination screen: call right after setContentView. */
    static void bindDestination(final ComponentActivity a) {
        String name = nameOf(a);
        if (name == null || !Motion.animationsEnabled(a)) return;
        View content = a.findViewById(android.R.id.content);
        if (content == null) return;
        content.setTransitionName(name);
        int color = a.getColor(R.color.bg_deep_1);
        Window w = a.getWindow();
        w.setSharedElementEnterTransition(transform(color));
        w.setSharedElementReturnTransition(transform(color));
        STATE.put(a, ACTIVE);
        a.getOnBackPressedDispatcher().addCallback(a, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                finishWithReturn(a);
            }
        });
    }

    private static MaterialContainerTransform transform(int color) {
        MaterialContainerTransform t = new MaterialContainerTransform();
        t.addTarget(android.R.id.content);
        t.setAllContainerColors(color);
        t.setDuration(MotionTokens.DUR_TRANSITION);
        t.setFadeMode(MaterialContainerTransform.FADE_MODE_THROUGH);
        t.setScrimColor(Color.TRANSPARENT);
        t.setInterpolator(MotionTokens.EMPHASIZED_DECELERATE);
        return t;
    }

    private static void finishWithReturn(Activity a) {
        STATE.put(a, RETURNING);
        a.finishAfterTransition();
    }

    /**
     * Use at the top of finish() in container-transform destinations: the first call starts the
     * return transform and the second (issued by finishAfterTransition) really finishes.
     */
    static boolean interceptFinish(Activity a) {
        Integer s = STATE.get(a);
        if (s == null || s == RETURNING) return false;
        finishWithReturn(a);
        return true;
    }

    @Nullable
    private static Bundle options(Activity src, View start, String name) {
        if (!Motion.animationsEnabled(src) || src.isFinishing() || src.isDestroyed()) return null;
        if (start == null || !start.isAttachedToWindow() || start.getVisibility() != View.VISIBLE
                || start.getWidth() <= 0 || start.getHeight() <= 0) {
            return null;
        }
        Rect r = new Rect();
        if (!start.getGlobalVisibleRect(r) || r.isEmpty()) return null;
        try {
            start.setTransitionName(name);
            return ActivityOptions.makeSceneTransitionAnimation(src, start, name).toBundle();
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** Starts {@code intent} as a container transform from {@code start}, or the shared axis when that is not possible. */
    static void launch(Activity src, Intent intent, @Nullable View start, String name) {
        Bundle b = options(src, start, name);
        if (b == null) {
            src.startActivity(intent);
            Motion.forward(src);
            return;
        }
        intent.putExtra(EXTRA_NAME, name);
        src.startActivity(intent, b);
        Motion.noAnimation(src);
    }
}
