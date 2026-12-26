package com.ast2012a.clinicalmaster;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public class DataManager {
    private static List<JSONObject> userGuideCache;

    private static List<CaseItem> customCasesCache;
    private static String userGuideLang;

    static final String CUSTOM_FILE = "custom_cases.json";

    public static List<JSONObject> loadUserGuide(Context ctx) {
        String lang = ctx.getResources().getConfiguration().getLocales().get(0).getLanguage();
        boolean english = !"ar".equals(lang);
        if (userGuideCache != null && lang.equals(userGuideLang)) return userGuideCache;
        userGuideCache = new ArrayList<>();
        userGuideLang = lang;
        try {
            String json = readAsset(ctx, java.util.Locale.getDefault().getLanguage().equals("tr") ? "user_guide_tr.json" : java.util.Locale.getDefault().getLanguage().equals("fa") ? "user_guide_fa.json" : english ? "user_guide_en.json" : "user_guide.json");
            JSONArray arr = new JSONArray(json);
            for (int i = 0; i < arr.length(); i++) {
                userGuideCache.add(arr.getJSONObject(i));
            }
        } catch (Exception e) {
            android.util.Log.e("DataIO", e.getClass().getSimpleName());
        }
        return userGuideCache;
    }

    private static String readAsset(Context ctx, String name) throws IOException {
        InputStream is = ctx.getAssets().open(name);
        BufferedReader reader = new BufferedReader(new InputStreamReader(is, StandardCharsets.UTF_8));
        StringBuilder sb = new StringBuilder();
        String line;
        while ((line = reader.readLine()) != null) sb.append(line).append('\n');
        reader.close();
        return sb.toString();
    }

    private static File customFile(Context ctx) {
        return new File(ctx.getFilesDir(), CUSTOM_FILE);
    }

    public static List<CaseItem> loadCustomCases(Context ctx) {
        if (customCasesCache != null) return customCasesCache;
        List<CaseItem> list = new ArrayList<>();
        File f = customFile(ctx);
        if (!f.exists()) {
            customCasesCache = list;
            return list;
        }
        try {
            byte[] data = LocalIo.read(ctx, CUSTOM_FILE);
            JSONArray arr = new JSONArray(data == null ? "[]" : new String(data, StandardCharsets.UTF_8));
            for (int i = 0; i < arr.length(); i++) {
                list.add(CaseItem.fromJson(arr.getJSONObject(i)));
            }
        } catch (Exception e) {
            android.util.Log.e("DataIO", e.getClass().getSimpleName());
        }
        customCasesCache = list;
        return list;
    }

    public static void saveCustomCases(Context ctx, List<CaseItem> cases) {
        try {
            JSONArray arr = new JSONArray();
            for (CaseItem c : cases) arr.put(c.toJson());
            LocalIo.writeAtomic(ctx, CUSTOM_FILE, arr.toString().getBytes(StandardCharsets.UTF_8));
            customCasesCache = new ArrayList<>(cases);
        } catch (IOException | JSONException e) {
            android.util.Log.e("DataIO", e.getClass().getSimpleName());
        }
    }

    public static List<CaseItem> allCases(Context ctx) {
        return new ArrayList<>(loadCustomCases(ctx));
    }

    public static CaseItem addCustomCase(Context ctx, CaseItem fields) {
        List<CaseItem> cases = loadCustomCases(ctx);
        fields.id = UUID.randomUUID().toString().substring(0, 12);
        fields.custom = true;
        cases.add(fields);
        saveCustomCases(ctx, cases);
        return fields;
    }

    public static CaseItem updateCustomCase(Context ctx, String id, CaseItem fields) {
        List<CaseItem> cases = loadCustomCases(ctx);
        for (int i = 0; i < cases.size(); i++) {
            if (id.equals(cases.get(i).id)) {
                fields.id = id;
                fields.custom = true;
                cases.set(i, fields);
                saveCustomCases(ctx, cases);
                return fields;
            }
        }
        return null;
    }

    public static void deleteCustomCase(Context ctx, String id) {
        List<CaseItem> cases = loadCustomCases(ctx);
        List<CaseItem> filtered = new ArrayList<>();
        for (CaseItem c : cases) if (!id.equals(c.id)) filtered.add(c);
        saveCustomCases(ctx, filtered);
    }

    public static void clearAllCustomCases(Context ctx) {
        saveCustomCases(ctx, new ArrayList<>());
    }

    private static final Map<String, String[]> SYNONYMS = new HashMap<>();
    static {
        SYNONYMS.put("خشونه", new String[]{"التهاب المفصل", "استيوارثرايتس", "osteoarthritis", "oa"});
        SYNONYMS.put("الركبه", new String[]{"ركبه", "knee"});
        SYNONYMS.put("الرقبه", new String[]{"رقبه", "عنق", "neck", "cervical"});
        SYNONYMS.put("الظهر", new String[]{"ظهر", "عمود فقري", "back", "spine"});
        SYNONYMS.put("الكتف", new String[]{"كتف", "shoulder"});
        SYNONYMS.put("عرق النسا", new String[]{"نسا", "sciatica", "وجع النسا"});
        SYNONYMS.put("انزلاق غضروفي", new String[]{"ديسك", "disc", "غضروف"});
        SYNONYMS.put("شلل", new String[]{"فالج", "paralysis", "palsy"});
        SYNONYMS.put("جلطه", new String[]{"سكته دماغيه", "stroke", "cva"});
        SYNONYMS.put("تنميل", new String[]{"خدر", "numbness", "tingling"});
        SYNONYMS.put("الم", new String[]{"وجع", "الآم", "pain", "وجعا"});
        SYNONYMS.put("تورم", new String[]{"انتفاخ", "swelling", "edema"});
        SYNONYMS.put("تشنج", new String[]{"تقلص", "spasm", "cramp"});
        SYNONYMS.put("ضعف", new String[]{"ضمور", "weakness", "atrophy"});
        SYNONYMS.put("التهاب", new String[]{"الم مزمن", "inflammation", "itis"});
        SYNONYMS.put("كسر", new String[]{"فراكشر", "fracture"});
        SYNONYMS.put("سكري", new String[]{"سكر", "diabetes", "diabetic"});
        SYNONYMS.put("بعد الولاده", new String[]{"نفاس", "postpartum", "postnatal"});
        SYNONYMS.put("الكوع", new String[]{"مرفق", "elbow", "تنس البو"});
        SYNONYMS.put("القدم", new String[]{"كف القدم", "foot"});
        SYNONYMS.put("الكاحل", new String[]{"ankle", "التواء"});
        SYNONYMS.put("الفخذ", new String[]{"thigh", "hip femoral"});
        SYNONYMS.put("الورك", new String[]{"مفصل الحوض", "hip"});
        SYNONYMS.put("شد عضلي", new String[]{"تمزق عضلي", "muscle strain", "شد"});
        SYNONYMS.put("الصداع", new String[]{"صداع", "headache", "شقيقه"});
        SYNONYMS.put("الدوالي", new String[]{"دوالي", "varicose"});
        SYNONYMS.put("تيبس", new String[]{"تصلب", "stiffness"});
        SYNONYMS.put("استرخاء", new String[]{"استرخاء عضلي", "relaxation"});
        SYNONYMS.put("دوره دمويه", new String[]{"الدوره الدمويه", "circulation", "تروية"});
        SYNONYMS.put("اصبع الزناد", new String[]{"إصبع الزناد", "trigger finger", "تيبس اصبع"});
        SYNONYMS.put("دي كيرفان", new String[]{"de quervain", "التهاب غمد الوتر", "الم قاعدة الابهام"});
        SYNONYMS.put("كوع لاعب الغولف", new String[]{"golfer's elbow", "التهاب اللقيمة الانسية", "الم داخل المرفق"});
        SYNONYMS.put("اخيل", new String[]{"وتر اخيل", "achilles", "العرقوب", "خلف الكاحل"});
        SYNONYMS.put("مثلث التوائم", new String[]{"trigeminal neuralgia", "الم الوجه الحاد"});
        SYNONYMS.put("الغضروف الضلعي", new String[]{"costochondritis", "الم الصدر العضلي", "القفص الصدري"});
        SYNONYMS.put("العجزي الحرقفي", new String[]{"sacroiliac", "si joint", "اسفل الظهر الجانبي"});
        SYNONYMS.put("صداع الرقبه", new String[]{"cervicogenic headache", "صداع خلف الراس"});
        SYNONYMS.put("الفخذ الجانبي", new String[]{"meralgia paresthetica", "تنميل الفخذ الخارجي"});
        SYNONYMS.put("تململ الساقين", new String[]{"restless legs", "حركة الساق اللاإرادية"});
        SYNONYMS.put("الرسغ", new String[]{"المعصم", "wrist", "النفق الرسغي", "carpal tunnel"});
        SYNONYMS.put("قاع الحوض", new String[]{"pelvic floor", "عضلات الحوض"});
        SYNONYMS.put("رباعية الرؤوس", new String[]{"quadriceps", "الفخذ الامامي"});

        SYNONYMS.put("تيار", new String[]{"تيارات", "التيار", "التيارات", "current",
                "electrical current", "نوع التيار", "انواع التيار", "الموجة الكهربائية"});
    }

    static List<String[]> synonymGroups() {
        List<String[]> out = new ArrayList<>();
        for (Map.Entry<String, String[]> e : SYNONYMS.entrySet()) {
            String[] values = e.getValue();
            String[] group = new String[values.length + 1];
            group[0] = e.getKey();
            System.arraycopy(values, 0, group, 1, values.length);
            out.add(group);
        }
        return out;
    }

    public static String normalize(String text) {
        if (text == null) return "";
        text = text.toLowerCase();
        text = text.replaceAll("[أإآ]", "ا");
        text = text.replace('ة', 'ه');
        text = text.replace('ى', 'ي').replace('ؤ', 'و').replace('ئ', 'ي');
        text = text.replaceAll("[\\u064B-\\u0652\\u0640]", "");
        return text;
    }

    static Set<String> expandWithSynonyms(String term) {
        Set<String> expanded = new HashSet<>();
        expanded.add(term);
        for (Map.Entry<String, String[]> e : SYNONYMS.entrySet()) {
            String key = e.getKey();
            if (key.contains(term) || term.contains(key)) {
                expanded.add(key);
                for (String s : e.getValue()) expanded.add(s);
            }
            for (String s : e.getValue()) {
                if (s.contains(term) || term.contains(s)) {
                    expanded.add(key);
                    for (String s2 : e.getValue()) expanded.add(s2);
                }
            }
        }
        return expanded;
    }

    private static int levenshtein(String a, String b) {
        if (a.equals(b)) return 0;
        int al = a.length(), bl = b.length();
        if (al == 0) return bl;
        if (bl == 0) return al;
        int[][] dp = new int[al + 1][bl + 1];
        for (int i = 0; i <= al; i++) dp[i][0] = i;
        for (int j = 0; j <= bl; j++) dp[0][j] = j;
        for (int i = 1; i <= al; i++) {
            for (int j = 1; j <= bl; j++) {
                int cost = a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1;
                dp[i][j] = Math.min(Math.min(dp[i - 1][j] + 1, dp[i][j - 1] + 1), dp[i - 1][j - 1] + cost);
            }
        }
        return dp[al][bl];
    }

    static boolean fuzzyIncludes(String[] haystackWords, String term) {
        if (term.length() <= 3) return false;
        int maxDist = term.length() > 6 ? 2 : 1;
        for (String w : haystackWords) {
            if (Math.abs(w.length() - term.length()) <= maxDist && levenshtein(w, term) <= maxDist) {
                return true;
            }
        }
        return false;
    }

    public static List<String> getGeneralSafetyNote(String modeStr) {
        List<String> notes = new ArrayList<>();
        if (modeStr == null) modeStr = "";
        boolean isEms = modeStr.contains("EMS");
        boolean isTens = modeStr.contains("TENS");
        if (isEms || isTens) {
            notes.add(Tr.s("لا يُستخدم فوق منظم ضربات القلب (Pacemaker) أو أي جهاز كهربائي مزروع."));
            notes.add(Tr.s("يُمنع وضع الأقطاب على الجزء الأمامي من الرقبة (الجيب السباتي) أو الصدر بشكل متقاطع، أو منطقة الرأس والعينين."));
            notes.add(Tr.s("يُمنع الاستخدام فوق الجروح المفتوحة، الجلد المصاب، أو مناطق الأورام، أو أثناء الحمل فوق منطقة البطن والحوض دون استشارة."));
        }
        if (isEms) {
            notes.add(Tr.s("EMS يُحدث انقباضاً عضلياً فعلياً؛ ابدأ بشدة منخفضة وزدها تدريجياً حسب تحمل المريض."));
        }
        return notes;
    }

    private static class Scored {
        CaseItem item;
        int score;
        int matchedTerms;
    }

    private static Scored scoreItem(CaseItem item, String rawKeyword, String[] rawTerms, Set<String> favoriteTitles) {
        String normTitle = normalize(item.title);
        String normMode = normalize(item.mode);
        String normExplanation = normalize(item.explanation);
        String normSymptoms = normalize(item.symptoms);
        String normTip = normalize(item.tip);
        String normFreq = normalize(item.freq);
        String normChannel = normalize(item.channel);
        String normDuration = normalize(item.duration);
        String normSessionsPlan = normalize(item.sessionsPlan);
        String normExtra = normalize(item.searchBlob() + " " + item.progression + " " + item.homeExercises);
        List<String> normKeywords = new ArrayList<>();
        for (String k : item.keywords) normKeywords.add(normalize(k));
        String[] titleWords = normTitle.split("\\s+");
        List<String> keywordWordsList = new ArrayList<>();
        for (String k : normKeywords) for (String w : k.split("\\s+")) keywordWordsList.add(w);
        String[] keywordWords = keywordWordsList.toArray(new String[0]);

        int score = 0;
        int matchedTerms = 0;

        if (normKeywords.contains(rawKeyword)) score += 1000;

        for (String rawTerm : rawTerms) {
            Set<String> variants = new HashSet<>();
            for (String v : expandWithSynonyms(rawTerm)) variants.add(normalize(v));

            boolean termMatched = false;
            for (String term : variants) {
                boolean inKeywords = false;
                for (String k : normKeywords) if (k.contains(term)) { inKeywords = true; break; }
                if (inKeywords) { score += 50; termMatched = true; }
                if (normTitle.contains(term)) { score += 20; termMatched = true; }
                if (normMode.contains(term)) { score += 10; termMatched = true; }
                if (normSymptoms.contains(term)) { score += 8; termMatched = true; }
                if (normExplanation.contains(term)) { score += 3; termMatched = true; }
                if (normTip.contains(term)) { score += 3; termMatched = true; }
                if (normSessionsPlan.contains(term)) { score += 2; termMatched = true; }
                if (normFreq.contains(term)) { score += 2; termMatched = true; }
                if (normChannel.contains(term)) { score += 2; termMatched = true; }
                if (normDuration.contains(term)) { score += 2; termMatched = true; }
                if (normExtra.contains(term)) { score += 5; termMatched = true; }
            }
            if (!termMatched) {
                if (fuzzyIncludes(keywordWords, rawTerm)) { score += 25; termMatched = true; }
                else if (fuzzyIncludes(titleWords, rawTerm)) { score += 12; termMatched = true; }
            }
            if (termMatched) matchedTerms++;
        }

        if (rawKeyword.length() > 2) {
            if (normTitle.contains(rawKeyword)) score += 40;
            for (String k : normKeywords) {
                if (k.contains(rawKeyword)) { score += 30; break; }
            }
        }

        if (favoriteTitles != null && favoriteTitles.contains(item.title) && score > 0) {
            score += 4;
        }

        Scored s = new Scored();
        s.item = item;
        s.score = score;
        s.matchedTerms = matchedTerms;
        return s;
    }

    public static class SearchResult {
        public List<CaseItem> items;
        public boolean isFallback;

        public String closestTitleSuggestion;
    }

    public static SearchResult search(String rawKeyword, List<CaseItem> cases) {
        return search(rawKeyword, cases, null);
    }

    public static SearchResult search(String rawKeyword, List<CaseItem> cases, Set<String> favoriteTitles) {
        SearchResult result = new SearchResult();
        result.items = new ArrayList<>();
        result.isFallback = false;

        if (rawKeyword == null || rawKeyword.trim().isEmpty()) return result;

        String normalizedKeyword = normalize(rawKeyword.trim());
        String[] rawTerms = normalizedKeyword.split("\\s+");
        List<String> termsList = new ArrayList<>();
        for (String t : rawTerms) if (t.length() > 1) termsList.add(t);
        if (termsList.isEmpty()) termsList.add(normalizedKeyword);
        String[] terms = termsList.toArray(new String[0]);

        List<Scored> scored = new ArrayList<>();
        for (CaseItem item : cases) scored.add(scoreItem(item, normalizedKeyword, terms, favoriteTitles));

        List<Scored> candidates = new ArrayList<>();
        for (Scored s : scored) if (s.matchedTerms == terms.length && s.score > 0) candidates.add(s);

        if (candidates.isEmpty()) {
            result.isFallback = true;
            int minTermsCovered = Math.max(1, (int) Math.ceil(terms.length * 0.6));
            for (Scored s : scored) if (s.matchedTerms >= minTermsCovered && s.score >= 15) candidates.add(s);
        }

        candidates.sort((a, b) -> b.score - a.score);

        if (candidates.isEmpty()) {
            result.closestTitleSuggestion = findClosestTitle(normalizedKeyword, cases);
            return result;
        }

        int topScore = candidates.get(0).score;
        for (Scored s : candidates) if (s.score == topScore) result.items.add(s.item);
        return result;
    }

    private static String findClosestTitle(String normalizedKeyword, List<CaseItem> cases) {
        String bestTitle = null;
        int bestDist = Integer.MAX_VALUE;
        for (CaseItem item : cases) {
            String normTitle = normalize(item.title);
            for (String word : normTitle.split("\\s+")) {
                if (word.length() < 3) continue;
                int dist = levenshtein(word, normalizedKeyword);
                if (dist < bestDist) {
                    bestDist = dist;
                    bestTitle = item.title;
                }
            }
            for (String kw : item.keywords) {
                String normKw = normalize(kw);
                int dist = levenshtein(normKw, normalizedKeyword);
                if (dist < bestDist) {
                    bestDist = dist;
                    bestTitle = item.title;
                }
            }
        }

        if (bestTitle != null && bestDist <= Math.max(2, normalizedKeyword.length() / 2)) {
            return bestTitle;
        }
        return null;
    }
}
