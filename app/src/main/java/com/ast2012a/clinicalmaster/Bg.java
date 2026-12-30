package com.ast2012a.clinicalmaster;

import android.app.Activity;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

final class Bg {
    interface Work<T> {
        T run() throws Exception;
    }

    interface Done<T> {
        void done(T result);
    }

    private static final ExecutorService POOL = Executors.newFixedThreadPool(2);

    private Bg() {
    }

    static <T> void run(final Activity activity, final Work<T> work, final Done<T> done) {
        POOL.execute(() -> {
            final T result;
            try {
                result = work.run();
            } catch (Throwable t) {
                return;
            }
            activity.runOnUiThread(() -> {
                if (activity.isFinishing() || activity.isDestroyed()) return;
                done.done(result);
            });
        });
    }
}
