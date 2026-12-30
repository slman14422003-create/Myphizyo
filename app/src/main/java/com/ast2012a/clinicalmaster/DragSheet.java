package com.ast2012a.clinicalmaster;

import android.app.Dialog;
import android.content.Context;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.View;
import android.view.ViewConfiguration;
import android.widget.LinearLayout;

/** Bottom-sheet container that follows the finger and closes when dragged or flicked down. */
final class DragSheet extends LinearLayout {
    private final Dialog dialog;
    View scroller;
    private float downX, downY;
    private VelocityTracker tracker;

    DragSheet(Context c, Dialog dialog) {
        super(c);
        this.dialog = dialog;
        setOrientation(VERTICAL);
        setClickable(true);
    }

    @Override
    protected void onMeasure(int w, int h) {
        int max = (int) (getResources().getDisplayMetrics().heightPixels * 0.85f);
        super.onMeasure(w, MeasureSpec.makeMeasureSpec(max, MeasureSpec.AT_MOST));
    }

    @Override
    public boolean onInterceptTouchEvent(MotionEvent e) {
        if (e.getActionMasked() == MotionEvent.ACTION_DOWN) {
            downX = e.getRawX();
            downY = e.getRawY();
        } else if (e.getActionMasked() == MotionEvent.ACTION_MOVE) {
            float dy = e.getRawY() - downY;
            return dy > ViewConfiguration.get(getContext()).getScaledTouchSlop()
                    && dy > Math.abs(e.getRawX() - downX)
                    && (scroller == null || !scroller.canScrollVertically(-1));
        }
        return false;
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        if (tracker == null) tracker = VelocityTracker.obtain();
        // Track in screen coordinates, because the view itself moves under the finger.
        MotionEvent raw = MotionEvent.obtain(e);
        raw.setLocation(e.getRawX(), e.getRawY());
        tracker.addMovement(raw);
        raw.recycle();
        int action = e.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            downY = e.getRawY();
        } else if (action == MotionEvent.ACTION_MOVE) {
            setTranslationY(Math.max(0f, e.getRawY() - downY));
        } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
            tracker.computeCurrentVelocity(1000);
            float speed = tracker.getYVelocity() / getResources().getDisplayMetrics().density;
            tracker.recycle();
            tracker = null;
            if (action == MotionEvent.ACTION_UP
                    && (getTranslationY() > getHeight() * 0.25f || speed > 800f)) {
                animate().translationY(getHeight()).setDuration(180).withEndAction(dialog::cancel).start();
            } else {
                animate().translationY(0f).setDuration(220).start();
            }
        }
        return true;
    }
}
