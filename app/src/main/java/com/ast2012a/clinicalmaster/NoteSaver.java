package com.ast2012a.clinicalmaster;

import android.app.Activity;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;

final class NoteSaver {
    private NoteSaver() {
    }

    static String block(Activity a, String docName, int page, String original, String translation, String targetName) {
        StringBuilder sb = new StringBuilder();
        sb.append(a.getString(R.string.ocr_note_source, docName == null || docName.isEmpty() ? "-" : docName));
        if (page >= 0) sb.append(" • ").append(a.getString(R.string.ocr_note_page, page + 1));
        sb.append("\n\n").append(a.getString(R.string.ocr_note_original)).append(":\n").append(original == null ? "" : original.trim());
        sb.append("\n\n").append(a.getString(R.string.ocr_note_translation, targetName)).append(":\n").append(translation == null ? "" : translation.trim());
        return sb.toString();
    }

    static void show(final Activity a, final String docName, final int page, final String original, final String translation, final String targetName) {
        if (translation == null || translation.trim().isEmpty()) return;
        final String text = block(a, docName, page, original, translation, targetName);
        final String[] kinds = {a.getString(R.string.ocr_note_to_patient), a.getString(R.string.ocr_note_to_case)};
        new ClaudeDialog(a)
                .setTitle(a.getString(R.string.ocr_note_title))
                .setItems(kinds, (d, which) -> {
                    if (which == 0) pickPatient(a, text);
                    else pickCase(a, text);
                })
                .setNegativeButton(a.getString(R.string.ui_language_cancel), null)
                .show();
    }

    private static void pickPatient(final Activity a, final String text) {
        final List<Patient> patients = PatientManager.loadPatients(a);
        if (patients == null || patients.isEmpty()) {
            Toast.makeText(a, R.string.ocr_note_none, Toast.LENGTH_SHORT).show();
            return;
        }
        final List<Patient> sorted = new ArrayList<>(patients);
        String[] names = new String[sorted.size()];
        for (int i = 0; i < names.length; i++) {
            String n = sorted.get(i).name;
            names[i] = n == null || n.isEmpty() ? "-" : n;
        }
        new ClaudeDialog(a)
                .setTitle(a.getString(R.string.ocr_note_to_patient))
                .setItems(names, (d, which) -> {
                    Patient p = sorted.get(which);
                    String old = p.notes == null ? "" : p.notes.trim();
                    p.notes = old.isEmpty() ? text : old + "\n\n" + text;
                    PatientManager.updatePatient(a, p);
                    Toast.makeText(a, R.string.ocr_note_saved, Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton(a.getString(R.string.ui_language_cancel), null)
                .show();
    }

    private static void pickCase(final Activity a, final String text) {
        final List<CaseItem> cases = DataManager.loadCustomCases(a);
        if (cases == null || cases.isEmpty()) {
            Toast.makeText(a, R.string.ocr_note_none, Toast.LENGTH_SHORT).show();
            return;
        }
        final List<CaseItem> list = new ArrayList<>(cases);
        String[] names = new String[list.size()];
        for (int i = 0; i < names.length; i++) {
            String n = list.get(i).title;
            names[i] = n == null || n.isEmpty() ? "-" : n;
        }
        new ClaudeDialog(a)
                .setTitle(a.getString(R.string.ocr_note_to_case))
                .setItems(names, (d, which) -> {
                    CaseItem item = list.get(which);
                    String old = item.explanation == null ? "" : item.explanation.trim();
                    item.explanation = old.isEmpty() ? text : old + "\n\n" + text;
                    DataManager.updateCustomCase(a, item.id, item);
                    Toast.makeText(a, R.string.ocr_note_saved, Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton(a.getString(R.string.ui_language_cancel), null)
                .show();
    }
}
