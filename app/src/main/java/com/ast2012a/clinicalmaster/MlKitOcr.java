package com.ast2012a.clinicalmaster;

import android.graphics.Rect;

import com.google.android.gms.tasks.Tasks;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.text.Text;
import com.google.mlkit.vision.text.TextRecognition;
import com.google.mlkit.vision.text.TextRecognizer;
import com.google.mlkit.vision.text.latin.TextRecognizerOptions;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

final class MlKitOcr {
    private static TextRecognizer recognizer;
    private static Boolean available;

    private MlKitOcr() {
    }

    static synchronized boolean available() {
        if (available == null) {
            try {
                Class.forName("com.google.mlkit.vision.text.TextRecognition");
                available = Boolean.TRUE;
            } catch (Throwable t) {
                available = Boolean.FALSE;
            }
        }
        return available;
    }

    static synchronized List<OcrEngine.Raw> recognize(byte[] gray, int w, int h) throws Exception {
        if (recognizer == null) recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS);
        int[] dims = new int[2];
        byte[] nv = OcrImage.nv21(gray, w, h, dims);
        InputImage image = InputImage.fromByteArray(nv, dims[0], dims[1], 0, InputImage.IMAGE_FORMAT_NV21);
        Text result = Tasks.await(recognizer.process(image), 90, TimeUnit.SECONDS);
        List<OcrEngine.Raw> out = new ArrayList<>();
        int line = -1;
        for (Text.TextBlock block : result.getTextBlocks()) {
            for (Text.Line l : block.getLines()) {
                line++;
                for (Text.Element e : l.getElements()) {
                    Rect r = e.getBoundingBox();
                    String s = e.getText();
                    if (r == null || s == null || s.trim().isEmpty()) continue;
                    float cf = e.getConfidence();
                    int conf = cf <= 0f ? 60 : Math.round(cf * 100f);
                    out.add(new OcrEngine.Raw(s.trim(), r.left, r.top, r.right, r.bottom, line, conf));
                }
            }
        }
        return out;
    }

    static synchronized void release() {
        if (recognizer != null) {
            try {
                recognizer.close();
            } catch (Throwable ignored) {
            }
            recognizer = null;
        }
    }
}
