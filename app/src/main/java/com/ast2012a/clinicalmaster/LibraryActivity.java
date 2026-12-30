package com.ast2012a.clinicalmaster;

import android.content.Intent;
import android.os.Bundle;

import com.google.android.material.appbar.MaterialToolbar;

public class LibraryActivity extends BaseActivity {
    private static final String STATE_OPEN = "library_open_groups";
    private LibraryTreeView tree;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_library);
        MaterialToolbar toolbar = findViewById(R.id.toolbar);
        toolbar.setNavigationOnClickListener(v -> finish());
        tree = findViewById(R.id.library_tree);

        LibraryTreeView.Node[] heroes = {
                new LibraryTreeView.Node("search", R.string.usearch_title,
                        R.drawable.ic_search, UnifiedSearchActivity.class, true),
                new LibraryTreeView.Node("research", R.string.lib_research,
                        R.drawable.ic_sparkle, ResearchActivity.class, false)
        };
        LibraryTreeView.Group[] groups = {
                new LibraryTreeView.Group(R.string.lib_g_discover, R.drawable.ic_lib_compass,
                        new LibraryTreeView.Node("continue", R.string.read_title,
                                R.drawable.ic_bookmark, ContinueReadingActivity.class, false),
                        new LibraryTreeView.Node("favorites", R.string.ui_favorites,
                                R.drawable.ic_star_filled, FavoritesActivity.class, false)),
                new LibraryTreeView.Group(R.string.lib_g_mine, R.drawable.ic_lib_layers,
                        new LibraryTreeView.Node("shelves", R.string.shelf_title,
                                R.drawable.ic_book, ShelvesActivity.class, false),
                        new LibraryTreeView.Node("index", R.string.index_title,
                                R.drawable.ic_list, BookIndexActivity.class, false),
                        new LibraryTreeView.Node("files", R.string.lf_title,
                                R.drawable.ic_folder, LocalFilesActivity.class, false),
                        new LibraryTreeView.Node("pdf", R.string.ui_pdf_reader,
                                R.drawable.ic_pdf, PdfViewerActivity.class, true)),
                new LibraryTreeView.Group(R.string.lib_g_work, R.drawable.ic_lib_briefcase,
                        new LibraryTreeView.Node("sheets", R.string.sheet_title,
                                R.drawable.ic_clipboard, PatientSheetsActivity.class, false),
                        new LibraryTreeView.Node("notes", R.string.notes_title,
                                R.drawable.ic_edit, NotesActivity.class, true))
        };
        tree.setData(heroes, groups, new LibraryTreeView.Listener() {
            @Override
            public void onOpen(LibraryTreeView.Node n) {
                if (Ui.isDoubleClick()) return;
                startActivity(new Intent(LibraryActivity.this, n.target));
                Motion.forward(LibraryActivity.this);
            }

            @Override
            public void onSettings(LibraryTreeView.Node n) {
                LibrarySheet.show(LibraryActivity.this, n.key, n.title);
            }
        });
        if (savedInstanceState != null) tree.setOpenMask(savedInstanceState.getInt(STATE_OPEN, 0));
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        if (tree != null) out.putInt(STATE_OPEN, tree.getOpenMask());
    }
}
