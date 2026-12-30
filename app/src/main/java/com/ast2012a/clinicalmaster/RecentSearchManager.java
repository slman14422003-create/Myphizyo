package com.ast2012a.clinicalmaster;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Base64;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;

public class RecentSearchManager {
    private static final String PREFS = "recent_search_prefs";
    private static final String KEY_RECENT = "recent_queries";
    private static final int MAX_ITEMS = 6;

    private static SharedPreferences prefs(Context ctx) {
        return ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public static void addQuery(Context ctx, String query) {
        if (query == null) return;
        String trimmed = query.trim();
        if (trimmed.length() < 2) return;

        List<String> current = getRecent(ctx);
        current.remove(trimmed);
        current.add(0, trimmed);
        while (current.size() > MAX_ITEMS) current.remove(current.size() - 1);

        StringBuilder sb = new StringBuilder();
        for (String q : current) sb.append(q).append('\n');
        try {
            byte[] sealed = SecureStore.seal(sb.toString().getBytes(StandardCharsets.UTF_8));
            prefs(ctx).edit().putString(KEY_RECENT, Base64.encodeToString(sealed, Base64.NO_WRAP)).apply();
        } catch (IOException e) {
            prefs(ctx).edit().remove(KEY_RECENT).apply();
        }
    }

    public static List<String> getRecent(Context ctx) {
        String raw = reveal(prefs(ctx).getString(KEY_RECENT, ""));
        List<String> list = new ArrayList<>(new LinkedHashSet<>());
        if (raw == null || raw.isEmpty()) return list;
        for (String line : raw.split("\n")) {
            if (!line.trim().isEmpty()) list.add(line.trim());
        }
        return list;
    }

    private static String reveal(String stored) {
        if (stored == null || stored.isEmpty()) return "";
        try {
            byte[] data = Base64.decode(stored, Base64.NO_WRAP);
            if (!SecureStore.isSealed(data)) return stored;
            return new String(SecureStore.open(data), StandardCharsets.UTF_8);
        } catch (IllegalArgumentException e) {
            return stored;
        } catch (IOException e) {
            return "";
        }
    }

    public static void clear(Context ctx) {
        prefs(ctx).edit().remove(KEY_RECENT).apply();
    }
}
