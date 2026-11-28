package com.ast2012a.clinicalmaster;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.net.Uri;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;

import java.io.File;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

final class RestoreKit {
    private static final String PREFS = "restore_prefs";
    private static final String KEY_RESTORED = "restored";
    private static final int MAX_BACKUPS = 5;
    static final String[] MIME_TYPES = {"application/zip", "application/octet-stream"};

    private RestoreKit() {
    }

    static boolean needed(Context c) {
        if (c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_RESTORED, false)) return false;
        boolean crashed = c.getSharedPreferences(CrashHandler.PREFS, Context.MODE_PRIVATE)
                .getString(CrashHandler.KEY_TRACE, null) != null;
        return crashed || !AutoBackup.list(c).isEmpty();
    }

    static List<View> rows(final Activity a, final ActivityResultLauncher<String[]> picker) {
        List<View> out = new ArrayList<>();
        if (!StorageAccess.granted(a)) {
            out.add(row(a, R.drawable.ic_key, a.getString(R.string.rs_allow), a.getString(R.string.rs_allow_sub),
                    () -> StorageAccess.request(a)));
        }
        List<File> files = AutoBackup.list(a);
        for (int i = 0; i < files.size() && i < MAX_BACKUPS; i++) {
            final File f = files.get(i);
            String when = Fmt.date(f.lastModified()) + " · " + Fmt.time(f.lastModified());
            out.add(row(a, R.drawable.ic_history, f.getName(), when, () -> confirm(a, Uri.fromFile(f))));
        }
        out.add(row(a, R.drawable.ic_folder, a.getString(R.string.rs_pick), a.getString(R.string.rs_pick_sub),
                () -> picker.launch(MIME_TYPES)));
        return out;
    }

    static View row(Activity a, int iconRes, CharSequence title, CharSequence sub, final Runnable action) {
        LinearLayout row = new LinearLayout(a);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setBackgroundResource(R.drawable.bg_glass_card_pressed);
        row.setPadding(Ui.dp(a, 14), Ui.dp(a, 12), Ui.dp(a, 14), Ui.dp(a, 12));
        row.setClickable(true);
        row.setFocusable(true);

        FrameLayout badge = new FrameLayout(a);
        badge.setBackgroundResource(R.drawable.bg_icon_tint_soft);
        ImageView icon = new ImageView(a);
        icon.setImageResource(iconRes);
        icon.setImageTintList(ColorStateList.valueOf(Ui.attr(a, R.attr.cmPrimaryDark)));
        int pad = Ui.dp(a, 10);
        icon.setPadding(pad, pad, pad, pad);
        badge.addView(icon, new FrameLayout.LayoutParams(Ui.dp(a, 40), Ui.dp(a, 40)));
        row.addView(badge, new LinearLayout.LayoutParams(Ui.dp(a, 40), Ui.dp(a, 40)));

        LinearLayout texts = new LinearLayout(a);
        texts.setOrientation(LinearLayout.VERTICAL);
        TextView t = new TextView(a);
        t.setText(title);
        t.setTextSize(15.5f);
        t.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        t.setTextColor(a.getColor(R.color.text_primary));
        t.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START);
        t.setMaxLines(1);
        t.setEllipsize(android.text.TextUtils.TruncateAt.END);
        texts.addView(t);
        if (sub != null && sub.length() > 0) {
            TextView s = new TextView(a);
            s.setText(sub);
            s.setTextSize(12.5f);
            s.setTextColor(a.getColor(R.color.text_secondary));
            s.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START);
            texts.addView(s);
        }
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tlp.setMarginStart(Ui.dp(a, 12));
        tlp.setMarginEnd(Ui.dp(a, 8));
        row.addView(texts, tlp);

        ImageView chevron = new ImageView(a);
        chevron.setImageResource(R.drawable.ic_chevron_end);
        chevron.setImageTintList(ColorStateList.valueOf(a.getColor(R.color.text_tertiary)));
        row.addView(chevron, new LinearLayout.LayoutParams(Ui.dp(a, 16), Ui.dp(a, 16)));

        Ui.applyPressFeedback(row);
        row.setOnClickListener(v -> {
            if (Ui.isDoubleClick()) return;
            action.run();
        });
        return row;
    }

    static void confirm(final Activity a, final Uri uri) {
        new ClaudeDialog(a)
                .setTitle(a.getString(R.string.rs_title))
                .setMessage(a.getString(R.string.rs_confirm))
                .setPositiveButton(a.getString(R.string.rs_restore), (d, w) -> restore(a, uri))
                .setNegativeButton(a.getString(android.R.string.cancel), null)
                .show();
    }

    static void restore(Activity a, Uri uri) {
        restore(a, uri, null);
    }

    static void restore(final Activity a, final Uri uri, final char[] password) {
        new Thread(() -> {
            String err = null;
            try (InputStream in = a.getContentResolver().openInputStream(uri)) {
                if (in == null) throw new java.io.IOException("no stream");
                BackupManager.restore(a, in, password);
            } catch (Exception e) {
                err = e.getMessage() == null ? "" : e.getMessage();
            }
            final String error = err;
            a.runOnUiThread(() -> {
                if (a.isFinishing() || a.isDestroyed()) return;
                if (error == null) {
                    finishRestore(a);
                } else if ("encrypted".equals(error) || "badpass".equals(error)) {
                    if ("badpass".equals(error)) Toast.makeText(a, R.string.bk_pw_wrong, Toast.LENGTH_LONG).show();
                    askPassword(a, uri);
                } else {
                    Toast.makeText(a, R.string.bk_backup_failed, Toast.LENGTH_LONG).show();
                }
            });
        }, "restore").start();
    }

    private static void askPassword(final Activity a, final Uri uri) {
        final android.widget.EditText input = new android.widget.EditText(a);
        input.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);
        input.setHint(R.string.bk_pw_hint);
        input.setSingleLine(true);
        FrameLayout box = new FrameLayout(a);
        box.setPadding(Ui.dp(a, 20), Ui.dp(a, 6), Ui.dp(a, 20), 0);
        box.addView(input);
        new ClaudeDialog(a)
                .setTitle(a.getString(R.string.bk_pw_restore_title))
                .setMessage(a.getString(R.string.bk_pw_restore_msg))
                .setView(box)
                .setPositiveButton(a.getString(R.string.bk_pw_continue), (d, w) -> {
                    int len = input.length();
                    if (len == 0) return;
                    char[] pw = new char[len];
                    input.getText().getChars(0, len, pw, 0);
                    restore(a, uri, pw);
                })
                .setNegativeButton(a.getString(android.R.string.cancel), null)
                .show();
    }

    private static void finishRestore(Activity a) {
        SharedPreferences.Editor e = a.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit();
        e.putBoolean(KEY_RESTORED, true).commit();
        a.getSharedPreferences(CrashHandler.PREFS, Context.MODE_PRIVATE).edit().remove(CrashHandler.KEY_TRACE).commit();
        Intent i = new Intent(a, SplashActivity.class);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        a.startActivity(i);
        a.finishAffinity();
        Runtime.getRuntime().exit(0);
    }
}
