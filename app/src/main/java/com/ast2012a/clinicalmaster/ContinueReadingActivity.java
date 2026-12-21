package com.ast2012a.clinicalmaster;

import android.os.Bundle;
import android.view.View;
import android.widget.ListView;
import android.widget.TextView;

import com.google.android.material.appbar.MaterialToolbar;

import org.json.JSONObject;

public class ContinueReadingActivity extends BaseActivity {
    private BookRows adapter;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        setContentView(R.layout.activity_book_list);
        ((MaterialToolbar) findViewById(R.id.toolbar)).setNavigationOnClickListener(v -> finish());
        ((TextView) findViewById(R.id.book_list_title)).setText(R.string.read_title);
        findViewById(R.id.book_chips_scroll).setVisibility(View.GONE);
        findViewById(R.id.book_actions).setVisibility(View.GONE);
        adapter = new BookRows(this);
        ListView list = findViewById(R.id.book_list);
        list.setAdapter(adapter);
        list.setEmptyView(findViewById(R.id.book_empty));
        ((TextView) findViewById(R.id.book_empty)).setText(R.string.read_empty);
    }

    @Override
    protected void onResume() {
        super.onResume();
        reload();
    }

    private void reload() {
        adapter.rows.clear();
        for (final JSONObject e : ReadingLog.list(this)) {
            BookRows.Row row = new BookRows.Row();
            String title = e.optString("t");
            row.title = title.isEmpty() ? "-" : title;
            row.sub = getString(R.string.read_sub, e.optInt("p") + 1, Math.max(1, e.optInt("n")),
                    Fmt.relative(e.optLong("ts"), System.currentTimeMillis()));
            final String key = e.optString("k");
            row.open = () -> {
                if (Ui.isDoubleClick()) return;
                ReadingLog.open(this, e);
            };
            row.more = () -> {
                ReadingLog.remove(this, key);
                reload();
            };
            adapter.rows.add(row);
        }
        adapter.notifyDataSetChanged();
    }
}
