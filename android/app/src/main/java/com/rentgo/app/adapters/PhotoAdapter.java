package com.rentgo.app.adapters;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
import com.rentgo.app.R;
import com.rentgo.app.models.VehicleImage;

import java.util.List;

public class PhotoAdapter extends RecyclerView.Adapter<PhotoAdapter.PhotoViewHolder> {
    public interface PhotoActions {
        void onDelete(VehicleImage image);
    }

    private final List<VehicleImage> images;
    private final PhotoActions actions;

    public PhotoAdapter(List<VehicleImage> images, PhotoActions actions) {
        this.images = images;
        this.actions = actions;
    }

    @NonNull
    @Override
    public PhotoViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_photo, parent, false);
        return new PhotoViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull PhotoViewHolder holder, int position) {
        VehicleImage image = images.get(position);
        if (image.image != null) {
            Glide.with(holder.image).load(image.image)
                    .placeholder(R.drawable.ic_car_placeholder)
                    .error(R.drawable.ic_car_placeholder)
                    .into(holder.image);
        } else {
            holder.image.setImageResource(R.drawable.ic_car_placeholder);
        }
        holder.delete.setOnClickListener(v -> actions.onDelete(image));
    }

    @Override
    public int getItemCount() {
        return images.size();
    }

    static class PhotoViewHolder extends RecyclerView.ViewHolder {
        final ImageView image;
        final View delete;

        PhotoViewHolder(View itemView) {
            super(itemView);
            image = itemView.findViewById(R.id.imagePhoto);
            delete = itemView.findViewById(R.id.btnDeletePhoto);
        }
    }
}
