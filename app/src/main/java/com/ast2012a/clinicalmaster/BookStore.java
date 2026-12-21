package com.ast2012a.clinicalmaster;

import android.content.Context;
import android.content.Intent;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

final class BookStore {
    static final String FILE = "library_books.json";
    static final String SHELVES = "library_shelves.json";
    private static final int MAX_OUTLINE = 1500;

    private BookStore() {
    }

    private static JSONArray read(Context c, String name) throws IOException, JSONException {
        byte[] bytes = LocalIo.read(c, name);
        return bytes == null ? new JSONArray() : new JSONArray(new String(bytes, StandardCharsets.UTF_8));
    }

    private static boolean write(Context c, String name, JSONArray all) {
        try {
            LocalIo.writeAtomic(c, name, all.toString().getBytes(StandardCharsets.UTF_8));
            return true;
        } catch (IOException e) {
            return false;
        }
    }

    static synchronized JSONArray books(Context c) {
        try {
            return read(c, FILE);
        } catch (IOException | JSONException e) {
            return new JSONArray();
        }
    }

    static synchronized JSONArray shelves(Context c) {
        try {
            return read(c, SHELVES);
        } catch (IOException | JSONException e) {
            return new JSONArray();
        }
    }

    static int indexOf(JSONArray all, String key, String value) {
        for (int i = 0; i < all.length(); i++) {
            JSONObject o = all.optJSONObject(i);
            if (o != null && value.equals(o.optString(key))) return i;
        }
        return -1;
    }

    static JSONObject find(Context c, String src) {
        JSONArray all = books(c);
        int at = indexOf(all, "src", src);
        return at < 0 ? null : all.optJSONObject(at);
    }

    static File file(Context c, String src) {
        return NoteMedia.file(c, NoteMedia.CLIPS, src);
    }

    static synchronized String copy(Context c, File source) throws IOException {
        String src = PdfDocs.hash(source) + ".pdf";
        File target = file(c, src);
        if (target.isFile()) return src;
        target.getParentFile().mkdirs();
        File part = new File(target.getPath() + ".tmp");
        try (InputStream in = new FileInputStream(source); OutputStream out = new FileOutputStream(part)) {
            PdfDocs.copy(in, out);
        } catch (IOException e) {
            part.delete();
            throw e;
        }
        if (!part.renameTo(target)) {
            part.delete();
            throw new IOException("rename");
        }
        return src;
    }

    static synchronized String add(Context c, File source, String title, List<PdfStructure.Entry> outline,
                                   Collection<Integer> marks) {
        try {
            String src = copy(c, source);
            JSONArray all = read(c, FILE);
            int at = indexOf(all, "src", src);
            JSONObject book = at < 0 ? new JSONObject().put("src", src).put("t", title) : all.getJSONObject(at);
            if (outline != null && !outline.isEmpty() && !book.has("o")) {
                JSONArray o = new JSONArray();
                for (int i = 0; i < outline.size() && i < MAX_OUTLINE; i++) {
                    PdfStructure.Entry e = outline.get(i);
                    if (e.page < 0 || e.title == null || e.title.trim().isEmpty()) continue;
                    o.put(new JSONObject().put("n", e.title.trim()).put("p", e.page).put("d", e.depth));
                }
                book.put("o", o);
            }
            if (marks != null) book.put("m", new JSONArray(marks));
            if (at < 0) all.put(book);
            return write(c, FILE, all) ? src : null;
        } catch (IOException | JSONException e) {
            return null;
        }
    }

    private interface Change {
        void apply(JSONObject book) throws JSONException;
    }

    private static synchronized boolean change(Context c, String src, Change change) {
        try {
            JSONArray all = read(c, FILE);
            int at = indexOf(all, "src", src);
            if (at < 0) return false;
            change.apply(all.getJSONObject(at));
            return write(c, FILE, all);
        } catch (IOException | JSONException e) {
            return false;
        }
    }

    private static JSONArray list(JSONObject book, String key) throws JSONException {
        JSONArray a = book.optJSONArray(key);
        if (a == null) {
            a = new JSONArray();
            book.put(key, a);
        }
        return a;
    }

    static boolean addEntry(Context c, String src, String title, int page) {
        return change(c, src, book -> list(book, "x")
                .put(new JSONObject().put("id", UUID.randomUUID().toString()).put("n", title).put("p", page)));
    }

    static boolean renameEntry(Context c, String src, String id, String title) {
        return change(c, src, book -> {
            JSONArray a = list(book, "x");
            int at = indexOf(a, "id", id);
            if (at >= 0) a.getJSONObject(at).put("n", title);
        });
    }

    static boolean removeEntry(Context c, String src, String id) {
        return change(c, src, book -> {
            JSONArray a = list(book, "x");
            int at = indexOf(a, "id", id);
            if (at >= 0) a.remove(at);
        });
    }

    static boolean setMarks(Context c, String src, Collection<Integer> marks) {
        return change(c, src, book -> book.put("m", new JSONArray(marks)));
    }

    static boolean setShelves(Context c, String src, List<String> ids) {
        return change(c, src, book -> book.put("s", new JSONArray(ids)));
    }

    static synchronized boolean remove(Context c, String src) {
        JSONArray all = books(c);
        int at = indexOf(all, "src", src);
        if (at < 0) return false;
        all.remove(at);
        if (!write(c, FILE, all)) return false;
        JSONArray notes = NotesActivity.load(c);
        if (indexOf(notes, "src", src) < 0) file(c, src).delete();
        return true;
    }

    static synchronized String addShelf(Context c, String name) {
        try {
            JSONArray all = read(c, SHELVES);
            String id = UUID.randomUUID().toString();
            all.put(new JSONObject().put("id", id).put("n", name));
            return write(c, SHELVES, all) ? id : null;
        } catch (IOException | JSONException e) {
            return null;
        }
    }

    static synchronized boolean renameShelf(Context c, String id, String name) {
        try {
            JSONArray all = read(c, SHELVES);
            int at = indexOf(all, "id", id);
            if (at < 0) return false;
            all.getJSONObject(at).put("n", name);
            return write(c, SHELVES, all);
        } catch (IOException | JSONException e) {
            return false;
        }
    }

    static synchronized boolean removeShelf(Context c, String id) {
        JSONArray all = shelves(c);
        int at = indexOf(all, "id", id);
        if (at < 0) return false;
        all.remove(at);
        return write(c, SHELVES, all);
    }

    static Intent open(Context c, String src, String title, int page) {
        Intent i = new Intent(c, PdfViewerActivity.class)
                .putExtra("clip_src", src)
                .putExtra("clip_title", title);
        if (page >= 0) i.putExtra("clip_page", page);
        return PdfViewerActivity.internalOpen(i);
    }
}
