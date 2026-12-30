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

    /** Dropdown beside the tapped view: opens downward, or upward when there is more room above. */
    static Dialog dropdown(android.app.Activity a, View anchor, View content) {
        Dialog d = new Dialog(a, R.style.ClaudeDialogTheme);
        ScrollView box = new ScrollView(d.getContext());
        box.setVerticalScrollBarEnabled(false);
        box.setBackgroundResource(R.drawable.bg_popup_menu);
        box.setClipToOutline(true);
        content.setPadding(Ui.dp(a, 8), Ui.dp(a, 8), Ui.dp(a, 8), Ui.dp(a, 8));
        box.addView(content);
        d.setContentView(box);

        View root = a.getWindow().getDecorView();
        int[] at = new int[2];
        anchor.getLocationOnScreen(at);
        int edge = Ui.dp(a, 12);
        int width = Math.min(Ui.dp(a, 264), root.getWidth() - 2 * edge);
        int x = at[0] + anchor.getWidth() / 2 < root.getWidth() / 2
                ? at[0] : at[0] + anchor.getWidth() - width;
        x = Math.max(edge, Math.min(x, root.getWidth() - width - edge));
        box.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        int wanted = box.getMeasuredHeight();
        int below = root.getHeight() - at[1] - anchor.getHeight() - Ui.dp(a, 56);
        int above = at[1] - Ui.dp(a, 40);
        boolean up = wanted > below && above > below;
        int height = Math.min(wanted, up ? above : below);

        Window w = d.getWindow();
        w.setBackgroundDrawable(new ColorDrawable(0));
        w.addFlags(android.view.WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN);
        w.setGravity(Gravity.TOP | Gravity.LEFT);
        android.view.WindowManager.LayoutParams p = w.getAttributes();
        p.x = x;
        p.y = up ? at[1] - height - Ui.dp(a, 4) : at[1] + anchor.getHeight() + Ui.dp(a, 4);
        p.dimAmount = 0.25f;
        w.setAttributes(p);
        w.setLayout(width, wanted > height ? height : ViewGroup.LayoutParams.WRAP_CONTENT);
        PressFx.attach(w);
        Motion.dropdown(d, at[0] + anchor.getWidth() / 2f - x, up);
        return d;
    }

    static Dialog menu(Context c, View content) {
        Dialog d = new Dialog(c, R.style.ClaudeDialogTheme);
        DragSheet box = new DragSheet(d.getContext(), d);
        box.setBackgroundResource(R.drawable.bg_sheet);
        box.addView(handle(d.getContext()));
        ScrollView scroll = new ScrollView(d.getContext());
        scroll.setVerticalScrollBarEnabled(false);
        scroll.addView(content);
        box.scroller = scroll;
        box.addView(scroll, new LinearLayout.LayoutParams(-1, -2));
        content.setPadding(Ui.dp(c, 12), Ui.dp(c, 4), Ui.dp(c, 12), Ui.dp(c, 20));
        d.setContentView(box);
        dock(d);
        // Wide screens (tablet, landscape): keep the sheet centred instead of stretched.
        int screen = c.getResources().getDisplayMetrics().widthPixels;
        if (screen > Ui.dp(c, 520)) d.getWindow().setLayout(Ui.dp(c, 520), ViewGroup.LayoutParams.WRAP_CONTENT);
        PressFx.attach(d.getWindow());
        Motion.slideSheet(d);
        return d;
    }
}
