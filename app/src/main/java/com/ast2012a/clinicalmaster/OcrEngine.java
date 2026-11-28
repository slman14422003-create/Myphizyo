package com.ast2012a.clinicalmaster;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.pdf.PdfRenderer;
import android.os.ParcelFileDescriptor;

import com.googlecode.tesseract.android.ResultIterator;
import com.googlecode.tesseract.android.TessBaseAPI;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

final class OcrEngine {

    private static final float DPI_SCALE = 300f / 72f;
    private static final long MAX_PIXELS = 12_000_000L;
    private static String cachedKey;
    private static JSONObject cached;

    private OcrEngine() {
    }

    interface Progress {
        void onPage(int done, int total);
    }

    private static File sidecar(Context c, String hash) {
        return new File(new File(c.getFilesDir(), "pdf_ocr"), hash + ".json");
    }

    private static synchronized JSONObject load(Context c, String hash) {
        if (hash.equals(cachedKey)) return cached;
        JSONObject o = null;
        File f = sidecar(c, hash);
        if (f.isFile()) {
            try {
                o = new JSONObject(PdfDocs.read(f));
            } catch (IOException | JSONException e) {
                o = null;
            }
        }
        cached = o == null ? new JSONObject() : o;
        cachedKey = hash;
        return cached;
    }

    static synchronized boolean has(Context c, String hash, int page) {
        return load(c, hash).has(String.valueOf(page));
    }

    static synchronized List<PdfTextSource.Word> words(Context c, String hash, int page) {
        List<PdfTextSource.Word> out = new ArrayList<>();
        JSONArray a = load(c, hash).optJSONArray(String.valueOf(page));
        if (a == null) return out;
        for (int i = 0; i < a.length(); i++) {
            JSONArray w = a.optJSONArray(i);
            if (w == null || w.length() < 6) continue;
            RectF box = new RectF((float) w.optDouble(1), (float) w.optDouble(2), (float) w.optDouble(3), (float) w.optDouble(4));
            out.add(new PdfTextSource.Word(w.optString(0), box, w.optInt(5)));
        }
        return out;
    }

    private static synchronized void save(Context c, String hash, int page, JSONArray words) throws IOException, JSONException {
        JSONObject o = load(c, hash);
        o.put(String.valueOf(page), words);
        PdfDocs.writeAtomic(sidecar(c, hash), o.toString());
    }

    static void run(Context c, File file, AtomicBoolean cancel, Progress progress) throws Exception {
        String hash = PdfDocs.hash(file);
        String ui = LocaleManager.current();
        String first = "ar".equals(ui) ? "ara" : "fa".equals(ui) ? "fas" : "tr".equals(ui) ? "tur" : "eng";
        StringBuilder langs = new StringBuilder(first);
        for (String l : new String[]{"ara", "fas", "eng", "tur"}) if (!l.equals(first)) langs.append('+').append(l);
        TessBaseAPI tess = new TessBaseAPI();
        PdfTextSource.Source text = null;
        try (ParcelFileDescriptor fd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY);
             PdfRenderer renderer = PdfDocs.newRenderer(fd, PdfDocs.password(file))) {
            if (!tess.init(OcrModels.root(c).getAbsolutePath(), langs.toString(), TessBaseAPI.OEM_LSTM_ONLY)) {
                throw new IOException("tesseract init");
            }
            tess.setPageSegMode(TessBaseAPI.PageSegMode.PSM_AUTO);
            text = PdfTextSource.Source.open(c, file);
            int total = renderer.getPageCount();
            for (int i = 0; i < total && !cancel.get(); i++) {
                progress.onPage(i, total);
                if (has(c, hash, i) || text.hasNativeText(i)) continue;
                recognize(c, hash, renderer, i, tess);
                tess.clear();
            }
            if (!cancel.get()) progress.onPage(total, total);
        } finally {
            if (text != null) text.close();
            tess.recycle();
        }
    }

    private static void recognize(Context c, String hash, PdfRenderer renderer, int index, TessBaseAPI tess) throws Exception {
        Bitmap page;
        try (PdfRenderer.Page p = renderer.openPage(index)) {
            float s = DPI_SCALE;
            double px = (double) p.getWidth() * p.getHeight() * s * s;
            if (px > MAX_PIXELS) s *= (float) Math.sqrt(MAX_PIXELS / px);
            page = Bitmap.createBitmap(Math.max(1, Math.round(p.getWidth() * s)), Math.max(1, Math.round(p.getHeight() * s)), Bitmap.Config.ARGB_8888);
            page.eraseColor(Color.WHITE);
            Matrix m = new Matrix();
            m.setScale(s, s);
            p.render(page, null, m, PdfRenderer.Page.RENDER_MODE_FOR_PRINT);
        }
        enhance(page);
        float angle = skew(page);
        int w = page.getWidth();
        int h = page.getHeight();
        if (Math.abs(angle) >= 0.25f) {
            Bitmap straight = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            Canvas canvas = new Canvas(straight);
            canvas.drawColor(Color.WHITE);
            canvas.rotate(angle, w / 2f, h / 2f);
            canvas.drawBitmap(page, 0, 0, new Paint(Paint.FILTER_BITMAP_FLAG));
            page.recycle();
            page = straight;
        } else {
            angle = 0f;
        }
        tess.setImage(page);
        tess.getUTF8Text();
        Matrix back = new Matrix();
        back.setRotate(-angle, w / 2f, h / 2f);
        JSONArray out = new JSONArray();
        ResultIterator it = tess.getResultIterator();
        if (it != null) {
            int level = TessBaseAPI.PageIteratorLevel.RIL_WORD;
            int line = -1;
            it.begin();
            do {
                if (it.isAtBeginningOf(TessBaseAPI.PageIteratorLevel.RIL_TEXTLINE)) line++;
                String s = it.getUTF8Text(level);
                if (s == null || s.trim().isEmpty() || it.confidence(level) < 20f) continue;
                Rect r = it.getBoundingRect(level);
                float[] center = {r.exactCenterX(), r.exactCenterY()};
                back.mapPoints(center);
                JSONArray word = new JSONArray();
                word.put(s.trim());
                word.put(Math.max(0f, (center[0] - r.width() / 2f) / w));
                word.put(Math.max(0f, (center[1] - r.height() / 2f) / h));
                word.put(Math.min(1f, (center[0] + r.width() / 2f) / w));
                word.put(Math.min(1f, (center[1] + r.height() / 2f) / h));
                word.put(Math.max(0, line));
                out.put(word);
            } while (it.next(level));
            it.delete();
        }
        page.recycle();
        save(c, hash, index, out);
    }

    private static void enhance(Bitmap b) {
        int w = b.getWidth();
        int h = b.getHeight();
        int[] row = new int[w];
        int[] hist = new int[256];
        for (int y = 0; y < h; y++) {
            b.getPixels(row, 0, w, 0, y, w, 1);
            for (int x = 0; x < w; x++) hist[luma(row[x])]++;
        }
        long total = (long) w * h;
        int lo = percentile(hist, total / 100);
        int hi = 255;
        long acc = 0;
        for (; hi > 0; hi--) {
            acc += hist[hi];
            if (acc > total / 20) break;
        }
        if (hi - lo < 40) {
            lo = 0;
            hi = 255;
        }
        for (int y = 0; y < h; y++) {
            b.getPixels(row, 0, w, 0, y, w, 1);
            for (int x = 0; x < w; x++) {
                int v = Math.max(0, Math.min(255, (luma(row[x]) - lo) * 255 / (hi - lo)));
                row[x] = 0xFF000000 | (v << 16) | (v << 8) | v;
            }
            b.setPixels(row, 0, w, 0, y, w, 1);
        }
    }

    private static int percentile(int[] hist, long count) {
        long acc = 0;
        for (int i = 0; i < 256; i++) {
            acc += hist[i];
            if (acc > count) return i;
        }
        return 0;
    }

    private static int luma(int c) {
        return (((c >> 16) & 255) * 3 + ((c >> 8) & 255) * 6 + (c & 255)) / 10;
    }

    private static float skew(Bitmap b) {
        int w = Math.min(700, b.getWidth());
        int h = Math.max(1, b.getHeight() * w / b.getWidth());
        Bitmap small = Bitmap.createScaledBitmap(b, w, h, true);
        int[] px = new int[w * h];
        small.getPixels(px, 0, w, 0, 0, w, h);
        if (small != b) small.recycle();
        float best = 0f;
        double bestScore = -1;
        int pad = w / 8;
        for (float a = -6f; a <= 6f; a += 0.25f) {
            double t = Math.tan(Math.toRadians(a));
            int[] bins = new int[h + 2 * pad];
            for (int y = 0; y < h; y++) {
                for (int x = 0; x < w; x += 2) {
                    if ((px[y * w + x] & 255) > 128) continue;
                    int k = (int) Math.round(y + x * t) + pad;
                    if (k >= 0 && k < bins.length) bins[k]++;
                }
            }
            double score = 0;
            for (int v : bins) score += (double) v * v;
            if (score > bestScore) {
                bestScore = score;
                best = a;
            }
        }
        return best;
    }
}
