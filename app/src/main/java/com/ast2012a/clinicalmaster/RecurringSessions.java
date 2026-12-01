package com.ast2012a.clinicalmaster;

import android.app.Activity;
import android.app.TimePickerDialog;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.core.graphics.ColorUtils;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.util.Calendar;

/** Weekly plan editor: pick weekdays, a time and how many weeks it should run. */
final class RecurringSessions {
    private RecurringSessions() {
    }

    static void show(final Activity activity, final String patientId) {
        final Patient patient = PatientManager.getPatient(activity, patientId);
        if (patient == null) return;

        final int primary = Ui.attr(activity, R.attr.cmPrimary);
        final int[] mask = {patient.sessionDaysMask};
        final int[] timeMin = {patient.sessionTimeMin >= 0 ? patient.sessionTimeMin : 17 * 60};
        final int[] weeks = {8};

        LinearLayout root = new LinearLayout(activity);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = Ui.dp(activity, 22);
        root.setPadding(pad, Ui.dp(activity, 8), pad, 0);

        final TextView summary = new TextView(activity);
        summary.setTextSize(13f);
        summary.setTextColor(activity.getColor(R.color.text_secondary));

        // weekday chips
        LinearLayout daysRow = new LinearLayout(activity);
        daysRow.setOrientation(LinearLayout.HORIZONTAL);
        final TextView[] chips = new TextView[Patient.WEEK_ORDER.length];
        final Runnable[] refresh = new Runnable[1];
        for (int i = 0; i < chips.length; i++) {
            final int dow = Patient.WEEK_ORDER[i];
            TextView chip = new TextView(activity);
            String name = Fmt.dayName(dow);
            chip.setText(name.length() > 3 ? name.substring(0, 3) : name);
            chip.setGravity(Gravity.CENTER);
            chip.setTextSize(12f);
            chip.setMaxLines(1);
            chip.setMinHeight(Ui.dp(activity, 44));
            chip.setClickable(true);
            chip.setFocusable(true);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            lp.setMarginEnd(i == chips.length - 1 ? 0 : Ui.dp(activity, 4));
            daysRow.addView(chip, lp);
            chips[i] = chip;
            chip.setOnClickListener(v -> {
                mask[0] ^= (1 << (dow - 1));
                refresh[0].run();
            });
        }
        root.addView(daysRow, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // time button
        final TextView timeButton = new TextView(activity);
        timeButton.setGravity(Gravity.CENTER);
        timeButton.setTextSize(15f);
        timeButton.setMinHeight(Ui.dp(activity, 50));
        timeButton.setClickable(true);
        timeButton.setFocusable(true);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tlp.topMargin = Ui.dp(activity, 14);
        root.addView(timeButton, tlp);
        timeButton.setOnClickListener(v -> new TimePickerDialog(activity, (view, h, m) -> {
            timeMin[0] = h * 60 + m;
            refresh[0].run();
        }, timeMin[0] / 60, timeMin[0] % 60, false).show());

        // weeks stepper
        LinearLayout stepper = new LinearLayout(activity);
        stepper.setOrientation(LinearLayout.HORIZONTAL);
        stepper.setGravity(Gravity.CENTER_VERTICAL);
        final TextView minus = stepperButton(activity, "−");
        final TextView plus = stepperButton(activity, "+");
        final TextView weeksLabel = new TextView(activity);
        weeksLabel.setGravity(Gravity.CENTER);
        weeksLabel.setTextSize(15f);
        weeksLabel.setTextColor(activity.getColor(R.color.text_primary));
        stepper.addView(minus);
        stepper.addView(weeksLabel, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        stepper.addView(plus);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.topMargin = Ui.dp(activity, 10);
        root.addView(stepper, slp);
        minus.setOnClickListener(v -> {
            weeks[0] = Math.max(0, weeks[0] - 1);
            refresh[0].run();
        });
        plus.setOnClickListener(v -> {
            weeks[0] = Math.min(52, weeks[0] + 1);
            refresh[0].run();
        });

        LinearLayout.LayoutParams sumLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        sumLp.topMargin = Ui.dp(activity, 12);
        root.addView(summary, sumLp);

        refresh[0] = () -> {
            for (int i = 0; i < chips.length; i++) {
                boolean on = (mask[0] & (1 << (Patient.WEEK_ORDER[i] - 1))) != 0;
                GradientDrawable bg = new GradientDrawable();
                bg.setCornerRadius(Ui.dp(activity, 14));
                bg.setColor(on ? ColorUtils.setAlphaComponent(primary, 46) : activity.getColor(R.color.glass_fill_soft));
                bg.setStroke(Ui.dp(activity, 1), on ? primary : activity.getColor(R.color.glass_border));
                chips[i].setBackground(bg);
                chips[i].setTextColor(on ? primary : activity.getColor(R.color.text_secondary));
            }
            GradientDrawable tb = new GradientDrawable();
            tb.setCornerRadius(Ui.dp(activity, 16));
            tb.setColor(activity.getColor(R.color.glass_fill_soft));
            tb.setStroke(Ui.dp(activity, 1), activity.getColor(R.color.glass_border));
            timeButton.setBackground(tb);
            timeButton.setTextColor(activity.getColor(R.color.text_primary));
            timeButton.setText(Tr.s("وقت الجلسة") + "  ·  " + Fmt.minutesToTime(timeMin[0]));
            weeksLabel.setText(weeks[0] == 0 ? Tr.s("بدون نهاية")
                    : Tr.s("المدة") + ": " + weeks[0] + " " + Tr.s("أسبوع"));
            int perWeek = Integer.bitCount(mask[0] & 0x7F);
            summary.setText(weeks[0] == 0 ? perWeek + " " + Tr.s("جلسات أسبوعيًا، بدون تاريخ انتهاء")
                    : Tr.s("إجمالي الجلسات المخططة") + ": " + (perWeek * weeks[0]));
        };
        refresh[0].run();

        final AlertDialog dialog = new MaterialAlertDialogBuilder(activity)
                .setTitle(Tr.s("جدولة جلسات متكررة") + " · " + patient.displayName())
                .setView(root)
                .setNegativeButton(Tr.s("إلغاء"), null)
                .setPositiveButton(Tr.s("حفظ"), null)
                .create();
        dialog.setOnShowListener(d -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            if ((mask[0] & 0x7F) == 0) {
                Toast.makeText(activity, Tr.s("اختر يومًا واحدًا على الأقل."), Toast.LENGTH_SHORT).show();
                return;
            }
            Patient clash = Scheduling.findWeeklyConflict(activity, mask[0], timeMin[0], patientId);
            if (clash != null) {
                new MaterialAlertDialogBuilder(activity)
                        .setTitle(Tr.s("يوجد تعارض"))
                        .setMessage(Tr.s("هذا الموعد قريب من موعد المريض: ") + clash.displayName())
                        .setNegativeButton(Tr.s("تعديل"), null)
                        .setPositiveButton(Tr.s("حفظ على أي حال"), (x, w) -> {
                            save(activity, patientId, mask[0], timeMin[0], weeks[0]);
                            dialog.dismiss();
                        }).show();
                return;
            }
            save(activity, patientId, mask[0], timeMin[0], weeks[0]);
            dialog.dismiss();
        }));
        dialog.show();
    }

    private static TextView stepperButton(Activity activity, String text) {
        TextView t = new TextView(activity);
        t.setText(text);
        t.setGravity(Gravity.CENTER);
        t.setTextSize(20f);
        t.setTextColor(activity.getColor(R.color.text_primary));
        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.OVAL);
        bg.setColor(activity.getColor(R.color.glass_fill_soft));
        bg.setStroke(Ui.dp(activity, 1), activity.getColor(R.color.glass_border));
        t.setBackground(bg);
        t.setClickable(true);
        t.setFocusable(true);
        t.setLayoutParams(new LinearLayout.LayoutParams(Ui.dp(activity, 44), Ui.dp(activity, 44)));
        return t;
    }

    private static void save(Activity activity, String patientId, int mask, int timeMin, int weeks) {
        Patient p = PatientManager.getPatient(activity, patientId);
        if (p == null) return;
        p.sessionDaysMask = mask & 0x7F;
        p.sessionTimeMin = timeMin;
        if (weeks > 0) {
            Calendar end = Calendar.getInstance();
            end.add(Calendar.DAY_OF_YEAR, weeks * 7 - 1);
            p.scheduleEnd = Fmt.startOfDay(end.getTimeInMillis());
        } else {
            p.scheduleEnd = 0;
        }
        PatientManager.updatePatient(activity, p);
        try {
            ReminderEngine.reschedule(activity);
        } catch (Throwable ignored) {
        }
        Toast.makeText(activity, Tr.s("تم حفظ الجدول."), Toast.LENGTH_SHORT).show();
        if (activity instanceof PatientDetailActivity) activity.recreate();
    }
}
