package com.ast2012a.clinicalmaster;

import android.content.ContentResolver;
import android.content.Context;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.net.Uri;
import android.provider.DocumentsContract;
import android.util.Base64;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Locale;

final class AutoBackup {
    private static final int KEEP = 7;
    private static final String PREFS = "auto_backup_prefs";
    private static final String KEY_ENABLED = "enabled";
    private static final String KEY_PW = "pw_sealed";

    private static SharedPreferences prefs(Context c) {
        return c.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    static boolean isEnabled(Context c) {
        return prefs(c).getBoolean(KEY_ENABLED, false) && hasPassword(c);
    }

    static void setEnabled(Context c, boolean on) {
        prefs(c).edit().putBoolean(KEY_ENABLED, on).apply();
    }

    static boolean hasPassword(Context c) {
        return prefs(c).getString(KEY_PW, null) != null;
    }

    static boolean setPassword(Context c, char[] pw) {
        SharedPreferences.Editor e = prefs(c).edit();
        if (pw == null || pw.length == 0) {
            e.remove(KEY_PW).apply();
            return true;
        }
        byte[] utf = new String(pw).getBytes(StandardCharsets.UTF_8);
        Arrays.fill(pw, '\0');
        try {
            e.putString(KEY_PW, Base64.encodeToString(SecureStore.seal(utf), Base64.NO_WRAP)).apply();
            return true;
        } catch (java.io.IOException ex) {
            return false;
        } finally {
            Arrays.fill(utf, (byte) 0);
        }
    }

    private static char[] password(Context c) {
        String s = prefs(c).getString(KEY_PW, null);
        if (s == null) return null;
        try {
            byte[] b = SecureStore.open(Base64.decode(s, Base64.NO_WRAP));
            char[] out = new String(b, StandardCharsets.UTF_8).toCharArray();
            Arrays.fill(b, (byte) 0);
            return out;
        } catch (Exception e) {
            return null;
        }
    }

    private static final String KEY_LAST = "last_backup_at";

    static long lastBackup(Context c) {
        return prefs(c).getLong(KEY_LAST, 0L);
    }

    static void markBackup(Context c) {
        prefs(c).edit().putLong(KEY_LAST, System.currentTimeMillis()).apply();
    }

    private static final String KEY_TREE = "tree_uri";

    static Uri treeUri(Context c) {
        String s = prefs(c).getString(KEY_TREE, null);
        return s == null ? null : Uri.parse(s);
    }

    static void setTree(Context c, Uri uri) {
        prefs(c).edit().putString(KEY_TREE, uri == null ? null : uri.toString()).apply();
    }

    static String treeLabel(Context c) {
        Uri t = treeUri(c);
        if (t == null) return null;
        try {
            String id = DocumentsContract.getTreeDocumentId(t);
            int i = id.indexOf(':');
            String path = i >= 0 ? id.substring(i + 1) : id;
            return path.isEmpty() ? "/" : path;
        } catch (Exception e) {
            return t.getLastPathSegment();
        }
    }

    private static boolean runToTree(Context app, Uri tree, String name) {
        char[] pw = password(app);
        if (pw == null) return false;
        try {
            ContentResolver cr = app.getContentResolver();
            String rootId = DocumentsContract.getTreeDocumentId(tree);
            Uri root = DocumentsContract.buildDocumentUriUsingTree(tree, rootId);
            Uri children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, rootId);
            List<String[]> found = new ArrayList<>();
            try (Cursor q = cr.query(children, new String[]{DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                    DocumentsContract.Document.COLUMN_DISPLAY_NAME}, null, null, null)) {
                if (q != null) while (q.moveToNext()) {
                    String n = q.getString(1);
                    if (n != null && n.startsWith("auto_") && n.endsWith(".zip")) found.add(new String[]{q.getString(0), n});
                }
            }
            for (String[] f : found) if (f[1].equals(name)) return true;
            Uri doc = DocumentsContract.createDocument(cr, root, "application/zip", name);
            if (doc == null) return false;
            try (java.io.OutputStream os = cr.openOutputStream(doc)) {
                if (os == null) return false;
                BackupManager.exportEncrypted(app, os, pw);
            }
            found.add(new String[]{DocumentsContract.getDocumentId(doc), name});
            Collections.sort(found, (a, b) -> b[1].compareTo(a[1]));
            for (int i = KEEP; i < found.size(); i++) {
                try {
                    DocumentsContract.deleteDocument(cr, DocumentsContract.buildDocumentUriUsingTree(tree, found.get(i)[0]));
                } catch (Exception ignored) {
                }
            }
            return true;
        } catch (Exception e) {
            return false;
        } finally {
            Arrays.fill(pw, '\0');
        }
    }

    static File createShareFile(Context c, char[] password) throws java.io.IOException {
        File dir = new File(c.getCacheDir(), "backup_share");
        dir.mkdirs();
        File[] old = dir.listFiles();
        if (old != null) for (File f : old) f.delete();
        File out = new File(dir, "my_phizyo_backup_" + new SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(new Date()) + ".zip");
        try (java.io.FileOutputStream os = new java.io.FileOutputStream(out)) {
            BackupManager.exportEncrypted(c, os, password);
        } catch (java.io.IOException | RuntimeException e) {
            out.delete();
            throw e;
        }
        return out;
    }

    private static File internalDir(Context c) {
        return new File(c.getFilesDir(), "auto_backup");
    }

    static void runDaily(Context c) {
        if (!isEnabled(c)) return;
        final Context app = c.getApplicationContext();
        if (!OnboardingActivity.isDone(app)) return;
        if (AppLock.isLocked(app)) return;
        new Thread(() -> {
            try {
                String day = new SimpleDateFormat("yyyyMMdd", Locale.US).format(new Date());
                Uri tree = treeUri(app);
                if (tree != null && runToTree(app, tree, "auto_" + day + ".zip")) return;
                File dir = internalDir(app);
                dir.mkdirs();
                File target = new File(dir, "auto_" + day + ".zip");
                if (target.exists()) return;
                char[] pw = password(app);
                if (pw == null) return;
                try {
                    if (!BackupManager.exportData(app, target, pw)) return;
                } finally {
                    Arrays.fill(pw, '\0');
                }
                List<File> all = in(dir);
                for (int i = KEEP; i < all.size(); i++) all.get(i).delete();
            } catch (Throwable ignored) {
            }
        }, "auto-backup").start();
    }

    private static List<File> in(File dir) {
        File[] f = dir.listFiles((d, n) -> n.startsWith("auto_") && n.endsWith(".zip"));
        List<File> out = new ArrayList<>();
        if (f != null) out.addAll(Arrays.asList(f));
        Collections.sort(out, (a, b) -> b.getName().compareTo(a.getName()));
        return out;
    }

    static List<File> list(Context c) {
        return in(internalDir(c));
    }
}
