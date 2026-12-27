package com.ast2012a.clinicalmaster;

import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.textfield.TextInputEditText;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends BaseActivity {
    private TextInputEditText searchField;
    private View emptyHintContainer;
    private View resultsContainer;
    private LinearLayout recentSearchesContainer;
    private LinearLayout recentSearchesRow;
    private TextView resultNote;
    private TextView suggestionNote;
    private RecyclerView resultsList;
    private CaseAdapter adapter;

    private View todayPatientsCard;
    private LinearLayout todayPatientsList;
    private TextView todayPatientsTitle;
    private View todayPatientsAll;
    private ViewGroup homeContent;
    private TextView greetingView;
    private TextView homeDateView;
    private View heroCard;
    private TextView heroCountdown;
    private TextView heroName;
    private TextView heroTime;
    private View heroOpen;
    private View heroStart;
    private View emptyCard;
    private TextView emptyAction;
    private View suggestionsContainer;
    private LinearLayout suggestionsRow;
    private TextView sumTotal;
    private TextView sumDone;
    private TextView sumLeft;
    private boolean introPlayed;
    private String lastQuery = "";
    private final ExecutorService executor = Executors.newSingleThreadExecutor();

    private static final long SEARCH_DEBOUNCE_MS = 200;
    private final Handler searchHandler = new Handler(Looper.getMainLooper());
    private Runnable pendingSearch;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        ContainerTransition.prepareSource(this);
        super.onCreate(savedInstanceState);

        if (!Ownership.isAccepted(this)) {
            startActivity(new Intent(this, OnboardingActivity.class)
                    .putExtra(OnboardingActivity.EXTRA_TERMS_ONLY, true));
            finish();
            return;
        }
        setContentView(R.layout.activity_main);

        ThemeFade.play(this);
        backupLauncher = registerForActivityResult(
                new androidx.activity.result.contract.ActivityResultContracts.CreateDocument("application/zip"),
                uri -> {
                    if (uri != null) runQuickBackup(uri);
                });
        final View headerMenu = findViewById(R.id.btn_header_menu);
        final View headerChevron = findViewById(R.id.header_menu_chevron);
        headerMenu.setOnClickListener(v -> showHeaderMenu(v, headerChevron));
        Ui.applyPressFeedback(headerMenu);

        homeContent = findViewById(R.id.home_content);
        greetingView = findViewById(R.id.home_greeting);
        homeDateView = findViewById(R.id.home_date);
        heroCard = findViewById(R.id.home_next_card);
        heroCountdown = findViewById(R.id.home_next_countdown);
        heroName = findViewById(R.id.home_next_name);
        heroTime = findViewById(R.id.home_next_time);
        heroOpen = findViewById(R.id.home_next_open);
        heroStart = findViewById(R.id.home_next_start);
        emptyCard = findViewById(R.id.home_empty_card);
        emptyAction = findViewById(R.id.home_empty_action);
        suggestionsContainer = findViewById(R.id.home_suggestions_container);
        suggestionsRow = findViewById(R.id.home_suggestions_row);
        sumTotal = findViewById(R.id.home_sum_total);
        sumDone = findViewById(R.id.home_sum_done);
        sumLeft = findViewById(R.id.home_sum_left);
        for (View b : new View[]{heroOpen, heroStart, emptyAction}) {
            Ui.applyPressFeedback(b);
        }
        bindGreeting();

        searchField = findViewById(R.id.search_field);
        emptyHintContainer = findViewById(R.id.empty_hint_container);

        resultsContainer = findViewById(R.id.results_container);
        recentSearchesContainer = findViewById(R.id.recent_searches_container);
        recentSearchesRow = findViewById(R.id.recent_searches_row);
        resultNote = findViewById(R.id.result_note);
        suggestionNote = findViewById(R.id.suggestion_note);
        resultsList = findViewById(R.id.results_list);

        todayPatientsCard = findViewById(R.id.today_patients_card);
        todayPatientsList = findViewById(R.id.today_patients_list);
        todayPatientsTitle = findViewById(R.id.today_patients_title);
        todayPatientsAll = findViewById(R.id.today_patients_all);
        Ui.applyPressFeedback(todayPatientsCard);

        adapter = new CaseAdapter(this::openDetail);
        resultsList.setLayoutManager(new LinearLayoutManager(this));
        resultsList.setItemViewCacheSize(8);
        resultsList.setAdapter(adapter);

        TextView libraryBtn = findViewById(R.id.btn_library);
        libraryBtn.setOnClickListener(v -> navigateTo(LibraryActivity.class));

        TextView myCasesBtn = findViewById(R.id.btn_my_cases);
        myCasesBtn.setOnClickListener(v -> navigateTo(MyCasesActivity.class));

        buildHomeTree();

        startHereCard = findViewById(R.id.start_here_card);
        startHereCard.setOnClickListener(v -> navigateTo(UserGuideActivity.class));
        Ui.applyPressFeedback(startHereCard);

        TextView scheduleBtn = findViewById(R.id.btn_schedule);
        scheduleBtn.setOnClickListener(v -> navigateToPatientsTab(1));


        for (View chip : new View[]{libraryBtn, myCasesBtn, scheduleBtn}) {
            Ui.applyPressFeedback(chip);
        }

        suggestionNote.setOnClickListener(v -> {
            String suggestion = suggestionNote.getTag() != null ? suggestionNote.getTag().toString() : null;
            if (suggestion != null) {
                searchField.setText(suggestion);
                searchField.setSelection(suggestion.length());
            }
        });

        navBar = BottomNavigator.attach(this, BottomNavigator.TAB_HOME,
                findViewById(R.id.empty_hint_container), null,
                findViewById(R.id.home_scroll_content), resultsList);
        setupHeaderSearch();
        searchField.setOnFocusChangeListener((v, hasFocus) -> {
            if (navBar == null) return;
            if (hasFocus) navBar.hide(true);
            else navBar.show(true);
        });
        final boolean[] imeVisible = {false};
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(android.R.id.content), (v, insets) -> {
            boolean visible = insets.isVisible(WindowInsetsCompat.Type.ime());
            if (visible != imeVisible[0]) {
                imeVisible[0] = visible;
                if (navBar != null) {
                    if (visible) {
                        navBar.hide(true);
                    } else {
                        navBar.show(true);
                    }
                }
            }
            return insets;
        });

        searchField.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable s) {
                final String query = s.toString();
                clearBtn().setVisibility(query.isEmpty() ? View.GONE : View.VISIBLE);
                if (pendingSearch != null) searchHandler.removeCallbacks(pendingSearch);
                pendingSearch = () -> doSearch(query);
                searchHandler.postDelayed(pendingSearch, SEARCH_DEBOUNCE_MS);
            }
        });

        doSearch("");
        handleReminderIntent(getIntent());
        Warmup.start(this);
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handleReminderIntent(intent);
    }

    private void handleReminderIntent(Intent intent) {
        if (intent == null || !intent.getBooleanExtra(SessionReminder.EXTRA_SHOW_TODAY, false)) return;
        intent.removeExtra(SessionReminder.EXTRA_SHOW_TODAY);
        showTodayPatientsDialog();
    }

    private void showTodayPatientsDialog() {
        executor.execute(() -> {
            List<SessionReminder.Entry> today = SessionReminder.patientsToday(this, System.currentTimeMillis());
            runOnUiThread(() -> {
                if (isFinishing()) return;
                if (today.isEmpty()) {
                    new ClaudeDialog(this)
                            .setTitle(Tr.s("جلسات اليوم"))
                            .setMessage(Tr.s("لا توجد جلسات مسجلة لليوم حاليًا."))
                            .setPositiveButton(Tr.s("حسنًا"), null)
                            .show();
                    return;
                }
                StringBuilder msg = new StringBuilder();
                for (SessionReminder.Entry e : today) {
                    if (msg.length() > 0) msg.append('\n');
                    msg.append("• ").append(e.name);
                    if (e.minutes >= 0) msg.append("  —  ").append(Fmt.minutesToTime(e.minutes));
                }
                new ClaudeDialog(this)
                        .setTitle(today.size() == 1 ? Tr.s("جلسة اليوم") : Tr.s("جلسات اليوم (") + today.size() + ")")
                        .setMessage(msg.toString())
                        .setPositiveButton(Tr.s("عرض المرضى"), (d, w) -> navigateTo(PatientsActivity.class))
                        .setNegativeButton(Tr.s("إغلاق"), null)
                        .show();
            });
        });
    }

    private static final int UPCOMING_MAX_ROWS = 3;
    private static final long HERO_GRACE_MS = 15 * 60_000L;
    private static final long DAY_MS = 86_400_000L;

    private static final int TAB_DETAIL_SESSIONS = 1;
    private static final int TAB_DETAIL_FINANCE = 3;
    private static final int TAB_PATIENTS_SCHEDULE = 1;

    private static final class UpcomingRow {
        final String id;
        final String name;
        final long at;
        final boolean hasTime;

        UpcomingRow(String id, String name, long at, boolean hasTime) {
            this.id = id;
            this.name = name;
            this.at = at;
            this.hasTime = hasTime;
        }
    }

    private static final class HomeModel {
        final List<UpcomingRow> upcoming = new ArrayList<>();
        final List<HomeSuggestions.Suggestion> chips = new ArrayList<>();
        int total;
        int done;
        int left;
        boolean showStart;
        boolean hasPatients;
        String currency = "";
        long todayStart;
        long tomorrowStart;
    }

    private View startHereCard;
    private FloatingNavBar navBar;

    private void loadHome() {
        executor.execute(() -> {
            final HomeModel model;
            try {
                model = buildHomeModel();
            } catch (Throwable t) {
                return;
            }
            runOnUiThread(() -> applyHome(model));
        });
    }

    private HomeModel buildHomeModel() {
        long now = System.currentTimeMillis();
        long todayStart = Fmt.startOfDay(now);
        java.util.Calendar cal = java.util.Calendar.getInstance();
        cal.setTimeInMillis(todayStart);
        cal.add(java.util.Calendar.DAY_OF_YEAR, 1);
        long tomorrowStart = cal.getTimeInMillis();

        List<Patient> patients = PatientManager.loadPatients(this);
        HomeModel m = new HomeModel();
        m.todayStart = todayStart;
        m.tomorrowStart = tomorrowStart;
        m.hasPatients = !patients.isEmpty();
        m.currency = PatientManager.getCurrency(this);

        List<SessionReminder.Entry> todayLeft = SessionReminder.patientsOnDay(patients, todayStart);
        Set<String> todayIds = new HashSet<>();
        List<UpcomingRow> rows = new ArrayList<>();
        for (SessionReminder.Entry e : todayLeft) {
            if (e.id != null) todayIds.add(e.id);
            long at = e.minutes >= 0 ? todayStart + e.minutes * 60_000L : tomorrowStart - 1;
            rows.add(new UpcomingRow(e.id, e.name, at, e.minutes >= 0));
        }
        for (Patient p : patients) {
            if (p.id != null && todayIds.contains(p.id)) continue;
            long t = p.effectiveNextAppointment(tomorrowStart);
            if (t <= 0) continue;
            rows.add(new UpcomingRow(p.id, p.displayName(), t, p.nextAppointmentHasTime(tomorrowStart)));
        }
        Collections.sort(rows, (a, b) -> {
            int c = Long.compare(a.at, b.at);
            return c != 0 ? c : a.name.compareTo(b.name);
        });

        Map<String, Long> nextTimed = new HashMap<>();
        for (UpcomingRow r : rows) {
            if (r.at >= now - HERO_GRACE_MS) m.upcoming.add(r);
            if (r.id != null && r.hasTime && r.at >= now && !nextTimed.containsKey(r.id)) {
                nextTimed.put(r.id, r.at);
            }
        }

        int done = 0;
        List<HomeSuggestions.PatientInfo> infos = new ArrayList<>();
        for (Patient p : patients) {
            HomeSuggestions.PatientInfo info = new HomeSuggestions.PatientInfo(p.id, p.displayName());
            info.createdAt = p.createdAt;
            info.balance = p.balance();
            Long next = p.id == null ? null : nextTimed.get(p.id);
            info.nextSessionAt = next == null ? 0L : next;
            for (Patient.Session s : p.sessions) {
                if (!s.isDone()) continue;
                if (s.date >= todayStart && s.date < tomorrowStart) done++;
                if (s.date <= now && s.date > info.lastDoneSession) info.lastDoneSession = s.date;
                info.doneSessions.add(new HomeSuggestions.DoneSession(s.date,
                        HomeSuggestions.isDocumented(s.notes, s.protocol)));
            }
            infos.add(info);
        }
        m.done = done;
        m.left = todayLeft.size();
        m.total = done + m.left;

        int tomorrowCount = SessionReminder.patientsOnDay(patients, tomorrowStart).size();
        m.chips.addAll(HomeSuggestions.build(infos, tomorrowCount, now));

        boolean empty;
        try {
            empty = patients.isEmpty() && DataManager.loadCustomCases(this).isEmpty();
        } catch (Throwable t) {
            empty = false;
        }
        m.showStart = empty;
        return m;
    }

    private void applyHome(HomeModel m) {
        if (isFinishing() || isDestroyed()) return;
        bindGreeting();
        if (startHereCard != null) startHereCard.setVisibility(m.showStart ? View.VISIBLE : View.GONE);
        bindHero(m);
        bindSuggestions(m);
        Ui.countUp(sumTotal, m.total);
        Ui.countUp(sumDone, m.done);
        Ui.countUp(sumLeft, m.left);
        bindUpcoming(m);

        homeContent.setVisibility(View.VISIBLE);
        if (!introPlayed) {
            introPlayed = true;
            Ui.stagger(homeContent);
            homeContent.postDelayed(() -> Motion.smoothLayout(homeContent), 700L);
        }
    }

    private void bindGreeting() {
        long now = System.currentTimeMillis();
        java.util.Calendar c = java.util.Calendar.getInstance();
        c.setTimeInMillis(now);
        int slot = HomeSuggestions.greetingSlot(c.get(java.util.Calendar.HOUR_OF_DAY));
        int[] res = {R.string.greet_morning, R.string.greet_day, R.string.greet_evening, R.string.greet_night};
        greetingView.setText(res[slot]);
        homeDateView.setText(BidiText.fix(Fmt.dayDate(now)));
    }

    private void bindHero(HomeModel m) {
        UpcomingRow hero = m.upcoming.isEmpty() ? null : m.upcoming.get(0);
        if (hero == null) {
            heroCard.setVisibility(View.GONE);
            emptyCard.setVisibility(View.VISIBLE);
            emptyAction.setText(m.hasPatients ? R.string.home_empty_action : R.string.home_add_first_patient);
            emptyAction.setOnClickListener(v -> scheduleSession(m.todayStart));
            return;
        }
        emptyCard.setVisibility(View.GONE);
        heroCard.setVisibility(View.VISIBLE);
        long now = System.currentTimeMillis();
        heroName.setText(BidiText.fix(hero.name));
        heroTime.setText(hero.hasTime ? Fmt.time(hero.at) : getString(R.string.home_no_time));
        heroCountdown.setText(BidiText.fix(countdownLabel(hero, now)));
        heroOpen.setOnClickListener(v -> openPatient(hero.id, 0, heroCard));
        heroCard.setOnClickListener(v -> openPatient(hero.id, 0, heroCard));
        heroStart.setOnClickListener(v -> {
            if (hero.id == null) return;
            PatientDialogs.showSession(this, hero.id, null, null, Fmt.startOfDay(hero.at), this::loadHome);
        });
    }

    private String countdownLabel(UpcomingRow r, long now) {
        if (r.hasTime) {
            long diff = r.at - now;
            if (diff <= 60_000L) return getString(R.string.home_count_now);
            if (diff < 60 * 60_000L) {
                return getString(R.string.home_count_in_min, String.valueOf((diff + 59_999L) / 60_000L));
            }
        }
        long days = Math.round((Fmt.startOfDay(r.at) - Fmt.startOfDay(now)) / (double) DAY_MS);
        if (days <= 0) return getString(R.string.home_today);
        if (days == 1) return getString(R.string.home_tomorrow);
        return Fmt.dayDate(r.at);
    }

    private void bindSuggestions(final HomeModel m) {
        suggestionsRow.removeAllViews();
        if (m.chips.isEmpty()) {
            suggestionsContainer.setVisibility(View.GONE);
            return;
        }
        suggestionsContainer.setVisibility(View.VISIBLE);
        for (final HomeSuggestions.Suggestion s : m.chips) {
            View chip = getLayoutInflater().inflate(R.layout.item_home_chip, suggestionsRow, false);
            ((ImageView) chip.findViewById(R.id.chip_icon)).setImageResource(suggestionIcon(s.type));
            ((TextView) chip.findViewById(R.id.chip_title)).setText(BidiText.fix(suggestionTitle(s, m)));
            ((TextView) chip.findViewById(R.id.chip_cta)).setText(suggestionCta(s.type));
            chip.setOnClickListener(v -> onSuggestionClick(s, m));
            Ui.applyPressFeedback(chip);
            suggestionsRow.addView(chip);
        }
    }

    private static int suggestionIcon(HomeSuggestions.Type type) {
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

    private String suggestionTitle(HomeSuggestions.Suggestion s, HomeModel m) {
        switch (s.type) {
            case SESSION_SOON:
                return getString(R.string.sug_soon_title, s.patientName,
                        String.valueOf(Math.max(1, s.minutes)));
            case UNDOCUMENTED:
                return getString(R.string.sug_undoc_title, String.valueOf(s.count));
            case UNPAID:
                return getString(R.string.sug_unpaid_title, Fmt.money(s.amount, m.currency));
            case NO_SESSION_TOMORROW:
                return getString(R.string.sug_tomorrow_title);
            default:
                return getString(R.string.sug_idle_title, String.valueOf(s.count));
        }
    }

    private int suggestionCta(HomeSuggestions.Type type) {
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

    private void onSuggestionClick(HomeSuggestions.Suggestion s, HomeModel m) {
        switch (s.type) {
            case SESSION_SOON:
                openPatient(s.patientId, 0);
                break;
            case UNDOCUMENTED:
                openPatient(s.patientId, TAB_DETAIL_SESSIONS);
                break;
            case UNPAID:
                openPatient(s.patientId, TAB_DETAIL_FINANCE);
                break;
            case NO_SESSION_TOMORROW:
                scheduleSession(m.tomorrowStart);
                break;
            default:
                if (s.count == 1) openPatient(s.patientId, 0);
                else navigateTo(PatientsActivity.class);
                break;
        }
    }

    private void openPatient(String patientId, int tab) {
        openPatient(patientId, tab, null);
    }

    private void openPatient(String patientId, int tab, View card) {
        if (patientId == null) {
            navigateTo(PatientsActivity.class);
            return;
        }
        if (Ui.isDoubleClick()) return;
        Intent i = new Intent(this, PatientDetailActivity.class);
        i.putExtra("patient_id", patientId);
        if (tab > 0) i.putExtra(PatientDetailActivity.EXTRA_TAB, tab);
        if (card != null) {
            ContainerTransition.launch(this, i, card, "patient_card_" + patientId);
        } else {
            startActivity(i);
            Motion.forward(this);
        }
    }

    private void scheduleSession(final long dayStart) {
        if (PatientManager.loadPatients(this).isEmpty()) {
            startActivity(new Intent(this, AddEditPatientActivity.class));
            Motion.forward(this);
            return;
        }
        PatientDialogs.pickPatient(this, getString(R.string.sched_add_for_whom), patient ->
                PatientDialogs.showSession(this, patient.id, null, null, dayStart, this::loadHome));
    }

    private void bindUpcoming(HomeModel m) {
        todayPatientsList.removeAllViews();
        todayPatientsCard.setVisibility(View.VISIBLE);

        if (!m.hasPatients) {
            todayPatientsAll.setVisibility(View.GONE);
            addCardNote(getString(R.string.home_add_first_patient));
            todayPatientsCard.setOnClickListener(v -> {
                startActivity(new Intent(this, AddEditPatientActivity.class));
                Motion.forward(this);
            });
            return;
        }

        todayPatientsAll.setVisibility(View.VISIBLE);
        todayPatientsAll.setOnClickListener(v -> navigateToPatientsTab(TAB_PATIENTS_SCHEDULE));
        todayPatientsCard.setOnClickListener(v -> navigateToPatientsTab(TAB_PATIENTS_SCHEDULE));
        if (m.upcoming.isEmpty()) {
            addCardNote(getString(R.string.home_empty_title));
            return;
        }
        int shown = Math.min(m.upcoming.size(), UPCOMING_MAX_ROWS);
        for (int i = 0; i < shown; i++) {
            addUpcomingRow(m.upcoming.get(i), m.todayStart, i > 0);
        }
    }

    private void addCardNote(String text) {
        TextView note = new TextView(this);
        note.setText(text);
        note.setTextColor(getColor(R.color.text_secondary));
        note.setTextSize(13.5f);
        note.setTextDirection(View.TEXT_DIRECTION_LOCALE);
        note.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START);
        note.setPadding(0, Ui.dp(this, 4), 0, Ui.dp(this, 2));
        todayPatientsList.addView(note);
    }

    private String whenLabel(UpcomingRow r, long todayStart) {
        long days = Math.round((Fmt.startOfDay(r.at) - todayStart) / (double) DAY_MS);
        String day = days <= 0 ? getString(R.string.home_today)
                : days == 1 ? getString(R.string.home_tomorrow) : Fmt.dayDate(r.at);
        return r.hasTime ? day + " \u00B7 " + Fmt.time(r.at) : day;
    }

    private void addUpcomingRow(final UpcomingRow entry, long todayStart, boolean withDivider) {
        if (withDivider) {
            View divider = new View(this);
            divider.setBackgroundColor(Ui.attr(this, R.attr.cmStrokeSoft));
            LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, Ui.dp(this, 1));
            todayPatientsList.addView(divider, dlp);
        }

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(android.view.Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(Ui.dp(this, 48));
        row.setPadding(0, Ui.dp(this, 8), 0, Ui.dp(this, 8));
        row.setClickable(true);
        row.setFocusable(true);
        android.util.TypedValue tv = new android.util.TypedValue();
        if (getTheme().resolveAttribute(android.R.attr.selectableItemBackground, tv, true)) {
            row.setBackgroundResource(tv.resourceId);
        }

        TextView avatar = new TextView(this);
        avatar.setText(Fmt.initial(entry.name));
        avatar.setBackgroundResource(R.drawable.bg_avatar_circle);
        avatar.setGravity(android.view.Gravity.CENTER);
        avatar.setIncludeFontPadding(false);
        avatar.setTypeface(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD);
        avatar.setTextColor(Ui.attr(this, R.attr.cmPrimaryDark));
        avatar.setTextSize(15f);
        row.addView(avatar, new LinearLayout.LayoutParams(Ui.dp(this, 36), Ui.dp(this, 36)));

        TextView nameView = new TextView(this);
        nameView.setText(BidiText.fix(entry.name));
        nameView.setTextColor(getColor(R.color.text_primary));
        nameView.setTextSize(14.5f);
        nameView.setTextDirection(View.TEXT_DIRECTION_LOCALE);
        nameView.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START);
        nameView.setEllipsize(android.text.TextUtils.TruncateAt.END);
        nameView.setMaxLines(1);
        LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        nlp.setMarginStart(Ui.dp(this, 10));
        row.addView(nameView, nlp);

        boolean today = Fmt.startOfDay(entry.at) <= todayStart;
        TextView whenView = new TextView(this);
        whenView.setText(BidiText.fix(whenLabel(entry, todayStart)));
        whenView.setTextSize(12.5f);
        whenView.setTextColor(today ? Ui.attr(this, R.attr.cmPrimary) : getColor(R.color.text_tertiary));
        if (today) whenView.setTypeface(null, android.graphics.Typeface.BOLD);
        whenView.setPadding(Ui.dp(this, 10), 0, 0, 0);
        row.addView(whenView);

        row.setOnClickListener(v -> openPatient(entry.id, 0));
        todayPatientsList.addView(row);
    }

    @Override
    protected void onResume() {
        super.onResume();
        searchField.clearFocus();
        if (searchField.getText() == null || searchField.getText().toString().trim().isEmpty()) {
            Spring.on(emptyHintContainer).cancel();
            emptyHintContainer.setAlpha(1f);
            emptyHintContainer.setTranslationY(0f);
            emptyHintContainer.setVisibility(View.VISIBLE);
            resultsContainer.setVisibility(View.GONE);
        }
        emptyHintContainer.postDelayed(this::restoreHomeChildren, 900);
        if (searchActive && (searchField.getText() == null || searchField.getText().toString().trim().isEmpty())) {
            closeSearch();
        }
        if (searchField.getText() != null) {
            doSearch(searchField.getText().toString());
        }
        loadHome();
        IllustrationView ecg = Motion.findIllustration(this, IllustrationView.PULSE);
        if (ecg != null) ecg.startScroll();
        if (navBar != null) {
            navBar.setSelectedTab(BottomNavigator.TAB_HOME, false);
            BottomNavigator.remember(this, BottomNavigator.TAB_HOME);
            BottomNavigator.refreshBadge(this, navBar);
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        IllustrationView ecg = Motion.findIllustration(this, IllustrationView.PULSE);
        if (ecg != null) ecg.stopScroll();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        executor.shutdownNow();
        if (pendingSearch != null) searchHandler.removeCallbacks(pendingSearch);
    }

    private boolean treeOpen;
    private final java.util.Set<Integer> openBranches = new java.util.HashSet<>();

    private void buildHomeTree() {
        BranchList tree = findViewById(R.id.home_tree);
        tree.setRoot(R.drawable.ic_pulse, () -> toggleTree(tree));
        findViewById(R.id.home_tree_label).setOnClickListener(v -> toggleTree(tree));
        renderTree(tree);
    }

    private void toggleTree(BranchList tree) {
        treeOpen = !treeOpen;
        if (!treeOpen) openBranches.clear();
        renderTree(tree);
    }

    private void renderTree(BranchList tree) {
        List<BranchList.Spec> s = new java.util.ArrayList<>();
        if (treeOpen) {
            if (branch(s, tree, R.string.tree_patients, R.drawable.ic_users)) {
                leaf(s, R.string.tree_all_patients, R.drawable.ic_users, () -> navigateToPatientsTab(0));
                leaf(s, R.string.tree_add_patient, R.drawable.ic_user_plus, () -> navigateTo(AddEditPatientActivity.class));
                leaf(s, R.string.tree_cases, R.drawable.ic_folder, () -> navigateTo(MyCasesActivity.class));
                leaf(s, R.string.tree_schedule, R.drawable.ic_calendar, () -> navigateToPatientsTab(1));
            }
            if (branch(s, tree, R.string.tree_treatment, R.drawable.ic_clipboard)) {
                leaf(s, R.string.tree_programs, R.drawable.ic_nav_programs, () -> navigateTo(TreatmentProgramsActivity.class));
            }
            if (branch(s, tree, R.string.tree_library, R.drawable.ic_book)) {
                leaf(s, R.string.tree_library_open, R.drawable.ic_book, () -> navigateTo(LibraryActivity.class));
                leaf(s, R.string.tree_notes, R.drawable.ic_edit, () -> navigateTo(NotesActivity.class));
            }
        }
        tree.submit(s);
    }

    private boolean branch(List<BranchList.Spec> s, BranchList tree, int title, int icon) {
        s.add(new BranchList.Spec("g" + title, "g", 0, () -> {
            TreeKit.Cap cap = TreeKit.capsule(this, TreeKit.GROUP, icon, getString(title), null);
            TreeKit.addChevron(this, cap);
            cap.setOpen(openBranches.contains(title), false);
            cap.view.setOnClickListener(v -> {
                boolean now = !openBranches.remove(title);
                if (now) openBranches.add(title);
                cap.setOpen(now, true);
                renderTree(tree);
            });
            return cap.view;
        }));
        return openBranches.contains(title);
    }

    private void leaf(List<BranchList.Spec> s, int title, int icon, Runnable go) {
        s.add(new BranchList.Spec("l" + title, "l", 1, () -> {
            View v = TreeKit.capsule(this, TreeKit.LEAF, icon, getString(title), null).view;
            v.setOnClickListener(x -> go.run());
            return v;
        }));
    }

    private void navigateToPatientsTab(int tab) {
        if (Ui.isDoubleClick()) return;
        Intent intent = new Intent(this, PatientsActivity.class);
        intent.putExtra(PatientsActivity.EXTRA_TAB, tab);
        startActivity(intent);
        Motion.forward(this);
    }

    private void navigateTo(Class<?> activityClass) {
        if (Ui.isDoubleClick()) return;
        startActivity(new Intent(this, activityClass));
        Motion.forward(this);
    }

    private void restoreHomeChildren() {
        if (isFinishing() || !(emptyHintContainer instanceof android.view.ViewGroup)) return;
        android.view.ViewGroup scroll = (android.view.ViewGroup) emptyHintContainer;
        if (scroll.getChildCount() == 0 || !(scroll.getChildAt(0) instanceof android.view.ViewGroup)) return;
        android.view.ViewGroup box = (android.view.ViewGroup) scroll.getChildAt(0);
        restoreChildren(box);
        if (homeContent != null && homeContent.getVisibility() == View.VISIBLE) restoreChildren(homeContent);
    }

    private static void restoreChildren(android.view.ViewGroup box) {
        for (int i = 0; i < box.getChildCount(); i++) {
            View c = box.getChildAt(i);
            if (c.getAlpha() < 1f || c.getTranslationY() != 0f) {
                Spring.on(c).cancel();
                c.setAlpha(1f);
                c.setTranslationY(0f);
            }
        }
    }

    private boolean searchActive;
    private androidx.activity.OnBackPressedCallback searchBack;
    private View headerNormal;
    private View headerSearch;
    private View clearButton;

    private View clearBtn() {
        return clearButton;
    }

    private void setupHeaderSearch() {
        headerNormal = findViewById(R.id.header_normal);
        headerSearch = findViewById(R.id.header_search);
        clearButton = findViewById(R.id.btn_search_clear);
        View open = findViewById(R.id.btn_search);
        open.setOnClickListener(v -> openSearch());
        Ui.applyPressFeedback(open);
        findViewById(R.id.btn_search_back).setOnClickListener(v -> closeSearch());
        clearButton.setOnClickListener(v -> {
            searchField.setText("");
            searchField.requestFocus();
        });
        searchField.setOnEditorActionListener((v, actionId, event) -> {
            hideKeyboard();
            return true;
        });
        searchBack = new androidx.activity.OnBackPressedCallback(false) {
            @Override
            public void handleOnBackPressed() {
                closeSearch();
            }
        };
        getOnBackPressedDispatcher().addCallback(this, searchBack);
    }

    private void openSearch() {
        if (searchActive) return;
        searchActive = true;
        if (searchBack != null) searchBack.setEnabled(true);
        Spring.on(headerSearch).cancel();
        headerSearch.setAlpha(0f);
        headerSearch.setVisibility(View.VISIBLE);
        Spring.on(headerSearch).alpha(1f).setDuration(MotionTokens.DUR_FAST).withEndAction(() -> {
            headerNormal.setVisibility(View.INVISIBLE);
        }).start();
        searchField.requestFocus();
        android.view.inputmethod.InputMethodManager imm = (android.view.inputmethod.InputMethodManager)
                getSystemService(INPUT_METHOD_SERVICE);
        if (imm != null) imm.showSoftInput(searchField, 0);
    }

    private void closeSearch() {
        if (!searchActive) return;
        searchActive = false;
        if (searchBack != null) searchBack.setEnabled(false);
        hideKeyboard();
        searchField.setText("");
        searchField.clearFocus();
        headerNormal.setVisibility(View.VISIBLE);
        Spring.on(headerSearch).cancel();
        Spring.on(headerSearch).alpha(0f).setDuration(MotionTokens.DUR_FAST).withEndAction(() -> {
            headerSearch.setVisibility(View.GONE);
            headerSearch.setAlpha(1f);
        }).start();
        if (navBar != null) navBar.show(true);
    }

    private void hideKeyboard() {
        android.view.inputmethod.InputMethodManager imm = (android.view.inputmethod.InputMethodManager)
                getSystemService(INPUT_METHOD_SERVICE);
        if (imm != null) imm.hideSoftInputFromWindow(searchField.getWindowToken(), 0);
    }

    private char[] pendingBackupPw;
    private androidx.activity.result.ActivityResultLauncher<String> backupLauncher;

    private void startQuickBackup() {
        BackupUi.promptPassword(this, R.string.bk_pw_title, R.string.bk_pw_export_msg, true, pw -> {
            pendingBackupPw = pw;
            backupLauncher.launch("my_phizyo_backup_"
                    + new java.text.SimpleDateFormat("yyyyMMdd_HHmm", java.util.Locale.US).format(new java.util.Date())
                    + (pw == null ? ".zip" : ".mpze"));
        });
    }

    private void runQuickBackup(final android.net.Uri uri) {
        final char[] pw = pendingBackupPw;
        pendingBackupPw = null;
        Bg.run(this, () -> {
            try (java.io.OutputStream out = getContentResolver().openOutputStream(uri)) {
                if (out == null) return Boolean.FALSE;
                BackupManager.exportEncrypted(getApplicationContext(), out, pw);
                return Boolean.TRUE;
            } catch (Exception e) {
                return Boolean.FALSE;
            }
        }, ok -> android.widget.Toast.makeText(this,
                ok ? R.string.bk_backup_done : R.string.bk_backup_failed, android.widget.Toast.LENGTH_LONG).show());
    }

    private View buildThemeBlock(final java.util.concurrent.atomic.AtomicReference<android.widget.PopupWindow> ref) {
        final boolean night = (getResources().getConfiguration().uiMode
                & android.content.res.Configuration.UI_MODE_NIGHT_MASK)
                == android.content.res.Configuration.UI_MODE_NIGHT_YES;
        final int primary = Ui.attr(this, R.attr.cmPrimary);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(Ui.dp(this, 10), Ui.dp(this, 6), Ui.dp(this, 10), Ui.dp(this, 6));

        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(android.view.Gravity.CENTER_VERTICAL);
        android.widget.ImageView icon = new android.widget.ImageView(this);
        icon.setImageResource(night ? R.drawable.ic_moon : R.drawable.ic_sun);
        icon.setColorFilter(primary);
        head.addView(icon, new LinearLayout.LayoutParams(Ui.dp(this, 22), Ui.dp(this, 22)));
        TextView title = new TextView(this);
        title.setText(R.string.menu_theme);
        title.setTextSize(15f);
        title.setTextColor(getColor(R.color.text_primary));
        title.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        tlp.setMarginStart(Ui.dp(this, 12));
        head.addView(title, tlp);
        box.addView(head, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        LinearLayout seg = new LinearLayout(this);
        seg.setOrientation(LinearLayout.HORIZONTAL);
        seg.setBackgroundResource(R.drawable.bg_seg_track);
        seg.setPadding(Ui.dp(this, 3), Ui.dp(this, 3), Ui.dp(this, 3), Ui.dp(this, 3));
        final int[] labels = {R.string.menu_theme_light, R.string.menu_theme_dark};
        final int[] icons = {R.drawable.ic_sun, R.drawable.ic_moon};
        for (int i = 0; i < 2; i++) {
            final boolean dark = i == 1;
            final boolean selected = dark == night;
            TextView t = new TextView(this);
            t.setText(labels[i]);
            t.setTextSize(13.5f);
            t.setGravity(android.view.Gravity.CENTER);
            t.setTypeface(t.getTypeface(), selected ? android.graphics.Typeface.BOLD : android.graphics.Typeface.NORMAL);
            t.setTextColor(selected ? Ui.attr(this, R.attr.cmOnPrimaryContainer) : getColor(R.color.text_secondary));
            t.setCompoundDrawablesRelativeWithIntrinsicBounds(icons[i], 0, 0, 0);
            t.setCompoundDrawablePadding(Ui.dp(this, 6));
            t.setCompoundDrawableTintList(android.content.res.ColorStateList.valueOf(
                    selected ? Ui.attr(this, R.attr.cmOnPrimaryContainer) : getColor(R.color.text_secondary)));
            t.setPadding(Ui.dp(this, 8), 0, Ui.dp(this, 8), 0);
            if (selected) t.setBackgroundResource(R.drawable.bg_seg_selected);
            t.setClickable(true);
            t.setFocusable(true);
            Ui.applyPressFeedback(t);
            t.setOnClickListener(v -> {
                if (selected) return;
                android.widget.PopupWindow pw = ref.get();
                if (pw != null) pw.dismiss();
                final View decor = getWindow().getDecorView();
                decor.post(() -> {
                    ThemeFade.capture(this);
                    ThemeManager.setMode(this, dark ? ThemeManager.MODE_DARK : ThemeManager.MODE_LIGHT);
                });
            });
            seg.addView(t, new LinearLayout.LayoutParams(0, Ui.dp(this, 38), 1f));
        }
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        slp.topMargin = Ui.dp(this, 10);
        box.addView(seg, slp);
        return box;
    }

    private void showHeaderMenu(View anchor, final View chevron) {
        Spring.on(chevron).cancel();
        Spring.on(chevron).rotation(180f).setDuration(MotionTokens.DUR_NORMAL)
                .setInterpolator(MotionTokens.ENTER).start();
        final java.util.concurrent.atomic.AtomicReference<android.widget.PopupWindow> ref =
                new java.util.concurrent.atomic.AtomicReference<>();
        DropMenu.Item[] items = new DropMenu.Item[]{
                new DropMenu.Item(0, R.drawable.ic_settings, getString(R.string.ui_settings)),
                new DropMenu.Item(3, R.drawable.ic_manual, getString(R.string.ui_user_guide)),
                DropMenu.Item.divider(),
                DropMenu.Item.custom(buildThemeBlock(ref)),
                DropMenu.Item.divider(),
                new DropMenu.Item(2, R.drawable.ic_backup, getString(R.string.menu_backup),
                        BackupUi.lastLabel(this))
        };
        ref.set(DropMenu.showDown(this, anchor, items, id -> {
            if (id == 0) navigateTo(SettingsActivity.class);
            else if (id == 3) navigateTo(UserGuideActivity.class);
            else startQuickBackup();
        }, () -> {
            Spring.on(chevron).cancel();
            Spring.on(chevron).rotation(0f).setDuration(MotionTokens.DUR_NORMAL)
                    .setInterpolator(MotionTokens.ENTER).start();
        }));
    }

    private void showSmooth(final View v) {
        if (v.getVisibility() != View.VISIBLE) {
            Ui.fadeInPlain(v, 220);
        } else if (v.getAlpha() == 0f) {
            Spring.on(v).cancel();
            v.setAlpha(1f);
        }
        v.postDelayed(() -> {
            if (v.getVisibility() == View.VISIBLE && v.getAlpha() < 1f) {
                Spring.on(v).cancel();
                v.setAlpha(1f);
            }
        }, 420);
    }

    private void hideNow(View v) {
        Spring.on(v).cancel();
        v.setAlpha(1f);
        v.setVisibility(View.GONE);
    }

    private void doSearch(String query) {
        lastQuery = query == null ? "" : query;
        suggestionNote.setVisibility(View.GONE);

        if (query == null || query.trim().isEmpty()) {
            showSmooth(emptyHintContainer);
            hideNow(resultsContainer);
            resultNote.setVisibility(View.GONE);
            resultsList.setVisibility(View.VISIBLE);
            populateRecentSearches();
            setResults(new ArrayList<>());
            return;
        }
        hideNow(emptyHintContainer);
        showSmooth(resultsContainer);

        executor.execute(() -> {
            List<CaseItem> allCases = DataManager.allCases(this);
            DataManager.SearchResult result = DataManager.search(query, allCases, FavoritesManager.getFavoriteTitles(this));
            runOnUiThread(() -> {
                if (!query.equals(lastQuery)) return;
                applySearchResult(query, result);
            });
        });
    }

    private TextView noteHits;

    private void showNoteHits(final String query) {
        if (noteHits == null) {
            noteHits = new TextView(this);
            noteHits.setTextColor(getColor(R.color.text_secondary));
            noteHits.setTextSize(15);
            noteHits.setBackgroundResource(R.drawable.bg_card_elevated);
            int p = Math.round(14 * getResources().getDisplayMetrics().density);
            noteHits.setPadding(p, p, p, p);
            android.view.ViewGroup parent = (android.view.ViewGroup) resultNote.getParent();
            parent.addView(noteHits, parent.indexOfChild(resultNote) + 1);
        }
        noteHits.setVisibility(View.VISIBLE);
        noteHits.setText(R.string.usearch_inside);
        noteHits.setOnClickListener(v -> startActivity(
                new Intent(this, UnifiedSearchActivity.class).putExtra(UnifiedSearchActivity.EXTRA_QUERY, query)));
        executor.execute(() -> {
            final int count = UnifiedSearch.quickCount(this, query);
            runOnUiThread(() -> {
                if (noteHits == null || !query.equals(lastQuery) || count <= 0) return;
                noteHits.setText(getString(R.string.usearch_hits, count));
            });
        });
    }

    private void applySearchResult(String query, DataManager.SearchResult result) {
        showNoteHits(query);
        if (result.items.isEmpty()) {
            showNote(R.drawable.ic_alert, R.color.accent_red,
                    Tr.s("لم يتم العثور على نتيجة مطابقة. جرّب صياغة أخرى."));
            resultsList.setVisibility(View.VISIBLE);
            if (result.closestTitleSuggestion != null) {
                suggestionNote.setVisibility(View.VISIBLE);
                suggestionNote.setText(Tr.s("هل تقصد: ") + result.closestTitleSuggestion + "؟");
                suggestionNote.setTag(result.closestTitleSuggestion);
            }
            setResults(new ArrayList<>());
            return;
        }

        RecentSearchManager.addQuery(this, query);
        resultsList.setVisibility(View.VISIBLE);
        if (result.items.size() == 1) {
            showNote(R.drawable.ic_check, R.color.accent_green,
                    Tr.s("تم العثور على البروتوكول الصحيح المطابق لبحثك."));
        } else {
            showNote(R.drawable.ic_alert, R.color.accent_green,
                    Tr.s("يوجد أكثر من بروتوكول بنفس درجة التطابق، حدد الحالة بدقة أكبر."));
        }
        setResults(result.items);
    }

    private void showNote(int iconRes, int colorRes, String text) {
        int color = getColor(colorRes);
        resultNote.setVisibility(View.VISIBLE);
        resultNote.setText(text);
        resultNote.setTextColor(color);
        resultNote.setCompoundDrawablesRelativeWithIntrinsicBounds(iconRes, 0, 0, 0);
        resultNote.setCompoundDrawableTintList(android.content.res.ColorStateList.valueOf(color));
    }

    private void populateRecentSearches() {
        List<String> recent = RecentSearchManager.getRecent(this);
        recentSearchesRow.removeAllViews();
        if (recent.isEmpty()) {
            recentSearchesContainer.setVisibility(View.GONE);
            return;
        }
        recentSearchesContainer.setVisibility(View.VISIBLE);
        for (String q : recent) {
            TextView chip = new TextView(this);
            chip.setText(q);
            chip.setTextColor(getColor(R.color.text_secondary));
            chip.setTextSize(13.5f);
            chip.setGravity(android.view.Gravity.CENTER_VERTICAL);
            chip.setBackgroundResource(R.drawable.bg_glass_chip);
            chip.setCompoundDrawablesRelativeWithIntrinsicBounds(R.drawable.ic_history, 0, 0, 0);
            chip.setCompoundDrawableTintList(android.content.res.ColorStateList.valueOf(getColor(R.color.text_tertiary)));
            chip.setCompoundDrawablePadding(Ui.dp(this, 8));
            chip.setPadding(Ui.dp(this, 14), Ui.dp(this, 9), Ui.dp(this, 16), Ui.dp(this, 9));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            lp.setMarginEnd(Ui.dp(this, 8));
            chip.setLayoutParams(lp);
            chip.setOnClickListener(v -> {
                openSearch();
                searchField.setText(q);
                searchField.setSelection(q.length());
            });
            recentSearchesRow.addView(chip);
        }
    }

    private void setResults(List<CaseItem> items) {
        adapter.setItems(items);
    }

    private void openDetail(CaseItem item) {
        Intent i = new Intent(this, CaseDetailActivity.class);
        i.putExtra("case_id", item.id);
        i.putExtra("is_custom", item.custom);
        i.putExtra("case_title", item.title);
        startActivity(i);
        Motion.forward(this);
    }
}
