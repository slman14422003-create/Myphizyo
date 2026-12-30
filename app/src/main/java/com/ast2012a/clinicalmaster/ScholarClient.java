package com.ast2012a.clinicalmaster;

import android.content.Context;
import android.text.Html;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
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
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

final class ScholarClient {
    static final int SORT_RELEVANCE = 0;
    static final int SORT_STRONG = 1;
    static final int SORT_NEWEST = 2;
    static final int SORT_PDF = 3;
    static final int SORT_COUNT = 4;

    static final int TYPE_ANY = 0;
    static final int TYPE_SYNTHESIS = 1;
    static final int TYPE_RCT = 2;
    static final int TYPE_GUIDE = 3;
    static final int TYPE_COUNT = 4;

    static final int PAGE_SIZE = 25;
    static final int PAGES_PER_FETCH = 2;

    private static final String UA = "Mozilla/5.0 (Linux; Android 12; Mobile) AppleWebKit/537.36 Chrome/120.0 Mobile Safari/537.36";
    private static final int MAX_JSON = 6 * 1024 * 1024;
    private static final long MAX_PDF = 200L * 1024 * 1024;
    private static final Set<String> STOP = new HashSet<>(Arrays.asList(
            "a", "an", "the", "and", "or", "of", "in", "on", "for", "to", "with", "by", "from", "at", "as", "is", "are",
            "was", "were", "be", "been", "what", "which", "who", "how", "why", "when", "does", "do", "did", "can",
            "could", "should", "would", "about", "into", "than", "that", "this", "these", "those", "it", "its", "there",
            "their", "any", "some", "me", "my", "give", "show", "find", "tell", "please", "best", "latest", "recent",
            "studies", "study", "research", "papers", "paper", "articles", "article", "references", "reference",
            "effect", "effects", "effectiveness", "using", "use", "after", "during", "between", "versus", "vs"));
    private static final Map<String, String[]> SYN = new HashMap<>();
    private static final ExecutorService POOL = Executors.newCachedThreadPool();

    static {
        SYN.put("physiotherapy", new String[]{"physical therapy", "physical therapist"});
        SYN.put("physiotherapist", new String[]{"physical therapist"});
        SYN.put("rehab", new String[]{"rehabilitation"});
        SYN.put("tens", new String[]{"transcutaneous electrical nerve stimulation"});
        SYN.put("ems", new String[]{"electrical muscle stimulation", "neuromuscular electrical stimulation"});
        SYN.put("nmes", new String[]{"neuromuscular electrical stimulation"});
        SYN.put("lbp", new String[]{"low back pain"});
        SYN.put("acl", new String[]{"anterior cruciate ligament"});
        SYN.put("tka", new String[]{"total knee arthroplasty"});
        SYN.put("oa", new String[]{"osteoarthritis"});
        SYN.put("kinesiotaping", new String[]{"kinesio taping"});
        SYN.put("stroke", new String[]{"cerebrovascular accident"});
        SYN.put("cp", new String[]{"cerebral palsy"});
        SYN.put("copd", new String[]{"chronic obstructive pulmonary disease"});
        SYN.put("sci", new String[]{"spinal cord injury"});
        SYN.put("ms", new String[]{"multiple sclerosis"});
        SYN.put("hamstring", new String[]{"hamstrings"});
        SYN.put("exercise", new String[]{"exercises", "exercise therapy"});
        SYN.put("tendinopathy", new String[]{"tendinitis", "tendinosis"});
        SYN.put("disc", new String[]{"disk"});
        SYN.put("herniation", new String[]{"herniated", "prolapse"});
    }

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
        String type = "";
        String note = "";
        int year;
        int cited;
        int influential;
        int sources;
        boolean oa;
        float score;
        long savedAt;

        JSONObject toJson(int abstractMax) {
            try {
                String ab = abstractText.length() > abstractMax ? abstractText.substring(0, abstractMax) : abstractText;
                return new JSONObject().put("k", key).put("t", title).put("a", authors).put("j", journal)
                        .put("d", doi).put("m", pmid).put("x", ab).put("p", pdfUrl).put("u", pageUrl)
                        .put("ty", type).put("n", note).put("y", year).put("c", cited).put("ic", influential)
                        .put("o", oa).put("s", savedAt);
            } catch (JSONException e) {
                return new JSONObject();
            }
        }

        static Ref fromJson(JSONObject o) {
            Ref r = new Ref();
            r.key = o.optString("k");
            r.title = o.optString("t");
            r.authors = o.optString("a");
            r.journal = o.optString("j");
            r.doi = o.optString("d");
            r.pmid = o.optString("m");
            r.abstractText = o.optString("x");
            r.pdfUrl = o.optString("p");
            r.pageUrl = o.optString("u");
            r.type = o.optString("ty");
            r.note = o.optString("n");
            r.year = o.optInt("y");
            r.cited = o.optInt("c");
            r.influential = o.optInt("ic");
            r.oa = o.optBoolean("o");
            r.savedAt = o.optLong("s");
            return r;
        }
    }

    static final class Options {
        boolean oaOnly;
        boolean recent;
        int sort;
        int type;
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

    static String translate(String text, String target) {
        if (text == null || text.trim().isEmpty() || PrivacyGuard.blocks(text)) return "";
        StringBuilder out = new StringBuilder();
        int from = 0;
        while (from < text.length()) {
            int to = Math.min(text.length(), from + 1400);
            if (to < text.length()) {
                int dot = text.lastIndexOf(". ", to);
                if (dot > from + 400) to = dot + 1;
            }
            String chunk = text.substring(from, to);
            try {
                String url = "https://translate.googleapis.com/translate_a/single?client=gtx&sl=auto&tl=" + target
                        + "&dt=t&ie=UTF-8&oe=UTF-8&q=" + URLEncoder.encode(chunk, "UTF-8");
                JSONArray root = new JSONArray(get(url, 8000, 15000));
                JSONArray parts = root.optJSONArray(0);
                if (parts == null) return out.length() == 0 ? text : out.toString().trim();
                for (int i = 0; i < parts.length(); i++) {
                    JSONArray p = parts.optJSONArray(i);
                    if (p != null) out.append(p.optString(0, ""));
                }
                out.append(' ');
            } catch (Exception e) {
                return out.length() == 0 ? "" : out.toString().trim();
            }
            from = to;
        }
        return out.toString().trim();
    }

    static String toEnglish(String q) {
        String t = translate(q, "en");
        return t.isEmpty() ? q : t;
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

    static List<Ref> fetch(String english, Options o) throws IOException {
        if (PrivacyGuard.blocks(english)) throw new IOException("blocked");
        List<String> words = keywords(english);
        if (words.isEmpty()) words.add(english.trim().toLowerCase(Locale.ROOT));
        List<Ref> merged = run(words, o);
        if (merged.isEmpty() && words.size() > 3 && o.page == 1) merged = run(words.subList(0, 3), o);
        return merged;
    }

    private static List<Ref> run(final List<String> words, final Options o) throws IOException {
        List<Future<List<Ref>>> jobs = new ArrayList<>();
        final boolean oa = o.oaOnly || o.sort == SORT_PDF;
        for (int p = 0; p < PAGES_PER_FETCH; p++) {
            final int page = o.page + p;
            jobs.add(POOL.submit(new Callable<List<Ref>>() {
                @Override
                public List<Ref> call() throws Exception {
                    return europePmc(words, o, oa, page);
                }
            }));
            if (o.type == TYPE_ANY) {
                jobs.add(POOL.submit(new Callable<List<Ref>>() {
                    @Override
                    public List<Ref> call() throws Exception {
                        return openAlex(join(words), o, oa, page);
                    }
                }));
            }
            jobs.add(POOL.submit(new Callable<List<Ref>>() {
                @Override
                public List<Ref> call() throws Exception {
                    return semanticScholar(join(words), o, oa, page);
                }
            }));
        }
        List<List<Ref>> parts = new ArrayList<>();
        int ok = 0;
        for (Future<List<Ref>> f : jobs) {
            try {
                parts.add(f.get(28, TimeUnit.SECONDS));
                ok++;
            } catch (Exception e) {
                f.cancel(true);
            }
        }
        if (ok == 0) throw new IOException("offline");
        return rank(merge(parts), words, o);
    }

    private static String join(List<String> words) {
        StringBuilder sb = new StringBuilder();
        for (String w : words) {
            if (sb.length() > 0) sb.append(' ');
            sb.append(w);
        }
        return sb.toString();
    }

    private static String clause(String k) {
        String[] alt = SYN.get(k);
        if (alt == null) return k;
        StringBuilder sb = new StringBuilder("(").append(k);
        for (String a : alt) sb.append(" OR \"").append(a).append("\"");
        return sb.append(")").toString();
    }

    private static List<Ref> europePmc(List<String> words, Options o, boolean oa, int page) throws Exception {
        int year = Calendar.getInstance().get(Calendar.YEAR);
        StringBuilder core = new StringBuilder();
        for (String w : words) {
            if (core.length() > 0) core.append(" AND ");
            core.append(clause(w));
        }
        StringBuilder filters = new StringBuilder();
        if (oa) filters.append(" AND OPEN_ACCESS:y");
        if (o.recent) filters.append(" AND PUB_YEAR:[").append(year - 4).append(" TO ").append(year).append("]");
        if (o.type == TYPE_SYNTHESIS) {
            filters.append(" AND (PUB_TYPE:\"Systematic Review\" OR PUB_TYPE:\"Meta-Analysis\")");
        } else if (o.type == TYPE_RCT) {
            filters.append(" AND PUB_TYPE:\"Randomized Controlled Trial\"");
        } else if (o.type == TYPE_GUIDE) {
            filters.append(" AND (PUB_TYPE:\"Practice Guideline\" OR PUB_TYPE:\"Guideline\")");
        }
        String sort = "";
        if (o.sort == SORT_STRONG) sort = "&sort=" + enc("CITED desc");
        if (o.sort == SORT_NEWEST) sort = "&sort=" + enc("P_PDATE_D desc");
        String fielded = "(TITLE:(" + core + ") OR ABSTRACT:(" + core + "))" + filters;
        List<Ref> out = epmcQuery(fielded, page, sort);
        if (out.isEmpty()) out = epmcQuery(core + filters.toString(), page, sort);
        return out;
    }

    private static List<Ref> epmcQuery(String q, int page, String sort) throws Exception {
        String url = "https://www.ebi.ac.uk/europepmc/webservices/rest/search?query=" + enc(q)
                + "&format=json&resultType=core&pageSize=" + PAGE_SIZE + "&page=" + page + sort;
        JSONObject root = new JSONObject(get(url, 10000, 22000));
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
            boolean preprint = "PPR".equals(r.optString("source"));
            JSONObject pl = r.optJSONObject("pubTypeList");
            JSONArray types = pl == null ? null : pl.optJSONArray("pubType");
            boolean retracted = false;
            String t = preprint ? "PRE" : "";
            if (types != null) {
                for (int k = 0; k < types.length(); k++) {
                    String pt = types.optString(k).toLowerCase(Locale.ROOT);
                    if (pt.contains("retract")) retracted = true;
                    if (pt.contains("randomized controlled")) t = "RCT";
                    else if (pt.contains("meta-analysis") && !"RCT".equals(t)) t = "MA";
                    else if (pt.contains("systematic review") && t.isEmpty()) t = "SR";
                    else if (pt.contains("guideline") && t.isEmpty()) t = "GUIDE";
                    else if (pt.equals("review") && t.isEmpty()) t = "REVIEW";
                    else if (pt.contains("clinical trial") && t.isEmpty()) t = "TRIAL";
                    else if (pt.contains("case report") && t.isEmpty()) t = "CASE";
                }
            }
            if (retracted) continue;
            ref.type = t;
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
            ref.sources = 1;
            out.add(ref);
        }
        return out;
    }

    private static List<Ref> openAlex(String text, Options o, boolean oa, int page) throws Exception {
        int year = Calendar.getInstance().get(Calendar.YEAR);
        List<String> filters = new ArrayList<>();
        filters.add("is_retracted:false");
        if (oa) filters.add("open_access.is_oa:true");
        if (o.recent) filters.add("from_publication_date:" + (year - 4) + "-01-01");
        StringBuilder f = new StringBuilder();
        for (String s : filters) {
            if (f.length() > 0) f.append(',');
            f.append(s);
        }
        String url = "https://api.openalex.org/works?search=" + enc(text) + "&per-page=" + PAGE_SIZE + "&page=" + page
                + "&filter=" + enc(f.toString())
                + "&select=" + enc("id,display_name,publication_year,doi,authorships,primary_location,cited_by_count,"
                + "abstract_inverted_index,open_access,best_oa_location,ids,type");
        if (o.sort == SORT_STRONG) url += "&sort=cited_by_count:desc";
        if (o.sort == SORT_NEWEST) url += "&sort=publication_date:desc";
        JSONObject root = new JSONObject(get(url, 10000, 22000));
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
            JSONObject oao = r.optJSONObject("open_access");
            ref.oa = oao != null && oao.optBoolean("is_oa");
            JSONObject best = r.optJSONObject("best_oa_location");
            if (best != null && !best.isNull("pdf_url")) ref.pdfUrl = best.optString("pdf_url");
            JSONObject ids = r.optJSONObject("ids");
            if (ids != null && !ids.isNull("pmid")) {
                String p = ids.optString("pmid");
                ref.pmid = p.substring(p.lastIndexOf('/') + 1).replace("/", "");
            }
            String type = r.isNull("type") ? "" : r.optString("type");
            if ("preprint".equals(type)) ref.type = "PRE";
            else if ("review".equals(type)) ref.type = "REVIEW";
            if (!ref.doi.isEmpty()) ref.pageUrl = "https://doi.org/" + ref.doi;
            else if (best != null && !best.isNull("landing_page_url")) ref.pageUrl = best.optString("landing_page_url");
            else ref.pageUrl = r.optString("id");
            ref.sources = 1;
            out.add(ref);
        }
        return out;
    }

    private static List<Ref> semanticScholar(String text, Options o, boolean oa, int page) throws Exception {
        int year = Calendar.getInstance().get(Calendar.YEAR);
        String url = "https://api.semanticscholar.org/graph/v1/paper/search?query=" + enc(text) + "&limit=" + PAGE_SIZE
                + "&offset=" + ((page - 1) * PAGE_SIZE) + "&fields=" + enc("title,authors,year,venue,journal,externalIds,"
                + "abstract,citationCount,influentialCitationCount,openAccessPdf,publicationTypes,isOpenAccess");
        if (o.recent) url += "&year=" + (year - 4) + "-";
        if (oa) url += "&openAccessPdf";
        if (o.type == TYPE_SYNTHESIS) url += "&publicationTypes=" + enc("MetaAnalysis,Review");
        else if (o.type == TYPE_RCT) url += "&publicationTypes=ClinicalTrial";
        else if (o.type == TYPE_GUIDE) return new ArrayList<>();
        JSONObject root = new JSONObject(get(url, 10000, 22000));
        JSONArray arr = root.optJSONArray("data");
        List<Ref> out = new ArrayList<>();
        if (arr == null) return out;
        for (int i = 0; i < arr.length(); i++) {
            JSONObject r = arr.optJSONObject(i);
            if (r == null) continue;
            Ref ref = new Ref();
            ref.title = clean(r.optString("title"));
            if (ref.title.isEmpty()) continue;
            ref.year = r.optInt("year");
            ref.cited = r.optInt("citationCount");
            ref.influential = r.optInt("influentialCitationCount");
            ref.abstractText = r.isNull("abstract") ? "" : clean(r.optString("abstract"));
            JSONArray au = r.optJSONArray("authors");
            StringBuilder names = new StringBuilder();
            if (au != null) {
                for (int k = 0; k < au.length() && k < 40; k++) {
                    JSONObject a = au.optJSONObject(k);
                    if (a == null) continue;
                    if (names.length() > 0) names.append(", ");
                    names.append(a.optString("name"));
                }
            }
            ref.authors = shortAuthors(names.toString());
            JSONObject jn = r.optJSONObject("journal");
            String venue = jn != null && !jn.isNull("name") ? jn.optString("name") : "";
            ref.journal = venue.isEmpty() && !r.isNull("venue") ? r.optString("venue") : venue;
            JSONObject ext = r.optJSONObject("externalIds");
            if (ext != null) {
                if (!ext.isNull("DOI")) ref.doi = ext.optString("DOI");
                if (!ext.isNull("PubMed")) ref.pmid = ext.optString("PubMed");
            }
            JSONObject pdf = r.optJSONObject("openAccessPdf");
            if (pdf != null && !pdf.isNull("url")) ref.pdfUrl = pdf.optString("url");
            ref.oa = r.optBoolean("isOpenAccess") || !ref.pdfUrl.isEmpty();
            JSONArray pt = r.optJSONArray("publicationTypes");
            if (pt != null) {
                for (int k = 0; k < pt.length(); k++) {
                    String t = pt.optString(k);
                    if ("MetaAnalysis".equals(t)) ref.type = "MA";
                    else if ("Review".equals(t) && ref.type.isEmpty()) ref.type = "REVIEW";
                    else if ("ClinicalTrial".equals(t) && ref.type.isEmpty()) ref.type = "TRIAL";
                    else if ("CaseReport".equals(t) && ref.type.isEmpty()) ref.type = "CASE";
                }
            }
            if (!ref.doi.isEmpty()) ref.pageUrl = "https://doi.org/" + ref.doi;
            else if (!ref.pmid.isEmpty()) ref.pageUrl = "https://pubmed.ncbi.nlm.nih.gov/" + ref.pmid + "/";
            else ref.pageUrl = "https://www.semanticscholar.org/search?q=" + enc(ref.title);
            ref.sources = 1;
            out.add(ref);
        }
        return out;
    }

    private static String abstractOf(JSONObject inv) {
        if (inv == null) return "";
        Map<Integer, String> at = new HashMap<>();
        int max = -1;
        Iterator<String> it = inv.keys();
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
        for (int i = 0; i <= max && sb.length() < 2400; i++) {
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
        if (!r.pmid.isEmpty()) return "m:" + r.pmid;
        String t = r.title.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9\\p{L}]", "");
        return "t:" + (t.length() > 90 ? t.substring(0, 90) : t);
    }

    private static List<Ref> merge(List<List<Ref>> parts) {
        List<Ref> out = new ArrayList<>();
        Map<String, Ref> seen = new HashMap<>();
        Map<String, Ref> byTitle = new HashMap<>();
        int max = 0;
        for (List<Ref> p : parts) max = Math.max(max, p.size());
        for (int i = 0; i < max; i++) {
            for (List<Ref> src : parts) {
                if (i >= src.size()) continue;
                Ref r = src.get(i);
                String k = norm(r);
                String tk = "t:" + r.title.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9\\p{L}]", "");
                Ref old = seen.get(k);
                if (old == null) old = byTitle.get(tk);
                if (old == null) {
                    r.key = Integer.toHexString(k.hashCode());
                    seen.put(k, r);
                    byTitle.put(tk, r);
                    out.add(r);
                } else {
                    if (old.pdfUrl.isEmpty()) old.pdfUrl = r.pdfUrl;
                    if (old.abstractText.length() < r.abstractText.length()) old.abstractText = r.abstractText;
                    if (old.journal.isEmpty()) old.journal = r.journal;
                    if (old.pmid.isEmpty()) old.pmid = r.pmid;
                    if (old.doi.isEmpty()) old.doi = r.doi;
                    if (old.type.isEmpty() || "PRE".equals(old.type)) old.type = r.type.isEmpty() ? old.type : r.type;
                    old.cited = Math.max(old.cited, r.cited);
                    old.influential = Math.max(old.influential, r.influential);
                    old.oa = old.oa || r.oa;
                    old.sources++;
                }
            }
        }
        return out;
    }

    private static float typeBonus(String t) {
        switch (t) {
            case "SR":
            case "MA":
                return 1.3f;
            case "RCT":
                return 1.1f;
            case "GUIDE":
                return 1.1f;
            case "TRIAL":
                return 0.5f;
            case "REVIEW":
                return 0.4f;
            case "PRE":
                return -1.0f;
            case "CASE":
                return -0.4f;
            default:
                return 0f;
        }
    }

    private static List<Ref> rank(List<Ref> all, List<String> words, final Options o) {
        int year = Calendar.getInstance().get(Calendar.YEAR);
        List<Ref> kept = new ArrayList<>();
        for (Ref r : all) {
            if (o.type == TYPE_SYNTHESIS && !("SR".equals(r.type) || "MA".equals(r.type) || "REVIEW".equals(r.type))) continue;
            if (o.type == TYPE_RCT && !("RCT".equals(r.type) || "TRIAL".equals(r.type))) continue;
            if (o.type == TYPE_GUIDE && !"GUIDE".equals(r.type)) continue;
            String title = r.title.toLowerCase(Locale.ROOT);
            String abs = r.abstractText.toLowerCase(Locale.ROOT);
            int t = 0;
            int a = 0;
            for (String w : words) {
                if (title.contains(w)) t++;
                else if (alt(title, w)) t++;
                if (abs.contains(w)) a++;
                else if (alt(abs, w)) a++;
            }
            float n = Math.max(1, words.size());
            float s = 3f * (t / n) + 1.2f * (a / n) + (r.pmid.isEmpty() ? 0f : 1.2f) + typeBonus(r.type)
                    + (float) Math.log10(1 + r.cited) * 0.6f + (r.oa ? 0.3f : 0f)
                    + (r.year >= year - 5 ? 0.3f : 0f) + (r.sources > 1 ? 0.5f : 0f);
            r.score = s;
            kept.add(r);
        }
        Comparator<Ref> byScore = new Comparator<Ref>() {
            @Override
            public int compare(Ref x, Ref y) {
                return Float.compare(y.score, x.score);
            }
        };
        Comparator<Ref> cmp;
        switch (o.sort) {
            case SORT_STRONG:
                cmp = new Comparator<Ref>() {
                    @Override
                    public int compare(Ref x, Ref y) {
                        int c = Integer.compare(y.cited + 3 * y.influential, x.cited + 3 * x.influential);
                        return c != 0 ? c : Float.compare(y.score, x.score);
                    }
                };
                break;
            case SORT_NEWEST:
                cmp = new Comparator<Ref>() {
                    @Override
                    public int compare(Ref x, Ref y) {
                        int c = Integer.compare(y.year, x.year);
                        return c != 0 ? c : Float.compare(y.score, x.score);
                    }
                };
                break;
            case SORT_PDF:
                cmp = new Comparator<Ref>() {
                    @Override
                    public int compare(Ref x, Ref y) {
                        int c = Boolean.compare(!y.pdfUrl.isEmpty(), !x.pdfUrl.isEmpty());
                        return c != 0 ? c : Float.compare(y.score, x.score);
                    }
                };
                break;
            default:
                cmp = byScore;
        }
        Collections.sort(kept, cmp);
        return kept;
    }

    private static boolean alt(String text, String word) {
        String[] a = SYN.get(word);
        if (a == null) return false;
        for (String s : a) if (text.contains(s)) return true;
        return false;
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

    static String safeUrl(String url) {
        if (url == null) return null;
        String u = url.trim().replaceFirst("(?i)^http://", "https://");
        try {
            URL parsed = new URL(u);
            String host = parsed.getHost().toLowerCase(Locale.ROOT);
            if (!"https".equals(parsed.getProtocol()) || parsed.getUserInfo() != null) return null;
            if (host.isEmpty() || host.indexOf('.') < 0 || host.indexOf(':') >= 0
                    || host.matches("[0-9.]+") || host.endsWith(".local") || host.endsWith(".")
                    || host.endsWith(".localhost") || host.endsWith(".internal")) return null;
            return u;
        } catch (java.net.MalformedURLException e) {
            return null;
        }
    }

    static String downloadPdf(Context ctx, String url, String title) throws IOException {
        String current = safeUrl(url);
        for (int hop = 0; hop < 7; hop++) {
            if (current == null) throw new IOException("unsafe url");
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
                    current = safeUrl(new URL(new URL(current), loc).toString());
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
                        try (InputStream src = new FileInputStream(tmp); OutputStream out = new FileOutputStream(dest)) {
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
