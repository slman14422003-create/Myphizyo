package com.ast2012a.clinicalmaster;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.RectF;
import android.graphics.drawable.ColorDrawable;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.PopupWindow;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.Locale;

final class PdfSelectionUi {
    interface Actions {
        void onSearch(String text);

        void onDismissRequested();

        void onBubbleVisibility(boolean visible);

        void onTranslatePage();

        void onSaveNote(String original, String translation, String targetName);
    }

    static final String PREF_TARGET = "translate_target";

    static final String[] LANGS = {
            "ar", "en", "fa", "tr", "ur", "fr", "de", "es", "it", "ru", "hi", "zh-CN"
    };
    private static final String[] RTL = {"ar", "fa", "ur", "he", "iw", "ps", "sd", "yi"};

    private final Activity act;
    private final ViewGroup container;
    private final SharedPreferences prefs;
    private final PdfTranslator translator;
    private final Actions actions;
    private final int[] loc = new int[2];

    private View bar;
    private View bubble;
    private TextView trSource;
    private TextView trTarget;
    private View trProgress;
    private ScrollView trScroll;
    private TextView trText;
    private View trError;
    private TextView trErrorText;
    private TextView trNote;
    private TextView trCopy;
    private View trMore;
    private TtsHelper tts;
    private String sourceLang;
    private boolean dictMode;
    private PopupWindow langPopup;

    private String text;
    private final RectF bounds = new RectF();
    private boolean hasBounds;
    private boolean dragging;
    private boolean bubbleShown;
    private boolean bubbleAbove = true;
    private String translated;
    private int token;
    private String target;

    PdfSelectionUi(Activity activity, ViewGroup container, SharedPreferences prefs,
                   PdfTranslator translator, Actions actions) {
        this.act = activity;
        this.container = container;
        this.prefs = prefs;
        this.translator = translator;
        this.actions = actions;
        this.target = loadTarget(activity, prefs);
    }

    void onSelectionChanged(String newText, RectF screenBounds) {
        if (newText == null || newText.isEmpty() || screenBounds == null) {
            reset();
            return;
        }
        boolean same = newText.equals(text);
        text = newText;
        bounds.set(screenBounds);
        hasBounds = true;
        if (bubbleShown && !same) dismissBubble(true);
        if (!bubbleShown) ensureBar();
        layoutAll();
    }

    void onSelectionMoved(RectF screenBounds) {
        if (screenBounds == null || text == null) return;
        bounds.set(screenBounds);
        hasBounds = true;
        layoutAll();
    }

    void onSelectionDrag(boolean active) {
        dragging = active;
        if (active) {
            hideBar(false);
        } else if (text != null && !bubbleShown) {
            ensureBar();
            layoutAll();
        }
    }

    void dismissBubble(boolean animate) {
        token++;
        translator.cancel();
        if (tts != null) tts.stop();
        dismissLangPopup();
        translated = null;
        final View b = bubble;
        boolean was = bubbleShown;
        bubble = null;
        bubbleShown = false;
        if (b != null) {
            b.animate().cancel();
            if (animate && Motion.animationsEnabled(act) && b.getParent() != null) {
                b.animate().alpha(0f).scaleX(0.94f).scaleY(0.94f).setDuration(110)
                        .setInterpolator(new DecelerateInterpolator())
                        .withEndAction(() -> removeView(b)).start();
            } else {
                removeView(b);
            }
        }
        if (was) {
            actions.onBubbleVisibility(false);
            if (text != null && !dragging) {
                ensureBar();
                layoutAll();
            }
        }
    }

    void reset() {
        text = null;
        hasBounds = false;
        dragging = false;
        boolean was = bubbleShown;
        token++;
        translator.cancel();
        if (tts != null) tts.stop();
        dismissLangPopup();
        translated = null;
        sourceLang = null;
        bubbleShown = false;
        View b = bubble;
        bubble = null;
        if (b != null) {
            b.animate().cancel();
            removeView(b);
        }
        hideBar(true);
        if (was) actions.onBubbleVisibility(false);
    }

    void release() {
        token++;
        translator.cancel();
        if (tts != null) {
            tts.shutdown();
            tts = null;
        }
        dismissLangPopup();
        text = null;
        if (bubble != null) {
            bubble.animate().cancel();
            removeView(bubble);
            bubble = null;
        }
        if (bar != null) {
            bar.animate().cancel();
            removeView(bar);
            bar = null;
        }
        bubbleShown = false;
    }

    private void ensureBar() {
        if (bar == null) {
            bar = LayoutInflater.from(act).inflate(R.layout.view_pdf_selection_bar, container, false);
            bar.findViewById(R.id.sel_copy).setOnClickListener(v -> copyAndClose(text, true));
            bar.findViewById(R.id.sel_translate).setOnClickListener(v -> showBubble());
            bar.findViewById(R.id.sel_search).setOnClickListener(v -> {
                if (text != null) actions.onSearch(text);
            });
            bar.findViewById(R.id.sel_page).setOnClickListener(v -> actions.onTranslatePage());
            FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                    Gravity.TOP | Gravity.LEFT);
            bar.setLayoutParams(lp);
            bar.setVisibility(View.INVISIBLE);
            bar.setAlpha(0f);
            container.addView(bar);
        }
    }

    private void hideBar(boolean remove) {
        if (bar == null) return;
        final View b = bar;
        b.animate().cancel();
        if (remove) {
            bar = null;
            if (Motion.animationsEnabled(act) && b.getVisibility() == View.VISIBLE) {
                b.animate().alpha(0f).setDuration(90).withEndAction(() -> removeView(b)).start();
            } else {
                removeView(b);
            }
        } else {
            b.setVisibility(View.INVISIBLE);
            b.setAlpha(0f);
        }
    }

    private void removeView(View v) {
        if (v.getParent() == container) container.removeView(v);
    }

    private void layoutAll() {
        if (!hasBounds) return;
        container.getLocationOnScreen(loc);
        float l = bounds.left - loc[0];
        float t = bounds.top - loc[1];
        float r = bounds.right - loc[0];
        float btm = bounds.bottom - loc[1];
        int cw = container.getWidth();
        int ch = container.getHeight();
        if (cw == 0 || ch == 0) {
            container.post(this::layoutAll);
            return;
        }
        float minTop = Ui.dp(act, 76);
        float maxBottom = ch - Ui.dp(act, 84);
        float gap = Ui.dp(act, 10);
        float margin = Ui.dp(act, 8);
        boolean offscreen = btm < minTop || t > maxBottom;

        if (bar != null && !bubbleShown && !dragging) {
            bar.measure(View.MeasureSpec.makeMeasureSpec(cw - 2 * (int) margin, View.MeasureSpec.AT_MOST),
                    View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
            float bw = bar.getMeasuredWidth();
            float bh = bar.getMeasuredHeight();
            float x = clamp((l + r) / 2f - bw / 2f, margin, cw - bw - margin);
            float y;
            if (t - bh - gap >= minTop) {
                y = t - bh - gap;
            } else if (btm + gap + bh <= maxBottom + Ui.dp(act, 40)) {
                y = btm + gap + Ui.dp(act, 18);
            } else {
                y = minTop + gap;
            }
            y = clamp(y, minTop, Math.max(minTop, maxBottom - bh));
            bar.setX(x);
            bar.setY(y);
            if (offscreen) {
                bar.animate().cancel();
                bar.setVisibility(View.INVISIBLE);
                bar.setAlpha(0f);
            } else if (bar.getVisibility() != View.VISIBLE) {
                bar.setVisibility(View.VISIBLE);
                if (Motion.animationsEnabled(act)) {
                    bar.setScaleX(0.92f);
                    bar.setScaleY(0.92f);
                    bar.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(130)
                            .setInterpolator(new DecelerateInterpolator()).start();
                } else {
                    bar.setAlpha(1f);
                }
            }
        }

        if (bubble != null && bubbleShown) {
            int bw = bubble.getMeasuredWidth();
            int bh = bubble.getMeasuredHeight();
            float x = clamp((l + r) / 2f - bw / 2f, margin, cw - bw - margin);
            float y;
            if (bubbleAbove) {
                y = t - bh - gap;
                if (y < minTop) {
                    bubbleAbove = false;
                    y = btm + gap;
                }
            } else {
                y = btm + gap;
                if (y + bh > maxBottom && t - bh - gap >= minTop) {
                    bubbleAbove = true;
                    y = t - bh - gap;
                }
            }
            y = clamp(y, minTop, Math.max(minTop, maxBottom - bh));
            bubble.setX(x);
            bubble.setY(y);
            bubble.setPivotX(bw / 2f);
            bubble.setPivotY(bubbleAbove ? bh : 0f);
        }
    }

    private static float clamp(float v, float lo, float hi) {
        if (hi < lo) return lo;
        return Math.max(lo, Math.min(hi, v));
    }

    private void showBubble() {
        if (text == null || bubbleShown) return;
        hideBar(false);
        bubbleShown = true;
        bubbleAbove = true;
        actions.onBubbleVisibility(true);

        View v = LayoutInflater.from(act).inflate(R.layout.view_pdf_translate_bubble, container, false);
        bubble = v;
        trSource = v.findViewById(R.id.tr_source);
        trTarget = v.findViewById(R.id.tr_target);
        trProgress = v.findViewById(R.id.tr_progress);
        trScroll = v.findViewById(R.id.tr_scroll);
        trText = v.findViewById(R.id.tr_text);
        trError = v.findViewById(R.id.tr_error);
        trErrorText = v.findViewById(R.id.tr_error_text);
        trNote = v.findViewById(R.id.tr_note);
        trCopy = v.findViewById(R.id.tr_copy);
        trMore = v.findViewById(R.id.tr_more);
        trMore.setOnClickListener(x -> startDictionary(true));
        v.findViewById(R.id.tr_listen_src).setOnClickListener(x -> {
            if (text != null) speak(text, sourceLang != null ? sourceLang : guess(text));
        });
        v.findViewById(R.id.tr_listen).setOnClickListener(x -> {
            if (translated != null) speak(translated, target);
        });
        v.findViewById(R.id.tr_save).setOnClickListener(x -> {
            if (translated != null && text != null) actions.onSaveNote(text, translated, langName(target));
        });
        v.findViewById(R.id.tr_page).setOnClickListener(x -> actions.onTranslatePage());

        int cw = container.getWidth();
        int bw = Math.min(Ui.dp(act, 340), cw - Ui.dp(act, 24));
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(bw, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.TOP | Gravity.LEFT);
        v.setLayoutParams(lp);

        trTarget.setText(langName(target));
        trTarget.setOnClickListener(x -> showLangPopup());
        v.findViewById(R.id.tr_retry).setOnClickListener(x -> startTranslate());
        trCopy.setOnClickListener(x -> {
            if (translated != null) copyAndClose(translated, false);
        });
        v.findViewById(R.id.tr_close).setOnClickListener(x -> dismissBubble(true));

        v.setVisibility(View.INVISIBLE);
        container.addView(v);
        applyState(true, null);
        startTranslate();
        v.setAlpha(0f);
        v.setVisibility(View.VISIBLE);
        final View shown = v;
        remeasure();
        layoutAll();
        if (Motion.animationsEnabled(act)) {
            shown.setScaleX(0.92f);
            shown.setScaleY(0.92f);
            shown.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(160)
                    .setInterpolator(new DecelerateInterpolator()).start();
        } else {
            shown.setAlpha(1f);
        }
    }

    private void remeasure() {
        if (bubble == null) return;
        int bw = bubble.getLayoutParams().width;
        bubble.measure(View.MeasureSpec.makeMeasureSpec(bw, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        bubble.layout(0, 0, bubble.getMeasuredWidth(), bubble.getMeasuredHeight());
    }

    private static String guess(String s) {
        String g = OcrText.guessLang(s);
        return g.length() == 2 ? g : null;
    }

    private void speak(String value, String lang) {
        if (tts == null) tts = new TtsHelper(act);
        tts.speak(value, lang);
    }

    private static boolean isSingleWord(String s) {
        if (s == null) return false;
        String t = s.trim();
        if (t.isEmpty() || t.length() > 40) return false;
        for (int i = 0; i < t.length(); i++) {
            if (Character.isWhitespace(t.charAt(i))) return false;
        }
        for (int i = 0; i < t.length(); i++) {
            if (Character.isLetter(t.charAt(i))) return true;
        }
        return false;
    }

    private void startTranslate() {
        OnlineConsent.ensure(act, this::startTranslateNow);
    }

    private void startTranslateNow() {
        if (text == null || bubble == null) return;
        if (isSingleWord(text)) {
            startDictionary(false);
            return;
        }
        dictMode = false;
        trMore.setVisibility(View.GONE);
        final int my = ++token;
        applyState(true, null);
        translator.translate(text, target, result -> {
            if (my != token || bubble == null) return;
            if (result.error == PdfTranslator.ERR_NONE) {
                if (result.skipped) {
                    translated = null;
                    applySkipped(result);
                    return;
                }
                translated = result.text;
                applyResult(result);
            } else {
                translated = null;
                applyState(false, result);
            }
        });
    }

    private void startDictionary(boolean forceOnline) {
        OnlineConsent.ensure(act, () -> startDictionaryNow(forceOnline));
    }

    private void startDictionaryNow(boolean forceOnline) {
        if (text == null || bubble == null) return;
        dictMode = true;
        final int my = ++token;
        applyState(true, null);
        translator.dictionary(text, target, forceOnline, r -> {
            if (my != token || bubble == null) return;
            if (r.skipped) {
                translated = null;
                sourceLang = r.source;
                applySkippedMessage();
                return;
            }
            if (r.error != PdfTranslator.ERR_NONE || r.main == null) {
                translated = null;
                applyState(false, PdfTranslator.Result.failure(r.error == PdfTranslator.ERR_NONE ? PdfTranslator.ERR_GENERIC : r.error));
                return;
            }
            translated = r.main;
            sourceLang = r.source;
            applyDictionary(r);
        });
    }

    private void applySkipped(PdfTranslator.Result r) {
        sourceLang = r.source;
        applySkippedMessage();
    }

    private void applySkippedMessage() {
        if (bubble == null) return;
        trProgress.setVisibility(View.GONE);
        trScroll.setVisibility(View.GONE);
        trNote.setVisibility(View.GONE);
        trMore.setVisibility(View.GONE);
        trError.setVisibility(View.VISIBLE);
        bubble.findViewById(R.id.tr_retry).setVisibility(View.GONE);
        trErrorText.setText(act.getString(R.string.ocr_tr_same_lang, langName(target)));
        trSource.setText(sourceLang != null ? BidiText.fix(act.getString(R.string.ui_tr_detected, langName(sourceLang))) : "");
        setCopyEnabled(false);
        relayout();
    }

    private void applyDictionary(PdfTranslator.DictResult r) {
        if (bubble == null) return;
        trProgress.setVisibility(View.GONE);
        trError.setVisibility(View.GONE);
        StringBuilder sb = new StringBuilder(r.main);
        if (r.alternatives != null) {
            for (TranslationProvider.Alt a : r.alternatives) {
                sb.append("\n\n");
                if (a.pos != null && !a.pos.isEmpty()) sb.append(a.pos).append(": ");
                for (int i = 0; i < a.terms.size(); i++) {
                    if (i > 0) sb.append(", ");
                    sb.append(a.terms.get(i));
                }
            }
        }
        if (r.definitions != null && !r.definitions.isEmpty()) {
            sb.append("\n\n");
            for (String d : r.definitions) sb.append("\u2022 ").append(d).append('\n');
        }
        boolean rtl = isRtl(target);
        trText.setLayoutDirection(rtl ? View.LAYOUT_DIRECTION_RTL : View.LAYOUT_DIRECTION_LTR);
        trText.setTextDirection(rtl ? View.TEXT_DIRECTION_RTL : View.TEXT_DIRECTION_LTR);
        trText.setText(BidiText.fix(sb.toString().trim()));
        trScroll.setVisibility(View.VISIBLE);
        trScroll.scrollTo(0, 0);
        trNote.setVisibility(View.GONE);
        trMore.setVisibility(r.onlineData ? View.GONE : View.VISIBLE);
        StringBuilder st = new StringBuilder();
        if (r.source != null && !r.source.isEmpty()) st.append(act.getString(R.string.ui_tr_detected, langName(r.source)));
        if (st.length() > 0) st.append(" \u2022 ");
        st.append(act.getString(r.onlineData ? R.string.ocr_tr_via_online : R.string.ocr_tr_via_offline));
        trSource.setText(BidiText.fix(st.toString()));
        setCopyEnabled(true);
        fitText();
        relayout();
    }

    private void fitText() {
        int innerW = bubble.getLayoutParams().width - Ui.dp(act, 32);
        trText.measure(View.MeasureSpec.makeMeasureSpec(innerW, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        int maxH = Math.min(Ui.dp(act, 240), Math.max(Ui.dp(act, 96), container.getHeight() / 3));
        ViewGroup.LayoutParams slp = trScroll.getLayoutParams();
        slp.height = Math.min(trText.getMeasuredHeight(), maxH);
        trScroll.setLayoutParams(slp);
    }

    private void applyState(boolean loading, PdfTranslator.Result err) {
        if (bubble == null) return;
        trProgress.setVisibility(loading ? View.VISIBLE : View.GONE);
        trScroll.setVisibility(View.GONE);
        trNote.setVisibility(View.GONE);
        trMore.setVisibility(View.GONE);
        bubble.findViewById(R.id.tr_retry).setVisibility(View.VISIBLE);
        setCopyEnabled(false);
        if (loading) {
            trError.setVisibility(View.GONE);
            trSource.setText(R.string.ui_tr_detecting);
        } else {
            trError.setVisibility(View.VISIBLE);
            trErrorText.setText(errorMessage(err == null ? PdfTranslator.ERR_GENERIC : err.error));
            trSource.setText("");
        }
        relayout();
    }

    private void applyResult(PdfTranslator.Result r) {
        if (bubble == null) return;
        trProgress.setVisibility(View.GONE);
        trError.setVisibility(View.GONE);
        boolean rtl = isRtl(target);
        trText.setLayoutDirection(rtl ? View.LAYOUT_DIRECTION_RTL : View.LAYOUT_DIRECTION_LTR);
        trText.setTextDirection(rtl ? View.TEXT_DIRECTION_RTL : View.TEXT_DIRECTION_LTR);
        trText.setText(BidiText.fix(r.text));
        trScroll.setVisibility(View.VISIBLE);
        trScroll.scrollTo(0, 0);
        trNote.setText(act.getString(R.string.ui_tr_truncated, PdfTranslator.MAX_TOTAL_CHARS));
        trNote.setVisibility(r.truncated ? View.VISIBLE : View.GONE);
        sourceLang = r.source;
        StringBuilder st = new StringBuilder();
        if (r.source != null && !r.source.isEmpty()) st.append(act.getString(R.string.ui_tr_detected, langName(r.source)));
        if (r.provider != null) {
            if (st.length() > 0) st.append(" \u2022 ");
            st.append(act.getString("mlkit".equals(r.provider) ? R.string.ocr_tr_via_offline : R.string.ocr_tr_via_online));
        }
        trSource.setText(BidiText.fix(st.toString()));
        setCopyEnabled(true);
        fitText();
        relayout();
    }

    private void relayout() {
        remeasure();
        layoutAll();
    }

    private void setCopyEnabled(boolean enabled) {
        trCopy.setEnabled(enabled);
        trCopy.setAlpha(enabled ? 1f : 0.4f);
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

    private void showLangPopup() {
        if (bubble == null) return;
        dismissLangPopup();
        View content = LayoutInflater.from(act).inflate(R.layout.popup_pdf_translate_langs, null);
        ViewGroup list = content.findViewById(R.id.tr_lang_list);
        int accent = Ui.attr(act, R.attr.cmPrimary);
        int normal = act.getColor(R.color.text_primary);
        for (final String code : LANGS) {
            TextView row = new TextView(act);
            row.setLayoutParams(new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(act, 44)));
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(Ui.dp(act, 16), 0, Ui.dp(act, 16), 0);
            row.setText(langName(code));
            row.setTextSize(14.5f);
            row.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START);
            row.setClickable(true);
            row.setFocusable(true);
            boolean sel = code.equals(target);
            row.setTextColor(sel ? accent : normal);
            if (sel) {
                row.setCompoundDrawablesRelativeWithIntrinsicBounds(0, 0, R.drawable.ic_check, 0);
                row.setCompoundDrawableTintList(android.content.res.ColorStateList.valueOf(accent));
            }
            android.util.TypedValue tv = new android.util.TypedValue();
            if (act.getTheme().resolveAttribute(android.R.attr.selectableItemBackground, tv, true)) {
                row.setBackgroundResource(tv.resourceId);
            }
            row.setOnClickListener(v -> {
                dismissLangPopup();
                chooseTarget(code);
            });
            list.addView(row);
        }
        int w = Ui.dp(act, 190);
        content.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        int h = Math.min(content.getMeasuredHeight(), Ui.dp(act, 300));
        PopupWindow p = new PopupWindow(content, w, h, true);
        p.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        p.setOutsideTouchable(true);
        p.setElevation(Ui.dp(act, 10));
        langPopup = p;
        boolean rtlUi = act.getResources().getConfiguration().getLayoutDirection() == View.LAYOUT_DIRECTION_RTL;
        int xOff = rtlUi ? 0 : trTarget.getWidth() - w;
        p.showAsDropDown(trTarget, xOff, Ui.dp(act, 4));
    }

    private void dismissLangPopup() {
        PopupWindow p = langPopup;
        langPopup = null;
        if (p != null) {
            try {
                p.dismiss();
            } catch (RuntimeException ignored) {
            }
        }
    }

    private void chooseTarget(String code) {
        if (code.equals(target)) return;
        target = code;
        prefs.edit().putString(PREF_TARGET, code).apply();
        if (trTarget != null) trTarget.setText(langName(code));
        startTranslate();
    }

    private void copyAndClose(String value, boolean closeSelection) {
        if (value == null) return;
        ClipboardManager cm = (ClipboardManager) act.getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm == null) return;
        cm.setPrimaryClip(ClipData.newPlainText("pdf", value));
        Toast.makeText(act, R.string.ui_sel_copied, Toast.LENGTH_SHORT).show();
        if (closeSelection) actions.onDismissRequested();
    }

    static String loadTarget(Context ctx, SharedPreferences prefs) {
        String saved = prefs.getString(PREF_TARGET, null);
        if (saved != null) {
            for (String c : LANGS) if (c.equals(saved)) return saved;
        }
        String app = LocaleManager.get(ctx);
        for (String c : LANGS) if (c.equals(app)) return app;
        return "en";
    }

    static String langName(String code) {
        if (code == null || code.isEmpty()) return "";
        Locale l = Locale.forLanguageTag(code);
        String name = l.getDisplayLanguage(l);
        if (name == null || name.isEmpty()) return code;
        return name.substring(0, 1).toUpperCase(l) + name.substring(1);
    }

    static boolean isRtl(String code) {
        String base = code == null ? "" : code.split("-")[0].toLowerCase(Locale.ROOT);
        for (String c : RTL) if (c.equals(base)) return true;
        return false;
    }
}
