package com.ast2012a.clinicalmaster;

import android.animation.Animator;
import android.animation.TimeInterpolator;
import android.view.View;

import androidx.dynamicanimation.animation.DynamicAnimation;
import androidx.dynamicanimation.animation.FloatValueHolder;
import androidx.dynamicanimation.animation.SpringAnimation;
import androidx.dynamicanimation.animation.SpringForce;

import java.util.HashMap;

/**
 * Physics-based motion (damped springs, the model behind Apple's fluid interfaces).
 * A spring is described by its response (the period of one oscillation, in seconds) and its damping
 * fraction (1 = no overshoot, lower = bouncier). Because the animation is a simulation rather than a
 * fixed curve, a new target can be set mid-flight and the view keeps its velocity: motion stays
 * continuous and interruptible.
 *
 * {@link #on(View)} mirrors the ViewPropertyAnimator API so it is a drop-in replacement for
 * {@code view.animate()}.
 */
public final class Spring {
    public static final float RESPONSE_SNAPPY = 0.28f;
    public static final float RESPONSE_SMOOTH = 0.42f;
    public static final float RESPONSE_GENTLE = 0.60f;
    public static final float DAMPING_NONE = 1.0f;
    public static final float DAMPING_SOFT = 0.88f;
    public static final float DAMPING_BOUNCY = 0.62f;

    private Spring() {
    }

    public interface FloatUpdate {
        void onUpdate(float value);
    }

    static float stiffness(float response) {
        float r = Math.max(0.12f, response);
        double w = 2.0 * Math.PI / r;
        return (float) (w * w);
    }

    /** Maps a legacy duration to a spring response so old call sites keep a similar pace. */
    static float responseFor(long durationMs) {
        float r = durationMs / 1000f * 0.8f;
        return Math.max(0.16f, Math.min(0.9f, r));
    }

    public static Anim on(View v) {
        return new Anim(v);
    }

    public static void cancel(View v) {
        if (v != null) new Anim(v).cancel();
    }

    /** Free-standing spring on a float value (for custom drawing, counters, colour blends). */
    public static SpringAnimation value(float from, float to, float response, float damping,
                                        final FloatUpdate update, final Runnable end) {
        if (Perf.ON) Perf.anim("SPRING_VALUE", from + "->" + to, 0);
        final SpringAnimation sa = new SpringAnimation(new FloatValueHolder(from));
        sa.setSpring(new SpringForce(to).setStiffness(stiffness(response)).setDampingRatio(damping));
        sa.setMinimumVisibleChange(Math.max(0.0005f, Math.abs(to - from) / 800f));
        sa.addUpdateListener((anim, value, velocity) -> {
            if (update != null) update.onUpdate(value);
        });
        sa.addEndListener((anim, canceled, value, velocity) -> {
            if (!canceled) {
                if (update != null) update.onUpdate(to);
                if (end != null) end.run();
            }
        });
        sa.start();
        return sa;
    }

    public interface ColorUpdate {
        void onUpdate(int color);
    }

    /** Springs between two colours (the blend factor is the simulated value). */
    public static SpringAnimation colors(final int from, final int to, float response, float damping,
                                         final ColorUpdate update, final Runnable end) {
        if (Perf.ON) Perf.anim("SPRING_VALUE", from + "->" + to, 0);
        final android.animation.ArgbEvaluator ev = new android.animation.ArgbEvaluator();
        return value(0f, 1f, response, damping, p -> {
            float c = Math.max(0f, Math.min(1f, p));
            if (update != null) update.onUpdate((Integer) ev.evaluate(c, from, to));
        }, end);
    }

    private static final class State {
        final HashMap<DynamicAnimation.ViewProperty, SpringAnimation> anims = new HashMap<>();
        final HashMap<DynamicAnimation.ViewProperty, DynamicAnimation.OnAnimationEndListener> ends = new HashMap<>();
        Runnable pending;
        int token;
    }

    private static State stateOf(View v) {
        Object o = v.getTag(R.id.tag_spring_state);
        if (o instanceof State) return (State) o;
        State s = new State();
        v.setTag(R.id.tag_spring_state, s);
        return s;
    }

    public static final class Anim {
        private final View view;
        private Float alpha, tx, ty, sx, sy, rot;
        private long delay;
        private float response = RESPONSE_SMOOTH;
        private float damping = DAMPING_SOFT;
        private boolean explicit;
        private Runnable endAction;
        private Animator.AnimatorListener listener;

        Anim(View v) {
            this.view = v;
        }

        public Anim alpha(float v) {
            alpha = v;
            return this;
        }

        public Anim translationX(float v) {
            tx = v;
            return this;
        }

        public Anim translationY(float v) {
            ty = v;
            return this;
        }

        public Anim scaleX(float v) {
            sx = v;
            return this;
        }

        public Anim scaleY(float v) {
            sy = v;
            return this;
        }

        public Anim rotation(float v) {
            rot = v;
            return this;
        }

        public Anim setDuration(long ms) {
            if (!explicit) response = responseFor(ms);
            return this;
        }

        public Anim setInterpolator(TimeInterpolator i) {
            return this;
        }

        public Anim setStartDelay(long ms) {
            delay = Math.max(0L, ms);
            return this;
        }

        public Anim withLayer() {
            return this;
        }

        public Anim withEndAction(Runnable r) {
            endAction = r;
            return this;
        }

        public Anim setListener(Animator.AnimatorListener l) {
            listener = l;
            return this;
        }

        public Anim spring(float response, float damping) {
            this.response = response;
            this.damping = damping;
            this.explicit = true;
            return this;
        }

        public Anim bouncy() {
            return spring(RESPONSE_SMOOTH, DAMPING_BOUNCY);
        }

        public void cancel() {
            State st = stateOf(view);
            st.token++;
            if (st.pending != null) {
                view.removeCallbacks(st.pending);
                st.pending = null;
            }
            for (SpringAnimation a : new java.util.ArrayList<>(st.anims.values())) {
                if (a.isRunning()) a.cancel();
            }
        }

        public void start() {
            if (Perf.ON) Perf.anim("SPRING", Perf.label(view) + " delay=" + delay + " resp=" + response, delay);
            final State st = stateOf(view);
            if (st.pending != null) {
                view.removeCallbacks(st.pending);
                st.pending = null;
            }
            if (delay > 0L) {
                final int tok = ++st.token;
                st.pending = () -> {
                    st.pending = null;
                    if (tok == st.token) run(st);
                };
                view.postDelayed(st.pending, delay);
            } else {
                run(st);
            }
        }

        private void run(final State st) {
            final long t0 = System.nanoTime();
            final String lbl = Perf.label(view);
            final int mode = Motion.transitionMode(view.getContext());
            final int token = ++st.token;
            int n = 0;
            if (alpha != null) n++;
            if (tx != null) n++;
            if (ty != null) n++;
            if (sx != null) n++;
            if (sy != null) n++;
            if (rot != null) n++;
            final Runnable finish = () -> {
                if (Perf.ON) Perf.end("SPRING", lbl, t0);
                if (endAction != null) endAction.run();
                if (listener != null) listener.onAnimationEnd(null);
            };
            if (n == 0) {
                finish.run();
                return;
            }
            if (mode == Motion.MODE_NONE) {
                applyNow();
                finish.run();
                return;
            }
            final int[] remaining = {0};
            final Runnable done = () -> {
                if (token != st.token) return;
                if (--remaining[0] <= 0) finish.run();
            };
            boolean animateAll = mode == Motion.MODE_FULL;
            if (alpha != null) remaining[0]++;
            if (animateAll) {
                if (tx != null) remaining[0]++;
                if (ty != null) remaining[0]++;
                if (sx != null) remaining[0]++;
                if (sy != null) remaining[0]++;
                if (rot != null) remaining[0]++;
            } else {
                if (tx != null) view.setTranslationX(tx);
                if (ty != null) view.setTranslationY(ty);
                if (sx != null) view.setScaleX(sx);
                if (sy != null) view.setScaleY(sy);
                if (rot != null) view.setRotation(rot);
            }
            if (alpha != null) go(st, DynamicAnimation.ALPHA, alpha, 1f / 256f, DAMPING_NONE, done);
            if (animateAll) {
                if (tx != null) go(st, DynamicAnimation.TRANSLATION_X, tx, 0.6f, damping, done);
                if (ty != null) go(st, DynamicAnimation.TRANSLATION_Y, ty, 0.6f, damping, done);
                if (sx != null) go(st, DynamicAnimation.SCALE_X, sx, 1f / 400f, damping, done);
                if (sy != null) go(st, DynamicAnimation.SCALE_Y, sy, 1f / 400f, damping, done);
                if (rot != null) go(st, DynamicAnimation.ROTATION, rot, 0.1f, damping, done);
            }
            if (remaining[0] <= 0) finish.run();
        }

        private void applyNow() {
            if (alpha != null) view.setAlpha(alpha);
            if (tx != null) view.setTranslationX(tx);
            if (ty != null) view.setTranslationY(ty);
            if (sx != null) view.setScaleX(sx);
            if (sy != null) view.setScaleY(sy);
            if (rot != null) view.setRotation(rot);
        }

        private void go(State st, DynamicAnimation.ViewProperty prop, float target, float visible,
                        float damp, final Runnable done) {
            SpringAnimation a = st.anims.get(prop);
            if (a == null) {
                a = new SpringAnimation(view, prop, target);
                st.anims.put(prop, a);
            }
            DynamicAnimation.OnAnimationEndListener old = st.ends.get(prop);
            if (old != null) a.removeEndListener(old);
            DynamicAnimation.OnAnimationEndListener fresh = (anim, canceled, value, velocity) -> {
                if (!canceled) done.run();
            };
            st.ends.put(prop, fresh);
            a.addEndListener(fresh);
            SpringForce f = a.getSpring();
            f.setStiffness(stiffness(response));
            f.setDampingRatio(damp);
            a.setMinimumVisibleChange(visible);
            if (prop == DynamicAnimation.ALPHA) {
                a.setMinValue(0f);
                a.setMaxValue(1f);
            }
            if (a.isRunning()) {
                a.animateToFinalPosition(target);
            } else {
                f.setFinalPosition(target);
                a.start();
            }
        }
    }
}
