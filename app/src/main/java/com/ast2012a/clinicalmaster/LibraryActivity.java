package com.ast2012a.clinicalmaster;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;

import com.google.android.material.appbar.MaterialToolbar;

public class LibraryActivity extends BaseActivity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_library);
        MaterialToolbar toolbar = findViewById(R.id.toolbar);
        toolbar.setNavigationOnClickListener(v -> finish());
        open(R.id.btn_search_all, UnifiedSearchActivity.class);
        open(R.id.btn_continue, ContinueReadingActivity.class);
        open(R.id.btn_sheets, PatientSheetsActivity.class);
        open(R.id.btn_notes, NotesActivity.class);
        open(R.id.btn_shelves, ShelvesActivity.class);
        open(R.id.btn_index, BookIndexActivity.class);
        open(R.id.btn_files, LocalFilesActivity.class);
        open(R.id.btn_favorites, FavoritesActivity.class);
        open(R.id.btn_pdf_reader, PdfViewerActivity.class);
    }

    private void open(int id, Class<?> target) {
        View tile = findViewById(id);
        Ui.applyPressFeedback(tile);
        tile.setOnClickListener(v -> {
            if (Ui.isDoubleClick()) return;
            startActivity(new Intent(this, target));
            Motion.forward(this);
        });
    }
}
