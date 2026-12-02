package com.ast2012a.clinicalmaster;

import android.app.Activity;
import android.content.Context;
import android.text.InputType;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.Toast;

import java.text.DateFormat;
import java.util.Date;
import java.util.function.Consumer;

final class BackupUi {
    private BackupUi() {
    }

    static String lastLabel(Context c) {
        long at = AutoBackup.lastBackup(c);
        if (at <= 0L) return c.getString(R.string.menu_backup_none);
        String when = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT,
                c.getResources().getConfiguration().getLocales().get(0)).format(new Date(at));
        return c.getString(R.string.menu_backup_last, when);
    }

    static void promptPassword(final Activity activity, final int titleRes, final int msgRes,
                               final boolean allowSkip, final Consumer<char[]> cb) {
        final EditText input = new EditText(activity);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        input.setHint(R.string.bk_pw_hint);
        input.setSingleLine(true);
        input.setImeOptions(EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING);
        FrameLayout box = new FrameLayout(activity);
        box.setPadding(Ui.dp(activity, 20), Ui.dp(activity, 6), Ui.dp(activity, 20), 0);
        box.addView(input);
        ClaudeDialog d = new ClaudeDialog(activity)
                .setTitle(activity.getString(titleRes))
                .setMessage(activity.getString(msgRes))
                .setView(box)
                .setPositiveButton(activity.getString(allowSkip ? R.string.bk_pw_protect : R.string.bk_pw_continue), (dlg, w) -> {
                    int len = input.length();
                    char[] pw = new char[len];
                    input.getText().getChars(0, len, pw, 0);
                    if (allowSkip && len < 6) {
                        Toast.makeText(activity, R.string.bk_pw_short, Toast.LENGTH_LONG).show();
                        promptPassword(activity, titleRes, msgRes, true, cb);
                        return;
                    }
                    if (len == 0) return;
                    cb.accept(pw);
                })
                .setNegativeButton(activity.getString(R.string.ui_cancel), null);
        if (allowSkip) {
            d.setNeutralButton(activity.getString(R.string.bk_pw_skip), (dlg, w) -> cb.accept(null));
        }
        d.show();
    }
}
