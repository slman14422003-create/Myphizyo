package com.ast2012a.clinicalmaster;

import android.app.Activity;
import android.widget.Toast;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

final class ShelfUi {
    private ShelfUi() {
    }

    static List<String> ids(JSONObject book) {
        List<String> out = new ArrayList<>();
        JSONArray a = book == null ? null : book.optJSONArray("s");
        if (a != null) {
            for (int i = 0; i < a.length(); i++) out.add(a.optString(i));
        }
        return out;
    }

    static void newShelf(Activity a, PatientDialogs.TextResult done) {
        PatientDialogs.showTextInput(a, a.getString(R.string.shelf_new), a.getString(R.string.shelf_name_hint),
                "", "", text -> {
                    String name = text.trim();
                    if (name.isEmpty()) return;
                    String id = BookStore.addShelf(a, name);
                    if (id == null) Toast.makeText(a, R.string.notes_failed, Toast.LENGTH_SHORT).show();
                    else done.onText(id);
                });
    }

    static void choose(Activity a, String src, Runnable done) {
        choose(a, src, ids(BookStore.find(a, src)), done);
    }

    private static void choose(Activity a, String src, List<String> selected, Runnable done) {
        JSONArray shelves = BookStore.shelves(a);
        if (shelves.length() == 0) {
            newShelf(a, id -> {
                selected.add(id);
                choose(a, src, selected, done);
            });
            return;
        }
        String[] names = new String[shelves.length()];
        String[] ids = new String[shelves.length()];
        boolean[] checked = new boolean[shelves.length()];
        for (int i = 0; i < names.length; i++) {
            JSONObject s = shelves.optJSONObject(i);
            names[i] = s.optString("n");
            ids[i] = s.optString("id");
            checked[i] = selected.contains(ids[i]);
        }
        new MaterialAlertDialogBuilder(a)
                .setTitle(R.string.shelf_choose)
                .setMultiChoiceItems(names, checked, (d, which, on) -> checked[which] = on)
                .setPositiveButton(R.string.notes_save, (d, w) -> {
                    if (!BookStore.setShelves(a, src, picked(ids, checked))) {
                        Toast.makeText(a, R.string.notes_failed, Toast.LENGTH_SHORT).show();
                    }
                    done.run();
                })
                .setNeutralButton(R.string.shelf_new, (d, w) -> newShelf(a, id -> {
                    List<String> keep = picked(ids, checked);
                    keep.add(id);
                    choose(a, src, keep, done);
                }))
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private static List<String> picked(String[] ids, boolean[] checked) {
        List<String> out = new ArrayList<>();
        for (int i = 0; i < ids.length; i++) {
            if (checked[i]) out.add(ids[i]);
        }
        return out;
    }
}
