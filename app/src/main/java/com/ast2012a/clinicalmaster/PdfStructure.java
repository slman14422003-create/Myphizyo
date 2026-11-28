package com.ast2012a.clinicalmaster;

import android.content.Context;
import android.graphics.RectF;
import android.util.SparseArray;

import com.tom_roush.pdfbox.android.PDFBoxResourceLoader;
import com.tom_roush.pdfbox.pdmodel.PDDocument;
import com.tom_roush.pdfbox.pdmodel.PDDocumentInformation;
import com.tom_roush.pdfbox.pdmodel.PDPage;
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle;
import com.tom_roush.pdfbox.pdmodel.interactive.action.PDAction;
import com.tom_roush.pdfbox.pdmodel.interactive.action.PDActionGoTo;
import com.tom_roush.pdfbox.pdmodel.interactive.action.PDActionURI;
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAnnotation;
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAnnotationLink;
import com.tom_roush.pdfbox.pdmodel.interactive.documentnavigation.destination.PDDestination;
import com.tom_roush.pdfbox.pdmodel.interactive.documentnavigation.destination.PDNamedDestination;
import com.tom_roush.pdfbox.pdmodel.interactive.documentnavigation.destination.PDPageDestination;
import com.tom_roush.pdfbox.pdmodel.interactive.documentnavigation.outline.PDDocumentOutline;
import com.tom_roush.pdfbox.pdmodel.interactive.documentnavigation.outline.PDOutlineItem;
import com.tom_roush.pdfbox.pdmodel.interactive.documentnavigation.outline.PDOutlineNode;

import java.io.File;
import java.io.IOException;
import java.text.DateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

final class PdfStructure {

    static final class Link {
        final RectF box;
        final int page;
        final String url;

        Link(RectF box, int page, String url) {
            this.box = box;
            this.page = page;
            this.url = url;
        }
    }

    static final class Entry {
        final String title;
        final int page;
        final int depth;

        Entry(String title, int page, int depth) {
            this.title = title;
            this.page = page;
            this.depth = depth;
        }
    }

    final SparseArray<List<Link>> links = new SparseArray<>();
    final List<Entry> outline = new ArrayList<>();
    String title, author, subject, creator, producer, created, modified;
    float widthPt, heightPt;
    boolean encrypted;

    static PdfStructure read(Context c, File file, AtomicBoolean cancel) throws IOException {
        PDFBoxResourceLoader.init(c.getApplicationContext());
        PdfStructure s = new PdfStructure();
        try (PDDocument doc = PDDocument.load(file, PdfDocs.password(file))) {
            s.encrypted = doc.isEncrypted();
            try {
                PDDocumentInformation i = doc.getDocumentInformation();
                s.title = i.getTitle();
                s.author = i.getAuthor();
                s.subject = i.getSubject();
                s.creator = i.getCreator();
                s.producer = i.getProducer();
                s.created = date(i.getCreationDate());
                s.modified = date(i.getModificationDate());
            } catch (Throwable ignored) {
            }
            if (doc.getNumberOfPages() > 0) {
                PDRectangle box = doc.getPage(0).getCropBox();
                boolean side = doc.getPage(0).getRotation() % 180 != 0;
                s.widthPt = side ? box.getHeight() : box.getWidth();
                s.heightPt = side ? box.getWidth() : box.getHeight();
            }
            try {
                PDDocumentOutline root = doc.getDocumentCatalog().getDocumentOutline();
                if (root != null) walk(doc, root, 0, s.outline, cancel);
            } catch (Throwable ignored) {
            }
            int n = Math.min(doc.getNumberOfPages(), 3000);
            for (int p = 0; p < n && !cancel.get(); p++) {
                try {
                    PDPage page = doc.getPage(p);
                    List<Link> found = new ArrayList<>();
                    for (PDAnnotation a : page.getAnnotations()) {
                        if (!(a instanceof PDAnnotationLink) || a.getRectangle() == null) continue;
                        PDAnnotationLink link = (PDAnnotationLink) a;
                        PDAction action = link.getAction();
                        String url = null;
                        int target = -1;
                        if (action instanceof PDActionURI) url = ((PDActionURI) action).getURI();
                        else if (action instanceof PDActionGoTo) target = pageOf(doc, ((PDActionGoTo) action).getDestination());
                        else if (action == null) target = pageOf(doc, link.getDestination());
                        if (url == null && target < 0) continue;
                        found.add(new Link(toDisplay(page, a.getRectangle()), target, url));
                    }
                    if (!found.isEmpty()) s.links.put(p, found);
                } catch (Throwable ignored) {
                }
            }
        }
        return s;
    }

    private static String date(Calendar c) {
        return c == null ? null : DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(c.getTime());
    }

    private static void walk(PDDocument doc, PDOutlineNode node, int depth, List<Entry> out, AtomicBoolean cancel) throws IOException {
        for (PDOutlineItem item : node.children()) {
            if (out.size() >= 2000 || cancel.get()) return;
            PDDestination d = item.getDestination();
            if (d == null && item.getAction() instanceof PDActionGoTo) d = ((PDActionGoTo) item.getAction()).getDestination();
            String t = item.getTitle();
            if (t != null && !t.trim().isEmpty()) out.add(new Entry(t.trim(), pageOf(doc, d), depth));
            if (depth < 8) walk(doc, item, depth + 1, out, cancel);
        }
    }

    private static int pageOf(PDDocument doc, PDDestination d) throws IOException {
        if (d instanceof PDNamedDestination) {
            d = doc.getDocumentCatalog().findNamedDestinationPage((PDNamedDestination) d);
        }
        return d instanceof PDPageDestination ? ((PDPageDestination) d).retrievePageNumber() : -1;
    }

    private static RectF toDisplay(PDPage page, PDRectangle r) {
        PDRectangle c = page.getCropBox();
        int rot = ((page.getRotation() % 360) + 360) % 360;
        float[] a = new float[2];
        float[] b = new float[2];
        PdfGeometry.rotate(rot, (r.getLowerLeftX() - c.getLowerLeftX()) / c.getWidth(),
                (c.getUpperRightY() - r.getUpperRightY()) / c.getHeight(), a);
        PdfGeometry.rotate(rot, (r.getUpperRightX() - c.getLowerLeftX()) / c.getWidth(),
                (c.getUpperRightY() - r.getLowerLeftY()) / c.getHeight(), b);
        return new RectF(Math.min(a[0], b[0]), Math.min(a[1], b[1]), Math.max(a[0], b[0]), Math.max(a[1], b[1]));
    }
}
