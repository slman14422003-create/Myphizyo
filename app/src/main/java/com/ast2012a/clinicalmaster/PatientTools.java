package com.ast2012a.clinicalmaster;

import android.app.Activity;
import android.widget.Toast;

/** Extra per-patient actions: reminders, recurring plan, session package, CSV export. */
final class PatientTools {
    private PatientTools() {
    }

    static void show(final Activity activity, final String patientId, final Runnable onChanged) {
        final Patient p = PatientManager.getPatient(activity, patientId);
        if (p == null) return;
        String[] items = {
                Tr.s("تذكير المريض بالموعد"),
                Tr.s("جدولة جلسات متكررة"),
                Tr.s("باقة جلسات"),
                Tr.s("تصدير جلسات المريض (CSV)"),
                Tr.s("نص رسالة التذكير")
        };
        String message = p.packageTotal > 0
                ? Tr.s("الباقة") + ": " + p.packageRemaining() + " / " + p.packageTotal + " " + Tr.s("متبقية")
                : null;
        new ClaudeDialog(activity)
                .setTitle(Tr.s("أدوات إضافية"))
                .setMessage(message)
                .setItemIcons(R.drawable.ic_bell, R.drawable.ic_calendar, R.drawable.ic_clipboard,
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
                            editPackage(activity, patientId, onChanged);
                            break;
                        case 3:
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

    private static void editPackage(final Activity activity, final String patientId, final Runnable onChanged) {
        Patient p = PatientManager.getPatient(activity, patientId);
        if (p == null) return;
        PatientDialogs.showTextInput(activity, Tr.s("باقة جلسات"),
                Tr.s("عدد جلسات الباقة (0 لإلغائها)"), null,
                p.packageTotal > 0 ? String.valueOf(p.packageTotal) : "",
                text -> {
                    int n;
                    try {
                        n = Math.max(0, Math.min(200, Integer.parseInt(text.trim())));
                    } catch (NumberFormatException e) {
                        n = 0;
                    }
                    Patient latest = PatientManager.getPatient(activity, patientId);
                    if (latest == null) return;
                    if (n != latest.packageTotal) latest.packageStart = System.currentTimeMillis();
                    latest.packageTotal = n;
                    PatientManager.updatePatient(activity, latest);
                    Toast.makeText(activity, n > 0 ? Tr.s("تم حفظ الباقة.") : Tr.s("تم إلغاء الباقة."),
                            Toast.LENGTH_SHORT).show();
                    if (onChanged != null) onChanged.run();
                });
    }
}
