package com.ast2012a.clinicalmaster;

import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.view.Window;
import android.webkit.WebView;
import android.widget.AbsListView;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.ScrollView;
import android.widget.SeekBar;

import androidx.recyclerview.widget.RecyclerView;

import java.lang.ref.WeakReference;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;

final class PressFx {
    private static final long DOWN_MS = 120L;
    private static final long UP_MS = 260L;
    private static final float MAX_AREA = 0.5f;

    private PressFx() {}

    static void attach(Window w) {
        attach(w, true);
    }

    static void attach(Window w, boolean press) {
        if (w == null) return;
        Window.Callback base = w.getCallback();
        if (base == null) return;
        if (Proxy.isProxyClass(base.getClass()) && Proxy.getInvocationHandler(base) instanceof Hook) return;
        Window.Callback wrapped = (Window.Callback) Proxy.newProxyInstance(
                PressFx.class.getClassLoader(),
                new Class<?>[]{Window.Callback.class},
                new Hook(base, w, press));
        w.setCallback(wrapped);
    }

    static void down(View v) {
        float target = Ui.pressScaleFor(v);
        v.animate().cancel();
        v.animate()
                .scaleX(target)
                .scaleY(target)
                .setStartDelay(0L)
                .setDuration(DOWN_MS)
                .setInterpolator(MotionTokens.ENTER)
                .setListener(null)
                .start();
    }

    static void up(View v) {
        v.animate().cancel();
        v.animate()
                .scaleX(1f)
                .scaleY(1f)
                .setStartDelay(0L)
                .setDuration(UP_MS)
                .setInterpolator(MotionTokens.SPRING)
                .setListener(null)
                .start();
    }

    static boolean blocked(View v) {
        return v instanceof EditText
                || v instanceof SeekBar
                || v instanceof ScrollView
                || v instanceof HorizontalScrollView
                || v instanceof RecyclerView
                || v instanceof AbsListView
                || v instanceof WebView;
    }

    private static boolean eligible(View v, View root) {
        if (!v.isClickable() || !v.isEnabled()) return false;
        if (v.getId() == android.R.id.content) return false;
        if (blocked(v)) return false;
        if (v.getTag(R.id.tag_motion) != null || v.getTag(R.id.tag_press_fx) != null) return false;
        if (v.getStateListAnimator() != null) return false;
        long area = (long) v.getWidth() * v.getHeight();
        long rootArea = (long) root.getWidth() * root.getHeight();
        return rootArea <= 0 || area <= rootArea * MAX_AREA;
    }

    static View deepest(View v, int x, int y, int[] loc) {
        if (v.getVisibility() != View.VISIBLE) return null;
        v.getLocationOnScreen(loc);
        if (x < loc[0] || y < loc[1] || x >= loc[0] + v.getWidth() || y >= loc[1] + v.getHeight()) return null;
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = g.getChildCount() - 1; i >= 0; i--) {
                View r = deepest(g.getChildAt(i), x, y, loc);
                if (r != null) return r;
            }
        }
        return v;
    }

    private static View find(View root, float rx, float ry) {
        View hit = deepest(root, Math.round(rx), Math.round(ry), new int[2]);
        View c = hit;
        while (c != null) {
            if (eligible(c, root)) return c;
            if (c == root) break;
            ViewParent p = c.getParent();
            c = p instanceof View ? (View) p : null;
        }
        return null;
    }

    private static final class Hook implements InvocationHandler {
        private final Window.Callback base;
        private final WeakReference<Window> window;
        private final boolean press;
        private WeakReference<View> active;
        private WeakReference<View> tap;
        private long tapTime;
        private int slop;
        private float downX;
        private float downY;

        Hook(Window.Callback base, Window w, boolean press) {
            this.base = base;
            this.window = new WeakReference<>(w);
            this.press = press;
        }

        @Override
        public Object invoke(Object proxy, Method method, Object[] args) throws Throwable {
            if (args != null && args.length == 1 && args[0] instanceof MotionEvent
                    && "dispatchTouchEvent".equals(method.getName())) {
                try {
                    track((MotionEvent) args[0]);
                } catch (RuntimeException ignored) {
                    active = null;
                }
            }
            try {
                return method.invoke(base, args);
            } catch (InvocationTargetException e) {
                throw e.getCause() != null ? e.getCause() : e;
            }
        }

        private void track(MotionEvent ev) {
            switch (ev.getActionMasked()) {
                case MotionEvent.ACTION_DOWN: {
                    release();
                    tap = null;
                    Window w = window.get();
                    View root = w == null ? null : w.peekDecorView();
                    if (root == null || !Motion.animationsEnabled(root.getContext())) return;
                    downX = ev.getRawX();
                    downY = ev.getRawY();
                    slop = ViewConfiguration.get(root.getContext()).getScaledTouchSlop();
                    View f = TapFx.find(root, downX, downY);
                    if (f != null) {
                        tap = new WeakReference<>(f);
                        tapTime = ev.getEventTime();
                    }
                    if (!press) return;
                    View t = find(root, downX, downY);
                    if (t == null) return;
                    active = new WeakReference<>(t);
                    down(t);
                    break;
                }
                case MotionEvent.ACTION_MOVE: {
                    float dx = ev.getRawX() - downX;
                    float dy = ev.getRawY() - downY;
                    if (dx * dx + dy * dy > (float) slop * slop) {
                        tap = null;
                        release();
                    }
                    break;
                }
                case MotionEvent.ACTION_UP: {
                    View f = tap == null ? null : tap.get();
                    tap = null;
                    boolean ok = f != null && ev.getEventTime() - tapTime < TapFx.MAX_TAP_MS;
                    release();
                    if (ok) {
                        Window w = window.get();
                        View root = w == null ? null : w.peekDecorView();
                        if (root != null) TapFx.play(f, root, ev.getRawX(), ev.getRawY());
                    }
                    break;
                }
                case MotionEvent.ACTION_POINTER_DOWN:
                case MotionEvent.ACTION_CANCEL:
                    tap = null;
                    release();
                    break;
                default:
                    break;
            }
        }

        private void release() {
            if (active == null) return;
            View t = active.get();
            active = null;
            if (t != null) up(t);
        }
    }
}
