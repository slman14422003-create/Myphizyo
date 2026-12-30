package com.ast2012a.clinicalmaster;

import android.app.Activity;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

final class SynonymsUi {
    private SynonymsUi() {
    }

    private static String join(List<String> terms) {
        StringBuilder sb = new StringBuilder();
        for (String t : terms) {
            if (sb.length() > 0) sb.append(" = ");
            sb.append(t);
        }
        return sb.toString();
    }

    static List<String> parse(String text) {
        Map<String, String> unique = new LinkedHashMap<>();
        for (String part : text.split("[=\\n|,;\u060C\u061B]")) {
            String t = part.trim();
            String key = SearchNorm.norm(t);
            if (key.length() >= 2 && !unique.containsKey(key)) unique.put(key, t);
        }
        return new ArrayList<>(unique.values());
    }

    static void show(Activity a, Runnable changed) {
        final List<List<String>> groups = SearchSynonyms.user(a);
        String[] items = new String[groups.size() + 1];
        for (int i = 0; i < groups.size(); i++) items[i] = join(groups.get(i));
        items[groups.size()] = a.getString(R.string.usearch_syn_add);
        new ClaudeDialog(a)
                .setTitle(a.getString(R.string.usearch_syn_title))
                .setItems(items, (d, which) -> {
                    if (which == groups.size()) edit(a, -1, "", changed);
                    else actions(a, which, join(groups.get(which)), changed);
                })
                .setNegativeButton(a.getString(android.R.string.cancel), null)
                .show();
    }

    private static void actions(Activity a, int index, String text, Runnable changed) {
        String[] choices = {a.getString(R.string.usearch_syn_edit), a.getString(R.string.notes_delete)};
        new ClaudeDialog(a)
                .setTitle(text)
                .setItems(choices, (d, which) -> {
                    if (which == 0) {
                        edit(a, index, text, changed);
                    } else {
                        if (!SearchSynonyms.remove(a, index)) {
                            Toast.makeText(a, R.string.notes_failed, Toast.LENGTH_SHORT).show();
                        }
                        changed.run();
                        show(a, changed);
                    }
                })
                .show();
    }

    private static void edit(Activity a, int index, String initial, Runnable changed) {
        PatientDialogs.showTextInput(a, a.getString(R.string.usearch_syn_add), a.getString(R.string.usearch_syn_hint),
                a.getString(R.string.usearch_syn_message), initial, text -> {
                    List<String> terms = parse(text);
                    if (terms.size() < 2) {
                        Toast.makeText(a, R.string.usearch_syn_invalid, Toast.LENGTH_SHORT).show();
                        return;
                    }
                    boolean ok = index < 0 ? SearchSynonyms.add(a, terms) : SearchSynonyms.replace(a, index, terms);
                    if (!ok) Toast.makeText(a, R.string.notes_failed, Toast.LENGTH_SHORT).show();
                    changed.run();
                    show(a, changed);
                });
    }
}
