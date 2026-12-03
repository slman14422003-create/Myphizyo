package com.ast2012a.clinicalmaster;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.PopupWindow;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.core.graphics.ColorUtils;

final class DropMenu {
    interface OnPick {
        void onPick(int id);
    }

    static final class Item {
        final int id;
        final int icon;
        final CharSequence label;
        final CharSequence sub;
        final View custom;
        final boolean divider;
        final boolean danger;

        Item(int id, int icon, CharSequence label) {
            this(id, icon, label, null, null, false, false);
        }

        Item(int id, int icon, CharSequence label, CharSequence sub) {
            this(id, icon, label, sub, null, false, false);
        }

        private Item(int id, int icon, CharSequence label, CharSequence sub, View custom,
                     boolean divider, boolean danger) {
            this.danger = danger;
            this.id = id;
            this.icon = icon;
            this.label = label;
            this.sub = sub;
            this.custom = custom;
            this.divider = divider;
        }

        static Item divider() {
            return new Item(-1, 0, null, null, null, true, false);
        }

        static Item custom(View v) {
            return new Item(-1, 0, null, null, v, false, false);
        }

        static Item danger(int id, int icon, CharSequence label) {
            return new Item(id, icon, label, null, null, false, true);
        }
    }

    private DropMenu() {
    }

    static PopupWindow showDown(final Activity activity, View anchor, Item[] items, final OnPick onPick) {
        return showDown(activity, anchor, items, onPick, null);
    }

    static PopupWindow showDown(final Activity activity, View anchor, Item[] items, final OnPick onPick,
                                final Runnable onDismiss) {
        final boolean rtl = anchor.getLayoutDirection() == View.LAYOUT_DIRECTION_RTL;
        final LinearLayout column = new LinearLayout(activity);
        column.setOrientation(LinearLayout.VERTICAL);
        column.setBackgroundResource(R.drawable.bg_drop_menu);
        int pad = Ui.dp(activity, 8);
        column.setPadding(pad, pad, pad, pad);

        final int width = Ui.dp(activity, 262);
        final PopupWindow popup = new PopupWindow(column, width, ViewGroup.LayoutParams.WRAP_CONTENT, true);
        popup.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        popup.setElevation(Ui.dp(activity, 14));
        popup.setOutsideTouchable(true);
        if (onDismiss != null) popup.setOnDismissListener(onDismiss::run);

        for (int i = 0; i < items.length; i++) {
            final Item item = items[i];
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            if (item.divider) {
                View line = new View(activity);
                line.setBackgroundColor(Ui.attr(activity, R.attr.cmStroke));
                lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(activity, 1));
                lp.setMargins(Ui.dp(activity, 10), Ui.dp(activity, 6), Ui.dp(activity, 10), Ui.dp(activity, 6));
                column.addView(line, lp);
                continue;
            }
            if (item.custom != null) {
                column.addView(item.custom, lp);
                continue;
            }
            View row = buildRow(activity, item, true);
            row.setOnClickListener(v -> {
                popup.dismiss();
                onPick.onPick(item.id);
            });
            if (i > 0) lp.topMargin = Ui.dp(activity, 2);
            column.addView(row, lp);
        }

        column.setPivotX(rtl ? width : 0);
        column.setPivotY(0f);
        popup.showAsDropDown(anchor, 0, Ui.dp(activity, 8), Gravity.START);
        if (!Motion.animationsEnabled(activity)) return popup;
        column.setAlpha(0f);
        column.setScaleX(0.86f);
        column.setScaleY(0.72f);
        column.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(MotionTokens.DUR_NORMAL)
                .setInterpolator(MotionTokens.EMPHASIZED_DECELERATE).start();
        float dy = Ui.dp(activity, 8);
        for (int i = 0; i < column.getChildCount(); i++) {
            View c = column.getChildAt(i);
            c.setAlpha(0f);
            c.setTranslationY(-dy);
            c.animate().alpha(1f).translationY(0f).setStartDelay(40L + i * 35L)
                    .setDuration(MotionTokens.DUR_NORMAL).setInterpolator(MotionTokens.ENTER).start();
        }
        return popup;
    }

    static final int ID_MORE = -2;
    static final int ID_BACK = -3;

    private static final class Paged {
        final Activity activity;
        final View anchor;
        final Item[] root;
        final Item[] more;
        final OnPick onPick;
        final LinearLayout column;
        final ScrollView scroll;
        final boolean rtl;
        final int width;
        final int maxHeight;
        final int posX;
        final int posY;
        PopupWindow popup;
        boolean inMore;
        boolean busy;

        Paged(Activity activity, View anchor, Item[] root, Item[] more, OnPick onPick) {
            this.activity = activity;
            this.anchor = anchor;
            this.root = root;
            this.more = more;
            this.onPick = onPick;
            this.rtl = anchor.getLayoutDirection() == View.LAYOUT_DIRECTION_RTL;
            DisplayMetrics dm = activity.getResources().getDisplayMetrics();
            int margin = Ui.dp(activity, 12);
            width = Math.min(Ui.dp(activity, 290), dm.widthPixels - 2 * margin);
            int[] loc = new int[2];
            anchor.getLocationOnScreen(loc);
            int x = loc[0] + anchor.getWidth() / 2 < dm.widthPixels / 2 ? loc[0] : loc[0] + anchor.getWidth() - width;
            posX = Math.max(margin, Math.min(x, dm.widthPixels - width - margin));
            posY = loc[1] + anchor.getHeight() + Ui.dp(activity, 8);
            maxHeight = Math.max(Ui.dp(activity, 160), dm.heightPixels - posY - Ui.dp(activity, 28));

            column = new LinearLayout(activity);
            column.setOrientation(LinearLayout.VERTICAL);
            int pad = Ui.dp(activity, 8);
            column.setPadding(pad, pad, pad, pad);
            scroll = new ScrollView(activity);
            scroll.setVerticalScrollBarEnabled(false);
            scroll.setOverScrollMode(View.OVER_SCROLL_IF_CONTENT_SCROLLS);
            scroll.setBackgroundResource(R.drawable.bg_drop_menu);
            scroll.setClipToOutline(true);
            scroll.addView(column, new ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        }

        void fill(Item[] list) {
            column.removeAllViews();
            for (int i = 0; i < list.length; i++) {
                final Item item = list[i];
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                if (item.divider) {
                    View line = new View(activity);
                    line.setBackgroundColor(Ui.attr(activity, R.attr.cmStrokeSoft));
                    lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(activity, 1));
                    lp.setMargins(Ui.dp(activity, 10), Ui.dp(activity, 6), Ui.dp(activity, 10), Ui.dp(activity, 6));
                    column.addView(line, lp);
                    continue;
                }
                View row = buildRow(activity, item, true);
                row.setOnClickListener(v -> {
                    if (busy) return;
                    if (item.id == ID_MORE) {
                        swap(true);
                    } else if (item.id == ID_BACK) {
                        swap(false);
                    } else {
                        pick(item.id);
                    }
                });
                if (i > 0 && !list[i - 1].divider) lp.topMargin = Ui.dp(activity, 2);
                column.addView(row, lp);
            }
        }

        int measuredHeight() {
            column.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
            return Math.min(column.getMeasuredHeight(), maxHeight);
        }

        void show() {
            fill(root);
            popup = new PopupWindow(scroll, width, measuredHeight(), true);
            popup.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            popup.setElevation(Ui.dp(activity, 14));
            popup.setOutsideTouchable(true);
            popup.showAtLocation(anchor, Gravity.TOP | Gravity.LEFT, posX, posY);
            if (!Motion.animationsEnabled(activity)) return;
            int[] loc = new int[2];
            anchor.getLocationOnScreen(loc);
            scroll.setPivotX(Math.max(0, Math.min(width, loc[0] + anchor.getWidth() / 2f - posX)));
            scroll.setPivotY(0f);
            scroll.setAlpha(0f);
            scroll.setScaleX(0.82f);
            scroll.setScaleY(0.7f);
            scroll.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(MotionTokens.DUR_NORMAL + 40)
                    .setInterpolator(MotionTokens.EMPHASIZED_DECELERATE).start();
            rowsIn(0f);
        }

        void rowsIn(float dx) {
            float dy = Ui.dp(activity, 8);
            for (int i = 0; i < column.getChildCount(); i++) {
                View c = column.getChildAt(i);
                c.setAlpha(0f);
                c.setTranslationY(-dy);
                c.setTranslationX(dx);
                c.animate().alpha(1f).translationY(0f).translationX(0f)
                        .setStartDelay(30L + Math.min(i, 8) * 28L)
                        .setDuration(MotionTokens.DUR_NORMAL)
                        .setInterpolator(MotionTokens.ENTER)
                        .setListener(null)
                        .start();
            }
        }

        void swap(final boolean toMore) {
            final Item[] next = toMore ? more : root;
            if (!Motion.animationsEnabled(activity)) {
                inMore = toMore;
                fill(next);
                popup.update(posX, posY, width, measuredHeight());
                scroll.scrollTo(0, 0);
                return;
            }
            busy = true;
            final float shift = Ui.dp(activity, 22) * (toMore == rtl ? 1f : -1f);
            column.animate().cancel();
            column.animate().alpha(0f).translationX(-shift)
                    .setStartDelay(0L)
                    .setDuration(MotionTokens.DUR_FAST)
                    .setInterpolator(MotionTokens.EXIT)
                    .setListener(null)
                    .withEndAction(() -> {
                        inMore = toMore;
                        fill(next);
                        scroll.scrollTo(0, 0);
                        popup.update(posX, posY, width, measuredHeight());
                        column.setTranslationX(shift);
                        column.setAlpha(0f);
                        column.animate().alpha(1f).translationX(0f)
                                .setStartDelay(0L)
                                .setDuration(MotionTokens.DUR_NORMAL)
                                .setInterpolator(MotionTokens.EMPHASIZED_DECELERATE)
                                .withEndAction(() -> busy = false)
                                .start();
                    })
                    .start();
        }

        void pick(final int id) {
            if (!Motion.animationsEnabled(activity)) {
                popup.dismiss();
                onPick.onPick(id);
                return;
            }
            busy = true;
            scroll.animate().alpha(0f).scaleX(0.92f).scaleY(0.88f)
                    .setStartDelay(0L)
                    .setDuration(MotionTokens.DUR_FAST)
                    .setInterpolator(MotionTokens.EXIT)
                    .setListener(null)
                    .withEndAction(() -> {
                        popup.dismiss();
                        onPick.onPick(id);
                    })
                    .start();
        }
    }

    static PopupWindow showDownPaged(Activity activity, View anchor, Item[] root, Item[] more, OnPick onPick) {
        Paged m = new Paged(activity, anchor, root, more, onPick);
        m.show();
        return m.popup;
    }

    static void showUp(final Activity activity, final View button, CharSequence title, Item[] items,
                       final OnPick onPick) {
        final View capsule = (View) button.getParent();
        final int screenW = activity.getResources().getDisplayMetrics().widthPixels;
        final int width = Math.min(screenW - Ui.dp(activity, 32), Ui.dp(activity, 340));

        final LinearLayout column = new LinearLayout(activity);
        column.setOrientation(LinearLayout.VERTICAL);
        column.setBackgroundResource(R.drawable.bg_nav_menu);
        int pad = Ui.dp(activity, 10);
        column.setPadding(pad, Ui.dp(activity, 14), pad, pad);

        TextView head = new TextView(activity);
        head.setText(title);
        head.setTextSize(13f);
        head.setTypeface(head.getTypeface(), android.graphics.Typeface.BOLD);
        head.setTextColor(activity.getColor(R.color.text_secondary));
        head.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START);
        head.setPadding(Ui.dp(activity, 10), 0, Ui.dp(activity, 10), Ui.dp(activity, 8));
        column.addView(head, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        final PopupWindow[] holder = new PopupWindow[1];
        final boolean[] closing = new boolean[1];
        for (int i = 0; i < items.length; i++) {
            final Item item = items[i];
            View row = buildRow(activity, item, true);
            row.setOnClickListener(v -> {
                if (closing[0]) return;
                closing[0] = true;
                closeUp(activity, column, holder[0], () -> onPick.onPick(item.id));
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            if (i > 0) lp.topMargin = Ui.dp(activity, 2);
            column.addView(row, lp);
        }

        int[] cap = new int[2];
        capsule.getLocationOnScreen(cap);
        int[] btn = new int[2];
        button.getLocationOnScreen(btn);
        int gap = Ui.dp(activity, 10);
        int maxH = Math.max(Ui.dp(activity, 200), cap[1] - Ui.dp(activity, 72) - gap);

        ScrollView scroll = new ScrollView(activity);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        scroll.setClipToPadding(false);
        scroll.addView(column, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        column.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        final int height = Math.min(column.getMeasuredHeight(), maxH);

        final PopupWindow popup = new PopupWindow(scroll, width, height, true);
        holder[0] = popup;
        popup.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        popup.setElevation(Ui.dp(activity, 16));
        popup.setOutsideTouchable(true);
        popup.setOnDismissListener(() -> {
            button.animate().cancel();
            if (Motion.animationsEnabled(activity)) {
                button.animate().rotation(0f).setDuration(MotionTokens.DUR_NORMAL)
                        .setInterpolator(MotionTokens.ENTER).start();
            } else {
                button.setRotation(0f);
            }
        });

        int x = (screenW - width) / 2;
        int y = cap[1] - height - gap;
        final float pivotX = btn[0] + button.getWidth() / 2f - x;
        scroll.setPivotX(pivotX);
        scroll.setPivotY(height);
        popup.showAtLocation(capsule.getRootView(), Gravity.TOP | Gravity.LEFT, x, y);

        if (!Motion.animationsEnabled(activity)) {
            button.setRotation(45f);
            return;
        }
        button.animate().cancel();
        button.animate().rotation(45f).setDuration(MotionTokens.DUR_NORMAL)
                .setInterpolator(MotionTokens.EMPHASIZED_DECELERATE).start();

        scroll.setAlpha(0f);
        scroll.setScaleX(0.3f);
        scroll.setScaleY(0.2f);
        scroll.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(MotionTokens.DUR_SLOW - 80)
                .setInterpolator(MotionTokens.EMPHASIZED_DECELERATE).start();
        float dy = Ui.dp(activity, 14);
        int n = column.getChildCount();
        for (int i = 0; i < n; i++) {
            View c = column.getChildAt(i);
            c.setAlpha(0f);
            c.setTranslationY(dy);
            c.animate().alpha(1f).translationY(0f).setStartDelay(70L + (n - 1 - i) * 28L)
                    .setDuration(MotionTokens.DUR_NORMAL).setInterpolator(MotionTokens.ENTER).start();
        }
    }

    private static void closeUp(Activity activity, View column, final PopupWindow popup, final Runnable after) {
        if (popup == null) {
            after.run();
            return;
        }
        if (!Motion.animationsEnabled(activity)) {
            popup.dismiss();
            after.run();
            return;
        }
        View target = (View) column.getParent();
        target.animate().alpha(0f).scaleX(0.6f).scaleY(0.4f).setDuration(MotionTokens.DUR_FAST + 30)
                .setInterpolator(MotionTokens.EXIT).withEndAction(() -> {
                    popup.dismiss();
                    after.run();
                }).start();
    }

    private static View buildRow(Activity activity, Item item, boolean tile) {
        final int primary = Ui.attr(activity, R.attr.cmPrimary);
        LinearLayout row = new LinearLayout(activity);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(Ui.dp(activity, tile ? 52 : 48));
        row.setPadding(Ui.dp(activity, 10), Ui.dp(activity, 4), Ui.dp(activity, 12), Ui.dp(activity, 4));
        row.setBackgroundResource(R.drawable.bg_drop_row);
        row.setClickable(true);
        row.setFocusable(true);

        ImageView icon = new ImageView(activity);
        icon.setImageResource(item.icon);
        if (tile) {
            icon.setBackgroundResource(item.danger ? R.drawable.bg_drop_icon_tile_danger
                    : R.drawable.bg_drop_icon_tile);
            icon.setPadding(Ui.dp(activity, 8), Ui.dp(activity, 8), Ui.dp(activity, 8), Ui.dp(activity, 8));
            icon.setColorFilter(item.danger ? activity.getColor(R.color.accent_red)
                    : Ui.attr(activity, R.attr.cmOnPrimaryContainer));
            row.addView(icon, new LinearLayout.LayoutParams(Ui.dp(activity, 38), Ui.dp(activity, 38)));
        } else {
            icon.setColorFilter(primary);
            row.addView(icon, new LinearLayout.LayoutParams(Ui.dp(activity, 22), Ui.dp(activity, 22)));
        }

        LinearLayout textBox = new LinearLayout(activity);
        textBox.setOrientation(LinearLayout.VERTICAL);
        TextView label = new TextView(activity);
        label.setText(item.label);
        label.setTextSize(15f);
        label.setTextColor(activity.getColor(item.danger ? R.color.accent_red : R.color.text_primary));
        label.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START);
        textBox.addView(label, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        if (item.sub != null) {
            TextView sub = new TextView(activity);
            sub.setText(item.sub);
            sub.setTextSize(12f);
            sub.setTextColor(activity.getColor(R.color.text_tertiary));
            sub.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START);
            LinearLayout.LayoutParams subLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            subLp.topMargin = Ui.dp(activity, 1);
            textBox.addView(sub, subLp);
        }
        LinearLayout.LayoutParams labelLp = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        labelLp.setMarginStart(Ui.dp(activity, 12));
        row.addView(textBox, labelLp);
        return row;
    }
}
