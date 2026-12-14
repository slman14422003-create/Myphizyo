package com.ast2012a.clinicalmaster;

import android.app.Activity;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.Process;
import android.view.LayoutInflater;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.shape.ShapeAppearanceModel;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.timepicker.MaterialTimePicker;
import com.google.android.material.transition.platform.Hold;
import com.google.android.material.transition.platform.MaterialContainerTransform;
import com.google.android.material.transition.platform.MaterialContainerTransformSharedElementCallback;

import java.lang.ref.WeakReference;

/**
 * One-time warm-up that runs on a low-priority background thread after the home screen has drawn.
 * The first visit to the add screens (and to the "+" menu) used to stutter because everything they
 * need was cold: their classes, the Material transition classes, layout/style/drawable parsing and
 * the icon vectors. Doing that work once, off the main thread, makes the first visit as smooth as
 * the second. Every step is isolated and failures are ignored.
 */
final class Warmup {
    private static boolean started;

    private Warmup() {
    }

    static void start(Activity activity) {
        if (started || activity == null) return;
        started = true;
        final WeakReference<Activity> ref = new WeakReference<>(activity);
        // wait until the first frame is out and the main thread is idle
        android.os.Looper.myQueue().addIdleHandler(() -> {
            launch(ref);
            return false;
        });
    }

    private static void launch(WeakReference<Activity> ref) {
        final HandlerThread thread = new HandlerThread("warmup", Process.THREAD_PRIORITY_BACKGROUND);
        thread.start();
        final Handler h = new Handler(thread.getLooper());
        h.post(() -> step(ref, Warmup::loadClasses));
        h.post(() -> step(ref, Warmup::loadIcons));
        h.post(() -> step(ref, a -> inflate(a, R.layout.activity_add_edit_patient)));
        h.post(() -> step(ref, a -> inflate(a, R.layout.activity_add_edit)));
        h.post(() -> step(ref, a -> inflate(a, R.layout.activity_add_edit_treatment_program)));
        h.post(thread::quitSafely);
    }

    private interface Job {
        void run(Activity a) throws Throwable;
    }

    private static void step(WeakReference<Activity> ref, Job job) {
        Activity a = ref.get();
        if (a == null || a.isFinishing() || a.isDestroyed()) return;
        try {
            job.run(a);
        } catch (Throwable ignored) {
        }
    }

    /** Loads (without side effects) the classes the add screens and their transition touch first. */
    private static void loadClasses(Activity a) {
        Class<?>[] classes = {
                FormKit.class, FlowLayout.class, PatientManager.class, Patient.class,
                PatientDialogs.class, ContainerTransition.class, AddEditPatientActivity.class,
                AddEditCaseActivity.class, AddEditTreatmentProgramActivity.class,
                MaterialContainerTransform.class, MaterialContainerTransformSharedElementCallback.class,
                Hold.class, ShapeAppearanceModel.class, MaterialTimePicker.class,
                TextInputEditText.class, MaterialToolbar.class
        };
        if (classes.length == 0) return;
        Tr.s("");
    }

    /** Parses the vectors and backgrounds of the "+" menu so its first opening does not decode them. */
    private static void loadIcons(Activity a) {
        int[] res = {R.drawable.ic_user_plus, R.drawable.ic_folder, R.drawable.ic_clipboard,
                R.drawable.ic_plus, R.drawable.ic_nav_programs, R.drawable.ic_bell, R.drawable.ic_download,
                R.drawable.bg_drop_menu, R.drawable.ic_close, R.drawable.ic_nav_patients,
                R.drawable.ic_users, R.drawable.ic_calendar, R.drawable.ic_coin,
                R.drawable.bg_glass_chip, R.drawable.bg_glass_chip_selected, R.drawable.bg_input_field,
                R.drawable.bg_settings_group};
        for (int r : res) {
            try {
                a.getDrawable(r);
            } catch (Throwable ignored) {
            }
        }
    }

    /** Inflates a layout once with the activity's theme; the result is discarded, the caches stay warm. */
    private static void inflate(Activity a, int layout) {
        LayoutInflater.from(a).cloneInContext(a).inflate(layout, null, false);
    }
}
