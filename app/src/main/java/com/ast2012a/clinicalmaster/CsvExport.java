package com.ast2012a.clinicalmaster;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.widget.Toast;

import androidx.core.content.FileProvider;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** Exports sessions and payments as CSV (UTF-8 with BOM so Excel reads Arabic correctly). */
final class CsvExport {
    private CsvExport() {
    }

    private static String q(String v) {
        if (v == null) v = "";
        if (!v.isEmpty()) {
            char first = v.charAt(0);
            if (first == '=' || first == '+' || first == '-' || first == '@' || first == '\t' || first == '\r') v = "'" + v;
        }
        return "\"" + v.replace("\"", "\"\"").replace("\r", " ").replace("\n", " ") + "\"";
    }

    private static String row(String... cells) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < cells.length; i++) {
            if (i > 0) sb.append(',');
            sb.append(cells[i]);
        }
        return sb.toString();
    }

    private static String statusName(int status) {
        switch (status) {
            case Patient.Session.STATUS_CANCELLED: return Tr.s("ملغاة");
            case Patient.Session.STATUS_NO_SHOW: return Tr.s("لم يحضر");
            case Patient.Session.STATUS_POSTPONED: return Tr.s("مؤجلة");
            default: return Tr.s("تمت");
        }
    }

    /** One patient when {@code onlyPatientId} is set, otherwise everybody. */
    static void share(Context ctx, String onlyPatientId) {
        if (!(ctx instanceof android.app.Activity)) {
            write(ctx, onlyPatientId);
            return;
        }
        new ClaudeDialog((android.app.Activity) ctx)
                .setTitle(ctx.getString(R.string.csv_warn_title))
                .setMessage(ctx.getString(R.string.csv_warn_msg))
                .setPositiveButton(ctx.getString(R.string.csv_warn_go), (d, w) -> write(ctx, onlyPatientId))
                .setNegativeButton(ctx.getString(R.string.pt_cancel), null)
                .show();
    }

    private static void write(Context ctx, String onlyPatientId) {
        try {
            List<Patient> all = PatientManager.loadPatients(ctx);
            File dir = new File(ctx.getCacheDir(), "reports");
            if (!dir.exists() && !dir.mkdirs()) throw new IOException("mkdir");
            String stamp = new SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(new Date());
            File out = new File(dir, "sessions_" + stamp + ".csv");
            SimpleDateFormat day = new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US);
            try (Writer w = new OutputStreamWriter(new FileOutputStream(out), StandardCharsets.UTF_8)) {
                w.write('\uFEFF');
                w.write(row(q(Tr.s("المريض")), q(Tr.s("النوع")), q(Tr.s("التاريخ")),
                        q(Tr.s("الحالة")), q(Tr.s("البروتوكول")), q(Tr.s("المدة (د)")),
                        q(Tr.s("المبلغ")), q(Tr.s("ألم قبل")), q(Tr.s("ألم بعد")), q(Tr.s("ملاحظات"))));
                w.write("\r\n");
                for (Patient p : all) {
                    if (onlyPatientId != null && !onlyPatientId.equals(p.id)) continue;
                    for (Patient.Session s : p.sessionsOldestFirst()) {
                        w.write(row(q(p.displayName()), q(Tr.s("جلسة")),
                                q(day.format(new Date(s.date))), q(statusName(s.status)), q(s.protocol),
                                String.valueOf(s.durationMin), String.valueOf(s.fee),
                                s.painBefore >= 0 ? String.valueOf(s.painBefore) : "",
                                s.painAfter >= 0 ? String.valueOf(s.painAfter) : "", q(s.notes)));
                        w.write("\r\n");
                    }
                    for (Patient.Payment pay : p.payments) {
                        w.write(row(q(p.displayName()), q(Tr.s("دفعة")),
                                q(day.format(new Date(pay.date))), "", "", "", String.valueOf(pay.amount),
                                "", "", q(pay.note)));
                        w.write("\r\n");
                    }
                }
            }
            Uri uri = FileProvider.getUriForFile(ctx, ctx.getPackageName() + ".fileprovider", out);
            Intent send = new Intent(Intent.ACTION_SEND);
            send.setType("text/csv");
            send.putExtra(Intent.EXTRA_STREAM, uri);
            send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            Intent chooser = Intent.createChooser(send, Tr.s("تصدير الجلسات"));
            chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            ctx.startActivity(chooser);
        } catch (IOException | RuntimeException e) {
            Toast.makeText(ctx, Tr.s("تعذّر إنشاء الملف."), Toast.LENGTH_SHORT).show();
        }
    }
}
