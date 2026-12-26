package com.ast2012a.clinicalmaster;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.widget.LinearLayout;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashSet;
import java.util.Set;

final class PatientSheets {
    static final String FILE = "patient_sheets.json";
    static final int SECTIONS = 8;
    static final String EXTRA_SHEET = "sheet_id";
    static final String EXTRA_PATIENT = "patient_id";
    static final String EXTRA_PATIENT_NAME = "patient_name";

    private PatientSheets() {
    }

    static synchronized JSONArray load(Context c) {
        try {
            byte[] bytes = LocalIo.read(c, FILE);
            return bytes == null ? new JSONArray() : new JSONArray(new String(bytes, StandardCharsets.UTF_8));
        } catch (IOException | JSONException e) {
            return new JSONArray();
        }
    }

    static synchronized boolean store(Context c, JSONArray all) {
        try {
            LocalIo.writeAtomic(c, FILE, all.toString().getBytes(StandardCharsets.UTF_8));
            return true;
        } catch (IOException e) {
            return false;
        }
    }

    static int indexOf(JSONArray all, String id) {
        for (int i = 0; i < all.length(); i++) {
            JSONObject o = all.optJSONObject(i);
            if (o != null && id.equals(o.optString("id"))) return i;
        }
        return -1;
    }

    static Set<String> images(JSONObject sheet) {
        Set<String> out = new LinkedHashSet<>();
        if (sheet == null) return out;
        JSONArray items = sheet.optJSONArray("it");
        if (items != null) {
            for (int i = 0; i < items.length(); i++) {
                JSONObject o = items.optJSONObject(i);
                if (o != null && !o.optString("i").isEmpty()) out.add(o.optString("i"));
            }
        }
        for (String key : new String[]{"img", "lab"}) {
            JSONArray list = sheet.optJSONArray(key);
            if (list == null) continue;
            for (int i = 0; i < list.length(); i++) {
                JSONObject o = list.optJSONObject(i);
                JSONArray names = o == null ? null : o.optJSONArray("i");
                if (names == null) continue;
                for (int k = 0; k < names.length(); k++) {
                    if (!names.optString(k).isEmpty()) out.add(names.optString(k));
                }
            }
        }
        return out;
    }

    static boolean has(JSONObject o, String... keys) {
        for (String k : keys) if (!o.optString(k).trim().isEmpty()) return true;
        return false;
    }

    static int filled(JSONObject s) {
        JSONArray flags = s.optJSONArray("flags");
        JSONArray img = s.optJSONArray("img");
        JSONArray lab = s.optJSONArray("lab");
        JSONArray it = s.optJSONArray("it");
        int n = 0;
        if (has(s, "cc", "onset", "mech", "ploc", "agg", "rel", "prev") || s.optInt("pv", -1) >= 0) n++;
        if (has(s, "hx", "surg", "meds", "alg") || (flags != null && flags.length() > 0)) n++;
        if (has(s, "dr", "drs", "drd", "dx", "dn", "drest")) n++;
        if (img != null && img.length() > 0) n++;
        if (lab != null && lab.length() > 0) n++;
        if (has(s, "obs", "rom", "mmt", "st", "fn")) n++;
        if (has(s, "pd", "goals", "plan", "fu")) n++;
        if (has(s, "b") || (it != null && it.length() > 0)) n++;
        return n;
    }

    static Set<String> images(Context c) {
        Set<String> out = new LinkedHashSet<>();
        JSONArray all = load(c);
        for (int i = 0; i < all.length(); i++) out.addAll(images(all.optJSONObject(i)));
        return out;
    }

    static Intent editor(Context c, String sheetId, String patientId, String patientName) {
        Intent i = new Intent(c, PatientSheetActivity.class);
        if (sheetId != null) i.putExtra(EXTRA_SHEET, sheetId);
        if (patientId != null) i.putExtra(EXTRA_PATIENT, patientId);
        if (patientName != null) i.putExtra(EXTRA_PATIENT_NAME, patientName);
        return i;
    }

    static void addRows(final Activity a, LinearLayout box, final String patientId, final String patientName) {
        JSONArray all = load(a);
        for (int i = all.length() - 1; i >= 0; i--) {
            final JSONObject s = all.optJSONObject(i);
            if (s == null || !patientId.equals(s.optString("pid"))) continue;
            String title = s.optString("t");
            box.addView(NoteLinks.row(a, "\u25A4  " + (title.isEmpty() ? "-" : title),
                    v -> a.startActivity(editor(a, s.optString("id"), null, null))), -1, -2);
        }
        box.addView(NoteLinks.action(a, R.string.sheet_for_patient,
                v -> a.startActivity(editor(a, null, patientId, patientName))), -1, -2);
    }
}
