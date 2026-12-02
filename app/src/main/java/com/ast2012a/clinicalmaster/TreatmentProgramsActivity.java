package com.ast2012a.clinicalmaster;

import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.textfield.TextInputEditText;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class TreatmentProgramsActivity extends AppCompatActivity {
    private LinearLayout container;
    private View content;
    private View emptyBox;
    private View fab;
    private View noResults;
    private TextView headerSubtitle;
    private TextInputEditText searchField;
    private LayoutInflater inflater;
    private FloatingNavBar navBar;

    private List<TreatmentProgram> all = new ArrayList<>();

    private static final long SEARCH_DEBOUNCE_MS = 180;
    private final Handler searchHandler = new Handler(Looper.getMainLooper());
    private final Runnable renderListRunnable = this::renderList;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        ContainerTransition.prepareSource(this);
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_treatment_programs);
        inflater = LayoutInflater.from(this);

        MaterialToolbar toolbar = findViewById(R.id.toolbar);
        toolbar.setNavigationOnClickListener(v -> finish());

        container = findViewById(R.id.programs_container);
        content = findViewById(R.id.programs_content);
        emptyBox = findViewById(R.id.programs_empty_container);
        fab = findViewById(R.id.fab_add_program);
        noResults = findViewById(R.id.programs_no_results);
        ((TextView) noResults.findViewById(R.id.empty_title)).setText(R.string.ui_empty_programs_search);
        noResults.findViewById(R.id.empty_body).setVisibility(View.GONE);
        noResults.findViewById(R.id.empty_action).setVisibility(View.GONE);
        headerSubtitle = findViewById(R.id.header_subtitle);
        searchField = findViewById(R.id.search_field);

        searchField.setHint(Tr.s("ابحث في برامج العلاج"));

        ((android.widget.ImageView) emptyBox.findViewById(R.id.empty_icon)).setImageResource(R.drawable.ic_clipboard);
        ((TextView) emptyBox.findViewById(R.id.empty_title)).setText(Tr.s("لا توجد برامج علاج بعد"));
        ((TextView) emptyBox.findViewById(R.id.empty_body)).setText(
                Tr.s("اكتب خطة علاج متكاملة: التشخيص والأهداف والمراحل والتمارين، ثم أسندها لأي مريض."));
        TextView emptyAction = emptyBox.findViewById(R.id.empty_action);
        emptyAction.setText(Tr.s("برنامج جديد"));
        emptyAction.setOnClickListener(v -> openAddProgram());
        fab.setOnClickListener(v -> openAddProgram());
        Motion.fabIn(fab);

        searchField.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                searchHandler.removeCallbacks(renderListRunnable);
                searchHandler.postDelayed(renderListRunnable, SEARCH_DEBOUNCE_MS);
            }
        });

        emptyBox.setVisibility(View.GONE);
        navBar = BottomNavigator.attach(this, BottomNavigator.TAB_PROGRAMS,
                (View) container.getParent(), fab, container);
    }

    @Override
    protected void onResume() {
        super.onResume();
        reload();
        BottomNavigator.refreshBadge(this, navBar);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        searchHandler.removeCallbacks(renderListRunnable);
    }

    @Override
    public void finish() {
        super.finish();
        Motion.back(this);
    }

    private void openAddProgram() {
        startActivity(new Intent(this, AddEditTreatmentProgramActivity.class));
        Motion.forward(this);
    }

    private int loadGen;
    private boolean loadedOnce;

    private void reload() {
        final int gen = ++loadGen;
        final android.content.Context app = getApplicationContext();
        Bg.run(this, () -> {
            List<TreatmentProgram> loaded = new ArrayList<>(TreatmentProgramManager.loadPrograms(app));
            Collections.reverse(loaded);
            return loaded;
        }, loaded -> {
            if (gen != loadGen) return;
            all = loaded;
            boolean first = !loadedOnce;
            loadedOnce = true;

            boolean empty = all.isEmpty();
            content.setVisibility(empty ? View.GONE : View.VISIBLE);
            emptyBox.setVisibility(empty ? View.VISIBLE : View.GONE);
            fab.setVisibility(empty ? View.GONE : View.VISIBLE);

            if (empty) {
                headerSubtitle.setVisibility(View.GONE);
            } else {
                headerSubtitle.setText(all.size() == 1 ? Tr.s("برنامج واحد") : all.size() + Tr.s(" برامج"));
                headerSubtitle.setVisibility(View.VISIBLE);
            }
            renderList();
            if (first && !empty) Motion.staggerIn(container);
        });
    }

    private void renderList() {
        String q = DataManager.normalize(searchField.getText() == null ? "" : searchField.getText().toString());
        List<TreatmentProgram> shown = new ArrayList<>();
        for (TreatmentProgram t : all) {
            if (q.isEmpty() || matches(t, q)) shown.add(t);
        }

        container.removeAllViews();
        for (TreatmentProgram t : shown) container.addView(buildRow(t));
        noResults.setVisibility(!all.isEmpty() && shown.isEmpty() ? View.VISIBLE : View.GONE);
    }

    private boolean matches(TreatmentProgram t, String q) {
        return DataManager.normalize(t.searchBlob()).contains(q);
    }

    private View buildRow(final TreatmentProgram t) {
        View row = inflater.inflate(R.layout.item_treatment_program_row, container, false);
        Ui.applyPressFeedback(row);

        ((TextView) row.findViewById(R.id.program_title)).setText(
                BidiText.fix(t.title.trim().isEmpty() ? getString(R.string.untitled_program) : t.title.trim()));

        TextView diagnosis = row.findViewById(R.id.program_diagnosis);
        if (t.diagnosis.trim().isEmpty()) {
            diagnosis.setVisibility(View.GONE);
        } else {
            diagnosis.setText(BidiText.fix("" + t.diagnosis.trim().replace('\n', ' ')));
            diagnosis.setVisibility(View.VISIBLE);
        }

        TextView meta = row.findViewById(R.id.program_meta);
        StringBuilder metaText = new StringBuilder();
        String regions = CaseItem.joinList(t.regions);
        if (!regions.isEmpty()) metaText.append(regions);
        if (t.durationWeeks > 0) {
            if (metaText.length() > 0) metaText.append(" \u00b7 ");
            metaText.append(getString(R.string.fmt_weeks, t.durationWeeks));
        }
        if (t.sessionsPerWeek > 0) {
            if (metaText.length() > 0) metaText.append(" \u00b7 ");
            metaText.append(getString(R.string.fmt_per_week, t.sessionsPerWeek));
        }
        if (metaText.length() == 0) {
            meta.setVisibility(View.GONE);
        } else {
            meta.setText(BidiText.fix(metaText.toString()));
            meta.setVisibility(View.VISIBLE);
        }

        TextView goals = row.findViewById(R.id.program_goals);
        if (t.goals.trim().isEmpty()) {
            goals.setVisibility(View.GONE);
        } else {
            goals.setText(BidiText.fix(t.goals.trim().replace('\n', ' ')));
            goals.setVisibility(View.VISIBLE);
        }

        ((TextView) row.findViewById(R.id.program_date)).setText(BidiText.fix(Fmt.date(t.createdAt)));

        row.setOnClickListener(v -> {
            Intent i = new Intent(this, TreatmentProgramDetailActivity.class);
            i.putExtra("program_id", t.id);
            startActivity(i);
            Motion.forward(this);
        });
        row.findViewById(R.id.program_btn_edit).setOnClickListener(v -> {
            Intent i = new Intent(this, AddEditTreatmentProgramActivity.class);
            i.putExtra("edit_program_id", t.id);
            startActivity(i);
            Motion.forward(this);
        });
        row.findViewById(R.id.program_btn_delete).setOnClickListener(v -> confirmDelete(t));

        Ui.applyPressFeedback(row);
        Ui.applyPressFeedback(row.findViewById(R.id.program_btn_edit));
        Ui.applyPressFeedback(row.findViewById(R.id.program_btn_delete));
        return row;
    }

    private void confirmDelete(final TreatmentProgram t) {
        new ClaudeDialog(this)
                .setTitle(Tr.s("حذف برنامج العلاج"))
                .setMessage(Tr.s("هل تريد حذف \"") + t.title + Tr.s("\" نهائيًا؟"))
                .setPositiveButton(Tr.s("حذف"), (dialog, which) -> {
                    TreatmentProgramManager.deleteProgram(this, t.id);
                    Toast.makeText(this, Tr.s("تم الحذف."), Toast.LENGTH_SHORT).show();
                    reload();
                })
                .setNegativeButton(Tr.s("إلغاء"), null)
                .show();
    }
}
