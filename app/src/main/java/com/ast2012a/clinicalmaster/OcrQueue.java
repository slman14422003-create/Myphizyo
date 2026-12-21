package com.ast2012a.clinicalmaster;

import android.content.Context;
import android.graphics.RectF;
import android.os.Handler;
import android.os.Looper;
import android.os.Process;
import android.os.SystemClock;

import java.io.File;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.List;
import java.util.concurrent.CancellationException;
import java.util.concurrent.atomic.AtomicBoolean;

final class OcrQueue {
    interface Listener {
        void onPage(int page);

        void onWork(int page);

        void onProgress(int done, int total, boolean full);

        void onIdle();

        void onNeedsModels();

        void onError(int page);
    }

    interface RegionCallback {
        void onResult(OcrEngine.Result result);
    }

    private static final class Manual {
        int page;
        OcrEngine.Options options;
        RectF region;
        RegionCallback callback;
    }

    private static final long IDLE_MS = 15000L;

    private final Context app;
    private final File file;
    private final String hash;
    private final Listener listener;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final Object lock = new Object();
    private final AtomicBoolean cancel = new AtomicBoolean();
    private final List<Manual> manual = new ArrayList<>();
    private final BitSet checked = new BitSet();
    private final BitSet skipped = new BitSet();
    private final BitSet failed = new BitSet();
    private Thread worker;
    private volatile long holdUntil;
    private OcrEngine.Runner runner;
    private int focus;
    private boolean full;
    private boolean stopped = true;
    private boolean closed;
    private boolean modelsNotified;
    private boolean active;
    private int total = -1;

    OcrQueue(Context c, File file, String hash, Listener l) {
        this.app = c.getApplicationContext();
        this.file = file;
        this.hash = hash;
        this.listener = l;
    }

    void hold(long ms) {
        long until = SystemClock.uptimeMillis() + ms;
        if (until > holdUntil) holdUntil = until;
    }

    private void waitForQuiet() {
        long w;
        while ((w = holdUntil - SystemClock.uptimeMillis()) > 0) {
            synchronized (lock) {
                if (closed || stopped) return;
            }
            try {
                Thread.sleep(Math.min(w, 200L));
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            }
        }
    }

    boolean isBusy() {
        synchronized (lock) {
            return active;
        }
    }

    boolean isFull() {
        synchronized (lock) {
            return full && !stopped;
        }
    }

    void start(int page, boolean fullDocument) {
        synchronized (lock) {
            if (closed) return;
            focus = Math.max(0, page);
            full = fullDocument;
            stopped = false;
            failed.clear();
            ensureWorker();
            lock.notifyAll();
        }
    }

    void setFocus(int page) {
        synchronized (lock) {
            if (closed) return;
            focus = Math.max(0, page);
            if (!stopped) {
                ensureWorker();
                lock.notifyAll();
            }
        }
    }

    void rerun(int page, OcrEngine.Options o) {
        Manual m = new Manual();
        m.page = page;
        m.options = o;
        enqueue(m);
    }

    void region(int page, RectF r, OcrEngine.Options o, RegionCallback cb) {
        Manual m = new Manual();
        m.page = page;
        m.region = r;
        m.options = o;
        m.callback = cb;
        enqueue(m);
    }

    private void enqueue(Manual m) {
        synchronized (lock) {
            if (closed) return;
            manual.add(m);
            ensureWorker();
            lock.notifyAll();
        }
    }

    void cancelAll() {
        synchronized (lock) {
            stopped = true;
            full = false;
            manual.clear();
            cancel.set(true);
            if (runner != null) runner.abort();
            lock.notifyAll();
        }
    }

    void close() {
        synchronized (lock) {
            closed = true;
            stopped = true;
            manual.clear();
            cancel.set(true);
            if (runner != null) runner.abort();
            lock.notifyAll();
        }
    }

    private void ensureWorker() {
        if (worker != null && worker.isAlive()) return;
        Thread t = new Thread(this::loop, "ocr-queue");
        t.setPriority(Thread.NORM_PRIORITY - 1);
        worker = t;
        t.start();
    }

    private void loop() {
        try {
            Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND);
        } catch (Throwable ignored) {
        }
        try {
            while (true) {
                Manual m = null;
                int page = -1;
                synchronized (lock) {
                    if (closed) break;
                    if (!manual.isEmpty()) {
                        m = manual.remove(0);
                    } else if (!stopped) {
                        page = nextPage();
                    }
                    if (m == null && page < 0) {
                        if (active) {
                            active = false;
                            post(() -> listener.onIdle());
                        }
                        if (runner == null) break;
                        try {
                            lock.wait(IDLE_MS);
                        } catch (InterruptedException e) {
                            break;
                        }
                        if (manual.isEmpty() && (stopped || nextPage() < 0) && !closed) {
                            break;
                        }
                        continue;
                    }
                    active = true;
                }
                if (!ensureRunner()) {
                    synchronized (lock) {
                        stopped = true;
                        manual.clear();
                    }
                    final int pg = page >= 0 ? page : m.page;
                    post(() -> listener.onError(pg));
                    continue;
                }
                try {
                    if (m == null) waitForQuiet();
                    if (m != null) runManual(m);
                    else runPage(page);
                } catch (CancellationException e) {
                    cancel.set(false);
                } catch (Throwable t) {
                    final int pg = page >= 0 ? page : m.page;
                    synchronized (lock) {
                        if (page >= 0) failed.set(page);
                    }
                    if (m != null && m.callback != null) {
                        final RegionCallback cb = m.callback;
                        post(() -> cb.onResult(null));
                    }
                    post(() -> listener.onError(pg));
                    cancel.set(false);
                }
            }
        } finally {
            OcrEngine.flush(app);
            OcrEngine.Runner r;
            synchronized (lock) {
                r = runner;
                runner = null;
                active = false;
                worker = null;
            }
            if (r != null) r.close();
        }
    }

    private boolean ensureRunner() {
        synchronized (lock) {
            if (runner != null) return true;
        }
        try {
            OcrEngine.Runner r = new OcrEngine.Runner(app, file);
            synchronized (lock) {
                runner = r;
                total = r.pageCount();
            }
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    private int nextPage() {
        if (total < 0) return focus >= 0 ? focus : 0;
        int best = -1;
        long bestCost = Long.MAX_VALUE;
        int from = full ? 0 : Math.max(0, focus - 1);
        int to = full ? total - 1 : Math.min(total - 1, focus + 3);
        for (int p = from; p <= to; p++) {
            if (failed.get(p) || skipped.get(p)) continue;
            if (OcrEngine.has(app, hash, p)) continue;
            long cost = p >= focus ? p - focus : (long) (focus - p) * 3L + 1L;
            if (cost < bestCost) {
                bestCost = cost;
                best = p;
            }
        }
        return best;
    }

    private void runPage(int page) throws Exception {
        OcrEngine.Runner r;
        synchronized (lock) {
            r = runner;
        }
        if (!checked.get(page)) {
            checked.set(page);
            if (r.hasNative(page)) {
                synchronized (lock) {
                    skipped.set(page);
                }
                progress();
                return;
            }
        }
        if (skipped.get(page)) return;
        OcrEngine.Options o = OcrEngine.Options.forDoc(app, hash);
        post(() -> listener.onWork(page));
        OcrEngine.Result res = r.recognize(page, o, cancel);
        if (res.needsModels) {
            synchronized (lock) {
                failed.set(page);
                stopped = true;
            }
            if (!modelsNotified) {
                modelsNotified = true;
                post(() -> listener.onNeedsModels());
            }
            return;
        }
        OcrEngine.put(app, hash, page, res);
        post(() -> listener.onPage(page));
        progress();
    }

    private void runManual(Manual m) throws Exception {
        OcrEngine.Runner r;
        synchronized (lock) {
            r = runner;
        }
        if (m.region != null) {
            OcrEngine.Result res = r.recognizeRegion(m.page, m.region, m.options, cancel);
            final RegionCallback cb = m.callback;
            if (cb != null) post(() -> cb.onResult(res.needsModels ? null : res));
            if (res.needsModels && !modelsNotified) {
                modelsNotified = true;
                post(() -> listener.onNeedsModels());
            }
            return;
        }
        r.resetPlan();
        final int mp = m.page;
        post(() -> listener.onWork(mp));
        OcrEngine.Result res = r.recognize(m.page, m.options, cancel);
        if (res.needsModels) {
            if (!modelsNotified) {
                modelsNotified = true;
                post(() -> listener.onNeedsModels());
            }
            return;
        }
        OcrEngine.put(app, hash, m.page, res);
        synchronized (lock) {
            failed.clear(m.page);
            skipped.clear(m.page);
        }
        post(() -> listener.onPage(m.page));
        progress();
    }

    private void progress() {
        final int done;
        final int tot;
        final boolean f;
        synchronized (lock) {
            tot = total;
            f = full;
            int d = 0;
            for (int p = 0; p < tot; p++) if (skipped.get(p) || failed.get(p) || OcrEngine.has(app, hash, p)) d++;
            done = d;
        }
        post(() -> listener.onProgress(done, tot, f));
    }

    private void post(Runnable r) {
        ui.post(() -> {
            if (!closed) r.run();
        });
    }
}
