package com.ast2012a.clinicalmaster;

import android.app.Activity;
import android.text.format.Formatter;
import android.view.View;
import android.widget.ProgressBar;
import android.widget.TextView;

final class OcrSettingsRow {

    private final Activity activity;
    private final TextView sub;
    private final TextView action;
    private final ProgressBar bar;

    OcrSettingsRow(Activity activity) {
        this.activity = activity;
        sub = activity.findViewById(R.id.ocr_sub);
        action = activity.findViewById(R.id.ocr_action);
        bar = activity.findViewById(R.id.ocr_progress);
        activity.findViewById(R.id.btn_ocr).setOnClickListener(v -> onClick());
    }

    void attach() {
        OcrModels.setListener(this::refresh);
        refresh();
    }

    void detach() {
        OcrModels.setListener(null);
    }

    private String size(long bytes) {
        return Formatter.formatShortFileSize(activity, bytes);
    }

    private void refresh() {
        boolean running = OcrModels.running();
        boolean installed = OcrModels.installed(activity);
        bar.setVisibility(running ? View.VISIBLE : View.GONE);
        if (running) {
            int pct = (int) Math.min(100, OcrModels.done() * 100 / OcrModels.APPROX_TOTAL);
            bar.setProgress(pct);
            sub.setText(activity.getString(R.string.pdft_ocr_downloading, size(OcrModels.done()), size(OcrModels.APPROX_TOTAL), pct));
            action.setText(R.string.ui_language_cancel);
        } else if (installed) {
            sub.setText(activity.getString(R.string.pdft_ocr_installed, size(OcrModels.installedBytes(activity))));
            action.setText(R.string.pdft_delete);
        } else {
            OcrModels.Error e = OcrModels.error();
            if (e == OcrModels.Error.NETWORK) sub.setText(R.string.pdft_ocr_err_network);
            else if (e == OcrModels.Error.CHECKSUM) sub.setText(R.string.pdft_ocr_err_checksum);
            else if (e == OcrModels.Error.SPACE) sub.setText(R.string.pdft_ocr_err_space);
            else sub.setText(activity.getString(R.string.pdft_ocr_off, size(OcrModels.APPROX_TOTAL)));
            action.setText(R.string.pdft_download);
        }
    }

    private void onClick() {
        if (OcrModels.running()) {
            OcrModels.cancel();
        } else if (OcrModels.installed(activity)) {
            new ClaudeDialog(activity)
                    .setTitle(activity.getString(R.string.pdft_ocr_title))
                    .setMessage(activity.getString(R.string.pdft_ocr_delete_confirm))
                    .setPositiveButton(activity.getString(R.string.pdft_delete), (d, w) -> OcrModels.delete(activity))
                    .setNegativeButton(activity.getString(R.string.ui_language_cancel), null)
                    .setDestructive(true)
                    .show();
        } else {
            new ClaudeDialog(activity)
                    .setTitle(activity.getString(R.string.pdft_ocr_title))
                    .setMessage(activity.getString(R.string.pdft_ocr_confirm, size(OcrModels.APPROX_TOTAL)))
                    .setPositiveButton(activity.getString(R.string.pdft_download), (d, w) -> OcrModels.start(activity))
                    .setNegativeButton(activity.getString(R.string.ui_language_cancel), null)
                    .show();
        }
    }
}
