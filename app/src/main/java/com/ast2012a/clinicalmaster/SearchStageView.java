package com.ast2012a.clinicalmaster;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.util.AttributeSet;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.LinearInterpolator;
import android.widget.FrameLayout;

public class SearchStageView extends ViewGroup {
    private final float dens;
    private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint glow = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint flow = new Paint(Paint.ANTI_ALIAS_FLAG);
    private FrameLayout disc;
    private PulseView pulse;
    private View bar;
    private View extras;
    private View status;
    private View scroll;
    private float p;
    private boolean active;
    private boolean typing;
    private boolean rtl;
    private float ticker;
    private ValueAnimator tick;
    private ValueAnimator move;
    private float discCx;
    private float discCy;
    private float discS;
    private float barTop;

    public SearchStageView(Context c) {
        this(c, null);
    }

    public SearchStageView(Context c, AttributeSet a) {
        super(c, a);
        dens = c.getResources().getDisplayMetrics().density;
        setWillNotDraw(false);
        setClipChildren(false);
        setClipToPadding(false);
        int primary = Ui.attr(c, R.attr.cmPrimary);
        for (Paint q : new Paint[]{line, glow, flow}) {
            q.setStyle(Paint.Style.STROKE);
            q.setStrokeCap(Paint.Cap.ROUND);
            q.setColor(primary);
        }
        line.setStrokeWidth(dp(1.6f));
        line.setAlpha(110);
        glow.setStrokeWidth(dp(7f));
        glow.setAlpha(55);
        flow.setStrokeWidth(dp(2.6f));
    }

    private int dp(float v) {
        return Math.round(v * dens);
    }

    private boolean animOn() {
        return TreeKit.animOn(getContext());
    }

    void bind(int icon, View barView, View extrasView, View statusView, View scrollView, Runnable discClick) {
        bar = barView;
        extras = extrasView;
        status = statusView;
        scroll = scrollView;
        disc = TreeKit.disc(getContext(), icon, dp(56), true);
        disc.setLayoutParams(new LayoutParams(dp(56), dp(56)));
        disc.setOnClickListener(v -> discClick.run());
        Ui.applyPressFeedback(disc);
        pulse = new PulseView(getContext());
        addView(pulse);
        addView(disc);
        apply();
    }

    boolean isActive() {
        return active;
    }

    void setTyping(boolean on) {
        if (typing == on) return;
        typing = on;
        if (on && animOn()) {
            if (tick == null) {
                tick = ValueAnimator.ofFloat(0f, 1f);
                if (Perf.ON) Perf.hook(tick, "SearchStageView:92");
                tick.setDuration(MotionTokens.DUR_AMBIENT);
                tick.setRepeatCount(ValueAnimator.INFINITE);
                tick.setInterpolator(new LinearInterpolator());
                tick.addUpdateListener(v -> {
                    ticker = (float) v.getAnimatedValue();
                    invalidate();
                });
            }
            if (!tick.isRunning()) tick.start();
        } else if (tick != null) {
            tick.cancel();
        }
        invalidate();
    }

    void setActive(boolean on, boolean animate) {
        active = on;
        if (move != null) move.cancel();
        float to = on ? 1f : 0f;
        if (!animate || !animOn()) {
            p = to;
            apply();
            requestLayout();
            return;
        }
        move = ValueAnimator.ofFloat(p, to);
        if (Perf.ON) Perf.hook(move, "SearchStageView:118");
        move.setDuration(on ? MotionTokens.DUR_MOVE : MotionTokens.DUR_STEP);
        move.setInterpolator(MotionTokens.ENTER);
        move.addUpdateListener(v -> {
            p = (float) v.getAnimatedValue();
            apply();
            requestLayout();
        });
        move.start();
    }

    private void apply() {
        if (scroll == null) return;
        float sa = TreeKit.c01((p - 0.45f) / 0.55f);
        scroll.setAlpha(sa);
        scroll.setTranslationY(dp(26) * (1f - sa));
        scroll.setVisibility(p < 0.02f ? INVISIBLE : VISIBLE);
        float ea = TreeKit.c01(1f - p * 2.2f);
        extras.setAlpha(ea);
        extras.setTranslationY(-dp(10) * (1f - ea));
        extras.setVisibility(ea <= 0.01f ? INVISIBLE : VISIBLE);
        float s = 1.57f - 0.57f * p;
        disc.setScaleX(s);
        disc.setScaleY(s);
        discS = dp(56) * s;
    }

    private static float lerp(float a, float b, float t) {
        return a + (b - a) * t;
    }

    @Override
    protected void onMeasure(int wSpec, int hSpec) {
        int w = MeasureSpec.getSize(wSpec);
        int h = MeasureSpec.getSize(hSpec);
        setMeasuredDimension(w, h);
        if (bar == null) return;
        rtl = getLayoutDirection() == LAYOUT_DIRECTION_RTL;
        int pad = dp(16);
        int barW = Math.round(lerp(Math.min(w - dp(64), dp(360)), w - 2 * pad, p));
        bar.measure(MeasureSpec.makeMeasureSpec(barW, MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(dp(56), MeasureSpec.EXACTLY));
        disc.measure(MeasureSpec.makeMeasureSpec(dp(56), MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(dp(56), MeasureSpec.EXACTLY));
        pulse.configure(dp(46), dp(6), dp(4));
        int ps = pulse.sizeFor();
        pulse.measure(MeasureSpec.makeMeasureSpec(ps, MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(ps, MeasureSpec.EXACTLY));
        extras.measure(MeasureSpec.makeMeasureSpec(w - 2 * pad, MeasureSpec.AT_MOST),
                MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED));
        status.measure(MeasureSpec.makeMeasureSpec(w - 2 * pad, MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED));
        int sh = status.getVisibility() == GONE ? 0 : status.getMeasuredHeight();
        int top = scrollTop(h, sh);
        scroll.measure(MeasureSpec.makeMeasureSpec(w, MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(Math.max(0, h - top), MeasureSpec.EXACTLY));
    }

    private int scrollTop(int h, int statusH) {
        return dp(8) + dp(56) + dp(18) + dp(56) + dp(6) + statusH;
    }

    @Override
    protected void onLayout(boolean changed, int l, int t, int r, int b) {
        if (bar == null) return;
        int w = r - l;
        int h = b - t;
        int pad = dp(16);
        float idleCx = w / 2f;
        float activeCx = rtl ? w - pad - dp(28) : pad + dp(28);
        discCx = lerp(idleCx, activeCx, p);
        float idleTop = Math.max(dp(24), h * 0.5f - dp(170));
        float activeTop = dp(8);
        float dTop = lerp(idleTop, activeTop, p);
        float centerY = dTop + discS / 2f;
        discCy = centerY;
        disc.layout(Math.round(discCx - dp(28)), Math.round(centerY - dp(28)),
                Math.round(discCx + dp(28)), Math.round(centerY + dp(28)));
        int ps = pulse.getMeasuredWidth();
        pulse.layout(Math.round(discCx - ps / 2f), Math.round(centerY - ps / 2f),
                Math.round(discCx + ps / 2f), Math.round(centerY + ps / 2f));
        pulse.setScaleX(discS / dp(92));
        pulse.setScaleY(discS / dp(92));
        float gap = lerp(dp(26), dp(18), p);
        barTop = dTop + discS + gap;
        int bw = bar.getMeasuredWidth();
        int bl = (w - bw) / 2;
        bar.layout(bl, Math.round(barTop), bl + bw, Math.round(barTop) + dp(56));
        float barBottom = barTop + dp(56);
        int eh = extras.getMeasuredHeight();
        int ew = extras.getMeasuredWidth();
        int ey = Math.round(barBottom + dp(22));
        extras.layout((w - ew) / 2, ey, (w - ew) / 2 + ew, ey + eh);
        int sh = status.getVisibility() == GONE ? 0 : status.getMeasuredHeight();
        float sTop = lerp(ey + eh + dp(16), barBottom + dp(4), p);
        status.layout(pad, Math.round(sTop), pad + status.getMeasuredWidth(), Math.round(sTop) + sh);
        int st = scrollTop(h, sh);
        scroll.layout(0, st, w, h);
    }

    @Override
    protected void dispatchDraw(Canvas cv) {
        if (bar != null) {
            float y1 = discCy + discS / 2f;
            float y2 = barTop;
            if (y2 > y1) {
                if (typing) {
                    cv.drawLine(discCx, y1, discCx, y2, glow);
                    flow.setPathEffect(new DashPathEffect(new float[]{dp(5), dp(11)}, -ticker * dp(16)));
                    cv.drawLine(discCx, y1, discCx, y2, flow);
                } else {
                    cv.drawLine(discCx, y1, discCx, y2, line);
                }
            }
        }
        super.dispatchDraw(cv);
    }

    @Override
    protected void onDetachedFromWindow() {
        if (tick != null) tick.cancel();
        if (move != null) move.cancel();
        super.onDetachedFromWindow();
    }
}
