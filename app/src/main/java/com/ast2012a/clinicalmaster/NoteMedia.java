package com.ast2012a.clinicalmaster;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.media.ExifInterface;
import android.net.Uri;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

final class NoteMedia {
    static final String IMAGES = "note_images";
    static final String CLIPS = "clip_books";
    private static final int MAX_SIDE = 1600;
    private static final long MAX_STORED = 32L * 1024 * 1024;

    private NoteMedia() {
    }

    static File file(Context c, String dir, String name) {
        return new File(new File(c.getFilesDir(), dir), new File(name).getName());
    }

    static List<String> images(JSONObject note) {
        List<String> out = new ArrayList<>();
        JSONArray a = note.optJSONArray("imgs");
        if (a != null) {
            for (int i = 0; i < a.length(); i++) out.add(a.optString(i));
        }
        return out;
    }

    static Set<String> referenced(Context c, String dir) {
        Set<String> out = new LinkedHashSet<>();
        JSONArray all = NotesActivity.load(c);
        if (CLIPS.equals(dir)) {
            JSONArray books = BookStore.books(c);
            for (int i = 0; i < books.length(); i++) {
                JSONObject book = books.optJSONObject(i);
                if (book != null) out.add(book.optString("src"));
            }
        }
        for (int i = 0; i < all.length(); i++) {
            JSONObject n = all.optJSONObject(i);
            if (n == null) continue;
            if (CLIPS.equals(dir)) {
                String src = n.optString("src");
                if (!src.isEmpty()) out.add(src);
            } else {
                out.addAll(images(n));
            }
        }
        if (!CLIPS.equals(dir)) out.addAll(PatientSheets.images(c));
        return out;
    }

    static void delete(Context c, List<String> names) {
        for (String name : names) file(c, IMAGES, name).delete();
    }

    static byte[] plain(File f) throws IOException {
        byte[] raw = new byte[(int) Math.min(f.length(), MAX_STORED)];
        try (java.io.DataInputStream in = new java.io.DataInputStream(new java.io.FileInputStream(f))) {
            in.readFully(raw);
        }
        return SecureStore.isSealed(raw) ? SecureStore.open(raw) : raw;
    }

    static synchronized void sealAll(Context c) {
        File[] files = new File(c.getFilesDir(), IMAGES).listFiles();
        if (files == null) return;
        for (File f : files) {
            if (!f.isFile() || f.getName().endsWith(".tmp") || f.length() > MAX_STORED) continue;
            try {
                byte[] head = new byte[8];
                int n;
                try (InputStream in = new java.io.FileInputStream(f)) {
                    n = in.read(head);
                }
                if (n < head.length || SecureStore.isSealed(head)) continue;
                LocalIo.writeAtomic(f, SecureStore.seal(plain(f)));
            } catch (IOException | RuntimeException e) {
                DiagLog.crumb("image seal failed " + e.getClass().getSimpleName());
            }
        }
    }

    static Bitmap decode(File f, int maxSide) {
        try {
            byte[] data = plain(f);
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            BitmapFactory.decodeByteArray(data, 0, data.length, o);
            o.inSampleSize = sample(o, maxSide);
            o.inJustDecodeBounds = false;
            return BitmapFactory.decodeByteArray(data, 0, data.length, o);
        } catch (IOException | RuntimeException | OutOfMemoryError e) {
            return null;
        }
    }

    static Bitmap decode(String base64, int maxSide) {
        try {
            byte[] data = android.util.Base64.decode(base64, android.util.Base64.DEFAULT);
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            BitmapFactory.decodeByteArray(data, 0, data.length, o);
            o.inSampleSize = sample(o, maxSide);
            o.inJustDecodeBounds = false;
            return BitmapFactory.decodeByteArray(data, 0, data.length, o);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private static int sample(BitmapFactory.Options o, int maxSide) {
        int s = 1;
        while (Math.max(o.outWidth, o.outHeight) / s > maxSide) s *= 2;
        return s;
    }

    static String add(Context c, Uri uri) {
        try {
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            try (InputStream in = c.getContentResolver().openInputStream(uri)) {
                BitmapFactory.decodeStream(in, null, o);
            }
            if (o.outWidth <= 0 || o.outHeight <= 0) return null;
            o.inSampleSize = sample(o, MAX_SIDE * 2 - 1);
            o.inJustDecodeBounds = false;
            Bitmap source;
            try (InputStream in = c.getContentResolver().openInputStream(uri)) {
                source = BitmapFactory.decodeStream(in, null, o);
            }
            if (source == null) return null;
            Matrix m = orientation(c, uri);
            float scale = Math.min(1f, (float) MAX_SIDE / Math.max(source.getWidth(), source.getHeight()));
            m.preScale(scale, scale);
            Bitmap turned = Bitmap.createBitmap(source, 0, 0, source.getWidth(), source.getHeight(), m, true);
            Bitmap flat = Bitmap.createBitmap(turned.getWidth(), turned.getHeight(), Bitmap.Config.ARGB_8888);
            Canvas canvas = new Canvas(flat);
            canvas.drawColor(Color.WHITE);
            canvas.drawBitmap(turned, 0, 0, new Paint(Paint.FILTER_BITMAP_FLAG));
            String name = UUID.randomUUID().toString() + ".jpg";
            File target = file(c, IMAGES, name);
            target.getParentFile().mkdirs();
            java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
            if (!flat.compress(Bitmap.CompressFormat.JPEG, 85, out)) return null;
            LocalIo.writeAtomic(target, SecureStore.seal(out.toByteArray()));
            return name;
        } catch (IOException | RuntimeException | OutOfMemoryError e) {
            DiagLog.crumb("note image failed " + e.getClass().getSimpleName());
            return null;
        }
    }

    private static Matrix orientation(Context c, Uri uri) {
        Matrix m = new Matrix();
        int value = ExifInterface.ORIENTATION_NORMAL;
        try (InputStream in = c.getContentResolver().openInputStream(uri)) {
            value = new ExifInterface(in).getAttributeInt(ExifInterface.TAG_ORIENTATION, value);
        } catch (IOException | RuntimeException ignored) {
        }
        if (value == ExifInterface.ORIENTATION_ROTATE_90) {
            m.setRotate(90);
        } else if (value == ExifInterface.ORIENTATION_ROTATE_180) {
            m.setRotate(180);
        } else if (value == ExifInterface.ORIENTATION_ROTATE_270) {
            m.setRotate(270);
        } else if (value == ExifInterface.ORIENTATION_FLIP_HORIZONTAL) {
            m.setScale(-1, 1);
        } else if (value == ExifInterface.ORIENTATION_FLIP_VERTICAL) {
            m.setScale(1, -1);
        } else if (value == ExifInterface.ORIENTATION_TRANSPOSE) {
            m.setRotate(90);
            m.postScale(-1, 1);
        } else if (value == ExifInterface.ORIENTATION_TRANSVERSE) {
            m.setRotate(270);
            m.postScale(-1, 1);
        }
        return m;
    }
}
