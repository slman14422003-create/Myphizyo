package com.ast2012a.clinicalmaster;

import android.app.Dialog;
import android.content.Context;
import android.graphics.drawable.ColorDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.appcompat.widget.LinearLayoutCompat;
import androidx.core.view.WindowCompat;

/** Turns any dialog into a full app screen with a back header. */
final class Screens {
    static void full(Dialog d, ViewGroup root) {
        Window w = d.getWindow();
        if (w == null || root == null) return;
        Context c = d.getContext();
        float dp = c.getResources().getDisplayMetrics().density;
        int bg = Ui.attr(c, R.attr.cmBgDeep);
        AppLock.blockOverlays(w);
        if (AppLock.isSecureEnabled(c)) w.addFlags(WindowManager.LayoutParams.FLAG_SECURE);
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
        int size = (int) (48 * dp);
        back.setPadding(p, p, p, p);
        back.setBackgroundResource(R.drawable.bg_icon_button);
        back.setContentDescription(c.getString(R.string.ui_cancel));
        back.setOnClickListener(v -> d.cancel());

        FrameLayout header = new FrameLayout(c);
        TextView title = root.findViewById(R.id.cd_title);
        if (title != null && title.getVisibility() == View.VISIBLE) {
            ((ViewGroup) title.getParent()).removeView(title);
            title.setGravity(Gravity.CENTER);
            title.setTextAlignment(View.TEXT_ALIGNMENT_GRAVITY);
            FrameLayout.LayoutParams t = new FrameLayout.LayoutParams(-1, -2, Gravity.CENTER);
            t.setMarginStart(size + p);
            t.setMarginEnd(size + p);
            header.addView(title, t);
        }
        header.addView(back, new FrameLayout.LayoutParams(size, size, Gravity.START | Gravity.CENTER_VERTICAL));
        ViewGroup.MarginLayoutParams h = root instanceof LinearLayoutCompat
                ? new LinearLayoutCompat.LayoutParams(-1, -2)
                : new LinearLayout.LayoutParams(-1, -2);
        h.setMargins(p, p, p, 0);
        root.addView(header, 0, h);
    }
}
