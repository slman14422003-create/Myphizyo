package com.ast2012a.clinicalmaster;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONTokener;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

final class BackupManager {
    private static final String DATA = "data/";
    private static final String LIB = "library/";
    private static final String CLIPS = "clips/";
    private static final String MEDIA = "media/";
    private static final String MARKER = "myphizyo.marker";
    private static final long MAX_DATA_BYTES = 32L * 1024 * 1024;
    private static final long MAX_LIB_FILE_BYTES = 512L * 1024 * 1024;
    private static final long MAX_TOTAL_BYTES = 2L * 1024 * 1024 * 1024;
    private static final int MAX_ENTRIES = 5000;

    private BackupManager() {}

    private static String[] dataFiles() {
        return new String[]{PatientManager.FILE, TreatmentProgramManager.FILE, DataManager.CUSTOM_FILE, NotesActivity.FILE,
                BookStore.FILE, BookStore.SHELVES, SearchSynonyms.FILE, SearchUsage.FILE, PatientSheets.FILE, ReadingLog.FILE};
    }

    private static void export(Context ctx, OutputStream raw) throws IOException {
        try (ZipOutputStream zip = new ZipOutputStream(raw)) {
            zip.putNextEntry(new ZipEntry(MARKER));
            zip.write(new byte[]{1});
            zip.closeEntry();
            for (String name : dataFiles()) {
                byte[] bytes = LocalIo.read(ctx, name);
                if (bytes != null) addBytes(zip, DATA + name, bytes);
            }
            for (LocalFile lf : LocalFileStore.list(ctx)) {
                File f = LocalFileStore.file(ctx, lf.name);
                if (!LocalFileStore.isLink(f)) addFile(zip, LIB + lf.name, f);
            }
            addReferenced(ctx, zip, CLIPS, NoteMedia.CLIPS);
            addReferenced(ctx, zip, MEDIA, NoteMedia.IMAGES);
            zip.finish();
        }
        AutoBackup.markBackup(ctx);
    }

    private static void addReferenced(Context ctx, ZipOutputStream zip, String prefix, String dir) throws IOException {
        for (String name : NoteMedia.referenced(ctx, dir)) {
            File f = NoteMedia.file(ctx, dir, name);
            if (!f.isFile()) continue;
            if (NoteMedia.IMAGES.equals(dir)) {
                byte[] bytes;
                try {
                    bytes = NoteMedia.plain(f);
                } catch (IOException e) {
                    DiagLog.crumb("backup skipped unreadable image");
                    continue;
                }
                addBytes(zip, prefix + f.getName(), bytes);
            } else {
                addFile(zip, prefix + f.getName(), f);
            }
        }
    }

    static void exportEncrypted(Context ctx, OutputStream raw, char[] password) throws IOException {
        if (password == null || password.length == 0) throw new IOException("password");
        export(ctx, BackupCrypto.encrypt(raw, password));
    }

    static boolean exportData(Context ctx, File target, char[] password) throws IOException {
        if (password == null || password.length == 0) return false;
        File tmp = new File(target.getPath() + ".tmp");
        int count = 0;
        FileOutputStream fos = new FileOutputStream(tmp);
        OutputStream enc;
        try {
            enc = BackupCrypto.encrypt(fos, password);
        } catch (IOException e) {
            fos.close();
            tmp.delete();
            throw e;
        }
        try (ZipOutputStream zip = new ZipOutputStream(enc)) {
            zip.putNextEntry(new ZipEntry(MARKER));
            zip.write(1);
            zip.closeEntry();
            for (String name : dataFiles()) {
                byte[] bytes = LocalIo.read(ctx, name);
                if (bytes != null) {
                    addBytes(zip, DATA + name, bytes);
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

    private static void addBytes(ZipOutputStream zip, String entry, byte[] bytes) throws IOException {
        zip.putNextEntry(new ZipEntry(entry));
        zip.write(bytes);
        zip.closeEntry();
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
        SearchUsage.reload();
        SearchSynonyms.invalidate();
    }

    private static void restorePlain(Context ctx, InputStream raw) throws IOException {
        List<String> dataNames = new ArrayList<>();
        List<byte[]> dataBytes = new ArrayList<>();
        File stage = new File(ctx.getFilesDir(), "restore_stage");
        deleteTree(stage);
        stage.mkdirs();
        File extra = new File(ctx.getFilesDir(), "restore_extra");
        deleteTree(extra);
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
                } else if (n.startsWith(LIB) || n.startsWith(CLIPS) || n.startsWith(MEDIA)) {
                    File dir = n.startsWith(LIB) ? stage
                            : new File(extra, n.startsWith(CLIPS) ? NoteMedia.CLIPS : NoteMedia.IMAGES);
                    String name = n.substring(n.indexOf('/') + 1);
                    if (name.isEmpty() || name.contains("/") || name.contains("\\") || name.contains("..")
                            || name.startsWith(".") || name.endsWith(".tmp")) continue;
                    dir.mkdirs();
                    long written = 0;
                    try (FileOutputStream fos = new FileOutputStream(new File(dir, name))) {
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
        } catch (IOException | RuntimeException ex) {
            deleteTree(stage);
            deleteTree(extra);
            throw ex;
        }
        if (!marker) {
            deleteTree(stage);
            throw new IOException("invalid");
        }
        for (byte[] b : dataBytes) {
            if (!isJsonArray(b)) {
                deleteTree(stage);
                throw new IOException("invalid");
            }
        }
        String[] staged = stage.list();
        boolean swapLibrary = staged != null && staged.length > 0;
        List<byte[]> previous = new ArrayList<>();
        for (String name : dataNames) {
            byte[] old;
            try {
                old = LocalIo.read(ctx, name);
            } catch (IOException ex) {
                old = null;
            }
            previous.add(old);
        }
        File lib = LocalFileStore.dir(ctx);
        File libOld = new File(ctx.getFilesDir(), "library_old");
        deleteTree(libOld);
        int written = 0;
        boolean swapped = false;
        try {
            for (int i = 0; i < dataNames.size(); i++) {
                LocalIo.writeAtomic(ctx, dataNames.get(i), dataBytes.get(i));
                written++;
            }
            if (swapLibrary) {
                if (lib.exists() && !lib.renameTo(libOld)) throw new IOException("move failed");
                swapped = true;
                if (!stage.renameTo(lib)) throw new IOException("move failed");
            }
            merge(ctx, extra, NoteMedia.CLIPS);
            merge(ctx, extra, NoteMedia.IMAGES);
        } catch (IOException | RuntimeException ex) {
            if (swapped && libOld.exists()) {
                deleteTree(lib);
                libOld.renameTo(lib);
            }
            for (int i = 0; i < written; i++) {
                try {
                    byte[] old = previous.get(i);
                    if (old == null) new File(ctx.getFilesDir(), dataNames.get(i)).delete();
                    else LocalIo.writeAtomic(ctx, dataNames.get(i), old);
                } catch (IOException ignored) {
                }
            }
            deleteTree(stage);
            deleteTree(extra);
            throw ex;
        }
        deleteTree(libOld);
        deleteTree(stage);
        deleteTree(extra);
        NoteMedia.sealAll(ctx);
        NoteReminders.rescheduleAll(ctx);
    }

    private static void merge(Context ctx, File extra, String dir) throws IOException {
        File[] files = new File(extra, dir).listFiles();
        if (files == null) return;
        File target = new File(ctx.getFilesDir(), dir);
        target.mkdirs();
        for (File f : files) {
            if (!f.renameTo(new File(target, f.getName()))) throw new IOException("move failed");
        }
    }

    private static boolean isJsonArray(byte[] bytes) {
        try {
            return new JSONTokener(new String(bytes, StandardCharsets.UTF_8)).nextValue() instanceof JSONArray;
        } catch (JSONException e) {
            return false;
        }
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
        if (LocalFileStore.isLink(f)) {
            f.delete();
            return;
        }
        File[] kids = f.listFiles();
        if (kids != null) for (File k : kids) deleteTree(k);
        f.delete();
    }
}
