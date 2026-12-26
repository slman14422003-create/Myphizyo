package com.ast2012a.clinicalmaster;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

final class TreeKit {
    static final int HERO = 0;
    static final int GROUP = 1;
    static final int LEAF = 2;
    static final int FILLED = 3;

    static final class Cap {
        final LinearLayout view;
        final TextView title;
        final TextView sub;
        ImageView chevron;
        TextView count;
        ImageView more;
        ImageView lead;

        Cap(LinearLayout view, TextView title, TextView sub) {
            this.view = view;
            this.title = title;
            this.sub = sub;
        }

        void setOpen(boolean open, boolean animate) {
            if (chevron == null) return;
            float to = open ? 180f : 0f;
            if (animate && animOn(view.getContext())) {
                chevron.animate().rotation(to).setDuration(MotionTokens.DUR_NORMAL)
                        .setInterpolator(MotionTokens.ENTER).start();
            } else {
                chevron.animate().cancel();
                chevron.setRotation(to);
            }
        }
    }

    private TreeKit() {
    }

    static int dp(Context c, float v) {
        return Math.round(v * c.getResources().getDisplayMetrics().density);
    }

    static boolean animOn(Context c) {
        return Motion.animationsEnabled(c) && !Motion.isReduceMotion(c);
    }

    static float c01(float v) {
        return v < 0 ? 0 : Math.min(v, 1f);
    }

    static float ease(float x) {
        float k = 1f - c01(x);
        return 1f - k * k * k;
    }

    static GradientDrawable pill(Context c, int fill, int stroke, float strokeDp) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(fill);
        g.setCornerRadius(dp(c, 40));
        g.setStroke(dp(c, strokeDp), stroke);
        return g;
    }

    static GradientDrawable gradientPill(Context c) {
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
                new int[]{Ui.attr(c, R.attr.cmPrimary), Ui.attr(c, R.attr.cmPrimaryDark)});
        g.setCornerRadius(dp(c, 40));
        return g;
    }

    static FrameLayout disc(Context c, int res, int size, boolean filled) {
        FrameLayout f = new FrameLayout(c);
        int primary = Ui.attr(c, R.attr.cmPrimary);
        GradientDrawable d;
        if (filled) {
            d = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                    new int[]{primary, Ui.attr(c, R.attr.cmPrimaryDark)});
        } else {
            d = new GradientDrawable();
            d.setColor(Ui.attr(c, R.attr.cmSurface2));
        }
        d.setShape(GradientDrawable.OVAL);
        f.setBackground(d);
        ImageView i = new ImageView(c);
        i.setImageResource(res);
        i.setImageTintList(ColorStateList.valueOf(filled ? Ui.attr(c, R.attr.cmOnPrimary) : primary));
        int s = Math.round(size * 0.52f);
        f.addView(i, new FrameLayout.LayoutParams(s, s, Gravity.CENTER));
        f.setLayoutParams(new LinearLayout.LayoutParams(size, size));
        return f;
    }

    static TextView label(Context c, CharSequence text, float sp, boolean bold, int lines) {
        TextView t = new TextView(c);
        t.setText(text);
        t.setTextSize(sp);
        t.setTypeface(null, bold ? Typeface.BOLD : Typeface.NORMAL);
        t.setTextColor(Ui.attr(c, android.R.attr.textColorPrimary));
        t.setMaxLines(lines);
        t.setEllipsize(TextUtils.TruncateAt.END);
        t.setTextDirection(View.TEXT_DIRECTION_FIRST_STRONG);
        t.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START);
        return t;
    }

    static Cap capsule(Context c, int style, int icon, CharSequence title, CharSequence sub) {
        int primary = Ui.attr(c, R.attr.cmPrimary);
        boolean hero = style == HERO;
        boolean filled = style == FILLED;
        LinearLayout box = new LinearLayout(c);
        box.setOrientation(LinearLayout.HORIZONTAL);
        box.setGravity(Gravity.CENTER_VERTICAL);
        int p = dp(c, 5);
        box.setPadding(p, p, p, p);
        if (filled) {
            box.setBackground(gradientPill(c));
        } else {
            box.setBackground(pill(c, Ui.attr(c, R.attr.cmSurface1),
                    hero ? primary : Ui.attr(c, R.attr.cmStroke), hero ? 1.5f : 1f));
        }
        box.setClickable(true);
        box.setFocusable(true);
        int is = dp(c, hero || filled ? 42 : style == GROUP ? 32 : 34);
        ImageView leadView = null;
        if (icon != 0) {
            FrameLayout d = disc(c, icon, is, hero || filled);
            if (filled) {
                ((GradientDrawable) d.getBackground()).setColor(0x33FFFFFF);
            }
            box.addView(d);
        }
        LinearLayout texts = new LinearLayout(c);
        texts.setOrientation(LinearLayout.VERTICAL);
        TextView t = label(c, title, hero || filled ? 15f : style == GROUP ? 14f : 13f,
                hero || filled || style == GROUP, sub == null ? 2 : 1);
        if (filled) t.setTextColor(Ui.attr(c, R.attr.cmOnPrimary));
        texts.addView(t);
        TextView s = label(c, sub == null ? "" : sub, 11.5f, false, 1);
        s.setTextColor(c.getColor(R.color.text_secondary));
        s.setVisibility(sub == null || sub.length() == 0 ? View.GONE : View.VISIBLE);
        texts.addView(s);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lp.setMarginStart(dp(c, icon != 0 ? 9 : 14));
        lp.setMarginEnd(dp(c, 6));
        box.addView(texts, lp);
        box.setMinimumHeight(dp(c, hero || filled ? 54 : 44));
        Ui.applyPressFeedback(box);
        Cap cap = new Cap(box, t, s);
        cap.lead = leadView;
        return cap;
    }

    static void addCount(Context c, Cap cap, int n) {
        TextView b = new TextView(c);
        b.setText(String.valueOf(n));
        b.setTextSize(11f);
        b.setTypeface(null, Typeface.BOLD);
        b.setGravity(Gravity.CENTER);
        b.setMinWidth(dp(c, 22));
        b.setPadding(dp(c, 6), dp(c, 2), dp(c, 6), dp(c, 2));
        b.setTextColor(Ui.attr(c, R.attr.cmOnPrimary));
        GradientDrawable d = new GradientDrawable();
        d.setCornerRadius(dp(c, 20));
        d.setColor(Ui.attr(c, R.attr.cmPrimary));
        b.setBackground(d);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMarginEnd(dp(c, 6));
        cap.view.addView(b, lp);
        cap.count = b;
    }

    static void addChevron(Context c, Cap cap) {
        ImageView ch = new ImageView(c);
        ch.setImageResource(R.drawable.ic_chevron_down);
        ch.setImageTintList(ColorStateList.valueOf(Ui.attr(c, R.attr.cmPrimary)));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(c, 18), dp(c, 18));
        lp.setMarginEnd(dp(c, 8));
        cap.view.addView(ch, lp);
        cap.chevron = ch;
    }

    static void addMore(Context c, Cap cap, Runnable action) {
        ImageView m = new ImageView(c);
        m.setImageResource(R.drawable.ic_more_vert);
        m.setImageTintList(ColorStateList.valueOf(Ui.attr(c, R.attr.cmPrimary)));
        m.setPadding(dp(c, 8), dp(c, 8), dp(c, 8), dp(c, 8));
        m.setContentDescription(c.getString(R.string.ui_more));
        m.setOnClickListener(v -> action.run());
        cap.view.addView(m, new LinearLayout.LayoutParams(dp(c, 38), dp(c, 38)));
        cap.more = m;
    }

    static void addTrail(Context c, Cap cap, int icon, CharSequence desc, Runnable action) {
        ImageView m = new ImageView(c);
        m.setImageResource(icon);
        m.setImageTintList(ColorStateList.valueOf(Ui.attr(c, R.attr.cmPrimary)));
        m.setPadding(dp(c, 9), dp(c, 9), dp(c, 9), dp(c, 9));
        m.setContentDescription(desc);
        m.setOnClickListener(v -> action.run());
        cap.view.addView(m, new LinearLayout.LayoutParams(dp(c, 38), dp(c, 38)));
        cap.more = m;
    }

    static FrameLayout colorDisc(Context c, int icon, int size, int color) {
        FrameLayout f = new FrameLayout(c);
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.OVAL);
        d.setColor(Ui.attr(c, R.attr.cmSurface2));
        d.setStroke(dp(c, 2), color);
        f.setBackground(d);
        ImageView i = new ImageView(c);
        i.setImageResource(icon);
        i.setImageTintList(ColorStateList.valueOf(color));
        int s = Math.round(size * 0.52f);
        f.addView(i, new FrameLayout.LayoutParams(s, s, Gravity.CENTER));
        f.setLayoutParams(new LinearLayout.LayoutParams(size, size));
        return f;
    }

    interface BitmapLoader {
        Bitmap load();
    }

    private static final java.util.concurrent.ExecutorService THUMBS = java.util.concurrent.Executors.newFixedThreadPool(2);

    static void loadAsync(final android.app.Activity a, final ImageView im, final BitmapLoader loader) {
        THUMBS.execute(() -> {
            Bitmap b = null;
            try {
                b = loader.load();
            } catch (Throwable ignored) {
            }
            final Bitmap out = b;
            if (out == null) return;
            a.runOnUiThread(() -> {
                if (a.isFinishing() || a.isDestroyed()) return;
                im.setImageBitmap(out);
            });
        });
    }

    static void addThumbAsync(final android.app.Activity a, Cap cap, final BitmapLoader loader, boolean end) {
        final ImageView im = new ImageView(a);
        im.setImageResource(R.drawable.ic_pdf);
        im.setImageTintList(ColorStateList.valueOf(Ui.attr(a, R.attr.cmPrimary)));
        im.setScaleType(ImageView.ScaleType.CENTER);
        im.setBackgroundColor(Ui.attr(a, R.attr.cmSurface2));
        final int r = dp(a, 7);
        im.setClipToOutline(true);
        im.setOutlineProvider(new android.view.ViewOutlineProvider() {
            @Override
            public void getOutline(View v, android.graphics.Outline o) {
                o.setRoundRect(0, 0, v.getWidth(), v.getHeight(), r);
            }
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(a, 30), dp(a, 40));
        lp.setMarginStart(dp(a, 4));
        lp.setMarginEnd(dp(a, 6));
        if (end) cap.view.addView(im, lp);
        else cap.view.addView(im, 0, lp);
        cap.lead = im;
        THUMBS.execute(() -> {
            Bitmap b = null;
            try {
                b = loader.load();
            } catch (Throwable ignored) {
            }
            final Bitmap out = b;
            if (out == null) return;
            a.runOnUiThread(() -> {
                if (a.isFinishing() || a.isDestroyed()) return;
                im.setImageTintList(null);
                im.setScaleType(ImageView.ScaleType.CENTER_CROP);
                im.setBackgroundColor(0xFFFFFFFF);
                im.setImageBitmap(out);
            });
        });
    }

    static void addThumb(Context c, Cap cap, Bitmap bmp) {
        addThumb(c, cap, bmp, false);
    }

    static void addThumb(Context c, Cap cap, Bitmap bmp, boolean end) {
        ImageView im = new ImageView(c);
        im.setScaleType(ImageView.ScaleType.CENTER_CROP);
        im.setBackgroundColor(0xFFFFFFFF);
        final int r = dp(c, 7);
        im.setClipToOutline(true);
        im.setOutlineProvider(new android.view.ViewOutlineProvider() {
            @Override
            public void getOutline(View v, android.graphics.Outline o) {
                o.setRoundRect(0, 0, v.getWidth(), v.getHeight(), r);
            }
        });
        im.setImageBitmap(bmp);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(c, 30), dp(c, 40));
        lp.setMarginStart(dp(c, 4));
        lp.setMarginEnd(dp(c, 6));
        if (end) cap.view.addView(im, lp);
        else cap.view.addView(im, 0, lp);
        cap.lead = im;
    }

    static ImageView actionDisc(Context c, int icon, CharSequence desc, boolean danger, Runnable action) {
        ImageView v = new ImageView(c);
        v.setImageResource(icon);
        int tint = danger ? c.getColor(R.color.text_secondary) : Ui.attr(c, R.attr.cmPrimary);
        if (danger) tint = 0xFFE5736B;
        v.setImageTintList(ColorStateList.valueOf(tint));
        v.setPadding(dp(c, 11), dp(c, 11), dp(c, 11), dp(c, 11));
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.OVAL);
        d.setColor(Ui.attr(c, R.attr.cmSurface2));
        d.setStroke(dp(c, 1), Ui.attr(c, R.attr.cmStroke));
        v.setBackground(d);
        v.setContentDescription(desc);
        v.setOnClickListener(x -> action.run());
        Ui.applyPressFeedback(v);
        return v;
    }
}
