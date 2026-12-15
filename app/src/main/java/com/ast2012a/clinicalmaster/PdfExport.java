package com.ast2012a.clinicalmaster;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.RectF;
import android.os.Bundle;
import android.os.CancellationSignal;
import android.os.ParcelFileDescriptor;
import android.print.PageRange;
import android.print.PrintAttributes;
import android.print.PrintDocumentAdapter;
import android.print.PrintDocumentInfo;
import android.print.PrintManager;

import com.tom_roush.pdfbox.android.PDFBoxResourceLoader;
import com.tom_roush.pdfbox.pdmodel.PDDocument;
import com.tom_roush.pdfbox.pdmodel.PDPage;
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream;
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle;
import com.tom_roush.pdfbox.pdmodel.graphics.image.LosslessFactory;
import com.tom_roush.pdfbox.pdmodel.graphics.image.PDImageXObject;
import com.tom_roush.pdfbox.util.Matrix;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;

final class PdfExport {
    private PdfExport() {
    }

    private static File output(Context c, String name) throws IOException {
        File dir = new File(c.getCacheDir(), "pdf_export");
        if (!dir.isDirectory() && !dir.mkdirs()) throw new IOException("mkdirs");
        File[] old = dir.listFiles();
        long limit = System.currentTimeMillis() - 24L * 3600 * 1000;
        if (old != null) for (File f : old) if (f.lastModified() < limit && !f.delete()) f.deleteOnExit();
        String safe = name.replaceAll("(?i)\\.pdf$", "").replaceAll("[\\\\/:*?\"<>|]", "_");
        if (safe.length() > 60) safe = safe.substring(0, 60);
        return new File(dir, safe + ".pdf");
    }

    static File range(Context c, File source, String name, int from, int to) throws IOException {
        PDFBoxResourceLoader.init(c.getApplicationContext());
        File out = output(c, name + "_" + (from + 1) + "-" + (to + 1));
        try (PDDocument src = PDDocument.load(source, PdfDocs.password(source)); PDDocument dst = new PDDocument()) {
            src.setAllSecurityToBeRemoved(true);
            for (int i = from; i <= to && i < src.getNumberOfPages(); i++) {
                PDPage page = src.getPage(i);
                PDPage copy = dst.importPage(page);
                copy.setMediaBox(page.getMediaBox());
                copy.setCropBox(page.getCropBox());
                copy.setResources(page.getResources());
                copy.setRotation(page.getRotation());
            }
            dst.save(out);
        } catch (IOException | RuntimeException e) {
            out.delete();
            throw e;
        }
        return out;
    }

    static File flatten(Context c, File source, String name, List<PdfMarks.Mark> marks) throws IOException {
        PDFBoxResourceLoader.init(c.getApplicationContext());
        File out = output(c, name + "_marked");
        try (PDDocument doc = PDDocument.load(source, PdfDocs.password(source))) {
            doc.setAllSecurityToBeRemoved(true);
            for (int i = 0; i < doc.getNumberOfPages(); i++) {
                List<PdfMarks.Mark> here = new ArrayList<>();
                for (PdfMarks.Mark k : marks) if (k.page == i) here.add(k);
                if (!here.isEmpty()) overlay(doc, doc.getPage(i), here);
            }
            doc.save(out);
        } catch (IOException | RuntimeException e) {
            out.delete();
            throw e;
        }
        return out;
    }

    private static void overlay(PDDocument doc, PDPage page, List<PdfMarks.Mark> marks) throws IOException {
        PDRectangle box = page.getCropBox();
        int rot = ((page.getRotation() % 360) + 360) % 360;
        float dw = rot % 180 == 0 ? box.getWidth() : box.getHeight();
        float dh = rot % 180 == 0 ? box.getHeight() : box.getWidth();
        float s = Math.min(2.5f, 2400f / Math.max(dw, dh));
        Bitmap bmp = Bitmap.createBitmap(Math.max(1, Math.round(dw * s)), Math.max(1, Math.round(dh * s)), Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bmp);
        RectF area = new RectF(0, 0, bmp.getWidth(), bmp.getHeight());
        for (PdfMarks.Mark k : marks) PdfMarks.draw(canvas, k, area, PdfGeometry.identity(), true);
        PDImageXObject image = LosslessFactory.createFromImage(doc, bmp);
        bmp.recycle();
        float[] o = user(box, rot, 0f, 1f);
        float[] x = user(box, rot, 1f, 1f);
        float[] y = user(box, rot, 0f, 0f);
        try (PDPageContentStream cs = new PDPageContentStream(doc, page, PDPageContentStream.AppendMode.APPEND, true, true)) {
            cs.saveGraphicsState();
            cs.transform(new Matrix(x[0] - o[0], x[1] - o[1], y[0] - o[0], y[1] - o[1], o[0], o[1]));
            cs.drawImage(image, 0, 0, 1, 1);
            cs.restoreGraphicsState();
        }
    }

    private static float[] user(PDRectangle box, int rot, float a, float b) {
        float[] p = new float[2];
        PdfGeometry.rotate((360 - rot) % 360, a, b, p);
        return new float[]{box.getLowerLeftX() + p[0] * box.getWidth(), box.getUpperRightY() - p[1] * box.getHeight()};
    }

    static void print(Context activity, File file, String name) {
        PrintManager pm = (PrintManager) activity.getSystemService(Context.PRINT_SERVICE);
        if (pm == null) return;
        pm.print(name, new PrintDocumentAdapter() {
            @Override
            public void onLayout(PrintAttributes oldA, PrintAttributes newA, CancellationSignal signal,
                                 LayoutResultCallback callback, Bundle extras) {
                if (signal.isCanceled()) {
                    callback.onLayoutCancelled();
                    return;
                }
                callback.onLayoutFinished(new PrintDocumentInfo.Builder(name)
                        .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT).build(), !newA.equals(oldA));
            }

            @Override
            public void onWrite(PageRange[] pages, ParcelFileDescriptor destination, CancellationSignal signal,
                                WriteResultCallback callback) {
                try (InputStream in = new FileInputStream(file);
                     OutputStream out = new FileOutputStream(destination.getFileDescriptor())) {
                    PdfDocs.copy(in, out);
                    callback.onWriteFinished(new PageRange[]{PageRange.ALL_PAGES});
                } catch (IOException e) {
                    callback.onWriteFailed(e.getMessage());
                }
            }
        }, null);
    }
}
