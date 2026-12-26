package com.ast2012a.clinicalmaster;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

final class ResearchStore {
    private static final String SAVED = "research_saved.json";
    private static final String FILES = "research_files.json";
    private static final String CHATS = "research_chats.json";
    private static final int MAX_CHATS = 25;

    static final class Download {
        String file;
        String title;
        String key;
        long ts;
    }

    static final class SavedTurn {
        String query = "";
        String english = "";
        boolean oa;
        boolean recent;
        int sort;
        int type;
        int page = 1;
        int shown;
        final List<ScholarClient.Ref> refs = new ArrayList<>();
    }

    static final class Chat {
        String id = UUID.randomUUID().toString();
        String title = "";
        long updated;
        final List<SavedTurn> turns = new ArrayList<>();
    }

    private ResearchStore() {
    }

    private static synchronized JSONArray read(Context c, String file) {
        try {
            byte[] bytes = LocalIo.read(c, file);
            return bytes == null ? new JSONArray() : new JSONArray(new String(bytes, StandardCharsets.UTF_8));
        } catch (IOException | JSONException e) {
            return new JSONArray();
        }
    }

    private static synchronized void write(Context c, String file, JSONArray a) {
        try {
            LocalIo.writeAtomic(c, file, a.toString().getBytes(StandardCharsets.UTF_8));
        } catch (IOException ignored) {
        }
    }

    static List<ScholarClient.Ref> saved(Context c) {
        List<ScholarClient.Ref> out = new ArrayList<>();
        JSONArray a = read(c, SAVED);
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.optJSONObject(i);
            if (o != null) out.add(ScholarClient.Ref.fromJson(o));
        }
        return out;
    }

    static synchronized boolean isSaved(Context c, String key) {
        for (ScholarClient.Ref r : saved(c)) if (r.key.equals(key)) return true;
        return false;
    }

    static synchronized void save(Context c, ScholarClient.Ref ref) {
        JSONArray a = read(c, SAVED);
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.optJSONObject(i);
            if (o != null && ref.key.equals(o.optString("k"))) return;
        }
        ref.savedAt = System.currentTimeMillis();
        JSONArray next = new JSONArray();
        next.put(ref.toJson(3000));
        for (int i = 0; i < a.length(); i++) next.put(a.opt(i));
        write(c, SAVED, next);
    }

    static synchronized void unsave(Context c, String key) {
        JSONArray a = read(c, SAVED);
        JSONArray next = new JSONArray();
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.optJSONObject(i);
            if (o != null && !key.equals(o.optString("k"))) next.put(o);
        }
        write(c, SAVED, next);
    }

    static synchronized void setNote(Context c, String key, String note) {
        JSONArray a = read(c, SAVED);
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.optJSONObject(i);
            if (o != null && key.equals(o.optString("k"))) {
                try {
                    o.put("n", note);
                } catch (JSONException ignored) {
                }
            }
        }
        write(c, SAVED, a);
    }

    static List<Download> downloads(Context c) {
        List<Download> out = new ArrayList<>();
        JSONArray a = read(c, FILES);
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.optJSONObject(i);
            if (o == null) continue;
            Download d = new Download();
            d.file = o.optString("f");
            d.title = o.optString("t");
            d.key = o.optString("k");
            d.ts = o.optLong("ts");
            if (LocalFileStore.file(c, d.file).isFile()) out.add(d);
        }
        return out;
    }

    static synchronized void addDownload(Context c, String file, String title, String key) {
        JSONArray a = read(c, FILES);
        JSONArray next = new JSONArray();
        try {
            next.put(new JSONObject().put("f", file).put("t", title).put("k", key).put("ts", System.currentTimeMillis()));
        } catch (JSONException ignored) {
        }
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.optJSONObject(i);
            if (o != null && !file.equals(o.optString("f"))) next.put(o);
        }
        write(c, FILES, next);
    }

    static synchronized void removeDownload(Context c, String file) {
        JSONArray a = read(c, FILES);
        JSONArray next = new JSONArray();
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.optJSONObject(i);
            if (o != null && !file.equals(o.optString("f"))) next.put(o);
        }
        write(c, FILES, next);
        File f = LocalFileStore.file(c, file);
        if (f.isFile()) f.delete();
    }

    static String downloadedFor(Context c, String key) {
        for (Download d : downloads(c)) if (d.key.equals(key)) return d.file;
        return null;
    }

    static List<Chat> chats(Context c) {
        List<Chat> out = new ArrayList<>();
        JSONArray a = read(c, CHATS);
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.optJSONObject(i);
            if (o == null) continue;
            Chat chat = new Chat();
            chat.id = o.optString("id");
            chat.title = o.optString("t");
            chat.updated = o.optLong("u");
            JSONArray ts = o.optJSONArray("ts");
            if (ts != null) {
                for (int k = 0; k < ts.length(); k++) {
                    JSONObject to = ts.optJSONObject(k);
                    if (to == null) continue;
                    SavedTurn t = new SavedTurn();
                    t.query = to.optString("q");
                    t.english = to.optString("e");
                    t.oa = to.optBoolean("oa");
                    t.recent = to.optBoolean("rc");
                    t.sort = to.optInt("so");
                    t.type = to.optInt("ty");
                    t.page = to.optInt("pg", 1);
                    t.shown = to.optInt("sh");
                    JSONArray rs = to.optJSONArray("r");
                    if (rs != null) {
                        for (int j = 0; j < rs.length(); j++) {
                            JSONObject ro = rs.optJSONObject(j);
                            if (ro != null) t.refs.add(ScholarClient.Ref.fromJson(ro));
                        }
                    }
                    chat.turns.add(t);
                }
            }
            out.add(chat);
        }
        return out;
    }

    static synchronized void saveChat(Context c, Chat chat) {
        if (chat.turns.isEmpty()) return;
        JSONArray a = read(c, CHATS);
        JSONObject co = new JSONObject();
        try {
            JSONArray ts = new JSONArray();
            int from = Math.max(0, chat.turns.size() - 6);
            for (int k = from; k < chat.turns.size(); k++) {
                SavedTurn t = chat.turns.get(k);
                JSONArray rs = new JSONArray();
                for (int j = 0; j < t.refs.size() && j < 60; j++) rs.put(t.refs.get(j).toJson(500));
                ts.put(new JSONObject().put("q", t.query).put("e", t.english).put("oa", t.oa).put("rc", t.recent)
                        .put("so", t.sort).put("ty", t.type).put("pg", t.page).put("sh", t.shown).put("r", rs));
            }
            co.put("id", chat.id).put("t", chat.title).put("u", System.currentTimeMillis()).put("ts", ts);
        } catch (JSONException e) {
            return;
        }
        JSONArray next = new JSONArray();
        next.put(co);
        int n = 1;
        for (int i = 0; i < a.length() && n < MAX_CHATS; i++) {
            JSONObject o = a.optJSONObject(i);
            if (o != null && !chat.id.equals(o.optString("id"))) {
                next.put(o);
                n++;
            }
        }
        write(c, CHATS, next);
    }

    static synchronized void deleteChat(Context c, String id) {
        JSONArray a = read(c, CHATS);
        JSONArray next = new JSONArray();
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.optJSONObject(i);
            if (o != null && !id.equals(o.optString("id"))) next.put(o);
        }
        write(c, CHATS, next);
    }
}
