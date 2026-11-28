package com.ast2012a.clinicalmaster;

import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.Matrix;
import android.graphics.RectF;
import android.graphics.drawable.ColorDrawable;
import android.graphics.pdf.PdfRenderer;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;
import android.text.InputType;
import android.util.SparseArray;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.LayoutInflater;
import android.view.Menu;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.view.animation.DecelerateInterpolator;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.PopupWindow;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.OnBackPressedCallback;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.FileProvider;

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
import java.util.concurrent.atomic.AtomicInteger;

/**
 * قارئ PDF داخل التطبيق (بدون مكتبة خارجية - يعتمد على android.graphics.pdf.PdfRenderer).
 * العرض والتمرير والتكبير كلها داخل PdfPagesView (منقولة من قارئ مدير الملفات): تكبير بإصبعين يتبع
 * الأصابع، نقر مزدوج للتكبير حول نقطة النقر، تدوير الشاشة بدون فقدان الموضع، ورسم حاد لجزء الصفحة الظاهر،
 * وشريط تمرير سريع. الشكل (الشريط العلوي، البحث، شريط التنقل، القائمة) كما هو.
 *
 * طرق الفتح:
 *  1) من الملفات المحلية: EXTRA_PATH (مسار ملف محلي) + EXTRA_TITLE.
 *  2) من تطبيق آخر: ACTION_VIEW برابط content:// لملف PDF (يُنسخ للكاش أولًا).
 *  3) بدون أي بيانات (زر "قارئ PDF" في الشاشة الرئيسية): يفتح منتقي الملفات مباشرة.
 */
public class PdfViewerActivity extends AppCompatActivity {

    public static final String EXTRA_PATH = "pdf_path";
    public static final String EXTRA_TITLE = "pdf_title";

    private static final float ZOOM_STEP = 0.5f;
    private static final long INDICATOR_HIDE_DELAY_MS = 1400;
    /** نفس المجلد المُعرَّف في file_paths.xml حتى تعمل المشاركة عبر FileProvider. */
    private static final String CACHE_DIR = "cloud_files";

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

    // ---- الشريط العلوي/السفلي، البحث، الإشارات المرجعية، حفظ موضع القراءة
    private View topChrome;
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
    /** استخراج نص الصفحة (PdfBox) للبحث والقراءة الصوتية - منفصل عن الرسم. */
    private final ExecutorService textExecutor = Executors.newSingleThreadExecutor();
    /** PdfRenderer لا يدعم فتح أكثر من صفحة في نفس الوقت ولا الوصول من عدة خيوط. */
    private final Object renderLock = new Object();
    private final Handler uiHandler = new Handler(Looper.getMainLooper());
    private volatile boolean destroyed = false;

    private PdfRenderer renderer;
    private ParcelFileDescriptor descriptor;
    private int pageCount = 0;
    private File currentFile;
    private PdfReadAloud readAloud;

    /** الوضع الليلي لصفحات الـ PDF: يُفعَّل تلقائياً حسب مظهر النظام، ويمكن للمستخدم تبديله يدوياً من القائمة. */
    private static final int MODE_LIGHT = 0;
    private static final int MODE_NIGHT = 1;
    private static final int MODE_SEPIA = 2;
    private int pageMode = MODE_LIGHT;
    private boolean nightPagesUserOverride = false;

    private ActivityResultLauncher<String[]> pickLauncher;
    /** حفظ نسخة من أي PDF مفتوح حاليًا على الجهاز عبر منتقي حفظ النظام. */
    private ActivityResultLauncher<String> createDocumentLauncher;
    private File pendingSaveSource;

    private final Runnable hideIndicatorRunnable = () -> {
        if (pageIndicator == null) return;
        pageIndicator.animate().alpha(0f).setDuration(250)
                .withEndAction(() -> pageIndicator.setVisibility(View.GONE)).start();
    };

    /** الرسم يجري على خيط PdfPagesView الخلفي؛ PdfRenderer نفسه يسمح بصفحة مفتوحة واحدة فقط. */
    private final PdfPagesView.Source source = new PdfPagesView.Source() {
        @Override
        public Bitmap renderPage(int index, int width, float[] ratioOut) {
            synchronized (renderLock) {
                if (destroyed || renderer == null) return null;
                PdfRenderer.Page p = null;
                try {
                    p = renderer.openPage(index);
                    float ratio = (float) p.getHeight() / Math.max(1, p.getWidth());
                    ratioOut[0] = ratio;
                    int h = Math.max(1, Math.round(width * ratio));
                    Bitmap b = Bitmap.createBitmap(Math.max(1, width), h, Bitmap.Config.ARGB_8888);
                    b.eraseColor(Color.WHITE);
                    p.render(b, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
                    return b;
                } catch (Throwable t) {
                    return null;
                } finally {
                    if (p != null) {
                        try {
                            p.close();
                        } catch (Throwable ignored) {
                        }
                    }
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
                    float scale = (float) pageW / Math.max(1, p.getWidth());
                    Matrix m = new Matrix();
                    m.setScale(scale, scale);
                    m.postTranslate(-l, -t);
                    p.render(bmp, null, m, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
                    return bmp;
                } catch (Throwable e) {
                    return null;
                } finally {
                    if (p != null) {
                        try {
                            p.close();
                        } catch (Throwable ignored) {
                        }
                    }
                }
            }
        }
    };

    // ------------------------------------------------------------------ دورة الحياة

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_pdf_viewer);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);

        prefs = getSharedPreferences("pdf_reader", MODE_PRIVATE);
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

        readAloud = new PdfReadAloud(this, readHost, prefs);
        pageIndicator.setOnClickListener(v -> showGoToPageDialog());
        Ui.applyPressFeedback(pageIndicator);

        pickLauncher = registerForActivityResult(new ActivityResultContracts.OpenDocument(), uri -> {
            if (uri != null) {
                importAndLoad(uri);
            } else if (renderer == null) {
                finish(); // ألغى الاختيار ولا يوجد ملف معروض
            }
        });

        createDocumentLauncher = registerForActivityResult(
                new ActivityResultContracts.CreateDocument("application/pdf"), this::onSaveDestinationChosen);

        handleIntent(getIntent());
    }

    private void handleIntent(Intent intent) {
        String path = intent.getStringExtra(EXTRA_PATH);
        if (path != null) {
            File f = new File(path);
            String title = intent.getStringExtra(EXTRA_TITLE);
            loadFile(f, title != null && !title.trim().isEmpty() ? title : f.getName(), null);
            return;
        }
        Uri data = intent.getData();
        if (Intent.ACTION_VIEW.equals(intent.getAction()) && data != null) {
            importAndLoad(data);
            return;
        }
        launchPicker();
    }

    private void launchPicker() {
        try {
            pickLauncher.launch(new String[]{"application/pdf"});
        } catch (ActivityNotFoundException e) {
            showError(Tr.s("تعذّر اختيار الملف"), Tr.s("لا يوجد تطبيق على جهازك لاختيار الملفات."));
        }
    }

    @Override
    public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        // تدوير الشاشة تتولاه PdfPagesView نفسها. هنا فقط نتابع مظهر النظام (فاتح/داكن) إذا لم يتدخّل المستخدم.
        if (!nightPagesUserOverride) {
            int want = isSystemNightMode() ? MODE_NIGHT : MODE_LIGHT;
            if (want != pageMode) {
                pageMode = want;
                applyPaper();
            }
        }
    }

    private boolean isSystemNightMode() {
        int mode = getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
        return mode == Configuration.UI_MODE_NIGHT_YES;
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
        if (readAloud != null) readAloud.release();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        destroyed = true;
        if (readAloud != null) readAloud.release();
        searchToken.incrementAndGet();
        uiHandler.removeCallbacksAndMessages(null);
        if (view != null) view.destroy();
        loadExecutor.shutdownNow();
        textExecutor.shutdownNow();
        releaseRenderer();
    }

    // ------------------------------------------------------------------ التكبير

    private void changeZoom(int direction) {
        if (view == null || pageCount == 0) return;
        view.zoomStep(direction * ZOOM_STEP);
    }

    /** يعكس حدود التكبير/التصغير (أقصى/أدنى نسبة) بإطفاء الزر المعني. */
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

    // ------------------------------------------------------------------ القائمة

    /** يعرض قائمة "المزيد" كـ PopupWindow مخصّص (popup_pdf_more_menu) بنفس
     *  أنماط صفوف الإعدادات (Settings.Row) بدل قائمة Toolbar الافتراضية -
     *  انظر تعليق menu_pdf_viewer.xml. */
    private void showMoreMenu(View anchor) {
        View content = LayoutInflater.from(this).inflate(R.layout.popup_pdf_more_menu, null);

        TextView modeLabel = content.findViewById(R.id.txt_pdf_night_pages);
        if (modeLabel != null) modeLabel.setText(Tr.s("وضع الصفحة: ") + modeName(pageMode) + Tr.s(" (اضغط للتغيير)"));
        TextView bmLabel = content.findViewById(R.id.txt_pdf_bookmark);
        if (bmLabel != null && pageCount > 0) {
            bmLabel.setText(bookmarks.contains(currentPageIndex())
                    ? Tr.s("إزالة الإشارة المرجعية من هذه الصفحة") : Tr.s("إضافة إشارة مرجعية لهذه الصفحة"));
        }

        int widthPx = Ui.dp(this, 264);
        content.measure(View.MeasureSpec.makeMeasureSpec(widthPx, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        int maxH = Math.round(getResources().getDisplayMetrics().heightPixels * 0.70f);
        int height = Math.min(content.getMeasuredHeight(), maxH);

        PopupWindow popup = new PopupWindow(content, widthPx, height, true);
        popup.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        popup.setOutsideTouchable(true);
        popup.setElevation(Ui.dp(this, 8));

        bindMoreMenuRow(content, popup, R.id.row_pdf_read_aloud, this::startReadAloud);
        bindMoreMenuRow(content, popup, R.id.row_pdf_search, this::showSearchBar);
        bindMoreMenuRow(content, popup, R.id.row_pdf_bookmark, this::toggleBookmark);
        bindMoreMenuRow(content, popup, R.id.row_pdf_bookmarks, this::showBookmarksDialog);
        bindMoreMenuRow(content, popup, R.id.row_pdf_save_copy, this::saveCurrentFileCopy);
        bindMoreMenuRow(content, popup, R.id.row_pdf_night_pages, this::cyclePageMode);
        bindMoreMenuRow(content, popup, R.id.row_pdf_goto, this::showGoToPageDialog);
        bindMoreMenuRow(content, popup, R.id.row_pdf_open_external, this::openExternally);
        bindMoreMenuRow(content, popup, R.id.row_pdf_pick_another, this::launchPicker);

        int xOff = anchor.getWidth() - widthPx;
        popup.showAsDropDown(anchor, xOff, Ui.dp(this, 4));
        // دخول ناعم للقائمة
        content.setAlpha(0f);
        content.setScaleX(0.94f);
        content.setScaleY(0.94f);
        content.setPivotX(0f);
        content.setPivotY(0f);
        content.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(160)
                .setInterpolator(new DecelerateInterpolator()).start();
    }

    private static String modeName(int mode) {
        if (mode == MODE_NIGHT) return Tr.s("ليلي");
        if (mode == MODE_SEPIA) return Tr.s("دافئ");
        return Tr.s("عادي");
    }

    /** عادي ← ليلي ← دافئ (لون ورق مريح للعين) ثم يعود، ويُحفظ اختيار المستخدم. */
    private void cyclePageMode() {
        pageMode = (pageMode + 1) % 3;
        nightPagesUserOverride = true;
        prefs.edit().putInt("page_mode", pageMode).apply();
        applyPaper();
        Toast.makeText(this, Tr.s("وضع الصفحة: ") + modeName(pageMode), Toast.LENGTH_SHORT).show();
    }

    private void bindMoreMenuRow(View root, PopupWindow popup, int rowId, Runnable action) {
        View row = root.findViewById(rowId);
        if (row == null) return;
        row.setOnClickListener(v -> {
            popup.dismiss();
            action.run();
        });
    }

    private void openExternally() {
        if (currentFile == null || !currentFile.exists()) {
            Toast.makeText(this, Tr.s("لا يوجد ملف مفتوح."), Toast.LENGTH_SHORT).show();
            return;
        }
        try {
            Uri uri = FileProvider.getUriForFile(this, getPackageName() + ".fileprovider", currentFile);
            Intent i = new Intent(Intent.ACTION_VIEW)
                    .setDataAndType(uri, "application/pdf")
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(i);
        } catch (ActivityNotFoundException e) {
            Toast.makeText(this, Tr.s("لا يوجد تطبيق آخر لفتح ملفات PDF."), Toast.LENGTH_LONG).show();
        } catch (Exception e) {
            Toast.makeText(this, Tr.s("تعذّر فتح الملف بتطبيق آخر."), Toast.LENGTH_SHORT).show();
        }
    }

    // ------------------------------------------------------------------ تحميل الملف

    private void importAndLoad(Uri uri) {
        showLoading(Tr.s("جارٍ تجهيز الملف..."));
        loadExecutor.execute(() -> {
            try {
                String name = queryDisplayName(uri);
                File dir = new File(getCacheDir(), CACHE_DIR);
                //noinspection ResultOfMethodCallIgnored
                dir.mkdirs();
                // ننظّف النسخ المستوردة القديمة حتى لا تتراكم في الكاش
                File[] old = dir.listFiles((d, n) -> n.startsWith("imported_"));
                if (old != null) for (File f : old) //noinspection ResultOfMethodCallIgnored
                    f.delete();
                File dest = new File(dir, "imported_" + System.currentTimeMillis() + ".pdf");
                try (InputStream in = getContentResolver().openInputStream(uri);
                     OutputStream out = new FileOutputStream(dest)) {
                    if (in == null) throw new IOException(Tr.s("تعذّر قراءة الملف المختار."));
                    byte[] buf = new byte[16 * 1024];
                    int n;
                    while ((n = in.read(buf)) != -1) out.write(buf, 0, n);
                }
                runOnUiThread(() -> loadFile(dest, name, null));
            } catch (Exception e) {
                runOnUiThread(() -> showError(Tr.s("تعذّر فتح الملف"), errorText(e)));
            }
        });
    }

    /** Android 15+ يفتح الملفات المحمية بكلمة مرور: الباني الذي يقبل LoadParams يُستدعى بالانعكاس. */
    private static PdfRenderer newRenderer(ParcelFileDescriptor fd, String pwd) throws IOException {
        if (pwd == null) return new PdfRenderer(fd);
        try {
            Class<?> bc = Class.forName("android.graphics.pdf.LoadParams$Builder");
            Object builder = bc.getConstructor().newInstance();
            bc.getMethod("setPassword", String.class).invoke(builder, pwd);
            Object params = bc.getMethod("build").invoke(builder);
            return PdfRenderer.class.getConstructor(ParcelFileDescriptor.class, Class.forName("android.graphics.pdf.LoadParams"))
                    .newInstance(fd, params);
        } catch (java.lang.reflect.InvocationTargetException e) {
            Throwable t = e.getCause();
            if (t instanceof IOException) throw (IOException) t;
            if (t instanceof SecurityException) throw (SecurityException) t;
            throw new IOException(String.valueOf(t));
        } catch (ReflectiveOperationException e) {
            throw new IOException("password support missing");
        }
    }

    private void loadFile(File file, String title, String password) {
        showLoading(Tr.s("جارٍ فتح الملف..."));
        titleView.setText(title);
        subtitleView.setVisibility(View.GONE);
        loadExecutor.execute(() -> {
            ParcelFileDescriptor pfd = null;
            PdfRenderer r = null;
            try {
                pfd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY);
                r = newRenderer(pfd, password);
                int n = r.getPageCount();
                if (n <= 0) throw new IOException(Tr.s("الملف لا يحتوي على أي صفحات."));
                // نسبة ارتفاع/عرض كل صفحة مسبقًا حتى لا تقفز المواضع أثناء الرسم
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
                    else showError(Tr.s("الملف محمي بكلمة مرور"),
                            Tr.s("لا يمكن عرض ملفات PDF المحمية بكلمة مرور على هذا الإصدار من أندرويد."));
                });
            } catch (Throwable t) {
                closeQuietly(r, pfd);
                runOnUiThread(() -> showError(Tr.s("تعذّر عرض الملف"),
                        Tr.s("الملف تالف أو ليس PDF صالحًا.\n") + errorText(t)));
            }
        });
    }

    private void askPassword(File file, String title, boolean wrong) {
        if (isFinishing() || isDestroyed()) return;
        loadingBox.setVisibility(View.GONE);
        TextInputEditText input = new TextInputEditText(this);
        input.setBackgroundResource(R.drawable.bg_input_field);
        input.setPadding(Ui.dp(this, 16), Ui.dp(this, 14), Ui.dp(this, 16), Ui.dp(this, 14));
        input.setSingleLine(true);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        input.setGravity(Gravity.START);
        input.setTextDirection(View.TEXT_DIRECTION_LTR);
        input.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START);
        input.setTextSize(15.5f);
        input.setTextColor(getColor(R.color.text_primary));
        input.setHintTextColor(getColor(R.color.text_tertiary));
        input.setHint(R.string.ui_pdf_password_hint);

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

    private void onLoaded(PdfRenderer r, ParcelFileDescriptor pfd, float[] rt, File file) {
        if (isFinishing() || isDestroyed()) {
            closeQuietly(r, pfd);
            return;
        }
        releaseRenderer();
        synchronized (renderLock) {
            renderer = r;
            descriptor = pfd;
        }
        currentFile = file;
        if (readAloud != null) readAloud.stop();
        resetSearchState();
        docKey = String.valueOf(titleView.getText()) + "|" + file.length();
        loadBookmarks();
        pageCount = rt.length;

        ensureView();
        view.setReadingHighlight(-1, null);
        view.setSource(source, pageCount, rt[0]);
        view.setRatios(rt);
        applyPaper();
        view.setBookmarks(bookmarks, Ui.attr(this, R.attr.cmPrimary));
        updateZoomButtonsState();

        subtitleView.setText(BidiText.fix(rt.length == 1 ? Tr.s("صفحة واحدة") : rt.length + Tr.s(" صفحة")));
        subtitleView.setVisibility(View.VISIBLE);
        loadingBox.setVisibility(View.GONE);
        emptyBox.setVisibility(View.GONE);
        host.setVisibility(View.VISIBLE);

        // نكمل من آخر صفحة قُرئت
        final int resume = prefs.getInt("pg_" + docKey, 0);
        if (resume > 0 && resume < pageCount) {
            view.scrollToPage(resume);
            Toast.makeText(this, Tr.s("تم الاستئناف من الصفحة ") + (resume + 1), Toast.LENGTH_SHORT).show();
        }
        updateIndicator();
        chromeVisible = true;
        applyChrome();
    }

    private void ensureView() {
        if (view != null) return;
        long budget = Math.max(16L * 1024 * 1024, Math.min(64L * 1024 * 1024, Runtime.getRuntime().maxMemory() / 6));
        view = new PdfPagesView(this, (int) budget);
        view.setTopInset(Ui.dp(this, 72));
        view.setListener(new PdfPagesView.Listener() {
            @Override
            public void onPage(int index) {
                updateIndicator();
            }

            @Override
            public void onScrolled(float dy) {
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
            }
        });
        host.addView(view, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
    }

    // ------------------------------------------------------------------ ألوان الصفحة

    private int paperColor() {
        if (pageMode == MODE_NIGHT) return 0xFF161616;
        if (pageMode == MODE_SEPIA) return 0xFFF4ECD8;
        return Color.WHITE;
    }

    private void applyPaper() {
        if (view == null) return;
        view.setPaper(paperColor(), new ColorMatrixColorFilter(buildEnhanceMatrix(pageMode)));
    }

    /**
     * تحسين تلقائي لجودة النص (تباين أوضح للحروف الرفيعة)، مع قلب الألوان للوضع الليلي أو لون ورق دافئ.
     * يُطبَّق كفلتر لونا أثناء الرسم، فتبديل الوضع فوري بدون إعادة رسم الصفحات.
     */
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

    // ------------------------------------------------------------------ مؤشر الصفحة والانتقال

    private int currentPageIndex() {
        return view == null ? 0 : view.getCurrentPage();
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
            // شريط التنقل يعرض الرقم، فلا داعي للكبسولة العائمة
            pageIndicator.animate().cancel();
            pageIndicator.setVisibility(View.GONE);
            uiHandler.removeCallbacks(hideIndicatorRunnable);
            return;
        }
        pageIndicator.setText(BidiText.fix(label));
        if (pageIndicator.getVisibility() != View.VISIBLE) {
            pageIndicator.setAlpha(0f);
            pageIndicator.setVisibility(View.VISIBLE);
        }
        pageIndicator.animate().cancel();
        pageIndicator.animate().alpha(1f).setDuration(120).start();
        uiHandler.removeCallbacks(hideIndicatorRunnable);
        uiHandler.postDelayed(hideIndicatorRunnable, INDICATOR_HIDE_DELAY_MS);
    }

    private void showGoToPageDialog() {
        final int total = pageCount;
        if (total == 0 || view == null) return;
        TextInputEditText input = new TextInputEditText(this);
        input.setBackgroundResource(R.drawable.bg_input_field);
        input.setPadding(Ui.dp(this, 16), Ui.dp(this, 14), Ui.dp(this, 16), Ui.dp(this, 14));
        input.setSingleLine(true);
        input.setInputType(InputType.TYPE_CLASS_NUMBER);
        input.setGravity(Gravity.START);
        input.setTextDirection(View.TEXT_DIRECTION_LTR);
        input.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START);
        input.setTextSize(15.5f);
        input.setTextColor(getColor(R.color.text_primary));
        input.setHintTextColor(getColor(R.color.text_tertiary));
        input.setHint("1 - " + total);

        new ClaudeDialog(this)
                .setTitle(Tr.s("الانتقال إلى صفحة"))
                .setView(input)
                .setPositiveButton(Tr.s("انتقال"), (dialog, which) -> {
                    String s = input.getText() == null ? "" : input.getText().toString().trim();
                    try {
                        int p = Math.max(1, Math.min(total, Integer.parseInt(s)));
                        if (readAloud != null) readAloud.onUserJump();
                        view.scrollToPage(p - 1);
                        updateIndicator();
                    } catch (NumberFormatException ignored) {
                    }
                })
                .setNegativeButton(Tr.s("إلغاء"), null)
                .show();
    }

    // ------------------------------------------------------------------ حفظ/تنزيل نسخة على الجهاز

    /** يفتح منتقي حفظ النظام (Storage Access Framework) ليختار المستخدم مكان واسم الحفظ بنفسه. */
    private void saveCurrentFileCopy() {
        if (currentFile == null || !currentFile.exists()) {
            Toast.makeText(this, Tr.s("لا يوجد ملف مفتوح لحفظه."), Toast.LENGTH_SHORT).show();
            return;
        }
        pendingSaveSource = currentFile;
        CharSequence titleText = titleView.getText();
        String suggested = titleText != null && titleText.length() > 0 ? titleText.toString() : currentFile.getName();
        if (!suggested.toLowerCase(Locale.ROOT).endsWith(".pdf")) suggested = suggested + ".pdf";
        try {
            createDocumentLauncher.launch(suggested);
        } catch (Exception e) {
            pendingSaveSource = null;
            Toast.makeText(this, Tr.s("تعذّر فتح نافذة الحفظ."), Toast.LENGTH_SHORT).show();
        }
    }

    private void onSaveDestinationChosen(Uri destination) {
        if (destination == null || pendingSaveSource == null) return;
        final File src = pendingSaveSource;
        pendingSaveSource = null;
        loadExecutor.execute(() -> {
            try (InputStream in = new FileInputStream(src);
                 OutputStream out = getContentResolver().openOutputStream(destination)) {
                if (out == null) throw new IOException(Tr.s("تعذّر فتح الوجهة للكتابة."));
                byte[] buf = new byte[16 * 1024];
                int n;
                while ((n = in.read(buf)) != -1) out.write(buf, 0, n);
                runOnUiThread(() -> Toast.makeText(this, Tr.s("تم حفظ الملف بنجاح."), Toast.LENGTH_SHORT).show());
            } catch (Exception e) {
                runOnUiThread(() -> Toast.makeText(this, Tr.s("تعذّر حفظ الملف: ") + errorText(e), Toast.LENGTH_LONG).show());
            }
        });
    }

    // ------------------------------------------------------------------ الحالات (تحميل/خطأ)

    private void showLoading(String text) {
        loadingText.setText(text);
        loadingBox.setVisibility(View.VISIBLE);
        emptyBox.setVisibility(View.GONE);
        host.setVisibility(View.GONE);
        pageIndicator.setVisibility(View.GONE);
        applyChrome();
    }

    private void showError(String title, String body) {
        if (isFinishing() || isDestroyed()) return;
        loadingBox.setVisibility(View.GONE);
        host.setVisibility(View.GONE);
        pageIndicator.setVisibility(View.GONE);
        emptyBox.setVisibility(View.VISIBLE);
        ((ImageView) emptyBox.findViewById(R.id.empty_icon)).setImageResource(R.drawable.ic_pdf);
        ((TextView) emptyBox.findViewById(R.id.empty_title)).setText(title);
        ((TextView) emptyBox.findViewById(R.id.empty_body)).setText(body);
        TextView action = emptyBox.findViewById(R.id.empty_action);
        action.setText(Tr.s("اختيار ملف آخر"));
        action.setOnClickListener(v -> launchPicker());
        applyChrome();
    }

    // ------------------------------------------------------------------ أدوات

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
        return path != null ? path : Tr.s("ملف PDF");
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

    private static String errorText(Throwable t) {
        String m = t.getMessage();
        return m == null || m.trim().isEmpty() ? t.getClass().getSimpleName() : m;
    }

    // ------------------------------------------------------------------ الشريط العلوي/السفلي + البحث + الإشارات

    private void bindChrome() {
        topChrome = findViewById(R.id.top_chrome);
        searchBar = findViewById(R.id.pdf_search_bar);
        searchInput = findViewById(R.id.search_input);
        searchCount = findViewById(R.id.search_count);
        navBar = findViewById(R.id.pdf_nav_bar);
        navSeek = findViewById(R.id.nav_seek);
        navLabel = findViewById(R.id.nav_label);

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
                if (readAloud != null) readAloud.onUserJump();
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

    /** يحسب ظهور الشريط العلوي والسفلي حسب الحالة (وضع القراءة الهادئ، البحث). */
    private void applyChrome() {
        if (topChrome == null || navBar == null) return;
        boolean docShown = host.getVisibility() == View.VISIBLE && pageCount > 0;
        boolean searchOn = searchBar.getVisibility() == View.VISIBLE;
        boolean topShow = chromeVisible || searchOn || !docShown;
        boolean navShow = docShown && chromeVisible && !searchOn;
        fadeSlide(topChrome, topShow, -Ui.dp(this, 22));
        fadeSlide(navBar, navShow, Ui.dp(this, 22));
    }

    private void fadeSlide(final View v, boolean show, float dy) {
        v.animate().cancel();
        if (show) {
            if (v.getVisibility() != View.VISIBLE) {
                v.setAlpha(0f);
                v.setTranslationY(dy);
                v.setVisibility(View.VISIBLE);
            }
            v.animate().alpha(1f).translationY(0f).setDuration(200)
                    .setInterpolator(new DecelerateInterpolator()).start();
        } else {
            if (v.getVisibility() != View.VISIBLE) return;
            v.animate().alpha(0f).translationY(dy).setDuration(170).withEndAction(() -> {
                if (v.getAlpha() <= 0.01f) v.setVisibility(View.GONE);
            }).start();
        }
    }

    // ---- موضع القراءة + الإشارات المرجعية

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
            Toast.makeText(this, Tr.s("افتح ملف PDF أولًا."), Toast.LENGTH_SHORT).show();
            return;
        }
        int page = currentPageIndex();
        if (bookmarks.contains(page)) {
            bookmarks.remove(page);
            Toast.makeText(this, Tr.s("أُزيلت الإشارة المرجعية من الصفحة ") + (page + 1), Toast.LENGTH_SHORT).show();
        } else {
            bookmarks.add(page);
            Toast.makeText(this, Tr.s("تمت إضافة إشارة مرجعية للصفحة ") + (page + 1), Toast.LENGTH_SHORT).show();
        }
        saveBookmarks();
        if (view != null) view.setBookmarks(bookmarks, Ui.attr(this, R.attr.cmPrimary));
    }

    private void showBookmarksDialog() {
        if (pageCount == 0) {
            Toast.makeText(this, Tr.s("افتح ملف PDF أولًا."), Toast.LENGTH_SHORT).show();
            return;
        }
        if (bookmarks.isEmpty()) {
            Toast.makeText(this, Tr.s("لا توجد إشارات مرجعية في هذا الملف بعد."), Toast.LENGTH_LONG).show();
            return;
        }
        final List<Integer> pagesList = new ArrayList<>(bookmarks);
        String[] labels = new String[pagesList.size()];
        for (int i = 0; i < labels.length; i++) labels[i] = Tr.s("الصفحة ") + (pagesList.get(i) + 1);
        new ClaudeDialog(this)
                .setTitle(Tr.s("الإشارات المرجعية"))
                .setItems(labels, (d, which) -> {
                    int p = pagesList.get(which);
                    if (readAloud != null) readAloud.onUserJump();
                    view.scrollToPage(p);
                    updateIndicator();
                })
                .setNegativeButton(Tr.s("إغلاق"), null)
                .show();
    }

    // ---- البحث داخل الملف

    private void showSearchBar() {
        if (pageCount == 0 || currentFile == null) {
            Toast.makeText(this, Tr.s("افتح ملف PDF أولًا."), Toast.LENGTH_SHORT).show();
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
            Toast.makeText(this, Tr.s("اكتب كلمتين أو حرفين على الأقل للبحث."), Toast.LENGTH_SHORT).show();
            return;
        }
        if (currentFile == null) return;
        hideKeyboard();
        resetSearchState();
        final int my = searchToken.get();
        final File file = currentFile;
        searchCount.setText("...");
        textExecutor.execute(() -> PdfSearchEngine.run(getApplicationContext(), file, q, searchToken, my,
                new PdfSearchEngine.Listener() {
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
                                searchCount.setText(Tr.s("لا نتائج"));
                                Toast.makeText(PdfViewerActivity.this,
                                        Tr.s("لم يُعثر على «") + q + Tr.s("». الملفات الممسوحة ضوئيًا (صور) لا يمكن البحث فيها."),
                                        Toast.LENGTH_LONG).show();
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
                            Toast.makeText(PdfViewerActivity.this, Tr.s("تعذّر البحث: ") + message, Toast.LENGTH_LONG).show();
                        });
                    }
                }));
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

    /** ينتقل للنتيجة رقم i: يمرّر الصفحة بحيث يظهر التطابق في أعلى ثلث الشاشة ويلوّنه بالبرتقالي. */
    private void goToHit(int i) {
        if (i < 0 || i >= hits.size() || view == null) return;
        hitIndex = i;
        if (readAloud != null) readAloud.onUserJump();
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

    // ---- القراءة بصوت عالٍ

    private void startReadAloud() {
        if (readAloud == null || pageCount == 0 || currentFile == null) return;
        readAloud.startFromVisiblePage();
    }

    private final PdfReadAloud.Host readHost = new PdfReadAloud.Host() {
        @Override
        public File file() {
            return currentFile;
        }

        @Override
        public int visiblePage() {
            return currentPageIndex();
        }

        @Override
        public int pageCount() {
            return pageCount;
        }

        @Override
        public void showReading(int page, List<RectF> rects) {
            if (view == null) return;
            view.setReadingHighlight(page, rects);
            followReading(page, rects);
        }

        @Override
        public void clearReading() {
            if (view != null) view.setReadingHighlight(-1, null);
        }
    };

    /** يمرّر فقط عندما تكون الجملة المقروءة خارج الجزء الظاهر من الشاشة. */
    private void followReading(int page, List<RectF> rects) {
        if (rects == null || rects.isEmpty() || page < 0 || page >= pageCount || view == null) return;
        RectF r = rects.get(0);
        if (view.isRectVisible(page, r, Ui.dp(this, 200))) return;
        view.revealRect(page, r);
        updateIndicator();
    }
}
