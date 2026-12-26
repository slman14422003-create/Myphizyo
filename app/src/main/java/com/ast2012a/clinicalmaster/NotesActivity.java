package com.ast2012a.clinicalmaster;

import android.Manifest;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.drawable.BitmapDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.LruCache;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.core.app.NotificationManagerCompat;
import androidx.core.content.ContextCompat;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public class NotesActivity extends BaseActivity {
    static final String EXTRA_QUERY = "query";
    static final String EXTRA_LINK_KIND = "link_kind";
    static final String EXTRA_LINK_ID = "link_id";
    static final String EXTRA_LINK_NAME = "link_name";
    static final String FILE = "library_notes.json";
    private static final int[] COLORS = {0xFF2EDDB8, 0xFFFF9F0A, 0xFFFF453A, 0xFF0A84FF};
    private static String pendingExport = "";

    private final LruCache<String, Bitmap> thumbs = new LruCache<>(24);
    static final String EXTRA_NEW = "new_note";
    private final java.util.Set<String> hidden = new java.util.HashSet<>();
    private boolean loaded;
    private boolean openPending;
    private int loadGen;
    private JSONArray notes;
    private EditText search;
    private BranchList tree;
    private ActivityResultLauncher<String> exporter;
    private ActivityResultLauncher<String[]> picker;
    private ActivityResultLauncher<String> permission;

    private android.app.Dialog editor;
    private AppSheet editorSheet;
    private List<String> draftImages;
    private List<String> draftAdded;
    private long draftReminder;
    private List<JSONObject> draftLinks;
    private JSONObject presetLink;
    private LinearLayout strip;

    static synchronized JSONArray load(Context c) {
        try {
            byte[] bytes = LocalIo.read(c, FILE);
            String json = bytes != null ? new String(bytes, java.nio.charset.StandardCharsets.UTF_8)
                    : c.getSharedPreferences("library_notes", Context.MODE_PRIVATE).getString("notes", "[]");
            JSONArray all = new JSONArray(json);
            boolean changed = false;
            for (int i = 0; i < all.length(); i++) {
                JSONObject n = all.optJSONObject(i);
                if (n != null && !n.has("id")) {
                    n.put("id", UUID.randomUUID().toString());
                    changed = true;
                }
            }
            if (changed) store(c, all);
            return all;
        } catch (java.io.IOException | JSONException e) {
            return new JSONArray();
        }
    }

    static synchronized boolean store(Context c, JSONArray all) {
        try {
            LocalIo.writeAtomic(c, FILE, all.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8));
            return true;
        } catch (java.io.IOException e) {
            return false;
        }
    }

    private static boolean matches(JSONObject n, String query) {
        String all = DataManager.normalize(n.optString("t") + " " + n.optString("g") + " " + n.optString("b"));
        String[] words = all.split("\\s+");
        for (String term : DataManager.normalize(query).trim().split("\\s+")) {
            if (!all.contains(term) && !DataManager.fuzzyIncludes(words, term)) return false;
        }
        return true;
    }

    static int count(Context c, String query) {
        JSONArray all = load(c);
        int count = 0;
        for (int i = 0; i < all.length(); i++) {
            JSONObject n = all.optJSONObject(i);
            if (n != null && matches(n, query)) count++;
        }
        return count;
    }

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        setContentView(R.layout.activity_tree_screen);
        ((TextView) findViewById(R.id.tree_title)).setText(R.string.notes_title);
        ((MaterialToolbar) findViewById(R.id.toolbar)).setNavigationOnClickListener(v -> finish());
        exporter = registerForActivityResult(new ActivityResultContracts.CreateDocument("application/pdf"), this::export);
        picker = registerForActivityResult(new ActivityResultContracts.OpenMultipleDocuments(), this::attach);
        permission = registerForActivityResult(new ActivityResultContracts.RequestPermission(), granted -> {
            if (!granted) toast(R.string.note_reminder_blocked);
        });
        notes = new JSONArray();
        openPending = state == null;
        search = findViewById(R.id.tree_search);
        search.setHint(R.string.notes_search);
        findViewById(R.id.tree_bar).setBackground(TreeKit.pill(this, Ui.attr(this, R.attr.cmSurface1),
                Ui.attr(this, R.attr.cmStroke), 1f));
        android.view.View clear = findViewById(R.id.tree_clear);
        clear.setOnClickListener(v -> search.setText(""));
        tree = findViewById(R.id.tree_list);
        tree.setRoot(R.drawable.ic_edit, null);
        LinearLayout dock = findViewById(R.id.tree_dock);
        dock.setVisibility(android.view.View.VISIBLE);
        TreeKit.Cap add = TreeKit.capsule(this, TreeKit.FILLED, R.drawable.ic_plus, getString(R.string.notes_add), null);
        add.view.setOnClickListener(v -> {
            if (loaded) edit(null);
        });
        dock.addView(add.view, new LinearLayout.LayoutParams(-1, -2));
        String query = getIntent().getStringExtra(EXTRA_QUERY);
        if (query != null) search.setText(query);
        search.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            public void onTextChanged(CharSequence s, int a, int b, int c) { }
            public void afterTextChanged(Editable s) {
                clear.setVisibility(s.length() > 0 ? android.view.View.VISIBLE : android.view.View.INVISIBLE);
                render();
            }
        });
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        loadGen++;
        notes = load(this);
        loaded = true;
        openPending = false;
        openFrom(intent);
    }

    private void refresh() {
        final int gen = ++loadGen;
        final Context app = getApplicationContext();
        if (!loaded) tree.setBusy(true);
        Bg.run(this, () -> load(app), all -> {
            if (gen != loadGen) return;
            notes = all;
            loaded = true;
            tree.setBusy(false);
            render();
            if (openPending) {
                openPending = false;
                openFrom(getIntent());
            }
        });
    }

    @Override
    protected void onPause() {
        UndoBar.flush(this);
        super.onPause();
    }

    private void openFrom(Intent intent) {
        if (intent.getBooleanExtra(EXTRA_NEW, false) && editor == null) {
            intent.removeExtra(EXTRA_NEW);
            edit(null);
            return;
        }
        String linkKind = intent.getStringExtra(EXTRA_LINK_KIND);
        if (linkKind != null && editor == null) {
            presetLink = NoteLinks.link(linkKind, intent.getStringExtra(EXTRA_LINK_ID), intent.getStringExtra(EXTRA_LINK_NAME));
            intent.removeExtra(EXTRA_LINK_KIND);
            edit(null);
            return;
        }
        String id = intent.getStringExtra(NoteReminders.EXTRA_ID);
        if (id == null || editor != null) return;
        int at = indexOf(id);
        if (at >= 0) edit(notes.optJSONObject(at));
    }

    @Override
    protected void onResume() {
        super.onResume();
        refresh();
    }

    private void toast(int text) {
        Toast.makeText(this, text, Toast.LENGTH_SHORT).show();
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private int indexOf(String id) {
        for (int i = 0; i < notes.length(); i++) {
            JSONObject n = notes.optJSONObject(i);
            if (n != null && id.equals(n.optString("id"))) return i;
        }
        return -1;
    }

    private Bitmap thumb(JSONObject n) {
        List<String> images = NoteMedia.images(n);
        boolean clip = n.has("img");
        if (!clip && images.isEmpty()) return null;
        String key = clip ? n.optString("id") : images.get(0);
        Bitmap b = thumbs.get(key);
        if (b == null) {
            b = clip ? NoteMedia.decode(n.optString("img"), 800)
                    : NoteMedia.decode(NoteMedia.file(this, NoteMedia.IMAGES, key), 800);
            if (b != null) thumbs.put(key, b);
        }
        return b;
    }

    private BitmapDrawable fitted(Bitmap b, int maxWidth, int maxHeight) {
        BitmapDrawable d = new BitmapDrawable(getResources(), b);
        float scale = Math.min((float) maxWidth / b.getWidth(), (float) maxHeight / b.getHeight());
        d.setBounds(0, 0, Math.round(b.getWidth() * scale), Math.round(b.getHeight() * scale));
        return d;
    }

    private void render() {
        if (tree == null || !loaded) return;
        String query = search.getText().toString().trim();
        List<BranchList.Spec> specs = new ArrayList<>();
        for (int i = notes.length() - 1; i >= 0; i--) {
            final JSONObject n = notes.optJSONObject(i);
            if (n == null || hidden.contains(n.optString("id"))
                    || (!query.isEmpty() && !matches(n, query))) continue;
            final String id = n.optString("id");
            final String key = "n:" + id;
            specs.add(new BranchList.Spec(key, n.toString(), 0, () -> {
                String tags = n.optString("g");
                String sub = tags;
                if (n.optLong("r") > 0) {
                    String r = getString(R.string.note_reminder_at, Fmt.dateTime(n.optLong("r")));
                    sub = sub.isEmpty() ? r : sub + "\n" + r;
                }
                String title = n.optString("t");
                int color = COLORS[n.optInt("c") % COLORS.length];
                TreeKit.Cap cap = TreeKit.capsule(this, TreeKit.LEAF, 0, title.isEmpty() ? "-" : title, sub);
                cap.sub.setMaxLines(2);
                cap.view.addView(TreeKit.colorDisc(this, R.drawable.ic_edit, dp(34), color), 0);
                if (n.has("img") || !NoteMedia.images(n).isEmpty()) {
                    TreeKit.addThumbAsync(this, cap, () -> thumb(n), true);
                }
                cap.view.setOnClickListener(v -> tree.open(key, cap.view, () -> edit(n)));
                SwipeRow.attach(cap.view, () -> swipeDelete(id));
                return cap.view;
            }));
        }
        tree.submit(specs);
    }

    private EditText field(LinearLayout box, int hint, String value) {
        TextView label = new TextView(this);
        label.setText(hint);
        label.setTextSize(13f);
        label.setTextColor(getColor(R.color.text_secondary));
        label.setPadding(dp(4), dp(10), dp(4), dp(6));
        box.addView(label, -1, -2);
        EditText e = new EditText(this);
        e.setText(value);
        e.setContentDescription(getString(hint));
        AppSheet.style(e);
        box.addView(e, -1, -2);
        return e;
    }

    private TextView action(LinearLayout box, int label) {
        TextView t = new TextView(this);
        t.setText(label);
        t.setTextSize(15f);
        t.setTextColor(getColor(R.color.text_primary));
        t.setGravity(android.view.Gravity.CENTER_VERTICAL);
        t.setMinHeight(dp(52));
        t.setPadding(dp(16), dp(8), dp(16), dp(8));
        t.setBackground(TreeKit.pill(this, Ui.attr(this, R.attr.cmSurface1), Ui.attr(this, R.attr.cmStroke), 1f));
        int icon = label == R.string.note_add_images ? R.drawable.ic_plus
                : label == R.string.note_reminder_set ? R.drawable.ic_bell
                : label == R.string.note_reminder_remove ? R.drawable.ic_trash
                : label == R.string.note_links_set ? R.drawable.ic_users : R.drawable.ic_book;
        t.setCompoundDrawablesRelativeWithIntrinsicBounds(icon, 0, 0, 0);
        t.setCompoundDrawablePadding(dp(12));
        t.setCompoundDrawableTintList(android.content.res.ColorStateList.valueOf(Ui.attr(this, R.attr.cmPrimary)));
        Ui.applyPressFeedback(t);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.topMargin = dp(8);
        box.addView(t, p);
        return t;
    }

    private void edit(JSONObject existing) {
        if (editor != null) return;
        boolean fresh = existing == null;
        JSONObject old = fresh ? new JSONObject() : existing;
        String id = fresh ? UUID.randomUUID().toString() : old.optString("id");
        List<String> before = NoteMedia.images(old);
        List<String> images = new ArrayList<>(before);
        List<String> added = new ArrayList<>();
        draftImages = images;
        draftAdded = added;
        draftReminder = old.optLong("r");
        draftLinks = NoteLinks.links(old);
        if (fresh && presetLink != null) {
            draftLinks.add(presetLink);
            presetLink = null;
        }

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(0, 0, 0, dp(4));
        if (old.has("img")) clip(box, old);
        EditText title = field(box, R.string.notes_name, old.optString("t"));
        EditText body = field(box, R.string.notes_body, old.optString("b"));
        body.setMinLines(4);
        EditText tags = field(box, R.string.notes_tags, old.optString("g"));
        RadioGroup colors = new RadioGroup(this);
        colors.setOrientation(RadioGroup.HORIZONTAL);
        for (int i = 0; i < COLORS.length; i++) {
            RadioButton b = new RadioButton(this);
            b.setId(i + 1);
            b.setButtonDrawable(null);
            b.setBackground(swatch(COLORS[i]));
            b.setContentDescription(getString(R.string.notes_tags) + " " + (i + 1));
            RadioGroup.LayoutParams sp = new RadioGroup.LayoutParams(dp(44), dp(44));
            sp.setMarginEnd(dp(12));
            b.setLayoutParams(sp);
            colors.addView(b);
        }
        colors.check(old.optInt("c") + 1);
        colors.setPadding(dp(4), dp(14), dp(4), dp(6));
        box.addView(colors);

        HorizontalScrollView pictures = new HorizontalScrollView(this);
        strip = new LinearLayout(this);
        pictures.addView(strip);
        box.addView(pictures, -1, -2);
        fillStrip();
        action(box, R.string.note_add_images).setOnClickListener(v -> picker.launch(new String[]{"image/*"}));

        TextView reminder = action(box, R.string.note_reminder_set);
        TextView remove = action(box, R.string.note_reminder_remove);
        Runnable show = () -> {
            reminder.setText(draftReminder > 0
                    ? getString(R.string.note_reminder_at, Fmt.dateTime(draftReminder))
                    : getString(R.string.note_reminder_set));
            remove.setVisibility(draftReminder > 0 ? android.view.View.VISIBLE : android.view.View.GONE);
        };
        show.run();
        reminder.setOnClickListener(v -> pickReminder(show));
        remove.setOnClickListener(v -> {
            draftReminder = 0;
            show.run();
        });

        TextView linksView = action(box, R.string.note_links_set);
        Runnable showLinks = () -> {
            if (draftLinks == null) return;
            if (draftLinks.isEmpty()) {
                linksView.setText(R.string.note_links_set);
                return;
            }
            StringBuilder sb = new StringBuilder(getString(R.string.note_links_n, draftLinks.size()));
            for (JSONObject l : draftLinks) sb.append("\n").append(NoteLinks.display(this, l));
            linksView.setText(sb.toString());
        };
        showLinks.run();
        linksView.setOnClickListener(v -> NoteLinks.manage(this, draftLinks, showLinks));

        boolean[] saved = {false};
        Runnable commit = () -> saved[0] = commit(old, id, before, title, body, tags, colors);
        AppSheet sheet = new AppSheet(this, getString(fresh ? R.string.notes_add : R.string.notes_title), box);
        if (!fresh) {
            sheet.button(R.string.notes_delete, false, () -> confirmDelete(id));
            sheet.button(R.string.notes_export, false, () -> {
                commit.run();
                if (saved[0]) {
                    pendingExport = id;
                    exporter.launch("note.pdf");
                }
            });
        } else {
            sheet.button(android.R.string.cancel, false, () -> {
            });
        }
        sheet.button(R.string.notes_save, true, commit);
        editorSheet = sheet;
        editor = sheet.dialog;
        editor.setOnDismissListener(d -> {
            if (!saved[0]) NoteMedia.delete(this, added);
            editor = null;
            editorSheet = null;
            draftImages = null;
            draftAdded = null;
            draftLinks = null;
            strip = null;
        });
        editor.show();
    }

    private static String bookTitle(JSONObject clip) {
        String saved = clip.optString("bt");
        if (!saved.isEmpty()) return saved;
        return clip.optString("t").replaceFirst(" \u00B7 \\d+$", "");
    }

    private void clip(LinearLayout box, JSONObject old) {
        Bitmap b = NoteMedia.decode(old.optString("img"), 1200);
        ImageView image = new ImageView(this);
        image.setImageBitmap(b);
        image.setAdjustViewBounds(true);
        box.addView(image, -1, -2);
        TextView open = action(box, R.string.clip_open);
        android.view.View.OnClickListener go = v -> startActivity(PdfViewerActivity.internalOpen(
                new Intent(this, PdfViewerActivity.class)
                        .putExtra("clip_src", old.optString("src"))
                        .putExtra("clip_title", bookTitle(old))
                        .putExtra("clip_page", old.optInt("p"))));
        image.setOnClickListener(go);
        open.setOnClickListener(go);
    }

    private void fillStrip() {
        if (strip == null) return;
        strip.removeAllViews();
        for (String name : draftImages) {
            Bitmap b = NoteMedia.decode(NoteMedia.file(this, NoteMedia.IMAGES, name), 320);
            if (b == null) continue;
            ImageView image = new ImageView(this);
            image.setImageBitmap(b);
            image.setScaleType(ImageView.ScaleType.CENTER_CROP);
            image.setContentDescription(getString(R.string.note_image));
            image.setOnClickListener(v -> preview(name));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(88), dp(88));
            lp.setMarginEnd(dp(8));
            strip.addView(image, lp);
        }
    }

    private android.graphics.drawable.Drawable swatch(int color) {
        android.graphics.drawable.GradientDrawable off = new android.graphics.drawable.GradientDrawable();
        off.setShape(android.graphics.drawable.GradientDrawable.OVAL);
        off.setColor(color);
        android.graphics.drawable.GradientDrawable on = new android.graphics.drawable.GradientDrawable();
        on.setShape(android.graphics.drawable.GradientDrawable.OVAL);
        on.setColor(color);
        on.setStroke(dp(4), getColor(R.color.text_primary));
        android.graphics.drawable.StateListDrawable states = new android.graphics.drawable.StateListDrawable();
        states.addState(new int[]{android.R.attr.state_checked}, on);
        states.addState(new int[]{}, new android.graphics.drawable.InsetDrawable(off, dp(5)));
        return states;
    }

    private void preview(String name) {
        ImageView image = new ImageView(this);
        image.setImageBitmap(NoteMedia.decode(NoteMedia.file(this, NoteMedia.IMAGES, name), 1600));
        image.setAdjustViewBounds(true);
        new MaterialAlertDialogBuilder(this)
                .setView(image)
                .setPositiveButton(R.string.note_close, null)
                .setNegativeButton(R.string.note_remove_image, (d, w) -> {
                    if (draftImages == null) return;
                    draftImages.remove(name);
                    fillStrip();
                })
                .show();
    }

    private void attach(List<Uri> uris) {
        if (uris == null || uris.isEmpty() || editor == null) return;
        android.app.Dialog owner = editor;
        busy(owner, true);
        Context app = getApplicationContext();
        Bg.run(this, () -> {
            List<String> names = new ArrayList<>();
            for (Uri uri : uris) names.add(NoteMedia.add(app, uri));
            return names;
        }, names -> {
            boolean failed = false;
            List<String> ok = new ArrayList<>();
            for (String name : names) {
                if (name == null) failed = true;
                else ok.add(name);
            }
            if (editor != owner) {
                NoteMedia.delete(this, ok);
                return;
            }
            draftImages.addAll(ok);
            draftAdded.addAll(ok);
            busy(owner, false);
            fillStrip();
            if (failed) toast(R.string.note_image_failed);
        });
    }

    private void busy(android.app.Dialog dialog, boolean on) {
        if (editorSheet == null || editorSheet.dialog != dialog) return;
        for (android.view.View b : editorSheet.buttons) {
            b.setEnabled(!on);
            b.setAlpha(on ? 0.5f : 1f);
        }
    }

    private void pickReminder(Runnable show) {
        long initial = draftReminder > System.currentTimeMillis()
                ? draftReminder : System.currentTimeMillis() + 24L * 60 * 60 * 1000;
        PatientDialogs.pickDateTime(this, initial, millis -> {
            if (millis <= System.currentTimeMillis()) {
                toast(R.string.note_reminder_past);
                return;
            }
            draftReminder = millis;
            show.run();
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                    && ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                    != PackageManager.PERMISSION_GRANTED) {
                permission.launch(Manifest.permission.POST_NOTIFICATIONS);
            } else if (!NotificationManagerCompat.from(this).areNotificationsEnabled()) {
                toast(R.string.note_reminder_blocked);
            }
        });
    }

    private boolean commit(JSONObject old, String id, List<String> before,
                           EditText title, EditText body, EditText tags, RadioGroup colors) {
        try {
            String name = title.getText().toString();
            JSONObject n = new JSONObject(old.toString())
                    .put("id", id)
                    .put("t", name.trim().isEmpty() ? getString(R.string.note_untitled) : name)
                    .put("b", body.getText().toString())
                    .put("g", tags.getText().toString())
                    .put("c", Math.max(0, colors.getCheckedRadioButtonId() - 1));
            if (draftImages.isEmpty()) n.remove("imgs");
            else n.put("imgs", new JSONArray(draftImages));
            if (draftReminder > 0) n.put("r", draftReminder);
            else n.remove("r");
            if (draftLinks == null || draftLinks.isEmpty()) n.remove("ln");
            else n.put("ln", NoteLinks.toArray(draftLinks));
            loadGen++;
            int at = indexOf(id);
            if (at < 0) notes.put(n);
            else notes.put(at, n);
            if (!store(this, notes)) {
                notes = load(this);
                toast(R.string.notes_failed);
                return false;
            }
            List<String> dropped = new ArrayList<>(before);
            dropped.addAll(draftAdded);
            dropped.removeAll(draftImages);
            NoteMedia.delete(this, dropped);
            NoteReminders.arm(this, id, draftReminder);
            render();
            return true;
        } catch (JSONException e) {
            toast(R.string.notes_failed);
            return false;
        }
    }

    private void remove(String id) {
        loadGen++;
        notes = load(this);
        loaded = true;
        int at = indexOf(id);
        if (at < 0) return;
        List<String> images = NoteMedia.images(notes.optJSONObject(at));
        notes.remove(at);
        if (store(this, notes)) {
            NoteMedia.delete(this, images);
            NoteReminders.arm(this, id, 0);
        } else {
            notes = load(this);
            toast(R.string.notes_failed);
        }
        render();
    }

    private void swipeDelete(String id) {
        hidden.add(id);
        render();
        UndoBar.show(this, R.string.undo_deleted, () -> {
            hidden.remove(id);
            render();
        }, () -> remove(id));
    }

    private void confirmDelete(String id) {
        new MaterialAlertDialogBuilder(this)
                .setMessage(R.string.notes_delete_ask)
                .setPositiveButton(R.string.notes_delete, (d, w) -> remove(id))
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private void export(Uri uri) {
        if (uri == null) return;
        if (!loaded) notes = load(this);
        int at = indexOf(pendingExport);
        if (at < 0) return;
        JSONObject note = notes.optJSONObject(at);
        Context app = getApplicationContext();
        Bg.run(this, () -> NoteExport.write(app, uri, note),
                ok -> toast(ok ? R.string.notes_exported : R.string.notes_failed));
    }
}
