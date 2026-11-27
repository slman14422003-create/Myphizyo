package com.ast2012a.clinicalmaster;

import android.content.ContentResolver;
import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.provider.DocumentsContract;
import android.provider.OpenableColumns;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;

/** On-device document library. Files are imported from the system file manager into private app storage. */
final class LocalFileStore {
    static final String DIR = "library";
    private static final int MAX_FOLDER_DEPTH = 6;
    private static final int MAX_FOLDER_FILES = 500;

    private LocalFileStore() {}

    static File dir(Context ctx) {
        File d = new File(ctx.getFilesDir(), DIR);
        if (!d.exists()) d.mkdirs();
        return d;
    }

    static File file(Context ctx, String name) {
        return new File(dir(ctx), name);
    }

    static List<LocalFile> list(Context ctx) {
        List<LocalFile> out = new ArrayList<>();
        File[] all = dir(ctx).listFiles();
        if (all == null) return out;
        for (File f : all) {
            if (f.isFile() && !f.getName().endsWith(".tmp")) out.add(new LocalFile(f));
        }
        return out;
    }

    static long totalSize(Context ctx) {
        long t = 0;
        for (LocalFile f : list(ctx)) t += f.size;
        return t;
    }

    static String sanitize(String name) {
        if (name == null) name = "";
        String n = name.replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]", "_").trim();
        while (n.startsWith(".")) n = n.substring(1);
        if (n.isEmpty()) n = "file";
        if (n.length() > 120) {
            int dot = n.lastIndexOf('.');
            String ext = dot > 0 && n.length() - dot <= 10 ? n.substring(dot) : "";
            n = n.substring(0, 120 - ext.length()) + ext;
        }
        return n;
    }

    static String uniqueName(Context ctx, String wanted) {
        String base = sanitize(wanted);
        File d = dir(ctx);
        if (!new File(d, base).exists()) return base;
        int dot = base.lastIndexOf('.');
        String stem = dot > 0 ? base.substring(0, dot) : base;
        String ext = dot > 0 ? base.substring(dot) : "";
        for (int i = 2; i < 10000; i++) {
            String cand = stem + " (" + i + ")" + ext;
            if (!new File(d, cand).exists()) return cand;
        }
        return System.currentTimeMillis() + ext;
    }

    static String displayName(Context ctx, Uri uri) {
        try (Cursor c = ctx.getContentResolver().query(uri, new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (c != null && c.moveToFirst()) {
                String n = c.getString(0);
                if (n != null && !n.isEmpty()) return n;
            }
        } catch (Exception ignored) {
        }
        String p = uri.getLastPathSegment();
        return p == null ? "file" : p.substring(p.lastIndexOf('/') + 1);
    }

    /** Copies one document into the library under a unique name. Returns the stored name. */
    static String importUri(Context ctx, Uri uri, String wantedName) throws IOException {
        String name = uniqueName(ctx, wantedName != null ? wantedName : displayName(ctx, uri));
        File target = file(ctx, name);
        File tmp = new File(target.getParentFile(), name + ".tmp");
        try (InputStream in = ctx.getContentResolver().openInputStream(uri)) {
            if (in == null) throw new IOException("no stream");
            try (FileOutputStream out = new FileOutputStream(tmp)) {
                byte[] buf = new byte[64 * 1024];
                int n;
                while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
                out.flush();
            }
        } catch (IOException e) {
            tmp.delete();
            throw e;
        }
        if (!tmp.renameTo(target)) {
            tmp.delete();
            throw new IOException("rename failed");
        }
        return name;
    }

    /** Imports every file under a picked folder (recursive, capped). Returns the number imported. */
    static int importTree(Context ctx, Uri treeUri) {
        String rootId = DocumentsContract.getTreeDocumentId(treeUri);
        int[] count = {0};
        walk(ctx, treeUri, rootId, 0, count);
        return count[0];
    }

    private static void walk(Context ctx, Uri tree, String parentId, int depth, int[] count) {
        if (depth > MAX_FOLDER_DEPTH) return;
        ContentResolver cr = ctx.getContentResolver();
        Uri children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, parentId);
        List<String[]> items = new ArrayList<>();
        try (Cursor c = cr.query(children, new String[]{
                DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                DocumentsContract.Document.COLUMN_MIME_TYPE}, null, null, null)) {
            if (c == null) return;
            while (c.moveToNext()) items.add(new String[]{c.getString(0), c.getString(1), c.getString(2)});
        } catch (Exception e) {
            return;
        }
        for (String[] it : items) {
            if (count[0] >= MAX_FOLDER_FILES) return;
            if (DocumentsContract.Document.MIME_TYPE_DIR.equals(it[2])) {
                walk(ctx, tree, it[0], depth + 1, count);
            } else {
                try {
                    Uri doc = DocumentsContract.buildDocumentUriUsingTree(tree, it[0]);
                    importUri(ctx, doc, it[1]);
                    count[0]++;
                } catch (Exception ignored) {
                }
            }
        }
    }

    static boolean delete(Context ctx, String name) {
        return file(ctx, name).delete();
    }

    /** Returns null when renamed, or a reason code: "exists" / "invalid" / "failed". */
    static String rename(Context ctx, String from, String to) {
        String clean = sanitize(to);
        if (clean.isEmpty()) return "invalid";
        if (clean.equals(from)) return null;
        File dst = file(ctx, clean);
        if (dst.exists()) return "exists";
        return file(ctx, from).renameTo(dst) ? null : "failed";
    }

    static void exportTo(Context ctx, String name, Uri dest) throws IOException {
        try (InputStream in = new java.io.FileInputStream(file(ctx, name));
             OutputStream out = ctx.getContentResolver().openOutputStream(dest)) {
            if (out == null) throw new IOException("no stream");
            byte[] buf = new byte[64 * 1024];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            out.flush();
        }
    }
}
