package com.ast2012a.clinicalmaster;

import android.content.Context;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

final class OcrText {
    static final int UNCERTAIN_BELOW = 60;

    private static Set<String> lexicon;
    private static Map<Integer, List<String>> byLength;

    private static final Set<String> EN_STOP = new HashSet<>(Arrays.asList(
            "the", "and", "of", "to", "is", "in", "that", "for", "with", "are", "on", "as", "by", "this", "be", "or", "from", "at", "an", "was", "can", "which", "not"));
    private static final Set<String> TR_STOP = new HashSet<>(Arrays.asList(
            "ve", "bir", "bu", "i\u00e7in", "ile", "de", "da", "olarak", "\u00e7ok", "gibi", "ama", "daha", "olan", "veya", "ki", "mi", "ne", "en", "kadar", "sonra"));
    private static final Set<String> FA_STOP = new HashSet<>(Arrays.asList(
            "\u0627\u0632", "\u0628\u0647", "\u06a9\u0647", "\u0631\u0627", "\u0627\u0633\u062a", "\u0627\u06cc\u0646", "\u0628\u0627", "\u062f\u0631", "\u0648", "\u0628\u0631\u0627\u06cc", "\u06cc\u06a9", "\u0646\u06cc\u0632", "\u0647\u0645", "\u0645\u06cc"));
    private static final Set<String> AR_STOP = new HashSet<>(Arrays.asList(
            "\u0645\u0646", "\u0641\u064a", "\u0639\u0644\u0649", "\u0625\u0644\u0649", "\u0627\u0646", "\u0647\u0630\u0627", "\u0647\u0630\u0647", "\u0627\u0644\u062a\u064a", "\u0627\u0644\u0630\u064a", "\u0639\u0646", "\u0645\u0639", "\u0643\u0627\u0646", "\u0623\u0646", "\u0644\u0627", "\u0648", "\u0642\u062f"));

    private OcrText() {
    }

    static boolean isArabicScript(int cp) {
        return (cp >= 0x0600 && cp <= 0x06FF) || (cp >= 0x0750 && cp <= 0x077F) || (cp >= 0xFB50 && cp <= 0xFDFF) || (cp >= 0xFE70 && cp <= 0xFEFF);
    }

    static boolean isLatinLetter(int cp) {
        return (cp >= 'A' && cp <= 'Z') || (cp >= 'a' && cp <= 'z') || (cp >= 0xC0 && cp <= 0x24F && cp != 0xD7 && cp != 0xF7);
    }

    static int[] counts(String s) {
        int ar = 0;
        int la = 0;
        int dg = 0;
        for (int i = 0; i < s.length(); ) {
            int cp = s.codePointAt(i);
            i += Character.charCount(cp);
            if (isArabicScript(cp) && Character.isLetter(cp)) ar++;
            else if (isLatinLetter(cp)) la++;
            else if (Character.isDigit(cp)) dg++;
        }
        return new int[]{ar, la, dg};
    }

    static boolean hasPersianMarkers(String s) {
        int n = 0;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '\u067E' || c == '\u0686' || c == '\u0698' || c == '\u06AF' || c == '\u06A9' || c == '\u06CC') n++;
        }
        return n >= 2;
    }

    static boolean hasTurkishMarkers(String s) {
        int n = 0;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '\u011F' || c == '\u011E' || c == '\u015F' || c == '\u015E' || c == '\u0131' || c == '\u0130') n++;
        }
        return n >= 2;
    }

    private static int stopHits(String s, Set<String> stop) {
        int hits = 0;
        for (String w : s.toLowerCase(Locale.ROOT).split("[^\\p{L}]+")) if (stop.contains(w)) hits++;
        return hits;
    }

    static String guessLang(String s) {
        if (s == null) return "und";
        int[] c = counts(s);
        int letters = c[0] + c[1];
        if (letters < 3) return "und";
        if (c[0] * 100 >= letters * 60) {
            int fa = stopHits(s, FA_STOP) + (hasPersianMarkers(s) ? 3 : 0);
            int ar = stopHits(s, AR_STOP);
            if (fa > ar) return "fa";
            return "ar";
        }
        if (c[1] * 100 >= letters * 60) {
            int tr = stopHits(s, TR_STOP) + (hasTurkishMarkers(s) ? 3 : 0);
            int en = stopHits(s, EN_STOP);
            if (tr >= 2 && tr > en) return "tr";
            if (en >= 2 && en >= tr) return "en";
            if (letters < 12) return "und";
            return "other";
        }
        return "und";
    }

    static synchronized void ensureLexicon(Context c) {
        if (lexicon != null) return;
        Set<String> set = new HashSet<>();
        Map<Integer, List<String>> map = new HashMap<>();
        try (BufferedReader r = new BufferedReader(new InputStreamReader(c.getApplicationContext().getAssets().open("ocr_medical_words.txt"), StandardCharsets.UTF_8))) {
            String line;
            while ((line = r.readLine()) != null) {
                String w = line.trim().toLowerCase(Locale.ROOT);
                if (w.length() < 3 || !set.add(w)) continue;
                List<String> l = map.get(w.length());
                if (l == null) {
                    l = new ArrayList<>();
                    map.put(w.length(), l);
                }
                l.add(w);
            }
        } catch (Exception ignored) {
        }
        byLength = map;
        lexicon = set;
    }

    static boolean inLexicon(Context c, String w) {
        ensureLexicon(c);
        return lexicon.contains(w.toLowerCase(Locale.ROOT));
    }

    private static boolean within1(String a, String b) {
        int la = a.length();
        int lb = b.length();
        if (Math.abs(la - lb) > 1) return false;
        int i = 0;
        int j = 0;
        int edits = 0;
        while (i < la && j < lb) {
            if (a.charAt(i) == b.charAt(j)) {
                i++;
                j++;
                continue;
            }
            if (++edits > 1) return false;
            if (la == lb) {
                i++;
                j++;
            } else if (la > lb) {
                i++;
            } else {
                j++;
            }
        }
        edits += (la - i) + (lb - j);
        return edits <= 1;
    }

    private static String snap(Context c, String w) {
        ensureLexicon(c);
        String low = w.toLowerCase(Locale.ROOT);
        if (lexicon.contains(low)) return w;
        String found = null;
        for (int len = low.length() - 1; len <= low.length() + 1; len++) {
            List<String> l = byLength.get(len);
            if (l == null) continue;
            for (String cand : l) {
                if (within1(low, cand)) {
                    if (found != null && !found.equals(cand)) return w;
                    found = cand;
                }
            }
        }
        if (found == null) return w;
        return matchCase(w, found);
    }

    private static String matchCase(String original, String repl) {
        boolean allUpper = true;
        boolean firstUpper = Character.isUpperCase(original.charAt(0));
        for (int i = 0; i < original.length(); i++) if (!Character.isUpperCase(original.charAt(i))) allUpper = false;
        if (allUpper) return repl.toUpperCase(Locale.ROOT);
        if (firstUpper) return Character.toUpperCase(repl.charAt(0)) + repl.substring(1);
        return repl;
    }

    private static int digitKind(char c) {
        if (c >= '0' && c <= '9') return 1;
        if (c >= '\u0660' && c <= '\u0669') return 2;
        if (c >= '\u06F0' && c <= '\u06F9') return 3;
        return 0;
    }

    private static char toKind(char c, int kind) {
        int v;
        int k = digitKind(c);
        if (k == 1) v = c - '0';
        else if (k == 2) v = c - '\u0660';
        else v = c - '\u06F0';
        if (kind == 1) return (char) ('0' + v);
        if (kind == 2) return (char) ('\u0660' + v);
        return (char) ('\u06F0' + v);
    }

    static String fixWord(Context c, String text, int conf, boolean persian) {
        String s = text.replace("\u200B", "").replace("\uFEFF", "").replace("\u00AD", "").trim();
        if (s.isEmpty()) return s;
        int[] cnt = counts(s);
        int[] kinds = new int[4];
        for (int i = 0; i < s.length(); i++) kinds[digitKind(s.charAt(i))]++;
        int kindTypes = 0;
        int dominant = 1;
        int best = 0;
        for (int k = 1; k <= 3; k++) {
            if (kinds[k] > 0) kindTypes++;
            if (kinds[k] > best) {
                best = kinds[k];
                dominant = k;
            }
        }
        if (kindTypes > 1) {
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < s.length(); i++) {
                char ch = s.charAt(i);
                sb.append(digitKind(ch) != 0 ? toKind(ch, dominant) : ch);
            }
            s = sb.toString();
        }
        if (cnt[0] >= 2) {
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < s.length(); i++) {
                char ch = s.charAt(i);
                if (ch == 'l' || ch == 'I' || ch == '|') sb.append('\u0627');
                else if ((ch >= 'a' && ch <= 'z') || (ch >= 'A' && ch <= 'Z')) continue;
                else if (ch == ',' && i == s.length() - 1) sb.append('\u060C');
                else if (ch == '?' && i == s.length() - 1) sb.append('\u061F');
                else if (ch == ';' && i == s.length() - 1) sb.append('\u061B');
                else sb.append(ch);
            }
            s = sb.toString();
            if (persian) s = s.replace('\u0643', '\u06A9').replace('\u064A', '\u06CC').replace('\u0649', '\u06CC');
            return s;
        }
        if (cnt[1] >= 3 && conf >= 0 && conf < 78) {
            String letters = s.replaceAll("[^\\p{L}]", "");
            if (letters.length() == s.length() && s.length() >= 5) return snap(c, s);
            String t = s.replace('0', 'o').replace('1', 'l').replace('5', 's');
            if (!t.equals(s) && t.replaceAll("[^\\p{L}]", "").length() == t.length() && inLexicon(c, t)) return matchCase(s.replaceAll("\\d", "a"), t);
        }
        return s;
    }

    static boolean isNoise(String s, int conf) {
        if (s.isEmpty()) return true;
        if (conf >= 0 && conf < 70 && s.length() <= 3 && s.matches("[\\p{Punct}|_~`^\\u2014\\u2013]+")) return true;
        return false;
    }
}
