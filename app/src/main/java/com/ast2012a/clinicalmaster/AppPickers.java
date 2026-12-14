package com.ast2012a.clinicalmaster;

import android.app.Activity;
import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.text.format.DateFormat;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.text.DateFormatSymbols;
import java.util.Calendar;

/**
 * In-app date and time pickers that use the app's own dialog, colours and shapes
 * instead of the system DatePickerDialog / TimePickerDialog.
 */
final class AppPickers {
    interface MinutesResult {
        void onMinutes(int minutesOfDay);
    }

    private AppPickers() {
    }

    // ------------------------------------------------------------------ date

    static void pickDate(final Activity a, final long initial, final PatientDialogs.TimeResult result) {
        final Calendar start = Calendar.getInstance();
        start.setTimeInMillis(initial);
        final int[] shown = {start.get(Calendar.YEAR), start.get(Calendar.MONTH)};
        final int[] picked = {start.get(Calendar.YEAR), start.get(Calendar.MONTH), start.get(Calendar.DAY_OF_MONTH)};
        final String[] months = a.getResources().getStringArray(R.array.cal_months);
        final String[] weekdays = a.getResources().getStringArray(R.array.cal_weekdays_short);
        final boolean rtl = a.getResources().getConfiguration().getLayoutDirection() == View.LAYOUT_DIRECTION_RTL;
        final int primary = Ui.attr(a, R.attr.cmPrimary);
        final int textPrimary = a.getColor(R.color.text_primary);
        final int textSecondary = a.getColor(R.color.text_secondary);

        final LinearLayout root = new LinearLayout(a);
        root.setOrientation(LinearLayout.VERTICAL);

        final TextView summary = text(a, 0, 20f, textPrimary, true);
        summary.setGravity(Gravity.CENTER);
        root.addView(summary, matchWrap());

        LinearLayout nav = new LinearLayout(a);
        nav.setGravity(Gravity.CENTER_VERTICAL);
        final TextView prev = navButton(a, rtl ? "›" : "‹", primary);
        final TextView next = navButton(a, rtl ? "‹" : "›", primary);
        final TextView title = text(a, 0, 16f, textPrimary, true);
        title.setGravity(Gravity.CENTER);
        nav.addView(prev);
        nav.addView(title, new LinearLayout.LayoutParams(0, Ui.dp(a, 44), 1f));
        nav.addView(next);
        LinearLayout.LayoutParams navLp = matchWrap();
        navLp.topMargin = Ui.dp(a, 8);
        root.addView(nav, navLp);

        LinearLayout names = new LinearLayout(a);
        for (String w : weekdays) {
            TextView t = text(a, 0, 12f, textSecondary, true);
            t.setGravity(Gravity.CENTER);
            names.addView(t, new LinearLayout.LayoutParams(0, Ui.dp(a, 30), 1f));
            t.setText(w);
        }
        root.addView(names, matchWrap());

        final LinearLayout grid = new LinearLayout(a);
        grid.setOrientation(LinearLayout.VERTICAL);
        root.addView(grid, matchWrap());

        final Runnable[] render = new Runnable[1];
        render[0] = () -> {
            title.setText(months[shown[1]] + " " + shown[0]);
            Calendar c = Calendar.getInstance();
            c.clear();
            c.set(shown[0], shown[1], 1);
            int daysInMonth = c.getActualMaximum(Calendar.DAY_OF_MONTH);
            int firstCol = c.get(Calendar.DAY_OF_WEEK) % 7; // Saturday first
            Calendar today = Calendar.getInstance();
            Calendar chosen = Calendar.getInstance();
            chosen.clear();
            chosen.set(picked[0], picked[1], picked[2]);
            summary.setText(Fmt.dayDate(chosen.getTimeInMillis()) + "  " + picked[0]);

            grid.removeAllViews();
            int day = 1;
            for (int row = 0; row < 6 && day <= daysInMonth; row++) {
                LinearLayout line = new LinearLayout(a);
                for (int col = 0; col < 7; col++) {
                    final int d = day;
                    if ((row == 0 && col < firstCol) || day > daysInMonth) {
                        line.addView(new View(a), new LinearLayout.LayoutParams(0, Ui.dp(a, 42), 1f));
                        continue;
                    }
                    boolean sel = picked[0] == shown[0] && picked[1] == shown[1] && picked[2] == d;
                    boolean isToday = today.get(Calendar.YEAR) == shown[0] && today.get(Calendar.MONTH) == shown[1]
                            && today.get(Calendar.DAY_OF_MONTH) == d;
                    line.addView(cell(a, String.valueOf(d), sel, isToday, primary, textPrimary, 42, 38, () -> {
                        picked[0] = shown[0];
                        picked[1] = shown[1];
                        picked[2] = d;
                        render[0].run();
                    }), new LinearLayout.LayoutParams(0, Ui.dp(a, 42), 1f));
                    day++;
                }
                grid.addView(line, matchWrap());
            }
        };

        prev.setOnClickListener(v -> {
            if (--shown[1] < 0) {
                shown[1] = 11;
                shown[0]--;
            }
            render[0].run();
        });
        next.setOnClickListener(v -> {
            if (++shown[1] > 11) {
                shown[1] = 0;
                shown[0]++;
            }
            render[0].run();
        });
        title.setOnClickListener(v -> {
            final int base = Calendar.getInstance().get(Calendar.YEAR) - 5;
            CharSequence[] years = new CharSequence[16];
            for (int i = 0; i < years.length; i++) years[i] = String.valueOf(base + i);
            new ClaudeDialog(a).setTitle(String.valueOf(shown[0])).setItems(years, (dlg, which) -> {
                shown[0] = base + which;
                render[0].run();
            }).show();
        });
        Ui.applyPressFeedback(title);
        render[0].run();

        new ClaudeDialog(a)
                .setTitle(Tr.s("اختر التاريخ"))
                .setView(root)
                .setPositiveButton(a.getString(R.string.ui_ok), (d, w) -> {
                    Calendar out = Calendar.getInstance();
                    out.setTimeInMillis(initial);
                    out.set(picked[0], picked[1], picked[2]);
                    result.onTime(out.getTimeInMillis());
                })
                .setNegativeButton(a.getString(R.string.ui_cancel), null)
                .setNeutralButton(Tr.s("اليوم"), (d, w) -> {
                    Calendar out = Calendar.getInstance();
                    Calendar init = Calendar.getInstance();
                    init.setTimeInMillis(initial);
                    out.set(Calendar.HOUR_OF_DAY, init.get(Calendar.HOUR_OF_DAY));
                    out.set(Calendar.MINUTE, init.get(Calendar.MINUTE));
                    out.set(Calendar.SECOND, 0);
                    out.set(Calendar.MILLISECOND, 0);
                    result.onTime(out.getTimeInMillis());
                })
                .show();
    }

    // ------------------------------------------------------------------ time

    static void pickTime(final Activity a, int minutesOfDay, boolean is24, final MinutesResult result) {
        final boolean h24 = is24;
        final int[] time = {Math.max(0, Math.min(1439, minutesOfDay)) / 60, Math.max(0, Math.min(1439, minutesOfDay)) % 60};
        final int[] mode = {0}; // 0 = hour, 1 = minute
        final int primary = Ui.attr(a, R.attr.cmPrimary);
        final int soft = Ui.attr(a, R.attr.cmPrimarySoft);
        final int textPrimary = a.getColor(R.color.text_primary);
        final int textSecondary = a.getColor(R.color.text_secondary);
        final String[] ampm = new DateFormatSymbols().getAmPmStrings();

        final LinearLayout root = new LinearLayout(a);
        root.setOrientation(LinearLayout.VERTICAL);

        // time display is always left-to-right so it reads like a clock
        final LinearLayout display = new LinearLayout(a);
        display.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        display.setGravity(Gravity.CENTER);
        final TextView hourView = segment(a, textPrimary);
        final TextView colon = text(a, 0, 40f, textSecondary, true);
        colon.setText(":");
        final TextView minView = segment(a, textPrimary);
        display.addView(hourView);
        display.addView(colon);
        display.addView(minView);
        final TextView amView = text(a, 0, 14f, textPrimary, true);
        final TextView pmView = text(a, 0, 14f, textPrimary, true);
        if (!h24) {
            LinearLayout col = new LinearLayout(a);
            col.setOrientation(LinearLayout.VERTICAL);
            for (TextView t : new TextView[]{amView, pmView}) {
                t.setGravity(Gravity.CENTER);
                t.setPadding(Ui.dp(a, 10), 0, Ui.dp(a, 10), 0);
                col.addView(t, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, Ui.dp(a, 36)));
                Ui.applyPressFeedback(t);
            }
            amView.setText(ampm[0]);
            pmView.setText(ampm[1]);
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            clp.setMarginStart(Ui.dp(a, 10));
            display.addView(col, clp);
        }
        root.addView(display, matchWrap());

        final LinearLayout grid = new LinearLayout(a);
        grid.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams glp = matchWrap();
        glp.topMargin = Ui.dp(a, 12);
        root.addView(grid, glp);

        final LinearLayout fine = new LinearLayout(a);
        fine.setGravity(Gravity.CENTER);
        fine.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        final TextView minus = navButton(a, "−", primary);
        final TextView plus = navButton(a, "+", primary);
        final TextView fineLabel = text(a, 0, 14f, textSecondary, false);
        fineLabel.setGravity(Gravity.CENTER);
        fine.addView(minus);
        fine.addView(fineLabel, new LinearLayout.LayoutParams(Ui.dp(a, 90), ViewGroup.LayoutParams.WRAP_CONTENT));
        fine.addView(plus);
        root.addView(fine, matchWrap());

        final Runnable[] render = new Runnable[1];
        render[0] = () -> {
            hourView.setText(String.format(java.util.Locale.US, "%02d", h24 ? time[0] : (time[0] % 12 == 0 ? 12 : time[0] % 12)));
            minView.setText(String.format(java.util.Locale.US, "%02d", time[1]));
            tint(hourView, mode[0] == 0, primary, soft, textPrimary);
            tint(minView, mode[0] == 1, primary, soft, textPrimary);
            if (!h24) {
                boolean pm = time[0] >= 12;
                tint(amView, !pm, primary, soft, textPrimary);
                tint(pmView, pm, primary, soft, textPrimary);
            }
            fine.setVisibility(mode[0] == 1 ? View.VISIBLE : View.INVISIBLE);
            fineLabel.setText("±1");

            grid.removeAllViews();
            final int cols = h24 && mode[0] == 0 ? 6 : 4;
            int count = mode[0] == 1 ? 12 : (h24 ? 24 : 12);
            LinearLayout line = null;
            for (int i = 0; i < count; i++) {
                if (i % cols == 0) {
                    line = new LinearLayout(a);
                    line.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
                    grid.addView(line, matchWrap());
                }
                final int value;
                final String label;
                boolean sel;
                if (mode[0] == 1) {
                    value = i * 5;
                    label = String.format(java.util.Locale.US, "%02d", value);
                    sel = time[1] == value;
                } else if (h24) {
                    value = i;
                    label = String.format(java.util.Locale.US, "%02d", value);
                    sel = time[0] == value;
                } else {
                    value = i + 1; // 1..12
                    label = String.valueOf(value);
                    sel = (time[0] % 12 == 0 ? 12 : time[0] % 12) == value;
                }
                line.addView(cell(a, label, sel, false, primary, textPrimary, 50, 44, () -> {
                    if (mode[0] == 1) {
                        time[1] = value;
                    } else {
                        boolean pm = time[0] >= 12;
                        time[0] = h24 ? value : (value % 12) + (pm ? 12 : 0);
                        mode[0] = 1;
                    }
                    render[0].run();
                }), new LinearLayout.LayoutParams(0, Ui.dp(a, 50), 1f));
            }
        };

        hourView.setOnClickListener(v -> {
            mode[0] = 0;
            render[0].run();
        });
        minView.setOnClickListener(v -> {
            mode[0] = 1;
            render[0].run();
        });
        Ui.applyPressFeedback(hourView);
        Ui.applyPressFeedback(minView);
        amView.setOnClickListener(v -> {
            if (time[0] >= 12) time[0] -= 12;
            render[0].run();
        });
        pmView.setOnClickListener(v -> {
            if (time[0] < 12) time[0] += 12;
            render[0].run();
        });
        minus.setOnClickListener(v -> {
            time[1] = (time[1] + 59) % 60;
            render[0].run();
        });
        plus.setOnClickListener(v -> {
            time[1] = (time[1] + 1) % 60;
            render[0].run();
        });
        render[0].run();

        new ClaudeDialog(a)
                .setTitle(a.getString(R.string.ui_pick_time))
                .setView(root)
                .setPositiveButton(a.getString(R.string.ui_ok), (d, w) -> result.onMinutes(time[0] * 60 + time[1]))
                .setNegativeButton(a.getString(R.string.ui_cancel), null)
                .show();
    }

    static boolean system24(Context c) {
        return DateFormat.is24HourFormat(c);
    }

    // --------------------------------------------------------------- helpers

    private static LinearLayout.LayoutParams matchWrap() {
        return new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    private static TextView text(Context c, int unused, float sp, int color, boolean bold) {
        TextView t = new TextView(c);
        t.setTextSize(sp);
        t.setTextColor(color);
        t.getPaint().setFakeBoldText(bold);
        return t;
    }

    private static TextView navButton(Context c, String glyph, int color) {
        TextView t = text(c, 0, 26f, color, true);
        t.setText(glyph);
        t.setGravity(Gravity.CENTER);
        t.setLayoutParams(new LinearLayout.LayoutParams(Ui.dp(c, 44), Ui.dp(c, 44)));
        t.setClickable(true);
        t.setFocusable(true);
        t.setBackground(circle(Ui.attr(c, R.attr.cmPrimarySoft)));
        Ui.applyPressFeedback(t);
        return t;
    }

    private static TextView segment(Context c, int color) {
        TextView t = text(c, 0, 44f, color, true);
        t.setGravity(Gravity.CENTER);
        t.setPadding(Ui.dp(c, 12), Ui.dp(c, 4), Ui.dp(c, 12), Ui.dp(c, 4));
        t.setClickable(true);
        t.setFocusable(true);
        return t;
    }

    private static void tint(TextView t, boolean active, int primary, int soft, int normal) {
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(Ui.dp(t.getContext(), 14));
        bg.setColor(active ? soft : 0);
        t.setBackground(bg);
        t.setTextColor(active ? primary : normal);
    }

    private static GradientDrawable circle(int color) {
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.OVAL);
        g.setColor(color);
        return g;
    }

    /** A tappable round cell: filled when selected, outlined when it marks today. */
    private static View cell(Context c, String label, boolean selected, boolean ring, int primary, int textColor,
                             int cellDp, int circleDp, final Runnable onClick) {
        FrameLayout box = new FrameLayout(c);
        TextView t = new TextView(c);
        t.setText(label);
        t.setTextSize(15f);
        t.setGravity(Gravity.CENTER);
        t.setClickable(true);
        t.setFocusable(true);
        if (selected) {
            t.setBackground(circle(primary));
            t.setTextColor(Ui.attr(c, R.attr.cmOnPrimary));
            t.getPaint().setFakeBoldText(true);
        } else {
            t.setTextColor(textColor);
            if (ring) {
                GradientDrawable g = circle(0);
                g.setStroke(Ui.dp(c, 1.5f), primary);
                t.setBackground(g);
            }
        }
        t.setOnClickListener(v -> onClick.run());
        Ui.applyPressFeedback(t);
        box.addView(t, new FrameLayout.LayoutParams(Ui.dp(c, circleDp), Ui.dp(c, circleDp), Gravity.CENTER));
        return box;
    }
}
