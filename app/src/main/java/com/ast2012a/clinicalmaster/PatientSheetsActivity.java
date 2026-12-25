package com.ast2012a.clinicalmaster;

import android.os.Bundle;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

public class PatientSheetsActivity extends BaseActivity {
    private BranchList tree;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        setContentView(R.layout.activity_tree_screen);
        ((MaterialToolbar) findViewById(R.id.toolbar)).setNavigationOnClickListener(v -> finish());
        ((TextView) findViewById(R.id.tree_title)).setText(R.string.sheet_title);
        findViewById(R.id.tree_bar).setVisibility(View.GONE);
        tree = findViewById(R.id.tree_list);
        tree.setRoot(R.drawable.ic_clipboard, null);
        LinearLayout dock = findViewById(R.id.tree_dock);
        dock.setVisibility(View.VISIBLE);
        TreeKit.Cap add = TreeKit.capsule(this, TreeKit.FILLED, R.drawable.ic_plus, getString(R.string.sheet_new), null);
        add.view.setOnClickListener(v -> startActivity(PatientSheets.editor(this, null, null, null)));
        dock.addView(add.view, new LinearLayout.LayoutParams(-1, -2));
    }

    @Override
    protected void onResume() {
        super.onResume();
        reload();
    }

    private void reload() {
        List<BranchList.Spec> specs = new ArrayList<>();
        JSONArray all = PatientSheets.load(this);
        for (int i = all.length() - 1; i >= 0; i--) {
            final JSONObject s = all.optJSONObject(i);
            if (s == null) continue;
            String t = s.optString("t");
            String who = s.optString("pn");
            String date = Fmt.date(s.optLong("ts"));
            final String title = !t.isEmpty() ? t : !who.isEmpty() ? who : date;
            final String sub = t.isEmpty() ? (who.isEmpty() ? null : date)
                    : who.isEmpty() ? date : who + "  \u2022  " + date;
            final String id = s.optString("id");
            final String key = "s:" + id;
            specs.add(new BranchList.Spec(key, title + "|" + sub, 0, () -> {
                TreeKit.Cap cap = TreeKit.capsule(this, TreeKit.LEAF, R.drawable.ic_clipboard, title, sub);
                TreeKit.addTrail(this, cap, R.drawable.ic_trash, getString(R.string.notes_delete), () -> confirmDelete(id));
                cap.view.setOnClickListener(v -> tree.open(key, cap.view,
                        () -> startActivity(PatientSheets.editor(this, id, null, null))));
                return cap.view;
            }));
        }
        if (specs.isEmpty()) {
            specs.add(new BranchList.Spec("empty", "empty", 0, () -> {
                TreeKit.Cap cap = TreeKit.capsule(this, TreeKit.LEAF, R.drawable.ic_clipboard,
                        getString(R.string.sheet_empty), null);
                cap.view.setClickable(false);
                return cap.view;
            }));
        }
        tree.submit(specs);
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
