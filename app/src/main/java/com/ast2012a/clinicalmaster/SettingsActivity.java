package com.ast2012a.clinicalmaster;

import android.Manifest;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.materialswitch.MaterialSwitch;

import java.io.IOException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Settings: language, theme, reminders, local backup and restore, local file library, about. */
public class SettingsActivity extends AppCompatActivity {

    private static final String PREFS = "settings_prefs";
    private static final String KEY_NOTIF_ENABLED = "notif_enabled";

    private TextView themeValue;
    private TextView languageValue;
    private TextView notifStatus;
    private MaterialSwitch notifSwitch;
    private ActivityResultLauncher<String> permissionLauncher;
    private ActivityResultLauncher<String> backupLauncher;
    private ActivityResultLauncher<String[]> restoreLauncher;
    private final ExecutorService executor = Executors.newSingleThreadExecutor();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_settings);

        MaterialToolbar toolbar = findViewById(R.id.toolbar);
        toolbar.setNavigationOnClickListener(v -> finish());

        themeValue = findViewById(R.id.theme_value);
        languageValue = findViewById(R.id.language_value);
        notifStatus = findViewById(R.id.notif_status);
        notifSwitch = findViewById(R.id.switch_notif);

        TextView versionLabel = findViewById(R.id.settings_version_label);
        versionLabel.setText(getString(R.string.about_version, getVersionLabel()));

        permissionLauncher = registerForActivityResult(
                new ActivityResultContracts.RequestPermission(),
                granted -> {
                    if (granted) {
                        setNotifEnabled(true);
                        Toast.makeText(this, "تم تفعيل تذكير جلسات اليوم - إشعار حقيقي كل صباح الساعة 8:00.", Toast.LENGTH_SHORT).show();
                    } else {
                        Toast.makeText(this, "لم يتم منح إذن الإشعارات.", Toast.LENGTH_SHORT).show();
                    }
                    refreshNotifRow();
                });

        // عام
        findViewById(R.id.btn_language).setOnClickListener(v -> showLanguageDialog());
        findViewById(R.id.btn_theme_mode).setOnClickListener(v -> showThemeDialog());
        findViewById(R.id.btn_notif).setOnClickListener(v -> toggleNotifications());

        // البيانات
        backupLauncher = registerForActivityResult(new ActivityResultContracts.CreateDocument("application/zip"), uri -> {
            if (uri != null) runBackup(uri);
        });
        restoreLauncher = registerForActivityResult(new ActivityResultContracts.OpenDocument(), uri -> {
            if (uri != null) confirmRestore(uri);
        });
        findViewById(R.id.btn_export).setOnClickListener(v -> backupLauncher.launch(
                "my_phizyo_backup_" + new java.text.SimpleDateFormat("yyyyMMdd_HHmm", java.util.Locale.US).format(new java.util.Date()) + ".zip"));
        findViewById(R.id.btn_restore).setOnClickListener(v -> restoreLauncher.launch(new String[]{"application/zip", "application/octet-stream"}));
        findViewById(R.id.btn_clear_all).setOnClickListener(v -> confirmClearAll());

        findViewById(R.id.btn_cloud_files).setOnClickListener(v -> {
            startActivity(new Intent(this, LocalFilesActivity.class));
            Motion.forward(this);
        });

        // عن التطبيق
        findViewById(R.id.btn_about).setOnClickListener(v -> showAboutDialog());
        findViewById(R.id.btn_privacy_policy).setOnClickListener(v -> {
            startActivity(new Intent(this, PrivacyPolicyActivity.class));
            Motion.forward(this);
        });

        final com.google.android.material.materialswitch.MaterialSwitch reduceSwitch = findViewById(R.id.switch_reduce_motion);
        reduceSwitch.setChecked(Motion.isReduceMotion(this));
        findViewById(R.id.btn_reduce_motion).setOnClickListener(v -> {
            boolean on = !Motion.isReduceMotion(this);
            prefs().edit().putBoolean(Motion.KEY_REDUCE_MOTION, on).apply();
            reduceSwitch.setChecked(on);
        });

        final com.google.android.material.materialswitch.MaterialSwitch lockSwitch = findViewById(R.id.switch_app_lock);
        lockSwitch.setChecked(AppLock.isLockEnabled(this) && AppLock.isDeviceSecure(this));
        findViewById(R.id.btn_app_lock).setOnClickListener(v -> {
            boolean on = !lockSwitch.isChecked();
            if (on && !AppLock.isDeviceSecure(this)) {
                Toast.makeText(this, R.string.lock_need_screen_lock, Toast.LENGTH_LONG).show();
                return;
            }
            AppLock.setLockEnabled(this, on);
            lockSwitch.setChecked(on);
        });
        final com.google.android.material.materialswitch.MaterialSwitch shotSwitch = findViewById(R.id.switch_block_shots);
        shotSwitch.setChecked(AppLock.isSecureEnabled(this));
        findViewById(R.id.btn_block_shots).setOnClickListener(v -> {
            boolean on = !shotSwitch.isChecked();
            AppLock.setSecureEnabled(this, on);
            shotSwitch.setChecked(on);
        });

        refreshLanguageRow();
        refreshThemeRow();
        refreshNotifRow();
    }

    // -----------------------------------------------------------------
    // المظهر
    // -----------------------------------------------------------------

    private void refreshLanguageRow() {
        languageValue.setText(LocaleManager.labelRes(LocaleManager.get(this)));
    }

    private void showLanguageDialog() {
        final String current = LocaleManager.get(this);
        final String[] codes = {LocaleManager.LANG_AR, LocaleManager.LANG_EN, LocaleManager.LANG_SYSTEM};
        final int[] titles = {R.string.ui_language_arabic, R.string.ui_language_english, R.string.ui_language_system};
        final int[] descs = {R.string.ui_language_arabic_desc, R.string.ui_language_english_desc, R.string.ui_language_system_desc};
        final android.app.Dialog[] holder = new android.app.Dialog[1];

        android.widget.LinearLayout list = new android.widget.LinearLayout(this);
        list.setOrientation(android.widget.LinearLayout.VERTICAL);
        list.setPadding(Ui.dp(this, 4), Ui.dp(this, 6), Ui.dp(this, 4), Ui.dp(this, 2));

        for (int i = 0; i < codes.length; i++) {
            final String code = codes[i];
            final boolean selected = code.equals(current);

            android.widget.LinearLayout card = new android.widget.LinearLayout(this);
            card.setOrientation(android.widget.LinearLayout.HORIZONTAL);
            card.setGravity(Gravity.CENTER_VERTICAL);
            card.setBackgroundResource(selected ? R.drawable.bg_glass_chip_selected : R.drawable.bg_glass_chip);
            card.setClickable(true);
            card.setFocusable(true);
            card.setMinimumHeight(Ui.dp(this, 64));
            card.setPadding(Ui.dp(this, 18), Ui.dp(this, 12), Ui.dp(this, 18), Ui.dp(this, 12));
            android.widget.LinearLayout.LayoutParams cardLp = new android.widget.LinearLayout.LayoutParams(
                    android.view.ViewGroup.LayoutParams.MATCH_PARENT, android.view.ViewGroup.LayoutParams.WRAP_CONTENT);
            cardLp.bottomMargin = Ui.dp(this, 10);
            card.setLayoutParams(cardLp);

            android.widget.LinearLayout texts = new android.widget.LinearLayout(this);
            texts.setOrientation(android.widget.LinearLayout.VERTICAL);
            texts.setLayoutParams(new android.widget.LinearLayout.LayoutParams(0,
                    android.view.ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            TextView title = new TextView(this);
            title.setText(titles[i]);
            title.setTextSize(16.5f);
            title.setTypeface(title.getTypeface(), android.graphics.Typeface.BOLD);
            title.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START);
            title.setTextColor(selected ? getColor(R.color.white) : getColor(R.color.text_primary));

            TextView desc = new TextView(this);
            desc.setText(descs[i]);
            desc.setTextSize(12.5f);
            desc.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START);
            desc.setTextColor(selected ? getColor(R.color.white) : getColor(R.color.text_secondary));
            desc.setAlpha(selected ? 0.85f : 1f);

            texts.addView(title);
            texts.addView(desc);
            card.addView(texts);

            if (selected) {
                android.widget.ImageView check = new android.widget.ImageView(this);
                check.setImageResource(R.drawable.ic_check);
                check.setColorFilter(getColor(R.color.white));
                android.widget.LinearLayout.LayoutParams checkLp = new android.widget.LinearLayout.LayoutParams(
                        Ui.dp(this, 22), Ui.dp(this, 22));
                checkLp.setMarginStart(Ui.dp(this, 12));
                check.setLayoutParams(checkLp);
                card.addView(check);
            }

            card.setOnClickListener(v -> {
                if (holder[0] != null) holder[0].dismiss();
                if (!code.equals(current)) {
                    LocaleManager.set(this, code);
                }
            });
            list.addView(card);
        }

        holder[0] = new ClaudeDialog(this)
                .setTitle(getString(R.string.ui_language_dialog_title))
                .setMessage(getString(R.string.ui_language_dialog_desc))
                .setView(list)
                .setNegativeButton(getString(R.string.ui_language_cancel), null)
                .show();
    }

    private void refreshThemeRow() {
        themeValue.setText(ThemeManager.labelFor(ThemeManager.getCurrentMode(this)));
    }

    private void showThemeDialog() {
        final String[] modes = {ThemeManager.MODE_SYSTEM, ThemeManager.MODE_LIGHT, ThemeManager.MODE_DARK};
        String[] labels = new String[modes.length];
        int checked = 0;
        String current = ThemeManager.getCurrentMode(this);
        for (int i = 0; i < modes.length; i++) {
            labels[i] = ThemeManager.labelFor(modes[i]);
            if (modes[i].equals(current)) checked = i;
        }
        new ClaudeDialog(this)
                .setTitle("المظهر")
                .setSingleChoiceItems(labels, checked, (dialog, which) -> {
                    dialog.dismiss();
                    if (!modes[which].equals(current)) {
                        ThemeManager.setMode(this, modes[which]);
                        recreate();
                    }
                })
                .setNegativeButton("إلغاء", null)
                .show();
    }

    // -----------------------------------------------------------------
    // Semo AI
    // -----------------------------------------------------------------

    // -----------------------------------------------------------------
    // الإشعارات
    // -----------------------------------------------------------------

    private SharedPreferences prefs() {
        return getSharedPreferences(PREFS, MODE_PRIVATE);
    }

    private boolean isNotifEnabled() {
        return prefs().getBoolean(KEY_NOTIF_ENABLED, false) && hasNotificationPermission();
    }

    private void setNotifEnabled(boolean value) {
        prefs().edit().putBoolean(KEY_NOTIF_ENABLED, value).apply();
        // تنبيه الصباح بجلسات اليوم: يُجدوَل عند التفعيل ويُلغى عند الإيقاف
        if (value) SessionReminder.schedule(this);
        else SessionReminder.cancel(this);
    }

    private boolean hasNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            return ActivityCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                    == PackageManager.PERMISSION_GRANTED;
        }
        return true;
    }

    private void refreshNotifRow() {
        boolean enabled = isNotifEnabled();
        notifSwitch.setChecked(enabled);
        notifStatus.setText(enabled ? "مفعّلة · تنبيه كل صباح 8:00 بمرضى جلسات اليوم" : "غير مفعّلة");
    }

    /** الصف كله يعمل كمفتاح: تشغيل (مع طلب الإذن لو لزم) أو إيقاف. */
    private void toggleNotifications() {
        if (isNotifEnabled()) {
            setNotifEnabled(false);
            refreshNotifRow();
            return;
        }
        if (!hasNotificationPermission()) {
            permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS);
            return;
        }
        setNotifEnabled(true);
        Toast.makeText(this, "تم تفعيل تذكير جلسات اليوم - إشعار حقيقي كل صباح الساعة 8:00.", Toast.LENGTH_SHORT).show();
        refreshNotifRow();
    }

    // -----------------------------------------------------------------
    // البيانات
    // -----------------------------------------------------------------

    private void confirmClearAll() {
        new ClaudeDialog(this)
                .setTitle("مسح كل الحالات المخصصة")
                .setMessage("سيتم حذف كل الحالات المخصصة نهائيًا. متأكد؟")
                .setPositiveButton("مسح الكل", (dialog, which) -> {
                    DataManager.clearAllCustomCases(this);
                    Toast.makeText(this, "تم مسح كل الحالات المخصصة.", Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton("إلغاء", null)
                .show();
    }

    // -----------------------------------------------------------------
    // Local backup
    // -----------------------------------------------------------------

    // -----------------------------------------------------------------
    // حساب النسخ السحابي (بريد + كلمة مرور)
    // -----------------------------------------------------------------

    // -----------------------------------------------------------------
    // عن التطبيق
    // -----------------------------------------------------------------

    private void runBackup(android.net.Uri uri) {
        executor.execute(() -> {
            boolean ok;
            try (java.io.OutputStream out = getContentResolver().openOutputStream(uri)) {
                if (out == null) throw new IOException("no stream");
                BackupManager.export(this, out);
                ok = true;
            } catch (Exception e) {
                ok = false;
            }
            final boolean res = ok;
            runOnUiThread(() -> Toast.makeText(this, res ? R.string.bk_backup_done : R.string.bk_backup_failed, Toast.LENGTH_LONG).show());
        });
    }

    private void confirmRestore(android.net.Uri uri) {
        new ClaudeDialog(this)
                .setTitle(getString(R.string.bk_restore_confirm_title))
                .setMessage(getString(R.string.bk_restore_confirm_msg))
                .setDestructive(true)
                .setPositiveButton(getString(R.string.bk_restore_title), (d, w) -> runRestore(uri))
                .setNegativeButton(getString(R.string.ui_cancel), null)
                .show();
    }

    private void runRestore(android.net.Uri uri) {
        executor.execute(() -> {
            int code;
            try (java.io.InputStream in = getContentResolver().openInputStream(uri)) {
                if (in == null) throw new IOException("no stream");
                BackupManager.restore(this, in);
                code = 0;
            } catch (IOException e) {
                code = "invalid".equals(e.getMessage()) ? 1 : 2;
            } catch (Exception e) {
                code = 2;
            }
            final int res = code;
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                if (res == 0) {
                    new ClaudeDialog(this)
                            .setTitle(getString(R.string.bk_restore_title))
                            .setMessage(getString(R.string.bk_restore_done))
                            .setPositiveButton(getString(R.string.bk_close_app), (d, w) -> {
                                finishAffinity();
                                Runtime.getRuntime().exit(0);
                            })
                            .show();
                } else {
                    Toast.makeText(this, res == 1 ? R.string.bk_restore_invalid : R.string.bk_restore_failed, Toast.LENGTH_LONG).show();
                }
            });
        });
    }

    private void showAboutDialog() {
        new ClaudeDialog(this)
                .setTitle(getString(R.string.about_title))
                .setMessage(getString(R.string.about_message, getVersionLabel()))
                .setPositiveButton(getString(R.string.ui_ok), null)
                .show();
    }

    /** اسم الإصدار الفعلي من معلومات الحزمة بدل رقم ثابت مكتوب باليد، حتى
     *  يفضل دقيقًا تلقائيًا مع كل رفعة جديدة بدون تعديل يدوي في الكود. */
    private String getVersionLabel() {
        try {
            PackageInfo info = getPackageManager().getPackageInfo(getPackageName(), 0);
            return info.versionName != null ? info.versionName : "1.0";
        } catch (PackageManager.NameNotFoundException e) {
            return "1.0";
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        executor.shutdownNow();
    }

    @Override
    public void finish() {
        super.finish();
        Motion.back(this);
    }
}
