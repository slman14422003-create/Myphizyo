package com.ast2012a.clinicalmaster;

import android.app.KeyguardManager;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.materialswitch.MaterialSwitch;

import java.io.IOException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class SettingsActivity extends AppCompatActivity {
    private static final String PREFS = "settings_prefs";

    private TextView themeValue;
    private TextView paletteValue;
    private TextView languageValue;
    private TextView notifStatus;
    private MaterialSwitch notifSwitch;
    private ActivityResultLauncher<String> backupLauncher;
    private ActivityResultLauncher<String[]> restoreLauncher;
    private ActivityResultLauncher<android.net.Uri> folderLauncher;
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private OcrSettingsRow ocrRow;
    private ActivityResultLauncher<Intent> disableLockLauncher;
    private MaterialSwitch lockSwitchRef;
    private char[] pendingBackupPw;

    private interface PasswordCallback {
        void onPassword(char[] password);
    }

    private void promptPassword(int titleRes, int msgRes, boolean allowSkip, PasswordCallback cb) {
        final android.widget.EditText input = new android.widget.EditText(this);
        input.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);
        input.setHint(R.string.bk_pw_hint);
        input.setSingleLine(true);
        input.setImeOptions(android.view.inputmethod.EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING);
        android.widget.FrameLayout box = new android.widget.FrameLayout(this);
        box.setPadding(Ui.dp(this, 20), Ui.dp(this, 6), Ui.dp(this, 20), 0);
        box.addView(input);
        ClaudeDialog d = new ClaudeDialog(this)
                .setTitle(getString(titleRes))
                .setMessage(getString(msgRes))
                .setView(box)
                .setPositiveButton(getString(allowSkip ? R.string.bk_pw_protect : R.string.bk_pw_continue), (dlg, w) -> {
                    int len = input.length();
                    char[] pw = new char[len];
                    input.getText().getChars(0, len, pw, 0);
                    if (allowSkip && len < 6) {
                        Toast.makeText(this, R.string.bk_pw_short, Toast.LENGTH_LONG).show();
                        promptPassword(titleRes, msgRes, true, cb);
                        return;
                    }
                    if (len == 0) return;
                    cb.onPassword(pw);
                })
                .setNegativeButton(getString(R.string.ui_cancel), null);
        if (allowSkip) {
            d.setNeutralButton(getString(R.string.bk_pw_skip), (dlg, w) -> cb.onPassword(null));
        }
        d.show();
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (ocrRow != null) ocrRow.detach();
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_settings);

        MaterialToolbar toolbar = findViewById(R.id.toolbar);
        toolbar.setNavigationOnClickListener(v -> finish());

        themeValue = findViewById(R.id.theme_value);
        paletteValue = findViewById(R.id.palette_value);
        findViewById(R.id.btn_palette).setOnClickListener(v -> showPaletteDialog());
        languageValue = findViewById(R.id.language_value);
        notifStatus = findViewById(R.id.notif_status);
        notifSwitch = findViewById(R.id.switch_notif);

        TextView versionLabel = findViewById(R.id.settings_version_label);
        versionLabel.setText(getString(R.string.about_version, getVersionLabel()));

        findViewById(R.id.btn_language).setOnClickListener(v -> showLanguageDialog());
        findViewById(R.id.btn_theme_mode).setOnClickListener(v -> showThemeDialog());
        findViewById(R.id.btn_notif).setOnClickListener(v -> {
            startActivity(new Intent(this, NotificationSettingsActivity.class));
            Motion.forward(this);
        });

        backupLauncher = registerForActivityResult(new ActivityResultContracts.CreateDocument("application/zip"), uri -> {
            if (uri != null) runBackup(uri);
        });
        restoreLauncher = registerForActivityResult(new ActivityResultContracts.OpenDocument(), uri -> {
            if (uri != null) confirmRestore(uri);
        });
        findViewById(R.id.btn_export).setOnClickListener(v -> promptPassword(
                R.string.bk_pw_title, R.string.bk_pw_export_msg, true, pw -> {
                    pendingBackupPw = pw;
                    backupLauncher.launch("my_phizyo_backup_"
                            + new java.text.SimpleDateFormat("yyyyMMdd_HHmm", java.util.Locale.US).format(new java.util.Date())
                            + (pw == null ? ".zip" : ".mpze"));
                }));
        findViewById(R.id.btn_restore).setOnClickListener(v -> restoreLauncher.launch(new String[]{"application/zip", "application/octet-stream", "*/*"}));
        final com.google.android.material.materialswitch.MaterialSwitch autoBackupSwitch = findViewById(R.id.switch_auto_backup);
        autoBackupSwitch.setChecked(AutoBackup.isEnabled(this));
        bindToggle(findViewById(R.id.btn_auto_backup), autoBackupSwitch);
        findViewById(R.id.btn_auto_backup).setOnClickListener(v -> {
            boolean on = !autoBackupSwitch.isChecked();
            AutoBackup.setEnabled(this, on);
            autoBackupSwitch.setChecked(on);
        });
        folderLauncher = registerForActivityResult(new ActivityResultContracts.OpenDocumentTree(), uri -> {
            if (uri == null) return;
            try {
                getContentResolver().takePersistableUriPermission(uri,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
            } catch (Exception e) {
                Toast.makeText(this, R.string.bk_backup_failed, Toast.LENGTH_LONG).show();
                return;
            }
            android.net.Uri old = AutoBackup.treeUri(this);
            if (old != null && !old.equals(uri)) releaseTree(old);
            AutoBackup.setTree(this, uri);
            refreshBackupFolderRow();
            Toast.makeText(this, R.string.bk_folder_set, Toast.LENGTH_LONG).show();
            AutoBackup.runDaily(this);
        });
        findViewById(R.id.btn_backup_folder).setOnClickListener(v -> {
            if (AutoBackup.treeUri(this) == null) {
                folderLauncher.launch(null);
                return;
            }
            new androidx.appcompat.app.AlertDialog.Builder(this)
                    .setTitle(R.string.bk_folder_title)
                    .setItems(new CharSequence[]{getString(R.string.bk_folder_pick), getString(R.string.bk_folder_reset)}, (d, which) -> {
                        if (which == 0) {
                            folderLauncher.launch(null);
                        } else {
                            android.net.Uri old = AutoBackup.treeUri(this);
                            if (old != null) releaseTree(old);
                            AutoBackup.setTree(this, null);
                            refreshBackupFolderRow();
                        }
                    })
                    .show();
        });
        refreshBackupFolderRow();
        ocrRow = new OcrSettingsRow(this);
        findViewById(R.id.btn_share_backup).setOnClickListener(v -> promptPassword(
                R.string.bk_pw_title, R.string.bk_pw_export_msg, true, this::shareBackup));
        findViewById(R.id.btn_clear_all).setOnClickListener(v -> confirmClearAll());

        findViewById(R.id.btn_cloud_files).setOnClickListener(v -> {
            startActivity(new Intent(this, LocalFilesActivity.class));
            Motion.forward(this);
        });

        findViewById(R.id.btn_about).setOnClickListener(v -> showAboutDialog());
        findViewById(R.id.btn_user_guide).setOnClickListener(v -> {
            startActivity(new Intent(this, UserGuideActivity.class));
            Motion.forward(this);
        });
        findViewById(R.id.btn_privacy_policy).setOnClickListener(v -> {
            startActivity(new Intent(this, PrivacyPolicyActivity.class));
            Motion.forward(this);
        });
        findViewById(R.id.btn_terms).setOnClickListener(v -> {
            startActivity(new Intent(this, TermsActivity.class));
            Motion.forward(this);
        });

        final com.google.android.material.materialswitch.MaterialSwitch reduceSwitch = findViewById(R.id.switch_reduce_motion);
        reduceSwitch.setChecked(Motion.isReduceMotion(this));
        bindToggle(findViewById(R.id.btn_reduce_motion), reduceSwitch);
        findViewById(R.id.btn_reduce_motion).setOnClickListener(v -> {
            boolean on = !Motion.isReduceMotion(this);
            prefs().edit().putBoolean(Motion.KEY_REDUCE_MOTION, on).apply();
            reduceSwitch.setChecked(on);
        });

        final com.google.android.material.materialswitch.MaterialSwitch lockSwitch = findViewById(R.id.switch_app_lock);
        lockSwitchRef = lockSwitch;
        lockSwitch.setChecked(AppLock.isLockEnabled(this) && AppLock.isDeviceSecure(this));
        bindToggle(findViewById(R.id.btn_app_lock), lockSwitch);
        disableLockLauncher = registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), r -> {
            if (r.getResultCode() == RESULT_OK) {
                AppLock.setLockEnabled(this, false);
                lockSwitchRef.setChecked(false);
            }
        });
        findViewById(R.id.btn_app_lock).setOnClickListener(v -> {
            boolean on = !lockSwitch.isChecked();
            if (on && !AppLock.isDeviceSecure(this)) {
                Toast.makeText(this, R.string.lock_need_screen_lock, Toast.LENGTH_LONG).show();
                return;
            }
            if (!on) {
                KeyguardManager km = (KeyguardManager) getSystemService(KEYGUARD_SERVICE);
                Intent auth = km == null ? null
                        : km.createConfirmDeviceCredentialIntent(getString(R.string.lock_title), null);
                if (auth != null && km.isDeviceSecure()) {
                    disableLockLauncher.launch(auth);
                    return;
                }
            }
            AppLock.setLockEnabled(this, on);
            lockSwitch.setChecked(on);
            if (on) AppLock.applySecure(this);
        });
        final com.google.android.material.materialswitch.MaterialSwitch shotSwitch = findViewById(R.id.switch_block_shots);
        shotSwitch.setChecked(AppLock.isSecureEnabled(this));
        bindToggle(findViewById(R.id.btn_block_shots), shotSwitch);
        findViewById(R.id.btn_block_shots).setOnClickListener(v -> {
            boolean on = !shotSwitch.isChecked();
            AppLock.setSecureEnabled(this, on);
            shotSwitch.setChecked(on);
        });

        refreshLanguageRow();
        refreshThemeRow();
        refreshNotifRow();

        final View content = findViewById(R.id.settings_content);
        if (content instanceof ViewGroup && savedInstanceState == null) {
            content.post(() -> Motion.staggerIn((ViewGroup) content));
        }
    }

    private void bindToggle(final View row, final MaterialSwitch sw) {
        androidx.core.view.ViewCompat.setStateDescription(row,
                getString(sw.isChecked() ? R.string.settings_state_on : R.string.settings_state_off));
        sw.setOnCheckedChangeListener((b, checked) -> {
            androidx.core.view.ViewCompat.setStateDescription(row,
                    getString(checked ? R.string.settings_state_on : R.string.settings_state_off));
            Ui.tick(row);
        });
    }

    private void refreshLanguageRow() {
        languageValue.setText(LocaleManager.labelRes(LocaleManager.get(this)));
    }

    private void showLanguageDialog() {
        final String current = LocaleManager.get(this);
        final String[] codes = {LocaleManager.LANG_AR, LocaleManager.LANG_EN, LocaleManager.LANG_FA, LocaleManager.LANG_TR};
        final int[] titles = {R.string.ui_language_arabic, R.string.ui_language_english, R.string.ui_language_persian, R.string.ui_language_turkish};
        final int[] descs = {R.string.ui_language_arabic_desc, R.string.ui_language_english_desc, R.string.ui_language_persian, R.string.ui_language_turkish};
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
        paletteValue.setText(ThemePalette.nameRes(ThemePalette.index(this)));
    }

    private void showPaletteDialog() {
        final int cur = ThemePalette.index(this);
        final android.widget.LinearLayout grid = new android.widget.LinearLayout(this);
        grid.setOrientation(android.widget.LinearLayout.VERTICAL);
        int pad = Ui.dp(this, 16);
        grid.setPadding(pad, Ui.dp(this, 4), pad, Ui.dp(this, 8));
        final android.app.Dialog[] holder = new android.app.Dialog[1];
        for (int i = 0; i < ThemePalette.IDS.length; i++) {
            if (!ThemePalette.available(i)) continue;
            final int idx = i;
            android.widget.LinearLayout row = new android.widget.LinearLayout(this);
            row.setOrientation(android.widget.LinearLayout.HORIZONTAL);
            row.setGravity(android.view.Gravity.CENTER_VERTICAL);
            row.setPadding(0, Ui.dp(this, 10), 0, Ui.dp(this, 10));
            android.view.View dot = new android.view.View(this);
            android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable();
            g.setShape(android.graphics.drawable.GradientDrawable.OVAL);
            g.setColor(ThemePalette.previewColor(this, i));
            dot.setBackground(g);
            row.addView(dot, new android.widget.LinearLayout.LayoutParams(Ui.dp(this, 28), Ui.dp(this, 28)));
            TextView name = new TextView(this);
            name.setText(ThemePalette.nameRes(i));
            name.setTextSize(16);
            name.setTextColor(getColor(R.color.text_primary));
            android.widget.LinearLayout.LayoutParams lp = new android.widget.LinearLayout.LayoutParams(0,
                    android.view.ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            lp.setMarginStart(Ui.dp(this, 14));
            row.addView(name, lp);
            if (i == cur) {
                android.widget.ImageView ck = new android.widget.ImageView(this);
                ck.setImageResource(R.drawable.ic_check);
                ck.setImageTintList(android.content.res.ColorStateList.valueOf(Ui.attr(this, R.attr.cmPrimary)));
                row.addView(ck, new android.widget.LinearLayout.LayoutParams(Ui.dp(this, 22), Ui.dp(this, 22)));
            }
            row.setOnClickListener(v -> {
                if (holder[0] != null) holder[0].dismiss();
                if (idx != cur) {
                    ThemePalette.set(this, idx);
                    recreate();
                }
            });
            grid.addView(row);
        }
        holder[0] = new ClaudeDialog(this)
                .setTitle(getString(R.string.ui_color_theme_pick))
                .setView(grid)
                .setNegativeButton(getString(android.R.string.cancel), null)
                .show();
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
                .setTitle(Tr.s("المظهر"))
                .setSingleChoiceItems(labels, checked, (dialog, which) -> {
                    dialog.dismiss();
                    if (!modes[which].equals(current)) {
                        ThemeManager.setMode(this, modes[which]);
                    }
                })
                .setNegativeButton(Tr.s("إلغاء"), null)
                .show();
    }

    private SharedPreferences prefs() {
        return getSharedPreferences(PREFS, MODE_PRIVATE);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (ocrRow != null) ocrRow.attach();
        refreshNotifRow();
    }

    private void refreshNotifRow() {
        notifSwitch.setChecked(SessionReminder.isEnabled(this));
        notifStatus.setText(ReminderConfig.summary(this));
    }

    private void confirmClearAll() {
        new ClaudeDialog(this)
                .setTitle(Tr.s("مسح كل الحالات المخصصة"))
                .setMessage(Tr.s("سيتم حذف كل الحالات المخصصة نهائيًا. متأكد؟"))
                .setPositiveButton(Tr.s("مسح الكل"), (dialog, which) -> {
                    DataManager.clearAllCustomCases(this);
                    Toast.makeText(this, Tr.s("تم مسح كل الحالات المخصصة."), Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton(Tr.s("إلغاء"), null)
                .show();
    }

    private void releaseTree(android.net.Uri uri) {
        try {
            getContentResolver().releasePersistableUriPermission(uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
        } catch (Exception ignored) {
        }
    }

    private void refreshBackupFolderRow() {
        String label = AutoBackup.treeLabel(this);
        ((android.widget.TextView) findViewById(R.id.backup_folder_sub)).setText(label == null ? getString(R.string.bk_folder_default) : label);
    }

    private void shareBackup(final char[] password) {
        executor.execute(() -> {
            try {
                java.io.File f = AutoBackup.createShareFile(this, password);
                android.net.Uri uri = androidx.core.content.FileProvider.getUriForFile(this, getPackageName() + ".fileprovider", f);
                runOnUiThread(() -> {
                    Intent send = new Intent(Intent.ACTION_SEND);
                    send.setType(password == null ? "application/zip" : "application/octet-stream");
                    send.putExtra(Intent.EXTRA_STREAM, uri);
                    send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    startActivity(Intent.createChooser(send, getString(R.string.bk_share_title)));
                });
            } catch (Exception e) {
                runOnUiThread(() -> Toast.makeText(this, R.string.bk_backup_failed, Toast.LENGTH_LONG).show());
            }
        });
    }

    private void runBackup(android.net.Uri uri) {
        final char[] pw = pendingBackupPw;
        pendingBackupPw = null;
        executor.execute(() -> {
            boolean ok;
            try (java.io.OutputStream out = getContentResolver().openOutputStream(uri)) {
                if (out == null) throw new IOException("no stream");
                BackupManager.exportEncrypted(this, out, pw);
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
                .setPositiveButton(getString(R.string.bk_restore_title), (d, w) -> runRestore(uri, null))
                .setNegativeButton(getString(R.string.ui_cancel), null)
                .show();
    }

    private void runRestore(android.net.Uri uri, char[] password) {
        executor.execute(() -> {
            int code;
            try (java.io.InputStream in = getContentResolver().openInputStream(uri)) {
                if (in == null) throw new IOException("no stream");
                BackupManager.restore(this, in, password);
                code = 0;
            } catch (IOException e) {
                String m = e.getMessage();
                code = "invalid".equals(m) ? 1 : "encrypted".equals(m) ? 3 : "badpass".equals(m) ? 4 : 2;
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
                } else if (res == 3 || res == 4) {
                    if (res == 4) Toast.makeText(this, R.string.bk_pw_wrong, Toast.LENGTH_LONG).show();
                    promptPassword(R.string.bk_pw_restore_title, R.string.bk_pw_restore_msg, false,
                            pw -> runRestore(uri, pw));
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
