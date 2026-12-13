package com.ast2012a.clinicalmaster;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.RippleDrawable;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.view.animation.OvershootInterpolator;
import android.widget.AdapterView;
import android.widget.CompoundButton;
import android.widget.ImageView;

final class TapFx {
    static final long MAX_TAP_MS = 600L;
    private static final long RIPPLE_MS = 380L;
    private static final long MIN_GAP_MS = 80L;
    private static final float MAX_AREA = 0.35f;
    private static final int ICON_MAX_DP = 44;

    private static int cachedKey = -1;
    private static int cachedColor;
    private static long last;

    private TapFx() {}

    static View from(View hit, View root) {
        long rootArea = (long) root.getWidth() * root.getHeight();
        View c = hit;
        while (c != null) {
            if (c instanceof FloatingNavBar) return null;
            if (usable(c, rootArea)) return c;
            if (c == root) break;
            ViewParent p = c.getParent();
            if (p instanceof AdapterView && ((AdapterView<?>) p).getOnItemClickListener() != null
                    && sized(c, rootArea)) {
                return c;
            }
            c = p instanceof View ? (View) p : null;
        }
        return null;
    }

    private static boolean usable(View v, long rootArea) {
        if (!v.isClickable() || !v.isEnabled()) return false;
        if (v.getId() == android.R.id.content) return false;
        if (PressFx.blocked(v)) return false;
        return sized(v, rootArea);
    }

    private static boolean sized(View v, long rootArea) {
        long area = (long) v.getWidth() * v.getHeight();
        return area > 0 && (rootArea <= 0 || area <= rootArea * MAX_AREA);
    }

    static void play(View target, float rawX, float rawY) {
        Context c = target.getContext();
        if (!Motion.animationsEnabled(c) || !target.isShown()) return;
        int w = target.getWidth();
        int h = target.getHeight();
        if (w <= 0 || h <= 0) return;
        long now = SystemClock.uptimeMillis();
        if (now - last < MIN_GAP_MS) return;
        last = now;
        int[] t = new int[2];
        target.getLocationOnScreen(t);
        float cx = Math.max(0f, Math.min(w, rawX - t[0]));
        float cy = Math.max(0f, Math.min(h, rawY - t[1]));
        float density = c.getResources().getDisplayMetrics().density;
        float minSide = Math.min(w, h);
        float corner = minSide <= 60f * density ? minSide / 2f : 16f * density;
        boolean nativeRipple = target.getBackground() instanceof RippleDrawable;
        final Ripple r = new Ripple(w, h, cx, cy, corner, color(c), nativeRipple ? 0.12f : 0.2f, density);
        r.setBounds(0, 0, w, h);
        target.getOverlay().add(r);
        r.start(() -> target.getOverlay().remove(r));
        pops(target, density);
    }

    private static int color(Context c) {
        int night = c.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
        int key = ThemePalette.index(c) * 4 + (night == Configuration.UI_MODE_NIGHT_YES ? 1 : 0);
        if (key != cachedKey) {
            try {
                cachedColor = ThemePalette.previewColor(c, ThemePalette.index(c));
            } catch (RuntimeException e) {
                cachedColor = c.getColor(R.color.brand_accent);
            }
            cachedKey = key;
        }
        return cachedColor | 0xFF000000;
    }

    private static void pops(View target, float density) {
        if (!(target instanceof ViewGroup) || target instanceof CompoundButton) return;
        ViewGroup g = (ViewGroup) target;
        CompoundButton cb = firstOf(g, CompoundButton.class, 0, 0f);
        if (cb != null) {
            pop(cb, 1.2f);
            return;
        }
        ImageView icon = firstOf(g, ImageView.class, 0, ICON_MAX_DP * density);
        if (icon != null) pop(icon, 0.82f);
    }

    private static <T extends View> T firstOf(ViewGroup g, Class<T> type, int depth, float maxSize) {
        if (depth > 3) return null;
        for (int i = 0; i < g.getChildCount(); i++) {
            View c = g.getChildAt(i);
            if (c.getVisibility() != View.VISIBLE) continue;
            if (type.isInstance(c) && (maxSize <= 0f
                    || (c.getWidth() > 0 && c.getWidth() <= maxSize && c.getHeight() <= maxSize))) {
                return type.cast(c);
            }
            if (c instanceof ViewGroup) {
                T r = firstOf((ViewGroup) c, type, depth + 1, maxSize);
                if (r != null) return r;
            }
        }
        return null;
    }

    private static void pop(final View v, float peak) {
        v.animate().cancel();
        v.animate()
                .scaleX(peak)
                .scaleY(peak)
                .setStartDelay(0L)
                .setDuration(90L)
                .setInterpolator(MotionTokens.ENTER)
                .setListener(null)
                .withEndAction(() -> v.animate()
                        .scaleX(1f)
                        .scaleY(1f)
                        .setStartDelay(0L)
                        .setDuration(300L)
                        .setInterpolator(new OvershootInterpolator(2.2f))
                        .setListener(null)
                        .start())
                .start();
    }

    private static final class Ripple extends Drawable {
        private final float cx;
        private final float cy;
        private final float maxR;
        private final float baseAlpha;
        private final Path clip = new Path();
        private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final int color;
        private float f;

        Ripple(float w, float h, float cx, float cy, float corner, int color, float baseAlpha, float density) {
            this.cx = cx;
            this.cy = cy;
            this.color = color;
            this.baseAlpha = baseAlpha;
            clip.addRoundRect(new RectF(0f, 0f, w, h), corner, corner, Path.Direction.CW);
            float dx = Math.max(cx, w - cx);
            float dy = Math.max(cy, h - cy);
            maxR = (float) Math.hypot(dx, dy) + 2f * density;
            fill.setStyle(Paint.Style.FILL);
        }

        void start(final Runnable end) {
            ValueAnimator a = ValueAnimator.ofFloat(0f, 1f);
            a.setDuration(RIPPLE_MS);
            a.addUpdateListener(x -> {
                f = (float) x.getAnimatedValue();
                invalidateSelf();
            });
            a.addListener(new AnimatorListenerAdapter() {
                @Override
                public void onAnimationEnd(Animator animation) {
                    end.run();
                }
            });
            a.start();
        }

        @Override
        public void draw(Canvas canvas) {
            float e = MotionTokens.EMPHASIZED_DECELERATE.getInterpolation(f);
            float r = maxR * (0.12f + 0.88f * e);
            float fade = f < 0.3f ? 1f : Math.max(0f, 1f - (f - 0.3f) / 0.7f);
            int alpha = Math.round(255f * baseAlpha * fade);
            if (alpha <= 0) return;
            canvas.save();
            canvas.clipPath(clip);
            fill.setColor(color);
            fill.setAlpha(alpha);
            canvas.drawCircle(cx, cy, r, fill);
            canvas.restore();
        }

        @Override
        public void setAlpha(int alpha) {}

        @Override
        public void setColorFilter(ColorFilter colorFilter) {}

        @Override
        public int getOpacity() {
            return PixelFormat.TRANSLUCENT;
        }
    }
}
