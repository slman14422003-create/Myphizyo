package com.ast2012a.clinicalmaster;

import android.app.Activity;
import android.widget.Toast;

/** Extra per-patient actions: reminders, recurring plan, CSV export. */
final class PatientTools {
    private PatientTools() {
    }

    static void show(final Activity activity, final String patientId, final Runnable onChanged) {
        final Patient p = PatientManager.getPatient(activity, patientId);
        if (p == null) return;
        String[] items = {
                Tr.s("تذكير المريض بالموعد"),
                Tr.s("جدولة جلسات متكررة"),
                Tr.s("تصدير جلسات المريض (CSV)"),
                Tr.s("نص رسالة التذكير")
        };
        new ClaudeDialog(activity)
                .setTitle(Tr.s("أدوات إضافية"))
                .setItemIcons(R.drawable.ic_bell, R.drawable.ic_calendar,
                        R.drawable.ic_download, R.drawable.ic_edit)
                .setItems(items, (d, which) -> {
                    switch (which) {
                        case 0:
                            remind(activity, p);
                            break;
                        case 1:
                            RecurringSessions.show(activity, patientId);
                            break;
                        case 2:
                            CsvExport.share(activity, patientId);
                            break;
                        default:
                            PatientReminders.editTemplate(activity);
                            break;
                    }
                })
                .show();
    }

    private static void remind(Activity activity, Patient p) {
        long now = System.currentTimeMillis();
        long next = p.effectiveNextAppointment(now);
        if (next <= 0) {
            Toast.makeText(activity, Tr.s("لا يوجد موعد قادم لهذا المريض."), Toast.LENGTH_SHORT).show();
            return;
        }
        PatientReminders.sendTo(activity, p, next);
    }
}
