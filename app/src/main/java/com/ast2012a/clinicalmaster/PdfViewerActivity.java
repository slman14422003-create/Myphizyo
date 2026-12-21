package com.ast2012a.clinicalmaster;

import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.pdf.PdfRenderer;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.ParcelFileDescriptor;
import android.os.SystemClock;
import android.provider.OpenableColumns;
import android.system.ErrnoException;
import android.system.OsConstants;
import android.text.InputType;
import android.text.format.Formatter;
import android.util.SparseArray;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.Menu;
import android.view.View;
import android.view.ViewOutlineProvider;
import android.graphics.Outline;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.view.animation.DecelerateInterpolator;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.OnBackPressedCallback;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.FileProvider;
import androidx.core.graphics.ColorUtils;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.textfield.TextInputEditText;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.TreeSet;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

public class PdfViewerActivity extends BaseActivity {

    private static final float ZOOM_STEP = 0.5f;
    private static final long INDICATOR_HIDE_DELAY_MS = 1400;
    private static final String CACHE_DIR = "cloud_files";
    private static final long MAX_FILE_BYTES = 250L * 1024 * 1024;
    private static final long RECENT_COPY_LIMIT = 25L * 1024 * 1024;
    private static final long SPACE_MARGIN = 8L * 1024 * 1024;
    private static final int CROP_SAMPLES = 8;
    private static final int CROP_SAMPLE_WIDTH = 240;
    private static final int THUMB_WIDTH = 240;
    private static final int SPREAD_MIN_DP = 600;
    private static final long MEMORY_WARN_GAP_MS = 5000;

    private TextView titleView;
    private TextView subtitleView;
    private FrameLayout host;
    private PdfPagesView view;
    private View loadingBox;
    private TextView loadingText;
    private View emptyBox;
    private TextView pageIndicator;
    private ImageButton zoomOutBtn;
    private ImageButton zoomInBtn;

    private View topChrome;
    private View chooserBox;
    private View chooserColumn;
    private LinearLayout chooserRecents;
    private View chooserRecentLabel;
    private View chooserEmpty;
    private OnBackPressedCallback chooserBackCallback;
    private WindowInsetsControllerCompat insetsController;
    private int sysTop;
    private int sysBottom;
    private int sysLeft;
    private int sysRight;
    private boolean immersiveWanted;
    private View scrimTop;
    private View scrimBottom;
    private View searchBar;
    private EditText searchInput;
    private TextView searchCount;
    private View navBar;
    private SeekBar navSeek;
    private TextView navLabel;
    private boolean seekDragging = false;
    private boolean chromeVisible = true;
    private OnBackPressedCallback backCallback;
    private SharedPreferences prefs;
    private String docKey = "";
    private final TreeSet<Integer> bookmarks = new TreeSet<>();
    private final AtomicInteger searchToken = new AtomicInteger();
    private final List<PdfSearchEngine.Hit> hits = new ArrayList<>();
    private int hitIndex = -1;
    private final Runnable savePositionRunnable = this::saveReadingPosition;

    private final ExecutorService loadExecutor = Executors.newSingleThreadExecutor();
    private final ExecutorService textExecutor = Executors.newSingleThreadExecutor();
    private final ExecutorService structureExecutor = Executors.newSingleThreadExecutor();
    private final ExecutorService thumbExecutor = Executors.newSingleThreadExecutor();
    private final ExecutorService workExecutor = Executors.newSingleThreadExecutor();
    private final Object renderLock = new Object();
    private final Handler uiHandler = new Handler(Looper.getMainLooper());
    private volatile boolean destroyed = false;
    private volatile int docGeneration = 0;
    private volatile long lastMemoryWarn = 0;

    private PdfRenderer renderer;
    private ParcelFileDescriptor descriptor;
    private int pageCount = 0;
    private float[] baseRatios = new float[0];
    private volatile File currentFile;
    private String sourceUri;
    private PdfSelectionUi selectionUi;
    private PdfTranslator translator;
    private OcrQueue ocrQueue;
    private String ocrHash = "";
    private boolean ocrFullStarted;
    private boolean ocrErrorShown;
    private View ocrChip;
    private TextView ocrChipText;
    private final SparseArray<List<RectF>> uncertainBoxes = new SparseArray<>();
    private boolean regionMode;
    private int regionPage = -1;
    private float regionX0;
    private float regionY0;
    private float regionX1;
    private float regionY1;
    private final Paint uncertainPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint regionFill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint regionStroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private OnBackPressedCallback selectionBack;
    private final Object selectionLock = new Object();
    private PdfTextSource.Source selectionSource;
    private File selectionFile;

    private volatile PdfGeometry geometry = PdfGeometry.identity();
    private int rotation = 0;
    private RectF cropRect;
    private boolean cropOn = false;
    private boolean pagedMode = false;
    private boolean spreadPref = false;
    private boolean appliedSpread = false;
    private boolean appliedRtl = false;
    private boolean cropBusy = false;
    private final AtomicBoolean exportBusy = new AtomicBoolean(false);

    private volatile PdfStructure structure;
    private int structureState = 0;
    private boolean structureMemory = false;
    private Runnable pendingStructureAction;
    private AtomicBoolean structureCancel = new AtomicBoolean(false);

    private static final int MODE_LIGHT = 0;
    private static final int MODE_NIGHT = 1;
    private static final int MODE_SEPIA = 2;
    private int pageMode = MODE_LIGHT;
    private boolean nightPagesUserOverride = false;

    private ActivityResultLauncher<String[]> pickLauncher;
    private ActivityResultLauncher<String> createDocumentLauncher;
    private File pendingSaveSource;

    private static final class FileTooLargeException extends IOException {
    }

    private final Runnable hideIndicatorRunnable = () -> {
        if (pageIndicator == null) return;
        if (!Motion.animationsEnabled(this)) {
            pageIndicator.setVisibility(View.GONE);
            return;
        }
        Spring.on(pageIndicator).alpha(0f).setDuration(250)
                .withEndAction(() -> pageIndicator.setVisibility(View.GONE)).start();
    };

    private final PdfPagesView.Source source = new PdfPagesView.Source() {
        @Override
        public Bitmap renderPage(int index, int width, float[] ratioOut) {
            synchronized (renderLock) {
                if (destroyed || renderer == null) return null;
                PdfRenderer.Page p = null;
                try {
                    p = renderer.openPage(index);
                    PdfGeometry g = geometry;
                    float ratio = PdfDocs.safeRatio(g.viewRatio((float) p.getHeight() / Math.max(1, p.getWidth())));
                    ratioOut[0] = ratio;
                    int[] fit = PdfDocs.fit(width, ratio);
                    int w = fit[0];
                    int h = fit[1];
                    Bitmap b = PdfDocs.obtain(w, h);
                    b.eraseColor(Color.WHITE);
                    p.render(b, null, g.matrix(p.getWidth(), p.getHeight(), w), PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
                    return b;
                } catch (OutOfMemoryError e) {
                    PdfDocs.clearPool();
                    DiagLog.e("pdf", "out of memory rendering page " + index + " at width " + width, e);
                    warnMemory(R.string.pdfv_err_memory_render);
                    return null;
                } catch (Throwable t) {
                    return null;
                } finally {
                    closePage(p);
                }
            }
        }

        @Override
        public Bitmap renderTile(int index, int pageW, int l, int t, int r, int b) {
            synchronized (renderLock) {
                if (destroyed || renderer == null) return null;
                PdfRenderer.Page p = null;
                try {
                    p = renderer.openPage(index);
                    Bitmap bmp = Bitmap.createBitmap(Math.max(1, r - l), Math.max(1, b - t), Bitmap.Config.ARGB_8888);
                    bmp.eraseColor(Color.WHITE);
                    Matrix m = geometry.matrix(p.getWidth(), p.getHeight(), pageW);
                    m.postTranslate(-l, -t);
                    p.render(bmp, null, m, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
                    return bmp;
                } catch (OutOfMemoryError e) {
                    PdfDocs.clearPool();
                    warnMemory(R.string.pdfv_err_memory_render);
                    return null;
                } catch (Throwable e) {
                    return null;
                } finally {
                    closePage(p);
                }
            }
        }
    };

    private final PdfPagesView.PageHooks pageHooks = new PdfPagesView.PageHooks() {
        @Override
        public void paint(Canvas c, int page, RectF pr) {
            List<RectF> u = uncertainBoxes.get(page);
            if (u != null && !u.isEmpty() && uncertainOn()) {
                for (RectF r : u) {
                    RectF v = geometry.toView(r);
                    float y = pr.top + v.bottom * pr.height();
                    c.drawLine(pr.left + v.left * pr.width(), y, pr.left + v.right * pr.width(), y, uncertainPaint);
                }
            }
            if (regionMode && page == regionPage) {
                RectF v = geometry.toView(new RectF(Math.min(regionX0, regionX1), Math.min(regionY0, regionY1), Math.max(regionX0, regionX1), Math.max(regionY0, regionY1)));
                RectF d = new RectF(pr.left + v.left * pr.width(), pr.top + v.top * pr.height(), pr.left + v.right * pr.width(), pr.top + v.bottom * pr.height());
                c.drawRect(d, regionFill);
                c.drawRect(d, regionStroke);
            }
        }

        @Override
        public boolean onTap(int page, float x, float y) {
            return openLinkAt(page, x, y);
        }

        @Override
        public boolean toolActive() {
            return regionMode;
        }

        @Override
        public void toolStart(int page, float x, float y) {
            regionPage = page;
            regionX0 = x;
            regionY0 = y;
            regionX1 = x;
            regionY1 = y;
        }

        @Override
        public void toolMove(float x, float y) {
            regionX1 = x;
            regionY1 = y;
        }

        @Override
        public void toolEnd(boolean commit) {
            boolean big = Math.abs(regionX1 - regionX0) > 0.02f && Math.abs(regionY1 - regionY0) > 0.01f;
            int page = regionPage;
            RectF r = new RectF(Math.max(0f, Math.min(regionX0, regionX1)), Math.max(0f, Math.min(regionY0, regionY1)), Math.min(1f, Math.max(regionX0, regionX1)), Math.min(1f, Math.max(regionY0, regionY1)));
            regionMode = false;
            regionPage = -1;
            if (view != null) view.invalidate();
            if (commit && big && page >= 0) { if (clipMode) saveClip(page, r); else runRegionOcr(page, r); }
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_pdf_viewer);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        setupEdgeToEdge();

        prefs = getSharedPreferences("pdf_reader", MODE_PRIVATE);
        pagedMode = prefs.getBoolean("paged", false);
        spreadPref = prefs.getBoolean("spread", false);
        int savedMode = prefs.getInt("page_mode", -1);
        if (savedMode >= MODE_LIGHT && savedMode <= MODE_SEPIA) {
            pageMode = savedMode;
            nightPagesUserOverride = true;
        } else {
            pageMode = isSystemNightMode() ? MODE_NIGHT : MODE_LIGHT;
        }

        MaterialToolbar toolbar = findViewById(R.id.toolbar);
        toolbar.setNavigationOnClickListener(v -> finish());
        toolbar.inflateMenu(R.menu.menu_pdf_viewer);
        Menu menu = toolbar.getMenu();
        View zoomAction = menu.findItem(R.id.action_pdf_zoom).getActionView();
        if (zoomAction != null) {
            zoomOutBtn = zoomAction.findViewById(R.id.btn_pdf_zoom_out);
            zoomInBtn = zoomAction.findViewById(R.id.btn_pdf_zoom_in);
            if (zoomOutBtn != null) zoomOutBtn.setOnClickListener(v -> changeZoom(-1));
            if (zoomInBtn != null) zoomInBtn.setOnClickListener(v -> changeZoom(+1));
            updateZoomButtonsState();
        }
        View moreAction = menu.findItem(R.id.action_pdf_more).getActionView();
        if (moreAction != null) {
            moreAction.setOnClickListener(this::showMoreMenu);
        }

        titleView = findViewById(R.id.pdf_title);
        subtitleView = findViewById(R.id.pdf_subtitle);
        host = findViewById(R.id.pdf_host);
        loadingBox = findViewById(R.id.pdf_loading);
        loadingText = findViewById(R.id.pdf_loading_text);
        emptyBox = findViewById(R.id.pdf_empty);
        pageIndicator = findViewById(R.id.pdf_page_indicator);
        bindChrome();
        bindChooser();

        prefs.edit().remove("read_rate").apply();
        translator = new PdfTranslator(this);
        initOcrUi();
        selectionUi = new PdfSelectionUi(this, findViewById(R.id.pdf_root), prefs, translator, selectionActions);
        selectionBack = new OnBackPressedCallback(false) {
            @Override
            public void handleOnBackPressed() {
                dismissSelection();
            }
        };
        getOnBackPressedDispatcher().addCallback(this, selectionBack);
        pageIndicator.setOnClickListener(v -> showGoToPageDialog());
        Ui.applyPressFeedback(pageIndicator);

        pickLauncher = registerForActivityResult(new ActivityResultContracts.OpenDocument(), uri -> {
            if (uri != null) {
                readKey = null;
                importAndLoad(uri, true);
            }
        });

        createDocumentLauncher = registerForActivityResult(
                new ActivityResultContracts.CreateDocument("application/pdf"), this::onSaveDestinationChosen);

        handleIntent(getIntent());
    }

    private static final String EXTRA_OPEN_TOKEN = "open_token";
    private static final String OPEN_TOKEN = java.util.UUID.randomUUID().toString();

    static Intent internalOpen(Intent intent) {
        return intent.putExtra(EXTRA_OPEN_TOKEN, OPEN_TOKEN);
    }

    private String readKey;
    private String readTitle;

    private void handleIntent(Intent intent) {
        readKey = null;
        readTitle = null;
        String clip = intent.getStringExtra("clip_src");
        if (clip != null && OPEN_TOKEN.equals(intent.getStringExtra(EXTRA_OPEN_TOKEN))) {
            clipPage = intent.getIntExtra("clip_page", -1);
            readKey = "b:" + new File(clip).getName();
            readTitle = intent.getStringExtra("clip_title");
            loadFile(new File(new File(getFilesDir(), "clip_books"), new File(clip).getName()),
                    intent.getStringExtra("clip_title"), null);
            return;
        }
        Uri data = intent.getData();
        if (Intent.ACTION_VIEW.equals(intent.getAction()) && data != null) {
            if (!"content".equals(data.getScheme())) {
                showChooser();
                return;
            }
            if ((getPackageName() + ".fileprovider").equals(data.getAuthority())
                    && !OPEN_TOKEN.equals(intent.getStringExtra(EXTRA_OPEN_TOKEN))) {
                showChooser();
                return;
            }
            if (OPEN_TOKEN.equals(intent.getStringExtra(EXTRA_OPEN_TOKEN))) {
                clipPage = intent.getIntExtra("clip_page", -1);
                if ((getPackageName() + ".fileprovider").equals(data.getAuthority()) && data.getLastPathSegment() != null) {
                    readKey = "f:" + data.getLastPathSegment();
                }
            }
            importAndLoad(data, false);
            return;
        }
        showChooser();
    }

    private static boolean hasPdfHeader(File f) {
        try (java.io.FileInputStream in = new java.io.FileInputStream(f)) {
            byte[] b = new byte[1024];
            int n = in.read(b);
            for (int i = 0; i + 4 < n; i++) {
                if (b[i] == '%' && b[i + 1] == 'P' && b[i + 2] == 'D' && b[i + 3] == 'F' && b[i + 4] == '-') return true;
            }
        } catch (IOException ignored) {
        }
        return false;
    }

    private void launchPicker() {
        try {
            pickLauncher.launch(new String[]{"application/pdf"});
        } catch (ActivityNotFoundException e) {
            showError(getString(R.string.pdfv_pick_failed_title), getString(R.string.pdfv_pick_failed_body));
        }
    }

    @Override
    public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        if (!nightPagesUserOverride) {
            int want = isSystemNightMode() ? MODE_NIGHT : MODE_LIGHT;
            if (want != pageMode) {
                pageMode = want;
                applyPaper();
            }
        }
        if (view != null && pageCount > 0 && (spreadActive() != appliedSpread || isRtl() != appliedRtl)) {
            applyGeometry();
        }
    }

    private boolean isSystemNightMode() {
        int mode = getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
        return mode == Configuration.UI_MODE_NIGHT_YES;
    }

    private boolean isRtl() {
        return getResources().getConfiguration().getLayoutDirection() == View.LAYOUT_DIRECTION_RTL;
    }

    private boolean spreadAvailable() {
        return getResources().getConfiguration().smallestScreenWidthDp >= SPREAD_MIN_DP;
    }

    private boolean spreadActive() {
        return spreadAvailable() && spreadPref;
    }

    @Override
    public void finish() {
        super.finish();
        Motion.back(this);
    }

    @Override
    protected void onPause() {
        super.onPause();
        saveReadingPosition();
        logReading();
    }

    private void logReading() {
        if (readKey == null || docKey.isEmpty() || pageCount == 0 || view == null) return;
        ReadingLog.touch(this, readKey, readTitle != null ? readTitle : displayTitle(), currentPageIndex(), pageCount);
    }

    private long uncertainReadAt;
    private boolean uncertainValue = true;

    private boolean uncertainOn() {
        long now = SystemClock.uptimeMillis();
        if (now - uncertainReadAt > 1500L) {
            uncertainReadAt = now;
            uncertainValue = OcrSettings.showUncertain(this);
        }
        return uncertainValue;
    }

    private void holdOcr() {
        OcrQueue q = ocrQueue;
        if (q != null) q.hold(900L);
    }

    @Override
    public void onTrimMemory(int level) {
        super.onTrimMemory(level);
        if (view == null) return;
        if (level >= TRIM_MEMORY_RUNNING_CRITICAL) {
            PdfDocs.clearPool();
            view.trimMemory(level >= TRIM_MEMORY_COMPLETE);
        } else if (level >= TRIM_MEMORY_BACKGROUND) {
            PdfDocs.clearPool();
            view.trimMemory(true);
        } else if (level >= TRIM_MEMORY_RUNNING_LOW) {
            view.trimMemory(false);
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        destroyed = true;
        searchToken.incrementAndGet();
        structureCancel.set(true);
        pendingStructureAction = null;
        if (translator != null) translator.shutdown();
        closeOcr();
        if (selectionUi != null) selectionUi.release();
        uiHandler.removeCallbacksAndMessages(null);
        if (view != null) view.destroy();
        loadExecutor.shutdownNow();
        textExecutor.shutdownNow();
        structureExecutor.shutdownNow();
        thumbExecutor.shutdownNow();
        workExecutor.shutdownNow();
        closeSelectionSourceAsync();
        releaseRenderer();
        PdfDocs.clearPool();
        PdfDocs.forgetAllPasswords();
    }

    private void toast(int res) {
        Toast.makeText(this, res, Toast.LENGTH_SHORT).show();
    }

    private void toastLong(int res) {
        Toast.makeText(this, res, Toast.LENGTH_LONG).show();
    }

    private void ui(Runnable r) {
        runOnUiThread(() -> {
            if (destroyed || isFinishing() || isDestroyed()) return;
            r.run();
        });
    }

    private void warnMemory(int res) {
        long now = SystemClock.uptimeMillis();
        if (now - lastMemoryWarn < MEMORY_WARN_GAP_MS) return;
        lastMemoryWarn = now;
        uiHandler.post(() -> {
            if (!destroyed) toastLong(res);
        });
    }

    private static void closePage(PdfRenderer.Page p) {
        if (p == null) return;
        try {
            p.close();
        } catch (Throwable ignored) {
        }
    }

    private static boolean isNoSpace(Throwable t) {
        for (Throwable c = t; c != null; c = c.getCause()) {
            if (c instanceof ErrnoException && ((ErrnoException) c).errno == OsConstants.ENOSPC) return true;
            String m = c.getMessage();
            if (m != null) {
                String low = m.toLowerCase(Locale.ROOT);
                if (low.contains("enospc") || low.contains("no space left")) return true;
            }
        }
        return false;
    }

    private static boolean looksLikeMemory(String m) {
        if (m == null) return false;
        String low = m.toLowerCase(Locale.ROOT);
        return low.contains("outofmemory") || low.contains("failed to allocate") || low.contains("memory");
    }

    private void changeZoom(int direction) {
        if (view == null || pageCount == 0) return;
        view.zoomStep(direction * ZOOM_STEP);
    }

    private void updateZoomButtonsState() {
        float z = view == null ? 1f : view.getZoom();
        float max = view == null ? 5f : view.getMaxZoom();
        if (zoomOutBtn != null) {
            boolean enabled = z > 1.005f;
            zoomOutBtn.setEnabled(enabled);
            zoomOutBtn.setAlpha(enabled ? 1f : 0.35f);
        }
        if (zoomInBtn != null) {
            boolean enabled = z < max - 0.005f;
            zoomInBtn.setEnabled(enabled);
            zoomInBtn.setAlpha(enabled ? 1f : 0.35f);
        }
    }

    private String stateName(boolean on) {
        return getString(on ? R.string.pdfv_on : R.string.pdfv_off);
    }

    private static final int MENU_SEARCH = 1;
    private static final int MENU_OUTLINE = 2;
    private static final int MENU_THUMBS = 3;
    private static final int MENU_BOOKMARK = 4;
    private static final int MENU_GOTO = 5;
    private static final int MENU_PAGE_MODE = 6;
    private static final int MENU_BOOKMARKS = 10;
    private static final int MENU_ROTATE = 11;
    private static final int MENU_PAGED = 12;
    private static final int MENU_SPREAD = 13;
    private static final int MENU_CROP = 14;
    private static final int MENU_PRINT = 15;
    private static final int MENU_SHARE = 16;
    private static final int MENU_SAVE = 17;
    private static final int MENU_EXTERNAL = 18;
    private static final int MENU_INFO = 19;
    private static final int MENU_RECENT = 20;
    private static final int MENU_PICK = 21;
    private static final int MENU_OCR_ALL = 30;
    private static final int MENU_OCR_PAGE = 31;
    private static final int MENU_OCR_REGION = 32;
    private static final int MENU_CLIP = 90;
    private static final int MENU_INDEX = 91;
    private static final int MENU_SHELF = 92;
    private static final int MENU_OCR_STOP = 33;
    private static final int MENU_TR_PAGE = 34;

    private void showMoreMenu(View anchor) {
        boolean marked = pageCount > 0 && bookmarks.contains(currentPageIndex());
        DropMenu.Item[] root = new DropMenu.Item[]{
                new DropMenu.Item(MENU_SEARCH, R.drawable.ic_search, getString(R.string.ui_search_in_file)),
                new DropMenu.Item(MENU_OUTLINE, R.drawable.ic_list, getString(R.string.pdft_outline)),
                new DropMenu.Item(MENU_THUMBS, R.drawable.ic_grid, getString(R.string.pdft_pages)),
                new DropMenu.Item(MENU_BOOKMARK, R.drawable.ic_bookmark,
                        getString(marked ? R.string.pdfv_bm_remove : R.string.ui_add_page_bookmark)),
                new DropMenu.Item(MENU_GOTO, R.drawable.ic_arrow_up, getString(R.string.ui_go_to_page)),
                new DropMenu.Item(MENU_INDEX, R.drawable.ic_list, getString(R.string.index_add)),
                DropMenu.Item.divider(),
                new DropMenu.Item(MENU_PAGE_MODE, R.drawable.ic_moon,
                        getString(R.string.pdfv_page_mode_toast, modeName(pageMode))),
                new DropMenu.Item(DropMenu.ID_MORE, R.drawable.ic_more_vert, getString(R.string.ui_more))
        };
        boolean spreadOk = spreadAvailable();
        java.util.ArrayList<DropMenu.Item> more = new java.util.ArrayList<>();
        more.add(new DropMenu.Item(DropMenu.ID_BACK, R.drawable.ic_arrow_back, getString(R.string.ui_more)));
        more.add(DropMenu.Item.divider());
        more.add(new DropMenu.Item(MENU_BOOKMARKS, R.drawable.ic_clipboard, getString(R.string.ui_bookmarks)));
        more.add(new DropMenu.Item(MENU_ROTATE, R.drawable.ic_rotate,
                getString(R.string.pdfv_rotate_state, geometry.rotation)));
        more.add(new DropMenu.Item(MENU_PAGED, R.drawable.ic_paged,
                getString(R.string.pdfv_paged_state, stateName(pagedMode))));
        if (spreadOk) {
            more.add(new DropMenu.Item(MENU_SPREAD, R.drawable.ic_spread,
                    getString(R.string.pdfv_spread_state, stateName(spreadPref))));
        }
        more.add(new DropMenu.Item(MENU_CROP, R.drawable.ic_crop,
                getString(R.string.pdfv_crop_state, stateName(cropOn))));
        more.add(DropMenu.Item.divider());
        more.add(new DropMenu.Item(MENU_TR_PAGE, R.drawable.ic_globe, getString(R.string.ocr_tr_translate_page)));
        if (ocrQueue != null && ocrQueue.isBusy()) {
            more.add(new DropMenu.Item(MENU_OCR_STOP, R.drawable.ic_close, getString(R.string.menu_ocr_stop)));
        } else {
            more.add(new DropMenu.Item(MENU_OCR_ALL, R.drawable.ic_search, getString(R.string.menu_ocr_all)));
        }
        more.add(new DropMenu.Item(MENU_OCR_PAGE, R.drawable.ic_refresh, getString(R.string.menu_ocr_page)));
        more.add(new DropMenu.Item(MENU_OCR_REGION, R.drawable.ic_crop, getString(R.string.menu_ocr_region)));
        more.add(DropMenu.Item.divider());
        more.add(new DropMenu.Item(MENU_SHELF, R.drawable.ic_book, getString(R.string.shelf_add_current)));
        more.add(new DropMenu.Item(MENU_CLIP, R.drawable.ic_crop, getString(R.string.clip_menu)));
        more.add(new DropMenu.Item(MENU_PRINT, R.drawable.ic_printer, getString(R.string.pdfv_print_range)));
        more.add(new DropMenu.Item(MENU_SHARE, R.drawable.ic_share, getString(R.string.pdfv_share_range)));
        more.add(new DropMenu.Item(MENU_SAVE, R.drawable.ic_download, getString(R.string.ui_save_copy_to_device)));
        more.add(new DropMenu.Item(MENU_EXTERNAL, R.drawable.ic_share_out, getString(R.string.ui_open_in_other_app)));
        more.add(DropMenu.Item.divider());
        more.add(new DropMenu.Item(MENU_INFO, R.drawable.ic_info, getString(R.string.pdft_info)));
        more.add(new DropMenu.Item(MENU_RECENT, R.drawable.ic_history, getString(R.string.pdft_recent)));
        more.add(new DropMenu.Item(MENU_PICK, R.drawable.ic_folder, getString(R.string.ui_open_other_pdf)));

        DropMenu.showDownPaged(this, anchor, root, more.toArray(new DropMenu.Item[0]), this::onMoreMenuPick);
    }

    private void onMoreMenuPick(int id) {
        switch (id) {
            case MENU_SEARCH: showSearchBar(); break;
            case MENU_OUTLINE: showOutline(); break;
            case MENU_THUMBS: showThumbnails(); break;
            case MENU_BOOKMARK: toggleBookmark(); break;
            case MENU_GOTO: showGoToPageDialog(); break;
            case MENU_PAGE_MODE: cyclePageMode(); break;
            case MENU_BOOKMARKS: showBookmarksDialog(); break;
            case MENU_ROTATE: rotateClockwise(); break;
            case MENU_PAGED: togglePaged(); break;
            case MENU_SPREAD: toggleSpread(); break;
            case MENU_CROP: toggleCrop(); break;
            case MENU_PRINT: askRange(false, "1", String.valueOf(pageCount)); break;
            case MENU_SHARE: askRange(true, "1", String.valueOf(pageCount)); break;
            case MENU_SAVE: saveCurrentFileCopy(); break;
            case MENU_EXTERNAL: openExternally(); break;
            case MENU_INFO: showInfo(); break;
            case MENU_RECENT: showRecents(false); break;
            case MENU_PICK: launchPicker(); break;
            case MENU_OCR_ALL: startFullOcr(); break;
            case MENU_OCR_PAGE: showOcrRerun(); break;
            case MENU_OCR_REGION: beginRegionOcr(); break;
            case MENU_CLIP: beginClip(); break;
            case MENU_INDEX: addToIndex(); break;
            case MENU_SHELF: addToShelf(); break;
            case MENU_OCR_STOP: stopOcr(); break;
            case MENU_TR_PAGE: translateCurrentPage(); break;
            default: break;
        }
    }

    private String modeName(int mode) {
        if (mode == MODE_NIGHT) return getString(R.string.pdfv_mode_night);
        if (mode == MODE_SEPIA) return getString(R.string.pdfv_mode_warm);
        return getString(R.string.pdfv_mode_normal);
    }

    private void cyclePageMode() {
        pageMode = (pageMode + 1) % 3;
        nightPagesUserOverride = true;
        prefs.edit().putInt("page_mode", pageMode).apply();
        applyPaper();
        Toast.makeText(this, getString(R.string.pdfv_page_mode_toast, modeName(pageMode)), Toast.LENGTH_SHORT).show();
    }

    private void openExternally() {
        if (currentFile == null || !currentFile.exists()) {
            toast(R.string.pdfv_no_file);
            return;
        }
        try {
            Uri uri = FileProvider.getUriForFile(this, getPackageName() + ".fileprovider", currentFile);
            Intent i = new Intent(Intent.ACTION_VIEW)
                    .setDataAndType(uri, "application/pdf")
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(i);
        } catch (ActivityNotFoundException e) {
            toastLong(R.string.pdfv_no_external);
        } catch (Exception e) {
            toast(R.string.pdfv_external_failed);
        }
    }

    private String displayTitle() {
        CharSequence t = titleView == null ? null : titleView.getText();
        return t == null || t.length() == 0 ? getString(R.string.ui_pdf_file) : t.toString();
    }

    private void importAndLoad(Uri uri, boolean persist) {
        showLoading(getString(R.string.pdfv_preparing));
        loadExecutor.execute(() -> {
            File dest = null;
            try {
                if (!"content".equals(uri.getScheme())) throw new IOException("scheme");
                String name = queryDisplayName(uri);
                long declared = querySize(uri);
                if (declared > MAX_FILE_BYTES) {
                    throw new FileTooLargeException();
                }
                File dir = new File(getCacheDir(), CACHE_DIR);
                dir.mkdirs();
                File[] old = dir.listFiles((d, n) -> n.startsWith("imported_"));
                if (old != null) for (File f : old) {
                    if (currentFile != null && f.equals(currentFile)) continue;
                    deleteQuietly(f);
                }
                if (declared > 0 && dir.getUsableSpace() < declared + SPACE_MARGIN) {
                    runOnUiThread(() -> showError(getString(R.string.pdfv_open_failed_title), getString(R.string.pdfv_err_no_space)));
                    return;
                }
                dest = new File(dir, "imported_" + System.currentTimeMillis() + ".pdf");
                long total = 0;
                try (InputStream in = getContentResolver().openInputStream(uri);
                     OutputStream out = new FileOutputStream(dest)) {
                    if (in == null) throw new IOException("stream");
                    byte[] buf = new byte[16 * 1024];
                    int n;
                    while ((n = in.read(buf)) != -1) {
                        total += n;
                        if (total > MAX_FILE_BYTES) throw new FileTooLargeException();
                        out.write(buf, 0, n);
                    }
                }
                if (!hasPdfHeader(dest)) throw new IOException("not pdf");
                String recentUri = null;
                if (persist) {
                    try {
                        getContentResolver().takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
                        recentUri = uri.toString();
                    } catch (Exception ignored) {
                    }
                }
                final File fd = dest;
                final String ru = recentUri;
                runOnUiThread(() -> {
                    sourceUri = ru;
                    loadFile(fd, name, null);
                });
            } catch (FileTooLargeException e) {
                deleteQuietly(dest);
                runOnUiThread(() -> showTooLarge(MAX_FILE_BYTES + 1));
            } catch (OutOfMemoryError e) {
                deleteQuietly(dest);
                runOnUiThread(() -> showError(getString(R.string.pdfv_open_failed_title), getString(R.string.pdfv_err_memory_load)));
            } catch (Exception e) {
                deleteQuietly(dest);
                final boolean space = isNoSpace(e);
                runOnUiThread(() -> showError(getString(R.string.pdfv_open_failed_title),
                        getString(space ? R.string.pdfv_err_no_space : R.string.pdfv_read_failed)));
            }
        });
    }

    private static void deleteQuietly(File f) {
        if (f != null && f.exists() && !f.delete()) f.deleteOnExit();
    }

    private void showTooLarge(long size) {
        showError(getString(R.string.pdfv_open_failed_title), getString(R.string.pdfv_too_large,
                Formatter.formatFileSize(this, size), Formatter.formatFileSize(this, MAX_FILE_BYTES)));
    }

    private void loadFile(File file, String title, String password) {
        DiagLog.crumb("pdf open " + (file.length() >> 10) + "KB");
        showLoading(getString(R.string.pdfv_opening));
        titleView.setText(title);
        subtitleView.setVisibility(View.GONE);
        if (!file.isFile()) {
            showError(getString(R.string.pdfv_open_failed_title), getString(R.string.pdfv_read_failed));
            return;
        }
        long len = file.length();
        if (len <= 0) {
            showError(getString(R.string.pdfv_display_failed_title), getString(R.string.pdfv_empty_file));
            return;
        }
        if (len > MAX_FILE_BYTES) {
            showTooLarge(len);
            return;
        }
        loadExecutor.execute(() -> {
            ParcelFileDescriptor pfd = null;
            PdfRenderer r = null;
            try {
                pfd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY);
                r = PdfDocs.newRenderer(pfd, password);
                PdfDocs.setPassword(file, password);
                int n = r.getPageCount();
                if (n <= 0) throw new IOException("pages");
                float[] rt = new float[n];
                for (int i = 0; i < n; i++) {
                    PdfRenderer.Page p = r.openPage(i);
                    try {
                        rt[i] = p.getWidth() > 0 ? p.getHeight() / (float) p.getWidth() : 1.414f;
                    } finally {
                        p.close();
                    }
                }
                final PdfRenderer fr = r;
                final ParcelFileDescriptor fpfd = pfd;
                runOnUiThread(() -> onLoaded(fr, fpfd, rt, file));
            } catch (SecurityException e) {
                closeQuietly(r, pfd);
                final boolean wrong = password != null;
                runOnUiThread(() -> {
                    if (Build.VERSION.SDK_INT >= 35) askPassword(file, title, wrong);
                    else showError(getString(R.string.ui_pdf_password_title), getString(R.string.pdfv_protected_unsupported));
                });
            } catch (OutOfMemoryError e) {
                closeQuietly(r, pfd);
                PdfDocs.clearPool();
                DiagLog.e("pdf", "out of memory opening a " + (file.length() >> 20) + "MB file", e);
                runOnUiThread(() -> showError(getString(R.string.pdfv_open_failed_title), getString(R.string.pdfv_err_memory_load)));
            } catch (Throwable t) {
                closeQuietly(r, pfd);
                DiagLog.e("pdf", "could not open pdf (" + (file.length() >> 10) + "KB)", t);
                final boolean noPages = t instanceof IOException && "pages".equals(t.getMessage());
                runOnUiThread(() -> showError(getString(R.string.pdfv_display_failed_title),
                        getString(noPages ? R.string.pdfv_no_pages : R.string.pdfv_corrupt)));
            }
        });
    }

    private EditText newInput(int inputType, CharSequence hint) {
        TextInputEditText input = new TextInputEditText(this);
        input.setBackgroundResource(R.drawable.bg_input_field);
        input.setPadding(Ui.dp(this, 16), Ui.dp(this, 14), Ui.dp(this, 16), Ui.dp(this, 14));
        input.setSingleLine(true);
        input.setInputType(inputType);
        input.setGravity(Gravity.START);
        input.setTextDirection(View.TEXT_DIRECTION_LTR);
        input.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START);
        input.setTextSize(15.5f);
        input.setTextColor(getColor(R.color.text_primary));
        input.setHintTextColor(getColor(R.color.text_tertiary));
        input.setHint(hint);
        return input;
    }

    private void askPassword(File file, String title, boolean wrong) {
        if (isFinishing() || isDestroyed()) return;
        loadingBox.setVisibility(View.GONE);
        EditText input = newInput(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD,
                getString(R.string.ui_pdf_password_hint));

        new ClaudeDialog(this)
                .setTitle(getString(wrong ? R.string.ui_pdf_password_wrong : R.string.ui_pdf_password_title))
                .setView(input)
                .setPositiveButton(getString(R.string.ui_pdf_password_open), (d, w) -> {
                    String pw = input.getText() == null ? "" : input.getText().toString();
                    loadFile(file, title, pw);
                })
                .setNegativeButton(getString(R.string.ui_language_cancel), (d, w) -> {
                    if (renderer == null) finish();
                })
                .show();
    }

    private void loadGeometryPrefs() {
        int rot = prefs.getInt("rot_" + docKey, 0);
        rotation = (((rot % 360) + 360) % 360) / 90 * 90;
        cropRect = parseRect(prefs.getString("crop_" + docKey, null));
        cropOn = cropRect != null && prefs.getBoolean("cropon_" + docKey, false);
        rebuildGeometry();
    }

    private void rebuildGeometry() {
        geometry = new PdfGeometry(rotation, cropOn && cropRect != null ? cropRect : null);
    }

    private static RectF parseRect(String raw) {
        if (raw == null) return null;
        String[] parts = raw.split(",");
        if (parts.length != 4) return null;
        try {
            float l = Float.parseFloat(parts[0]);
            float t = Float.parseFloat(parts[1]);
            float r = Float.parseFloat(parts[2]);
            float b = Float.parseFloat(parts[3]);
            if (l < 0f || t < 0f || r > 1f || b > 1f || r - l < 0.05f || b - t < 0.05f) return null;
            return new RectF(l, t, r, b);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private void saveGeometryPrefs() {
        SharedPreferences.Editor e = prefs.edit();
        e.putInt("rot_" + docKey, rotation);
        if (cropRect != null) {
            e.putString("crop_" + docKey, String.format(Locale.ROOT, "%.4f,%.4f,%.4f,%.4f",
                    cropRect.left, cropRect.top, cropRect.right, cropRect.bottom));
        }
        e.putBoolean("cropon_" + docKey, cropOn);
        e.apply();
    }

    private float[] viewRatios() {
        PdfGeometry g = geometry;
        float[] out = new float[baseRatios.length];
        for (int i = 0; i < out.length; i++) out[i] = baseRatios[i] > 0 ? g.viewRatio(baseRatios[i]) : 0f;
        return out;
    }

    private void applyGeometry() {
        if (view == null || pageCount == 0) return;
        int page = currentPageIndex();
        dismissSelection();
        appliedSpread = spreadActive();
        appliedRtl = isRtl();
        view.configure(geometry, pagedMode, appliedSpread, appliedRtl);
        view.setSource(source, pageCount, geometry.viewRatio(baseRatios[0]));
        view.setRatios(viewRatios());
        applyPaper();
        view.setBookmarks(bookmarks, Ui.attr(this, R.attr.cmPrimary));
        refreshSearchHighlights();
        updateZoomButtonsState();
        view.scrollToPage(page);
        updateIndicator();
    }

    private void rotateClockwise() {
        if (pageCount == 0 || view == null) {
            toast(R.string.pdfv_open_first);
            return;
        }
        rotation = (rotation + 90) % 360;
        rebuildGeometry();
        saveGeometryPrefs();
        applyGeometry();
    }

    private void togglePaged() {
        if (pageCount == 0 || view == null) {
            toast(R.string.pdfv_open_first);
            return;
        }
        pagedMode = !pagedMode;
        prefs.edit().putBoolean("paged", pagedMode).apply();
        applyGeometry();
    }

    private void toggleSpread() {
        if (pageCount == 0 || view == null) {
            toast(R.string.pdfv_open_first);
            return;
        }
        if (!spreadAvailable()) return;
        spreadPref = !spreadPref;
        prefs.edit().putBoolean("spread", spreadPref).apply();
        applyGeometry();
    }

    private void toggleCrop() {
        if (pageCount == 0 || view == null || currentFile == null) {
            toast(R.string.pdfv_open_first);
            return;
        }
        if (cropBusy) return;
        if (cropOn) {
            cropOn = false;
            rebuildGeometry();
            saveGeometryPrefs();
            applyGeometry();
            return;
        }
        if (cropRect != null) {
            cropOn = true;
            rebuildGeometry();
            saveGeometryPrefs();
            applyGeometry();
            return;
        }
        analyzeCrop();
    }

    private void analyzeCrop() {
        cropBusy = true;
        toast(R.string.pdfv_crop_working);
        final int gen = docGeneration;
        final int total = pageCount;
        workExecutor.execute(() -> {
            RectF union = null;
            boolean memory = false;
            try {
                int samples = Math.min(CROP_SAMPLES, total);
                for (int i = 0; i < samples; i++) {
                    if (destroyed || gen != docGeneration) return;
                    int index = samples == 1 ? 0 : Math.round(i * (total - 1) / (float) (samples - 1));
                    Bitmap b = renderPageBitmap(index, CROP_SAMPLE_WIDTH, PdfGeometry.identity());
                    if (b == null) continue;
                    RectF r = PdfGeometry.contentBounds(b);
                    b.recycle();
                    if (r == null) continue;
                    if (union == null) union = new RectF(r);
                    else union.union(r);
                }
            } catch (OutOfMemoryError e) {
                memory = true;
            } catch (Throwable t) {
                union = null;
            }
            final RectF found = union == null ? null : new RectF(
                    Math.max(0f, union.left - 0.01f), Math.max(0f, union.top - 0.01f),
                    Math.min(1f, union.right + 0.01f), Math.min(1f, union.bottom + 0.01f));
            final boolean fm = memory;
            ui(() -> {
                cropBusy = false;
                if (gen != docGeneration) return;
                if (fm) {
                    toastLong(R.string.pdfv_err_memory_render);
                    return;
                }
                if (found == null || found.width() < 0.05f || found.height() < 0.05f
                        || (found.width() > 0.97f && found.height() > 0.97f)) {
                    toastLong(R.string.pdfv_crop_none);
                    return;
                }
                cropRect = found;
                cropOn = true;
                rebuildGeometry();
                saveGeometryPrefs();
                applyGeometry();
            });
        });
    }

    private Bitmap renderPageBitmap(int index, int width, PdfGeometry g) {
        synchronized (renderLock) {
            if (destroyed || renderer == null) return null;
            PdfRenderer.Page p = null;
            try {
                p = renderer.openPage(index);
                float ratio = PdfDocs.safeRatio(g.viewRatio((float) p.getHeight() / Math.max(1, p.getWidth())));
                int[] fit = PdfDocs.fit(width, ratio);
                int w = fit[0];
                int h = fit[1];
                Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
                b.eraseColor(Color.WHITE);
                p.render(b, null, g.matrix(p.getWidth(), p.getHeight(), w), PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
                return b;
            } catch (OutOfMemoryError e) {
                PdfDocs.clearPool();
                return null;
            } catch (Throwable t) {
                return null;
            } finally {
                closePage(p);
            }
        }
    }

    private void onLoaded(PdfRenderer r, ParcelFileDescriptor pfd, float[] rt, File file) {
        if (isFinishing() || isDestroyed()) {
            closeQuietly(r, pfd);
            return;
        }
        DiagLog.crumb("pdf loaded, " + r.getPageCount() + " pages");
        releaseRenderer();
        synchronized (renderLock) {
            renderer = r;
            descriptor = pfd;
        }
        currentFile = file;
        docGeneration++;
        cropBusy = false;
        dismissSelection();
        resetSearchState();
        docKey = migrateDocKey(String.valueOf(titleView.getText()) + "|" + file.length());
        loadBookmarks();
        loadGeometryPrefs();
        pagedMode = prefs.getBoolean("paged", false);
        spreadPref = prefs.getBoolean("spread", false);
        pageCount = rt.length;
        baseRatios = rt;

        ensureView();
        appliedSpread = spreadActive();
        appliedRtl = isRtl();
        view.configure(geometry, pagedMode, appliedSpread, appliedRtl);
        view.setSource(source, pageCount, geometry.viewRatio(rt[0]));
        view.setRatios(viewRatios());
        applyPaper();
        view.setBookmarks(bookmarks, Ui.attr(this, R.attr.cmPrimary));
        updateZoomButtonsState();

        subtitleView.setText(BidiText.fix(rt.length == 1 ? getString(R.string.pdfv_page_one)
                : getString(R.string.pdfv_pages_n, rt.length)));
        subtitleView.setVisibility(View.VISIBLE);
        hideChooserQuiet();
        loadingBox.setVisibility(View.GONE);
        emptyBox.setVisibility(View.GONE);
        host.setVisibility(View.VISIBLE);

        final boolean jumped = clipPage >= 0;
        final int resume = jumped ? clipPage : prefs.getInt("pg_" + docKey, 0);
        clipPage = -1;
        if (resume > 0 && resume < pageCount) {
            view.scrollToPage(resume);
            if (!jumped) Toast.makeText(this, getString(R.string.pdfv_resumed, resume + 1), Toast.LENGTH_SHORT).show();
        }
        updateIndicator();
        chromeVisible = true;
        applyChrome();
        startStructure(file);
        saveRecent(file, displayTitle(), sourceUri);
        restoreMarks(file);
        startOcr(file);
    }

    private void ensureView() {
        if (view != null) return;
        android.app.ActivityManager am = (android.app.ActivityManager) getSystemService(ACTIVITY_SERVICE);
        boolean lowRam = am != null && am.isLowRamDevice();
        long divisor = lowRam ? 8L : 5L;
        long budget = Math.max(24L * 1024 * 1024, Math.min(96L * 1024 * 1024, Runtime.getRuntime().maxMemory() / divisor));
        view = new PdfPagesView(this, (int) budget);
        view.setTopInset(topInset());
        view.setHooks(pageHooks);
        view.setListener(new PdfPagesView.Listener() {
            @Override
            public void onPage(int index) {
                updateIndicator();
                onOcrFocus(index);
            }

            @Override
            public void onScrolled(float dy) {
                holdOcr();
            }

            @Override
            public void onTap() {
                toggleChrome();
            }

            @Override
            public void onZoom(float zoom) {
                updateZoomButtonsState();
                updateIndicator();
            }

            @Override
            public void onTouch() {
                holdOcr();
            }
        });
        view.setTextProvider(selectionTextProvider);
        view.setSelectionListener(new PdfPagesView.SelectionListener() {
            @Override
            public void onSelectionChanged(String text, RectF screenBounds) {
                selectionUi.onSelectionChanged(text, screenBounds);
                if (selectionBack != null) selectionBack.setEnabled(text != null);
            }

            @Override
            public void onSelectionMoved(RectF screenBounds) {
                selectionUi.onSelectionMoved(screenBounds);
            }

            @Override
            public void onSelectionDrag(boolean active) {
                selectionUi.onSelectionDrag(active);
            }
        });
        host.addView(view, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
    }

    private int paperColor() {
        if (pageMode == MODE_NIGHT) return 0xFF161616;
        if (pageMode == MODE_SEPIA) return 0xFFF4ECD8;
        return Color.WHITE;
    }

    private void applyPaper() {
        if (view == null) return;
        view.setPaper(paperColor(), new ColorMatrixColorFilter(buildEnhanceMatrix(pageMode)));
    }

    private static ColorMatrix buildEnhanceMatrix(int mode) {
        float c = 1.12f;
        float t = -18f * c;
        ColorMatrix matrix = new ColorMatrix(new float[]{
                c, 0, 0, 0, t,
                0, c, 0, 0, t,
                0, 0, c, 0, t,
                0, 0, 0, 1, 0
        });
        if (mode == MODE_SEPIA) {
            matrix.postConcat(new ColorMatrix(new float[]{
                    0.97f, 0, 0, 0, 0,
                    0, 0.92f, 0, 0, 0,
                    0, 0, 0.78f, 0, 0,
                    0, 0, 0, 1, 0
            }));
        }
        if (mode == MODE_NIGHT) {
            ColorMatrix invert = new ColorMatrix(new float[]{
                    -1, 0, 0, 0, 255,
                    0, -1, 0, 0, 255,
                    0, 0, -1, 0, 255,
                    0, 0, 0, 1, 0
            });
            matrix.postConcat(invert);
        }
        return matrix;
    }

    private int currentPageIndex() {
        return view == null ? 0 : Math.max(0, view.getCurrentPage());
    }

    private void goToPage(int page) {
        if (view == null || pageCount == 0) return;
        view.scrollToPage(Math.max(0, Math.min(pageCount - 1, page)));
        updateIndicator();
    }

    private void updateIndicator() {
        if (pageCount == 0 || view == null) return;
        int pos = view.getCurrentPage();
        String label = (pos + 1) + " / " + pageCount;
        float z = view.getZoom();
        if (z > 1.02f) label += "  ·  " + Math.round(z * 100) + "%";
        if (navLabel != null) navLabel.setText(BidiText.fix(label));
        if (navSeek != null && !seekDragging) {
            navSeek.setMax(Math.max(1, pageCount - 1));
            navSeek.setProgress(pos);
        }
        uiHandler.removeCallbacks(savePositionRunnable);
        uiHandler.postDelayed(savePositionRunnable, 900);
        if (navBar != null && navBar.getVisibility() == View.VISIBLE) {
            Spring.on(pageIndicator).cancel();
            pageIndicator.setVisibility(View.GONE);
            uiHandler.removeCallbacks(hideIndicatorRunnable);
            return;
        }
        pageIndicator.setText(BidiText.fix(label));
        Spring.on(pageIndicator).cancel();
        if (Motion.animationsEnabled(this)) {
            if (pageIndicator.getVisibility() != View.VISIBLE) {
                pageIndicator.setAlpha(0f);
                pageIndicator.setVisibility(View.VISIBLE);
            }
            Spring.on(pageIndicator).alpha(1f).setDuration(120).start();
        } else {
            pageIndicator.setAlpha(1f);
            pageIndicator.setVisibility(View.VISIBLE);
        }
        uiHandler.removeCallbacks(hideIndicatorRunnable);
        uiHandler.postDelayed(hideIndicatorRunnable, INDICATOR_HIDE_DELAY_MS);
    }

    private void showGoToPageDialog() {
        final int total = pageCount;
        if (total == 0 || view == null) return;
        EditText input = newInput(InputType.TYPE_CLASS_NUMBER, "1 - " + total);

        new ClaudeDialog(this)
                .setTitle(getString(R.string.ui_go_to_page))
                .setView(input)
                .setPositiveButton(getString(R.string.pdfv_goto_go), (dialog, which) -> {
                    String s = input.getText() == null ? "" : input.getText().toString().trim();
                    try {
                        int p = Math.max(1, Math.min(total, Integer.parseInt(s)));
                        goToPage(p - 1);
                    } catch (NumberFormatException ignored) {
                    }
                })
                .setNegativeButton(getString(R.string.ui_language_cancel), null)
                .show();
    }

    private void startStructure(File file) {
        structureCancel.set(true);
        final AtomicBoolean cancel = new AtomicBoolean(false);
        structureCancel = cancel;
        structure = null;
        structureState = 0;
        structureMemory = false;
        pendingStructureAction = null;
        final int gen = docGeneration;
        structureExecutor.execute(() -> {
            PdfStructure s = null;
            boolean memory = false;
            try {
                s = PdfStructure.read(getApplicationContext(), file, cancel);
            } catch (OutOfMemoryError e) {
                memory = true;
            } catch (Throwable ignored) {
            }
            final PdfStructure fs = s;
            final boolean fm = memory;
            ui(() -> {
                if (cancel.get() || gen != docGeneration) return;
                structure = fs;
                structureState = fs != null ? 1 : 2;
                structureMemory = fm;
                if (fm) toastLong(R.string.pdfv_err_memory_outline);
                Runnable r = pendingStructureAction;
                pendingStructureAction = null;
                if (r != null) {
                    if (fs != null) r.run();
                    else if (!fm) toastLong(R.string.pdfv_err_structure);
                }
            });
        });
    }

    private void whenStructure(Runnable r) {
        if (pageCount == 0 || currentFile == null) {
            toast(R.string.pdfv_open_first);
            return;
        }
        if (structureState == 1 && structure != null) {
            r.run();
        } else if (structureState == 2) {
            toastLong(structureMemory ? R.string.pdfv_err_memory_outline : R.string.pdfv_err_structure);
        } else {
            toast(R.string.pdfv_structure_wait);
            pendingStructureAction = r;
        }
    }

    private boolean openLinkAt(int page, float x, float y) {
        PdfStructure s = structure;
        if (s == null) return false;
        List<PdfStructure.Link> list = s.links.get(page);
        if (list == null) return false;
        for (int i = list.size() - 1; i >= 0; i--) {
            PdfStructure.Link link = list.get(i);
            RectF box = new RectF(link.box);
            box.inset(-0.004f, -0.004f);
            if (box.contains(x, y)) {
                followLink(link);
                return true;
            }
        }
        return false;
    }

    private void followLink(PdfStructure.Link link) {
        if (link.url != null) {
            confirmExternalLink(link.url);
        } else if (link.page >= 0 && link.page < pageCount) {
            goToPage(link.page);
        }
    }

    private void confirmExternalLink(String raw) {
        final String url = raw == null ? "" : raw.trim();
        Uri parsed;
        try {
            parsed = Uri.parse(url);
        } catch (Exception e) {
            toast(R.string.pdfv_link_bad);
            return;
        }
        String scheme = parsed.getScheme();
        scheme = scheme == null ? "" : scheme.toLowerCase(Locale.ROOT);
        boolean web = scheme.equals("http") || scheme.equals("https");
        boolean mail = scheme.equals("mailto");
        if (!web && !mail) {
            toastLong(R.string.pdfv_link_blocked);
            return;
        }
        if ((web && (parsed.getHost() == null || parsed.getHost().isEmpty()))
                || (mail && (parsed.getSchemeSpecificPart() == null || parsed.getSchemeSpecificPart().isEmpty()))) {
            toast(R.string.pdfv_link_bad);
            return;
        }
        final Uri target = mail ? Uri.fromParts("mailto", String.valueOf(parsed.getSchemeSpecificPart()).split("\\?")[0], null) : parsed;
        final boolean mailTo = mail;

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.addView(PdfPanels.text(this, getString(R.string.pdfv_link_confirm), 14f, false),
                new LinearLayout.LayoutParams(-1, -2));
        String hostLine = web ? parsed.getHost() : null;
        if (hostLine != null) {
            TextView hostView = PdfPanels.text(this, hostLine, 17f, true);
            hostView.setTextDirection(View.TEXT_DIRECTION_LTR);
            hostView.setPadding(0, Ui.dp(this, 10), 0, 0);
            box.addView(hostView, new LinearLayout.LayoutParams(-1, -2));
        }
        TextView address = PdfPanels.text(this, url, 13f, false);
        address.setTextDirection(View.TEXT_DIRECTION_LTR);
        address.setTextIsSelectable(true);
        address.setPadding(0, Ui.dp(this, 10), 0, 0);
        ScrollView scroll = new ScrollView(this);
        scroll.addView(address);
        box.addView(scroll, new LinearLayout.LayoutParams(-1,
                Math.min(Ui.dp(this, 220), getResources().getDisplayMetrics().heightPixels / 3)));

        new ClaudeDialog(this)
                .setTitle(getString(R.string.pdfv_link_title))
                .setView(box)
                .setPositiveButton(getString(R.string.pdfv_link_open), (d, w) -> {
                    try {
                        Intent i = new Intent(mailTo ? Intent.ACTION_SENDTO : Intent.ACTION_VIEW, target);
                        if (!mailTo) i.addCategory(Intent.CATEGORY_BROWSABLE);
                        startActivity(i);
                    } catch (ActivityNotFoundException e) {
                        toastLong(R.string.pdfv_link_no_app);
                    } catch (Exception e) {
                        toast(R.string.pdfv_link_bad);
                    }
                })
                .setNegativeButton(getString(R.string.ui_language_cancel), null)
                .show();
    }

    private void showOutline() {
        whenStructure(() -> PdfPanels.outline(this, structure.outline, this::goToPage));
    }

    private void showThumbnails() {
        if (pageCount == 0 || view == null) {
            toast(R.string.pdfv_open_first);
            return;
        }
        PdfPanels.thumbnails(this, pageCount, currentPageIndex(), thumbExecutor, (page, width) -> {
            try {
                return renderPageBitmap(page, width, geometry);
            } catch (OutOfMemoryError e) {
                warnMemory(R.string.pdfv_err_memory_render);
                return null;
            } catch (Throwable t) {
                return null;
            }
        }, this::goToPage);
    }

    private void showInfo() {
        whenStructure(() -> {
            PdfStructure s = structure;
            File f = currentFile;
            List<String[]> rows = new ArrayList<>();
            rows.add(new String[]{getString(R.string.pdfv_info_title), s.title});
            rows.add(new String[]{getString(R.string.pdfv_info_name), displayTitle()});
            rows.add(new String[]{getString(R.string.pdfv_info_size), f == null ? null : Formatter.formatFileSize(this, f.length())});
            rows.add(new String[]{getString(R.string.pdfv_info_pages), String.valueOf(pageCount)});
            String size = null;
            if (s.widthPt > 0 && s.heightPt > 0) {
                size = getString(R.string.pdfv_page_size_fmt,
                        Math.round(s.widthPt * 25.4f / 72f), Math.round(s.heightPt * 25.4f / 72f));
            }
            rows.add(new String[]{getString(R.string.pdfv_info_page_size), size});
            rows.add(new String[]{getString(R.string.pdfv_info_author), s.author});
            rows.add(new String[]{getString(R.string.pdfv_info_subject), s.subject});
            String maker = s.creator;
            if (s.producer != null && !s.producer.trim().isEmpty()
                    && (maker == null || !maker.trim().equals(s.producer.trim()))) {
                maker = maker == null || maker.trim().isEmpty() ? s.producer : maker + " · " + s.producer;
            }
            rows.add(new String[]{getString(R.string.pdfv_info_creator), maker});
            rows.add(new String[]{getString(R.string.pdfv_info_created), s.created});
            rows.add(new String[]{getString(R.string.pdfv_info_modified), s.modified});
            rows.add(new String[]{getString(R.string.pdfv_info_protected),
                    getString(s.encrypted ? R.string.pdfv_yes : R.string.pdfv_no)});
            PdfPanels.info(this, rows);
        });
    }

    private void askRange(final boolean share, String fromText, String toText) {
        if (pageCount == 0 || currentFile == null) {
            toast(R.string.pdfv_open_first);
            return;
        }
        final int total = pageCount;
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.addView(PdfPanels.text(this, getString(R.string.pdfv_range_hint, total), 13f, false),
                new LinearLayout.LayoutParams(-1, -2));
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        EditText from = newInput(InputType.TYPE_CLASS_NUMBER, getString(R.string.pdfv_range_from));
        EditText to = newInput(InputType.TYPE_CLASS_NUMBER, getString(R.string.pdfv_range_to));
        from.setText(fromText);
        to.setText(toText);
        LinearLayout.LayoutParams lpFrom = new LinearLayout.LayoutParams(0, -2, 1f);
        lpFrom.setMarginEnd(Ui.dp(this, 8));
        row.addView(from, lpFrom);
        row.addView(to, new LinearLayout.LayoutParams(0, -2, 1f));
        LinearLayout.LayoutParams lpRow = new LinearLayout.LayoutParams(-1, -2);
        lpRow.topMargin = Ui.dp(this, 10);
        box.addView(row, lpRow);

        new ClaudeDialog(this)
                .setTitle(getString(share ? R.string.pdfv_share_title : R.string.pdfv_print_title))
                .setView(box)
                .setPositiveButton(getString(share ? R.string.pdfv_share_action : R.string.pdfv_print_action), (d, w) -> {
                    String a = from.getText() == null ? "" : from.getText().toString().trim();
                    String b = to.getText() == null ? "" : to.getText().toString().trim();
                    int f = -1;
                    int t = -1;
                    try {
                        if (a.length() <= 9 && b.length() <= 9) {
                            f = Integer.parseInt(a);
                            t = Integer.parseInt(b);
                        }
                    } catch (NumberFormatException ignored) {
                    }
                    if (f < 1 || t > total || f > t) {
                        Toast.makeText(this, getString(R.string.pdfv_range_invalid, total), Toast.LENGTH_LONG).show();
                        askRange(share, a, b);
                        return;
                    }
                    exportRange(share, f - 1, t - 1);
                })
                .setNegativeButton(getString(R.string.ui_language_cancel), null)
                .show();
    }

    private void exportRange(final boolean share, final int from, final int to) {
        final File src = currentFile;
        if (src == null || !exportBusy.compareAndSet(false, true)) return;
        final String name = displayTitle();
        toast(R.string.pdfv_preparing_pages);
        workExecutor.execute(() -> {
            try {
                File out = PdfExport.range(getApplicationContext(), src, name, from, to);
                ui(() -> {
                    if (share) shareFile(out);
                    else PdfExport.print(this, out, name.replaceAll("(?i)\\.pdf$", ""));
                });
            } catch (OutOfMemoryError e) {
                PdfDocs.clearPool();
                ui(() -> toastLong(R.string.pdfv_err_memory_export));
            } catch (Throwable t) {
                final boolean space = isNoSpace(t);
                ui(() -> toastLong(space ? R.string.pdfv_err_no_space : R.string.pdfv_err_export));
            } finally {
                exportBusy.set(false);
            }
        });
    }

    private void shareFile(File f) {
        try {
            Uri uri = FileProvider.getUriForFile(this, getPackageName() + ".fileprovider", f);
            Intent send = new Intent(Intent.ACTION_SEND);
            send.setType("application/pdf");
            send.putExtra(Intent.EXTRA_STREAM, uri);
            send.setClipData(ClipData.newRawUri("", uri));
            send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(Intent.createChooser(send, getString(R.string.pdfv_share_chooser)));
        } catch (ActivityNotFoundException e) {
            toastLong(R.string.pdfv_link_no_app);
        } catch (Exception e) {
            toastLong(R.string.pdfv_err_export);
        }
    }

    private void saveRecent(final File file, final String title, final String uri) {
        final int gen = docGeneration;
        workExecutor.execute(() -> {
            Bitmap thumb = null;
            try {
                if (destroyed || gen != docGeneration) return;
                String key = PdfDocs.hash(file);
                if (destroyed || gen != docGeneration) return;
                thumb = renderPageBitmap(0, THUMB_WIDTH, PdfGeometry.identity());
                PdfRecents.add(getApplicationContext(), key, title, file,
                        file.length() > RECENT_COPY_LIMIT ? uri : null, thumb);
            } catch (Throwable ignored) {
            } finally {
                if (thumb != null) thumb.recycle();
            }
        });
    }

    private void showRecents(boolean startup) {
        showChooser();
    }

    private void setupEdgeToEdge() {
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        getWindow().setStatusBarColor(Color.TRANSPARENT);
        getWindow().setNavigationBarColor(Color.TRANSPARENT);
        if (Build.VERSION.SDK_INT >= 29) getWindow().setNavigationBarContrastEnforced(false);
        if (Build.VERSION.SDK_INT >= 28) {
            WindowManager.LayoutParams lp = getWindow().getAttributes();
            lp.layoutInDisplayCutoutMode = Build.VERSION.SDK_INT >= 30
                    ? WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                    : WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
            getWindow().setAttributes(lp);
        }
        View root = findViewById(R.id.pdf_root);
        scrimTop = findViewById(R.id.pdf_scrim_top);
        scrimBottom = findViewById(R.id.pdf_scrim_bottom);
        insetsController = WindowCompat.getInsetsController(getWindow(), root);
        insetsController.setSystemBarsBehavior(WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
        boolean light = ColorUtils.calculateLuminance(Ui.attr(this, R.attr.cmBgDeep)) > 0.5;
        insetsController.setAppearanceLightStatusBars(light);
        insetsController.setAppearanceLightNavigationBars(light);
        ViewCompat.setOnApplyWindowInsetsListener(root, (v, insets) -> {
            Insets sb = insets.getInsetsIgnoringVisibility(
                    WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout());
            sysTop = sb.top;
            sysBottom = sb.bottom;
            sysLeft = sb.left;
            sysRight = sb.right;
            applyInsets();
            return insets;
        });
    }

    private int topInset() {
        return sysTop + Ui.dp(this, 72);
    }

    private void applyInsets() {
        if (scrimTop != null) {
            scrimTop.getLayoutParams().height = sysTop;
            scrimTop.requestLayout();
            scrimBottom.getLayoutParams().height = sysBottom;
            scrimBottom.requestLayout();
        }
        if (topChrome != null) {
            topChrome.setPadding(sysLeft + Ui.dp(this, 10), sysTop + Ui.dp(this, 8),
                    sysRight + Ui.dp(this, 10), Ui.dp(this, 4));
        }
        if (navBar != null) {
            FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) navBar.getLayoutParams();
            lp.bottomMargin = Ui.dp(this, 14) + sysBottom;
            lp.leftMargin = Ui.dp(this, 14) + sysLeft;
            lp.rightMargin = Ui.dp(this, 14) + sysRight;
            navBar.setLayoutParams(lp);
        }
        if (pageIndicator != null) {
            FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) pageIndicator.getLayoutParams();
            lp.bottomMargin = Ui.dp(this, 18) + sysBottom;
            pageIndicator.setLayoutParams(lp);
        }
        if (chooserColumn != null) chooserColumn.setPadding(sysLeft, sysTop, sysRight, sysBottom);
        if (view != null) view.setTopInset(topInset());
    }

    private void applyImmersiveBars(boolean on) {
        immersiveWanted = on;
        if (scrimTop != null) {
            scrimTop.setVisibility(on ? View.GONE : View.VISIBLE);
            scrimBottom.setVisibility(on ? View.GONE : View.VISIBLE);
        }
        if (insetsController == null) return;
        if (on) insetsController.hide(WindowInsetsCompat.Type.systemBars());
        else insetsController.show(WindowInsetsCompat.Type.systemBars());
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus && immersiveWanted) applyImmersiveBars(true);
    }

    private void bindChooser() {
        chooserBox = findViewById(R.id.pdf_chooser);
        chooserColumn = findViewById(R.id.chooser_column);
        chooserRecents = findViewById(R.id.chooser_recents);
        chooserRecentLabel = findViewById(R.id.chooser_recent_label);
        chooserEmpty = findViewById(R.id.chooser_empty);
        View open = findViewById(R.id.chooser_open);
        open.setOnClickListener(v -> launchPicker());
        Ui.applyPressFeedback(open);
        ((MaterialToolbar) findViewById(R.id.chooser_toolbar)).setNavigationOnClickListener(v -> {
            if (renderer != null) hideChooser();
            else finish();
        });
        chooserBackCallback = new OnBackPressedCallback(false) {
            @Override
            public void handleOnBackPressed() {
                hideChooser();
            }
        };
        getOnBackPressedDispatcher().addCallback(this, chooserBackCallback);
        applyInsets();
    }

    private boolean chooserShown() {
        return chooserBox != null && chooserBox.getVisibility() == View.VISIBLE;
    }

    private void showChooser() {
        if (isFinishing() || isDestroyed() || chooserBox == null) return;
        dismissSelection();
        List<PdfRecents.Item> items = PdfRecents.list(this);
        chooserRecents.removeAllViews();
        boolean none = items.isEmpty();
        chooserRecentLabel.setVisibility(none ? View.GONE : View.VISIBLE);
        chooserRecents.setVisibility(none ? View.GONE : View.VISIBLE);
        chooserEmpty.setVisibility(none ? View.VISIBLE : View.GONE);
        for (int i = 0; i < items.size(); i++) {
            final PdfRecents.Item item = items.get(i);
            chooserRecents.addView(recentRow(item));
        }
        loadingBox.setVisibility(View.GONE);
        emptyBox.setVisibility(View.GONE);
        chooserBox.setVisibility(View.VISIBLE);
        chooserBackCallback.setEnabled(renderer != null);
        applyChrome();
    }

    private void hideChooser() {
        if (chooserBox == null) return;
        chooserBox.setVisibility(View.GONE);
        chooserBackCallback.setEnabled(false);
        applyChrome();
    }

    private View recentRow(final PdfRecents.Item item) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setBackgroundResource(R.drawable.bg_glass_card_pressed);
        LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(-1, -2);
        rowLp.bottomMargin = Ui.dp(this, 10);
        row.setLayoutParams(rowLp);
        row.setMinimumHeight(Ui.dp(this, 68));
        row.setPadding(Ui.dp(this, 14), Ui.dp(this, 8), Ui.dp(this, 12), Ui.dp(this, 8));
        row.setClickable(true);
        row.setFocusable(true);
        android.util.TypedValue tv = new android.util.TypedValue();
        ImageView image = new ImageView(this);
        image.setBackgroundColor(Color.WHITE);
        image.setScaleType(ImageView.ScaleType.CENTER_CROP);
        final int radius = Ui.dp(this, 8);
        image.setClipToOutline(true);
        image.setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View v, Outline o) {
                o.setRoundRect(0, 0, v.getWidth(), v.getHeight(), radius);
            }
        });
        Bitmap b = PdfRecents.thumb(this, item.key);
        if (b != null) {
            image.setImageBitmap(b);
        } else {
            image.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
            image.setPadding(Ui.dp(this, 10), Ui.dp(this, 10), Ui.dp(this, 10), Ui.dp(this, 10));
            image.setImageResource(R.drawable.ic_pdf);
            image.setImageTintList(android.content.res.ColorStateList.valueOf(Ui.attr(this, R.attr.cmPrimary)));
            image.setBackgroundResource(R.drawable.bg_icon_chip);
        }
        row.addView(image, new LinearLayout.LayoutParams(Ui.dp(this, 40), Ui.dp(this, 52)));
        TextView t = new TextView(this);
        t.setText(item.title);
        t.setTextSize(15f);
        t.setTypeface(t.getTypeface(), android.graphics.Typeface.BOLD);
        t.setMaxLines(2);
        t.setEllipsize(android.text.TextUtils.TruncateAt.MIDDLE);
        t.setTextColor(getColor(R.color.text_primary));
        t.setTextDirection(View.TEXT_DIRECTION_FIRST_STRONG);
        t.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START);
        LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(0, -2, 1f);
        tl.setMarginStart(Ui.dp(this, 14));
        tl.setMarginEnd(Ui.dp(this, 8));
        row.addView(t, tl);
        ImageView chev = new ImageView(this);
        chev.setImageResource(R.drawable.ic_chevron_end);
        chev.setImageTintList(android.content.res.ColorStateList.valueOf(getColor(R.color.text_tertiary)));
        chev.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        row.addView(chev, new LinearLayout.LayoutParams(Ui.dp(this, 20), Ui.dp(this, 20)));
        row.setOnClickListener(v -> openRecent(item));
        return row;
    }

    private void openRecent(PdfRecents.Item item) {
        if (item.uri != null) {
            importAndLoad(Uri.parse(item.uri), false);
        } else if (item.path != null && new File(item.path).isFile()) {
            sourceUri = null;
            loadFile(new File(item.path), item.title, null);
        } else {
            showError(getString(R.string.pdfv_open_failed_title), getString(R.string.pdfv_recent_unavailable));
        }
    }

    private void saveCurrentFileCopy() {
        if (currentFile == null || !currentFile.exists()) {
            toast(R.string.pdfv_save_none);
            return;
        }
        pendingSaveSource = currentFile;
        String suggested = displayTitle();
        if (!suggested.toLowerCase(Locale.ROOT).endsWith(".pdf")) suggested = suggested + ".pdf";
        try {
            createDocumentLauncher.launch(suggested);
        } catch (Exception e) {
            pendingSaveSource = null;
            toast(R.string.pdfv_save_window_failed);
        }
    }

    private void onSaveDestinationChosen(Uri destination) {
        if (destination == null || pendingSaveSource == null) return;
        final File src = pendingSaveSource;
        pendingSaveSource = null;
        loadExecutor.execute(() -> {
            try (InputStream in = new FileInputStream(src);
                 OutputStream out = getContentResolver().openOutputStream(destination)) {
                if (out == null) throw new IOException("destination");
                byte[] buf = new byte[16 * 1024];
                int n;
                while ((n = in.read(buf)) != -1) out.write(buf, 0, n);
                ui(() -> toast(R.string.pdfv_saved));
            } catch (Exception e) {
                final boolean space = isNoSpace(e);
                ui(() -> toastLong(space ? R.string.pdfv_err_no_space : R.string.pdfv_save_failed));
            }
        });
    }

    private void hideChooserQuiet() {
        if (chooserBox != null) chooserBox.setVisibility(View.GONE);
        if (chooserBackCallback != null) chooserBackCallback.setEnabled(false);
    }

    private void showLoading(String text) {
        loadingText.setText(text);
        hideChooserQuiet();
        loadingBox.setVisibility(View.VISIBLE);
        emptyBox.setVisibility(View.GONE);
        host.setVisibility(View.GONE);
        pageIndicator.setVisibility(View.GONE);
        applyChrome();
    }

    private void showError(String title, String body) {
        DiagLog.w("pdf", "error shown: " + title);
        if (isFinishing() || isDestroyed()) return;
        hideChooserQuiet();
        loadingBox.setVisibility(View.GONE);
        host.setVisibility(View.GONE);
        pageIndicator.setVisibility(View.GONE);
        emptyBox.setVisibility(View.VISIBLE);
        ((ImageView) emptyBox.findViewById(R.id.empty_icon)).setImageResource(R.drawable.ic_pdf);
        ((TextView) emptyBox.findViewById(R.id.empty_title)).setText(title);
        ((TextView) emptyBox.findViewById(R.id.empty_body)).setText(body);
        TextView action = emptyBox.findViewById(R.id.empty_action);
        action.setText(getString(R.string.pdfv_pick_another));
        action.setOnClickListener(v -> launchPicker());
        applyChrome();
    }

    private String queryDisplayName(Uri uri) {
        try (Cursor c = getContentResolver().query(uri, null, null, null, null)) {
            if (c != null && c.moveToFirst()) {
                int idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                if (idx >= 0) {
                    String name = c.getString(idx);
                    if (name != null && !name.trim().isEmpty()) return name.trim();
                }
            }
        } catch (Exception ignored) {
        }
        String path = uri.getLastPathSegment();
        return path != null ? path : getString(R.string.ui_pdf_file);
    }

    private long querySize(Uri uri) {
        try (Cursor c = getContentResolver().query(uri, null, null, null, null)) {
            if (c != null && c.moveToFirst()) {
                int idx = c.getColumnIndex(OpenableColumns.SIZE);
                if (idx >= 0 && !c.isNull(idx)) return c.getLong(idx);
            }
        } catch (Exception ignored) {
        }
        return -1;
    }

    private void releaseRenderer() {
        synchronized (renderLock) {
            closeQuietly(renderer, descriptor);
            renderer = null;
            descriptor = null;
        }
    }

    private static void closeQuietly(PdfRenderer r, ParcelFileDescriptor pfd) {
        if (r != null) {
            try {
                r.close();
            } catch (Exception ignored) {
            }
        }
        if (pfd != null) {
            try {
                pfd.close();
            } catch (Exception ignored) {
            }
        }
    }

    private void bindChrome() {
        topChrome = findViewById(R.id.top_chrome);
        searchBar = findViewById(R.id.pdf_search_bar);
        searchInput = findViewById(R.id.search_input);
        searchCount = findViewById(R.id.search_count);
        navBar = findViewById(R.id.pdf_nav_bar);
        navSeek = findViewById(R.id.nav_seek);
        navLabel = findViewById(R.id.nav_label);

        navLabel.setMinHeight(Ui.dp(this, 40));
        navLabel.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        navLabel.setOnClickListener(v -> showThumbnails());
        Ui.applyPressFeedback(navLabel);

        findViewById(R.id.search_close).setOnClickListener(v -> hideSearchBar());
        findViewById(R.id.search_prev).setOnClickListener(v -> stepHit(-1));
        findViewById(R.id.search_next).setOnClickListener(v -> stepHit(+1));
        searchInput.setOnEditorActionListener((tv, actionId, event) -> {
            boolean enter = event != null && event.getKeyCode() == KeyEvent.KEYCODE_ENTER
                    && event.getAction() == KeyEvent.ACTION_DOWN;
            if (actionId == EditorInfo.IME_ACTION_SEARCH || actionId == EditorInfo.IME_ACTION_DONE || enter) {
                startSearch(tv.getText() == null ? "" : tv.getText().toString());
                return true;
            }
            return false;
        });

        navSeek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar sb, int progress, boolean fromUser) {
                if (!fromUser || pageCount == 0 || view == null) return;
                int p = Math.max(0, Math.min(pageCount - 1, progress));
                view.scrollToPage(p);
                navLabel.setText(BidiText.fix((p + 1) + " / " + pageCount));
            }

            @Override
            public void onStartTrackingTouch(SeekBar sb) {
                seekDragging = true;
            }

            @Override
            public void onStopTrackingTouch(SeekBar sb) {
                seekDragging = false;
                updateIndicator();
            }
        });

        backCallback = new OnBackPressedCallback(false) {
            @Override
            public void handleOnBackPressed() {
                hideSearchBar();
            }
        };
        getOnBackPressedDispatcher().addCallback(this, backCallback);
    }

    private void toggleChrome() {
        chromeVisible = !chromeVisible;
        if (searchBar.getVisibility() == View.VISIBLE) chromeVisible = true;
        applyChrome();
    }

    private void applyChrome() {
        if (topChrome == null || navBar == null) return;
        boolean chooser = chooserShown();
        boolean docShown = host.getVisibility() == View.VISIBLE && pageCount > 0;
        boolean searchOn = searchBar.getVisibility() == View.VISIBLE;
        boolean topShow = !chooser && (chromeVisible || searchOn || !docShown);
        boolean navShow = !chooser && docShown && chromeVisible && !searchOn;
        fadeSlide(topChrome, topShow, -Ui.dp(this, 22));
        fadeSlide(navBar, navShow, Ui.dp(this, 22));
        applyImmersiveBars(!chooser && docShown && !chromeVisible && !searchOn);
    }

    private void fadeSlide(final View v, boolean show, float dy) {
        Spring.on(v).cancel();
        boolean anim = Motion.animationsEnabled(this);
        if (show) {
            if (v.getVisibility() != View.VISIBLE) {
                v.setAlpha(anim ? 0f : 1f);
                v.setTranslationY(anim ? dy : 0f);
                v.setVisibility(View.VISIBLE);
            }
            if (anim) {
                Spring.on(v).alpha(1f).translationY(0f).setDuration(200)
                        .setInterpolator(new DecelerateInterpolator()).start();
            } else {
                v.setAlpha(1f);
                v.setTranslationY(0f);
            }
        } else {
            if (v.getVisibility() != View.VISIBLE) return;
            if (!anim) {
                v.setVisibility(View.GONE);
                return;
            }
            Spring.on(v).alpha(0f).translationY(dy).setDuration(170).withEndAction(() -> {
                if (v.getAlpha() <= 0.01f) v.setVisibility(View.GONE);
            }).start();
        }
    }

    private String migrateDocKey(String legacy) {
        String fresh;
        try {
            java.security.MessageDigest md = java.security.MessageDigest.getInstance("SHA-256");
            StringBuilder sb = new StringBuilder();
            for (byte b : md.digest(legacy.getBytes(java.nio.charset.StandardCharsets.UTF_8))) sb.append(String.format(Locale.ROOT, "%02x", b & 0xff));
            fresh = sb.substring(0, 32);
        } catch (java.security.NoSuchAlgorithmException e) {
            return legacy;
        }
        if (prefs == null || prefs.contains("pg_" + fresh) || prefs.contains("bm_" + fresh) || prefs.contains("rot_" + fresh)) return fresh;
        SharedPreferences.Editor e = prefs.edit();
        boolean moved = false;
        String[] ints = {"rot_", "pg_"};
        for (String k : ints) {
            if (prefs.contains(k + legacy)) {
                e.putInt(k + fresh, prefs.getInt(k + legacy, 0)).remove(k + legacy);
                moved = true;
            }
        }
        String[] strs = {"crop_", "bm_"};
        for (String k : strs) {
            if (prefs.contains(k + legacy)) {
                e.putString(k + fresh, prefs.getString(k + legacy, null)).remove(k + legacy);
                moved = true;
            }
        }
        if (prefs.contains("cropon_" + legacy)) {
            e.putBoolean("cropon_" + fresh, prefs.getBoolean("cropon_" + legacy, false)).remove("cropon_" + legacy);
            moved = true;
        }
        if (moved) e.apply();
        return fresh;
    }

    private void saveReadingPosition() {
        if (prefs == null || docKey.isEmpty() || pageCount == 0 || view == null) return;
        int pos = currentPageIndex();
        prefs.edit().putInt("pg_" + docKey, pos >= pageCount - 1 ? 0 : pos).apply();
    }

    private void loadBookmarks() {
        bookmarks.clear();
        String raw = prefs.getString("bm_" + docKey, "");
        if (raw == null) return;
        for (String part : raw.split(",")) {
            try {
                if (!part.trim().isEmpty()) bookmarks.add(Integer.parseInt(part.trim()));
            } catch (NumberFormatException ignored) {
            }
        }
    }

    private void saveBookmarks() {
        StringBuilder sb = new StringBuilder();
        for (int p : bookmarks) {
            if (sb.length() > 0) sb.append(',');
            sb.append(p);
        }
        prefs.edit().putString("bm_" + docKey, sb.toString()).apply();
    }

    private void toggleBookmark() {
        if (pageCount == 0) {
            toast(R.string.pdfv_open_first);
            return;
        }
        int page = currentPageIndex();
        if (bookmarks.contains(page)) {
            bookmarks.remove(page);
            Toast.makeText(this, getString(R.string.pdfv_bm_removed, page + 1), Toast.LENGTH_SHORT).show();
        } else {
            bookmarks.add(page);
            Toast.makeText(this, getString(R.string.pdfv_bm_added, page + 1), Toast.LENGTH_SHORT).show();
        }
        saveBookmarks();
        syncMarks();
        if (view != null) view.setBookmarks(bookmarks, Ui.attr(this, R.attr.cmPrimary));
    }

    private void showBookmarksDialog() {
        if (pageCount == 0) {
            toast(R.string.pdfv_open_first);
            return;
        }
        if (bookmarks.isEmpty()) {
            toastLong(R.string.pdfv_bm_none);
            return;
        }
        final List<Integer> pagesList = new ArrayList<>(bookmarks);
        String[] labels = new String[pagesList.size()];
        for (int i = 0; i < labels.length; i++) labels[i] = getString(R.string.pdft_page_n, pagesList.get(i) + 1);
        new ClaudeDialog(this)
                .setTitle(getString(R.string.ui_bookmarks))
                .setItems(labels, (d, which) -> goToPage(pagesList.get(which)))
                .setNegativeButton(getString(R.string.ui_tr_close), null)
                .show();
    }

    private void showSearchBar() {
        if (pageCount == 0 || currentFile == null) {
            toast(R.string.pdfv_open_first);
            return;
        }
        chromeVisible = true;
        searchBar.setVisibility(View.VISIBLE);
        backCallback.setEnabled(true);
        applyChrome();
        searchInput.requestFocus();
        searchInput.postDelayed(() -> {
            InputMethodManager imm = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
            if (imm != null) imm.showSoftInput(searchInput, InputMethodManager.SHOW_IMPLICIT);
        }, 150);
    }

    private void hideSearchBar() {
        searchBar.setVisibility(View.GONE);
        backCallback.setEnabled(false);
        resetSearchState();
        hideKeyboard();
        applyChrome();
    }

    private void hideKeyboard() {
        InputMethodManager imm = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
        if (imm != null && searchInput != null) imm.hideSoftInputFromWindow(searchInput.getWindowToken(), 0);
    }

    private void resetSearchState() {
        searchToken.incrementAndGet();
        hits.clear();
        hitIndex = -1;
        if (searchCount != null) searchCount.setText("");
        refreshSearchHighlights();
    }

    private void startSearch(String raw) {
        final String q = raw == null ? "" : raw.trim();
        if (q.length() < 2) {
            toast(R.string.pdfv_search_min);
            return;
        }
        if (currentFile == null) return;
        hideKeyboard();
        resetSearchState();
        final int my = searchToken.get();
        final File file = currentFile;
        searchCount.setText("...");
        textExecutor.execute(() -> {
            try {
                PdfSearchEngine.run(getApplicationContext(), file, q, searchToken, my, new PdfSearchEngine.Listener() {
                    @Override
                    public void onHit(PdfSearchEngine.Hit hit) {
                        runOnUiThread(() -> {
                            if (my != searchToken.get() || isFinishing() || isDestroyed()) return;
                            hits.add(hit);
                            if (hitIndex < 0) goToHit(0);
                            else {
                                updateSearchCount(false);
                                refreshSearchHighlights();
                            }
                        });
                    }

                    @Override
                    public void onProgress(int done, int total) {
                        runOnUiThread(() -> {
                            if (my != searchToken.get() || isFinishing() || isDestroyed()) return;
                            if (hits.isEmpty()) searchCount.setText(BidiText.fix(done + "/" + total));
                        });
                    }

                    @Override
                    public void onDone(int totalHits, boolean truncated) {
                        runOnUiThread(() -> {
                            if (my != searchToken.get() || isFinishing() || isDestroyed()) return;
                            if (hits.isEmpty()) {
                                searchCount.setText(getString(R.string.pdfv_no_results));
                                Toast.makeText(PdfViewerActivity.this,
                                        getString(R.string.pdfv_not_found, q), Toast.LENGTH_LONG).show();
                            } else {
                                updateSearchCount(true);
                            }
                        });
                    }

                    @Override
                    public void onError(String message) {
                        runOnUiThread(() -> {
                            if (my != searchToken.get() || isFinishing() || isDestroyed()) return;
                            searchCount.setText("");
                            toastLong(looksLikeMemory(message) ? R.string.pdfv_err_memory_search : R.string.pdfv_search_failed);
                        });
                    }
                });
            } catch (OutOfMemoryError e) {
                PdfDocs.clearPool();
                runOnUiThread(() -> {
                    if (my != searchToken.get() || isFinishing() || isDestroyed()) return;
                    searchCount.setText("");
                    toastLong(R.string.pdfv_err_memory_search);
                });
            }
        });
    }

    private void updateSearchCount(boolean finished) {
        if (hits.isEmpty()) return;
        String suffix = (!finished && hits.size() >= PdfSearchEngine.MAX_HITS) ? "+" : "";
        searchCount.setText(BidiText.fix((hitIndex + 1) + " / " + hits.size() + suffix));
    }

    private void stepHit(int dir) {
        if (hits.isEmpty()) {
            String q = searchInput.getText() == null ? "" : searchInput.getText().toString();
            if (!q.trim().isEmpty()) startSearch(q);
            return;
        }
        int n = hits.size();
        goToHit(((hitIndex + dir) % n + n) % n);
    }

    private void goToHit(int i) {
        if (i < 0 || i >= hits.size() || view == null) return;
        hitIndex = i;
        PdfSearchEngine.Hit h = hits.get(i);
        view.revealRect(h.page, h.rects.get(0));
        updateSearchCount(false);
        refreshSearchHighlights();
        updateIndicator();
    }

    private void refreshSearchHighlights() {
        if (view == null) return;
        if (hits.isEmpty()) {
            view.setSearchHighlights(null, null);
            return;
        }
        SparseArray<List<RectF>> others = new SparseArray<>();
        SparseArray<List<RectF>> current = new SparseArray<>();
        for (int i = 0; i < hits.size(); i++) {
            PdfSearchEngine.Hit h = hits.get(i);
            SparseArray<List<RectF>> target = i == hitIndex ? current : others;
            List<RectF> list = target.get(h.page);
            if (list == null) {
                list = new ArrayList<>();
                target.put(h.page, list);
            }
            list.addAll(h.rects);
        }
        view.setSearchHighlights(others, current);
    }

    private final PdfPagesView.TextProvider selectionTextProvider = index -> {
        synchronized (selectionLock) {
            File f = currentFile;
            if (destroyed || f == null) return null;
            try {
                if (selectionSource == null || selectionFile != f) {
                    if (selectionSource != null) selectionSource.close();
                    selectionSource = null;
                    selectionSource = PdfTextSource.Source.open(getApplicationContext(), f);
                    selectionFile = f;
                }
                return selectionSource.page(index).words;
            } catch (Throwable t) {
                return null;
            }
        }
    };

    private final PdfSelectionUi.Actions selectionActions = new PdfSelectionUi.Actions() {
        @Override
        public void onSearch(String text) {
            searchFromSelection(text);
        }

        @Override
        public void onDismissRequested() {
            dismissSelection();
        }

        @Override
        public void onBubbleVisibility(boolean visible) {
            if (selectionBack != null) selectionBack.setEnabled(visible || (view != null && view.hasSelection()));
        }

        @Override
        public void onTranslatePage() {
            translateCurrentPage();
        }

        @Override
        public void onSaveNote(String original, String translation, String targetName) {
            NoteSaver.show(PdfViewerActivity.this, displayTitle(), view != null ? view.getCurrentPage() : -1, original, translation, targetName);
        }
    };

    private void translateCurrentPage() {
        if (view == null || currentFile == null || pageCount == 0) return;
        final int page = view.getCurrentPage();
        final File file = currentFile;
        final int gen = docGeneration;
        dismissSelection();
        textExecutor.execute(() -> {
            List<PdfTextSource.Word> words = selectionTextProvider.words(page);
            List<PdfTextSource.Word> prev = page > 0 ? selectionTextProvider.words(page - 1) : null;
            List<PdfTextSource.Word> next = page + 1 < pageCount ? selectionTextProvider.words(page + 1) : null;
            final List<String> paragraphs = TextCleaner.paragraphs(words, prev, next);
            String h = "";
            try {
                h = PdfDocs.hash(file);
            } catch (Throwable ignored) {
            }
            final String hash = h;
            uiHandler.post(() -> {
                if (destroyed || gen != docGeneration) return;
                if (paragraphs.isEmpty()) {
                    Toast.makeText(this, R.string.ocr_tr_no_text, Toast.LENGTH_LONG).show();
                    return;
                }
                PageTranslateSheet.show(this, translator, prefs, hash, displayTitle(), page, false, paragraphs);
            });
        });
    }

    private void dismissSelection() {
        if (selectionUi != null) selectionUi.reset();
        if (view != null) view.clearSelection();
        if (selectionBack != null) selectionBack.setEnabled(false);
    }

    private void searchFromSelection(String raw) {
        if (raw == null || currentFile == null || pageCount == 0) return;
        String q = raw.replaceAll("\\s+", " ").trim();
        int a = 0;
        int b = q.length();
        while (a < b && !Character.isLetterOrDigit(q.charAt(a))) a++;
        while (b > a && !Character.isLetterOrDigit(q.charAt(b - 1))) b--;
        q = q.substring(a, b);
        if (q.length() > 200) q = q.substring(0, 200).trim();
        dismissSelection();
        if (q.length() < 2) {
            toast(R.string.pdfv_search_min);
            return;
        }
        chromeVisible = true;
        searchBar.setVisibility(View.VISIBLE);
        backCallback.setEnabled(true);
        applyChrome();
        searchInput.setText(q);
        searchInput.setSelection(searchInput.getText().length());
        startSearch(q);
    }

    private void initOcrUi() {
        float d = getResources().getDisplayMetrics().density;
        uncertainPaint.setStyle(Paint.Style.STROKE);
        uncertainPaint.setStrokeWidth(1.6f * d);
        uncertainPaint.setColor(Ui.attr(this, R.attr.cmAccent));
        uncertainPaint.setPathEffect(new DashPathEffect(new float[]{4f * d, 3f * d}, 0f));
        regionFill.setStyle(Paint.Style.FILL);
        regionFill.setColor((Ui.attr(this, R.attr.cmPrimary) & 0x00FFFFFF) | 0x26000000);
        regionStroke.setStyle(Paint.Style.STROKE);
        regionStroke.setStrokeWidth(2f * d);
        regionStroke.setColor(Ui.attr(this, R.attr.cmPrimary));
        ViewGroup root = findViewById(R.id.pdf_root);
        ocrChip = getLayoutInflater().inflate(R.layout.view_pdf_ocr_status, root, false);
        ocrChipText = ocrChip.findViewById(R.id.pdf_ocr_chip_text);
        ocrChip.findViewById(R.id.pdf_ocr_chip_cancel).setOnClickListener(v -> stopOcr());
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.gravity = Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL;
        lp.bottomMargin = Math.round(112 * d);
        ocrChip.setVisibility(View.GONE);
        root.addView(ocrChip, lp);
    }

    private void closeOcr() {
        if (ocrQueue != null) ocrQueue.close();
        ocrQueue = null;
        ocrHash = "";
        ocrFullStarted = false;
        uncertainBoxes.clear();
        if (ocrChip != null) ocrChip.setVisibility(View.GONE);
    }

    private void startOcr(final File file) {
        closeOcr();
        final int gen = docGeneration;
        ocrErrorShown = false;
        textExecutor.execute(() -> {
            final String hash;
            try {
                hash = PdfDocs.hash(file);
            } catch (Throwable t) {
                return;
            }
            uiHandler.postDelayed(() -> {
                if (destroyed || gen != docGeneration) return;
                ocrHash = hash;
                ocrQueue = new OcrQueue(getApplicationContext(), file, hash, ocrListener);
                int page = view != null ? view.getCurrentPage() : 0;
                ensureUncertain(page);
                if (OcrSettings.autoRun(this)) ocrQueue.start(page, false);
            }, 1200L);
        });
    }

    private void onOcrFocus(int page) {
        if (ocrQueue == null) return;
        ocrQueue.setFocus(page);
        ensureUncertain(page);
    }

    private void ensureUncertain(final int page) {
        if (ocrHash.isEmpty() || page < 0) return;
        for (int p = Math.max(0, page - 1); p <= page + 1 && p < pageCount; p++) {
            if (uncertainBoxes.indexOfKey(p) >= 0) continue;
            uncertainBoxes.put(p, new ArrayList<>());
            refreshUncertain(p);
        }
    }

    private void refreshUncertain(final int page) {
        final String hash = ocrHash;
        final int gen = docGeneration;
        if (hash.isEmpty()) return;
        textExecutor.execute(() -> {
            final List<RectF> out = new ArrayList<>();
            for (PdfTextSource.Word w : OcrEngine.words(getApplicationContext(), hash, page)) {
                if (w.conf >= 0 && w.conf < OcrText.UNCERTAIN_BELOW) out.add(new RectF(w.box));
            }
            uiHandler.post(() -> {
                if (destroyed || gen != docGeneration) return;
                uncertainBoxes.put(page, out);
                if (view != null) view.invalidate();
            });
        });
    }

    private final OcrQueue.Listener ocrListener = new OcrQueue.Listener() {
        @Override
        public void onPage(int page) {
            if (view != null) view.invalidateWords(page);
            refreshUncertain(page);
            if (!ocrFullStarted && ocrQueue != null && OcrSettings.autoRun(PdfViewerActivity.this)) {
                ocrFullStarted = true;
                ocrQueue.start(view != null ? view.getCurrentPage() : page, true);
            }
        }

        @Override
        public void onWork(int page) {
            if (ocrChip == null || ocrChipText == null) return;
            if (ocrQueue != null && ocrQueue.isFull()) return;
            ocrChipText.setText(BidiText.fix(getString(R.string.ocr_chip_reading, page + 1)));
            ocrChip.setVisibility(View.VISIBLE);
        }

        @Override
        public void onProgress(int done, int total, boolean full) {
            if (ocrChip == null || ocrChipText == null) return;
            if (full && total > 0 && done < total) {
                ocrChipText.setText(BidiText.fix(getString(R.string.ocr_chip_progress, done, total)));
                ocrChip.setVisibility(View.VISIBLE);
            }
        }

        @Override
        public void onIdle() {
            if (ocrChip != null) ocrChip.setVisibility(View.GONE);
        }

        @Override
        public void onNeedsModels() {
            if (ocrChip != null) ocrChip.setVisibility(View.GONE);
            Toast.makeText(PdfViewerActivity.this, R.string.ocr_need_models, Toast.LENGTH_LONG).show();
        }

        @Override
        public void onError(int page) {
            if (ocrChip != null) ocrChip.setVisibility(View.GONE);
            if (!ocrErrorShown) {
                ocrErrorShown = true;
                Toast.makeText(PdfViewerActivity.this, R.string.ocr_failed, Toast.LENGTH_SHORT).show();
            }
        }
    };

    private void startFullOcr() {
        if (ocrQueue == null || view == null) return;
        ocrFullStarted = true;
        ocrQueue.start(view.getCurrentPage(), true);
    }

    private void stopOcr() {
        if (ocrQueue != null) ocrQueue.cancelAll();
        if (ocrChip != null) ocrChip.setVisibility(View.GONE);
    }

    private void showOcrRerun() {
        if (ocrQueue == null || view == null || ocrHash.isEmpty()) return;
        final int page = view.getCurrentPage();
        OcrDialogs.showRerun(this, ocrHash, page, o -> {
            ocrFullStarted = true;
            ocrQueue.rerun(page, o);
        });
    }

    private void beginRegionOcr() {
        if (ocrQueue == null || view == null) return;
        dismissSelection();
        clipMode = false;
        regionMode = true;
        regionPage = -1;
        Toast.makeText(this, R.string.ocr_region_hint, Toast.LENGTH_SHORT).show();
    }

    private boolean clipMode;
    private void syncMarks() {
        final File source = currentFile;
        if (source == null) return;
        final List<Integer> marks = new ArrayList<>(bookmarks);
        workExecutor.execute(() -> {
            try {
                BookStore.setMarks(getApplicationContext(), PdfDocs.hash(source) + ".pdf", marks);
            } catch (IOException ignored) {
            }
        });
    }

    private void restoreMarks(final File source) {
        final int gen = docGeneration;
        workExecutor.execute(() -> {
            try {
                if (destroyed || gen != docGeneration) return;
                org.json.JSONObject book = BookStore.find(getApplicationContext(), PdfDocs.hash(source) + ".pdf");
                org.json.JSONArray saved = book == null ? null : book.optJSONArray("m");
                if (saved == null || saved.length() == 0) return;
                ui(() -> {
                    if (gen != docGeneration || !bookmarks.isEmpty()) return;
                    for (int i = 0; i < saved.length(); i++) bookmarks.add(saved.optInt(i));
                    saveBookmarks();
                    if (view != null) view.setBookmarks(bookmarks, Ui.attr(this, R.attr.cmPrimary));
                });
            } catch (IOException ignored) {
            }
        });
    }

    private String sectionAt(int page) {
        String title = "";
        int best = -1;
        if (structure != null) {
            for (PdfStructure.Entry e : structure.outline) {
                if (e.page >= 0 && e.page <= page && e.page >= best) {
                    best = e.page;
                    title = e.title == null ? "" : e.title.trim();
                }
            }
        }
        return title;
    }

    private void keepBook(java.util.function.Consumer<String> then) {
        final File source = currentFile;
        final String title = displayTitle();
        final List<PdfStructure.Entry> outline = structure == null ? null : new ArrayList<>(structure.outline);
        final List<Integer> marks = new ArrayList<>(bookmarks);
        loadExecutor.execute(() -> {
            String src = BookStore.add(getApplicationContext(), source, title, outline, marks);
            ui(() -> {
                if (src == null) toast(R.string.notes_failed);
                else then.accept(src);
            });
        });
    }

    private void addToShelf() {
        if (view == null || currentFile == null || pageCount == 0) {
            toast(R.string.pdfv_open_first);
            return;
        }
        keepBook(src -> ShelfUi.choose(this, src, () -> { }));
    }

    private void addToIndex() {
        if (view == null || currentFile == null || pageCount == 0) {
            toast(R.string.pdfv_open_first);
            return;
        }
        final int page = currentPageIndex();
        final int gen = docGeneration;
        final android.widget.EditText name = new android.widget.EditText(this);
        name.setHint(R.string.notes_name);
        name.setSingleLine(true);
        name.setText(sectionAt(page));
        name.selectAll();
        FrameLayout box = new FrameLayout(this);
        int pad = Ui.dp(this, 20);
        box.setPadding(pad, 0, pad, 0);
        box.addView(name);
        new com.google.android.material.dialog.MaterialAlertDialogBuilder(this)
                .setTitle(getString(R.string.index_add_page, page + 1))
                .setView(box)
                .setPositiveButton(R.string.notes_save, (d, w) -> {
                    String title = name.getText().toString().trim();
                    if (title.isEmpty() || gen != docGeneration) return;
                    keepBook(src -> {
                        if (BookStore.addEntry(getApplicationContext(), src, title, page)) {
                            Toast.makeText(this, getString(R.string.index_added, title, page + 1),
                                    Toast.LENGTH_SHORT).show();
                        } else {
                            toast(R.string.notes_failed);
                        }
                    });
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private int clipPage = -1;

    private void beginClip() {
        if (view == null || currentFile == null || pageCount == 0) return;
        dismissSelection();
        clipMode = true;
        regionMode = true;
        regionPage = -1;
        Toast.makeText(this, R.string.clip_hint, Toast.LENGTH_SHORT).show();
    }

    /** Saves the selected area as a note that remembers its book and page. */
    private void saveClip(int page, RectF region) {
        File source = currentFile;
        String title = String.valueOf(titleView.getText());
        loadExecutor.execute(() -> {
            boolean ok = false;
            try {
                String name = BookStore.copy(getApplicationContext(), source);
                try (ParcelFileDescriptor fd = ParcelFileDescriptor.open(source, ParcelFileDescriptor.MODE_READ_ONLY);
                     android.graphics.pdf.PdfRenderer renderer = PdfDocs.newRenderer(fd, PdfDocs.password(source));
                     android.graphics.pdf.PdfRenderer.Page p = renderer.openPage(page)) {
                    int w = 1200;
                    int h = Math.max(1, w * p.getHeight() / p.getWidth());
                    Bitmap full = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
                    full.eraseColor(android.graphics.Color.WHITE);
                    p.render(full, null, null, android.graphics.pdf.PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
                    Bitmap cut = Bitmap.createBitmap(full, (int) (region.left * w), (int) (region.top * h),
                            Math.max(1, (int) (region.width() * w)), Math.max(1, (int) (region.height() * h)));
                    java.io.ByteArrayOutputStream jpg = new java.io.ByteArrayOutputStream();
                    cut.compress(Bitmap.CompressFormat.JPEG, 80, jpg);
                    org.json.JSONArray all = NotesActivity.load(this);
                    all.put(new org.json.JSONObject()
                            .put("t", title + " · " + (page + 1))
                            .put("g", getString(R.string.clip_tag))
                            .put("img", android.util.Base64.encodeToString(jpg.toByteArray(), android.util.Base64.NO_WRAP))
                            .put("src", name)
                            .put("bt", title)
                            .put("p", page));
                    ok = NotesActivity.store(this, all);
                }
            } catch (Exception | OutOfMemoryError e) {
                DiagLog.crumb("clip failed " + e.getClass().getSimpleName());
            }
            final boolean saved = ok;
            runOnUiThread(() -> Toast.makeText(this, saved ? R.string.clip_saved : R.string.notes_failed, Toast.LENGTH_SHORT).show());
        });
    }

    private void runRegionOcr(int page, RectF region) {
        if (ocrQueue == null || ocrHash.isEmpty()) return;
        ocrFullStarted = true;
        OcrEngine.Options o = OcrEngine.Options.forDoc(this, ocrHash);
        ocrQueue.region(page, region, o, result -> {
            if (destroyed) return;
            if (ocrChip != null) ocrChip.setVisibility(View.GONE);
            String text = result == null ? "" : result.text;
            OcrDialogs.showRegion(this, text, new OcrDialogs.RegionActions() {
                @Override
                public void onSearch(String q) {
                    searchFromSelection(q);
                }

                @Override
                public void onTranslate(String q) {
                    PageTranslateSheet.show(PdfViewerActivity.this, translator, prefs, ocrHash, displayTitle(), page, true,
                            TextCleaner.fromText(q));
                }
            });
        });
    }

    private void closeSelectionSourceAsync() {
        new Thread(() -> {
            synchronized (selectionLock) {
                if (selectionSource != null) selectionSource.close();
                selectionSource = null;
                selectionFile = null;
            }
        }, "pdf-select-close").start();
    }
}
