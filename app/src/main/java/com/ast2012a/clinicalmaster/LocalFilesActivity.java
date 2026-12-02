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
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.MimeTypeMap;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.FileProvider;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.appbar.MaterialToolbar;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class LocalFilesActivity extends AppCompatActivity {
    private static final int SORT_DATE = 0;
    private static final int SORT_NAME = 1;
    private static final int SORT_SIZE = 2;

    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private final List<LocalFile> all = new ArrayList<>();
    private final List<LocalFile> shown = new ArrayList<>();
    private Adapter adapter;
    private RecyclerView list;
    private View empty;
    private View progress;
    private TextView subtitle;
    private EditText search;
    private int sort = SORT_DATE;
    private String pendingExportName;

    private ActivityResultLauncher<String[]> pickFiles;
    private ActivityResultLauncher<Uri> pickFolder;
    private ActivityResultLauncher<String> exportLauncher;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_local_files);

        MaterialToolbar toolbar = findViewById(R.id.toolbar);
        toolbar.setNavigationOnClickListener(v -> finish());
        subtitle = findViewById(R.id.header_subtitle);
        list = findViewById(R.id.lf_list);
        empty = findViewById(R.id.lf_empty);
        progress = findViewById(R.id.lf_progress);
        search = findViewById(R.id.lf_search);

        adapter = new Adapter();
        list.setLayoutManager(new LinearLayoutManager(this));
        list.setAdapter(adapter);

        pickFiles = registerForActivityResult(new ActivityResultContracts.OpenMultipleDocuments(), uris -> {
            if (uris != null && !uris.isEmpty()) importFiles(uris);
        });
        pickFolder = registerForActivityResult(new ActivityResultContracts.OpenDocumentTree(), uri -> {
            if (uri != null) importFolder(uri);
        });
        exportLauncher = registerForActivityResult(new ActivityResultContracts.CreateDocument("*/*"), uri -> {
            if (uri != null && pendingExportName != null) exportFile(pendingExportName, uri);
        });

        findViewById(R.id.lf_import_files).setOnClickListener(v -> pickFiles.launch(new String[]{"*/*"}));
        findViewById(R.id.lf_import_folder).setOnClickListener(v -> pickFolder.launch(null));
        findViewById(R.id.lf_sort).setOnClickListener(v -> showSortDialog());
        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void afterTextChanged(Editable s) { applyFilter(); }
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
        adapter.notifyDataSetChanged();
        boolean none = shown.isEmpty();
        empty.setVisibility(none ? View.VISIBLE : View.GONE);
        list.setVisibility(none ? View.GONE : View.VISIBLE);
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

    private void setBusy(boolean busy) {
        progress.setVisibility(busy ? View.VISIBLE : View.GONE);
        findViewById(R.id.lf_import_files).setEnabled(!busy);
        findViewById(R.id.lf_import_folder).setEnabled(!busy);
    }

    private void importFiles(List<Uri> uris) {
        if (!StorageAccess.granted(this)) {
            StorageAccess.request(this);
            return;
        }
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
        if (!StorageAccess.granted(this)) {
            StorageAccess.request(this);
            return;
        }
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
            startActivity(i);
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

    private final class Adapter extends RecyclerView.Adapter<Adapter.Holder> {
        @NonNull
        @Override
        public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            return new Holder(LayoutInflater.from(parent.getContext()).inflate(R.layout.item_local_file, parent, false));
        }

        @Override
        public void onBindViewHolder(@NonNull Holder h, int position) {
            LocalFile f = shown.get(position);
            h.title.setText(f.name);
            String date = DateFormat.getMediumDateFormat(LocalFilesActivity.this).format(new Date(f.modified));
            h.meta.setText(Formatter.formatShortFileSize(LocalFilesActivity.this, f.size) + "  \u00B7  " + date);
            h.icon.setImageResource("pdf".equals(f.extension()) ? R.drawable.ic_pdf : R.drawable.ic_clipboard);
            h.root.setOnClickListener(v -> open(f));
            h.root.setOnLongClickListener(v -> {
                showMore(f);
                return true;
            });
            h.open.setOnClickListener(v -> open(f));
            h.rename.setOnClickListener(v -> rename(f));
            h.share.setOnClickListener(v -> share(f));
            h.delete.setOnClickListener(v -> confirmDelete(f));
        }

        @Override
        public int getItemCount() {
            return shown.size();
        }

        final class Holder extends RecyclerView.ViewHolder {
            final View root, open, rename, share, delete;
            final TextView title, meta;
            final ImageView icon;

            Holder(View v) {
                super(v);
                root = v.findViewById(R.id.row_root);
                title = v.findViewById(R.id.row_title);
                meta = v.findViewById(R.id.row_meta);
                icon = v.findViewById(R.id.row_icon);
                open = v.findViewById(R.id.btn_open);
                rename = v.findViewById(R.id.btn_rename);
                share = v.findViewById(R.id.btn_share);
                delete = v.findViewById(R.id.btn_delete);
            }
        }
    }

    @Override
    public void finish() {
        super.finish();
        Motion.back(this);
    }
}
