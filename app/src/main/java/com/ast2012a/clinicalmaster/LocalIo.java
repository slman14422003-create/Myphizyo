package com.ast2012a.clinicalmaster;

import android.content.Context;
import android.system.ErrnoException;
import android.system.Os;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;

final class LocalIo {
    private LocalIo() {}

    /** Decrypted copy of each protected file, valid while the file's length and modified time are unchanged. */
    private static final class Cached {
        final long stamp;
        final long length;
        final byte[] plain;

        Cached(long stamp, long length, byte[] plain) {
            this.stamp = stamp;
            this.length = length;
            this.plain = plain;
        }
    }

    private static final java.util.HashMap<String, Cached> CACHE = new java.util.HashMap<>();

    private static synchronized Cached cached(String key) {
        return CACHE.get(key);
    }

    private static synchronized void remember(String key, File f, byte[] plain) {
        CACHE.put(key, new Cached(f.lastModified(), f.length(), plain));
    }

    static boolean isProtected(String name) {
        return PatientManager.FILE.equals(name)
                || TreatmentProgramManager.FILE.equals(name)
                || DataManager.CUSTOM_FILE.equals(name)
                || PatientSheets.FILE.equals(name)
                || NotesActivity.FILE.equals(name)
                || ResearchStore.SAVED.equals(name)
                || ResearchStore.FILES.equals(name)
                || ResearchStore.CHATS.equals(name)
                || SearchUsage.FILE.equals(name);
    }

    static void writeAtomic(File target, byte[] data) throws IOException {
        File dir = target.getParentFile();
        if (dir != null && !dir.exists()) dir.mkdirs();
        File tmp = new File(dir, target.getName() + ".tmp");
        try (FileOutputStream out = new FileOutputStream(tmp)) {
            out.write(data);
            out.flush();
            out.getFD().sync();
        }
        try {
            Os.rename(tmp.getPath(), target.getPath());
        } catch (ErrnoException e) {
            tmp.delete();
            throw new IOException("rename failed", e);
        }
    }

    static void writeAtomic(Context ctx, String name, byte[] data) throws IOException {
        boolean prot = isProtected(name);
        byte[] out = prot ? SecureStore.seal(data) : data;
        File target = new File(ctx.getFilesDir(), name);
        writeAtomic(target, out);
        if (prot) remember(target.getPath(), target, data.clone());
    }

    static byte[] read(Context ctx, String name) throws IOException {
        File f = new File(ctx.getFilesDir(), name);
        if (!f.isFile()) return null;
        boolean prot = isProtected(name);
        if (prot) {
            Cached c = cached(f.getPath());
            if (c != null && c.stamp == f.lastModified() && c.length == f.length()) return c.plain.clone();
        }
        byte[] raw = readAll(f);
        if (!prot) return raw;
        if (!SecureStore.isSealed(raw)) {
            try {
                writeAtomic(f, SecureStore.seal(raw));
            } catch (IOException ignored) {
            }
            return raw;
        }
        try {
            byte[] plain = SecureStore.open(raw);
            remember(f.getPath(), f, plain.clone());
            return plain;
        } catch (IOException e) {
            keepUnreadable(f, raw);
            throw e;
        }
    }

    private static void keepUnreadable(File f, byte[] raw) {
        File keep = new File(f.getParentFile(), f.getName() + ".unreadable");
        if (keep.exists()) return;
        try {
            writeAtomic(keep, raw);
        } catch (IOException ignored) {
        }
    }

    private static byte[] readAll(File f) throws IOException {
        try (FileInputStream in = new FileInputStream(f)) {
            ByteArrayOutputStream bo = new ByteArrayOutputStream((int) Math.max(16, Math.min(f.length(), 1 << 26)));
            byte[] buf = new byte[16 * 1024];
            int n;
            while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
            return bo.toByteArray();
        }
    }
}
