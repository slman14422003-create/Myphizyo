package com.ast2012a.clinicalmaster;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.util.DisplayMetrics;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.bottomsheet.BottomSheetDialog;

import java.util.List;

final class PageTranslateSheet {
    private final Activity act;
    private final PdfTranslator translator;
    private final SharedPreferences prefs;
    private final String docHash;
    private final String docName;
    private final int page;
    private final boolean region;
    private final List<String> paragraphs;
    private final TtsHelper tts;

    private BottomSheetDialog dialog;
    private View root;
    private TextView title;
    private TextView targetChip;
    private TextView status;
    private View progressRow;
    private ProgressBar bar;
    private TextView progressText;
    private View msgRow;
    private TextView msg;
    private View retry;
    private ScrollView scroll;
    private LinearLayout body;
    private View colOrig;
    private View colTrans;
    private TextView orig;
    private TextView trans;
    private TextView layoutAction;

    private String target;
    private String result;
    private String detected;
    private boolean sideBySide;
    private boolean closed;

    private PageTranslateSheet(Activity a, PdfTranslator translator, SharedPreferences prefs, String docHash, String docName,
                               int page, boolean region, List<String> paragraphs) {
        this.act = a;
        this.translator = translator;
        this.prefs = prefs;
        this.docHash = docHash;
        this.docName = docName;
        this.page = page;
        this.region = region;
        this.paragraphs = paragraphs;
        this.tts = new TtsHelper(a);
    }

    static void show(Activity a, PdfTranslator translator, SharedPreferences prefs, String docHash, String docName,
                     int page, boolean region, List<String> paragraphs) {
        if (paragraphs == null || paragraphs.isEmpty()) {
            Toast.makeText(a, R.string.ocr_tr_no_text, Toast.LENGTH_LONG).show();
            return;
        }
        new PageTranslateSheet(a, translator, prefs, docHash, docName, page, region, paragraphs).open();
    }

    private void open() {
        dialog = new BottomSheetDialog(act);
        PressFx.attach(dialog.getWindow());
        root = LayoutInflater.from(act).inflate(R.layout.sheet_pdf_translate, null, false);
        title = root.findViewById(R.id.ps_title);
        targetChip = root.findViewById(R.id.ps_target);
        status = root.findViewById(R.id.ps_status);
        progressRow = root.findViewById(R.id.ps_progress_row);
        bar = root.findViewById(R.id.ps_bar);
        progressText = root.findViewById(R.id.ps_progress_text);
        msgRow = root.findViewById(R.id.ps_msg_row);
        msg = root.findViewById(R.id.ps_msg);
        retry = root.findViewById(R.id.ps_retry);
        scroll = root.findViewById(R.id.ps_scroll);
        body = root.findViewById(R.id.ps_body);
        colOrig = root.findViewById(R.id.ps_col_orig);
        colTrans = root.findViewById(R.id.ps_col_trans);
        orig = root.findViewById(R.id.ps_orig);
        trans = root.findViewById(R.id.ps_trans);
        layoutAction = root.findViewById(R.id.ps_layout);

        target = PdfSelectionUi.loadTarget(act, prefs);
        DisplayMetrics dm = act.getResources().getDisplayMetrics();
        boolean wide = dm.widthPixels / dm.density >= 600f;
        sideBySide = OcrSettings.sideBySide(act, wide);

        title.setText(region ? act.getString(R.string.ocr_tr_region_title)
                : act.getString(R.string.ocr_tr_page_title, page + 1));
        targetChip.setText(PdfSelectionUi.langName(target));
        targetChip.setOnClickListener(v -> chooseTarget());
        root.findViewById(R.id.ps_cancel).setOnClickListener(v -> {
            translator.cancel();
            progressRow.setVisibility(View.GONE);
            showMessage(act.getString(R.string.ocr_tr_cancelled), true);
        });
        retry.setOnClickListener(v -> start());
        root.findViewById(R.id.ps_close).setOnClickListener(v -> dialog.dismiss());
        root.findViewById(R.id.ps_copy).setOnClickListener(v -> copy());
        root.findViewById(R.id.ps_share).setOnClickListener(v -> share());
        root.findViewById(R.id.ps_save).setOnClickListener(v -> {
            if (result != null) NoteSaver.show(act, docName, region ? -1 : page, originalText(), result, PdfSelectionUi.langName(target));
        });
        root.findViewById(R.id.ps_listen_orig).setOnClickListener(v -> tts.speak(originalText(), originalLang()));
        root.findViewById(R.id.ps_listen_tr).setOnClickListener(v -> {
            if (result != null) tts.speak(result, target);
        });
        layoutAction.setOnClickListener(v -> {
            sideBySide = !sideBySide;
            OcrSettings.setSideBySide(act, sideBySide);
            applyLayout();
        });
        applyLayout();
        showOriginal();
        dialog.setContentView(root);
        dialog.setOnDismissListener(d -> {
            closed = true;
            translator.cancel();
            tts.shutdown();
        });
        dialog.setOnShowListener(d -> {
            View sheet = dialog.findViewById(com.google.android.material.R.id.design_bottom_sheet);
            if (sheet != null) {
                sheet.setBackgroundColor(android.graphics.Color.TRANSPARENT);
                BottomSheetBehavior<View> b = BottomSheetBehavior.from(sheet);
                b.setState(BottomSheetBehavior.STATE_EXPANDED);
                b.setSkipCollapsed(true);
            }
        });
        Motion.sheet(dialog);
        dialog.show();
        start();
    }

    private String originalText() {
        StringBuilder sb = new StringBuilder();
        for (String p : paragraphs) {
            if (sb.length() > 0) sb.append("\n\n");
            sb.append(p);
        }
        return sb.toString();
    }

    private String originalLang() {
        if (detected != null && !detected.isEmpty()) return detected;
        String g = OcrText.guessLang(originalText());
        return g.length() == 2 ? g : null;
    }

    private void applyLayout() {
        body.setOrientation(sideBySide ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
        LinearLayout.LayoutParams a = new LinearLayout.LayoutParams(sideBySide ? 0 : ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, sideBySide ? 1f : 0f);
        LinearLayout.LayoutParams b = new LinearLayout.LayoutParams(sideBySide ? 0 : ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, sideBySide ? 1f : 0f);
        int gap = Ui.dp(act, sideBySide ? 12 : 0);
        b.setMarginStart(gap);
        b.topMargin = sideBySide ? 0 : Ui.dp(act, 12);
        colOrig.setLayoutParams(a);
        colTrans.setLayoutParams(b);
        layoutAction.setText(sideBySide ? R.string.ocr_tr_stacked : R.string.ocr_tr_side_by_side);
        limitHeight();
    }

    private void limitHeight() {
        int maxH = (int) (act.getResources().getDisplayMetrics().heightPixels * 0.52f);
        ViewGroup.LayoutParams lp = scroll.getLayoutParams();
        lp.height = ViewGroup.LayoutParams.WRAP_CONTENT;
        scroll.setLayoutParams(lp);
        scroll.post(() -> {
            if (closed) return;
            ViewGroup.LayoutParams l = scroll.getLayoutParams();
            int w = scroll.getWidth();
            if (w > 0) {
                body.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                        View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
                l.height = Math.min(body.getMeasuredHeight(), maxH);
                scroll.setLayoutParams(l);
            }
        });
    }

    private void showOriginal() {
        orig.setText(BidiText.fix(originalText()));
        orig.setTextDirection(View.TEXT_DIRECTION_FIRST_STRONG);
        trans.setText("");
    }

    private void showMessage(String text, boolean canRetry) {
        msgRow.setVisibility(View.VISIBLE);
        msg.setText(text);
        retry.setVisibility(canRetry ? View.VISIBLE : View.GONE);
    }

    private void start() {
        OnlineConsent.ensure(act, this::startNow);
    }

    private void startNow() {
        result = null;
        detected = null;
        msgRow.setVisibility(View.GONE);
        status.setText("");
        trans.setText("");
        progressRow.setVisibility(View.VISIBLE);
        bar.setIndeterminate(true);
        progressText.setText("");
        translator.translateParagraphs(paragraphs, docHash, region ? -1 : page, target, (done, total) -> {
            if (closed) return;
            bar.setIndeterminate(false);
            bar.setMax(Math.max(1, total));
            bar.setProgress(done);
            progressText.setText(BidiText.fix(act.getString(R.string.ocr_tr_progress, done, total)));
        }, r -> {
            if (closed) return;
            progressRow.setVisibility(View.GONE);
            if (r.error != PdfTranslator.ERR_NONE) {
                showMessage(errorMessage(r.error), true);
                return;
            }
            detected = r.source;
            StringBuilder st = new StringBuilder();
            if (r.source != null && !r.source.isEmpty()) st.append(act.getString(R.string.ui_tr_detected, PdfSelectionUi.langName(r.source)));
            if (r.provider != null) {
                if (st.length() > 0) st.append(" • ");
                st.append(act.getString("mlkit".equals(r.provider) ? R.string.ocr_tr_via_offline : R.string.ocr_tr_via_online));
            }
            status.setText(BidiText.fix(st.toString()));
            if (r.skipped) {
                showMessage(act.getString(R.string.ocr_tr_same_lang, PdfSelectionUi.langName(target)), false);
                return;
            }
            result = r.text;
            boolean rtl = PdfSelectionUi.isRtl(target);
            trans.setTextDirection(rtl ? View.TEXT_DIRECTION_RTL : View.TEXT_DIRECTION_LTR);
            trans.setText(BidiText.fix(r.text));
            if (r.truncated) showMessage(act.getString(R.string.ui_tr_truncated, PdfTranslator.MAX_TOTAL_CHARS), false);
            limitHeight();
        });
    }

    private String errorMessage(int code) {
        switch (code) {
            case PdfTranslator.ERR_OFFLINE:
                return act.getString(R.string.ui_tr_err_offline);
            case PdfTranslator.ERR_TIMEOUT:
                return act.getString(R.string.ui_tr_err_timeout);
            case PdfTranslator.ERR_RATE:
                return act.getString(R.string.ui_tr_err_rate);
            default:
                return act.getString(R.string.ui_tr_err_generic);
        }
    }

    private void chooseTarget() {
        final String[] codes = PdfSelectionUi.LANGS;
        String[] names = new String[codes.length];
        int checked = 0;
        for (int i = 0; i < codes.length; i++) {
            names[i] = PdfSelectionUi.langName(codes[i]);
            if (codes[i].equals(target)) checked = i;
        }
        new ClaudeDialog(act)
                .setTitle(act.getString(R.string.ui_tr_target_cd))
                .setSingleChoiceItems(names, checked, (d, which) -> {
                    d.dismiss();
                    String code = codes[which];
                    if (code.equals(target)) return;
                    target = code;
                    prefs.edit().putString(PdfSelectionUi.PREF_TARGET, code).apply();
                    targetChip.setText(PdfSelectionUi.langName(code));
                    start();
                })
                .show();
    }

    private void copy() {
        if (result == null) return;
        ClipboardManager cm = (ClipboardManager) act.getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm == null) return;
        cm.setPrimaryClip(ClipData.newPlainText("pdf", result));
        Toast.makeText(act, R.string.ui_sel_copied, Toast.LENGTH_SHORT).show();
    }

    private void share() {
        if (result == null) return;
        String head = docName == null || docName.isEmpty() ? "" : docName + (region ? "" : " • " + act.getString(R.string.ocr_note_page, page + 1)) + "\n\n";
        String text = Ownership.withFooter(act, head + result);
        Intent send = new Intent(Intent.ACTION_SEND);
        send.setType("text/plain");
        send.putExtra(Intent.EXTRA_TEXT, text);
        try {
            act.startActivity(Intent.createChooser(send, act.getString(R.string.ocr_tr_share)));
        } catch (RuntimeException ignored) {
        }
    }
}
