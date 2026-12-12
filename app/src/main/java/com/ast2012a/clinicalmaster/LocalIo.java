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

    static boolean isProtected(String name) {
        return PatientManager.FILE.equals(name)
                || TreatmentProgramManager.FILE.equals(name)
                || DataManager.CUSTOM_FILE.equals(name);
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
        byte[] out = isProtected(name) ? SecureStore.seal(data) : data;
        writeAtomic(new File(ctx.getFilesDir(), name), out);
    }

    static byte[] read(Context ctx, String name) throws IOException {
        File f = new File(ctx.getFilesDir(), name);
        if (!f.isFile()) return null;
        byte[] raw = readAll(f);
        if (!isProtected(name)) return raw;
        if (!SecureStore.isSealed(raw)) {
            try {
                writeAtomic(f, SecureStore.seal(raw));
            } catch (IOException ignored) {
            }
            return raw;
        }
        try {
            return SecureStore.open(raw);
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
