package com.ast2012a.clinicalmaster;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;

final class PdfRecents {
    private static final int MAX = 12;
    private static final long MAX_COPY = 25L * 1024 * 1024;

    static final class Item {
        String key, title, path, uri;

        boolean owned(Context c) {
            return path != null && path.startsWith(new File(c.getFilesDir(), "pdf_recent").getAbsolutePath() + File.separator);
        }
    }

    private PdfRecents() {
    }

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("pdf_recent", Context.MODE_PRIVATE);
    }

    private static File thumbFile(Context c, String key) {
        return new File(new File(c.getFilesDir(), "pdf_thumbs"), key + ".png");
    }

    static Bitmap thumb(Context c, String key) {
        File f = thumbFile(c, key);
        return f.isFile() ? BitmapFactory.decodeFile(f.getAbsolutePath()) : null;
    }

    static synchronized List<Item> list(Context c) {
        List<Item> out = new ArrayList<>();
        try {
            JSONArray a = new JSONArray(prefs(c).getString("items", "[]"));
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                Item it = new Item();
                it.key = o.getString("k");
                it.title = o.getString("t");
                it.path = o.has("p") ? o.getString("p") : null;
                it.uri = o.has("u") ? o.getString("u") : null;
                if (it.uri != null || (it.path != null && new File(it.path).isFile())) out.add(it);
            }
        } catch (JSONException e) {
            out.clear();
        }
        return out;
    }

    static synchronized void add(Context c, String key, String title, File file, String uri, Bitmap thumb) throws IOException {
        Item it = new Item();
        it.key = key;
        it.title = title;
        it.uri = uri;
        if (uri == null) {
            if (file.getAbsolutePath().startsWith(c.getCacheDir().getAbsolutePath())) {
                if (file.length() > MAX_COPY) return;
                File dir = new File(c.getFilesDir(), "pdf_recent");
                if (!dir.isDirectory() && !dir.mkdirs()) return;
                File copy = new File(dir, key + ".pdf");
                if (!copy.isFile()) {
                    File part = new File(dir, key + ".part");
                    try (InputStream in = new FileInputStream(file); OutputStream out = new FileOutputStream(part)) {
                        PdfDocs.copy(in, out);
                    } catch (IOException e) {
                        part.delete();
                        throw e;
                    }
                    if (!part.renameTo(copy)) {
                        part.delete();
                        throw new IOException("rename");
                    }
                }
                it.path = copy.getAbsolutePath();
            } else {
                it.path = file.getAbsolutePath();
            }
        }
        if (thumb != null) {
            File f = thumbFile(c, key);
            File parent = f.getParentFile();
            if (parent != null && (parent.isDirectory() || parent.mkdirs())) {
                try (OutputStream out = new FileOutputStream(f)) {
                    thumb.compress(Bitmap.CompressFormat.PNG, 90, out);
                }
            }
        }
        List<Item> items = list(c);
        items.removeIf(x -> x.key.equals(key));
        items.add(0, it);
        while (items.size() > MAX) {
            Item old = items.remove(items.size() - 1);
            File t = thumbFile(c, old.key);
            if (t.isFile() && !t.delete()) t.deleteOnExit();
            if (old.owned(c) && !new File(old.path).delete()) new File(old.path).deleteOnExit();
        }
        try {
            JSONArray a = new JSONArray();
            for (Item x : items) {
                JSONObject o = new JSONObject();
                o.put("k", x.key);
                o.put("t", x.title);
                if (x.path != null) o.put("p", x.path);
                if (x.uri != null) o.put("u", x.uri);
                a.put(o);
            }
            prefs(c).edit().putString("items", a.toString()).apply();
        } catch (JSONException e) {
            throw new IOException(e);
        }
    }
}
