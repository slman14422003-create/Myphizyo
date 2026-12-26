package com.ast2012a.clinicalmaster;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PathMeasure;
import android.util.AttributeSet;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.AnimationUtils;
import android.view.animation.LinearInterpolator;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class BranchList extends ViewGroup {
    interface Factory {
        View create();
    }

    static final class Spec {
        final String key;
        final String sig;
        final int depth;
        final Factory factory;

        Spec(String key, String sig, int depth, Factory factory) {
            this.key = key;
            this.sig = sig;
            this.depth = depth;
            this.factory = factory;
        }
    }

    private static final class Row {
        String key;
        String sig;
        int depth;
        View view;
        float reveal;
        float from;
        float to;
        long t0;
        long dur;
        boolean active;
        boolean dying;
        int top;
        int h;
        int x;
        int w;
        int mw = -1;
    }

    private final float dens;
    private final List<Row> rows = new ArrayList<>();
    private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint glow = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint flow = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final Path seg = new Path();
    private final PathMeasure pm = new PathMeasure();
    private View root;
    private PulseView pulseView;
    private int rootCx;
    private int rootCy;
    private boolean rtl;
    private boolean ticking;
    private float ticker;
    private ValueAnimator flowAnim;
    private String lit;
    private int total;
    private final Runnable step = this::advance;

    public BranchList(Context c) {
        this(c, null);
    }

    public BranchList(Context c, AttributeSet a) {
        super(c, a);
        dens = c.getResources().getDisplayMetrics().density;
        setWillNotDraw(false);
        setClipChildren(false);
        setClipToPadding(false);
        int primary = Ui.attr(c, R.attr.cmPrimary);
        for (Paint p : new Paint[]{line, glow, flow}) {
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeCap(Paint.Cap.ROUND);
            p.setColor(primary);
        }
        line.setStrokeWidth(dp(1.6f));
        glow.setStrokeWidth(dp(7f));
        flow.setStrokeWidth(dp(2.6f));
    }

    private int dp(float v) {
        return Math.round(v * dens);
    }

    private boolean animOn() {
        return TreeKit.animOn(getContext());
    }

    private int rootS() {
        return dp(56);
    }

    private int edge(int d) {
        return dp(46) + d * dp(30);
    }

    private int spineX(int d) {
        return edge(d) - dp(18);
    }

    void setRoot(int icon, Runnable click) {
        if (root != null) removeView(root);
        if (pulseView != null) removeView(pulseView);
        pulseView = new PulseView(getContext());
        pulseView.configure(rootS() / 2f, dp(7), dp(3));
        pulseView.setLayoutParams(new LayoutParams(pulseView.sizeFor(), pulseView.sizeFor()));
        addView(pulseView, 0);
        root = TreeKit.disc(getContext(), icon, rootS(), true);
        root.setLayoutParams(new LayoutParams(rootS(), rootS()));
        if (click != null) {
            root.setOnClickListener(v -> click.run());
            Ui.applyPressFeedback(root);
        }
        addView(root, 1);
        requestLayout();
    }

    void setPulse(boolean on) {
        if (pulseView != null) pulseView.setPulse(on);
    }

    void setBusy(boolean b) {
        if (pulseView != null) pulseView.setBusy(b);
    }

    void flash(String key) {
        lit = key;
        startFlow();
        postDelayed(() -> {
            if (key.equals(lit)) lit = null;
            if (lit == null) stopFlow();
            invalidate();
        }, 800);
    }

    private void startFlow() {
        if (!animOn() || Power.saving(getContext())) {
            invalidate();
            return;
        }
        if (flowAnim == null) {
            flowAnim = ValueAnimator.ofFloat(0f, 1f);
            if (Perf.ON) Perf.hook(flowAnim, "BranchList:163");
            flowAnim.setDuration(MotionTokens.DUR_AMBIENT);
            flowAnim.setRepeatCount(ValueAnimator.INFINITE);
            flowAnim.setInterpolator(new LinearInterpolator());
            flowAnim.addUpdateListener(v -> {
                ticker = (float) v.getAnimatedValue();
                invalidate();
            });
        }
        if (!flowAnim.isRunning()) flowAnim.start();
    }

    private void stopFlow() {
        if (flowAnim != null) flowAnim.cancel();
    }

    void open(String key, View cap, Runnable action) {
        if (Ui.isDoubleClick()) return;
        flash(key);
        cap.animate().scaleX(1.03f).scaleY(1.03f).setDuration(MotionTokens.DUR_FAST).withEndAction(() ->
                cap.animate().scaleX(1f).scaleY(1f).setDuration(MotionTokens.DUR_NORMAL).start()).start();
        postDelayed(action, animOn() ? 140 : 0);
    }

    int topOf(String key) {
        for (Row r : rows) {
            if (!r.dying && r.key.equals(key)) return r.top + getPaddingTop();
        }
        return -1;
    }

    int count() {
        int n = 0;
        for (Row r : rows) if (!r.dying) n++;
        return n;
    }

    void submit(List<Spec> specs) {
        boolean anim = animOn() && specs.size() + rows.size() < 160;
        long now = AnimationUtils.currentAnimationTimeMillis();
        Map<String, Row> old = new HashMap<>();
        for (Row r : rows) if (!r.dying) old.put(r.key, r);
        List<Row> next = new ArrayList<>();
        Set<Row> kept = new HashSet<>();
        int fresh = 0;
        for (Spec s : specs) {
            Row r = old.remove(s.key);
            if (r != null) {
                if (!r.sig.equals(s.sig)) {
                    removeView(r.view);
                    r.view = s.factory.create();
                    addView(r.view);
                    r.sig = s.sig;
                }
                r.depth = s.depth;
                kept.add(r);
                retarget(r, 1f, now, 0, 360);
            } else {
                r = new Row();
                r.key = s.key;
                r.sig = s.sig;
                r.depth = s.depth;
                r.view = s.factory.create();
                r.reveal = anim ? 0f : 1f;
                addView(r.view);
                kept.add(r);
                retarget(r, 1f, now, anim ? Math.min(fresh, 9) * 42L : 0, 520);
                fresh++;
            }
            next.add(r);
        }
        Row prevKept = null;
        Map<Row, Integer> after = new HashMap<>();
        for (Row r : new ArrayList<>(rows)) {
            if (kept.contains(r)) {
                prevKept = r;
                continue;
            }
            if (!anim) {
                removeView(r.view);
                continue;
            }
            if (!r.dying) {
                r.dying = true;
                r.view.setEnabled(false);
                retarget(r, 0f, now, 0, 280);
            }
            int base = prevKept == null ? 0 : next.indexOf(prevKept) + 1;
            Integer c = after.get(prevKept);
            int add = c == null ? 0 : c;
            after.put(prevKept, add + 1);
            next.add(Math.min(next.size(), base + add), r);
        }
        rows.clear();
        rows.addAll(next);
        if (!anim) {
            for (Row r : rows) {
                r.reveal = 1f;
                r.active = false;
            }
        }
        requestLayout();
        kick();
    }

    private void retarget(Row r, float to, long now, long delay, long dur) {
        r.from = r.reveal;
        r.to = to;
        r.t0 = now + delay;
        r.dur = dur;
        r.active = r.from != to;
    }

    private void kick() {
        if (ticking) return;
        for (Row r : rows) {
            if (r.active) {
                ticking = true;
                postOnAnimation(step);
                return;
            }
        }
    }

    private void advance() {
        long now = AnimationUtils.currentAnimationTimeMillis();
        boolean any = false;
        for (int i = rows.size() - 1; i >= 0; i--) {
            Row r = rows.get(i);
            if (!r.active) continue;
            float p = TreeKit.c01((now - r.t0) / (float) r.dur);
            if (now < r.t0) {
                any = true;
                continue;
            }
            float e = r.to > r.from ? MotionTokens.ENTER.getInterpolation(p) : p * p;
            r.reveal = r.from + (r.to - r.from) * e;
            if (p >= 1f) {
                r.reveal = r.to;
                r.active = false;
                if (r.dying) {
                    removeView(r.view);
                    rows.remove(i);
                }
            } else {
                any = true;
            }
        }
        requestLayout();
        if (any) {
            postOnAnimation(step);
        } else {
            ticking = false;
        }
    }

    @Override
    protected void onMeasure(int wSpec, int hSpec) {
        int w = MeasureSpec.getSize(wSpec);
        int cw = w - getPaddingLeft() - getPaddingRight();
        rtl = getLayoutDirection() == LAYOUT_DIRECTION_RTL;
        int y;
        if (root != null) {
            root.measure(MeasureSpec.makeMeasureSpec(rootS(), MeasureSpec.EXACTLY),
                    MeasureSpec.makeMeasureSpec(rootS(), MeasureSpec.EXACTLY));
            int ps = pulseView.sizeFor();
            pulseView.measure(MeasureSpec.makeMeasureSpec(ps, MeasureSpec.EXACTLY),
                    MeasureSpec.makeMeasureSpec(ps, MeasureSpec.EXACTLY));
            y = rootS() + dp(16);
        } else {
            y = dp(12);
        }
        int gap = dp(9);
        for (Row r : rows) {
            r.x = edge(Math.min(r.depth, 5));
            r.w = Math.max(dp(90), cw - r.x);
            if (r.view.isLayoutRequested() || r.mw != r.w || r.h == 0) {
                r.view.measure(MeasureSpec.makeMeasureSpec(r.w, MeasureSpec.EXACTLY),
                        MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED));
                r.h = r.view.getMeasuredHeight();
                r.mw = r.w;
            }
            r.top = y;
            y += Math.round((r.h + gap) * r.reveal);
        }
        total = y + dp(6);
        setMeasuredDimension(w, total + getPaddingTop() + getPaddingBottom());
    }

    private int mx(int x, int w, int cw) {
        return rtl ? cw - x - w : x;
    }

    @Override
    protected void onLayout(boolean changed, int l, int t, int r, int b) {
        int cw = r - l - getPaddingLeft() - getPaddingRight();
        if (root != null) {
            int rx = mx(0, rootS(), cw) + getPaddingLeft();
            root.layout(rx, getPaddingTop(), rx + rootS(), getPaddingTop() + rootS());
            int ps = pulseView.getMeasuredWidth();
            int px = rx + rootS() / 2 - ps / 2;
            int py = getPaddingTop() + rootS() / 2 - ps / 2;
            pulseView.layout(px, py, px + ps, py + ps);
            rootCx = rx - getPaddingLeft() + rootS() / 2;
            rootCy = rootS() / 2;
        }
        float dir = rtl ? 1f : -1f;
        for (Row row : rows) {
            int vx = mx(row.x, row.w, cw) + getPaddingLeft();
            int vy = row.top + getPaddingTop();
            row.view.layout(vx, vy, vx + row.w, vy + row.h);
            float a = TreeKit.ease(TreeKit.c01(row.reveal * 1.5f - 0.2f));
            row.view.setAlpha(a);
            row.view.setTranslationX(dir * dp(20) * (1f - a));
            float sc = 0.96f + 0.04f * a;
            row.view.setScaleX(sc);
            row.view.setScaleY(sc);
            row.view.setPivotX(rtl ? row.w : 0);
            row.view.setPivotY(row.h / 2f);
            row.view.setVisibility(a <= 0.002f ? INVISIBLE : VISIBLE);
        }
    }

    private float xx(float x, int cw) {
        return rtl ? cw - x : x;
    }

    private void link(Canvas cv, int cw, float sx, float ay, float ex, float cy, float prog, float alpha, boolean isLit) {
        if (prog <= 0f) return;
        float rad = Math.min(dp(14), Math.max(1f, cy - ay));
        float dir = 1f;
        path.reset();
        path.moveTo(xx(sx, cw), ay);
        path.lineTo(xx(sx, cw), cy - rad);
        path.quadTo(xx(sx, cw), cy, xx(sx + dir * rad, cw), cy);
        path.lineTo(xx(ex, cw), cy);
        Path p = path;
        if (prog < 1f) {
            pm.setPath(path, false);
            seg.reset();
            pm.getSegment(0, pm.getLength() * prog, seg, true);
            p = seg;
        }
        if (isLit) {
            glow.setAlpha(Math.round(55 * alpha));
            cv.drawPath(p, glow);
            flow.setAlpha(Math.round(255 * alpha));
            flow.setPathEffect(new DashPathEffect(new float[]{dp(5), dp(11)}, -ticker * dp(16)));
            cv.drawPath(p, flow);
        } else {
            line.setAlpha(Math.round(95 * alpha));
            cv.drawPath(p, line);
        }
    }

    @Override
    protected void dispatchDraw(Canvas cv) {
        int cw = getWidth() - getPaddingLeft() - getPaddingRight();
        cv.save();
        cv.translate(getPaddingLeft(), getPaddingTop());
        float anchorTop = root != null ? rootS() : 0;
        for (int i = 0; i < rows.size(); i++) {
            Row r = rows.get(i);
            float prog = TreeKit.ease(TreeKit.c01(r.reveal * 1.2f));
            if (prog <= 0f) continue;
            float alpha = TreeKit.c01(r.reveal * 1.5f);
            Row p = null;
            boolean sibling = false;
            for (int j = i - 1; j >= 0; j--) {
                Row q = rows.get(j);
                if (q.depth == r.depth) {
                    p = q;
                    sibling = true;
                    break;
                }
                if (q.depth < r.depth) {
                    p = q;
                    break;
                }
            }
            float ay;
            if (p == null) ay = anchorTop;
            else if (sibling) ay = p.top + p.h / 2f;
            else ay = p.top + p.h - dp(2);
            float cy = r.top + r.h / 2f;
            int d = Math.min(r.depth, 5);
            link(cv, cw, spineX(d), ay, edge(d), cy, prog, alpha, r.key.equals(lit));
        }
        cv.restore();
        super.dispatchDraw(cv);
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        kick();
    }

    @Override
    protected void onDetachedFromWindow() {
        stopFlow();
        removeCallbacks(step);
        ticking = false;
        super.onDetachedFromWindow();
    }
}
