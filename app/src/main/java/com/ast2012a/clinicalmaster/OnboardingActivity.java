package com.ast2012a.clinicalmaster;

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
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.activity.OnBackPressedCallback;
import androidx.appcompat.app.AppCompatActivity;

/**
 * واجهة الترحيب ومعالج الإعداد لأول مرة (تظهر مرة واحدة بعد شاشة splash وتُخزَّن محليًا):
 * ترحيب بعلامة التطبيق المتحركة، اختيار اللغة، ثم ثلاث شرائح سريعة بميزات التطبيق.
 * الانتقال بحركة انزلاق قصيرة (تتبع اتجاه اللغة) أو بالسحب.
 */
public class OnboardingActivity extends AppCompatActivity {

    private static final String PREFS = "onboarding_prefs";
    private static final String KEY_DONE = "done";
    private static final String STATE_STEP = "step";
    private static final int STEPS = 5;
    private static final long ANIM_MS = 220;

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
    private boolean animating = false;
    private GestureDetector swipe;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_onboarding);
        if (savedInstanceState != null) step = savedInstanceState.getInt(STATE_STEP, 0);

        content = findViewById(R.id.ob_content);
        dots = findViewById(R.id.ob_dots);
        nextBtn = findViewById(R.id.ob_next);
        skipBtn = findViewById(R.id.ob_skip);
        Ui.applyPressFeedback(nextBtn);

        nextBtn.setOnClickListener(v -> goTo(step + 1));
        skipBtn.setOnClickListener(v -> finishSetup());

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
    }

    @Override
    public boolean dispatchTouchEvent(MotionEvent ev) {
        if (swipe != null) swipe.onTouchEvent(ev);
        return super.dispatchTouchEvent(ev);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (mark != null) mark.stop();
    }

    private boolean isRtl() {
        return getResources().getConfiguration().getLayoutDirection() == View.LAYOUT_DIRECTION_RTL;
    }

    // ------------------------------------------------------------------ التنقل

    private void goTo(int target) {
        if (animating) return;
        if (target >= STEPS) {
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
        markDone(this);
        startActivity(new Intent(this, MainActivity.class));
        Motion.fade(this);
        finish();
    }

    private void showPage(int index, int dir) {
        final View page = buildPage(index);
        final View old = content.getChildCount() > 0 ? content.getChildAt(0) : null;
        content.addView(page, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
        if (old == null || dir == 0 || !Motion.animationsEnabled(this)) {
            if (old != null) content.removeView(old);
            if (dir == 0) page.setAlpha(1f);
            animateIn(page);
            return;
        }
        // "للأمام" ينزلق للجهة المعاكسة لاتجاه القراءة
        float shift = Ui.dp(this, 56) * dir * (isRtl() ? -1 : 1);
        animating = true;
        page.setAlpha(0f);
        page.setTranslationX(shift);
        page.animate().alpha(1f).translationX(0f).setDuration(ANIM_MS)
                .setInterpolator(new DecelerateInterpolator()).start();
        old.animate().alpha(0f).translationX(-shift).setDuration(ANIM_MS)
                .setInterpolator(new DecelerateInterpolator())
                .withEndAction(() -> {
                    content.removeView(old);
                    animating = false;
                    animateIn(page);
                }).start();
    }

    /** يُظهر عناصر الصفحة التي تحمل وسم "ob_item" تباعًا بتأخير قصير. */
    private void animateIn(View page) {
        if (!Motion.animationsEnabled(this) || !(page instanceof ViewGroup)) return;
        ViewGroup g = (ViewGroup) page;
        int n = 0;
        for (int i = 0; i < g.getChildCount(); i++) {
            View c = g.getChildAt(i);
            if (!"ob_item".equals(c.getTag())) continue;
            c.setAlpha(0f);
            c.setTranslationY(Ui.dp(this, 14));
            c.animate().alpha(1f).translationY(0f).setStartDelay(n * 70L).setDuration(260)
                    .setInterpolator(new DecelerateInterpolator()).start();
            n++;
        }
    }

    private void refreshChrome() {
        boolean last = step == STEPS - 1;
        nextBtn.setText(last ? R.string.ob_start : R.string.ob_next);
        skipBtn.setVisibility(last ? View.INVISIBLE : View.VISIBLE);
        for (int i = 0; i < dots.getChildCount(); i++) {
            View d = dots.getChildAt(i);
            boolean on = i == step;
            ViewGroup.LayoutParams lp = d.getLayoutParams();
            lp.width = Ui.dp(this, on ? 22 : 8);
            d.setLayoutParams(lp);
            d.setBackground(dotBg(on));
        }
    }

    private void buildDots() {
        dots.removeAllViews();
        for (int i = 0; i < STEPS; i++) {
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
        g.setColor(getColor(on ? R.color.claude_orange : R.color.glass_border_soft));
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
        switch (index) {
            case 0:
                return welcomePage();
            case 1:
                return languagePage();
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

    /** نفس علامة splash المتحركة (أيقونة التطبيق) فوق اسم التطبيق. */
    private View welcomePage() {
        LinearLayout col = column();
        if (mark != null) mark.stop();
        mark = new SplashMarkView(this);
        col.addView(mark, new LinearLayout.LayoutParams(Ui.dp(this, 150), Ui.dp(this, 150)));
        mark.post(() -> mark.play(1100));

        TextView name = text(R.string.app_name, 32, R.color.text_primary, true, true);
        name.setTextDirection(View.TEXT_DIRECTION_LTR);
        add(col, name, 22);
        add(col, text(R.string.ob_welcome_title, 20, R.color.text_primary, true, false), 14);
        add(col, text(R.string.ob_welcome_sub, 14.5f, R.color.text_secondary, false, false), 10);
        return col;
    }

    private View languagePage() {
        LinearLayout col = column();
        add(col, text(R.string.ob_lang_title, 26, R.color.text_primary, true, false), 0);
        add(col, text(R.string.ob_lang_sub, 14, R.color.text_secondary, false, false), 10);
        String current = LocaleManager.get(this);
        final String[] codes = {LocaleManager.LANG_SYSTEM, LocaleManager.LANG_AR, LocaleManager.LANG_EN};
        final int[] titles = {R.string.ui_language_system, R.string.ui_language_arabic, R.string.ui_language_english};
        final int[] descs = {R.string.ui_language_system_desc, R.string.ui_language_arabic_desc, R.string.ui_language_english_desc};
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

    private View featurePage(int iconRes, int titleRes, int... bullets) {
        LinearLayout col = column();
        FrameLayout badge = new FrameLayout(this);
        badge.setTag("ob_item");
        badge.setBackgroundResource(R.drawable.bg_icon_tint_soft);
        ImageView icon = new ImageView(this);
        icon.setImageResource(iconRes);
        icon.setImageTintList(android.content.res.ColorStateList.valueOf(getColor(R.color.claude_orange)));
        int pad = Ui.dp(this, 22);
        icon.setPadding(pad, pad, pad, pad);
        badge.addView(icon, new FrameLayout.LayoutParams(Ui.dp(this, 96), Ui.dp(this, 96)));
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(Ui.dp(this, 96), Ui.dp(this, 96));
        blp.gravity = Gravity.CENTER_HORIZONTAL;
        col.addView(badge, blp);

        add(col, text(titleRes, 25, R.color.text_primary, true, false), 22);
        for (int i = 0; i < bullets.length; i++) {
            LinearLayout row = new LinearLayout(this);
            row.setTag("ob_item");
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            ImageView ck = new ImageView(this);
            ck.setImageResource(R.drawable.ic_check);
            ck.setImageTintList(android.content.res.ColorStateList.valueOf(getColor(R.color.primary_cyan)));
            row.addView(ck, new LinearLayout.LayoutParams(Ui.dp(this, 20), Ui.dp(this, 20)));
            TextView t = new TextView(this);
            t.setText(bullets[i]);
            t.setTextSize(15);
            t.setTextColor(getColor(R.color.text_secondary));
            t.setLineSpacing(Ui.dp(this, 2), 1f);
            t.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START);
            LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            tlp.setMarginStart(Ui.dp(this, 12));
            row.addView(t, tlp);
            add(col, row, i == 0 ? 20 : 12);
        }
        return col;
    }
}
