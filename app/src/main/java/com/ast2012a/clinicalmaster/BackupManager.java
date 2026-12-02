package com.ast2012a.clinicalmaster;

import android.content.Context;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

final class BackupManager {
    private static final String DATA = "data/";
    private static final String LIB = "library/";
    private static final String MARKER = "myphizyo.marker";
    private static final long MAX_DATA_BYTES = 32L * 1024 * 1024;
    private static final long MAX_LIB_FILE_BYTES = 512L * 1024 * 1024;
    private static final long MAX_TOTAL_BYTES = 2L * 1024 * 1024 * 1024;
    private static final int MAX_ENTRIES = 5000;

    private BackupManager() {}

    private static String[] dataFiles() {
        return new String[]{PatientManager.FILE, TreatmentProgramManager.FILE, DataManager.CUSTOM_FILE};
    }

    static void export(Context ctx, OutputStream raw) throws IOException {
        try (ZipOutputStream zip = new ZipOutputStream(raw)) {
            zip.putNextEntry(new ZipEntry(MARKER));
            zip.write(new byte[]{1});
            zip.closeEntry();
            for (String name : dataFiles()) {
                File f = new File(ctx.getFilesDir(), name);
                if (f.isFile()) addFile(zip, DATA + name, f);
            }
            for (LocalFile lf : LocalFileStore.list(ctx)) {
                if (!LocalFileStore.isLink(LocalFileStore.file(ctx, lf.name))) addFile(zip, LIB + lf.name, LocalFileStore.file(ctx, lf.name));
            }
            zip.finish();
        }
        AutoBackup.markBackup(ctx);
    }

    static void exportEncrypted(Context ctx, OutputStream raw, char[] password) throws IOException {
        if (password == null || password.length == 0) {
            export(ctx, raw);
            return;
        }
        export(ctx, BackupCrypto.encrypt(raw, password));
    }

    static boolean exportData(Context ctx, File target) throws IOException {
        File tmp = new File(target.getPath() + ".tmp");
        int count = 0;
        try (ZipOutputStream zip = new ZipOutputStream(new java.io.FileOutputStream(tmp))) {
            zip.putNextEntry(new ZipEntry(MARKER));
            zip.write(1);
            zip.closeEntry();
            for (String name : dataFiles()) {
                File f = new File(ctx.getFilesDir(), name);
                if (f.isFile()) {
                    addFile(zip, DATA + name, f);
                    count++;
                }
            }
        }
        if (count > 0 && tmp.renameTo(target)) {
            AutoBackup.markBackup(ctx);
            return true;
        }
        tmp.delete();
        return false;
    }

    private static void addFile(ZipOutputStream zip, String entry, File f) throws IOException {
        zip.putNextEntry(new ZipEntry(entry));
        try (InputStream in = new FileInputStream(f)) {
            byte[] buf = new byte[64 * 1024];
            int n;
            while ((n = in.read(buf)) > 0) zip.write(buf, 0, n);
        }
        zip.closeEntry();
    }

    static void restore(Context ctx, InputStream raw) throws IOException {
        restore(ctx, raw, null);
    }

    static void restore(Context ctx, InputStream raw, char[] password) throws IOException {
        java.io.BufferedInputStream bis = new java.io.BufferedInputStream(raw);
        bis.mark(16);
        byte[] head = new byte[BackupCrypto.MAGIC.length];
        int got = 0;
        while (got < head.length) {
            int r = bis.read(head, got, head.length - got);
            if (r < 0) break;
            got += r;
        }
        bis.reset();
        InputStream source = bis;
        if (BackupCrypto.hasMagic(head, got)) {
            if (password == null || password.length == 0) throw new IOException("encrypted");
            source = BackupCrypto.decrypt(bis, password);
        }
        restorePlain(ctx, source);
    }

    private static void restorePlain(Context ctx, InputStream raw) throws IOException {
        List<String> dataNames = new ArrayList<>();
        List<byte[]> dataBytes = new ArrayList<>();
        File stage = new File(ctx.getCacheDir(), "restore_stage");
        deleteTree(stage);
        stage.mkdirs();
        boolean marker = false;
        long total = 0;
        int entries = 0;
        try (ZipInputStream zip = new ZipInputStream(raw)) {
            ZipEntry e;
            while ((e = zip.getNextEntry()) != null) {
                if (++entries > MAX_ENTRIES) throw tooBig(stage);
                String n = e.getName();
                if (e.isDirectory()) continue;
                if (MARKER.equals(n)) {
                    marker = true;
                } else if (n.startsWith(DATA)) {
                    String name = n.substring(DATA.length());
                    if (!isAllowedData(name)) continue;
                    byte[] bytes = readAll(zip, MAX_DATA_BYTES);
                    if (bytes == null) throw tooBig(stage);
                    total += bytes.length;
                    if (total > MAX_TOTAL_BYTES) throw tooBig(stage);
                    dataNames.add(name);
                    dataBytes.add(bytes);
                } else if (n.startsWith(LIB)) {
                    String name = n.substring(LIB.length());
                    if (name.isEmpty() || name.contains("/") || name.contains("\\") || name.contains("..")) continue;
                    File out = new File(stage, name);
                    long written = 0;
                    try (java.io.FileOutputStream fos = new java.io.FileOutputStream(out)) {
                        byte[] buf = new byte[64 * 1024];
                        int c;
                        while ((c = zip.read(buf)) > 0) {
                            written += c;
                            total += c;
                            if (written > MAX_LIB_FILE_BYTES || total > MAX_TOTAL_BYTES) throw tooBig(stage);
                            fos.write(buf, 0, c);
                        }
                    }
                }
            }
        }
        if (!marker) {
            deleteTree(stage);
            throw new IOException("invalid");
        }
        for (int i = 0; i < dataNames.size(); i++) {
            LocalIo.writeAtomic(ctx, dataNames.get(i), dataBytes.get(i));
        }
        File lib = LocalFileStore.dir(ctx);
        File[] old = lib.listFiles();
        if (old != null && stage.list().length > 0) for (File f : old) if (!LocalFileStore.isLink(f)) f.delete();
        File[] staged = stage.listFiles();
        if (staged != null) {
            for (File f : staged) {
                if (!f.renameTo(new File(lib, f.getName()))) {
                    throw new IOException("move failed");
                }
            }
        }
        deleteTree(stage);
    }

    private static boolean isAllowedData(String name) {
        for (String n : dataFiles()) if (n.equals(name)) return true;
        return false;
    }

    private static IOException tooBig(File stage) {
        deleteTree(stage);
        return new IOException("invalid");
    }

    private static byte[] readAll(InputStream in, long limit) throws IOException {
        ByteArrayOutputStream bo = new ByteArrayOutputStream();
        byte[] buf = new byte[16 * 1024];
        int n;
        long sum = 0;
        while ((n = in.read(buf)) > 0) {
            sum += n;
            if (sum > limit) return null;
            bo.write(buf, 0, n);
        }
        return bo.toByteArray();
    }

    private static void deleteTree(File f) {
        if (f == null || !f.exists()) return;
        File[] kids = f.listFiles();
        if (kids != null) for (File k : kids) deleteTree(k);
        f.delete();
    }
}
