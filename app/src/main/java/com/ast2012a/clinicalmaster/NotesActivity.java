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
import androidx.appcompat.app.AlertDialog;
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
    private JSONArray notes;
    private EditText search;
    private BranchList tree;
    private ActivityResultLauncher<String> exporter;
    private ActivityResultLauncher<String[]> picker;
    private ActivityResultLauncher<String> permission;

    private AlertDialog editor;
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
            if (changed || bytes == null) {
                if (store(c, all)) c.getSharedPreferences("library_notes", Context.MODE_PRIVATE).edit().remove("notes").apply();
            }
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
        notes = load(this);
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
        add.view.setOnClickListener(v -> edit(null));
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
        render();
        if (state == null) openFrom(getIntent());
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        notes = load(this);
        openFrom(intent);
    }

    private void openFrom(Intent intent) {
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
        notes = load(this);
        render();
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
        if (tree == null) return;
        String query = search.getText().toString().trim();
        List<BranchList.Spec> specs = new ArrayList<>();
        for (int i = notes.length() - 1; i >= 0; i--) {
            final JSONObject n = notes.optJSONObject(i);
            if (n == null || (!query.isEmpty() && !matches(n, query))) continue;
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
                return cap.view;
            }));
        }
        tree.submit(specs);
    }

    private android.graphics.drawable.GradientDrawable tile(int radius, int fillAttr, int strokeAttr) {
        android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable();
        g.setCornerRadius(radius);
        g.setColor(Ui.attr(this, fillAttr));
        g.setStroke(dp(1), Ui.attr(this, strokeAttr));
        return g;
    }

    private EditText field(LinearLayout box, int hint, String value) {
        EditText e = new EditText(this);
        e.setHint(hint);
        e.setText(value);
        e.setTextSize(16);
        e.setTextColor(getColor(R.color.text_primary));
        e.setHintTextColor(getColor(R.color.text_tertiary));
        e.setPadding(dp(16), dp(14), dp(16), dp(14));
        e.setBackground(tile(dp(16), R.attr.cmSurface2, R.attr.cmStrokeSoft));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(10);
        box.addView(e, lp);
        return e;
    }

    private TextView row(LinearLayout box, int label, int icon) {
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.setGravity(android.view.Gravity.CENTER_VERTICAL);
        r.setPadding(dp(16), dp(12), dp(16), dp(12));
        r.setMinimumHeight(dp(52));
        r.setBackground(tile(dp(16), R.attr.cmSurface2, R.attr.cmStrokeSoft));
        android.widget.ImageView ic = new android.widget.ImageView(this);
        ic.setImageResource(icon);
        ic.setColorFilter(Ui.attr(this, R.attr.cmPrimary));
        r.addView(ic, new LinearLayout.LayoutParams(dp(22), dp(22)));
        TextView t = new TextView(this);
        t.setText(label);
        t.setTextSize(16);
        t.setTextColor(Ui.attr(this, R.attr.cmPrimary));
        LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(0, -2, 1f);
        tl.setMarginStart(dp(12));
        r.addView(t, tl);
        r.setOnClickListener(v -> t.performClick());
        LinearLayout.LayoutParams rl = new LinearLayout.LayoutParams(-1, -2);
        rl.topMargin = dp(10);
        box.addView(r, rl);
        return t;
    }

    private android.widget.FrameLayout colorDot(int color) {
        android.widget.FrameLayout f = new android.widget.FrameLayout(this);
        android.view.View ring = new android.view.View(this);
        android.graphics.drawable.GradientDrawable r = new android.graphics.drawable.GradientDrawable();
        r.setShape(android.graphics.drawable.GradientDrawable.OVAL);
        r.setColor(0x00000000);
        r.setStroke(dp(2), Ui.attr(this, R.attr.cmPrimary));
        ring.setBackground(r);
        ring.setVisibility(android.view.View.GONE);
        f.addView(ring, new android.widget.FrameLayout.LayoutParams(-1, -1));
        android.view.View dot = new android.view.View(this);
        android.graphics.drawable.GradientDrawable d = new android.graphics.drawable.GradientDrawable();
        d.setShape(android.graphics.drawable.GradientDrawable.OVAL);
        d.setColor(color);
        dot.setBackground(d);
        int inset = dp(7);
        android.widget.FrameLayout.LayoutParams dl = new android.widget.FrameLayout.LayoutParams(-1, -1);
        dl.setMargins(inset, inset, inset, inset);
        f.addView(dot, dl);
        return f;
    }

    private TextView action(LinearLayout box, int label) {
        TextView t = new TextView(this);
        t.setText(label);
        t.setTextSize(16);
        t.setTextColor(Ui.attr(this, R.attr.cmPrimary));
        t.setMinHeight(dp(48));
        t.setGravity(android.view.Gravity.CENTER_VERTICAL);
        box.addView(t, -1, -2);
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
        int pad = dp(20);
        box.setPadding(pad, dp(4), pad, dp(8));
        if (old.has("img")) clip(box, old);
        EditText title = field(box, R.string.notes_name, old.optString("t"));
        EditText body = field(box, R.string.notes_body, old.optString("b"));
        body.setMinLines(4);
        body.setGravity(android.view.Gravity.TOP | android.view.Gravity.START);
        EditText tags = field(box, R.string.notes_tags, old.optString("g"));

        RadioGroup colors = new RadioGroup(this);
        for (int i = 0; i < COLORS.length; i++) {
            RadioButton b = new RadioButton(this);
            b.setId(i + 1);
            colors.addView(b);
        }
        colors.check(old.optInt("c") + 1);

        LinearLayout dots = new LinearLayout(this);
        dots.setOrientation(LinearLayout.HORIZONTAL);
        dots.setGravity(android.view.Gravity.CENTER_VERTICAL);
        dots.setPadding(dp(4), dp(14), 0, dp(4));
        Runnable paint = () -> {
            for (int i = 0; i < dots.getChildCount(); i++) {
                android.widget.FrameLayout f = (android.widget.FrameLayout) dots.getChildAt(i);
                f.getChildAt(0).setVisibility(colors.getCheckedRadioButtonId() == i + 1
                        ? android.view.View.VISIBLE : android.view.View.GONE);
            }
        };
        for (int i = 0; i < COLORS.length; i++) {
            final int index = i;
            android.widget.FrameLayout dot = colorDot(COLORS[i]);
            dot.setOnClickListener(v -> {
                colors.check(index + 1);
                paint.run();
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(40), dp(40));
            lp.setMarginEnd(dp(12));
            dots.addView(dot, lp);
        }
        paint.run();
        box.addView(dots);

        HorizontalScrollView pictures = new HorizontalScrollView(this);
        strip = new LinearLayout(this);
        pictures.addView(strip);
        LinearLayout.LayoutParams pl = new LinearLayout.LayoutParams(-1, -2);
        pl.topMargin = dp(10);
        box.addView(pictures, pl);
        fillStrip();
        row(box, R.string.note_add_images, R.drawable.ic_folder).setOnClickListener(v -> picker.launch(new String[]{"image/*"}));

        TextView reminder = row(box, R.string.note_reminder_set, R.drawable.ic_bell);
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

        TextView linksView = row(box, R.string.note_links_set, R.drawable.ic_users);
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

        android.widget.ScrollView scroll = new android.widget.ScrollView(this);
        scroll.addView(box);
        boolean[] saved = {false};
        Runnable commit = () -> saved[0] = commit(old, id, before, title, body, tags, colors);
        MaterialAlertDialogBuilder dialog = new ScreenDialogBuilder(this)
                .setView(scroll)
                .setPositiveButton(R.string.notes_save, (d, w) -> commit.run());
        if (!fresh) {
            dialog.setNeutralButton(R.string.notes_delete, (d, w) -> confirmDelete(id));
            dialog.setNegativeButton(R.string.notes_export, (d, w) -> {
                commit.run();
                if (saved[0]) {
                    pendingExport = id;
                    exporter.launch("note.pdf");
                }
            });
        } else {
            dialog.setNegativeButton(android.R.string.cancel, null);
        }
        editor = dialog.create();
        editor.setCanceledOnTouchOutside(false);
        editor.setOnDismissListener(d -> {
            if (!saved[0]) NoteMedia.delete(this, added);
            editor = null;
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

    private void preview(String name) {
        ImageView image = new ImageView(this);
        image.setImageBitmap(NoteMedia.decode(NoteMedia.file(this, NoteMedia.IMAGES, name), 1600));
        image.setAdjustViewBounds(true);
        new ScreenDialogBuilder(this)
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
        AlertDialog owner = editor;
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

    private void busy(AlertDialog dialog, boolean on) {
        for (int which : new int[]{AlertDialog.BUTTON_POSITIVE, AlertDialog.BUTTON_NEGATIVE}) {
            android.widget.Button b = dialog.getButton(which);
            if (b != null) b.setEnabled(!on);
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

    private void confirmDelete(String id) {
        new ScreenDialogBuilder(this)
                .setMessage(R.string.notes_delete_ask)
                .setPositiveButton(R.string.notes_delete, (d, w) -> {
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
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private void export(Uri uri) {
        if (uri == null) return;
        int at = indexOf(pendingExport);
        if (at < 0) return;
        JSONObject note = notes.optJSONObject(at);
        Context app = getApplicationContext();
        Bg.run(this, () -> NoteExport.write(app, uri, note),
                ok -> toast(ok ? R.string.notes_exported : R.string.notes_failed));
    }
}