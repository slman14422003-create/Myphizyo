package com.ast2012a.clinicalmaster;

import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import com.google.android.material.appbar.MaterialToolbar;

import java.util.ArrayList;
import java.util.List;

public class WebSearchActivity extends BaseActivity {
    private static final String[][] ENGINES = {
            {"google", "Google", "https://www.google.com/search?q="},
            {"scholar", "Google Scholar", "https://scholar.google.com/scholar?q="},
            {"pubmed", "PubMed", "https://pubmed.ncbi.nlm.nih.gov/?term="},
            {"wiki", "Wikipedia", "https://wikipedia.org/w/index.php?search="}
    };

    private BranchList tree;
    private EditText search;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        setContentView(R.layout.activity_tree_screen);
        ((MaterialToolbar) findViewById(R.id.toolbar)).setNavigationOnClickListener(v -> finish());
        ((TextView) findViewById(R.id.tree_title)).setText(R.string.lib_web);
        findViewById(R.id.tree_bar).setBackground(TreeKit.pill(this, Ui.attr(this, R.attr.cmSurface1),
                Ui.attr(this, R.attr.cmPrimary), 1.5f));
        search = findViewById(R.id.tree_search);
        search.setHint(R.string.web_hint);
        View clear = findViewById(R.id.tree_clear);
        clear.setOnClickListener(v -> search.setText(""));
        tree = findViewById(R.id.tree_list);
        tree.setRoot(R.drawable.ic_globe, null);
        search.setOnEditorActionListener((v, action, e) -> {
            if (action == EditorInfo.IME_ACTION_SEARCH) {
                go(ENGINES[0]);
                return true;
            }
            return false;
        });
        search.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            public void onTextChanged(CharSequence s, int a, int b, int c) { }
            public void afterTextChanged(Editable s) {
                clear.setVisibility(s.length() > 0 ? View.VISIBLE : View.INVISIBLE);
            }
        });
        List<BranchList.Spec> specs = new ArrayList<>();
        for (String[] engine : ENGINES) {
            final String key = "e:" + engine[0];
            specs.add(new BranchList.Spec(key, engine[1], 0, () -> {
                TreeKit.Cap cap = TreeKit.capsule(this, TreeKit.LEAF, R.drawable.ic_globe, engine[1], null);
                cap.view.setOnClickListener(v -> tree.open(key, cap.view, () -> go(engine)));
                return cap.view;
            }));
        }
        tree.submit(specs);
    }

    private void go(String[] engine) {
        String q = search.getText().toString().trim();
        if (q.isEmpty()) {
            Toast.makeText(this, R.string.web_type_first, Toast.LENGTH_SHORT).show();
            search.requestFocus();
            return;
        }
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(engine[2] + Uri.encode(q))));
        } catch (ActivityNotFoundException ignored) {
        }
    }

    @Override
    public void finish() {
        super.finish();
        Motion.back(this);
    }
}
