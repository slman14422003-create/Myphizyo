package com.ast2012a.clinicalmaster;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.PixelFormat;
import android.graphics.RadialGradient;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.graphics.ColorUtils;

final class NavIndicatorDrawable extends Drawable {
    private final Paint bar = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint glow = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final float barWidth;
    private final float barHeight;
    private final float top;
    private final float glowRadiusX;
    private final float glowRadiusY;
    private int accent = 0xFF2FD3BE;

    NavIndicatorDrawable(float density) {
        barWidth = 18f * density;
        barHeight = 3f * density;
        top = 8f * density;
        glowRadiusX = 22f * density;
        glowRadiusY = 11f * density;
        bar.setStyle(Paint.Style.FILL);
        glow.setStyle(Paint.Style.FILL);
        rebuild();
    }

    void setAccent(int color) {
        if (accent == color) return;
        accent = color;
        rebuild();
        invalidateSelf();
    }

    private void rebuild() {
        bar.setColor(accent);
        glow.setShader(new RadialGradient(0f, 0f, 1f,
                new int[]{ColorUtils.setAlphaComponent(accent, 110), ColorUtils.setAlphaComponent(accent, 0)},
                null, Shader.TileMode.CLAMP));
    }

    @Override
    public void draw(@NonNull Canvas canvas) {
        Rect b = getBounds();
        if (b.isEmpty()) return;
        float cx = b.exactCenterX();
        float cy = b.top + top + barHeight / 2f;
        canvas.save();
        canvas.translate(cx, cy);
        canvas.scale(glowRadiusX, glowRadiusY);
        canvas.drawCircle(0f, 0f, 1f, glow);
        canvas.restore();
        rect.set(cx - barWidth / 2f, b.top + top, cx + barWidth / 2f, b.top + top + barHeight);
        canvas.drawRoundRect(rect, barHeight / 2f, barHeight / 2f, bar);
    }

    @Override
    public void setAlpha(int alpha) {
    }

    @Override
    public void setColorFilter(@Nullable ColorFilter colorFilter) {
    }

    @Override
    public int getOpacity() {
        return PixelFormat.TRANSLUCENT;
    }
}
