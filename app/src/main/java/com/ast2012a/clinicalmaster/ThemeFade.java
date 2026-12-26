package com.ast2012a.clinicalmaster;

import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;

final class ThemeFade {
    private static Bitmap pending;
    private static long pendingAt;

    private ThemeFade() {
    }

    static void capture(Activity activity) {
        try {
            View decor = activity.getWindow().getDecorView();
            if (decor.getWidth() <= 0 || decor.getHeight() <= 0) return;
            Bitmap b = Bitmap.createBitmap(decor.getWidth(), decor.getHeight(), Bitmap.Config.ARGB_8888);
            decor.draw(new Canvas(b));
            pending = b;
            pendingAt = SystemClock.elapsedRealtime();
        } catch (Throwable t) {
            pending = null;
        }
    }

    static void play(final Activity activity) {
        final Bitmap b = pending;
        pending = null;
        if (b == null || SystemClock.elapsedRealtime() - pendingAt > 3000L) return;
        if (!(activity.getWindow().getDecorView() instanceof ViewGroup)) return;
        final ViewGroup decor = (ViewGroup) activity.getWindow().getDecorView();
        final ImageView overlay = new ImageView(activity);
        overlay.setImageBitmap(b);
        overlay.setScaleType(ImageView.ScaleType.FIT_XY);
        overlay.setClickable(true);
        decor.addView(overlay, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        Spring.on(overlay).alpha(0f).setStartDelay(60L).setDuration(MotionTokens.DUR_THEME_FADE)
                .setInterpolator(MotionTokens.SMOOTH).withEndAction(() -> {
                    decor.removeView(overlay);
                    b.recycle();
                }).start();
    }
}
