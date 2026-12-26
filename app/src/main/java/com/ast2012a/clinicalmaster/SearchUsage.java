package com.ast2012a.clinicalmaster;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

final class SearchUsage {
    static final String FILE = "search_usage.json";
    private static final int MAX = 400;
    private static final long WEEK = 7L * 24 * 3600 * 1000;
    private static final ExecutorService WRITER = Executors.newSingleThreadExecutor();
    private static Map<String, long[]> map;

    private SearchUsage() {
    }

    private static Map<String, long[]> map(Context c) {
        if (map != null) return map;
        Map<String, long[]> m = new HashMap<>();
        try {
            byte[] bytes = LocalIo.read(c, FILE);
            if (bytes != null) {
                JSONArray all = new JSONArray(new String(bytes, StandardCharsets.UTF_8));
                for (int i = 0; i < all.length(); i++) {
                    JSONObject o = all.optJSONObject(i);
                    if (o == null || o.optString("k").isEmpty()) continue;
                    m.put(o.optString("k"), new long[]{o.optLong("n"), o.optLong("t")});
                }
            }
        } catch (IOException | JSONException e) {
            m.clear();
        }
        map = m;
        return m;
    }

    static synchronized int boost(Context c, String key) {
        long[] v = map(c).get(key);
        if (v == null) return 0;
        double b = 7 * Math.log(1 + v[0]) / Math.log(2);
        if (System.currentTimeMillis() - v[1] < WEEK) b += 4;
        return (int) Math.min(30, b);
    }

    static synchronized void hit(Context c, String key) {
        if (key == null || key.isEmpty()) return;
        Map<String, long[]> m = map(c);
        long[] v = m.get(key);
        if (v == null) {
            v = new long[2];
            m.put(key, v);
        }
        v[0]++;
        v[1] = System.currentTimeMillis();
        if (m.size() > MAX) trim(m);
        final Context app = c.getApplicationContext();
        final byte[] data = encode(m);
        WRITER.execute(() -> {
            try {
                LocalIo.writeAtomic(app, FILE, data);
            } catch (IOException ignored) {
            }
        });
    }

    private static void trim(Map<String, long[]> m) {
        List<Map.Entry<String, long[]>> list = new ArrayList<>(m.entrySet());
        Collections.sort(list, (a, b) -> {
            if (a.getValue()[0] != b.getValue()[0]) return Long.compare(a.getValue()[0], b.getValue()[0]);
            return Long.compare(a.getValue()[1], b.getValue()[1]);
        });
        int drop = m.size() - (MAX - 50);
        for (int i = 0; i < drop && i < list.size(); i++) m.remove(list.get(i).getKey());
    }

    private static byte[] encode(Map<String, long[]> m) {
        JSONArray all = new JSONArray();
        try {
            for (Map.Entry<String, long[]> e : m.entrySet()) {
                all.put(new JSONObject().put("k", e.getKey()).put("n", e.getValue()[0]).put("t", e.getValue()[1]));
            }
        } catch (JSONException ignored) {
        }
        return all.toString().getBytes(StandardCharsets.UTF_8);
    }

    static synchronized void reload() {
        map = null;
    }
}
