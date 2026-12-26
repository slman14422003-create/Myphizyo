package com.ast2012a.clinicalmaster;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Shader;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.os.SystemClock;
import android.util.AttributeSet;
import android.util.SparseArray;
import android.view.View;

import androidx.core.content.ContextCompat;
import androidx.core.graphics.ColorUtils;

import java.util.ArrayList;
import java.util.Locale;

public class GuideSceneView extends View {
    public interface Listener {
        void onTarget(int index);
    }

    private static final int CARD = 0;
    private static final int TILE = 1;
    private static final int ICONBTN = 2;
    private static final int FAB = 3;
    private static final int INPUT = 4;
    private static final int ROW = 5;
    private static final int LINES = 6;
    private static final int CHIP = 7;
    private static final int PILL = 8;
    private static final int SWITCH = 9;
    private static final int STATS = 10;
    private static final int CHART = 11;
    private static final int CAL = 12;
    private static final int GHOST = 13;
    private static final int SHEET = 14;
    private static final int DIM = 15;
    private static final int SEEK = 16;
    private static final int AVATAR = 17;
    private static final int HERO = 18;
    private static final int MENU = 19;
    private static final int NAV = 20;

    private static final long INTRO_MS = 900;
    private static final long STEP_MS = 2300;

    private static final class El {
        int type;
        float x, y, w, h;
        int icon;
        boolean flag;
        int n;
        int from = -1;
        int to = -1;
    }

    private static final class Scene {
        final ArrayList<El> els = new ArrayList<>();
        int[] targets = new int[0];
        final float height;

        Scene(float height) {
            this.height = height;
        }

        int add(int type, float x, float y, float w, float h) {
            return add(type, x, y, w, h, 0, false, 0);
        }

        int add(int type, float x, float y, float w, float h, int icon) {
            return add(type, x, y, w, h, icon, false, 0);
        }

        int add(int type, float x, float y, float w, float h, int icon, boolean flag, int n) {
            El e = new El();
            e.type = type;
            e.x = x;
            e.y = y;
            e.w = w;
            e.h = h;
            e.icon = icon;
            e.flag = flag;
            e.n = n;
            els.add(e);
            return els.size() - 1;
        }

        Scene reveal(int el, int from, int to) {
            els.get(el).from = from;
            els.get(el).to = to;
            return this;
        }

        Scene tg(int... t) {
            targets = t;
            return this;
        }
    }

    private Scene scene = new Scene(100);
    private String sceneId = "";
    private Listener listener;
    private long startTime;
    private int lastTarget = -2;
    private boolean running;

    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final RectF rect = new RectF();
    private final RectF tmp = new RectF();
    private final SparseArray<Drawable> icons = new SparseArray<>();

    private int accent;
    private int ink;
    private int pageCol;
    private int cardCol;
    private int strokeCol;
    private boolean rtl;
    private boolean still;

    public GuideSceneView(Context context) {
        super(context);
        init();
    }

    public GuideSceneView(Context context, AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    private void refreshColors() {
        accent = Ui.attr(getContext(), R.attr.cmPrimary);
        ink = getContext().getColor(R.color.text_primary);
        pageCol = Ui.attr(getContext(), R.attr.cmSurface1);
        cardCol = Ui.attr(getContext(), R.attr.cmSurface2);
        strokeCol = Ui.attr(getContext(), R.attr.cmStroke);
    }

    private int tone(int color, float a) {
        int al = Math.max(0, Math.min(255, Math.round(255f * a)));
        return (color & 0x00FFFFFF) | (al << 24);
    }

    private void init() {
        refreshColors();
        line.setStyle(Paint.Style.STROKE);
        line.setStrokeCap(Paint.Cap.ROUND);
        line.setStrokeJoin(Paint.Join.ROUND);
        text.setTextAlign(Paint.Align.CENTER);
        text.setTypeface(Typeface.DEFAULT_BOLD);
        still = !Motion.animationsEnabled(getContext());
    }

    public void setListener(Listener l) {
        listener = l;
    }

    public void setScene(String id) {
        sceneId = id;
        scene = build(id);
        lastTarget = -2;
        startTime = SystemClock.uptimeMillis();
        requestLayout();
        invalidate();
    }

    public int targetCount() {
        return scene.targets.length;
    }

    public static String num(int i) {
        return String.format(Locale.getDefault(), "%d", i);
    }

    public static boolean hasScene(String id) {
        return build(id) != null && build(id).els.size() > 0;
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        running = true;
        still = !Motion.animationsEnabled(getContext());
        refreshColors();
        lastTarget = -2;
        startTime = SystemClock.uptimeMillis();
        postInvalidateOnAnimation();
    }

    @Override
    protected void onDetachedFromWindow() {
        running = false;
        super.onDetachedFromWindow();
    }

    @Override
    protected void onMeasure(int widthSpec, int heightSpec) {
        int w = MeasureSpec.getSize(widthSpec);
        int drawW = Math.min(w, Ui.dp(getContext(), 300));
        int h = Math.round(drawW * scene.height / 100f);
        setMeasuredDimension(w, h + Ui.dp(getContext(), 4));
    }

    private float ease(float t) {
        t = Math.max(0f, Math.min(1f, t));
        return t * t * (3f - 2f * t);
    }

    private int ink(float a) {
        int al = Math.max(0, Math.min(255, Math.round(255f * a)));
        return (ink & 0x00FFFFFF) | (al << 24);
    }

    private int acc(float a) {
        int al = Math.max(0, Math.min(255, Math.round(255f * a)));
        return (accent & 0x00FFFFFF) | (al << 24);
    }

    private int white(float a) {
        int al = Math.max(0, Math.min(255, Math.round(255f * a)));
        return 0x00FFFFFF | (al << 24);
    }

    private Drawable icon(int res) {
        Drawable d = icons.get(res);
        if (d == null) {
            Drawable src = ContextCompat.getDrawable(getContext(), res);
            if (src == null) return null;
            d = src.mutate();
            icons.put(res, d);
        }
        return d;
    }

    private void drawIcon(Canvas c, int res, float cx, float cy, float size, int color) {
        if (res == 0) return;
        Drawable d = icon(res);
        if (d == null) return;
        d.setTint(color);
        int half = Math.round(size / 2f);
        d.setBounds(Math.round(cx) - half, Math.round(cy) - half, Math.round(cx) + half, Math.round(cy) + half);
        d.draw(c);
    }

    @Override
    protected void onDraw(Canvas c) {
        super.onDraw(c);
        rtl = getLayoutDirection() == View.LAYOUT_DIRECTION_RTL;
        float vw = getWidth();
        float drawW = Math.min(vw, Ui.dp(getContext(), 300));
        float u = drawW / 100f;
        float ox = (vw - drawW) / 2f;
        float oy = Ui.dp(getContext(), 2);
        float sh = scene.height * u;

        long time = SystemClock.uptimeMillis() - startTime;
        int n = scene.targets.length;
        int k = -1;
        float local = 0f;
        float introP = 1f;
        if (!still && n > 0) {
            if (time < INTRO_MS) {
                introP = time / (float) INTRO_MS;
            } else {
                long t2 = time - INTRO_MS;
                k = (int) ((t2 / STEP_MS) % n);
                local = (t2 % STEP_MS) / (float) STEP_MS;
            }
        } else if (still && n > 0) {
            k = 0;
            local = 0.6f;
        }
        if (k != lastTarget) {
            lastTarget = k;
            if (listener != null) listener.onTarget(k);
        }

        rect.set(ox, oy, ox + drawW, oy + sh);
        float corner = 6f * u;
        fill.setStyle(Paint.Style.FILL);
        fill.setColor(pageCol);
        c.drawRoundRect(rect, corner, corner, fill);
        line.setStrokeWidth(0.8f * u);
        line.setColor(strokeCol);
        c.drawRoundRect(rect, corner, corner, line);

        c.save();
        path.reset();
        path.addRoundRect(rect, corner, corner, Path.Direction.CW);
        c.clipPath(path);

        int count = scene.els.size();
        for (int i = 0; i < count; i++) {
            El e = scene.els.get(i);
            float a;
            if (e.from >= 0) {
                if (k < 0 || k < e.from || k > e.to) {
                    a = 0f;
                } else if (k == e.from) {
                    a = ease((local - 0.38f) / 0.2f);
                } else {
                    a = 1f;
                }
            } else {
                a = ease((introP * (count + 5) - i) / 5f);
            }
            if (a <= 0.01f) continue;
            float scale = 1f;
            if (k >= 0 && e == targetEl(k) && local > 0.28f && local < 0.46f) scale = 0.95f;
            getRect(e, ox, oy, u, tmp);
            float dy = (1f - a) * 2.5f * u;
            tmp.offset(0, dy);
            if (scale != 1f) {
                float cx = tmp.centerX();
                float cy = tmp.centerY();
                tmp.set(cx - tmp.width() * scale / 2f, cy - tmp.height() * scale / 2f,
                        cx + tmp.width() * scale / 2f, cy + tmp.height() * scale / 2f);
            }
            drawEl(c, e, tmp, u, a);
        }

        if (n > 0 && introP >= 1f) {
            if (k >= 0) {
                El te = targetEl(k);
                getRect(te, ox, oy, u, rect);
                float hl = highlightAlpha(local);
                if (hl > 0f) {
                    float pad = 1.2f * u;
                    tmp.set(rect.left - pad, rect.top - pad, rect.right + pad, rect.bottom + pad);
                    float rr = Math.min(tmp.height() / 2f, 4f * u);
                    fill.setColor(acc(0.12f * hl));
                    fill.setStyle(Paint.Style.FILL);
                    c.drawRoundRect(tmp, rr, rr, fill);
                    line.setStrokeWidth(1.1f * u);
                    line.setColor(acc(hl));
                    c.drawRoundRect(tmp, rr, rr, line);
                }
            }
            for (int i = 0; i < n; i++) {
                El te = scene.els.get(scene.targets[i]);
                if (te.from >= 0 && (k < te.from || k > te.to)) continue;
                getRect(te, ox, oy, u, rect);
                drawBadge(c, i, rect, ox, oy, drawW, u, i == k);
            }
            if (k >= 0) drawFinger(c, k, local, ox, oy, u);
        }
        c.restore();

        if (running && !still) postInvalidateOnAnimation();
    }

    private El targetEl(int k) {
        return scene.els.get(scene.targets[k]);
    }

    private float highlightAlpha(float local) {
        if (local < 0.26f) return 0f;
        if (local < 0.36f) return ease((local - 0.26f) / 0.1f);
        if (local < 0.9f) return 1f;
        return 1f - ease((local - 0.9f) / 0.1f);
    }

    private void drawBadge(Canvas c, int i, RectF r, float ox, float oy, float drawW, float u, boolean active) {
        float rad = 2.8f * u;
        float cx = rtl ? r.left + 0.6f * u : r.right - 0.6f * u;
        float cy = r.top;
        cx = Math.max(ox + rad + 0.5f * u, Math.min(ox + drawW - rad - 0.5f * u, cx));
        cy = Math.max(oy + rad + 0.5f * u, cy);
        fill.setStyle(Paint.Style.FILL);
        fill.setColor(acc(active ? 1f : 0.6f));
        float s = active ? 1.12f : 1f;
        c.drawCircle(cx, cy, rad * s, fill);
        text.setColor(0xFFFFFFFF);
        text.setTextSize(3.2f * u);
        c.drawText(num(i + 1), cx, cy + 1.1f * u, text);
    }

    private void drawFinger(Canvas c, int k, float local, float ox, float oy, float u) {
        El cur = targetEl(k);
        El prev = targetEl((k + scene.targets.length - 1) % scene.targets.length);
        getRect(cur, ox, oy, u, rect);
        float tx = rect.centerX();
        float ty = rect.centerY();
        getRect(prev, ox, oy, u, tmp);
        float px = tmp.centerX();
        float py = tmp.centerY();
        float m = ease(local / 0.26f);
        float fx = px + (tx - px) * m;
        float fy = py + (ty - py) * m;
        float press = (local > 0.28f && local < 0.46f) ? 0.8f : 1f;
        if (local > 0.3f && local < 0.85f) {
            float rp = (local - 0.3f) / 0.55f;
            fill.setStyle(Paint.Style.STROKE);
            line.setStrokeWidth(0.9f * u);
            line.setColor(acc(0.7f * (1f - rp)));
            c.drawCircle(tx, ty, (2f + 8f * rp) * u, line);
        }
        fill.setStyle(Paint.Style.FILL);
        fill.setColor(0x33000000);
        c.drawCircle(fx + 0.5f * u, fy + 0.8f * u, 3.6f * u * press, fill);
        fill.setColor(0xE6FFFFFF);
        c.drawCircle(fx, fy, 3.2f * u * press, fill);
        line.setStrokeWidth(0.8f * u);
        line.setColor(acc(0.95f));
        c.drawCircle(fx, fy, 3.2f * u * press, line);
    }

    private void getRect(El e, float ox, float oy, float u, RectF out) {
        float x = rtl ? 100f - e.x - e.w : e.x;
        out.set(ox + x * u, oy + e.y * u, ox + (x + e.w) * u, oy + (e.y + e.h) * u);
    }

    private float startX(RectF r, float pad, float size) {
        return rtl ? r.right - pad - size / 2f : r.left + pad + size / 2f;
    }

    private float endX(RectF r, float pad, float size) {
        return rtl ? r.left + pad + size / 2f : r.right - pad - size / 2f;
    }

    private void bar(Canvas c, RectF r, float from, float len, float cy, float h, int color) {
        float l;
        float rr;
        if (rtl) {
            rr = r.right - from;
            l = rr - len;
        } else {
            l = r.left + from;
            rr = l + len;
        }
        tmp.set(l, cy - h / 2f, rr, cy + h / 2f);
        fill.setStyle(Paint.Style.FILL);
        fill.setColor(color);
        c.drawRoundRect(tmp, h / 2f, h / 2f, fill);
    }

    private void card(Canvas c, RectF r, float u, float a, float fillA) {
        float rr = Math.min(r.height() * 0.3f, 4.5f * u);
        fill.setStyle(Paint.Style.FILL);
        fill.setColor(tone(cardCol, a));
        c.drawRoundRect(r, rr, rr, fill);
        line.setStrokeWidth(0.5f * u);
        line.setColor(tone(strokeCol, a));
        c.drawRoundRect(r, rr, rr, line);
    }

    private void drawEl(Canvas c, El e, RectF r, float u, float a) {
        switch (e.type) {
            case GHOST:
                return;
            case DIM:
                fill.setStyle(Paint.Style.FILL);
                fill.setColor(Color.argb(Math.round(90 * a), 0, 0, 0));
                c.drawRect(r, fill);
                return;
            case SHEET: {
                float rr = 4f * u;
                fill.setStyle(Paint.Style.FILL);
                fill.setColor(tone(cardCol, a));
                c.drawRoundRect(r, rr, rr, fill);
                line.setStrokeWidth(0.6f * u);
                line.setColor(tone(strokeCol, a));
                c.drawRoundRect(r, rr, rr, line);
                return;
            }
            case CARD:
                card(c, r, u, a, 0.07f);
                return;
            case TILE: {
                card(c, r, u, a, 0.07f);
                float size = Math.min(r.height() * 0.5f, 6f * u);
                float ix = startX(r, 3f * u, size);
                drawIcon(c, e.icon, ix, r.centerY(), size, acc(a));
                float from = 3f * u + size + 2.5f * u;
                bar(c, r, from, r.width() * 0.34f, r.centerY() - (r.height() > 12f * u ? 1.6f * u : 0f), 1.6f * u, ink(0.4f * a));
                if (r.height() > 12f * u) bar(c, r, from, r.width() * 0.55f, r.centerY() + 2f * u, 1.3f * u, ink(0.18f * a));
                return;
            }
            case ICONBTN: {
                fill.setStyle(Paint.Style.FILL);
                fill.setColor(e.flag ? acc(0.25f * a) : ink(0.08f * a));
                c.drawCircle(r.centerX(), r.centerY(), Math.min(r.width(), r.height()) / 2f, fill);
                drawIcon(c, e.icon, r.centerX(), r.centerY(), Math.min(r.width(), r.height()) * 0.55f, ink(0.8f * a));
                return;
            }
            case HERO: {
                float rr = Math.min(4.5f * u, r.height() * 0.3f);
                fill.setStyle(Paint.Style.FILL);
                int c0 = tone(accent, a);
                int c1 = tone(ColorUtils.blendARGB(accent, 0xFF000000, 0.35f), a);
                fill.setShader(new LinearGradient(r.left, r.top, r.right, r.bottom, c0, c1, Shader.TileMode.CLAMP));
                c.drawRoundRect(r, rr, rr, fill);
                fill.setShader(null);
                bar(c, r, 3.5f * u, r.width() * 0.26f, r.top + 4.5f * u, 1.4f * u, white(0.6f * a));
                bar(c, r, 3.5f * u, r.width() * 0.55f, r.top + r.height() * 0.46f, 2.2f * u, white(0.95f * a));
                bar(c, r, 3.5f * u, r.width() * 0.34f, r.top + r.height() * 0.46f + 4.2f * u, 1.4f * u, white(0.6f * a));
                float bh = r.height() * 0.24f;
                float bw = r.width() * 0.4f;
                float by = r.bottom - 3f * u - bh;
                float l1 = rtl ? r.right - 3.5f * u - bw : r.left + 3.5f * u;
                tmp.set(l1, by, l1 + bw, by + bh);
                fill.setColor(white(0.95f * a));
                c.drawRoundRect(tmp, bh / 2f, bh / 2f, fill);
                float l2 = rtl ? l1 - 2f * u - bw : l1 + bw + 2f * u;
                tmp.set(l2, by, l2 + bw, by + bh);
                line.setStrokeWidth(0.7f * u);
                line.setColor(white(0.85f * a));
                c.drawRoundRect(tmp, bh / 2f, bh / 2f, line);
                return;
            }
            case MENU: {
                float rr = r.height() / 2f;
                fill.setStyle(Paint.Style.FILL);
                fill.setColor(tone(cardCol, a));
                c.drawRoundRect(r, rr, rr, fill);
                line.setStrokeWidth(0.5f * u);
                line.setColor(tone(strokeCol, a));
                c.drawRoundRect(r, rr, rr, line);
                float d = r.height() * 0.72f;
                float ax = startX(r, r.height() * 0.14f, d);
                fill.setColor(acc(0.22f * a));
                c.drawCircle(ax, r.centerY(), d / 2f, fill);
                drawIcon(c, e.icon, ax, r.centerY(), d * 0.58f, acc(a));
                bar(c, r, r.height() * 0.14f + d + 2.2f * u, r.width() * 0.34f, r.centerY(), 1.8f * u, ink(0.5f * a));
                drawIcon(c, R.drawable.ic_chevron_down, endX(r, r.height() * 0.3f, r.height() * 0.45f), r.centerY(), r.height() * 0.45f, ink(0.55f * a));
                return;
            }
            case NAV: {
                float rr = r.height() / 2f;
                fill.setStyle(Paint.Style.FILL);
                fill.setColor(tone(cardCol, a));
                c.drawRoundRect(r, rr, rr, fill);
                line.setStrokeWidth(0.5f * u);
                line.setColor(tone(strokeCol, a));
                c.drawRoundRect(r, rr, rr, line);
                int[] tabIcons = {R.drawable.ic_nav_home, R.drawable.ic_nav_patients,
                        R.drawable.ic_nav_protocols, R.drawable.ic_nav_programs};
                float cell = r.width() / 4f;
                float pad = r.height() * 0.1f;
                for (int i = 0; i < 4; i++) {
                    int pos = rtl ? 3 - i : i;
                    float cx = r.left + cell * (pos + 0.5f);
                    boolean on = i == e.n;
                    if (on) {
                        tmp.set(cx - cell / 2f + pad, r.top + pad, cx + cell / 2f - pad, r.bottom - pad);
                        fill.setColor(acc(0.16f * a));
                        c.drawRoundRect(tmp, tmp.height() / 2f, tmp.height() / 2f, fill);
                    }
                    drawIcon(c, tabIcons[i], cx, r.centerY(), r.height() * 0.44f, on ? acc(a) : ink(0.5f * a));
                }
                return;
            }
            case AVATAR: {
                fill.setStyle(Paint.Style.FILL);
                fill.setColor(acc(0.3f * a));
                c.drawCircle(r.centerX(), r.centerY(), Math.min(r.width(), r.height()) / 2f, fill);
                drawIcon(c, e.icon, r.centerX(), r.centerY(), Math.min(r.width(), r.height()) * 0.5f, acc(a));
                return;
            }
            case FAB: {
                fill.setStyle(Paint.Style.FILL);
                fill.setColor(acc(0.95f * a));
                c.drawCircle(r.centerX(), r.centerY(), Math.min(r.width(), r.height()) / 2f, fill);
                drawIcon(c, R.drawable.ic_plus, r.centerX(), r.centerY(), Math.min(r.width(), r.height()) * 0.5f, white(a));
                return;
            }
            case INPUT: {
                float rr = r.height() / 2f;
                fill.setStyle(Paint.Style.FILL);
                fill.setColor(tone(cardCol, a));
                c.drawRoundRect(r, rr, rr, fill);
                line.setStrokeWidth(0.5f * u);
                line.setColor(tone(strokeCol, a));
                c.drawRoundRect(r, rr, rr, line);
                float size = r.height() * 0.5f;
                drawIcon(c, e.icon != 0 ? e.icon : R.drawable.ic_search, startX(r, r.height() * 0.3f, size), r.centerY(), size, ink(0.5f * a));
                bar(c, r, r.height() * 0.3f + size + 2f * u, r.width() * 0.4f, r.centerY(), 1.6f * u, e.flag ? acc(0.7f * a) : ink(0.22f * a));
                return;
            }
            case ROW: {
                card(c, r, u, a, 0.07f);
                float d = r.height() * 0.55f;
                float ax = startX(r, 3f * u, d);
                fill.setStyle(Paint.Style.FILL);
                fill.setColor(acc(0.28f * a));
                c.drawCircle(ax, r.centerY(), d / 2f, fill);
                float from = 3f * u + d + 2.5f * u;
                bar(c, r, from, r.width() * 0.38f, r.centerY() - 1.8f * u, 1.7f * u, ink(0.4f * a));
                bar(c, r, from, r.width() * 0.6f, r.centerY() + 1.8f * u, 1.3f * u, ink(0.18f * a));
                return;
            }
            case LINES: {
                int cnt = Math.max(1, e.n);
                float gap = e.h / cnt;
                for (int i = 0; i < cnt; i++) {
                    float frac = i == 0 ? 0.85f : (i % 2 == 1 ? 0.62f : 0.74f);
                    bar(c, r, 0f, r.width() * frac, r.top + gap * (i + 0.5f), Math.min(1.6f * u, gap * 0.5f),
                            ink((i == 0 ? 0.4f : 0.2f) * a));
                }
                return;
            }
            case CHIP: {
                float rr = r.height() / 2f;
                fill.setStyle(Paint.Style.FILL);
                fill.setColor(e.flag ? acc(0.3f * a) : ink(0.1f * a));
                c.drawRoundRect(r, rr, rr, fill);
                float w = r.width() * (e.icon != 0 ? 0.4f : 0.5f);
                bar(c, r, (r.width() - w) / 2f - (e.icon != 0 ? 1.5f * u : 0f), w, r.centerY(), Math.min(1.5f * u, r.height() * 0.2f), e.flag ? acc(0.9f * a) : ink(0.4f * a));
                if (e.icon != 0) drawIcon(c, e.icon, endX(r, 1.6f * u, r.height() * 0.5f), r.centerY(), r.height() * 0.5f, ink(0.6f * a));
                return;
            }
            case PILL: {
                float rr = Math.min(r.height() / 2f, 4f * u);
                fill.setStyle(Paint.Style.FILL);
                if (!e.flag) {
                    fill.setColor(acc(0.92f * a));
                    c.drawRoundRect(r, rr, rr, fill);
                } else {
                    line.setStrokeWidth(0.8f * u);
                    line.setColor(acc(0.8f * a));
                    c.drawRoundRect(r, rr, rr, line);
                }
                int fg = e.flag ? acc(a) : white(a);
                float size = r.height() * 0.5f;
                float lw = r.width() * 0.32f;
                float total = lw + (e.icon != 0 ? size + 2f * u : 0f);
                float begin = (r.width() - total) / 2f;
                if (e.icon != 0) drawIcon(c, e.icon, startX(r, begin, size), r.centerY(), size, fg);
                bar(c, r, begin + (e.icon != 0 ? size + 2f * u : 0f), lw, r.centerY(), 1.6f * u, fg);
                return;
            }
            case SWITCH: {
                card(c, r, u, a, 0.07f);
                float size = Math.min(r.height() * 0.5f, 6f * u);
                drawIcon(c, e.icon, startX(r, 3f * u, size), r.centerY(), size, acc(a));
                float from = 3f * u + size + 2.5f * u;
                bar(c, r, from, r.width() * 0.34f, r.centerY() - 1.5f * u, 1.7f * u, ink(0.4f * a));
                bar(c, r, from, r.width() * 0.5f, r.centerY() + 2f * u, 1.2f * u, ink(0.17f * a));
                float ex = endX(r, 3f * u, 0f);
                if (e.n == 2) {
                    float w = 12f * u;
                    float h = 5f * u;
                    float l = rtl ? ex : ex - w;
                    tmp.set(l, r.centerY() - h / 2f, l + w, r.centerY() + h / 2f);
                    fill.setStyle(Paint.Style.FILL);
                    fill.setColor(ink(0.1f * a));
                    c.drawRoundRect(tmp, h / 2f, h / 2f, fill);
                } else if (e.n == 3) {
                    int[] cols = {0xFF0A7F72, 0xFF1F62B0, 0xFF1E7A3F, 0xFF5B3FB8, 0xFFB3255D, 0xFF46535D};
                    float d = 2.3f * u;
                    for (int i = 0; i < cols.length; i++) {
                        float cx = rtl ? ex + d + i * (d * 2f + 0.6f * u) : ex - d - i * (d * 2f + 0.6f * u);
                        fill.setStyle(Paint.Style.FILL);
                        fill.setColor((cols[i] & 0x00FFFFFF) | (Math.round(255 * a) << 24));
                        c.drawCircle(cx, r.centerY(), d, fill);
                    }
                } else {
                    float w = 9f * u;
                    float h = 4.8f * u;
                    float l = rtl ? ex : ex - w;
                    tmp.set(l, r.centerY() - h / 2f, l + w, r.centerY() + h / 2f);
                    fill.setStyle(Paint.Style.FILL);
                    fill.setColor(e.n == 1 ? acc(0.9f * a) : ink(0.2f * a));
                    c.drawRoundRect(tmp, h / 2f, h / 2f, fill);
                    float kx = (e.n == 1) == rtl ? tmp.left + h / 2f : tmp.right - h / 2f;
                    fill.setColor(white(a));
                    c.drawCircle(kx, r.centerY(), h * 0.38f, fill);
                }
                return;
            }
            case STATS: {
                float gap = 2f * u;
                float w = (r.width() - gap * 2f) / 3f;
                for (int i = 0; i < 3; i++) {
                    float l = r.left + i * (w + gap);
                    tmp.set(l, r.top, l + w, r.bottom);
                    card(c, tmp, u, a, 0.07f);
                    float cx = tmp.centerX();
                    fill.setStyle(Paint.Style.FILL);
                    fill.setColor(acc(0.75f * a));
                    RectF b = new RectF(cx - w * 0.22f, tmp.centerY() - 2.6f * u, cx + w * 0.22f, tmp.centerY() - 0.6f * u);
                    c.drawRoundRect(b, u, u, fill);
                    fill.setColor(ink(0.2f * a));
                    b.set(cx - w * 0.3f, tmp.centerY() + 1.6f * u, cx + w * 0.3f, tmp.centerY() + 2.9f * u);
                    c.drawRoundRect(b, u, u, fill);
                }
                return;
            }
            case CHART: {
                card(c, r, u, a, 0.05f);
                float[] ys1 = {0.30f, 0.38f, 0.28f, 0.52f, 0.62f, 0.55f, 0.74f};
                float[] ys2 = {0.62f, 0.60f, 0.66f, 0.74f, 0.78f, 0.84f, 0.88f};
                for (int s = 0; s < 2; s++) {
                    float[] ys = s == 0 ? ys1 : ys2;
                    path.reset();
                    for (int i = 0; i < ys.length; i++) {
                        float px = r.left + r.width() * (0.07f + 0.86f * i / (ys.length - 1));
                        float py = r.top + r.height() * ys[i];
                        if (i == 0) path.moveTo(px, py);
                        else path.lineTo(px, py);
                    }
                    line.setStrokeWidth(0.9f * u);
                    line.setColor(s == 0 ? ink(0.4f * a) : acc(0.95f * a));
                    c.drawPath(path, line);
                }
                return;
            }
            case CAL: {
                card(c, r, u, a, 0.05f);
                int cols = 7;
                int rows = 5;
                float cw = r.width() / cols;
                float ch = r.height() / rows;
                for (int i = 0; i < cols * rows; i++) {
                    int col = i % cols;
                    int row = i / cols;
                    float cx = r.left + cw * (col + 0.5f);
                    float cy = r.top + ch * (row + 0.5f);
                    fill.setStyle(Paint.Style.FILL);
                    if (i == e.n) {
                        fill.setColor(acc(0.95f * a));
                        c.drawCircle(cx, cy, Math.min(cw, ch) * 0.36f, fill);
                    } else {
                        fill.setColor(ink((i % 5 == 2 ? 0.4f : 0.18f) * a));
                        c.drawCircle(cx, cy, 1.1f * u, fill);
                    }
                }
                return;
            }
            case SEEK: {
                card(c, r, u, a, 0.08f);
                float pad = 5f * u;
                float ty = r.centerY();
                line.setStrokeWidth(1f * u);
                line.setColor(ink(0.25f * a));
                c.drawLine(r.left + pad, ty, r.right - pad, ty, line);
                float kx = rtl ? r.right - pad - (r.width() - 2f * pad) * 0.4f : r.left + pad + (r.width() - 2f * pad) * 0.4f;
                line.setColor(acc(0.95f * a));
                c.drawLine(rtl ? r.right - pad : r.left + pad, ty, kx, ty, line);
                fill.setStyle(Paint.Style.FILL);
                fill.setColor(acc(a));
                c.drawCircle(kx, ty, 2.2f * u, fill);
                return;
            }
            default:
        }
    }

    private static Scene build(String id) {
        Scene s;
        switch (id == null ? "" : id) {
            case "home": {
                s = new Scene(160);
                int menu = s.add(MENU, 4, 4, 46, 10, R.drawable.ic_pulse);
                int srch = s.add(ICONBTN, 86, 4, 10, 10, R.drawable.ic_search);
                s.add(LINES, 4, 18, 46, 8, 0, false, 2);
                s.add(HERO, 4, 29, 92, 26);
                s.add(STATS, 4, 58, 92, 12);
                int pc = s.add(TILE, 4, 73, 92, 17, R.drawable.ic_users);
                int sh = s.add(TILE, 4, 93, 92, 12, R.drawable.ic_manual);
                int[] ic = {R.drawable.ic_calendar, R.drawable.ic_folder,
                        R.drawable.ic_star_stroke, R.drawable.ic_pdf};
                for (int i = 0; i < 4; i++) {
                    s.add(TILE, (i % 2 == 0) ? 4 : 52, 108 + (i / 2) * 13, 44, 11, ic[i]);
                }
                int grid = s.add(GHOST, 3, 107, 94, 25);
                int nav = s.add(NAV, 4, 141, 74, 14, 0, false, 0);
                int fab = s.add(FAB, 82, 141, 14, 14);
                return s.tg(menu, srch, pc, sh, grid, nav, fab);
            }
            case "chooser": {
                s = new Scene(150);
                s.add(MENU, 4, 4, 46, 10, R.drawable.ic_pulse);
                s.add(HERO, 4, 20, 92, 22);
                s.add(CARD, 4, 46, 92, 16);
                s.add(TILE, 4, 68, 44, 11, R.drawable.ic_users);
                s.add(TILE, 52, 68, 44, 11, R.drawable.ic_calendar);
                s.add(TILE, 4, 82, 44, 11, R.drawable.ic_folder);
                s.add(TILE, 52, 82, 44, 11, R.drawable.ic_clipboard);
                s.add(NAV, 4, 134, 74, 14, 0, false, 0);
                int fab = s.add(FAB, 82, 134, 14, 14);
                int dim = s.add(DIM, 0, 0, 100, 150);
                int sheet = s.add(SHEET, 6, 40, 88, 82);
                int t = s.add(LINES, 12, 46, 40, 5, 0, false, 1);
                int r1 = s.add(TILE, 10, 58, 80, 15, R.drawable.ic_folder);
                int r2 = s.add(TILE, 10, 76, 80, 15, R.drawable.ic_clipboard);
                int r3 = s.add(TILE, 10, 94, 80, 15, R.drawable.ic_user_plus);
                s.reveal(dim, 0, 3).reveal(sheet, 0, 3).reveal(t, 0, 3).reveal(r1, 0, 3).reveal(r2, 0, 3).reveal(r3, 0, 3);
                return s.tg(fab, r1, r2, r3);
            }
            case "case": {
                s = new Scene(150);
                s.add(ICONBTN, 4, 4, 10, 10, R.drawable.ic_arrow_back);
                int fav = s.add(ICONBTN, 72, 4, 10, 10, R.drawable.ic_star_outline);
                int shr = s.add(ICONBTN, 86, 4, 10, 10, R.drawable.ic_share_out);
                s.add(CARD, 4, 20, 92, 20);
                s.add(LINES, 8, 24, 60, 12, 0, false, 2);
                s.add(CARD, 4, 44, 92, 28);
                s.add(LINES, 8, 48, 80, 20, 0, false, 4);
                s.add(CARD, 4, 76, 92, 22);
                s.add(LINES, 8, 80, 70, 14, 0, false, 3);
                int log = s.add(PILL, 4, 106, 92, 12, R.drawable.ic_history, false, 0);
                int ed = s.add(PILL, 4, 122, 44, 12, R.drawable.ic_edit, true, 0);
                int del = s.add(PILL, 52, 122, 44, 12, R.drawable.ic_trash, true, 0);
                return s.tg(fav, shr, log, ed, del);
            }
            case "search": {
                s = new Scene(130);
                int in = s.add(INPUT, 4, 6, 92, 12, 0, true, 0);
                int sug = s.add(TILE, 4, 24, 92, 12, R.drawable.ic_sparkle);
                s.add(LINES, 4, 40, 40, 3, 0, false, 1);
                int r1 = s.add(ROW, 4, 46, 92, 18);
                s.add(ROW, 4, 67, 92, 18);
                s.add(ROW, 4, 88, 92, 18);
                int chip = s.add(CHIP, 4, 112, 28, 9, R.drawable.ic_history, false, 0);
                s.add(CHIP, 35, 112, 28, 9, R.drawable.ic_history, false, 0);
                s.add(CHIP, 66, 112, 28, 9, R.drawable.ic_history, false, 0);
                return s.tg(in, sug, r1, chip);
            }
            case "program": {
                s = new Scene(140);
                s.add(ICONBTN, 4, 4, 10, 10, R.drawable.ic_arrow_back);
                s.add(LINES, 20, 6, 40, 6, 0, false, 1);
                s.add(CARD, 4, 20, 92, 24);
                s.add(LINES, 8, 24, 70, 16, 0, false, 3);
                s.add(CARD, 4, 48, 92, 28);
                s.add(LINES, 8, 52, 80, 20, 0, false, 4);
                s.add(CARD, 4, 80, 92, 20);
                s.add(LINES, 8, 84, 60, 12, 0, false, 3);
                int as = s.add(PILL, 4, 108, 92, 12, R.drawable.ic_user_plus, false, 0);
                int ed = s.add(PILL, 4, 123, 44, 12, R.drawable.ic_edit, true, 0);
                int del = s.add(PILL, 52, 123, 44, 12, R.drawable.ic_trash, true, 0);
                return s.tg(as, ed, del);
            }
            case "patients": {
                s = new Scene(160);
                s.add(ICONBTN, 4, 4, 10, 10, R.drawable.ic_arrow_back);
                s.add(LINES, 20, 6, 30, 6, 0, false, 1);
                s.add(CHIP, 4, 18, 44, 10, 0, true, 0);
                s.add(CHIP, 52, 18, 44, 10);
                int tabs = s.add(GHOST, 3, 17, 94, 12);
                s.add(LINES, 4, 34, 46, 4, 0, false, 1);
                int sort = s.add(CHIP, 64, 32, 32, 8, R.drawable.ic_chevron_down, false, 0);
                int r1 = s.add(ROW, 4, 46, 92, 18);
                s.add(ROW, 4, 67, 92, 18);
                s.add(ROW, 4, 88, 92, 18);
                s.add(NAV, 4, 140, 74, 14, 0, false, 1);
                int fab = s.add(FAB, 82, 140, 14, 14);
                return s.tg(tabs, sort, r1, fab);
            }
            case "addpatient": {
                s = new Scene(166);
                s.add(ICONBTN, 4, 4, 10, 10, R.drawable.ic_close);
                s.add(LINES, 20, 6, 40, 6, 0, false, 1);
                int name = s.add(INPUT, 4, 18, 92, 12, 0, true, 0);
                s.add(CHIP, 4, 36, 44, 10, 0, true, 0);
                s.add(CHIP, 52, 36, 44, 10);
                int gender = s.add(GHOST, 3, 35, 94, 12);
                for (int i = 0; i < 7; i++) {
                    s.add(CHIP, 4 + i * 13.3f, 54, 12, 10, 0, i < 2, 0);
                }
                int days = s.add(GHOST, 3, 53, 94, 12);
                int time = s.add(INPUT, 4, 72, 92, 12, R.drawable.ic_history);
                s.add(INPUT, 4, 90, 92, 12);
                s.add(CARD, 4, 108, 92, 24);
                s.add(LINES, 8, 112, 70, 16, 0, false, 3);
                int save = s.add(PILL, 4, 144, 60, 12);
                s.add(PILL, 68, 144, 28, 12, 0, true, 0);
                return s.tg(name, gender, days, time, save);
            }
            case "detail": {
                s = new Scene(160);
                s.add(ICONBTN, 4, 4, 10, 10, R.drawable.ic_arrow_back);
                int menu = s.add(ICONBTN, 86, 4, 10, 10, R.drawable.ic_more_vert);
                s.add(AVATAR, 4, 20, 14, 14, R.drawable.ic_users, false, 0);
                s.add(LINES, 22, 22, 44, 10, 0, false, 2);
                s.add(ICONBTN, 4, 40, 12, 12, R.drawable.ic_phone);
                s.add(ICONBTN, 19, 40, 12, 12, R.drawable.ic_message);
                s.add(ICONBTN, 34, 40, 12, 12, R.drawable.ic_message_circle);
                int contact = s.add(GHOST, 2, 38, 46, 16);
                int stats = s.add(STATS, 4, 58, 92, 16);
                s.add(CARD, 4, 78, 92, 34);
                s.add(LINES, 8, 82, 60, 10, 0, false, 2);
                s.add(PILL, 8, 98, 40, 11, 0, false, 0);
                s.add(PILL, 52, 98, 40, 11, R.drawable.ic_calendar, true, 0);
                int appt = s.add(GHOST, 6, 96, 88, 15);
                int pain = s.add(CHART, 4, 116, 92, 36);
                return s.tg(menu, contact, stats, appt, pain);
            }
            case "sessions": {
                s = new Scene(150);
                s.add(ICONBTN, 4, 6, 9, 9, R.drawable.ic_nav_left);
                s.add(LINES, 36, 8, 28, 5, 0, false, 1);
                s.add(ICONBTN, 87, 6, 9, 9, R.drawable.ic_nav_right);
                int nav = s.add(GHOST, 3, 4, 94, 13);
                int cal = s.add(CAL, 4, 20, 92, 48, 0, false, 12);
                s.add(LINES, 4, 76, 40, 4, 0, false, 1);
                int add = s.add(PILL, 60, 73, 36, 10, R.drawable.ic_plus, false, 0);
                int r1 = s.add(ROW, 4, 90, 92, 18);
                s.add(ROW, 4, 111, 92, 18);
                return s.tg(nav, cal, add, r1);
            }
            case "finance": {
                s = new Scene(120);
                int tot = s.add(STATS, 4, 8, 92, 18);
                int pay = s.add(PILL, 4, 32, 92, 12, R.drawable.ic_plus, false, 0);
                s.add(ROW, 4, 52, 92, 18);
                s.add(ROW, 4, 73, 92, 18);
                int rc = s.add(CHIP, 62, 57, 28, 8, R.drawable.ic_pdf, true, 0);
                return s.tg(tot, pay, rc);
            }
            case "report": {
                s = new Scene(100);
                s.add(ICONBTN, 4, 4, 10, 10, R.drawable.ic_arrow_back);
                s.add(LINES, 20, 6, 30, 6, 0, false, 1);
                int menu = s.add(ICONBTN, 86, 4, 10, 10, R.drawable.ic_more_vert);
                s.add(CARD, 4, 20, 92, 22);
                s.add(CARD, 4, 46, 92, 22);
                s.add(CARD, 4, 72, 92, 22);
                int sheet = s.add(SHEET, 34, 12, 62, 54);
                int share = s.add(TILE, 36, 14, 58, 11, R.drawable.ic_share_out);
                int rep = s.add(TILE, 36, 27, 58, 11, R.drawable.ic_pdf);
                s.add(TILE, 36, 40, 58, 11, R.drawable.ic_edit);
                s.add(TILE, 36, 53, 58, 11, R.drawable.ic_trash);
                for (int e = sheet; e < s.els.size(); e++) s.reveal(e, 0, 2);
                return s.tg(menu, rep, share);
            }
            case "schedule": {
                s = new Scene(150);
                s.add(CHIP, 4, 6, 44, 10);
                s.add(CHIP, 52, 6, 44, 10, 0, true, 0);
                int tabs = s.add(GHOST, 3, 5, 94, 12);
                for (int i = 0; i < 7; i++) {
                    s.add(CHIP, 4 + i * 13.3f, 22, 12, 15, 0, i == 2, 0);
                }
                int days = s.add(GHOST, 3, 21, 94, 17);
                s.add(LINES, 4, 43, 40, 4, 0, false, 1);
                int r1 = s.add(ROW, 4, 54, 92, 18);
                s.add(ROW, 4, 75, 92, 18);
                s.add(ROW, 4, 96, 92, 18);
                return s.tg(tabs, days, r1);
            }
            case "pdf": {
                s = new Scene(166);
                s.add(ICONBTN, 4, 4, 10, 10, R.drawable.ic_arrow_back);
                s.add(LINES, 18, 6, 36, 6, 0, false, 1);
                int zoom = s.add(ICONBTN, 74, 4, 10, 10, R.drawable.ic_plus);
                int more = s.add(ICONBTN, 86, 4, 10, 10, R.drawable.ic_more_vert);
                s.add(CARD, 8, 20, 84, 116);
                int page = s.add(LINES, 14, 28, 72, 98, 0, false, 10);
                int seek = s.add(SEEK, 4, 144, 92, 14);
                int srch = s.add(INPUT, 4, 18, 92, 12, R.drawable.ic_search, true, 0);
                s.reveal(srch, 4, 4);
                return s.tg(zoom, more, page, seek, srch);
            }
            case "pdf_ocr": {
                s = new Scene(160);
                s.add(ICONBTN, 4, 4, 10, 10, R.drawable.ic_arrow_back);
                s.add(LINES, 18, 6, 36, 6, 0, false, 1);
                int more = s.add(ICONBTN, 86, 4, 10, 10, R.drawable.ic_more_vert);
                s.add(CARD, 8, 20, 84, 100);
                int page = s.add(LINES, 14, 28, 72, 84, 0, false, 9);
                int region = s.add(GHOST, 12, 52, 76, 24);
                int chip = s.add(CHIP, 4, 126, 56, 10, 0, true, 0);
                s.add(PILL, 4, 142, 44, 12, R.drawable.ic_globe, false, 0);
                s.add(PILL, 52, 142, 44, 12, R.drawable.ic_refresh, true, 0);
                int langs = s.add(GHOST, 3, 141, 94, 14);
                return s.tg(more, chip, page, region, langs);
            }
            case "pdf_translate": {
                s = new Scene(170);
                s.add(ICONBTN, 4, 4, 10, 10, R.drawable.ic_arrow_back);
                s.add(LINES, 18, 6, 36, 6, 0, false, 1);
                int more = s.add(ICONBTN, 86, 4, 10, 10, R.drawable.ic_more_vert);
                s.add(CARD, 8, 18, 84, 44);
                s.add(LINES, 14, 24, 72, 32, 0, false, 4);
                int sel = s.add(GHOST, 12, 30, 50, 8);
                s.add(SHEET, 2, 66, 96, 100);
                s.add(LINES, 8, 72, 36, 4, 0, false, 1);
                int both = s.add(CARD, 8, 80, 84, 36);
                s.add(LINES, 12, 84, 76, 12, 0, false, 2);
                s.add(LINES, 12, 100, 76, 12, 0, false, 2);
                int listen = s.add(ICONBTN, 8, 122, 10, 10, R.drawable.ic_volume);
                int note = s.add(PILL, 22, 121, 40, 12, R.drawable.ic_clipboard, false, 0);
                s.add(ICONBTN, 66, 122, 10, 10, R.drawable.ic_share);
                int via = s.add(CHIP, 8, 142, 50, 10, 0, true, 0);
                return s.tg(more, sel, both, listen, note, via);
            }
            case "settings_ocr": {
                s = new Scene(164);
                int eng = s.add(SWITCH, 4, 4, 92, 17, R.drawable.ic_sliders, false, 2);
                int auto = s.add(SWITCH, 4, 27, 92, 17, R.drawable.ic_pulse, false, 1);
                int models = s.add(SWITCH, 4, 50, 92, 17, R.drawable.ic_download, false, 1);
                int prov = s.add(SWITCH, 4, 73, 92, 17, R.drawable.ic_wifi, false, 1);
                int paren = s.add(SWITCH, 4, 96, 92, 17, R.drawable.ic_book, false, 1);
                int clr = s.add(SWITCH, 4, 119, 92, 17, R.drawable.ic_trash, false, 1);
                return s.tg(eng, auto, models, prov, paren, clr);
            }
            case "files": {
                s = new Scene(130);
                s.add(ICONBTN, 4, 4, 10, 10, R.drawable.ic_arrow_back);
                s.add(LINES, 20, 6, 30, 6, 0, false, 1);
                int search = s.add(INPUT, 4, 18, 78, 11);
                int sort = s.add(ICONBTN, 85, 18, 11, 11, R.drawable.ic_sliders);
                int r1 = s.add(ROW, 4, 34, 92, 16);
                s.add(ROW, 4, 53, 92, 16);
                s.add(ROW, 4, 72, 92, 16);
                s.add(PILL, 4, 108, 44, 12, R.drawable.ic_pdf, false, 0);
                s.add(PILL, 52, 108, 44, 12, R.drawable.ic_folder, true, 0);
                int imp = s.add(GHOST, 3, 107, 94, 14);
                return s.tg(search, sort, r1, imp);
            }
            case "settings_a": {
                s = new Scene(164);
                int lang = s.add(SWITCH, 4, 4, 92, 17, R.drawable.ic_globe, false, 2);
                int theme = s.add(SWITCH, 4, 27, 92, 17, R.drawable.ic_moon, false, 2);
                int pal = s.add(SWITCH, 4, 50, 92, 17, R.drawable.ic_sparkle, false, 3);
                int notif = s.add(SWITCH, 4, 73, 92, 17, R.drawable.ic_bell, false, 1);
                int motion = s.add(SWITCH, 4, 96, 92, 17, R.drawable.ic_pulse, false, 0);
                int lock = s.add(SWITCH, 4, 119, 92, 17, R.drawable.ic_lock, false, 1);
                int shots = s.add(SWITCH, 4, 142, 92, 17, R.drawable.ic_shield, false, 1);
                return s.tg(lang, theme, pal, notif, motion, lock, shots);
            }
            case "settings_b": {
                s = new Scene(130);
                int exp = s.add(SWITCH, 4, 4, 92, 17, R.drawable.ic_download, false, 0);
                int res = s.add(SWITCH, 4, 27, 92, 17, R.drawable.ic_refresh, false, 0);
                int clr = s.add(SWITCH, 4, 50, 92, 17, R.drawable.ic_trash, false, 0);
                s.add(TILE, 4, 76, 92, 13, R.drawable.ic_manual);
                s.add(TILE, 4, 92, 92, 13, R.drawable.ic_shield);
                s.add(TILE, 4, 108, 92, 13, R.drawable.ic_clipboard);
                int info = s.add(GHOST, 3, 75, 94, 47);
                return s.tg(exp, res, clr, info);
            }
            case "notifs": {
                s = new Scene(130);
                int master = s.add(SWITCH, 4, 4, 92, 17, R.drawable.ic_bell, false, 1);
                s.add(CHIP, 6, 30, 28, 9, R.drawable.ic_history, true, 0);
                s.add(CHIP, 36, 30, 28, 9, R.drawable.ic_history, false, 0);
                s.add(CHIP, 66, 30, 28, 9, R.drawable.ic_history, false, 0);
                int times = s.add(GHOST, 4, 28, 92, 13);
                s.add(CHIP, 6, 52, 28, 9, 0, false, 0);
                s.add(CHIP, 36, 52, 28, 9, 0, true, 0);
                s.add(CHIP, 66, 52, 28, 9, 0, false, 0);
                int before = s.add(GHOST, 4, 50, 92, 13);
                s.add(SWITCH, 4, 72, 92, 17, R.drawable.ic_moon, false, 1);
                int quiet = s.add(GHOST, 3, 71, 94, 19);
                for (int i = 0; i < 7; i++) {
                    s.add(CHIP, 4 + i * 13.3f, 98, 12, 10, 0, i != 5, 0);
                }
                int dayRow = s.add(GHOST, 3, 97, 94, 12);
                return s.tg(master, times, before, quiet, dayRow);
            }
            case "security": {
                s = new Scene(118);
                int net = s.add(TILE, 4, 6, 92, 15, R.drawable.ic_wifi);
                int lock = s.add(SWITCH, 4, 26, 92, 17, R.drawable.ic_lock, false, 1);
                int shots = s.add(SWITCH, 4, 48, 92, 17, R.drawable.ic_shield, false, 1);
                int bk = s.add(TILE, 4, 74, 92, 15, R.drawable.ic_download);
                s.add(LINES, 4, 96, 50, 4, 0, false, 1);
                return s.tg(net, lock, shots, bk);
            }
            case "terms": {
                s = new Scene(136);
                s.add(LINES, 4, 6, 40, 5, 0, false, 1);
                int card = s.add(CARD, 4, 16, 92, 50);
                s.add(LINES, 9, 21, 78, 40, 0, false, 6);
                int ok = s.add(SWITCH, 4, 72, 92, 17, R.drawable.ic_check, false, 1);
                int go = s.add(PILL, 4, 94, 92, 12);
                int st = s.add(TILE, 4, 114, 92, 14, R.drawable.ic_shield);
                return s.tg(card, ok, go, st);
            }
            default:
                return new Scene(60);
        }
    }
}
