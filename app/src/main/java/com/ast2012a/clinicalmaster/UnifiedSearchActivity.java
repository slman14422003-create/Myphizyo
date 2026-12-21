package com.ast2012a.clinicalmaster;

import android.content.Context;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;

import com.google.android.material.appbar.MaterialToolbar;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

public class UnifiedSearchActivity extends BaseActivity {
    static final String EXTRA_QUERY = "query";
    private static final String STATE_FILTER = "filter";
    private static final int PREVIEW = 5;
    private static final int FULL = 200;
    private static final long DEBOUNCE_MS = 250;
    private static final long REFRESH_MS = 900;

    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final AtomicInteger token = new AtomicInteger();
    private final List<List<UnifiedSearch.Result>> groups = new ArrayList<>();
    private List<UnifiedSearch.Result> quickResults = new ArrayList<>();
    private List<UnifiedSearch.Result> pageResults = new ArrayList<>();
    private int filter = -1;
    private boolean searched;
    private EditText search;
    private BookRows adapter;
    private TextView status;
    private TextView empty;
    private final Runnable runner = this::run;

    private final SearchIndex.Listener indexListener = new SearchIndex.Listener() {
        @Override
        public void onProgress(int done, int total) {
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                status.setVisibility(View.VISIBLE);
                status.setText(getString(R.string.usearch_index_progress, done + 1, total));
            });
        }

        @Override
        public void onDocReady() {
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                if (search.getText().toString().trim().length() >= 2) schedule(REFRESH_MS);
            });
        }

        @Override
        public void onFinished() {
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                refreshStatus();
            });
        }
    };

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        setContentView(R.layout.activity_book_list);
        ((MaterialToolbar) findViewById(R.id.toolbar)).setNavigationOnClickListener(v -> finish());
        ((TextView) findViewById(R.id.book_list_title)).setText(R.string.usearch_title);
        search = findViewById(R.id.book_search);
        search.setVisibility(View.VISIBLE);
        search.setHint(R.string.usearch_hint);
        status = findViewById(R.id.book_status);
        empty = findViewById(R.id.book_empty);
        Button synonyms = findViewById(R.id.book_add);
        synonyms.setText(R.string.usearch_synonyms);
        synonyms.setOnClickListener(v -> SynonymsUi.show(this, this::schedule));
        Button reindex = findViewById(R.id.book_shelves);
        reindex.setText(R.string.usearch_reindex);
        reindex.setOnClickListener(v -> {
            SearchIndex.rebuildAll(getApplicationContext());
            status.setVisibility(View.VISIBLE);
            status.setText(R.string.usearch_index_starting);
        });
        adapter = new BookRows(this);
        ListView list = findViewById(R.id.book_list);
        list.setAdapter(adapter);
        list.setEmptyView(empty);
        for (int i = 0; i < UnifiedSearch.TYPES; i++) groups.add(new ArrayList<>());
        if (state != null) {
            filter = state.getInt(STATE_FILTER, -1);
        } else {
            String query = getIntent().getStringExtra(EXTRA_QUERY);
            if (query != null) {
                search.setText(query);
                search.setSelection(query.length());
            }
        }
        search.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            public void onTextChanged(CharSequence s, int a, int b, int c) { }
            public void afterTextChanged(Editable s) {
                filter = -1;
                schedule(DEBOUNCE_MS);
            }
        });
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putInt(STATE_FILTER, filter);
    }

    @Override
    protected void onStart() {
        super.onStart();
        SearchIndex.setListener(indexListener);
        SearchIndex.ensure(getApplicationContext());
        refreshStatus();
    }

    @Override
    protected void onResume() {
        super.onResume();
        schedule(0);
    }

    @Override
    protected void onStop() {
        super.onStop();
        SearchIndex.setListener(null);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        handler.removeCallbacks(runner);
        token.incrementAndGet();
        executor.shutdownNow();
    }

    private void schedule() {
        schedule(0);
    }

    private void schedule(long delay) {
        handler.removeCallbacks(runner);
        handler.postDelayed(runner, delay);
    }

    private void refreshStatus() {
        final Context app = getApplicationContext();
        if (executor.isShutdown()) return;
        executor.execute(() -> {
            final int[] s = SearchIndex.stats(app);
            final boolean busy = SearchIndex.busy();
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                if (busy) return;
                if (s[0] == 0) {
                    status.setVisibility(View.GONE);
                    return;
                }
                String text = getString(R.string.usearch_index_ready, s[1], s[0]);
                if (s[2] > 0) text += "  \u2022  " + getString(R.string.usearch_index_empty, s[2]);
                status.setText(text);
                status.setVisibility(View.VISIBLE);
            });
        });
    }

    private void run() {
        final String raw = search.getText().toString();
        final int mine = token.incrementAndGet();
        final Context app = getApplicationContext();
        if (raw.trim().length() < 2) {
            searched = false;
            quickResults = new ArrayList<>();
            pageResults = new ArrayList<>();
            render();
            return;
        }
        searched = true;
        if (executor.isShutdown()) return;
        executor.execute(() -> {
            UnifiedSearch.Query q = UnifiedSearch.Query.of(app, raw);
            if (q == null) return;
            final List<UnifiedSearch.Result> quick = UnifiedSearch.quick(app, q, true);
            if (token.get() != mine) return;
            runOnUiThread(() -> {
                if (token.get() != mine || isFinishing() || isDestroyed()) return;
                quickResults = quick;
                render();
            });
            final List<UnifiedSearch.Result> pages = UnifiedSearch.pages(app, q, token, mine);
            if (pages == null || token.get() != mine) return;
            runOnUiThread(() -> {
                if (token.get() != mine || isFinishing() || isDestroyed()) return;
                pageResults = pages;
                render();
            });
        });
    }

    private String label(int type) {
        switch (type) {
            case UnifiedSearch.BOOK:
                return getString(R.string.usearch_books);
            case UnifiedSearch.FILE:
                return getString(R.string.usearch_files);
            case UnifiedSearch.PAGE:
                return getString(R.string.usearch_pages);
            case UnifiedSearch.INDEX:
                return getString(R.string.usearch_index);
            case UnifiedSearch.NOTE:
                return getString(R.string.usearch_notes);
            case UnifiedSearch.CLIP:
                return getString(R.string.usearch_clips);
            case UnifiedSearch.PATIENT:
                return getString(R.string.usearch_patients);
            case UnifiedSearch.PROTOCOL:
                return getString(R.string.usearch_protocols);
            default:
                return getString(R.string.usearch_programs);
        }
    }

    private void chip(LinearLayout box, String text, int value) {
        TextView chip = new TextView(this, null, 0, R.style.Phizyo_Chip);
        chip.setText(text);
        boolean on = filter == value;
        chip.setSelected(on);
        if (on) {
            chip.setTextColor(Ui.attr(this, R.attr.cmPrimary));
            chip.setTypeface(null, android.graphics.Typeface.BOLD);
        }
        chip.setOnClickListener(v -> {
            filter = value;
            render();
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
        lp.setMarginEnd(Ui.dp(this, 8));
        box.addView(chip, lp);
    }

    private BookRows.Row header(String title) {
        BookRows.Row row = new BookRows.Row();
        row.title = title;
        row.header = true;
        return row;
    }

    private void render() {
        for (List<UnifiedSearch.Result> g : groups) g.clear();
        for (UnifiedSearch.Result r : quickResults) groups.get(r.type).add(r);
        for (UnifiedSearch.Result r : pageResults) groups.get(r.type).add(r);
        for (List<UnifiedSearch.Result> g : groups) UnifiedSearch.sort(g);
        adapter.rows.clear();
        LinearLayout chips = findViewById(R.id.book_chips);
        chips.removeAllViews();
        if (!searched) {
            findViewById(R.id.book_chips_scroll).setVisibility(View.GONE);
            empty.setText(R.string.usearch_start);
            List<String> recent = RecentSearchManager.getRecent(this);
            if (!recent.isEmpty()) {
                adapter.rows.add(header(getString(R.string.usearch_recent)));
                for (String q : recent) {
                    BookRows.Row row = new BookRows.Row();
                    row.title = q;
                    row.open = () -> {
                        search.setText(q);
                        search.setSelection(q.length());
                    };
                    adapter.rows.add(row);
                }
            }
            adapter.notifyDataSetChanged();
            return;
        }
        int total = 0;
        for (List<UnifiedSearch.Result> g : groups) total += g.size();
        findViewById(R.id.book_chips_scroll).setVisibility(total == 0 ? View.GONE : View.VISIBLE);
        empty.setText(R.string.usearch_empty);
        if (total > 0) {
            if (filter >= 0 && groups.get(filter).isEmpty()) filter = -1;
            chip(chips, getString(R.string.usearch_all) + " " + total, -1);
            for (int t = 0; t < UnifiedSearch.TYPES; t++) {
                if (!groups.get(t).isEmpty()) chip(chips, label(t) + " " + groups.get(t).size(), t);
            }
        }
        for (int t = 0; t < UnifiedSearch.TYPES; t++) {
            if (filter >= 0 && filter != t) continue;
            final List<UnifiedSearch.Result> g = groups.get(t);
            if (g.isEmpty()) continue;
            adapter.rows.add(header(label(t) + " (" + g.size() + ")"));
            int limit = filter >= 0 ? FULL : PREVIEW;
            for (int i = 0; i < g.size() && i < limit; i++) adapter.rows.add(row(g.get(i)));
            if (filter < 0 && g.size() > PREVIEW) {
                final int type = t;
                BookRows.Row more = new BookRows.Row();
                more.title = getString(R.string.usearch_more, g.size());
                more.open = () -> {
                    filter = type;
                    render();
                };
                adapter.rows.add(more);
            }
        }
        adapter.notifyDataSetChanged();
    }

    private BookRows.Row row(UnifiedSearch.Result r) {
        BookRows.Row row = new BookRows.Row();
        row.title = r.title;
        row.sub = r.sub;
        row.open = () -> {
            if (Ui.isDoubleClick()) return;
            SearchUsage.hit(this, r.key);
            RecentSearchManager.addQuery(this, search.getText().toString());
            r.open.run(this);
        };
        return row;
    }
}
