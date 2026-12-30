package com.ast2012a.clinicalmaster;

import android.Manifest;
import android.app.AlarmManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.text.format.Formatter;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.core.content.FileProvider;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.google.android.material.appbar.MaterialToolbar;

import java.io.File;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Maintenance and log screen: app health, a self-check, and the on-device diagnostic log. */
public class MaintenanceActivity extends BaseActivity {
    private static final int MAX_SHOWN = 150;

    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private LinearLayout healthBox, checksBox, listBox;
    private final TextView[] chips = new TextView[4];
    private int filter = 0;
    private List<DiagLog.Entry> entries;
    private TextView animToggle;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        buildUi();
        refresh();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        worker.shutdownNow();
    }

    private int dp(float v) {
        return Ui.dp(this, v);
    }

    private GradientDrawable box(int fill, int stroke, float radius) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(fill);
        g.setCornerRadius(dp(radius));
        if (stroke != 0) g.setStroke(dp(1), stroke);
        return g;
    }

    private TextView tv(String s, float sp, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        t.setTextDirection(View.TEXT_DIRECTION_LOCALE);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }

    private LinearLayout card() {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(dp(16), dp(14), dp(16), dp(14));
        c.setBackground(box(Ui.attr(this, R.attr.cmSurface2), Ui.attr(this, R.attr.cmStroke), 18));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(12);
        c.setLayoutParams(lp);
        return c;
    }

    private TextView button(String label, boolean primary, View.OnClickListener l) {
        TextView t = tv(label, 14f, primary ? Ui.attr(this, R.attr.cmOnPrimary) : getColor(R.color.text_primary), true);
        t.setGravity(Gravity.CENTER);
        t.setPadding(dp(10), dp(12), dp(10), dp(12));
        t.setBackground(primary ? box(Ui.attr(this, R.attr.cmPrimary), 0, 16)
                : box(Ui.attr(this, R.attr.cmSurface2), Ui.attr(this, R.attr.cmStroke), 16));
        t.setClickable(true);
        t.setOnClickListener(l);
        return t;
    }

    private void buildUi() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundResource(R.drawable.bg_app_gradient);

        MaterialToolbar tb = new MaterialToolbar(this);
        tb.setBackgroundColor(android.graphics.Color.TRANSPARENT);
        tb.setTitleTextColor(getColor(R.color.text_primary));
        tb.setTitle(R.string.mt_title);
        tb.setNavigationIcon(R.drawable.ic_arrow_back);
        tb.setNavigationContentDescription(R.string.ui_language_cancel);
        tb.setNavigationOnClickListener(v -> finish());
        root.addView(tb, new LinearLayout.LayoutParams(-1, dp(60)));

        ScrollView sv = new ScrollView(this);
        sv.setClipToPadding(false);
        sv.setVerticalScrollBarEnabled(false);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(16), dp(4), dp(16), dp(28));
        sv.addView(col, new ScrollView.LayoutParams(-1, -2));
        root.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1f));

        TextView note = tv(getString(R.string.mt_privacy), 13f, getColor(R.color.text_secondary), false);
        col.addView(note, new LinearLayout.LayoutParams(-1, -2));

        healthBox = card();
        col.addView(healthBox);

        checksBox = card();
        col.addView(checksBox);

        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(-1, -2);
        alp.topMargin = dp(12);
        col.addView(actions, alp);
        addAction(actions, getString(R.string.mt_copy), true, v -> copyAll());
        addAction(actions, getString(R.string.mt_share), false, v -> shareAll());

        LinearLayout actions2 = new LinearLayout(this);
        actions2.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams alp2 = new LinearLayout.LayoutParams(-1, -2);
        alp2.topMargin = dp(8);
        col.addView(actions2, alp2);
        addAction(actions2, getString(R.string.mt_clean_cache), false, v -> cleanCache());
        addAction(actions2, getString(R.string.mt_clear), false, v -> confirmClear());

        LinearLayout actions3 = new LinearLayout(this);
        actions3.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams alp3 = new LinearLayout.LayoutParams(-1, -2);
        alp3.topMargin = dp(8);
        col.addView(actions3, alp3);
        animToggle = button(animLabel(), Perf.ON, v -> toggleAnim());
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, -2, 1f);
        tlp.setMarginEnd(dp(6));
        actions3.addView(animToggle, tlp);
        addAction(actions3, getString(R.string.mt_anim_share), false, v -> shareAnim());
        addAction(actions3, getString(R.string.mt_anim_clear), false, v -> clearAnim());

        LinearLayout chipRow = new LinearLayout(this);
        chipRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(-1, -2);
        clp.topMargin = dp(18);
        col.addView(chipRow, clp);
        int[] labels = {R.string.mt_f_all, R.string.mt_f_errors, R.string.mt_f_warn, R.string.mt_f_info};
        for (int i = 0; i < 4; i++) {
            final int idx = i;
            TextView c = tv(getString(labels[i]), 13f, getColor(R.color.text_primary), true);
            c.setGravity(Gravity.CENTER);
            c.setPadding(dp(8), dp(9), dp(8), dp(9));
            c.setClickable(true);
            c.setOnClickListener(v -> {
                filter = idx;
                paintChips();
                renderList();
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1f);
            lp.setMarginEnd(dp(6));
            chipRow.addView(c, lp);
            chips[i] = c;
        }

        listBox = new LinearLayout(this);
        listBox.setOrientation(LinearLayout.VERTICAL);
        col.addView(listBox, new LinearLayout.LayoutParams(-1, -2));

        setContentView(root);
        ViewCompat.setOnApplyWindowInsetsListener(root, (v, insets) -> {
            androidx.core.graphics.Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            col.setPadding(dp(16), dp(4), dp(16), dp(28) + bars.bottom);
            return insets;
        });
        paintChips();
    }

    private void addAction(LinearLayout row, String label, boolean primary, View.OnClickListener l) {
        TextView b = button(label, primary, l);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1f);
        lp.setMarginEnd(dp(6));
        row.addView(b, lp);
    }

    private void paintChips() {
        for (int i = 0; i < 4; i++) {
            boolean on = i == filter;
            chips[i].setBackground(on ? box(Ui.attr(this, R.attr.cmPrimaryContainer), 0, 14)
                    : box(Ui.attr(this, R.attr.cmSurface1), Ui.attr(this, R.attr.cmStrokeSoft), 14));
            chips[i].setTextColor(on ? Ui.attr(this, R.attr.cmOnPrimaryContainer) : getColor(R.color.text_secondary));
        }
    }

    private void refresh() {
        renderHealth();
        runChecks();
        worker.execute(() -> {
            final List<DiagLog.Entry> list = DiagLog.read();
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                entries = list;
                renderList();
            });
        });
    }

    private void line(LinearLayout parent, String label, String value, int valueColor) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(0, dp(3), 0, dp(3));
        TextView l = tv(label, 13f, getColor(R.color.text_secondary), false);
        TextView v = tv(value, 13f, valueColor, true);
        v.setGravity(Gravity.END);
        row.addView(l, new LinearLayout.LayoutParams(0, -2, 1f));
        row.addView(v, new LinearLayout.LayoutParams(0, -2, 1.4f));
        parent.addView(row);
    }

    private void renderHealth() {
        healthBox.removeAllViews();
        healthBox.addView(tv(getString(R.string.mt_health), 16f, getColor(R.color.text_primary), true));
        int tp = getColor(R.color.text_primary);
        line(healthBox, getString(R.string.mt_app), BuildConfig.VERSION_NAME + " (" + BuildConfig.VERSION_CODE + ")", tp);
        line(healthBox, getString(R.string.mt_device), Build.MANUFACTURER + " " + Build.MODEL + " · Android " + Build.VERSION.RELEASE, tp);
        line(healthBox, getString(R.string.mt_memory), DiagLog.memoryLine(), tp);
        long free = DiagLog.freeStorageMb(this);
        line(healthBox, getString(R.string.mt_storage), free < 0 ? "?" : Formatter.formatFileSize(this, free << 20), tp);
        long crash = DiagLog.lastCrashTime(this);
        line(healthBox, getString(R.string.mt_last_crash),
                crash > 0 ? DiagLog.formatTime(crash) : getString(R.string.mt_none), crash > 0 ? getColor(R.color.accent_red) : tp);
    }

    private void check(String label, boolean ok, String detail) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(0, dp(4), 0, dp(4));
        TextView mark = tv(ok ? "✓" : "!", 16f, ok ? getColor(R.color.accent_green) : getColor(R.color.accent_gold), true);
        mark.setGravity(Gravity.CENTER);
        row.addView(mark, new LinearLayout.LayoutParams(dp(26), -2));
        LinearLayout text = new LinearLayout(this);
        text.setOrientation(LinearLayout.VERTICAL);
        text.addView(tv(label, 14f, getColor(R.color.text_primary), false));
        if (detail != null && !detail.isEmpty()) text.addView(tv(detail, 12f, getColor(R.color.text_secondary), false));
        row.addView(text, new LinearLayout.LayoutParams(0, -2, 1f));
        checksBox.addView(row);
    }

    private void runChecks() {
        checksBox.removeAllViews();
        checksBox.addView(tv(getString(R.string.mt_selfcheck), 16f, getColor(R.color.text_primary), true));
        long free = DiagLog.freeStorageMb(this);
        check(getString(R.string.mt_chk_storage), free >= 150, free < 0 ? "" : free + " MB");

        boolean writable;
        try {
            File t = new File(getFilesDir(), ".selfcheck");
            writable = t.createNewFile() || t.exists();
            if (!t.delete()) t.deleteOnExit();
        } catch (Exception e) {
            writable = false;
            DiagLog.w("selfcheck", "data folder not writable", e);
        }
        check(getString(R.string.mt_chk_write), writable, null);

        boolean notif = true;
        if (Build.VERSION.SDK_INT >= 33) {
            notif = checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED;
        }
        notif = notif && androidx.core.app.NotificationManagerCompat.from(this).areNotificationsEnabled();
        check(getString(R.string.mt_chk_notif), notif, notif ? null : getString(R.string.mt_chk_notif_hint));

        boolean alarm = true;
        if (Build.VERSION.SDK_INT >= 31) {
            AlarmManager am = (AlarmManager) getSystemService(Context.ALARM_SERVICE);
            alarm = am != null && am.canScheduleExactAlarms();
        }
        check(getString(R.string.mt_chk_alarm), alarm, alarm ? null : getString(R.string.mt_chk_alarm_hint));

        int errors = DiagLog.count(DiagLog.ERROR);
        check(getString(R.string.mt_chk_errors), errors == 0, errors == 0 ? null : getString(R.string.mt_chk_errors_n, errors));
    }

    private boolean passes(DiagLog.Entry e) {
        switch (filter) {
            case 1:
                return e.level >= DiagLog.ERROR;
            case 2:
                return e.level == DiagLog.WARN;
            case 3:
                return e.level == DiagLog.INFO;
            default:
                return true;
        }
    }

    private void renderList() {
        listBox.removeAllViews();
        if (entries == null) return;
        int shown = 0;
        for (final DiagLog.Entry e : entries) {
            if (!passes(e)) continue;
            if (shown++ >= MAX_SHOWN) break;
            int color = e.level >= DiagLog.ERROR ? getColor(R.color.accent_red)
                    : e.level == DiagLog.WARN ? getColor(R.color.accent_gold) : getColor(R.color.text_secondary);
            LinearLayout c = card();
            c.setPadding(dp(14), dp(10), dp(14), dp(10));
            TextView head = tv(DiagLog.formatTime(e.time) + " · " + DiagLog.levelName(e.level) + " · " + e.tag, 12f, color, true);
            head.setTextDirection(View.TEXT_DIRECTION_LTR);
            c.addView(head);
            final TextView body = tv(e.text, 12f, getColor(R.color.text_primary), false);
            body.setTypeface(Typeface.MONOSPACE);
            body.setTextDirection(View.TEXT_DIRECTION_LTR);
            body.setMaxLines(3);
            body.setEllipsize(android.text.TextUtils.TruncateAt.END);
            c.addView(body);
            c.setClickable(true);
            c.setOnClickListener(v -> {
                boolean open = body.getMaxLines() > 3;
                body.setMaxLines(open ? 3 : 400);
                body.setTextIsSelectable(!open);
            });
            listBox.addView(c);
        }
        if (shown == 0) {
            TextView empty = tv(getString(R.string.mt_empty), 14f, getColor(R.color.text_secondary), false);
            empty.setGravity(Gravity.CENTER);
            empty.setPadding(0, dp(28), 0, dp(12));
            listBox.addView(empty, new LinearLayout.LayoutParams(-1, -2));
        }
    }

    private void copyAll() {
        worker.execute(() -> {
            final String text = DiagLog.exportText(this);
            runOnUiThread(() -> {
                Ui.copySensitive(this, "diag", text);
                Toast.makeText(this, R.string.mt_copied, Toast.LENGTH_SHORT).show();
            });
        });
    }

    private String animLabel() {
        return getString(Perf.ON ? R.string.mt_anim_stop : R.string.mt_anim_start);
    }

    private void toggleAnim() {
        Perf.setEnabled(this, !Perf.ON);
        animToggle.setText(animLabel());
    }

    private void shareAnim() {
        worker.execute(() -> {
            try {
                final File f = Perf.exportFile(this);
                runOnUiThread(() -> {
                    try {
                        Uri uri = FileProvider.getUriForFile(this, getPackageName() + ".fileprovider", f);
                        Intent send = new Intent(Intent.ACTION_SEND)
                                .setType("text/plain")
                                .putExtra(Intent.EXTRA_STREAM, uri)
                                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                        startActivity(Intent.createChooser(send, getString(R.string.mt_anim_share)));
                    } catch (Exception e) {
                        android.widget.Toast.makeText(this, R.string.mt_anim_none, android.widget.Toast.LENGTH_SHORT).show();
                    }
                });
            } catch (Exception e) {
                runOnUiThread(() -> android.widget.Toast.makeText(this, R.string.mt_anim_none, android.widget.Toast.LENGTH_SHORT).show());
            }
        });
    }

    private void clearAnim() {
        Perf.clear(this);
        android.widget.Toast.makeText(this, R.string.mt_anim_cleared, android.widget.Toast.LENGTH_SHORT).show();
    }

    private void shareAll() {
        worker.execute(() -> {
            try {
                final File f = DiagLog.exportFile(this);
                runOnUiThread(() -> {
                    try {
                        Uri uri = FileProvider.getUriForFile(this, getPackageName() + ".fileprovider", f);
                        Intent send = new Intent(Intent.ACTION_SEND)
                                .setType("text/plain")
                                .putExtra(Intent.EXTRA_STREAM, uri)
                                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                        startActivity(Intent.createChooser(send, getString(R.string.mt_share)));
                    } catch (Exception e) {
                        DiagLog.w("maintenance", "share failed", e);
                        Toast.makeText(this, R.string.mt_failed, Toast.LENGTH_SHORT).show();
                    }
                });
            } catch (Exception e) {
                DiagLog.w("maintenance", "export failed", e);
                runOnUiThread(() -> Toast.makeText(this, R.string.mt_failed, Toast.LENGTH_SHORT).show());
            }
        });
    }

    private void confirmClear() {
        new ClaudeDialog(this)
                .setTitle(getString(R.string.mt_clear))
                .setMessage(getString(R.string.mt_clear_confirm))
                .setPositiveButton(getString(R.string.mt_clear), (d, w) -> worker.execute(() -> {
                    DiagLog.clear();
                    runOnUiThread(this::refresh);
                }))
                .setNegativeButton(getString(R.string.ui_language_cancel), null)
                .show();
    }

    private static long deleteTree(File f) {
        long freed = 0;
        File[] kids = f.listFiles();
        if (kids != null) for (File k : kids) freed += deleteTree(k);
        long len = f.isFile() ? f.length() : 0;
        if (f.delete()) freed += len;
        return freed;
    }

    private void cleanCache() {
        worker.execute(() -> {
            long freed = 0;
            for (String name : new String[]{"reports", "pdf_export", "backup_share"}) {
                File d = new File(getCacheDir(), name);
                File[] kids = d.listFiles();
                if (kids != null) for (File k : kids) freed += deleteTree(k);
            }
            final long f = freed;
            DiagLog.i("maintenance", "cache cleaned, freed " + (f >> 10) + "KB");
            runOnUiThread(() -> {
                Toast.makeText(this, getString(R.string.mt_cleaned, Formatter.formatFileSize(this, f)), Toast.LENGTH_SHORT).show();
                renderHealth();
            });
        });
    }
}
