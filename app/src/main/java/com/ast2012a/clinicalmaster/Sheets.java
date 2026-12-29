package com.ast2012a.clinicalmaster;

import android.app.Dialog;
import android.content.Context;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.LinearLayout;
import android.widget.ScrollView;

final class Sheets {
    private Sheets() {
    }

    static void dock(Dialog d) {
        Window w = d.getWindow();
        if (w == null) return;
        w.setBackgroundDrawable(new ColorDrawable(0));
        w.setGravity(Gravity.BOTTOM);
        w.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    static View handle(Context c) {
        View v = new View(c);
        GradientDrawable g = new GradientDrawable();
        g.setColor(Ui.attr(c, R.attr.cmStroke));
        g.setCornerRadius(Ui.dp(c, 2));
        v.setBackground(g);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(Ui.dp(c, 40), Ui.dp(c, 4));
        lp.gravity = Gravity.CENTER_HORIZONTAL;
        lp.topMargin = Ui.dp(c, 10);
        lp.bottomMargin = Ui.dp(c, 6);
        v.setLayoutParams(lp);
        return v;
    }

    static Dialog menu(Context c, View content) {
        Dialog d = new Dialog(c, R.style.ClaudeDialogTheme);
        LinearLayout box = new LinearLayout(d.getContext());
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackgroundResource(R.drawable.bg_sheet);
        box.addView(handle(d.getContext()));
        ScrollView scroll = new ScrollView(d.getContext());
        scroll.setVerticalScrollBarEnabled(false);
        scroll.addView(content);
        box.addView(scroll, new LinearLayout.LayoutParams(-1, -2));
        content.setPadding(Ui.dp(c, 12), Ui.dp(c, 4), Ui.dp(c, 12), Ui.dp(c, 20));
        d.setContentView(box);
        dock(d);
        PressFx.attach(d.getWindow());
        Motion.sheet(d);
        return d;
    }
}
