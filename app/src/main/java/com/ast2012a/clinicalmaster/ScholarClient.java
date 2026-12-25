package com.ast2012a.clinicalmaster;

import android.content.Context;
import android.text.Html;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

final class ScholarClient {
    static final int SORT_RELEVANCE = 0;
    static final int SORT_CITED = 1;
    static final int SORT_NEWEST = 2;
    static final int PAGE_SIZE = 10;

    private static final String UA = "Mozilla/5.0 (Linux; Android 12; Mobile) AppleWebKit/537.36 Chrome/120.0 Mobile Safari/537.36";
    private static final int MAX_JSON = 4 * 1024 * 1024;
    private static final long MAX_PDF = 200L * 1024 * 1024;
    private static final Set<String> STOP = new HashSet<>(Arrays.asList(
            "a", "an", "the", "and", "or", "of", "in", "on", "for", "to", "with", "by", "from", "at", "as", "is", "are",
            "was", "were", "be", "been", "what", "which", "who", "how", "why", "when", "does", "do", "did", "can",
            "could", "should", "would", "about", "into", "than", "that", "this", "these", "those", "it", "its", "there",
            "their", "any", "some", "me", "my", "give", "show", "find", "tell", "please", "effect", "effects", "best",
            "latest", "recent", "studies", "study", "research", "papers", "paper", "articles", "article", "references"));
    private static final ExecutorService POOL = Executors.newCachedThreadPool();

    static final class Ref {
        String key = "";
        String title = "";
        String authors = "";
        String journal = "";
        String doi = "";
        String pmid = "";
        String abstractText = "";
        String pdfUrl = "";
        String pageUrl = "";
        int year;
        int cited;
        boolean oa;
    }

    static final class Options {
        boolean oaOnly;
        boolean recent;
        int sort;
        int page = 1;
    }

    private ScholarClient() {
    }

    static boolean needsTranslation(String q) {
        for (int i = 0; i < q.length(); i++) {
            if (q.charAt(i) > 127 && Character.isLetter(q.charAt(i))) return true;
        }
        return false;
    }

    static String toEnglish(String q) {
        try {
            String url = "https://translate.googleapis.com/translate_a/single?client=gtx&sl=auto&tl=en&dt=t&ie=UTF-8&oe=UTF-8&q="
                    + URLEncoder.encode(q, "UTF-8");
            JSONArray root = new JSONArray(get(url, 8000, 12000));
            JSONArray parts = root.optJSONArray(0);
            if (parts == null) return q;
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < parts.length(); i++) {
                JSONArray p = parts.optJSONArray(i);
                if (p != null) sb.append(p.optString(0, ""));
            }
            String out = sb.toString().trim();
            return out.isEmpty() ? q : out;
        } catch (Exception e) {
            return q;
        }
    }

    static List<String> keywords(String english) {
        Set<String> out = new LinkedHashSet<>();
        for (String t : english.toLowerCase(Locale.ROOT).split("[^a-z0-9\\-]+")) {
            if (t.length() < 2 || STOP.contains(t)) continue;
            out.add(t);
            if (out.size() >= 8) break;
        }
        return new ArrayList<>(out);
    }

    private static String get(String url, int connectMs, int readMs) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        try {
            c.setConnectTimeout(connectMs);
            c.setReadTimeout(readMs);
            c.setUseCaches(false);
            c.setRequestProperty("User-Agent", UA);
            c.setRequestProperty("Accept", "application/json");
            int code = c.getResponseCode();
            if (code != 200) throw new IOException("http " + code);
            try (InputStream in = new BufferedInputStream(c.getInputStream())) {
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                byte[] buf = new byte[16384];
                int n;
                while ((n = in.read(buf)) > 0) {
                    out.write(buf, 0, n);
                    if (out.size() > MAX_JSON) throw new IOException("too large");
                }
                return out.toString("UTF-8");
            }
        } finally {
            c.disconnect();
        }
    }

    private static String enc(String s) {
        try {
            return URLEncoder.encode(s, "UTF-8");
        } catch (Exception e) {
            return s;
        }
    }

    static List<Ref> search(String english, Options o) throws IOException {
        List<String> words = keywords(english);
        if (words.isEmpty()) words.add(english.trim().toLowerCase(Locale.ROOT));
        List<Ref> merged = run(words, o);
        if (merged.isEmpty() && words.size() > 3 && o.page == 1) {
            merged = run(words.subList(0, 3), o);
        }
        return merged;
    }

    private static List<Ref> run(final List<String> words, final Options o) throws IOException {
        final String text = join(words);
        Future<List<Ref>> a = POOL.submit(new Callable<List<Ref>>() {
            @Override
            public List<Ref> call() throws Exception {
                return europePmc(text, o);
            }
        });
        Future<List<Ref>> b = POOL.submit(new Callable<List<Ref>>() {
            @Override
            public List<Ref> call() throws Exception {
                return openAlex(text, o);
            }
        });
        List<Ref> first = null;
        List<Ref> second = null;
        boolean failed = false;
        try {
            first = a.get();
        } catch (Exception e) {
            failed = true;
        }
        try {
            second = b.get();
        } catch (Exception e) {
            if (failed) throw new IOException("offline");
        }
        return merge(first, second);
    }

    private static String join(List<String> words) {
        StringBuilder sb = new StringBuilder();
        for (String w : words) {
            if (sb.length() > 0) sb.append(' ');
            sb.append(w);
        }
        return sb.toString();
    }

    private static List<Ref> europePmc(String text, Options o) throws Exception {
        int year = Calendar.getInstance().get(Calendar.YEAR);
        StringBuilder q = new StringBuilder(text);
        if (o.oaOnly) q.append(" AND OPEN_ACCESS:y");
        if (o.recent) q.append(" AND PUB_YEAR:[").append(year - 4).append(" TO ").append(year).append("]");
        String url = "https://www.ebi.ac.uk/europepmc/webservices/rest/search?query=" + enc(q.toString())
                + "&format=json&resultType=core&pageSize=" + PAGE_SIZE + "&page=" + o.page;
        if (o.sort == SORT_CITED) url += "&sort=" + enc("CITED desc");
        if (o.sort == SORT_NEWEST) url += "&sort=" + enc("P_PDATE_D desc");
        JSONObject root = new JSONObject(get(url, 10000, 20000));
        JSONObject list = root.optJSONObject("resultList");
        JSONArray arr = list == null ? null : list.optJSONArray("result");
        List<Ref> out = new ArrayList<>();
        if (arr == null) return out;
        for (int i = 0; i < arr.length(); i++) {
            JSONObject r = arr.optJSONObject(i);
            if (r == null) continue;
            Ref ref = new Ref();
            ref.title = clean(r.optString("title"));
            if (ref.title.isEmpty()) continue;
            ref.authors = shortAuthors(r.optString("authorString"));
            JSONObject ji = r.optJSONObject("journalInfo");
            JSONObject jj = ji == null ? null : ji.optJSONObject("journal");
            ref.journal = jj != null ? jj.optString("title") : r.optString("journalTitle");
            ref.year = r.optInt("pubYear");
            ref.doi = r.optString("doi");
            ref.pmid = r.optString("pmid");
            ref.cited = r.optInt("citedByCount");
            ref.abstractText = clean(Html.fromHtml(r.optString("abstractText"), Html.FROM_HTML_MODE_LEGACY).toString());
            ref.oa = "Y".equalsIgnoreCase(r.optString("isOpenAccess"));
            JSONObject fl = r.optJSONObject("fullTextUrlList");
            JSONArray urls = fl == null ? null : fl.optJSONArray("fullTextUrl");
            if (urls != null) {
                for (int k = 0; k < urls.length(); k++) {
                    JSONObject u = urls.optJSONObject(k);
                    if (u == null) continue;
                    String code = u.optString("availabilityCode");
                    if ("pdf".equalsIgnoreCase(u.optString("documentStyle")) && ("OA".equals(code) || "F".equals(code))) {
                        ref.pdfUrl = u.optString("url");
                        break;
                    }
                }
            }
            String pmcid = r.optString("pmcid");
            if (ref.pdfUrl.isEmpty() && ref.oa && !pmcid.isEmpty()) {
                ref.pdfUrl = "https://europepmc.org/backend/ptpmcrender.fcgi?accid=" + pmcid + "&blobtype=pdf";
            }
            if (!ref.doi.isEmpty()) ref.pageUrl = "https://doi.org/" + ref.doi;
            else if (!ref.pmid.isEmpty()) ref.pageUrl = "https://pubmed.ncbi.nlm.nih.gov/" + ref.pmid + "/";
            else ref.pageUrl = "https://europepmc.org/article/" + r.optString("source") + "/" + r.optString("id");
            out.add(ref);
        }
        return out;
    }

    private static List<Ref> openAlex(String text, Options o) throws Exception {
        int year = Calendar.getInstance().get(Calendar.YEAR);
        List<String> filters = new ArrayList<>();
        if (o.oaOnly) filters.add("open_access.is_oa:true");
        if (o.recent) filters.add("from_publication_date:" + (year - 4) + "-01-01");
        String url = "https://api.openalex.org/works?search=" + enc(text) + "&per-page=" + PAGE_SIZE + "&page=" + o.page
                + "&select=" + enc("id,display_name,publication_year,doi,authorships,primary_location,cited_by_count,"
                + "abstract_inverted_index,open_access,best_oa_location,ids");
        if (!filters.isEmpty()) {
            StringBuilder f = new StringBuilder();
            for (String s : filters) {
                if (f.length() > 0) f.append(',');
                f.append(s);
            }
            url += "&filter=" + enc(f.toString());
        }
        if (o.sort == SORT_CITED) url += "&sort=cited_by_count:desc";
        if (o.sort == SORT_NEWEST) url += "&sort=publication_date:desc";
        JSONObject root = new JSONObject(get(url, 10000, 20000));
        JSONArray arr = root.optJSONArray("results");
        List<Ref> out = new ArrayList<>();
        if (arr == null) return out;
        for (int i = 0; i < arr.length(); i++) {
            JSONObject r = arr.optJSONObject(i);
            if (r == null) continue;
            Ref ref = new Ref();
            ref.title = clean(r.optString("display_name"));
            if (ref.title.isEmpty() || "null".equals(ref.title)) continue;
            ref.year = r.optInt("publication_year");
            String doi = r.isNull("doi") ? "" : r.optString("doi");
            ref.doi = doi.replace("https://doi.org/", "");
            ref.cited = r.optInt("cited_by_count");
            JSONArray au = r.optJSONArray("authorships");
            StringBuilder names = new StringBuilder();
            if (au != null) {
                for (int k = 0; k < au.length() && k < 40; k++) {
                    JSONObject a = au.optJSONObject(k);
                    JSONObject ad = a == null ? null : a.optJSONObject("author");
                    if (ad == null) continue;
                    if (names.length() > 0) names.append(", ");
                    names.append(ad.optString("display_name"));
                }
            }
            ref.authors = shortAuthors(names.toString());
            JSONObject pl = r.optJSONObject("primary_location");
            JSONObject src = pl == null ? null : pl.optJSONObject("source");
            ref.journal = src == null || src.isNull("display_name") ? "" : src.optString("display_name");
            ref.abstractText = abstractOf(r.optJSONObject("abstract_inverted_index"));
            JSONObject oa = r.optJSONObject("open_access");
            ref.oa = oa != null && oa.optBoolean("is_oa");
            JSONObject best = r.optJSONObject("best_oa_location");
            if (best != null && !best.isNull("pdf_url")) ref.pdfUrl = best.optString("pdf_url");
            JSONObject ids = r.optJSONObject("ids");
            if (ids != null && !ids.isNull("pmid")) {
                String p = ids.optString("pmid");
                ref.pmid = p.substring(p.lastIndexOf('/') + 1).replace("/", "");
            }
            if (!ref.doi.isEmpty()) ref.pageUrl = "https://doi.org/" + ref.doi;
            else if (best != null && !best.isNull("landing_page_url")) ref.pageUrl = best.optString("landing_page_url");
            else ref.pageUrl = r.optString("id");
            out.add(ref);
        }
        return out;
    }

    private static String abstractOf(JSONObject inv) {
        if (inv == null) return "";
        Map<Integer, String> at = new HashMap<>();
        int max = -1;
        java.util.Iterator<String> it = inv.keys();
        while (it.hasNext()) {
            String w = it.next();
            JSONArray pos = inv.optJSONArray(w);
            if (pos == null) continue;
            for (int i = 0; i < pos.length(); i++) {
                int p = pos.optInt(i);
                at.put(p, w);
                if (p > max) max = p;
            }
        }
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i <= max && sb.length() < 1800; i++) {
            String w = at.get(i);
            if (w == null) continue;
            if (sb.length() > 0) sb.append(' ');
            sb.append(w);
        }
        return sb.toString();
    }

    private static String clean(String s) {
        if (s == null) return "";
        String t = s.replaceAll("\\s+", " ").trim();
        while (t.endsWith(".")) t = t.substring(0, t.length() - 1).trim();
        return t;
    }

    private static String shortAuthors(String s) {
        if (s == null || s.isEmpty()) return "";
        String t = s.trim();
        if (t.endsWith(".")) t = t.substring(0, t.length() - 1);
        String[] parts = t.split(",\\s*");
        if (parts.length <= 3) return t;
        return parts[0] + ", " + parts[1] + ", " + parts[2] + " et al.";
    }

    private static String norm(Ref r) {
        if (!r.doi.isEmpty()) return "d:" + r.doi.toLowerCase(Locale.ROOT);
        String t = r.title.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9\\p{L}]", "");
        return "t:" + (t.length() > 90 ? t.substring(0, 90) : t);
    }

    private static List<Ref> merge(List<Ref> a, List<Ref> b) {
        List<Ref> out = new ArrayList<>();
        Map<String, Ref> seen = new HashMap<>();
        int n = Math.max(a == null ? 0 : a.size(), b == null ? 0 : b.size());
        for (int i = 0; i < n; i++) {
            for (int s = 0; s < 2; s++) {
                List<Ref> src = s == 0 ? a : b;
                if (src == null || i >= src.size()) continue;
                Ref r = src.get(i);
                String k = norm(r);
                Ref old = seen.get(k);
                if (old == null) {
                    r.key = Integer.toHexString(k.hashCode());
                    seen.put(k, r);
                    out.add(r);
                } else {
                    if (old.pdfUrl.isEmpty()) old.pdfUrl = r.pdfUrl;
                    if (old.abstractText.isEmpty()) old.abstractText = r.abstractText;
                    if (old.journal.isEmpty()) old.journal = r.journal;
                    if (old.pmid.isEmpty()) old.pmid = r.pmid;
                    old.cited = Math.max(old.cited, r.cited);
                    old.oa = old.oa || r.oa;
                }
            }
        }
        return out;
    }

    static String citation(Ref r) {
        StringBuilder sb = new StringBuilder();
        if (!r.authors.isEmpty()) sb.append(r.authors).append(". ");
        sb.append(r.title).append(". ");
        if (!r.journal.isEmpty()) sb.append(r.journal).append(". ");
        if (r.year > 0) sb.append(r.year).append(". ");
        if (!r.doi.isEmpty()) sb.append("doi:").append(r.doi);
        else if (!r.pmid.isEmpty()) sb.append("PMID: ").append(r.pmid);
        return sb.toString().trim();
    }

    static String downloadPdf(Context ctx, String url, String title) throws IOException {
        String current = url.replace("http://", "https://");
        for (int hop = 0; hop < 7; hop++) {
            HttpURLConnection c = (HttpURLConnection) new URL(current).openConnection();
            try {
                c.setInstanceFollowRedirects(false);
                c.setConnectTimeout(12000);
                c.setReadTimeout(40000);
                c.setRequestProperty("User-Agent", UA);
                c.setRequestProperty("Accept", "application/pdf,*/*;q=0.8");
                int code = c.getResponseCode();
                if (code == 301 || code == 302 || code == 303 || code == 307 || code == 308) {
                    String loc = c.getHeaderField("Location");
                    if (loc == null) throw new IOException("redirect");
                    current = new URL(new URL(current), loc).toString().replace("http://", "https://");
                    continue;
                }
                if (code != 200) throw new IOException("http " + code);
                try (InputStream in = new BufferedInputStream(c.getInputStream())) {
                    byte[] head = new byte[1024];
                    int got = 0;
                    int n;
                    while (got < head.length && (n = in.read(head, got, head.length - got)) > 0) got += n;
                    String start = new String(head, 0, got, StandardCharsets.ISO_8859_1);
                    if (!start.contains("%PDF-")) throw new IOException("not pdf");
                    String name = LocalFileStore.uniqueName(ctx, cut(title) + ".pdf");
                    File tmp = new File(ctx.getCacheDir(), "dl_" + System.nanoTime() + ".part");
                    long total = got;
                    try (OutputStream out = new FileOutputStream(tmp)) {
                        out.write(head, 0, got);
                        byte[] buf = new byte[32768];
                        while ((n = in.read(buf)) > 0) {
                            out.write(buf, 0, n);
                            total += n;
                            if (total > MAX_PDF) throw new IOException("too large");
                        }
                    } catch (IOException e) {
                        tmp.delete();
                        throw e;
                    }
                    File dest = LocalFileStore.file(ctx, name);
                    if (!tmp.renameTo(dest)) {
                        try (InputStream src = new java.io.FileInputStream(tmp); OutputStream out = new FileOutputStream(dest)) {
                            byte[] buf = new byte[32768];
                            while ((n = src.read(buf)) > 0) out.write(buf, 0, n);
                        } finally {
                            tmp.delete();
                        }
                    }
                    return name;
                }
            } finally {
                c.disconnect();
            }
        }
        throw new IOException("redirects");
    }

    private static String cut(String title) {
        String t = title == null ? "" : title.trim();
        if (t.length() > 90) t = t.substring(0, 90).trim();
        return t.isEmpty() ? "article" : t;
    }
}
