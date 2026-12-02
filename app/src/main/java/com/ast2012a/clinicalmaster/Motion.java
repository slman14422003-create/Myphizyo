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

    public static void install(Application app) {
        app.registerActivityLifecycleCallbacks(new Application.ActivityLifecycleCallbacks() {
            @Override
            public void onActivityCreated(Activity a, Bundle b) {
                int kind = takePending();
                if (!isSystemScreen(a)) excludeBars(a.getWindow());
                if (kind >= 0 && Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    if (!isSystemScreen(a)) apply(a, true, pair(a, kind));
                } else if (transitionMode(a) != MODE_FULL) {
                    apply(a, true, pair(a, K_FORWARD));
                }
            }

            @Override
            public void onActivityStarted(Activity a) {
                prepare(a);
            }

            @Override
            public void onActivityResumed(Activity a) {
                takePending();
                settle(a);
                if (!isSystemScreen(a) && !isManualScreen(a)) PressFx.attach(a.getWindow());
            }

            @Override
            public void onActivityPaused(Activity a) {
                if (a.isFinishing() && transitionMode(a) != MODE_FULL) apply(a, false, pair(a, K_BACK));
            }

            @Override
            public void onActivityStopped(Activity a) {}

            @Override
            public void onActivitySaveInstanceState(Activity a, Bundle b) {}

            @Override
            public void onActivityDestroyed(Activity a) {
                PREPARED.remove(a);
            }
        });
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
            c.setScaleX(0.98f);
            c.setScaleY(0.98f);
            c.animate().alpha(1f).translationY(0f).scaleX(1f).scaleY(1f)
                    .setStartDelay(60L + n * 45L)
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
        int mode = transitionMode(c);
        if (mode == MODE_NONE || kind == K_NONE) return new int[]{0, 0};
        if (mode == MODE_FADE) return new int[]{R.anim.reduce_fade_in, R.anim.reduce_fade_out};
        boolean rtl = isRtl(c);
        if (kind == K_TAB_FWD || kind == K_TAB_BACK) {
            return new int[]{R.anim.tab_fade_in, R.anim.tab_fade_hold};
        }
        switch (kind) {
            case K_BACK:
                return rtl ? new int[]{R.anim.sa_back_enter_rtl, R.anim.sa_back_exit_rtl}
                        : new int[]{R.anim.sa_back_enter, R.anim.sa_back_exit};
            case K_TAB_FWD:
                return rtl ? new int[]{R.anim.tab_fwd_enter_rtl, R.anim.tab_fwd_exit_rtl}
                        : new int[]{R.anim.tab_fwd_enter, R.anim.tab_fwd_exit};
            case K_TAB_BACK:
                return rtl ? new int[]{R.anim.tab_back_enter_rtl, R.anim.tab_back_exit_rtl}
                        : new int[]{R.anim.tab_back_enter, R.anim.tab_back_exit};
            default:
                return rtl ? new int[]{R.anim.sa_fwd_enter_rtl, R.anim.sa_fwd_exit_rtl}
                        : new int[]{R.anim.sa_fwd_enter, R.anim.sa_fwd_exit};
        }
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
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) setPending(kind);
        else apply(a, true, pair(a, kind));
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
        if (ContainerTransition.isActive(a)) {
            apply(a, false, new int[]{0, 0});
            return;
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE
                && transitionMode(a) == MODE_FULL && finishedBySystemBack(a)) {
            return;
        }
        apply(a, false, pair(a, K_BACK));
    }

    private static boolean finishedBySystemBack(Activity a) {
        StackTraceElement[] st = new Throwable().getStackTrace();
        String self = a.getClass().getName();
        for (int i = 0; i < st.length - 1; i++) {
            if (st[i].getClassName().equals(self) && "finish".equals(st[i].getMethodName())) {
                String caller = st[i + 1].getClassName();
                return caller.startsWith("android.") || caller.startsWith("androidx.");
            }
        }
        return false;
    }

    /** Bottom-nav tab switch: content slides in the direction of travel (toIndex > fromIndex = forward). */
    public static void tab(Activity a, int fromIndex, int toIndex) {
        int kind = toIndex > fromIndex ? K_TAB_FWD : K_TAB_BACK;
        launch(a, kind);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE && a.isFinishing()) {
            apply(a, false, pair(a, kind));
        }
    }

    public static void fade(Activity a) {
        if (animationsEnabled(a)) a.overridePendingTransition(R.anim.splash_fade_in, R.anim.splash_fade_out);
        else a.overridePendingTransition(0, 0);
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
        if (c == null) return;
        if (c.getAlpha() != 1f) c.setAlpha(1f);
        if (c.getTranslationX() != 0f) c.setTranslationX(0f);
        if (c.getLayerType() != View.LAYER_TYPE_NONE && c.getAnimation() == null) {
            c.setLayerType(View.LAYER_TYPE_NONE, null);
        }
    }

    public static void smoothLayout(ViewGroup g) {
        if (g == null || !animationsEnabled(g.getContext())) return;
        LayoutTransition lt = new LayoutTransition();
        lt.setDuration(LayoutTransition.APPEARING, MotionTokens.DUR_NORMAL);
        lt.setDuration(LayoutTransition.DISAPPEARING, MotionTokens.DUR_FAST);
        lt.setDuration(LayoutTransition.CHANGE_APPEARING, MotionTokens.DUR_NORMAL);
        lt.setDuration(LayoutTransition.CHANGE_DISAPPEARING, MotionTokens.DUR_NORMAL);
        lt.setDuration(LayoutTransition.CHANGING, MotionTokens.DUR_NORMAL);
        lt.setStartDelay(LayoutTransition.APPEARING, MotionTokens.DUR_FAST);
        lt.setStartDelay(LayoutTransition.CHANGE_APPEARING, 0L);
        lt.setStartDelay(LayoutTransition.CHANGE_DISAPPEARING, 0L);
        lt.setStartDelay(LayoutTransition.CHANGING, 0L);
        lt.setInterpolator(LayoutTransition.APPEARING, MotionTokens.ENTER);
        lt.setInterpolator(LayoutTransition.DISAPPEARING, MotionTokens.EXIT);
        lt.setInterpolator(LayoutTransition.CHANGE_APPEARING, MotionTokens.SMOOTH);
        lt.setInterpolator(LayoutTransition.CHANGE_DISAPPEARING, MotionTokens.SMOOTH);
        lt.setInterpolator(LayoutTransition.CHANGING, MotionTokens.SMOOTH);
        lt.enableTransitionType(LayoutTransition.CHANGING);
        g.setLayoutTransition(lt);
    }

    public static void fabIn(View fab) {
        if (fab == null || fab.getTag(R.id.tag_fab_intro) != null) return;
        fab.setTag(R.id.tag_fab_intro, Boolean.TRUE);
        if (!animationsEnabled(fab.getContext())) {
            fab.setScaleX(1f);
            fab.setScaleY(1f);
            return;
        }
        fab.setScaleX(0f);
        fab.setScaleY(0f);
        fab.animate().scaleX(1f).scaleY(1f)
                .setDuration(MotionTokens.DUR_NORMAL)
                .setInterpolator(MotionTokens.ENTER)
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
            c.animate()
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
        final float dy = Ui.dp(sv.getContext(), 28);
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
                    if (c.getTop() >= bottom && c.getVisibility() == View.VISIBLE) continue;
                    c.setTag(R.id.tag_reveal, null);
                    c.animate().alpha(1f).translationY(0f)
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
        rv.addOnChildAttachStateChangeListener(new RecyclerView.OnChildAttachStateChangeListener() {
            @Override
            public void onChildViewAttachedToWindow(View v) {
                if (rv.getScrollState() == RecyclerView.SCROLL_STATE_IDLE) return;
                if (!animationsEnabled(rv.getContext())) return;
                v.animate().cancel();
                v.setAlpha(0f);
                v.setTranslationY(Ui.dp(rv.getContext(), 16));
                v.animate().alpha(1f).translationY(0f)
                        .setStartDelay(0L)
                        .setDuration(MotionTokens.DUR_NORMAL)
                        .setInterpolator(MotionTokens.ENTER)
                        .setListener(null)
                        .start();
            }

            @Override
            public void onChildViewDetachedFromWindow(View v) {
                v.animate().cancel();
                v.setAlpha(1f);
                v.setTranslationY(0f);
            }
        });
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
        LayoutAnimationController c = AnimationUtils.loadLayoutAnimation(rv.getContext(), R.anim.layout_fall_stagger);
        LayoutAnimationController capped = new LayoutAnimationController(c.getAnimation(), c.getDelay()) {
            @Override
            protected long getDelayForView(View view) {
                ViewGroup.LayoutParams lp = view.getLayoutParams();
                int index = lp != null && lp.layoutAnimationParameters != null
                        ? lp.layoutAnimationParameters.index : 0;
                return Math.min(index, MotionTokens.MAX_STAGGERED - 1) * MotionTokens.STAGGER_STEP;
            }
        };
        capped.setOrder(LayoutAnimationController.ORDER_NORMAL);
        rv.setLayoutAnimationListener(new Animation.AnimationListener() {
            @Override
            public void onAnimationStart(Animation animation) {}

            @Override
            public void onAnimationEnd(Animation animation) {
                rv.setLayoutAnimation(null);
                rv.setLayoutAnimationListener(null);
            }

            @Override
            public void onAnimationRepeat(Animation animation) {}
        });
        rv.setLayoutAnimation(capped);
        rv.scheduleLayoutAnimation();
    }

    private static void popToolbar(ViewGroup tb) {
        java.util.ArrayList<View> icons = new java.util.ArrayList<>();
        collectIcons(tb, icons);
        for (View ic : icons) {
            ic.setAlpha(0f);
            ic.animate().alpha(1f).setDuration(MotionTokens.DUR_FAST)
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
