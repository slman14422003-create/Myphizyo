package com.ast2012a.clinicalmaster;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

final class ReadingLog {
    static final String FILE = "reading_log.json";
    private static final int MAX = 20;

    private ReadingLog() {
    }

    private static JSONArray read(Context c) {
        try {
            byte[] bytes = LocalIo.read(c, FILE);
            return bytes == null ? new JSONArray() : new JSONArray(new String(bytes, StandardCharsets.UTF_8));
        } catch (IOException | JSONException e) {
            return new JSONArray();
        }
    }

    private static void write(Context c, List<JSONObject> items) {
        try {
            JSONArray a = new JSONArray();
            for (JSONObject o : items) a.put(o);
            LocalIo.writeAtomic(c, FILE, a.toString().getBytes(StandardCharsets.UTF_8));
        } catch (IOException ignored) {
        }
    }

    static synchronized List<JSONObject> list(Context c) {
        JSONArray a = read(c);
        List<JSONObject> out = new ArrayList<>();
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.optJSONObject(i);
            if (o != null && !o.optString("k").isEmpty()) out.add(o);
        }
        return out;
    }

    static synchronized void touch(Context c, String key, String title, int page, int pages) {
        List<JSONObject> items = list(c);
        for (int i = items.size() - 1; i >= 0; i--) {
            if (key.equals(items.get(i).optString("k"))) items.remove(i);
        }
        try {
            items.add(0, new JSONObject().put("k", key).put("t", title == null ? "" : title)
                    .put("p", Math.max(0, page)).put("n", pages).put("ts", System.currentTimeMillis()));
        } catch (JSONException e) {
            return;
        }
        while (items.size() > MAX) items.remove(items.size() - 1);
        write(c, items);
    }

    static synchronized void remove(Context c, String key) {
        List<JSONObject> items = list(c);
        for (int i = items.size() - 1; i >= 0; i--) {
            if (key.equals(items.get(i).optString("k"))) items.remove(i);
        }
        write(c, items);
    }

    static void open(Context c, JSONObject entry) {
        String key = entry.optString("k");
        String ref = key.length() > 2 ? key.substring(2) : "";
        int page = entry.optInt("p");
        if (key.startsWith("b:")) UnifiedSearch.openBook(c, ref, entry.optString("t"), page);
        else UnifiedSearch.openFile(c, ref, page);
    }
}
