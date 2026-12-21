package com.ast2012a.clinicalmaster;

import android.app.Activity;
import android.app.Application;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.transition.Transition;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.view.Window;
import android.widget.AbsListView;
import android.widget.AdapterView;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.view.animation.AnimationUtils;
import android.view.animation.Animation;
import android.view.animation.LayoutAnimationController;

import androidx.core.widget.NestedScrollView;
import androidx.recyclerview.widget.RecyclerView;

import android.animation.LayoutTransition;
import java.util.ArrayDeque;
import java.util.Map;
import java.util.WeakHashMap;

public final class Motion {
    public static final String PREFS = "settings_prefs";
    public static final String KEY_REDUCE_MOTION = "reduce_motion";

    private static final Map<Activity, Boolean> PREPARED = new WeakHashMap<>();
    private static final long SCALE_CACHE_MS = 2000L;
    private static volatile boolean scaleOff;
    private static volatile long scaleCheckedAt;

    public static final int MODE_NONE = 0;
    public static final int MODE_FADE = 1;
    public static final int MODE_FULL = 2;

    private static final int K_FORWARD = 0;
    private static final int K_BACK = 1;
    private static final int K_TAB_FWD = 2;
    private static final int K_TAB_BACK = 3;
    private static final int K_NONE = 4;
    private static final long PENDING_TTL_MS = 3000L;
    private static int pendingKind = -1;
    private static long pendingAt;

    private Motion() {}

    private static final Map<Activity, Boolean> RESUMED = new WeakHashMap<>();
    private static volatile long lastLaunchAt;
    private static volatile long lastExitAt;

    public static void install(Application app) {
        app.registerActivityLifecycleCallbacks(new Application.ActivityLifecycleCallbacks() {
            @Override
            public void onActivityCreated(Activity a, Bundle b) {
                int kind = takePending();
                if (!isSystemScreen(a)) excludeBars(a.getWindow());
                if (isSystemScreen(a) || b != null) return;
                if (kind >= 0) enter(a, kind);
            }

            @Override
            public void onActivityStarted(Activity a) {
                prepare(a);
            }

            @Override
            public void onActivityResumed(Activity a) {
                takePending();
                RESUMED.put(a, Boolean.TRUE);
                boolean returning = android.os.SystemClock.elapsedRealtime() - lastExitAt < 900L;
                settle(a);
                if (returning) reveal(a);
                if (!isSystemScreen(a)) PressFx.attach(a.getWindow(), !isManualScreen(a));
            }

            @Override
            public void onActivityPaused(Activity a) {
                RESUMED.remove(a);
                if (a.isFinishing()) lastExitAt = android.os.SystemClock.elapsedRealtime();
            }

            @Override
            public void onActivityStopped(Activity a) {}

            @Override
            public void onActivitySaveInstanceState(Activity a, Bundle b) {}

            @Override
            public void onActivityDestroyed(Activity a) {
                PREPARED.remove(a);
                RESUMED.remove(a);
            }
        });
    }

    private static boolean isEntering(View content) {
        return content != null && content.getTag(R.id.tag_enter_active) != null;
    }

    private static float sideFor(Activity a, boolean towardEnd) {
        float s = towardEnd ? 1f : -1f;
        return isRtl(a) ? -s : s;
    }

    /** The new screen glides in on a spring: position, opacity and a hint of scale settle together. */
    private static void enter(final Activity a, int kind) {
        if (kind == K_NONE || transitionMode(a) != MODE_FULL) return;
        final View content = a.findViewById(android.R.id.content);
        if (content == null) return;
        final boolean tab = kind == K_TAB_FWD || kind == K_TAB_BACK;
        final boolean backward = kind == K_BACK || kind == K_TAB_BACK;
        final float dx = Ui.dp(a, tab ? 28 : 64);
        content.setTag(R.id.tag_enter_active, Boolean.TRUE);
        content.setAlpha(0f);
        content.setTranslationX(sideFor(a, !backward) * dx);
        if (!tab) {
            content.setScaleX(0.97f);
            content.setScaleY(0.97f);
        }
        final Runnable clear = () -> {
            content.setTag(R.id.tag_enter_active, null);
            content.setAlpha(1f);
            content.setTranslationX(0f);
            content.setScaleX(1f);
            content.setScaleY(1f);
        };
        content.getViewTreeObserver().addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener() {
            @Override
            public boolean onPreDraw() {
                ViewTreeObserver o = content.getViewTreeObserver();
                if (o.isAlive()) o.removeOnPreDrawListener(this);
                Spring.on(content).alpha(1f).translationX(0f).scaleX(1f).scaleY(1f)
                        .spring(tab ? 0.34f : 0.46f, 0.92f)
                        .withEndAction(clear).start();
                return true;
            }
        });
        content.postDelayed(clear, 1400L);
    }

    /** The screen underneath eases back to full size when the one above leaves. */
    private static void reveal(Activity a) {
        if (isSystemScreen(a) || a.isFinishing() || transitionMode(a) != MODE_FULL) return;
        final View content = a.findViewById(android.R.id.content);
        if (content == null || isEntering(content)) return;
        content.setScaleX(0.965f);
        content.setScaleY(0.965f);
        content.setAlpha(0.55f);
        Spring.on(content).scaleX(1f).scaleY(1f).alpha(1f).spring(0.42f, 0.9f).start();
    }

    /**
     * Plays the leaving spring for {@code a} and runs {@code real} (the real finish) when it settles.
     * Returns false when the screen should simply close now.
     */
    static boolean playExit(final Activity a, final Runnable real) {
        if (isSystemScreen(a) || transitionMode(a) != MODE_FULL) return false;
        if (!RESUMED.containsKey(a) || a.isChangingConfigurations() || ContainerTransition.isActive(a)) return false;
        if (android.os.SystemClock.elapsedRealtime() - lastLaunchAt < 700L) return false;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE && finishedBySystemBack(a)) return false;
        final View content = a.findViewById(android.R.id.content);
        if (content == null || content.getWidth() == 0 || isEntering(content)) return false;
        final java.util.concurrent.atomic.AtomicBoolean once = new java.util.concurrent.atomic.AtomicBoolean();
        final Runnable go = () -> {
            if (!once.compareAndSet(false, true)) return;
            a.overridePendingTransition(0, 0);
            real.run();
        };
        content.setTag(R.id.tag_enter_active, Boolean.TRUE);
        lastExitAt = android.os.SystemClock.elapsedRealtime();
        try {
            a.getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE);
        } catch (RuntimeException ignored) {
        }
        Spring.on(content).alpha(0f).translationX(sideFor(a, true) * Ui.dp(a, 56))
                .scaleX(0.97f).scaleY(0.97f).spring(0.30f, 1f).withEndAction(go).start();
        content.postDelayed(go, 650L);
        return true;
    }

    private static boolean isSystemScreen(Activity a) {
        return a instanceof SplashActivity || a instanceof CrashActivity;
    }

    private static boolean isManualScreen(Activity a) {
        return a instanceof PdfViewerActivity;
    }

    public static boolean isReduceMotion(Context c) {
        try {
            SharedPreferences sp = c.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
            return sp.getBoolean(KEY_REDUCE_MOTION, false);
        } catch (Exception e) {
            return false;
        }
    }

    private static boolean systemAnimationsOff(Context c) {
        long now = android.os.SystemClock.elapsedRealtime();
        if (now - scaleCheckedAt > SCALE_CACHE_MS) {
            try {
                android.content.ContentResolver cr = c.getContentResolver();
                scaleOff = Settings.Global.getFloat(cr, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
                        || Settings.Global.getFloat(cr, Settings.Global.TRANSITION_ANIMATION_SCALE, 1f) == 0f
                        || Settings.Global.getFloat(cr, Settings.Global.WINDOW_ANIMATION_SCALE, 1f) == 0f;
            } catch (Exception ignored) {
                scaleOff = false;
            }
            scaleCheckedAt = now;
        }
        return scaleOff;
    }

    public static int transitionMode(Context c) {
        if (systemAnimationsOff(c)) return MODE_NONE;
        if (isReduceMotion(c)) return MODE_FADE;
        return MODE_FULL;
    }

    public static boolean animationsEnabled(Context c) {
        return transitionMode(c) == MODE_FULL;
    }

    public static void staggerIn(ViewGroup group) {
        if (group == null || !animationsEnabled(group.getContext())) return;
        float dy = MotionTokens.enterOffsetPx(group.getContext()) * 1.5f;
        int n = 0;
        for (int i = 0; i < group.getChildCount() && n < MotionTokens.MAX_STAGGERED + 4; i++) {
            View c = group.getChildAt(i);
            if (c.getVisibility() != View.VISIBLE) continue;
            c.setAlpha(0f);
            c.setTranslationY(dy);
            c.setScaleX(0.985f);
            c.setScaleY(0.985f);
            Spring.on(c).alpha(1f).translationY(0f).scaleX(1f).scaleY(1f)
                    .setStartDelay(50L + n * MotionTokens.STAGGER_STEP)
                    .setDuration(MotionTokens.DUR_SLOW)
                    .setInterpolator(MotionTokens.SMOOTH)
                    .withLayer()
                    .start();
            n++;
        }
    }

    private static boolean isRtl(Context c) {
        return c.getResources().getConfiguration().getLayoutDirection() == View.LAYOUT_DIRECTION_RTL;
    }

    private static int[] pair(Context c, int kind) {
        return new int[]{0, 0};
    }

    private static void apply(Activity a, boolean open, int[] p) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            a.overrideActivityTransition(open ? Activity.OVERRIDE_TRANSITION_OPEN
                    : Activity.OVERRIDE_TRANSITION_CLOSE, p[0], p[1]);
        } else {
            a.overridePendingTransition(p[0], p[1]);
        }
    }

    private static synchronized void setPending(int kind) {
        pendingKind = kind;
        pendingAt = android.os.SystemClock.elapsedRealtime();
    }

    private static synchronized int takePending() {
        int k = pendingKind;
        pendingKind = -1;
        if (k < 0 || android.os.SystemClock.elapsedRealtime() - pendingAt > PENDING_TTL_MS) return -1;
        return k;
    }

    /**
     * API 34+ applies the open transition to the activity being opened, so the launching side only
     * records the kind and the new activity picks it up in onActivityCreated.
     */
    private static void launch(Activity a, int kind) {
        lastLaunchAt = android.os.SystemClock.elapsedRealtime();
        setPending(kind);
        apply(a, true, new int[]{0, 0});
    }

    public static void forward(Activity a) {
        launch(a, K_FORWARD);
    }

    /** Launch whose visuals are fully owned by a container transform or shared element. */
    public static void noAnimation(Activity a) {
        launch(a, K_NONE);
    }

    /**
     * Called right after finish(). On API 34+ a system back gesture is left alone so the system
     * draws its own preview/commit animation; in-app back buttons get the shared axis.
     */
    public static void back(Activity a) {
        if (a.isFinishing() && !RESUMED.containsKey(a)) apply(a, false, new int[]{0, 0});
    }

    private static boolean finishedBySystemBack(Activity a) {
        StackTraceElement[] st = new Throwable().getStackTrace();
        String self = a.getClass().getName();
        String base = BaseActivity.class.getName();
        String me = Motion.class.getName();
        boolean seenFinish = false;
        for (StackTraceElement e : st) {
            String cn = e.getClassName();
            if (cn.equals(me)) continue;
            boolean ours = (cn.equals(self) || cn.equals(base)) && "finish".equals(e.getMethodName());
            if (ours) {
                seenFinish = true;
                continue;
            }
            if (seenFinish) return cn.startsWith("android.") || cn.startsWith("androidx.");
        }
        return false;
    }

    /** Bottom-nav tab switch: content slides in the direction of travel (toIndex > fromIndex = forward). */
    public static void tab(Activity a, int fromIndex, int toIndex) {
        int kind = toIndex > fromIndex ? K_TAB_FWD : K_TAB_BACK;
        launch(a, kind);
    }

    /**
     * Calm slide for bottom sheets (fade only when "reduce motion" is on). Window animations are
     * composed by the system compositor, so this costs nothing on the UI thread.
     */
    public static void sheet(android.app.Dialog d) {
        presentDialog(d, true);
    }

    /** Dialogs and sheets rise on a spring when shown (no system window animation). */
    public static void presentDialog(android.app.Dialog d, final boolean sheet) {
        if (d == null || d.getWindow() == null) return;
        d.getWindow().setWindowAnimations(R.style.Anim_None);
        if (transitionMode(d.getContext()) != MODE_FULL) return;
        final View decor = d.getWindow().getDecorView();
        decor.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
            @Override
            public void onLayoutChange(View v, int l, int t, int r, int b, int ol, int ot, int or, int ob) {
                if (r - l <= 0 || b - t <= 0) return;
                v.removeOnLayoutChangeListener(this);
                if (sheet) {
                    v.setTranslationY((b - t) * 0.3f);
                    v.setAlpha(0f);
                } else {
                    v.setPivotX((r - l) / 2f);
                    v.setPivotY((b - t) / 2f);
                    v.setScaleX(0.9f);
                    v.setScaleY(0.9f);
                    v.setAlpha(0f);
                }
                Spring.on(v).alpha(1f).translationY(0f).scaleX(1f).scaleY(1f)
                        .spring(sheet ? 0.44f : 0.36f, sheet ? 0.92f : 0.78f).start();
            }
        });
    }

    public static void fade(Activity a) {
        a.overridePendingTransition(0, 0);
    }

    private static void excludeBars(Window w) {
        if (w == null) return;
        try {
            exclude(w.getEnterTransition());
            exclude(w.getExitTransition());
            exclude(w.getReturnTransition());
            exclude(w.getReenterTransition());
            exclude(w.getSharedElementEnterTransition());
            exclude(w.getSharedElementExitTransition());
        } catch (RuntimeException ignored) {
        }
    }

    private static void exclude(Transition t) {
        if (t == null) return;
        t.excludeTarget(android.R.id.statusBarBackground, true);
        t.excludeTarget(android.R.id.navigationBarBackground, true);
    }

    /** Never leave the content root half-faded or offset after a transition was interrupted. */
    private static void settle(Activity a) {
        if (a.isFinishing() || isSystemScreen(a)) return;
        View c = a.findViewById(android.R.id.content);
        if (c == null || isEntering(c)) return;
        if (c.getAlpha() != 1f) c.setAlpha(1f);
        if (c.getTranslationX() != 0f) c.setTranslationX(0f);
        if (c.getLayerType() != View.LAYER_TYPE_NONE && c.getAnimation() == null) {
            c.setLayerType(View.LAYER_TYPE_NONE, null);
        }
    }

    public static void smoothLayout(ViewGroup g) {
    }

    public static void fabIn(View fab) {
        if (fab == null || fab.getTag(R.id.tag_fab_intro) != null) return;
        fab.setTag(R.id.tag_fab_intro, Boolean.TRUE);
        if (!animationsEnabled(fab.getContext())) {
            fab.setScaleX(1f);
            fab.setScaleY(1f);
            fab.setAlpha(1f);
            return;
        }
        fab.setScaleX(0.6f);
        fab.setScaleY(0.6f);
        fab.setAlpha(0f);
        Spring.on(fab).scaleX(1f).scaleY(1f).alpha(1f)
                .setDuration(MotionTokens.DUR_NORMAL)
                .setInterpolator(MotionTokens.EMPHASIZED_DECELERATE)
                .withLayer()
                .start();
    }

    public static IllustrationView findIllustration(Activity a, int scene) {
        View root = a.findViewById(android.R.id.content);
        return root == null ? null : findIllustration(root, scene);
    }

    private static IllustrationView findIllustration(View v, int scene) {
        if (v instanceof IllustrationView) {
            return ((IllustrationView) v).getScene() == scene ? (IllustrationView) v : null;
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                IllustrationView r = findIllustration(g.getChildAt(i), scene);
                if (r != null) return r;
            }
        }
        return null;
    }

    private static void prepare(final Activity a) {
        if (isSystemScreen(a) || PREPARED.containsKey(a)) return;
        final View content = a.findViewById(android.R.id.content);
        if (content == null) return;
        PREPARED.put(a, Boolean.TRUE);

        injectBanner(a, content);
        bindEmptyScene(a);

        if (isManualScreen(a)) return;
        final ViewTreeObserver vto = content.getViewTreeObserver();
        vto.addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener() {
            @Override
            public boolean onPreDraw() {
                ViewTreeObserver o = content.getViewTreeObserver();
                if (o.isAlive()) o.removeOnPreDrawListener(this);
                try {
                    if (animationsEnabled(a)) {
                        pressify(content);
                        if (!(a instanceof SettingsActivity || a instanceof MainActivity
                                || a instanceof PatientsActivity || a instanceof TreatmentProgramsActivity)) {
                            revealOnScroll(content);
                        }
                        if (!(a instanceof SettingsActivity || a instanceof MainActivity)) entrance(content);
                        decorate(content);
                    }
                } catch (Throwable ignored) {
                }
                return true;
            }
        });
    }

    private static int bannerScene(Activity a) {
        if (a instanceof UserGuideActivity) return IllustrationView.BOOK;
        if (a instanceof AddEditPatientActivity) return IllustrationView.PATIENTS;
        if (a instanceof PrivacyPolicyActivity) return IllustrationView.SHIELD;
        return -1;
    }

    private static int emptyScene(Activity a) {
        if (a instanceof FavoritesActivity) return IllustrationView.STAR;
        if (a instanceof LocalFilesActivity) return IllustrationView.CLOUD;
        if (a instanceof PdfViewerActivity) return IllustrationView.DOC;
        if (a instanceof MyCasesActivity) return IllustrationView.PULSE;
        if (a instanceof PatientsActivity) return IllustrationView.PATIENTS;
        if (a instanceof TreatmentProgramsActivity) return IllustrationView.EXERCISE;
        return IllustrationView.SEARCH;
    }

    private static void bindEmptyScene(Activity a) {
        View v = a.findViewById(R.id.empty_illustration);
        if (v instanceof IllustrationView) ((IllustrationView) v).setScene(emptyScene(a));
    }

    private static void injectBanner(Activity a, View content) {
        int scene = bannerScene(a);
        if (scene < 0 || !(content instanceof ViewGroup)) return;
        ScrollView sv = findScroll((ViewGroup) content);
        if (sv == null || sv.getChildCount() == 0) return;
        View child = sv.getChildAt(0);
        if (!(child instanceof LinearLayout)) return;
        LinearLayout box = (LinearLayout) child;
        if (box.getOrientation() != LinearLayout.VERTICAL) return;
        if (box.getChildCount() > 0 && box.getChildAt(0) instanceof IllustrationView) return;
        IllustrationView ill = new IllustrationView(a);
        ill.setScene(scene);
        box.addView(ill, 0, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(a, a instanceof MainActivity ? 72 : 118)));
    }

    private static ScrollView findScroll(ViewGroup root) {
        ArrayDeque<ViewGroup> q = new ArrayDeque<>();
        q.add(root);
        while (!q.isEmpty()) {
            ViewGroup g = q.poll();
            for (int i = 0; i < g.getChildCount(); i++) {
                View c = g.getChildAt(i);
                if (c instanceof ScrollView) return (ScrollView) c;
                if (c instanceof ViewGroup && !(c instanceof RecyclerView) && !(c instanceof NestedScrollView)) {
                    q.add((ViewGroup) c);
                }
            }
        }
        return null;
    }

    private static boolean skipGroup(ViewGroup g) {
        return g instanceof FloatingNavBar
                || g instanceof androidx.appcompat.widget.Toolbar
                || g instanceof androidx.appcompat.widget.ActionMenuView
                || g instanceof RecyclerView
                || g instanceof AdapterView
                || g instanceof AbsListView;
    }

    private static int visibleCount(ViewGroup g) {
        int n = 0;
        for (int i = 0; i < g.getChildCount(); i++) {
            if (g.getChildAt(i).getVisibility() == View.VISIBLE) n++;
        }
        return n;
    }

    private static ViewGroup staggerTarget(ViewGroup root) {
        ArrayDeque<ViewGroup> q = new ArrayDeque<>();
        q.add(root);
        while (!q.isEmpty()) {
            ViewGroup g = q.poll();
            if (!skipGroup(g) && visibleCount(g) >= 3) return g;
            for (int i = 0; i < g.getChildCount(); i++) {
                View c = g.getChildAt(i);
                if (c instanceof ViewGroup && !skipGroup((ViewGroup) c)
                        && c.getVisibility() == View.VISIBLE) {
                    q.add((ViewGroup) c);
                }
            }
        }
        return null;
    }

    private static void entrance(View content) {
        if (!(content instanceof ViewGroup)) return;
        ViewGroup target = staggerTarget((ViewGroup) content);
        if (target == null) return;
        float dy = MotionTokens.enterOffsetPx(content.getContext());
        int n = 0;
        for (int i = 0; i < target.getChildCount() && n < MotionTokens.MAX_STAGGERED; i++) {
            View c = target.getChildAt(i);
            if (c.getVisibility() != View.VISIBLE || c.getWidth() == 0 || c.getAlpha() < 1f) continue;
            c.setAlpha(0f);
            c.setTranslationY(dy);
            Spring.on(c)
                    .alpha(1f)
                    .translationY(0f)
                    .setStartDelay(n * MotionTokens.STAGGER_STEP)
                    .setDuration(MotionTokens.DUR_NORMAL)
                    .setInterpolator(MotionTokens.ENTER)
                    .start();
            n++;
        }
    }

    private static void revealOnScroll(View content) {
        if (!(content instanceof ViewGroup)) return;
        final ScrollView sv = findScroll((ViewGroup) content);
        if (sv == null || sv.getChildCount() == 0 || !(sv.getChildAt(0) instanceof ViewGroup)) return;
        if (sv.getTag(R.id.tag_reveal) != null) return;
        sv.setTag(R.id.tag_reveal, Boolean.TRUE);
        final ViewGroup box = (ViewGroup) sv.getChildAt(0);
        final float dy = Ui.dp(sv.getContext(), 20);
        final int margin = Ui.dp(sv.getContext(), 24);
        int fold = sv.getHeight();
        boolean any = false;
        for (int i = 0; i < box.getChildCount(); i++) {
            View c = box.getChildAt(i);
            if (c.getVisibility() != View.VISIBLE || c.getHeight() == 0 || c.getAlpha() < 1f) continue;
            if (c.getTop() < fold - margin) continue;
            c.setAlpha(0f);
            c.setTranslationY(dy);
            c.setTag(R.id.tag_reveal, Boolean.TRUE);
            any = true;
        }
        if (!any) return;
        final Runnable check = new Runnable() {
            @Override
            public void run() {
                int bottom = sv.getScrollY() + sv.getHeight() - margin;
                for (int i = 0; i < box.getChildCount(); i++) {
                    View c = box.getChildAt(i);
                    if (c.getTag(R.id.tag_reveal) == null) continue;
                    if (c.getTop() >= bottom && c.getVisibility() == View.VISIBLE
                            && sv.canScrollVertically(1)) continue;
                    c.setTag(R.id.tag_reveal, null);
                    Spring.on(c).alpha(1f).translationY(0f)
                            .setStartDelay(0L)
                            .setDuration(MotionTokens.DUR_SLOW)
                            .setInterpolator(MotionTokens.SMOOTH)
                            .setListener(null)
                            .start();
                }
            }
        };
        ViewTreeObserver o = sv.getViewTreeObserver();
        o.addOnScrollChangedListener(check::run);
        o.addOnGlobalLayoutListener(check::run);
    }

    private static void pressify(View v) {
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            if (g instanceof RecyclerView || g instanceof AdapterView || g instanceof AbsListView) return;
            for (int i = 0; i < g.getChildCount(); i++) pressify(g.getChildAt(i));
        }
        if (v.getTag(R.id.tag_motion) != null) return;
        if (v instanceof EditText || v instanceof SeekBar || v instanceof RecyclerView) return;
        if (!v.isClickable() || !v.hasOnClickListeners()) return;
        if (v.getStateListAnimator() != null) return;
        v.setTag(R.id.tag_motion, Boolean.TRUE);
        Ui.applyPressFeedback(v);
    }

    private static void decorate(View v) {
        if (v instanceof androidx.appcompat.widget.Toolbar) {
            popToolbar((ViewGroup) v);
            return;
        }
        if (v instanceof RecyclerView) {
            alignRecycler((RecyclerView) v);
            return;
        }
        if (v instanceof com.google.android.material.floatingactionbutton.FloatingActionButton
                && v.getVisibility() == View.VISIBLE) {
            fabIn(v);
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) decorate(g.getChildAt(i));
        }
    }

    private static void alignRecycler(final RecyclerView rv) {
        RecyclerView.ItemAnimator ia = rv.getItemAnimator();
        if (ia != null) {
            ia.setAddDuration(MotionTokens.DUR_NORMAL);
            ia.setRemoveDuration(MotionTokens.DUR_FAST);
            ia.setMoveDuration(MotionTokens.DUR_NORMAL);
            ia.setChangeDuration(MotionTokens.DUR_FAST);
        }
        if (rv.getTag(R.id.tag_motion) != null) return;
        rv.setTag(R.id.tag_motion, Boolean.TRUE);
        rv.setItemViewCacheSize(12);
        final RecyclerView.Adapter<?> adapter = rv.getAdapter();
        if (adapter == null) return;
        if (adapter.getItemCount() > 0) {
            firstLoad(rv);
            return;
        }
        adapter.registerAdapterDataObserver(new RecyclerView.AdapterDataObserver() {
            private void check() {
                if (adapter.getItemCount() > 0) {
                    adapter.unregisterAdapterDataObserver(this);
                    firstLoad(rv);
                }
            }

            @Override
            public void onChanged() {
                check();
            }

            @Override
            public void onItemRangeInserted(int positionStart, int itemCount) {
                check();
            }
        });
    }

    public static void playOnce(ViewGroup g) {
        if (g == null || g.getTag(R.id.tag_motion) != null || !animationsEnabled(g.getContext())) return;
        g.setTag(R.id.tag_motion, Boolean.TRUE);
        firstLoad(g);
    }

    private static void firstLoad(final ViewGroup rv) {
        if (!animationsEnabled(rv.getContext())) return;
        final float dy = MotionTokens.enterOffsetPx(rv.getContext()) * 1.4f;
        rv.getViewTreeObserver().addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener() {
            @Override
            public boolean onPreDraw() {
                ViewTreeObserver o = rv.getViewTreeObserver();
                if (o.isAlive()) o.removeOnPreDrawListener(this);
                int n = 0;
                for (int i = 0; i < rv.getChildCount() && n < MotionTokens.MAX_STAGGERED; i++) {
                    View c = rv.getChildAt(i);
                    if (c.getVisibility() != View.VISIBLE) continue;
                    c.setAlpha(0f);
                    c.setTranslationY(dy);
                    Spring.on(c).alpha(1f).translationY(0f)
                            .setStartDelay(n * MotionTokens.STAGGER_STEP)
                            .spring(0.46f, 0.86f).start();
                    n++;
                }
                return true;
            }
        });
    }

    private static void popToolbar(ViewGroup tb) {
        java.util.ArrayList<View> icons = new java.util.ArrayList<>();
        collectIcons(tb, icons);
        for (View ic : icons) {
            ic.setAlpha(0f);
            Spring.on(ic).alpha(1f).setDuration(MotionTokens.DUR_FAST)
                    .setInterpolator(MotionTokens.ENTER).start();
        }
    }

    private static void collectIcons(ViewGroup g, java.util.List<View> out) {
        for (int i = 0; i < g.getChildCount(); i++) {
            View c = g.getChildAt(i);
            if (c instanceof android.widget.ImageButton || c.getClass().getSimpleName().equals("ActionMenuItemView")) {
                out.add(c);
            } else if (c instanceof ViewGroup) {
                collectIcons((ViewGroup) c, out);
            }
        }
    }
}
