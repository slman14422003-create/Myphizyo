package com.ast2012a.clinicalmaster;

import android.content.res.ColorStateList;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.appbar.MaterialToolbar;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.List;

public class UserGuideActivity extends BaseActivity {
    private LayoutInflater inflater;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_user_guide);
        inflater = LayoutInflater.from(this);

        MaterialToolbar toolbar = findViewById(R.id.toolbar);
        toolbar.setTitle(R.string.ui_user_guide);
        toolbar.setNavigationOnClickListener(v -> finish());

        LinearLayout container = findViewById(R.id.guide_container);

        new Thread(() -> {
            final List<JSONObject> sections = DataManager.loadUserGuide(this);
            runOnUiThread(() -> buildGuide(container, sections, 0));
        }).start();
    }

    private void buildGuide(final LinearLayout container, final List<JSONObject> sections, final int from) {
        if (isDestroyed()) return;
        int end = Math.min(sections.size(), from + 2);
        for (int i = from; i < end; i++) addSection(container, sections.get(i));
        if (end < sections.size()) {
            container.postOnAnimation(() -> buildGuide(container, sections, end));
        } else {
            Motion.playOnce(container);
        }
    }

    private void addSection(LinearLayout container, JSONObject section) {
        String title = section.optString("title", "");
        String icon = section.optString("icon", "");
        if (!title.isEmpty()) addSectionTitle(container, title, icon);

        String body = section.optString("body", "");
        if (!body.isEmpty()) {
            addTextCard(container, body, section.optBoolean("tip", false));
        }

        JSONArray scenes = section.optJSONArray("scenes");
        if (scenes != null && scenes.length() > 0) addScenes(container, scenes);

        JSONArray bullets = section.optJSONArray("bullets");
        if (bullets != null && bullets.length() > 0) {
            addBulletCard(container, bullets, section.optBoolean("warning", false));
        }
    }

    private void addSectionTitle(LinearLayout container, String title, String iconName) {
        TextView t = (TextView) inflater.inflate(R.layout.item_section_title, container, false);
        t.setText(title);
        int iconRes = iconFor(iconName);
        if (iconRes != 0) {
            t.setCompoundDrawablesRelativeWithIntrinsicBounds(iconRes, 0, 0, 0);
            t.setCompoundDrawablePadding(Ui.dp(this, 8));
            t.setCompoundDrawableTintList(ColorStateList.valueOf(Ui.attr(this, R.attr.cmPrimary)));
        }
        container.addView(t);
    }

    private void addTextCard(LinearLayout container, String body, boolean tip) {
        View card = inflater.inflate(R.layout.item_text_card, container, false);
        card.findViewById(R.id.text_card_label).setVisibility(View.GONE);
        TextView bodyView = card.findViewById(R.id.text_card_body);
        bodyView.setText(BidiText.fix(body));
        if (tip) {
            card.setBackgroundResource(R.drawable.bg_tip_callout);
            bodyView.setTextColor(getColor(R.color.m3_on_tertiary_container));
        }
        container.addView(card);
    }

    private void addScenes(LinearLayout container, JSONArray scenes) {
        for (int i = 0; i < scenes.length(); i++) {
            JSONObject o = scenes.optJSONObject(i);
            if (o == null) continue;
            String id = o.optString("id", "");
            if (!GuideSceneView.hasScene(id)) continue;

            View card = inflater.inflate(R.layout.item_guide_scene, container, false);
            TextView caption = card.findViewById(R.id.guide_scene_caption);
            String cap = o.optString("caption", "");
            if (cap.isEmpty()) caption.setVisibility(View.GONE);
            else caption.setText(BidiText.fix(cap));

            GuideSceneView view = card.findViewById(R.id.guide_scene);
            view.setScene(id);

            LinearLayout box = card.findViewById(R.id.guide_steps);
            JSONArray steps = o.optJSONArray("steps");
            int count = Math.min(view.targetCount(), steps == null ? 0 : steps.length());
            View[] rows = new View[count];
            TextView[] nums = new TextView[count];
            TextView[] texts = new TextView[count];
            for (int j = 0; j < count; j++) {
                View row = inflater.inflate(R.layout.item_guide_step, box, false);
                nums[j] = row.findViewById(R.id.step_num);
                texts[j] = row.findViewById(R.id.step_text);
                nums[j].setText(GuideSceneView.num(j + 1));
                texts[j].setText(BidiText.fix(steps.optString(j, "")));
                rows[j] = row;
                styleStep(rows[j], nums[j], texts[j], false);
                box.addView(row);
            }
            if (count == 0) box.setVisibility(View.GONE);

            view.setListener(k -> view.post(() -> {
                for (int j = 0; j < rows.length; j++) styleStep(rows[j], nums[j], texts[j], j == k);
            }));
            container.addView(card);
        }
    }

    private void styleStep(View row, TextView num, TextView text, boolean active) {
        int accent = Ui.attr(this, R.attr.cmPrimary);
        GradientDrawable dot = new GradientDrawable();
        dot.setShape(GradientDrawable.OVAL);
        dot.setColor(active ? accent : (accent & 0x00FFFFFF) | 0x99000000);
        num.setBackground(dot);
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(Ui.dp(this, 10));
        bg.setColor(active ? (accent & 0x00FFFFFF) | 0x1F000000 : 0);
        row.setBackground(bg);
        text.setAlpha(active ? 1f : 0.72f);
    }

    private void addBulletCard(LinearLayout container, JSONArray bullets, boolean warning) {
        View card = inflater.inflate(R.layout.item_list_card, container, false);
        if (warning) card.setBackgroundResource(R.drawable.bg_glass_card_warning);
        card.findViewById(R.id.list_title).setVisibility(View.GONE);
        LinearLayout list = card.findViewById(R.id.list_container);
        for (int i = 0; i < bullets.length(); i++) {
            String line = bullets.optString(i, "");
            if (line.isEmpty()) continue;
            View row = inflater.inflate(R.layout.item_bullet_row, list, false);
            TextView bulletText = row.findViewById(R.id.bullet_text);
            bulletText.setText(BidiText.fix(line));
            list.addView(row);
        }
        container.addView(card);
    }

        private int iconFor(String name) {
        switch (name) {
            case "smartphone": return R.drawable.ic_smartphone;
            case "zap": return R.drawable.ic_zap;
            case "ban": return R.drawable.ic_ban;
            case "alert": return R.drawable.ic_alert;
            case "shield": return R.drawable.ic_shield;
            case "info": return R.drawable.ic_info;
            case "folder": return R.drawable.ic_folder;
            case "sliders": return R.drawable.ic_settings;
            case "book": return R.drawable.ic_book;
            case "check": return R.drawable.ic_check;
            case "refresh": return R.drawable.ic_refresh;
            case "lock": return R.drawable.ic_lock;
            case "help": return R.drawable.ic_help;
            case "trash": return R.drawable.ic_trash;
            case "clipboard": return R.drawable.ic_clipboard;
            case "globe": return R.drawable.ic_globe;
            case "pulse": return R.drawable.ic_pulse;
            case "phone": return R.drawable.ic_phone;
            default: return 0;
        }
    }

    @Override
    public void finish() {
        super.finish();
        Motion.back(this);
    }
}
