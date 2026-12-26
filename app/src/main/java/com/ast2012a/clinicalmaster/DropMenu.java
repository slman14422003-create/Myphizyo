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
        column.setScaleX(0.92f);
        column.setScaleY(0.84f);
        Spring.on(column).alpha(1f).scaleX(1f).scaleY(1f).setDuration(MotionTokens.DUR_NORMAL)
                .setInterpolator(MotionTokens.EMPHASIZED_DECELERATE).withLayer().start();
        float dy = Ui.dp(activity, 6);
        for (int i = 0; i < column.getChildCount(); i++) {
            View c = column.getChildAt(i);
            c.setAlpha(0f);
            c.setTranslationY(-dy);
            Spring.on(c).alpha(1f).translationY(0f)
                    .setStartDelay(30L + Math.min(i, 8) * 30L)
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
            scroll.setScaleX(0.92f);
            scroll.setScaleY(0.84f);
            Spring.on(scroll).alpha(1f).scaleX(1f).scaleY(1f).setDuration(MotionTokens.DUR_NORMAL + 40)
                    .setInterpolator(MotionTokens.EMPHASIZED_DECELERATE).withLayer().start();
            rowsIn(0f);
        }

        void rowsIn(float dx) {
            float dy = Ui.dp(activity, 6);
            for (int i = 0; i < column.getChildCount(); i++) {
                View c = column.getChildAt(i);
                c.setAlpha(0f);
                c.setTranslationY(-dy);
                c.setTranslationX(dx);
                Spring.on(c).alpha(1f).translationY(0f).translationX(0f)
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
            Spring.on(column).cancel();
            Spring.on(column).alpha(0f).translationX(-shift)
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
                        Spring.on(column).alpha(1f).translationX(0f)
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
            Spring.on(scroll).alpha(0f).scaleX(0.92f).scaleY(0.88f)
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
        showUp(activity, button, title, items, 0, onPick);
    }

    /** The first {@code gridCount} items are drawn as large two-column tiles, the rest as compact rows. */
    static void showUp(final Activity activity, final View button, CharSequence title, Item[] items,
                       int gridCount, final OnPick onPick) {
        final View capsule = (View) button.getParent();
        final int screenW = activity.getResources().getDisplayMetrics().widthPixels;
        final int width = Math.min(screenW - Ui.dp(activity, 32), Ui.dp(activity, 340));

        final LinearLayout column = new LinearLayout(activity);
        column.setOrientation(LinearLayout.VERTICAL);
        column.setBackgroundResource(R.drawable.bg_nav_menu);
        int pad = Ui.dp(activity, 12);
        column.setPadding(pad, Ui.dp(activity, 16), pad, pad);

        TextView head = new TextView(activity);
        head.setText(title);
        head.setTextSize(13f);
        head.setTypeface(head.getTypeface(), android.graphics.Typeface.BOLD);
        head.setTextColor(activity.getColor(R.color.text_secondary));
        head.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START);
        head.setPadding(Ui.dp(activity, 6), 0, Ui.dp(activity, 6), Ui.dp(activity, 12));
        column.addView(head, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        final PopupWindow[] holder = new PopupWindow[1];
        final boolean[] closing = new boolean[1];
        LinearLayout gridRow = null;
        for (int i = 0; i < items.length; i++) {
            final Item item = items[i];
            View.OnClickListener pick = v -> {
                if (closing[0]) return;
                closing[0] = true;
                if (Motion.animationsEnabled(activity)) {
                    Spring.on(button).cancel();
                    Spring.on(button).rotation(0f).setDuration(MotionTokens.DUR_FAST + 30)
                            .setInterpolator(MotionTokens.ENTER).start();
                } else {
                    button.setRotation(0f);
                }
                closeUp(activity, column, holder[0], () -> onPick.onPick(item.id));
            };
            if (i < gridCount) {
                if (i % 2 == 0) {
                    gridRow = new LinearLayout(activity);
                    gridRow.setOrientation(LinearLayout.HORIZONTAL);
                    LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                    if (i >= 2) rowLp.topMargin = Ui.dp(activity, 8);
                    column.addView(gridRow, rowLp);
                }
                View tile = buildTile(activity, item, i == 0);
                tile.setOnClickListener(pick);
                LinearLayout.LayoutParams tileLp = new LinearLayout.LayoutParams(
                        0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
                if (i % 2 == 0) tileLp.setMarginEnd(Ui.dp(activity, 4));
                else tileLp.setMarginStart(Ui.dp(activity, 4));
                gridRow.addView(tile, tileLp);
                if (i == gridCount - 1 && i % 2 == 0) {
                    View spacer = new View(activity);
                    LinearLayout.LayoutParams spacerLp = new LinearLayout.LayoutParams(0, 1, 1f);
                    spacerLp.setMarginStart(Ui.dp(activity, 4));
                    gridRow.addView(spacer, spacerLp);
                }
                if (i == gridCount - 1 && i < items.length - 1) {
                    View line = new View(activity);
                    line.setBackgroundColor(Ui.attr(activity, R.attr.cmStrokeSoft));
                    LinearLayout.LayoutParams lineLp = new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(activity, 1));
                    lineLp.setMargins(Ui.dp(activity, 6), Ui.dp(activity, 12), Ui.dp(activity, 6), Ui.dp(activity, 6));
                    column.addView(line, lineLp);
                }
                continue;
            }
            View row = buildRow(activity, item, false);
            row.setOnClickListener(pick);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            if (i > gridCount) lp.topMargin = Ui.dp(activity, 2);
            column.addView(row, lp);
        }

        int[] cap = new int[2];
        capsule.getLocationOnScreen(cap);
        int[] btn = new int[2];
        button.getLocationOnScreen(btn);
        int gap = Ui.dp(activity, 14);
        int bottomEdge = btn[1] - Ui.dp(activity, 6);
        int maxH = Math.max(Ui.dp(activity, 200), bottomEdge - Ui.dp(activity, 72) - gap);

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
            if (button.getRotation() == 0f) return;
            Spring.on(button).cancel();
            if (Motion.animationsEnabled(activity)) {
                Spring.on(button).rotation(0f).setDuration(MotionTokens.DUR_NORMAL)
                        .setInterpolator(MotionTokens.ENTER).start();
            } else {
                button.setRotation(0f);
            }
        });

        int x = (screenW - width) / 2;
        int y = bottomEdge - height - gap;
        final float pivotX = btn[0] + button.getWidth() / 2f - x;
        scroll.setPivotX(pivotX);
        scroll.setPivotY(height);
        popup.showAtLocation(capsule.getRootView(), Gravity.TOP | Gravity.LEFT, x, y);

        if (!Motion.animationsEnabled(activity)) {
            button.setRotation(45f);
            return;
        }
        Spring.on(button).cancel();
        Spring.on(button).rotation(45f).setDuration(MotionTokens.DUR_NORMAL)
                .setInterpolator(MotionTokens.EMPHASIZED_DECELERATE).start();

        scroll.setAlpha(0f);
        scroll.setScaleX(0.6f);
        scroll.setScaleY(0.5f);
        Spring.on(scroll).alpha(1f).scaleX(1f).scaleY(1f).setDuration(MotionTokens.DUR_SLOW - 60)
                .setInterpolator(MotionTokens.EMPHASIZED_DECELERATE).withLayer().start();
        float dy = Ui.dp(activity, 12);
        int n = Math.min(column.getChildCount(), 8);
        for (int i = 0; i < n; i++) {
            View c = column.getChildAt(i);
            c.setAlpha(0f);
            c.setTranslationY(dy);
            Spring.on(c).alpha(1f).translationY(0f).setStartDelay(50L + Math.min(n - 1 - i, 8) * 30L)
                    .setDuration(MotionTokens.DUR_NORMAL + 30).setInterpolator(MotionTokens.EMPHASIZED_DECELERATE).start();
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
        Spring.on(target).alpha(0f).scaleX(0.6f).scaleY(0.4f).setDuration(MotionTokens.DUR_FAST + 30)
                .setInterpolator(MotionTokens.EXIT).withEndAction(() -> {
                    popup.dismiss();
                    after.run();
                }).start();
    }

    private static View buildTile(Activity activity, Item item, boolean featured) {
        final int accent = Ui.attr(activity, R.attr.cmPrimary);
        final float radius = Ui.dp(activity, 20);
        LinearLayout tile = new LinearLayout(activity);
        tile.setOrientation(LinearLayout.VERTICAL);
        tile.setGravity(Gravity.START | Gravity.TOP);
        tile.setMinimumHeight(Ui.dp(activity, 98));
        tile.setPadding(Ui.dp(activity, 14), Ui.dp(activity, 14), Ui.dp(activity, 14), Ui.dp(activity, 12));
        tile.setClickable(true);
        tile.setFocusable(true);
        tile.setContentDescription(item.label);

        android.graphics.drawable.GradientDrawable fill = new android.graphics.drawable.GradientDrawable();
        fill.setCornerRadius(radius);
        fill.setColor(featured ? ColorUtils.setAlphaComponent(accent, 40) : Ui.attr(activity, R.attr.cmHighlight));
        fill.setStroke(Ui.dp(activity, 1), featured ? ColorUtils.setAlphaComponent(accent, 120)
                : Ui.attr(activity, R.attr.cmStrokeSoft));
        android.graphics.drawable.GradientDrawable mask = new android.graphics.drawable.GradientDrawable();
        mask.setCornerRadius(radius);
        mask.setColor(Color.WHITE);
        tile.setBackground(new android.graphics.drawable.RippleDrawable(
                android.content.res.ColorStateList.valueOf(ColorUtils.setAlphaComponent(accent, 56)), fill, mask));

        ImageView icon = new ImageView(activity);
        icon.setImageResource(item.icon);
        icon.setPadding(Ui.dp(activity, 9), Ui.dp(activity, 9), Ui.dp(activity, 9), Ui.dp(activity, 9));
        icon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        if (featured) {
            android.graphics.drawable.GradientDrawable chip = new android.graphics.drawable.GradientDrawable();
            chip.setCornerRadius(Ui.dp(activity, 14));
            chip.setColor(accent);
            icon.setBackground(chip);
            icon.setColorFilter(Ui.attr(activity, android.R.attr.colorBackground) | 0xFF000000);
        } else {
            icon.setBackgroundResource(R.drawable.bg_drop_icon_tile);
            icon.setColorFilter(Ui.attr(activity, R.attr.cmOnPrimaryContainer));
        }
        tile.addView(icon, new LinearLayout.LayoutParams(Ui.dp(activity, 40), Ui.dp(activity, 40)));

        TextView label = new TextView(activity);
        label.setText(item.label);
        label.setTextSize(14f);
        label.setTypeface(label.getTypeface(), android.graphics.Typeface.BOLD);
        label.setTextColor(activity.getColor(R.color.text_primary));
        label.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START);
        label.setMaxLines(2);
        label.setEllipsize(android.text.TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams labelLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        labelLp.topMargin = Ui.dp(activity, 10);
        tile.addView(label, labelLp);
        return tile;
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
