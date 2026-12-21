package com.ast2012a.clinicalmaster;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.PopupWindow;
import android.widget.TextView;

import androidx.core.graphics.ColorUtils;

/** Styled dropdown that matches the app surfaces (replaces the plain PopupMenu). */
final class SortPopup {
    interface OnPick {
        void onPick(int id);
    }

    private SortPopup() {
    }

    static void show(final Activity activity, View anchor, final int[] ids, final int[] labels,
                     final int[] icons, int selectedId, final OnPick onPick) {
        final int primary = Ui.attr(activity, R.attr.cmPrimary);
        final int textColor = activity.getColor(R.color.text_primary);
        final int pad = Ui.dp(activity, 6);

        LinearLayout column = new LinearLayout(activity);
        column.setOrientation(LinearLayout.VERTICAL);
        column.setBackgroundResource(R.drawable.bg_popup_surface);
        column.setPadding(pad, pad, pad, pad);

        final PopupWindow popup = new PopupWindow(column,
                Math.max(anchor.getWidth(), Ui.dp(activity, 220)),
                ViewGroup.LayoutParams.WRAP_CONTENT, true);
        popup.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        popup.setElevation(Ui.dp(activity, 12));
        popup.setOutsideTouchable(true);

        for (int i = 0; i < ids.length; i++) {
            final int id = ids[i];
            boolean selected = id == selectedId;

            LinearLayout row = new LinearLayout(activity);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setMinimumHeight(Ui.dp(activity, 48));
            row.setPadding(Ui.dp(activity, 12), 0, Ui.dp(activity, 12), 0);
            GradientDrawable bg = new GradientDrawable();
            bg.setCornerRadius(Ui.dp(activity, 16));
            bg.setColor(selected ? ColorUtils.setAlphaComponent(primary, 38) : Color.TRANSPARENT);
            row.setBackground(bg);
            row.setClickable(true);
            row.setFocusable(true);
            LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            rowLp.topMargin = i == 0 ? 0 : Ui.dp(activity, 2);

            ImageView icon = new ImageView(activity);
            icon.setImageResource(icons[i]);
            icon.setColorFilter(selected ? primary : activity.getColor(R.color.text_secondary));
            row.addView(icon, new LinearLayout.LayoutParams(Ui.dp(activity, 20), Ui.dp(activity, 20)));

            TextView label = new TextView(activity);
            label.setText(labels[i]);
            label.setTextSize(15f);
            label.setTextColor(selected ? primary : textColor);
            if (selected) label.setTypeface(label.getTypeface(), android.graphics.Typeface.BOLD);
            label.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START);
            LinearLayout.LayoutParams labelLp = new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            labelLp.setMarginStart(Ui.dp(activity, 12));
            labelLp.setMarginEnd(Ui.dp(activity, 8));
            row.addView(label, labelLp);

            ImageView check = new ImageView(activity);
            check.setImageResource(R.drawable.ic_check);
            check.setColorFilter(primary);
            check.setVisibility(selected ? View.VISIBLE : View.INVISIBLE);
            row.addView(check, new LinearLayout.LayoutParams(Ui.dp(activity, 18), Ui.dp(activity, 18)));

            row.setOnClickListener(v -> {
                popup.dismiss();
                onPick.onPick(id);
            });
            column.addView(row, rowLp);
        }

        column.setPivotY(0f);
        popup.showAsDropDown(anchor, 0, Ui.dp(activity, 6));
        if (!Motion.animationsEnabled(activity)) return;
        column.setAlpha(0f);
        column.setScaleX(0.94f);
        column.setScaleY(0.9f);
        Spring.on(column).alpha(1f).scaleX(1f).scaleY(1f).setDuration(MotionTokens.DUR_NORMAL)
                .setInterpolator(MotionTokens.EMPHASIZED_DECELERATE).withLayer().start();
    }
}
