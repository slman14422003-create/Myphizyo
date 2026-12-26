package com.ast2012a.clinicalmaster;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.PorterDuff;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

final class NavLive implements FloatingNavBar.OnPeekListener {
    private static final ExecutorService EXEC = Executors.newSingleThreadExecutor();
    private static final long ROTATE_MS = 5000L;
    private static final int MAX_ROWS = 3;
    private static boolean stripDismissed;

    private static final class Model {
        final List<HomeSuggestions.Suggestion> chips = new ArrayList<>();
        final List<String[]> today = new ArrayList<>();
        final List<String[]> cases = new ArrayList<>();
        final List<String[]> programs = new ArrayList<>();
        int casesTotal;
        int programsTotal;
        String currency = "";
        long tomorrowStart;
    }

    private final Activity activity;
    private final FloatingNavBar bar;
    private final boolean stripAllowed;
    private final FrameLayout host;
    private final FrameLayout strip;
    private final LinearLayout stripContent;
    private final ImageView stripIcon;
    private final TextView stripTitle;
    private final TextView stripCta;
    private final FrameLayout peekLayer;
    private final LinearLayout peekCard;
    private Model model = new Model();
    private int rotateIndex;
    private boolean peeking;
    private final Runnable rotate = this::rotateNext;

    private NavLive(Activity activity, FloatingNavBar bar, boolean stripAllowed) {
        this.activity = activity;
        this.bar = bar;
        this.stripAllowed = stripAllowed;
        this.host = (FrameLayout) bar.getParent();
        int pad = Ui.dp(activity, 12);

        strip = new FrameLayout(activity);
        strip.setBackground(rounded(Ui.attr(activity, R.attr.cmSurface2), Ui.attr(activity, R.attr.cmStroke), 20));
        strip.setElevation(Ui.dp(activity, 6));
        strip.setVisibility(View.GONE);
        stripContent = new LinearLayout(activity);
        stripContent.setOrientation(LinearLayout.HORIZONTAL);
        stripContent.setGravity(Gravity.CENTER_VERTICAL);
        stripContent.setPadding(pad, pad, pad, pad);
        stripIcon = new ImageView(activity);
        stripIcon.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        stripIcon.setPadding(Ui.dp(activity, 9), Ui.dp(activity, 9), Ui.dp(activity, 9), Ui.dp(activity, 9));
        stripIcon.setBackground(oval(Ui.attr(activity, R.attr.cmPrimaryContainer)));
        stripIcon.setColorFilter(Ui.attr(activity, R.attr.cmOnPrimaryContainer), PorterDuff.Mode.SRC_IN);
        stripContent.addView(stripIcon, new LinearLayout.LayoutParams(Ui.dp(activity, 40), Ui.dp(activity, 40)));
        stripTitle = text(14f, true, activity.getColor(R.color.text_primary));
        stripTitle.setMaxLines(2);
        stripTitle.setEllipsize(android.text.TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tlp.setMarginStart(pad);
        tlp.setMarginEnd(pad);
        stripContent.addView(stripTitle, tlp);
        int primary = Ui.attr(activity, R.attr.cmPrimary);
        stripCta = text(12f, true, androidx.core.graphics.ColorUtils.calculateLuminance(primary) > 0.5
                ? 0xFF06201D : 0xFFFFFFFF);
        stripCta.setBackground(rounded(primary, 0, 999));
        stripCta.setPadding(Ui.dp(activity, 14), Ui.dp(activity, 8), Ui.dp(activity, 14), Ui.dp(activity, 8));
        stripCta.setGravity(Gravity.CENTER);
        stripContent.addView(stripCta, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        ImageView close = new ImageView(activity);
        close.setImageResource(R.drawable.ic_close);
        close.setColorFilter(activity.getColor(R.color.text_secondary), PorterDuff.Mode.SRC_IN);
        close.setPadding(Ui.dp(activity, 8), Ui.dp(activity, 8), Ui.dp(activity, 8), Ui.dp(activity, 8));
        close.setContentDescription(activity.getString(R.string.nav_strip_close));
        close.setOnClickListener(v -> {
            stripDismissed = true;
            strip.setVisibility(View.GONE);
            strip.removeCallbacks(rotate);
        });
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(Ui.dp(activity, 32), Ui.dp(activity, 32));
        clp.setMarginStart(Ui.dp(activity, 4));
        stripContent.addView(close, clp);
        strip.addView(stripContent, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        stripContent.setOnClickListener(v -> openCurrent());
        Ui.applyPressFeedback(stripContent);
        FrameLayout.LayoutParams slp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        host.addView(strip, host.indexOfChild(bar), slp);
        bar.addFollower(strip);

        peekLayer = new FrameLayout(activity);
        peekLayer.setBackgroundColor(0x66000000);
        peekLayer.setVisibility(View.GONE);
        peekLayer.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        peekCard = new LinearLayout(activity);
        peekCard.setOrientation(LinearLayout.VERTICAL);
        peekCard.setBackground(rounded(Ui.attr(activity, R.attr.cmSurface2), Ui.attr(activity, R.attr.cmStroke), 24));
        peekCard.setPadding(pad + Ui.dp(activity, 4), pad + Ui.dp(activity, 4), pad + Ui.dp(activity, 4), pad);
        peekCard.setElevation(Ui.dp(activity, 12));
        peekLayer.addView(peekCard, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL));
        host.addView(peekLayer, host.indexOfChild(bar), new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        bar.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> place());
        strip.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
            @Override
            public void onViewAttachedToWindow(View v) {
            }

            @Override
            public void onViewDetachedFromWindow(View v) {
                strip.removeCallbacks(rotate);
            }
        });
        bar.setOnPeekListener(this);
    }

    static void install(Activity activity, FloatingNavBar bar, int selectedTab) {
        if (bar == null || !(bar.getParent() instanceof FrameLayout)) return;
        Object tag = bar.getTag();
        if (!(tag instanceof NavLive)) {
            bar.setTag(new NavLive(activity, bar, selectedTab != BottomNavigator.TAB_HOME));
        }
        refresh(activity, bar);
    }

    static void refresh(Activity activity, FloatingNavBar bar) {
        Object tag = bar.getTag();
        if (!(tag instanceof NavLive)) return;
        final NavLive live = (NavLive) tag;
        final Context app = activity.getApplicationContext();
        EXEC.execute(() -> {
            Model m;
            try {
                m = compute(app);
            } catch (Throwable t) {
                m = new Model();
            }
            final Model result = m;
            bar.post(() -> live.apply(result));
        });
    }

    private static GradientDrawable rounded(int fill, int stroke, int radiusDp) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(fill);
        d.setCornerRadius(radiusDp * android.content.res.Resources.getSystem().getDisplayMetrics().density);
        if (stroke != 0) d.setStroke(Math.max(1, Math.round(android.content.res.Resources.getSystem()
                .getDisplayMetrics().density)), stroke);
        return d;
    }

    private static GradientDrawable oval(int fill) {
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.OVAL);
        d.setColor(fill);
        return d;
    }

    private TextView text(float sp, boolean bold, int color) {
        TextView t = new TextView(activity);
        t.setTextSize(sp);
        t.setTextColor(color);
        t.setIncludeFontPadding(false);
        if (bold) t.setTypeface(t.getTypeface(), android.graphics.Typeface.BOLD);
        return t;
    }

    private static Model compute(Context app) {
        Model m = new Model();
        long now = System.currentTimeMillis();
        List<Patient> patients = PatientManager.loadPatients(app);
        long todayStart = Fmt.startOfDay(now);
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(todayStart);
        c.add(Calendar.DAY_OF_YEAR, 1);
        m.tomorrowStart = c.getTimeInMillis();
        m.currency = PatientManager.getCurrency(app);

        List<HomeSuggestions.PatientInfo> infos = new ArrayList<>();
        for (Patient p : patients) {
            HomeSuggestions.PatientInfo info = new HomeSuggestions.PatientInfo(p.id, p.displayName());
            info.createdAt = p.createdAt;
            info.balance = p.balance();
            long next = p.effectiveNextAppointment(now);
            info.nextSessionAt = next >= now && p.nextAppointmentHasTime(now) ? next : 0L;
            for (Patient.Session s : p.sessions) {
                if (!s.isDone()) continue;
                if (s.date <= now && s.date > info.lastDoneSession) info.lastDoneSession = s.date;
                info.doneSessions.add(new HomeSuggestions.DoneSession(s.date,
                        HomeSuggestions.isDocumented(s.notes, s.protocol)));
            }
            infos.add(info);
        }
        int tomorrowCount = SessionReminder.patientsOnDay(patients, m.tomorrowStart).size();
        m.chips.addAll(HomeSuggestions.build(infos, tomorrowCount, now));

        List<SessionReminder.Entry> today = SessionReminder.patientsOnDay(patients, todayStart);
        Collections.sort(today, (a, b) -> {
            int x = a.minutes < 0 ? Integer.MAX_VALUE : a.minutes;
            int y = b.minutes < 0 ? Integer.MAX_VALUE : b.minutes;
            return Integer.compare(x, y);
        });
        Calendar nowCal = Calendar.getInstance();
        int nowMin = nowCal.get(Calendar.HOUR_OF_DAY) * 60 + nowCal.get(Calendar.MINUTE);
        for (SessionReminder.Entry e : today) {
            String lead = e.minutes >= 0 ? Fmt.minutesToTime(e.minutes) : "-";
            int diff = e.minutes - nowMin;
            String trail = e.minutes >= 0 && diff > 0 && diff <= 180 ? Fmt.minutes(diff) : "";
            m.today.add(new String[]{lead, e.name, "", trail});
        }

        List<CaseItem> cases = DataManager.loadCustomCases(app);
        m.casesTotal = cases.size();
        for (int i = cases.size() - 1; i >= 0 && m.cases.size() < MAX_ROWS; i--) {
            CaseItem ci = cases.get(i);
            m.cases.add(new String[]{"", ci.title, ci.mode, ""});
        }

        List<TreatmentProgram> programs = TreatmentProgramManager.loadPrograms(app);
        m.programsTotal = programs.size();
        for (int i = 0; i < programs.size() && m.programs.size() < MAX_ROWS; i++) {
            TreatmentProgram tp = programs.get(i);
            String sub = tp.durationWeeks > 0
                    ? app.getString(R.string.nav_peek_weeks, tp.durationWeeks) : tp.diagnosis;
            m.programs.add(new String[]{"", tp.title, sub, ""});
        }
        return m;
    }

    private void apply(Model m) {
        model = m;
        rotateIndex = 0;
        strip.removeCallbacks(rotate);
        bindStrip(false);
        if (shouldShowStrip() && model.chips.size() > 1) strip.postDelayed(rotate, ROTATE_MS);
        if (peeking) renderPeek(currentPeek);
    }

    private boolean shouldShowStrip() {
        return stripAllowed && !stripDismissed && !model.chips.isEmpty() && !peeking;
    }

    private void rotateNext() {
        if (!shouldShowStrip() || model.chips.size() < 2) return;
        rotateIndex = (rotateIndex + 1) % model.chips.size();
        bindStrip(true);
        strip.postDelayed(rotate, ROTATE_MS);
    }

    private void bindStrip(boolean animated) {
        if (!shouldShowStrip()) {
            strip.setVisibility(View.GONE);
            return;
        }
        if (strip.getVisibility() != View.VISIBLE) strip.setVisibility(View.VISIBLE);
        place();
        final HomeSuggestions.Suggestion s = model.chips.get(Math.min(rotateIndex, model.chips.size() - 1));
        Runnable fill = () -> {
            stripIcon.setImageResource(icon(s.type));
            stripTitle.setText(BidiText.fix(title(s)));
            stripCta.setText(cta(s.type));
            stripContent.setContentDescription(title(s));
        };
        if (!animated || !Motion.animationsEnabled(activity)) {
            fill.run();
            stripContent.setAlpha(1f);
            return;
        }
        Spring.on(stripContent).cancel();
        Spring.on(stripContent).alpha(0f).setDuration(MotionTokens.DUR_FAST)
                .withEndAction(() -> {
                    fill.run();
                    Spring.on(stripContent).alpha(1f).setDuration(MotionTokens.DUR_NORMAL)
                            .setInterpolator(MotionTokens.ENTER).start();
                }).start();
    }

    private void place() {
        int side = activity.getResources().getDimensionPixelSize(R.dimen.nav_margin_side);
        int max = activity.getResources().getDimensionPixelSize(R.dimen.nav_max_width);
        int gap = Ui.dp(activity, 8);
        int bottom = bar.getOccupiedHeight() + gap;
        int width = Math.min(max, Math.max(0, bar.getWidth() - bar.getPaddingLeft() - bar.getPaddingRight()));
        FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) strip.getLayoutParams();
        if (lp.bottomMargin != bottom || (width > 0 && lp.width != width)) {
            lp.bottomMargin = bottom;
            if (width > 0) lp.width = width;
            strip.setLayoutParams(lp);
        }
        FrameLayout.LayoutParams plp = (FrameLayout.LayoutParams) peekCard.getLayoutParams();
        if (plp.bottomMargin != bottom || (width > 0 && plp.width != width)) {
            plp.bottomMargin = bottom;
            if (width > 0) plp.width = width;
            peekCard.setLayoutParams(plp);
        }
    }

    private static int icon(HomeSuggestions.Type type) {
        switch (type) {
            case SESSION_SOON:
                return R.drawable.ic_bell;
            case UNDOCUMENTED:
                return R.drawable.ic_edit;
            case UNPAID:
                return R.drawable.ic_alert;
            case NO_SESSION_TOMORROW:
                return R.drawable.ic_calendar;
            default:
                return R.drawable.ic_history;
        }
    }

    private String title(HomeSuggestions.Suggestion s) {
        switch (s.type) {
            case SESSION_SOON:
                return activity.getString(R.string.sug_soon_title, s.patientName, String.valueOf(Math.max(1, s.minutes)));
            case UNDOCUMENTED:
                return activity.getString(R.string.sug_undoc_title, String.valueOf(s.count));
            case UNPAID:
                return activity.getString(R.string.sug_unpaid_title, Fmt.money(s.amount, model.currency));
            case NO_SESSION_TOMORROW:
                return activity.getString(R.string.sug_tomorrow_title);
            default:
                return activity.getString(R.string.sug_idle_title, String.valueOf(s.count));
        }
    }

    private int cta(HomeSuggestions.Type type) {
        switch (type) {
            case SESSION_SOON:
                return R.string.sug_soon_cta;
            case UNDOCUMENTED:
                return R.string.sug_undoc_cta;
            case UNPAID:
                return R.string.sug_unpaid_cta;
            case NO_SESSION_TOMORROW:
                return R.string.sug_tomorrow_cta;
            default:
                return R.string.sug_idle_cta;
        }
    }

    private void openCurrent() {
        if (model.chips.isEmpty() || Ui.isDoubleClick()) return;
        HomeSuggestions.Suggestion s = model.chips.get(Math.min(rotateIndex, model.chips.size() - 1));
        int tab = 0;
        switch (s.type) {
            case UNDOCUMENTED:
                tab = 1;
                break;
            case UNPAID:
                tab = 3;
                break;
            default:
                break;
        }
        boolean toPatient = s.patientId != null && (s.type == HomeSuggestions.Type.SESSION_SOON
                || s.type == HomeSuggestions.Type.UNDOCUMENTED || s.type == HomeSuggestions.Type.UNPAID
                || (s.type == HomeSuggestions.Type.INACTIVE && s.count == 1));
        Intent i;
        if (toPatient) {
            i = new Intent(activity, PatientDetailActivity.class);
            i.putExtra("patient_id", s.patientId);
            if (tab > 0) i.putExtra(PatientDetailActivity.EXTRA_TAB, tab);
        } else {
            if (activity instanceof PatientsActivity) return;
            i = new Intent(activity, PatientsActivity.class);
        }
        activity.startActivity(i);
        Motion.forward(activity);
    }

    private int currentPeek;

    @Override
    public void onPeekStart(int index) {
        peeking = true;
        currentPeek = index;
        strip.removeCallbacks(rotate);
        strip.setVisibility(View.GONE);
        place();
        renderPeek(index);
        Spring.on(peekLayer).cancel();
        Spring.on(peekCard).cancel();
        peekLayer.setVisibility(View.VISIBLE);
        if (!Motion.animationsEnabled(activity)) {
            peekLayer.setAlpha(1f);
            return;
        }
        peekLayer.setAlpha(0f);
        peekCard.setTranslationY(Ui.dp(activity, 16));
        peekCard.setScaleX(0.96f);
        peekCard.setScaleY(0.96f);
        Spring.on(peekLayer).alpha(1f).setDuration(MotionTokens.DUR_NORMAL).setInterpolator(MotionTokens.ENTER).start();
        Spring.on(peekCard).translationY(0f).scaleX(1f).scaleY(1f).setDuration(MotionTokens.DUR_NORMAL)
                .setInterpolator(MotionTokens.ENTER).start();
    }

    @Override
    public void onPeekChange(int index) {
        currentPeek = index;
        renderPeek(index);
        if (Motion.animationsEnabled(activity)) {
            peekCard.setAlpha(0.5f);
            Spring.on(peekCard).alpha(1f).setDuration(MotionTokens.DUR_FAST).start();
        }
    }

    @Override
    public void onPeekEnd(boolean commit) {
        peeking = false;
        Spring.on(peekLayer).cancel();
        Spring.on(peekCard).cancel();
        if (!Motion.animationsEnabled(activity)) {
            peekLayer.setVisibility(View.GONE);
        } else {
            Spring.on(peekLayer).alpha(0f).setDuration(MotionTokens.DUR_FAST)
                    .withEndAction(() -> peekLayer.setVisibility(View.GONE)).start();
        }
        bindStrip(false);
        if (shouldShowStrip() && model.chips.size() > 1) {
            strip.removeCallbacks(rotate);
            strip.postDelayed(rotate, ROTATE_MS);
        }
    }

    private void renderPeek(int index) {
        peekCard.removeAllViews();
        int[] icons = {R.drawable.ic_nav_home, R.drawable.ic_nav_patients, R.drawable.ic_nav_protocols,
                R.drawable.ic_nav_programs};
        int[] titles = {R.string.nav_peek_home, R.string.nav_peek_patients, R.string.nav_peek_protocols,
                R.string.nav_peek_programs};
        int i = Math.max(0, Math.min(3, index));
        List<String[]> rows = new ArrayList<>();
        int count;
        switch (i) {
            case 0:
                count = model.chips.size();
                for (int k = 0; k < model.chips.size() && rows.size() < MAX_ROWS; k++) {
                    HomeSuggestions.Suggestion s = model.chips.get(k);
                    rows.add(new String[]{"", title(s), activity.getString(cta(s.type)), ""});
                }
                break;
            case 1:
                count = model.today.size();
                for (int k = 0; k < model.today.size() && rows.size() < MAX_ROWS; k++) rows.add(model.today.get(k));
                break;
            case 2:
                count = model.casesTotal;
                rows.addAll(model.cases);
                break;
            default:
                count = model.programsTotal;
                rows.addAll(model.programs);
                break;
        }
        LinearLayout head = new LinearLayout(activity);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        ImageView ic = new ImageView(activity);
        ic.setImageResource(icons[i]);
        ic.setColorFilter(Ui.attr(activity, R.attr.cmOnPrimaryContainer), PorterDuff.Mode.SRC_IN);
        ic.setPadding(Ui.dp(activity, 9), Ui.dp(activity, 9), Ui.dp(activity, 9), Ui.dp(activity, 9));
        ic.setBackground(oval(Ui.attr(activity, R.attr.cmPrimaryContainer)));
        head.addView(ic, new LinearLayout.LayoutParams(Ui.dp(activity, 40), Ui.dp(activity, 40)));
        TextView ht = text(15f, true, activity.getColor(R.color.text_primary));
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        hlp.setMarginStart(Ui.dp(activity, 10));
        hlp.setMarginEnd(Ui.dp(activity, 10));
        ht.setText(titles[i]);
        head.addView(ht, hlp);
        TextView chip = text(12f, true, Ui.attr(activity, R.attr.cmOnPrimaryContainer));
        chip.setText(String.valueOf(count));
        chip.setBackground(rounded(Ui.attr(activity, R.attr.cmPrimaryContainer), 0, 999));
        chip.setPadding(Ui.dp(activity, 10), Ui.dp(activity, 3), Ui.dp(activity, 10), Ui.dp(activity, 3));
        head.addView(chip, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        peekCard.addView(head);
        if (rows.isEmpty()) {
            TextView empty = text(13f, false, activity.getColor(R.color.text_secondary));
            empty.setText(R.string.nav_peek_empty);
            empty.setPadding(0, Ui.dp(activity, 16), 0, Ui.dp(activity, 12));
            peekCard.addView(empty);
        }
        for (String[] r : rows) peekCard.addView(row(r));
        TextView hint = text(12f, false, activity.getColor(R.color.text_secondary));
        hint.setText(R.string.nav_peek_hint);
        hint.setGravity(Gravity.CENTER);
        hint.setPadding(0, Ui.dp(activity, 10), 0, 0);
        peekCard.addView(hint);
    }

    private View row(String[] r) {
        LinearLayout row = new LinearLayout(activity);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(Ui.dp(activity, 52));
        if (!r[0].isEmpty()) {
            TextView lead = text(13f, true, Ui.attr(activity, R.attr.cmPrimary));
            lead.setText(BidiText.fix(r[0]));
            row.addView(lead, new LinearLayout.LayoutParams(Ui.dp(activity, 56), ViewGroup.LayoutParams.WRAP_CONTENT));
        }
        LinearLayout col = new LinearLayout(activity);
        col.setOrientation(LinearLayout.VERTICAL);
        TextView t = text(14f, true, activity.getColor(R.color.text_primary));
        t.setMaxLines(1);
        t.setEllipsize(android.text.TextUtils.TruncateAt.END);
        t.setText(BidiText.fix(r[1]));
        col.addView(t);
        if (r[2] != null && !r[2].isEmpty()) {
            TextView sub = text(12f, false, activity.getColor(R.color.text_secondary));
            sub.setMaxLines(1);
            sub.setEllipsize(android.text.TextUtils.TruncateAt.END);
            sub.setText(BidiText.fix(r[2]));
            col.addView(sub);
        }
        row.addView(col, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        if (r[3] != null && !r[3].isEmpty()) {
            TextView trail = text(12f, true, Color.rgb(122, 74, 6));
            trail.setText(BidiText.fix(r[3]));
            trail.setBackground(rounded(0xFFFDE8C8, 0, 999));
            trail.setPadding(Ui.dp(activity, 10), Ui.dp(activity, 3), Ui.dp(activity, 10), Ui.dp(activity, 3));
            row.addView(trail, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        }
        return row;
    }
}
