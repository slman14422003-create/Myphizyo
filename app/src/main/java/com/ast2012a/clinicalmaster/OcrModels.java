package com.ast2012a.clinicalmaster;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;

final class OcrModels {
    private static final String BASE = "https://huggingface.co/lm-kit/tessdata-best/resolve/75169ec3b1830a3e7e80cfa25bd88c5c2dfb4cf4/";

    private static final String MIRROR = "https://hf-mirror.com/lm-kit/tessdata-best/resolve/75169ec3b1830a3e7e80cfa25bd88c5c2dfb4cf4/";

    private static final String[] LANGS = {"ara", "fas", "tur", "eng"};
    private static final String[] SHA = {
            "ab9d157d8e38ca00e7e39c7d5363a5239e053f5b0dbdb3167dde9d8124335896",
            "99e420969b5ddd2cb135b416316a7ed417c59c4faf9e0d28941348f6448114df",
            "e0c3338dc17503dc7d335a507c9ae01b2b46cfd07561171e1e1ac55d85e8e438",
            "8280aed0782fe27257a68ea10fe7ef324ca0f8d85bd2fd145d1c2b560bcb66ba"
    };
    static final long APPROX_TOTAL = 38_800_000L;

    enum Error {NONE, NETWORK, CHECKSUM, SPACE}

    interface Listener {
        void onChanged();
    }

    private static final Handler UI = new Handler(Looper.getMainLooper());
    private static volatile Listener listener;
    private static volatile boolean running;
    private static volatile boolean cancel;
    private static volatile HttpURLConnection active;
    private static volatile long done;
    private static volatile Error error = Error.NONE;

    private OcrModels() {
    }

    static File root(Context c) {
        return new File(c.getFilesDir(), "tesseract");
    }

    private static File dir(Context c) {
        return new File(root(c), "tessdata");
    }

    static boolean installed(Context c) {
        for (String l : LANGS) {
            File f = new File(dir(c), l + ".traineddata");
            if (!f.isFile() || f.length() == 0) return false;
        }
        return true;
    }

    static long installedBytes(Context c) {
        long n = 0;
        for (String l : LANGS) n += new File(dir(c), l + ".traineddata").length();
        return n;
    }

    static boolean running() {
        return running;
    }

    static long done() {
        return done;
    }

    static Error error() {
        return error;
    }

    static void setListener(Listener l) {
        listener = l;
    }

    static void cancel() {
        cancel = true;
        final HttpURLConnection c = active;
        if (c != null) {
            new Thread(() -> {
                try {
                    c.disconnect();
                } catch (Throwable ignored) {
                }
            }, "ocr-cancel").start();
        }
        changed();
    }

    static void delete(Context c) {
        if (running) return;
        File[] all = dir(c).listFiles();
        if (all != null) for (File f : all) if (!f.delete()) f.deleteOnExit();
        error = Error.NONE;
        done = 0;
        changed();
    }

    static synchronized void start(Context context) {
        if (running || installed(context)) return;
        Context app = context.getApplicationContext();
        running = true;
        cancel = false;
        error = Error.NONE;
        new Thread(() -> run(app), "ocr-download").start();
        changed();
    }

    private static void changed() {
        UI.post(() -> {
            Listener l = listener;
            if (l != null) l.onChanged();
        });
    }

    private static void run(Context c) {
        try {
            File dir = dir(c);
            if (!dir.isDirectory() && !dir.mkdirs()) throw new IOException("mkdirs");
            if (dir.getUsableSpace() < APPROX_TOTAL * 2) {
                error = Error.SPACE;
                return;
            }
            long base = 0;
            for (int i = 0; i < LANGS.length && !cancel; i++) {
                File target = new File(dir, LANGS[i] + ".traineddata");
                if (!target.isFile()) {
                    File part = new File(dir, LANGS[i] + ".part");
                    download(LANGS[i], part, base);
                    if (cancel) break;
                    if (!SHA[i].equals(PdfDocs.sha256(part))) {
                        if (!part.delete()) part.deleteOnExit();
                        error = Error.CHECKSUM;
                        return;
                    }
                    if (!part.renameTo(target)) throw new IOException("rename");
                }
                base += target.length();
                done = base;
                changed();
            }
        } catch (Throwable t) {
            if (!cancel) error = Error.NETWORK;
        } finally {
            running = false;
            changed();
        }
    }

    private static void download(String lang, File part, long base) throws IOException {
        String[] bases = {BASE, BASE, MIRROR, MIRROR};
        IOException last = null;
        for (int attempt = 0; attempt < bases.length && !cancel; attempt++) {
            try {
                fetch(bases[attempt] + lang + ".traineddata", part, base);
                return;
            } catch (IOException e) {
                last = e;
                try {
                    Thread.sleep(1500);
                } catch (InterruptedException ie) {
                    Thread.currentThread().interrupt();
                    break;
                }
            }
        }
        if (last != null && !cancel) throw last;
    }

    private static final long MAX_MODEL_BYTES = 96L * 1024 * 1024;

    private static void fetch(String url, File part, long base) throws IOException {
        long have = part.isFile() ? part.length() : 0;
        HttpURLConnection con = (HttpURLConnection) new URL(url).openConnection();
        active = con;
        try {
            if (cancel) throw new IOException("cancelled");
            con.setConnectTimeout(15000);
            con.setReadTimeout(30000);
            con.setRequestProperty("Accept-Encoding", "identity");
            if (have > 0) con.setRequestProperty("Range", "bytes=" + have + "-");
            int code = con.getResponseCode();
            if (code == 416 && have > 0) return;
            if (code != 200 && code != 206) throw new IOException("http " + code);
            boolean append = code == 206;
            if (!append) have = 0;
            long last = 0;
            long length = con.getContentLengthLong();
            if (length > MAX_MODEL_BYTES || have > MAX_MODEL_BYTES) throw new IOException("model too large");
            long start = have;
            try (InputStream in = con.getInputStream(); OutputStream out = new FileOutputStream(part, append)) {
                byte[] buf = new byte[32 * 1024];
                int n;
                while (!cancel && (n = in.read(buf)) != -1) {
                    out.write(buf, 0, n);
                    have += n;
                    if (have > MAX_MODEL_BYTES) throw new IOException("model too large");
                    long now = android.os.SystemClock.uptimeMillis();
                    if (now - last > 200) {
                        last = now;
                        done = base + have;
                        changed();
                    }
                }
            }
            if (!cancel && length >= 0 && have - start != length) throw new IOException("truncated");
        } finally {
            if (active == con) active = null;
            con.disconnect();
        }
    }
}
