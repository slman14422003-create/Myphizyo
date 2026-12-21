package com.ast2012a.clinicalmaster;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;

final class SearchNorm {
    private static final String AL = "\u0627\u0644";

    private SearchNorm() {
    }

    static String norm(String s) {
        if (s == null || s.isEmpty()) return "";
        if (needsCompat(s)) s = Normalizer.normalize(s, Normalizer.Form.NFKC);
        StringBuilder sb = new StringBuilder(s.length());
        boolean gap = true;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (ignorable(c)) continue;
            c = fold(c);
            if (Character.isLetterOrDigit(c)) {
                sb.append(Character.toLowerCase(c));
                gap = false;
            } else if (!gap) {
                sb.append(' ');
                gap = true;
            }
        }
        int n = sb.length();
        if (n > 0 && sb.charAt(n - 1) == ' ') sb.setLength(n - 1);
        return sb.toString();
    }

    private static boolean needsCompat(String s) {
        for (int i = 0; i < s.length(); i++) {
            if (s.charAt(i) >= '\uFB00') return true;
        }
        return false;
    }

    private static boolean ignorable(char c) {
        return (c >= '\u064B' && c <= '\u065F') || c == '\u0670' || c == '\u0640'
                || (c >= '\u06D6' && c <= '\u06ED') || (c >= '\u200B' && c <= '\u200F')
                || (c >= '\u202A' && c <= '\u202E') || (c >= '\u2066' && c <= '\u2069')
                || c == '\uFEFF' || c == '\u00AD';
    }

    private static char fold(char c) {
        switch (c) {
            case '\u0623':
            case '\u0625':
            case '\u0622':
            case '\u0671':
                return '\u0627';
            case '\u0629':
            case '\u06C0':
            case '\u06BE':
                return '\u0647';
            case '\u0649':
            case '\u06CC':
            case '\u0626':
                return '\u064A';
            case '\u0624':
                return '\u0648';
            case '\u06A9':
                return '\u0643';
            default:
                if (c >= '\u0660' && c <= '\u0669') return (char) ('0' + (c - '\u0660'));
                if (c >= '\u06F0' && c <= '\u06F9') return (char) ('0' + (c - '\u06F0'));
                return c;
        }
    }

    static List<String> tokens(String normalized) {
        List<String> out = new ArrayList<>();
        int start = 0;
        int n = normalized.length();
        for (int i = 0; i <= n; i++) {
            if (i == n || normalized.charAt(i) == ' ') {
                if (i > start) out.add(normalized.substring(start, i));
                start = i + 1;
            }
        }
        return out;
    }

    static String stripAl(String token) {
        return token.length() > 4 && token.startsWith(AL) ? token.substring(2) : token;
    }

    static int allowed(int length) {
        return length < 4 ? 0 : length < 7 ? 1 : 2;
    }

    static boolean near(String word, String term) {
        int max = allowed(term.length());
        if (max == 0 || word.isEmpty()) return false;
        int diff = word.length() - term.length();
        if (diff > max || -diff > max) return false;
        if (term.length() <= 5 && word.charAt(0) != term.charAt(0)) return false;
        return dist(word, term, max) <= max;
    }

    static int dist(String a, String b, int max) {
        int al = a.length();
        int bl = b.length();
        if (al == 0) return bl;
        if (bl == 0) return al;
        int[] older = new int[bl + 1];
        int[] prev = new int[bl + 1];
        int[] cur = new int[bl + 1];
        for (int j = 0; j <= bl; j++) prev[j] = j;
        int prevMin = 0;
        for (int i = 1; i <= al; i++) {
            cur[0] = i;
            int rowMin = i;
            char ca = a.charAt(i - 1);
            for (int j = 1; j <= bl; j++) {
                int cost = ca == b.charAt(j - 1) ? 0 : 1;
                int v = Math.min(Math.min(prev[j] + 1, cur[j - 1] + 1), prev[j - 1] + cost);
                if (i > 1 && j > 1 && ca == b.charAt(j - 2) && a.charAt(i - 2) == b.charAt(j - 1)) {
                    v = Math.min(v, older[j - 2] + 1);
                }
                cur[j] = v;
                if (v < rowMin) rowMin = v;
            }
            if (rowMin > max && prevMin > max) return max + 1;
            prevMin = rowMin;
            int[] t = older;
            older = prev;
            prev = cur;
            cur = t;
        }
        return prev[bl];
    }
}
