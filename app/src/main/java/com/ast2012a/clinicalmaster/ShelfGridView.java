package com.ast2012a.clinicalmaster;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.util.AttributeSet;
import android.view.View;
import android.view.ViewGroup;

import java.util.ArrayList;
import java.util.List;

public class ShelfGridView extends ViewGroup {
    private final float dens;
    private final List<View> covers = new ArrayList<>();
    private final List<View> titles = new ArrayList<>();
    private final Paint plank = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint top = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint shade = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private LinearGradient plankShader;
    private LinearGradient shadeShader;
    private float enter = 1f;
    private float reveal = 1f;
    private boolean rtl;
    private int cols = 3;
    private int cellW;
    private int coverH;
    private int rowH;
    private int rows;
    private int titleH;
    private ValueAnimator enterAnim;
    private ValueAnimator revealAnim;

    public ShelfGridView(Context c) {
        this(c, null);
    }

    public ShelfGridView(Context c, AttributeSet a) {
        super(c, a);
        dens = c.getResources().getDisplayMetrics().density;
        setWillNotDraw(false);
        setClipChildren(false);
        setClipToPadding(false);
        top.setStyle(Paint.Style.STROKE);
        top.setStrokeWidth(dp(1f));
    }

    private int dp(float v) {
        return Math.round(v * dens);
    }

    void addBook(View cover, View title) {
        covers.add(cover);
        titles.add(title);
        addView(cover);
        addView(title);
    }

    boolean isOpen() {
        return reveal > 0.5f;
    }

    void playEnter() {
        if (!TreeKit.animOn(getContext())) {
            enter = 1f;
            return;
        }
        enter = 0f;
        if (enterAnim != null) enterAnim.cancel();
        enterAnim = ValueAnimator.ofFloat(0f, 1f);
        if (Perf.ON) Perf.hook(enterAnim, "ShelfGridView:75");
        enterAnim.setDuration(MotionTokens.DUR_ENTER_LONG);
        enterAnim.setInterpolator(MotionTokens.ENTER);
        enterAnim.addUpdateListener(v -> {
            enter = (float) v.getAnimatedValue();
            applyState();
            invalidate();
        });
        enterAnim.start();
    }

    void setOpen(boolean open, boolean animate) {
        float to = open ? 1f : 0f;
        if (revealAnim != null) revealAnim.cancel();
        if (!animate || !TreeKit.animOn(getContext())) {
            reveal = to;
            applyState();
            requestLayout();
            return;
        }
        revealAnim = ValueAnimator.ofFloat(reveal, to);
        if (Perf.ON) Perf.hook(revealAnim, "ShelfGridView:95");
        revealAnim.setDuration(MotionTokens.DUR_SLOW);
        revealAnim.setInterpolator(MotionTokens.ENTER);
        revealAnim.addUpdateListener(v -> {
            reveal = (float) v.getAnimatedValue();
            applyState();
            requestLayout();
        });
        revealAnim.start();
    }

    private void applyState() {
        for (int i = 0; i < covers.size(); i++) {
            float a = TreeKit.ease(TreeKit.c01(enter * 1.7f - i * 0.09f)) * TreeKit.c01(reveal * 1.6f - 0.3f);
            View c = covers.get(i);
            View t = titles.get(i);
            int vis = reveal < 0.02f ? INVISIBLE : VISIBLE;
            c.setVisibility(vis);
            t.setVisibility(vis);
            c.setAlpha(a);
            t.setAlpha(a);
            c.setTranslationY(dp(22) * (1f - a));
            t.setTranslationY(dp(22) * (1f - a));
            float s = 0.92f + 0.08f * a;
            c.setScaleX(s);
            c.setScaleY(s);
            c.setPivotX(cellW / 2f);
            c.setPivotY(coverH);
        }
    }

    @Override
    protected void onMeasure(int wSpec, int hSpec) {
        int w = MeasureSpec.getSize(wSpec);
        rtl = getLayoutDirection() == LAYOUT_DIRECTION_RTL;
        int cw = w - getPaddingLeft() - getPaddingRight();
        cols = cw >= dp(760) ? 5 : cw >= dp(520) ? 4 : 3;
        int gap = dp(14);
        cellW = (cw - (cols - 1) * gap) / cols;
        coverH = Math.round(cellW * 4f / 3f);
        titleH = 0;
        for (int i = 0; i < covers.size(); i++) {
            covers.get(i).measure(MeasureSpec.makeMeasureSpec(cellW, MeasureSpec.EXACTLY),
                    MeasureSpec.makeMeasureSpec(coverH, MeasureSpec.EXACTLY));
            titles.get(i).measure(MeasureSpec.makeMeasureSpec(cellW, MeasureSpec.EXACTLY),
                    MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED));
            titleH = Math.max(titleH, titles.get(i).getMeasuredHeight());
        }
        rows = (covers.size() + cols - 1) / cols;
        rowH = coverH + dp(2) + dp(8) + dp(8) + titleH + dp(18);
        int full = rows * rowH;
        setMeasuredDimension(w, Math.round(full * reveal) + getPaddingTop() + getPaddingBottom());
    }

    @Override
    protected void onLayout(boolean changed, int l, int t, int r, int b) {
        int cw = r - l - getPaddingLeft() - getPaddingRight();
        int gap = dp(14);
        for (int i = 0; i < covers.size(); i++) {
            int row = i / cols;
            int col = i % cols;
            int x = col * (cellW + gap);
            if (rtl) x = cw - x - cellW;
            x += getPaddingLeft();
            int y = row * rowH + getPaddingTop();
            covers.get(i).layout(x, y, x + cellW, y + coverH);
            int ty = y + coverH + dp(2) + dp(8) + dp(8);
            titles.get(i).layout(x, ty, x + cellW, ty + titles.get(i).getMeasuredHeight());
        }
        applyState();
    }

    @Override
    protected void dispatchDraw(Canvas cv) {
        if (!covers.isEmpty() && reveal > 0.02f) {
            int primary = Ui.attr(getContext(), R.attr.cmPrimary);
            int surface = Ui.attr(getContext(), R.attr.cmSurface2);
            int cw = getWidth() - getPaddingLeft() - getPaddingRight();
            float pe = TreeKit.ease(TreeKit.c01(enter * 1.3f)) * TreeKit.c01(reveal * 1.6f - 0.3f);
            if (plankShader == null) {
                plankShader = new LinearGradient(0, 0, 0, dp(8),
                        new int[]{(primary & 0x00FFFFFF) | 0x55000000, surface, (surface & 0x00FFFFFF) | 0xCC000000},
                        null, Shader.TileMode.CLAMP);
                shadeShader = new LinearGradient(0, 0, 0, dp(8), 0x38000000, 0x00000000, Shader.TileMode.CLAMP);
                plank.setShader(plankShader);
                shade.setShader(shadeShader);
                top.setColor((primary & 0x00FFFFFF) | 0x80000000);
            }
            for (int row = 0; row < rows; row++) {
                float y = getPaddingTop() + row * rowH + coverH + dp(2);
                float len = cw * pe;
                float x0 = rtl ? getPaddingLeft() + cw - len : getPaddingLeft();
                rect.set(x0 - dp(4), 0, x0 + len + dp(4), dp(8));
                cv.save();
                cv.translate(0, y);
                cv.drawRoundRect(rect, dp(4), dp(4), plank);
                cv.drawLine(rect.left + dp(4), dp(0.5f), rect.right - dp(4), dp(0.5f), top);
                cv.save();
                cv.translate(0, dp(8));
                cv.drawRect(rect.left + dp(6), 0, rect.right - dp(6), dp(8), shade);
                cv.restore();
                cv.restore();
            }
        }
        super.dispatchDraw(cv);
    }

    @Override
    protected void onDetachedFromWindow() {
        if (enterAnim != null) enterAnim.cancel();
        if (revealAnim != null) revealAnim.cancel();
        super.onDetachedFromWindow();
    }
}
