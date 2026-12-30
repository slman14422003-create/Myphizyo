package com.ast2012a.clinicalmaster;

import java.util.Calendar;
import java.util.Locale;

public final class Fmt {
    private Fmt() {}

    private static final String[] DAYS = {
            "الأحد", "الاثنين", "الثلاثاء", "الأربعاء", "الخميس", "الجمعة", "السبت"
    };

    private static final String[] MONTHS = {
            "يناير", "فبراير", "مارس", "أبريل", "مايو", "يونيو",
            "يوليو", "أغسطس", "سبتمبر", "أكتوبر", "نوفمبر", "ديسمبر"
    };

    public static String monthShort(long millis) {
        return Tr.s(MONTHS[cal(millis).get(Calendar.MONTH)]);
    }

    public static String dayName(int calendarDayOfWeek) {
        return Tr.s(DAYS[calendarDayOfWeek - 1]);
    }

    public static String minutesToTime(int minutesOfDay) {
        int h24 = (minutesOfDay / 60) % 24;
        int m = minutesOfDay % 60;
        int h = h24 % 12;
        if (h == 0) h = 12;
        return String.format(Locale.US, "%d:%02d", h, m) + " " + (h24 < 12 ? Tr.s("ص") : Tr.s("م"));
    }

    private static Calendar cal(long millis) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(millis);
        return c;
    }

    public static String date(long millis) {
        Calendar c = cal(millis);
        return String.format(Locale.US, "%02d/%02d/%04d",
                c.get(Calendar.DAY_OF_MONTH), c.get(Calendar.MONTH) + 1, c.get(Calendar.YEAR));
    }

    public static String dayDate(long millis) {
        Calendar c = cal(millis);
        return Tr.s(DAYS[c.get(Calendar.DAY_OF_WEEK) - 1]) + " "
                + String.format(Locale.US, "%02d/%02d", c.get(Calendar.DAY_OF_MONTH), c.get(Calendar.MONTH) + 1);
    }

    public static String time(long millis) {
        Calendar c = cal(millis);
        int h = c.get(Calendar.HOUR);
        if (h == 0) h = 12;
        String ampm = c.get(Calendar.AM_PM) == Calendar.AM ? Tr.s("ص") : Tr.s("م");
        return String.format(Locale.US, "%d:%02d", h, c.get(Calendar.MINUTE)) + " " + ampm;
    }

    public static String dateTime(long millis) {
        Calendar c = cal(millis);
        return Tr.s(DAYS[c.get(Calendar.DAY_OF_WEEK) - 1]) + " " + date(millis) + "، " + time(millis);
    }

    public static long startOfDay(long millis) {
        Calendar c = cal(millis);
        c.set(Calendar.HOUR_OF_DAY, 0);
        c.set(Calendar.MINUTE, 0);
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
        return c.getTimeInMillis();
    }

    public static int daysBetween(long then, long now) {
        long a = startOfDay(then);
        long b = startOfDay(now);
        return (int) Math.round((b - a) / 86400000.0);
    }

    public static String relative(long then, long now) {
        int d = daysBetween(then, now);
        if (d == 0) return Tr.s("اليوم");
        if (d == 1) return Tr.s("أمس");
        if (d == 2) return Tr.s("قبل يومين");
        if (d > 2 && d < 11) return String.format(Locale.getDefault(), Tr.s("قبل %d أيام"), d);
        if (d >= 11 && d < 14) return String.format(Locale.getDefault(), Tr.s("قبل %d يومًا"), d);
        if (d >= 14 && d < 21) return Tr.s("قبل أسبوعين");
        if (d >= 21 && d < 30) return String.format(Locale.getDefault(), Tr.s("قبل %d أسابيع"), d / 7);
        if (d >= 30) return date(then);

        int f = -d;
        if (f == 1) return Tr.s("غدًا");
        if (f == 2) return Tr.s("بعد يومين");
        if (f < 11) return String.format(Locale.getDefault(), Tr.s("بعد %d أيام"), f);
        return date(then);
    }

    public static String money(double value, String currency) {
        double v = Math.round(value * 100.0) / 100.0;
        String num;
        if (Math.abs(v - Math.rint(v)) < 0.005) {
            num = String.format(Locale.US, "%,.0f", v);
        } else {
            num = String.format(Locale.US, "%,.2f", v);
        }
        if (currency != null && !currency.trim().isEmpty()) {
            return num + " " + currency.trim();
        }
        return num;
    }

    public static String initial(String name) {
        if (name == null) return "؟";
        String t = name.trim();
        for (int i = 0; i < t.length(); ) {
            int cp = t.codePointAt(i);
            if (Character.isLetter(cp)) {
                return new String(Character.toChars(cp)).toUpperCase(Locale.US);
            }
            i += Character.charCount(cp);
        }
        return "؟";
    }

    public static String minutes(int min) {
        return min + Tr.s(" دقيقة");
    }

    public static String sessionsLabel(int n) {
        if (n <= 0) return Tr.s("بلا جلسات");
        if (n == 1) return Tr.s("جلسة واحدة");
        if (n == 2) return Tr.s("جلستان");
        if (n <= 10) return n + Tr.s(" جلسات");
        return n + Tr.s(" جلسة");
    }
}
