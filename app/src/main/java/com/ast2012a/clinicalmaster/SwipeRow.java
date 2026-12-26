package com.ast2012a.clinicalmaster;

import android.graphics.Rect;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.View;
import android.view.ViewConfiguration;

final class SwipeRow implements View.OnTouchListener {
    private static final float DISTANCE = 0.4f;
    private static final float FLING_DP = 900f;

    private final Runnable action;
    private float downX;
    private float downY;
    private boolean dragging;
    private VelocityTracker velocity;

    private SwipeRow(Runnable action) {
        this.action = action;
    }

    static void attach(View row, Runnable action) {
        row.setOnTouchListener(new SwipeRow(action));
    }

    @Override
    public boolean onTouch(View v, MotionEvent e) {
        float sign = v.getLayoutDirection() == View.LAYOUT_DIRECTION_RTL ? 1f : -1f;
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX = e.getRawX();
                downY = e.getRawY();
                dragging = false;
                recycle();
                velocity = VelocityTracker.obtain();
                track(e);
                press(v, true);
                return false;
            case MotionEvent.ACTION_MOVE: {
                track(e);
                float dx = e.getRawX() - downX;
                float dy = e.getRawY() - downY;
                if (!dragging) {
                    int slop = ViewConfiguration.get(v.getContext()).getScaledTouchSlop();
                    if (dx * sign <= slop || Math.abs(dx) < Math.abs(dy) * 1.5f) return false;
                    dragging = true;
                    v.getParent().requestDisallowInterceptTouchEvent(true);
                    MotionEvent cancel = MotionEvent.obtain(e);
                    cancel.setAction(MotionEvent.ACTION_CANCEL);
                    v.onTouchEvent(cancel);
                    cancel.recycle();
                    press(v, false);
                    Spring.on(v).cancel();
                }
                float t = Math.max(0f, dx * sign) * sign;
                v.setTranslationX(t);
                v.setAlpha(1f - 0.5f * Math.min(1f, Math.abs(t) / Math.max(1, v.getWidth())));
                return true;
            }
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL: {
                press(v, false);
                if (!dragging) {
                    recycle();
                    return false;
                }
                track(e);
                velocity.computeCurrentVelocity(1000);
                float speed = velocity.getXVelocity() * sign;
                float moved = v.getTranslationX() * sign;
                recycle();
                dragging = false;
                boolean commit = e.getActionMasked() == MotionEvent.ACTION_UP
                        && (moved > v.getWidth() * DISTANCE || speed > Ui.dp(v.getContext(), FLING_DP));
                settle(v, commit, sign);
                return true;
            }
            default:
                return dragging;
        }
    }

    private void settle(View v, boolean commit, float sign) {
        Runnable finish = () -> {
            v.setClipBounds(new Rect());
            v.setTranslationX(0f);
            v.setAlpha(1f);
            Ui.hapticDelete(v);
            action.run();
        };
        if (!Motion.animationsEnabled(v.getContext())) {
            if (commit) {
                finish.run();
            } else {
                v.setTranslationX(0f);
                v.setAlpha(1f);
            }
            return;
        }
        if (commit) {
            Spring.on(v).translationX(sign * v.getWidth()).alpha(0f).spring(0.28f, 1f).withEndAction(finish).start();
        } else {
            Spring.on(v).translationX(0f).alpha(1f).spring(0.34f, 0.8f).start();
        }
    }

    private void track(MotionEvent e) {
        if (velocity == null) return;
        MotionEvent raw = MotionEvent.obtain(e);
        raw.setLocation(e.getRawX(), e.getRawY());
        velocity.addMovement(raw);
        raw.recycle();
    }

    private void recycle() {
        if (velocity != null) velocity.recycle();
        velocity = null;
    }

    private static void press(View v, boolean down) {
        if (v.getTag(R.id.tag_press_fx) == null || !Motion.animationsEnabled(v.getContext())) return;
        if (down) PressFx.down(v);
        else PressFx.up(v);
    }
}
