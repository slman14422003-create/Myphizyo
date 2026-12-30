package com.ast2012a.clinicalmaster;

import android.content.Context;
import android.util.LruCache;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.Comparator;

final class TranslationCache {
    private static final String DIR = "translation_cache";
    private static final long MAX_BYTES = 8L * 1024 * 1024;
    private static final long TRIM_TO = 6L * 1024 * 1024;
    private static final int MAX_ENTRY = 256 * 1024;
    private static final LruCache<String, String[]> MEMORY = new LruCache<>(96);
    private static int puts;

    private TranslationCache() {
    }

    static String key(String docHash, int page, String paragraph, String target, String provider, boolean parentheses) {
        return sha1((docHash == null ? "" : docHash) + "\u0001" + page + "\u0001" + sha1(paragraph) + "\u0001" + target + "\u0001" + provider + "\u0001" + (parentheses ? 1 : 0));
    }

    private static String sha1(String s) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] d = md.digest(s.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder(d.length * 2);
            for (byte b : d) sb.append(String.format("%02x", b));
            return sb.toString();
        } catch (Exception e) {
            return Integer.toHexString(s.hashCode());
        }
    }

    private static File dir(Context c) {
        File d = new File(c.getApplicationContext().getFilesDir(), DIR);
        if (!d.exists()) d.mkdirs();
        return d;
    }

    static String[] get(Context c, String key) {
        String[] m = MEMORY.get(key);
        if (m != null) return m;
        File f = new File(dir(c), key);
        if (!f.isFile()) return null;
        try (FileInputStream in = new FileInputStream(f)) {
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) != -1) {
                bo.write(buf, 0, n);
                if (bo.size() > MAX_ENTRY * 2) return null;
            }
            byte[] raw = bo.toByteArray();
            if (!SecureStore.isSealed(raw)) {
                f.delete();
                return null;
            }
            String all = new String(SecureStore.open(raw), StandardCharsets.UTF_8);
            int nl = all.indexOf('\n');
            if (nl < 0) return null;
            String[] v = {all.substring(nl + 1), all.substring(0, nl)};
            MEMORY.put(key, v);
            f.setLastModified(System.currentTimeMillis());
            return v;
        } catch (IOException e) {
            f.delete();
            return null;
        }
    }

    static void put(Context c, String key, String text, String source) {
        if (text == null || text.isEmpty() || text.length() > MAX_ENTRY / 4) return;
        String src = source == null ? "" : source.replace('\n', ' ');
        MEMORY.put(key, new String[]{text, src});
        File f = new File(dir(c), key);
        try {
            LocalIo.writeAtomic(f, SecureStore.seal((src + "\n" + text).getBytes(StandardCharsets.UTF_8)));
        } catch (IOException e) {
            f.delete();
            return;
        }
        boolean trim;
        synchronized (TranslationCache.class) {
            puts++;
            trim = puts % 25 == 0;
        }
        if (trim) trim(c);
    }

    private static void trim(Context c) {
        File[] files = dir(c).listFiles();
        if (files == null) return;
        long total = 0;
        for (File f : files) {
            if (f.getName().endsWith(".tmp")) f.delete();
            else total += f.length();
        }
        if (total <= MAX_BYTES) return;
        Arrays.sort(files, Comparator.comparingLong(File::lastModified));
        for (File f : files) {
            if (total <= TRIM_TO) break;
            long len = f.length();
            if (f.delete()) total -= len;
        }
        MEMORY.evictAll();
    }

    static long bytes(Context c) {
        File[] files = dir(c).listFiles();
        if (files == null) return 0L;
        long total = 0;
        for (File f : files) total += f.length();
        return total;
    }

    static void clear(Context c) {
        MEMORY.evictAll();
        File[] files = dir(c).listFiles();
        if (files == null) return;
        for (File f : files) f.delete();
    }
}
