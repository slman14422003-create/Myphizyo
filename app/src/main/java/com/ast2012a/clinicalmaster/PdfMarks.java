package com.ast2012a.clinicalmaster;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

final class PdfMarks {
    static final int HIGHLIGHT = 0;
    static final int UNDERLINE = 1;
    static final int PEN = 2;
    static final int NOTE = 3;

    static final int[] COLORS = {0xFFFFD600, 0xFF43A047, 0xFF1E88E5, 0xFFE53935, 0xFF212121};

    static final class Mark {
        final int page;
        final int type;
        final int color;
        final List<Float> pts = new ArrayList<>();
        String note = "";

        Mark(int page, int type, int color) {
            this.page = page;
            this.type = type;
            this.color = color;
        }

        void add(float... values) {
            for (float v : values) pts.add(v);
        }
    }

    final List<Mark> all = new ArrayList<>();
    private final File file;

    private PdfMarks(File file) {
        this.file = file;
    }

    static PdfMarks load(Context c, String hash) {
        PdfMarks m = new PdfMarks(new File(new File(c.getFilesDir(), "pdf_marks"), hash + ".json"));
        if (!m.file.isFile()) return m;
        try {
            byte[] raw = PdfDocs.readBytes(m.file);
            String json = SecureStore.isSealed(raw) ? new String(SecureStore.open(raw), java.nio.charset.StandardCharsets.UTF_8) : new String(raw, java.nio.charset.StandardCharsets.UTF_8);
            JSONArray a = new JSONArray(json);
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                Mark k = new Mark(o.getInt("p"), o.getInt("t"), o.getInt("c"));
                JSONArray p = o.getJSONArray("v");
                for (int j = 0; j < p.length(); j++) k.pts.add((float) p.getDouble(j));
                k.note = o.optString("n");
                int need = k.type == NOTE ? 2 : k.type == PEN ? 2 : 4;
                if (k.type < HIGHLIGHT || k.type > NOTE || k.pts.size() < need) continue;
                m.all.add(k);
            }
        } catch (IOException | JSONException e) {
            if (!m.file.renameTo(new File(m.file.getPath() + ".bad"))) m.all.clear();
        }
        return m;
    }

    void save() {
        try {
            JSONArray a = new JSONArray();
            for (Mark k : all) {
                JSONObject o = new JSONObject();
                o.put("p", k.page);
                o.put("t", k.type);
                o.put("c", k.color);
                JSONArray p = new JSONArray();
                for (float v : k.pts) p.put(v);
                o.put("v", p);
                o.put("n", k.note);
                a.put(o);
            }
            PdfDocs.writeAtomic(file, SecureStore.seal(a.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8)));
        } catch (IOException | JSONException e) {
            android.util.Log.e("PdfMarks", "save");
        }
    }

    Mark hit(int page, float x, float y) {
        for (int i = all.size() - 1; i >= 0; i--) {
            Mark k = all.get(i);
            if (k.page != page) continue;
            if (k.type == NOTE) {
                if (Math.abs(k.pts.get(0) - x) < 0.04f && Math.abs(k.pts.get(1) - y) < 0.03f) return k;
            } else if (k.type == PEN) {
                for (int j = 0; j + 1 < k.pts.size(); j += 2) {
                    if (Math.hypot(k.pts.get(j) - x, k.pts.get(j + 1) - y) < 0.02) return k;
                }
            } else {
                for (int j = 0; j + 3 < k.pts.size(); j += 4) {
                    if (x >= k.pts.get(j) && x <= k.pts.get(j + 2) && y >= k.pts.get(j + 1) && y <= k.pts.get(j + 3) + 0.005f) return k;
                }
            }
        }
        return null;
    }

    static void draw(Canvas c, Mark k, RectF page, PdfGeometry g, boolean noteText) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(k.color);
        float[] a = new float[2];
        float unit = page.width() / (g.sideways() ? g.crop.height() : g.crop.width());
        if (k.type == HIGHLIGHT) {
            p.setAlpha(0x66);
            for (int i = 0; i + 3 < k.pts.size(); i += 4) {
                RectF r = g.toView(new RectF(k.pts.get(i), k.pts.get(i + 1), k.pts.get(i + 2), k.pts.get(i + 3)));
                c.drawRect(page.left + r.left * page.width(), page.top + r.top * page.height(),
                        page.left + r.right * page.width(), page.top + r.bottom * page.height(), p);
            }
        } else if (k.type == UNDERLINE) {
            p.setStrokeWidth(Math.max(1.5f, unit * 0.003f));
            float[] b = new float[2];
            for (int i = 0; i + 3 < k.pts.size(); i += 4) {
                g.toView(k.pts.get(i), k.pts.get(i + 3), a);
                g.toView(k.pts.get(i + 2), k.pts.get(i + 3), b);
                c.drawLine(page.left + a[0] * page.width(), page.top + a[1] * page.height(),
                        page.left + b[0] * page.width(), page.top + b[1] * page.height(), p);
            }
        } else if (k.type == PEN) {
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeCap(Paint.Cap.ROUND);
            p.setStrokeJoin(Paint.Join.ROUND);
            p.setStrokeWidth(Math.max(1.5f, unit * 0.005f));
            Path path = new Path();
            for (int i = 0; i + 1 < k.pts.size(); i += 2) {
                g.toView(k.pts.get(i), k.pts.get(i + 1), a);
                float x = page.left + a[0] * page.width();
                float y = page.top + a[1] * page.height();
                if (i == 0) path.moveTo(x, y);
                path.lineTo(x, y);
            }
            c.drawPath(path, p);
        } else if (k.pts.size() >= 2) {
            g.toView(k.pts.get(0), k.pts.get(1), a);
            float x = page.left + a[0] * page.width();
            float y = page.top + a[1] * page.height();
            float s = unit * 0.02f;
            c.drawRoundRect(x - s, y - s, x + s, y + s, s / 3, s / 3, p);
            Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
            line.setColor(Color.WHITE);
            line.setStrokeWidth(s / 6);
            for (int i = -1; i <= 1; i++) c.drawLine(x - s / 2, y + i * s / 2.5f, x + s / 2, y + i * s / 2.5f, line);
            if (!noteText || k.note.isEmpty()) return;
            TextPaint t = new TextPaint(Paint.ANTI_ALIAS_FLAG);
            t.setColor(Color.BLACK);
            t.setTextSize(unit * 0.018f);
            int width = Math.max(1, Math.round(Math.min(page.width() * 0.4f, unit * 0.4f)));
            StaticLayout layout = StaticLayout.Builder.obtain(k.note, 0, k.note.length(), t, width)
                    .setAlignment(Layout.Alignment.ALIGN_NORMAL).build();
            float left = Math.max(page.left, Math.min(page.right - width - s, x + s * 1.5f));
            float top = Math.max(page.top, Math.min(page.bottom - layout.getHeight(), y - s));
            Paint bg = new Paint();
            bg.setColor(0xF2FFF8C4);
            c.drawRect(left, top, left + width + s / 2, top + layout.getHeight() + s / 2, bg);
            c.save();
            c.translate(left + s / 4, top + s / 4);
            layout.draw(c);
            c.restore();
        }
    }
}
