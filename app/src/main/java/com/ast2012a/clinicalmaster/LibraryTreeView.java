package com.ast2012a.clinicalmaster;

import android.animation.ValueAnimator;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PathMeasure;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.util.AttributeSet;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.LinearInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * Library screen as a mind-map tree: root, an always-open search branch, and collapsible group
 * capsules. Layout is manual so the connector lines follow every animation frame.
 */
public class LibraryTreeView extends ViewGroup {
    static final class Node {
        final String key;
        final int title;
        final int icon;
        final Class<?> target;
        final boolean settings;

        Node(String key, int title, int icon, Class<?> target, boolean settings) {
            this.key = key;
            this.title = title;
            this.icon = icon;
            this.target = target;
            this.settings = settings;
        }
    }

    static final class Group {
        final int title;
        final int icon;
        final Node[] nodes;

        Group(int title, int icon, Node... nodes) {
            this.title = title;
            this.icon = icon;
            this.nodes = nodes;
        }
    }

    interface Listener {
        void onOpen(Node n);

        void onSettings(Node n);
    }

    private final float dens;
    private final float scale;
    private final float fontScale;
    private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint glow = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint flow = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint ring = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final Path seg = new Path();
    private final PathMeasure pm = new PathMeasure();
    private final Rect rootR = new Rect();

    private Listener listener;
    private Node[] heroes = new Node[0];
    private Group[] groups = new Group[0];
    private View root;
    private PulseView pulseView;
    private View[] heroCap;
    private Rect[] heroR;
    private View[] groupCap;
    private TextView[] badge;
    private ImageView[] chevron;
    private View[][] leafCap;
    private Rect[] groupR;
    private Rect[][] leafR;
    private float[] frac;
    private boolean[] open;
    private ValueAnimator[] anims;
    private float intro;
    private float ticker;
    private boolean introDone;
    private boolean rtl;
    private int totalH;
    private ValueAnimator introAnim;
    private ValueAnimator tickAnim;
    private Node litNode;
    private int primary;

    public LibraryTreeView(Context c) {
        this(c, null);
    }

    public LibraryTreeView(Context c, AttributeSet a) {
        super(c, a);
        dens = c.getResources().getDisplayMetrics().density;
        int widthDp = c.getResources().getConfiguration().screenWidthDp;
        scale = Math.max(0.86f, Math.min(1.3f, widthDp / 390f));
        fontScale = Math.max(0.92f, Math.min(1.18f, scale));
        setWillNotDraw(false);
        setClipChildren(false);
        setClipToPadding(false);
        setPadding(Math.round(12 * dens * scale), Math.round(12 * dens * scale),
                Math.round(12 * dens * scale), Math.round(12 * dens * scale));
        primary = Ui.attr(c, R.attr.cmPrimary);
        for (Paint p : new Paint[]{line, glow, flow, ring}) {
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeCap(Paint.Cap.ROUND);
            p.setColor(primary);
        }
        line.setStrokeWidth(dp(1.6f));
        line.setAlpha(95);
        glow.setStrokeWidth(dp(7f));
        glow.setAlpha(55);
        flow.setStrokeWidth(dp(2.6f));
        ring.setStrokeWidth(dp(2f));
    }

    private int dp(float v) {
        return Math.round(v * dens * scale);
    }

    private boolean animOn() {
        Context c = getContext();
        return Motion.animationsEnabled(c) && !Motion.isReduceMotion(c);
    }

    // ---------------------------------------------------------------- building

    void setData(Node[] h, Group[] g, Listener l) {
        removeAllViews();
        heroes = h;
        heroCap = new View[h.length];
        heroR = new Rect[h.length];
        groups = g;
        listener = l;
        int n = g.length;
        frac = new float[n];
        open = new boolean[n];
        anims = new ValueAnimator[n];
        groupR = new Rect[n];
        leafR = new Rect[n][];
        groupCap = new View[n];
        badge = new TextView[n];
        chevron = new ImageView[n];
        leafCap = new View[n][];
        root = rootView();
        pulseView = new PulseView(getContext());
        pulseView.configure(dp(28), dp(7), dp(3));
        addView(pulseView);
        addView(root);
        for (int hi = 0; hi < h.length; hi++) {
            heroR[hi] = new Rect();
            heroCap[hi] = capsule(h[hi], true);
            addView(heroCap[hi]);
        }
        for (int gi = 0; gi < n; gi++) {
            final int idx = gi;
            groupR[gi] = new Rect();
            groupCap[gi] = groupView(g[gi], gi);
            groupCap[gi].setOnClickListener(v -> setOpen(idx, !open[idx], true));
            Ui.applyPressFeedback(groupCap[gi]);
            addView(groupCap[gi]);
            badge[gi] = badgeView(g[gi].nodes.length);
            addView(badge[gi]);
            leafR[gi] = new Rect[g[gi].nodes.length];
            leafCap[gi] = new View[g[gi].nodes.length];
            for (int li = 0; li < g[gi].nodes.length; li++) {
                leafR[gi][li] = new Rect();
                leafCap[gi][li] = capsule(g[gi].nodes[li], false);
                addView(leafCap[gi][li]);
            }
        }
        intro = animOn() ? 0f : 1f;
        introDone = !animOn();
        applyState();
        if (isAttachedToWindow()) startIntro();
    }

    int getOpenMask() {
        int m = 0;
        for (int i = 0; open != null && i < open.length; i++) if (open[i]) m |= 1 << i;
        return m;
    }

    void setOpenMask(int mask) {
        for (int i = 0; open != null && i < open.length; i++) {
            open[i] = (mask >> i & 1) != 0;
            frac[i] = open[i] ? 1f : 0f;
        }
        applyState();
        requestLayout();
        ensureTick();
    }

    private View rootView() {
        int s = dp(56);
        FrameLayout f = new FrameLayout(getContext());
        GradientDrawable bg = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{Ui.attr(getContext(), R.attr.cmPrimary), Ui.attr(getContext(), R.attr.cmPrimaryDark)});
        bg.setShape(GradientDrawable.OVAL);
        f.setBackground(bg);
        ImageView i = new ImageView(getContext());
        i.setImageResource(R.drawable.ic_book);
        i.setImageTintList(ColorStateList.valueOf(Ui.attr(getContext(), R.attr.cmOnPrimary)));
        f.addView(i, new FrameLayout.LayoutParams(dp(28), dp(28), Gravity.CENTER));
        f.setLayoutParams(new LayoutParams(s, s));
        return f;
    }

    private GradientDrawable pill(int fill, int stroke, float strokeDp) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(fill);
        g.setCornerRadius(dp(40));
        g.setStroke(dp(strokeDp), stroke);
        return g;
    }

    private View disc(int res, int size, boolean filled) {
        Context c = getContext();
        FrameLayout f = new FrameLayout(c);
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.OVAL);
        d.setColor(filled ? primary : Ui.attr(c, R.attr.cmSurface2));
        f.setBackground(d);
        ImageView i = new ImageView(c);
        i.setImageResource(res);
        i.setImageTintList(ColorStateList.valueOf(filled ? Ui.attr(c, R.attr.cmOnPrimary) : primary));
        int s = Math.round(size * 0.55f);
        f.addView(i, new FrameLayout.LayoutParams(s, s, Gravity.CENTER));
        f.setLayoutParams(new LinearLayout.LayoutParams(size, size));
        return f;
    }

    private TextView label(int res, float sp, boolean bold) {
        TextView t = new TextView(getContext());
        t.setText(res);
        t.setTextSize(sp * fontScale);
        t.setTypeface(null, bold ? Typeface.BOLD : Typeface.NORMAL);
        t.setTextColor(Ui.attr(getContext(), android.R.attr.textColorPrimary));
        t.setMaxLines(2);
        t.setEllipsize(TextUtils.TruncateAt.END);
        return t;
    }

    private View capsule(final Node nd, boolean hero) {
        Context c = getContext();
        LinearLayout box = new LinearLayout(c);
        box.setOrientation(LinearLayout.HORIZONTAL);
        box.setGravity(Gravity.CENTER_VERTICAL);
        int p = dp(5);
        box.setPadding(p, p, p, p);
        box.setBackground(pill(Ui.attr(c, R.attr.cmSurface1),
                hero ? primary : Ui.attr(c, R.attr.cmStroke), hero ? 1.5f : 1f));
        box.setClickable(true);
        box.setFocusable(true);
        int is = dp(hero ? 42 : 34);
        box.addView(disc(nd.icon, is, hero));
        TextView t = label(nd.title, hero ? 15f : 13f, hero);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f);
        lp.setMarginStart(dp(9));
        lp.setMarginEnd(dp(4));
        box.addView(t, lp);
        if (nd.settings) {
            ImageView g = new ImageView(c);
            g.setImageResource(R.drawable.ic_sliders);
            g.setImageTintList(ColorStateList.valueOf(primary));
            g.setPadding(dp(9), dp(9), dp(9), dp(9));
            g.setContentDescription(c.getString(R.string.lib_set_title, c.getString(nd.title)));
            g.setOnClickListener(v -> {
                if (listener != null) listener.onSettings(nd);
            });
            box.addView(g, new LinearLayout.LayoutParams(dp(38), dp(38)));
        }
        box.setOnClickListener(v -> openNode(nd, box));
        Ui.applyPressFeedback(box);
        return box;
    }

    private View groupView(Group g, int gi) {
        Context c = getContext();
        LinearLayout box = new LinearLayout(c);
        box.setOrientation(LinearLayout.HORIZONTAL);
        box.setGravity(Gravity.CENTER_VERTICAL);
        int p = dp(7);
        box.setPadding(p, p, p, p);
        box.setBackground(pill(Ui.attr(c, R.attr.cmSurface1), Ui.attr(c, R.attr.cmStroke), 1.5f));
        box.setClickable(true);
        box.setFocusable(true);
        box.addView(disc(g.icon, dp(28), false));
        TextView t = label(g.title, 13f, true);
        t.setMaxLines(1);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f);
        lp.setMarginStart(dp(6));
        box.addView(t, lp);
        ImageView ch = new ImageView(c);
        ch.setImageResource(R.drawable.ic_chevron_down);
        ch.setImageTintList(ColorStateList.valueOf(primary));
        box.addView(ch, new LinearLayout.LayoutParams(dp(16), dp(16)));
        chevron[gi] = ch;
        return box;
    }

    private TextView badgeView(int count) {
        TextView t = new TextView(getContext());
        t.setText(String.valueOf(count));
        t.setTextSize(11f * fontScale);
        t.setTypeface(null, Typeface.BOLD);
        t.setGravity(Gravity.CENTER);
        t.setTextColor(Ui.attr(getContext(), R.attr.cmOnPrimary));
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.OVAL);
        d.setColor(primary);
        t.setBackground(d);
        return t;
    }

    // ---------------------------------------------------------------- state

    private void setOpen(int gi, boolean o, boolean animate) {
        if (open[gi] == o) return;
        open[gi] = o;
        if (o) ensureTick();
        if (o && getWidth() < Math.round(600 * dens)) {
            for (int j = 0; j < open.length; j++) if (j != gi && open[j]) setOpen(j, false, animate);
        }
        if (anims[gi] != null) anims[gi].cancel();
        final int idx = gi;
        float to = o ? 1f : 0f;
        if (!animate || !animOn()) {
            frac[gi] = to;
            applyState();
            requestLayout();
            return;
        }
        ValueAnimator a = ValueAnimator.ofFloat(frac[gi], to);
        if (Perf.ON) Perf.hook(a, "LibraryTreeView:348");
        a.setDuration(MotionTokens.DUR_SLOW);
        a.setInterpolator(MotionTokens.ENTER);
        a.addUpdateListener(v -> {
            frac[idx] = (float) v.getAnimatedValue();
            applyState();
            requestLayout();
        });
        anims[gi] = a;
        a.start();
    }

    private void openNode(final Node nd, final View cap) {
        if (listener == null) return;
        litNode = nd;
        ensureTick();
        invalidate();
        cap.animate().scaleX(1.035f).scaleY(1.035f).setDuration(MotionTokens.DUR_FAST).start();
        postDelayed(() -> listener.onOpen(nd), animOn() ? 150 : 0);
        postDelayed(() -> {
            litNode = null;
            cap.animate().scaleX(1f).scaleY(1f).setDuration(MotionTokens.DUR_NORMAL).start();
            invalidate();
        }, 700);
    }

    private float groupOffset() {
        return 0.25f + 0.07f * Math.max(0, heroes.length - 1);
    }

    private static float c01(float v) {
        return v < 0 ? 0 : Math.min(v, 1f);
    }

    private static float ease(float x) {
        return 1f - (1f - x) * (1f - x) * (1f - x);
    }

    private void applyState() {
        if (root == null) return;
        float rp = ease(c01(intro / 0.35f));
        root.setAlpha(rp);
        root.setScaleX(0.6f + 0.4f * rp);
        root.setScaleY(0.6f + 0.4f * rp);
        for (int hi = 0; hi < heroes.length; hi++) {
            float sp = ease(c01((intro - 0.15f - hi * 0.07f) / 0.35f));
            heroCap[hi].setAlpha(sp);
            heroCap[hi].setTranslationX((rtl ? 1 : -1) * dp(18) * (1 - sp));
        }
        for (int gi = 0; gi < groups.length; gi++) {
            float gp = ease(c01((intro - groupOffset() - gi * 0.1f) / 0.35f));
            groupCap[gi].setAlpha(gp);
            groupCap[gi].setTranslationX((rtl ? 1 : -1) * dp(18) * (1 - gp));
            badge[gi].setAlpha(gp * (1f - frac[gi]));
            chevron[gi].setRotation(180f * frac[gi]);
            for (int li = 0; li < leafCap[gi].length; li++) {
                float a = ease(c01(frac[gi] * 1.5f - li * 0.18f));
                View v = leafCap[gi][li];
                v.setAlpha(a);
                v.setTranslationX((rtl ? 1 : -1) * dp(22) * (1 - a));
                v.setVisibility(frac[gi] <= 0.001f ? INVISIBLE : VISIBLE);
            }
        }
    }

    // ---------------------------------------------------------------- layout

    private void compute(int cw) {
        rtl = getLayoutDirection() == LAYOUT_DIRECTION_RTL;
        int rootS = dp(56);
        int g1 = dp(16);
        int groupW = cw >= Math.round(560 * dens) ? dp(150) : dp(106);
        int g2 = dp(16);
        int groupX = rootS + g1;
        int leafX = groupX + groupW + g2;
        int leafW = Math.max(dp(120), cw - leafX);
        int cols = leafW >= Math.round(420 * dens) ? 2 : 1;
        int gapX = dp(10);
        int gapY = dp(9);
        int cellW = (leafW - (cols - 1) * gapX) / cols;
        int leafH = dp(50);
        int heroH = dp(62);
        int groupH = dp(52);
        int blockGap = dp(18);
        int inPad = dp(6);
        int y = 0;
        int heroGap = dp(10);
        for (int hi = 0; hi < heroes.length; hi++) {
            int hx = mx(groupX, cw - groupX, cw);
            heroR[hi].set(hx, y, hx + cw - groupX, y + heroH);
            y += heroH + (hi == heroes.length - 1 ? blockGap : heroGap);
        }
        for (int gi = 0; gi < groups.length; gi++) {
            int n = groups[gi].nodes.length;
            int rows = (n + cols - 1) / cols;
            int leavesH = rows * leafH + (rows - 1) * gapY + 2 * inPad;
            int blockH = Math.max(groupH, Math.round(leavesH * frac[gi]));
            int gTop = y + (blockH - groupH) / 2;
            int gx = mx(groupX, groupW, cw);
            groupR[gi].set(gx, gTop, gx + groupW, gTop + groupH);
            int base = y + (blockH - leavesH) / 2 + inPad;
            for (int li = 0; li < n; li++) {
                int r = li / cols;
                int c = li % cols;
                int lx = mx(leafX + c * (cellW + gapX), cellW, cw);
                int ly = base + r * (leafH + gapY);
                leafR[gi][li].set(lx, ly, lx + cellW, ly + leafH);
            }
            y += blockH + blockGap;
        }
        totalH = Math.max(heroH, y - blockGap);
        int rx = mx(0, rootS, cw);
        int rt = (totalH - rootS) / 2;
        rootR.set(rx, rt, rx + rootS, rt + rootS);
    }

    private int mx(int x, int w, int cw) {
        return rtl ? cw - x - w : x;
    }

    private static void fit(View v, Rect r) {
        v.measure(MeasureSpec.makeMeasureSpec(r.width(), MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(r.height(), MeasureSpec.EXACTLY));
    }

    @Override
    protected void onMeasure(int wSpec, int hSpec) {
        int w = MeasureSpec.getSize(wSpec);
        if (root == null) {
            setMeasuredDimension(w, 0);
            return;
        }
        compute(w - getPaddingLeft() - getPaddingRight());
        fit(root, rootR);
        int psz = pulseView.sizeFor();
        pulseView.measure(MeasureSpec.makeMeasureSpec(psz, MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(psz, MeasureSpec.EXACTLY));
        for (int hi = 0; hi < heroes.length; hi++) fit(heroCap[hi], heroR[hi]);
        for (int gi = 0; gi < groups.length; gi++) {
            fit(groupCap[gi], groupR[gi]);
            badge[gi].measure(MeasureSpec.makeMeasureSpec(dp(20), MeasureSpec.EXACTLY),
                    MeasureSpec.makeMeasureSpec(dp(20), MeasureSpec.EXACTLY));
            for (int li = 0; li < leafCap[gi].length; li++) fit(leafCap[gi][li], leafR[gi][li]);
        }
        setMeasuredDimension(w, totalH + getPaddingTop() + getPaddingBottom());
    }

    private void place(View v, Rect r) {
        v.layout(r.left + getPaddingLeft(), r.top + getPaddingTop(),
                r.right + getPaddingLeft(), r.bottom + getPaddingTop());
    }

    @Override
    protected void onLayout(boolean changed, int l, int t, int r, int b) {
        if (root == null) return;
        place(root, rootR);
        int ps = pulseView.getMeasuredWidth();
        int px = rootR.centerX() - ps / 2 + getPaddingLeft();
        int py = rootR.centerY() - ps / 2 + getPaddingTop();
        pulseView.layout(px, py, px + ps, py + ps);
        for (int hi = 0; hi < heroes.length; hi++) place(heroCap[hi], heroR[hi]);
        for (int gi = 0; gi < groups.length; gi++) {
            place(groupCap[gi], groupR[gi]);
            Rect g = groupR[gi];
            int bx = rtl ? g.right - dp(16) : g.left - dp(4);
            badge[gi].layout(bx + getPaddingLeft(), g.top - dp(6) + getPaddingTop(),
                    bx + dp(20) + getPaddingLeft(), g.top + dp(14) + getPaddingTop());
            for (int li = 0; li < leafCap[gi].length; li++) place(leafCap[gi][li], leafR[gi][li]);
        }
        applyState();
    }

    // ---------------------------------------------------------------- drawing

    private void link(Canvas cv, Rect from, Rect to, float prog, boolean lit) {
        if (prog <= 0f) return;
        float x1 = rtl ? from.left : from.right;
        float y1 = from.exactCenterY();
        float x2 = rtl ? to.right : to.left;
        float y2 = to.exactCenterY();
        float dx = Math.abs(x2 - x1) * 0.5f * (rtl ? -1 : 1);
        path.reset();
        path.moveTo(x1, y1);
        path.cubicTo(x1 + dx, y1, x2 - dx, y2, x2, y2);
        Path p = path;
        if (prog < 1f) {
            pm.setPath(path, false);
            seg.reset();
            pm.getSegment(0, pm.getLength() * prog, seg, true);
            p = seg;
        }
        if (lit) {
            cv.drawPath(p, glow);
            flow.setPathEffect(new DashPathEffect(new float[]{dp(5), dp(11)}, -ticker * dp(16)));
            cv.drawPath(p, flow);
        } else {
            cv.drawPath(p, line);
        }
    }

    @Override
    protected void dispatchDraw(Canvas cv) {
        if (root != null) {
            cv.save();
            cv.translate(getPaddingLeft(), getPaddingTop());
            for (int hi = 0; hi < heroes.length; hi++) {
                link(cv, rootR, heroR[hi], ease(c01((intro - 0.15f - hi * 0.07f) / 0.5f)), litNode == heroes[hi]);
            }
            for (int gi = 0; gi < groups.length; gi++) {
                link(cv, rootR, groupR[gi], ease(c01((intro - groupOffset() - gi * 0.1f) / 0.5f)), frac[gi] > 0.02f);
                for (int li = 0; li < leafR[gi].length; li++) {
                    float pr = ease(c01(frac[gi] * 1.4f - li * 0.15f));
                    link(cv, groupR[gi], leafR[gi][li], pr, litNode == groups[gi].nodes[li]);
                }
            }
            cv.restore();
        }
        super.dispatchDraw(cv);
    }

    // ---------------------------------------------------------------- lifecycle

    private boolean needTick() {
        if (litNode != null) return true;
        for (int gi = 0; gi < groups.length; gi++) if (open[gi] || frac[gi] > 0.02f) return true;
        return false;
    }

    private void ensureTick() {
        if (!animOn() || !isAttachedToWindow() || !needTick()) return;
        if (tickAnim != null && tickAnim.isRunning()) return;
        tickAnim = ValueAnimator.ofFloat(0f, 1f);
        if (Perf.ON) Perf.hook(tickAnim, "LibraryTreeView:579");
        tickAnim.setDuration(MotionTokens.DUR_AMBIENT);
        tickAnim.setRepeatCount(ValueAnimator.INFINITE);
        tickAnim.setInterpolator(new LinearInterpolator());
        final int[] skip = {0};
        tickAnim.addUpdateListener(v -> {
            ticker = (float) v.getAnimatedValue();
            if (!needTick()) {
                tickAnim.cancel();
                invalidate();
                return;
            }
            if ((skip[0]++ & 1) == 0) invalidate();
        });
        tickAnim.start();
    }

    private void startIntro() {
        if (introDone || root == null) return;
        introDone = true;
        introAnim = ValueAnimator.ofFloat(0f, 1f);
        if (Perf.ON) Perf.hook(introAnim, "LibraryTreeView:599");
        introAnim.setDuration(MotionTokens.DUR_INTRO);
        introAnim.setInterpolator(new LinearInterpolator());
        introAnim.addUpdateListener(v -> {
            intro = (float) v.getAnimatedValue();
            applyState();
            invalidate();
        });
        introAnim.start();
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        startIntro();
        ensureTick();
    }

    @Override
    protected void onDetachedFromWindow() {
        if (tickAnim != null) tickAnim.cancel();
        if (introAnim != null) introAnim.cancel();
        if (anims != null) for (ValueAnimator a : anims) if (a != null) a.cancel();
        super.onDetachedFromWindow();
    }
}
