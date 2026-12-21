package com.ast2012a.clinicalmaster;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Paint.Cap;
import android.os.Handler;
import android.os.Process;
import android.os.Looper;
import android.os.SystemClock;
import android.util.LruCache;
import android.util.SparseArray;
import android.view.GestureDetector;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;
import android.view.ViewConfiguration;
import androidx.dynamicanimation.animation.FloatValueHolder;
import androidx.dynamicanimation.animation.SpringAnimation;
import androidx.dynamicanimation.animation.SpringForce;
import android.widget.OverScroller;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class PdfPagesView extends View {
    public interface Source {
        Bitmap renderPage(int index, int width, float[] ratioOut);

        Bitmap renderTile(int index, int pageW, int l, int t, int r, int b);
    }

    public interface Listener {
        void onPage(int index);

        void onScrolled(float dy);

        void onTap();

        void onZoom(float zoom);

        void onTouch();
    }

    public interface TextProvider {
        List<PdfTextSource.Word> words(int index);
    }

    public interface SelectionListener {
        void onSelectionChanged(String text, RectF screenBounds);

        void onSelectionMoved(RectF screenBounds);

        void onSelectionDrag(boolean active);
    }

    public interface PageHooks {
        void paint(Canvas c, int page, RectF pageRect);

        boolean onTap(int page, float x, float y);

        boolean toolActive();

        void toolStart(int page, float x, float y);

        void toolMove(float x, float y);

        void toolEnd(boolean commit);
    }

    private static final class PageWords {
        final List<PdfTextSource.Word> list;
        final boolean[] rtl;

        PageWords(List<PdfTextSource.Word> list) {
            this.list = list;
            int n = list.size();
            rtl = new boolean[n];
            int[] strong = new int[n];
            int maxLine = 0;
            for (int i = 0; i < n; i++) {
                strong[i] = strongDir(list.get(i).text);
                maxLine = Math.max(maxLine, list.get(i).line);
            }
            int[] lineScore = new int[maxLine + 1];
            for (int i = 0; i < n; i++) lineScore[list.get(i).line] += strong[i];
            for (int i = 0; i < n; i++) {
                rtl[i] = strong[i] != 0 ? strong[i] > 0 : lineScore[list.get(i).line] > 0;
            }
        }

        private static int strongDir(String t) {
            for (int i = 0; i < t.length(); i++) {
                byte d = Character.getDirectionality(t.charAt(i));
                if (d == Character.DIRECTIONALITY_RIGHT_TO_LEFT || d == Character.DIRECTIONALITY_RIGHT_TO_LEFT_ARABIC) return 1;
                if (d == Character.DIRECTIONALITY_LEFT_TO_RIGHT) return -1;
            }
            return 0;
        }
    }

    private static final class PendingPress {
        final int page;
        final float fx, fy;

        PendingPress(int page, float fx, float fy) {
            this.page = page;
            this.fx = fx;
            this.fy = fy;
        }
    }

    private static final int MAX_BASE_W = 2000;
    private static final int MAX_TILE_DIM = 4096;
    private static final long MAX_TILE_PIXELS = 3_000_000L;
    private static final long WORK_DELAY = 24;
    private static final float FAST_PX_PER_MS = 1.3f;
    private static final float MAX_ZOOM_CAP = 6f;
    private static final float MAX_PAGE_PX = 60000f;
    private static final int DRAG_NONE = 0;
    private static final int DRAG_HANDLE = 1;
    private static final int DRAG_EXTEND = 2;
    private static final int MAX_CACHED_WORD_PAGES = 8;

    private static final class RenderQueue {
        private static final class Job {
            final int index;
            final boolean tile;
            final boolean low;
            final Runnable run;
            final Runnable drop;

            Job(int index, boolean tile, boolean low, Runnable run, Runnable drop) {
                this.index = index;
                this.tile = tile;
                this.low = low;
                this.run = run;
                this.drop = drop;
            }
        }

        private static final int KEEP = 6;
        private final ArrayList<Job> jobs = new ArrayList<>();
        private Thread worker;
        private boolean closed;
        volatile int focus;
        volatile int dir = 1;

        void submit(int index, boolean tile, boolean low, Runnable run, Runnable drop) {
            synchronized (jobs) {
                if (closed) {
                    if (drop != null) drop.run();
                    return;
                }
                jobs.add(new Job(index, tile, low, run, drop));
                if (worker == null) {
                    Thread t = new Thread(this::loop, "pdf-pages");
                    worker = t;
                    t.start();
                }
                jobs.notifyAll();
            }
        }

        void clear() {
            ArrayList<Job> gone;
            synchronized (jobs) {
                gone = new ArrayList<>(jobs);
                jobs.clear();
            }
            for (Job j : gone) if (j.drop != null) j.drop.run();
        }

        void close() {
            ArrayList<Job> gone;
            Thread t;
            synchronized (jobs) {
                closed = true;
                gone = new ArrayList<>(jobs);
                jobs.clear();
                t = worker;
                jobs.notifyAll();
            }
            for (Job j : gone) if (j.drop != null) j.drop.run();
            if (t != null) t.interrupt();
        }

        private int score(Job j) {
            int d = j.index - focus;
            int s = Math.abs(d) * 4;
            if (d != 0 && (d > 0) != (dir > 0)) s += 3;
            if (j.tile) s += 2;
            else if (!j.low) s += 1;
            return s;
        }

        private void loop() {
            try {
                Process.setThreadPriority(Process.THREAD_PRIORITY_DEFAULT);
            } catch (Throwable ignored) {
            }
            while (true) {
                Job pick = null;
                ArrayList<Job> stale = null;
                synchronized (jobs) {
                    while (!closed && jobs.isEmpty()) {
                        try {
                            jobs.wait();
                        } catch (InterruptedException e) {
                            return;
                        }
                    }
                    if (closed) return;
                    int best = Integer.MAX_VALUE;
                    int f = focus;
                    for (int i = jobs.size() - 1; i >= 0; i--) {
                        Job j = jobs.get(i);
                        if (Math.abs(j.index - f) > KEEP) {
                            jobs.remove(i);
                            if (stale == null) stale = new ArrayList<>();
                            stale.add(j);
                            continue;
                        }
                        int sc = score(j);
                        if (sc <= best) {
                            best = sc;
                            pick = j;
                        }
                    }
                    if (pick != null) jobs.remove(pick);
                }
                if (stale != null) for (Job j : stale) if (j.drop != null) j.drop.run();
                if (pick == null) continue;
                try {
                    pick.run.run();
                } catch (Throwable ignored) {
                    if (pick.drop != null) pick.drop.run();
                }
            }
        }
    }

    private static final class Tile {
        Bitmap bmp;
        int pageW, l, t;
    }

    private final Handler ui = new Handler(Looper.getMainLooper());
    private final RenderQueue io = new RenderQueue();
    private final ExecutorService textIo = Executors.newSingleThreadExecutor(r -> new Thread(() -> {
        try {
            Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND);
        } catch (Throwable ignored) {
        }
        r.run();
    }, "pdf-select-text"));
    private final float density;
    private final int margin, gap, padBottom;
    private int padTop;

    private Source source;
    private Listener listener;
    private int count = 0;
    private float[] ratios = new float[0];
    private float[] tops = new float[0];
    private float[] lefts = new float[0];
    private float[] widths = new float[0];
    private float[] heights = new float[0];
    private int[] unitOf = new int[0];
    private int[] unitStart = new int[0];
    private int units = 0;
    private int unit = 0;
    private boolean paged = false;
    private boolean spread = false;
    private boolean rtlPages = false;
    private PdfGeometry geometry = PdfGeometry.identity();
    private PageHooks hooks;
    private int toolPage = -1;
    private float overDrag = 0f;
    private float slide = 0f;
    private SpringAnimation slideAnim;
    private float totalBase = 0f;
    private float defaultRatio = 1.414f;
    private int baseW = 1;

    private float zoom = 1f;
    private float maxZoom = 5f;
    private float scrollX = 0f, scrollY = 0f;
    private volatile int curPage = -1;
    private int pendingPage = -1;
    private volatile boolean destroyed = false;

    private final LruCache<String, Bitmap> cache;
    private final SparseArray<WeakReference<Bitmap>> lastBmp = new SparseArray<>();
    private final HashSet<String> pending = new HashSet<>();
    private final Paint placeholderPaint = new Paint();
    private final LruCache<Integer, Bitmap> thumbs = new LruCache<Integer, Bitmap>(6 * 1024 * 1024) {
        @Override
        protected int sizeOf(Integer key, Bitmap b) {
            return b.getByteCount();
        }
    };
    private final HashSet<String> failed = new HashSet<>();
    private final SparseArray<Tile> tiles = new SparseArray<>();
    private final HashSet<Integer> tilePending = new HashSet<>();
    private volatile int gen = 0;

    private volatile int docGen = 0;

    private final Paint pagePaint = new Paint();
    private final Paint bmpPaint = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final Paint thumbPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF dst = new RectF();
    private final Paint hlOtherPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint hlCurrentPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint selFillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint handlePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint stemPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint markPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF hlTmp = new RectF();
    private SparseArray<List<RectF>> hlOthers, hlCurrent;
    private TextProvider textProvider;
    private SelectionListener selectionListener;
    private final SparseArray<PageWords> wordCache = new SparseArray<>();
    private final HashSet<Integer> wordsPending = new HashSet<>();
    private final List<RectF> selRects = new ArrayList<>();
    private final RectF selUnion = new RectF();
    private final RectF selTmp = new RectF();
    private final float[] handleBuf = new float[8];
    private final int[] screenLoc = new int[2];
    private PageWords selWords;
    private PendingPress pendingPress;
    private String selText;
    private int selPage = -1;
    private int selLo, selHi;
    private int selDrag = DRAG_NONE;
    private int dragFixed;
    private boolean pressArmed = false;
    private boolean touching = false;
    private float downX, downY;
    private final float touchSlop;
    private final float handleRadius, handleStem;
    private Set<Integer> bookmarks;
    private final RectF tdst = new RectF();

    private final ScaleGestureDetector scaleDetector;
    private final GestureDetector gestureDetector;
    private final OverScroller scroller;
    private SpringAnimation zoomAnim;
    private boolean workPosted = false;
    private long lastMoveAt = 0L;
    private float speed = 0f;
    private String[] keyHi = new String[0];
    private String[] keyLo = new String[0];
    private int[] keyHiW = new int[0];
    private int[] keyLoW = new int[0];
    private boolean pinching = false;
    private boolean dragging = false;
    private boolean thumbVisible = false;
    private float lastFx, lastFy;
    private long lastScaleEnd = 0;

    private final Runnable workRunner = () -> {
        workPosted = false;
        doWork();
    };
    private final Runnable longPressRunner = this::onLongPress;
    private final Runnable prefetchRunner = this::prefetchPressedPage;
    private final Runnable hideThumb = () -> {
        if (dragging) return;
        thumbVisible = false;
        invalidate();
    };

    public PdfPagesView(Context c, int cacheBytes) {
        super(c);
        density = c.getResources().getDisplayMetrics().density;
        margin = Math.round(8 * density);
        gap = Math.round(8 * density);
        padBottom = Math.round(100 * density);
        padTop = Math.round(6 * density);
        touchSlop = ViewConfiguration.get(c).getScaledTouchSlop();
        handleRadius = 9 * density;
        handleStem = 6 * density;
        cache = new LruCache<String, Bitmap>(Math.max(1 << 20, cacheBytes)) {
            @Override
            protected int sizeOf(String key, Bitmap b) {
                return b.getByteCount();
            }

            @Override
            protected void entryRemoved(boolean evicted, String key, Bitmap old, Bitmap now) {
                if (old == now) return;
                for (int i = lastBmp.size() - 1; i >= 0; i--) {
                    if (lastBmp.valueAt(i).get() == old) lastBmp.removeAt(i);
                }
                PdfDocs.release(old);
            }
        };
        pagePaint.setColor(Color.WHITE);
        placeholderPaint.setColor(blendPlaceholder(Color.WHITE));
        thumbPaint.setColor(0xB38E8E93);
        hlOtherPaint.setColor(0x66FFD54F);
        hlCurrentPaint.setColor(0xB3FF8A3D);
        int accent = Ui.attr(c, R.attr.cmPrimary);
        selFillPaint.setColor((accent & 0x00FFFFFF) | 0x59000000);
        handlePaint.setColor(accent);
        stemPaint.setColor(accent);
        stemPaint.setStyle(Paint.Style.STROKE);
        stemPaint.setStrokeWidth(2 * density);
        stemPaint.setStrokeCap(Cap.ROUND);
        markPaint.setTextSize(22 * density);
        markPaint.setTextAlign(Paint.Align.RIGHT);
        scroller = new OverScroller(c);
        scroller.setFriction(0.012f);
        setWillNotDraw(false);
        setOverScrollMode(OVER_SCROLL_NEVER);

        scaleDetector = new ScaleGestureDetector(c, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
            @Override
            public boolean onScaleBegin(ScaleGestureDetector d) {
                if (count == 0) return false;
                scroller.forceFinished(true);
                if (zoomAnim != null) zoomAnim.cancel();
                pinching = true;
                lastFx = d.getFocusX();
                lastFy = d.getFocusY();
                return true;
            }

            @Override
            public boolean onScale(ScaleGestureDetector d) {
                float fx = d.getFocusX();
                float fy = d.getFocusY();
                setZoomAround(zoom * d.getScaleFactor(), lastFx, lastFy, fx, fy);
                lastFx = fx;
                lastFy = fy;
                return true;
            }

            @Override
            public void onScaleEnd(ScaleGestureDetector d) {
                pinching = false;
                lastScaleEnd = SystemClock.uptimeMillis();
                scheduleWork();
            }
        });
        scaleDetector.setQuickScaleEnabled(false);

        gestureDetector = new GestureDetector(c, new GestureDetector.SimpleOnGestureListener() {
            @Override
            public boolean onDown(MotionEvent e) {
                scroller.forceFinished(true);
                return true;
            }

            @Override
            public boolean onScroll(MotionEvent e1, MotionEvent e2, float dx, float dy) {
                if (pinching || scaleDetector.isInProgress()) return false;
                if (paged && ((dx > 0 && scrollX >= maxScrollX() - 0.5f) || (dx < 0 && scrollX <= 0.5f))) overDrag += dx;
                scrollByPx(dx, dy);
                return true;
            }

            @Override
            public boolean onFling(MotionEvent e1, MotionEvent e2, float vx, float vy) {
                if (pinching || SystemClock.uptimeMillis() - lastScaleEnd < 150 || count == 0) return false;
                if (paged && Math.abs(vx) > Math.abs(vy) && Math.abs(overDrag) > 0f) return true;
                scroller.fling(Math.round(scrollX), Math.round(scrollY), Math.round(-vx), Math.round(-vy),
                        0, Math.round(maxScrollX()), 0, Math.round(maxScrollY()));
                postInvalidateOnAnimation();
                return true;
            }

            @Override
            public boolean onDoubleTap(MotionEvent e) {
                animateZoom(zoom > 1.3f ? 1f : Math.min(2.5f, maxZoom), e.getX(), e.getY());
                return true;
            }

            @Override
            public boolean onSingleTapConfirmed(MotionEvent e) {
                if (selPage >= 0) {
                    clearSelection();
                    return true;
                }
                if (hooks != null && count > 0) {
                    int page = pageAtPoint(e.getX(), e.getY());
                    float[] o = new float[2];
                    if (original(page, e.getX(), e.getY(), o) && hooks.onTap(page, o[0], o[1])) return true;
                }
                if (listener != null) listener.onTap();
                return true;
            }
        });
        gestureDetector.setIsLongpressEnabled(false);
    }

    public void setListener(Listener l) {
        listener = l;
    }

    public void setHooks(PageHooks h) {
        hooks = h;
    }

    public void configure(PdfGeometry g, boolean pagedMode, boolean twoPages, boolean rtl) {
        geometry = g;
        paged = pagedMode;
        spread = twoPages;
        rtlPages = rtl;
    }

    public void invalidateWords(int page) {
        if (page == selPage) clearSelection();
        wordCache.remove(page);
        wordsPending.remove(page);
        invalidate();
    }

    public void setSource(Source s, int pages, float firstPageRatio) {
        source = s;
        count = Math.max(0, pages);
        defaultRatio = firstPageRatio > 0 ? firstPageRatio : 1.414f;
        ratios = new float[count];
        keyHi = new String[count];
        keyLo = new String[count];
        keyHiW = new int[count];
        keyLoW = new int[count];
        io.clear();
        tops = new float[0];
        unit = 0;
        overDrag = 0f;
        slide = 0f;
        zoom = 1f;
        scrollX = 0f;
        scrollY = 0f;
        docGen++;
        curPage = -1;
        pendingPage = -1;
        hlOthers = null;
        hlCurrent = null;
        clearSelection();
        wordCache.clear();
        wordsPending.clear();
        cache.evictAll();
        thumbs.evictAll();
        lastBmp.clear();
        tiles.clear();
        pending.clear();
        failed.clear();
        tilePending.clear();
        gen++;
        if (getWidth() > 0) relayoutGeometry();
        invalidate();
        scheduleWork();
    }

    public void setRatios(float[] found) {
        if (count == 0 || found == null) return;
        boolean changed = false;
        for (int i = 0; i < count && i < found.length; i++) {
            if (found[i] > 0 && Math.abs(ratios[i] - found[i]) > 0.001f) {
                ratios[i] = found[i];
                changed = true;
            }
        }
        if (changed) relayoutKeepingAnchor();
    }

    private static int blendPlaceholder(int paper) {
        int r = (Color.red(paper) * 90 + 128 * 10) / 100;
        int g = (Color.green(paper) * 90 + 128 * 10) / 100;
        int b = (Color.blue(paper) * 90 + 128 * 10) / 100;
        return Color.rgb(r, g, b);
    }

    private static Bitmap makeThumb(Bitmap src) {
        try {
            int w = 112;
            int h = Math.max(1, Math.round(w * (float) src.getHeight() / Math.max(1, src.getWidth())));
            return Bitmap.createScaledBitmap(src, w, h, true);
        } catch (Throwable t) {
            return null;
        }
    }

    private final java.util.WeakHashMap<Bitmap, Boolean> textPages = new java.util.WeakHashMap<>();
    private ColorMatrixColorFilter pageFilter;
    private ColorMatrixColorFilter mixedFilter;

    /** Plain text page: at least 80% of the sampled pixels are near-white paper. */
    private boolean isTextPage(Bitmap b) {
        Boolean known = textPages.get(b);
        if (known != null) return known;
        int white = 0;
        for (int y = 0; y < 24; y++) {
            for (int x = 0; x < 24; x++) {
                int p = b.getPixel((2 * x + 1) * b.getWidth() / 48, (2 * y + 1) * b.getHeight() / 48);
                if (android.graphics.Color.red(p) > 232 && android.graphics.Color.green(p) > 232
                        && android.graphics.Color.blue(p) > 232) white++;
            }
        }
        boolean text = white >= 461;
        textPages.put(b, text);
        return text;
    }

    public void setMixedFilter(ColorMatrixColorFilter filter) {
        mixedFilter = filter;
        invalidate();
    }

    public void setPaper(int paperColor, ColorMatrixColorFilter filter) {
        pageFilter = filter;
        clearSelection();
        pagePaint.setColor(paperColor);
        placeholderPaint.setColor(blendPlaceholder(paperColor));
        bmpPaint.setColorFilter(filter);
        invalidate();
    }

    public void setTopInset(int px) {
        int v = Math.max(0, px) + Math.round(4 * density);
        if (v == padTop) return;
        padTop = v;
        if (count > 0 && getWidth() > 0) {
            clampScroll();
            invalidate();
        }
    }

    public float getZoom() {
        return zoom;
    }

    public int getCurrentPage() {
        return Math.max(0, curPage);
    }

    public void scrollToPage(int page) {
        if (count == 0) return;
        int p = Math.max(0, Math.min(count - 1, page));
        if (tops.length != count || getWidth() == 0) {
            pendingPage = p;
            return;
        }
        scroller.forceFinished(true);
        if (paged) {
            clearSelection();
            unit = unitOf[p];
            scrollY = 0f;
            scrollX = 0f;
            tiles.clear();
        } else {
            scrollY = tops[p] * zoom;
        }
        clampScroll();
        notifySelectionMoved();
        notifyPage();
        showThumb();
        invalidate();
        scheduleWork();
    }

    public void animateZoom(float target, final float fx, final float fy) {
        if (count == 0) return;
        final float to = clamp(target, 1f, maxZoom);
        if (zoomAnim != null) zoomAnim.cancel();
        if (Math.abs(to - zoom) < 0.005f) return;
        scroller.forceFinished(true);
        final SpringAnimation sa = new SpringAnimation(new FloatValueHolder(zoom));
        sa.setSpring(new SpringForce(to)
                .setStiffness(420f)
                .setDampingRatio(0.92f));
        sa.setMinimumVisibleChange(0.002f);
        sa.addUpdateListener((anim, value, velocity) -> setZoomAround(value, fx, fy, fx, fy));
        sa.addEndListener((anim, canceled, value, velocity) -> {
            if (zoomAnim == anim) zoomAnim = null;
            if (!canceled) setZoomAround(to, fx, fy, fx, fy);
            scheduleWork();
        });
        zoomAnim = sa;
        sa.start();
    }

    public void setSearchHighlights(SparseArray<List<RectF>> others, SparseArray<List<RectF>> current) {
        hlOthers = others;
        hlCurrent = current;
        invalidate();
    }

    public void setTextProvider(TextProvider p) {
        textProvider = p;
    }

    public void setSelectionListener(SelectionListener l) {
        selectionListener = l;
    }

    public boolean hasSelection() {
        return selPage >= 0;
    }

    public void clearSelection() {
        pendingPress = null;
        boolean wasDragging = selDrag != DRAG_NONE;
        selDrag = DRAG_NONE;
        if (selPage < 0) {
            if (wasDragging && selectionListener != null) selectionListener.onSelectionDrag(false);
            return;
        }
        selPage = -1;
        selWords = null;
        selText = null;
        selRects.clear();
        invalidate();
        if (wasDragging && selectionListener != null) selectionListener.onSelectionDrag(false);
        if (selectionListener != null) selectionListener.onSelectionChanged(null, null);
    }

    public void setBookmarks(Set<Integer> pages, int color) {
        bookmarks = pages;
        markPaint.setColor(color);
        invalidate();
    }

    public float getMaxZoom() {
        return maxZoom;
    }

    public void zoomStep(float delta) {
        animateZoom(zoom + delta, getWidth() / 2f, getHeight() / 2f);
    }

    public void revealRect(int page, RectF original) {
        if (count == 0) return;
        int p = Math.max(0, Math.min(count - 1, page));
        if (tops.length != count || getWidth() == 0) {
            pendingPage = p;
            return;
        }
        RectF r = geometry.toView(original);
        if (paged) unit = unitOf[p];
        scroller.forceFinished(true);
        scrollY = padTop + (tops[p] + r.centerY() * heights[p]) * zoom - getHeight() * 0.33f;
        if (zoom > 1.02f) scrollX = (margin + lefts[p] + r.centerX() * widths[p]) * zoom - getWidth() / 2f;
        clampScroll();
        notifySelectionMoved();
        notifyPage();
        showThumb();
        invalidate();
        scheduleWork();
    }

    private void drawHighlights(Canvas c, int page, RectF pr) {
        List<RectF> o = hlOthers == null ? null : hlOthers.get(page);
        List<RectF> cur = hlCurrent == null ? null : hlCurrent.get(page);
        float w = pr.width();
        float h = pr.height();
        float pad = Math.max(1.5f, w * 0.002f);
        if (hooks != null) hooks.paint(c, page, pr);
        if (o != null) for (RectF r : o) drawHl(c, geometry.toView(r), pr, w, h, pad, hlOtherPaint);
        if (cur != null) for (RectF r : cur) drawHl(c, geometry.toView(r), pr, w, h, pad, hlCurrentPaint);
        if (page == selPage) for (RectF r : selRects) drawHl(c, r, pr, w, h, 0f, selFillPaint);
        if (bookmarks != null && bookmarks.contains(page)) {
            c.drawText("\u2605", pr.right - 8 * density, pr.top + 26 * density, markPaint);
        }
    }

    private void drawHl(Canvas c, RectF r, RectF pr, float w, float h, float pad, Paint p) {
        hlTmp.set(pr.left + r.left * w - pad, pr.top + r.top * h - pad, pr.left + r.right * w + pad, pr.top + r.bottom * h + pad);
        c.drawRoundRect(hlTmp, 4f, 4f, p);
    }

    public void trimMemory(boolean hard) {
        if (hard) {
            cache.evictAll();
            tiles.clear();
            tilePending.clear();
            gen++;
        } else {
            cache.trimToSize(cache.maxSize() / 2);
        }
        wordCache.clear();
        invalidate();
        scheduleWork();
    }

    public void destroy() {
        destroyed = true;
        if (zoomAnim != null) zoomAnim.cancel();
        if (slideAnim != null) slideAnim.cancel();
        ui.removeCallbacksAndMessages(null);
        cache.evictAll();
        thumbs.evictAll();
        io.close();
        textIo.shutdownNow();
    }

    private float ratioOf(int i) {
        return ratios[i] > 0 ? ratios[i] : defaultRatio;
    }

    private float contentH() {
        float h = totalBase;
        if (paged && units > 0 && unit < units) {
            h = 0f;
            for (int i = unitStart[unit]; i < unitStart[unit + 1]; i++) h = Math.max(h, tops[i] + heights[i]);
        }
        return padTop + h * zoom + padBottom;
    }

    private float maxScrollX() {
        return Math.max(0f, getWidth() * zoom - getWidth());
    }

    private float maxScrollY() {
        return Math.max(0f, contentH() - getHeight());
    }

    private static float clamp(float v, float lo, float hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    private void clampScroll() {
        scrollX = clamp(scrollX, 0f, maxScrollX());
        scrollY = clamp(scrollY, 0f, maxScrollY());
    }

    private void relayoutGeometry() {
        baseW = Math.max(1, getWidth() - 2 * margin);
        if (tops.length != count) {
            tops = new float[count];
            lefts = new float[count];
            widths = new float[count];
            heights = new float[count];
            unitOf = new int[count];
        }
        int per = spread ? 2 : 1;
        units = (count + per - 1) / per;
        unitStart = new int[units + 1];
        float y = 0f;
        float avail = Math.max(1f, getHeight() - padTop - padBottom);
        for (int u = 0; u < units; u++) {
            int first = u * per;
            int end = Math.min(count, first + per);
            unitStart[u] = first;
            float row = 0f;
            for (int i = first; i < end; i++) {
                widths[i] = spread ? (baseW - gap) / 2f : baseW;
                heights[i] = widths[i] * ratioOf(i);
                int slot = i - first;
                if (spread && rtlPages) slot = 1 - slot;
                lefts[i] = slot * (widths[i] + gap);
                unitOf[i] = u;
                row = Math.max(row, heights[i]);
            }
            for (int i = first; i < end; i++) tops[i] = paged ? Math.max(0f, (avail - row) / 2f) : y;
            y += row + gap;
        }
        unitStart[units] = count;
        totalBase = Math.max(0f, y - gap);
        if (unit >= units) unit = Math.max(0, units - 1);
        maxZoom = Math.max(2f, Math.min(MAX_ZOOM_CAP, MAX_PAGE_PX / Math.max(1f, baseW * Math.max(1f, defaultRatio))));
        if (zoom > maxZoom) zoom = maxZoom;
    }

    private int pageAtY(float y) {
        if (count == 0 || tops.length != count) return 0;
        if (paged) return unitStart[unit];
        float by = (y - padTop) / zoom;
        int lo = 0, hi = units - 1;
        while (lo < hi) {
            int mid = (lo + hi + 1) >>> 1;
            if (tops[unitStart[mid]] <= by) lo = mid;
            else hi = mid - 1;
        }
        return unitStart[lo];
    }

    private int lastPageAtY(float y) {
        int p = pageAtY(y);
        return count == 0 || tops.length != count ? 0 : unitStart[unitOf[p] + 1] - 1;
    }

    private int pageAtPoint(float x, float y) {
        if (count == 0 || tops.length != count) return 0;
        int first = pageAtY(scrollY + y);
        int end = unitStart[unitOf[first] + 1];
        for (int i = first; i < end; i++) {
            if (x >= pageLeft(i) && x <= pageLeft(i) + widths[i] * zoom) return i;
        }
        return first;
    }

    private boolean original(int page, float x, float y, float[] out) {
        if (tops.length != count || page < 0 || page >= count) return false;
        float a = (x - pageLeft(page)) / Math.max(1f, widths[page] * zoom);
        float b = (y - pageTopPx(page)) / Math.max(1f, heights[page] * zoom);
        if (a < 0f || a > 1f || b < 0f || b > 1f) return false;
        geometry.toOriginal(a, b, out);
        return true;
    }

    private float fracIn(int page, float y) {
        return ((y - padTop) / zoom - tops[page]) / Math.max(1f, heights[page]);
    }

    private void relayoutKeepingAnchor() {
        if (count == 0 || getWidth() == 0 || tops.length != count) {
            return;
        }
        int ap = pageAtY(scrollY);
        float af = fracIn(ap, scrollY);
        relayoutGeometry();
        if (!paged) scrollY = padTop + (tops[ap] + af * heights[ap]) * zoom;
        clampScroll();
        notifySelectionMoved();
        invalidate();
        scheduleWork();
    }

    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) {
        super.onSizeChanged(w, h, ow, oh);
        if (count == 0 || w <= 0) return;
        boolean widthChanged = ow > 0 && w != ow && tops.length == count;
        if (w != ow) clearSelection();
        int ap = 0;
        float af = 0f, xf = 0.5f;
        if (widthChanged) {
            ap = pageAtY(scrollY);
            af = fracIn(ap, scrollY);
            xf = (scrollX + ow / 2f) / Math.max(1f, ow * zoom);
        }
        relayoutGeometry();
        if (widthChanged) {
            scrollY = paged ? 0f : padTop + (tops[ap] + af * heights[ap]) * zoom;
            scrollX = xf * w * zoom - w / 2f;
            gen++;
            tiles.clear();
            tilePending.clear();
        }
        if (pendingPage >= 0) {
            int p = pendingPage;
            pendingPage = -1;
            p = Math.min(count - 1, p);
            if (paged) unit = unitOf[p];
            scrollY = paged ? 0f : tops[p] * zoom;
        }
        clampScroll();
        notifySelectionMoved();
        notifyPage();
        invalidate();
        scheduleWork();
    }

    private void setZoomAround(float newZoom, float oldFx, float oldFy, float newFx, float newFy) {
        if (count == 0 || getWidth() == 0) return;
        float nz = clamp(newZoom, 1f, maxZoom);
        if (Math.abs(nz - zoom) > 0.0005f) clearSelection();
        float bx = (scrollX + oldFx) / zoom;
        float by = (scrollY + oldFy - padTop) / zoom;
        zoom = nz;
        scrollX = bx * zoom - newFx;
        scrollY = by * zoom + padTop - newFy;
        clampScroll();
        notifySelectionMoved();
        notifyPage();
        showThumb();
        if (listener != null) listener.onZoom(zoom);
        invalidate();
        scheduleWork();
    }

    private void trackSpeed(float dy) {
        long now = SystemClock.uptimeMillis();
        long dt = Math.max(1L, Math.min(100L, now - lastMoveAt));
        float inst = Math.abs(dy) / dt;
        speed = speed * 0.55f + inst * 0.45f;
        lastMoveAt = now;
        if (dy > 0.5f) io.dir = 1;
        else if (dy < -0.5f) io.dir = -1;
    }

    private boolean isFast() {
        return SystemClock.uptimeMillis() - lastMoveAt < 140L && speed > FAST_PX_PER_MS;
    }

    private void scrollByPx(float dx, float dy) {
        float oy = scrollY;
        scrollX += dx;
        scrollY += dy;
        clampScroll();
        float applied = scrollY - oy;
        trackSpeed(applied);
        if (listener != null && applied != 0f) listener.onScrolled(applied);
        if (applied != 0f || dx != 0f) notifySelectionMoved();
        notifyPage();
        showThumb();
        invalidate();
        scheduleWork();
    }

    @Override
    public void computeScroll() {
        if (scroller.computeScrollOffset()) {
            float oy = scrollY;
            scrollX = scroller.getCurrX();
            scrollY = scroller.getCurrY();
            clampScroll();
            float applied = scrollY - oy;
            trackSpeed(applied);
            scheduleWork();
            if (listener != null && applied != 0f) listener.onScrolled(applied);
            notifySelectionMoved();
            notifyPage();
            showThumb();
            postInvalidateOnAnimation();
            if (scroller.isFinished()) scheduleWork();
        }
    }

    private void notifyPage() {
        if (count == 0 || tops.length != count) return;
        int p = pageAtY(scrollY + padTop + 8 * density);
        if (paged) p = unitStart[unit];
        io.focus = p;
        if (p != curPage) {
            curPage = p;
            if (listener != null) listener.onPage(p);
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent ev) {
        int a = ev.getActionMasked();
        if (listener != null && (a == MotionEvent.ACTION_DOWN || a == MotionEvent.ACTION_UP)) listener.onTouch();
        if (handleTool(ev)) return true;
        if (!paged && handleThumb(ev)) return true;
        if (handleSelectionTouch(ev)) return true;
        if (a == MotionEvent.ACTION_DOWN) overDrag = 0f;
        scaleDetector.onTouchEvent(ev);
        gestureDetector.onTouchEvent(ev);
        if (a == MotionEvent.ACTION_UP && paged && Math.abs(overDrag) > getWidth() / 6f) {
            turn((overDrag > 0) != rtlPages ? 1 : -1);
            overDrag = 0f;
        }
        return true;
    }

    private void turn(int direction) {
        int next = unit + direction;
        if (next < 0 || next >= units || pinching) return;
        zoom = 1f;
        scrollToPage(unitStart[next]);
        if (listener != null) listener.onZoom(zoom);
        if (slideAnim != null) slideAnim.cancel();
        if (!Motion.animationsEnabled(getContext())) return;
        float from = getWidth() * (rtlPages ? -direction : direction);
        final SpringAnimation sa = new SpringAnimation(new FloatValueHolder(from));
        sa.setSpring(new SpringForce(0f).setStiffness(380f).setDampingRatio(0.88f));
        sa.setMinimumVisibleChange(0.5f);
        sa.addUpdateListener((anim, value, velocity) -> {
            slide = value;
            invalidate();
        });
        sa.addEndListener((anim, canceled, value, velocity) -> {
            if (slideAnim == anim) slideAnim = null;
            slide = 0f;
            invalidate();
        });
        slideAnim = sa;
        sa.start();
    }

    private boolean handleTool(MotionEvent ev) {
        if (hooks == null || !hooks.toolActive() || count == 0 || tops.length != count) return false;
        float[] o = new float[2];
        int a = ev.getActionMasked();
        scaleDetector.onTouchEvent(ev);
        if (a == MotionEvent.ACTION_DOWN) {
            scroller.forceFinished(true);
            int page = pageAtPoint(ev.getX(), ev.getY());
            if (original(page, ev.getX(), ev.getY(), o)) {
                toolPage = page;
                hooks.toolStart(page, o[0], o[1]);
            }
        } else if (a == MotionEvent.ACTION_POINTER_DOWN) {
            if (toolPage >= 0) hooks.toolEnd(false);
            toolPage = -1;
        } else if (a == MotionEvent.ACTION_MOVE) {
            if (toolPage >= 0 && original(toolPage, ev.getX(), ev.getY(), o)) {
                hooks.toolMove(o[0], o[1]);
                invalidate();
            }
        } else if (a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL) {
            if (toolPage >= 0) hooks.toolEnd(a == MotionEvent.ACTION_UP);
            toolPage = -1;
            invalidate();
        }
        return true;
    }

    private boolean handleSelectionTouch(MotionEvent ev) {
        float x = ev.getX();
        float y = ev.getY();
        switch (ev.getActionMasked()) {
            case MotionEvent.ACTION_DOWN: {
                touching = true;
                cancelPress();
                downX = x;
                downY = y;
                if (selPage >= 0) {
                    int h = hitHandle(x, y);
                    if (h != 0) {
                        dragFixed = h == 1 ? selHi : selLo;
                        selDrag = DRAG_HANDLE;
                        scroller.forceFinished(true);
                        if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(true);
                        if (selectionListener != null) selectionListener.onSelectionDrag(true);
                        return true;
                    }
                }
                if (count > 0 && textProvider != null) {
                    pressArmed = true;
                    ui.postDelayed(prefetchRunner, 160);
                    ui.postDelayed(longPressRunner, ViewConfiguration.getLongPressTimeout());
                }
                return false;
            }
            case MotionEvent.ACTION_POINTER_DOWN:
                cancelPress();
                return selDrag != DRAG_NONE;
            case MotionEvent.ACTION_MOVE: {
                if (selDrag != DRAG_NONE) {
                    dragSelectionTo(x, y);
                    return true;
                }
                if (pressArmed || pendingPress != null) {
                    float dx = x - downX;
                    float dy = y - downY;
                    if (dx * dx + dy * dy > touchSlop * touchSlop) {
                        cancelPress();
                        pendingPress = null;
                    }
                }
                return false;
            }
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL: {
                touching = false;
                cancelPress();
                if (selDrag != DRAG_NONE) {
                    selDrag = DRAG_NONE;
                    if (selectionListener != null) selectionListener.onSelectionDrag(false);
                    notifySelectionMoved();
                    return true;
                }
                return false;
            }
            default:
                return selDrag != DRAG_NONE;
        }
    }

    private void cancelPress() {
        pressArmed = false;
        ui.removeCallbacks(longPressRunner);
        ui.removeCallbacks(prefetchRunner);
    }

    private void prefetchPressedPage() {
        if (!pressArmed || count == 0 || tops.length != count) return;
        requestWords(pageAtPoint(downX, downY));
    }

    private void onLongPress() {
        pressArmed = false;
        if (count == 0 || tops.length != count || textProvider == null) return;
        if (pinching || dragging || scaleDetector.isInProgress() || selDrag != DRAG_NONE) return;
        int page = pageAtPoint(downX, downY);
        float w = widths[page] * zoom;
        float h = heights[page] * zoom;
        float fx = (downX - pageLeft(page)) / Math.max(1f, w);
        float fy = (downY - pageTopPx(page)) / Math.max(1f, h);
        PendingPress pp = new PendingPress(page, fx, fy);
        if (wordCache.get(page) == null) {
            pendingPress = pp;
            requestWords(page);
            return;
        }
        beginSelection(pp);
    }

    private void beginSelection(PendingPress pp) {
        pendingPress = null;
        PageWords pw = wordCache.get(pp.page);
        if (pw == null || pw.list.isEmpty() || tops.length != count) return;
        float x = pageLeft(pp.page) + pp.fx * widths[pp.page] * zoom;
        float y = pageTopPx(pp.page) + pp.fy * heights[pp.page] * zoom;
        int idx = nearestWord(pw, pp.page, x, y, 48 * density);
        if (idx < 0) return;
        cancelGestures();
        selPage = pp.page;
        selWords = pw;
        dragFixed = idx;
        rebuildSelection(idx, idx);
        if (touching) {
            selDrag = DRAG_EXTEND;
            scroller.forceFinished(true);
            if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(true);
            if (selectionListener != null) selectionListener.onSelectionDrag(true);
        }
        try {
            performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
        } catch (Throwable ignored) {
        }
    }

    private void cancelGestures() {
        long now = SystemClock.uptimeMillis();
        MotionEvent cancel = MotionEvent.obtain(now, now, MotionEvent.ACTION_CANCEL, downX, downY, 0);
        try {
            gestureDetector.onTouchEvent(cancel);
        } finally {
            cancel.recycle();
        }
    }

    private void dragSelectionTo(float x, float y) {
        if (selPage < 0 || selWords == null || tops.length != count) return;
        float lift = selDrag == DRAG_HANDLE ? handleRadius * 2f + handleStem : 0f;
        int idx = nearestWord(selWords, selPage, x, y - lift, Float.MAX_VALUE);
        if (idx >= 0) {
            int lo = Math.min(dragFixed, idx);
            int hi = Math.max(dragFixed, idx);
            if (lo != selLo || hi != selHi) {
                rebuildSelection(lo, hi);
                try {
                    performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                } catch (Throwable ignored) {
                }
            }
        }
        float edge = 56 * density;
        float step = 14 * density;
        if (y < padTop + edge) scrollByPx(0f, -step);
        else if (y > getHeight() - edge) scrollByPx(0f, step);
    }

    private float pageLeft(int page) {
        return (margin + lefts[page]) * zoom - scrollX + slide;
    }

    private float pageTopPx(int page) {
        return padTop + tops[page] * zoom - scrollY;
    }

    private void wordRect(int page, RectF box, RectF out) {
        float l = pageLeft(page);
        float t = pageTopPx(page);
        float w = widths[page] * zoom;
        float h = heights[page] * zoom;
        out.set(l + box.left * w, t + box.top * h, l + box.right * w, t + box.bottom * h);
    }

    private int nearestWord(PageWords pw, int page, float x, float y, float maxDist) {
        int best = -1;
        float bestD = Float.MAX_VALUE;
        List<PdfTextSource.Word> list = pw.list;
        for (int i = 0; i < list.size(); i++) {
            wordRect(page, list.get(i).box, selTmp);
            float dx = Math.max(Math.max(selTmp.left - x, x - selTmp.right), 0f);
            float dy = Math.max(Math.max(selTmp.top - y, y - selTmp.bottom), 0f);
            float d = (float) Math.sqrt(dx * dx + dy * dy);
            if (d < bestD) {
                bestD = d;
                best = i;
            }
        }
        return bestD <= maxDist ? best : -1;
    }

    private void rebuildSelection(int lo, int hi) {
        selLo = lo;
        selHi = hi;
        List<PdfTextSource.Word> list = selWords.list;
        selRects.clear();
        StringBuilder sb = new StringBuilder();
        for (int i = lo; i <= hi; i++) {
            PdfTextSource.Word cur = list.get(i);
            if (i > lo) {
                PdfTextSource.Word prev = list.get(i - 1);
                sb.append(' ');
                if (prev.line == cur.line) {
                    RectF a = prev.box;
                    RectF b = cur.box;
                    float gl = -1f;
                    float gr = -1f;
                    if (b.left >= a.right) {
                        gl = a.right;
                        gr = b.left;
                    } else if (a.left >= b.right) {
                        gl = b.right;
                        gr = a.left;
                    }
                    if (gr > gl && gr - gl < 0.03f) {
                        selRects.add(new RectF(gl, Math.min(a.top, b.top), gr, Math.max(a.bottom, b.bottom)));
                    }
                }
            }
            sb.append(cur.text);
            selRects.add(new RectF(cur.box));
            if (i == lo) selUnion.set(cur.box);
            else selUnion.union(cur.box);
        }
        selText = sb.toString();
        invalidate();
        if (selectionListener != null) selectionListener.onSelectionChanged(selText, selectionScreenBounds());
    }

    private RectF selectionScreenBounds() {
        if (selPage < 0 || tops.length != count) return null;
        RectF r = new RectF();
        wordRect(selPage, selUnion, r);
        getLocationOnScreen(screenLoc);
        r.offset(screenLoc[0], screenLoc[1]);
        return r;
    }

    private void notifySelectionMoved() {
        if (selPage < 0 || selectionListener == null) return;
        RectF b = selectionScreenBounds();
        if (b != null) selectionListener.onSelectionMoved(b);
    }

    private void computeHandles(float[] o) {
        List<PdfTextSource.Word> list = selWords.list;
        PdfTextSource.Word a = list.get(selLo);
        PdfTextSource.Word b = list.get(selHi);
        wordRect(selPage, a.box, selTmp);
        o[0] = selWords.rtl[selLo] ? selTmp.right : selTmp.left;
        o[1] = selTmp.bottom;
        wordRect(selPage, b.box, selTmp);
        o[2] = selWords.rtl[selHi] ? selTmp.left : selTmp.right;
        o[3] = selTmp.bottom;
        o[4] = o[0];
        o[5] = o[1] + handleStem + handleRadius;
        o[6] = o[2];
        o[7] = o[3] + handleStem + handleRadius;
    }

    private int hitHandle(float x, float y) {
        if (selPage < 0 || selWords == null || tops.length != count) return 0;
        computeHandles(handleBuf);
        float reach = 28 * density;
        float ds = dist(x, y, handleBuf[4], handleBuf[5]);
        float de = dist(x, y, handleBuf[6], handleBuf[7]);
        if (de <= reach && de <= ds) return 2;
        if (ds <= reach) return 1;
        return 0;
    }

    private static float dist(float x0, float y0, float x1, float y1) {
        float dx = x1 - x0;
        float dy = y1 - y0;
        return (float) Math.sqrt(dx * dx + dy * dy);
    }

    private void drawHandles(Canvas c) {
        computeHandles(handleBuf);
        c.drawLine(handleBuf[0], handleBuf[1], handleBuf[4], handleBuf[5], stemPaint);
        c.drawCircle(handleBuf[4], handleBuf[5], handleRadius, handlePaint);
        c.drawLine(handleBuf[2], handleBuf[3], handleBuf[6], handleBuf[7], stemPaint);
        c.drawCircle(handleBuf[6], handleBuf[7], handleRadius, handlePaint);
    }

    private void requestWords(final int page) {
        final TextProvider tp = textProvider;
        if (destroyed || tp == null || page < 0 || page >= count) return;
        if (wordCache.get(page) != null || !wordsPending.add(page)) return;
        final int g0 = docGen;
        textIo.execute(() -> {
            List<PdfTextSource.Word> got = null;
            if (!destroyed && g0 == docGen) {
                try {
                    got = tp.words(page);
                } catch (Throwable ignored) {
                    got = null;
                }
            }
            final List<PdfTextSource.Word> fw = new ArrayList<>();
            if (got != null) {
                for (PdfTextSource.Word w : got) fw.add(new PdfTextSource.Word(w.text, geometry.toView(w.box), w.line, w.conf));
            }
            ui.post(() -> {
                wordsPending.remove(page);
                if (destroyed || g0 != docGen) return;
                wordCache.put(page, new PageWords(fw));
                trimWordCache(page);
                PendingPress pp = pendingPress;
                if (pp != null && pp.page == page) beginSelection(pp);
            });
        });
    }

    private void trimWordCache(int keep) {
        while (wordCache.size() > MAX_CACHED_WORD_PAGES) {
            int far = -1;
            int farD = -1;
            for (int i = 0; i < wordCache.size(); i++) {
                int k = wordCache.keyAt(i);
                int d = Math.abs(k - keep);
                if (d > farD) {
                    farD = d;
                    far = k;
                }
            }
            if (far < 0) return;
            wordCache.remove(far);
        }
    }

    private float thumbTop() {
        return 76 * density;
    }

    private float thumbBottom() {
        return getHeight() - 96 * density;
    }

    private float thumbH() {
        return 52 * density;
    }

    private float thumbY() {
        float maxY = maxScrollY();
        float track = thumbBottom() - thumbTop() - thumbH();
        if (maxY <= 0f || track <= 0f) return thumbTop();
        return thumbTop() + clamp(scrollY / maxY, 0f, 1f) * track;
    }

    private boolean handleThumb(MotionEvent ev) {
        switch (ev.getActionMasked()) {
            case MotionEvent.ACTION_DOWN: {
                if (!thumbVisible || count == 0 || ev.getX() < getWidth() - 40 * density) return false;
                float ty = thumbY();
                if (ev.getY() < ty - 16 * density || ev.getY() > ty + thumbH() + 16 * density) return false;
                dragging = true;
                scroller.forceFinished(true);
                if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(true);
                invalidate();
                return true;
            }
            case MotionEvent.ACTION_MOVE: {
                if (!dragging) return false;
                float track = thumbBottom() - thumbTop() - thumbH();
                if (track > 0f) {
                    float f = clamp((ev.getY() - thumbTop() - thumbH() / 2f) / track, 0f, 1f);
                    float oy = scrollY;
                    scrollY = f * maxScrollY();
                    if (listener != null && scrollY != oy) listener.onScrolled(scrollY - oy);
                    notifySelectionMoved();
                    notifyPage();
                    showThumb();
                    invalidate();
                    scheduleWork();
                }
                return true;
            }
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL: {
                if (!dragging) return false;
                dragging = false;
                showThumb();
                scheduleWork();
                return true;
            }
            default:
                return dragging;
        }
    }

    private void showThumb() {
        thumbVisible = true;
        ui.removeCallbacks(hideThumb);
        ui.postDelayed(hideThumb, 1100);
    }

    private String keyOf(int page, boolean low) {
        int w = baseWidth(page, low);
        String[] arr = low ? keyLo : keyHi;
        int[] ws = low ? keyLoW : keyHiW;
        if (page < 0 || page >= arr.length) return page + "@" + w;
        if (arr[page] == null || ws[page] != w) {
            arr[page] = page + "@" + w;
            ws[page] = w;
        }
        return arr[page];
    }

    private int baseWidth(int page, boolean low) {
        int w = Math.max(1, Math.min(Math.round(widths[page]), MAX_BASE_W));
        return low ? Math.max(1, w / 2) : w;
    }

    @Override
    protected void onDraw(Canvas c) {
        super.onDraw(c);
        if (count == 0 || tops.length != count || getWidth() == 0) return;
        int first = pageAtY(scrollY);
        int last = lastPageAtY(scrollY + getHeight());
        for (int i = first; i <= last && i < count; i++) {
            float left = pageLeft(i);
            float top = pageTopPx(i);
            float pageWpx = widths[i] * zoom;
            dst.set(left, top, left + pageWpx, top + heights[i] * zoom);
            Bitmap b = cache.get(keyOf(i, false));
            boolean sharp = b != null;
            if (b == null) {
                b = cache.get(keyOf(i, true));
                if (b == null) {
                    WeakReference<Bitmap> w = lastBmp.get(i);
                    b = w == null ? null : w.get();
                }
                if (b == null || b.isRecycled()) b = thumbs.get(i);
                requestBase(i, b == null || isFast());
            }
            boolean haveBmp = b != null && !b.isRecycled();
            c.drawRect(dst, haveBmp ? pagePaint : placeholderPaint);
            boolean mixed = haveBmp && mixedFilter != null && !isTextPage(b);
            bmpPaint.setColorFilter(mixed ? mixedFilter : pageFilter);
            if (haveBmp) c.drawBitmap(b, null, dst, bmpPaint);
            Tile t = tiles.get(i);
            if (t != null && t.bmp != null && !t.bmp.isRecycled() && t.pageW > 0) {
                float k = pageWpx / t.pageW;
                tdst.set(left + t.l * k, top + t.t * k,
                        left + (t.l + t.bmp.getWidth()) * k, top + (t.t + t.bmp.getHeight()) * k);
                c.drawBitmap(t.bmp, null, tdst, bmpPaint);
            }
            drawHighlights(c, i, dst);
        }
        if (selPage >= 0 && selWords != null) drawHandles(c);
        if (!paged && thumbVisible && maxScrollY() > 0f) {
            float w = (dragging ? 8 : 5) * density;
            float x = getWidth() - 4 * density;
            float y = thumbY();
            c.drawRoundRect(x - w, y, x, y + thumbH(), w, w, thumbPaint);
        }
    }

    private void scheduleWork() {
        if (destroyed || workPosted) return;
        workPosted = true;
        ui.postDelayed(workRunner, WORK_DELAY);
    }

    private boolean busy() {
        return pinching || dragging || zoomAnim != null || !scroller.isFinished();
    }

    private void doWork() {
        if (destroyed || count == 0 || tops.length != count || getWidth() == 0 || source == null) return;
        int first = pageAtY(scrollY);
        int last = Math.min(count - 1, lastPageAtY(scrollY + getHeight()));
        boolean fast = isFast();
        for (int i = first; i <= last; i++) requestBase(i, fast);
        int step = spread ? 2 : 1;
        boolean forward = io.dir >= 0;
        for (int d = 1; d <= step; d++) {
            if (forward) {
                requestBase(last + d, fast);
                if (d == 1) requestBase(first - d, true);
            } else {
                requestBase(first - d, fast);
                if (d == 1) requestBase(last + d, true);
            }
        }
        for (int d = step + 1; d <= step + 3; d++) {
            requestBase(forward ? last + d : first - d, true);
        }
        if (busy()) {
            workPosted = true;
            ui.postDelayed(workRunner, WORK_DELAY * 2);
            return;
        }
        if (fast) {
            workPosted = true;
            ui.postDelayed(workRunner, WORK_DELAY * 3);
            return;
        }
        for (int i = first; i <= last; i++) requestBase(i, false);
        requestTiles(first, last);
    }

    private void requestBase(final int index, boolean low) {
        if (destroyed || source == null || index < 0 || index >= count || tops.length != count || baseW <= 1) return;
        final int bw = baseWidth(index, low);
        final String key = keyOf(index, low);
        if (failed.contains(key) || cache.get(key) != null || !pending.add(key)) return;
        if (low && cache.get(keyOf(index, false)) != null) {
            pending.remove(key);
            return;
        }
        final boolean lowRes = low;
        final int g0 = docGen;
        io.submit(index, false, low, () -> {
            Bitmap b = null;
            float[] ratio = new float[1];
            if (!destroyed && g0 == docGen) {
                try {
                    b = source.renderPage(index, bw, ratio);
                    if (b != null) b.prepareToDraw();
                } catch (Throwable ignored) {
                    b = null;
                }
            }
            final Bitmap fb = b;
            final Bitmap th = (b != null && !lowRes) ? makeThumb(b) : null;
            final float fr = ratio[0];
            ui.post(() -> {
                if (destroyed || g0 != docGen) return;
                pending.remove(key);
                if (fb != null) {
                    lastBmp.put(index, new WeakReference<>(fb));
                    if (th != null) thumbs.put(index, th);
                    cache.put(key, fb);
                    if (fr > 0 && index < ratios.length && Math.abs(ratios[index] - fr) > 0.001f) {
                        ratios[index] = fr;
                        relayoutKeepingAnchor();
                    }
                } else {
                    failed.add(key);
                }
                invalidate();
            });
        }, () -> ui.post(() -> {
            if (g0 == docGen) pending.remove(key);
        }));
    }

    private void requestTiles(int first, int last) {
        for (int i = tiles.size() - 1; i >= 0; i--) {
            int k = tiles.keyAt(i);
            if (k < first || k > last) tiles.removeAt(i);
        }
        if (widths[first] * zoom <= baseWidth(first, false) * 1.1f) {
            if (tiles.size() > 0) {
                tiles.clear();
                invalidate();
            }
            return;
        }
        for (int i = first; i <= last && i < count; i++) {
            if (tilePending.contains(i)) continue;
            final float pageWpx = widths[i] * zoom;
            final int pw = Math.round(pageWpx);
            float left = pageLeft(i);
            float top = pageTopPx(i);
            float h = heights[i] * zoom;
            float vl = Math.max(0f, -left);
            float vt = Math.max(0f, -top);
            float vr = Math.min(pageWpx, getWidth() - left);
            float vb = Math.min(h, getHeight() - top);
            if (vr <= vl || vb <= vt) continue;
            Tile have = tiles.get(i);
            if (have != null && have.bmp != null && Math.abs(have.pageW - pw) <= 1
                    && have.l <= vl + 1 && have.t <= vt + 1
                    && have.l + have.bmp.getWidth() >= vr - 1 && have.t + have.bmp.getHeight() >= vb - 1) {
                continue;
            }
            float padX = (vr - vl) * 0.15f;
            float padY = (vb - vt) * 0.15f;
            int ph = Math.round(h);
            int l = 0, t = 0, r = 0, b = 0;
            for (int k = 0; k < 7; k++) {
                l = Math.max(0, Math.round(vl - padX));
                t = Math.max(0, Math.round(vt - padY));
                r = Math.min(pw, Math.round(vr + padX));
                b = Math.min(ph, Math.round(vb + padY));
                if ((long) (r - l) * (b - t) <= MAX_TILE_PIXELS && r - l <= MAX_TILE_DIM && b - t <= MAX_TILE_DIM) break;
                padX *= 0.5f;
                padY *= 0.5f;
            }
            if ((long) (r - l) * (b - t) > MAX_TILE_PIXELS || r - l > MAX_TILE_DIM || b - t > MAX_TILE_DIM) {
                int cx = Math.round((vl + vr) / 2f);
                int cy = Math.round((vt + vb) / 2f);
                int tw = Math.max(1, Math.min(r - l, Math.min(MAX_TILE_DIM, 2400)));
                int th = (int) Math.max(1, Math.min((long) (b - t), Math.min((long) MAX_TILE_DIM, MAX_TILE_PIXELS / tw)));
                l = Math.max(0, Math.min(Math.max(0, pw - tw), cx - tw / 2));
                t = Math.max(0, Math.min(Math.max(0, ph - th), cy - th / 2));
                r = Math.min(pw, l + tw);
                b = Math.min(ph, t + th);
            }
            if (r <= l || b <= t) continue;
            if (have != null && have.bmp != null && have.pageW == pw && have.l == l && have.t == t
                    && have.bmp.getWidth() == r - l && have.bmp.getHeight() == b - t) {
                continue;
            }
            final int fi = i, fl = l, ft = t, fr = r, fb = b;
            final int g = gen;
            tilePending.add(fi);
            io.submit(fi, true, false, () -> {
                Bitmap bm = null;
                if (!destroyed && g == gen) {
                    try {
                        bm = source.renderTile(fi, pw, fl, ft, fr, fb);
                        if (bm != null) bm.prepareToDraw();
                    } catch (Throwable ignored) {
                        bm = null;
                    }
                }
                final Bitmap res = bm;
                ui.post(() -> {
                    tilePending.remove(fi);
                    if (destroyed || g != gen || res == null) return;
                    Tile tl = new Tile();
                    tl.bmp = res;
                    tl.pageW = pw;
                    tl.l = fl;
                    tl.t = ft;
                    tiles.put(fi, tl);
                    invalidate();
                    scheduleWork();
                });
            }, () -> ui.post(() -> tilePending.remove(fi)));
        }
    }
}
