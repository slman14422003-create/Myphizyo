package com.ast2012a.clinicalmaster;

import android.app.Activity;
import android.app.ActivityOptions;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;

import androidx.annotation.Nullable;
import androidx.core.view.ViewCompat;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

final class BottomNavigator {
    static final String EXTRA_NAV_FROM = "nav_from_tab";
    static final String NAV_BAR_TRANSITION = "nav_bar";
    static final String NAV_ADD_TRANSITION = "nav_add_action";

    static final int TAB_HOME = 0;
    static final int TAB_PATIENTS = 1;
    static final int TAB_PROTOCOLS = 2;
    static final int TAB_PROGRAMS = 3;

    private static final Class<?>[] TARGETS = {
            MainActivity.class,
            PatientsActivity.class,
            MyCasesActivity.class,
            TreatmentProgramsActivity.class
    };

    private static final String PREFS = "nav_state";
    private static final String KEY_TAB = "tab";

    private static final ExecutorService BADGE_EXECUTOR = Executors.newSingleThreadExecutor();

    private BottomNavigator() {
    }

    static int lastTab(Context context) {
        int tab = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getInt(KEY_TAB, TAB_HOME);
        return tab >= 0 && tab < TARGETS.length ? tab : TAB_HOME;
    }

    static void remember(Context context, int tab) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putInt(KEY_TAB, tab).apply();
    }

    static FloatingNavBar attach(final Activity activity, final int selectedTab,
                                 @Nullable View scrollingView, @Nullable View fab, @Nullable View paddedContent,
                                 View... morePadded) {
        ViewGroup content = activity.findViewById(android.R.id.content);
        if (content == null || content.getChildCount() == 0) return null;
        View root = content.getChildAt(0);
        FloatingNavBar existing = root.findViewById(R.id.floating_nav);
        if (existing != null) return existing;

        content.removeViewAt(0);
        FrameLayout host = new FrameLayout(activity);
        host.addView(root, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        LayoutInflater.from(activity).inflate(R.layout.include_floating_nav, host, true);
        content.addView(host, 0, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        final FloatingNavBar bar = host.findViewById(R.id.floating_nav);
        ViewCompat.setTransitionName(bar, NAV_BAR_TRANSITION);
        bar.setTabs(defaultTabs(activity));

        Intent intent = activity.getIntent();
        int from = intent != null ? intent.getIntExtra(EXTRA_NAV_FROM, -1) : -1;
        if (intent != null) intent.removeExtra(EXTRA_NAV_FROM);
        boolean slideIn = from >= 0 && from < TARGETS.length && from != selectedTab
                && lastTab(activity) == from;
        remember(activity, selectedTab);
        bar.setSelectedTab(slideIn ? from : selectedTab, false);
        if (slideIn) bar.post(() -> bar.setSelectedTab(selectedTab, true));

        bar.setOnTabSelectedListener((index, fromUser) -> {
            if (!fromUser || index == selectedTab) return;
            if (Ui.isDoubleClick()) {
                bar.setSelectedTab(selectedTab, true);
                return;
            }
            open(activity, selectedTab, index);
        });

        bar.setAction(R.drawable.ic_add, activity.getString(R.string.nav_action_add),
                v -> showQuickCreate(activity));
        retireFab(fab);
        bar.attachToScrollingView(scrollingView);
        List<View> padded = new ArrayList<>();
        if (paddedContent != null) padded.add(paddedContent);
        if (morePadded != null) {
            for (View extra : morePadded) {
                if (extra != null && !padded.contains(extra)) padded.add(extra);
            }
        }
        reserveSpace(bar, fab, padded);
        refreshBadge(activity, bar);
        return bar;
    }

    static void retireFab(@Nullable View fab) {
        if (fab == null) return;
        boolean isFab = fab instanceof android.widget.ImageButton
                || fab instanceof com.google.android.material.floatingactionbutton.FloatingActionButton
                || fab instanceof com.google.android.material.floatingactionbutton.ExtendedFloatingActionButton;
        if (!isFab) return;
        ViewGroup.LayoutParams lp = fab.getLayoutParams();
        if (lp != null) {
            lp.width = 0;
            lp.height = 0;
            if (lp instanceof ViewGroup.MarginLayoutParams) {
                ViewGroup.MarginLayoutParams m = (ViewGroup.MarginLayoutParams) lp;
                m.setMargins(0, 0, 0, 0);
                m.setMarginEnd(0);
            }
            fab.setLayoutParams(lp);
        }
        fab.setFocusable(false);
        fab.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
    }

    static void showQuickCreate(final Activity activity) {
        String[] options = {
                Tr.s("مريض جديد"),
                Tr.s("حالة جديدة (بروتوكول جهاز)"),
                Tr.s("برنامج علاج فيزيائي كامل"),
                Tr.s("جلسة جديدة"),
                Tr.s("جدولة جلسات متكررة"),
                Tr.s("تذكير مرضى الغد"),
                Tr.s("تصدير كل الجلسات (CSV)")
        };
        new ClaudeDialog(activity)
                .setTitle(Tr.s("ماذا تريد أن تضيف؟"))
                .setItemIcons(R.drawable.ic_user_plus, R.drawable.ic_folder, R.drawable.ic_clipboard,
                        R.drawable.ic_plus, R.drawable.ic_nav_programs, R.drawable.ic_bell, R.drawable.ic_download)
                .setItems(options, (dialog, which) -> {
                    switch (which) {
                        case 0:
                            ContainerTransition.launch(activity, new Intent(activity, AddEditPatientActivity.class),
                                    activity.findViewById(R.id.nav_action), NAV_ADD_TRANSITION);
                            break;
                        case 1:
                            ContainerTransition.launch(activity, new Intent(activity, AddEditCaseActivity.class),
                                    activity.findViewById(R.id.nav_action), NAV_ADD_TRANSITION);
                            break;
                        case 2:
                            ContainerTransition.launch(activity, new Intent(activity, AddEditTreatmentProgramActivity.class),
                                    activity.findViewById(R.id.nav_action), NAV_ADD_TRANSITION);
                            break;
                        case 3:
                            PatientDialogs.pickPatient(activity, Tr.s("لأي مريض؟"), patient ->
                                    PatientDialogs.showSession(activity, patient.id, null, null, () -> { }));
                            break;
                        case 4:
                            PatientDialogs.pickPatient(activity, Tr.s("لأي مريض؟"), patient ->
                                    RecurringSessions.show(activity, patient.id));
                            break;
                        case 5:
                            PatientReminders.showTomorrow(activity);
                            break;
                        default:
                            CsvExport.share(activity, null);
                            break;
                    }
                })
                .show();
    }

    static void refreshBadge(Activity activity, @Nullable final FloatingNavBar bar) {
        if (bar == null) return;
        final Context app = activity.getApplicationContext();
        BADGE_EXECUTOR.execute(() -> {
            int remaining;
            try {
                remaining = SessionReminder.patientsToday(app, System.currentTimeMillis()).size();
            } catch (Throwable t) {
                remaining = 0;
            }
            final int count = remaining;
            bar.post(() -> bar.setBadge(TAB_PATIENTS, count));
        });
    }

    private static List<FloatingNavBar.Tab> defaultTabs(Context context) {
        List<FloatingNavBar.Tab> tabs = new ArrayList<>();
        tabs.add(new FloatingNavBar.Tab(R.drawable.ic_nav_home, context.getString(R.string.nav_tab_home)));
        tabs.add(new FloatingNavBar.Tab(R.drawable.ic_nav_patients, context.getString(R.string.nav_tab_patients)));
        tabs.add(new FloatingNavBar.Tab(R.drawable.ic_nav_protocols, context.getString(R.string.nav_tab_protocols)));
        tabs.add(new FloatingNavBar.Tab(R.drawable.ic_nav_programs, context.getString(R.string.nav_tab_programs)));
        return tabs;
    }

    @Nullable
    private static Bundle sharedBarOptions(Activity activity) {
        if (!Motion.animationsEnabled(activity)) return null;
        View bar = activity.findViewById(R.id.floating_nav);
        if (bar == null || !bar.isAttachedToWindow() || bar.getWidth() <= 0) return null;
        try {
            return ActivityOptions.makeSceneTransitionAnimation(activity, bar, NAV_BAR_TRANSITION).toBundle();
        } catch (RuntimeException e) {
            return null;
        }
    }

    private static void open(Activity activity, int from, int to) {
        if (activity.isFinishing() || activity.isDestroyed()) return;
        Intent intent = new Intent(activity, TARGETS[to]);
        intent.putExtra(EXTRA_NAV_FROM, from);
        if (to == TAB_HOME) {
            intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            activity.startActivity(intent);
            activity.finish();
            Motion.tab(activity, from, to);
            return;
        }
        Bundle options = sharedBarOptions(activity);
        if (options != null) activity.startActivity(intent, options);
        else activity.startActivity(intent);
        if (from != TAB_HOME) activity.finish();
        Motion.tab(activity, from, to);
    }

    static void syncDock(@Nullable FloatingNavBar bar, @Nullable View dock, boolean collapsed) {
        if (bar == null || dock == null) return;
        if (!(dock.getLayoutParams() instanceof ViewGroup.MarginLayoutParams)) return;
        if (capsuleMissing(bar)) return;
        ViewGroup.MarginLayoutParams lp = (ViewGroup.MarginLayoutParams) dock.getLayoutParams();
        Object tag = dock.getTag(R.id.nav_base_value);
        int base;
        if (tag instanceof Integer) {
            base = (Integer) tag;
        } else {
            base = lp.bottomMargin;
            dock.setTag(R.id.nav_base_value, base);
        }
        int reserve = collapsed ? 0 : Math.min(bar.getOccupiedHeight(), maxReserve(bar));
        int target = base + reserve;
        if (lp.bottomMargin != target) {
            lp.bottomMargin = target;
            dock.setLayoutParams(lp);
        }
    }

    private static int maxReserve(FloatingNavBar bar) {
        return Math.round(bar.getResources().getDisplayMetrics().density * 160f);
    }

    private static boolean capsuleMissing(FloatingNavBar bar) {
        View capsule = bar.findViewById(R.id.nav_capsule);
        return capsule == null || capsule.getHeight() <= 0;
    }

    private static void reserveSpace(final FloatingNavBar bar, @Nullable final View fab, final List<View> padded) {
        final int[] lastHeight = {-1};
        final int gap = bar.getResources().getDimensionPixelSize(R.dimen.nav_content_gap);
        bar.addOnLayoutChangeListener((v, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom) -> {
            if (capsuleMissing(bar)) return;
            int height = Math.min(bar.getOccupiedHeight(), maxReserve(bar));
            if (height == lastHeight[0]) return;
            lastHeight[0] = height;
            syncDock(bar, fab, Boolean.TRUE.equals(bar.getTag(R.id.nav_base_value)));
            for (View view : padded) {
                Object tag = view.getTag(R.id.nav_base_value);
                int base;
                if (tag instanceof Integer) {
                    base = (Integer) tag;
                } else {
                    base = view.getPaddingBottom();
                    view.setTag(R.id.nav_base_value, base);
                }
                if (view instanceof ViewGroup) ((ViewGroup) view).setClipToPadding(false);
                int target = base + height + gap;
                if (view.getPaddingBottom() != target) {
                    view.setPadding(view.getPaddingLeft(), view.getPaddingTop(),
                            view.getPaddingRight(), target);
                }
            }
        });
    }
}
