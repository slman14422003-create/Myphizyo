package com.ast2012a.clinicalmaster;

import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.core.content.FileProvider;

import com.google.android.material.appbar.MaterialToolbar;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class ResearchActivity extends BaseActivity {
    private static final int LOADING = 0;
    private static final int DONE = 1;
    private static final int FAILED = 2;
    private static final int EMPTY = 3;
    private static final String[] EXAMPLES = {
            "McKenzie method lumbar disc herniation",
            "Kinesio taping shoulder impingement",
            "TENS chronic low back pain"
    };

    private static final class Turn {
        int id;
        String query;
        volatile String english;
        int status = LOADING;
        int page = 1;
        boolean more;
        boolean loadingMore;
        boolean oaOnly;
        boolean recent;
        int sort;
        final List<ScholarClient.Ref> refs = new ArrayList<>();
    }

    private final ExecutorService io = Executors.newCachedThreadPool();
    private final List<Turn> turns = new ArrayList<>();
    private final Set<String> expanded = new HashSet<>();
    private final Set<String> downloading = new HashSet<>();
    private final Map<String, String> saved = new HashMap<>();
    private BranchList tree;
    private ScrollView scroll;
    private EditText input;
    private TreeKit.Cap chipOa;
    private TreeKit.Cap chipRecent;
    private TreeKit.Cap chipSort;
    private boolean oaOnly;
    private boolean recent;
    private int sort;
    private int nextId = 1;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        setContentView(R.layout.activity_research);
        ((MaterialToolbar) findViewById(R.id.toolbar)).setNavigationOnClickListener(v -> finish());
        tree = findViewById(R.id.res_tree);
        scroll = findViewById(R.id.res_scroll);
        input = findViewById(R.id.res_input);
        tree.setRoot(R.drawable.ic_sparkle, null);

        LinearLayout composer = findViewById(R.id.res_composer);
        composer.setBackground(TreeKit.pill(this, Ui.attr(this, R.attr.cmSurface1), Ui.attr(this, R.attr.cmPrimary), 1.5f));
        View send = TreeKit.disc(this, R.drawable.ic_arrow_up, TreeKit.dp(this, 44), true);
        send.setContentDescription(getString(R.string.res_send));
        send.setClickable(true);
        send.setOnClickListener(v -> send(input.getText().toString()));
        Ui.applyPressFeedback(send);
        composer.addView(send);
        input.setOnEditorActionListener((v, action, e) -> {
            if (action == EditorInfo.IME_ACTION_SEND) {
                send(input.getText().toString());
                return true;
            }
            return false;
        });
        buildFilters();
        render();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        io.shutdownNow();
    }

    private void buildFilters() {
        LinearLayout row = findViewById(R.id.res_filters);
        chipOa = chip(R.drawable.ic_check, getString(R.string.res_f_oa), () -> {
            oaOnly = !oaOnly;
            filtersChanged();
        });
        chipRecent = chip(R.drawable.ic_calendar, getString(R.string.res_f_recent), () -> {
            recent = !recent;
            filtersChanged();
        });
        chipSort = chip(R.drawable.ic_sliders, sortName(), () -> {
            sort = (sort + 1) % 3;
            filtersChanged();
        });
        TreeKit.Cap fresh = chip(R.drawable.ic_plus, getString(R.string.res_new_chat), () -> {
            turns.clear();
            expanded.clear();
            render();
        });
        for (TreeKit.Cap c : new TreeKit.Cap[]{chipOa, chipRecent, chipSort, fresh}) {
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
            lp.setMarginEnd(TreeKit.dp(this, 8));
            row.addView(c.view, lp);
        }
        styleChips();
    }

    private TreeKit.Cap chip(int icon, String text, Runnable action) {
        TreeKit.Cap c = TreeKit.capsule(this, TreeKit.LEAF, icon, text, null);
        c.title.setMaxLines(1);
        c.view.setMinimumHeight(TreeKit.dp(this, 40));
        c.view.setOnClickListener(v -> action.run());
        return c;
    }

    private void styleChip(TreeKit.Cap c, boolean on) {
        if (on) {
            c.view.setBackground(TreeKit.gradientPill(this));
            c.title.setTextColor(Ui.attr(this, R.attr.cmOnPrimary));
        } else {
            c.view.setBackground(TreeKit.pill(this, Ui.attr(this, R.attr.cmSurface1), Ui.attr(this, R.attr.cmStroke), 1f));
            c.title.setTextColor(Ui.attr(this, android.R.attr.textColorPrimary));
        }
    }

    private String sortName() {
        return getString(sort == ScholarClient.SORT_CITED ? R.string.res_sort_cit
                : sort == ScholarClient.SORT_NEWEST ? R.string.res_sort_new : R.string.res_sort_rel);
    }

    private void styleChips() {
        styleChip(chipOa, oaOnly);
        styleChip(chipRecent, recent);
        styleChip(chipSort, sort != 0);
        chipSort.title.setText(sortName());
    }

    private void filtersChanged() {
        styleChips();
        if (turns.isEmpty()) return;
        Turn t = turns.get(turns.size() - 1);
        t.oaOnly = oaOnly;
        t.recent = recent;
        t.sort = sort;
        t.refs.clear();
        t.page = 1;
        t.status = LOADING;
        render();
        search(t, 1);
    }

    private void send(String raw) {
        String q = raw == null ? "" : raw.trim();
        if (q.isEmpty()) return;
        input.setText("");
        InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null) imm.hideSoftInputFromWindow(input.getWindowToken(), 0);
        Turn t = new Turn();
        t.id = nextId++;
        t.query = q;
        t.oaOnly = oaOnly;
        t.recent = recent;
        t.sort = sort;
        turns.add(t);
        render();
        final String key = "q:" + t.id;
        scroll.postDelayed(() -> {
            int y = tree.topOf(key);
            if (y >= 0) scroll.smoothScrollTo(0, Math.max(0, y - TreeKit.dp(this, 8)));
        }, 200);
        search(t, 1);
    }

    private void search(Turn t, int page) {
        if (page > 1) t.loadingMore = true;
        final ScholarClient.Options o = new ScholarClient.Options();
        o.oaOnly = t.oaOnly;
        o.recent = t.recent;
        o.sort = t.sort;
        o.page = page;
        io.execute(() -> {
            if (t.english == null) {
                String q = t.query;
                String en = ScholarClient.needsTranslation(q) ? ScholarClient.toEnglish(q) : q;
                t.english = en;
                if (!en.equals(q)) runOnUiThread(this::render);
            }
            List<ScholarClient.Ref> found = null;
            boolean failed = false;
            try {
                found = ScholarClient.search(t.english, o);
            } catch (IOException e) {
                failed = true;
            }
            final List<ScholarClient.Ref> result = found;
            final boolean fail = failed;
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed() || !turns.contains(t)) return;
                t.loadingMore = false;
                if (fail) {
                    if (page == 1) t.status = FAILED;
                    else Toast.makeText(this, R.string.res_error, Toast.LENGTH_SHORT).show();
                } else {
                    Set<String> have = new HashSet<>();
                    for (ScholarClient.Ref r : t.refs) have.add(r.key);
                    int added = 0;
                    for (ScholarClient.Ref r : result) {
                        if (have.add(r.key)) {
                            t.refs.add(r);
                            added++;
                        }
                    }
                    t.page = page;
                    t.more = added > 0 && result.size() >= 5;
                    t.status = t.refs.isEmpty() ? EMPTY : DONE;
                }
                render();
            });
        });
    }

    private BranchList.Spec leaf(String key, String sig, int depth, int icon, String title, String sub, Runnable click) {
        return new BranchList.Spec(key, sig, depth, () -> {
            TreeKit.Cap cap = TreeKit.capsule(this, TreeKit.LEAF, icon, title, sub);
            cap.title.setMaxLines(4);
            if (click == null) {
                cap.view.setClickable(false);
            } else {
                cap.view.setOnClickListener(v -> tree.open(key, cap.view, click));
            }
            return cap.view;
        });
    }

    private void render() {
        List<BranchList.Spec> specs = new ArrayList<>();
        boolean busy = false;
        if (turns.isEmpty()) {
            specs.add(leaf("welcome", "welcome", 0, R.drawable.ic_sparkle, getString(R.string.res_welcome), null, null));
            for (int i = 0; i < EXAMPLES.length; i++) {
                final String ex = EXAMPLES[i];
                specs.add(leaf("ex:" + i, ex, 0, R.drawable.ic_search, ex, null, () -> send(ex)));
            }
        }
        for (Turn t : turns) {
            if (t.status == LOADING || t.loadingMore) busy = true;
            addTurn(specs, t);
        }
        tree.setBusy(busy);
        tree.submit(specs);
    }

    private void addTurn(List<BranchList.Spec> specs, Turn t) {
        final String qKey = "q:" + t.id;
        final String shown = t.english != null && !t.english.equals(t.query) ? getString(R.string.res_translated, t.english) : null;
        specs.add(new BranchList.Spec(qKey, t.query + "|" + shown, 0, () -> {
            TreeKit.Cap cap = TreeKit.capsule(this, TreeKit.FILLED, R.drawable.ic_search, t.query, shown);
            cap.title.setMaxLines(3);
            cap.sub.setTextColor(Ui.attr(this, R.attr.cmOnPrimary));
            cap.sub.setMaxLines(2);
            cap.view.setOnClickListener(v -> {
                input.setText(t.query);
                input.setSelection(t.query.length());
                input.requestFocus();
            });
            return cap.view;
        }));
        if (t.status == LOADING) {
            specs.add(leaf("l:" + t.id, "loading", 1, R.drawable.ic_refresh, getString(R.string.res_searching), null, null));
            return;
        }
        if (t.status == FAILED) {
            specs.add(leaf("e:" + t.id, "failed", 1, R.drawable.ic_alert, getString(R.string.res_error), null, () -> {
                t.status = LOADING;
                render();
                search(t, 1);
            }));
            return;
        }
        if (t.status == EMPTY) {
            specs.add(leaf("n:" + t.id, "none", 1, R.drawable.ic_info, getString(R.string.res_none), null, null));
            return;
        }
        for (ScholarClient.Ref r : t.refs) addRef(specs, t, r);
        if (t.more) {
            final boolean loading = t.loadingMore;
            specs.add(leaf("m:" + t.id, "more" + loading + t.refs.size(), 1, R.drawable.ic_plus,
                    getString(loading ? R.string.res_searching : R.string.res_more), null, () -> {
                        if (!t.loadingMore) {
                            search(t, t.page + 1);
                            render();
                        }
                    }));
        }
    }

    private String meta(ScholarClient.Ref r) {
        StringBuilder sb = new StringBuilder();
        for (String part : new String[]{r.authors, r.journal, r.year > 0 ? String.valueOf(r.year) : ""}) {
            if (part == null || part.isEmpty()) continue;
            if (sb.length() > 0) sb.append("  \u00B7  ");
            sb.append(part);
        }
        return sb.toString();
    }

    private void addRef(List<BranchList.Spec> specs, Turn t, ScholarClient.Ref r) {
        final String id = t.id + ":" + r.key;
        final boolean open = expanded.contains(id);
        final String file = saved.get(r.key);
        final boolean dl = downloading.contains(r.key);
        final String sub = meta(r);
        final boolean hasPdf = !r.pdfUrl.isEmpty() || file != null;
        specs.add(new BranchList.Spec("r:" + id, r.title + "|" + sub + "|" + open + "|" + file + "|" + dl + "|" + hasPdf, 1, () -> {
            TreeKit.Cap cap = TreeKit.capsule(this, TreeKit.LEAF, hasPdf ? R.drawable.ic_pdf : R.drawable.ic_book, r.title, sub);
            cap.title.setMaxLines(3);
            cap.sub.setMaxLines(2);
            if (dl) {
                TreeKit.addTrail(this, cap, R.drawable.ic_refresh, getString(R.string.res_pdf_saving), () -> {
                });
            } else if (hasPdf) {
                TreeKit.addTrail(this, cap, file != null ? R.drawable.ic_folder : R.drawable.ic_download,
                        getString(file != null ? R.string.res_pdf_open : R.string.res_pdf_get), () -> pdf(r));
            }
            TreeKit.addChevron(this, cap);
            cap.setOpen(open, false);
            cap.view.setOnClickListener(v -> {
                if (!expanded.remove(id)) expanded.add(id);
                render();
            });
            return cap.view;
        }));
        if (!open) return;
        specs.add(new BranchList.Spec("d:" + id, r.abstractText.length() + r.title, 2, () -> detail(r)));
        specs.add(new BranchList.Spec("a:" + id, "a" + hasPdf + file, 2, () -> actions(r)));
    }

    private View detail(ScholarClient.Ref r) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        int p = TreeKit.dp(this, 12);
        card.setPadding(p, p, p, p);
        android.graphics.drawable.GradientDrawable bg = new android.graphics.drawable.GradientDrawable();
        bg.setCornerRadius(TreeKit.dp(this, 18));
        bg.setColor(Ui.attr(this, R.attr.cmSurface1));
        bg.setStroke(TreeKit.dp(this, 1), Ui.attr(this, R.attr.cmStroke));
        card.setBackground(bg);
        List<String> parts = new ArrayList<>();
        if (r.oa) parts.add(getString(R.string.res_oa));
        if (r.cited > 0) parts.add(getString(R.string.res_cited, r.cited));
        if (!parts.isEmpty()) {
            TextView m = TreeKit.label(this, android.text.TextUtils.join("  \u00B7  ", parts), 12f, true, 2);
            m.setTextColor(Ui.attr(this, R.attr.cmPrimary));
            card.addView(m);
        }
        TextView body = TreeKit.label(this, r.abstractText.isEmpty() ? getString(R.string.res_no_abstract) : r.abstractText,
                13f, false, 14);
        body.setLineSpacing(0f, 1.15f);
        body.setTextColor(getColor(R.color.text_secondary));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = TreeKit.dp(this, parts.isEmpty() ? 0 : 6);
        card.addView(body, lp);
        return card;
    }

    private View actions(ScholarClient.Ref r) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        int s = TreeKit.dp(this, 44);
        List<View> items = new ArrayList<>();
        String file = saved.get(r.key);
        if (!r.pdfUrl.isEmpty() || file != null) {
            items.add(TreeKit.actionDisc(this, file != null ? R.drawable.ic_pdf : R.drawable.ic_download,
                    getString(file != null ? R.string.res_pdf_open : R.string.res_pdf_get), false, () -> pdf(r)));
        }
        items.add(TreeKit.actionDisc(this, R.drawable.ic_globe, getString(R.string.res_page), false, () -> page(r)));
        items.add(TreeKit.actionDisc(this, R.drawable.ic_copy_out, getString(R.string.res_cite), false, () -> cite(r)));
        for (View v : items) {
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(s, s);
            lp.setMarginEnd(TreeKit.dp(this, 10));
            row.addView(v, lp);
        }
        return row;
    }

    private void pdf(ScholarClient.Ref r) {
        String file = saved.get(r.key);
        if (file != null) {
            Intent i = new Intent(this, PdfViewerActivity.class);
            i.setAction(Intent.ACTION_VIEW);
            i.setData(FileProvider.getUriForFile(this, getPackageName() + ".fileprovider", LocalFileStore.file(this, file)));
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(PdfViewerActivity.internalOpen(i));
            Motion.forward(this);
            return;
        }
        if (r.pdfUrl.isEmpty()) {
            page(r);
            return;
        }
        if (!downloading.add(r.key)) return;
        Toast.makeText(this, R.string.res_pdf_saving, Toast.LENGTH_SHORT).show();
        render();
        io.execute(() -> {
            String name = null;
            try {
                name = ScholarClient.downloadPdf(getApplicationContext(), r.pdfUrl, r.title);
            } catch (IOException ignored) {
            }
            final String done = name;
            runOnUiThread(() -> {
                downloading.remove(r.key);
                if (isFinishing() || isDestroyed()) return;
                if (done != null) {
                    saved.put(r.key, done);
                    Toast.makeText(this, R.string.res_pdf_saved, Toast.LENGTH_SHORT).show();
                } else {
                    Toast.makeText(this, R.string.res_pdf_fail, Toast.LENGTH_LONG).show();
                    page(r);
                }
                render();
            });
        });
    }

    private void page(ScholarClient.Ref r) {
        if (r.pageUrl.isEmpty()) return;
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(r.pageUrl)));
        } catch (ActivityNotFoundException ignored) {
        }
    }

    private void cite(ScholarClient.Ref r) {
        ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm == null) return;
        cm.setPrimaryClip(ClipData.newPlainText("citation", ScholarClient.citation(r)));
        Toast.makeText(this, R.string.res_copied, Toast.LENGTH_SHORT).show();
    }

    @Override
    public void finish() {
        super.finish();
        Motion.back(this);
    }
}
