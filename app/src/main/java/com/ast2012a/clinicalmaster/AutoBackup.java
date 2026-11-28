package com.ast2012a.clinicalmaster;

import android.content.Context;
import android.os.Environment;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Locale;

final class AutoBackup {
    private static final int KEEP = 7;

    private static File internalDir(Context c) {
        return new File(c.getFilesDir(), "auto_backup");
    }

    private static File publicDir() {
        return new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS), "Myphizyo");
    }

    static void runDaily(Context c) {
        Context app = c.getApplicationContext();
        new Thread(() -> {
            try {
                File dir = StorageAccess.granted(app) ? publicDir() : internalDir(app);
                dir.mkdirs();
                String day = new SimpleDateFormat("yyyyMMdd", Locale.US).format(new Date());
                File target = new File(dir, "auto_" + day + ".zip");
                if (target.exists() || !BackupManager.exportData(app, target)) return;
                List<File> all = in(dir);
                for (int i = KEEP; i < all.size(); i++) all.get(i).delete();
            } catch (Exception ignored) {
            }
        }).start();
    }

    private static List<File> in(File dir) {
        File[] f = dir.listFiles((d, n) -> n.startsWith("auto_") && n.endsWith(".zip"));
        List<File> out = new ArrayList<>();
        if (f != null) out.addAll(Arrays.asList(f));
        Collections.sort(out, (a, b) -> b.getName().compareTo(a.getName()));
        return out;
    }

    static List<File> list(Context c) {
        List<File> out = in(internalDir(c));
        if (StorageAccess.granted(c)) out.addAll(in(publicDir()));
        Collections.sort(out, (a, b) -> b.getName().compareTo(a.getName()));
        return out;
    }
}
