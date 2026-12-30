package com.ast2012a.clinicalmaster;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.pdf.PdfDocument;
import android.net.Uri;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;

import org.json.JSONObject;

import java.io.IOException;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;

final class NoteExport {
    private static final int PAGE_WIDTH = 595;
    private static final int PAGE_HEIGHT = 842;
    private static final int MARGIN = 40;
    private static final int WIDTH = PAGE_WIDTH - MARGIN * 2;
    private static final int HEIGHT = PAGE_HEIGHT - MARGIN * 2;

    private final PdfDocument pdf = new PdfDocument();
    private PdfDocument.Page page;
    private int number = 1;
    private float used;

    private NoteExport() {
    }

    static boolean write(Context c, Uri uri, JSONObject note) {
        NoteExport export = new NoteExport();
        try (OutputStream out = c.getContentResolver().openOutputStream(uri)) {
            if (out == null) return false;
            export.text(note.optString("t") + "\n\n" + note.optString("b") + "\n\n" + note.optString("g"));
            if (note.has("img")) export.image(NoteMedia.decode(note.optString("img"), 1600));
            List<String> names = new ArrayList<>(NoteMedia.images(note));
            for (String name : names) export.image(NoteMedia.decode(NoteMedia.file(c, NoteMedia.IMAGES, name), 1600));
            export.finish();
            export.pdf.writeTo(out);
            return true;
        } catch (IOException | RuntimeException | OutOfMemoryError e) {
            DiagLog.crumb("note export failed " + e.getClass().getSimpleName());
            return false;
        } finally {
            export.finish();
            export.pdf.close();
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

    private void text(String value) {
        TextPaint paint = new TextPaint(TextPaint.ANTI_ALIAS_FLAG);
        paint.setTextSize(14);
        StaticLayout layout = StaticLayout.Builder
                .obtain(value, 0, value.length(), paint, WIDTH)
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .build();
        int line = 0;
        while (line < layout.getLineCount()) {
            int top = layout.getLineTop(line);
            int end = line + 1;
            while (end < layout.getLineCount() && layout.getLineBottom(end) - top <= HEIGHT) end++;
            newPage();
            used = layout.getLineBottom(end - 1) - top;
            page.getCanvas().save();
            page.getCanvas().translate(MARGIN, MARGIN);
            page.getCanvas().clipRect(0, 0, WIDTH, used);
            page.getCanvas().translate(0, -top);
            layout.draw(page.getCanvas());
            page.getCanvas().restore();
            used += 12;
            line = end;
        }
    }

    private void image(Bitmap b) {
        if (b == null) return;
        float scale = Math.min((float) WIDTH / b.getWidth(), (float) HEIGHT / b.getHeight());
        float w = b.getWidth() * scale;
        float h = b.getHeight() * scale;
        if (page == null || used + h > HEIGHT) newPage();
        float left = MARGIN + (WIDTH - w) / 2;
        float top = MARGIN + used;
        page.getCanvas().drawBitmap(b, null, new RectF(left, top, left + w, top + h), new Paint(Paint.FILTER_BITMAP_FLAG));
        used += h + 12;
    }
}
