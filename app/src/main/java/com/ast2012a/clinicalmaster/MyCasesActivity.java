package com.ast2012a.clinicalmaster;

import android.content.Intent;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.textfield.TextInputEditText;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class MyCasesActivity extends BaseActivity implements CaseRowAdapter.Callback {
    private RecyclerView list;
    private View content;
    private View emptyBox;
    private View fab;
    private View noResults;
    private TextView headerSubtitle;
    private TextInputEditText searchField;
    private CaseRowAdapter adapter;
    private FloatingNavBar navBar;

    private List<CaseItem> all = new ArrayList<>();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        ContainerTransition.prepareSource(this);
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_my_cases);

        MaterialToolbar toolbar = findViewById(R.id.toolbar);
        toolbar.setNavigationOnClickListener(v -> finish());

        list = findViewById(R.id.cases_list);
        content = findViewById(R.id.cases_content);
        emptyBox = findViewById(R.id.empty_hint_container);
        fab = findViewById(R.id.fab_add_case);
        noResults = findViewById(R.id.cases_no_results);
        ((TextView) noResults.findViewById(R.id.empty_title)).setText(R.string.ui_empty_cases_search);
        noResults.findViewById(R.id.empty_body).setVisibility(View.GONE);
        noResults.findViewById(R.id.empty_action).setVisibility(View.GONE);
        headerSubtitle = findViewById(R.id.header_subtitle);
        searchField = findViewById(R.id.search_field);

        searchField.setHint(Tr.s("ابحث في حالاتك"));

        ((android.widget.ImageView) emptyBox.findViewById(R.id.empty_icon)).setImageResource(R.drawable.ic_folder);
        ((TextView) emptyBox.findViewById(R.id.empty_title)).setText(Tr.s("لا توجد حالات مخصصة بعد"));
        ((TextView) emptyBox.findViewById(R.id.empty_body)).setText(
                Tr.s("أضف بروتوكولك الخاص لأي حالة، وسيظهر هنا وفي نتائج البحث الرئيسية."));
        TextView emptyAction = emptyBox.findViewById(R.id.empty_action);
        emptyAction.setText(Tr.s("إضافة حالة"));
        emptyAction.setOnClickListener(v -> openAddCase());
        fab.setOnClickListener(v -> openAddCase());

        adapter = new CaseRowAdapter(this);
        list.setLayoutManager(new LinearLayoutManager(this));
        list.setItemViewCacheSize(8);
        list.setAdapter(adapter);

        searchField.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                applyFilter(false);
            }
        });

        emptyBox.setVisibility(View.GONE);
        navBar = BottomNavigator.attach(this, BottomNavigator.TAB_PROTOCOLS, list, fab, list);
        attachSwipe();
        showSkeleton();
    }

    private void showSkeleton() {
        android.view.ViewGroup parent = (android.view.ViewGroup) list.getParent();
        skeleton = new SkeletonView(this);
        parent.addView(skeleton, parent.indexOfChild(list),
                new android.widget.LinearLayout.LayoutParams(-1, 0, 1f));
        list.setVisibility(View.GONE);
    }

    private void hideSkeleton() {
        if (skeleton == null) return;
        ((android.view.ViewGroup) skeleton.getParent()).removeView(skeleton);
        skeleton = null;
        list.setVisibility(View.VISIBLE);
        if (Motion.animationsEnabled(this)) Ui.fadeInPlain(list, MotionTokens.DUR_QUICK);
    }

    private void attachSwipe() {
        new androidx.recyclerview.widget.ItemTouchHelper(
                new androidx.recyclerview.widget.ItemTouchHelper.SimpleCallback(0,
                        androidx.recyclerview.widget.ItemTouchHelper.START
                                | androidx.recyclerview.widget.ItemTouchHelper.END) {
                    @Override
                    public boolean onMove(@androidx.annotation.NonNull RecyclerView rv,
                                          @androidx.annotation.NonNull RecyclerView.ViewHolder a,
                                          @androidx.annotation.NonNull RecyclerView.ViewHolder b) {
                        return false;
                    }

                    @Override
                    public void onSwiped(@androidx.annotation.NonNull RecyclerView.ViewHolder holder, int direction) {
                        int position = holder.getBindingAdapterPosition();
                        CaseItem item = adapter.itemAt(position);
                        if (item == null) return;
                        if (direction == androidx.recyclerview.widget.ItemTouchHelper.END) {
                            FavoritesManager.toggleFavorite(MyCasesActivity.this, item.title);
                            adapter.notifyItemChanged(position);
                        } else {
                            swipeDelete(item);
                        }
                    }
                }).attachToRecyclerView(list);
    }

    private void swipeDelete(final CaseItem item) {
        final String id = String.valueOf(item.id);
        Ui.hapticDelete(list);
        hidden.add(id);
        applyFilter(false);
        UndoBar.show(this, R.string.undo_deleted, () -> {
            hidden.remove(id);
            applyFilter(false);
        }, () -> {
            DataManager.deleteCustomCase(this, item.id);
            hidden.remove(id);
            reload();
        });
    }

    @Override
    protected void onPause() {
        UndoBar.flush(this);
        super.onPause();
    }

    @Override
    protected void onResume() {
        super.onResume();
        reload();
        BottomNavigator.refreshBadge(this, navBar);
    }

    private final java.util.Set<String> hidden = new java.util.HashSet<>();
    private View skeleton;
    private int loadGen;
    private boolean loadedOnce;

    private void reload() {
        final int gen = ++loadGen;
        final android.content.Context app = getApplicationContext();
        Bg.run(this, () -> {
            List<CaseItem> loaded = new ArrayList<>(DataManager.loadCustomCases(app));
            Collections.reverse(loaded);
            return loaded;
        }, loaded -> {
            if (gen != loadGen) return;
            all = loaded;
            loadedOnce = true;
            hideSkeleton();

            boolean empty = all.isEmpty();
            content.setVisibility(empty ? View.GONE : View.VISIBLE);
            if (empty && emptyBox.getVisibility() != View.VISIBLE && Motion.animationsEnabled(this)) {
                Ui.fadeInPlain(emptyBox, MotionTokens.DUR_NORMAL);
            }
            emptyBox.setVisibility(empty ? View.VISIBLE : View.GONE);
            fab.setVisibility(empty ? View.GONE : View.VISIBLE);

            if (empty) {
                headerSubtitle.setVisibility(View.GONE);
            } else {
                headerSubtitle.setText(all.size() == 1 ? Tr.s("حالة واحدة") : all.size() + Tr.s(" حالة"));
                headerSubtitle.setVisibility(View.VISIBLE);
            }
            applyFilter(true);
        });
    }

    private void applyFilter(boolean animate) {
        String q = DataManager.normalize(searchField.getText() == null ? "" : searchField.getText().toString());
        List<CaseItem> shown = new ArrayList<>();
        for (CaseItem c : all) {
            if (!hidden.contains(String.valueOf(c.id)) && (q.isEmpty() || matches(c, q))) shown.add(c);
        }
        adapter.setItems(this, shown);
        noResults.setVisibility(!all.isEmpty() && shown.isEmpty() ? View.VISIBLE : View.GONE);
    }

    private boolean matches(CaseItem c, String q) {
        if (DataManager.normalize(c.title).contains(q)) return true;
        if (DataManager.normalize(c.searchBlob()).contains(q)) return true;
        for (String k : c.keywords) {
            if (DataManager.normalize(k).contains(q)) return true;
        }
        return false;
    }

    private void openAddCase() {
        startActivity(new Intent(this, AddEditCaseActivity.class));
        Motion.forward(this);
    }

    @Override
    public void onOpen(CaseItem item, View row) {
        Intent i = new Intent(this, CaseDetailActivity.class);
        i.putExtra("case_id", item.id);
        i.putExtra("case_title", item.title);
        i.putExtra("is_custom", true);
        ContainerTransition.launch(this, i, row, "case_" + item.id);
    }

    @Override
    public void onEdit(CaseItem item) {
        Intent i = new Intent(this, AddEditCaseActivity.class);
        i.putExtra("edit_case_id", item.id);
        startActivity(i);
        Motion.forward(this);
    }

    @Override
    public void onDelete(final CaseItem item) {
        new ClaudeDialog(this)
                .setTitle(Tr.s("تأكيد"))
                .setMessage(Tr.s("هل تريد حذف \"") + item.title + Tr.s("\" نهائيًا؟"))
                .setPositiveButton(Tr.s("حذف"), (dialog, which) -> {
                    DataManager.deleteCustomCase(this, item.id);
                    reload();
                })
                .setNegativeButton(Tr.s("إلغاء"), null)
                .show();
    }

    @Override
    public void onToggleFavorite(CaseItem item) {
        FavoritesManager.toggleFavorite(this, item.title);
        adapter.notifyDataSetChanged();
    }

    @Override
    public void finish() {
        super.finish();
        Motion.back(this);
    }
}
