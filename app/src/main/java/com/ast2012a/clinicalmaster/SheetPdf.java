package com.ast2012a.clinicalmaster;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.pdf.PdfDocument;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;

final class SheetPdf {
    private static final int PAGE_WIDTH = 595;
    private static final int PAGE_HEIGHT = 842;
    private static final int MARGIN = 40;
    private static final int WIDTH = PAGE_WIDTH - MARGIN * 2;
    private static final int HEIGHT = PAGE_HEIGHT - MARGIN * 2;
    private static final int MAX_IMAGE_HEIGHT = 300;

    private final PdfDocument pdf = new PdfDocument();
    private PdfDocument.Page page;
    private int number = 1;
    private float used;

    private SheetPdf() {
    }

    private static final String[] FLAG_KEYS = {"pm", "imp", "preg", "epi", "ca", "anti", "dm", "htn", "night", "numb", "fever", "wl", "trauma", "bb"};
    private static final int[] FLAG_LABELS = {R.string.sh_f_pacemaker, R.string.sh_f_implant, R.string.sh_f_pregnant,
            R.string.sh_f_epilepsy, R.string.sh_f_cancer, R.string.sh_f_anticoag, R.string.sh_f_diabetes,
            R.string.sh_f_hypertension, R.string.sh_f_nightpain, R.string.sh_f_numbness, R.string.sh_f_fever,
            R.string.sh_f_weightloss, R.string.sh_f_trauma, R.string.sh_f_bladder};
    private static final int[] VISIT_LABELS = {R.string.sh_v_initial, R.string.sh_v_follow, R.string.sh_v_discharge};
    private static final int[] KIND_LABELS = {R.string.sh_k_xray, R.string.sh_k_mri, R.string.sh_k_ct, R.string.sh_k_us, R.string.sh_k_other};

    private void heading(Context c, int title) {
        gap(12);
        text(c.getString(title), 16, true, Layout.Alignment.ALIGN_NORMAL);
        gap(4);
    }

    private void kv(Context c, int label, String value) {
        if (value == null || value.trim().isEmpty()) return;
        text(c.getString(label) + ": " + value.trim(), 13, false, Layout.Alignment.ALIGN_NORMAL);
        gap(3);
    }

    private static boolean any(JSONObject o, String... keys) {
        for (String k : keys) if (!o.optString(k).trim().isEmpty()) return true;
        return false;
    }

    static boolean write(Context c, File out, JSONObject sheet, String patientName) {
        SheetPdf doc = new SheetPdf();
        try (OutputStream os = new FileOutputStream(out)) {
            doc.text(sheet.optString("t"), 22, true, Layout.Alignment.ALIGN_NORMAL);
            String meta = Fmt.date(System.currentTimeMillis());
            if (patientName != null && !patientName.trim().isEmpty()) {
                meta = c.getString(R.string.sheet_patient_line, patientName.trim()) + "  \u2022  " + meta;
            }
            int vt = Math.max(0, Math.min(VISIT_LABELS.length - 1, sheet.optInt("vt")));
            meta += "  \u2022  " + c.getString(VISIT_LABELS[vt]);
            doc.text(meta, 12, false, Layout.Alignment.ALIGN_NORMAL);
            doc.gap(6);
            if (any(sheet, "cc", "onset", "mech", "ploc", "agg", "rel", "prev") || sheet.optInt("pv", -1) >= 0) {
                doc.heading(c, R.string.sh_s_complaint);
                doc.kv(c, R.string.sh_cc, sheet.optString("cc"));
                doc.kv(c, R.string.sh_onset, sheet.optString("onset"));
                doc.kv(c, R.string.sh_mech, sheet.optString("mech"));
                if (sheet.optInt("pv", -1) >= 0) {
                    doc.text(c.getString(R.string.sh_pain, sheet.optInt("pv")), 13, false, Layout.Alignment.ALIGN_NORMAL);
                    doc.gap(3);
                }
                doc.kv(c, R.string.sh_ploc, sheet.optString("ploc"));
                doc.kv(c, R.string.sh_agg, sheet.optString("agg"));
                doc.kv(c, R.string.sh_rel, sheet.optString("rel"));
                doc.kv(c, R.string.sh_prev, sheet.optString("prev"));
            }
            JSONArray flags = sheet.optJSONArray("flags");
            if (any(sheet, "hx", "surg", "meds", "alg") || (flags != null && flags.length() > 0)) {
                doc.heading(c, R.string.sh_s_medical);
                doc.kv(c, R.string.sh_hx, sheet.optString("hx"));
                doc.kv(c, R.string.sh_surg, sheet.optString("surg"));
                doc.kv(c, R.string.sh_meds, sheet.optString("meds"));
                doc.kv(c, R.string.sh_alg, sheet.optString("alg"));
                if (flags != null && flags.length() > 0) {
                    StringBuilder sb = new StringBuilder();
                    for (int i = 0; i < FLAG_KEYS.length; i++) {
                        for (int k = 0; k < flags.length(); k++) {
                            if (FLAG_KEYS[i].equals(flags.optString(k))) {
                                if (sb.length() > 0) sb.append("\u060C ");
                                sb.append(c.getString(FLAG_LABELS[i]));
                            }
                        }
                    }
                    doc.kv(c, R.string.sh_flags, sb.toString());
                }
            }
            if (any(sheet, "dr", "drs", "drd", "dx", "dn", "drest")) {
                doc.heading(c, R.string.sh_s_doctor);
                doc.kv(c, R.string.sh_dr_name, sheet.optString("dr"));
                doc.kv(c, R.string.sh_dr_spec, sheet.optString("drs"));
                doc.kv(c, R.string.sh_dr_date, sheet.optString("drd"));
                doc.kv(c, R.string.sh_dr_dx, sheet.optString("dx"));
                doc.kv(c, R.string.sh_dr_notes, sheet.optString("dn"));
                doc.kv(c, R.string.sh_dr_restrict, sheet.optString("drest"));
            }
            JSONArray img = sheet.optJSONArray("img");
            if (img != null && img.length() > 0) {
                doc.heading(c, R.string.sh_s_imaging);
                for (int i = 0; i < img.length(); i++) {
                    JSONObject e = img.optJSONObject(i);
                    if (e == null) continue;
                    int kind = Math.max(0, Math.min(KIND_LABELS.length - 1, e.optInt("k")));
                    String head = c.getString(KIND_LABELS[kind]);
                    if (!e.optString("d").isEmpty()) head += "  \u2022  " + e.optString("d");
                    doc.text(head, 14, true, Layout.Alignment.ALIGN_NORMAL);
                    doc.text(e.optString("f"), 13, false, Layout.Alignment.ALIGN_NORMAL);
                    doc.pictures(c, e.optJSONArray("i"));
                    doc.gap(6);
                }
            }
            JSONArray lab = sheet.optJSONArray("lab");
            if (lab != null && lab.length() > 0) {
                doc.heading(c, R.string.sh_s_labs);
                for (int i = 0; i < lab.length(); i++) {
                    JSONObject e = lab.optJSONObject(i);
                    if (e == null) continue;
                    String head = e.optString("n");
                    if (!e.optString("v").isEmpty()) head += (head.isEmpty() ? "" : ": ") + e.optString("v");
                    if (!e.optString("d").isEmpty()) head += "  \u2022  " + e.optString("d");
                    doc.text(head, 14, true, Layout.Alignment.ALIGN_NORMAL);
                    doc.text(e.optString("c"), 13, false, Layout.Alignment.ALIGN_NORMAL);
                    doc.pictures(c, e.optJSONArray("i"));
                    doc.gap(6);
                }
            }
            if (any(sheet, "obs", "rom", "mmt", "st", "fn")) {
                doc.heading(c, R.string.sh_s_exam);
                doc.kv(c, R.string.sh_obs, sheet.optString("obs"));
                doc.kv(c, R.string.sh_rom, sheet.optString("rom"));
                doc.kv(c, R.string.sh_mmt, sheet.optString("mmt"));
                doc.kv(c, R.string.sh_st, sheet.optString("st"));
                doc.kv(c, R.string.sh_fn, sheet.optString("fn"));
            }
            if (any(sheet, "pd", "goals", "plan", "fu")) {
                doc.heading(c, R.string.sh_s_plan);
                doc.kv(c, R.string.sh_pd, sheet.optString("pd"));
                doc.kv(c, R.string.sh_goals, sheet.optString("goals"));
                doc.kv(c, R.string.sh_plan, sheet.optString("plan"));
                doc.kv(c, R.string.sh_fu, sheet.optString("fu"));
            }
            JSONArray items = sheet.optJSONArray("it");
            if (any(sheet, "b") || (items != null && items.length() > 0)) {
                doc.heading(c, R.string.sh_s_other);
                doc.text(sheet.optString("b"), 13, false, Layout.Alignment.ALIGN_NORMAL);
                doc.gap(6);
                if (items != null) {
                    for (int i = 0; i < items.length(); i++) {
                        JSONObject item = items.optJSONObject(i);
                        if (item == null) continue;
                        Bitmap b = NoteMedia.decode(NoteMedia.file(c, NoteMedia.IMAGES, item.optString("i")), 1200);
                        doc.image(b, item.optString("c"));
                    }
                }
            }
            doc.finish();
            if (doc.number == 1) {
                doc.newPage();
                doc.finish();
            }
            doc.pdf.writeTo(os);
            return true;
        } catch (IOException | RuntimeException | OutOfMemoryError e) {
            DiagLog.crumb("sheet pdf failed " + e.getClass().getSimpleName());
            return false;
        } finally {
            doc.finish();
            doc.pdf.close();
        }
    }

    private void pictures(Context c, JSONArray names) {
        if (names == null) return;
        for (int i = 0; i < names.length(); i++) {
            Bitmap b = NoteMedia.decode(NoteMedia.file(c, NoteMedia.IMAGES, names.optString(i)), 1200);
            image(b, "");
        }
    }

    private void newPage() {
        finish();
        page = pdf.startPage(new PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, number++).create());
        used = 0;
    }

    private void finish() {
        if (page != null) pdf.finishPage(page);
        page = null;
    }

    private void gap(float h) {
        used += h;
    }

    private void text(String value, float size, boolean bold, Layout.Alignment align) {
        if (value == null || value.trim().isEmpty()) return;
        TextPaint paint = new TextPaint(TextPaint.ANTI_ALIAS_FLAG);
        paint.setTextSize(size);
        paint.setTypeface(bold ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
        StaticLayout layout = StaticLayout.Builder.obtain(value, 0, value.length(), paint, WIDTH)
                .setAlignment(align).build();
        int line = 0;
        while (line < layout.getLineCount()) {
            if (page == null) newPage();
            float room = HEIGHT - used;
            int top = layout.getLineTop(line);
            int end = line;
            while (end < layout.getLineCount() && layout.getLineBottom(end) - top <= room) end++;
            if (end == line) {
                if (used == 0) {
                    end = line + 1;
                } else {
                    newPage();
                    continue;
                }
            }
            float h = layout.getLineBottom(end - 1) - top;
            page.getCanvas().save();
            page.getCanvas().translate(MARGIN, MARGIN + used);
            page.getCanvas().clipRect(0, 0, WIDTH, h);
            page.getCanvas().translate(0, -top);
            layout.draw(page.getCanvas());
            page.getCanvas().restore();
            used += h + 6;
            line = end;
        }
    }

    private void image(Bitmap b, String caption) {
        if (b == null) return;
        float scale = Math.min((float) WIDTH / b.getWidth(), (float) MAX_IMAGE_HEIGHT / b.getHeight());
        float w = b.getWidth() * scale;
        float h = b.getHeight() * scale;
        float captionHeight = 0;
        StaticLayout layout = null;
        if (caption != null && !caption.trim().isEmpty()) {
            TextPaint paint = new TextPaint(TextPaint.ANTI_ALIAS_FLAG);
            paint.setTextSize(13);
            layout = StaticLayout.Builder.obtain(caption, 0, caption.length(), paint, WIDTH)
                    .setAlignment(Layout.Alignment.ALIGN_CENTER).build();
            captionHeight = layout.getHeight() + 4;
        }
        if (page == null || used + h + captionHeight > HEIGHT) newPage();
        float left = MARGIN + (WIDTH - w) / 2;
        float top = MARGIN + used;
        page.getCanvas().drawBitmap(b, null, new RectF(left, top, left + w, top + h), new Paint(Paint.FILTER_BITMAP_FLAG));
        used += h + 4;
        if (layout != null) {
            page.getCanvas().save();
            page.getCanvas().translate(MARGIN, MARGIN + used);
            layout.draw(page.getCanvas());
            page.getCanvas().restore();
            used += captionHeight;
        }
        used += 14;
    }
}
