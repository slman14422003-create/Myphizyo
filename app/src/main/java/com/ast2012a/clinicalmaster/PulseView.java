package com.ast2012a.clinicalmaster;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;
import android.view.animation.LinearInterpolator;

final class PulseView extends View {
    private final Paint ring = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint arc = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF box = new RectF();
    private float core;
    private float gap;
    private float amp;
    private float t;
    private boolean busy;
    private boolean pulse = true;
    private ValueAnimator anim;

    PulseView(Context c) {
        super(c);
        setClickable(false);
        setFocusable(false);
        int primary = Ui.attr(c, R.attr.cmPrimary);
        ring.setStyle(Paint.Style.STROKE);
        ring.setColor(primary);
        ring.setStrokeWidth(TreeKit.dp(c, 2f));
        ring.setAlpha(70);
        arc.setStyle(Paint.Style.STROKE);
        arc.setStrokeCap(Paint.Cap.ROUND);
        arc.setColor(primary);
        arc.setStrokeWidth(TreeKit.dp(c, 3f));
        arc.setAlpha(230);
    }

    void configure(float core, float gap, float amp) {
        this.core = core;
        this.gap = gap;
        this.amp = amp;
        invalidate();
    }

    int sizeFor() {
        return Math.round(2f * (core + gap + amp) + TreeKit.dp(getContext(), 8));
    }

    void setBusy(boolean b) {
        if (busy == b) return;
        busy = b;
        refresh();
    }

    void setPulse(boolean on) {
        if (pulse == on) return;
        pulse = on;
        refresh();
    }

    private void refresh() {
        boolean need = isAttachedToWindow() && TreeKit.animOn(getContext())
                && (busy || pulse && !Power.saving(getContext()));
        if (need && anim == null) {
            anim = ValueAnimator.ofFloat(0f, 1f);
            if (Perf.ON) Perf.hook(anim, "PulseView:65");
            anim.setDuration(MotionTokens.DUR_AMBIENT);
            anim.setRepeatCount(ValueAnimator.INFINITE);
            anim.setInterpolator(new LinearInterpolator());
            anim.addUpdateListener(v -> {
                t = (float) v.getAnimatedValue();
                invalidate();
            });
            anim.start();
        } else if (!need && anim != null) {
            anim.cancel();
            anim = null;
        }
        invalidate();
    }

    @Override
    protected void onDraw(Canvas cv) {
        float cx = getWidth() / 2f;
        float cy = getHeight() / 2f;
        float s = pulse && anim != null ? (float) Math.sin(t * 2 * Math.PI) : 0f;
        float r = core + gap + amp * s;
        cv.drawCircle(cx, cy, r, ring);
        if (busy) {
            float a = core + gap;
            box.set(cx - a, cy - a, cx + a, cy + a);
            cv.drawArc(box, t * 720f, 110f, false, arc);
        }
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        refresh();
    }

    @Override
    public void onVisibilityAggregated(boolean visible) {
        super.onVisibilityAggregated(visible);
        if (visible) {
            refresh();
        } else if (anim != null) {
            anim.cancel();
            anim = null;
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        if (anim != null) {
            anim.cancel();
            anim = null;
        }
        super.onDetachedFromWindow();
    }
}
