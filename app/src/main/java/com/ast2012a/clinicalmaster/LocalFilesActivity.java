package com.ast2012a.clinicalmaster;

import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.text.format.DateFormat;
import android.text.format.Formatter;
import android.view.Gravity;
import android.view.View;
import android.webkit.MimeTypeMap;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.core.content.FileProvider;

import com.google.android.material.appbar.MaterialToolbar;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class LocalFilesActivity extends BaseActivity {
    private static final int SORT_DATE = 0;
    private static final int SORT_NAME = 1;
    private static final int SORT_SIZE = 2;

    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private final List<LocalFile> all = new ArrayList<>();
    private final List<LocalFile> shown = new ArrayList<>();
    private final Set<String> expanded = new HashSet<>();
    private BranchList tree;
    private TextView subtitle;
    private EditText search;
    private int sort = SORT_DATE;
    private boolean busy;
    private boolean importOpen;
    private boolean filesOpen = true;
    private boolean exportOpen;
    private String pendingExportName;

    private ActivityResultLauncher<String[]> pickFiles;
    private ActivityResultLauncher<Uri> pickFolder;
    private ActivityResultLauncher<Uri> exportFolder;
    private ActivityResultLauncher<String> exportLauncher;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_tree_screen);
        MaterialToolbar toolbar = findViewById(R.id.toolbar);
        toolbar.setNavigationOnClickListener(v -> finish());
        ((TextView) findViewById(R.id.tree_title)).setText(R.string.lf_title);
        subtitle = findViewById(R.id.tree_subtitle);
        subtitle.setVisibility(View.VISIBLE);
        findViewById(R.id.tree_bar).setBackground(TreeKit.pill(this, Ui.attr(this, R.attr.cmSurface1),
                Ui.attr(this, R.attr.cmStroke), 1f));
        search = findViewById(R.id.tree_search);
        search.setHint(R.string.lf_search_hint);
        View clear = findViewById(R.id.tree_clear);
        clear.setOnClickListener(v -> search.setText(""));
        tree = findViewById(R.id.tree_list);
        tree.setRoot(R.drawable.ic_folder, null);

        pickFiles = registerForActivityResult(new ActivityResultContracts.OpenMultipleDocuments(), uris -> {
            if (uris != null && !uris.isEmpty()) importFiles(uris);
        });
        pickFolder = registerForActivityResult(new ActivityResultContracts.OpenDocumentTree(), uri -> {
            if (uri != null) importFolder(uri);
        });
        exportFolder = registerForActivityResult(new ActivityResultContracts.OpenDocumentTree(), uri -> {
            if (uri != null) exportEverything(uri);
        });
        exportLauncher = registerForActivityResult(new ActivityResultContracts.CreateDocument("*/*"), uri -> {
            if (uri != null && pendingExportName != null) exportFile(pendingExportName, uri);
        });
        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void afterTextChanged(Editable s) {
                clear.setVisibility(s.length() > 0 ? View.VISIBLE : View.INVISIBLE);
                applyFilter();
            }
        });
        reload();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        io.shutdownNow();
    }

    private void reload() {
        all.clear();
        all.addAll(LocalFileStore.list(this));
        applyFilter();
        long total = LocalFileStore.totalSize(this);
        subtitle.setText(getString(R.string.lf_summary, all.size(), Formatter.formatShortFileSize(this, total)));
    }

    private void applyFilter() {
        String q = search.getText().toString().trim().toLowerCase(Locale.ROOT);
        shown.clear();
        for (LocalFile f : all) {
            if (q.isEmpty() || f.name.toLowerCase(Locale.ROOT).contains(q)) shown.add(f);
        }
        Comparator<LocalFile> cmp;
        if (sort == SORT_NAME) cmp = (a, b) -> a.name.compareToIgnoreCase(b.name);
        else if (sort == SORT_SIZE) cmp = (a, b) -> Long.compare(b.size, a.size);
        else cmp = (a, b) -> Long.compare(b.modified, a.modified);
        Collections.sort(shown, cmp);
        render();
    }

    private BranchList.Spec group(String key, int icon, String title, int count, boolean open, Runnable toggle) {
        return new BranchList.Spec(key, key + count + title, 0, () -> {
            TreeKit.Cap cap = TreeKit.capsule(this, TreeKit.GROUP, icon, title, null);
            if (count >= 0) TreeKit.addCount(this, cap, count);
            TreeKit.addChevron(this, cap);
            cap.setOpen(open, false);
            cap.view.setTag(open);
            cap.view.setOnClickListener(v -> {
                boolean now = !Boolean.TRUE.equals(cap.view.getTag());
                cap.view.setTag(now);
                cap.setOpen(now, true);
                toggle.run();
            });
            return cap.view;
        });
    }

    private BranchList.Spec action(String key, int depth, int icon, String title, String sub, boolean filled, Runnable run) {
        return new BranchList.Spec(key, title + "|" + sub, depth, () -> {
            TreeKit.Cap cap = TreeKit.capsule(this, filled ? TreeKit.FILLED : TreeKit.LEAF, icon, title, sub);
            cap.view.setOnClickListener(v -> tree.open(key, cap.view, () -> {
                if (!busy) run.run();
            }));
            return cap.view;
        });
    }

    private String sortName() {
        return getString(sort == SORT_NAME ? R.string.lf_sort_name : sort == SORT_SIZE ? R.string.lf_sort_size : R.string.lf_sort_date);
    }

    private void render() {
        if (tree == null) return;
        List<BranchList.Spec> specs = new ArrayList<>();
        specs.add(group("g:import", R.drawable.ic_download, getString(R.string.lf_group_import), -1, importOpen,
                () -> {
                    importOpen = !importOpen;
                    render();
                }));
        if (importOpen) {
            specs.add(action("import:files", 1, R.drawable.ic_plus, getString(R.string.lf_import_files), null, true,
                    () -> pickFiles.launch(new String[]{"*/*"})));
            specs.add(action("import:folder", 1, R.drawable.ic_folder, getString(R.string.lf_import_folder), null, false,
                    () -> pickFolder.launch(null)));
        }
        specs.add(group("g:files", R.drawable.ic_lib_layers, getString(R.string.lf_group_files), shown.size(), filesOpen,
                () -> {
                    filesOpen = !filesOpen;
                    render();
                }));
        if (filesOpen) {
            specs.add(action("sort", 1, R.drawable.ic_sliders, getString(R.string.lf_sort_title), sortName(), false,
                    this::showSortDialog));
            if (shown.isEmpty()) {
                specs.add(new BranchList.Spec("empty", "empty", 1, () -> {
                    TreeKit.Cap cap = TreeKit.capsule(this, TreeKit.LEAF, R.drawable.ic_folder,
                            getString(R.string.lf_empty_title), getString(R.string.lf_empty_body));
                    cap.view.setClickable(false);
                    return cap.view;
                }));
            }
            for (LocalFile f : shown) {
                final String name = f.name;
                String date = DateFormat.getMediumDateFormat(this).format(new Date(f.modified));
                String sub = Formatter.formatShortFileSize(this, f.size) + "  \u00B7  " + date;
                int icon = "pdf".equals(f.extension()) ? R.drawable.ic_pdf : R.drawable.ic_clipboard;
                String key = "f:" + name;
                specs.add(new BranchList.Spec(key, name + "|" + sub, 1, () -> {
                    TreeKit.Cap cap = TreeKit.capsule(this, TreeKit.LEAF, icon, name, sub);
                    TreeKit.addMore(this, cap, () -> {
                        if (!expanded.remove(name)) expanded.add(name);
                        render();
                    });
                    cap.view.setOnClickListener(v -> tree.open(key, cap.view, () -> open(f)));
                    cap.view.setOnLongClickListener(v -> {
                        showMore(f);
                        return true;
                    });
                    return cap.view;
                }));
                if (expanded.contains(name)) {
                    specs.add(new BranchList.Spec("s:" + name, "strip" + name, 2, () -> strip(f)));
                }
            }
        }
        specs.add(group("g:export", R.drawable.ic_share_out, getString(R.string.lf_group_export), -1, exportOpen,
                () -> {
                    exportOpen = !exportOpen;
                    render();
                }));
        if (exportOpen) {
            specs.add(action("export:all", 1, R.drawable.ic_backup, getString(R.string.lf_export_all), null, false,
                    () -> {
                        if (all.isEmpty()) {
                            Toast.makeText(this, R.string.lf_export_all_empty, Toast.LENGTH_SHORT).show();
                        } else {
                            exportFolder.launch(null);
                        }
                    }));
        }
        tree.submit(specs);
    }

    private View strip(LocalFile f) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        int s = TreeKit.dp(this, 44);
        Object[][] defs = {
                {R.drawable.ic_download, R.string.ui_open, false},
                {R.drawable.ic_edit, R.string.ui_rename, false},
                {R.drawable.ic_share_out, R.string.lf_share, false},
                {R.drawable.ic_copy_out, R.string.lf_export, false},
                {R.drawable.ic_trash, R.string.ui_delete, true}};
        Runnable[] runs = {() -> open(f), () -> rename(f), () -> share(f), () -> {
            pendingExportName = f.name;
            exportLauncher.launch(f.name);
        }, () -> confirmDelete(f)};
        for (int i = 0; i < defs.length; i++) {
            View v = TreeKit.actionDisc(this, (Integer) defs[i][0], getString((Integer) defs[i][1]),
                    (Boolean) defs[i][2], runs[i]);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(s, s);
            lp.setMarginEnd(TreeKit.dp(this, 10));
            row.addView(v, lp);
        }
        return row;
    }

    private void showSortDialog() {
        CharSequence[] items = {getString(R.string.lf_sort_date), getString(R.string.lf_sort_name), getString(R.string.lf_sort_size)};
        new ClaudeDialog(this)
                .setTitle(getString(R.string.lf_sort_title))
                .setSingleChoiceItems(items, sort, (d, which) -> {
                    sort = which;
                    applyFilter();
                    d.dismiss();
                })
                .show();
    }

    private void setBusy(boolean b) {
        busy = b;
        tree.setBusy(b);
    }

    private void exportEverything(Uri tree) {
        setBusy(true);
        io.execute(() -> {
            int n;
            try {
                n = LocalFileStore.exportAll(this, tree);
            } catch (Exception e) {
                n = 0;
            }
            final int done = n;
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                setBusy(false);
                Toast.makeText(this, done == 0 ? getString(R.string.lf_export_failed)
                        : getString(R.string.lf_export_all_done, done), Toast.LENGTH_LONG).show();
            });
        });
    }

    private void importFiles(List<Uri> uris) {
        setBusy(true);
        io.execute(() -> {
            int ok = 0;
            for (Uri u : uris) {
                try {
                    LocalFileStore.importUri(this, u, null);
                    ok++;
                } catch (Exception ignored) {
                }
            }
            final int done = ok;
            runOnUiThread(() -> finishImport(done, uris.size()));
        });
    }

    private void importFolder(Uri tree) {
        setBusy(true);
        io.execute(() -> {
            int n;
            try {
                n = LocalFileStore.importTree(this, tree);
            } catch (Exception e) {
                n = 0;
            }
            final int done = n;
            runOnUiThread(() -> finishImport(done, -1));
        });
    }

    private void finishImport(int ok, int requested) {
        if (isFinishing() || isDestroyed()) return;
        setBusy(false);
        reload();
        if (ok == 0) {
            Toast.makeText(this, R.string.lf_import_failed, Toast.LENGTH_LONG).show();
        } else if (requested > 0 && ok < requested) {
            Toast.makeText(this, getString(R.string.lf_import_partial, ok, requested), Toast.LENGTH_LONG).show();
        } else {
            Toast.makeText(this, getString(R.string.lf_imported, ok), Toast.LENGTH_SHORT).show();
        }
    }

    private Uri uriFor(String name) {
        return FileProvider.getUriForFile(this, getPackageName() + ".fileprovider", LocalFileStore.file(this, name));
    }

    private String mimeFor(LocalFile f) {
        String m = MimeTypeMap.getSingleton().getMimeTypeFromExtension(f.extension());
        return m != null ? m : "*/*";
    }

    private void open(LocalFile f) {
        if ("pdf".equals(f.extension())) {
            Intent i = new Intent(this, PdfViewerActivity.class);
            i.setAction(Intent.ACTION_VIEW);
            i.setData(uriFor(f.name));
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(PdfViewerActivity.internalOpen(i));
            Motion.forward(this);
            return;
        }
        Intent view = new Intent(Intent.ACTION_VIEW);
        view.setDataAndType(uriFor(f.name), mimeFor(f));
        view.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try {
            startActivity(view);
        } catch (ActivityNotFoundException e) {
            Toast.makeText(this, R.string.lf_no_app, Toast.LENGTH_LONG).show();
        }
    }

    private void share(LocalFile f) {
        Intent send = new Intent(Intent.ACTION_SEND);
        send.setType(mimeFor(f));
        send.putExtra(Intent.EXTRA_STREAM, uriFor(f.name));
        send.setClipData(ClipData.newRawUri(f.name, uriFor(f.name)));
        send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        startActivity(Intent.createChooser(send, getString(R.string.lf_share)));
    }

    private void exportFile(String name, Uri dest) {
        io.execute(() -> {
            boolean ok;
            try {
                LocalFileStore.exportTo(this, name, dest);
                ok = true;
            } catch (Exception e) {
                ok = false;
            }
            final boolean res = ok;
            runOnUiThread(() -> Toast.makeText(this, res ? R.string.lf_export_done : R.string.lf_export_failed, Toast.LENGTH_SHORT).show());
        });
    }

    private void rename(LocalFile f) {
        EditText input = new EditText(this);
        AppSheet.style(input);
        input.setText(f.name);
        input.setSingleLine(true);
        input.setBackgroundResource(R.drawable.bg_input_field);
        int pad = (int) (14 * getResources().getDisplayMetrics().density);
        input.setPadding(pad, pad, pad, pad);
        int dot = f.name.lastIndexOf('.');
        input.setSelection(0, dot > 0 ? dot : f.name.length());
        new ClaudeDialog(this)
                .setTitle(getString(R.string.lf_rename_title))
                .setView(input)
                .setPositiveButton(getString(R.string.ui_rename), (d, w) -> {
                    String err = LocalFileStore.rename(this, f.name, input.getText().toString());
                    if ("exists".equals(err)) {
                        Toast.makeText(this, R.string.lf_name_exists, Toast.LENGTH_SHORT).show();
                    } else if (err != null) {
                        Toast.makeText(this, R.string.lf_rename_failed, Toast.LENGTH_SHORT).show();
                    }
                    reload();
                })
                .setNegativeButton(getString(R.string.ui_cancel), null)
                .show();
    }

    private void confirmDelete(LocalFile f) {
        new ClaudeDialog(this)
                .setTitle(getString(R.string.lf_delete_title))
                .setMessage(getString(R.string.lf_delete_msg, f.name))
                .setDestructive(true)
                .setPositiveButton(getString(R.string.ui_delete), (d, w) -> {
                    LocalFileStore.delete(this, f.name);
                    reload();
                })
                .setNegativeButton(getString(R.string.ui_cancel), null)
                .show();
    }

    private void showMore(LocalFile f) {
        CharSequence[] items = {getString(R.string.lf_export)};
        new ClaudeDialog(this)
                .setTitle(f.name)
                .setItems(items, (d, which) -> {
                    pendingExportName = f.name;
                    exportLauncher.launch(f.name);
                })
                .show();
    }

    @Override
    public void finish() {
        super.finish();
        Motion.back(this);
    }
}
