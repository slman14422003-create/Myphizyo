package com.ast2012a.clinicalmaster;

import android.graphics.RectF;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

final class TextCleaner {
    private static final String DIG = "[0-9\\u0660-\\u0669\\u06F0-\\u06F9]";
    private static final Pattern PAGE_NUMBER = Pattern.compile(
            "^[\\W_]*(?:(?:page|p\\.?|sayfa|\\u0635\\u0641\\u062D\\u0629|\\u0635\\u0641\\u062D\\u0647|\\u0635)\\s*)?" + DIG + "{1,4}"
                    + "(?:\\s*(?:/|of|\\u0645\\u0646|\\u0627\\u0632|\\u2013|-)\\s*" + DIG + "{1,4})?[\\W_]*$",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
    private static final Pattern BULLET = Pattern.compile(
            "^\\s*(?:[\\u2022\\u25CF\\u25AA\\u25E6\\u00B7*\\-\\u2013\\u2014]|\\(?" + DIG + "{1,3}[.)\\-]|\\(?[A-Za-z][.)])\\s+.*");
    private static final Pattern TERMINATOR = Pattern.compile(".*[.!?\\u061F\\u06D4:;\\u061B\\u2026][\"')\\]\\u00BB]*\\s*$");
    private static final Set<String> ABBR = new HashSet<>(Arrays.asList(
            "e.g", "i.e", "dr", "vs", "fig", "no", "mr", "mrs", "ms", "prof", "etc", "approx", "ca", "cf", "al", "st", "vol", "ref", "inc", "mm", "cm"));

    private TextCleaner() {
    }

    private static final class Line {
        final List<PdfTextSource.Word> words = new ArrayList<>();
        final RectF box = new RectF();
        String text = "";
        boolean rtl;
    }

    static boolean isRtlText(String s) {
        int[] c = OcrText.counts(s);
        return c[0] > c[1];
    }

    static boolean isPageNumber(String s) {
        return s != null && PAGE_NUMBER.matcher(s.trim()).matches();
    }

    private static int wordClass(String w) {
        int[] c = OcrText.counts(w);
        if (c[0] > 0 && c[0] >= c[1]) return 1;
        if (c[1] > 0) return 2;
        return 0;
    }

    private static List<PdfTextSource.Word> visualToLogical(List<PdfTextSource.Word> in, boolean rtlBase) {
        List<PdfTextSource.Word> s = new ArrayList<>(in);
        Collections.sort(s, (a, b) -> Float.compare(a.box.centerX(), b.box.centerX()));
        if (rtlBase) Collections.reverse(s);
        int baseCls = rtlBase ? 1 : 2;
        int opposite = rtlBase ? 2 : 1;
        List<PdfTextSource.Word> out = new ArrayList<>(s.size());
        int i = 0;
        int prevCls = baseCls;
        while (i < s.size()) {
            int c = wordClass(s.get(i).text);
            if (c == 0) c = prevCls;
            if (c != opposite) {
                out.add(s.get(i));
                prevCls = c;
                i++;
                continue;
            }
            int j = i;
            while (j < s.size()) {
                int cj = wordClass(s.get(j).text);
                if (cj == 0) cj = opposite;
                if (cj != opposite) break;
                j++;
            }
            List<PdfTextSource.Word> run = new ArrayList<>(s.subList(i, j));
            Collections.reverse(run);
            out.addAll(run);
            prevCls = opposite;
            i = j;
        }
        return out;
    }

    private static List<Line> lines(List<PdfTextSource.Word> words) {
        Map<Integer, List<PdfTextSource.Word>> map = new LinkedHashMap<>();
        for (PdfTextSource.Word w : words) {
            if (w == null || w.text == null || w.text.trim().isEmpty()) continue;
            List<PdfTextSource.Word> l = map.get(w.line);
            if (l == null) {
                l = new ArrayList<>();
                map.put(w.line, l);
            }
            l.add(w);
        }
        List<Line> out = new ArrayList<>();
        for (List<PdfTextSource.Word> ws : map.values()) {
            Line ln = new Line();
            StringBuilder all = new StringBuilder();
            for (PdfTextSource.Word w : ws) all.append(w.text).append(' ');
            ln.rtl = isRtlText(all.toString());
            ln.words.addAll(visualToLogical(ws, ln.rtl));
            StringBuilder sb = new StringBuilder();
            boolean first = true;
            for (PdfTextSource.Word w : ln.words) {
                if (first) ln.box.set(w.box);
                else ln.box.union(w.box);
                if (!first) sb.append(' ');
                sb.append(w.text.trim());
                first = false;
            }
            ln.text = sb.toString();
            if (!ln.text.isEmpty()) out.add(ln);
        }
        return out;
    }

    private static String norm(String s) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (Character.isLetter(c)) sb.append(Character.toLowerCase(c));
        }
        return sb.toString();
    }

    private static Set<String> bandKeys(List<PdfTextSource.Word> words) {
        Set<String> keys = new HashSet<>();
        if (words == null) return keys;
        for (Line l : lines(words)) {
            float cy = l.box.centerY();
            if (cy < 0.1f || cy > 0.9f) {
                String k = norm(l.text);
                if (k.length() >= 4) keys.add(k);
            }
        }
        return keys;
    }

    static List<String> paragraphs(List<PdfTextSource.Word> words, List<PdfTextSource.Word> prevPage, List<PdfTextSource.Word> nextPage) {
        List<Line> all = lines(words == null ? new ArrayList<>() : words);
        Set<String> neighbours = bandKeys(prevPage);
        neighbours.addAll(bandKeys(nextPage));
        List<Line> kept = new ArrayList<>();
        for (Line l : all) {
            float cy = l.box.centerY();
            boolean band = cy < 0.09f || cy > 0.91f;
            if (band) {
                if (isPageNumber(l.text)) continue;
                String k = norm(l.text);
                if (k.length() >= 4 && neighbours.contains(k) && l.text.length() <= 140) continue;
            }
            kept.add(l);
        }
        List<String> out = new ArrayList<>();
        if (kept.isEmpty()) return out;
        float[] hs = new float[kept.size()];
        float maxW = 0f;
        float minLeft = 1f;
        float maxRight = 0f;
        for (int i = 0; i < kept.size(); i++) {
            Line l = kept.get(i);
            hs[i] = Math.max(0.001f, l.box.height());
            maxW = Math.max(maxW, l.box.width());
            minLeft = Math.min(minLeft, l.box.left);
            maxRight = Math.max(maxRight, l.box.right);
        }
        Arrays.sort(hs);
        float med = hs[hs.length / 2];
        StringBuilder cur = new StringBuilder();
        Line prev = null;
        for (Line l : kept) {
            if (prev != null && breakBetween(prev, l, med, maxW, minLeft, maxRight)) {
                flush(cur, out);
            }
            appendLine(cur, l.text);
            prev = l;
        }
        flush(cur, out);
        return out;
    }

    private static boolean breakBetween(Line p, Line c, float med, float maxW, float minLeft, float maxRight) {
        float gap = c.box.top - p.box.bottom;
        if (gap > med * 0.55f) return true;
        if (c.box.centerY() < p.box.centerY() - med * 0.5f) return true;
        if (BULLET.matcher(c.text).matches()) return true;
        boolean ended = TERMINATOR.matcher(p.text).matches();
        if (ended && p.box.width() < maxW * 0.6f) return true;
        float indent = c.rtl ? maxRight - c.box.right : c.box.left - minLeft;
        float pIndent = p.rtl ? maxRight - p.box.right : p.box.left - minLeft;
        if (ended && indent - pIndent > 0.03f) return true;
        return false;
    }

    private static void flush(StringBuilder cur, List<String> out) {
        String s = cur.toString().replaceAll("[ \\t]+", " ").trim();
        cur.setLength(0);
        if (!s.isEmpty()) out.add(s);
    }

    private static void appendLine(StringBuilder cur, String line) {
        String t = line.trim();
        if (t.isEmpty()) return;
        if (cur.length() == 0) {
            cur.append(t);
            return;
        }
        int n = cur.length();
        char last = cur.charAt(n - 1);
        char first = t.charAt(0);
        if ((last == '-' || last == '­') && n >= 2 && Character.isLetter(cur.charAt(n - 2))
                && Character.isLowerCase(first) && OcrText.isLatinLetter(first)) {
            cur.setLength(n - 1);
            cur.append(t);
            return;
        }
        if (last == '\u0640') {
            cur.setLength(n - 1);
            cur.append(t);
            return;
        }
        cur.append(' ').append(t);
    }

    static List<String> fromText(String raw) {
        List<String> out = new ArrayList<>();
        if (raw == null) return out;
        String[] lines = raw.replace("\r", "").split("\n", -1);
        int nonBlank = 0;
        int maxLen = 0;
        for (String s : lines) {
            if (!s.trim().isEmpty()) {
                nonBlank++;
                maxLen = Math.max(maxLen, s.trim().length());
            }
        }
        StringBuilder cur = new StringBuilder();
        String prev = null;
        for (String s : lines) {
            String t = s.trim();
            if (t.isEmpty()) {
                flush(cur, out);
                prev = null;
                continue;
            }
            if (nonBlank >= 3 && isPageNumber(t)) continue;
            if (prev != null) {
                boolean ended = TERMINATOR.matcher(prev).matches();
                if (BULLET.matcher(t).matches() || (ended && prev.length() < maxLen * 0.6)) flush(cur, out);
            }
            appendLine(cur, t);
            prev = t;
        }
        flush(cur, out);
        return out;
    }

    static List<String> sentences(String paragraph) {
        List<String> out = new ArrayList<>();
        if (paragraph == null) return out;
        String s = paragraph.trim();
        int start = 0;
        int n = s.length();
        for (int i = 0; i < n; i++) {
            char c = s.charAt(i);
            boolean strong = c == '!' || c == '?' || c == '\u061f' || c == '\u06d4' || c == '…';
            boolean dot = c == '.';
            if (!strong && !dot) continue;
            int j = i + 1;
            while (j < n && "\"')]».!?".indexOf(s.charAt(j)) >= 0) j++;
            if (j < n && !Character.isWhitespace(s.charAt(j))) continue;
            if (dot && !isSentenceEnd(s, start, i)) continue;
            String piece = s.substring(start, j).trim();
            if (!piece.isEmpty()) out.add(piece);
            start = j;
            i = j - 1;
        }
        String tail = s.substring(Math.min(start, n)).trim();
        if (!tail.isEmpty()) out.add(tail);
        return out;
    }

    private static boolean isSentenceEnd(String s, int start, int dotIndex) {
        int b = dotIndex;
        while (b > start && !Character.isWhitespace(s.charAt(b - 1))) b--;
        String word = s.substring(b, dotIndex).toLowerCase(Locale.ROOT);
        if (word.length() == 1 && Character.isLetter(word.charAt(0))) return false;
        if (ABBR.contains(word)) return false;
        return true;
    }

    static String joinWords(List<PdfTextSource.Word> words) {
        StringBuilder sb = new StringBuilder();
        for (String p : paragraphs(words, null, null)) {
            if (sb.length() > 0) sb.append("\n\n");
            sb.append(p);
        }
        return sb.toString();
    }
}
