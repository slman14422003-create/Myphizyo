package com.ast2012a.clinicalmaster;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.view.View;

public class BookCoverView extends View {
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint spine = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint edge = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint img = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path clip = new Path();
    private final RectF rect = new RectF();
    private final Matrix matrix = new Matrix();
    private String initial = "";
    private int hue;
    private Bitmap bitmap;
    private BitmapShader shader;
    private float reveal = 1f;

    public BookCoverView(Context c) {
        super(c);
        text.setTypeface(Typeface.DEFAULT_BOLD);
        text.setTextAlign(Paint.Align.CENTER);
        text.setColor(0xF2FFFFFF);
        spine.setColor(0x33000000);
        edge.setStyle(Paint.Style.STROKE);
        edge.setStrokeWidth(TreeKit.dp(c, 1f));
        edge.setColor(0x26FFFFFF);
    }

    void setTitle(String title) {
        String t = title == null ? "" : title.trim();
        initial = t.isEmpty() ? "" : t.substring(0, t.offsetByCodePoints(0, 1)).toUpperCase();
        hue = Math.abs(t.hashCode()) % 7;
        fill.setShader(null);
        invalidate();
    }

    void setBitmap(Bitmap b) {
        bitmap = b;
        shader = b == null ? null : new BitmapShader(b, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
        ValueAnimatorHelper.fade(this);
        invalidate();
    }

    private int tone(float light) {
        int primary = Ui.attr(getContext(), R.attr.cmPrimary);
        float[] hsv = new float[3];
        Color.colorToHSV(primary, hsv);
        hsv[0] = (hsv[0] + hue * 22f) % 360f;
        hsv[1] = Math.min(1f, hsv[1] * 0.9f);
        hsv[2] = Math.min(1f, hsv[2] * light);
        return Color.HSVToColor(hsv);
    }

    @Override
    protected void onDraw(Canvas cv) {
        float w = getWidth();
        float h = getHeight();
        float r = TreeKit.dp(getContext(), 10);
        rect.set(0, 0, w, h);
        clip.reset();
        clip.addRoundRect(rect, r, r, Path.Direction.CW);
        cv.save();
        cv.clipPath(clip);
        if (shader != null) {
            float s = Math.max(w / bitmap.getWidth(), h / bitmap.getHeight());
            matrix.reset();
            matrix.setScale(s, s);
            matrix.postTranslate((w - bitmap.getWidth() * s) / 2f, 0);
            shader.setLocalMatrix(matrix);
            img.setShader(shader);
            cv.drawRect(rect, img);
        } else {
            fill.setShader(new LinearGradient(0, 0, w, h, tone(1f), tone(0.45f), Shader.TileMode.CLAMP));
            cv.drawRect(rect, fill);
            text.setTextSize(h * 0.34f);
            cv.drawText(initial, w / 2f, h * 0.5f + h * 0.12f, text);
        }
        boolean rtl = getLayoutDirection() == LAYOUT_DIRECTION_RTL;
        float sw = TreeKit.dp(getContext(), 7);
        float sx = rtl ? w - sw : 0;
        cv.drawRect(sx, 0, sx + sw, h, spine);
        float lx = rtl ? w - sw - TreeKit.dp(getContext(), 2) : sw + TreeKit.dp(getContext(), 2);
        edge.setColor(0x33FFFFFF);
        cv.drawLine(lx, 0, lx, h, edge);
        cv.restore();
        edge.setColor(0x26FFFFFF);
        cv.drawRoundRect(rect.left + 0.5f, rect.top + 0.5f, rect.right - 0.5f, rect.bottom - 0.5f, r, r, edge);
    }
}
