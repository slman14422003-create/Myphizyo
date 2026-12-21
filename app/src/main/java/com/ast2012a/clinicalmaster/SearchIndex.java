package com.ast2012a.clinicalmaster;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

final class SearchIndex {
    static final String DIR = "search_index";
    private static final String HEADER = "v1";
    private static final int CACHE = 6;
    private static final int MAX_VARIANTS = 12;

    static final class Entry {
        final String key;
        final String title;
        final File file;
        final boolean book;
        final String ref;

        Entry(String key, String title, File file, boolean book, String ref) {
            this.key = key;
            this.title = title;
            this.file = file;
            this.book = book;
            this.ref = ref;
        }

        String usageKey() {
            return (book ? "b:" : "f:") + ref;
        }
    }

    static final class Pages {
        final String[] text;
        private Set<String> vocab;

        Pages(String[] text) {
            this.text = text;
        }

        synchronized Set<String> vocab() {
            if (vocab == null) {
                Set<String> v = new HashSet<>();
                for (String page : text) {
                    for (String w : SearchNorm.tokens(page)) {
                        if (w.length() >= 3) v.add(SearchNorm.stripAl(w));
                    }
                }
                vocab = v;
            }
            return vocab;
        }

        List<String> variants(String token) {
            List<String> out = new ArrayList<>();
            out.add(token);
            String s = SearchNorm.stripAl(token);
            if (!s.equals(token)) out.add(s);
            if (SearchNorm.allowed(s.length()) == 0) return out;
            for (String w : vocab()) {
                if (out.size() >= MAX_VARIANTS) break;
                if (!w.equals(s) && SearchNorm.near(w, s)) out.add(w);
            }
            return out;
        }
    }

    interface Listener {
        void onProgress(int done, int total);

        void onDocReady();

        void onFinished();
    }

    private static final ExecutorService POOL = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "search-index");
        t.setPriority(Thread.MIN_PRIORITY);
        t.setDaemon(true);
        return t;
    });
    private static final AtomicBoolean RUNNING = new AtomicBoolean();
    private static final Set<String> FAILED = new HashSet<>();
    private static final Map<String, Pages> LRU = new LinkedHashMap<String, Pages>(8, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, Pages> eldest) {
            return size() > CACHE;
        }
    };
    private static volatile Listener listener;

    private SearchIndex() {
    }

    static void setListener(Listener l) {
        listener = l;
    }

    static boolean busy() {
        return RUNNING.get();
    }

    private static String safe(String s) {
        return s.replaceAll("[^A-Za-z0-9._-]", "_");
    }

    static List<Entry> entries(Context c) {
        List<Entry> out = new ArrayList<>();
        JSONArray books = BookStore.books(c);
        for (int i = 0; i < books.length(); i++) {
            JSONObject b = books.optJSONObject(i);
            if (b == null) continue;
            String src = b.optString("src");
            File f = BookStore.file(c, src);
            if (src.isEmpty() || !f.isFile()) continue;
            out.add(new Entry("b_" + safe(src), b.optString("t"), f, true, src));
        }
        for (LocalFile lf : LocalFileStore.list(c)) {
            if (!"pdf".equals(lf.extension())) continue;
            File f = LocalFileStore.file(c, lf.name);
            if (!f.isFile()) continue;
            String key = "f_" + Integer.toHexString(lf.name.hashCode()) + "_" + Long.toHexString(lf.size)
                    + "_" + Long.toHexString(lf.modified);
            out.add(new Entry(key, lf.name, f, false, lf.name));
        }
        return out;
    }

    private static File dir(Context c) {
        return new File(c.getFilesDir(), DIR);
    }

    private static File indexFile(Context c, Entry e) {
        return new File(dir(c), e.key + ".idx");
    }

    private static long[] header(Context c, Entry e) {
        File f = indexFile(c, e);
        if (!f.isFile()) return null;
        try (BufferedReader r = new BufferedReader(new InputStreamReader(new FileInputStream(f), StandardCharsets.UTF_8))) {
            String line = r.readLine();
            if (line == null) return null;
            String[] p = line.split("\t");
            if (p.length < 3 || !HEADER.equals(p[0])) return null;
            return new long[]{Long.parseLong(p[1]), Long.parseLong(p[2])};
        } catch (IOException | NumberFormatException ex) {
            return null;
        }
    }

    static int[] stats(Context c) {
        int total = 0;
        int ready = 0;
        int empty = 0;
        for (Entry e : entries(c)) {
            total++;
            long[] h = header(c, e);
            if (h == null) continue;
            ready++;
            if (h[1] < Math.max(1, h[0]) * 5) empty++;
        }
        return new int[]{total, ready, empty};
    }

    static Pages load(Context c, Entry e) {
        synchronized (LRU) {
            Pages hit = LRU.get(e.key);
            if (hit != null) return hit;
        }
        File f = indexFile(c, e);
        if (!f.isFile()) return null;
        try (BufferedReader r = new BufferedReader(new InputStreamReader(new FileInputStream(f), StandardCharsets.UTF_8))) {
            String line = r.readLine();
            if (line == null) return null;
            String[] p = line.split("\t");
            if (p.length < 3 || !HEADER.equals(p[0])) return null;
            int count = Integer.parseInt(p[1]);
            String[] text = new String[count];
            for (int i = 0; i < count; i++) {
                String page = r.readLine();
                if (page == null) return null;
                text[i] = page;
            }
            Pages pages = new Pages(text);
            synchronized (LRU) {
                LRU.put(e.key, pages);
            }
            return pages;
        } catch (IOException | NumberFormatException ex) {
            return null;
        }
    }

    private static void purge(Context c, List<Entry> all) {
        File[] files = dir(c).listFiles();
        if (files == null) return;
        Set<String> keep = new HashSet<>();
        for (Entry e : all) keep.add(e.key + ".idx");
        for (File f : files) {
            if (!keep.contains(f.getName()) && !f.delete()) f.deleteOnExit();
        }
    }

    private static boolean build(Context c, Entry e) {
        PdfTextSource.Source src = null;
        File out = indexFile(c, e);
        File tmp = new File(out.getPath() + ".tmp");
        try {
            src = PdfTextSource.Source.open(c, e.file);
            int total = src.pageCount();
            List<String> pages = new ArrayList<>(total);
            long chars = 0;
            for (int p = 0; p < total; p++) {
                PdfTextSource.PageText pt = src.page(p);
                StringBuilder sb = new StringBuilder();
                for (PdfTextSource.Word w : pt.words) {
                    if (sb.length() > 0) sb.append(' ');
                    sb.append(w.text);
                }
                String n = SearchNorm.norm(sb.toString());
                chars += n.length();
                pages.add(n);
            }
            File parent = out.getParentFile();
            if (parent != null && !parent.isDirectory() && !parent.mkdirs()) return false;
            try (BufferedWriter w = new BufferedWriter(new OutputStreamWriter(new FileOutputStream(tmp), StandardCharsets.UTF_8))) {
                w.write(HEADER + "\t" + total + "\t" + chars + "\n");
                for (String page : pages) {
                    w.write(page);
                    w.write('\n');
                }
            }
            if (out.exists() && !out.delete()) return false;
            if (!tmp.renameTo(out)) return false;
            synchronized (LRU) {
                LRU.remove(e.key);
            }
            return true;
        } catch (Throwable t) {
            if (tmp.exists() && !tmp.delete()) tmp.deleteOnExit();
            synchronized (FAILED) {
                FAILED.add(e.key);
            }
            return false;
        } finally {
            if (src != null) src.close();
        }
    }

    private static boolean failed(Entry e) {
        synchronized (FAILED) {
            return FAILED.contains(e.key);
        }
    }

    static void ensure(Context ctx) {
        final Context c = ctx.getApplicationContext();
        if (!RUNNING.compareAndSet(false, true)) return;
        POOL.execute(() -> {
            try {
                run(c);
            } catch (Throwable ignored) {
            } finally {
                RUNNING.set(false);
                Listener l = listener;
                if (l != null) l.onFinished();
            }
        });
    }

    private static void run(Context c) {
        boolean progressed = true;
        while (progressed) {
            progressed = false;
            List<Entry> all = entries(c);
            purge(c, all);
            List<Entry> todo = new ArrayList<>();
            for (Entry e : all) {
                if (header(c, e) == null && !failed(e)) todo.add(e);
            }
            for (int i = 0; i < todo.size(); i++) {
                Listener l = listener;
                if (l != null) l.onProgress(i, todo.size());
                if (build(c, todo.get(i))) {
                    progressed = true;
                    l = listener;
                    if (l != null) l.onDocReady();
                }
            }
        }
    }

    static void rebuildAll(Context ctx) {
        Context c = ctx.getApplicationContext();
        synchronized (FAILED) {
            FAILED.clear();
        }
        synchronized (LRU) {
            LRU.clear();
        }
        File[] files = dir(c).listFiles();
        if (files != null) {
            for (File f : files) {
                if (!f.delete()) f.deleteOnExit();
            }
        }
        ensure(c);
    }
}
