package com.ast2012a.clinicalmaster;

import android.app.Activity;
import android.view.View;

import com.google.android.material.snackbar.Snackbar;

import java.util.Map;
import java.util.WeakHashMap;

final class UndoBar {
    private static final class Pending {
        Runnable commit;
        Snackbar bar;
        boolean done;

        void commitOnce() {
            if (done) return;
            done = true;
            commit.run();
        }
    }

    private static final Map<Activity, Pending> PENDING = new WeakHashMap<>();

    private UndoBar() {
    }

    static void show(Activity a, int message, Runnable undo, Runnable commit) {
        flush(a);
        View root = a.findViewById(android.R.id.content);
        if (root == null) {
            commit.run();
            return;
        }
        final Pending p = new Pending();
        p.commit = commit;
        p.bar = Snackbar.make(root, message, Snackbar.LENGTH_LONG);
        View nav = a.findViewById(R.id.floating_nav);
        if (nav != null && nav.getVisibility() == View.VISIBLE) p.bar.setAnchorView(nav);
        p.bar.setAction(R.string.undo_action, v -> {
            if (p.done) return;
            p.done = true;
            undo.run();
        });
        p.bar.addCallback(new Snackbar.Callback() {
            @Override
            public void onDismissed(Snackbar bar, int event) {
                if (event != DISMISS_EVENT_ACTION) p.commitOnce();
            }
        });
        PENDING.put(a, p);
        p.bar.show();
    }

    static void flush(Activity a) {
        Pending p = PENDING.remove(a);
        if (p == null) return;
        p.commitOnce();
        p.bar.dismiss();
    }
}
