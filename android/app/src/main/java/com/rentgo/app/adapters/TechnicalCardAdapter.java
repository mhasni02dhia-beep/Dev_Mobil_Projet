package com.rentgo.app.adapters;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.rentgo.app.R;

import java.util.List;

public class TechnicalCardAdapter extends RecyclerView.Adapter<TechnicalCardAdapter.ViewHolder> {
    public static class Item {
        public final int id;
        public final String title;
        public final String subtitle;
        public final String meta;
        public final String badge;
        public final Object payload;

        public Item(int id, String title, String subtitle, String meta, String badge, Object payload) {
            this.id = id; this.title = title; this.subtitle = subtitle;
            this.meta = meta; this.badge = badge; this.payload = payload;
        }
    }

    public interface Actions {
        void onEdit(Item item);
        void onDelete(Item item);
        void onExtra(Item item);
    }

    private final List<Item> items;
    private final Actions actions;

    public TechnicalCardAdapter(List<Item> items, Actions actions) { this.items=items; this.actions=actions; }

    @NonNull @Override public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) { return new ViewHolder(LayoutInflater.from(parent.getContext()).inflate(R.layout.item_technical_card,parent,false)); }

    @Override public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        Item item=items.get(position); holder.title.setText(safe(item.title)); holder.subtitle.setText(safe(item.subtitle)); holder.meta.setText(safe(item.meta)); holder.badge.setText(safe(item.badge));
        holder.badge.setVisibility(item.badge==null||item.badge.isEmpty()?View.GONE:View.VISIBLE);
        holder.edit.setOnClickListener(v -> actions.onEdit(item)); holder.delete.setOnClickListener(v -> actions.onDelete(item)); holder.extra.setOnClickListener(v -> actions.onExtra(item));
    }

    private String safe(String value){return value==null?"":value;}
    @Override public int getItemCount(){return items.size();}
    static class ViewHolder extends RecyclerView.ViewHolder {
        final TextView title; final TextView subtitle; final TextView meta; final TextView badge; final View edit; final View delete; final View extra;
        ViewHolder(View view){super(view);title=view.findViewById(R.id.textTechnicalTitle);subtitle=view.findViewById(R.id.textTechnicalSubtitle);meta=view.findViewById(R.id.textTechnicalMeta);badge=view.findViewById(R.id.textTechnicalBadge);edit=view.findViewById(R.id.btnTechnicalEdit);delete=view.findViewById(R.id.btnTechnicalDelete);extra=view.findViewById(R.id.btnTechnicalExtra);}
    }
}
