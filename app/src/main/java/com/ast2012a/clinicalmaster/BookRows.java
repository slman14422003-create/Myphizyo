package com.ast2012a.clinicalmaster;

import android.content.Context;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

final class BookRows extends BaseAdapter {
    static final class Row {
        String title;
        String sub;
        int depth;
        Runnable open;
        Runnable more;
        boolean header;
    }

    private static final class Holder {
        TextView title;
        TextView sub;
        TextView more;
    }

    private final Context context;
    final List<Row> rows = new ArrayList<>();

    BookRows(Context context) {
        this.context = context;
    }

    @Override
    public int getCount() {
        return rows.size();
    }

    @Override
    public Object getItem(int position) {
        return rows.get(position);
    }

    @Override
    public long getItemId(int position) {
        return position;
    }

    @Override
    public int getViewTypeCount() {
        return 2;
    }

    @Override
    public int getItemViewType(int position) {
        return rows.get(position).header ? 1 : 0;
    }

    @Override
    public boolean isEnabled(int position) {
        return !rows.get(position).header;
    }

    @Override
    public View getView(int position, View convert, ViewGroup parent) {
        if (rows.get(position).header) {
            TextView t = convert instanceof TextView ? (TextView) convert : null;
            if (t == null) {
                t = new TextView(context);
                t.setTextSize(14);
                t.setTypeface(null, Typeface.BOLD);
                t.setTextColor(context.getColor(R.color.text_secondary));
                t.setPaddingRelative(Ui.dp(context, 4), Ui.dp(context, 10), Ui.dp(context, 4), Ui.dp(context, 2));
            }
            t.setText(rows.get(position).title);
            return t;
        }
        LinearLayout row = (LinearLayout) convert;
        Holder h;
        if (row == null) {
            h = new Holder();
            row = new LinearLayout(context);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setBackgroundResource(R.drawable.bg_card_elevated);
            LinearLayout texts = new LinearLayout(context);
            texts.setOrientation(LinearLayout.VERTICAL);
            h.title = new TextView(context);
            h.title.setTextSize(16);
            h.title.setTextColor(context.getColor(R.color.text_primary));
            h.sub = new TextView(context);
            h.sub.setTextSize(13);
            h.sub.setTextColor(context.getColor(R.color.text_secondary));
            texts.addView(h.title);
            texts.addView(h.sub);
            row.addView(texts, new LinearLayout.LayoutParams(0, -2, 1f));
            h.more = new TextView(context);
            h.more.setText("\u22EE");
            h.more.setTextSize(22);
            h.more.setGravity(Gravity.CENTER);
            h.more.setTextColor(context.getColor(R.color.text_secondary));
            h.more.setContentDescription(context.getString(R.string.ui_more));
            row.addView(h.more, new LinearLayout.LayoutParams(Ui.dp(context, 48), Ui.dp(context, 48)));
            row.setTag(h);
        } else {
            h = (Holder) row.getTag();
        }
        Row item = rows.get(position);
        h.title.setText(item.title);
        h.sub.setText(item.sub);
        h.sub.setVisibility(item.sub == null || item.sub.isEmpty() ? View.GONE : View.VISIBLE);
        int edge = Ui.dp(context, 14);
        row.setPaddingRelative(edge + Ui.dp(context, 14) * Math.min(4, item.depth), Ui.dp(context, 10),
                Ui.dp(context, 4), Ui.dp(context, 10));
        h.more.setVisibility(item.more == null ? View.INVISIBLE : View.VISIBLE);
        h.more.setOnClickListener(item.more == null ? null : v -> item.more.run());
        row.setOnClickListener(v -> item.open.run());
        return row;
    }
}
