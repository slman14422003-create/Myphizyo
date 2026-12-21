package com.ast2012a.clinicalmaster;

import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.webkit.MimeTypeMap;
import android.widget.Toast;

import androidx.core.content.FileProvider;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

final class UnifiedSearch {
    static final int BOOK = 0;
    static final int FILE = 1;
    static final int PAGE = 2;
    static final int INDEX = 3;
    static final int NOTE = 4;
    static final int CLIP = 5;
    static final int PATIENT = 6;
    static final int PROTOCOL = 7;
    static final int PROGRAM = 8;
    static final int TYPES = 9;

    private static final int PER_DOC_PAGES = 20;
    private static final int MAX_PAGES = 150;
    private static final int FUZZY_BELOW = 8;
    private static final int MAX_PER_TYPE = 300;
    private static final int SNIPPET_BEFORE = 45;
    private static final int SNIPPET_AFTER = 95;

    interface Open {
        void run(Context c);
    }

    static final class Result {
        int type;
        int tier;
        int score;
        int usage;
        String key;
        String title;
        String sub;
        Open open;
    }

    static final class Query {
        final String phrase;
        final List<String> tokens;
        final List<String> alts;

        private Query(String phrase, List<String> tokens, List<String> alts) {
            this.phrase = phrase;
            this.tokens = tokens;
            this.alts = alts;
        }

        static Query of(Context c, String raw) {
            String phrase = SearchNorm.norm(raw);
            if (phrase.length() < 2) return null;
            return new Query(phrase, SearchNorm.tokens(phrase), SearchSynonyms.alternatives(c, phrase));
        }
    }

    private UnifiedSearch() {
    }

    private static boolean has(String text, String token) {
        if (text.contains(token)) return true;
        String s = SearchNorm.stripAl(token);
        return !s.equals(token) && text.contains(s);
    }

    private static int altAt(String text, String alt) {
        int from = 0;
        while (true) {
            int at = text.indexOf(alt, from);
            if (at < 0) return -1;
            if (alt.length() > 4) return at;
            int end = at + alt.length();
            boolean left = at == 0 || text.charAt(at - 1) == ' ';
            boolean right = end == text.length() || text.charAt(end) == ' ';
            if (left && right) return at;
            from = at + 1;
        }
    }

    private static boolean fuzzy(Query q, String text) {
        List<String> words = null;
        boolean used = false;
        for (String t : q.tokens) {
            if (has(text, t)) continue;
            String s = SearchNorm.stripAl(t);
            if (SearchNorm.allowed(s.length()) == 0) return false;
            if (words == null) words = SearchNorm.tokens(text);
            boolean ok = false;
            for (String w : words) {
                if (SearchNorm.near(SearchNorm.stripAl(w), s)) {
                    ok = true;
                    break;
                }
            }
            if (!ok) return false;
            used = true;
        }
        return used;
    }

    private static int tierOf(Query q, String text) {
        if (text.isEmpty()) return -1;
        if (text.contains(q.phrase)) return 0;
        boolean all = true;
        for (String t : q.tokens) {
            if (!has(text, t)) {
                all = false;
                break;
            }
        }
        if (all) return q.tokens.size() > 1 ? 1 : 0;
        for (String a : q.alts) {
            if (altAt(text, a) >= 0) return 1;
        }
        return fuzzy(q, text) ? 2 : -1;
    }

    private static int[] eval(Query q, String[] fields, int[] weights) {
        int bestTier = 9;
        int bestScore = -1;
        for (int i = 0; i < fields.length; i++) {
            if (fields[i] == null || fields[i].isEmpty()) continue;
            String f = SearchNorm.norm(fields[i]);
            int t = tierOf(q, f);
            if (t < 0) continue;
            int s = weights[i];
            if (t == 0 && f.equals(q.phrase)) s += 20;
            else if (t == 0 && f.startsWith(q.phrase)) s += 8;
            if (t < bestTier || (t == bestTier && s > bestScore)) {
                bestTier = t;
                bestScore = s;
            }
        }
        return bestTier == 9 ? null : new int[]{bestTier, bestScore};
    }

    private static Result make(Context c, int type, String key, String title, String sub, int[] ev, Open open) {
        Result r = new Result();
        r.type = type;
        r.key = key;
        r.title = title == null || title.trim().isEmpty() ? "-" : title.trim();
        r.sub = sub == null ? "" : sub;
        r.tier = ev[0];
        r.score = ev[1];
        r.usage = SearchUsage.boost(c, key);
        r.open = open;
        return r;
    }

    static void sort(List<Result> list) {
        Collections.sort(list, (a, b) -> {
            if (a.tier != b.tier) return Integer.compare(a.tier, b.tier);
            int ra = a.score + a.usage;
            int rb = b.score + b.usage;
            if (ra != rb) return Integer.compare(rb, ra);
            return a.title.compareToIgnoreCase(b.title);
        });
    }

    private static void trim(List<Result> all) {
        List<List<Result>> by = new ArrayList<>();
        for (int i = 0; i < TYPES; i++) by.add(new ArrayList<>());
        for (Result r : all) by.get(r.type).add(r);
        all.clear();
        for (List<Result> list : by) {
            sort(list);
            all.addAll(list.size() > MAX_PER_TYPE ? list.subList(0, MAX_PER_TYPE) : list);
        }
    }

    static void openBook(Context c, String src, String title, int page) {
        if (!BookStore.file(c, src).isFile()) {
            Toast.makeText(c, R.string.shelf_missing, Toast.LENGTH_SHORT).show();
            return;
        }
        c.startActivity(BookStore.open(c, src, title, page));
    }

    static void openFile(Context c, String name, int page) {
        File file = LocalFileStore.file(c, name);
        if (!file.isFile()) {
            Toast.makeText(c, R.string.shelf_missing, Toast.LENGTH_SHORT).show();
            return;
        }
        Uri uri = FileProvider.getUriForFile(c, c.getPackageName() + ".fileprovider", file);
        int dot = name.lastIndexOf('.');
        String ext = dot < 0 ? "" : name.substring(dot + 1).toLowerCase(Locale.ROOT);
        if ("pdf".equals(ext)) {
            Intent i = new Intent(c, PdfViewerActivity.class);
            i.setAction(Intent.ACTION_VIEW);
            i.setData(uri);
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            if (page >= 0) i.putExtra("clip_page", page);
            c.startActivity(PdfViewerActivity.internalOpen(i));
            return;
        }
        String mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext);
        Intent view = new Intent(Intent.ACTION_VIEW);
        view.setDataAndType(uri, mime != null ? mime : "*/*");
        view.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try {
            c.startActivity(view);
        } catch (ActivityNotFoundException e) {
            Toast.makeText(c, R.string.lf_no_app, Toast.LENGTH_LONG).show();
        }
    }

    private static String shelfNames(JSONObject book, JSONArray shelves) {
        StringBuilder sb = new StringBuilder();
        for (String id : ShelfUi.ids(book)) {
            int at = BookStore.indexOf(shelves, "id", id);
            if (at < 0) continue;
            if (sb.length() > 0) sb.append(" \u2022 ");
            sb.append(shelves.optJSONObject(at).optString("n"));
        }
        return sb.toString();
    }

    private static String join(List<String> list) {
        StringBuilder sb = new StringBuilder();
        for (String s : list) {
            if (s == null || s.isEmpty()) continue;
            if (sb.length() > 0) sb.append(' ');
            sb.append(s);
        }
        return sb.toString();
    }

    private static String flat(String s, int max) {
        if (s == null) return "";
        String t = s.replaceAll("\\s+", " ").trim();
        return t.length() > max ? t.substring(0, max).trim() + "\u2026" : t;
    }

    private static String bookTitleOf(JSONObject clip) {
        String saved = clip.optString("bt");
        if (!saved.isEmpty()) return saved;
        return clip.optString("t").replaceFirst(" \u00B7 \\d+$", "");
    }

    private static void books(Context c, Query q, List<Result> out) {
        JSONArray books = BookStore.books(c);
        JSONArray shelves = BookStore.shelves(c);
        for (int i = 0; i < books.length(); i++) {
            JSONObject b = books.optJSONObject(i);
            if (b == null) continue;
            final String src = b.optString("src");
            final String title = b.optString("t");
            String shelf = shelfNames(b, shelves);
            int[] ev = eval(q, new String[]{title, shelf}, new int[]{40, 15});
            if (ev == null) continue;
            out.add(make(c, BOOK, "b:" + src, title, shelf, ev, ctx -> openBook(ctx, src, title, -1)));
        }
    }

    private static void files(Context c, Query q, List<Result> out) {
        for (LocalFile f : LocalFileStore.list(c)) {
            final String name = f.name;
            int[] ev = eval(q, new String[]{name}, new int[]{40});
            if (ev == null) continue;
            out.add(make(c, FILE, "f:" + name, name, f.extension().toUpperCase(Locale.ROOT), ev,
                    ctx -> openFile(ctx, name, -1)));
        }
    }

    private static void indexTitles(Context c, Query q, List<Result> out) {
        JSONArray books = BookStore.books(c);
        String[] keys = {"x", "o"};
        int[] weights = {35, 30};
        for (int i = 0; i < books.length(); i++) {
            JSONObject b = books.optJSONObject(i);
            if (b == null) continue;
            final String src = b.optString("src");
            final String bookTitle = b.optString("t");
            for (int k = 0; k < keys.length; k++) {
                JSONArray a = b.optJSONArray(keys[k]);
                if (a == null) continue;
                for (int j = 0; j < a.length(); j++) {
                    JSONObject e = a.optJSONObject(j);
                    if (e == null) continue;
                    final String n = e.optString("n");
                    final int page = e.optInt("p");
                    int[] ev = eval(q, new String[]{n}, new int[]{weights[k]});
                    if (ev == null) continue;
                    String sub = bookTitle + " \u2022 " + c.getString(R.string.pdft_page_n, page + 1);
                    out.add(make(c, INDEX, "x:" + src + ":" + page + ":" + n.hashCode(), n, sub, ev,
                            ctx -> openBook(ctx, src, bookTitle, page)));
                }
            }
        }
    }

    private static void notes(Context c, Query q, List<Result> out) {
        JSONArray all = NotesActivity.load(c);
        for (int i = 0; i < all.length(); i++) {
            JSONObject n = all.optJSONObject(i);
            if (n == null) continue;
            final String id = n.optString("id");
            final String src = n.optString("src");
            final boolean clip = !src.isEmpty();
            String title = n.optString("t");
            String tags = n.optString("g");
            String body = n.optString("b");
            int[] ev = eval(q, new String[]{title, tags, body}, new int[]{40, 25, 0});
            if (ev == null) continue;
            if (clip) {
                final String book = bookTitleOf(n);
                final int page = n.optInt("p");
                String sub = book + " \u2022 " + c.getString(R.string.pdft_page_n, page + 1);
                out.add(make(c, CLIP, "c:" + id, title, sub, ev, ctx -> openBook(ctx, src, book, page)));
            } else {
                String sub = flat(body.isEmpty() ? tags : body, 80);
                out.add(make(c, NOTE, "n:" + id, title, sub, ev,
                        ctx -> ctx.startActivity(new Intent(ctx, NotesActivity.class)
                                .putExtra(NoteReminders.EXTRA_ID, id))));
            }
        }
    }

    private static void patients(Context c, Query q, List<Result> out) {
        List<Patient> list = PatientManager.loadPatients(c);
        if (list == null) return;
        for (Patient p : list) {
            final String id = p.id;
            int[] ev = eval(q, new String[]{p.name, p.diagnosis, p.phone, p.notes}, new int[]{45, 20, 15, 0});
            if (ev == null) continue;
            String sub = p.diagnosis == null || p.diagnosis.trim().isEmpty() ? p.phone : p.diagnosis;
            out.add(make(c, PATIENT, "p:" + id, p.name, flat(sub, 80), ev,
                    ctx -> ctx.startActivity(new Intent(ctx, PatientDetailActivity.class).putExtra("patient_id", id))));
        }
    }

    private static void protocols(Context c, Query q, List<Result> out) {
        Set<String> favorites = FavoritesManager.getFavoriteTitles(c);
        for (CaseItem item : DataManager.allCases(c)) {
            final String id = item.id;
            final boolean custom = item.custom;
            final String title = item.title;
            String tags = join(item.keywords);
            String where = item.category + " " + join(item.regions);
            int[] ev = eval(q, new String[]{title, tags, where, item.symptoms, item.goals, item.explanation,
                    item.assessment, item.tip}, new int[]{45, 30, 20, 8, 4, 0, 0, 0});
            if (ev == null) continue;
            if (favorites != null && favorites.contains(title)) ev[1] += 6;
            out.add(make(c, PROTOCOL, "k:" + id, title, flat(item.category, 60), ev,
                    ctx -> ctx.startActivity(new Intent(ctx, CaseDetailActivity.class)
                            .putExtra("case_id", id)
                            .putExtra("is_custom", custom)
                            .putExtra("case_title", title))));
        }
    }

    private static void programs(Context c, Query q, List<Result> out) {
        for (TreatmentProgram t : TreatmentProgramManager.loadPrograms(c)) {
            final String id = t.id;
            int[] ev = eval(q, new String[]{t.title, t.diagnosis, join(t.regions), join(t.modalities), t.goals,
                    t.exercises, t.phases, t.notes, t.homeProgram}, new int[]{45, 25, 15, 10, 4, 0, 0, 0, 0});
            if (ev == null) continue;
            out.add(make(c, PROGRAM, "g:" + id, t.title, flat(t.diagnosis, 60), ev,
                    ctx -> ctx.startActivity(new Intent(ctx, TreatmentProgramDetailActivity.class)
                            .putExtra("program_id", id))));
        }
    }

    static List<Result> quick(Context c, Query q, boolean withProtocols) {
        List<Result> out = new ArrayList<>();
        books(c, q, out);
        files(c, q, out);
        indexTitles(c, q, out);
        notes(c, q, out);
        patients(c, q, out);
        if (withProtocols) protocols(c, q, out);
        programs(c, q, out);
        trim(out);
        return out;
    }

    static int quickCount(Context c, String raw) {
        Query q = Query.of(c, raw);
        return q == null ? 0 : quick(c, q, false).size();
    }

    private static String snippet(String text, int at) {
        int from = Math.max(0, at - SNIPPET_BEFORE);
        int to = Math.min(text.length(), at + SNIPPET_AFTER);
        if (from > 0) {
            int sp = text.indexOf(' ', from);
            if (sp >= 0 && sp < at) from = sp + 1;
        }
        if (to < text.length()) {
            int sp = text.lastIndexOf(' ', to);
            if (sp > at) to = sp;
        }
        String s = text.substring(from, to).trim();
        return (from > 0 ? "\u2026" : "") + s + (to < text.length() ? "\u2026" : "");
    }

    private static int count(String text, String phrase) {
        int n = 0;
        int at = 0;
        while (n < 5 && (at = text.indexOf(phrase, at)) >= 0) {
            n++;
            at += phrase.length();
        }
        return n;
    }

    private static void scan(Context c, Query q, SearchIndex.Entry e, SearchIndex.Pages pages, boolean fuzzyPass,
                             Set<String> seen, List<Result> out) {
        List<List<String>> variants = null;
        if (fuzzyPass) {
            variants = new ArrayList<>();
            for (String t : q.tokens) variants.add(pages.variants(t));
        }
        List<Result> found = new ArrayList<>();
        final String doc = e.title;
        for (int p = 0; p < pages.text.length; p++) {
            String t = pages.text[p];
            if (t.isEmpty() || seen.contains(e.key + ":" + p)) continue;
            int tier = -1;
            int at = -1;
            int score = 0;
            if (!fuzzyPass) {
                at = t.indexOf(q.phrase);
                if (at >= 0) {
                    tier = 0;
                    score = 50 + count(t, q.phrase) * 4;
                } else if (q.tokens.size() == 1 && has(t, q.tokens.get(0))) {
                    tier = 0;
                    String s = SearchNorm.stripAl(q.tokens.get(0));
                    at = Math.max(0, t.indexOf(s));
                    score = 46;
                } else {
                    boolean all = q.tokens.size() > 1;
                    for (String tok : q.tokens) {
                        if (!has(t, tok)) {
                            all = false;
                            break;
                        }
                    }
                    if (all) {
                        tier = 1;
                        score = 30;
                        at = Math.max(0, t.indexOf(SearchNorm.stripAl(q.tokens.get(0))));
                    } else {
                        for (String alt : q.alts) {
                            int a = altAt(t, alt);
                            if (a >= 0) {
                                tier = 1;
                                score = 26;
                                at = a;
                                break;
                            }
                        }
                    }
                }
            } else {
                boolean ok = true;
                for (List<String> vs : variants) {
                    int hit = -1;
                    for (String v : vs) {
                        int a = t.indexOf(v);
                        if (a >= 0) {
                            hit = a;
                            break;
                        }
                    }
                    if (hit < 0) {
                        ok = false;
                        break;
                    }
                    if (at < 0) at = hit;
                }
                if (ok) {
                    tier = 2;
                    score = 15;
                }
            }
            if (tier < 0) continue;
            Result r = new Result();
            r.type = PAGE;
            r.tier = tier;
            r.score = score;
            r.usage = SearchUsage.boost(c, e.usageKey());
            r.key = e.usageKey();
            r.title = snippet(t, Math.max(0, at));
            final int page = p;
            r.sub = doc + " \u2022 " + c.getString(R.string.pdft_page_n, p + 1);
            final String ref = e.ref;
            if (e.book) r.open = ctx -> openBook(ctx, ref, doc, page);
            else r.open = ctx -> openFile(ctx, ref, page);
            found.add(r);
            seen.add(e.key + ":" + p);
        }
        sort(found);
        out.addAll(found.size() > PER_DOC_PAGES ? found.subList(0, PER_DOC_PAGES) : found);
    }

    static List<Result> pages(Context c, Query q, AtomicInteger token, int mine) {
        List<SearchIndex.Entry> entries = SearchIndex.entries(c);
        List<Result> out = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (SearchIndex.Entry e : entries) {
            if (token.get() != mine) return null;
            SearchIndex.Pages pages = SearchIndex.load(c, e);
            if (pages != null) scan(c, q, e, pages, false, seen, out);
        }
        if (out.size() < FUZZY_BELOW) {
            for (SearchIndex.Entry e : entries) {
                if (token.get() != mine) return null;
                SearchIndex.Pages pages = SearchIndex.load(c, e);
                if (pages != null) scan(c, q, e, pages, true, seen, out);
            }
        }
        sort(out);
        return out.size() > MAX_PAGES ? new ArrayList<>(out.subList(0, MAX_PAGES)) : out;
    }
}
