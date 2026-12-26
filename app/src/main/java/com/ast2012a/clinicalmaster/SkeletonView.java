package com.ast2012a.clinicalmaster;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;

final class SkeletonView extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF box = new RectF();

    SkeletonView(Context c) {
        super(c);
        paint.setColor(Ui.attr(c, R.attr.cmSurface2));
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        int side = Ui.dp(getContext(), 16);
        int height = Ui.dp(getContext(), 84);
        int gap = Ui.dp(getContext(), 12);
        int radius = Ui.dp(getContext(), 18);
        for (int top = gap, n = 0; n < 5 && top < getHeight(); n++, top += height + gap) {
            box.set(side, top, getWidth() - side, top + height);
            canvas.drawRoundRect(box, radius, radius, paint);
        }
    }
}
