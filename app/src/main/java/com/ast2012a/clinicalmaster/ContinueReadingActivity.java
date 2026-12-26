package com.ast2012a.clinicalmaster;

import android.os.Bundle;
import android.view.View;
import android.widget.TextView;

import com.google.android.material.appbar.MaterialToolbar;

import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

public class ContinueReadingActivity extends BaseActivity {
    private BranchList tree;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        setContentView(R.layout.activity_tree_screen);
        ((MaterialToolbar) findViewById(R.id.toolbar)).setNavigationOnClickListener(v -> finish());
        ((TextView) findViewById(R.id.tree_title)).setText(R.string.read_title);
        findViewById(R.id.tree_bar).setVisibility(View.GONE);
        tree = findViewById(R.id.tree_list);
        tree.setRoot(R.drawable.ic_bookmark, null);
    }

    @Override
    protected void onResume() {
        super.onResume();
        reload();
    }

    private void reload() {
        List<BranchList.Spec> specs = new ArrayList<>();
        for (final JSONObject e : ReadingLog.list(this)) {
            String raw = e.optString("t");
            final String title = raw.isEmpty() ? "-" : raw;
            final String sub = getString(R.string.read_sub, e.optInt("p") + 1, Math.max(1, e.optInt("n")),
                    Fmt.relative(e.optLong("ts"), System.currentTimeMillis()));
            final String id = e.optString("k");
            final String key = "r:" + id;
            specs.add(new BranchList.Spec(key, title + "|" + sub, 0, () -> {
                TreeKit.Cap cap = TreeKit.capsule(this, TreeKit.LEAF, R.drawable.ic_pdf, title, sub);
                TreeKit.addTrail(this, cap, R.drawable.ic_close, getString(R.string.notes_delete), () -> {
                    ReadingLog.remove(this, id);
                    reload();
                });
                cap.view.setOnClickListener(v -> tree.open(key, cap.view, () -> ReadingLog.open(this, e)));
                return cap.view;
            }));
        }
        if (specs.isEmpty()) {
            specs.add(new BranchList.Spec("empty", "empty", 0, () -> {
                TreeKit.Cap cap = TreeKit.capsule(this, TreeKit.LEAF, R.drawable.ic_bookmark,
                        getString(R.string.read_empty), null);
                cap.view.setClickable(false);
                return cap.view;
            }));
        }
        tree.submit(specs);
    }
}
