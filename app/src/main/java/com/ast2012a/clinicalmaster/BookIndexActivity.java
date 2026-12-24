package com.ast2012a.clinicalmaster;

import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.widget.SwitchCompat;

import com.google.android.material.appbar.MaterialToolbar;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class BookIndexActivity extends BaseActivity {
    static final String EXTRA_SRC = "book_src";
    private static final String STATE_OPEN = "open_books";
    private static final String STATE_OUTLINES = "outlines";
    private static final int PAGE_ROWS = 250;

    private static final class Item {
        String src;
        String book;
        String id;
        String title;
        String key;
        String uid;
        int page;
        int depth;
        boolean mark;
        boolean outline;
    }

    private final List<Item> items = new ArrayList<>();
    private final Set<String> opened = new HashSet<>();
    private final Map<String, Integer> limits = new HashMap<>();
    private String only;
    private boolean outlines;
    private android.widget.EditText search;
    private BranchList tree;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        setContentView(R.layout.activity_tree_screen);
        ((MaterialToolbar) findViewById(R.id.toolbar)).setNavigationOnClickListener(v -> finish());
        ((TextView) findViewById(R.id.tree_title)).setText(R.string.index_title);
        only = getIntent().getStringExtra(EXTRA_SRC);
        findViewById(R.id.tree_bar).setBackground(TreeKit.pill(this, Ui.attr(this, R.attr.cmSurface1),
                Ui.attr(this, R.attr.cmStroke), 1f));
        search = findViewById(R.id.tree_search);
        search.setHint(R.string.index_search);
        View clear = findViewById(R.id.tree_clear);
        clear.setOnClickListener(v -> search.setText(""));
        tree = findViewById(R.id.tree_list);
        tree.setRoot(R.drawable.ic_list, null);
        if (state != null) {
            ArrayList<String> saved = state.getStringArrayList(STATE_OPEN);
            if (saved != null) opened.addAll(saved);
            outlines = state.getBoolean(STATE_OUTLINES, false);
        } else {
            outlines = only != null;
        }
        search.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            public void onTextChanged(CharSequence s, int a, int b, int c) { }
            public void afterTextChanged(Editable s) {
                clear.setVisibility(s.length() > 0 ? View.VISIBLE : View.INVISIBLE);
                limits.clear();
                filter();
            }
        });
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putStringArrayList(STATE_OPEN, new ArrayList<>(opened));
        out.putBoolean(STATE_OUTLINES, outlines);
    }

    @Override
    protected void onResume() {
        super.onResume();
        reload();
    }

    private void collect(JSONObject book, String key) {
        JSONArray a = book.optJSONArray(key);
        if (a == null) return;
        for (int i = 0; i < a.length(); i++) {
            Item item = new Item();
            item.src = book.optString("src");
            item.book = book.optString("t");
            item.uid = key + i;
            if (key.equals("m")) {
                item.mark = true;
                item.page = a.optInt(i);
                item.title = getString(R.string.index_bookmark, item.page + 1);
            } else {
                JSONObject e = a.optJSONObject(i);
                if (e == null) continue;
                item.id = e.optString("id");
                item.title = e.optString("n");
                item.page = e.optInt("p");
                item.outline = key.equals("o");
                if (only != null) item.depth = e.optInt("d");
            }
            item.key = DataManager.normalize(item.title + " " + item.book);
            items.add(item);
        }
    }

    private void reload() {
        items.clear();
        JSONArray books = BookStore.books(this);
        for (int i = 0; i < books.length(); i++) {
            JSONObject book = books.optJSONObject(i);
            if (only != null && !only.equals(book.optString("src"))) continue;
            collect(book, "x");
            collect(book, "m");
            if (outlines) collect(book, "o");
        }
        filter();
    }

    private static boolean matches(String text, String[] terms) {
        String[] words = null;
        for (String term : terms) {
            if (text.contains(term)) continue;
            if (words == null) words = text.split("\\s+");
            if (!DataManager.fuzzyIncludes(words, term)) return false;
        }
        return true;
    }

    private BranchList.Spec toggleSpec() {
        return new BranchList.Spec("outlines", "outlines", 0, () -> {
            TreeKit.Cap cap = TreeKit.capsule(this, TreeKit.LEAF, R.drawable.ic_pdf, getString(R.string.index_outlines), null);
            SwitchCompat sw = new SwitchCompat(this);
            sw.setChecked(outlines);
            sw.setClickable(false);
            cap.view.addView(sw);
            cap.view.setOnClickListener(v -> {
                outlines = !outlines;
                sw.setChecked(outlines);
                reload();
            });
            return cap.view;
        });
    }

    private BranchList.Spec itemSpec(Item item, int depth) {
        String key = "i:" + item.src + ":" + item.uid;
        String sub = getString(R.string.pdft_page_n, item.page + 1);
        int icon = item.mark ? R.drawable.ic_bookmark : item.outline ? R.drawable.ic_list : R.drawable.ic_star_filled;
        return new BranchList.Spec(key, item.title + "|" + sub + "|" + (only == null ? "" : item.book), depth, () -> {
            TreeKit.Cap cap = TreeKit.capsule(this, TreeKit.LEAF, icon, item.title, sub);
            if (!item.mark && !item.outline && item.id != null && !item.id.isEmpty()) {
                TreeKit.addMore(this, cap, () -> actions(item));
            }
            cap.view.setOnClickListener(v -> tree.open(key, cap.view, () -> open(item)));
            return cap.view;
        });
    }

    private void filter() {
        if (tree == null) return;
        String[] terms = DataManager.normalize(search.getText().toString()).trim().split("\\s+");
        boolean query = !search.getText().toString().trim().isEmpty();
        List<Item> hits = new ArrayList<>();
        for (Item item : items) {
            if (matches(item.key, terms)) hits.add(item);
        }
        Collections.sort(hits, (a, b) -> Integer.compare(a.page, b.page));
        List<BranchList.Spec> specs = new ArrayList<>();
        specs.add(toggleSpec());
        if (hits.isEmpty()) {
            specs.add(new BranchList.Spec("empty", "empty", 0, () -> {
                TreeKit.Cap cap = TreeKit.capsule(this, TreeKit.LEAF, R.drawable.ic_search, getString(R.string.index_empty), null);
                cap.view.setClickable(false);
                return cap.view;
            }));
            tree.submit(specs);
            return;
        }
        if (only != null) {
            int cap = limits.containsKey(only) ? limits.get(only) : PAGE_ROWS;
            int prev = -1;
            for (int i = 0; i < hits.size() && i < cap; i++) {
                Item item = hits.get(i);
                int depth = Math.min(Math.min(item.depth, 4), prev + 1);
                if (item.mark || !item.outline) depth = Math.min(depth, 0);
                prev = depth;
                specs.add(itemSpec(item, depth));
            }
            if (hits.size() > cap) specs.add(moreSpec(only, hits.size() - cap, 0));
            tree.submit(specs);
            return;
        }
        Map<String, List<Item>> byBook = new java.util.LinkedHashMap<>();
        for (Item item : hits) {
            List<Item> list = byBook.get(item.src);
            if (list == null) {
                list = new ArrayList<>();
                byBook.put(item.src, list);
            }
            list.add(item);
        }
        for (Map.Entry<String, List<Item>> e : byBook.entrySet()) {
            final String src = e.getKey();
            final List<Item> list = e.getValue();
            final String title = list.get(0).book;
            final boolean open = query || opened.contains(src);
            specs.add(new BranchList.Spec("b:" + src, "b" + title + list.size(), 0, () -> {
                TreeKit.Cap cap = TreeKit.capsule(this, TreeKit.GROUP, R.drawable.ic_book, title, null);
                TreeKit.addCount(this, cap, list.size());
                TreeKit.addChevron(this, cap);
                cap.setOpen(open, false);
                cap.view.setTag(open);
                cap.view.setOnClickListener(v -> {
                    boolean now = !Boolean.TRUE.equals(cap.view.getTag());
                    cap.view.setTag(now);
                    cap.setOpen(now, true);
                    if (now) opened.add(src);
                    else opened.remove(src);
                    filter();
                });
                return cap.view;
            }));
            if (!open) continue;
            int cap = limits.containsKey(src) ? limits.get(src) : PAGE_ROWS;
            for (int i = 0; i < list.size() && i < cap; i++) specs.add(itemSpec(list.get(i), 1));
            if (list.size() > cap) specs.add(moreSpec(src, list.size() - cap, 1));
        }
        tree.submit(specs);
    }

    private BranchList.Spec moreSpec(String src, int left, int depth) {
        return new BranchList.Spec("more:" + src, "more" + left, depth, () -> {
            TreeKit.Cap cap = TreeKit.capsule(this, TreeKit.LEAF, R.drawable.ic_plus,
                    getString(R.string.usearch_more, left), null);
            cap.view.setOnClickListener(v -> {
                Integer cur = limits.get(src);
                limits.put(src, (cur == null ? PAGE_ROWS : cur) + PAGE_ROWS);
                filter();
            });
            return cap.view;
        });
    }

    private void open(Item item) {
        if (!BookStore.file(this, item.src).isFile()) {
            Toast.makeText(this, R.string.shelf_missing, Toast.LENGTH_SHORT).show();
            return;
        }
        startActivity(BookStore.open(this, item.src, item.book, item.page));
    }

    private void actions(Item item) {
        String[] choices = {getString(R.string.index_rename), getString(R.string.notes_delete)};
        new ClaudeDialog(this)
                .setTitle(item.title)
                .setItems(choices, (d, which) -> {
                    if (which == 0) {
                        PatientDialogs.showTextInput(this, getString(R.string.index_rename),
                                getString(R.string.notes_name), "", item.title, text -> {
                                    if (text.trim().isEmpty()) return;
                                    BookStore.renameEntry(this, item.src, item.id, text.trim());
                                    reload();
                                });
                    } else {
                        BookStore.removeEntry(this, item.src, item.id);
                        reload();
                    }
                })
                .show();
    }
}
