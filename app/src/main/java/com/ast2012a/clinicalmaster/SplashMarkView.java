package com.ast2012a.clinicalmaster;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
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
 * Splash mark. One timeline (t = 0..1) drives everything so the motion stays coherent:
 * halo + badge (0-0.30) -> pulse line draws (0.18-0.62) -> star grows at the line's end (0.62-0.88)
 * with a single ring pulse (0.62-0.98). The star rotates exactly a quarter turn around its own
 * centre and lands at 0 deg, so the idle twinkle starts from the same pose. Colours follow the theme.
 */
public class SplashMarkView extends View {
    private static final float V = 108f;
    private static final float STAR_X = 72f, STAR_Y = 36f;
    private static final float STAR_ARM = 8f;

    private final Paint badge = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint rim = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint halo = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint lineGlow = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint head = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint star = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint starGlow = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint ring = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF(6, 6, 102, 102);

    private final Path pulse = new Path();
    private final Path seg = new Path();
    private final PathMeasure pm;
    private final float len;
    private final float[] pos = new float[2];

    private final DecelerateInterpolator decel = new DecelerateInterpolator(1.6f);
    private final DecelerateInterpolator softDecel = new DecelerateInterpolator(2.2f);

    private int accent = 0xFFD97757;
    private int badgeTop, badgeBottom, lineStart, starColor;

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
        pulse.lineTo(83, 57);
        pm = new PathMeasure(pulse, false);
        len = pm.getLength();

        rim.setStyle(Paint.Style.STROKE);
        rim.setStrokeWidth(1.2f);

        for (Paint p : new Paint[]{lineGlow, line, star, ring}) {
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeCap(Paint.Cap.ROUND);
            p.setStrokeJoin(Paint.Join.ROUND);
        }
        lineGlow.setStrokeWidth(11f);
        line.setStrokeWidth(6.4f);
        star.setStrokeWidth(3.2f);
        ring.setStrokeWidth(1.8f);
        applyColors();
    }

    /** Re-tints the whole mark from the theme's primary colour. */
    public void setAccent(int primary) {
        accent = primary | 0xFF000000;
        applyColors();
        rebuildShaders();
        invalidate();
    }

    private void applyColors() {
        badgeTop = ColorUtils.blendARGB(accent, Color.BLACK, 0.80f);
        badgeBottom = ColorUtils.blendARGB(accent, Color.BLACK, 0.92f);
        lineStart = ColorUtils.blendARGB(accent, Color.WHITE, 0.38f);
        starColor = ColorUtils.blendARGB(accent, Color.WHITE, 0.86f);
        rim.setColor(ColorUtils.setAlphaComponent(ColorUtils.blendARGB(accent, Color.WHITE, 0.2f), 0x66));
        lineGlow.setColor(ColorUtils.setAlphaComponent(accent, 0x33));
        star.setColor(starColor);
        ring.setColor(ColorUtils.blendARGB(accent, Color.WHITE, 0.3f));
        head.setColor(starColor);
    }

    private void rebuildShaders() {
        badge.setShader(new LinearGradient(6, 6, 102, 102, badgeTop, badgeBottom, Shader.TileMode.CLAMP));
        line.setShader(new LinearGradient(25, 0, 83, 0, lineStart, accent, Shader.TileMode.CLAMP));
        halo.setShader(new RadialGradient(54, 54, 52, ColorUtils.setAlphaComponent(accent, 0x55),
                ColorUtils.setAlphaComponent(accent, 0), Shader.TileMode.CLAMP));
        starGlow.setShader(new RadialGradient(STAR_X, STAR_Y, 16, ColorUtils.setAlphaComponent(starColor, 0x90),
                ColorUtils.setAlphaComponent(starColor, 0), Shader.TileMode.CLAMP));
    }

    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) {
        rebuildShaders();
    }

    public void setOnRevealEnd(Runnable r) {
        onRevealEnd = r;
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
        idleAnim.setDuration(3200);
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

        // soft, symmetric idle: 0..1..0 over one loop
        float wave = 0.5f - 0.5f * (float) Math.cos(idle * Math.PI * 2);

        float haloP = clamp(t / 0.35f);
        halo.setAlpha((int) (255 * haloP));
        c.drawCircle(54, 54, 52, halo);

        float bp = softDecel.getInterpolation(clamp(t / 0.30f));
        float bs = 0.6f + 0.4f * bp;
        badge.setAlpha((int) (255 * clamp(bp * 1.4f)));
        c.save();
        c.scale(bs, bs, 54, 54);
        c.drawRoundRect(rect, 28, 28, badge);
        rim.setAlpha((int) (102 * clamp(bp * 1.4f)));
        c.drawRoundRect(rect, 28, 28, rim);

        float lp = decel.getInterpolation(clamp((t - 0.18f) / 0.44f));
        if (lp > 0f) {
            seg.reset();
            pm.getSegment(0, len * lp, seg, true);
            float glow = t >= 1f ? 0.8f + 0.2f * wave : 1f;
            lineGlow.setAlpha((int) (0x40 * glow));
            c.drawPath(seg, lineGlow);
            c.drawPath(seg, line);
            if (lp < 1f) {
                pm.getPosTan(len * lp, pos, null);
                head.setAlpha(255);
                c.drawCircle(pos[0], pos[1], 3.4f, head);
            }
        }

        float sp = clamp((t - 0.62f) / 0.26f);
        if (sp > 0f) {
            float e = softDecel.getInterpolation(sp);
            float twinkle = t >= 1f ? 1f + 0.07f * wave : 1f;
            float scale = e * twinkle;
            float rot = (1f - e) * -90f;
            starGlow.setAlpha((int) (255 * e * (t >= 1f ? 0.7f + 0.3f * wave : 1f)));
            c.drawCircle(STAR_X, STAR_Y, 16f * Math.max(scale, 0.01f), starGlow);
            c.save();
            c.translate(STAR_X, STAR_Y);
            c.rotate(rot);
            c.scale(scale, scale);
            float d = STAR_ARM * 0.62f;
            c.drawLine(0, -STAR_ARM, 0, STAR_ARM, star);
            c.drawLine(-STAR_ARM, 0, STAR_ARM, 0, star);
            c.drawLine(-d, -d, d, d, star);
            c.drawLine(d, -d, -d, d, star);
            c.restore();
        }

        float rp = clamp((t - 0.62f) / 0.36f);
        if (rp > 0f && rp < 1f) {
            ring.setAlpha((int) (150 * (1f - rp)));
            c.drawCircle(STAR_X, STAR_Y, 6f + 30f * decel.getInterpolation(rp), ring);
        }
        c.restore();
        c.restore();
    }
}
