package com.ast2012a.clinicalmaster;

import android.Manifest;
import android.app.TimePickerDialog;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.text.format.DateFormat;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.materialswitch.MaterialSwitch;

/**
 * Reminder settings: master switch, alerts per day and their times, a reminder before each session,
 * allowed weekdays, quiet hours, and the three reminder types. Every change is saved at once and the
 * next alarm is set again.
 */
public class NotificationSettingsActivity extends AppCompatActivity {

    private LinearLayout container;
    private ReminderPlanner.Config cfg;
    private ActivityResultLauncher<String> permissionLauncher;

    @Override
    public void finish() {
        super.finish();
        Motion.back(this);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_notification_settings);
        MaterialToolbar toolbar = findViewById(R.id.toolbar);
        toolbar.setNavigationOnClickListener(v -> finish());
        container = findViewById(R.id.ns_container);

        permissionLauncher = registerForActivityResult(new ActivityResultContracts.RequestPermission(), granted -> {
            if (granted) {
                setMaster(true);
            } else {
                Toast.makeText(this, R.string.rm_perm_denied, Toast.LENGTH_SHORT).show();
                render();
            }
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        // also refreshes the exact-alarm row after coming back from the system screen
        render();
        ReminderEngine.reschedule(this);
    }

    // ------------------------------------------------------------------ state

    private boolean hasNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            return ActivityCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                    == PackageManager.PERMISSION_GRANTED;
        }
        return true;
    }

    private boolean masterOn() {
        return ReminderConfig.masterOn(this) && hasNotificationPermission();
    }

    private void setMaster(boolean on) {
        ReminderConfig.setMasterOn(this, on);
        if (on) ReminderEngine.ensureAllChannels(this);
        ReminderEngine.onSettingsChanged(this);
        render();
    }

    private void changed() {
        ReminderConfig.save(this, cfg);
        ReminderEngine.onSettingsChanged(this);
        render();
    }

    // ---------------------------------------------------------------- building

    private void render() {
        cfg = ReminderConfig.load(this);
        container.removeAllViews();

        LinearLayout master = group();
        master.addView(switchRow(R.drawable.ic_bell, getString(R.string.rm_master_title),
                getString(masterOn() ? R.string.rm_master_on : R.string.rm_master_off), masterOn(), v -> {
                    if (masterOn()) {
                        setMaster(false);
                    } else if (!hasNotificationPermission()) {
                        permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS);
                    } else {
                        setMaster(true);
                    }
                }));
        if (masterOn() && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            master.addView(divider(58));
            boolean exact = ReminderEngine.canExact(this);
            View.OnClickListener openExact = exact ? null : (v -> openExactAlarmSettings());
            master.addView(infoRow(R.drawable.ic_history, getString(R.string.rm_exact_title),
                    getString(exact ? R.string.rm_exact_ok : R.string.rm_exact_no), openExact));
        }
        container.addView(master);
        if (!masterOn()) return;

        // ---- when
        container.addView(sectionLabel(getString(R.string.rm_sec_when)));
        LinearLayout when = group();

        when.addView(titleOnlyRow(getString(R.string.rm_count_title)));
        int[] countRes = {R.string.rm_count_1, R.string.rm_count_2, R.string.rm_count_3};
        String[] countLabels = new String[3];
        for (int i = 0; i < 3; i++) countLabels[i] = getString(countRes[i]);
        when.addView(chipRow(countLabels, cfg.count - 1, idx -> {
            cfg.count = idx + 1;
            changed();
        }));
        for (int i = 0; i < cfg.count; i++) {
            final int slot = i;
            when.addView(divider(18));
            String label = cfg.count == 1 ? getString(R.string.rm_time_single) : getString(R.string.rm_time_n, i + 1);
            when.addView(valueRow(label, ReminderConfig.timeLabel(this, cfg.slotMin[i]),
                    v -> pickTime(cfg.slotMin[slot], m -> {
                        cfg.slotMin[slot] = m;
                        changed();
                    })));
        }

        when.addView(divider(18));
        when.addView(switchRow(0, getString(R.string.rm_before_row),
                cfg.beforeOn ? getString(R.string.rm_before_sub_on, cfg.beforeMin) : getString(R.string.rm_before_sub_off),
                cfg.beforeOn, v -> {
                    cfg.beforeOn = !cfg.beforeOn;
                    changed();
                }));
        if (cfg.beforeOn) {
            String[] labels = new String[ReminderConfig.BEFORE_CHOICES.length];
            int selected = 0;
            for (int i = 0; i < labels.length; i++) {
                labels[i] = getString(R.string.rm_min_chip, ReminderConfig.BEFORE_CHOICES[i]);
                if (ReminderConfig.BEFORE_CHOICES[i] == cfg.beforeMin) selected = i;
            }
            when.addView(chipRow(labels, selected, idx -> {
                cfg.beforeMin = ReminderConfig.BEFORE_CHOICES[idx];
                changed();
            }));
        }

        when.addView(divider(18));
        when.addView(titleOnlyRow(getString(R.string.rm_days_title)));
        when.addView(daysRow());
        if (cfg.daysMask == 0) when.addView(warning(getString(R.string.rm_days_none)));

        when.addView(divider(18));
        when.addView(switchRow(0, getString(R.string.rm_quiet_title),
                cfg.quietOn ? getString(R.string.rm_quiet_sub_on,
                        ReminderConfig.timeLabel(this, cfg.quietStart), ReminderConfig.timeLabel(this, cfg.quietEnd))
                        : getString(R.string.rm_quiet_sub_off),
                cfg.quietOn, v -> {
                    cfg.quietOn = !cfg.quietOn;
                    changed();
                }));
        if (cfg.quietOn) {
            when.addView(divider(18));
            when.addView(valueRow(getString(R.string.rm_quiet_from), ReminderConfig.timeLabel(this, cfg.quietStart),
                    v -> pickTime(cfg.quietStart, m -> {
                        cfg.quietStart = m;
                        changed();
                    })));
            when.addView(divider(18));
            when.addView(valueRow(getString(R.string.rm_quiet_to), ReminderConfig.timeLabel(this, cfg.quietEnd),
                    v -> pickTime(cfg.quietEnd, m -> {
                        cfg.quietEnd = m;
                        changed();
                    })));
        }
        container.addView(when);

        // ---- types
        container.addView(sectionLabel(getString(R.string.rm_sec_types)));
        LinearLayout types = group();
        types.addView(switchRow(0, getString(R.string.rm_type_today), getString(R.string.rm_type_today_sub),
                cfg.typeToday, v -> {
                    cfg.typeToday = !cfg.typeToday;
                    changed();
                }));
        types.addView(divider(18));
        types.addView(switchRow(0, getString(R.string.rm_type_overdue), getString(R.string.rm_type_overdue_sub),
                cfg.typeOverdue, v -> {
                    cfg.typeOverdue = !cfg.typeOverdue;
                    changed();
                }));
        types.addView(divider(18));
        types.addView(switchRow(0, getString(R.string.rm_type_inactive), getString(R.string.rm_type_inactive_sub),
                cfg.typeInactive, v -> {
                    cfg.typeInactive = !cfg.typeInactive;
                    changed();
                }));
        if (!cfg.anyType()) types.addView(warning(getString(R.string.rm_types_none)));
        container.addView(types);
    }

    private void openExactAlarmSettings() {
        try {
            Intent i = new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:" + getPackageName()));
            startActivity(i);
        } catch (RuntimeException e) {
            // some devices do not have this screen; nothing else to do
        }
    }

    // --------------------------------------------------------------- pickers

    private interface IntConsumer {
        void accept(int value);
    }

    private void pickTime(int minutes, IntConsumer onPicked) {
        new TimePickerDialog(this, (view, h, m) -> onPicked.accept(h * 60 + m),
                minutes / 60, minutes % 60, DateFormat.is24HourFormat(this)).show();
    }

    // ----------------------------------------------------------------- views

    private LinearLayout group() {
        LinearLayout g = new LinearLayout(this, null, 0, R.style.Settings_Group);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = Ui.dp(this, 14);
        g.setLayoutParams(lp);
        return g;
    }

    private TextView sectionLabel(String text) {
        TextView t = new TextView(this, null, 0, R.style.Settings_SectionLabel);
        t.setText(text);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(Ui.dp(this, 6), Ui.dp(this, 4), Ui.dp(this, 6), Ui.dp(this, 8));
        t.setLayoutParams(lp);
        return t;
    }

    private View divider(int startDp) {
        View v = new View(this, null, 0, R.style.Settings_Divider);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 1));
        lp.setMarginStart(Ui.dp(this, startDp));
        v.setLayoutParams(lp);
        return v;
    }

    private LinearLayout rowShell(int iconRes) {
        LinearLayout row = new LinearLayout(this, null, 0, R.style.Settings_Row);
        row.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        if (iconRes != 0) {
            ImageView icon = new ImageView(this, null, 0, R.style.Settings_RowIcon);
            icon.setImageResource(iconRes);
            LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(Ui.dp(this, 24), Ui.dp(this, 24));
            ilp.setMarginEnd(Ui.dp(this, 16));
            row.addView(icon, ilp);
        }
        return row;
    }

    private LinearLayout texts(String title, String subtitle) {
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView t = new TextView(this, null, 0, R.style.Settings_RowTitle);
        t.setText(title);
        col.addView(t, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        if (subtitle != null) {
            TextView s = new TextView(this, null, 0, R.style.Settings_RowSubtitle);
            s.setText(subtitle);
            LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            slp.topMargin = Ui.dp(this, 2);
            col.addView(s, slp);
        }
        return col;
    }

    private View switchRow(int iconRes, String title, String subtitle, boolean checked, View.OnClickListener onClick) {
        LinearLayout row = rowShell(iconRes);
        row.addView(texts(title, subtitle));
        MaterialSwitch sw = new MaterialSwitch(this);
        sw.setChecked(checked);
        sw.setClickable(false);
        sw.setFocusable(false);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.setMarginStart(Ui.dp(this, 8));
        row.addView(sw, slp);
        row.setOnClickListener(onClick);
        return row;
    }

    private View infoRow(int iconRes, String title, String subtitle, View.OnClickListener onClick) {
        LinearLayout row = rowShell(iconRes);
        row.addView(texts(title, subtitle));
        if (onClick != null) {
            row.setOnClickListener(onClick);
        } else {
            row.setClickable(false);
            row.setFocusable(false);
        }
        return row;
    }

    private View titleOnlyRow(String title) {
        LinearLayout row = rowShell(0);
        row.setClickable(false);
        row.setFocusable(false);
        row.setMinimumHeight(0);
        row.setPadding(row.getPaddingLeft(), Ui.dp(this, 14), row.getPaddingRight(), Ui.dp(this, 6));
        row.addView(texts(title, null));
        return row;
    }

    private View valueRow(String title, String value, View.OnClickListener onClick) {
        LinearLayout row = rowShell(0);
        row.addView(texts(title, null));
        TextView v = new TextView(this);
        v.setText(value);
        v.setTextSize(15f);
        v.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        v.setTextColor(Ui.attr(this, R.attr.cmAccent));
        row.addView(v, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        row.setOnClickListener(onClick);
        return row;
    }

    private TextView warning(String text) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextSize(13f);
        t.setTextColor(getColor(R.color.text_secondary));
        t.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START);
        t.setPadding(Ui.dp(this, 18), Ui.dp(this, 4), Ui.dp(this, 18), Ui.dp(this, 14));
        return t;
    }

    private TextView chip(String text, boolean selected) {
        TextView c = new TextView(this);
        c.setText(text);
        c.setTextSize(14f);
        c.setGravity(Gravity.CENTER);
        c.setSingleLine(true);
        c.setMinHeight(Ui.dp(this, 42));
        c.setBackgroundResource(selected ? R.drawable.bg_glass_chip_selected : R.drawable.bg_glass_chip);
        c.setTextColor(selected ? getColor(R.color.white) : getColor(R.color.text_primary));
        if (selected) c.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        c.setClickable(true);
        c.setFocusable(true);
        c.setPadding(Ui.dp(this, 6), 0, Ui.dp(this, 6), 0);
        return c;
    }

    private View chipRow(String[] labels, int selected, IntConsumer onPick) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(Ui.dp(this, 14), Ui.dp(this, 2), Ui.dp(this, 14), Ui.dp(this, 14));
        for (int i = 0; i < labels.length; i++) {
            final int idx = i;
            TextView c = chip(labels[i], i == selected);
            c.setOnClickListener(v -> onPick.accept(idx));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            lp.setMargins(Ui.dp(this, 4), 0, Ui.dp(this, 4), 0);
            row.addView(c, lp);
        }
        return row;
    }

    /** Seven day chips in the app's week order (Saturday first). */
    private View daysRow() {
        int[] names = {R.string.rm_d1, R.string.rm_d2, R.string.rm_d3, R.string.rm_d4,
                R.string.rm_d5, R.string.rm_d6, R.string.rm_d7};
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(Ui.dp(this, 10), Ui.dp(this, 2), Ui.dp(this, 10), Ui.dp(this, 14));
        for (int dow : Patient.WEEK_ORDER) {
            final int bit = 1 << (dow - 1);
            boolean on = (cfg.daysMask & bit) != 0;
            TextView c = chip(getString(names[dow - 1]), on);
            c.setTextSize(12f);
            c.setOnClickListener(v -> {
                cfg.daysMask ^= bit;
                changed();
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            lp.setMargins(Ui.dp(this, 2), 0, Ui.dp(this, 2), 0);
            row.addView(c, lp);
        }
        return row;
    }
}
