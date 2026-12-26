package com.ast2012a.clinicalmaster;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.graphics.Typeface;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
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
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;

public class ShelvesActivity extends BaseActivity {
    private static final String STATE_CLOSED = "closed";
    private static final String UNSORTED = "";
    private static final String ALL = "*";
    private static final long MAX_BYTES = 512L * 1024 * 1024;

    private final Set<String> closed = new HashSet<>();
    private ActivityResultLauncher<String[]> picker;
    private LinearLayout box;
    private String lastSig = "";
    private boolean first = true;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        setContentView(R.layout.activity_shelves);
        ((MaterialToolbar) findViewById(R.id.toolbar)).setNavigationOnClickListener(v -> finish());
        if (state != null) {
            ArrayList<String> saved = state.getStringArrayList(STATE_CLOSED);
            if (saved != null) closed.addAll(saved);
        }
        picker = registerForActivityResult(new ActivityResultContracts.OpenDocument(), this::addPicked);
        box = findViewById(R.id.shelves_box);
        FrameLayout emptyDisc = findViewById(R.id.shelves_empty_disc);
        emptyDisc.addView(TreeKit.disc(this, R.drawable.ic_book, TreeKit.dp(this, 84), true));
        LinearLayout dock = findViewById(R.id.shelves_dock);
        TreeKit.Cap add = TreeKit.capsule(this, TreeKit.FILLED, R.drawable.ic_plus, getString(R.string.shelf_add_book), null);
        add.view.setOnClickListener(v -> chooseSource());
        TreeKit.Cap manage = TreeKit.capsule(this, TreeKit.HERO, R.drawable.ic_sliders, getString(R.string.shelf_manage), null);
        manage.view.setOnClickListener(v -> manage());
        LinearLayout.LayoutParams l1 = new LinearLayout.LayoutParams(0, -2, 1f);
        l1.setMarginEnd(TreeKit.dp(this, 10));
        dock.addView(add.view, l1);
        dock.addView(manage.view, new LinearLayout.LayoutParams(0, -2, 1f));
        if (TreeKit.animOn(this)) {
            dock.setAlpha(0f);
            dock.setTranslationY(TreeKit.dp(this, 60));
            dock.animate().alpha(1f).translationY(0f).setStartDelay(260).setDuration(MotionTokens.DUR_SLOW)
                    .setInterpolator(MotionTokens.ENTER).start();
        }
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putStringArrayList(STATE_CLOSED, new ArrayList<>(closed));
    }

    @Override
    protected void onResume() {
        super.onResume();
        render(false);
    }

    private void toast(int text) {
        Toast.makeText(this, text, Toast.LENGTH_SHORT).show();
    }

    private TextView titleView(String text) {
        TextView t = TreeKit.label(this, text, 12.5f, true, 2);
        t.setGravity(Gravity.CENTER_HORIZONTAL);
        t.setTextAlignment(View.TEXT_ALIGNMENT_CENTER);
        t.setPadding(0, 0, 0, 0);
        return t;
    }

    private View coverView(String src, String title) {
        FrameLayout f = new FrameLayout(this);
        BookCoverView cover = new BookCoverView(this);
        cover.setTitle(title);
        f.addView(cover, new FrameLayout.LayoutParams(-1, -1));
        ImageView more = new ImageView(this);
        more.setImageResource(R.drawable.ic_more_vert);
        more.setImageTintList(android.content.res.ColorStateList.valueOf(0xFFFFFFFF));
        int p = TreeKit.dp(this, 5);
        more.setPadding(p, p, p, p);
        android.graphics.drawable.GradientDrawable d = new android.graphics.drawable.GradientDrawable();
        d.setShape(android.graphics.drawable.GradientDrawable.OVAL);
        d.setColor(0x88000000);
        more.setBackground(d);
        more.setContentDescription(getString(R.string.ui_more));
        more.setOnClickListener(v -> actions(src, title));
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(TreeKit.dp(this, 28), TreeKit.dp(this, 28),
                Gravity.TOP | Gravity.END);
        lp.setMargins(TreeKit.dp(this, 6), TreeKit.dp(this, 6), TreeKit.dp(this, 6), TreeKit.dp(this, 6));
        f.addView(more, lp);
        f.setClickable(true);
        f.setOnClickListener(v -> {
            if (!Ui.isDoubleClick()) open(src, title);
        });
        f.setOnLongClickListener(v -> {
            actions(src, title);
            return true;
        });
        Ui.applyPressFeedback(f);
        BookCovers.load(this, src, cover::setBitmap);
        return f;
    }

    private void section(String id, String name, int icon, List<JSONObject> books, boolean editable, JSONObject shelf, boolean animate) {
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        TreeKit.Cap cap = TreeKit.capsule(this, TreeKit.GROUP, icon, name, null);
        TreeKit.addCount(this, cap, books.size());
        if (editable) TreeKit.addMore(this, cap, () -> editShelf(shelf));
        TreeKit.addChevron(this, cap);
        boolean open = !closed.contains(id);
        cap.setOpen(open, false);
        LinearLayout.LayoutParams hl = new LinearLayout.LayoutParams(-1, -2);
        wrap.addView(cap.view, hl);
        ShelfGridView grid = new ShelfGridView(this);
        grid.setPadding(TreeKit.dp(this, 6), TreeKit.dp(this, 18), TreeKit.dp(this, 6), 0);
        for (JSONObject book : books) {
            String src = book.optString("src");
            String title = book.optString("t");
            grid.addBook(coverView(src, title), titleView(title));
        }
        grid.setOpen(open, false);
        wrap.addView(grid, new LinearLayout.LayoutParams(-1, -2));
        cap.view.setOnClickListener(v -> {
            boolean now = !grid.isOpen();
            if (now) closed.remove(id);
            else closed.add(id);
            cap.setOpen(now, true);
            grid.setOpen(now, true);
        });
        LinearLayout.LayoutParams wl = new LinearLayout.LayoutParams(-1, -2);
        wl.bottomMargin = TreeKit.dp(this, 22);
        box.addView(wrap, wl);
        if (animate) {
            int idx = box.getChildCount() - 1;
            wrap.setAlpha(0f);
            wrap.setTranslationY(TreeKit.dp(this, 24));
            wrap.animate().alpha(1f).translationY(0f).setStartDelay(Math.min(idx, 5) * 90L)
                    .setDuration(MotionTokens.DUR_SLOW).setInterpolator(MotionTokens.ENTER).start();
            if (open) grid.playEnter();
        }
    }

    private void render(boolean force) {
        JSONArray shelves = BookStore.shelves(this);
        JSONArray books = BookStore.books(this);
        String sig = shelves.toString() + books.toString();
        if (!force && sig.equals(lastSig)) return;
        lastSig = sig;
        boolean animate = first || TreeKit.animOn(this);
        first = false;
        box.removeAllViews();
        findViewById(R.id.shelves_empty).setVisibility(books.length() == 0 ? View.VISIBLE : View.GONE);
        findViewById(R.id.shelves_scroll).setVisibility(books.length() == 0 ? View.GONE : View.VISIBLE);
        if (books.length() == 0) return;
        if (shelves.length() == 0) {
            List<JSONObject> all = new ArrayList<>();
            for (int i = books.length() - 1; i >= 0; i--) all.add(books.optJSONObject(i));
            section(ALL, getString(R.string.shelf_all), R.drawable.ic_book, all, false, null, animate);
            return;
        }
        List<JSONObject> unsorted = new ArrayList<>();
        for (int i = books.length() - 1; i >= 0; i--) {
            JSONObject book = books.optJSONObject(i);
            boolean any = false;
            for (String id : ShelfUi.ids(book)) {
                if (BookStore.indexOf(shelves, "id", id) >= 0) any = true;
            }
            if (!any) unsorted.add(book);
        }
        for (int s = 0; s < shelves.length(); s++) {
            JSONObject shelf = shelves.optJSONObject(s);
            String id = shelf.optString("id");
            List<JSONObject> list = new ArrayList<>();
            for (int i = books.length() - 1; i >= 0; i--) {
                JSONObject book = books.optJSONObject(i);
                if (ShelfUi.ids(book).contains(id)) list.add(book);
            }
            section(id, shelf.optString("n"), R.drawable.ic_lib_layers, list, true, shelf, animate);
        }
        if (!unsorted.isEmpty()) {
            section(UNSORTED, getString(R.string.shelf_unsorted), R.drawable.ic_folder, unsorted, false, null, animate);
        }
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
                        ShelfUi.choose(this, src, () -> render(true));
                    } else {
                        confirm(R.string.shelf_remove_ask, () -> {
                            if (!BookStore.remove(this, src)) toast(R.string.notes_failed);
                            render(true);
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
                    if (which == 0) ShelfUi.newShelf(this, id -> render(true));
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
                                    render(true);
                                });
                    } else {
                        confirm(R.string.shelf_delete_ask, () -> {
                            if (!BookStore.removeShelf(this, id)) toast(R.string.notes_failed);
                            render(true);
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
            render(true);
            ShelfUi.choose(this, src, () -> render(true));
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
