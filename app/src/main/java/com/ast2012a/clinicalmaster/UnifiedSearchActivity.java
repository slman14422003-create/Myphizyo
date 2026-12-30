package com.ast2012a.clinicalmaster;

import android.content.Context;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.activity.OnBackPressedCallback;

import com.google.android.material.appbar.MaterialToolbar;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

public class UnifiedSearchActivity extends BaseActivity {
    static final String EXTRA_QUERY = "query";
    private static final String STATE_ACTIVE = "stage_active";
    private static final int PREVIEW = 5;
    private static final int FULL = 200;
    private static final long DEBOUNCE_MS = 250;
    private static final long REFRESH_MS = 900;
    private static final int[] ICONS = {R.drawable.ic_book, R.drawable.ic_folder, R.drawable.ic_pdf,
            R.drawable.ic_list, R.drawable.ic_edit, R.drawable.ic_bookmark, R.drawable.ic_users,
            R.drawable.ic_clipboard, R.drawable.ic_pulse};

    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final AtomicInteger token = new AtomicInteger();
    private final List<List<UnifiedSearch.Result>> groups = new ArrayList<>();
    private final Set<Integer> closed = new HashSet<>();
    private final Set<Integer> full = new HashSet<>();
    private List<UnifiedSearch.Result> quickResults = new ArrayList<>();
    private List<UnifiedSearch.Result> pageResults = new ArrayList<>();
    private boolean searched;
    private boolean recentOpen = true;
    private EditText search;
    private View clear;
    private TextView status;
    private SearchStageView stage;
    private BranchList tree;
    private OnBackPressedCallback backCallback;
    private final Runnable runner = this::run;

    private final SearchIndex.Listener indexListener = new SearchIndex.Listener() {
        @Override
        public void onProgress(int done, int total) {
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                status.setVisibility(View.VISIBLE);
                status.setText(getString(R.string.usearch_index_progress, done + 1, total));
                stage.requestLayout();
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
        setContentView(R.layout.activity_unified_search);
        ((MaterialToolbar) findViewById(R.id.toolbar)).setNavigationOnClickListener(v -> finish());
        stage = findViewById(R.id.search_stage);
        tree = findViewById(R.id.search_tree);
        search = findViewById(R.id.search_input);
        clear = findViewById(R.id.search_clear);
        status = findViewById(R.id.search_status);
        search.setEllipsize(TextUtils.TruncateAt.END);
        View bar = findViewById(R.id.search_bar);
        bar.setBackground(TreeKit.pill(this, Ui.attr(this, R.attr.cmSurface1), Ui.attr(this, R.attr.cmPrimary), 1.5f));
        LinearLayout extras = findViewById(R.id.search_extras);
        TreeKit.Cap syn = TreeKit.capsule(this, TreeKit.LEAF, R.drawable.ic_globe, getString(R.string.usearch_synonyms), null);
        syn.view.setOnClickListener(v -> SynonymsUi.show(this, this::schedule));
        TreeKit.Cap rebuild = TreeKit.capsule(this, TreeKit.LEAF, R.drawable.ic_refresh, getString(R.string.usearch_reindex), null);
        rebuild.view.setOnClickListener(v -> {
            SearchIndex.rebuildAll(getApplicationContext());
            status.setVisibility(View.VISIBLE);
            status.setText(R.string.usearch_index_starting);
            stage.requestLayout();
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
        lp.setMarginStart(TreeKit.dp(this, 5));
        lp.setMarginEnd(TreeKit.dp(this, 5));
        extras.addView(syn.view, lp);
        extras.addView(rebuild.view, new LinearLayout.LayoutParams(lp));
        stage.bind(R.drawable.ic_search, bar, extras, status, findViewById(R.id.search_scroll), this::focusSearch);
        for (int i = 0; i < UnifiedSearch.TYPES; i++) groups.add(new ArrayList<>());

        backCallback = new OnBackPressedCallback(false) {
            @Override
            public void handleOnBackPressed() {
                collapse();
            }
        };
        getOnBackPressedDispatcher().addCallback(this, backCallback);

        search.setOnFocusChangeListener((v, focus) -> {
            if (focus) expand();
        });
        search.setOnEditorActionListener((v, action, e) -> {
            if (action == EditorInfo.IME_ACTION_SEARCH) {
                hideKeyboard();
                return true;
            }
            return false;
        });
        clear.setOnClickListener(v -> {
            search.setText("");
            search.requestFocus();
        });
        search.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            public void onTextChanged(CharSequence s, int a, int b, int c) { }
            public void afterTextChanged(Editable s) {
                boolean has = s.length() > 0;
                clear.animate().alpha(has ? 1f : 0f).setDuration(MotionTokens.DUR_FAST).start();
                clear.setVisibility(has ? View.VISIBLE : View.INVISIBLE);
                stage.setTyping(has);
                full.clear();
                if (has) expand();
                schedule(DEBOUNCE_MS);
            }
        });

        boolean start = false;
        if (state != null) {
            start = state.getBoolean(STATE_ACTIVE, false);
        } else {
            String query = getIntent().getStringExtra(EXTRA_QUERY);
            if (query != null) {
                search.setText(query);
                search.setSelection(query.length());
                start = true;
            }
        }
        if (start) {
            stage.setActive(true, false);
            backCallback.setEnabled(true);
        }
    }

    private void focusSearch() {
        expand();
        search.requestFocus();
        InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null) imm.showSoftInput(search, InputMethodManager.SHOW_IMPLICIT);
    }

    private void expand() {
        if (stage.isActive()) return;
        stage.setActive(true, true);
        backCallback.setEnabled(true);
        render();
    }

    private void collapse() {
        if (search.getText().length() > 0) {
            search.setText("");
        }
        hideKeyboard();
        stage.requestFocus();
        stage.setActive(false, true);
        backCallback.setEnabled(false);
    }

    private void hideKeyboard() {
        InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null) imm.hideSoftInputFromWindow(search.getWindowToken(), 0);
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putBoolean(STATE_ACTIVE, stage.isActive());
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
                tree.setBusy(busy);
                if (busy) return;
                if (s[0] == 0) {
                    status.setVisibility(View.GONE);
                    stage.requestLayout();
                    return;
                }
                String text = getString(R.string.usearch_index_ready, s[1], s[0]);
                if (s[2] > 0) text += "  \u2022  " + getString(R.string.usearch_index_empty, s[2]);
                status.setText(text);
                status.setVisibility(View.VISIBLE);
                stage.requestLayout();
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

    private BranchList.Spec groupSpec(String key, String sig, int icon, String title, int count, boolean open, Runnable toggle) {
        return new BranchList.Spec(key, sig, 0, () -> {
            TreeKit.Cap cap = TreeKit.capsule(this, TreeKit.GROUP, icon, title, null);
            TreeKit.addCount(this, cap, count);
            TreeKit.addChevron(this, cap);
            cap.setOpen(open, false);
            cap.view.setTag(open);
            cap.view.setOnClickListener(v -> {
                boolean now = !Boolean.TRUE.equals(cap.view.getTag());
                cap.view.setTag(now);
                cap.setOpen(now, true);
                toggle.run();
            });
            return cap.view;
        });
    }

    private BranchList.Spec leafSpec(String key, String sig, int depth, int icon, String title, String sub, Runnable action) {
        return new BranchList.Spec(key, sig, depth, () -> {
            TreeKit.Cap cap = TreeKit.capsule(this, TreeKit.LEAF, icon, title, sub);
            if (action == null) {
                cap.view.setClickable(false);
            } else {
                cap.view.setOnClickListener(v -> tree.open(key, cap.view, action));
            }
            return cap.view;
        });
    }

    private void render() {
        if (tree == null) return;
        for (List<UnifiedSearch.Result> g : groups) g.clear();
        for (UnifiedSearch.Result r : quickResults) groups.get(r.type).add(r);
        for (UnifiedSearch.Result r : pageResults) groups.get(r.type).add(r);
        for (List<UnifiedSearch.Result> g : groups) UnifiedSearch.sort(g);
        List<BranchList.Spec> specs = new ArrayList<>();
        if (!searched) {
            List<String> recent = RecentSearchManager.getRecent(this);
            if (recent.isEmpty()) {
                specs.add(leafSpec("hint", "hint", 0, R.drawable.ic_search, getString(R.string.usearch_start), null, null));
            } else {
                final boolean open = recentOpen;
                specs.add(groupSpec("recent", "recent" + recent.size(), R.drawable.ic_history,
                        getString(R.string.usearch_recent), recent.size(), open, () -> {
                            recentOpen = !recentOpen;
                            render();
                        }));
                if (open) {
                    for (String q : recent) {
                        specs.add(leafSpec("q:" + q, q, 1, R.drawable.ic_search, q, null, () -> {
                            search.setText(q);
                            search.setSelection(q.length());
                        }));
                    }
                }
            }
            tree.submit(specs);
            return;
        }
        int total = 0;
        for (List<UnifiedSearch.Result> g : groups) total += g.size();
        if (total == 0) {
            specs.add(leafSpec("empty", "empty", 0, R.drawable.ic_search, getString(R.string.usearch_empty), null, null));
        }
        for (int t = 0; t < UnifiedSearch.TYPES; t++) {
            final List<UnifiedSearch.Result> g = groups.get(t);
            if (g.isEmpty()) continue;
            final int type = t;
            final boolean open = !closed.contains(t);
            specs.add(groupSpec("g:" + t, "g" + t + ":" + g.size(), ICONS[t], label(t), g.size(), open, () -> {
                if (!closed.remove(type)) closed.add(type);
                render();
            }));
            if (!open) continue;
            boolean all = full.contains(t);
            int limit = all ? FULL : PREVIEW;
            java.util.Map<String, Integer> seen = new java.util.HashMap<>();
            for (int i = 0; i < g.size() && i < limit; i++) {
                final UnifiedSearch.Result r = g.get(i);
                Integer n = seen.get(r.key);
                seen.put(r.key, n == null ? 1 : n + 1);
                String key = "r:" + t + ":" + r.key + (n == null ? "" : "#" + n);
                specs.add(leafSpec(key, r.title + "|" + r.sub, 1, ICONS[t], r.title, r.sub, () -> {
                    SearchUsage.hit(this, r.key);
                    RecentSearchManager.addQuery(this, search.getText().toString());
                    r.open.run(this);
                }));
            }
            if (!all && g.size() > PREVIEW) {
                specs.add(leafSpec("more:" + t, "more" + g.size(), 1, R.drawable.ic_plus,
                        getString(R.string.usearch_more, g.size()), null, () -> {
                            full.add(type);
                            render();
                        }));
            }
        }
        tree.submit(specs);
    }
}
