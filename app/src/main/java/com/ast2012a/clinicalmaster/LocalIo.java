package com.ast2012a.clinicalmaster;

import android.content.Context;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;

final class LocalIo {
    private LocalIo() {}

    /** Writes to a temp file, syncs it, then swaps it in so a crash never leaves a half-written file. */
    static void writeAtomic(File target, byte[] data) throws IOException {
        File dir = target.getParentFile();
        if (dir != null && !dir.exists()) dir.mkdirs();
        File tmp = new File(dir, target.getName() + ".tmp");
        try (FileOutputStream out = new FileOutputStream(tmp)) {
            out.write(data);
            out.flush();
            out.getFD().sync();
        }
        if (!tmp.renameTo(target)) {
            if (target.exists() && !target.delete()) throw new IOException("replace failed");
            if (!tmp.renameTo(target)) throw new IOException("rename failed");
        }
    }

    static void writeAtomic(Context ctx, String name, byte[] data) throws IOException {
        writeAtomic(new File(ctx.getFilesDir(), name), data);
    }
}
