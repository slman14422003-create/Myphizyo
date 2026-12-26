package com.ast2012a.clinicalmaster;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.RecyclerView;

import java.util.ArrayList;
import java.util.List;

public class CaseRowAdapter extends RecyclerView.Adapter<CaseRowAdapter.ViewHolder> {
    public interface Callback {
        void onOpen(CaseItem item, View row);
        void onEdit(CaseItem item);
        void onDelete(CaseItem item);
        void onToggleFavorite(CaseItem item);
    }

    private List<CaseItem> items = new ArrayList<>();
    private final Callback callback;

    public CaseRowAdapter(Callback callback) {
        this.callback = callback;
    }

    private List<String> signatures = new ArrayList<>();

    public void setItems(Context context, List<CaseItem> newItems) {
        final List<CaseItem> next = newItems == null ? new ArrayList<CaseItem>() : newItems;
        final List<CaseItem> prev = items;
        final List<String> prevSigs = signatures;
        final List<String> nextSigs = new ArrayList<>(next.size());
        for (CaseItem c : next) {
            nextSigs.add(c.title + '|' + c.category + '|' + c.stage + '|' + c.severity + '|' + c.mode + '|'
                    + c.sessionsPerWeek + '|' + c.duration + '|' + c.freq + '|' + CaseItem.joinList(c.regions) + '|'
                    + FavoritesManager.isFavorite(context, c.title));
        }
        DiffUtil.DiffResult diff = DiffUtil.calculateDiff(new DiffUtil.Callback() {
            @Override
            public int getOldListSize() {
                return prev.size();
            }

            @Override
            public int getNewListSize() {
                return next.size();
            }

            @Override
            public boolean areItemsTheSame(int o, int n) {
                return String.valueOf(prev.get(o).id).equals(String.valueOf(next.get(n).id));
            }

            @Override
            public boolean areContentsTheSame(int o, int n) {
                return prevSigs.get(o).equals(nextSigs.get(n));
            }
        });
        items = next;
        signatures = nextSigs;
        diff.dispatchUpdatesTo(this);
    }

    CaseItem itemAt(int position) {
        return position >= 0 && position < items.size() ? items.get(position) : null;
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_case_row, parent, false);
        Ui.applyPressFeedback(v);
        return new ViewHolder(v);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        final CaseItem item = items.get(position);
        Context ctx = holder.itemView.getContext();

        holder.title.setText(BidiText.fix(item.title));

        holder.badges.removeAllViews();
        int shown = 0;
        if (item.category != null && !item.category.trim().isEmpty()) {
            addBadge(holder.badges, item.category.trim(), "EMS");
            shown++;
        }
        if (item.stage != null && !item.stage.trim().isEmpty()) {
            addBadge(holder.badges, item.stage.trim(), "");
            shown++;
        }
        if (item.severity != null && !item.severity.trim().isEmpty()) {
            addBadge(holder.badges, item.severity.trim(), "");
            shown++;
        }
        if (shown == 0) {
            ProtocolParser.Modes modes = ProtocolParser.parseModes(item.mode);
            for (ProtocolParser.ModeChip chip : modes.chips) {
                if (shown == 3) break;
                addBadge(holder.badges, (chip.type.isEmpty() ? "" : chip.type + " ") + chip.number, chip.type);
                shown++;
            }
            if (modes.chips.isEmpty()) {
                if (ProtocolParser.hasTens(item.mode)) addBadge(holder.badges, "TENS", "TENS");
                if (ProtocolParser.hasEms(item.mode)) addBadge(holder.badges, "EMS", "EMS");
            }
        }
        holder.badges.setVisibility(holder.badges.getChildCount() == 0 ? View.GONE : View.VISIBLE);

        StringBuilder meta = new StringBuilder();
        String regions = CaseItem.joinList(item.regions);
        if (!regions.isEmpty()) meta.append(regions);
        if (item.sessionsPerWeek > 0) {
            if (meta.length() > 0) meta.append(" \u00b7 ");
            meta.append(ctx.getString(R.string.fmt_per_week, item.sessionsPerWeek));
        }
        if (item.duration != null && !item.duration.trim().isEmpty()) {
            if (meta.length() > 0) meta.append(" \u00b7 ");
            meta.append(item.duration.trim());
        }
        String freq = ProtocolParser.shortFrequency(item.freq);
        if (!freq.isEmpty()) {
            if (meta.length() > 0) meta.append(" \u00b7 ");
            meta.append(freq);
        }
        if (meta.length() == 0) {
            holder.meta.setVisibility(View.GONE);
        } else {
            holder.meta.setText(BidiText.fix(meta.toString()));
            holder.meta.setVisibility(View.VISIBLE);
        }

        boolean fav = FavoritesManager.isFavorite(ctx, item.title);
        holder.favorite.setImageResource(fav ? R.drawable.ic_star_filled : R.drawable.ic_star_outline);

        holder.itemView.setOnClickListener(v -> { if (callback != null) callback.onOpen(item, holder.itemView); });
        holder.favorite.setOnClickListener(v -> {
            Ui.popAnimation(holder.favorite);
            if (callback != null) callback.onToggleFavorite(item);
        });
        holder.editBtn.setOnClickListener(v -> { if (callback != null) callback.onEdit(item); });
        holder.deleteBtn.setOnClickListener(v -> { if (callback != null) callback.onDelete(item); });

        Ui.applyPressFeedback(holder.itemView);
        Ui.applyPressFeedback(holder.editBtn);
        Ui.applyPressFeedback(holder.deleteBtn);
    }

    private void addBadge(LinearLayout parent, String text, String type) {
        Context ctx = parent.getContext();
        TextView badge = (TextView) LayoutInflater.from(ctx).inflate(R.layout.item_badge, parent, false);
        badge.setText(text);
        badge.setTextDirection(View.TEXT_DIRECTION_LOCALE);
        if ("EMS".equals(type)) {
            badge.setBackgroundResource(R.drawable.bg_badge_ems);
            badge.setTextColor(Ui.attr(ctx, R.attr.cmOnPrimaryContainer));
        } else {
            badge.setBackgroundResource(R.drawable.bg_badge_tens);
            badge.setTextColor(ctx.getColor(R.color.m3_on_secondary_container));
        }
        LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) badge.getLayoutParams();
        lp.setMarginEnd(Ui.dp(ctx, 6));
        parent.addView(badge);
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    static class ViewHolder extends RecyclerView.ViewHolder {
        final TextView title;
        final TextView meta;
        final LinearLayout badges;
        final ImageView favorite;
        final TextView editBtn;
        final TextView deleteBtn;

        ViewHolder(View itemView) {
            super(itemView);
            title = itemView.findViewById(R.id.row_title);
            meta = itemView.findViewById(R.id.row_meta);
            badges = itemView.findViewById(R.id.row_badges);
            favorite = itemView.findViewById(R.id.row_favorite);
            editBtn = itemView.findViewById(R.id.btn_edit);
            deleteBtn = itemView.findViewById(R.id.btn_delete);
        }
    }
}
