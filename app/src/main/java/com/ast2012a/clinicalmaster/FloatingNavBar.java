package com.ast2012a.clinicalmaster;

import android.animation.ArgbEvaluator;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Outline;
import android.graphics.PorterDuff;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.InsetDrawable;
import android.graphics.drawable.StateListDrawable;
import android.os.Build;
import android.os.Parcel;
import android.os.Parcelable;
import android.text.TextPaint;
import android.util.AttributeSet;
import android.util.TypedValue;
import android.view.HapticFeedbackConstants;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.DrawableRes;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.graphics.ColorUtils;
import androidx.core.view.AccessibilityDelegateCompat;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat;
import androidx.dynamicanimation.animation.DynamicAnimation;
import androidx.dynamicanimation.animation.FloatPropertyCompat;
import androidx.dynamicanimation.animation.SpringAnimation;
import androidx.dynamicanimation.animation.SpringForce;
import androidx.recyclerview.widget.RecyclerView;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public class FloatingNavBar extends FrameLayout {
    public interface OnTabSelectedListener {
        void onTabSelected(int index, boolean fromUser);

        default void onTabReselected(int index) {
        }
    }

    public interface OnPeekListener {
        void onPeekStart(int index);

        void onPeekChange(int index);

        void onPeekEnd(boolean commit);
    }

    public static final class Tab {
        @DrawableRes
        final int iconRes;
        final CharSequence label;
        final CharSequence description;

        public Tab(@DrawableRes int iconRes, @NonNull CharSequence label) {
            this(iconRes, label, null);
        }

        public Tab(@DrawableRes int iconRes, @NonNull CharSequence label, @Nullable CharSequence description) {
            this.iconRes = iconRes;
            this.label = label;
            this.description = description == null ? label : description;
        }
    }

    private static final class Holder {
        View root;
        ImageView icon;
        TextView label;
        FrameLayout labelBox;
        TextView badge;
        ValueAnimator labelAnim;
        float labelFraction;
        boolean labelShown;
        boolean labelInit;
        int labelFull;
        int labelFullWidth;
        CharSequence description;
        int lastColor = Integer.MIN_VALUE;
    }

    private static final float DAMPING_RATIO = MotionTokens.DAMPING_CALM;
    private static final float STIFFNESS_TRAILING = SpringForce.STIFFNESS_MEDIUM;
    private static final float STIFFNESS_LEADING = SpringForce.STIFFNESS_MEDIUM * 1.7f;
    private static final int PRESS_ALPHA = 36;
    private static final float PRESS_ICON_SCALE = 0.9f;
    private static final float SELECTED_ICON_SCALE = 1.12f;
    private static final int BADGE_CAP = 9;

    private static final FloatPropertyCompat<FloatingNavBar> EDGE_LEFT =
            new FloatPropertyCompat<FloatingNavBar>("navEdgeLeft") {
                @Override
                public float getValue(FloatingNavBar bar) {
                    return bar.edgeLeft;
                }

                @Override
                public void setValue(FloatingNavBar bar, float value) {
                    bar.edgeLeft = value;
                    bar.applyEdges();
                }
            };

    private static final FloatPropertyCompat<FloatingNavBar> EDGE_RIGHT =
            new FloatPropertyCompat<FloatingNavBar>("navEdgeRight") {
                @Override
                public float getValue(FloatingNavBar bar) {
                    return bar.edgeRight;
                }

                @Override
                public void setValue(FloatingNavBar bar, float value) {
                    bar.edgeRight = value;
                    bar.applyEdges();
                }
            };

    private final View capsule;
    private final View indicator;
    private final LinearLayout tabsRow;
    private final ImageView actionButton;
    private final View actionRing;
    private boolean hasAction;
    private int actionSlot;
    private final List<Holder> holders = new ArrayList<>();
    private final List<View> followers = new ArrayList<>();
    private final ArgbEvaluator evaluator = new ArgbEvaluator();
    private final SpringAnimation springLeft;
    private final SpringAnimation springRight;

    private final int sideMargin;
    private final int bottomMargin;
    private final int bottomMarginTight;
    private final int insetTight;
    private final int scrimFade;
    private final int tabsPadding;
    private final int labelGap;
    private final int maxWidth;
    private final int hideThreshold;
    private final int showThreshold;

    private int insetLeft;
    private int insetRight;
    private int insetBottom;

    private int selectedIndex;
    private int[] badgeCounts = new int[0];
    private OnTabSelectedListener listener;
    private OnPeekListener peekListener;
    private boolean peekActive;
    private boolean peekCancelSent;
    private int peekIndex;

    private int capsuleWidth;
    private int tabWidth;
    private boolean geometryReady;
    private boolean geometryDirty = true;

    private float edgeLeft;
    private float edgeRight;
    private int direction;
    private int runningSprings;

    private int accentColor;
    private int inactiveColor;

    private boolean barHidden;
    private float scrollAccumulator;
    private View scrollTarget;
    private RecyclerView.OnScrollListener recyclerScrollListener;

    public FloatingNavBar(@NonNull Context context) {
        this(context, null);
    }

    public FloatingNavBar(@NonNull Context context, @Nullable AttributeSet attrs) {
        this(context, attrs, 0);
    }

    public FloatingNavBar(@NonNull Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        LayoutInflater.from(context).inflate(R.layout.view_floating_nav, this, true);
        capsule = findViewById(R.id.nav_capsule);
        indicator = findViewById(R.id.nav_indicator);
        tabsRow = findViewById(R.id.nav_tabs);
        actionButton = findViewById(R.id.nav_action);
        actionRing = findViewById(R.id.nav_action_ring);

        sideMargin = getResources().getDimensionPixelSize(R.dimen.nav_margin_side);
        bottomMargin = getResources().getDimensionPixelSize(R.dimen.nav_margin_bottom);
        bottomMarginTight = getResources().getDimensionPixelSize(R.dimen.nav_margin_bottom_tight);
        insetTight = getResources().getDimensionPixelSize(R.dimen.nav_inset_tight);
        scrimFade = getResources().getDimensionPixelSize(R.dimen.nav_scrim_fade);
        tabsPadding = getResources().getDimensionPixelSize(R.dimen.nav_padding);
        labelGap = getResources().getDimensionPixelSize(R.dimen.nav_label_gap);
        maxWidth = getResources().getDimensionPixelSize(R.dimen.nav_max_width);
        hideThreshold = getResources().getDimensionPixelSize(R.dimen.nav_hide_threshold);
        showThreshold = getResources().getDimensionPixelSize(R.dimen.nav_show_threshold);

        setClipChildren(false);
        setClipToPadding(false);
        capsule.setSaveFromParentEnabled(false);
        capsule.setContentDescription(getContext().getString(R.string.nav_bar_description));
        indicator.setVisibility(INVISIBLE);
        indicator.setBackground(new NavIndicatorDrawable(getResources().getDisplayMetrics().density));
        actionButton.setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View view, Outline outline) {
                float d = view.getResources().getDisplayMetrics().density;
                outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), 20 * d);
            }
        });
        setBackgroundResource(R.drawable.bg_nav_scrim);
        applyShadowColors();
        refreshColors();
        setPadding(sideMargin, scrimFade, sideMargin, effectiveBottomMargin(0));

        springLeft = createSpring(EDGE_LEFT);
        springRight = createSpring(EDGE_RIGHT);

        ViewCompat.setOnApplyWindowInsetsListener(this, (v, insets) -> {
            androidx.core.graphics.Insets bars = insets.getInsets(
                    WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout());
            applyInsets(bars.left, bars.right, bars.bottom);
            return insets;
        });
    }

    private SpringAnimation createSpring(FloatPropertyCompat<FloatingNavBar> property) {
        SpringAnimation animation = new SpringAnimation(this, property);
        SpringForce force = new SpringForce();
        force.setDampingRatio(DAMPING_RATIO);
        force.setStiffness(STIFFNESS_TRAILING);
        animation.setSpring(force);
        animation.setMinimumVisibleChange(DynamicAnimation.MIN_VISIBLE_CHANGE_PIXELS);
        animation.addEndListener((a, canceled, value, velocity) -> onSpringEnd());
        return animation;
    }

    public void setTabs(@NonNull List<Tab> tabs) {
        cancelSprings();
        holders.clear();
        LayoutInflater inflater = LayoutInflater.from(getContext());
        for (int i = 0; i < tabs.size(); i++) {
            final int index = i;
            Tab tab = tabs.get(i);
            Holder h = new Holder();
            h.root = inflater.inflate(R.layout.item_floating_nav_tab, tabsRow, false);
            h.icon = h.root.findViewById(R.id.nav_tab_icon);
            h.label = h.root.findViewById(R.id.nav_tab_label);
            h.labelBox = h.root.findViewById(R.id.nav_tab_label_box);
            h.badge = h.root.findViewById(R.id.nav_tab_badge);
            h.description = tab.description;
            h.icon.setImageResource(tab.iconRes);
            h.label.setText(tab.label);
            h.root.setTag(R.id.tag_motion, Boolean.TRUE);
            h.root.setBackground(pressBackground());
            h.root.setOnTouchListener((v, ev) -> {
                int action = ev.getActionMasked();
                if (action == MotionEvent.ACTION_DOWN) {
                    pressIcon(h, true);
                } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                    pressIcon(h, false);
                }
                return false;
            });
            h.root.setOnClickListener(v -> onTabClicked(index));
            h.root.setOnLongClickListener(v -> beginPeek(index));
            ViewCompat.setAccessibilityDelegate(h.root, new AccessibilityDelegateCompat() {
                @Override
                public void onInitializeAccessibilityNodeInfo(@NonNull View host, @NonNull AccessibilityNodeInfoCompat info) {
                    super.onInitializeAccessibilityNodeInfo(host, info);
                    info.setSelected(host.isSelected());
                    info.setClassName("android.app.ActionBar$Tab");
                }
            });
            holders.add(h);
        }
        rebuildRow();
        if (badgeCounts.length < holders.size()) badgeCounts = Arrays.copyOf(badgeCounts, holders.size());
        selectedIndex = holders.isEmpty() ? 0 : Math.max(0, Math.min(selectedIndex, holders.size() - 1));
        indicator.setVisibility(holders.isEmpty() ? INVISIBLE : VISIBLE);
        for (int i = 0; i < holders.size(); i++) renderBadge(i);
        updateSelectionState(false);
        geometryReady = false;
        geometryDirty = true;
        requestLayout();
    }

    private void rebuildRow() {
        tabsRow.removeAllViews();
        actionSlot = holders.size() / 2;
        for (int i = 0; i < holders.size(); i++) {
            if (hasAction && i == actionSlot) tabsRow.addView(newSpacer());
            tabsRow.addView(holders.get(i).root);
        }
        if (hasAction && actionSlot >= holders.size()) tabsRow.addView(newSpacer());
    }

    private View newSpacer() {
        View spacer = new View(getContext());
        spacer.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));
        spacer.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        return spacer;
    }

    public void setAction(@DrawableRes int iconRes, @NonNull CharSequence description,
                          @NonNull final OnClickListener onClick) {
        hasAction = true;
        actionButton.setImageResource(iconRes);
        actionButton.setColorFilter(actionIconColor(), PorterDuff.Mode.SRC_IN);
        actionButton.setContentDescription(description);
        actionButton.setVisibility(VISIBLE);
        actionRing.setVisibility(VISIBLE);
        actionButton.setOnTouchListener((v, ev) -> {
            if (!Motion.animationsEnabled(getContext())) return false;
            int action = ev.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN) {
                springScale(v, 0.94f, MotionTokens.DAMPING_ACTION_PRESS, SpringForce.STIFFNESS_HIGH);
            } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                springScale(v, 1f, MotionTokens.DAMPING_PRESS_RELEASE, SpringForce.STIFFNESS_MEDIUM);
            }
            return false;
        });
        actionButton.setOnClickListener(v -> {
            v.performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY);
            onClick.onClick(v);
        });
        applyActionShadow();
        rebuildRow();
        geometryDirty = true;
        requestLayout();
    }

    public void pulseAction() {
        if (!hasAction || !Motion.animationsEnabled(getContext())) return;
        actionButton.setScaleX(0.9f);
        actionButton.setScaleY(0.9f);
        springScale(actionButton, 1f, MotionTokens.DAMPING_PRESS_RELEASE, SpringForce.STIFFNESS_MEDIUM);
    }

    private static void springScale(View v, float target, float damping, float stiffness) {
        DynamicAnimation.ViewProperty[] props = {DynamicAnimation.SCALE_X, DynamicAnimation.SCALE_Y};
        for (DynamicAnimation.ViewProperty prop : props) {
            SpringAnimation animation = new SpringAnimation(v, prop);
            SpringForce force = new SpringForce(target);
            force.setDampingRatio(damping);
            force.setStiffness(stiffness);
            animation.setSpring(force);
            animation.start();
        }
    }

    private void applyActionShadow() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            int glow = ColorUtils.setAlphaComponent(accentColor, 150);
            actionButton.setOutlineAmbientShadowColor(glow);
            actionButton.setOutlineSpotShadowColor(glow);
        }
    }

    public void setSelectedTab(int index, boolean animated) {
        select(index, animated, false);
    }

    public void setOnPeekListener(@Nullable OnPeekListener l) {
        peekListener = l;
    }

    private boolean beginPeek(int index) {
        if (peekListener == null || peekActive) return false;
        peekActive = true;
        peekCancelSent = false;
        peekIndex = index;
        performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
        peekListener.onPeekStart(index);
        return true;
    }

    private int indexAt(float rawX) {
        if (tabWidth <= 0) return -1;
        int[] loc = new int[2];
        capsule.getLocationOnScreen(loc);
        int total = holders.size() + (hasAction ? 1 : 0);
        int slot = (int) ((rawX - loc[0] - tabsPadding) / tabWidth);
        slot = Math.max(0, Math.min(total - 1, slot));
        for (int i = 0; i < holders.size(); i++) if (slotOf(i) == slot) return i;
        return -1;
    }

    private void finishPeek(boolean commit) {
        if (!peekActive) return;
        peekActive = false;
        int index = peekIndex;
        if (peekListener != null) peekListener.onPeekEnd(commit);
        if (commit && index != selectedIndex) select(index, !instantSelect, true);
    }

    @Override
    public boolean dispatchTouchEvent(MotionEvent ev) {
        if (!peekActive) return super.dispatchTouchEvent(ev);
        if (!peekCancelSent) {
            peekCancelSent = true;
            MotionEvent cancel = MotionEvent.obtain(ev);
            cancel.setAction(MotionEvent.ACTION_CANCEL);
            super.dispatchTouchEvent(cancel);
            cancel.recycle();
        }
        switch (ev.getActionMasked()) {
            case MotionEvent.ACTION_MOVE: {
                int index = indexAt(ev.getRawX());
                if (index >= 0 && index != peekIndex) {
                    peekIndex = index;
                    performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                    if (peekListener != null) peekListener.onPeekChange(index);
                }
                break;
            }
            case MotionEvent.ACTION_UP:
                finishPeek(true);
                break;
            case MotionEvent.ACTION_CANCEL:
                finishPeek(false);
                break;
            default:
                break;
        }
        return true;
    }

    public int getSelectedTab() {
        return selectedIndex;
    }

    public int getTabCount() {
        return holders.size();
    }

    public void setOnTabSelectedListener(@Nullable OnTabSelectedListener listener) {
        this.listener = listener;
    }

    public void setBadge(int index, int count) {
        if (index < 0) return;
        if (badgeCounts.length <= index) badgeCounts = Arrays.copyOf(badgeCounts, index + 1);
        badgeCounts[index] = Math.max(0, count);
        if (index < holders.size()) renderBadge(index);
    }

    public int getBadge(int index) {
        return index >= 0 && index < badgeCounts.length ? badgeCounts[index] : 0;
    }

    public void addFollower(@Nullable View view) {
        if (view != null && !followers.contains(view)) followers.add(view);
    }

    public void clearFollowers() {
        followers.clear();
    }

    public void attachToScrollingView(@Nullable View view) {
        detachFromScrollingView();
        if (view == null) return;
        scrollTarget = view;
        scrollAccumulator = 0f;
        if (view instanceof RecyclerView) {
            final RecyclerView recycler = (RecyclerView) view;
            recyclerScrollListener = new RecyclerView.OnScrollListener() {
                @Override
                public void onScrolled(@NonNull RecyclerView rv, int dx, int dy) {
                    onScrollDelta(dy, !rv.canScrollVertically(-1));
                }
            };
            recycler.addOnScrollListener(recyclerScrollListener);
        } else {
            view.setOnScrollChangeListener((v, scrollX, scrollY, oldScrollX, oldScrollY) ->
                    onScrollDelta(scrollY - oldScrollY, scrollY <= 0));
        }
    }

    public void detachFromScrollingView() {
        if (scrollTarget instanceof RecyclerView && recyclerScrollListener != null) {
            ((RecyclerView) scrollTarget).removeOnScrollListener(recyclerScrollListener);
        } else if (scrollTarget != null) {
            scrollTarget.setOnScrollChangeListener(null);
        }
        recyclerScrollListener = null;
        scrollTarget = null;
    }

    public void show(boolean animated) {
        setBarHidden(false, animated);
    }

    public void hide(boolean animated) {
        setBarHidden(true, animated);
    }

    public boolean isBarHidden() {
        return barHidden;
    }

    public int getOccupiedHeight() {
        return capsule.getHeight() + getPaddingBottom();
    }

    private void onScrollDelta(int dy, boolean atTop) {
        if (atTop) {
            scrollAccumulator = 0f;
            show(true);
            return;
        }
        if (dy == 0) return;
        if ((dy > 0) != (scrollAccumulator > 0)) scrollAccumulator = 0f;
        scrollAccumulator += dy;
        if (scrollAccumulator > hideThreshold) {
            hide(true);
            scrollAccumulator = 0f;
        } else if (scrollAccumulator < -showThreshold) {
            show(true);
            scrollAccumulator = 0f;
        }
    }

    private void setBarHidden(boolean hide, boolean animated) {
        if (barHidden == hide) return;
        barHidden = hide;
        setImportantForAccessibility(hide
                ? IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
                : IMPORTANT_FOR_ACCESSIBILITY_AUTO);
        float distance = hide ? getOccupiedHeight() + getResources().getDimension(R.dimen.nav_elevation) : 0f;
        float followerDistance = hide ? getOccupiedHeight() : 0f;
        float targetAlpha = hide ? 0f : 1f;
        animate().cancel();
        for (View f : followers) f.animate().cancel();
        if (!animated || !isLaidOut() || !Motion.animationsEnabled(getContext())) {
            setTranslationY(distance);
            setAlpha(targetAlpha);
            for (View f : followers) f.setTranslationY(followerDistance);
            return;
        }
        long duration = MotionTokens.DUR_NORMAL;
        android.view.animation.Interpolator interpolator = hide ? MotionTokens.EXIT : MotionTokens.ENTER;
        animate().translationY(distance).alpha(targetAlpha).setDuration(duration).setInterpolator(interpolator).start();
        for (View f : followers) {
            f.animate().translationY(followerDistance).setDuration(duration).setInterpolator(interpolator).start();
        }
    }

    private void applyInsets(int left, int right, int bottom) {
        if (insetLeft == left && insetRight == right && insetBottom == bottom) return;
        insetLeft = left;
        insetRight = right;
        insetBottom = bottom;
        setPadding(sideMargin + left, scrimFade, sideMargin + right, effectiveBottomMargin(bottom) + bottom);
    }

    private int effectiveBottomMargin(int bottomInset) {
        return bottomInset < insetTight ? Math.max(bottomMargin, bottomMarginTight) : bottomMargin;
    }

    private void refreshScrim() {
        Drawable background = getBackground();
        if (background == null) return;
        Drawable mutated = background.mutate();
        if (mutated instanceof GradientDrawable) {
            int solid = Ui.attr(getContext(), android.R.attr.colorBackground) | 0xFF000000;
            ((GradientDrawable) mutated).setColors(new int[]{ColorUtils.setAlphaComponent(solid, 0), solid});
        }
    }

    private void onTabClicked(int index) {
        if (index == selectedIndex) {
            if (listener != null) listener.onTabReselected(index);
            return;
        }
        select(index, !instantSelect, true);
    }

    private boolean instantSelect;

    public void setInstantSelect(boolean instant) {
        instantSelect = instant;
    }

    private void select(int index, boolean animated, boolean fromUser) {
        if (holders.isEmpty()) {
            selectedIndex = Math.max(0, index);
            return;
        }
        int clamped = Math.max(0, Math.min(index, holders.size() - 1));
        boolean changed = clamped != selectedIndex;
        selectedIndex = clamped;
        updateSelectionState(animated && changed);
        if (changed && fromUser) performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
        if (geometryReady) {
            boolean slide = animated && changed && Motion.animationsEnabled(getContext());
            moveIndicator(slide);
        } else {
            geometryDirty = true;
        }
        if (changed && listener != null) listener.onTabSelected(clamped, fromUser);
    }

    private void updateSelectionState(boolean animated) {
        String selectedText = getContext().getString(R.string.nav_state_selected);
        for (int i = 0; i < holders.size(); i++) {
            Holder h = holders.get(i);
            boolean selected = i == selectedIndex;
            h.root.setSelected(selected);
            ViewCompat.setStateDescription(h.root, selected ? selectedText : null);
            updateDescription(i);
            setLabelShown(h, true, false);
            setIconScale(h, selected, animated);
        }
    }

    private void setIconScale(Holder h, boolean selected, boolean animated) {
        float scale = selected ? SELECTED_ICON_SCALE : 1f;
        h.icon.animate().cancel();
        if (!animated || !Motion.animationsEnabled(getContext())) {
            h.icon.setScaleX(scale);
            h.icon.setScaleY(scale);
            return;
        }
        h.icon.animate().scaleX(scale).scaleY(scale)
                .setDuration(MotionTokens.DUR_NORMAL)
                .setInterpolator(MotionTokens.ENTER)
                .start();
    }

    private void setLabelShown(Holder h, boolean shown, boolean animated) {
        if (h.labelInit && h.labelShown == shown) return;
        h.labelInit = true;
        h.labelShown = shown;
        if (h.labelAnim != null) h.labelAnim.cancel();
        float target = shown ? 1f : 0f;
        if (!animated || !Motion.animationsEnabled(getContext())) {
            applyLabelFraction(h, target);
            return;
        }
        ValueAnimator animator = ValueAnimator.ofFloat(h.labelFraction, target);
        animator.setDuration(MotionTokens.DUR_NORMAL);
        animator.setInterpolator(MotionTokens.ENTER);
        animator.addUpdateListener(a -> applyLabelFraction(h, (Float) a.getAnimatedValue()));
        h.labelAnim = animator;
        animator.start();
    }

    private void applyLabelFraction(Holder h, float fraction) {
        h.labelFraction = fraction;
        int full = labelNaturalHeight(h);
        int height = Math.round(full * fraction);
        int gap = Math.round(labelGap * fraction);
        ViewGroup.MarginLayoutParams lp = (ViewGroup.MarginLayoutParams) h.labelBox.getLayoutParams();
        if (lp.height != height || lp.topMargin != gap) {
            lp.height = height;
            lp.topMargin = gap;
            h.labelBox.setLayoutParams(lp);
        }
        h.label.setScaleX(1f);
        h.label.setAlpha(fraction * fraction);
        int visibility = fraction <= 0.001f ? View.INVISIBLE : View.VISIBLE;
        if (h.label.getVisibility() != visibility) h.label.setVisibility(visibility);
    }

    private int labelNaturalHeight(Holder h) {
        if (h.labelFull > 0) return h.labelFull;
        int measured = h.label.getLineHeight();
        h.labelFull = measured > 0 ? measured : (int) (14 * getResources().getDisplayMetrics().density);
        return h.labelFull;
    }

    private void fitLabels() {
        if (tabWidth <= 0) return;
        android.util.DisplayMetrics dm = getResources().getDisplayMetrics();
        float avail = tabWidth - 8 * dm.density;
        float max = getResources().getDimension(R.dimen.nav_label_max_size);
        float min = getResources().getDimension(R.dimen.nav_label_min_size);
        float step = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 0.5f, dm);
        for (Holder h : holders) {
            CharSequence text = h.label.getText();
            TextPaint paint = new TextPaint(h.label.getPaint());
            float size = max;
            paint.setTextSize(size);
            while (size > min && paint.measureText(text, 0, text.length()) > avail) {
                size -= step;
                paint.setTextSize(size);
            }
            if (Math.abs(h.label.getTextSize() - size) > 0.25f) {
                h.label.setTextSize(TypedValue.COMPLEX_UNIT_PX, size);
                h.labelFull = 0;
            }
        }
    }

    private void renderBadge(int index) {
        Holder h = holders.get(index);
        int count = index < badgeCounts.length ? badgeCounts[index] : 0;
        if (count <= 0) {
            h.badge.setVisibility(View.GONE);
        } else {
            CharSequence text = count > BADGE_CAP
                    ? getContext().getString(R.string.nav_badge_overflow)
                    : Integer.toString(count);
            if (!text.toString().contentEquals(h.badge.getText())) h.badge.setText(text);
            h.badge.setVisibility(View.VISIBLE);
        }
        updateDescription(index);
    }

    private void updateDescription(int index) {
        Holder h = holders.get(index);
        int count = index < badgeCounts.length ? badgeCounts[index] : 0;
        h.root.setContentDescription(count > 0
                ? getContext().getString(R.string.nav_badge_description, h.description, count)
                : h.description);
    }

    private int slotOf(int index) {
        boolean rtl = getLayoutDirection() == LAYOUT_DIRECTION_RTL;
        int total = holders.size() + (hasAction ? 1 : 0);
        int slot = hasAction && index >= actionSlot ? index + 1 : index;
        return rtl ? total - 1 - slot : slot;
    }

    private float slotLeft(int index) {
        return tabsPadding + slotOf(index) * (float) tabWidth;
    }

    private void moveIndicator(boolean animated) {
        float targetLeft = slotLeft(selectedIndex);
        float targetRight = targetLeft + tabWidth;
        if (!animated) {
            cancelSprings();
            snapTo(targetLeft, targetRight);
            return;
        }
        if (targetLeft == edgeLeft && runningSprings == 0) return;
        direction = targetLeft >= edgeLeft ? 1 : -1;
        springLeft.getSpring().setStiffness(direction > 0 ? STIFFNESS_TRAILING : STIFFNESS_LEADING);
        springRight.getSpring().setStiffness(direction > 0 ? STIFFNESS_LEADING : STIFFNESS_TRAILING);
        startSpring(springLeft, targetLeft);
        startSpring(springRight, targetRight);
    }

    private void startSpring(SpringAnimation spring, float target) {
        if (!spring.isRunning()) {
            runningSprings++;
            if (runningSprings == 1) indicator.setLayerType(LAYER_TYPE_HARDWARE, null);
        }
        spring.animateToFinalPosition(target);
    }

    private void onSpringEnd() {
        runningSprings = Math.max(0, runningSprings - 1);
        if (runningSprings > 0) return;
        indicator.setLayerType(LAYER_TYPE_NONE, null);
        if (geometryReady && !holders.isEmpty()) {
            float left = slotLeft(selectedIndex);
            snapTo(left, left + tabWidth);
        }
    }

    private void cancelSprings() {
        if (springLeft.isRunning()) springLeft.cancel();
        if (springRight.isRunning()) springRight.cancel();
    }

    private void snapTo(float left, float right) {
        edgeLeft = left;
        edgeRight = right;
        direction = 0;
        applyEdges();
    }

    private void applyEdges() {
        if (tabWidth <= 0) return;
        boolean moving = runningSprings > 0;
        float scale = moving ? (edgeRight - edgeLeft) / tabWidth : 1f;
        boolean pivotAtStart = direction >= 0;
        float pivot = pivotAtStart ? 0f : tabWidth;
        if (indicator.getPivotX() != pivot) indicator.setPivotX(pivot);
        indicator.setScaleX(scale);
        indicator.setTranslationX(pivotAtStart ? edgeLeft : edgeRight - tabWidth);
        updateColors((edgeLeft + edgeRight) * 0.5f);
    }

    private void updateColors(float center) {
        if (tabWidth <= 0) return;
        for (int i = 0; i < holders.size(); i++) {
            Holder h = holders.get(i);
            float tabCenter = slotLeft(i) + tabWidth * 0.5f;
            float closeness = 1f - Math.abs(center - tabCenter) / tabWidth;
            if (closeness < 0f) closeness = 0f;
            else if (closeness > 1f) closeness = 1f;
            int color = (Integer) evaluator.evaluate(closeness, inactiveColor, accentColor);
            if (color != h.lastColor) {
                h.lastColor = color;
                h.icon.setColorFilter(color, PorterDuff.Mode.SRC_IN);
                h.label.setTextColor(color);
            }
        }
    }

    private void refreshColors() {
        accentColor = Ui.attr(getContext(), R.attr.cmPrimary);
        inactiveColor = getContext().getColor(R.color.nav_inactive);
        Drawable background = indicator.getBackground();
        if (background instanceof NavIndicatorDrawable) {
            ((NavIndicatorDrawable) background).setAccent(accentColor);
        }
        for (Holder h : holders) {
            h.lastColor = Integer.MIN_VALUE;
            h.root.setBackground(pressBackground());
        }
        refreshScrim();
        if (hasAction) {
            actionButton.setColorFilter(actionIconColor(), PorterDuff.Mode.SRC_IN);
            applyActionShadow();
        }
        if (geometryReady) applyEdges();
    }

    private int actionIconColor() {
        return Ui.attr(getContext(), android.R.attr.colorBackground) | 0xFF000000;
    }

    private Drawable pressBackground() {
        float d = getResources().getDisplayMetrics().density;
        GradientDrawable ghost = new GradientDrawable();
        ghost.setShape(GradientDrawable.RECTANGLE);
        ghost.setCornerRadius(22f * d);
        ghost.setColor(ColorUtils.setAlphaComponent(accentColor, PRESS_ALPHA));
        int horizontal = Math.round(5 * d);
        int vertical = Math.round(3 * d);
        StateListDrawable states = new StateListDrawable();
        states.addState(new int[]{android.R.attr.state_pressed},
                new InsetDrawable(ghost, horizontal, vertical, horizontal, vertical));
        states.addState(new int[0], new ColorDrawable(Color.TRANSPARENT));
        states.setEnterFadeDuration(90);
        states.setExitFadeDuration(220);
        return states;
    }

    private void pressIcon(Holder h, boolean down) {
        if (!Motion.animationsEnabled(getContext())) return;
        float base = holders.indexOf(h) == selectedIndex ? SELECTED_ICON_SCALE : 1f;
        float target = down ? base * PRESS_ICON_SCALE : base;
        h.icon.animate().cancel();
        h.icon.animate().scaleX(target).scaleY(target)
                .setDuration(down ? 110L : MotionTokens.PRESS_UP_MS)
                .setInterpolator(down ? MotionTokens.ENTER : MotionTokens.SPRING)
                .start();
    }

    private void applyShadowColors() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            int shadow = getContext().getColor(R.color.nav_shadow);
            capsule.setOutlineAmbientShadowColor(shadow);
            capsule.setOutlineSpotShadowColor(shadow);
        }
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        refreshColors();
        ViewCompat.requestApplyInsets(this);
    }

    @Override
    protected void onDetachedFromWindow() {
        cancelSprings();
        detachFromScrollingView();
        animate().cancel();
        for (Holder h : holders) {
            if (h.labelAnim != null) h.labelAnim.cancel();
            h.icon.animate().cancel();
        }
        super.onDetachedFromWindow();
    }

    @Override
    public void onRtlPropertiesChanged(int layoutDirection) {
        super.onRtlPropertiesChanged(layoutDirection);
        geometryDirty = true;
        if (geometryReady) requestLayout();
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int available = MeasureSpec.getMode(widthMeasureSpec) == MeasureSpec.UNSPECIFIED
                ? maxWidth
                : MeasureSpec.getSize(widthMeasureSpec) - getPaddingLeft() - getPaddingRight();
        capsuleWidth = Math.max(0, Math.min(available, maxWidth));
        int count = Math.max(1, holders.size() + (hasAction ? 1 : 0));
        tabWidth = Math.max(0, (capsuleWidth - 2 * tabsPadding) / count);
        ViewGroup.LayoutParams capsuleParams = capsule.getLayoutParams();
        if (capsuleParams.width != capsuleWidth) capsuleParams.width = capsuleWidth;
        ViewGroup.LayoutParams indicatorParams = indicator.getLayoutParams();
        if (indicatorParams.width != tabWidth) indicatorParams.width = tabWidth;
        fitLabels();
        super.onMeasure(widthMeasureSpec, heightMeasureSpec);
    }

    @Override
    protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
        super.onLayout(changed, left, top, right, bottom);
        boolean ready = tabWidth > 0 && !holders.isEmpty();
        boolean wasReady = geometryReady;
        geometryReady = ready;
        if (ready && (changed || !wasReady || geometryDirty)) {
            geometryDirty = false;
            cancelSprings();
            float targetLeft = slotLeft(selectedIndex);
            snapTo(targetLeft, targetLeft + tabWidth);
            for (Holder h : holders) {
                if (h.labelAnim == null || !h.labelAnim.isRunning()) applyLabelFraction(h, h.labelFraction);
            }
        }
    }

    @Nullable
    @Override
    protected Parcelable onSaveInstanceState() {
        SavedState state = new SavedState(super.onSaveInstanceState());
        state.selected = selectedIndex;
        state.badges = badgeCounts.clone();
        return state;
    }

    @Override
    protected void onRestoreInstanceState(Parcelable state) {
        if (!(state instanceof SavedState)) {
            super.onRestoreInstanceState(state);
            return;
        }
        SavedState saved = (SavedState) state;
        super.onRestoreInstanceState(saved.getSuperState());
        if (saved.badges != null) {
            badgeCounts = saved.badges.clone();
            for (int i = 0; i < holders.size(); i++) renderBadge(i);
        }
        if (holders.isEmpty()) {
            selectedIndex = Math.max(0, saved.selected);
        } else {
            int clamped = Math.max(0, Math.min(saved.selected, holders.size() - 1));
            selectedIndex = clamped;
            updateSelectionState(false);
            if (geometryReady) {
                cancelSprings();
                float targetLeft = slotLeft(selectedIndex);
                snapTo(targetLeft, targetLeft + tabWidth);
            } else {
                geometryDirty = true;
            }
        }
    }

    static final class SavedState extends BaseSavedState {
        int selected;
        int[] badges;

        SavedState(Parcelable superState) {
            super(superState);
        }

        private SavedState(Parcel in) {
            super(in);
            selected = in.readInt();
            badges = in.createIntArray();
        }

        @Override
        public void writeToParcel(Parcel out, int flags) {
            super.writeToParcel(out, flags);
            out.writeInt(selected);
            out.writeIntArray(badges);
        }

        public static final Parcelable.Creator<SavedState> CREATOR = new Parcelable.Creator<SavedState>() {
            @Override
            public SavedState createFromParcel(Parcel in) {
                return new SavedState(in);
            }

            @Override
            public SavedState[] newArray(int size) {
                return new SavedState[size];
            }
        };
    }
}
