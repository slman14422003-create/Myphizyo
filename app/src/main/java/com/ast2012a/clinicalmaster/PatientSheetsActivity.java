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
    private android.widget.EditText search;
    private final java.util.Set<String> hidden = new java.util.HashSet<>();
    private JSONArray data;
    private int loadGen;

    @Override
    protected void onCreate(Bundle state) {
        ContainerTransition.prepareSource(this);
        super.onCreate(state);
        setContentView(R.layout.activity_tree_screen);
        ((MaterialToolbar) findViewById(R.id.toolbar)).setNavigationOnClickListener(v -> finish());
        ((TextView) findViewById(R.id.tree_title)).setText(R.string.sheet_title);
        findViewById(R.id.tree_bar).setBackground(TreeKit.pill(this, Ui.attr(this, R.attr.cmSurface1),
                Ui.attr(this, R.attr.cmStroke), 1f));
        search = findViewById(R.id.tree_search);
        search.setHint(R.string.sh_search);
        final View clear = findViewById(R.id.tree_clear);
        clear.setOnClickListener(v -> search.setText(""));
        search.addTextChangedListener(new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence q, int a, int b, int c) { }
            public void onTextChanged(CharSequence q, int a, int b, int c) { }
            public void afterTextChanged(android.text.Editable q) {
                clear.setVisibility(q.length() > 0 ? View.VISIBLE : View.INVISIBLE);
                reload();
            }
        });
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
        load();
    }

    @Override
    protected void onPause() {
        UndoBar.flush(this);
        super.onPause();
    }

    private void load() {
        final int gen = ++loadGen;
        final android.content.Context app = getApplicationContext();
        if (data == null) tree.setBusy(true);
        Bg.run(this, () -> PatientSheets.load(app), loaded -> {
            if (gen != loadGen) return;
            data = loaded;
            tree.setBusy(false);
            reload();
        });
    }

    private void reload() {
        if (data == null) return;
        List<BranchList.Spec> specs = new ArrayList<>();
        JSONArray all = data;
        String q = search == null ? "" : DataManager.normalize(search.getText().toString()).trim();
        int[] visits = {R.string.sh_v_initial, R.string.sh_v_follow, R.string.sh_v_discharge};
        for (int i = all.length() - 1; i >= 0; i--) {
            final JSONObject s = all.optJSONObject(i);
            if (s == null || hidden.contains(s.optString("id"))) continue;
            String t = s.optString("t");
            String who = s.optString("pn");
            String dx = s.optString("dx");
            String date = Fmt.date(s.optLong("ts"));
            if (!q.isEmpty()) {
                String hay = DataManager.normalize(t + " " + who + " " + dx + " " + s.optString("cc") + " " + s.optString("dr"));
                if (!hay.contains(q)) continue;
            }
            final String title = !t.isEmpty() ? t : !who.isEmpty() ? who : date;
            StringBuilder sb = new StringBuilder();
            if (!who.isEmpty() && !t.isEmpty()) sb.append(who).append("  \u2022  ");
            sb.append(getString(visits[Math.max(0, Math.min(2, s.optInt("vt")))])).append("  \u2022  ").append(date);
            sb.append("\n").append(getString(R.string.sh_progress, PatientSheets.filled(s), PatientSheets.SECTIONS));
            final String sub = sb.toString();
            final String id = s.optString("id");
            final String key = "s:" + id;
            specs.add(new BranchList.Spec(key, title + "|" + sub, 0, () -> {
                TreeKit.Cap cap = TreeKit.capsule(this, TreeKit.LEAF, R.drawable.ic_clipboard, title, sub);
                cap.sub.setMaxLines(2);
                TreeKit.addTrail(this, cap, R.drawable.ic_trash, getString(R.string.notes_delete), () -> confirmDelete(id));
                cap.view.setOnClickListener(v -> tree.open(key, cap.view,
                        () -> ContainerTransition.launch(this, PatientSheets.editor(this, id, null, null),
                        cap.view, "sheet_" + id)));
                SwipeRow.attach(cap.view, () -> swipeDelete(id));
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

    private void remove(String id) {
        JSONArray all = PatientSheets.load(this);
        int at = PatientSheets.indexOf(all, id);
        if (at < 0) return;
        List<String> images = new ArrayList<>(PatientSheets.images(all.optJSONObject(at)));
        all.remove(at);
        if (PatientSheets.store(this, all)) NoteMedia.delete(this, images);
        load();
    }

    private void swipeDelete(String id) {
        hidden.add(id);
        reload();
        UndoBar.show(this, R.string.undo_deleted, () -> {
            hidden.remove(id);
            reload();
        }, () -> remove(id));
    }

    private void confirmDelete(String id) {
        new MaterialAlertDialogBuilder(this)
                .setMessage(R.string.sheet_delete_ask)
                .setPositiveButton(R.string.notes_delete, (d, w) -> {
                    remove(id);
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }
}
