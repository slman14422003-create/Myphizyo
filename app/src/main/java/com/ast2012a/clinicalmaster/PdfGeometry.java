package com.ast2012a.clinicalmaster;

import android.graphics.Bitmap;
import android.graphics.Matrix;
import android.graphics.RectF;

final class PdfGeometry {

    final int rotation;
    final RectF crop;

    PdfGeometry(int rotation, RectF crop) {
        this.rotation = ((rotation % 360) + 360) % 360;
        this.crop = crop == null ? new RectF(0f, 0f, 1f, 1f) : new RectF(crop);
    }

    static PdfGeometry identity() {
        return new PdfGeometry(0, null);
    }

    boolean sideways() {
        return rotation == 90 || rotation == 270;
    }

    float viewRatio(float originalRatio) {
        float r = originalRatio * crop.height() / Math.max(0.01f, crop.width());
        return sideways() ? 1f / Math.max(0.01f, r) : r;
    }

    void toView(float x, float y, float[] out) {
        float u = (x - crop.left) / crop.width();
        float v = (y - crop.top) / crop.height();
        rotate(rotation, u, v, out);
    }

    static void rotate(int rotation, float u, float v, float[] out) {
        if (rotation == 90) {
            out[0] = 1f - v;
            out[1] = u;
        } else if (rotation == 180) {
            out[0] = 1f - u;
            out[1] = 1f - v;
        } else if (rotation == 270) {
            out[0] = v;
            out[1] = 1f - u;
        } else {
            out[0] = u;
            out[1] = v;
        }
    }

    void toOriginal(float a, float b, float[] out) {
        rotate((360 - rotation) % 360, a, b, out);
        out[0] = crop.left + out[0] * crop.width();
        out[1] = crop.top + out[1] * crop.height();
    }

    RectF toView(RectF in) {
        float[] p = new float[2];
        float[] q = new float[2];
        toView(in.left, in.top, p);
        toView(in.right, in.bottom, q);
        return new RectF(Math.min(p[0], q[0]), Math.min(p[1], q[1]), Math.max(p[0], q[0]), Math.max(p[1], q[1]));
    }

    Matrix matrix(float pageW, float pageH, float targetW) {
        float cw = crop.width() * pageW;
        float ch = crop.height() * pageH;
        float s = targetW / Math.max(1f, sideways() ? ch : cw);
        Matrix m = new Matrix();
        m.postTranslate(-crop.left * pageW, -crop.top * pageH);
        m.postScale(s, s);
        if (rotation != 0) m.postRotate(rotation);
        if (rotation == 90) m.postTranslate(ch * s, 0f);
        else if (rotation == 180) m.postTranslate(cw * s, ch * s);
        else if (rotation == 270) m.postTranslate(0f, cw * s);
        return m;
    }

    static RectF contentBounds(Bitmap b) {
        int w = b.getWidth();
        int h = b.getHeight();
        int[] px = new int[w * h];
        b.getPixels(px, 0, w, 0, 0, w, h);
        int l = w, t = h, r = -1, bt = -1;
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int c = px[y * w + x];
                int lum = (((c >> 16) & 255) * 3 + ((c >> 8) & 255) * 6 + (c & 255)) / 10;
                if (lum < 232) {
                    if (x < l) l = x;
                    if (x > r) r = x;
                    if (y < t) t = y;
                    if (y > bt) bt = y;
                }
            }
        }
        if (r < l || bt < t) return null;
        return new RectF(l / (float) w, t / (float) h, (r + 1) / (float) w, (bt + 1) / (float) h);
    }
}
