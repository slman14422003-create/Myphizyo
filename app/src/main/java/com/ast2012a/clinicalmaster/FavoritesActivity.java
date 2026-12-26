package com.ast2012a.clinicalmaster;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.TextView;

import com.google.android.material.appbar.MaterialToolbar;

import java.util.ArrayList;
import java.util.List;

public class FavoritesActivity extends BaseActivity {
    private BranchList tree;
    private TextView subtitle;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        ContainerTransition.prepareSource(this);
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_tree_screen);
        ((MaterialToolbar) findViewById(R.id.toolbar)).setNavigationOnClickListener(v -> finish());
        ((TextView) findViewById(R.id.tree_title)).setText(R.string.ui_favorites);
        subtitle = findViewById(R.id.tree_subtitle);
        findViewById(R.id.tree_bar).setVisibility(View.GONE);
        tree = findViewById(R.id.tree_list);
        tree.setRoot(R.drawable.ic_star_filled, null);
    }

    @Override
    protected void onResume() {
        super.onResume();
        reload();
    }

    private void reload() {
        List<CaseItem> loaded = FavoritesManager.getFavoriteCases(this);
        final List<CaseItem> favorites = new ArrayList<>(loaded);
        for (java.util.Iterator<CaseItem> it = favorites.iterator(); it.hasNext(); ) {
            if (hidden.contains(it.next().title)) it.remove();
        }
        List<BranchList.Spec> specs = new ArrayList<>();
        if (favorites.isEmpty()) {
            subtitle.setVisibility(View.GONE);
            specs.add(new BranchList.Spec("empty", "empty", 0, () -> {
                TreeKit.Cap cap = TreeKit.capsule(this, TreeKit.LEAF, R.drawable.ic_star_stroke,
                        getString(R.string.fav_empty_title), getString(R.string.fav_empty_body));
                cap.sub.setMaxLines(3);
                cap.view.setClickable(false);
                return cap.view;
            }));
        } else {
            subtitle.setText(favorites.size() == 1 ? getString(R.string.fav_one)
                    : getString(R.string.fav_many, favorites.size()));
            subtitle.setVisibility(View.VISIBLE);
            for (CaseItem item : favorites) {
                String key = "c:" + (item.custom ? "u" : "b") + item.id + item.title;
                String sub = !item.category.isEmpty() ? item.category : item.mode;
                specs.add(new BranchList.Spec(key, item.title + "|" + sub, 0, () -> {
                    TreeKit.Cap cap = TreeKit.capsule(this, TreeKit.LEAF, R.drawable.ic_star_filled, item.title, sub);
                    TreeKit.addTrail(this, cap, R.drawable.ic_star_filled, getString(R.string.ui_favorites), () -> {
                        FavoritesManager.toggleFavorite(this, item.title);
                        reload();
                    });
                    cap.view.setOnClickListener(v -> tree.open(key, cap.view, () -> openDetail(item, cap.view)));
                    SwipeRow.attach(cap.view, () -> swipeRemove(item));
                    return cap.view;
                }));
            }
        }
        tree.submit(specs);
    }

    private final java.util.Set<String> hidden = new java.util.HashSet<>();

    private void swipeRemove(CaseItem item) {
        hidden.add(item.title);
        reload();
        UndoBar.show(this, R.string.undo_unfavorited, () -> {
            hidden.remove(item.title);
            reload();
        }, () -> {
            if (FavoritesManager.isFavorite(this, item.title)) FavoritesManager.toggleFavorite(this, item.title);
            hidden.remove(item.title);
            reload();
        });
    }

    @Override
    protected void onPause() {
        UndoBar.flush(this);
        super.onPause();
    }

    private void openDetail(CaseItem item, View row) {
        Intent i = new Intent(this, CaseDetailActivity.class);
        i.putExtra("case_id", item.id);
        i.putExtra("is_custom", item.custom);
        i.putExtra("case_title", item.title);
        ContainerTransition.launch(this, i, row, "case_" + item.id + item.title);
    }

    @Override
    public void finish() {
        super.finish();
        Motion.back(this);
    }
}
