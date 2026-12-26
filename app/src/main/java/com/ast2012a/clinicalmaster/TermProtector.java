package com.ast2012a.clinicalmaster;

import android.content.Context;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class TermProtector {
    private static final String UNIT = "(?:mg|mcg|µg|μg|g|kg|ml|mL|dl|l|IU|mmHg|bpm|cm|mm|m|°C|°F|°|%|Hz|kcal|kPa|mEq|mmol|U|s|min|h)";
    private static final String B = "(?<![\\p{L}\\p{N}])";
    private static final String E = "(?![\\p{L}\\p{N}])";
    private static final Pattern DOSE = Pattern.compile(B + "\\d+(?:[.,]\\d+)?(?:\\s?[-–]\\s?\\d+(?:[.,]\\d+)?)?\\s?" + UNIT + "(?![\\p{L}])");
    private static final Pattern SETS = Pattern.compile(B + "\\d+\\s?[x×X]\\s?\\d+(?:\\s?[x×X]\\s?\\d+)?" + E);
    private static final Pattern FREQ = Pattern.compile(B + "(?:BID|TID|QID|PRN|QD|bid|tid|qid|prn|q\\d{1,2}h)" + E);
    private static final Pattern VERT = Pattern.compile(B + "[CTLS]\\d{1,2}(?:\\s?[-–/]\\s?[CTLS]?\\d{1,2})?" + E);
    private static final Pattern ABBR = Pattern.compile(B + "[A-Z]{2,6}(?:[-/][A-Z]{1,6})*\\d*" + E);
    private static final Pattern LATIN_RUN = Pattern.compile(B + "[A-Za-z][A-Za-z0-9\\-/'.]*(?:\\s[A-Za-z][A-Za-z0-9\\-/'.]*)*" + E);
    private static final Pattern LATIN_NAME = Pattern.compile(B + "(?i:(?:musculus|biceps|triceps|quadriceps|rectus|vastus|gluteus|gastrocnemius|soleus|tibialis|peroneus|fibularis|"
            + "extensor|flexor|abductor|adductor|pectoralis|trapezius|deltoideus|latissimus|serratus|rhomboideus|erector|iliopsoas|psoas|"
            + "piriformis|sartorius|gracilis|semitendinosus|semimembranosus|supraspinatus|infraspinatus|subscapularis|teres|ligamentum|"
            + "nervus|arteria|vena|articulatio|processus|foramen|tuberculum|condylus|epicondylus|caput|cauda|corpus)"
            + "(?:\\s+(?:brachii|femoris|abdominis|capitis|cervicis|digitorum|pollicis|hallucis|carpi|ulnaris|radialis|tibialis|fibularis|"
            + "longus|brevis|magnus|minimus|maximus|medius|major|minor|profundus|superficialis|lateralis|medialis|anterior|posterior|"
            + "externus|internus|obliquus|transversus|spinalis|scapulae|dorsi|iliacus|communis|proprius|ischiadicus|femoralis|"
            + "medianus|ulnaris|radialis|tibialis|cruciatum|collaterale|patellae|plantaris|popliteus)){0,3})" + E);
    private static final Pattern LATIN_ABBR_DOT = Pattern.compile(B + "(?:m|n|a|v|lig|mm|nn)\\.\\s[A-Za-z]+(?:\\s[a-z]{3,})?" + E);
    private static final Pattern TOKEN = Pattern.compile("[Zz]\\s*[Xx]\\s*(\\d{1,4})\\s*[Xx]\\s*[Zz]");

    private static final Map<String, Compiled> COMPILED = new HashMap<>();
    private static List<String[]> entries;

    private TermProtector() {
    }

    private static final class Compiled {
        final Pattern pattern;
        final Map<String, String[]> byTerm;

        Compiled(Pattern pattern, Map<String, String[]> byTerm) {
            this.pattern = pattern;
            this.byTerm = byTerm;
        }
    }

    static final class Guard {
        final String text;
        private final List<String> values;

        Guard(String text, List<String> values) {
            this.text = text;
            this.values = values;
        }

        boolean empty() {
            return values.isEmpty();
        }

        String restore(String translated) {
            if (values.isEmpty()) return translated;
            Matcher m = TOKEN.matcher(translated);
            StringBuffer sb = new StringBuffer();
            boolean[] seen = new boolean[values.size()];
            while (m.find()) {
                int idx;
                try {
                    idx = Integer.parseInt(m.group(1));
                } catch (NumberFormatException e) {
                    return null;
                }
                if (idx < 0 || idx >= values.size()) return null;
                seen[idx] = true;
                m.appendReplacement(sb, Matcher.quoteReplacement(values.get(idx)));
            }
            m.appendTail(sb);
            for (boolean b : seen) if (!b) return null;
            return sb.toString();
        }
    }

    static int langIndex(String lang) {
        if (lang == null) return -1;
        switch (lang) {
            case "en":
                return 0;
            case "ar":
                return 1;
            case "fa":
                return 2;
            case "tr":
                return 3;
            default:
                return -1;
        }
    }

    private static char fold(char c) {
        switch (c) {
            case '\u06cc':
            case '\u0649':
                return '\u064a';
            case '\u06a9':
                return '\u0643';
            default:
                return Character.toLowerCase(c);
        }
    }

    static String fold(String s) {
        char[] a = s.toCharArray();
        for (int i = 0; i < a.length; i++) a[i] = fold(a[i]);
        return new String(a);
    }

    private static synchronized List<String[]> load(Context c) {
        if (entries != null) return entries;
        List<String[]> list = new ArrayList<>();
        try (BufferedReader r = new BufferedReader(new InputStreamReader(c.getApplicationContext().getAssets().open("translation_glossary.txt"), StandardCharsets.UTF_8))) {
            String line;
            while ((line = r.readLine()) != null) {
                String[] p = line.split("\\|", -1);
                if (p.length < 4) continue;
                for (int i = 0; i < 4; i++) p[i] = p[i].trim();
                if (p[0].isEmpty()) continue;
                list.add(p);
            }
        } catch (Throwable ignored) {
        }
        entries = list;
        return list;
    }

    private static synchronized Compiled compiled(Context c, int col) {
        String key = String.valueOf(col);
        Compiled cp = COMPILED.get(key);
        if (cp != null) return cp;
        List<String[]> list = load(c);
        Map<String, String[]> by = new HashMap<>();
        List<String> terms = new ArrayList<>();
        for (String[] e : list) {
            String t = fold(e[col]);
            if (t.isEmpty() || by.containsKey(t)) continue;
            by.put(t, e);
            terms.add(t);
        }
        if (terms.isEmpty()) {
            cp = new Compiled(null, by);
            COMPILED.put(key, cp);
            return cp;
        }
        Collections.sort(terms, (a, b) -> b.length() - a.length());
        StringBuilder sb = new StringBuilder();
        boolean arabicScript = col == 1 || col == 2;
        sb.append(B);
        if (arabicScript) sb.append("(?:\u0627\u0644|\u0644\u0644)?");
        sb.append('(');
        boolean first = true;
        for (String t : terms) {
            if (!first) sb.append('|');
            sb.append(Pattern.quote(t));
            first = false;
        }
        sb.append(')');
        if (col == 0) sb.append("(?:s|es)?");
        sb.append(E);
        cp = new Compiled(Pattern.compile(sb.toString()), by);
        COMPILED.put(key, cp);
        return cp;
    }

    private static String tokenText(int i) {
        return "ZX" + i + "XZ";
    }

    private static String replaceAll(String text, Pattern p, List<String> values) {
        Matcher m = p.matcher(text);
        StringBuffer sb = new StringBuffer();
        while (m.find()) {
            String g = m.group();
            if (g.contains("ZX") && TOKEN.matcher(g).find()) {
                m.appendReplacement(sb, Matcher.quoteReplacement(g));
                continue;
            }
            values.add(g);
            m.appendReplacement(sb, tokenText(values.size() - 1));
        }
        m.appendTail(sb);
        return sb.toString();
    }

    private static boolean mostlyUpper(String s) {
        int up = 0;
        int lo = 0;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (Character.isUpperCase(c)) up++;
            else if (Character.isLowerCase(c)) lo++;
        }
        return up + lo > 0 && up * 100 >= (up + lo) * 70;
    }

    static Guard protect(Context c, String text, String source, String target, boolean parentheses) {
        List<String> values = new ArrayList<>();
        String t = text;
        t = replaceAll(t, LATIN_NAME, values);
        t = replaceAll(t, LATIN_ABBR_DOT, values);
        t = replaceAll(t, DOSE, values);
        t = replaceAll(t, SETS, values);
        t = replaceAll(t, FREQ, values);
        t = replaceAll(t, VERT, values);
        if (!mostlyUpper(t)) t = replaceAll(t, ABBR, values);
        int si = langIndex(source);
        int ti = langIndex(target);
        if (si >= 0 && ti >= 0 && si != ti) t = glossary(c, t, si, ti, values, parentheses);
        if ("ar".equals(source) || "fa".equals(source)) t = replaceAll(t, LATIN_RUN, values);
        return new Guard(t, values);
    }

    private static String glossary(Context c, String text, int si, int ti, List<String> values, boolean parentheses) {
        Compiled cp = compiled(c, si);
        if (cp.pattern == null) return text;
        String folded = fold(text);
        Matcher m = cp.pattern.matcher(folded);
        StringBuilder sb = new StringBuilder();
        int last = 0;
        while (m.find()) {
            String[] e = cp.byTerm.get(m.group(1));
            if (e == null || e[ti].isEmpty()) continue;
            String original = text.substring(m.start(), m.end());
            String rep = parentheses ? e[ti] + " (" + original + ")" : e[ti];
            values.add(rep);
            sb.append(text, last, m.start()).append(tokenText(values.size() - 1));
            last = m.end();
        }
        sb.append(text, last, text.length());
        return sb.toString();
    }

    static String lookup(Context c, String word, String source, String target) {
        int ti = langIndex(target);
        if (ti < 0 || word == null) return null;
        String w = fold(word.trim());
        if (w.startsWith("\u0627\u0644") && w.length() > 3) {
            String[] e = find(c, w.substring(2), source, ti);
            if (e != null) return e[ti];
        }
        String[] e = find(c, w, source, ti);
        return e == null ? null : e[ti];
    }

    private static String[] find(Context c, String w, String source, int ti) {
        String low = w.toLowerCase(Locale.ROOT);
        int si = langIndex(source);
        for (String[] e : load(c)) {
            if (e[ti].isEmpty()) continue;
            for (int i = 0; i < 4; i++) {
                if (si >= 0 && i != si) continue;
                if (fold(e[i]).equals(low)) return e;
            }
        }
        return null;
    }
}
