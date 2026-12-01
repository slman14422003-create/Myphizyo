package com.ast2012a.clinicalmaster;

import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.ImageButton;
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
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends AppCompatActivity {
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
    private String lastQuery = "";
    private final ExecutorService executor = Executors.newSingleThreadExecutor();

    private static final long SEARCH_DEBOUNCE_MS = 200;
    private final Handler searchHandler = new Handler(Looper.getMainLooper());
    private Runnable pendingSearch;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        if (!Ownership.isAccepted(this)) {
            startActivity(new Intent(this, OnboardingActivity.class)
                    .putExtra(OnboardingActivity.EXTRA_TERMS_ONLY, true));
            finish();
            return;
        }
        setContentView(R.layout.activity_main);

        ImageButton settingsBtn = findViewById(R.id.btn_settings);
        settingsBtn.setOnClickListener(v -> navigateTo(SettingsActivity.class));
        Ui.applyPressFeedback(settingsBtn);

        ImageButton cloudStorageBtn = findViewById(R.id.btn_cloud_storage);
        cloudStorageBtn.setOnClickListener(v -> navigateTo(LocalFilesActivity.class));
        Ui.applyPressFeedback(cloudStorageBtn);

        TextView heroTitle = findViewById(R.id.empty_hint_title);
        if (heroTitle != null) heroTitle.setText(GreetingProvider.randomGreeting());
        TextView homeDate = findViewById(R.id.home_date);
        if (homeDate != null) homeDate.setText(Fmt.dayDate(System.currentTimeMillis()));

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
        Ui.applyPressFeedback(todayPatientsCard);

        adapter = new CaseAdapter(this::openDetail);
        resultsList.setLayoutManager(new LinearLayoutManager(this));
        resultsList.setItemViewCacheSize(8);
        resultsList.setAdapter(adapter);

        TextView favoritesBtn = findViewById(R.id.btn_favorites);
        favoritesBtn.setOnClickListener(v -> navigateTo(FavoritesActivity.class));

        TextView myCasesBtn = findViewById(R.id.btn_my_cases);
        myCasesBtn.setOnClickListener(v -> navigateTo(MyCasesActivity.class));

        startHereCard = findViewById(R.id.start_here_card);
        startHereCard.setOnClickListener(v -> navigateTo(UserGuideActivity.class));
        Ui.applyPressFeedback(startHereCard);

        TextView scheduleBtn = findViewById(R.id.btn_schedule);
        scheduleBtn.setOnClickListener(v -> navigateToPatientsTab(1));

        TextView pdfReaderBtn = findViewById(R.id.btn_pdf_reader);
        pdfReaderBtn.setOnClickListener(v -> navigateTo(PdfViewerActivity.class));

        for (View chip : new View[]{favoritesBtn, myCasesBtn, scheduleBtn, pdfReaderBtn}) {
            Ui.applyPressFeedback(chip);
        }

        suggestionNote.setOnClickListener(v -> {
            String suggestion = suggestionNote.getTag() != null ? suggestionNote.getTag().toString() : null;
            if (suggestion != null) {
                searchField.setText(suggestion);
                searchField.setSelection(suggestion.length());
            }
        });

        View fab = findViewById(R.id.fab_add);
        fab.setOnClickListener(v -> showAddChooser());
        Motion.fabIn(fab);

        navBar = BottomNavigator.attach(this, BottomNavigator.TAB_HOME,
                findViewById(R.id.empty_hint_container), findViewById(R.id.bottom_dock), null);
        BottomNavigator.retireFab(fab);
        setupCollapsibleSearch();
        searchField.setOnFocusChangeListener((v, hasFocus) -> {
            if (!hasFocus && searchField.getText() != null
                    && searchField.getText().toString().trim().isEmpty()) {
                collapseSearch();
            }
            if (navBar == null) return;
            if (hasFocus) navBar.hide(true);
            else navBar.show(true);
            navBar.setTag(R.id.nav_base_value, hasFocus);
            BottomNavigator.syncDock(navBar, findViewById(R.id.bottom_dock), hasFocus);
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
                        searchField.clearFocus();
                        navBar.show(true);
                    }
                    navBar.setTag(R.id.nav_base_value, visible);
                    BottomNavigator.syncDock(navBar, findViewById(R.id.bottom_dock), visible);
                }
            }
            return insets;
        });

        searchField.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable s) {
                final String query = s.toString();
                if (!query.isEmpty() && searchCollapsed) expandSearch(false);
                if (pendingSearch != null) searchHandler.removeCallbacks(pendingSearch);
                pendingSearch = () -> doSearch(query);
                searchHandler.postDelayed(pendingSearch, SEARCH_DEBOUNCE_MS);
            }
        });

        doSearch("");
        loadPatientsPreview();
        handleReminderIntent(getIntent());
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

    private static final int PATIENTS_PREVIEW_MAX_ROWS = 6;

    private static final class PatientRow {
        final String id;
        final String name;
        final long sortKey;
        final String when;
        final boolean today;

        PatientRow(String id, String name, long sortKey, String when, boolean today) {
            this.id = id;
            this.name = name;
            this.sortKey = sortKey;
            this.when = when;
            this.today = today;
        }
    }

    private View startHereCard;
    private FloatingNavBar navBar;

    private void loadPatientsPreview() {
        executor.execute(() -> {
            List<PatientRow> rows = buildPatientRows();
            boolean empty;
            try {
                empty = PatientManager.loadPatients(this).isEmpty() && DataManager.loadCustomCases(this).isEmpty();
            } catch (Throwable t) {
                empty = false;
            }
            final boolean showStart = empty;
            runOnUiThread(() -> {
                if (startHereCard != null) startHereCard.setVisibility(showStart ? View.VISIBLE : View.GONE);
                applyPatientsPreview(rows);
            });
        });
    }

    private List<PatientRow> buildPatientRows() {
        long now = System.currentTimeMillis();
        long todayStart = Fmt.startOfDay(now);
        java.util.Calendar cal = java.util.Calendar.getInstance();
        cal.setTimeInMillis(todayStart);
        cal.add(java.util.Calendar.DAY_OF_YEAR, 1);
        long tomorrowStart = cal.getTimeInMillis();

        List<PatientRow> out = new ArrayList<>();
        Set<String> todayIds = new HashSet<>();

        for (SessionReminder.Entry e : SessionReminder.patientsToday(this, now)) {
            if (e.id != null) todayIds.add(e.id);
            long key = e.minutes >= 0 ? todayStart + e.minutes * 60_000L : tomorrowStart - 1;
            String when = e.minutes >= 0 ? Tr.s("اليوم · ") + Fmt.minutesToTime(e.minutes) : Tr.s("اليوم");
            out.add(new PatientRow(e.id, e.name, key, BidiText.fix(when), true));
        }

        for (Patient p : PatientManager.loadPatients(this)) {
            if (p.id != null && todayIds.contains(p.id)) continue;
            long t = p.effectiveNextAppointment(tomorrowStart);
            if (t <= 0) {
                out.add(new PatientRow(p.id, p.displayName(), Long.MAX_VALUE, "", false));
                continue;
            }
            long days = Math.round((Fmt.startOfDay(t) - todayStart) / 86400000.0);
            String day = days == 1 ? Tr.s("غدًا") : Fmt.dayDate(t);
            String when = p.nextAppointmentHasTime(tomorrowStart) ? day + " · " + Fmt.time(t) : day;
            out.add(new PatientRow(p.id, p.displayName(), t, BidiText.fix(when), false));
        }

        Collections.sort(out, (a, b) -> {
            int c = Long.compare(a.sortKey, b.sortKey);
            return c != 0 ? c : a.name.compareTo(b.name);
        });
        return out;
    }

    private void applyPatientsPreview(List<PatientRow> rows) {
        if (isFinishing()) return;
        todayPatientsList.removeAllViews();
        todayPatientsCard.setVisibility(View.VISIBLE);

        if (rows.isEmpty()) {
            todayPatientsTitle.setText(Tr.s("المرضى"));
            TextView empty = new TextView(this);
            empty.setText(Tr.s("لا يوجد مرضى بعد. اضغط هنا لإضافة أول مريض."));
            empty.setTextColor(getColor(R.color.text_secondary));
            empty.setTextSize(13.5f);
            empty.setTextDirection(View.TEXT_DIRECTION_LOCALE);
            empty.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START);
            empty.setPadding(0, Ui.dp(this, 4), 0, Ui.dp(this, 2));
            todayPatientsList.addView(empty);
            todayPatientsCard.setOnClickListener(v -> {
                startActivity(new Intent(this, AddEditPatientActivity.class));
                Motion.forward(this);
            });
            return;
        }

        todayPatientsCard.setOnClickListener(v -> navigateTo(PatientsActivity.class));
        int todayCount = 0;
        for (PatientRow r : rows) if (r.today) todayCount++;
        todayPatientsTitle.setText(todayCount > 0
                ? Tr.s("المرضى (") + rows.size() + Tr.s(")  ·  اليوم ") + todayCount
                : Tr.s("المرضى (") + rows.size() + ")");

        int shown = Math.min(rows.size(), PATIENTS_PREVIEW_MAX_ROWS);
        for (int i = 0; i < shown; i++) {
            addPatientRow(rows.get(i), i > 0);
        }
        if (rows.size() > shown) {
            TextView more = new TextView(this);
            more.setText(Tr.s("عرض كل المرضى (+") + (rows.size() - shown) + ")");
            more.setTextColor(Ui.attr(this, R.attr.cmPrimary));
            more.setTextSize(13.5f);
            more.setTextDirection(View.TEXT_DIRECTION_LOCALE);
            more.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START);
            more.setPadding(0, Ui.dp(this, 10), 0, 0);
            more.setOnClickListener(v -> navigateTo(PatientsActivity.class));
            todayPatientsList.addView(more);
        }
    }

    private void addPatientRow(PatientRow entry, boolean withDivider) {
        if (withDivider) {
            View divider = new View(this);
            divider.setBackgroundColor(getColor(R.color.glass_border_soft));
            LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, Ui.dp(this, 1));
            todayPatientsList.addView(divider, dlp);
        }

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(android.view.Gravity.CENTER_VERTICAL);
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
        avatar.setTypeface(android.graphics.Typeface.SERIF, android.graphics.Typeface.BOLD);
        avatar.setTextColor(Ui.attr(this, R.attr.cmPrimaryDark));
        avatar.setTextSize(15f);
        row.addView(avatar, new LinearLayout.LayoutParams(Ui.dp(this, 36), Ui.dp(this, 36)));

        TextView nameView = new TextView(this);
        nameView.setText(entry.name);
        nameView.setTextColor(getColor(R.color.text_primary));
        nameView.setTextSize(14.5f);
        nameView.setTextDirection(View.TEXT_DIRECTION_LOCALE);
        nameView.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START);
        nameView.setEllipsize(android.text.TextUtils.TruncateAt.END);
        nameView.setMaxLines(1);
        LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        nlp.setMarginStart(Ui.dp(this, 10));
        row.addView(nameView, nlp);

        TextView whenView = new TextView(this);
        boolean hasWhen = entry.when != null && !entry.when.isEmpty();
        whenView.setText(hasWhen ? entry.when : Tr.s("بدون موعد"));
        whenView.setTextSize(12.5f);
        whenView.setTextColor((entry.today ? Ui.attr(this, R.attr.cmPrimary) : getColor(R.color.text_tertiary)));
        if (entry.today) whenView.setTypeface(null, android.graphics.Typeface.BOLD);
        whenView.setPadding(Ui.dp(this, 10), 0, 0, 0);
        row.addView(whenView);

        row.setOnClickListener(v -> {
            if (entry.id == null) {
                navigateTo(PatientsActivity.class);
                return;
            }
            Intent i = new Intent(this, PatientDetailActivity.class);
            i.putExtra("patient_id", entry.id);
            startActivity(i);
            Motion.forward(this);
        });
        todayPatientsList.addView(row);
    }

    @Override
    protected void onResume() {
        super.onResume();
        searchField.clearFocus();
        if (searchField.getText() == null || searchField.getText().toString().trim().isEmpty()) {
            emptyHintContainer.animate().cancel();
            emptyHintContainer.setAlpha(1f);
            emptyHintContainer.setTranslationY(0f);
            emptyHintContainer.setVisibility(View.VISIBLE);
            resultsContainer.setVisibility(View.GONE);
            BottomNavigator.syncDock(navBar, findViewById(R.id.bottom_dock), false);
        }
        if (searchField.getText() != null) {
            doSearch(searchField.getText().toString());
        }
        loadPatientsPreview();
        if (navBar != null) {
            navBar.setSelectedTab(BottomNavigator.TAB_HOME, false);
            BottomNavigator.remember(this, BottomNavigator.TAB_HOME);
            BottomNavigator.refreshBadge(this, navBar);
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        executor.shutdownNow();
        if (pendingSearch != null) searchHandler.removeCallbacks(pendingSearch);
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

    private View searchPill;
    private View searchTap;
    private boolean searchCollapsed;
    private android.animation.ValueAnimator searchAnim;

    private void setupCollapsibleSearch() {
        searchPill = findViewById(R.id.search_pill);
        searchTap = findViewById(R.id.search_pill_tap);
        if (searchPill == null || searchTap == null) return;
        searchTap.setOnClickListener(v -> expandSearch(true));
        searchPill.post(() -> {
            if (searchField.getText() == null || searchField.getText().toString().isEmpty()) {
                applySearchWidth(collapsedSearchWidth(), 0f);
                searchCollapsed = true;
                searchTap.setVisibility(View.VISIBLE);
            }
        });
    }

    private int collapsedSearchWidth() {
        return Ui.dp(this, 52);
    }

    private int expandedSearchWidth() {
        View row = (View) searchPill.getParent();
        return Math.max(collapsedSearchWidth(),
                row.getWidth() - row.getPaddingLeft() - row.getPaddingRight());
    }

    private void applySearchWidth(int width, float fieldAlpha) {
        android.widget.LinearLayout.LayoutParams lp =
                (android.widget.LinearLayout.LayoutParams) searchPill.getLayoutParams();
        lp.weight = 0f;
        lp.width = width;
        searchPill.setLayoutParams(lp);
        searchField.setAlpha(fieldAlpha);
    }

    private void expandSearch(final boolean focus) {
        if (searchPill == null || !searchCollapsed) return;
        searchCollapsed = false;
        searchTap.setVisibility(View.GONE);
        animateSearch(collapsedSearchWidth(), expandedSearchWidth(), 0f, 1f, () -> {
            android.widget.LinearLayout.LayoutParams lp =
                    (android.widget.LinearLayout.LayoutParams) searchPill.getLayoutParams();
            lp.width = 0;
            lp.weight = 1f;
            searchPill.setLayoutParams(lp);
            if (focus) {
                searchField.requestFocus();
                android.view.inputmethod.InputMethodManager imm = (android.view.inputmethod.InputMethodManager)
                        getSystemService(INPUT_METHOD_SERVICE);
                if (imm != null) imm.showSoftInput(searchField, 0);
            }
        });
    }

    private void collapseSearch() {
        if (searchPill == null || searchCollapsed) return;
        searchCollapsed = true;
        searchTap.setVisibility(View.VISIBLE);
        animateSearch(searchPill.getWidth(), collapsedSearchWidth(), 1f, 0f, null);
    }

    private void animateSearch(final int from, final int to, final float alphaFrom, final float alphaTo,
                               final Runnable end) {
        if (searchAnim != null) searchAnim.cancel();
        if (!Motion.animationsEnabled(this)) {
            applySearchWidth(to, alphaTo);
            if (end != null) end.run();
            return;
        }
        searchAnim = android.animation.ValueAnimator.ofFloat(0f, 1f);
        searchAnim.setDuration(MotionTokens.DUR_NORMAL);
        searchAnim.setInterpolator(MotionTokens.ENTER);
        searchAnim.addUpdateListener(a -> {
            float t = (float) a.getAnimatedValue();
            applySearchWidth(Math.round(from + (to - from) * t), alphaFrom + (alphaTo - alphaFrom) * t);
        });
        searchAnim.addListener(new android.animation.AnimatorListenerAdapter() {
            private boolean canceled;
            @Override public void onAnimationCancel(android.animation.Animator animation) {
                canceled = true;
            }
            @Override public void onAnimationEnd(android.animation.Animator animation) {
                if (canceled) return;
                applySearchWidth(to, alphaTo);
                if (end != null) end.run();
            }
        });
        searchAnim.start();
    }

    private void showAddChooser() {
        String[] options = {Tr.s("حالة جديدة (بروتوكول جهاز)"), Tr.s("برنامج علاج فيزيائي كامل"), Tr.s("إضافة مريض")};
        new ClaudeDialog(this)
                .setTitle(Tr.s("ماذا تريد أن تضيف؟"))
                .setItemIcons(R.drawable.ic_folder, R.drawable.ic_clipboard, R.drawable.ic_user_plus)
                .setItems(options, (dialog, which) -> {
                    Intent i = which == 0
                            ? new Intent(this, AddEditCaseActivity.class)
                            : which == 1
                            ? new Intent(this, AddEditTreatmentProgramActivity.class)
                            : new Intent(this, AddEditPatientActivity.class);
                    startActivity(i);
                    Motion.forward(this);
                })
                .show();
    }

    private void showSmooth(final View v) {
        if (v.getVisibility() != View.VISIBLE) {
            Ui.fadeInPlain(v, 220);
        } else if (v.getAlpha() == 0f) {
            v.animate().cancel();
            v.setAlpha(1f);
        }
        v.postDelayed(() -> {
            if (v.getVisibility() == View.VISIBLE && v.getAlpha() < 1f) {
                v.animate().cancel();
                v.setAlpha(1f);
            }
        }, 420);
    }

    private void hideNow(View v) {
        v.animate().cancel();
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

    private void applySearchResult(String query, DataManager.SearchResult result) {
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
