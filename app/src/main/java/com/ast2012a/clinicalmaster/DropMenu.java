package com.ast2012a.clinicalmaster;

import android.app.Activity;
import android.app.Dialog;
import android.graphics.Color;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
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

    static Dialog showDown(Activity activity, View anchor, Item[] items, OnPick onPick) {
        return showDown(activity, anchor, items, onPick, null);
    }

    static Dialog showDown(Activity activity, View anchor, Item[] items, OnPick onPick, Runnable onDismiss) {
        LinearLayout column = column(activity);
        Dialog d = Sheets.dropdown(activity, anchor, column);
        fill(activity, column, items, id -> {
            d.dismiss();
            onPick.onPick(id);
        });
        if (onDismiss != null) d.setOnDismissListener(x -> onDismiss.run());
        d.show();
        return d;
    }

    static final int ID_MORE = -2;
    static final int ID_BACK = -3;

    static Dialog showDownPaged(Activity activity, View anchor, Item[] root, Item[] more, OnPick onPick) {
        LinearLayout column = column(activity);
        Dialog d = Sheets.dropdown(activity, anchor, column);
        OnPick[] handler = new OnPick[1];
        handler[0] = id -> {
            if (id == ID_MORE) {
                fill(activity, column, more, handler[0]);
            } else if (id == ID_BACK) {
                fill(activity, column, root, handler[0]);
            } else {
                d.dismiss();
                onPick.onPick(id);
            }
        };
        fill(activity, column, root, handler[0]);
        d.show();
        return d;
    }

    static void showUp(Activity activity, View button, CharSequence title, Item[] items, OnPick onPick) {
        showUp(activity, button, title, items, 0, onPick);
    }

    static void showUp(Activity activity, View button, CharSequence title, Item[] items,
                       int gridCount, OnPick onPick) {
        LinearLayout column = column(activity);
        Dialog d = Sheets.menu(activity, column);
        TextView head = new TextView(activity);
        head.setText(title);
        head.setTextSize(20f);
        head.setTypeface(head.getTypeface(), android.graphics.Typeface.BOLD);
        head.setTextColor(activity.getColor(R.color.text_primary));
        head.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START);
        head.setPadding(Ui.dp(activity, 6), 0, Ui.dp(activity, 6), Ui.dp(activity, 12));
        column.addView(head, new LinearLayout.LayoutParams(-1, -2));
        LinearLayout gridRow = null;
        for (int i = 0; i < items.length; i++) {
            final Item item = items[i];
            View.OnClickListener pick = v -> {
                d.dismiss();
                onPick.onPick(item.id);
            };
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
            lp.topMargin = Ui.dp(activity, 6);
            if (i < gridCount) {
                if (i % 2 == 0) {
                    gridRow = new LinearLayout(activity);
                    column.addView(gridRow, lp);
                }
                View tile = buildTile(activity, item, false);
                tile.setOnClickListener(pick);
                LinearLayout.LayoutParams tileLp = new LinearLayout.LayoutParams(0, -1, 1f);
                tileLp.setMarginStart(Ui.dp(activity, 4));
                tileLp.setMarginEnd(Ui.dp(activity, 4));
                gridRow.addView(tile, tileLp);
                continue;
            }
            View row = buildRow(activity, item, false);
            row.setOnClickListener(pick);
            column.addView(row, lp);
        }
        button.setRotation(45f);
        d.setOnDismissListener(x -> button.setRotation(0f));
        d.show();
    }

    private static LinearLayout column(Activity activity) {
        LinearLayout column = new LinearLayout(activity);
        column.setOrientation(LinearLayout.VERTICAL);
        return column;
    }

    private static void fill(Activity activity, LinearLayout column, Item[] items, OnPick onPick) {
        column.removeAllViews();
        for (Item item : items) {
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
            if (item.divider) {
                View line = new View(activity);
                line.setBackgroundColor(Ui.attr(activity, R.attr.cmStrokeSoft));
                lp.height = Ui.dp(activity, 1);
                lp.setMargins(Ui.dp(activity, 10), Ui.dp(activity, 6), Ui.dp(activity, 10), Ui.dp(activity, 6));
                column.addView(line, lp);
                continue;
            }
            if (item.custom != null) {
                column.addView(item.custom, lp);
                continue;
            }
            View row = buildRow(activity, item, true);
            row.setMinimumHeight(Ui.dp(activity, 48));
            row.setPadding(row.getPaddingLeft(), Ui.dp(activity, 4), row.getPaddingRight(), Ui.dp(activity, 4));
            row.setOnClickListener(v -> onPick.onPick(item.id));
            lp.topMargin = Ui.dp(activity, 4);
            column.addView(row, lp);
        }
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
        label.setTextSize(16f);
        label.setTextColor(activity.getColor(item.danger ? R.color.accent_red : R.color.text_primary));
        label.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START);
        textBox.addView(label, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        if (item.sub != null) {
            TextView sub = new TextView(activity);
            sub.setText(item.sub);
            sub.setTextSize(12f);
            sub.setTextColor(activity.getColor(R.color.text_secondary));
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
