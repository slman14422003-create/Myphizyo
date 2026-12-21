package com.ast2012a.clinicalmaster;

import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import com.google.android.material.appbar.MaterialToolbar;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class BookIndexActivity extends BaseActivity {
    static final String EXTRA_SRC = "book_src";

    private static final class Item {
        String src;
        String book;
        String id;
        String title;
        String key;
        int page;
        int depth;
        boolean mark;
    }

    private final List<Item> items = new ArrayList<>();
    private String only;
    private EditText search;
    private CheckBox outlines;
    private BookRows adapter;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        setContentView(R.layout.activity_book_list);
        ((MaterialToolbar) findViewById(R.id.toolbar)).setNavigationOnClickListener(v -> finish());
        ((TextView) findViewById(R.id.book_list_title)).setText(R.string.index_title);
        only = getIntent().getStringExtra(EXTRA_SRC);
        findViewById(R.id.book_chips_scroll).setVisibility(View.GONE);
        findViewById(R.id.book_actions).setVisibility(View.GONE);
        search = findViewById(R.id.book_search);
        search.setVisibility(View.VISIBLE);
        outlines = findViewById(R.id.book_outlines);
        outlines.setVisibility(View.VISIBLE);
        if (state == null) outlines.setChecked(only != null);
        adapter = new BookRows(this);
        ListView list = findViewById(R.id.book_list);
        list.setAdapter(adapter);
        list.setEmptyView(findViewById(R.id.book_empty));
        ((TextView) findViewById(R.id.book_empty)).setText(R.string.index_empty);
        outlines.setOnCheckedChangeListener((v, on) -> reload());
        search.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            public void onTextChanged(CharSequence s, int a, int b, int c) { }
            public void afterTextChanged(Editable s) { filter(); }
        });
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
            if (key.equals("m")) {
                item.mark = true;
                item.page = a.optInt(i);
                item.title = getString(R.string.index_bookmark, item.page + 1);
            } else {
                JSONObject e = a.optJSONObject(i);
                item.id = e.optString("id");
                item.title = e.optString("n");
                item.page = e.optInt("p");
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
            if (outlines.isChecked()) collect(book, "o");
        }
        Collections.sort(items, (a, b) -> {
            if (only != null) return Integer.compare(a.page, b.page);
            int byTitle = DataManager.normalize(a.title).compareTo(DataManager.normalize(b.title));
            return byTitle != 0 ? byTitle : a.book.compareTo(b.book);
        });
        filter();
    }

    private void filter() {
        String[] terms = DataManager.normalize(search.getText().toString()).trim().split("\\s+");
        adapter.rows.clear();
        for (Item item : items) {
            if (!matches(item.key, terms)) continue;
            BookRows.Row row = new BookRows.Row();
            row.title = item.title;
            row.sub = item.book + "  \u2022  " + getString(R.string.pdft_page_n, item.page + 1);
            row.depth = item.depth;
            row.open = () -> open(item);
            if (!item.mark && item.id != null && !item.id.isEmpty()) row.more = () -> actions(item);
            adapter.rows.add(row);
        }
        adapter.notifyDataSetChanged();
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
