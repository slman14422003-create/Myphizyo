package com.ast2012a.clinicalmaster;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;

/** Pure rules for the home suggestion chips. No Android UI dependencies. */
public final class HomeSuggestions {
    public static final int MAX_CHIPS = 3;
    public static final int SOON_WINDOW_MIN = 60;
    public static final int TOMORROW_CHECK_FROM_HOUR = 20;
    public static final int IDLE_DAYS = 14;
    public static final int UNDOCUMENTED_WINDOW_DAYS = 30;

    public static final int GREET_MORNING = 0;
    public static final int GREET_DAY = 1;
    public static final int GREET_EVENING = 2;
    public static final int GREET_NIGHT = 3;

    private static final long MINUTE_MS = 60_000L;
    private static final long DAY_MS = 86_400_000L;

    public enum Type {
        SESSION_SOON,
        UNDOCUMENTED,
        UNPAID,
        NO_SESSION_TOMORROW,
        INACTIVE
    }

    public static final class DoneSession {
        public final long date;
        public final boolean documented;

        public DoneSession(long date, boolean documented) {
            this.date = date;
            this.documented = documented;
        }
    }

    public static final class PatientInfo {
        public final String id;
        public final String name;
        public long createdAt;
        public long lastDoneSession;
        public long nextSessionAt;
        public double balance;
        public final List<DoneSession> doneSessions = new ArrayList<>();

        public PatientInfo(String id, String name) {
            this.id = id;
            this.name = name;
        }
    }

    public static final class Suggestion {
        public final Type type;
        public final String patientId;
        public final String patientName;
        public final int count;
        public final int minutes;
        public final double amount;

        Suggestion(Type type, String patientId, String patientName, int count, int minutes, double amount) {
            this.type = type;
            this.patientId = patientId;
            this.patientName = patientName;
            this.count = count;
            this.minutes = minutes;
            this.amount = amount;
        }
    }

    private HomeSuggestions() {
    }

    public static int greetingSlot(int hourOfDay) {
        if (hourOfDay < 5) return GREET_NIGHT;
        if (hourOfDay < 12) return GREET_MORNING;
        if (hourOfDay < 17) return GREET_DAY;
        return GREET_EVENING;
    }

    public static boolean isDocumented(String notes, String protocol) {
        return !isBlank(notes) || !isBlank(protocol);
    }

    private static boolean isBlank(String s) {
        return s == null || s.trim().isEmpty();
    }

    public static List<Suggestion> build(List<PatientInfo> patients, int sessionsTomorrow, long now) {
        List<Suggestion> all = new ArrayList<>();
        if (patients == null || patients.isEmpty()) return all;

        Suggestion soon = soon(patients, now);
        if (soon != null) all.add(soon);

        Suggestion undocumented = undocumented(patients, now);
        if (undocumented != null) all.add(undocumented);

        Suggestion unpaid = unpaid(patients);
        if (unpaid != null) all.add(unpaid);

        if (needsTomorrowSession(sessionsTomorrow, now)) {
            all.add(new Suggestion(Type.NO_SESSION_TOMORROW, null, null, 0, 0, 0));
        }

        Suggestion idle = inactive(patients, now);
        if (idle != null) all.add(idle);

        if (all.size() > MAX_CHIPS) return new ArrayList<>(all.subList(0, MAX_CHIPS));
        return all;
    }

    private static Suggestion soon(List<PatientInfo> patients, long now) {
        PatientInfo best = null;
        for (PatientInfo p : patients) {
            if (p.nextSessionAt <= 0) continue;
            long diff = p.nextSessionAt - now;
            if (diff < 0 || diff > SOON_WINDOW_MIN * MINUTE_MS) continue;
            if (best == null || p.nextSessionAt < best.nextSessionAt) best = p;
        }
        if (best == null) return null;
        int minutes = (int) ((best.nextSessionAt - now + MINUTE_MS - 1) / MINUTE_MS);
        return new Suggestion(Type.SESSION_SOON, best.id, best.name, 1, minutes, 0);
    }

    private static Suggestion undocumented(List<PatientInfo> patients, long now) {
        long from = now - UNDOCUMENTED_WINDOW_DAYS * DAY_MS;
        int total = 0;
        PatientInfo latestOwner = null;
        long latest = 0;
        for (PatientInfo p : patients) {
            for (DoneSession s : p.doneSessions) {
                if (s.documented || s.date > now || s.date < from) continue;
                total++;
                if (s.date >= latest) {
                    latest = s.date;
                    latestOwner = p;
                }
            }
        }
        if (total == 0 || latestOwner == null) return null;
        return new Suggestion(Type.UNDOCUMENTED, latestOwner.id, latestOwner.name, total, 0, 0);
    }

    private static Suggestion unpaid(List<PatientInfo> patients) {
        double sum = 0;
        int count = 0;
        PatientInfo largest = null;
        for (PatientInfo p : patients) {
            if (p.balance <= 0.005) continue;
            sum += p.balance;
            count++;
            if (largest == null || p.balance > largest.balance) largest = p;
        }
        if (count == 0 || largest == null) return null;
        return new Suggestion(Type.UNPAID, largest.id, largest.name, count, 0, sum);
    }

    private static boolean needsTomorrowSession(int sessionsTomorrow, long now) {
        if (sessionsTomorrow > 0) return false;
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(now);
        return c.get(Calendar.HOUR_OF_DAY) >= TOMORROW_CHECK_FROM_HOUR;
    }

    private static Suggestion inactive(List<PatientInfo> patients, long now) {
        long limit = IDLE_DAYS * DAY_MS;
        int count = 0;
        PatientInfo oldest = null;
        long oldestRef = Long.MAX_VALUE;
        for (PatientInfo p : patients) {
            long ref = p.lastDoneSession > 0 ? p.lastDoneSession : p.createdAt;
            if (ref <= 0 || now - ref < limit) continue;
            count++;
            if (ref < oldestRef) {
                oldestRef = ref;
                oldest = p;
            }
        }
        if (count == 0 || oldest == null) return null;
        return new Suggestion(Type.INACTIVE, oldest.id, oldest.name, count, 0, 0);
    }
}
