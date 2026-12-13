package com.ast2012a.clinicalmaster;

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
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.view.animation.OvershootInterpolator;
import android.widget.AdapterView;
import android.widget.CompoundButton;
import android.widget.ImageView;

final class TapFx {
    static final long MAX_TAP_MS = 600L;
    private static final long RIPPLE_MS = 480L;
    private static final float MAX_AREA = 0.6f;
    private static final int ICON_MAX_DP = 44;
    private static final int SMALL_BOX_DP = 72;

    private static int cachedKey = -1;
    private static int cachedColor;

    private TapFx() {}

    static View find(View root, float rx, float ry) {
        View hit = PressFx.deepest(root, Math.round(rx), Math.round(ry), new int[2]);
        long rootArea = (long) root.getWidth() * root.getHeight();
        View c = hit;
        while (c != null) {
            if (usable(c, rootArea)) return c;
            if (c == root) break;
            ViewParent p = c.getParent();
            if (p instanceof AdapterView && ((AdapterView<?>) p).getOnItemClickListener() != null
                    && rowSized(c, rootArea)) {
                return c;
            }
            c = p instanceof View ? (View) p : null;
        }
        return null;
    }

    private static boolean rowSized(View v, long rootArea) {
        long area = (long) v.getWidth() * v.getHeight();
        return area > 0 && (rootArea <= 0 || area <= rootArea * MAX_AREA);
    }

    private static boolean usable(View v, long rootArea) {
        if (!v.isClickable() || !v.isEnabled()) return false;
        if (v.getId() == android.R.id.content) return false;
        if (PressFx.blocked(v)) return false;
        long area = (long) v.getWidth() * v.getHeight();
        if (area <= 0) return false;
        return rootArea <= 0 || area <= rootArea * MAX_AREA;
    }

    static void play(View target, View decor, float rawX, float rawY) {
        Context c = target.getContext();
        if (!Motion.animationsEnabled(c) || !target.isShown()) return;
        if (decor.getWidth() <= 0 || decor.getHeight() <= 0) return;
        int[] t = new int[2];
        int[] d = new int[2];
        target.getLocationOnScreen(t);
        decor.getLocationOnScreen(d);
        float left = t[0] - d[0];
        float top = t[1] - d[1];
        RectF rect = new RectF(left, top, left + target.getWidth(), top + target.getHeight());
        float cx = Math.max(rect.left, Math.min(rect.right, rawX - d[0]));
        float cy = Math.max(rect.top, Math.min(rect.bottom, rawY - d[1]));
        float density = c.getResources().getDisplayMetrics().density;
        float minSide = Math.min(rect.width(), rect.height());
        float corner = minSide <= 60f * density ? minSide / 2f : 16f * density;
        boolean nativeRipple = target.getBackground() instanceof RippleDrawable;
        final Ripple r = new Ripple(rect, cx, cy, corner, color(c), nativeRipple ? 0.16f : 0.26f, density);
        r.setBounds(0, 0, decor.getWidth(), decor.getHeight());
        decor.getOverlay().add(r);
        r.start(() -> decor.getOverlay().remove(r));
        target.performHapticFeedback(target instanceof CompoundButton
                ? HapticFeedbackConstants.CLOCK_TICK : HapticFeedbackConstants.CONTEXT_CLICK);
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

    private static boolean insideNav(View v) {
        ViewParent p = v.getParent();
        while (p instanceof View) {
            if (p instanceof FloatingNavBar) return true;
            p = p.getParent();
        }
        return v instanceof FloatingNavBar;
    }

    private static void pops(View target, float density) {
        if (insideNav(target)) return;
        if (target instanceof CompoundButton) {
            pop(target, 1.18f);
            return;
        }
        if (target instanceof ImageView) {
            pop(target, 0.82f);
            return;
        }
        if (!(target instanceof ViewGroup)) return;
        CompoundButton cb = firstOf((ViewGroup) target, CompoundButton.class, 0, 0f);
        if (cb != null) {
            pop(cb, 1.22f);
            return;
        }
        float small = SMALL_BOX_DP * density;
        boolean smallBox = target.getWidth() <= small && target.getHeight() <= small;
        ImageView icon = firstOf((ViewGroup) target, ImageView.class, 0, ICON_MAX_DP * density);
        if (icon != null && (smallBox || icon.getWidth() <= ICON_MAX_DP * density)) pop(icon, 0.8f);
    }

    private static <T extends View> T firstOf(ViewGroup g, Class<T> type, int depth, float maxSize) {
        if (depth > 3) return null;
        for (int i = 0; i < g.getChildCount(); i++) {
            View c = g.getChildAt(i);
            if (c.getVisibility() != View.VISIBLE) continue;
            if (type.isInstance(c) && (maxSize <= 0f
                    || (c.getWidth() <= maxSize && c.getHeight() <= maxSize && c.getWidth() > 0))) {
                if (type == ImageView.class && c instanceof CompoundButton) continue;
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
                        .setDuration(340L)
                        .setInterpolator(new OvershootInterpolator(2.6f))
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
        private final Paint ring = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final int color;
        private float f;

        Ripple(RectF rect, float cx, float cy, float corner, int color, float baseAlpha, float density) {
            this.cx = cx;
            this.cy = cy;
            this.color = color;
            this.baseAlpha = baseAlpha;
            clip.addRoundRect(rect, corner, corner, Path.Direction.CW);
            float dx = Math.max(cx - rect.left, rect.right - cx);
            float dy = Math.max(cy - rect.top, rect.bottom - cy);
            maxR = (float) Math.hypot(dx, dy) + 2f * density;
            fill.setStyle(Paint.Style.FILL);
            ring.setStyle(Paint.Style.STROKE);
            ring.setStrokeWidth(1.6f * density);
        }

        void start(final Runnable end) {
            ValueAnimator a = ValueAnimator.ofFloat(0f, 1f);
            a.setDuration(RIPPLE_MS);
            a.addUpdateListener(x -> {
                f = (float) x.getAnimatedValue();
                invalidateSelf();
            });
            a.addListener(new android.animation.AnimatorListenerAdapter() {
                @Override
                public void onAnimationEnd(android.animation.Animator animation) {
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
            ring.setColor(color);
            ring.setAlpha(Math.min(255, Math.round(alpha * 1.6f)));
            canvas.drawCircle(cx, cy, r, ring);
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
