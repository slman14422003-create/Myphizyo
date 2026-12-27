package com.ast2012a.clinicalmaster;

import android.app.DatePickerDialog;
import android.app.Dialog;
import android.content.Context;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.SeekBar;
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
import java.util.Calendar;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public class PatientSheetActivity extends BaseActivity {
    private static final String[] FLAG_KEYS = {"pm", "imp", "preg", "epi", "ca", "anti", "dm", "htn", "night", "numb", "fever", "wl", "trauma", "bb"};
    private static final int[] FLAG_LABELS = {R.string.sh_f_pacemaker, R.string.sh_f_implant, R.string.sh_f_pregnant,
            R.string.sh_f_epilepsy, R.string.sh_f_cancer, R.string.sh_f_anticoag, R.string.sh_f_diabetes,
            R.string.sh_f_hypertension, R.string.sh_f_nightpain, R.string.sh_f_numbness, R.string.sh_f_fever,
            R.string.sh_f_weightloss, R.string.sh_f_trauma, R.string.sh_f_bladder};
    private static final int[] VISIT_LABELS = {R.string.sh_v_initial, R.string.sh_v_follow, R.string.sh_v_discharge};
    private static final int[] KIND_LABELS = {R.string.sh_k_xray, R.string.sh_k_mri, R.string.sh_k_ct, R.string.sh_k_us, R.string.sh_k_other};
    private static final String[] LAB_PRESETS = {"CBC", "ESR", "CRP", "RF", "Anti-CCP", "ANA", "Uric acid", "Vitamin D", "Calcium",
            "HbA1c", "Fasting glucose", "Creatinine", "Vitamin B12", "TSH", "Lipid profile", "HLA-B27"};

    private final class Strip {
        final List<String> names = new ArrayList<>();
        final HorizontalScrollView view;
        final LinearLayout row;

        Strip() {
            view = new HorizontalScrollView(PatientSheetActivity.this);
            view.setHorizontalScrollBarEnabled(false);
            view.setOverScrollMode(View.OVER_SCROLL_NEVER);
            row = new LinearLayout(PatientSheetActivity.this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            view.addView(row);
        }

        void render() {
            row.removeAllViews();
            int s = dp(78);
            for (final String name : names) {
                FrameLayout cell = new FrameLayout(PatientSheetActivity.this);
                ImageView im = new ImageView(PatientSheetActivity.this);
                im.setScaleType(ImageView.ScaleType.CENTER_CROP);
                GradientDrawable bg = new GradientDrawable();
                bg.setCornerRadius(dp(12));
                bg.setColor(Ui.attr(PatientSheetActivity.this, R.attr.cmSurface2));
                im.setBackground(bg);
                im.setClipToOutline(true);
                im.setOutlineProvider(new android.view.ViewOutlineProvider() {
                    @Override
                    public void getOutline(View v, android.graphics.Outline o) {
                        o.setRoundRect(0, 0, v.getWidth(), v.getHeight(), dp(12));
                    }
                });
                final File f = NoteMedia.file(PatientSheetActivity.this, NoteMedia.IMAGES, name);
                TreeKit.loadAsync(PatientSheetActivity.this, im, () -> NoteMedia.decode(f, 240));
                im.setOnClickListener(v -> showImage(name));
                cell.addView(im, new FrameLayout.LayoutParams(s, s));
                ImageView x = new ImageView(PatientSheetActivity.this);
                x.setImageResource(R.drawable.ic_close);
                x.setImageTintList(ColorStateList.valueOf(0xFFFFFFFF));
                x.setPadding(dp(5), dp(5), dp(5), dp(5));
                GradientDrawable xb = new GradientDrawable();
                xb.setShape(GradientDrawable.OVAL);
                xb.setColor(0xAA000000);
                x.setBackground(xb);
                x.setOnClickListener(v -> {
                    names.remove(name);
                    render();
                });
                FrameLayout.LayoutParams xl = new FrameLayout.LayoutParams(dp(24), dp(24), Gravity.TOP | Gravity.END);
                xl.setMargins(dp(4), dp(4), dp(4), dp(4));
                cell.addView(x, xl);
                LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(s, s);
                cl.setMarginEnd(dp(8));
                row.addView(cell, cl);
            }
            View add = TreeKit.actionDisc(PatientSheetActivity.this, R.drawable.ic_plus, getString(R.string.sh_add_photos), false,
                    () -> attach(this));
            row.addView(add, new LinearLayout.LayoutParams(dp(48), dp(48)));
        }
    }

    private final class ImgEntry {
        int kind;
        EditText date;
        EditText findings;
        Strip strip = new Strip();
        View card;
        List<TreeKit.Cap> chips = new ArrayList<>();
    }

    private final class LabEntry {
        EditText name;
        EditText value;
        EditText date;
        EditText comment;
        Strip strip = new Strip();
        View card;
    }

    private String sheetId;
    private String patientId = "";
    private String patientName = "";
    private int visit;
    private int pain = -1;
    private final Map<String, EditText> fields = new LinkedHashMap<>();
    private final Set<String> flags = new LinkedHashSet<>();
    private final List<ImgEntry> imaging = new ArrayList<>();
    private final List<LabEntry> labs = new ArrayList<>();
    private Strip others;
    private final Map<String, String> captions = new HashMap<>();
    private final Set<String> persisted = new HashSet<>();
    private final Set<String> fresh = new HashSet<>();
    private final List<TreeKit.Cap> visitChips = new ArrayList<>();
    private LinearLayout form;
    private LinearLayout imagingList;
    private LinearLayout labList;
    private TreeKit.Cap patientCap;
    private TextView painLabel;
    private TextView barSub;
    private ActivityResultLauncher<String[]> picker;
    private Strip pendingStrip;
    private boolean saving;

    private int dp(int v) {
        return TreeKit.dp(this, v);
    }

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        setContentView(R.layout.activity_patient_sheet);
        ((MaterialToolbar) findViewById(R.id.toolbar)).setNavigationOnClickListener(v -> finish());
        barSub = findViewById(R.id.sheet_bar_sub);
        picker = registerForActivityResult(new ActivityResultContracts.OpenMultipleDocuments(), this::attached);
        form = findViewById(R.id.sheet_form);
        others = new Strip();

        sheetId = getIntent().getStringExtra(PatientSheets.EXTRA_SHEET);
        JSONObject ex = null;
        if (sheetId != null) {
            JSONArray all = PatientSheets.load(this);
            int at = PatientSheets.indexOf(all, sheetId);
            if (at >= 0) ex = all.optJSONObject(at);
        }
        if (ex == null) {
            ex = new JSONObject();
            sheetId = UUID.randomUUID().toString();
            String pid = getIntent().getStringExtra(PatientSheets.EXTRA_PATIENT);
            String pn = getIntent().getStringExtra(PatientSheets.EXTRA_PATIENT_NAME);
            if (pid != null) patientId = pid;
            if (pn != null) patientName = pn;
        } else {
            patientId = ex.optString("pid");
            patientName = ex.optString("pn");
        }
        visit = Math.max(0, Math.min(2, ex.optInt("vt")));
        pain = ex.optInt("pv", -1);
        JSONArray fl = ex.optJSONArray("flags");
        if (fl != null) for (int i = 0; i < fl.length(); i++) flags.add(fl.optString(i));
        persisted.addAll(PatientSheets.images(ex));

        buildPatient(ex);
        buildComplaint(ex);
        buildMedical(ex);
        buildDoctor(ex);
        buildImaging(ex);
        buildLabs(ex);
        buildExam(ex);
        buildPlan(ex);
        buildOther(ex);
        buildDock();
        updateBar();
    }

    private void updateBar() {
        barSub.setText(patientName);
        barSub.setVisibility(patientName.isEmpty() ? View.GONE : View.VISIBLE);
    }

    private void buildDock() {
        LinearLayout dock = findViewById(R.id.sheet_dock);
        TreeKit.Cap save = TreeKit.capsule(this, TreeKit.FILLED, R.drawable.ic_check, getString(R.string.notes_save), null);
        save.view.setOnClickListener(v -> {
            if (save(true)) {
                Ui.hapticConfirm(getWindow().getDecorView());
                Toast.makeText(this, R.string.sheet_saved, Toast.LENGTH_SHORT).show();
            }
        });
        TreeKit.Cap share = TreeKit.capsule(this, TreeKit.HERO, R.drawable.ic_share_out, getString(R.string.sheet_share), null);
        share.view.setOnClickListener(v -> share());
        LinearLayout.LayoutParams l1 = new LinearLayout.LayoutParams(0, -2, 1f);
        l1.setMarginEnd(dp(10));
        dock.addView(save.view, l1);
        dock.addView(share.view, new LinearLayout.LayoutParams(0, -2, 1f));
    }

    private LinearLayout section(int icon, int title, boolean open) {
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        final TreeKit.Cap cap = TreeKit.capsule(this, TreeKit.GROUP, icon, getString(title), null);
        TreeKit.addChevron(this, cap);
        cap.setOpen(open, false);
        final LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(6), dp(12), dp(6), dp(4));
        content.setVisibility(open ? View.VISIBLE : View.GONE);
        cap.view.setOnClickListener(v -> {
            boolean now = content.getVisibility() != View.VISIBLE;
            cap.setOpen(now, true);
            animateHeight(content, now);
        });
        wrap.addView(cap.view, new LinearLayout.LayoutParams(-1, -2));
        wrap.addView(content, new LinearLayout.LayoutParams(-1, -2));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.bottomMargin = dp(14);
        form.addView(wrap, lp);
        return content;
    }

    private void animateHeight(final View v, boolean open) {
        if (!TreeKit.animOn(this)) {
            v.setVisibility(open ? View.VISIBLE : View.GONE);
            return;
        }
        final ViewGroup.LayoutParams lp = v.getLayoutParams();
        if (open) {
            v.measure(View.MeasureSpec.makeMeasureSpec(((View) v.getParent()).getWidth(), View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
            final int target = v.getMeasuredHeight();
            lp.height = 0;
            v.setAlpha(0f);
            v.setVisibility(View.VISIBLE);
            android.animation.ValueAnimator a = android.animation.ValueAnimator.ofInt(0, target);
            if (Perf.ON) Perf.hook(a, "PatientSheetActivity:270");
            a.setDuration(MotionTokens.DUR_SLOW);
            a.setInterpolator(MotionTokens.ENTER);
            a.addUpdateListener(x -> {
                lp.height = (int) x.getAnimatedValue();
                v.setAlpha(x.getAnimatedFraction());
                v.requestLayout();
            });
            a.addListener(new android.animation.AnimatorListenerAdapter() {
                @Override
                public void onAnimationEnd(android.animation.Animator an) {
                    lp.height = ViewGroup.LayoutParams.WRAP_CONTENT;
                    v.setAlpha(1f);
                    v.requestLayout();
                }
            });
            a.start();
        } else {
            final int from = v.getHeight();
            android.animation.ValueAnimator a = android.animation.ValueAnimator.ofInt(from, 0);
            if (Perf.ON) Perf.hook(a, "PatientSheetActivity:289");
            a.setDuration(MotionTokens.DUR_NORMAL);
            a.setInterpolator(MotionTokens.ENTER);
            a.addUpdateListener(x -> {
                lp.height = (int) x.getAnimatedValue();
                v.setAlpha(1f - x.getAnimatedFraction());
                v.requestLayout();
            });
            a.addListener(new android.animation.AnimatorListenerAdapter() {
                @Override
                public void onAnimationEnd(android.animation.Animator an) {
                    v.setVisibility(View.GONE);
                    lp.height = ViewGroup.LayoutParams.WRAP_CONTENT;
                    v.setAlpha(1f);
                }
            });
            a.start();
        }
    }

    private TextView label(LinearLayout box, String text) {
        TextView t = TreeKit.label(this, text, 12f, true, 3);
        t.setTextColor(getColor(R.color.text_secondary));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(10);
        lp.bottomMargin = dp(4);
        box.addView(t, lp);
        return t;
    }

    private EditText input(LinearLayout box, String value, int lines) {
        EditText et = new EditText(this);
        et.setText(value);
        et.setTextSize(14.5f);
        et.setTextColor(getColor(R.color.text_primary));
        et.setHintTextColor(getColor(R.color.text_tertiary));
        et.setTextDirection(View.TEXT_DIRECTION_LOCALE);
        et.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START);
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(16));
        bg.setColor(Ui.attr(this, R.attr.cmSurface1));
        bg.setStroke(dp(1), Ui.attr(this, R.attr.cmStroke));
        et.setBackground(bg);
        et.setPadding(dp(14), dp(10), dp(14), dp(10));
        if (lines > 1) {
            et.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
            et.setMinLines(lines);
            et.setGravity(Gravity.TOP | Gravity.START);
        } else {
            et.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
            et.setSingleLine(true);
        }
        box.addView(et, new LinearLayout.LayoutParams(-1, -2));
        return et;
    }

    private EditText field(LinearLayout box, String key, int label, JSONObject ex, int lines) {
        label(box, getString(label));
        EditText et = input(box, ex.optString(key), lines);
        fields.put(key, et);
        return et;
    }

    private void datePick(final EditText et) {
        et.setFocusable(false);
        et.setClickable(true);
        et.setOnClickListener(v -> {
            Calendar c = Calendar.getInstance();
            new DatePickerDialog(this, (dp, y, m, d) -> {
                Calendar x = Calendar.getInstance();
                x.set(y, m, d);
                et.setText(Fmt.date(x.getTimeInMillis()));
            }, c.get(Calendar.YEAR), c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH)).show();
        });
        et.setOnLongClickListener(v -> {
            et.setText("");
            return true;
        });
    }

    private EditText dateField(LinearLayout box, String key, int label, JSONObject ex) {
        EditText et = field(box, key, label, ex, 1);
        datePick(et);
        return et;
    }

    private void styleChip(TreeKit.Cap c, boolean on) {
        if (on) {
            c.view.setBackground(TreeKit.gradientPill(this));
            c.title.setTextColor(Ui.attr(this, R.attr.cmOnPrimary));
        } else {
            c.view.setBackground(TreeKit.pill(this, Ui.attr(this, R.attr.cmSurface1), Ui.attr(this, R.attr.cmStroke), 1f));
            c.title.setTextColor(Ui.attr(this, android.R.attr.textColorPrimary));
        }
    }

    private TreeKit.Cap chip(WrapLayout wrap, String text, boolean on, Runnable click) {
        TreeKit.Cap c = TreeKit.capsule(this, TreeKit.LEAF, 0, text, null);
        c.title.setMaxLines(1);
        c.view.setMinimumHeight(dp(38));
        c.view.setPadding(dp(8), 0, dp(8), 0);
        styleChip(c, on);
        c.view.setOnClickListener(v -> click.run());
        wrap.addView(c.view);
        return c;
    }

    private void buildPatient(JSONObject ex) {
        LinearLayout box = section(R.drawable.ic_users, R.string.sh_s_patient, true);
        patientCap = TreeKit.capsule(this, TreeKit.HERO, R.drawable.ic_users, getString(R.string.sheet_patient_pick), null);
        patientCap.view.setOnClickListener(v -> NoteLinks.pick(this, NoteLinks.PATIENT, t -> {
            patientId = t.id;
            patientName = t.name;
            showPatient();
        }));
        box.addView(patientCap.view, new LinearLayout.LayoutParams(-1, -2));
        showPatient();
        label(box, getString(R.string.sheet_title_hint));
        fields.put("t", input(box, ex.optString("t"), 1));
        label(box, getString(R.string.sh_visit));
        WrapLayout wrap = new WrapLayout(this);
        for (int i = 0; i < VISIT_LABELS.length; i++) {
            final int k = i;
            TreeKit.Cap c = chip(wrap, getString(VISIT_LABELS[i]), visit == i, () -> {
                visit = k;
                for (int j = 0; j < visitChips.size(); j++) styleChip(visitChips.get(j), j == visit);
            });
            visitChips.add(c);
        }
        box.addView(wrap, new LinearLayout.LayoutParams(-1, -2));
    }

    private void showPatient() {
        String sub = null;
        if (!patientId.isEmpty()) {
            Patient p = PatientManager.getPatient(this, patientId);
            if (p != null) {
                List<String> parts = new ArrayList<>();
                if (p.age > 0) parts.add(String.valueOf(p.age));
                if (p.gender != null && !p.gender.isEmpty()) parts.add(p.gender);
                if (p.diagnosis != null && !p.diagnosis.isEmpty()) parts.add(p.diagnosis);
                if (!parts.isEmpty()) sub = android.text.TextUtils.join("  \u00B7  ", parts);
            }
        }
        patientCap.title.setText(patientName.isEmpty() ? getString(R.string.sheet_patient_pick) : patientName);
        patientCap.sub.setText(sub == null ? "" : sub);
        patientCap.sub.setVisibility(sub == null ? View.GONE : View.VISIBLE);
        if (patientCap.more != null) {
            patientCap.view.removeView(patientCap.more);
            patientCap.more = null;
        }
        if (!patientName.isEmpty()) {
            TreeKit.addTrail(this, patientCap, R.drawable.ic_close, getString(R.string.sheet_patient_remove), () -> {
                patientId = "";
                patientName = "";
                showPatient();
            });
        }
        if (barSub != null) updateBar();
    }

    private void buildComplaint(JSONObject ex) {
        LinearLayout box = section(R.drawable.ic_pulse, R.string.sh_s_complaint, true);
        field(box, "cc", R.string.sh_cc, ex, 3);
        field(box, "onset", R.string.sh_onset, ex, 1);
        field(box, "mech", R.string.sh_mech, ex, 2);
        painLabel = label(box, "");
        final SeekBar seek = new SeekBar(this);
        seek.setMax(10);
        seek.setProgress(Math.max(0, pain));
        seek.setProgressTintList(ColorStateList.valueOf(Ui.attr(this, R.attr.cmPrimary)));
        seek.setThumbTintList(ColorStateList.valueOf(Ui.attr(this, R.attr.cmPrimary)));
        seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar s, int p, boolean fromUser) {
                if (fromUser) {
                    pain = p;
                    showPain();
                }
            }

            @Override
            public void onStartTrackingTouch(SeekBar s) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar s) {
            }
        });
        painLabel.setOnClickListener(v -> {
            pain = -1;
            seek.setProgress(0);
            showPain();
        });
        box.addView(seek, new LinearLayout.LayoutParams(-1, -2));
        showPain();
        field(box, "ploc", R.string.sh_ploc, ex, 1);
        field(box, "agg", R.string.sh_agg, ex, 2);
        field(box, "rel", R.string.sh_rel, ex, 2);
        field(box, "prev", R.string.sh_prev, ex, 2);
    }

    private void showPain() {
        painLabel.setText(pain < 0 ? getString(R.string.sh_pain_none) : getString(R.string.sh_pain, pain));
    }

    private void buildMedical(JSONObject ex) {
        LinearLayout box = section(R.drawable.ic_clipboard, R.string.sh_s_medical, false);
        field(box, "hx", R.string.sh_hx, ex, 3);
        field(box, "surg", R.string.sh_surg, ex, 2);
        field(box, "meds", R.string.sh_meds, ex, 2);
        field(box, "alg", R.string.sh_alg, ex, 1);
        label(box, getString(R.string.sh_flags));
        WrapLayout wrap = new WrapLayout(this);
        for (int i = 0; i < FLAG_KEYS.length; i++) {
            final String key = FLAG_KEYS[i];
            final TreeKit.Cap[] holder = new TreeKit.Cap[1];
            holder[0] = chip(wrap, getString(FLAG_LABELS[i]), flags.contains(key), () -> {
                if (!flags.remove(key)) flags.add(key);
                styleChip(holder[0], flags.contains(key));
            });
        }
        box.addView(wrap, new LinearLayout.LayoutParams(-1, -2));
    }

    private void buildDoctor(JSONObject ex) {
        LinearLayout box = section(R.drawable.ic_shield, R.string.sh_s_doctor, false);
        field(box, "dr", R.string.sh_dr_name, ex, 1);
        field(box, "drs", R.string.sh_dr_spec, ex, 1);
        dateField(box, "drd", R.string.sh_dr_date, ex);
        field(box, "dx", R.string.sh_dr_dx, ex, 2);
        field(box, "dn", R.string.sh_dr_notes, ex, 4);
        field(box, "drest", R.string.sh_dr_restrict, ex, 2);
    }

    private LinearLayout card(LinearLayout parent) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(dp(12), dp(4), dp(12), dp(12));
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(20));
        bg.setColor(Ui.attr(this, R.attr.cmSurface2));
        bg.setStroke(dp(1), Ui.attr(this, R.attr.cmStroke));
        c.setBackground(bg);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.bottomMargin = dp(12);
        parent.addView(c, lp);
        return c;
    }

    private void buildImaging(JSONObject ex) {
        LinearLayout box = section(R.drawable.ic_spread, R.string.sh_s_imaging, false);
        imagingList = new LinearLayout(this);
        imagingList.setOrientation(LinearLayout.VERTICAL);
        box.addView(imagingList, new LinearLayout.LayoutParams(-1, -2));
        JSONArray arr = ex.optJSONArray("img");
        if (arr != null) {
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o != null) addImaging(o);
            }
        }
        TreeKit.Cap add = TreeKit.capsule(this, TreeKit.LEAF, R.drawable.ic_plus, getString(R.string.sh_img_add), null);
        add.view.setOnClickListener(v -> addImaging(new JSONObject()));
        box.addView(add.view, new LinearLayout.LayoutParams(-1, -2));
    }

    private void addImaging(JSONObject o) {
        final ImgEntry e = new ImgEntry();
        e.kind = Math.max(0, Math.min(KIND_LABELS.length - 1, o.optInt("k")));
        LinearLayout c = card(imagingList);
        e.card = c;
        label(c, getString(R.string.sh_img_kind));
        WrapLayout wrap = new WrapLayout(this);
        for (int i = 0; i < KIND_LABELS.length; i++) {
            final int k = i;
            e.chips.add(chip(wrap, getString(KIND_LABELS[i]), e.kind == i, () -> {
                e.kind = k;
                for (int j = 0; j < e.chips.size(); j++) styleChip(e.chips.get(j), j == e.kind);
            }));
        }
        c.addView(wrap, new LinearLayout.LayoutParams(-1, -2));
        label(c, getString(R.string.sh_date));
        e.date = input(c, o.optString("d"), 1);
        datePick(e.date);
        label(c, getString(R.string.sh_img_findings));
        e.findings = input(c, o.optString("f"), 3);
        JSONArray names = o.optJSONArray("i");
        if (names != null) for (int i = 0; i < names.length(); i++) e.strip.names.add(names.optString(i));
        label(c, getString(R.string.sh_photos));
        e.strip.render();
        c.addView(e.strip.view, new LinearLayout.LayoutParams(-1, -2));
        View del = TreeKit.actionDisc(this, R.drawable.ic_trash, getString(R.string.notes_delete), true, () -> {
            imaging.remove(e);
            imagingList.removeView(e.card);
        });
        LinearLayout.LayoutParams dl = new LinearLayout.LayoutParams(dp(42), dp(42));
        dl.topMargin = dp(10);
        dl.gravity = Gravity.END;
        c.addView(del, dl);
        imaging.add(e);
    }

    private void buildLabs(JSONObject ex) {
        LinearLayout box = section(R.drawable.ic_bulb, R.string.sh_s_labs, false);
        labList = new LinearLayout(this);
        labList.setOrientation(LinearLayout.VERTICAL);
        box.addView(labList, new LinearLayout.LayoutParams(-1, -2));
        JSONArray arr = ex.optJSONArray("lab");
        if (arr != null) {
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o != null) addLab(o);
            }
        }
        TreeKit.Cap add = TreeKit.capsule(this, TreeKit.LEAF, R.drawable.ic_plus, getString(R.string.sh_lab_add), null);
        add.view.setOnClickListener(v -> {
            CharSequence[] items = new CharSequence[LAB_PRESETS.length + 1];
            for (int i = 0; i < LAB_PRESETS.length; i++) items[i] = LAB_PRESETS[i];
            items[LAB_PRESETS.length] = getString(R.string.sh_lab_custom);
            new ClaudeDialog(this)
                    .setTitle(getString(R.string.sh_lab_quick))
                    .setItems(items, (d, which) -> {
                        try {
                            addLab(new JSONObject().put("n", which < LAB_PRESETS.length ? LAB_PRESETS[which] : ""));
                        } catch (JSONException ignored) {
                        }
                    })
                    .show();
        });
        box.addView(add.view, new LinearLayout.LayoutParams(-1, -2));
    }

    private void addLab(JSONObject o) {
        final LabEntry e = new LabEntry();
        LinearLayout c = card(labList);
        e.card = c;
        label(c, getString(R.string.sh_lab_name));
        e.name = input(c, o.optString("n"), 1);
        label(c, getString(R.string.sh_lab_value));
        e.value = input(c, o.optString("v"), 1);
        label(c, getString(R.string.sh_date));
        e.date = input(c, o.optString("d"), 1);
        datePick(e.date);
        label(c, getString(R.string.sh_lab_comment));
        e.comment = input(c, o.optString("c"), 2);
        JSONArray names = o.optJSONArray("i");
        if (names != null) for (int i = 0; i < names.length(); i++) e.strip.names.add(names.optString(i));
        label(c, getString(R.string.sh_photos));
        e.strip.render();
        c.addView(e.strip.view, new LinearLayout.LayoutParams(-1, -2));
        View del = TreeKit.actionDisc(this, R.drawable.ic_trash, getString(R.string.notes_delete), true, () -> {
            labs.remove(e);
            labList.removeView(e.card);
        });
        LinearLayout.LayoutParams dl = new LinearLayout.LayoutParams(dp(42), dp(42));
        dl.topMargin = dp(10);
        dl.gravity = Gravity.END;
        c.addView(del, dl);
        labs.add(e);
    }

    private void buildExam(JSONObject ex) {
        LinearLayout box = section(R.drawable.ic_zap, R.string.sh_s_exam, false);
        field(box, "obs", R.string.sh_obs, ex, 3);
        field(box, "rom", R.string.sh_rom, ex, 3);
        field(box, "mmt", R.string.sh_mmt, ex, 2);
        field(box, "st", R.string.sh_st, ex, 3);
        field(box, "fn", R.string.sh_fn, ex, 2);
    }

    private void buildPlan(JSONObject ex) {
        LinearLayout box = section(R.drawable.ic_check, R.string.sh_s_plan, false);
        field(box, "pd", R.string.sh_pd, ex, 2);
        field(box, "goals", R.string.sh_goals, ex, 3);
        field(box, "plan", R.string.sh_plan, ex, 4);
        field(box, "fu", R.string.sh_fu, ex, 3);
    }

    private void buildOther(JSONObject ex) {
        LinearLayout box = section(R.drawable.ic_folder, R.string.sh_s_other, false);
        field(box, "b", R.string.sh_notes, ex, 4);
        JSONArray it = ex.optJSONArray("it");
        if (it != null) {
            for (int i = 0; i < it.length(); i++) {
                JSONObject o = it.optJSONObject(i);
                if (o == null || o.optString("i").isEmpty()) continue;
                others.names.add(o.optString("i"));
                captions.put(o.optString("i"), o.optString("c"));
            }
        }
        label(box, getString(R.string.sheet_images));
        others.render();
        box.addView(others.view, new LinearLayout.LayoutParams(-1, -2));
    }

    private void showImage(final String name) {
        final File f = NoteMedia.file(this, NoteMedia.IMAGES, name);
        final Dialog d = new Dialog(this, android.R.style.Theme_Black_NoTitleBar_Fullscreen);
        final ImageView im = new ImageView(this);
        im.setScaleType(ImageView.ScaleType.FIT_CENTER);
        im.setBackgroundColor(0xFF000000);
        im.setOnClickListener(v -> d.dismiss());
        d.setContentView(im);
        if (AppLock.isSecureEnabled(this) && d.getWindow() != null) {
            d.getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE);
        }
        d.show();
        TreeKit.loadAsync(this, im, () -> NoteMedia.decode(f, 1800));
    }

    private void attach(Strip strip) {
        pendingStrip = strip;
        picker.launch(new String[]{"image/*"});
    }

    private void attached(List<Uri> uris) {
        final Strip target = pendingStrip;
        pendingStrip = null;
        if (uris == null || uris.isEmpty() || target == null) return;
        final Context app = getApplicationContext();
        Bg.run(this, () -> {
            List<String> names = new ArrayList<>();
            for (Uri uri : uris) names.add(NoteMedia.add(app, uri));
            return names;
        }, names -> {
            boolean failed = false;
            for (String name : names) {
                if (name == null) {
                    failed = true;
                    continue;
                }
                target.names.add(name);
                fresh.add(name);
            }
            target.render();
            if (failed) Toast.makeText(this, R.string.note_image_failed, Toast.LENGTH_SHORT).show();
        });
    }

    private JSONArray names(Strip s) {
        JSONArray a = new JSONArray();
        for (String n : s.names) a.put(n);
        return a;
    }

    private JSONObject build() throws JSONException {
        JSONObject o = new JSONObject();
        for (Map.Entry<String, EditText> e : fields.entrySet()) o.put(e.getKey(), e.getValue().getText().toString().trim());
        String title = o.optString("t");
        if (title.isEmpty()) title = patientName.isEmpty() ? getString(R.string.sheet_untitled) : patientName;
        o.put("t", title);
        o.put("id", sheetId).put("ts", System.currentTimeMillis()).put("pid", patientId).put("pn", patientName)
                .put("vt", visit).put("pv", pain);
        JSONArray fl = new JSONArray();
        for (String k : FLAG_KEYS) if (flags.contains(k)) fl.put(k);
        o.put("flags", fl);
        JSONArray img = new JSONArray();
        for (ImgEntry e : imaging) {
            img.put(new JSONObject().put("k", e.kind).put("d", e.date.getText().toString().trim())
                    .put("f", e.findings.getText().toString().trim()).put("i", names(e.strip)));
        }
        o.put("img", img);
        JSONArray lab = new JSONArray();
        for (LabEntry e : labs) {
            lab.put(new JSONObject().put("n", e.name.getText().toString().trim()).put("v", e.value.getText().toString().trim())
                    .put("d", e.date.getText().toString().trim()).put("c", e.comment.getText().toString().trim())
                    .put("i", names(e.strip)));
        }
        o.put("lab", lab);
        JSONArray it = new JSONArray();
        for (String n : others.names) {
            String c = captions.get(n);
            it.put(new JSONObject().put("i", n).put("c", c == null ? "" : c));
        }
        o.put("it", it);
        return o;
    }

    private boolean hasContent(JSONObject o) {
        return PatientSheets.filled(o) > 0 || !patientId.isEmpty()
                || !fields.get("t").getText().toString().trim().isEmpty();
    }

    private boolean save(boolean force) {
        if (saving) return false;
        saving = true;
        try {
            JSONObject sheet = build();
            if (!force && !hasContent(sheet)) return false;
            JSONArray all = PatientSheets.load(this);
            int at = PatientSheets.indexOf(all, sheetId);
            if (at < 0) all.put(sheet);
            else all.put(at, sheet);
            if (!PatientSheets.store(this, all)) {
                if (force) Toast.makeText(this, R.string.notes_failed, Toast.LENGTH_SHORT).show();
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
            if (force) Toast.makeText(this, R.string.notes_failed, Toast.LENGTH_SHORT).show();
            return false;
        } finally {
            saving = false;
        }
    }

    private void share() {
        if (!save(true)) return;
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
    protected void onPause() {
        super.onPause();
        if (!isFinishing()) save(false);
    }

    @Override
    public void finish() {
        save(false);
        super.finish();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (isFinishing() && !fresh.isEmpty()) {
            Set<String> keep = new HashSet<>(persisted);
            List<String> drop = new ArrayList<>();
            for (String n : fresh) if (!keep.contains(n)) drop.add(n);
            NoteMedia.delete(this, drop);
        }
    }
}
