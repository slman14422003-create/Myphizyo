package com.ast2012a.clinicalmaster;

import android.content.Context;

import java.io.File;

final class TempCleanup {
    private static final long MAX_AGE_MS = 30L * 60 * 1000;

    private TempCleanup() {
    }

    static void run(Context c) {
        try {
            wipe(new File(c.getCacheDir(), "backup_share"), 0);
            String[] shared = {"reports", "pdf_export", "cloud_files"};
            for (String d : shared) wipe(new File(c.getCacheDir(), d), MAX_AGE_MS);
            deleteTree(new File(c.getCacheDir(), "restore_stage"));
            deleteTree(new File(c.getFilesDir(), "restore_stage"));
            File lib = new File(c.getFilesDir(), LocalFileStore.DIR);
            File old = new File(c.getFilesDir(), "library_old");
            if (old.exists()) {
                String[] kids = lib.list();
                if (!lib.exists() || kids == null || kids.length == 0) {
                    deleteTree(lib);
                    old.renameTo(lib);
                } else {
                    deleteTree(old);
                }
            }
            LocalFileStore.purgeLinks(c);
        } catch (Throwable ignored) {
        }
    }

    private static void wipe(File dir, long maxAge) {
        File[] files = dir.listFiles();
        if (files == null) return;
        long now = System.currentTimeMillis();
        for (File f : files) {
            if (maxAge == 0 || now - f.lastModified() > maxAge) deleteTree(f);
        }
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
