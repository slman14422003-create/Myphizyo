package com.ast2012a.clinicalmaster;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.DashPathEffect;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PathMeasure;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.util.AttributeSet;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.LinearInterpolator;

import androidx.core.graphics.ColorUtils;

/**
 * Splash mark, "range of motion" version. One timeline (t = 0..1) drives everything:
 * halo + badge (0-0.30) -> pulse line draws and bends into a quarter arc (0.18-0.66)
 * -> dashed guide arc shows the remaining range (0.56-0.80) -> glowing joint dot lands at the end of
 * the line (0.64-0.88) with one ring pulse (0.66-0.98). After the reveal the whole mark breathes
 * slowly (scale and halo only). Colours follow the theme; the badge is lighter in light mode.
 */
public class SplashMarkView extends View {
    private static final float V = 108f;
    private static final float END_X = 90f, END_Y = 39f;
    private static final float DOT_R = 4.2f;

    private final Paint badge = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint rim = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint halo = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint lineGlow = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint head = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint guide = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint dot = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint dotGlow = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint ring = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF(6, 6, 102, 102);
    private final RectF arcOval = new RectF(54, 21, 90, 57);

    private final Path pulse = new Path();
    private final Path seg = new Path();
    private final PathMeasure pm;
    private final float len;
    private final Path guidePath = new Path();
    private final Path guideSeg = new Path();
    private final PathMeasure gpm;
    private final float glen;
    private final float[] pos = new float[2];

    private final DecelerateInterpolator decel = new DecelerateInterpolator(1.6f);
    private final DecelerateInterpolator softDecel = new DecelerateInterpolator(2.2f);

    private int accent = 0xFF0F766E;
    private int badgeTop, badgeBottom, lineStart, dotColor;

    private float t = 0f;
    private float idle = 0f;
    private ValueAnimator reveal, idleAnim;
    private Runnable onRevealEnd;

    public SplashMarkView(Context c) {
        this(c, null);
    }

    public SplashMarkView(Context c, AttributeSet a) {
        super(c, a);
        pulse.moveTo(25, 57);
        pulse.lineTo(38, 57);
        pulse.lineTo(45, 41);
        pulse.lineTo(55, 73);
        pulse.lineTo(62, 50);
        pulse.lineTo(67, 57);
        pulse.lineTo(72, 57);
        pulse.arcTo(arcOval, 90f, -90f, false);
        pm = new PathMeasure(pulse, false);
        len = pm.getLength();

        guidePath.addArc(arcOval, 0f, -90f);
        gpm = new PathMeasure(guidePath, false);
        glen = gpm.getLength();

        rim.setStyle(Paint.Style.STROKE);
        rim.setStrokeWidth(1.2f);

        for (Paint p : new Paint[]{lineGlow, line, ring}) {
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeCap(Paint.Cap.ROUND);
            p.setStrokeJoin(Paint.Join.ROUND);
        }
        guide.setStyle(Paint.Style.STROKE);
        guide.setStrokeWidth(1.8f);
        guide.setPathEffect(new DashPathEffect(new float[]{2.2f, 3.4f}, 0f));
        lineGlow.setStrokeWidth(11f);
        line.setStrokeWidth(6.4f);
        ring.setStrokeWidth(1.8f);
        applyColors();
    }

    private boolean night() {
        return (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                == Configuration.UI_MODE_NIGHT_YES;
    }

    /** Re-tints the whole mark from the theme's primary colour. */
    public void setAccent(int primary) {
        accent = primary | 0xFF000000;
        applyColors();
        rebuildShaders();
        invalidate();
    }

    private void applyColors() {
        boolean dark = night();
        badgeTop = ColorUtils.blendARGB(accent, Color.BLACK, dark ? 0.80f : 0.62f);
        badgeBottom = ColorUtils.blendARGB(accent, Color.BLACK, dark ? 0.92f : 0.78f);
        lineStart = ColorUtils.blendARGB(accent, Color.WHITE, 0.38f);
        dotColor = ColorUtils.blendARGB(accent, Color.WHITE, 0.86f);
        rim.setColor(ColorUtils.setAlphaComponent(ColorUtils.blendARGB(accent, Color.WHITE, 0.2f), 0x66));
        lineGlow.setColor(ColorUtils.setAlphaComponent(accent, 0x33));
        guide.setColor(ColorUtils.blendARGB(accent, Color.WHITE, 0.55f));
        dot.setColor(dotColor);
        ring.setColor(ColorUtils.blendARGB(accent, Color.WHITE, 0.3f));
        head.setColor(dotColor);
    }

    private void rebuildShaders() {
        badge.setShader(new LinearGradient(6, 6, 102, 102, badgeTop, badgeBottom, Shader.TileMode.CLAMP));
        line.setShader(new LinearGradient(25, 0, END_X, 0, lineStart, accent, Shader.TileMode.CLAMP));
        halo.setShader(new RadialGradient(54, 54, 52, ColorUtils.setAlphaComponent(accent, 0x55),
                ColorUtils.setAlphaComponent(accent, 0), Shader.TileMode.CLAMP));
        dotGlow.setShader(new RadialGradient(END_X, END_Y, 14, ColorUtils.setAlphaComponent(dotColor, 0x90),
                ColorUtils.setAlphaComponent(dotColor, 0), Shader.TileMode.CLAMP));
    }

    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) {
        rebuildShaders();
    }

    public void setOnRevealEnd(Runnable r) {
        onRevealEnd = r;
    }

    /** Draws the finished mark with no animation (reduce motion): no timeline, no idle loop. */
    public void showStatic() {
        stop();
        t = 1f;
        idle = 0f;
        invalidate();
    }

    public void play(long durationMs) {
        stop();
        t = 0f;
        reveal = ValueAnimator.ofFloat(0f, 1f);
        reveal.setDuration(durationMs);
        reveal.setInterpolator(new LinearInterpolator());
        reveal.addUpdateListener(a -> {
            t = (Float) a.getAnimatedValue();
            invalidate();
        });
        reveal.addListener(new AnimatorListenerAdapter() {
            private boolean cancelled;

            @Override
            public void onAnimationCancel(Animator animation) {
                cancelled = true;
            }

            @Override
            public void onAnimationEnd(Animator animation) {
                t = 1f;
                invalidate();
                if (cancelled) return;
                startIdle();
                if (onRevealEnd != null) onRevealEnd.run();
            }
        });
        reveal.start();
    }

    private void startIdle() {
        idleAnim = ValueAnimator.ofFloat(0f, 1f);
        idleAnim.setDuration(2600);
        idleAnim.setRepeatCount(ValueAnimator.INFINITE);
        idleAnim.setInterpolator(new LinearInterpolator());
        idleAnim.addUpdateListener(a -> {
            idle = (Float) a.getAnimatedValue();
            invalidate();
        });
        idleAnim.start();
    }

    public void stop() {
        if (reveal != null) reveal.cancel();
        if (idleAnim != null) idleAnim.cancel();
        reveal = null;
        idleAnim = null;
    }

    @Override
    protected void onDetachedFromWindow() {
        stop();
        super.onDetachedFromWindow();
    }

    private static float clamp(float v) {
        return v < 0f ? 0f : (v > 1f ? 1f : v);
    }

    @Override
    protected void onDraw(Canvas c) {
        float s = Math.min(getWidth(), getHeight()) / V;
        c.save();
        c.scale(s, s);

        // soft, symmetric idle: 0..1..0 over one loop (stays 0 in the static, reduce-motion mode)
        float wave = 0.5f - 0.5f * (float) Math.cos(idle * Math.PI * 2);
        boolean settled = t >= 1f;

        float haloP = clamp(t / 0.35f);
        halo.setAlpha((int) (255 * haloP * (settled ? 0.85f + 0.15f * wave : 1f)));
        c.drawCircle(54, 54, 52, halo);

        float bp = softDecel.getInterpolation(clamp(t / 0.30f));
        float bs = (0.6f + 0.4f * bp) * (settled ? 1f + 0.025f * wave : 1f);
        badge.setAlpha((int) (255 * clamp(bp * 1.4f)));
        c.save();
        c.scale(bs, bs, 54, 54);
        c.drawRoundRect(rect, 28, 28, badge);
        rim.setAlpha((int) (102 * clamp(bp * 1.4f)));
        c.drawRoundRect(rect, 28, 28, rim);

        float lp = decel.getInterpolation(clamp((t - 0.18f) / 0.48f));
        if (lp > 0f) {
            seg.reset();
            pm.getSegment(0, len * lp, seg, true);
            float glow = settled ? 0.8f + 0.2f * wave : 1f;
            lineGlow.setAlpha((int) (0x40 * glow));
            c.drawPath(seg, lineGlow);
            c.drawPath(seg, line);
            if (lp < 1f) {
                pm.getPosTan(len * lp, pos, null);
                head.setAlpha(255);
                c.drawCircle(pos[0], pos[1], 3.4f, head);
            }
        }

        float gp = softDecel.getInterpolation(clamp((t - 0.56f) / 0.24f));
        if (gp > 0f) {
            guideSeg.reset();
            gpm.getSegment(0, glen * gp, guideSeg, true);
            guide.setAlpha((int) (110 * clamp(gp * 1.5f)));
            c.drawPath(guideSeg, guide);
        }

        float dp = clamp((t - 0.64f) / 0.24f);
        if (dp > 0f) {
            float e = softDecel.getInterpolation(dp);
            float twinkle = settled ? 1f + 0.08f * wave : 1f;
            float scale = Math.max(e * twinkle, 0.01f);
            dotGlow.setAlpha((int) (255 * e * (settled ? 0.7f + 0.3f * wave : 1f)));
            c.drawCircle(END_X, END_Y, 14f * scale, dotGlow);
            dot.setAlpha(255);
            c.drawCircle(END_X, END_Y, DOT_R * scale, dot);
        }

        float rp = clamp((t - 0.66f) / 0.32f);
        if (rp > 0f && rp < 1f) {
            ring.setAlpha((int) (150 * (1f - rp)));
            c.drawCircle(END_X, END_Y, 5f + 13f * decel.getInterpolation(rp), ring);
        }
        c.restore();
        c.restore();
    }
}
