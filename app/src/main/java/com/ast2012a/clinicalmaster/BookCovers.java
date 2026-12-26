package com.ast2012a.clinicalmaster;

import android.app.Activity;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.pdf.PdfRenderer;
import android.os.ParcelFileDescriptor;

import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStream;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

final class BookCovers {
    interface Done {
        void done(Bitmap bmp);
    }

    private static final ExecutorService POOL = Executors.newSingleThreadExecutor();
    private static final int WIDTH = 300;

    private BookCovers() {
    }

    private static File cache(Context c, String src) {
        File dir = new File(c.getCacheDir(), "book_covers");
        if (!dir.isDirectory()) dir.mkdirs();
        return new File(dir, src.replace('/', '_') + ".png");
    }

    static void load(Activity a, String src, Done done) {
        final Context app = a.getApplicationContext();
        POOL.execute(() -> {
            Bitmap bmp = read(app, src);
            if (bmp == null) return;
            final Bitmap out = bmp;
            a.runOnUiThread(() -> {
                if (a.isFinishing() || a.isDestroyed()) return;
                done.done(out);
            });
        });
    }

    private static Bitmap read(Context c, String src) {
        File cached = cache(c, src);
        if (cached.isFile()) {
            Bitmap b = BitmapFactory.decodeFile(cached.getAbsolutePath());
            if (b != null) return b;
        }
        File pdf = BookStore.file(c, src);
        if (!pdf.isFile()) return null;
        try (ParcelFileDescriptor fd = ParcelFileDescriptor.open(pdf, ParcelFileDescriptor.MODE_READ_ONLY);
             PdfRenderer r = new PdfRenderer(fd)) {
            if (r.getPageCount() == 0) return null;
            try (PdfRenderer.Page page = r.openPage(0)) {
                int h = Math.max(1, Math.round(WIDTH * (page.getHeight() / (float) page.getWidth())));
                Bitmap bmp = Bitmap.createBitmap(WIDTH, h, Bitmap.Config.ARGB_8888);
                new Canvas(bmp).drawColor(Color.WHITE);
                page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
                try (OutputStream out = new FileOutputStream(cached)) {
                    bmp.compress(Bitmap.CompressFormat.PNG, 90, out);
                } catch (Exception ignored) {
                }
                return bmp;
            }
        } catch (Exception | OutOfMemoryError e) {
            return null;
        }
    }
}
