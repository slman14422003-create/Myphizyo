package com.ast2012a.clinicalmaster;

import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.activity.OnBackPressedCallback;
import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.appbar.MaterialToolbar;

import java.util.ArrayList;
import java.util.List;

/** iOS-like settings: a list of categories, each opening its own page inside the same screen. */
final class SettingsPages {
    static void install(AppCompatActivity a, MaterialToolbar toolbar) {
        LinearLayout content = a.findViewById(R.id.settings_content);
        List<View> intro = new ArrayList<>();
        List<TextView> labels = new ArrayList<>();
        List<List<View>> pages = new ArrayList<>();
        for (int i = 0; i < content.getChildCount(); i++) {
            View v = content.getChildAt(i);
            if (v instanceof TextView) {
                labels.add((TextView) v);
                pages.add(new ArrayList<>());
            } else if (pages.isEmpty()) intro.add(v);
            else pages.get(pages.size() - 1).add(v);
        }
        if (pages.isEmpty()) return;
        View sample = pages.get(0).get(0);
        LinearLayout menu = new LinearLayout(a);
        menu.setOrientation(LinearLayout.VERTICAL);
        Drawable bg = sample.getBackground();
        if (bg != null && bg.getConstantState() != null) menu.setBackground(bg.getConstantState().newDrawable());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams((LinearLayout.LayoutParams) sample.getLayoutParams());
        lp.topMargin = dp(a, 16);
        content.addView(menu, intro.size(), lp);

        int[] icons = {R.drawable.ic_bell, R.drawable.ic_nav_home_tab, R.drawable.ic_clipboard,
                R.drawable.ic_download, R.drawable.ic_pdf, R.drawable.ic_folder, R.drawable.ic_nav_protocols_tab};
        int[] tints = {0xFFE5533D, 0xFF5E5CE6, 0xFF34A853, 0xFF0A84FF, 0xFFFF9500, 0xFF30B0C7, 0xFF8E8E93};
        CharSequence title = toolbar.getTitle();
        int[] open = {-1};
        Runnable[] show = new Runnable[1];
        OnBackPressedCallback back = new OnBackPressedCallback(false) {
            @Override
            public void handleOnBackPressed() {
                open[0] = -1;
                show[0].run();
            }
        };
        show[0] = () -> {
            boolean root = open[0] < 0;
            for (View v : intro) v.setVisibility(root ? View.VISIBLE : View.GONE);
            menu.setVisibility(root ? View.VISIBLE : View.GONE);
            for (int i = 0; i < pages.size(); i++) {
                labels.get(i).setVisibility(View.GONE);
                for (View v : pages.get(i)) v.setVisibility(open[0] == i ? View.VISIBLE : View.GONE);
            }
            toolbar.setTitle(root ? title : labels.get(open[0]).getText());
            back.setEnabled(!root);
            content.setAlpha(0f);
            content.animate().alpha(1f).setDuration(MotionTokens.DUR_QUICK).start();
        };
        TypedValue ripple = new TypedValue();
        a.getTheme().resolveAttribute(android.R.attr.selectableItemBackground, ripple, true);
        for (int i = 0; i < pages.size(); i++) {
            final int index = i;
            LinearLayout row = new LinearLayout(a);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(a, 14), dp(a, 11), dp(a, 14), dp(a, 11));
            row.setBackgroundResource(ripple.resourceId);
            ImageView icon = new ImageView(a);
            GradientDrawable tile = new GradientDrawable();
            tile.setColor(tints[i % tints.length]);
            tile.setCornerRadius(dp(a, 8));
            icon.setBackground(tile);
            icon.setPadding(dp(a, 6), dp(a, 6), dp(a, 6), dp(a, 6));
            icon.setImageResource(icons[i % icons.length]);
            icon.setImageTintList(ColorStateList.valueOf(Color.WHITE));
            row.addView(icon, dp(a, 32), dp(a, 32));
            TextView text = new TextView(a);
            text.setText(labels.get(i).getText());
            text.setTextSize(16);
            text.setPaddingRelative(dp(a, 14), 0, 0, 0);
            row.addView(text, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
            TextView chevron = new TextView(a);
            boolean rtl = a.getResources().getConfiguration().getLayoutDirection() == View.LAYOUT_DIRECTION_RTL;
            chevron.setText(rtl ? "\u2039" : "\u203A");
            chevron.setTextSize(22);
            chevron.setAlpha(0.5f);
            row.addView(chevron);
            row.setOnClickListener(v -> {
                open[0] = index;
                show[0].run();
            });
            menu.addView(row);
        }
        a.getOnBackPressedDispatcher().addCallback(a, back);
        toolbar.setNavigationOnClickListener(v -> {
            if (open[0] >= 0) back.handleOnBackPressed();
            else a.finish();
        });
        show[0].run();
    }

    private static int dp(AppCompatActivity a, int v) {
        return Math.round(v * a.getResources().getDisplayMetrics().density);
    }
}
