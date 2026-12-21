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

    static boolean write(Context c, File out, JSONObject sheet, String patientName) {
        SheetPdf doc = new SheetPdf();
        try (OutputStream os = new FileOutputStream(out)) {
            doc.text(sheet.optString("t"), 22, true, Layout.Alignment.ALIGN_NORMAL);
            String meta = Fmt.date(System.currentTimeMillis());
            if (patientName != null && !patientName.trim().isEmpty()) {
                meta = c.getString(R.string.sheet_patient_line, patientName.trim()) + "  \u2022  " + meta;
            }
            doc.text(meta, 12, false, Layout.Alignment.ALIGN_NORMAL);
            doc.gap(8);
            doc.text(sheet.optString("b"), 14, false, Layout.Alignment.ALIGN_NORMAL);
            doc.gap(8);
            JSONArray items = sheet.optJSONArray("it");
            if (items != null) {
                for (int i = 0; i < items.length(); i++) {
                    JSONObject item = items.optJSONObject(i);
                    if (item == null) continue;
                    Bitmap b = NoteMedia.decode(NoteMedia.file(c, NoteMedia.IMAGES, item.optString("i")), 1200);
                    doc.image(b, item.optString("c"));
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
