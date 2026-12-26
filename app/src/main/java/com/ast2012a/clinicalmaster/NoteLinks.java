package com.ast2012a.clinicalmaster;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

final class NoteLinks {
    static final String PATIENT = "p";
    static final String PROTOCOL = "k";
    static final String PROGRAM = "g";

    static final class Target {
        final String kind;
        final String id;
        final String name;

        Target(String kind, String id, String name) {
            this.kind = kind;
            this.id = id;
            this.name = name == null ? "" : name;
        }
    }

    interface Picked {
        void on(Target target);
    }

    private NoteLinks() {
    }

    static JSONObject link(String kind, String id, String name) {
        try {
            return new JSONObject().put("k", kind).put("i", id == null ? "" : id).put("n", name == null ? "" : name);
        } catch (JSONException e) {
            return new JSONObject();
        }
    }

    static List<JSONObject> links(JSONObject note) {
        List<JSONObject> out = new ArrayList<>();
        JSONArray a = note == null ? null : note.optJSONArray("ln");
        if (a == null) return out;
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.optJSONObject(i);
            if (o != null && !o.optString("i").isEmpty()) out.add(o);
        }
        return out;
    }

    static JSONArray toArray(List<JSONObject> links) {
        JSONArray a = new JSONArray();
        for (JSONObject o : links) a.put(o);
        return a;
    }

    static int kindLabel(String kind) {
        if (PATIENT.equals(kind)) return R.string.usearch_patients;
        if (PROTOCOL.equals(kind)) return R.string.usearch_protocols;
        return R.string.usearch_programs;
    }

    static List<Target> targets(Context c, String kind) {
        List<Target> out = new ArrayList<>();
        if (PATIENT.equals(kind)) {
            List<Patient> list = PatientManager.loadPatients(c);
            if (list != null) for (Patient p : list) out.add(new Target(kind, p.id, p.name));
        } else if (PROTOCOL.equals(kind)) {
            for (CaseItem item : DataManager.allCases(c)) {
                if (item.id != null) out.add(new Target(kind, item.id, item.title));
            }
        } else {
            for (TreatmentProgram t : TreatmentProgramManager.loadPrograms(c)) {
                if (t.id != null) out.add(new Target(kind, t.id, t.title));
            }
        }
        return out;
    }

    static String display(Context c, JSONObject link) {
        String kind = link.optString("k");
        String id = link.optString("i");
        String name = link.optString("n");
        for (Target t : targets(c, kind)) {
            if (id.equals(t.id)) {
                name = t.name;
                break;
            }
        }
        return c.getString(kindLabel(kind)) + ": " + name;
    }

    static boolean has(List<JSONObject> links, String kind, String id) {
        for (JSONObject o : links) {
            if (kind.equals(o.optString("k")) && id.equals(o.optString("i"))) return true;
        }
        return false;
    }

    static void pick(Activity a, String kind, Picked done) {
        final List<Target> all = targets(a, kind);
        if (all.isEmpty()) {
            Toast.makeText(a, R.string.note_links_none, Toast.LENGTH_SHORT).show();
            return;
        }
        LinearLayout box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = Ui.dp(a, 16);
        box.setPadding(pad, pad / 2, pad, 0);
        EditText filter = new EditText(a);
        AppSheet.style(filter);
        filter.setHint(R.string.usearch_hint);
        filter.setSingleLine(true);
        box.addView(filter, -1, -2);
        ListView list = new ListView(a);
        box.addView(list, -1, Ui.dp(a, 320));
        final List<Target> shown = new ArrayList<>(all);
        final ArrayAdapter<String> adapter = new ArrayAdapter<>(a, android.R.layout.simple_list_item_1, new ArrayList<>());
        list.setAdapter(adapter);
        final Runnable refill = () -> {
            String q = SearchNorm.norm(filter.getText().toString());
            shown.clear();
            adapter.clear();
            for (Target t : all) {
                String n = SearchNorm.norm(t.name);
                boolean ok = true;
                for (String tok : SearchNorm.tokens(q)) {
                    if (!n.contains(tok)) {
                        ok = false;
                        break;
                    }
                }
                if (ok) {
                    shown.add(t);
                    adapter.add(t.name.isEmpty() ? "-" : t.name);
                }
            }
            adapter.notifyDataSetChanged();
        };
        refill.run();
        filter.addTextChangedListener(new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence s, int x, int y, int z) { }
            public void onTextChanged(CharSequence s, int x, int y, int z) { }
            public void afterTextChanged(android.text.Editable s) { refill.run(); }
        });
        final androidx.appcompat.app.AlertDialog dialog = new MaterialAlertDialogBuilder(a)
                .setTitle(kindLabel(kind))
                .setView(box)
                .setNegativeButton(android.R.string.cancel, null)
                .create();
        list.setOnItemClickListener((p, v, position, id) -> {
            dialog.dismiss();
            done.on(shown.get(position));
        });
        dialog.show();
    }

    static void manage(Activity a, List<JSONObject> draft, Runnable changed) {
        String[] items = new String[draft.size() + 1];
        for (int i = 0; i < draft.size(); i++) items[i] = "\u2715  " + display(a, draft.get(i));
        items[draft.size()] = a.getString(R.string.note_links_add);
        new ClaudeDialog(a)
                .setTitle(a.getString(R.string.note_links_title))
                .setItems(items, (d, which) -> {
                    if (which < draft.size()) {
                        draft.remove(which);
                        changed.run();
                        manage(a, draft, changed);
                    } else {
                        chooseKind(a, draft, changed);
                    }
                })
                .setNegativeButton(a.getString(R.string.note_close), null)
                .show();
    }

    private static void chooseKind(Activity a, List<JSONObject> draft, Runnable changed) {
        final String[] kinds = {PATIENT, PROTOCOL, PROGRAM};
        String[] names = new String[kinds.length];
        for (int i = 0; i < kinds.length; i++) names[i] = a.getString(kindLabel(kinds[i]));
        new ClaudeDialog(a)
                .setTitle(a.getString(R.string.note_links_add))
                .setItems(names, (d, which) -> pick(a, kinds[which], t -> {
                    if (!has(draft, t.kind, t.id)) draft.add(link(t.kind, t.id, t.name));
                    changed.run();
                    manage(a, draft, changed);
                }))
                .show();
    }

    static List<JSONObject> notesFor(Context c, String kind, String id) {
        List<JSONObject> out = new ArrayList<>();
        if (id == null || id.isEmpty()) return out;
        JSONArray all = NotesActivity.load(c);
        for (int i = all.length() - 1; i >= 0; i--) {
            JSONObject n = all.optJSONObject(i);
            if (n != null && has(links(n), kind, id)) out.add(n);
        }
        return out;
    }

    static void openNote(Context c, JSONObject n) {
        String src = n.optString("src");
        if (!src.isEmpty()) {
            String bt = n.optString("bt");
            if (bt.isEmpty()) bt = n.optString("t").replaceFirst(" \u00B7 \\d+$", "");
            UnifiedSearch.openBook(c, src, bt, n.optInt("p"));
        } else {
            c.startActivity(new Intent(c, NotesActivity.class).putExtra(NoteReminders.EXTRA_ID, n.optString("id")));
        }
    }

    static TextView row(Context c, String text, View.OnClickListener click) {
        TextView t = new TextView(c);
        t.setText(text);
        t.setTextSize(15);
        t.setTextColor(c.getColor(R.color.text_primary));
        t.setMinHeight(Ui.dp(c, 48));
        t.setGravity(Gravity.CENTER_VERTICAL);
        t.setOnClickListener(click);
        return t;
    }

    static TextView action(Context c, int label, View.OnClickListener click) {
        TextView t = row(c, c.getString(label), click);
        t.setTextColor(Ui.attr(c, R.attr.cmPrimary));
        t.setTypeface(null, Typeface.BOLD);
        return t;
    }

    static void fill(Activity a, LinearLayout box, String kind, String id, String name) {
        box.removeAllViews();
        List<JSONObject> notes = notesFor(a, kind, id);
        TextView label = new TextView(a);
        label.setText(a.getString(R.string.note_links_card, notes.size()));
        label.setTextSize(14);
        label.setTypeface(null, Typeface.BOLD);
        label.setTextColor(a.getColor(R.color.text_secondary));
        box.addView(label, -1, -2);
        for (JSONObject n : notes) {
            boolean clip = !n.optString("src").isEmpty();
            String title = n.optString("t");
            String text = (clip ? "\u25A3  " : "\u25CF  ") + (title.isEmpty() ? "-" : title);
            box.addView(row(a, text, v -> openNote(a, n)), -1, -2);
        }
        box.addView(action(a, R.string.note_links_new, v -> a.startActivity(new Intent(a, NotesActivity.class)
                .putExtra(NotesActivity.EXTRA_LINK_KIND, kind)
                .putExtra(NotesActivity.EXTRA_LINK_ID, id)
                .putExtra(NotesActivity.EXTRA_LINK_NAME, name))), -1, -2);
        if (PATIENT.equals(kind)) PatientSheets.addRows(a, box, id, name);
    }

    static void addCard(Activity a, ViewGroup parent, String kind, String id, String name) {
        if (id == null || id.isEmpty()) return;
        LinearLayout box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackgroundResource(R.drawable.bg_glass_card);
        int pad = Ui.dp(a, 16);
        box.setPadding(pad, pad, pad, pad / 2);
        fill(a, box, kind, id, name);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = Ui.dp(a, 10);
        parent.addView(box, lp);
    }
}
