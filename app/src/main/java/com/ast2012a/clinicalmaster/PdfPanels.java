package com.ast2012a.clinicalmaster;

import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.bottomsheet.BottomSheetDialog;

import java.util.List;
import java.util.concurrent.ExecutorService;

final class PdfPanels {
    interface IntAction {
        void run(int value);
    }

    interface Renderer {
        Bitmap render(int page, int width);
    }

    private PdfPanels() {
    }

    static TextView text(Activity a, CharSequence value, float sp, boolean primary) {
        TextView t = new TextView(a);
        t.setText(value);
        t.setTextSize(sp);
        t.setTextColor(a.getColor(primary ? R.color.text_primary : R.color.text_secondary));
        t.setTextDirection(View.TEXT_DIRECTION_FIRST_STRONG);
        t.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START);
        return t;
    }

    static TextView button(Activity a, CharSequence value, Runnable action) {
        TextView t = text(a, value, 15f, true);
        t.setTextColor(Ui.attr(a, R.attr.cmPrimary));
        t.setGravity(Gravity.CENTER);
        t.setTextAlignment(View.TEXT_ALIGNMENT_GRAVITY);
        t.setMinHeight(Ui.dp(a, 48));
        t.setMinWidth(Ui.dp(a, 48));
        t.setPadding(Ui.dp(a, 10), 0, Ui.dp(a, 10), 0);
        t.setClickable(true);
        t.setFocusable(true);
        t.setOnClickListener(v -> action.run());
        Ui.applyPressFeedback(t);
        return t;
    }

    private static LinearLayout column(Activity a, CharSequence title) {
        LinearLayout box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackgroundResource(R.drawable.bg_dialog_card);
        int p = Ui.dp(a, 18);
        box.setPadding(p, p, p, p);
        TextView h = text(a, title, 18f, true);
        h.setPadding(0, 0, 0, Ui.dp(a, 10));
        box.addView(h, new LinearLayout.LayoutParams(-1, -2));
        return box;
    }

    static BottomSheetDialog sheet(Activity a, View content) {
        return show(a, content);
    }

    private static BottomSheetDialog show(Activity a, View content) {
        BottomSheetDialog d = new BottomSheetDialog(a);
        d.setContentView(content);
        d.setOnShowListener(x -> {
            View sheet = d.findViewById(com.google.android.material.R.id.design_bottom_sheet);
            if (sheet != null) sheet.setBackgroundColor(Color.TRANSPARENT);
        });
        if (d.getWindow() != null && !Motion.animationsEnabled(a)) d.getWindow().setWindowAnimations(0);
        PressFx.attach(d.getWindow());
        d.getBehavior().setSkipCollapsed(true);
        d.getBehavior().setState(com.google.android.material.bottomsheet.BottomSheetBehavior.STATE_EXPANDED);
        d.show();
        return d;
    }

    static void outline(Activity a, List<PdfStructure.Entry> entries, IntAction go) {
        LinearLayout box = column(a, a.getString(R.string.pdft_outline));
        if (entries.isEmpty()) {
            box.addView(text(a, a.getString(R.string.pdft_no_outline), 14f, false));
            show(a, box);
            return;
        }
        BottomSheetDialog[] d = new BottomSheetDialog[1];
        RecyclerView list = new RecyclerView(a);
        list.setLayoutManager(new LinearLayoutManager(a));
        list.setAdapter(new RecyclerView.Adapter<RecyclerView.ViewHolder>() {
            @Override
            public RecyclerView.ViewHolder onCreateViewHolder(ViewGroup parent, int type) {
                TextView t = text(a, "", 15f, true);
                t.setLayoutParams(new RecyclerView.LayoutParams(-1, -2));
                t.setMinHeight(Ui.dp(a, 48));
                t.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
                return new RecyclerView.ViewHolder(t) {
                };
            }

            @Override
            public void onBindViewHolder(RecyclerView.ViewHolder h, int position) {
                PdfStructure.Entry e = entries.get(position);
                TextView t = (TextView) h.itemView;
                t.setText(e.page >= 0 ? e.title + "  ·  " + (e.page + 1) : e.title);
                t.setPaddingRelative(Ui.dp(a, 16) * Math.min(5, e.depth), Ui.dp(a, 6), 0, Ui.dp(a, 6));
                t.setOnClickListener(v -> {
                    if (e.page < 0) return;
                    d[0].dismiss();
                    go.run(e.page);
                });
            }

            @Override
            public int getItemCount() {
                return entries.size();
            }
        });
        box.addView(list, new LinearLayout.LayoutParams(-1, a.getResources().getDisplayMetrics().heightPixels * 3 / 5));
        d[0] = show(a, box);
    }

    static void thumbnails(Activity a, int count, int current, ExecutorService io, Renderer renderer, IntAction go) {
        LinearLayout box = column(a, a.getString(R.string.pdft_pages));
        RecyclerView list = new RecyclerView(a);
        boolean[] grid = {false};
        int width = Ui.dp(a, 96);
        int span = Math.max(3, a.getResources().getDisplayMetrics().widthPixels / Ui.dp(a, 120));
        android.util.LruCache<Integer, Bitmap> cache = new android.util.LruCache<Integer, Bitmap>(8 * 1024 * 1024) {
            @Override
            protected int sizeOf(Integer key, Bitmap b) {
                return b.getByteCount();
            }
        };
        BottomSheetDialog[] d = new BottomSheetDialog[1];
        RecyclerView.Adapter<RecyclerView.ViewHolder> adapter = new RecyclerView.Adapter<RecyclerView.ViewHolder>() {
            @Override
            public RecyclerView.ViewHolder onCreateViewHolder(ViewGroup parent, int type) {
                LinearLayout cell = new LinearLayout(a);
                cell.setOrientation(LinearLayout.VERTICAL);
                cell.setGravity(Gravity.CENTER_HORIZONTAL);
                int p = Ui.dp(a, 5);
                cell.setPadding(p, p, p, p);
                cell.setLayoutParams(new RecyclerView.LayoutParams(grid[0] ? -1 : width + 2 * p, -2));
                ImageView image = new ImageView(a);
                image.setScaleType(ImageView.ScaleType.FIT_CENTER);
                image.setBackgroundColor(Color.WHITE);
                image.setPadding(3, 3, 3, 3);
                cell.addView(image, new LinearLayout.LayoutParams(width, Ui.dp(a, 132)));
                cell.addView(text(a, "", 12f, false), new LinearLayout.LayoutParams(-2, -2));
                return new RecyclerView.ViewHolder(cell) {
                };
            }

            @Override
            public void onBindViewHolder(RecyclerView.ViewHolder h, int position) {
                LinearLayout cell = (LinearLayout) h.itemView;
                ImageView image = (ImageView) cell.getChildAt(0);
                TextView label = (TextView) cell.getChildAt(1);
                label.setText(String.valueOf(position + 1));
                label.setTextColor(position == current ? Ui.attr(a, R.attr.cmPrimary) : a.getColor(R.color.text_secondary));
                image.setContentDescription(a.getString(R.string.pdft_page_n, position + 1));
                image.setTag(position);
                Bitmap have = cache.get(position);
                image.setImageBitmap(have);
                if (have == null && !io.isShutdown()) {
                    io.execute(() -> {
                        if (!Integer.valueOf(position).equals(image.getTag())) return;
                        Bitmap b = renderer.render(position, width);
                        if (b == null) return;
                        a.runOnUiThread(() -> {
                            cache.put(position, b);
                            if (Integer.valueOf(position).equals(image.getTag())) image.setImageBitmap(b);
                        });
                    });
                }
                cell.setOnClickListener(v -> {
                    d[0].dismiss();
                    go.run(position);
                });
            }

            @Override
            public int getItemCount() {
                return count;
            }
        };
        int tall = a.getResources().getDisplayMetrics().heightPixels * 3 / 5;
        Runnable apply = () -> {
            list.setAdapter(null);
            list.setLayoutManager(grid[0] ? new GridLayoutManager(a, span)
                    : new LinearLayoutManager(a, RecyclerView.HORIZONTAL, false));
            list.setAdapter(adapter);
            list.getRecycledViewPool().clear();
            list.getLayoutParams().height = grid[0] ? tall : ViewGroup.LayoutParams.WRAP_CONTENT;
            list.requestLayout();
            list.scrollToPosition(current);
        };
        box.addView(button(a, a.getString(R.string.pdft_toggle_grid), () -> {
            grid[0] = !grid[0];
            apply.run();
        }), new LinearLayout.LayoutParams(-2, -2));
        box.addView(list, new LinearLayout.LayoutParams(-1, -2));
        apply.run();
        d[0] = show(a, box);
    }

    static void actions(Activity a, CharSequence title, CharSequence[] labels, Runnable[] actions) {
        LinearLayout box = column(a, title);
        BottomSheetDialog[] d = new BottomSheetDialog[1];
        for (int i = 0; i < labels.length; i++) {
            Runnable r = actions[i];
            TextView t = button(a, labels[i], () -> {
                d[0].dismiss();
                r.run();
            });
            box.addView(t, new LinearLayout.LayoutParams(-1, -2));
        }
        ScrollView s = new ScrollView(a);
        s.addView(box);
        d[0] = show(a, s);
    }

    static void info(Activity a, List<String[]> rows) {
        LinearLayout box = column(a, a.getString(R.string.pdft_info));
        for (String[] r : rows) {
            if (r[1] == null || r[1].trim().isEmpty()) continue;
            box.addView(text(a, r[0], 12f, false), new LinearLayout.LayoutParams(-1, -2));
            TextView v = text(a, r[1], 15f, true);
            v.setTextIsSelectable(true);
            v.setPadding(0, 0, 0, Ui.dp(a, 10));
            box.addView(v, new LinearLayout.LayoutParams(-1, -2));
        }
        ScrollView s = new ScrollView(a);
        s.addView(box);
        show(a, s);
    }

    static void recents(Activity a, List<PdfRecents.Item> items, IntAction open, Runnable other, Runnable cancelled) {
        LinearLayout box = column(a, a.getString(R.string.pdft_recent));
        BottomSheetDialog[] d = new BottomSheetDialog[1];
        boolean[] chosen = {false};
        box.addView(button(a, a.getString(R.string.pdft_open_file), () -> {
            chosen[0] = true;
            d[0].dismiss();
            other.run();
        }), new LinearLayout.LayoutParams(-1, -2));
        for (int i = 0; i < items.size(); i++) {
            int index = i;
            LinearLayout row = new LinearLayout(a);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(0, Ui.dp(a, 6), 0, Ui.dp(a, 6));
            ImageView image = new ImageView(a);
            image.setBackgroundColor(Color.WHITE);
            image.setScaleType(ImageView.ScaleType.FIT_CENTER);
            Bitmap b = PdfRecents.thumb(a, items.get(i).key);
            if (b != null) image.setImageBitmap(b);
            else image.setImageResource(R.drawable.ic_pdf);
            row.addView(image, new LinearLayout.LayoutParams(Ui.dp(a, 48), Ui.dp(a, 64)));
            TextView t = text(a, items.get(i).title, 15f, true);
            t.setPaddingRelative(Ui.dp(a, 12), 0, 0, 0);
            row.addView(t, new LinearLayout.LayoutParams(0, -2, 1f));
            row.setOnClickListener(v -> {
                chosen[0] = true;
                d[0].dismiss();
                open.run(index);
            });
            box.addView(row, new LinearLayout.LayoutParams(-1, -2));
        }
        ScrollView s = new ScrollView(a);
        s.addView(box);
        d[0] = show(a, s);
        d[0].setOnDismissListener(x -> {
            if (!chosen[0] && cancelled != null) cancelled.run();
        });
    }

    static final class Banner {
        final LinearLayout view;
        private final TextView label;
        private final ProgressBar bar;
        private final TextView action;
        private final TextView close;

        Banner(Activity a, FrameLayout root) {
            view = new LinearLayout(a);
            view.setOrientation(LinearLayout.VERTICAL);
            view.setBackgroundResource(R.drawable.bg_dialog_card);
            view.setElevation(Ui.dp(a, 10));
            int p = Ui.dp(a, 12);
            view.setPadding(p, p, p, Ui.dp(a, 4));
            label = text(a, "", 14f, true);
            view.addView(label, new LinearLayout.LayoutParams(-1, -2));
            bar = new ProgressBar(a, null, android.R.attr.progressBarStyleHorizontal);
            view.addView(bar, new LinearLayout.LayoutParams(-1, -2));
            LinearLayout row = new LinearLayout(a);
            row.setGravity(Gravity.END);
            action = button(a, "", () -> {
            });
            close = button(a, a.getString(R.string.ui_tr_close), () -> view.setVisibility(View.GONE));
            row.addView(action);
            row.addView(close);
            view.addView(row, new LinearLayout.LayoutParams(-1, -2));
            view.setVisibility(View.GONE);
            FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM);
            lp.setMargins(p, 0, p, Ui.dp(a, 84));
            root.addView(view, lp);
        }

        void show(CharSequence message, CharSequence actionText, Runnable onAction, int done, int total) {
            label.setText(message);
            bar.setVisibility(total > 0 ? View.VISIBLE : View.GONE);
            bar.setMax(Math.max(1, total));
            bar.setProgress(done);
            action.setVisibility(actionText == null ? View.GONE : View.VISIBLE);
            action.setText(actionText);
            action.setOnClickListener(v -> onAction.run());
            close.setVisibility(total > 0 ? View.GONE : View.VISIBLE);
            view.setVisibility(View.VISIBLE);
        }

        void hide() {
            view.setVisibility(View.GONE);
        }
    }

    static final class MarkBar {
        final LinearLayout view;
        int tool = PdfMarks.HIGHLIGHT;
        int color = PdfMarks.COLORS[0];
        private final TextView[] tools = new TextView[4];
        private final View[] dots = new View[PdfMarks.COLORS.length];

        MarkBar(Activity a, FrameLayout root, Runnable undo, Runnable export, Runnable done) {
            view = new LinearLayout(a);
            view.setOrientation(LinearLayout.VERTICAL);
            view.setBackgroundResource(R.drawable.bg_dialog_card);
            view.setElevation(Ui.dp(a, 10));
            view.setPadding(Ui.dp(a, 8), Ui.dp(a, 4), Ui.dp(a, 8), Ui.dp(a, 8));
            LinearLayout first = new LinearLayout(a);
            int[] names = {R.string.pdft_highlight, R.string.pdft_underline, R.string.pdft_pen, R.string.pdft_note};
            for (int i = 0; i < 4; i++) {
                int index = i;
                tools[i] = button(a, a.getString(names[i]), () -> {
                    tool = index;
                    refresh(a);
                });
                first.addView(tools[i], new LinearLayout.LayoutParams(0, -2, 1f));
            }
            view.addView(first, new LinearLayout.LayoutParams(-1, -2));
            LinearLayout colors = new LinearLayout(a);
            colors.setGravity(Gravity.CENTER);
            for (int i = 0; i < dots.length; i++) {
                int index = i;
                dots[i] = new View(a);
                dots[i].setContentDescription(a.getString(R.string.pdft_color_n, i + 1));
                dots[i].setOnClickListener(v -> {
                    color = PdfMarks.COLORS[index];
                    refresh(a);
                });
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(Ui.dp(a, 32), Ui.dp(a, 32));
                lp.setMargins(Ui.dp(a, 8), Ui.dp(a, 4), Ui.dp(a, 8), Ui.dp(a, 4));
                colors.addView(dots[i], lp);
            }
            view.addView(colors, new LinearLayout.LayoutParams(-1, -2));
            LinearLayout last = new LinearLayout(a);
            last.addView(button(a, a.getString(R.string.pdft_undo), undo), new LinearLayout.LayoutParams(0, -2, 1f));
            last.addView(button(a, a.getString(R.string.pdft_export), export), new LinearLayout.LayoutParams(0, -2, 1f));
            last.addView(button(a, a.getString(R.string.pdft_done), done), new LinearLayout.LayoutParams(0, -2, 1f));
            view.addView(last, new LinearLayout.LayoutParams(-1, -2));
            FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM);
            int m = Ui.dp(a, 10);
            lp.setMargins(m, 0, m, m);
            view.setVisibility(View.GONE);
            root.addView(view, lp);
            refresh(a);
        }

        private void refresh(Activity a) {
            for (int i = 0; i < tools.length; i++) {
                tools[i].setSelected(i == tool);
                tools[i].setAlpha(i == tool ? 1f : 0.5f);
            }
            for (int i = 0; i < dots.length; i++) {
                GradientDrawable g = new GradientDrawable();
                g.setShape(GradientDrawable.OVAL);
                g.setColor(PdfMarks.COLORS[i]);
                if (PdfMarks.COLORS[i] == color) g.setStroke(Ui.dp(a, 3), Ui.attr(a, R.attr.cmPrimary));
                else g.setStroke(Ui.dp(a, 1), Ui.attr(a, R.attr.cmStrokeSoft));
                dots[i].setBackground(g);
            }
        }
    }
}
