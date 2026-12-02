package com.ast2012a.clinicalmaster;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.net.Uri;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewConfiguration;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.core.content.ContextCompat;
import androidx.dynamicanimation.animation.DynamicAnimation;
import androidx.dynamicanimation.animation.FloatPropertyCompat;
import androidx.dynamicanimation.animation.SpringAnimation;
import androidx.dynamicanimation.animation.SpringForce;

import com.google.android.material.snackbar.Snackbar;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.List;

public class SchedulePanel {
    private static final int[] PALETTE = {
            R.color.primary_cyan, R.color.accent_green, R.color.accent_gold,
            R.color.accent_violet, R.color.accent_red
    };

    /** Colour for a patient's schedule marker; the first slot follows the active theme. */
    static int colorFor(android.content.Context ctx, String patientId) {
        int idx = Math.abs(patientId == null ? 0 : patientId.hashCode()) % PALETTE.length;
        if (idx == 0) return Ui.attr(ctx, R.attr.cmPrimary);
        return ContextCompat.getColor(ctx, PALETTE[idx]);
    }

    private static final int STATUS_DONE = 0;
    private static final int STATUS_UPCOMING = 1;
    private static final int STATUS_UNLOGGED = 2;

    private static final class Item {
        final Patient patient;
        final int minutes;

        Item(Patient patient, int minutes) {
            this.patient = patient;
            this.minutes = minutes;
        }
    }

    private final Activity host;
    private final LayoutInflater inflater;
    private final LinearLayout dayStrip;
    private final LinearLayout agenda;
    private final TextView dayTitle;
    private final TextView dayCount;
    private final Runnable onDataChanged;
    private final Runnable onSelectionChanged;

    private List<Patient> patients = new ArrayList<>();
    private final long[] dayStart = new long[7];
    private final List<List<Item>> week = new ArrayList<>();
    private int todayIdx;
    private int selected;
    private boolean selectionInitialized;
    private boolean rendered;
    private final View addButton;
    private final View daySelector;
    private final SpringAnimation selectorX;
    private final SpringAnimation selectorW;
    private LinearLayout[] stripCells = new LinearLayout[0];
    private TextView[] stripNames = new TextView[0];
    private TextView[] stripNums = new TextView[0];
    private View[] stripDots = new View[0];
    private boolean[] stripMonthStart = new boolean[0];

    private static final FloatPropertyCompat<View> VIEW_WIDTH = new FloatPropertyCompat<View>("selectorWidth") {
        @Override
        public float getValue(View v) {
            ViewGroup.LayoutParams lp = v.getLayoutParams();
            return lp.width > 0 ? lp.width : v.getWidth();
        }

        @Override
        public void setValue(View v, float value) {
            ViewGroup.LayoutParams lp = v.getLayoutParams();
            lp.width = Math.max(0, Math.round(value));
            v.setLayoutParams(lp);
        }
    };

    public SchedulePanel(Activity host, View root, Runnable onDataChanged, Runnable onSelectionChanged) {
        this.host = host;
        this.inflater = LayoutInflater.from(host);
        this.dayStrip = root.findViewById(R.id.day_strip);
        this.agenda = root.findViewById(R.id.agenda_container);
        this.dayTitle = root.findViewById(R.id.day_title);
        this.dayCount = root.findViewById(R.id.day_count);
        this.onDataChanged = onDataChanged;
        this.onSelectionChanged = onSelectionChanged;
        this.addButton = root.findViewById(R.id.btn_agenda_add);
        this.daySelector = root.findViewById(R.id.day_selector);
        if (daySelector != null) {
            selectorX = newSelectorSpring(daySelector, DynamicAnimation.TRANSLATION_X);
            selectorW = newSelectorSpring(daySelector, VIEW_WIDTH);
            dayStrip.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
                if (!selectorX.isRunning() && !selectorW.isRunning()) moveSelector(false);
            });
        } else {
            selectorX = null;
            selectorW = null;
        }
        if (addButton != null) {
            addButton.setOnClickListener(v -> PatientDialogs.pickPatient(host,
                    host.getString(R.string.sched_add_for_whom), patient ->
                            PatientDialogs.showSession(host, patient.id, null, null,
                                    dayStart[selected], this::afterSessionSaved)));
            Ui.applyPressFeedback(addButton);
        }
    }

    public void onResume() {
        patients = PatientManager.loadPatients(host);
        buildWeek();
        if (!selectionInitialized) {
            selected = todayIdx;
            selectionInitialized = true;
        }
        renderStrip();
        renderDay(!rendered);
        rendered = true;
    }

    public int getSelected() {
        return selected;
    }

    public void setSelected(int index) {
        if (index < 0 || index > 6) return;
        selected = index;
        selectionInitialized = true;
    }

    public String countLabel() {
        if (selected < 0 || selected >= week.size()) return "";
        return Fmt.sessionsLabel(week.get(selected).size());
    }

    private void buildWeek() {
        long now = System.currentTimeMillis();
        long todayStart = Fmt.startOfDay(now);
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(todayStart);
        int todayDow = c.get(Calendar.DAY_OF_WEEK);
        todayIdx = 0;
        for (int i = 0; i < Patient.WEEK_ORDER.length; i++) {
            if (Patient.WEEK_ORDER[i] == todayDow) todayIdx = i;
        }
        c.add(Calendar.DAY_OF_YEAR, -todayIdx);
        for (int i = 0; i < 7; i++) {
            dayStart[i] = c.getTimeInMillis();
            c.add(Calendar.DAY_OF_YEAR, 1);
        }
        long weekEnd = c.getTimeInMillis();

        week.clear();
        for (int i = 0; i < 7; i++) {
            int dow = Patient.WEEK_ORDER[i];
            long from = dayStart[i];
            long to = i < 6 ? dayStart[i + 1] : weekEnd;
            List<Item> items = new ArrayList<>();
            for (Patient p : patients) {
                if (p.hasSessionDay(dow)) {
                    items.add(new Item(p, p.sessionTimeMin));
                } else if (p.nextAppointment >= todayStart && p.nextAppointment >= from
                        && p.nextAppointment < to) {
                    Calendar t = Calendar.getInstance();
                    t.setTimeInMillis(p.nextAppointment);
                    items.add(new Item(p, t.get(Calendar.HOUR_OF_DAY) * 60 + t.get(Calendar.MINUTE)));
                }
            }
            Collections.sort(items, (a, b) -> {
                if (a.minutes < 0 && b.minutes < 0) return 0;
                if (a.minutes < 0) return 1;
                if (b.minutes < 0) return -1;
                return Integer.compare(a.minutes, b.minutes);
            });
            week.add(items);
        }
    }

    private static SpringAnimation newSelectorSpring(View target, FloatPropertyCompat<View> property) {
        SpringAnimation animation = new SpringAnimation(target, property);
        animation.setSpring(new SpringForce()
                .setStiffness(SpringForce.STIFFNESS_MEDIUM)
                .setDampingRatio(SpringForce.DAMPING_RATIO_LOW_BOUNCY));
        animation.setMinimumVisibleChange(DynamicAnimation.MIN_VISIBLE_CHANGE_PIXELS);
        return animation;
    }

    private void renderStrip() {
        dayStrip.removeAllViews();
        String[] shortNames = host.getResources().getStringArray(R.array.pt_sched_days_short);
        Calendar c = Calendar.getInstance();
        int margin = Ui.dp(host, 2);
        int minHeight = Ui.dp(host, 48);
        int dotSize = Ui.dp(host, 5);
        stripCells = new LinearLayout[7];
        stripNames = new TextView[7];
        stripNums = new TextView[7];
        stripDots = new View[7];
        stripMonthStart = new boolean[7];
        for (int i = 0; i < 7; i++) {
            final int idx = i;
            boolean today = i == todayIdx;
            int count = week.get(i).size();
            c.setTimeInMillis(dayStart[i]);
            int dayOfMonth = c.get(Calendar.DAY_OF_MONTH);

            LinearLayout cell = new LinearLayout(host);
            cell.setOrientation(LinearLayout.VERTICAL);
            cell.setGravity(Gravity.CENTER_HORIZONTAL);
            cell.setMinimumHeight(minHeight);
            cell.setPadding(0, Ui.dp(host, 8), 0, Ui.dp(host, 8));
            cell.setBackgroundResource(today ? R.drawable.bg_day_cell_today : R.drawable.bg_day_cell);
            cell.setClickable(true);
            cell.setFocusable(true);
            cell.setOnClickListener(v -> changeDay(idx));
            LinearLayout.LayoutParams cellParams = new LinearLayout.LayoutParams(0,
                    LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            cellParams.setMargins(margin, 0, margin, 0);
            dayStrip.addView(cell, cellParams);

            boolean monthStart = dayOfMonth == 1;
            TextView name = new TextView(host);
            name.setText(monthStart ? Fmt.monthShort(dayStart[i]) : shortNames[i]);
            name.setTextSize(11.5f);
            name.setMaxLines(1);
            name.setGravity(Gravity.CENTER);
            if (monthStart) name.setTypeface(name.getTypeface(), android.graphics.Typeface.BOLD);
            cell.addView(name);

            TextView num = new TextView(host);
            num.setText(String.valueOf(dayOfMonth));
            num.setTextSize(18f);
            num.setTypeface(num.getTypeface(), android.graphics.Typeface.BOLD);
            num.setFontFeatureSettings("tnum");
            num.setTextDirection(View.TEXT_DIRECTION_LTR);
            num.setGravity(Gravity.CENTER);
            num.setPadding(0, Ui.dp(host, 2), 0, Ui.dp(host, 4));
            cell.addView(num);

            View dot = new View(host);
            dot.setVisibility(count > 0 ? View.VISIBLE : View.INVISIBLE);
            LinearLayout.LayoutParams dotParams = new LinearLayout.LayoutParams(dotSize, dotSize);
            dotParams.topMargin = Ui.dp(host, 3);
            cell.addView(dot, dotParams);

            stripCells[i] = cell;
            stripNames[i] = name;
            stripNums[i] = num;
            stripDots[i] = dot;
            stripMonthStart[i] = monthStart;
        }
        updateStripColors();
        if (daySelector != null) {
            dayStrip.getViewTreeObserver().addOnGlobalLayoutListener(
                    new android.view.ViewTreeObserver.OnGlobalLayoutListener() {
                        @Override
                        public void onGlobalLayout() {
                            if (dayStrip.getViewTreeObserver().isAlive()) {
                                dayStrip.getViewTreeObserver().removeOnGlobalLayoutListener(this);
                            }
                            moveSelector(false);
                        }
                    });
        }
    }

    private void updateStripColors() {
        for (int i = 0; i < stripCells.length; i++) {
            boolean sel = i == selected;
            boolean today = i == todayIdx;
            int main = sel ? Ui.attr(host, R.attr.cmOnHero) : host.getColor(R.color.text_primary);
            int muted = sel ? Ui.attr(host, R.attr.cmOnHeroMuted) : host.getColor(R.color.text_tertiary);
            if (stripMonthStart[i] && !sel) muted = Ui.attr(host, R.attr.cmPrimaryDark);
            stripNames[i].setTextColor(muted);
            stripNums[i].setTextColor(today && !sel ? Ui.attr(host, R.attr.cmPrimaryDark) : main);
            stripDots[i].setBackgroundResource(sel ? R.drawable.bg_dot_on_accent : R.drawable.bg_dot_accent);
        }
    }

    private void moveSelector(boolean animate) {
        if (daySelector == null || selected < 0 || selected >= stripCells.length) return;
        View cell = stripCells[selected];
        if (cell == null || cell.getWidth() <= 0) return;
        float targetX = cell.getLeft();
        int targetW = cell.getWidth();
        int targetH = cell.getHeight();
        ViewGroup.LayoutParams lp = daySelector.getLayoutParams();
        boolean widthDiffers = lp.width != targetW;
        boolean heightDiffers = lp.height != targetH;
        if (!animate || Ui.reduceMotion(host) || daySelector.getVisibility() != View.VISIBLE) {
            selectorX.cancel();
            selectorW.cancel();
            if (widthDiffers || heightDiffers) {
                lp.width = targetW;
                lp.height = targetH;
                daySelector.setLayoutParams(lp);
            }
            daySelector.setTranslationX(targetX);
            daySelector.setVisibility(View.VISIBLE);
            return;
        }
        if (heightDiffers) {
            lp.height = targetH;
            daySelector.setLayoutParams(lp);
        }
        selectorX.animateToFinalPosition(targetX);
        if (widthDiffers) selectorW.animateToFinalPosition(targetW);
    }

    private void changeDay(int idx) {
        if (idx == selected) return;
        int direction = idx > selected ? 1 : -1;
        selected = idx;
        updateStripColors();
        moveSelector(true);
        Ui.slideSwap(agenda, direction, () -> renderDay(false));
        if (onSelectionChanged != null) onSelectionChanged.run();
    }

    private void renderDay(boolean stagger) {
        List<Item> items = week.get(selected);
        String name = Fmt.dayName(Patient.WEEK_ORDER[selected]);
        String date = Fmt.date(dayStart[selected]).substring(0, 5);
        boolean isToday = selected == todayIdx;
        dayTitle.setText(isToday ? host.getString(R.string.sched_today_title, name, date)
                : host.getString(R.string.sched_day_title, name, date));
        dayCount.setText(Fmt.sessionsLabel(items.size()));

        agenda.removeAllViews();
        if (items.isEmpty()) {
            agenda.addView(buildEmpty());
            return;
        }

        Calendar nowC = Calendar.getInstance();
        int nowMin = nowC.get(Calendar.HOUR_OF_DAY) * 60 + nowC.get(Calendar.MINUTE);
        boolean hasTimed = items.get(0).minutes >= 0;
        boolean markerAdded = !isToday || !hasTimed;
        boolean noTimeHeader = false;
        for (int i = 0; i < items.size(); i++) {
            Item it = items.get(i);
            if (!markerAdded && (it.minutes < 0 || it.minutes >= nowMin)) {
                agenda.addView(buildNowMarker(nowMin));
                markerAdded = true;
            }
            if (it.minutes < 0 && !noTimeHeader) {
                noTimeHeader = true;
                View h = inflater.inflate(R.layout.item_patient_section, agenda, false);
                ((TextView) h.findViewById(R.id.section_title)).setText(R.string.pt_sched_no_time);
                h.findViewById(R.id.section_count).setVisibility(View.GONE);
                agenda.addView(h);
            }
            agenda.addView(buildEntry(it, i == 0, i == items.size() - 1, isToday, nowMin));
        }
        if (!markerAdded) agenda.addView(buildNowMarker(nowMin));
        if (stagger) Ui.stagger(agenda);
    }

    private View buildNowMarker(int nowMin) {
        View v = inflater.inflate(R.layout.item_now_marker, agenda, false);
        ((TextView) v.findViewById(R.id.now_label)).setText(
                host.getString(R.string.sched_now, Fmt.minutesToTime(nowMin)));
        return v;
    }

    private View buildEmpty() {
        LinearLayout box = new LinearLayout(host);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER);
        box.setPadding(0, Ui.dp(host, 56), 0, 0);

        ImageView icon = new ImageView(host);
        icon.setImageResource(R.drawable.ic_calendar);
        icon.setColorFilter(host.getColor(R.color.text_tertiary));
        box.addView(icon, new LinearLayout.LayoutParams(Ui.dp(host, 40), Ui.dp(host, 40)));

        TextView t = new TextView(host);
        t.setText(R.string.sched_empty_day);
        t.setTextColor(host.getColor(R.color.text_secondary));
        t.setTextSize(14.5f);
        t.setGravity(Gravity.CENTER);
        t.setPadding(0, Ui.dp(host, 12), 0, 0);
        box.addView(t);
        return box;
    }

    private boolean hasSessionOnDay(Patient p, long dayStartMillis) {
        for (Patient.Session s : p.sessions) {
            if (Fmt.startOfDay(s.date) == dayStartMillis) return true;
        }
        return false;
    }

    private int statusOf(Item it, boolean isToday, int nowMin) {
        if (hasSessionOnDay(it.patient, Fmt.startOfDay(dayStart[selected]))) return STATUS_DONE;
        if (selected < todayIdx) return STATUS_UNLOGGED;
        if (isToday && it.minutes >= 0 && it.minutes + 60 < nowMin) return STATUS_UNLOGGED;
        return STATUS_UPCOMING;
    }

    private void bindStatus(TextView badge, View dot, int status) {
        if (status == STATUS_DONE) {
            badge.setText(R.string.sched_status_done);
            badge.setBackgroundResource(R.drawable.bg_capsule_soft);
            badge.setTextColor(host.getColor(R.color.state_done));
            dot.setBackgroundResource(R.drawable.bg_dot_done);
        } else if (status == STATUS_UNLOGGED) {
            badge.setText(R.string.sched_status_unlogged);
            badge.setBackgroundResource(R.drawable.bg_badge_due);
            badge.setTextColor(host.getColor(R.color.state_warn));
            dot.setBackgroundResource(R.drawable.bg_dot_warn);
        } else {
            badge.setText(R.string.sched_status_upcoming);
            badge.setBackgroundResource(R.drawable.bg_capsule_soft);
            badge.setTextColor(Ui.attr(host, R.attr.cmPrimaryDark));
            dot.setBackgroundResource(R.drawable.bg_dot_accent);
        }
    }

    private View buildEntry(final Item it, boolean first, boolean last, boolean isToday, int nowMin) {
        final Patient p = it.patient;
        View row = inflater.inflate(R.layout.item_agenda_entry, agenda, false);

        TextView time = row.findViewById(R.id.agenda_time);
        TextView ampm = row.findViewById(R.id.agenda_ampm);
        if (it.minutes >= 0) {
            String[] parts = Fmt.minutesToTime(it.minutes).split(" ");
            time.setText(parts[0]);
            ampm.setText(parts.length > 1 ? parts[1] : "");
        } else {
            time.setText(R.string.pt_sched_none);
            ampm.setText("");
        }

        row.findViewById(R.id.agenda_line_top).setVisibility(first ? View.INVISIBLE : View.VISIBLE);
        row.findViewById(R.id.agenda_line_bottom).setVisibility(last ? View.INVISIBLE : View.VISIBLE);

        ((TextView) row.findViewById(R.id.agenda_name)).setText(BidiText.fix(p.displayName()));
        TextView sub = row.findViewById(R.id.agenda_sub);
        String s = p.diagnosis == null ? "" : p.diagnosis.trim().replace('\n', ' ');
        if (s.isEmpty()) {
            sub.setVisibility(View.GONE);
        } else {
            sub.setText(BidiText.fix(s));
        }

        final int status = statusOf(it, isToday, nowMin);
        bindStatus((TextView) row.findViewById(R.id.agenda_status), row.findViewById(R.id.agenda_dot), status);

        View card = row.findViewById(R.id.agenda_card);
        card.setOnClickListener(v -> {
            if (Ui.isDoubleClick()) return;
            openPatient(p);
        });
        card.setTag(R.id.tag_motion, Boolean.TRUE);
        final boolean canMarkDone = status != STATUS_DONE && selected <= todayIdx;
        card.setOnLongClickListener(v -> {
            Ui.tick(v);
            showMenu(it, canMarkDone);
            return true;
        });
        card.setOnTouchListener(new SwipeDone(card, row.findViewById(R.id.agenda_swipe_bg),
                canMarkDone, () -> markDone(it)));
        return row;
    }

    private void openPatient(Patient p) {
        Intent i = new Intent(host, PatientDetailActivity.class);
        i.putExtra("patient_id", p.id);
        host.startActivity(i);
        Motion.forward(host);
    }

    private void showMenu(final Item it, boolean canMarkDone) {
        final Patient p = it.patient;
        List<String> labels = new ArrayList<>();
        List<Integer> icons = new ArrayList<>();
        final List<Runnable> actions = new ArrayList<>();

        labels.add(host.getString(R.string.sched_menu_open_file));
        icons.add(R.drawable.ic_folder);
        actions.add(() -> openPatient(p));

        labels.add(host.getString(R.string.sched_menu_log_session));
        icons.add(R.drawable.ic_plus);
        actions.add(() -> PatientDialogs.showSession(host, p.id, null, null,
                dayStart[selected], this::afterSessionSaved));

        if (canMarkDone) {
            labels.add(host.getString(R.string.sched_menu_mark_done));
            icons.add(R.drawable.ic_check);
            actions.add(() -> markDone(it));
        }
        if (p.phone != null && !p.phone.trim().isEmpty()) {
            labels.add(host.getString(R.string.pt_call));
            icons.add(R.drawable.ic_phone);
            actions.add(() -> dial(p.phone));
        }

        int[] iconRes = new int[icons.size()];
        for (int i = 0; i < iconRes.length; i++) iconRes[i] = icons.get(i);
        new ClaudeDialog(host)
                .setTitle(BidiText.fix(p.displayName()))
                .setItemIcons(iconRes)
                .setItems(labels.toArray(new String[0]), (d, which) -> actions.get(which).run())
                .show();
    }

    private void markDone(Item it) {
        final Patient p = it.patient;
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(dayStart[selected]);
        if (it.minutes >= 0) {
            c.set(Calendar.HOUR_OF_DAY, it.minutes / 60);
            c.set(Calendar.MINUTE, it.minutes % 60);
        } else if (selected == todayIdx) {
            c.setTimeInMillis(System.currentTimeMillis());
        } else {
            c.set(Calendar.HOUR_OF_DAY, 12);
        }
        final Patient.Session session = Patient.Session.create();
        session.date = c.getTimeInMillis();
        session.fee = p.sessionFee;
        PatientManager.saveSession(host, p.id, session);
        afterSessionSaved();
        View anchor = host.findViewById(android.R.id.content);
        if (anchor != null) {
            Snackbar.make(anchor, R.string.sched_marked_done, Snackbar.LENGTH_LONG)
                    .setAction(R.string.sched_undo, v -> {
                        PatientManager.deleteSession(host, p.id, session.id);
                        afterSessionSaved();
                    })
                    .show();
        }
    }

    private final class SwipeDone implements View.OnTouchListener {
        private final View card;
        private final View reveal;
        private final boolean enabled;
        private final Runnable onDone;
        private final float slop;
        private final float threshold;
        private final float maxPull;
        private float downX;
        private float downY;
        private float pulled;
        private boolean dragging;

        SwipeDone(View card, View reveal, boolean enabled, Runnable onDone) {
            this.card = card;
            this.reveal = reveal;
            this.enabled = enabled;
            this.onDone = onDone;
            this.slop = ViewConfiguration.get(host).getScaledTouchSlop();
            this.threshold = Ui.dp(host, 96);
            this.maxPull = Ui.dp(host, 140);
        }

        private float endSign() {
            return card.getLayoutDirection() == View.LAYOUT_DIRECTION_RTL ? -1f : 1f;
        }

        @Override
        public boolean onTouch(View v, MotionEvent e) {
            if (!enabled) return false;
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    downX = e.getRawX();
                    downY = e.getRawY();
                    pulled = 0f;
                    dragging = false;
                    return false;
                case MotionEvent.ACTION_MOVE: {
                    float dx = (e.getRawX() - downX) * endSign();
                    float dy = e.getRawY() - downY;
                    if (!dragging) {
                        if (dx > slop && dx > Math.abs(dy) * 1.5f) {
                            dragging = true;
                            if (v.getParent() != null) v.getParent().requestDisallowInterceptTouchEvent(true);
                            v.setPressed(false);
                            v.cancelLongPress();
                            reveal.setVisibility(View.VISIBLE);
                        } else {
                            return false;
                        }
                    }
                    pulled = Math.max(0f, Math.min(dx, maxPull));
                    card.setTranslationX(pulled * endSign());
                    return true;
                }
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL: {
                    if (!dragging) return false;
                    dragging = false;
                    boolean fire = e.getActionMasked() == MotionEvent.ACTION_UP && pulled >= threshold;
                    card.animate().translationX(0f).setDuration(180)
                            .setInterpolator(MotionTokens.ENTER)
                            .withEndAction(() -> reveal.setVisibility(View.INVISIBLE))
                            .start();
                    if (fire) {
                        Ui.tick(v);
                        onDone.run();
                    }
                    return true;
                }
                default:
                    return false;
            }
        }
    }

    private void afterSessionSaved() {
        onResume();
        if (onDataChanged != null) onDataChanged.run();
    }

    private void dial(String phone) {
        try {
            host.startActivity(new Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + Uri.encode(phone.trim()))));
        } catch (ActivityNotFoundException e) {
            Toast.makeText(host, R.string.pt_no_dialer, Toast.LENGTH_SHORT).show();
        }
    }
}
