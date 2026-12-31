package com.qingbo.player;

import android.content.Context;
import android.graphics.Bitmap;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.ImageView;
import android.widget.ProgressBar;
import android.widget.TextView;

import java.util.List;

public class MediaAdapter extends BaseAdapter {
    public static final int MODE_RECENT = 0;
    public static final int MODE_LIBRARY = 1;

    private final Context context;
    private final List<MediaItem> items;
    private final ThumbnailLoader thumbnails;
    private final LayoutInflater inflater;
    private int mode;

    public MediaAdapter(Context context, List<MediaItem> items, int mode,
                        ThumbnailLoader thumbnails) {
        this.context = context;
        this.items = items;
        this.mode = mode;
        this.thumbnails = thumbnails;
        this.inflater = LayoutInflater.from(context);
    }

    public void setMode(int mode) {
        if (this.mode != mode) {
            this.mode = mode;
            notifyDataSetChanged();
        }
    }

    @Override
    public int getCount() {
        return items.size();
    }

    @Override
    public MediaItem getItem(int position) {
        return items.get(position);
    }

    @Override
    public long getItemId(int position) {
        return position;
    }

    @Override
    public View getView(int position, View convertView, ViewGroup parent) {
        ViewHolder holder;
        if (convertView == null) {
            convertView = inflater.inflate(R.layout.item_media, parent, false);
            holder = new ViewHolder();
            holder.image = convertView.findViewById(R.id.thumb_image);
            holder.fallback = convertView.findViewById(R.id.thumb_fallback);
            holder.title = convertView.findViewById(R.id.item_title);
            holder.meta = convertView.findViewById(R.id.item_meta);
            holder.progress = convertView.findViewById(R.id.item_progress);
            convertView.setTag(holder);
        } else {
            holder = (ViewHolder) convertView.getTag();
        }
        final MediaItem item = items.get(position);
        holder.title.setText(item.displayTitle());
        holder.meta.setText(buildMeta(item));

        holder.image.setImageDrawable(null);
        holder.image.setVisibility(View.INVISIBLE);
        holder.fallback.setVisibility(View.VISIBLE);
        holder.fallback.setImageResource(item.type == MediaItem.TYPE_AUDIO
                ? R.drawable.ic_music : R.drawable.ic_play);
        final String key = item.uri;
        holder.image.setTag(R.id.thumb_image, key);

        if (item.type == MediaItem.TYPE_VIDEO) {
            Bitmap cached = thumbnails.getCached(key);
            if (cached != null) {
                holder.image.setImageBitmap(cached);
                holder.image.setVisibility(View.VISIBLE);
                holder.fallback.setVisibility(View.GONE);
            } else {
                holder.image.setVisibility(View.INVISIBLE);
                thumbnails.load(item, new ThumbnailLoader.Callback() {
                    @Override
                    public void onLoaded(Bitmap bitmap) {
                        if (bitmap != null && key.equals(holder.image.getTag(R.id.thumb_image))) {
                            holder.image.setImageBitmap(bitmap);
                            holder.image.setVisibility(View.VISIBLE);
                            holder.fallback.setVisibility(View.GONE);
                        }
                    }
                });
            }
        } else {
            holder.image.setVisibility(View.GONE);
        }

        if (item.duration > 0 && item.lastPos > 0) {
            int progress = (int) Math.max(0, Math.min(1000L,
                    item.lastPos * 1000L / item.duration));
            holder.progress.setProgress(progress);
            holder.progress.setVisibility(View.VISIBLE);
        } else {
            holder.progress.setVisibility(View.GONE);
        }
        return convertView;
    }

    private String buildMeta(MediaItem item) {
        StringBuilder builder = new StringBuilder(typeLabel(item.type));
        if (mode == MODE_RECENT) {
            if (item.duration > 0) {
                builder.append(" · ").append(context.getString(
                        item.type == MediaItem.TYPE_VIDEO
                                ? R.string.resume_progress_video
                                : R.string.resume_progress_audio,
                        FormatUtils.formatTime(item.lastPos),
                        FormatUtils.formatTime(item.duration)));
            } else if (item.lastPos > 0) {
                builder.append(" · ").append(FormatUtils.formatTime(item.lastPos));
            }
        } else {
            if (item.type == MediaItem.TYPE_VIDEO && item.width > 0 && item.height > 0) {
                int shortSide = Math.min(item.width, item.height);
                builder.append(" · ").append(shortSide).append("P");
            }
            if (item.duration > 0) {
                builder.append(" · ").append(FormatUtils.formatTime(item.duration));
            }
        }
        return builder.toString();
    }

    private String typeLabel(int type) {
        return context.getString(type == MediaItem.TYPE_VIDEO
                ? R.string.label_video : R.string.label_audio);
    }

    private static class ViewHolder {
        ImageView image;
        ImageView fallback;
        TextView title;
        TextView meta;
        ProgressBar progress;
    }
}
