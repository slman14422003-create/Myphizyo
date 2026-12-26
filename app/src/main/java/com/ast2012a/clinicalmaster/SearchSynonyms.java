package com.ast2012a.clinicalmaster;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONException;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;

final class SearchSynonyms {
    static final String FILE = "search_synonyms.json";
    private static final String ASSET = "search_synonyms.json";
    private static final int MAX_ALTS = 20;
    private static List<String[]> merged;

    private SearchSynonyms() {
    }

    private static List<List<String>> parse(byte[] bytes) throws JSONException {
        List<List<String>> out = new ArrayList<>();
        JSONArray all = new JSONArray(new String(bytes, StandardCharsets.UTF_8));
        for (int i = 0; i < all.length(); i++) {
            JSONArray g = all.optJSONArray(i);
            if (g == null) continue;
            List<String> terms = new ArrayList<>();
            for (int j = 0; j < g.length(); j++) {
                String t = g.optString(j).trim();
                if (!t.isEmpty()) terms.add(t);
            }
            if (terms.size() >= 2) out.add(terms);
        }
        return out;
    }

    private static List<List<String>> readUser(Context c) {
        try {
            byte[] bytes = LocalIo.read(c, FILE);
            return bytes == null ? new ArrayList<>() : parse(bytes);
        } catch (IOException | JSONException e) {
            return new ArrayList<>();
        }
    }

    private static boolean writeUser(Context c, List<List<String>> groups) {
        try {
            JSONArray all = new JSONArray();
            for (List<String> g : groups) all.put(new JSONArray(g));
            LocalIo.writeAtomic(c, FILE, all.toString().getBytes(StandardCharsets.UTF_8));
            merged = null;
            return true;
        } catch (IOException e) {
            return false;
        }
    }

    static synchronized List<List<String>> user(Context c) {
        return readUser(c);
    }

    static synchronized boolean add(Context c, List<String> terms) {
        List<List<String>> all = readUser(c);
        all.add(new ArrayList<>(terms));
        return writeUser(c, all);
    }

    static synchronized boolean replace(Context c, int index, List<String> terms) {
        List<List<String>> all = readUser(c);
        if (index < 0 || index >= all.size()) return false;
        all.set(index, new ArrayList<>(terms));
        return writeUser(c, all);
    }

    static synchronized boolean remove(Context c, int index) {
        List<List<String>> all = readUser(c);
        if (index < 0 || index >= all.size()) return false;
        all.remove(index);
        return writeUser(c, all);
    }

    static synchronized void invalidate() {
        merged = null;
    }

    private static void addGroup(List<String[]> out, List<String> raw) {
        LinkedHashSet<String> set = new LinkedHashSet<>();
        for (String t : raw) {
            String n = SearchNorm.norm(t);
            if (n.length() >= 2) set.add(n);
        }
        if (set.size() >= 2) out.add(set.toArray(new String[0]));
    }

    private static byte[] asset(Context c) {
        try (InputStream in = c.getAssets().open(ASSET)) {
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
            return bo.toByteArray();
        } catch (IOException e) {
            return null;
        }
    }

    private static synchronized List<String[]> groups(Context c) {
        if (merged != null) return merged;
        List<String[]> out = new ArrayList<>();
        for (String[] g : DataManager.synonymGroups()) addGroup(out, Arrays.asList(g));
        byte[] built = asset(c);
        if (built != null) {
            try {
                for (List<String> g : parse(built)) addGroup(out, g);
            } catch (JSONException ignored) {
            }
        }
        for (List<String> g : readUser(c)) addGroup(out, g);
        merged = out;
        return out;
    }

    private static List<String> stripAll(List<String> tokens) {
        List<String> out = new ArrayList<>(tokens.size());
        for (String t : tokens) out.add(SearchNorm.stripAl(t));
        return out;
    }

    private static int indexOf(List<String> hay, List<String> needle) {
        if (needle.isEmpty()) return -1;
        for (int i = 0; i + needle.size() <= hay.size(); i++) {
            boolean ok = true;
            for (int j = 0; j < needle.size(); j++) {
                if (!hay.get(i + j).equals(needle.get(j))) {
                    ok = false;
                    break;
                }
            }
            if (ok) return i;
        }
        return -1;
    }

    static List<String> alternatives(Context c, String phrase) {
        List<String> out = new ArrayList<>();
        if (phrase.length() < 2) return out;
        List<String> raw = SearchNorm.tokens(phrase);
        List<String> query = stripAll(raw);
        for (String[] g : groups(c)) {
            for (String member : g) {
                List<String> mt = stripAll(SearchNorm.tokens(member));
                int at = indexOf(query, mt);
                if (at < 0) continue;
                for (String other : g) {
                    if (other.equals(member)) continue;
                    StringBuilder sb = new StringBuilder();
                    for (int i = 0; i < at; i++) sb.append(raw.get(i)).append(' ');
                    sb.append(other);
                    for (int i = at + mt.size(); i < raw.size(); i++) sb.append(' ').append(raw.get(i));
                    String alt = sb.toString();
                    if (!alt.equals(phrase) && !out.contains(alt)) out.add(alt);
                    if (out.size() >= MAX_ALTS) return out;
                }
                break;
            }
        }
        return out;
    }
}
