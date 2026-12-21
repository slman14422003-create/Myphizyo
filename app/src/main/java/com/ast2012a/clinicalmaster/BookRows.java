package com.ast2012a.clinicalmaster;

import android.content.Context;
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
    public View getView(int position, View convert, ViewGroup parent) {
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
        int edge = Ui.dp(context, 14);
        row.setPaddingRelative(edge + Ui.dp(context, 14) * Math.min(4, item.depth), Ui.dp(context, 10),
                Ui.dp(context, 4), Ui.dp(context, 10));
        h.more.setVisibility(item.more == null ? View.INVISIBLE : View.VISIBLE);
        h.more.setOnClickListener(item.more == null ? null : v -> item.more.run());
        row.setOnClickListener(v -> item.open.run());
        return row;
    }
}
