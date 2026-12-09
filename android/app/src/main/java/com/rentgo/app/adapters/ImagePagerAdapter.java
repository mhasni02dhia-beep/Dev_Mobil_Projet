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

public class ImagePagerAdapter extends RecyclerView.Adapter<ImagePagerAdapter.ImageViewHolder> {
    private final List<VehicleImage> images;

    public ImagePagerAdapter(List<VehicleImage> images) {
        this.images = images;
    }

    @NonNull
    @Override
    public ImageViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        // ViewPager2 requires pages to fill the whole pager (match_parent), no margins.
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_image_page, parent, false);
        return new ImageViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull ImageViewHolder holder, int position) {
        VehicleImage image = images.get(position);
        if (image.image != null) {
            Glide.with(holder.image).load(image.image)
                    .placeholder(R.drawable.ic_car_placeholder)
                    .error(R.drawable.ic_car_placeholder)
                    .into(holder.image);
        } else {
            holder.image.setImageResource(R.drawable.ic_car_placeholder);
        }
    }

    @Override
    public int getItemCount() {
        return images.size();
    }

    static class ImageViewHolder extends RecyclerView.ViewHolder {
        final ImageView image;

        ImageViewHolder(View itemView) {
            super(itemView);
            image = itemView.findViewById(R.id.imagePhoto);
        }
    }
}
