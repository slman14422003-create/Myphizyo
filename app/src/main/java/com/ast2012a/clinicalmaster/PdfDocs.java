package com.ast2012a.clinicalmaster;

import android.graphics.Bitmap;
import android.graphics.pdf.PdfRenderer;
import android.os.ParcelFileDescriptor;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

final class PdfDocs {
    private static final Map<String, String> HASHES = new ConcurrentHashMap<>();
    private static final Map<String, String> PASSWORDS = new ConcurrentHashMap<>();
    private static final List<Bitmap> POOL = new ArrayList<>();
    private static final long POOL_LIMIT = 12L * 1024 * 1024;

    private PdfDocs() {
    }

    static void setPassword(File f, String password) {
        if (password == null) PASSWORDS.remove(f.getAbsolutePath());
        else PASSWORDS.put(f.getAbsolutePath(), password);
    }

    static String password(File f) {
        String p = PASSWORDS.get(f.getAbsolutePath());
        return p == null ? "" : p;
    }

    static PdfRenderer newRenderer(ParcelFileDescriptor fd, String pwd) throws IOException {
        if (pwd == null || pwd.isEmpty()) return new PdfRenderer(fd);
        try {
            Class<?> bc = Class.forName("android.graphics.pdf.LoadParams$Builder");
            Object builder = bc.getConstructor().newInstance();
            bc.getMethod("setPassword", String.class).invoke(builder, pwd);
            Object params = bc.getMethod("build").invoke(builder);
            return PdfRenderer.class.getConstructor(ParcelFileDescriptor.class, Class.forName("android.graphics.pdf.LoadParams"))
                    .newInstance(fd, params);
        } catch (java.lang.reflect.InvocationTargetException e) {
            Throwable t = e.getCause();
            if (t instanceof IOException) throw (IOException) t;
            if (t instanceof SecurityException) throw (SecurityException) t;
            throw new IOException(String.valueOf(t));
        } catch (ReflectiveOperationException e) {
            throw new IOException("password support missing");
        }
    }

    static String sha256(File f) throws IOException {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            try (InputStream in = new FileInputStream(f)) {
                byte[] buf = new byte[64 * 1024];
                int n;
                while ((n = in.read(buf)) != -1) md.update(buf, 0, n);
            }
            StringBuilder sb = new StringBuilder(64);
            for (byte b : md.digest()) sb.append(String.format(java.util.Locale.ROOT, "%02x", b & 0xff));
            return sb.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new IOException(e);
        }
    }

    static String hash(File f) throws IOException {
        String key = f.getAbsolutePath() + "|" + f.length() + "|" + f.lastModified();
        String h = HASHES.get(key);
        if (h == null) {
            h = sha256(f);
            HASHES.put(key, h);
        }
        return h;
    }

    static void writeAtomic(File target, byte[] data) throws IOException {
        LocalIo.writeAtomic(target, data);
    }

    static void writeAtomic(File target, String text) throws IOException {
        File parent = target.getParentFile();
        if (parent != null && !parent.isDirectory() && !parent.mkdirs()) throw new IOException("mkdirs");
        File tmp = new File(target.getPath() + ".tmp");
        try (FileOutputStream out = new FileOutputStream(tmp)) {
            out.write(text.getBytes(StandardCharsets.UTF_8));
            out.getFD().sync();
        }
        if (!tmp.renameTo(target)) throw new IOException("rename");
    }

    static byte[] readBytes(File f) throws IOException {
        if (f.length() > 16L * 1024 * 1024) throw new IOException("size");
        try (InputStream in = new FileInputStream(f)) {
            java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
            byte[] buf = new byte[16 * 1024];
            int n;
            while ((n = in.read(buf)) != -1) out.write(buf, 0, n);
            return out.toByteArray();
        }
    }

    static String read(File f) throws IOException {
        try (InputStream in = new FileInputStream(f)) {
            java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
            byte[] buf = new byte[16 * 1024];
            int n;
            while ((n = in.read(buf)) != -1) out.write(buf, 0, n);
            return new String(out.toByteArray(), StandardCharsets.UTF_8);
        }
    }

    static void copy(InputStream in, OutputStream out) throws IOException {
        byte[] buf = new byte[32 * 1024];
        int n;
        while ((n = in.read(buf)) != -1) out.write(buf, 0, n);
    }

    private static final long MAX_BMP_PIXELS = 9_000_000L;
    private static final int MAX_BMP_DIM = 8192;

    static float safeRatio(float r) {
        if (Float.isNaN(r) || Float.isInfinite(r) || r <= 0f) return 1.414f;
        return Math.max(0.02f, Math.min(50f, r));
    }

    static int[] fit(int width, float ratio) {
        float rr = safeRatio(ratio);
        int w = Math.max(1, width);
        long h = Math.max(1L, Math.round((double) w * rr));
        if (h > MAX_BMP_DIM || (long) w * h > MAX_BMP_PIXELS) {
            double k = Math.min((double) MAX_BMP_DIM / h, Math.sqrt((double) MAX_BMP_PIXELS / ((double) w * h)));
            w = Math.max(1, (int) Math.floor(w * k));
            h = Math.max(1L, Math.round((double) w * rr));
        }
        return new int[]{w, (int) Math.min(h, MAX_BMP_DIM)};
    }

    static void forget(File f) {
        if (f != null) PASSWORDS.remove(f.getAbsolutePath());
    }

    static void forgetAllPasswords() {
        PASSWORDS.clear();
    }

    static Bitmap obtain(int w, int h) {
        synchronized (POOL) {
            for (int i = 0; i < POOL.size(); i++) {
                Bitmap b = POOL.get(i);
                if (b.getWidth() == w && b.getHeight() == h) {
                    POOL.remove(i);
                    return b;
                }
            }
        }
        return Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
    }

    static void release(Bitmap b) {
        if (b == null || b.isRecycled() || !b.isMutable() || b.getConfig() != Bitmap.Config.ARGB_8888) return;
        synchronized (POOL) {
            long total = b.getByteCount();
            for (Bitmap x : POOL) {
                if (x == b) return;
                total += x.getByteCount();
            }
            while (total > POOL_LIMIT && !POOL.isEmpty()) total -= POOL.remove(0).getByteCount();
            if (total <= POOL_LIMIT) POOL.add(b);
        }
    }

    static void clearPool() {
        synchronized (POOL) {
            POOL.clear();
        }
    }
}
