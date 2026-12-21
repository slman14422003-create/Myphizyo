package com.ast2012a.clinicalmaster;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

public class ShelvesActivity extends BaseActivity {
    private static final String STATE_FILTER = "filter";
    private static final String UNSORTED = "";
    private static final long MAX_BYTES = 512L * 1024 * 1024;

    private String filter;
    private BookRows adapter;
    private ActivityResultLauncher<String[]> picker;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        setContentView(R.layout.activity_book_list);
        ((MaterialToolbar) findViewById(R.id.toolbar)).setNavigationOnClickListener(v -> finish());
        ((TextView) findViewById(R.id.book_list_title)).setText(R.string.shelf_title);
        if (state != null) filter = state.getString(STATE_FILTER);
        picker = registerForActivityResult(new ActivityResultContracts.OpenDocument(), this::addPicked);
        adapter = new BookRows(this);
        ListView list = findViewById(R.id.book_list);
        list.setAdapter(adapter);
        list.setEmptyView(findViewById(R.id.book_empty));
        ((TextView) findViewById(R.id.book_empty)).setText(R.string.shelf_empty);
        findViewById(R.id.book_add).setOnClickListener(v -> chooseSource());
        findViewById(R.id.book_shelves).setOnClickListener(v -> manage());
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putString(STATE_FILTER, filter);
    }

    @Override
    protected void onResume() {
        super.onResume();
        render();
    }

    private void toast(int text) {
        Toast.makeText(this, text, Toast.LENGTH_SHORT).show();
    }

    private void chip(LinearLayout box, String label, String value) {
        TextView chip = new TextView(this, null, 0, R.style.Phizyo_Chip);
        chip.setText(label);
        boolean on = value == null ? filter == null : value.equals(filter);
        chip.setSelected(on);
        if (on) {
            chip.setTextColor(Ui.attr(this, R.attr.cmPrimary));
            chip.setTypeface(null, android.graphics.Typeface.BOLD);
        }
        chip.setOnClickListener(v -> {
            filter = value;
            render();
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
        lp.setMarginEnd(Ui.dp(this, 8));
        box.addView(chip, lp);
    }

    private void render() {
        JSONArray shelves = BookStore.shelves(this);
        if (filter != null && !filter.equals(UNSORTED) && BookStore.indexOf(shelves, "id", filter) < 0) filter = null;
        LinearLayout chips = findViewById(R.id.book_chips);
        chips.removeAllViews();
        chip(chips, getString(R.string.shelf_all), null);
        for (int i = 0; i < shelves.length(); i++) {
            JSONObject s = shelves.optJSONObject(i);
            chip(chips, s.optString("n"), s.optString("id"));
        }
        if (shelves.length() > 0) chip(chips, getString(R.string.shelf_unsorted), UNSORTED);

        adapter.rows.clear();
        JSONArray books = BookStore.books(this);
        for (int i = books.length() - 1; i >= 0; i--) {
            JSONObject book = books.optJSONObject(i);
            List<String> ids = ShelfUi.ids(book);
            List<String> names = new ArrayList<>();
            for (String id : ids) {
                int at = BookStore.indexOf(shelves, "id", id);
                if (at >= 0) names.add(shelves.optJSONObject(at).optString("n"));
            }
            if (filter != null && (filter.equals(UNSORTED) ? !names.isEmpty() : !ids.contains(filter))) continue;
            String src = book.optString("src");
            String title = book.optString("t");
            JSONArray entries = book.optJSONArray("x");
            BookRows.Row row = new BookRows.Row();
            row.title = title;
            row.sub = getString(R.string.shelf_entries, entries == null ? 0 : entries.length());
            if (!names.isEmpty()) row.sub = android.text.TextUtils.join(" \u2022 ", names) + " \u2022 " + row.sub;
            row.open = () -> open(src, title);
            row.more = () -> actions(src, title);
            adapter.rows.add(row);
        }
        adapter.notifyDataSetChanged();
    }

    private void open(String src, String title) {
        if (!BookStore.file(this, src).isFile()) {
            toast(R.string.shelf_missing);
            return;
        }
        startActivity(BookStore.open(this, src, title, -1));
    }

    private void actions(String src, String title) {
        String[] items = {getString(R.string.shelf_book_index), getString(R.string.shelf_choose),
                getString(R.string.shelf_remove_book)};
        new ClaudeDialog(this)
                .setTitle(title)
                .setItems(items, (d, which) -> {
                    if (which == 0) {
                        startActivity(new Intent(this, BookIndexActivity.class)
                                .putExtra(BookIndexActivity.EXTRA_SRC, src));
                    } else if (which == 1) {
                        ShelfUi.choose(this, src, this::render);
                    } else {
                        confirm(R.string.shelf_remove_ask, () -> {
                            if (!BookStore.remove(this, src)) toast(R.string.notes_failed);
                            render();
                        });
                    }
                })
                .show();
    }

    private void confirm(int message, Runnable yes) {
        new MaterialAlertDialogBuilder(this)
                .setMessage(message)
                .setPositiveButton(R.string.notes_delete, (d, w) -> yes.run())
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private void manage() {
        JSONArray shelves = BookStore.shelves(this);
        String[] names = new String[shelves.length() + 1];
        names[0] = "+ " + getString(R.string.shelf_new);
        for (int i = 0; i < shelves.length(); i++) names[i + 1] = shelves.optJSONObject(i).optString("n");
        new ClaudeDialog(this)
                .setTitle(getString(R.string.shelf_manage))
                .setItems(names, (d, which) -> {
                    if (which == 0) ShelfUi.newShelf(this, id -> render());
                    else editShelf(shelves.optJSONObject(which - 1));
                })
                .show();
    }

    private void editShelf(JSONObject shelf) {
        String id = shelf.optString("id");
        String[] items = {getString(R.string.shelf_rename), getString(R.string.notes_delete)};
        new ClaudeDialog(this)
                .setTitle(shelf.optString("n"))
                .setItems(items, (d, which) -> {
                    if (which == 0) {
                        PatientDialogs.showTextInput(this, getString(R.string.shelf_rename),
                                getString(R.string.shelf_name_hint), "", shelf.optString("n"), text -> {
                                    String name = text.trim();
                                    if (name.isEmpty()) return;
                                    if (!BookStore.renameShelf(this, id, name)) toast(R.string.notes_failed);
                                    render();
                                });
                    } else {
                        confirm(R.string.shelf_delete_ask, () -> {
                            if (!BookStore.removeShelf(this, id)) toast(R.string.notes_failed);
                            render();
                        });
                    }
                })
                .show();
    }

    private void chooseSource() {
        String[] items = {getString(R.string.shelf_from_files), getString(R.string.shelf_from_device)};
        new ClaudeDialog(this)
                .setTitle(getString(R.string.shelf_add_book))
                .setItems(items, (d, which) -> {
                    if (which == 0) pickLocal();
                    else picker.launch(new String[]{"application/pdf"});
                })
                .show();
    }

    private void pickLocal() {
        List<String> names = new ArrayList<>();
        for (LocalFile f : LocalFileStore.list(this)) {
            if ("pdf".equals(f.extension())) names.add(f.name);
        }
        if (names.isEmpty()) {
            toast(R.string.shelf_no_files);
            return;
        }
        new ClaudeDialog(this)
                .setTitle(getString(R.string.shelf_from_files))
                .setItems(names.toArray(new String[0]), (d, which) -> {
                    String name = names.get(which);
                    add(Uri.fromFile(LocalFileStore.file(this, name)), name);
                })
                .show();
    }

    private void addPicked(Uri uri) {
        if (uri != null) add(uri, null);
    }

    private void add(Uri uri, String knownName) {
        toast(R.string.shelf_adding);
        Context app = getApplicationContext();
        Bg.run(this, () -> importBook(app, uri, knownName), src -> {
            if (src.isEmpty()) {
                toast(R.string.notes_failed);
                return;
            }
            render();
            ShelfUi.choose(this, src, this::render);
        });
    }

    private static String importBook(Context c, Uri uri, String knownName) {
        File temp = null;
        try {
            temp = File.createTempFile("book_", ".pdf", c.getCacheDir());
            String name = knownName != null ? knownName : LocalFileStore.displayName(c, uri);
            try (InputStream in = "file".equals(uri.getScheme())
                    ? new FileInputStream(uri.getPath()) : c.getContentResolver().openInputStream(uri);
                 OutputStream out = new FileOutputStream(temp)) {
                if (in == null) return "";
                byte[] buf = new byte[64 * 1024];
                long total = 0;
                int n;
                while ((n = in.read(buf)) != -1) {
                    total += n;
                    if (total > MAX_BYTES) return "";
                    out.write(buf, 0, n);
                }
            }
            if (!isPdf(temp)) return "";
            List<PdfStructure.Entry> outline = null;
            try {
                outline = PdfStructure.read(c, temp, new AtomicBoolean()).outline;
            } catch (Exception | OutOfMemoryError ignored) {
            }
            String src = BookStore.add(c, temp, name, outline, null);
            return src == null ? "" : src;
        } catch (IOException | RuntimeException e) {
            return "";
        } finally {
            if (temp != null) temp.delete();
        }
    }

    private static boolean isPdf(File f) throws IOException {
        byte[] head = new byte[1024];
        try (InputStream in = new FileInputStream(f)) {
            int n = in.read(head);
            return n > 0 && new String(head, 0, n, java.nio.charset.StandardCharsets.ISO_8859_1).contains("%PDF-");
        }
    }
}
