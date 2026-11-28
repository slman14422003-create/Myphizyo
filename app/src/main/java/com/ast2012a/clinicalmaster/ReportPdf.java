package com.ast2012a.clinicalmaster;

import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.pdf.PdfDocument;
import android.net.Uri;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextDirectionHeuristics;
import android.text.TextPaint;
import android.view.View;

import androidx.core.content.ContextCompat;
import androidx.core.content.FileProvider;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Builds the patient report PDF and the payment receipt PDF locally with PdfDocument (A4),
 * writes them to the cache folder and hands them to the share sheet. Nothing leaves the device
 * unless the user picks a target in the share sheet. All texts come from resources, so the files
 * follow the app language (RTL for Arabic, LTR for English).
 */
public final class ReportPdf {

    private static final int PAGE_W = 595;
    private static final int PAGE_H = 842;
    private static final int MARGIN = 40;
    private static final int CONTENT_W = PAGE_W - 2 * MARGIN;
    private static final int FOOTER_H = 34;

    private static final int INK = Color.parseColor("#2B2A27");
    private static final int MUTED = Color.parseColor("#6F6C66");
    private static final int LINE = Color.parseColor("#D9D5CE");
    private static final int SOFT = Color.parseColor("#F4F1EC");
    private static final int BRAND = Color.parseColor("#43413C");
    private static final int RED = Color.parseColor("#BC4C34");
    private static final int GREEN = Color.parseColor("#5F8768");

    private ReportPdf() {
    }

    // =====================================================================
    // Public API
    // =====================================================================

    /** Generates the full patient report and returns the PDF file (in cache/reports). */
    public static File createPatientReport(Context ctx, Patient p, String currency) throws IOException {
        Doc d = new Doc(ctx);
        d.newPage();
        d.header(ctx.getString(R.string.rp_title));
        d.keyValueCard(patientRows(ctx, p, currency));

        // Pain chart
        List<Patient.Session> oldest = p.sessionsOldestFirst();
        List<Patient.Session> withPain = new ArrayList<>();
        for (Patient.Session s : oldest) if (s.hasPain()) withPain.add(s);
        d.section(ctx.getString(R.string.rp_sec_pain));
        if (withPain.size() >= 2) {
            d.painChart(withPain);
            double drop = p.averagePainDrop();
            if (drop > -999) {
                d.paragraph(ctx.getString(R.string.rp_pain_avg, String.format(Locale.US, "%.1f", drop)),
                        d.body, false);
            }
        } else {
            d.paragraph(ctx.getString(R.string.rp_pain_none), d.muted, false);
        }

        // Sessions table
        d.section(ctx.getString(R.string.rp_sec_sessions));
        if (oldest.isEmpty()) {
            d.paragraph(ctx.getString(R.string.rp_sessions_none), d.muted, false);
        } else {
            String[] head = {
                    ctx.getString(R.string.rp_col_date),
                    ctx.getString(R.string.rp_col_protocol),
                    ctx.getString(R.string.rp_col_pain),
                    ctx.getString(R.string.rp_col_duration),
                    ctx.getString(R.string.rp_col_fee)
            };
            float[] weights = {1.1f, 2.6f, 0.9f, 0.9f, 1.0f};
            d.tableHeader(head, weights);
            for (Patient.Session s : oldest) {
                String pain = s.hasPain() ? (s.painBefore + " → " + s.painAfter) : "—";
                String dur = s.durationMin > 0 ? String.valueOf(s.durationMin) : "—";
                String fee = s.fee > 0 ? Fmt.money(s.fee, currency) : "—";
                String proto = s.protocol.trim();
                if (!s.notes.trim().isEmpty()) {
                    proto = proto.isEmpty() ? s.notes.trim() : proto + "\n" + s.notes.trim();
                }
                if (proto.isEmpty()) proto = "—";
                d.tableRow(new String[]{Fmt.date(s.date), proto, pain, dur, fee}, weights, head);
            }
        }

        // Account
        d.section(ctx.getString(R.string.rp_sec_account));
        d.keyValueCard(accountRows(ctx, p, currency));
        if (!p.payments.isEmpty()) {
            String[] head = {
                    ctx.getString(R.string.rp_col_date),
                    ctx.getString(R.string.rp_col_note),
                    ctx.getString(R.string.rp_col_amount)
            };
            float[] weights = {1.2f, 3.2f, 1.2f};
            d.spacer(8);
            d.tableHeader(head, weights);
            List<Patient.Payment> pays = new ArrayList<>(p.payments);
            java.util.Collections.sort(pays, (a, b) -> Long.compare(a.date, b.date));
            for (Patient.Payment pay : pays) {
                String note = pay.note.trim().isEmpty() ? "—" : pay.note.trim();
                d.tableRow(new String[]{Fmt.date(pay.date), note, Fmt.money(pay.amount, currency)},
                        weights, head);
            }
        }

        d.paragraphGap();
        d.paragraph(ctx.getString(R.string.rp_disclaimer), d.muted, false);
        return d.finish(fileName("report", p.displayName()));
    }

    /** Generates a one-page receipt for a single payment. */
    public static File createReceipt(Context ctx, Patient p, Patient.Payment pay, String currency)
            throws IOException {
        Doc d = new Doc(ctx);
        d.newPage();
        d.header(ctx.getString(R.string.rc_title));

        List<String[]> rows = new ArrayList<>();
        rows.add(new String[]{ctx.getString(R.string.rc_number), receiptNumber(pay)});
        rows.add(new String[]{ctx.getString(R.string.rc_date), Fmt.date(pay.date)});
        rows.add(new String[]{ctx.getString(R.string.rc_patient), p.displayName()});
        d.keyValueCard(rows);

        d.spacer(18);
        d.amountBox(ctx.getString(R.string.rc_amount_received), Fmt.money(pay.amount, currency));

        if (!pay.note.trim().isEmpty()) {
            d.spacer(14);
            d.paragraph(ctx.getString(R.string.rc_for) + ": " + pay.note.trim(), d.body, false);
        }

        d.section(ctx.getString(R.string.rc_sec_account));
        List<String[]> acc = new ArrayList<>();
        acc.add(new String[]{ctx.getString(R.string.rp_total_charged), Fmt.money(p.totalCharged(), currency)});
        acc.add(new String[]{ctx.getString(R.string.rp_total_paid), Fmt.money(p.totalPaid(), currency)});
        double bal = p.balance();
        if (bal > 0.004) {
            acc.add(new String[]{ctx.getString(R.string.rp_remaining), Fmt.money(bal, currency)});
        } else if (bal < -0.004) {
            acc.add(new String[]{ctx.getString(R.string.rp_credit), Fmt.money(-bal, currency)});
        } else {
            acc.add(new String[]{ctx.getString(R.string.rp_remaining), Fmt.money(0, currency)});
        }
        d.keyValueCard(acc);

        d.spacer(46);
        d.signatureLine(ctx.getString(R.string.rc_signature));
        return d.finish(fileName("receipt", p.displayName()));
    }

    /** Opens the share sheet for a generated PDF. */
    public static void share(Context ctx, File pdf, String chooserTitle) {
        Uri uri = FileProvider.getUriForFile(ctx, ctx.getPackageName() + ".fileprovider", pdf);
        Intent send = new Intent(Intent.ACTION_SEND);
        send.setType("application/pdf");
        send.putExtra(Intent.EXTRA_STREAM, uri);
        send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        ctx.startActivity(Intent.createChooser(send, chooserTitle));
    }

    // =====================================================================
    // Content helpers
    // =====================================================================

    private static List<String[]> patientRows(Context ctx, Patient p, String currency) {
        List<String[]> rows = new ArrayList<>();
        rows.add(new String[]{ctx.getString(R.string.rp_name), p.displayName()});
        if (p.age > 0) rows.add(new String[]{ctx.getString(R.string.rp_age), String.valueOf(p.age)});
        if (!p.gender.trim().isEmpty()) rows.add(new String[]{ctx.getString(R.string.rp_gender), Tr.s(p.gender.trim())});
        if (!p.phone.trim().isEmpty()) rows.add(new String[]{ctx.getString(R.string.rp_phone), p.phone.trim()});
        if (!p.diagnosis.trim().isEmpty()) {
            rows.add(new String[]{ctx.getString(R.string.rp_diagnosis), p.diagnosis.trim()});
        }
        rows.add(new String[]{ctx.getString(R.string.rp_sessions_count), String.valueOf(p.sessions.size())});
        Patient.Session last = p.lastSession();
        if (last != null) rows.add(new String[]{ctx.getString(R.string.rp_last_session), Fmt.date(last.date)});
        if (p.hasSchedule()) rows.add(new String[]{ctx.getString(R.string.rp_schedule), p.scheduleLabel()});
        String next = p.nextAppointmentLabel(System.currentTimeMillis());
        if (!next.isEmpty()) rows.add(new String[]{ctx.getString(R.string.rp_next), next});
        if (!p.notes.trim().isEmpty()) rows.add(new String[]{ctx.getString(R.string.rp_notes), p.notes.trim()});
        return rows;
    }

    private static List<String[]> accountRows(Context ctx, Patient p, String currency) {
        List<String[]> rows = new ArrayList<>();
        rows.add(new String[]{ctx.getString(R.string.rp_total_charged), Fmt.money(p.totalCharged(), currency)});
        rows.add(new String[]{ctx.getString(R.string.rp_total_paid), Fmt.money(p.totalPaid(), currency)});
        double bal = p.balance();
        if (bal > 0.004) {
            rows.add(new String[]{ctx.getString(R.string.rp_remaining), Fmt.money(bal, currency)});
        } else if (bal < -0.004) {
            rows.add(new String[]{ctx.getString(R.string.rp_credit), Fmt.money(-bal, currency)});
        } else {
            rows.add(new String[]{ctx.getString(R.string.rp_remaining), Fmt.money(0, currency)});
        }
        return rows;
    }

    private static String receiptNumber(Patient.Payment pay) {
        String id = pay.id == null ? "" : pay.id.replace("-", "").toUpperCase(Locale.US);
        if (id.length() > 8) id = id.substring(0, 8);
        return "R-" + id;
    }

    private static String fileName(String kind, String patientName) {
        String safe = patientName == null ? "" : patientName.replaceAll("[^\\p{L}\\p{N}]+", "_");
        if (safe.length() > 24) safe = safe.substring(0, 24);
        if (safe.isEmpty() || safe.matches("_+")) safe = "patient";
        return kind + "_" + safe + "_" + System.currentTimeMillis() + ".pdf";
    }

    // =====================================================================
    // Drawing engine
    // =====================================================================

    private static final class Doc {
        final Context ctx;
        final boolean rtl;
        final PdfDocument pdf = new PdfDocument();
        PdfDocument.Page page;
        Canvas canvas;
        int pageNo = 0;
        float y;

        final TextPaint body = paint(11f, INK, false);
        final TextPaint bold = paint(11f, INK, true);
        final TextPaint muted = paint(10f, MUTED, false);
        final TextPaint small = paint(9f, MUTED, false);
        final TextPaint sectionPaint = paint(13f, BRAND, true);
        final Paint linePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

        Bitmap logo;

        Doc(Context ctx) {
            this.ctx = ctx;
            this.rtl = ctx.getResources().getConfiguration().getLayoutDirection() == View.LAYOUT_DIRECTION_RTL;
            linePaint.setColor(LINE);
            linePaint.setStrokeWidth(0.8f);
            linePaint.setStyle(Paint.Style.STROKE);
            fillPaint.setStyle(Paint.Style.FILL);
            logo = loadLogo(ctx);
        }

        private static TextPaint paint(float size, int color, boolean bold) {
            TextPaint t = new TextPaint(Paint.ANTI_ALIAS_FLAG);
            t.setTextSize(size);
            t.setColor(color);
            t.setTypeface(bold ? Typeface.create(Typeface.DEFAULT, Typeface.BOLD) : Typeface.DEFAULT);
            return t;
        }

        private static Bitmap loadLogo(Context ctx) {
            try {
                Drawable dr = ContextCompat.getDrawable(ctx, R.mipmap.ic_launcher);
                if (dr == null) return null;
                int size = 96;
                Bitmap bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
                Canvas c = new Canvas(bmp);
                dr.setBounds(0, 0, size, size);
                dr.draw(c);
                return bmp;
            } catch (Throwable t) {
                return null;
            }
        }

        // ---- pages ----

        void newPage() {
            closePage();
            pageNo++;
            PdfDocument.PageInfo info = new PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, pageNo).create();
            page = pdf.startPage(info);
            canvas = page.getCanvas();
            y = MARGIN;
            if (pageNo > 1) {
                // slim running header on continuation pages
                String name = ctx.getString(R.string.app_name);
                drawLine(name, small, MARGIN, CONTENT_W, y);
                y += 16;
                canvas.drawLine(MARGIN, y, PAGE_W - MARGIN, y, linePaint);
                y += 12;
            }
        }

        private void closePage() {
            if (page == null) return;
            drawFooter();
            pdf.finishPage(page);
            page = null;
        }

        private void drawFooter() {
            float fy = PAGE_H - MARGIN + 6;
            canvas.drawLine(MARGIN, fy - 10, PAGE_W - MARGIN, fy - 10, linePaint);
            String rights = ctx.getString(R.string.rights_footer);
            String pn = String.valueOf(pageNo);
            // rights on the leading side, page number on the trailing side
            drawLine(rights, small, MARGIN, CONTENT_W * 0.8f, fy);
            TextPaint p = small;
            float w = p.measureText(pn);
            float x = rtl ? MARGIN : PAGE_W - MARGIN - w;
            canvas.drawText(pn, x, fy + p.getTextSize(), p);
        }

        private void ensure(float needed) {
            if (y + needed > PAGE_H - MARGIN - FOOTER_H) newPage();
        }

        File finish(String name) throws IOException {
            closePage();
            File dir = new File(ctx.getCacheDir(), "reports");
            if (!dir.exists() && !dir.mkdirs()) throw new IOException("mkdir failed");
            // keep the cache tidy: drop older generated files
            File[] old = dir.listFiles();
            if (old != null) {
                long cutoff = System.currentTimeMillis() - 24L * 3600L * 1000L;
                for (File f : old) {
                    if (f.lastModified() < cutoff && !f.delete()) f.deleteOnExit();
                }
            }
            File out = new File(dir, name);
            try (FileOutputStream fos = new FileOutputStream(out)) {
                pdf.writeTo(fos);
            } finally {
                pdf.close();
            }
            return out;
        }

        // ---- text ----

        private StaticLayout layout(String text, TextPaint p, int width) {
            return StaticLayout.Builder.obtain(text, 0, text.length(), p, Math.max(1, width))
                    .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                    .setTextDirection(rtl ? TextDirectionHeuristics.RTL : TextDirectionHeuristics.LTR)
                    .setIncludePad(false)
                    .setLineSpacing(0f, 1.15f)
                    .build();
        }

        /** Draws one block of wrapped text at (x, top) in the given width; returns its height. */
        private float drawBlock(String text, TextPaint p, float x, int width, float top) {
            if (text == null || text.isEmpty()) return 0;
            StaticLayout sl = layout(text, p, width);
            canvas.save();
            canvas.translate(x, top);
            sl.draw(canvas);
            canvas.restore();
            return sl.getHeight();
        }

        private float drawLine(String text, TextPaint p, float x, float width, float top) {
            return drawBlock(text, p, x, (int) width, top);
        }

        private float measureHeight(String text, TextPaint p, int width) {
            if (text == null || text.isEmpty()) return 0;
            return layout(text, p, width).getHeight();
        }

        void paragraph(String text, TextPaint p, boolean card) {
            float h = measureHeight(text, p, CONTENT_W);
            ensure(h + 4);
            y += drawBlock(text, p, MARGIN, CONTENT_W, y) + 4;
        }

        void paragraphGap() {
            y += 14;
        }

        void spacer(float h) {
            y += h;
        }

        // ---- blocks ----

        void header(String title) {
            float top = y;
            int logoSize = 46;
            float logoX = rtl ? PAGE_W - MARGIN - logoSize : MARGIN;
            if (logo != null) {
                canvas.drawBitmap(logo, null,
                        new android.graphics.RectF(logoX, top, logoX + logoSize, top + logoSize), null);
            }
            float textX = rtl ? MARGIN : MARGIN + logoSize + 12;
            int textW = CONTENT_W - logoSize - 12;
            TextPaint tp = paint(19f, BRAND, true);
            float h1 = drawBlock(ctx.getString(R.string.app_name), tp, textX, textW, top + 2);
            TextPaint sub = paint(12f, RED, true);
            float h2 = drawBlock(title, sub, textX, textW, top + 2 + h1 + 2);
            TextPaint dt = paint(9.5f, MUTED, false);
            drawBlock(ctx.getString(R.string.rp_generated, Fmt.dateTime(System.currentTimeMillis())),
                    dt, textX, textW, top + 2 + h1 + h2 + 5);
            y = top + logoSize + 14;
            canvas.drawLine(MARGIN, y, PAGE_W - MARGIN, y, linePaint);
            y += 14;
        }

        void section(String title) {
            ensure(40);
            y += 12;
            y += drawBlock(title, sectionPaint, MARGIN, CONTENT_W, y) + 4;
            Paint accent = new Paint(Paint.ANTI_ALIAS_FLAG);
            accent.setColor(RED);
            accent.setStrokeWidth(1.6f);
            float x1 = rtl ? PAGE_W - MARGIN - 36 : MARGIN;
            canvas.drawLine(x1, y, x1 + 36, y, accent);
            y += 8;
        }

        void keyValueCard(List<String[]> rows) {
            int labelW = 120;
            int gap = 10;
            int valueW = CONTENT_W - labelW - gap - 20;
            for (String[] r : rows) {
                String label = r[0];
                String value = r[1] == null ? "" : r[1];
                float h = Math.max(measureHeight(label, bold, labelW), measureHeight(value, body, valueW));
                ensure(h + 10);
                fillPaint.setColor(SOFT);
                canvas.drawRoundRect(MARGIN, y, PAGE_W - MARGIN, y + h + 8, 5, 5, fillPaint);
                float labelX = rtl ? PAGE_W - MARGIN - 10 - labelW : MARGIN + 10;
                float valueX = rtl ? MARGIN + 10 : MARGIN + 10 + labelW + gap;
                drawBlock(label, muted, labelX, labelW, y + 4);
                drawBlock(value, body, valueX, valueW, y + 4);
                y += h + 8 + 3;
            }
        }

        void amountBox(String label, String amount) {
            ensure(80);
            float h = 70;
            fillPaint.setColor(SOFT);
            canvas.drawRoundRect(MARGIN, y, PAGE_W - MARGIN, y + h, 8, 8, fillPaint);
            Paint edge = new Paint(Paint.ANTI_ALIAS_FLAG);
            edge.setColor(GREEN);
            edge.setStyle(Paint.Style.STROKE);
            edge.setStrokeWidth(1.4f);
            canvas.drawRoundRect(MARGIN, y, PAGE_W - MARGIN, y + h, 8, 8, edge);
            TextPaint lp = paint(11f, MUTED, false);
            TextPaint ap = paint(26f, GREEN, true);
            drawBlock(label, lp, MARGIN + 16, CONTENT_W - 32, y + 10);
            // amounts are always shown left-to-right so digits and currency keep their order
            StaticLayout sl = StaticLayout.Builder.obtain(amount, 0, amount.length(), ap, CONTENT_W - 32)
                    .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                    .setTextDirection(rtl ? TextDirectionHeuristics.RTL : TextDirectionHeuristics.LTR)
                    .setIncludePad(false).build();
            canvas.save();
            canvas.translate(MARGIN + 16, y + 30);
            sl.draw(canvas);
            canvas.restore();
            y += h;
        }

        void signatureLine(String label) {
            ensure(60);
            float w = 170;
            float x1 = rtl ? MARGIN : PAGE_W - MARGIN - w;
            canvas.drawLine(x1, y + 30, x1 + w, y + 30, linePaint);
            drawBlock(label, muted, x1, (int) w, y + 34);
            y += 60;
        }

        // ---- tables ----

        private float[] columnXs(float[] weights, float[] outWidths) {
            float total = 0;
            for (float w : weights) total += w;
            float[] xs = new float[weights.length];
            float cursor = rtl ? PAGE_W - MARGIN : MARGIN;
            for (int i = 0; i < weights.length; i++) {
                float w = CONTENT_W * weights[i] / total;
                outWidths[i] = w;
                if (rtl) {
                    xs[i] = cursor - w;
                    cursor -= w;
                } else {
                    xs[i] = cursor;
                    cursor += w;
                }
            }
            return xs;
        }

        void tableHeader(String[] head, float[] weights) {
            float[] widths = new float[weights.length];
            float[] xs = columnXs(weights, widths);
            float h = 0;
            for (int i = 0; i < head.length; i++) {
                h = Math.max(h, measureHeight(head[i], bold, (int) widths[i] - 8));
            }
            ensure(h + 30);
            fillPaint.setColor(BRAND);
            canvas.drawRoundRect(MARGIN, y, PAGE_W - MARGIN, y + h + 10, 4, 4, fillPaint);
            TextPaint hp = paint(10f, Color.WHITE, true);
            for (int i = 0; i < head.length; i++) {
                drawBlock(head[i], hp, xs[i] + 4, (int) widths[i] - 8, y + 5);
            }
            y += h + 10;
        }

        void tableRow(String[] cells, float[] weights, String[] head) {
            float[] widths = new float[weights.length];
            float[] xs = columnXs(weights, widths);
            TextPaint cp = paint(10f, INK, false);
            float h = 0;
            for (int i = 0; i < cells.length; i++) {
                h = Math.max(h, measureHeight(cells[i], cp, (int) widths[i] - 8));
            }
            if (y + h + 10 > PAGE_H - MARGIN - FOOTER_H) {
                newPage();
                tableHeader(head, weights);
            }
            for (int i = 0; i < cells.length; i++) {
                drawBlock(cells[i], cp, xs[i] + 4, (int) widths[i] - 8, y + 5);
            }
            y += h + 10;
            canvas.drawLine(MARGIN, y, PAGE_W - MARGIN, y, linePaint);
        }

        // ---- pain chart ----

        void painChart(List<Patient.Session> list) {
            float h = 150;
            ensure(h + 36);
            float left = MARGIN + 22;
            float right = PAGE_W - MARGIN - 6;
            float top = y + 6;
            float bottom = y + h - 18;

            TextPaint axis = paint(8f, MUTED, false);
            for (int v = 0; v <= 10; v += 2) {
                float gy = bottom - (bottom - top) * v / 10f;
                canvas.drawLine(left, gy, right, gy, linePaint);
                String t = String.valueOf(v);
                canvas.drawText(t, MARGIN + 6, gy + 3, axis);
            }

            int n = list.size();
            float[] px = new float[n];
            for (int i = 0; i < n; i++) {
                // oldest first on the leading side of the page
                float frac = n == 1 ? 0.5f : i / (float) (n - 1);
                px[i] = rtl ? right - (right - left) * frac : left + (right - left) * frac;
            }
            drawSeries(list, px, top, bottom, true, RED);
            drawSeries(list, px, top, bottom, false, GREEN);

            // x labels: first and last session date
            TextPaint dl = paint(8f, MUTED, false);
            String first = Fmt.date(list.get(0).date);
            String last = Fmt.date(list.get(n - 1).date);
            float fw = dl.measureText(first);
            float lw = dl.measureText(last);
            float firstX = rtl ? right - fw : left;
            float lastX = rtl ? left : right - lw;
            canvas.drawText(first, firstX, bottom + 12, dl);
            if (n > 1) canvas.drawText(last, lastX, bottom + 12, dl);

            y += h + 4;
            // legend
            float lx = rtl ? PAGE_W - MARGIN : MARGIN;
            lx = legendItem(lx, RED, ctx.getString(R.string.rp_legend_before));
            legendItem(lx, GREEN, ctx.getString(R.string.rp_legend_after));
            y += 18;
        }

        private float legendItem(float x, int color, String label) {
            fillPaint.setColor(color);
            TextPaint lp = paint(9f, MUTED, false);
            float tw = lp.measureText(label);
            float dot = 8;
            if (rtl) {
                canvas.drawCircle(x - dot / 2, y + 6, dot / 2, fillPaint);
                canvas.drawText(label, x - dot - 5 - tw, y + 9, lp);
                return x - dot - 5 - tw - 16;
            }
            canvas.drawCircle(x + dot / 2, y + 6, dot / 2, fillPaint);
            canvas.drawText(label, x + dot + 5, y + 9, lp);
            return x + dot + 5 + tw + 16;
        }

        private void drawSeries(List<Patient.Session> list, float[] px, float top, float bottom,
                                boolean before, int color) {
            Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
            line.setColor(color);
            line.setStyle(Paint.Style.STROKE);
            line.setStrokeWidth(1.8f);
            line.setStrokeJoin(Paint.Join.ROUND);
            Paint dot = new Paint(Paint.ANTI_ALIAS_FLAG);
            dot.setColor(color);
            Path path = new Path();
            boolean started = false;
            for (int i = 0; i < list.size(); i++) {
                Patient.Session s = list.get(i);
                int v = before ? s.painBefore : s.painAfter;
                if (v < 0) continue;
                float py = bottom - (bottom - top) * Math.min(10, v) / 10f;
                if (!started) {
                    path.moveTo(px[i], py);
                    started = true;
                } else {
                    path.lineTo(px[i], py);
                }
            }
            canvas.drawPath(path, line);
            for (int i = 0; i < list.size(); i++) {
                Patient.Session s = list.get(i);
                int v = before ? s.painBefore : s.painAfter;
                if (v < 0) continue;
                float py = bottom - (bottom - top) * Math.min(10, v) / 10f;
                canvas.drawCircle(px[i], py, 2.6f, dot);
            }
        }
    }
}
