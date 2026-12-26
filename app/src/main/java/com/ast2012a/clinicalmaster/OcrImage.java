package com.ast2012a.clinicalmaster;

import android.graphics.Bitmap;
import android.graphics.Matrix;

import java.util.concurrent.CancellationException;
import java.util.concurrent.atomic.AtomicBoolean;

final class OcrImage {
    static final long MAX_PIXELS = 12_000_000L;
    static final float TARGET_XHEIGHT = 24f;
    static final float SKEW_RANGE = 15f;

    static final class Gray {
        final byte[] px;
        final int w;
        final int h;

        Gray(byte[] px, int w, int h) {
            this.px = px;
            this.w = w;
            this.h = h;
        }
    }

    static final class Prepared {
        final byte[] px;
        final int w;
        final int h;
        final Matrix toSource;
        final int srcW;
        final int srcH;
        final float skew;
        final float scale;
        final boolean inverted;

        Prepared(byte[] px, int w, int h, Matrix toSource, int srcW, int srcH, float skew, float scale, boolean inverted) {
            this.px = px;
            this.w = w;
            this.h = h;
            this.toSource = toSource;
            this.srcW = srcW;
            this.srcH = srcH;
            this.skew = skew;
            this.scale = scale;
            this.inverted = inverted;
        }
    }

    private OcrImage() {
    }

    static void check(AtomicBoolean cancel) {
        if (cancel != null && cancel.get()) throw new CancellationException();
    }

    static int luma(int c) {
        return (((c >> 16) & 255) * 3 + ((c >> 8) & 255) * 6 + (c & 255)) / 10;
    }

    static Gray fromBitmap(Bitmap b) {
        int w = b.getWidth();
        int h = b.getHeight();
        byte[] out = new byte[w * h];
        int[] row = new int[w];
        for (int y = 0; y < h; y++) {
            b.getPixels(row, 0, w, 0, y, w, 1);
            int o = y * w;
            for (int x = 0; x < w; x++) out[o + x] = (byte) luma(row[x]);
        }
        return new Gray(out, w, h);
    }

    static Gray rotateQuarter(Gray g, int degrees) {
        int d = ((degrees % 360) + 360) % 360;
        if (d == 0) return g;
        int w = g.w;
        int h = g.h;
        byte[] s = g.px;
        byte[] out = new byte[w * h];
        if (d == 180) {
            int n = w * h;
            for (int i = 0; i < n; i++) out[n - 1 - i] = s[i];
            return new Gray(out, w, h);
        }
        if (d == 90) {
            for (int y = 0; y < h; y++) {
                int o = y * w;
                for (int x = 0; x < w; x++) out[x * h + (h - 1 - y)] = s[o + x];
            }
            return new Gray(out, h, w);
        }
        for (int y = 0; y < h; y++) {
            int o = y * w;
            for (int x = 0; x < w; x++) out[(w - 1 - x) * h + y] = s[o + x];
        }
        return new Gray(out, h, w);
    }

    static Gray downscale(Gray g, int maxSide) {
        int m = Math.max(g.w, g.h);
        if (m <= maxSide) return g;
        int f = (m + maxSide - 1) / maxSide;
        int nw = Math.max(1, g.w / f);
        int nh = Math.max(1, g.h / f);
        byte[] out = new byte[nw * nh];
        int step = Math.max(1, f / 3);
        for (int y = 0; y < nh; y++) {
            int y0 = y * f;
            for (int x = 0; x < nw; x++) {
                int x0 = x * f;
                int sum = 0;
                int n = 0;
                for (int yy = y0; yy < y0 + f && yy < g.h; yy += step) {
                    int o = yy * g.w;
                    for (int xx = x0; xx < x0 + f && xx < g.w; xx += step) {
                        sum += g.px[o + xx] & 255;
                        n++;
                    }
                }
                out[y * nw + x] = (byte) (n == 0 ? 255 : sum / n);
            }
        }
        return new Gray(out, nw, nh);
    }

    private static int otsu(int[] hist, long total) {
        double sum = 0;
        for (int i = 0; i < 256; i++) sum += (double) i * hist[i];
        double sumB = 0;
        long wB = 0;
        double best = -1;
        int thr = 128;
        for (int t = 0; t < 256; t++) {
            wB += hist[t];
            if (wB == 0) continue;
            long wF = total - wB;
            if (wF == 0) break;
            sumB += (double) t * hist[t];
            double mB = sumB / wB;
            double mF = (sum - sumB) / wF;
            double v = (double) wB * wF * (mB - mF) * (mB - mF);
            if (v > best) {
                best = v;
                thr = t;
            }
        }
        return thr;
    }

    private static int[] histogram(byte[] px, int n, int step) {
        int[] hist = new int[256];
        for (int i = 0; i < n; i += step) hist[px[i] & 255]++;
        return hist;
    }

    static float verticalRatio(Gray g) {
        Gray s = downscale(g, 480);
        int w = s.w;
        int h = s.h;
        int[] hist = histogram(s.px, w * h, 1);
        int thr = otsu(hist, (long) w * h);
        long[] rows = new long[h];
        long[] cols = new long[w];
        for (int y = 0; y < h; y++) {
            int o = y * w;
            for (int x = 0; x < w; x++) {
                if ((s.px[o + x] & 255) <= thr) {
                    rows[y]++;
                    cols[x]++;
                }
            }
        }
        double vr = variance(rows);
        double vc = variance(cols);
        if (vc <= 0 || vr <= 0) return 1f;
        return (float) (vr / vc);
    }

    private static double variance(long[] a) {
        double mean = 0;
        for (long v : a) mean += v;
        mean /= Math.max(1, a.length);
        double s = 0;
        for (long v : a) s += (v - mean) * (v - mean);
        return s / Math.max(1, a.length);
    }

    private static double meanSample(Gray g, int x0, int y0, int x1, int y1) {
        long sum = 0;
        long n = 0;
        for (int y = y0; y < y1; y += 5) {
            int o = y * g.w;
            for (int x = x0; x < x1; x += 5) {
                sum += g.px[o + x] & 255;
                n++;
            }
        }
        return n == 0 ? 255 : (double) sum / n;
    }

    static int[] darkBorderCrop(Gray g) {
        int w = g.w;
        int h = g.h;
        int[] b = {0, 0, w, h};
        if (w < 64 || h < 64) return b;
        if (meanSample(g, 0, 0, w, h) < 90) return b;
        int maxX = w * 15 / 100;
        int maxY = h * 15 / 100;
        int top = 0;
        while (top < maxY && meanSample(g, 0, top, w, top + 1) < 70) top++;
        int bottom = 0;
        while (bottom < maxY && meanSample(g, 0, h - 1 - bottom, w, h - bottom) < 70) bottom++;
        int left = 0;
        while (left < maxX && meanSample(g, left, 0, left + 1, h) < 70) left++;
        int right = 0;
        while (right < maxX && meanSample(g, w - 1 - right, 0, w - right, h) < 70) right++;
        if (top < 3) top = 0;
        if (bottom < 3) bottom = 0;
        if (left < 3) left = 0;
        if (right < 3) right = 0;
        if (top > 0) top = Math.min(maxY, top + 2);
        if (bottom > 0) bottom = Math.min(maxY, bottom + 2);
        if (left > 0) left = Math.min(maxX, left + 2);
        if (right > 0) right = Math.min(maxX, right + 2);
        b[0] = left;
        b[1] = top;
        b[2] = w - right;
        b[3] = h - bottom;
        return b;
    }

    static boolean needsInvert(Gray g, int[] crop) {
        double m = meanSample(g, crop[0], crop[1], crop[2], crop[3]);
        return m < 105;
    }

    static Gray flatten(Gray g, int[] crop, boolean invert, boolean flat, AtomicBoolean cancel) {
        int cw = crop[2] - crop[0];
        int ch = crop[3] - crop[1];
        byte[] out = new byte[cw * ch];
        byte[] s = g.px;
        if (!flat) {
            for (int y = 0; y < ch; y++) {
                int so = (y + crop[1]) * g.w + crop[0];
                int o = y * cw;
                for (int x = 0; x < cw; x++) {
                    int v = s[so + x] & 255;
                    out[o + x] = (byte) (invert ? 255 - v : v);
                }
            }
            return new Gray(out, cw, ch);
        }
        int bs = Math.max(24, Math.min(96, Math.min(cw, ch) / 20));
        int nbx = (cw + bs - 1) / bs;
        int nby = (ch + bs - 1) / bs;
        float[] bg = new float[nbx * nby];
        int[] hist = new int[256];
        for (int by = 0; by < nby; by++) {
            check(cancel);
            for (int bx = 0; bx < nbx; bx++) {
                java.util.Arrays.fill(hist, 0);
                int x0 = bx * bs;
                int y0 = by * bs;
                int x1 = Math.min(cw, x0 + bs);
                int y1 = Math.min(ch, y0 + bs);
                int count = 0;
                for (int y = y0; y < y1; y += 2) {
                    int so = (y + crop[1]) * g.w + crop[0];
                    for (int x = x0; x < x1; x += 2) {
                        int v = s[so + x] & 255;
                        hist[invert ? 255 - v : v]++;
                        count++;
                    }
                }
                int target = count * 88 / 100;
                int acc = 0;
                int p = 255;
                for (int i = 0; i < 256; i++) {
                    acc += hist[i];
                    if (acc >= target) {
                        p = i;
                        break;
                    }
                }
                bg[by * nbx + bx] = p;
            }
        }
        float[] dil = new float[bg.length];
        for (int by = 0; by < nby; by++) {
            for (int bx = 0; bx < nbx; bx++) {
                float m = 0;
                for (int dy = -1; dy <= 1; dy++) {
                    for (int dx = -1; dx <= 1; dx++) {
                        int yy = by + dy;
                        int xx = bx + dx;
                        if (yy < 0 || xx < 0 || yy >= nby || xx >= nbx) continue;
                        m = Math.max(m, bg[yy * nbx + xx]);
                    }
                }
                dil[by * nbx + bx] = m;
            }
        }
        float[] sm = new float[bg.length];
        for (int by = 0; by < nby; by++) {
            for (int bx = 0; bx < nbx; bx++) {
                float sum = 0;
                int n = 0;
                for (int dy = -1; dy <= 1; dy++) {
                    for (int dx = -1; dx <= 1; dx++) {
                        int yy = by + dy;
                        int xx = bx + dx;
                        if (yy < 0 || xx < 0 || yy >= nby || xx >= nbx) continue;
                        sum += dil[yy * nbx + xx];
                        n++;
                    }
                }
                sm[by * nbx + bx] = Math.max(60f, sum / n);
            }
        }
        int[] ix0 = new int[cw];
        int[] ix1 = new int[cw];
        float[] tx = new float[cw];
        for (int x = 0; x < cw; x++) {
            float fx = (x + 0.5f) / bs - 0.5f;
            int i0 = (int) Math.floor(fx);
            float t = fx - i0;
            if (i0 < 0) {
                i0 = 0;
                t = 0f;
            }
            int i1 = Math.min(nbx - 1, i0 + 1);
            if (i0 > nbx - 1) i0 = nbx - 1;
            ix0[x] = i0;
            ix1[x] = i1;
            tx[x] = t;
        }
        float[] rowBg = new float[nbx];
        int[] outHist = new int[256];
        for (int y = 0; y < ch; y++) {
            if ((y & 63) == 0) check(cancel);
            float fy = (y + 0.5f) / bs - 0.5f;
            int j0 = (int) Math.floor(fy);
            float ty = fy - j0;
            if (j0 < 0) {
                j0 = 0;
                ty = 0f;
            }
            int j1 = Math.min(nby - 1, j0 + 1);
            if (j0 > nby - 1) j0 = nby - 1;
            for (int bx = 0; bx < nbx; bx++) {
                rowBg[bx] = sm[j0 * nbx + bx] * (1f - ty) + sm[j1 * nbx + bx] * ty;
            }
            int so = (y + crop[1]) * g.w + crop[0];
            int o = y * cw;
            for (int x = 0; x < cw; x++) {
                int v = s[so + x] & 255;
                if (invert) v = 255 - v;
                float b = rowBg[ix0[x]] * (1f - tx[x]) + rowBg[ix1[x]] * tx[x];
                int r = (int) (v * 255f / b);
                if (r > 255) r = 255;
                out[o + x] = (byte) r;
                outHist[r]++;
            }
        }
        long total = (long) cw * ch;
        long acc = 0;
        int lo = 0;
        long cut = total / 100;
        for (int i = 0; i < 256; i++) {
            acc += outHist[i];
            if (acc > cut) {
                lo = i;
                break;
            }
        }
        if (lo >= 40 && lo < 200) {
            int[] lut = new int[256];
            for (int i = 0; i < 256; i++) lut[i] = Math.max(0, Math.min(255, (i - lo) * 255 / (255 - lo)));
            for (int i = 0; i < out.length; i++) out[i] = (byte) lut[out[i] & 255];
        }
        return new Gray(out, cw, ch);
    }

    static float detectSkew(Gray g, float range, AtomicBoolean cancel) {
        Gray s = downscale(g, 640);
        int w = s.w;
        int h = s.h;
        int[] hist = histogram(s.px, w * h, 1);
        int thr = otsu(hist, (long) w * h);
        int dark = 0;
        for (int i = 0; i <= thr; i++) dark += hist[i];
        if (dark < 200) return 0f;
        int stride = Math.max(1, dark / 60000);
        int cap = dark / stride + 16;
        int[] xs = new int[cap];
        int[] ys = new int[cap];
        int n = 0;
        int seen = 0;
        for (int y = 0; y < h; y++) {
            int o = y * w;
            for (int x = 0; x < w; x++) {
                if ((s.px[o + x] & 255) <= thr) {
                    if (seen++ % stride == 0 && n < cap) {
                        xs[n] = x;
                        ys[n] = y;
                        n++;
                    }
                }
            }
        }
        int pad = (int) (w * Math.tan(Math.toRadians(range))) + 4;
        int[] bins = new int[h + 2 * pad + 4];
        float best = 0f;
        double bestScore = -1;
        double zeroScore = -1;
        for (float a = -range; a <= range + 0.001f; a += 0.5f) {
            check(cancel);
            double sc = skewScore(xs, ys, n, a, pad, bins);
            if (Math.abs(a) < 0.01f) zeroScore = sc;
            if (sc > bestScore) {
                bestScore = sc;
                best = a;
            }
        }
        float fineBest = best;
        for (float a = best - 0.5f; a <= best + 0.5f + 0.001f; a += 0.1f) {
            check(cancel);
            double sc = skewScore(xs, ys, n, a, pad, bins);
            if (sc > bestScore) {
                bestScore = sc;
                fineBest = a;
            }
        }
        if (zeroScore > 0 && bestScore < zeroScore * 1.03) return 0f;
        if (Math.abs(fineBest) < 0.15f) return 0f;
        return fineBest;
    }

    private static double skewScore(int[] xs, int[] ys, int n, float angle, int pad, int[] bins) {
        java.util.Arrays.fill(bins, 0);
        double t = Math.tan(Math.toRadians(angle));
        for (int i = 0; i < n; i++) {
            int k = (int) Math.round(ys[i] + xs[i] * t) + pad;
            if (k >= 0 && k < bins.length) bins[k]++;
        }
        double sc = 0;
        for (int v : bins) sc += (double) v * v;
        return sc;
    }

    static float linePitch(Gray g) {
        Gray s = downscale(g, 1000);
        float f = (float) g.w / s.w;
        int w = s.w;
        int h = s.h;
        int[] hist = histogram(s.px, w * h, 1);
        int thr = otsu(hist, (long) w * h);
        double[] r = new double[h];
        double mean = 0;
        for (int y = 0; y < h; y++) {
            int o = y * w;
            int c = 0;
            for (int x = 0; x < w; x++) if ((s.px[o + x] & 255) <= thr) c++;
            r[y] = c;
            mean += c;
        }
        mean /= h;
        double den = 0;
        for (int y = 0; y < h; y++) {
            r[y] -= mean;
            den += r[y] * r[y];
        }
        if (den <= 0) return 0f;
        int minLag = 5;
        int maxLag = Math.max(minLag + 2, h / 3);
        double[] ac = new double[maxLag + 1];
        double top = 0;
        int lag = 0;
        for (int l = minLag; l <= maxLag; l++) {
            double sum = 0;
            for (int y = 0; y + l < h; y++) sum += r[y] * r[y + l];
            ac[l] = sum / den;
            if (ac[l] > top) {
                top = ac[l];
                lag = l;
            }
        }
        if (lag == 0 || top < 0.12) return 0f;
        int half = lag / 2;
        if (half >= minLag) {
            int bl = 0;
            double bv = 0;
            for (int l = Math.max(minLag, half - 2); l <= half + 2 && l <= maxLag; l++) {
                if (ac[l] > bv) {
                    bv = ac[l];
                    bl = l;
                }
            }
            if (bl > 0 && bv >= top * 0.75) lag = bl;
        }
        float frac = 0f;
        if (lag > minLag && lag < maxLag) {
            double a = ac[lag - 1];
            double b = ac[lag];
            double c = ac[lag + 1];
            double d = a - 2 * b + c;
            if (d < 0) frac = (float) (0.5 * (a - c) / d);
            if (frac > 1f) frac = 1f;
            if (frac < -1f) frac = -1f;
        }
        return (lag + frac) * f;
    }

    static byte[] affine(byte[] src, int sw, int sh, int dw, int dh, float scale, float angleDeg, int fill, AtomicBoolean cancel) {
        byte[] out = new byte[dw * dh];
        double rad = Math.toRadians(angleDeg);
        float c = (float) Math.cos(rad);
        float sn = (float) Math.sin(rad);
        float inv = 1f / scale;
        float dcx = (dw - 1) / 2f;
        float dcy = (dh - 1) / 2f;
        float scx = (sw - 1) / 2f;
        float scy = (sh - 1) / 2f;
        byte fb = (byte) fill;
        int maxX = sw - 1;
        int maxY = sh - 1;
        for (int y = 0; y < dh; y++) {
            if ((y & 63) == 0) check(cancel);
            float uy = (y - dcy) * inv;
            int o = y * dw;
            float baseX = -sn * uy + scx;
            float baseY = c * uy + scy;
            for (int x = 0; x < dw; x++) {
                float ux = (x - dcx) * inv;
                float sx = c * ux + baseX;
                float sy = sn * ux + baseY;
                if (sx < 0f || sy < 0f || sx >= maxX || sy >= maxY) {
                    out[o + x] = fb;
                    continue;
                }
                int x0 = (int) sx;
                int y0 = (int) sy;
                float fx = sx - x0;
                float fy = sy - y0;
                int i = y0 * sw + x0;
                int p00 = src[i] & 255;
                int p10 = src[i + 1] & 255;
                int p01 = src[i + sw] & 255;
                int p11 = src[i + sw + 1] & 255;
                float top = p00 + (p10 - p00) * fx;
                float bot = p01 + (p11 - p01) * fx;
                out[o + x] = (byte) (int) (top + (bot - top) * fy + 0.5f);
            }
        }
        return out;
    }

    static byte[] blur(byte[] src, int w, int h) {
        byte[] tmp = new byte[w * h];
        for (int y = 0; y < h; y++) {
            int o = y * w;
            for (int x = 0; x < w; x++) {
                int l = src[o + Math.max(0, x - 1)] & 255;
                int m = src[o + x] & 255;
                int r = src[o + Math.min(w - 1, x + 1)] & 255;
                tmp[o + x] = (byte) ((l + 2 * m + r) >> 2);
            }
        }
        byte[] out = new byte[w * h];
        for (int y = 0; y < h; y++) {
            int up = Math.max(0, y - 1) * w;
            int mid = y * w;
            int dn = Math.min(h - 1, y + 1) * w;
            for (int x = 0; x < w; x++) {
                out[mid + x] = (byte) (((tmp[up + x] & 255) + 2 * (tmp[mid + x] & 255) + (tmp[dn + x] & 255)) >> 2);
            }
        }
        return out;
    }

    static byte[] sauvola(byte[] g, int w, int h, int r, float k, AtomicBoolean cancel) {
        byte[] out = new byte[w * h];
        int stripH = 96;
        int cols = w + 1;
        int maxRows = stripH + 2 * r + 2;
        long[] sum = new long[maxRows * cols];
        long[] sq = new long[maxRows * cols];
        for (int ys = 0; ys < h; ys += stripH) {
            check(cancel);
            int ye = Math.min(h, ys + stripH);
            int ry0 = Math.max(0, ys - r);
            int ry1 = Math.min(h, ye + r);
            int rows = ry1 - ry0;
            for (int x = 0; x <= w; x++) {
                sum[x] = 0;
                sq[x] = 0;
            }
            for (int yy = 0; yy < rows; yy++) {
                long rs = 0;
                long rq = 0;
                int go = (ry0 + yy) * w;
                int io = (yy + 1) * cols;
                int po = yy * cols;
                sum[io] = 0;
                sq[io] = 0;
                for (int x = 0; x < w; x++) {
                    int v = g[go + x] & 255;
                    rs += v;
                    rq += (long) v * v;
                    sum[io + x + 1] = sum[po + x + 1] + rs;
                    sq[io + x + 1] = sq[po + x + 1] + rq;
                }
            }
            for (int y = ys; y < ye; y++) {
                int ya = Math.max(ry0, y - r) - ry0;
                int yb = Math.min(ry1 - 1, y + r) - ry0 + 1;
                int rowsN = yb - ya;
                int go = y * w;
                int ia = ya * cols;
                int ib = yb * cols;
                for (int x = 0; x < w; x++) {
                    int xa = Math.max(0, x - r);
                    int xb = Math.min(w - 1, x + r) + 1;
                    int area = rowsN * (xb - xa);
                    long s1 = sum[ib + xb] - sum[ib + xa] - sum[ia + xb] + sum[ia + xa];
                    long s2 = sq[ib + xb] - sq[ib + xa] - sq[ia + xb] + sq[ia + xa];
                    double mean = (double) s1 / area;
                    double var = (double) s2 / area - mean * mean;
                    double sd = var > 0 ? Math.sqrt(var) : 0;
                    double thr = mean * (1.0 + k * (sd / 128.0 - 1.0));
                    out[go + x] = (byte) ((g[go + x] & 255) > thr ? 255 : 0);
                }
            }
        }
        return out;
    }

    static byte[] despeckle(byte[] b, int w, int h) {
        byte[] out = b.clone();
        for (int y = 1; y < h - 1; y++) {
            int o = y * w;
            for (int x = 1; x < w - 1; x++) {
                if (b[o + x] != 0) continue;
                int n = 0;
                if (b[o + x - 1] == 0) n++;
                if (b[o + x + 1] == 0) n++;
                int u = o - w + x;
                int d = o + w + x;
                if (b[u - 1] == 0) n++;
                if (b[u] == 0) n++;
                if (b[u + 1] == 0) n++;
                if (b[d - 1] == 0) n++;
                if (b[d] == 0) n++;
                if (b[d + 1] == 0) n++;
                if (n <= 1) out[o + x] = (byte) 255;
            }
        }
        return out;
    }

    static float chooseScale(float pitch, float targetXHeight, int w, int h) {
        float scale = 1f;
        if (pitch > 0f) {
            float xh = pitch * 0.4f;
            scale = targetXHeight / xh;
        }
        scale = Math.max(0.6f, Math.min(3f, scale));
        double px = (double) w * h * scale * scale;
        if (px > MAX_PIXELS) scale = (float) Math.sqrt(MAX_PIXELS / ((double) w * h));
        if (Math.abs(scale - 1f) < 0.07f) scale = 1f;
        return scale;
    }

    static Prepared prepare(Gray src, int level, float targetXHeight, AtomicBoolean cancel) {
        Matrix id = new Matrix();
        if (level <= OcrSettings.ENHANCE_OFF) {
            return new Prepared(src.px, src.w, src.h, id, src.w, src.h, 0f, 1f, false);
        }
        int[] crop = darkBorderCrop(src);
        boolean invert = needsInvert(src, crop);
        Gray flat = flatten(src, crop, invert, true, cancel);
        check(cancel);
        float skew = detectSkew(flat, SKEW_RANGE, cancel);
        float pitch = linePitch(flat);
        float scale = chooseScale(pitch, targetXHeight, flat.w, flat.h);
        int dw = Math.max(1, Math.round(flat.w * scale));
        int dh = Math.max(1, Math.round(flat.h * scale));
        byte[] px;
        Matrix m = new Matrix();
        if (skew == 0f && scale == 1f) {
            px = flat.px;
            dw = flat.w;
            dh = flat.h;
        } else {
            px = affine(flat.px, flat.w, flat.h, dw, dh, scale, -skew, 255, cancel);
            m.postTranslate(-(dw - 1) / 2f, -(dh - 1) / 2f);
            m.postScale(1f / scale, 1f / scale);
            m.postRotate(-skew);
            m.postTranslate((flat.w - 1) / 2f, (flat.h - 1) / 2f);
        }
        m.postTranslate(crop[0], crop[1]);
        if (level >= OcrSettings.ENHANCE_STANDARD) {
            check(cancel);
            if (level >= OcrSettings.ENHANCE_STRONG) px = blur(px, dw, dh);
            float xh = pitch > 0f ? pitch * 0.4f * scale : targetXHeight;
            int r = Math.max(12, Math.min(40, Math.round(xh * 1.1f)));
            float k = level >= OcrSettings.ENHANCE_STRONG ? 0.25f : 0.18f;
            px = sauvola(px, dw, dh, r, k, cancel);
            px = despeckle(px, dw, dh);
        }
        return new Prepared(px, dw, dh, m, src.w, src.h, skew, scale, invert);
    }

    static byte[] nv21(byte[] g, int w, int h, int[] dimsOut) {
        int ew = w & ~1;
        int eh = h & ~1;
        dimsOut[0] = ew;
        dimsOut[1] = eh;
        byte[] out = new byte[ew * eh * 3 / 2];
        if (ew == w) {
            System.arraycopy(g, 0, out, 0, ew * eh);
        } else {
            for (int y = 0; y < eh; y++) System.arraycopy(g, y * w, out, y * ew, ew);
        }
        java.util.Arrays.fill(out, ew * eh, out.length, (byte) 128);
        return out;
    }
}
