package com.ast2012a.clinicalmaster;

import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.core.content.FileProvider;

import com.google.android.material.appbar.MaterialToolbar;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

public class PatientSheetActivity extends BaseActivity {
    private String sheetId;
    private String patientId = "";
    private String patientName = "";
    private final List<JSONObject> items = new ArrayList<>();
    private final List<EditText> captions = new ArrayList<>();
    private final Set<String> persisted = new HashSet<>();
    private final Set<String> fresh = new HashSet<>();
    private EditText title;
    private EditText body;
    private TextView patientView;
    private TextView patientRemove;
    private LinearLayout itemsBox;
    private ActivityResultLauncher<String[]> picker;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        setContentView(R.layout.activity_patient_sheet);
        ((MaterialToolbar) findViewById(R.id.toolbar)).setNavigationOnClickListener(v -> finish());
        picker = registerForActivityResult(new ActivityResultContracts.OpenMultipleDocuments(), this::attach);

        sheetId = getIntent().getStringExtra(PatientSheets.EXTRA_SHEET);
        JSONObject existing = null;
        if (sheetId != null) {
            JSONArray all = PatientSheets.load(this);
            int at = PatientSheets.indexOf(all, sheetId);
            if (at >= 0) existing = all.optJSONObject(at);
        }
        String titleText = "";
        String bodyText = "";
        if (existing != null) {
            titleText = existing.optString("t");
            bodyText = existing.optString("b");
            patientId = existing.optString("pid");
            patientName = existing.optString("pn");
            JSONArray it = existing.optJSONArray("it");
            if (it != null) {
                for (int i = 0; i < it.length(); i++) {
                    JSONObject o = it.optJSONObject(i);
                    if (o == null) continue;
                    items.add(o);
                    persisted.add(o.optString("i"));
                }
            }
        } else {
            sheetId = UUID.randomUUID().toString();
            String pid = getIntent().getStringExtra(PatientSheets.EXTRA_PATIENT);
            String pn = getIntent().getStringExtra(PatientSheets.EXTRA_PATIENT_NAME);
            if (pid != null) patientId = pid;
            if (pn != null) patientName = pn;
        }

        LinearLayout form = findViewById(R.id.sheet_form);
        patientView = NoteLinks.action(this, R.string.sheet_patient_pick, v -> NoteLinks.pick(this, NoteLinks.PATIENT, t -> {
            patientId = t.id;
            patientName = t.name;
            showPatient();
        }));
        form.addView(patientView, -1, -2);
        patientRemove = NoteLinks.row(this, getString(R.string.sheet_patient_remove), v -> {
            patientId = "";
            patientName = "";
            showPatient();
        });
        patientRemove.setTextSize(13);
        form.addView(patientRemove, -1, -2);
        title = new EditText(this);
        title.setHint(R.string.sheet_title_hint);
        title.setText(titleText);
        form.addView(title, -1, -2);
        body = new EditText(this);
        body.setHint(R.string.sheet_body_hint);
        body.setMinLines(5);
        body.setGravity(Gravity.TOP | Gravity.START);
        body.setText(bodyText);
        form.addView(body, -1, -2);
        TextView label = new TextView(this);
        label.setText(R.string.sheet_images);
        label.setTextSize(14);
        label.setTypeface(null, android.graphics.Typeface.BOLD);
        label.setTextColor(getColor(R.color.text_secondary));
        label.setPadding(0, Ui.dp(this, 12), 0, 0);
        form.addView(label, -1, -2);
        form.addView(NoteLinks.action(this, R.string.sheet_add_images, v -> picker.launch(new String[]{"image/*"})), -1, -2);
        itemsBox = new LinearLayout(this);
        itemsBox.setOrientation(LinearLayout.VERTICAL);
        form.addView(itemsBox, -1, -2);
        showPatient();
        renderItems();

        findViewById(R.id.sheet_save).setOnClickListener(v -> {
            if (save()) Toast.makeText(this, R.string.sheet_saved, Toast.LENGTH_SHORT).show();
        });
        findViewById(R.id.sheet_share).setOnClickListener(v -> share());
    }

    private void showPatient() {
        patientView.setText(patientName.isEmpty() ? getString(R.string.sheet_patient_pick)
                : getString(R.string.sheet_patient_line, patientName));
        patientRemove.setVisibility(patientName.isEmpty() ? View.GONE : View.VISIBLE);
    }

    private void syncCaptions() {
        for (int i = 0; i < items.size() && i < captions.size(); i++) {
            try {
                items.get(i).put("c", captions.get(i).getText().toString());
            } catch (JSONException ignored) {
            }
        }
    }

    private void renderItems() {
        itemsBox.removeAllViews();
        captions.clear();
        for (int k = 0; k < items.size(); k++) {
            final int index = k;
            JSONObject item = items.get(k);
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setPadding(0, Ui.dp(this, 8), 0, Ui.dp(this, 8));
            ImageView image = new ImageView(this);
            Bitmap b = NoteMedia.decode(NoteMedia.file(this, NoteMedia.IMAGES, item.optString("i")), 320);
            if (b != null) image.setImageBitmap(b);
            image.setScaleType(ImageView.ScaleType.CENTER_CROP);
            image.setContentDescription(getString(R.string.note_image));
            row.addView(image, Ui.dp(this, 96), Ui.dp(this, 96));
            LinearLayout col = new LinearLayout(this);
            col.setOrientation(LinearLayout.VERTICAL);
            EditText caption = new EditText(this);
            caption.setHint(R.string.sheet_caption_hint);
            caption.setText(item.optString("c"));
            col.addView(caption, -1, -2);
            captions.add(caption);
            LinearLayout tools = new LinearLayout(this);
            tools.setOrientation(LinearLayout.HORIZONTAL);
            tools.addView(tool("\u25B2", v -> move(index, -1)));
            tools.addView(tool("\u25BC", v -> move(index, 1)));
            tools.addView(tool("\u2715", v -> removeAt(index)));
            col.addView(tools, -2, -2);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1f);
            lp.setMarginStart(Ui.dp(this, 10));
            row.addView(col, lp);
            itemsBox.addView(row, -1, -2);
        }
    }

    private TextView tool(String glyph, View.OnClickListener click) {
        TextView t = new TextView(this);
        t.setText(glyph);
        t.setTextSize(18);
        t.setGravity(Gravity.CENTER);
        t.setTextColor(Ui.attr(this, R.attr.cmPrimary));
        t.setMinWidth(Ui.dp(this, 48));
        t.setMinHeight(Ui.dp(this, 48));
        t.setOnClickListener(click);
        return t;
    }

    private void move(int index, int delta) {
        int to = index + delta;
        if (to < 0 || to >= items.size()) return;
        syncCaptions();
        JSONObject o = items.remove(index);
        items.add(to, o);
        renderItems();
    }

    private void removeAt(int index) {
        syncCaptions();
        items.remove(index);
        renderItems();
    }

    private void attach(List<Uri> uris) {
        if (uris == null || uris.isEmpty()) return;
        final Context app = getApplicationContext();
        Bg.run(this, () -> {
            List<String> names = new ArrayList<>();
            for (Uri uri : uris) names.add(NoteMedia.add(app, uri));
            return names;
        }, names -> {
            syncCaptions();
            boolean failed = false;
            for (String name : names) {
                if (name == null) {
                    failed = true;
                    continue;
                }
                try {
                    items.add(new JSONObject().put("i", name).put("c", ""));
                    fresh.add(name);
                } catch (JSONException ignored) {
                }
            }
            renderItems();
            if (failed) Toast.makeText(this, R.string.note_image_failed, Toast.LENGTH_SHORT).show();
        });
    }

    private JSONObject build() throws JSONException {
        syncCaptions();
        String name = title.getText().toString().trim();
        JSONArray it = new JSONArray();
        for (JSONObject o : items) it.put(o);
        return new JSONObject()
                .put("id", sheetId)
                .put("t", name.isEmpty() ? getString(R.string.sheet_untitled) : name)
                .put("b", body.getText().toString())
                .put("pid", patientId)
                .put("pn", patientName)
                .put("it", it)
                .put("ts", System.currentTimeMillis());
    }

    private boolean save() {
        try {
            JSONObject sheet = build();
            JSONArray all = PatientSheets.load(this);
            int at = PatientSheets.indexOf(all, sheetId);
            if (at < 0) all.put(sheet);
            else all.put(at, sheet);
            if (!PatientSheets.store(this, all)) {
                Toast.makeText(this, R.string.notes_failed, Toast.LENGTH_SHORT).show();
                return false;
            }
            Set<String> now = PatientSheets.images(sheet);
            List<String> dropped = new ArrayList<>();
            for (String n : persisted) if (!now.contains(n)) dropped.add(n);
            for (String n : fresh) if (!now.contains(n)) dropped.add(n);
            NoteMedia.delete(this, dropped);
            persisted.clear();
            persisted.addAll(now);
            fresh.clear();
            return true;
        } catch (JSONException e) {
            Toast.makeText(this, R.string.notes_failed, Toast.LENGTH_SHORT).show();
            return false;
        }
    }

    private void share() {
        if (!save()) return;
        final JSONObject sheet;
        try {
            sheet = build();
        } catch (JSONException e) {
            return;
        }
        final Context app = getApplicationContext();
        final String name = patientName;
        final String file = LocalFileStore.sanitize(sheet.optString("t")) + ".pdf";
        Toast.makeText(this, R.string.sheet_preparing, Toast.LENGTH_SHORT).show();
        Bg.run(this, () -> {
            File dir = new File(app.getCacheDir(), "reports");
            if (!dir.isDirectory() && !dir.mkdirs()) return null;
            File out = new File(dir, file);
            return SheetPdf.write(app, out, sheet, name) ? out : null;
        }, out -> {
            if (out == null) {
                Toast.makeText(this, R.string.sheet_pdf_failed, Toast.LENGTH_SHORT).show();
                return;
            }
            Uri uri = FileProvider.getUriForFile(this, getPackageName() + ".fileprovider", out);
            Intent send = new Intent(Intent.ACTION_SEND);
            send.setType("application/pdf");
            send.putExtra(Intent.EXTRA_STREAM, uri);
            send.putExtra(Intent.EXTRA_SUBJECT, sheet.optString("t"));
            send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(Intent.createChooser(send, getString(R.string.sheet_share)));
        });
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (isFinishing() && !fresh.isEmpty()) NoteMedia.delete(this, new ArrayList<>(fresh));
    }
}
