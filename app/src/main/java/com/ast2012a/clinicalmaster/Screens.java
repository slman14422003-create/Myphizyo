package com.ast2012a.clinicalmaster;

import android.app.Dialog;
import android.content.Context;
import android.graphics.drawable.ColorDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.ImageView;
import android.widget.LinearLayout;
import androidx.core.view.WindowCompat;

/** Turns any dialog into a full app screen with a back header. */
final class Screens {
    static void full(Dialog d, LinearLayout root) {
        Window w = d.getWindow();
        if (w == null || root == null) return;
        Context c = d.getContext();
        float dp = c.getResources().getDisplayMetrics().density;
        int bg = c.getColor(R.color.bg_deep_1);
        w.setBackgroundDrawable(new ColorDrawable(bg));
        w.getDecorView().setOnTouchListener(null);
        w.getDecorView().setPadding(0, 0, 0, 0);
        w.setLayout(-1, -1);
        w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        WindowCompat.setDecorFitsSystemWindows(w, true);
        View content = w.findViewById(android.R.id.content);
        content.setFitsSystemWindows(true);
        ViewGroup.LayoutParams lp = root.getLayoutParams();
        lp.width = -1;
        lp.height = -1;
        root.setLayoutParams(lp);
        root.setBackgroundColor(bg);
        ImageView back = new ImageView(c);
        back.setImageResource(R.drawable.ic_arrow_back);
        back.setColorFilter(c.getColor(R.color.text_primary));
        int p = (int) (12 * dp);
        back.setPadding(p, p, p, p);
        back.setContentDescription(c.getString(R.string.ui_cancel));
        back.setOnClickListener(v -> d.cancel());
        LinearLayout.LayoutParams b = new LinearLayout.LayoutParams((int) (48 * dp), (int) (48 * dp));
        b.gravity = Gravity.START;
        b.setMargins(p, p, p, 0);
        root.addView(back, 0, b);
    }
}
