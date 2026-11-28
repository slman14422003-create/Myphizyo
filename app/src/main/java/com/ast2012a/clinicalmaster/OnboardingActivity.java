package com.ast2012a.clinicalmaster;

import android.animation.ObjectAnimator;
import android.animation.ValueAnimator;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.view.animation.AccelerateDecelerateInterpolator;
import android.view.animation.Interpolator;
import android.view.animation.PathInterpolator;
import android.widget.Toast;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.activity.OnBackPressedCallback;
import androidx.appcompat.app.AppCompatActivity;

import java.util.ArrayList;
import java.util.List;

/**
 * واجهة الترحيب ومعالج الإعداد لأول مرة (تظهر مرة واحدة بعد شاشة splash وتُخزَّن محليًا):
 * ترحيب بعلامة التطبيق المتحركة، اختيار اللغة، ثم ثلاث شرائح سريعة بميزات التطبيق.
 * الانتقال بحركة انزلاق قصيرة (تتبع اتجاه اللغة) أو بالسحب.
 */
public class OnboardingActivity extends AppCompatActivity {

    private static final String PREFS = "onboarding_prefs";
    private static final String KEY_DONE = "done";
    private static final String STATE_STEP = "step";
    private static final String STATE_AGREED = "agreed";
    /** Launched only to ask for (re)acceptance of the terms: a single step, no skip. */
    static final String EXTRA_TERMS_ONLY = "terms_only";
    private static final int PAGE_TERMS = 99;
    private static final int[] ORDER_FULL = {0, 1, 2, 3, PAGE_TERMS, 4};
    private static final int[] ORDER_TERMS_ONLY = {PAGE_TERMS};
    private static final long ANIM_MS = 280;
    /** Emphasized decelerate: quick start, long soft landing (the standard "smooth" curve). */
    private static final Interpolator EASE = new PathInterpolator(0.2f, 0f, 0f, 1f);

    public static boolean isDone(Context c) {
        return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_DONE, false);
    }

    private static void markDone(Context c) {
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY_DONE, true).apply();
    }

    private FrameLayout content;
    private LinearLayout dots;
    private TextView nextBtn;
    private TextView skipBtn;
    private SplashMarkView mark;
    private int step = 0;
    private int[] order = ORDER_FULL;
    private boolean agreed = false;
    private boolean animating = false;
    private GestureDetector swipe;
    private View currentPage;
    private View leavingPage;
    private View floatTarget;
    private final List<ObjectAnimator> idleAnims = new ArrayList<>();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (!getIntent().getBooleanExtra(EXTRA_TERMS_ONLY, false)
                && !getSharedPreferences("restore_prefs", MODE_PRIVATE).getBoolean("offered", false)) {
            getSharedPreferences("restore_prefs", MODE_PRIVATE).edit().putBoolean("offered", true).commit();
            getWindow().getDecorView().post(() -> startActivity(new Intent(this, RestoreActivity.class)));
        }
        setContentView(R.layout.activity_onboarding);
        if (getIntent().getBooleanExtra(EXTRA_TERMS_ONLY, false)) order = ORDER_TERMS_ONLY;
        agreed = Ownership.isAccepted(this);
        if (savedInstanceState != null) {
            step = savedInstanceState.getInt(STATE_STEP, 0);
            agreed = savedInstanceState.getBoolean(STATE_AGREED, agreed);
        }
        if (step < 0 || step >= order.length) step = 0;

        content = findViewById(R.id.ob_content);
        dots = findViewById(R.id.ob_dots);
        nextBtn = findViewById(R.id.ob_next);
        skipBtn = findViewById(R.id.ob_skip);
        Ui.applyPressFeedback(nextBtn);

        nextBtn.setOnClickListener(v -> goTo(step + 1));
        // Skip never bypasses the terms: it jumps to the terms step until they are accepted.
        skipBtn.setOnClickListener(v -> {
            if (agreed) finishSetup();
            else goTo(termsIndex());
        });

        swipe = new GestureDetector(this, new GestureDetector.SimpleOnGestureListener() {
            @Override
            public boolean onFling(MotionEvent e1, MotionEvent e2, float vx, float vy) {
                if (e1 == null || Math.abs(vx) < 900 || Math.abs(vx) < Math.abs(vy) * 1.5f) return false;
                // الاتجاه "للأمام" هو السحب نحو بداية الاتجاه المعاكس لاتجاه اللغة
                boolean forward = isRtl() ? vx > 0 : vx < 0;
                goTo(forward ? step + 1 : step - 1);
                return true;
            }
        });

        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                if (step > 0) goTo(step - 1);
                else finish();
            }
        });

        showPage(step, 0);
        buildDots();
        refreshChrome();
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putInt(STATE_STEP, step);
        out.putBoolean(STATE_AGREED, agreed);
    }

    @Override
    public boolean dispatchTouchEvent(MotionEvent ev) {
        if (swipe != null) swipe.onTouchEvent(ev);
        return super.dispatchTouchEvent(ev);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        cancelIdle();
        if (mark != null) mark.stop();
    }

    private boolean isRtl() {
        return getResources().getConfiguration().getLayoutDirection() == View.LAYOUT_DIRECTION_RTL;
    }

    // ------------------------------------------------------------------ التنقل

    private int termsIndex() {
        for (int i = 0; i < order.length; i++) if (order[i] == PAGE_TERMS) return i;
        return 0;
    }

    private boolean atTermsStep() {
        return order[step] == PAGE_TERMS;
    }

    private void goTo(int target) {
        if (animating) finishTransition(true); // a fast second tap settles the first move, never gets lost
        // Moving forward past the terms step (or finishing) needs the agreement.
        if (target > step && !agreed && target > termsIndex()
                || target >= order.length && !agreed) {
            if (atTermsStep()) {
                Toast.makeText(this, R.string.ob_terms_must_agree, Toast.LENGTH_SHORT).show();
                return;
            }
            target = termsIndex();
            if (target == step) return;
        }
        if (target >= order.length) {
            finishSetup();
            return;
        }
        if (target < 0 || target == step) return;
        int dir = target > step ? 1 : -1;
        step = target;
        refreshChrome();
        showPage(step, dir);
    }

    private void finishSetup() {
        if (!agreed) {
            // defensive: nothing may finish the setup without the terms being accepted
            if (!atTermsStep()) goTo(termsIndex());
            return;
        }
        Ownership.accept(this);
        if (order == ORDER_FULL) markDone(this); // terms-only launches must not skip the intro pages
        startActivity(new Intent(this, MainActivity.class));
        Motion.fade(this);
        finish();
    }

    private void showPage(int index, int dir) {
        finishTransition(true);
        cancelIdle();
        floatTarget = null;
        final boolean motion = Motion.animationsEnabled(this);
        View built;
        try {
            built = buildPage(index);
        } catch (Throwable t) {
            // a page that fails to build must never stop the setup: show a plain welcome instead
            LinearLayout col = column();
            add(col, text(R.string.ob_welcome_title, 22, R.color.text_primary, true, false), 0);
            built = col;
        }
        final View page = built;
        final View old = currentPage;
        currentPage = page;
        content.addView(page, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
        prepareItems(page, motion);

        if (old == null || dir == 0 || !motion) {
            if (old != null) content.removeView(old);
            runWhenLaidOut(page, () -> {
                revealItems(page, 0, motion);
                startIdle();
            });
            return;
        }

        // "forward" slides against the reading direction
        final float shift = Ui.dp(this, 48) * dir * (isRtl() ? -1 : 1);
        leavingPage = old;
        animating = true;
        page.setAlpha(0f);
        page.setTranslationX(shift);
        // hardware layers keep the slide on the GPU: no re-drawing of the children on every frame
        page.setLayerType(View.LAYER_TYPE_HARDWARE, null);
        old.setLayerType(View.LAYER_TYPE_HARDWARE, null);
        // start only after the new page has been measured and laid out, so the first frames are not lost
        runWhenLaidOut(page, () -> {
            if (isFinishing() || isDestroyed() || currentPage != page) return;
            page.animate().alpha(1f).translationX(0f).setDuration(ANIM_MS).setInterpolator(EASE).start();
            old.animate().alpha(0f).translationX(-shift * 0.5f).setDuration(ANIM_MS).setInterpolator(EASE)
                    .withEndAction(() -> {
                        if (currentPage == page) finishTransition(false);
                    }).start();
            revealItems(page, 80, true);
            startIdle();
        });
    }

    /** Ends a running slide at once (or normally): removes the old page, resets layers and transforms. */
    private void finishTransition(boolean forced) {
        if (!animating && leavingPage == null) return;
        View old = leavingPage;
        leavingPage = null;
        animating = false;
        if (old != null) {
            old.animate().cancel();
            old.setLayerType(View.LAYER_TYPE_NONE, null);
            content.removeView(old);
        }
        View page = currentPage;
        if (page != null) {
            if (forced) page.animate().cancel();
            page.setLayerType(View.LAYER_TYPE_NONE, null);
            if (forced) {
                page.setAlpha(1f);
                page.setTranslationX(0f);
                settleItems(page);
            }
        }
    }

    private void runWhenLaidOut(final View v, final Runnable r) {
        final ViewTreeObserver vto = v.getViewTreeObserver();
        if (!vto.isAlive()) {
            v.post(r);
            return;
        }
        vto.addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener() {
            @Override
            public boolean onPreDraw() {
                ViewTreeObserver o = v.getViewTreeObserver();
                if (o.isAlive()) o.removeOnPreDrawListener(this);
                r.run();
                return true;
            }
        });
    }

    /** Hides the items before the first frame (no flash of finished content that then fades out and in). */
    private void prepareItems(View page, boolean motion) {
        if (!motion || !(page instanceof ViewGroup)) return;
        ViewGroup g = (ViewGroup) page;
        for (int i = 0; i < g.getChildCount(); i++) {
            View c = g.getChildAt(i);
            if (!"ob_item".equals(c.getTag())) continue;
            c.setAlpha(0f);
            c.setTranslationY(Ui.dp(this, 16));
        }
    }

    /** Staggered rise of the page items, running together with the slide instead of after it. */
    private void revealItems(View page, long baseDelay, boolean motion) {
        if (!(page instanceof ViewGroup)) return;
        ViewGroup g = (ViewGroup) page;
        int n = 0;
        for (int i = 0; i < g.getChildCount(); i++) {
            View c = g.getChildAt(i);
            if (!"ob_item".equals(c.getTag())) continue;
            if (!motion) {
                c.setAlpha(1f);
                c.setTranslationY(0f);
                continue;
            }
            c.animate().alpha(1f).translationY(0f).setStartDelay(baseDelay + n * 55L).setDuration(320)
                    .setInterpolator(EASE).start();
            n++;
        }
    }

    private void settleItems(View page) {
        if (!(page instanceof ViewGroup)) return;
        ViewGroup g = (ViewGroup) page;
        for (int i = 0; i < g.getChildCount(); i++) {
            View c = g.getChildAt(i);
            if (!"ob_item".equals(c.getTag())) continue;
            c.animate().cancel();
            c.setAlpha(1f);
            c.setTranslationY(0f);
        }
    }

    /** Gentle floating of the page icon; stopped whenever the page changes or the screen closes. */
    private void startIdle() {
        if (floatTarget == null || !Motion.animationsEnabled(this)) return;
        ObjectAnimator a = ObjectAnimator.ofFloat(floatTarget, View.TRANSLATION_Y,
                -Ui.dp(this, 4), Ui.dp(this, 4));
        a.setDuration(2600);
        a.setRepeatCount(ValueAnimator.INFINITE);
        a.setRepeatMode(ValueAnimator.REVERSE);
        a.setInterpolator(new AccelerateDecelerateInterpolator());
        idleAnims.add(a);
        a.start();
    }

    private void cancelIdle() {
        for (ObjectAnimator a : idleAnims) a.cancel();
        idleAnims.clear();
        if (floatTarget != null) floatTarget.setTranslationY(0f);
    }

    private void refreshChrome() {
        boolean last = step == order.length - 1;
        nextBtn.setText(last ? R.string.ob_start : R.string.ob_next);
        boolean gated = atTermsStep() && !agreed;
        nextBtn.setAlpha(gated ? 0.45f : 1f);
        // no skip on the last step, on the terms step itself, or when launched for terms only
        skipBtn.setVisibility(last || atTermsStep() || order.length == 1 ? View.INVISIBLE : View.VISIBLE);
        dots.setVisibility(order.length == 1 ? View.INVISIBLE : View.VISIBLE);
        for (int i = 0; i < dots.getChildCount(); i++) {
            View d = dots.getChildAt(i);
            boolean on = i == step;
            d.setBackground(dotBg(on));
            animateDot(d, Ui.dp(this, on ? 22 : 8));
        }
    }

    private void animateDot(final View d, int to) {
        final ViewGroup.LayoutParams lp = d.getLayoutParams();
        if (lp.width == to) return;
        if (!Motion.animationsEnabled(this) || !d.isAttachedToWindow()) {
            lp.width = to;
            d.setLayoutParams(lp);
            return;
        }
        ValueAnimator va = ValueAnimator.ofInt(lp.width, to);
        va.setDuration(240);
        va.setInterpolator(EASE);
        va.addUpdateListener(an -> {
            lp.width = (Integer) an.getAnimatedValue();
            d.setLayoutParams(lp);
        });
        va.start();
    }

    private void buildDots() {
        dots.removeAllViews();
        for (int i = 0; i < order.length; i++) {
            View d = new View(this);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(Ui.dp(this, 8), Ui.dp(this, 8));
            lp.setMargins(Ui.dp(this, 4), 0, Ui.dp(this, 4), 0);
            d.setLayoutParams(lp);
            dots.addView(d);
        }
        refreshChrome();
    }

    private GradientDrawable dotBg(boolean on) {
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(Ui.dp(this, 4));
        g.setColor(on ? Ui.attr(this, R.attr.cmAccent) : getColor(R.color.glass_border_soft));
        return g;
    }

    // ------------------------------------------------------------------ الصفحات

    private LinearLayout column() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setGravity(Gravity.CENTER);
        return l;
    }

    private TextView text(int res, float sp, int colorRes, boolean serif, boolean bold) {
        TextView t = new TextView(this);
        t.setText(res);
        t.setTextSize(sp);
        t.setTextColor(getColor(colorRes));
        t.setGravity(Gravity.CENTER);
        t.setLineSpacing(Ui.dp(this, 3), 1f);
        t.setTag("ob_item");
        if (serif) t.setTypeface(android.graphics.Typeface.SERIF, bold ? android.graphics.Typeface.BOLD : android.graphics.Typeface.NORMAL);
        else if (bold) t.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        return t;
    }

    private void add(LinearLayout col, View v, int topDp) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = Ui.dp(this, topDp);
        col.addView(v, lp);
    }

    private View buildPage(int index) {
        switch (order[index]) {
            case 0:
                return welcomePage();
            case 1:
                return languagePage();
            case PAGE_TERMS:
                return termsPage();
            case 2:
                return featurePage(R.drawable.ic_book, R.string.ob_f1_title,
                        R.string.ob_f1_1, R.string.ob_f1_2, R.string.ob_f1_3);
            case 3:
                return featurePage(R.drawable.ic_users, R.string.ob_f2_title,
                        R.string.ob_f2_1, R.string.ob_f2_2, R.string.ob_f2_3);
            default:
                return featurePage(R.drawable.ic_shield, R.string.ob_f3_title,
                        R.string.ob_f3_1, R.string.ob_f3_2, R.string.ob_f3_3);
        }
    }

    /** نفس علامة splash المتحركة (أيقونة التطبيق) داخل هالة ناعمة فوق اسم التطبيق. */
    private View welcomePage() {
        LinearLayout col = column();
        if (mark != null) mark.stop();
        mark = new SplashMarkView(this);
        FrameLayout halo = new FrameLayout(this);
        halo.setTag("ob_item");
        halo.setBackgroundResource(R.drawable.bg_hero_halo);
        FrameLayout.LayoutParams mlp = new FrameLayout.LayoutParams(Ui.dp(this, 150), Ui.dp(this, 150));
        mlp.gravity = Gravity.CENTER;
        halo.addView(mark, mlp);
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(Ui.dp(this, 220), Ui.dp(this, 220));
        hlp.gravity = Gravity.CENTER_HORIZONTAL;
        col.addView(halo, hlp);
        mark.post(() -> {
            if (mark != null && !isFinishing()) mark.play(1100);
        });

        TextView name = text(R.string.app_name, 34, R.color.text_primary, true, true);
        name.setTextDirection(View.TEXT_DIRECTION_LTR);
        add(col, name, 8);
        add(col, text(R.string.ob_welcome_title, 20, R.color.text_primary, true, false), 12);
        add(col, text(R.string.ob_welcome_sub, 14.5f, R.color.text_secondary, false, false), 10);
        return col;
    }

    private View languagePage() {
        LinearLayout col = column();
        add(col, text(R.string.ob_lang_title, 26, R.color.text_primary, true, false), 0);
        add(col, text(R.string.ob_lang_sub, 14, R.color.text_secondary, false, false), 10);
        String current = LocaleManager.get(this);
        final String[] codes = {LocaleManager.LANG_SYSTEM, LocaleManager.LANG_AR, LocaleManager.LANG_EN, LocaleManager.LANG_FA, LocaleManager.LANG_TR};
        final int[] titles = {R.string.ui_language_system, R.string.ui_language_arabic, R.string.ui_language_english, R.string.ui_language_persian, R.string.ui_language_turkish};
        final int[] descs = {R.string.ui_language_system_desc, R.string.ui_language_arabic_desc, R.string.ui_language_english_desc, R.string.ui_language_persian, R.string.ui_language_turkish};
        for (int i = 0; i < codes.length; i++) {
            final String code = codes[i];
            boolean selected = code.equals(current);
            LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setTag("ob_item");
            card.setBackgroundResource(selected ? R.drawable.bg_glass_chip_selected : R.drawable.bg_glass_card_pressed);
            card.setPadding(Ui.dp(this, 18), Ui.dp(this, 14), Ui.dp(this, 18), Ui.dp(this, 14));
            card.setClickable(true);
            card.setFocusable(true);
            TextView t = new TextView(this);
            t.setText(titles[i]);
            t.setTextSize(16);
            t.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
            t.setTextColor(getColor(R.color.text_primary));
            t.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START);
            TextView d = new TextView(this);
            d.setText(descs[i]);
            d.setTextSize(12.5f);
            d.setTextColor(getColor(R.color.text_secondary));
            d.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START);
            card.addView(t);
            card.addView(d);
            Ui.applyPressFeedback(card);
            card.setOnClickListener(v -> {
                if (code.equals(LocaleManager.get(this))) return;
                // تغيير اللغة يعيد إنشاء الشاشة؛ الخطوة الحالية محفوظة وتُستعاد
                LocaleManager.set(this, code);
            });
            add(col, card, i == 0 ? 22 : 10);
        }
        return col;
    }

    /** Terms step: short summary, link to the full text, and the "I agree" checkbox that gates Next/Start. */
    private View termsPage() {
        LinearLayout col = column();
        FrameLayout badge = new FrameLayout(this);
        badge.setTag("ob_item");
        badge.setBackgroundResource(R.drawable.bg_icon_tint_soft);
        ImageView icon = new ImageView(this);
        icon.setImageResource(R.drawable.ic_shield);
        icon.setImageTintList(android.content.res.ColorStateList.valueOf(Ui.attr(this, R.attr.cmAccent)));
        int pad = Ui.dp(this, 22);
        icon.setPadding(pad, pad, pad, pad);
        badge.addView(icon, new FrameLayout.LayoutParams(Ui.dp(this, 96), Ui.dp(this, 96)));
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(Ui.dp(this, 96), Ui.dp(this, 96));
        blp.gravity = Gravity.CENTER_HORIZONTAL;
        col.addView(badge, blp);

        add(col, text(R.string.ob_terms_title, 25, R.color.text_primary, true, false), 22);
        add(col, text(R.string.ob_terms_summary, 14.5f, R.color.text_secondary, false, false), 14);

        TextView read = text(R.string.ob_terms_read, 14.5f, R.color.text_primary, false, true);
        read.setPaintFlags(read.getPaintFlags() | android.graphics.Paint.UNDERLINE_TEXT_FLAG);
        read.setPadding(0, Ui.dp(this, 10), 0, Ui.dp(this, 10));
        read.setClickable(true);
        read.setFocusable(true);
        read.setOnClickListener(v -> {
            startActivity(new Intent(this, TermsActivity.class));
            Motion.forward(this);
        });
        add(col, read, 8);

        LinearLayout row = new LinearLayout(this);
        row.setTag("ob_item");
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setBackgroundResource(R.drawable.bg_glass_card_pressed);
        row.setPadding(Ui.dp(this, 14), Ui.dp(this, 8), Ui.dp(this, 14), Ui.dp(this, 8));
        row.setClickable(true);
        row.setFocusable(true);
        final android.widget.CheckBox box = new android.widget.CheckBox(this);
        box.setChecked(agreed);
        box.setButtonTintList(android.content.res.ColorStateList.valueOf(Ui.attr(this, R.attr.cmAccent)));
        box.setClickable(false);
        box.setFocusable(false);
        row.addView(box, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        TextView label = new TextView(this);
        label.setText(R.string.ob_terms_agree);
        label.setTextSize(15);
        label.setTextColor(getColor(R.color.text_primary));
        label.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START);
        LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        llp.setMarginStart(Ui.dp(this, 8));
        row.addView(label, llp);
        row.setOnClickListener(v -> {
            agreed = !agreed;
            box.setChecked(agreed);
            refreshChrome();
        });
        add(col, row, 14);
        return col;
    }

    private View featurePage(int iconRes, int titleRes, int... bullets) {
        LinearLayout col = column();
        FrameLayout halo = new FrameLayout(this);
        halo.setTag("ob_item");
        halo.setBackgroundResource(R.drawable.bg_hero_halo);
        FrameLayout badge = new FrameLayout(this);
        badge.setBackgroundResource(R.drawable.bg_icon_tint_soft);
        ImageView icon = new ImageView(this);
        icon.setImageResource(iconRes);
        icon.setImageTintList(android.content.res.ColorStateList.valueOf(Ui.attr(this, R.attr.cmAccent)));
        int pad = Ui.dp(this, 22);
        icon.setPadding(pad, pad, pad, pad);
        badge.addView(icon, new FrameLayout.LayoutParams(Ui.dp(this, 96), Ui.dp(this, 96)));
        FrameLayout.LayoutParams blp = new FrameLayout.LayoutParams(Ui.dp(this, 96), Ui.dp(this, 96));
        blp.gravity = Gravity.CENTER;
        halo.addView(badge, blp);
        floatTarget = badge;
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(Ui.dp(this, 150), Ui.dp(this, 150));
        hlp.gravity = Gravity.CENTER_HORIZONTAL;
        col.addView(halo, hlp);

        add(col, text(titleRes, 26, R.color.text_primary, true, false), 14);
        for (int i = 0; i < bullets.length; i++) {
            LinearLayout row = new LinearLayout(this);
            row.setTag("ob_item");
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setBackgroundResource(R.drawable.bg_glass_card_soft);
            row.setPadding(Ui.dp(this, 14), Ui.dp(this, 12), Ui.dp(this, 14), Ui.dp(this, 12));
            FrameLayout dot = new FrameLayout(this);
            dot.setBackgroundResource(R.drawable.bg_icon_tint_soft);
            ImageView ck = new ImageView(this);
            ck.setImageResource(R.drawable.ic_check);
            ck.setImageTintList(android.content.res.ColorStateList.valueOf(Ui.attr(this, R.attr.cmPrimary)));
            int cp = Ui.dp(this, 5);
            ck.setPadding(cp, cp, cp, cp);
            dot.addView(ck, new FrameLayout.LayoutParams(Ui.dp(this, 26), Ui.dp(this, 26)));
            row.addView(dot, new LinearLayout.LayoutParams(Ui.dp(this, 26), Ui.dp(this, 26)));
            TextView t = new TextView(this);
            t.setText(bullets[i]);
            t.setTextSize(14.5f);
            t.setTextColor(getColor(R.color.text_secondary));
            t.setLineSpacing(Ui.dp(this, 2), 1f);
            t.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START);
            LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            tlp.setMarginStart(Ui.dp(this, 12));
            row.addView(t, tlp);
            add(col, row, i == 0 ? 18 : 10);
        }
        return col;
    }
}
