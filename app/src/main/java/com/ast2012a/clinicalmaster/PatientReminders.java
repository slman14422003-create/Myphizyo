package com.ast2012a.clinicalmaster;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.widget.Toast;

import java.net.URLEncoder;
import java.util.Calendar;
import java.util.List;

/** Reminder messages sent to patients (WhatsApp / SMS), usually the day before the session. */
final class PatientReminders {
    private static final String KEY_TEMPLATE = "pt_reminder_template";
    private static final String DEFAULT_TEMPLATE =
            "مرحبًا {name}، تذكير بموعد جلسة العلاج الطبيعي {when}. بانتظارك، وإن احتجت تغيير الموعد أخبرني.";

    private PatientReminders() {
    }

    static String template(Context ctx) {
        String t = ctx.getSharedPreferences(ReminderConfig.PREFS, Context.MODE_PRIVATE)
                .getString(KEY_TEMPLATE, null);
        return t == null || t.trim().isEmpty() ? Tr.s(DEFAULT_TEMPLATE) : t;
    }

    static void setTemplate(Context ctx, String text) {
        ctx.getSharedPreferences(ReminderConfig.PREFS, Context.MODE_PRIVATE).edit()
                .putString(KEY_TEMPLATE, text == null ? "" : text.trim()).apply();
    }

    static String whenLabel(Patient p, long time) {
        boolean hasTime = time > 0 && (p.sessionTimeMin >= 0 || p.nextAppointment == time);
        String day = Fmt.dayDate(time);
        return hasTime ? day + " · " + Fmt.time(time) : day;
    }

    static String message(Context ctx, Patient p, long time) {
        return template(ctx).replace("{name}", p.displayName()).replace("{when}", whenLabel(p, time));
    }

    /** Time of the patient's next session on the given day, or the start of that day. */
    static long sessionTimeOn(Patient p, long dayStart) {
        if (p.nextAppointment >= dayStart && p.nextAppointment < dayStart + 86400000L) {
            return p.nextAppointment;
        }
        if (p.sessionTimeMin >= 0) {
            Calendar c = Calendar.getInstance();
            c.setTimeInMillis(dayStart);
            c.set(Calendar.HOUR_OF_DAY, p.sessionTimeMin / 60);
            c.set(Calendar.MINUTE, p.sessionTimeMin % 60);
            return c.getTimeInMillis();
        }
        return dayStart;
    }

    static void sendTo(final Activity activity, final Patient p, final long time) {
        if (p.phone == null || p.phone.trim().isEmpty()) {
            Toast.makeText(activity, Tr.s("لا يوجد رقم هاتف لهذا المريض."), Toast.LENGTH_SHORT).show();
            return;
        }
        final String text = message(activity, p, time);
        new ClaudeDialog(activity)
                .setTitle(p.displayName())
                .setMessage(text)
                .setItemIcons(R.drawable.ic_message_circle, R.drawable.ic_message)
                .setItems(new String[]{Tr.s("إرسال عبر واتساب"), Tr.s("إرسال رسالة نصية")},
                        (d, which) -> {
                            if (which == 0) openWhatsApp(activity, p, text);
                            else openSms(activity, p, text);
                        })
                .show();
    }

    private static String intlDigits(String phone) {
        String raw = phone.trim().replace(" ", "").replace("-", "");
        String digits;
        if (raw.startsWith("+")) digits = raw.substring(1);
        else if (raw.startsWith("00")) digits = raw.substring(2);
        else return null;
        StringBuilder clean = new StringBuilder();
        for (int i = 0; i < digits.length(); i++) {
            char ch = digits.charAt(i);
            if (ch >= '0' && ch <= '9') clean.append(ch);
        }
        return clean.length() < 7 ? null : clean.toString();
    }

    private static void openWhatsApp(Activity activity, Patient p, String text) {
        String digits = intlDigits(p.phone);
        if (digits == null) {
            Toast.makeText(activity, R.string.pt_whatsapp_intl, Toast.LENGTH_LONG).show();
            return;
        }
        try {
            String url = "https://wa.me/" + digits + "?text=" + URLEncoder.encode(text, "UTF-8");
            activity.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
        } catch (ActivityNotFoundException | java.io.UnsupportedEncodingException e) {
            Toast.makeText(activity, R.string.pt_whatsapp_failed, Toast.LENGTH_SHORT).show();
        }
    }

    private static void openSms(Activity activity, Patient p, String text) {
        try {
            Intent i = new Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:" + Uri.encode(p.phone.trim())));
            i.putExtra("sms_body", text);
            activity.startActivity(i);
        } catch (ActivityNotFoundException e) {
            Toast.makeText(activity, Tr.s("لا يوجد تطبيق رسائل."), Toast.LENGTH_SHORT).show();
        }
    }

    /** List of tomorrow's patients; tapping one opens the send options. */
    static void showTomorrow(final Activity activity) {
        Calendar c = Calendar.getInstance();
        c.add(Calendar.DAY_OF_YEAR, 1);
        final long dayStart = Fmt.startOfDay(c.getTimeInMillis());
        final List<Patient> all = PatientManager.loadPatients(activity);
        final List<SessionReminder.Entry> entries = SessionReminder.patientsOnDay(all, dayStart);
        if (entries.isEmpty()) {
            new ClaudeDialog(activity)
                    .setTitle(Tr.s("تذكير مرضى الغد"))
                    .setMessage(Tr.s("لا توجد جلسات مجدولة غدًا."))
                    .setPositiveButton(Tr.s("حسنًا"), null)
                    .show();
            return;
        }
        String[] names = new String[entries.size() + 1];
        for (int i = 0; i < entries.size(); i++) {
            SessionReminder.Entry e = entries.get(i);
            names[i] = e.minutes >= 0 ? e.name + " · " + Fmt.minutesToTime(e.minutes) : e.name;
        }
        names[entries.size()] = Tr.s("تعديل نص الرسالة");
        new ClaudeDialog(activity)
                .setTitle(Tr.s("تذكير مرضى الغد") + " (" + entries.size() + ")")
                .setItems(names, (d, which) -> {
                    if (which == entries.size()) {
                        editTemplate(activity);
                        return;
                    }
                    String id = entries.get(which).id;
                    for (Patient p : all) {
                        if (p.id != null && p.id.equals(id)) {
                            sendTo(activity, p, sessionTimeOn(p, dayStart));
                            return;
                        }
                    }
                })
                .show();
    }

    static void editTemplate(final Activity activity) {
        PatientDialogs.showTextInput(activity, Tr.s("نص رسالة التذكير"),
                Tr.s("استخدم {name} للاسم و {when} للموعد"), null, template(activity),
                text -> setTemplate(activity, text));
    }
}
