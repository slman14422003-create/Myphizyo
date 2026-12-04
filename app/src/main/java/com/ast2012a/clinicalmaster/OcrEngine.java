package com.ast2012a.clinicalmaster;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.pdf.PdfRenderer;
import android.os.ParcelFileDescriptor;

import com.googlecode.tesseract.android.ResultIterator;
import com.googlecode.tesseract.android.TessBaseAPI;
import com.tom_roush.pdfbox.cos.COSName;
import com.tom_roush.pdfbox.pdmodel.PDDocument;
import com.tom_roush.pdfbox.pdmodel.PDPage;
import com.tom_roush.pdfbox.pdmodel.PDResources;
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle;
import com.tom_roush.pdfbox.pdmodel.graphics.PDXObject;
import com.tom_roush.pdfbox.pdmodel.graphics.image.PDImageXObject;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.Closeable;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CancellationException;
import java.util.concurrent.atomic.AtomicBoolean;

final class OcrEngine {
    private static final float DPI_SCALE = 300f / 72f;
    private static final String META = "_meta";
    private static String cachedKey;
    private static JSONObject cached;
    private static boolean dirty;
    private static long lastFlush;

    private OcrEngine() {
    }

    static final class Raw {
        final String text;
        final float x0;
        final float y0;
        final float x1;
        final float y1;
        final int line;
        final int conf;

        Raw(String text, float x0, float y0, float x1, float y1, int line, int conf) {
            this.text = text;
            this.x0 = x0;
            this.y0 = y0;
            this.x1 = x1;
            this.y1 = y1;
            this.line = line;
            this.conf = conf;
        }
    }

    static final class Options {
        String lang = OcrSettings.LANG_AUTO;
        int layout = OcrSettings.LAYOUT_AUTO;
        int rotation = OcrSettings.ROTATION_AUTO;
        int enhance = OcrSettings.ENHANCE_STANDARD;
        int engine = OcrSettings.ENGINE_AUTO;

        static Options forDoc(Context c, String hash) {
            Options o = new Options();
            o.lang = OcrSettings.docLang(c, hash);
            o.layout = OcrSettings.docLayout(c, hash);
            o.enhance = OcrSettings.enhance(c);
            o.engine = OcrSettings.engine(c);
            return o;
        }
    }

    static final class Result {
        JSONArray words = new JSONArray();
        String engine = "";
        String lang = "";
        int rotation;
        int conf;
        int count;
        float skew;
        boolean embedded;
        boolean needsModels;
        String text = "";
    }

    private static File dir(Context c) {
        return new File(c.getFilesDir(), "pdf_ocr");
    }

    private static File sidecar(Context c, String hash) {
        return new File(dir(c), hash + ".json");
    }

    private static synchronized JSONObject load(Context c, String hash) {
        if (hash.equals(cachedKey)) return cached;
        flushLocked(c);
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
        dirty = false;
        return cached;
    }

    private static void flushLocked(Context c) {
        if (!dirty || cachedKey == null || cached == null) return;
        try {
            PdfDocs.writeAtomic(sidecar(c, cachedKey), cached.toString());
            dirty = false;
            lastFlush = System.currentTimeMillis();
        } catch (IOException ignored) {
        }
    }

    static synchronized void flush(Context c) {
        flushLocked(c);
    }

    static synchronized boolean has(Context c, String hash, int page) {
        return load(c, hash).has(String.valueOf(page));
    }

    static synchronized JSONObject meta(Context c, String hash, int page) {
        JSONObject m = load(c, hash).optJSONObject(META);
        if (m == null) return null;
        return m.optJSONObject(String.valueOf(page));
    }

    static synchronized List<PdfTextSource.Word> words(Context c, String hash, int page) {
        List<PdfTextSource.Word> out = new ArrayList<>();
        JSONArray a = load(c, hash).optJSONArray(String.valueOf(page));
        if (a == null) return out;
        for (int i = 0; i < a.length(); i++) {
            JSONArray w = a.optJSONArray(i);
            if (w == null || w.length() < 6) continue;
            RectF box = new RectF((float) w.optDouble(1), (float) w.optDouble(2), (float) w.optDouble(3), (float) w.optDouble(4));
            out.add(new PdfTextSource.Word(w.optString(0), box, w.optInt(5), w.length() > 6 ? w.optInt(6, -1) : -1));
        }
        return out;
    }

    static synchronized void put(Context c, String hash, int page, Result r) {
        JSONObject o = load(c, hash);
        try {
            o.put(String.valueOf(page), r.words);
            JSONObject metaAll = o.optJSONObject(META);
            if (metaAll == null) {
                metaAll = new JSONObject();
                o.put(META, metaAll);
            }
            JSONObject m = new JSONObject();
            m.put("e", r.engine);
            m.put("l", r.lang);
            m.put("r", r.rotation);
            m.put("c", r.conf);
            m.put("n", r.count);
            m.put("s", Math.round(r.skew * 10f) / 10f);
            m.put("x", r.embedded ? 1 : 0);
            m.put("t", System.currentTimeMillis());
            metaAll.put(String.valueOf(page), m);
        } catch (JSONException ignored) {
        }
        dirty = true;
        if (System.currentTimeMillis() - lastFlush > 4000L) flushLocked(c);
    }

    static synchronized void clearPage(Context c, String hash, int page) {
        JSONObject o = load(c, hash);
        o.remove(String.valueOf(page));
        JSONObject m = o.optJSONObject(META);
        if (m != null) m.remove(String.valueOf(page));
        dirty = true;
        flushLocked(c);
    }

    static synchronized void clearDoc(Context c, String hash) {
        if (hash.equals(cachedKey)) {
            cached = new JSONObject();
            dirty = false;
        }
        File f = sidecar(c, hash);
        if (f.isFile()) f.delete();
    }

    static synchronized void clearAll(Context c) {
        cachedKey = null;
        cached = null;
        dirty = false;
        File[] fs = dir(c).listFiles();
        if (fs != null) for (File f : fs) f.delete();
    }

    static long cacheBytes(Context c) {
        long n = 0;
        File[] fs = dir(c).listFiles();
        if (fs != null) for (File f : fs) n += f.length();
        return n;
    }

    static int pageCountOcr(Context c, String hash) {
        JSONObject m = load(c, hash).optJSONObject(META);
        return m == null ? 0 : m.length();
    }

    private static File userWords(Context c) {
        File d = new File(c.getFilesDir(), "ocr_words");
        File f = new File(d, "medical.words");
        if (f.isFile() && f.length() > 0) return f;
        d.mkdirs();
        try (InputStream in = c.getAssets().open("ocr_medical_words.txt"); FileOutputStream out = new FileOutputStream(f)) {
            PdfDocs.copy(in, out);
            return f;
        } catch (Exception e) {
            return null;
        }
    }

    private static OcrImage.Gray embedded(PDDocument doc, int index) {
        try {
            PDPage page = doc.getPage(index);
            PDResources res = page.getResources();
            if (res == null) return null;
            PDImageXObject img = null;
            int count = 0;
            for (COSName n : res.getXObjectNames()) {
                PDXObject x = res.getXObject(n);
                if (x instanceof PDImageXObject) {
                    img = (PDImageXObject) x;
                    count++;
                } else {
                    return null;
                }
            }
            if (count != 1 || img.isStencil()) return null;
            PDRectangle mb = page.getMediaBox();
            PDRectangle cb = page.getCropBox();
            if (Math.abs(mb.getWidth() - cb.getWidth()) > 1f || Math.abs(mb.getHeight() - cb.getHeight()) > 1f) return null;
            float iw = img.getWidth();
            float ih = img.getHeight();
            if (iw < 100 || ih < 100) return null;
            float pageAspect = mb.getWidth() / mb.getHeight();
            if (Math.abs(iw / ih - pageAspect) / pageAspect > 0.03f) return null;
            if (iw / (mb.getWidth() / 72f) < 150f) return null;
            Bitmap b;
            long px = (long) iw * (long) ih;
            if (px <= 9_000_000L) {
                b = img.getImage();
            } else {
                int sub = (int) Math.ceil(Math.sqrt(px / 9_000_000.0));
                Method m = PDImageXObject.class.getMethod("getImage", Rect.class, int.class);
                b = (Bitmap) m.invoke(img, null, sub);
            }
            if (b == null) return null;
            OcrImage.Gray g = OcrImage.fromBitmap(b);
            b.recycle();
            int rot = ((page.getRotation() % 360) + 360) % 360;
            return OcrImage.rotateQuarter(g, rot);
        } catch (Throwable t) {
            return null;
        }
    }

    static final class Runner implements Closeable {
        private final Context app;
        private final String hash;
        private ParcelFileDescriptor fd;
        private PdfRenderer renderer;
        private PdfTextSource.Source text;
        private TessBaseAPI tess;
        private String tessLangs = "";
        private String planLangs;
        private boolean planMl;
        private boolean rotationTrusted;
        private int lastRotation;

        Runner(Context c, File file) throws IOException {
            app = c.getApplicationContext();
            hash = PdfDocs.hash(file);
            try {
                fd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY);
                renderer = PdfDocs.newRenderer(fd, PdfDocs.password(file));
                text = PdfTextSource.Source.open(app, file);
            } catch (IOException e) {
                close();
                throw e;
            }
        }

        String hash() {
            return hash;
        }

        int pageCount() {
            return renderer.getPageCount();
        }

        boolean hasNative(int page) {
            return text.hasNativeText(page);
        }

        void resetPlan() {
            planLangs = null;
            rotationTrusted = false;
        }

        void abort() {
            TessBaseAPI t = tess;
            if (t == null) return;
            try {
                Method m = TessBaseAPI.class.getMethod("stop");
                m.invoke(t);
            } catch (Throwable ignored) {
            }
        }

        private OcrImage.Gray render(int index, boolean[] emb) {
            OcrImage.Gray g = embedded(text.document(), index);
            if (g != null) {
                emb[0] = true;
                return g;
            }
            emb[0] = false;
            Bitmap page;
            try (PdfRenderer.Page p = renderer.openPage(index)) {
                float s = DPI_SCALE;
                double px = (double) p.getWidth() * p.getHeight() * s * s;
                if (px > OcrImage.MAX_PIXELS) s *= (float) Math.sqrt(OcrImage.MAX_PIXELS / px);
                page = Bitmap.createBitmap(Math.max(1, Math.round(p.getWidth() * s)), Math.max(1, Math.round(p.getHeight() * s)), Bitmap.Config.ARGB_8888);
                page.eraseColor(Color.WHITE);
                Matrix m = new Matrix();
                m.setScale(s, s);
                p.render(page, null, m, PdfRenderer.Page.RENDER_MODE_FOR_PRINT);
            }
            OcrImage.Gray out = OcrImage.fromBitmap(page);
            page.recycle();
            return out;
        }

        private TessBaseAPI openTess(String langs) {
            String path = OcrModels.root(app).getAbsolutePath();
            File words = langs.contains("eng") ? userWords(app) : null;
            if (words != null) {
                TessBaseAPI t = new TessBaseAPI();
                try {
                    Map<String, String> cfg = new HashMap<>();
                    cfg.put("user_words_file", words.getAbsolutePath());
                    Method m = TessBaseAPI.class.getMethod("init", String.class, String.class, int.class, Map.class);
                    Object r = m.invoke(t, path, langs, TessBaseAPI.OEM_LSTM_ONLY, cfg);
                    if (Boolean.TRUE.equals(r)) return t;
                } catch (Throwable ignored) {
                }
                try {
                    t.recycle();
                } catch (Throwable ignored) {
                }
            }
            TessBaseAPI t = new TessBaseAPI();
            if (t.init(path, langs, TessBaseAPI.OEM_LSTM_ONLY)) return t;
            t.recycle();
            return null;
        }

        private void ensureTess(String langs) throws IOException {
            if (tess != null && langs.equals(tessLangs)) return;
            if (tess != null) {
                tess.recycle();
                tess = null;
            }
            TessBaseAPI t = openTess(langs);
            if (t == null) throw new IOException("tesseract init");
            tess = t;
            tessLangs = langs;
        }

        private List<Raw> tessRecognize(byte[] px, int w, int h, String langs, int psm) throws IOException {
            ensureTess(langs);
            tess.setPageSegMode(psm);
            tess.setImage(px, w, h, 1, w);
            tess.getUTF8Text();
            List<Raw> out = new ArrayList<>();
            ResultIterator it = tess.getResultIterator();
            if (it != null) {
                int level = TessBaseAPI.PageIteratorLevel.RIL_WORD;
                int line = -1;
                it.begin();
                do {
                    if (it.isAtBeginningOf(TessBaseAPI.PageIteratorLevel.RIL_TEXTLINE)) line++;
                    String s = it.getUTF8Text(level);
                    if (s == null || s.trim().isEmpty()) continue;
                    Rect r = it.getBoundingRect(level);
                    out.add(new Raw(s.trim(), r.left, r.top, r.right, r.bottom, Math.max(0, line), Math.round(it.confidence(level))));
                } while (it.next(level));
                it.delete();
            }
            tess.clear();
            return out;
        }

        private static int psm(int layout) {
            switch (layout) {
                case OcrSettings.LAYOUT_SINGLE_COLUMN:
                    return TessBaseAPI.PageSegMode.PSM_SINGLE_COLUMN;
                case OcrSettings.LAYOUT_SPARSE:
                    return TessBaseAPI.PageSegMode.PSM_SPARSE_TEXT;
                case OcrSettings.LAYOUT_SINGLE_LINE:
                    return TessBaseAPI.PageSegMode.PSM_SINGLE_LINE;
                default:
                    return TessBaseAPI.PageSegMode.PSM_AUTO;
            }
        }

        private static String uiSet() {
            String ui = LocaleManager.current();
            if ("ar".equals(ui)) return "ara+eng";
            if ("fa".equals(ui)) return "fas+eng";
            if ("tr".equals(ui)) return "tur+eng";
            return "eng+ara";
        }

        private static String join(List<Raw> r) {
            StringBuilder sb = new StringBuilder();
            for (Raw w : r) sb.append(w.text).append(' ');
            return sb.toString();
        }

        private static float avgConf(List<Raw> r) {
            if (r.isEmpty()) return 0f;
            long s = 0;
            for (Raw w : r) s += w.conf;
            return (float) s / r.size();
        }

        private OcrImage.Gray small(OcrImage.Gray g, int side) {
            OcrImage.Gray s = OcrImage.downscale(g, side);
            return OcrImage.flatten(s, new int[]{0, 0, s.w, s.h}, false, true, null);
        }

        private float probe(OcrImage.Gray g, Options o, boolean tessOk, boolean mlOk) {
            try {
                List<Raw> r;
                if (tessOk) {
                    OcrImage.Gray s = small(g, 1000);
                    String langs = OcrSettings.LANG_AUTO.equals(o.lang) ? uiSet() : o.lang;
                    r = tessRecognize(s.px, s.w, s.h, langs, TessBaseAPI.PageSegMode.PSM_AUTO);
                } else if (mlOk) {
                    OcrImage.Gray s = small(g, 1400);
                    r = MlKitOcr.recognize(s.px, s.w, s.h);
                } else {
                    return 0f;
                }
                return avgConf(r) * Math.min(1f, r.size() / 25f);
            } catch (CancellationException e) {
                throw e;
            } catch (Throwable t) {
                return 0f;
            }
        }

        private int orient(OcrImage.Gray g, Options o, boolean tessOk, boolean mlOk) {
            if (o.rotation != OcrSettings.ROTATION_AUTO) return ((o.rotation % 360) + 360) % 360;
            if (rotationTrusted) return lastRotation;
            float ratio = OcrImage.verticalRatio(g);
            int[] axis = ratio < 0.8f ? new int[]{90, 270} : new int[]{0, 180};
            int[] other = ratio < 0.8f ? new int[]{0, 180} : new int[]{90, 270};
            float bestScore = -1f;
            int best = axis[0];
            for (int c : axis) {
                float sc = probe(OcrImage.rotateQuarter(g, c), o, tessOk, mlOk);
                if (sc > bestScore) {
                    bestScore = sc;
                    best = c;
                }
                if (sc >= 55f) break;
            }
            if (bestScore < 25f) {
                for (int c : other) {
                    float sc = probe(OcrImage.rotateQuarter(g, c), o, tessOk, mlOk);
                    if (sc > bestScore * 1.15f) {
                        bestScore = sc;
                        best = c;
                    }
                }
            }
            if (bestScore < 8f) best = 0;
            lastRotation = best;
            rotationTrusted = bestScore >= 40f;
            return best;
        }

        private static final class Plan {
            boolean ml;
            String langs = "eng";
            boolean needsModels;
        }

        private Plan plan(OcrImage.Gray g, Options o, boolean tessOk, boolean mlOk) throws IOException {
            Plan p = new Plan();
            boolean forceTess = o.engine == OcrSettings.ENGINE_TESS;
            if (!OcrSettings.LANG_AUTO.equals(o.lang)) {
                p.langs = o.lang;
                boolean arabicScript = o.lang.contains("ara") || o.lang.contains("fas");
                p.ml = !arabicScript && !o.lang.contains("+") && !forceTess && mlOk;
                if (!p.ml && !tessOk) p.needsModels = true;
                return p;
            }
            if (planLangs != null) {
                p.langs = planLangs;
                p.ml = planMl;
                if (p.ml && !mlOk) p.ml = false;
                if (!p.ml && !tessOk) p.needsModels = true;
                return p;
            }
            boolean latinSeen = false;
            if (!forceTess && mlOk) {
                OcrImage.Gray s = small(g, 1400);
                try {
                    List<Raw> r = MlKitOcr.recognize(s.px, s.w, s.h);
                    String t = join(r);
                    int[] c = OcrText.counts(t);
                    int letters = c[0] + c[1];
                    if (letters >= 15 && c[1] * 100 >= letters * 70 && avgConf(r) >= 55f) {
                        p.ml = true;
                        p.langs = OcrText.hasTurkishMarkers(t) ? "tur" : "eng";
                        planLangs = p.langs;
                        planMl = true;
                        return p;
                    }
                    latinSeen = letters >= 15 && c[1] * 100 >= letters * 70;
                } catch (CancellationException e) {
                    throw e;
                } catch (Throwable ignored) {
                }
            }
            if (!tessOk) {
                if (mlOk && !forceTess && latinSeen) {
                    p.ml = true;
                    p.langs = "eng";
                    return p;
                }
                p.needsModels = true;
                return p;
            }
            OcrImage.Gray s = small(g, 1000);
            String set = uiSet();
            try {
                List<Raw> r = tessRecognize(s.px, s.w, s.h, set, TessBaseAPI.PageSegMode.PSM_AUTO);
                String t = join(r);
                int[] c = OcrText.counts(t);
                int letters = c[0] + c[1];
                if (letters >= 10) {
                    if (c[0] * 100 >= letters * 25) {
                        String base = OcrText.hasPersianMarkers(t) || "fa".equals(OcrText.guessLang(t)) ? "fas" : "ara";
                        set = c[1] * 100 >= letters * 15 ? base + "+eng" : base;
                    } else {
                        set = OcrText.hasTurkishMarkers(t) ? "tur+eng" : "eng";
                    }
                }
            } catch (CancellationException e) {
                throw e;
            } catch (IOException e) {
                throw e;
            } catch (Throwable ignored) {
            }
            p.langs = set;
            planLangs = set;
            planMl = false;
            return p;
        }

        private void fill(Result r, List<Raw> raws, Matrix map, int sw, int sh, int rot, float ox, float oy, float sx, float sy, boolean persian) {
            int inv = (360 - rot) % 360;
            float[] a = new float[2];
            float[] b = new float[2];
            StringBuilder sb = new StringBuilder();
            int lastLine = -1;
            long confSum = 0;
            int n = 0;
            for (Raw w : raws) {
                String s = OcrText.fixWord(app, w.text, w.conf, persian);
                if (OcrText.isNoise(s, w.conf)) continue;
                RectF rc = new RectF(w.x0, w.y0, w.x1, w.y1);
                map.mapRect(rc);
                float u0 = clamp(rc.left / sw);
                float v0 = clamp(rc.top / sh);
                float u1 = clamp(rc.right / sw);
                float v1 = clamp(rc.bottom / sh);
                float l;
                float t;
                float rr;
                float bb;
                if (inv != 0) {
                    PdfGeometry.rotate(inv, u0, v0, a);
                    PdfGeometry.rotate(inv, u1, v1, b);
                    l = Math.min(a[0], b[0]);
                    t = Math.min(a[1], b[1]);
                    rr = Math.max(a[0], b[0]);
                    bb = Math.max(a[1], b[1]);
                } else {
                    l = u0;
                    t = v0;
                    rr = u1;
                    bb = v1;
                }
                JSONArray ja = new JSONArray();
                try {
                    ja.put(s);
                    ja.put(ox + l * sx);
                    ja.put(oy + t * sy);
                    ja.put(ox + rr * sx);
                    ja.put(oy + bb * sy);
                    ja.put(w.line);
                    ja.put(w.conf);
                } catch (JSONException ignored) {
                }
                r.words.put(ja);
                if (lastLine != -1 && w.line != lastLine) sb.append('\n');
                else if (lastLine != -1) sb.append(' ');
                sb.append(s);
                lastLine = w.line;
                confSum += Math.max(0, w.conf);
                n++;
            }
            r.count = n;
            r.conf = n == 0 ? 0 : (int) (confSum / n);
            r.text = sb.toString();
        }

        private static float clamp(float v) {
            return Math.max(0f, Math.min(1f, v));
        }

        private void remap(Result r, int rot, Matrix map, int sw, int sh, List<Raw> raws, boolean persian) {
            r.words = new JSONArray();
            fill(r, raws, map, sw, sh, rot, 0f, 0f, 1f, 1f, persian);
        }

        Result recognize(int index, Options o, AtomicBoolean cancel) throws Exception {
            boolean[] emb = new boolean[1];
            OcrImage.Gray src = render(index, emb);
            OcrImage.check(cancel);
            boolean tessOk = OcrModels.installed(app);
            boolean mlOk = MlKitOcr.available();
            Result res = null;
            for (int attempt = 0; attempt < 2; attempt++) {
                int rot = orient(src, o, tessOk, mlOk);
                OcrImage.check(cancel);
                OcrImage.Gray oriented = OcrImage.rotateQuarter(src, rot);
                Plan p = plan(oriented, o, tessOk, mlOk);
                if (p.needsModels) {
                    Result nr = new Result();
                    nr.needsModels = true;
                    return nr;
                }
                try {
                    res = runRotated(oriented, p, o, rot, cancel);
                } catch (OutOfMemoryError e) {
                    System.gc();
                    OcrImage.Gray smaller = OcrImage.downscale(oriented, (int) (Math.max(oriented.w, oriented.h) * 0.6f));
                    res = runRotated(smaller, p, o, rot, cancel);
                }
                res.embedded = emb[0];
                boolean redo = false;
                if (attempt == 0) {
                    int[] c = OcrText.counts(res.text);
                    int letters = c[0] + c[1];
                    boolean arabicPlan = p.langs.contains("ara") || p.langs.contains("fas");
                    if (OcrSettings.LANG_AUTO.equals(o.lang) && letters >= 30) {
                        if (arabicPlan && c[0] * 100 < letters * 10) redo = true;
                        if (!arabicPlan && c[0] * 100 >= letters * 40) redo = true;
                    }
                    if (o.rotation == OcrSettings.ROTATION_AUTO && rotationTrusted && res.count >= 6 && res.conf < 30) {
                        rotationTrusted = false;
                        redo = true;
                    }
                }
                if (!redo) break;
                planLangs = null;
            }
            return res;
        }

        private Result runRotated(OcrImage.Gray oriented, Plan p, Options o, int rot, AtomicBoolean cancel) throws Exception {
            int level = p.ml ? Math.min(o.enhance, OcrSettings.ENHANCE_LIGHT) : o.enhance;
            float xh = p.ml ? 18f : OcrImage.TARGET_XHEIGHT;
            OcrImage.Prepared pr = OcrImage.prepare(oriented, level, xh, cancel);
            Matrix map = new Matrix(pr.toSource);
            byte[] px = pr.px;
            int w = pr.w;
            int h = pr.h;
            if (p.ml) {
                int mx = Math.max(w, h);
                if (mx > 3200) {
                    int f = (mx + 3199) / 3200;
                    OcrImage.Gray d = OcrImage.downscale(new OcrImage.Gray(px, w, h), 3200);
                    px = d.px;
                    w = d.w;
                    h = d.h;
                    map.preScale(f, f);
                }
            }
            OcrImage.check(cancel);
            List<Raw> raws = p.ml ? MlKitOcr.recognize(px, w, h) : tessRecognize(px, w, h, p.langs, psm(o.layout));
            OcrImage.check(cancel);
            Result r = new Result();
            r.engine = p.ml ? "mlkit" : "tess";
            r.lang = p.langs;
            r.rotation = rot;
            r.skew = pr.skew;
            remap(r, rot, map, pr.srcW, pr.srcH, raws, p.langs.contains("fas"));
            return r;
        }

        Result recognizeRegion(int index, RectF norm, Options o, AtomicBoolean cancel) throws Exception {
            boolean tessOk = OcrModels.installed(app);
            boolean mlOk = MlKitOcr.available();
            Bitmap bmp;
            try (PdfRenderer.Page p = renderer.openPage(index)) {
                float pw = p.getWidth();
                float ph = p.getHeight();
                float rw = Math.max(1f, norm.width() * pw);
                float rh = Math.max(1f, norm.height() * ph);
                float s = 450f / 72f;
                double px = (double) rw * rh * s * s;
                if (px > 6_000_000.0) s *= (float) Math.sqrt(6_000_000.0 / px);
                s = Math.max(s, 1f);
                int bw = Math.max(8, Math.round(rw * s));
                int bh = Math.max(8, Math.round(rh * s));
                bmp = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888);
                bmp.eraseColor(Color.WHITE);
                Matrix m = new Matrix();
                m.setScale(s, s);
                m.postTranslate(-norm.left * pw * s, -norm.top * ph * s);
                p.render(bmp, null, m, PdfRenderer.Page.RENDER_MODE_FOR_PRINT);
            }
            OcrImage.Gray g = OcrImage.fromBitmap(bmp);
            bmp.recycle();
            OcrImage.check(cancel);
            Plan p = plan(g, o, tessOk, mlOk);
            if (p.needsModels) {
                Result nr = new Result();
                nr.needsModels = true;
                return nr;
            }
            int level = p.ml ? Math.min(o.enhance, OcrSettings.ENHANCE_LIGHT) : o.enhance;
            OcrImage.Prepared pr = OcrImage.prepare(g, level, p.ml ? 18f : OcrImage.TARGET_XHEIGHT, cancel);
            Matrix map = new Matrix(pr.toSource);
            byte[] px = pr.px;
            int w = pr.w;
            int h = pr.h;
            if (p.ml && Math.max(w, h) > 3200) {
                int f = (Math.max(w, h) + 3199) / 3200;
                OcrImage.Gray d = OcrImage.downscale(new OcrImage.Gray(px, w, h), 3200);
                px = d.px;
                w = d.w;
                h = d.h;
                map.preScale(f, f);
            }
            List<Raw> raws = p.ml ? MlKitOcr.recognize(px, w, h) : tessRecognize(px, w, h, p.langs, o.layout == OcrSettings.LAYOUT_AUTO ? TessBaseAPI.PageSegMode.PSM_SINGLE_BLOCK : psm(o.layout));
            Result r = new Result();
            r.engine = p.ml ? "mlkit" : "tess";
            r.lang = p.langs;
            fill(r, raws, map, pr.srcW, pr.srcH, 0, norm.left, norm.top, norm.width(), norm.height(), p.langs.contains("fas"));
            return r;
        }

        @Override
        public void close() {
            try {
                if (tess != null) tess.recycle();
            } catch (Throwable ignored) {
            }
            tess = null;
            try {
                if (text != null) text.close();
            } catch (Throwable ignored) {
            }
            try {
                if (renderer != null) renderer.close();
            } catch (Throwable ignored) {
            }
            try {
                if (fd != null) fd.close();
            } catch (Throwable ignored) {
            }
        }
    }
}
