package com.ast2012a.clinicalmaster;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;

import com.google.android.material.appbar.MaterialToolbar;

/** Library: favorites and the PDF reader for now; reference notes and deep search later. */
public class LibraryActivity extends BaseActivity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_library);
        MaterialToolbar toolbar = findViewById(R.id.toolbar);
        toolbar.setNavigationOnClickListener(v -> finish());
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
