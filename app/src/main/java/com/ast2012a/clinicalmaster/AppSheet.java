package com.ast2012a.clinicalmaster;

import android.content.Context;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.core.widget.NestedScrollView;

import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.bottomsheet.BottomSheetDialog;

import java.util.ArrayList;
import java.util.List;

final class AppSheet {
    final BottomSheetDialog dialog;
    final List<View> buttons = new ArrayList<>();
    private final Context context;
    private final LinearLayout actions;

    AppSheet(Context c, CharSequence title, View content) {
        context = c;
        dialog = new BottomSheetDialog(c, R.style.ClaudeSheetTheme);
        LinearLayout card = new LinearLayout(c);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackgroundResource(R.drawable.bg_dialog_card);
        card.setPadding(dp(20), dp(12), dp(20), dp(16));
        View handle = new View(c);
        handle.setBackground(TreeKit.pill(c, Ui.attr(c, R.attr.cmStroke), 0, 0f));
        LinearLayout.LayoutParams hp = new LinearLayout.LayoutParams(dp(40), dp(4));
        hp.gravity = Gravity.CENTER_HORIZONTAL;
        card.addView(handle, hp);
        TextView head = new TextView(c);
        head.setText(title);
        head.setTextSize(20f);
        head.setTypeface(Typeface.DEFAULT_BOLD);
        head.setTextColor(c.getColor(R.color.text_primary));
        head.setPadding(0, dp(14), 0, dp(6));
        card.addView(head, -1, -2);
        NestedScrollView scroll = new NestedScrollView(c);
        scroll.addView(content);
        card.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1f));
        actions = new LinearLayout(c);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.setPadding(0, dp(12), 0, 0);
        card.addView(actions, -1, -2);
        dialog.setContentView(card);
        BottomSheetBehavior<FrameLayout> behavior = dialog.getBehavior();
        behavior.setSkipCollapsed(true);
        behavior.setDraggable(false);
        behavior.setState(BottomSheetBehavior.STATE_EXPANDED);
        if (dialog.getWindow() != null) {
            dialog.getWindow().setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        }
        dialog.setCanceledOnTouchOutside(false);
    }

    void button(int label, boolean primary, Runnable action) {
        TextView b = new TextView(context);
        b.setText(label);
        b.setTextSize(15f);
        b.setTypeface(Typeface.DEFAULT_BOLD);
        b.setGravity(Gravity.CENTER);
        b.setTextColor(primary ? Ui.attr(context, R.attr.cmOnPrimary) : context.getColor(R.color.text_primary));
        b.setBackground(TreeKit.pill(context,
                primary ? Ui.attr(context, R.attr.cmPrimary) : Ui.attr(context, R.attr.cmSurface1),
                primary ? 0 : Ui.attr(context, R.attr.cmStroke), primary ? 0f : 1f));
        b.setOnClickListener(v -> {
            action.run();
            dialog.dismiss();
        });
        Ui.applyPressFeedback(b);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, dp(52), 1f);
        p.setMarginStart(buttons.isEmpty() ? 0 : dp(8));
        actions.addView(b, p);
        buttons.add(b);
    }

    static void style(EditText e) {
        Context c = e.getContext();
        e.setBackgroundResource(R.drawable.bg_input_field);
        e.setPadding(Ui.dp(c, 16), Ui.dp(c, 12), Ui.dp(c, 16), Ui.dp(c, 12));
        e.setTextColor(c.getColor(R.color.text_primary));
        e.setHintTextColor(c.getColor(R.color.text_secondary));
        e.setTextSize(16f);
        e.setMinHeight(Ui.dp(c, 52));
    }

    private int dp(float v) {
        return Ui.dp(context, v);
    }
}
