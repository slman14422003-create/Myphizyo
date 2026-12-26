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
import android.view.animation.OvershootInterpolator;

import androidx.core.graphics.ColorUtils;

/**
 * Splash mark, "range of motion" version: a person inside a round badge whose arm sweeps up through a
 * shoulder joint, with a dashed guide arc and a soft sector showing the range covered.
 * One timeline (t = 0..1) drives everything:
 * halo + badge (0-0.30) -> head pops in (0.14-0.32) -> body draws (0.18-0.52)
 * -> joint ring and dashed range arc (0.40-0.62) -> arm sweeps up (0.52-0.88) -> ring pulse (0.84-1).
 * After the reveal the arm keeps moving gently through a small part of the range and the halo breathes.
 * Colours follow the theme; the badge is lighter in light mode.
 */
public class SplashMarkView extends View {
    private static final float V = 108f;
    private static final float SX = 54f, SY = 47f;      // shoulder joint
    private static final float ARM = 25f;               // arm length = range arc radius
    private static final float A_REST = 72f;            // arm pointing down-right (degrees, clockwise from 3 o'clock)
    private static final float A_UP = -52f;             // arm raised up-right
    private static final float IDLE_SWING = 16f;        // degrees the arm drifts back and forth when settled

    private final Paint badge = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint rim = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint halo = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint limbGlow = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint limb = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint head = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint sector = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint guide = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint joint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint jointRing = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint dot = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint dotGlow = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint ring = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF arcOval = new RectF(SX - ARM, SY - ARM, SX + ARM, SY + ARM);

    private final Path[] body = new Path[3];
    private final PathMeasure[] bodyPm = new PathMeasure[3];
    private final Path seg = new Path();
    private final Path guidePath = new Path();
    private final Path guideSeg = new Path();
    private final PathMeasure gpm;
    private final float glen;

    private final DecelerateInterpolator decel = new DecelerateInterpolator(1.6f);
    private final DecelerateInterpolator softDecel = new DecelerateInterpolator(2.2f);
    private final OvershootInterpolator pop = new OvershootInterpolator(2.2f);

    private int accent = 0xFF0F766E;
    private int badgeTop, badgeBottom, lineStart, dotColor;

    private float t = 0f;
    private float idle = 0f;
    private ValueAnimator reveal, idleAnim;

    public SplashMarkView(Context c) {
        this(c, null);
    }

    public SplashMarkView(Context c, AttributeSet a) {
        super(c, a);
        // left arm + torso, then the two legs
        body[0] = new Path();
        body[0].moveTo(40f, 67f);
        body[0].quadTo(46f, 56f, SX, SY);
        body[0].lineTo(54f, 73f);
        body[1] = new Path();
        body[1].moveTo(54f, 73f);
        body[1].quadTo(52f, 85f, 45f, 94f);
        body[2] = new Path();
        body[2].moveTo(54f, 73f);
        body[2].quadTo(56f, 85f, 63f, 94f);
        for (int i = 0; i < body.length; i++) bodyPm[i] = new PathMeasure(body[i], false);

        guidePath.addArc(arcOval, A_REST, A_UP - A_REST);
        gpm = new PathMeasure(guidePath, false);
        glen = gpm.getLength();

        rim.setStyle(Paint.Style.STROKE);
        rim.setStrokeWidth(1.2f);
        for (Paint p : new Paint[]{limbGlow, limb, ring, jointRing, guide}) {
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeCap(Paint.Cap.ROUND);
            p.setStrokeJoin(Paint.Join.ROUND);
        }
        limbGlow.setStrokeWidth(11f);
        limb.setStrokeWidth(6f);
        guide.setStrokeWidth(1.8f);
        guide.setPathEffect(new DashPathEffect(new float[]{2.2f, 3.4f}, 0f));
        ring.setStrokeWidth(1.8f);
        jointRing.setStrokeWidth(1.6f);
        sector.setStyle(Paint.Style.FILL);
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
        badgeTop = ColorUtils.blendARGB(accent, Color.BLACK, dark ? 0.86f : 0.62f);
        badgeBottom = ColorUtils.blendARGB(accent, Color.BLACK, dark ? 0.96f : 0.78f);
        lineStart = ColorUtils.blendARGB(accent, Color.WHITE, 0.38f);
        dotColor = ColorUtils.blendARGB(accent, Color.WHITE, 0.86f);
        rim.setColor(ColorUtils.setAlphaComponent(ColorUtils.blendARGB(accent, Color.WHITE, 0.2f), dark ? 0x99 : 0x66));
        limbGlow.setColor(ColorUtils.setAlphaComponent(accent, dark ? 0x4D : 0x33));
        head.setColor(lineStart);
        sector.setColor(ColorUtils.setAlphaComponent(ColorUtils.blendARGB(accent, Color.WHITE, 0.25f), 0x30));
        guide.setColor(ColorUtils.blendARGB(accent, Color.WHITE, 0.55f));
        joint.setColor(dotColor);
        jointRing.setColor(ColorUtils.blendARGB(accent, Color.WHITE, 0.45f));
        dot.setColor(dotColor);
        ring.setColor(ColorUtils.blendARGB(accent, Color.WHITE, 0.3f));
    }

    private void rebuildShaders() {
        badge.setShader(new LinearGradient(6, 6, 102, 102, badgeTop, badgeBottom, Shader.TileMode.CLAMP));
        limb.setShader(new LinearGradient(0, 20, 0, 96, lineStart, accent, Shader.TileMode.CLAMP));
        halo.setShader(new RadialGradient(54, 54, 52, ColorUtils.setAlphaComponent(accent, night() ? 0x70 : 0x55),
                ColorUtils.setAlphaComponent(accent, 0), Shader.TileMode.CLAMP));
        dotGlow.setShader(new RadialGradient(0, 0, 14, ColorUtils.setAlphaComponent(dotColor, 0x90),
                ColorUtils.setAlphaComponent(dotColor, 0), Shader.TileMode.CLAMP));
    }

    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) {
        rebuildShaders();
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
        if (Perf.ON) Perf.hook(reveal, "SplashMarkView:172");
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
            }
        });
        reveal.start();
    }

    private void startIdle() {
        idleAnim = ValueAnimator.ofFloat(0f, 1f);
        if (Perf.ON) Perf.hook(idleAnim, "SplashMarkView:199");
        idleAnim.setDuration(MotionTokens.DUR_IDLE);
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
        float bs = (0.6f + 0.4f * bp) * (settled ? 1f + 0.02f * wave : 1f);
        int badgeAlpha = (int) (255 * clamp(bp * 1.4f));
        badge.setAlpha(badgeAlpha);
        rim.setAlpha((int) (102 * clamp(bp * 1.4f)));
        c.save();
        c.scale(bs, bs, 54, 54);
        c.drawCircle(54, 54, 46, badge);
        c.drawCircle(54, 54, 46, rim);

        // range of motion: dashed arc first, then the arm sweeps through it
        float gp = softDecel.getInterpolation(clamp((t - 0.40f) / 0.22f));
        float ap = decel.getInterpolation(clamp((t - 0.52f) / 0.36f));
        float angle = A_REST + (A_UP - A_REST) * ap;
        if (settled) angle = A_UP + IDLE_SWING * wave;

        if (ap > 0f || settled) {
            sector.setAlpha((int) (0x30 * clamp(ap * 2f + (settled ? 1f : 0f))));
            c.drawArc(arcOval, angle, A_REST - angle, true, sector);
        }
        if (gp > 0f) {
            guideSeg.reset();
            gpm.getSegment(0, glen * gp, guideSeg, true);
            guide.setAlpha((int) (120 * clamp(gp * 1.5f)));
            c.drawPath(guideSeg, guide);
        }

        // body
        float lp = decel.getInterpolation(clamp((t - 0.18f) / 0.34f));
        float glow = settled ? 0.8f + 0.2f * wave : 1f;
        limbGlow.setAlpha((int) (0x40 * glow));
        if (lp > 0f) {
            for (int i = 0; i < body.length; i++) {
                seg.reset();
                bodyPm[i].getSegment(0, bodyPm[i].getLength() * lp, seg, true);
                c.drawPath(seg, limbGlow);
                c.drawPath(seg, limb);
            }
        }

        // head
        float hp = clamp((t - 0.14f) / 0.18f);
        if (hp > 0f) {
            float hs = Math.max(pop.getInterpolation(hp), 0.01f);
            c.save();
            c.scale(hs, hs, 54f, 29f);
            c.drawCircle(54f, 29f, 7.6f, head);
            c.restore();
        }

        // moving arm, drawn from the shoulder joint
        float armLen = ARM * lp;
        if (armLen > 0f) {
            double rad = Math.toRadians(angle);
            float tx = SX + armLen * (float) Math.cos(rad);
            float ty = SY + armLen * (float) Math.sin(rad);
            seg.reset();
            seg.moveTo(SX, SY);
            seg.lineTo(tx, ty);
            c.drawPath(seg, limbGlow);
            c.drawPath(seg, limb);

            float jp = clamp((t - 0.40f) / 0.12f);
            if (jp > 0f) {
                jointRing.setAlpha((int) (200 * jp));
                c.drawCircle(SX, SY, 4.8f * jp, jointRing);
                c.drawCircle(SX, SY, 2.1f * jp, joint);
            }

            // glowing hand at the end of the arm
            float de = softDecel.getInterpolation(clamp((t - 0.30f) / 0.30f));
            if (de > 0f) {
                float twinkle = settled ? 1f + 0.08f * wave : 1f;
                float scale = Math.max(de * twinkle, 0.01f);
                c.save();
                c.translate(tx, ty);
                dotGlow.setAlpha((int) (255 * de * (settled ? 0.7f + 0.3f * wave : 1f)));
                c.drawCircle(0, 0, 14f * scale, dotGlow);
                c.drawCircle(0, 0, 3.8f * scale, dot);
                float rp = clamp((t - 0.84f) / 0.16f);
                if (rp > 0f && rp < 1f) {
                    ring.setAlpha((int) (150 * (1f - rp)));
                    c.drawCircle(0, 0, 5f + 13f * decel.getInterpolation(rp), ring);
                }
                c.restore();
            }
        }
        c.restore();
        c.restore();
    }
}
