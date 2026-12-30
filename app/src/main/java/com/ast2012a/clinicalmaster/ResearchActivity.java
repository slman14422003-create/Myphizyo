package com.ast2012a.clinicalmaster;

import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.text.format.DateFormat;
import android.text.format.Formatter;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.core.content.FileProvider;

import com.google.android.material.appbar.MaterialToolbar;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class ResearchActivity extends BaseActivity {
    private static final int LOADING = 0;
    private static final int DONE = 1;
    private static final int FAILED = 2;
    private static final int EMPTY = 3;
    private static final int MODE_CHAT = 0;
    private static final int MODE_SAVED = 1;
    private static final int MODE_FILES = 2;
    private static final int STEP = 10;
    private static final String[] EXAMPLES = {
            "McKenzie method lumbar disc herniation",
            "Kinesio taping shoulder impingement",
            "TENS chronic low back pain"
    };

    private static final class Turn {
        int id;
        String query;
        volatile String english;
        boolean consentAsked;
        int status = LOADING;
        int shown;
        int nextPage = 1;
        boolean exhausted;
        boolean loadingMore;
        boolean oaOnly;
        boolean recent;
        int sort;
        int type;
        final List<ScholarClient.Ref> pool = new ArrayList<>();
    }

    private final ExecutorService io = Executors.newCachedThreadPool();
    private final List<Turn> turns = new ArrayList<>();
    private final Set<String> expanded = new HashSet<>();
    private final Set<String> downloading = new HashSet<>();
    private final Set<String> translating = new HashSet<>();
    private final Set<String> savedKeys = new HashSet<>();
    private final Map<String, String> translations = new HashMap<>();
    private final Map<String, String> fileByKey = new HashMap<>();
    private List<ScholarClient.Ref> savedList = new ArrayList<>();
    private List<ResearchStore.Download> downloadList = new ArrayList<>();
    private List<ResearchStore.Chat> chatList = new ArrayList<>();
    private ResearchStore.Chat chat = new ResearchStore.Chat();
    private BranchList tree;
    private ScrollView scroll;
    private EditText input;
    private View composer;
    private View filtersScroll;
    private final TreeKit.Cap[] tabs = new TreeKit.Cap[3];
    private TreeKit.Cap chipOa;
    private TreeKit.Cap chipRecent;
    private TreeKit.Cap chipSort;
    private TreeKit.Cap chipType;
    private int mode = MODE_CHAT;
    private boolean oaOnly;
    private boolean recent;
    private int sort;
    private int type;
    private int nextId = 1;
    private boolean historyOpen = true;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        setContentView(R.layout.activity_research);
        ((MaterialToolbar) findViewById(R.id.toolbar)).setNavigationOnClickListener(v -> finish());
        tree = findViewById(R.id.res_tree);
        scroll = findViewById(R.id.res_scroll);
        input = findViewById(R.id.res_input);
        composer = findViewById(R.id.res_composer);
        filtersScroll = findViewById(R.id.res_filters_scroll);
        tree.setRoot(R.drawable.ic_sparkle, null);

        composer.setBackground(TreeKit.pill(this, Ui.attr(this, R.attr.cmSurface1), Ui.attr(this, R.attr.cmPrimary), 1.5f));
        View send = TreeKit.disc(this, R.drawable.ic_arrow_up, TreeKit.dp(this, 44), true);
        send.setContentDescription(getString(R.string.res_send));
        send.setClickable(true);
        send.setOnClickListener(v -> send(input.getText().toString()));
        Ui.applyPressFeedback(send);
        ((LinearLayout) composer).addView(send);
        input.setOnEditorActionListener((v, action, e) -> {
            if (action == EditorInfo.IME_ACTION_SEND) {
                send(input.getText().toString());
                return true;
            }
            return false;
        });
        buildTabs();
        buildFilters();
        render();
        final Context app = getApplicationContext();
        io.execute(() -> {
            final List<ScholarClient.Ref> s = ResearchStore.saved(app);
            final List<ResearchStore.Download> d = ResearchStore.downloads(app);
            final List<ResearchStore.Chat> c = ResearchStore.chats(app);
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                applySaved(s);
                applyDownloads(d);
                chatList = c;
                updateTabs();
                render();
            });
        });
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        io.shutdownNow();
    }

    private void applySaved(List<ScholarClient.Ref> s) {
        savedList = s;
        savedKeys.clear();
        for (ScholarClient.Ref r : s) savedKeys.add(r.key);
    }

    private void applyDownloads(List<ResearchStore.Download> d) {
        downloadList = d;
        fileByKey.clear();
        for (ResearchStore.Download x : d) fileByKey.put(x.key, x.file);
    }

    private void buildTabs() {
        LinearLayout row = findViewById(R.id.res_tabs);
        View lead = TreeKit.disc(this, R.drawable.ic_sparkle, TreeKit.dp(this, 38), true);
        row.addView(lead);
        View link = new View(this);
        link.setBackgroundColor((Ui.attr(this, R.attr.cmPrimary) & 0x00FFFFFF) | 0x66000000);
        LinearLayout.LayoutParams ll = new LinearLayout.LayoutParams(TreeKit.dp(this, 10), TreeKit.dp(this, 2));
        row.addView(link, ll);
        int[] icons = {R.drawable.ic_message_circle, R.drawable.ic_star_filled, R.drawable.ic_pdf};
        int[] names = {R.string.res_tab_chat, R.string.res_tab_saved, R.string.res_tab_files};
        for (int i = 0; i < 3; i++) {
            final int m = i;
            TreeKit.Cap c = TreeKit.capsule(this, TreeKit.LEAF, 0, getString(names[i]), null);
            c.title.setMaxLines(1);
            c.title.setTextAlignment(View.TEXT_ALIGNMENT_CENTER);
            c.view.setMinimumHeight(TreeKit.dp(this, 40));
            c.view.setPadding(TreeKit.dp(this, 10), 0, TreeKit.dp(this, 10), 0);
            c.view.setOnClickListener(v -> setMode(m));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1f);
            lp.setMarginStart(TreeKit.dp(this, 6));
            row.addView(c.view, lp);
            tabs[i] = c;
        }
        updateTabs();
    }

    private void updateTabs() {
        int[] names = {R.string.res_tab_chat, R.string.res_tab_saved, R.string.res_tab_files};
        int[] counts = {-1, savedList.size(), downloadList.size()};
        for (int i = 0; i < 3; i++) {
            String t = getString(names[i]);
            if (counts[i] > 0) t += " (" + counts[i] + ")";
            tabs[i].title.setText(t);
            styleChip(tabs[i], mode == i);
        }
    }

    private void setMode(int m) {
        if (mode == m) return;
        mode = m;
        updateTabs();
        int vis = m == MODE_CHAT ? View.VISIBLE : View.GONE;
        composer.setVisibility(vis);
        filtersScroll.setVisibility(vis);
        scroll.scrollTo(0, 0);
        render();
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
            sort = (sort + 1) % ScholarClient.SORT_COUNT;
            filtersChanged();
        });
        chipType = chip(R.drawable.ic_shield, typeName(), () -> {
            type = (type + 1) % ScholarClient.TYPE_COUNT;
            filtersChanged();
        });
        TreeKit.Cap fresh = chip(R.drawable.ic_plus, getString(R.string.res_new_chat), this::newChat);
        for (TreeKit.Cap c : new TreeKit.Cap[]{chipOa, chipRecent, chipSort, chipType, fresh}) {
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
        int[] s = {R.string.res_sort_rel, R.string.res_sort_cit, R.string.res_sort_new, R.string.res_sort_pdf};
        return getString(s[sort]);
    }

    private String typeName() {
        int[] s = {R.string.res_type_any, R.string.res_type_syn, R.string.res_type_rct, R.string.res_type_guide};
        return getString(s[type]);
    }

    private void styleChips() {
        styleChip(chipOa, oaOnly);
        styleChip(chipRecent, recent);
        styleChip(chipSort, sort != 0);
        styleChip(chipType, type != 0);
        chipSort.title.setText(sortName());
        chipType.title.setText(typeName());
    }

    private void filtersChanged() {
        styleChips();
        if (turns.isEmpty()) return;
        Turn t = turns.get(turns.size() - 1);
        t.oaOnly = oaOnly;
        t.recent = recent;
        t.sort = sort;
        t.type = type;
        t.pool.clear();
        t.shown = 0;
        t.nextPage = 1;
        t.exhausted = false;
        t.loadingMore = false;
        t.status = LOADING;
        render();
        run(t, true);
    }

    private void newChat() {
        persist();
        turns.clear();
        expanded.clear();
        chat = new ResearchStore.Chat();
        refreshChats();
        render();
    }

    private void refreshChats() {
        final Context app = getApplicationContext();
        io.execute(() -> {
            final List<ResearchStore.Chat> c = ResearchStore.chats(app);
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                chatList = c;
                if (mode == MODE_CHAT && turns.isEmpty()) render();
            });
        });
    }

    private void persist() {
        if (turns.isEmpty()) return;
        final ResearchStore.Chat c = chat;
        c.title = turns.get(0).query;
        c.turns.clear();
        for (Turn t : turns) {
            ResearchStore.SavedTurn st = new ResearchStore.SavedTurn();
            st.query = t.query;
            st.english = t.english == null ? "" : t.english;
            st.oa = t.oaOnly;
            st.recent = t.recent;
            st.sort = t.sort;
            st.type = t.type;
            st.page = t.nextPage;
            st.shown = t.shown;
            st.refs.addAll(t.pool);
            c.turns.add(st);
        }
        final Context app = getApplicationContext();
        io.execute(() -> ResearchStore.saveChat(app, c));
    }

    private void loadChat(ResearchStore.Chat c) {
        turns.clear();
        expanded.clear();
        chat = c;
        for (ResearchStore.SavedTurn st : c.turns) {
            Turn t = new Turn();
            t.id = nextId++;
            t.query = st.query;
            t.english = st.english.isEmpty() ? st.query : st.english;
            t.oaOnly = st.oa;
            t.recent = st.recent;
            t.sort = st.sort;
            t.type = st.type;
            t.pool.addAll(st.refs);
            t.shown = Math.min(Math.max(st.shown, STEP), t.pool.size());
            t.nextPage = Math.max(1, st.page);
            t.status = t.pool.isEmpty() ? EMPTY : DONE;
            turns.add(t);
        }
        render();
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
        t.type = type;
        turns.add(t);
        render();
        final String key = "q:" + t.id;
        scroll.postDelayed(() -> {
            int y = tree.topOf(key);
            if (y >= 0) scroll.smoothScrollTo(0, Math.max(0, y - TreeKit.dp(this, 8)));
        }, 200);
        run(t, true);
    }

    private void run(final Turn t, final boolean first) {
        if (t.english == null && !t.consentAsked && ScholarClient.needsTranslation(t.query)) {
            t.consentAsked = true;
            OnlineConsent.ensure(this, () -> run(t, first));
            return;
        }
        if (PrivacyGuard.blocks(t.query)) {
            turns.remove(t);
            render();
            return;
        }
        final ScholarClient.Options o = new ScholarClient.Options();
        o.oaOnly = t.oaOnly;
        o.recent = t.recent;
        o.sort = t.sort;
        o.type = t.type;
        o.page = t.nextPage;
        io.execute(() -> {
            if (t.english == null) {
                String q = t.query;
                String en = OnlineConsent.granted(this) && ScholarClient.needsTranslation(q)
                        ? ScholarClient.toEnglish(q) : q;
                t.english = en;
                if (!en.equals(q)) runOnUiThread(this::render);
            }
            List<ScholarClient.Ref> found = null;
            boolean failed = false;
            try {
                found = ScholarClient.fetch(t.english, o);
            } catch (IOException e) {
                failed = true;
            }
            final List<ScholarClient.Ref> result = found;
            final boolean fail = failed;
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed() || !turns.contains(t)) return;
                t.loadingMore = false;
                if (fail) {
                    if (first) t.status = FAILED;
                    else Toast.makeText(this, R.string.res_error, Toast.LENGTH_SHORT).show();
                } else {
                    Set<String> have = new HashSet<>();
                    for (ScholarClient.Ref r : t.pool) have.add(r.key);
                    int added = 0;
                    for (ScholarClient.Ref r : result) {
                        if (have.add(r.key)) {
                            t.pool.add(r);
                            added++;
                        }
                    }
                    t.nextPage += ScholarClient.PAGES_PER_FETCH;
                    if (added == 0) t.exhausted = true;
                    if (first) t.shown = Math.min(STEP, t.pool.size());
                    else t.shown = Math.min(t.pool.size(), t.shown + STEP);
                    t.status = t.pool.isEmpty() ? EMPTY : DONE;
                    persist();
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
        if (mode == MODE_CHAT) {
            if (turns.isEmpty()) {
                specs.add(leaf("welcome", "welcome", 0, R.drawable.ic_sparkle, getString(R.string.res_welcome), null, null));
                addHistory(specs);
                for (int i = 0; i < EXAMPLES.length; i++) {
                    final String ex = EXAMPLES[i];
                    specs.add(leaf("ex:" + i, ex, 0, R.drawable.ic_search, ex, null, () -> send(ex)));
                }
            }
            for (Turn t : turns) {
                if (t.status == LOADING || t.loadingMore) busy = true;
                addTurn(specs, t);
            }
        } else if (mode == MODE_SAVED) {
            addSaved(specs);
        } else {
            addFiles(specs);
        }
        for (String k : downloading) busy = busy || !k.isEmpty();
        tree.setBusy(busy);
        tree.submit(specs);
    }

    private void addHistory(List<BranchList.Spec> specs) {
        if (chatList.isEmpty()) return;
        final boolean open = historyOpen;
        specs.add(new BranchList.Spec("history", "history" + chatList.size(), 0, () -> {
            TreeKit.Cap cap = TreeKit.capsule(this, TreeKit.GROUP, R.drawable.ic_history, getString(R.string.res_history), null);
            TreeKit.addCount(this, cap, chatList.size());
            TreeKit.addChevron(this, cap);
            cap.setOpen(open, false);
            cap.view.setTag(open);
            cap.view.setOnClickListener(v -> {
                boolean now = !Boolean.TRUE.equals(cap.view.getTag());
                cap.view.setTag(now);
                cap.setOpen(now, true);
                historyOpen = now;
                render();
            });
            return cap.view;
        }));
        if (!open) return;
        for (final ResearchStore.Chat c : chatList) {
            final String key = "h:" + c.id;
            final String sub = DateFormat.getMediumDateFormat(this).format(new Date(c.updated)) + "  \u00B7  "
                    + getString(R.string.res_history_sub, c.turns.size());
            specs.add(new BranchList.Spec(key, c.title + "|" + sub, 1, () -> {
                TreeKit.Cap cap = TreeKit.capsule(this, TreeKit.LEAF, R.drawable.ic_message_circle, c.title, sub);
                TreeKit.addTrail(this, cap, R.drawable.ic_trash, getString(R.string.notes_delete), () -> {
                    chatList.remove(c);
                    final Context app = getApplicationContext();
                    io.execute(() -> ResearchStore.deleteChat(app, c.id));
                    render();
                });
                cap.view.setOnClickListener(v -> tree.open(key, cap.view, () -> loadChat(c)));
                return cap.view;
            }));
        }
    }

    private void addTurn(List<BranchList.Spec> specs, final Turn t) {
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
                run(t, true);
            }));
            return;
        }
        if (t.status == EMPTY) {
            specs.add(leaf("n:" + t.id, "none", 1, R.drawable.ic_info, getString(R.string.res_none), null, null));
            return;
        }
        int pdfs = 0;
        for (ScholarClient.Ref r : t.pool) if (!r.pdfUrl.isEmpty()) pdfs++;
        final String summary = getString(R.string.res_summary, t.pool.size(), pdfs);
        specs.add(leaf("s:" + t.id, summary, 1, R.drawable.ic_info, summary, null, null));
        for (int i = 0; i < t.shown && i < t.pool.size(); i++) addRef(specs, "t" + t.id, t.pool.get(i), 1);
        if (t.shown < t.pool.size() || !t.exhausted) {
            final boolean loading = t.loadingMore;
            final int left = t.pool.size() - t.shown;
            String label = loading ? getString(R.string.res_searching)
                    : left > 0 ? getString(R.string.res_more_n, left) : getString(R.string.res_more);
            specs.add(leaf("m:" + t.id, "more" + loading + t.shown + t.pool.size(), 1, R.drawable.ic_plus, label, null, () -> {
                if (t.shown < t.pool.size()) {
                    t.shown = Math.min(t.pool.size(), t.shown + STEP);
                    render();
                } else if (!t.exhausted && !t.loadingMore) {
                    t.loadingMore = true;
                    render();
                    run(t, false);
                }
            }));
        }
    }

    private void addSaved(List<BranchList.Spec> specs) {
        if (savedList.isEmpty()) {
            specs.add(leaf("sv:empty", "empty", 0, R.drawable.ic_star_stroke, getString(R.string.res_saved_empty), null, null));
            return;
        }
        specs.add(leaf("sv:copy", "copy" + savedList.size(), 0, R.drawable.ic_copy_out, getString(R.string.res_copy_all), null, () -> {
            copy(citations(savedList));
            Toast.makeText(this, R.string.res_copied, Toast.LENGTH_SHORT).show();
        }));
        specs.add(leaf("sv:share", "share" + savedList.size(), 0, R.drawable.ic_share_out, getString(R.string.res_share_list), null,
                () -> shareText(citations(savedList))));
        for (ScholarClient.Ref r : savedList) addRef(specs, "s", r, 0);
    }

    private void addFiles(List<BranchList.Spec> specs) {
        if (downloadList.isEmpty()) {
            specs.add(leaf("f:empty", "empty", 0, R.drawable.ic_pdf, getString(R.string.res_files_empty), null, null));
        }
        for (final ResearchStore.Download d : downloadList) {
            final String key = "f:" + d.file;
            final boolean open = expanded.contains(key);
            final java.io.File f = LocalFileStore.file(this, d.file);
            final String sub = Formatter.formatShortFileSize(this, f.length()) + "  \u00B7  "
                    + DateFormat.getMediumDateFormat(this).format(new Date(d.ts));
            specs.add(new BranchList.Spec(key, d.title + "|" + sub + "|" + open, 0, () -> {
                TreeKit.Cap cap = TreeKit.capsule(this, TreeKit.LEAF, R.drawable.ic_pdf, d.title, sub);
                cap.title.setMaxLines(3);
                TreeKit.addMore(this, cap, () -> {
                    if (!expanded.remove(key)) expanded.add(key);
                    render();
                });
                cap.view.setOnClickListener(v -> tree.open(key, cap.view, () -> openFile(d.file)));
                return cap.view;
            }));
            if (open) {
                specs.add(new BranchList.Spec("fa:" + d.file, "fa", 1, () -> fileActions(d)));
            }
        }
        specs.add(leaf("f:all", "all", 0, R.drawable.ic_folder, getString(R.string.res_open_files), null,
                () -> startActivity(new Intent(this, LocalFilesActivity.class))));
    }

    private View fileActions(final ResearchStore.Download d) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        int s = TreeKit.dp(this, 44);
        List<View> items = new ArrayList<>();
        items.add(TreeKit.actionDisc(this, R.drawable.ic_pdf, getString(R.string.res_pdf_open), false, () -> openFile(d.file)));
        items.add(TreeKit.actionDisc(this, R.drawable.ic_share_out, getString(R.string.res_share), false, () -> shareFile(d.file)));
        items.add(TreeKit.actionDisc(this, R.drawable.ic_trash, getString(R.string.notes_delete), true, () -> {
            final Context app = getApplicationContext();
            downloadList.remove(d);
            fileByKey.remove(d.key);
            updateTabs();
            io.execute(() -> ResearchStore.removeDownload(app, d.file));
            render();
        }));
        for (View v : items) {
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(s, s);
            lp.setMarginEnd(TreeKit.dp(this, 10));
            row.addView(v, lp);
        }
        return row;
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

    private String typeLabel(String t) {
        switch (t) {
            case "SR":
                return getString(R.string.res_t_sr);
            case "MA":
                return getString(R.string.res_t_ma);
            case "RCT":
                return getString(R.string.res_t_rct);
            case "GUIDE":
                return getString(R.string.res_t_guide);
            case "TRIAL":
                return getString(R.string.res_t_trial);
            case "REVIEW":
                return getString(R.string.res_t_review);
            case "PRE":
                return getString(R.string.res_t_pre);
            case "CASE":
                return getString(R.string.res_t_case);
            default:
                return "";
        }
    }

    private List<String> badges(ScholarClient.Ref r) {
        List<String> parts = new ArrayList<>();
        String t = typeLabel(r.type);
        if (!t.isEmpty()) parts.add(t);
        if (!r.pmid.isEmpty()) parts.add("PubMed");
        if (r.oa) parts.add(getString(R.string.res_oa));
        if (r.cited > 0) parts.add(getString(R.string.res_cited, r.cited));
        return parts;
    }

    private void addRef(List<BranchList.Spec> specs, String scope, final ScholarClient.Ref r, int depth) {
        final String id = scope + ":" + r.key;
        final boolean open = expanded.contains(id);
        final String file = fileByKey.get(r.key);
        final boolean dl = downloading.contains(r.key);
        final boolean star = savedKeys.contains(r.key);
        final boolean hasPdf = !r.pdfUrl.isEmpty() || file != null;
        String tags = android.text.TextUtils.join("  \u00B7  ", badges(r));
        String m = meta(r);
        final String sub = tags.isEmpty() ? m : (m.isEmpty() ? tags : m + "\n" + tags);
        specs.add(new BranchList.Spec("r:" + id, r.title + "|" + sub + "|" + open + "|" + file + "|" + dl + "|" + hasPdf + "|" + star,
                depth, () -> {
                    TreeKit.Cap cap = TreeKit.capsule(this, TreeKit.LEAF, hasPdf ? R.drawable.ic_pdf : R.drawable.ic_book, r.title, sub);
                    cap.title.setMaxLines(3);
                    cap.sub.setMaxLines(3);
                    TreeKit.addTrail(this, cap, star ? R.drawable.ic_star_filled : R.drawable.ic_star_stroke,
                            getString(star ? R.string.res_unsave : R.string.res_save), () -> toggleSave(r));
                    if (dl) {
                        TreeKit.addTrail(this, cap, R.drawable.ic_refresh, getString(R.string.res_pdf_saving), () -> {
                        });
                    } else if (hasPdf) {
                        TreeKit.addTrail(this, cap, file != null ? R.drawable.ic_folder : R.drawable.ic_download,
                                getString(file != null ? R.string.res_pdf_open : R.string.res_pdf_get), () -> pdf(r));
                    }
                    cap.view.setOnClickListener(v -> {
                        if (!expanded.remove(id)) expanded.add(id);
                        render();
                    });
                    return cap.view;
                }));
        if (!open) return;
        final String tr = translations.get(r.key);
        final boolean busyTr = translating.contains(r.key);
        specs.add(new BranchList.Spec("d:" + id, r.title + r.abstractText.length() + (tr == null ? 0 : tr.length()) + busyTr + r.note,
                depth + 1, () -> detail(r, tr, busyTr)));
        specs.add(new BranchList.Spec("a:" + id, "a" + hasPdf + file + star + (tr != null), depth + 1,
                () -> actions(r, scope.equals("s"))));
    }

    private View detail(ScholarClient.Ref r, String translated, boolean busy) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        int p = TreeKit.dp(this, 12);
        card.setPadding(p, p, p, p);
        android.graphics.drawable.GradientDrawable bg = new android.graphics.drawable.GradientDrawable();
        bg.setCornerRadius(TreeKit.dp(this, 18));
        bg.setColor(Ui.attr(this, R.attr.cmSurface1));
        bg.setStroke(TreeKit.dp(this, 1), Ui.attr(this, R.attr.cmStroke));
        card.setBackground(bg);
        String shown = translated != null ? translated : r.abstractText;
        TextView body = TreeKit.label(this, busy ? getString(R.string.res_translating)
                : shown.isEmpty() ? getString(R.string.res_no_abstract) : shown, 13f, false, 16);
        body.setLineSpacing(0f, 1.15f);
        body.setTextColor(getColor(R.color.text_secondary));
        if (translated != null) {
            TextView label = TreeKit.label(this, getString(R.string.res_translated_label), 12f, true, 1);
            label.setTextColor(Ui.attr(this, R.attr.cmPrimary));
            card.addView(label);
        }
        card.addView(body, new LinearLayout.LayoutParams(-1, -2));
        if (!r.note.isEmpty()) {
            TextView note = TreeKit.label(this, getString(R.string.res_note) + ": " + r.note, 13f, true, 6);
            note.setTextColor(Ui.attr(this, R.attr.cmPrimary));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
            lp.topMargin = TreeKit.dp(this, 8);
            card.addView(note, lp);
        }
        return card;
    }

    private View actions(final ScholarClient.Ref r, boolean saved) {
        HorizontalScrollView hs = new HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        hs.setOverScrollMode(View.OVER_SCROLL_NEVER);
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        hs.addView(row);
        int s = TreeKit.dp(this, 42);
        List<View> items = new ArrayList<>();
        String file = fileByKey.get(r.key);
        if (!r.pdfUrl.isEmpty() || file != null) {
            items.add(TreeKit.actionDisc(this, file != null ? R.drawable.ic_pdf : R.drawable.ic_download,
                    getString(file != null ? R.string.res_pdf_open : R.string.res_pdf_get), false, () -> pdf(r)));
        }
        items.add(TreeKit.actionDisc(this, R.drawable.ic_globe, getString(R.string.res_page), false, () -> page(r)));
        items.add(TreeKit.actionDisc(this, R.drawable.ic_rotate, getString(R.string.res_translate), false, () -> translate(r)));
        items.add(TreeKit.actionDisc(this, R.drawable.ic_copy_out, getString(R.string.res_cite), false, () -> cite(r)));
        if (saved) {
            items.add(TreeKit.actionDisc(this, R.drawable.ic_edit, getString(R.string.res_note), false, () -> editNote(r)));
        }
        for (View v : items) {
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(s, s);
            lp.setMarginEnd(TreeKit.dp(this, 8));
            row.addView(v, lp);
        }
        return hs;
    }

    private void toggleSave(final ScholarClient.Ref r) {
        final Context app = getApplicationContext();
        if (savedKeys.remove(r.key)) {
            for (int i = savedList.size() - 1; i >= 0; i--) if (savedList.get(i).key.equals(r.key)) savedList.remove(i);
            io.execute(() -> ResearchStore.unsave(app, r.key));
        } else {
            savedKeys.add(r.key);
            r.savedAt = System.currentTimeMillis();
            savedList.add(0, r);
            io.execute(() -> ResearchStore.save(app, r));
            Toast.makeText(this, R.string.res_saved_toast, Toast.LENGTH_SHORT).show();
        }
        updateTabs();
        render();
    }

    private void editNote(final ScholarClient.Ref r) {
        PatientDialogs.showTextInput(this, getString(R.string.res_note), getString(R.string.res_note_hint), "", r.note, text -> {
            r.note = text.trim();
            final Context app = getApplicationContext();
            io.execute(() -> ResearchStore.setNote(app, r.key, r.note));
            render();
        });
    }

    private String langCode() {
        String l = getResources().getConfiguration().getLocales().get(0).getLanguage().toLowerCase(Locale.ROOT);
        return "en".equals(l) ? "ar" : l;
    }

    private void translate(final ScholarClient.Ref r) {
        if (translations.remove(r.key) != null) {
            render();
            return;
        }
        if (r.abstractText.isEmpty()) {
            Toast.makeText(this, R.string.res_no_abstract, Toast.LENGTH_SHORT).show();
            return;
        }
        OnlineConsent.ensure(this, () -> {
            if (OnlineConsent.granted(this)) startTranslation(r);
            else Toast.makeText(this, R.string.res_translate_fail, Toast.LENGTH_SHORT).show();
        });
    }

    private void startTranslation(final ScholarClient.Ref r) {
        if (!translating.add(r.key)) return;
        render();
        final String lang = langCode();
        io.execute(() -> {
            final String out = ScholarClient.translate(r.abstractText, lang);
            runOnUiThread(() -> {
                translating.remove(r.key);
                if (isFinishing() || isDestroyed()) return;
                if (out.isEmpty()) Toast.makeText(this, R.string.res_translate_fail, Toast.LENGTH_SHORT).show();
                else translations.put(r.key, out);
                render();
            });
        });
    }

    private void openFile(String file) {
        java.io.File f = LocalFileStore.file(this, file);
        if (!f.isFile()) {
            Toast.makeText(this, R.string.shelf_missing, Toast.LENGTH_SHORT).show();
            return;
        }
        Intent i = new Intent(this, PdfViewerActivity.class);
        i.setAction(Intent.ACTION_VIEW);
        i.setData(FileProvider.getUriForFile(this, getPackageName() + ".fileprovider", f));
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        startActivity(PdfViewerActivity.internalOpen(i));
        Motion.forward(this);
    }

    private void shareFile(String file) {
        java.io.File f = LocalFileStore.file(this, file);
        if (!f.isFile()) return;
        Intent send = new Intent(Intent.ACTION_SEND);
        send.setType("application/pdf");
        send.putExtra(Intent.EXTRA_STREAM, FileProvider.getUriForFile(this, getPackageName() + ".fileprovider", f));
        send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        startActivity(Intent.createChooser(send, getString(R.string.res_share)));
    }

    private void pdf(final ScholarClient.Ref r) {
        String file = fileByKey.get(r.key);
        if (file != null && LocalFileStore.file(this, file).isFile()) {
            openFile(file);
            return;
        }
        if (r.pdfUrl.isEmpty()) {
            page(r);
            return;
        }
        if (!downloading.add(r.key)) return;
        Toast.makeText(this, R.string.res_pdf_saving, Toast.LENGTH_SHORT).show();
        render();
        final Context app = getApplicationContext();
        io.execute(() -> {
            String name = null;
            try {
                name = ScholarClient.downloadPdf(app, r.pdfUrl, r.title);
                ResearchStore.addDownload(app, name, r.title, r.key);
            } catch (IOException ignored) {
                name = null;
            }
            final String done = name;
            final List<ResearchStore.Download> list = done == null ? null : ResearchStore.downloads(app);
            runOnUiThread(() -> {
                downloading.remove(r.key);
                if (isFinishing() || isDestroyed()) return;
                if (done != null) {
                    applyDownloads(list);
                    updateTabs();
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
        String url = ScholarClient.safeUrl(r.pageUrl);
        if (url == null) return;
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)).addCategory(Intent.CATEGORY_BROWSABLE));
        } catch (ActivityNotFoundException ignored) {
        }
    }

    private void cite(ScholarClient.Ref r) {
        copy(ScholarClient.citation(r));
        Toast.makeText(this, R.string.res_copied, Toast.LENGTH_SHORT).show();
    }

    private void copy(String text) {
        ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("citation", text));
    }

    private String citations(List<ScholarClient.Ref> list) {
        StringBuilder sb = new StringBuilder();
        int n = 1;
        for (ScholarClient.Ref r : list) {
            sb.append(n++).append(". ").append(ScholarClient.citation(r)).append("\n\n");
        }
        return sb.toString().trim();
    }

    private void shareText(String text) {
        Intent send = new Intent(Intent.ACTION_SEND);
        send.setType("text/plain");
        send.putExtra(Intent.EXTRA_TEXT, text);
        startActivity(Intent.createChooser(send, getString(R.string.res_share_list)));
    }

    @Override
    public void finish() {
        super.finish();
        Motion.back(this);
    }
}
