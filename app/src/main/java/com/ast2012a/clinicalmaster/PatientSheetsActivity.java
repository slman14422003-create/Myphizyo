package com.ast2012a.clinicalmaster;

import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.ListView;
import android.widget.TextView;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

public class PatientSheetsActivity extends BaseActivity {
    private BookRows adapter;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        setContentView(R.layout.activity_book_list);
        ((MaterialToolbar) findViewById(R.id.toolbar)).setNavigationOnClickListener(v -> finish());
        ((TextView) findViewById(R.id.book_list_title)).setText(R.string.sheet_title);
        findViewById(R.id.book_chips_scroll).setVisibility(View.GONE);
        findViewById(R.id.book_shelves).setVisibility(View.GONE);
        Button add = findViewById(R.id.book_add);
        add.setText(R.string.sheet_new);
        add.setOnClickListener(v -> startActivity(PatientSheets.editor(this, null, null, null)));
        adapter = new BookRows(this);
        ListView list = findViewById(R.id.book_list);
        list.setAdapter(adapter);
        list.setEmptyView(findViewById(R.id.book_empty));
        ((TextView) findViewById(R.id.book_empty)).setText(R.string.sheet_empty);
    }

    @Override
    protected void onResume() {
        super.onResume();
        reload();
    }

    private void reload() {
        adapter.rows.clear();
        JSONArray all = PatientSheets.load(this);
        for (int i = all.length() - 1; i >= 0; i--) {
            final JSONObject s = all.optJSONObject(i);
            if (s == null) continue;
            BookRows.Row row = new BookRows.Row();
            row.title = s.optString("t");
            String who = s.optString("pn");
            String date = Fmt.date(s.optLong("ts"));
            row.sub = who.isEmpty() ? date : who + "  \u2022  " + date;
            final String id = s.optString("id");
            row.open = () -> startActivity(PatientSheets.editor(this, id, null, null));
            row.more = () -> confirmDelete(id);
            adapter.rows.add(row);
        }
        adapter.notifyDataSetChanged();
    }

    private void confirmDelete(String id) {
        new MaterialAlertDialogBuilder(this)
                .setMessage(R.string.sheet_delete_ask)
                .setPositiveButton(R.string.notes_delete, (d, w) -> {
                    JSONArray all = PatientSheets.load(this);
                    int at = PatientSheets.indexOf(all, id);
                    if (at < 0) return;
                    List<String> images = new ArrayList<>(PatientSheets.images(all.optJSONObject(at)));
                    all.remove(at);
                    if (PatientSheets.store(this, all)) NoteMedia.delete(this, images);
                    reload();
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }
}
