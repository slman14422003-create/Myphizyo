package com.ast2012a.clinicalmaster;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

public class Patient {
    public String id;
    public String name = "";
    public String phone = "";
    public String notes = "";
    public long createdAt;

    public int age;

    public String gender = "";

    public String diagnosis = "";

    public double sessionFee;

    public long nextAppointment;

    public int sessionDaysMask;

    public int sessionTimeMin = -1;

    /** Last day (start-of-day millis) of the recurring weekly plan; 0 = open ended. */
    public long scheduleEnd;

    /** Prepaid package: total sessions bought (0 = none) and when it started. */
    public int packageTotal;
    public long packageStart;

    public List<Session> sessions = new ArrayList<>();
    public List<Payment> payments = new ArrayList<>();
    public List<Assignment> assignments = new ArrayList<>();

    public static class Session {
        public static final int STATUS_DONE = 0;
        public static final int STATUS_CANCELLED = 1;
        public static final int STATUS_NO_SHOW = 2;
        public static final int STATUS_POSTPONED = 3;

        public String id;
        public long date;
        public int status = STATUS_DONE;

        public String protocol = "";
        public int durationMin;

        public int painBefore = -1;
        public int painAfter = -1;

        public double fee;
        public String notes = "";

        public static Session create() {
            Session s = new Session();
            s.id = newId();
            s.date = System.currentTimeMillis();
            return s;
        }

        static Session fromJson(JSONObject o) {
            Session s = new Session();
            s.id = o.optString("id", newId());
            s.date = o.optLong("date", System.currentTimeMillis());
            s.protocol = o.optString("protocol", "");
            s.durationMin = o.optInt("duration", 0);
            s.painBefore = o.optInt("painBefore", -1);
            s.painAfter = o.optInt("painAfter", -1);
            s.fee = o.optDouble("fee", 0);
            s.notes = o.optString("notes", "");
            s.status = o.optInt("status", STATUS_DONE);
            return s;
        }

        JSONObject toJson() throws JSONException {
            JSONObject o = new JSONObject();
            o.put("id", id);
            o.put("date", date);
            o.put("protocol", protocol);
            o.put("duration", durationMin);
            o.put("painBefore", painBefore);
            o.put("painAfter", painAfter);
            o.put("fee", finite(fee));
            o.put("notes", notes);
            o.put("status", status);
            return o;
        }

        public boolean isDone() {
            return status == STATUS_DONE;
        }

        public boolean hasPain() {
            return painBefore >= 0 && painAfter >= 0;
        }
    }

    public static class Payment {
        public String id;
        public long date;
        public double amount;
        public String note = "";

        public static Payment create() {
            Payment p = new Payment();
            p.id = newId();
            p.date = System.currentTimeMillis();
            return p;
        }

        static Payment fromJson(JSONObject o) {
            Payment p = new Payment();
            p.id = o.optString("id", newId());
            p.date = o.optLong("date", System.currentTimeMillis());
            p.amount = o.optDouble("amount", 0);
            p.note = o.optString("note", "");
            return p;
        }

        JSONObject toJson() throws JSONException {
            JSONObject o = new JSONObject();
            o.put("id", id);
            o.put("date", date);
            o.put("amount", finite(amount));
            o.put("note", note);
            return o;
        }
    }

    public static class Assignment {
        public static final String TYPE_PROGRAM = "program";

        public String id;
        public String type = TYPE_PROGRAM;
        public String refId = "";
        public String title = "";
        public long date;

        public static Assignment create(String type, String refId, String title) {
            Assignment a = new Assignment();
            a.id = newId();
            a.type = type;
            a.refId = refId == null ? "" : refId;
            a.title = title == null ? "" : title;
            a.date = System.currentTimeMillis();
            return a;
        }

        static Assignment fromJson(JSONObject o) {
            Assignment a = new Assignment();
            a.id = o.optString("id", newId());
            a.type = o.optString("type", TYPE_PROGRAM);
            a.refId = o.optString("refId", "");
            a.title = o.optString("title", "");
            a.date = o.optLong("date", System.currentTimeMillis());
            return a;
        }

        JSONObject toJson() throws JSONException {
            JSONObject o = new JSONObject();
            o.put("id", id);
            o.put("type", type);
            o.put("refId", refId);
            o.put("title", title);
            o.put("date", date);
            return o;
        }
    }

    static String newId() {
        return UUID.randomUUID().toString().substring(0, 12);
    }

    private static double finite(double v) {
        return (Double.isNaN(v) || Double.isInfinite(v)) ? 0 : v;
    }

    public static Patient fromJson(JSONObject o) {
        Patient p = new Patient();
        p.id = o.optString("id", "");
        p.name = o.optString("name", "");
        p.phone = o.optString("phone", "");
        p.notes = o.optString("notes", "");
        p.createdAt = o.optLong("createdAt", System.currentTimeMillis());
        p.age = o.optInt("age", 0);
        p.gender = o.optString("gender", "");
        p.diagnosis = o.optString("diagnosis", "");
        p.sessionFee = o.optDouble("sessionFee", 0);
        p.nextAppointment = o.optLong("nextAppointment", 0);
        p.sessionDaysMask = o.optInt("sessionDays", 0);
        p.sessionTimeMin = o.optInt("sessionTime", -1);
        p.scheduleEnd = o.optLong("scheduleEnd", 0);
        p.packageTotal = o.optInt("packageTotal", 0);
        p.packageStart = o.optLong("packageStart", 0);

        JSONArray sa = o.optJSONArray("sessions");
        if (sa != null) {
            for (int i = 0; i < sa.length(); i++) {
                JSONObject so = sa.optJSONObject(i);
                if (so != null) p.sessions.add(Session.fromJson(so));
            }
        }
        JSONArray pa = o.optJSONArray("payments");
        if (pa != null) {
            for (int i = 0; i < pa.length(); i++) {
                JSONObject po = pa.optJSONObject(i);
                if (po != null) p.payments.add(Payment.fromJson(po));
            }
        }
        JSONArray aa = o.optJSONArray("assignments");
        if (aa != null) {
            for (int i = 0; i < aa.length(); i++) {
                JSONObject ao = aa.optJSONObject(i);
                if (ao != null) p.assignments.add(Assignment.fromJson(ao));
            }
        }
        return p;
    }

    public JSONObject toJson() throws JSONException {
        JSONObject o = new JSONObject();
        o.put("id", id);
        o.put("name", name);
        o.put("phone", phone);
        o.put("notes", notes);
        o.put("createdAt", createdAt);
        o.put("age", age);
        o.put("gender", gender);
        o.put("diagnosis", diagnosis);
        o.put("sessionFee", finite(sessionFee));
        o.put("nextAppointment", nextAppointment);
        o.put("sessionDays", sessionDaysMask);
        o.put("sessionTime", sessionTimeMin);
        o.put("scheduleEnd", scheduleEnd);
        o.put("packageTotal", packageTotal);
        o.put("packageStart", packageStart);

        JSONArray sa = new JSONArray();
        for (Session s : sessions) sa.put(s.toJson());
        o.put("sessions", sa);

        JSONArray pa = new JSONArray();
        for (Payment p : payments) pa.put(p.toJson());
        o.put("payments", pa);

        JSONArray aa = new JSONArray();
        for (Assignment a : assignments) aa.put(a.toJson());
        o.put("assignments", aa);
        return o;
    }

    public static final int[] WEEK_ORDER = {
            java.util.Calendar.SATURDAY, java.util.Calendar.SUNDAY, java.util.Calendar.MONDAY,
            java.util.Calendar.TUESDAY, java.util.Calendar.WEDNESDAY, java.util.Calendar.THURSDAY,
            java.util.Calendar.FRIDAY
    };

    public boolean hasSessionDay(int calendarDayOfWeek) {
        return (sessionDaysMask & (1 << (calendarDayOfWeek - 1))) != 0;
    }

    public void setSessionDay(int calendarDayOfWeek, boolean on) {
        int bit = 1 << (calendarDayOfWeek - 1);
        if (on) sessionDaysMask |= bit;
        else sessionDaysMask &= ~bit;
    }

    public boolean hasSchedule() {
        return sessionDaysMask != 0;
    }

    public String scheduleLabel() {
        if (!hasSchedule()) return "";
        StringBuilder sb = new StringBuilder();
        for (int dow : WEEK_ORDER) {
            if (!hasSessionDay(dow)) continue;
            if (sb.length() > 0) sb.append(" · ");
            sb.append(Fmt.dayName(dow));
        }
        if (sessionTimeMin >= 0) sb.append(" · ").append(Fmt.minutesToTime(sessionTimeMin));
        if (scheduleEnd > 0) sb.append(" · ").append(Tr.s("حتى")).append(" ").append(Fmt.date(scheduleEnd));
        return sb.toString();
    }

    public long nextScheduledSession(long now) {
        long next = rawNextScheduledSession(now);
        if (next <= 0) return 0;
        if (scheduleEnd > 0 && Fmt.startOfDay(next) > scheduleEnd) return 0;
        return next;
    }

    /** Sessions in the active package that are done since it started. */
    public int packageUsed() {
        int n = 0;
        for (Session s : sessions) if (s.isDone() && s.date >= packageStart) n++;
        return n;
    }

    public int packageRemaining() {
        return packageTotal <= 0 ? 0 : Math.max(0, packageTotal - packageUsed());
    }

    private long rawNextScheduledSession(long now) {
        if (!hasSchedule()) return 0;
        for (int d = 0; d <= 7; d++) {
            java.util.Calendar c = java.util.Calendar.getInstance();
            c.setTimeInMillis(now);
            c.add(java.util.Calendar.DAY_OF_YEAR, d);
            if (!hasSessionDay(c.get(java.util.Calendar.DAY_OF_WEEK))) continue;
            c.set(java.util.Calendar.SECOND, 0);
            c.set(java.util.Calendar.MILLISECOND, 0);
            if (sessionTimeMin >= 0) {
                c.set(java.util.Calendar.HOUR_OF_DAY, sessionTimeMin / 60);
                c.set(java.util.Calendar.MINUTE, sessionTimeMin % 60);
                if (c.getTimeInMillis() > now) return c.getTimeInMillis();
            } else {
                c.set(java.util.Calendar.HOUR_OF_DAY, 0);
                c.set(java.util.Calendar.MINUTE, 0);

                return c.getTimeInMillis();
            }
        }
        return 0;
    }

    public String nextScheduledLabel(long now) {
        long next = nextScheduledSession(now);
        if (next <= 0) return "";
        long today = Fmt.startOfDay(now);
        long nextDay = Fmt.startOfDay(next);
        long days = Math.round((nextDay - today) / 86400000.0);
        String day;
        if (days == 0) day = Tr.s("اليوم");
        else if (days == 1) day = Tr.s("غدًا");
        else day = Fmt.dayDate(next);
        return sessionTimeMin >= 0 ? day + " · " + Fmt.minutesToTime(sessionTimeMin) : day;
    }

    public long effectiveNextAppointment(long now) {
        if (nextAppointment > now) return nextAppointment;
        return nextScheduledSession(now);
    }

    public boolean isNextAppointmentAuto(long now) {
        return nextAppointment <= now && nextScheduledSession(now) > 0;
    }

    public boolean nextAppointmentHasTime(long now) {
        return nextAppointment > now || sessionTimeMin >= 0;
    }

    public String nextAppointmentLabel(long now) {
        long t = effectiveNextAppointment(now);
        if (t <= 0) return "";
        return nextAppointmentHasTime(now) ? Fmt.dateTime(t) : Fmt.dayDate(t);
    }

    public String displayName() {
        return name == null || name.trim().isEmpty() ? Tr.s("(بدون اسم)") : name.trim();
    }

    private static double round2(double v) {
        return Math.round(v * 100.0) / 100.0;
    }

    public double totalCharged() {
        double t = 0;
        for (Session s : sessions) if (s.isDone()) t += s.fee;
        return round2(t);
    }

    public double totalPaid() {
        double t = 0;
        for (Payment p : payments) t += p.amount;
        return round2(t);
    }

    public double balance() {
        return round2(totalCharged() - totalPaid());
    }

    public List<Session> sessionsNewestFirst() {
        List<Session> copy = new ArrayList<>(sessions);
        Collections.sort(copy, new Comparator<Session>() {
            @Override
            public int compare(Session a, Session b) {
                return Long.compare(b.date, a.date);
            }
        });
        return copy;
    }

    public List<Session> sessionsOldestFirst() {
        List<Session> copy = new ArrayList<>(sessions);
        Collections.sort(copy, new Comparator<Session>() {
            @Override
            public int compare(Session a, Session b) {
                return Long.compare(a.date, b.date);
            }
        });
        return copy;
    }

    public Session lastSession() {
        Session best = null;
        for (Session s : sessions) {
            if (best == null || s.date > best.date) best = s;
        }
        return best;
    }

    public double averagePainDrop() {
        double sum = 0;
        int n = 0;
        for (Session s : sessions) {
            if (s.hasPain()) {
                sum += (s.painBefore - s.painAfter);
                n++;
            }
        }
        return n == 0 ? -1000 : sum / n;
    }

    public int painSessionCount() {
        int n = 0;
        for (Session s : sessions) if (s.hasPain()) n++;
        return n;
    }

    public long lastActivity() {
        long t = createdAt;
        for (Session s : sessions) if (s.date > t) t = s.date;
        return t;
    }
}
