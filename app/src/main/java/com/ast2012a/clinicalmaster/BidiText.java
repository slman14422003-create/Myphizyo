package com.ast2012a.clinicalmaster;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class BidiText {
    private BidiText() {}

    public static final char LRM = '\u200E';
    public static final char RLM = '\u200F';

    private static final Pattern LTR_RUN = Pattern.compile(
            "[A-Za-z0-9\u00B5\u00B0%]+(?:[ .\\-\u2013/&+:'\u2019,]+[A-Za-z0-9\u00B5\u00B0%]+)*");

    public static String fix(CharSequence text) {
        if (text == null) return "";
        String s = text.toString();
        if (s.isEmpty()) return s;
        Matcher m = LTR_RUN.matcher(s);
        StringBuilder sb = null;
        int last = 0;
        while (m.find()) {
            if (sb == null) sb = new StringBuilder(s.length() + 16);
            sb.append(s, last, m.start());

            sb.append(RLM).append(LRM).append(m.group()).append(LRM).append(RLM);
            last = m.end();
        }
        if (sb == null) return s;
        sb.append(s, last, s.length());
        return sb.toString();
    }
}
