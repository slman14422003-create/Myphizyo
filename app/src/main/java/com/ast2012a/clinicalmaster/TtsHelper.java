package com.ast2012a.clinicalmaster;

import android.content.Context;
import android.speech.tts.TextToSpeech;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

final class TtsHelper {
    private final Context ctx;
    private TextToSpeech tts;
    private boolean ready;
    private boolean failed;
    private String pendingText;
    private String pendingLang;

    TtsHelper(Context context) {
        this.ctx = context.getApplicationContext();
    }

    void speak(String text, String lang) {
        if (text == null || text.trim().isEmpty()) return;
        if (failed) {
            Toast.makeText(ctx, R.string.ocr_tts_unavailable, Toast.LENGTH_SHORT).show();
            return;
        }
        if (tts == null) {
            pendingText = text;
            pendingLang = lang;
            try {
                tts = new TextToSpeech(ctx, status -> {
                    if (status == TextToSpeech.SUCCESS) {
                        ready = true;
                        if (pendingText != null) {
                            String t = pendingText;
                            String l = pendingLang;
                            pendingText = null;
                            pendingLang = null;
                            say(t, l);
                        }
                    } else {
                        failed = true;
                        Toast.makeText(ctx, R.string.ocr_tts_unavailable, Toast.LENGTH_SHORT).show();
                    }
                });
            } catch (RuntimeException e) {
                failed = true;
                tts = null;
                Toast.makeText(ctx, R.string.ocr_tts_unavailable, Toast.LENGTH_SHORT).show();
            }
            return;
        }
        if (!ready) {
            pendingText = text;
            pendingLang = lang;
            return;
        }
        say(text, lang);
    }

    private void say(String text, String lang) {
        if (tts == null) return;
        Locale loc = lang == null || lang.isEmpty() ? Locale.getDefault() : Locale.forLanguageTag(lang);
        int r = tts.setLanguage(loc);
        if (r == TextToSpeech.LANG_MISSING_DATA || r == TextToSpeech.LANG_NOT_SUPPORTED) {
            Toast.makeText(ctx, R.string.ocr_tts_unavailable, Toast.LENGTH_SHORT).show();
            return;
        }
        tts.stop();
        int max = Math.max(500, TextToSpeech.getMaxSpeechInputLength() - 200);
        List<String> pieces = new ArrayList<>();
        String rest = text.trim();
        while (rest.length() > max) {
            int cut = Math.max(rest.lastIndexOf(". ", max), Math.max(rest.lastIndexOf("\n", max), rest.lastIndexOf(' ', max)));
            if (cut < max / 3) cut = max;
            pieces.add(rest.substring(0, cut));
            rest = rest.substring(cut).trim();
        }
        if (!rest.isEmpty()) pieces.add(rest);
        for (int i = 0; i < pieces.size(); i++) {
            tts.speak(pieces.get(i), i == 0 ? TextToSpeech.QUEUE_FLUSH : TextToSpeech.QUEUE_ADD, null, "pdf-tts-" + i);
        }
    }

    void stop() {
        pendingText = null;
        if (tts != null) {
            try {
                tts.stop();
            } catch (RuntimeException ignored) {
            }
        }
    }

    void shutdown() {
        pendingText = null;
        if (tts != null) {
            try {
                tts.stop();
                tts.shutdown();
            } catch (RuntimeException ignored) {
            }
            tts = null;
        }
        ready = false;
    }
}
