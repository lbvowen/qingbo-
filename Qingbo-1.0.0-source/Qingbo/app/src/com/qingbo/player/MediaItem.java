package com.qingbo.player;

import android.os.Parcel;
import android.os.Parcelable;

public class MediaItem implements Parcelable {
    public static final int TYPE_VIDEO = 0;
    public static final int TYPE_AUDIO = 1;

    public long id;
    public String uri = "";
    public String title = "";
    public int type = TYPE_VIDEO;
    public long duration;
    public int width;
    public int height;
    public long size;
    public long dateAdded;
    public String mime;
    public long lastPos;
    public long lastPlayed;

    public MediaItem() {
    }

    public MediaItem(long id, String uri, String title, int type, long duration,
                     int width, int height, long size, long dateAdded, String mime) {
        this.id = id;
        this.uri = uri == null ? "" : uri;
        this.title = title == null ? "" : title;
        this.type = type;
        this.duration = duration;
        this.width = width;
        this.height = height;
        this.size = size;
        this.dateAdded = dateAdded;
        this.mime = mime;
    }

    public String displayTitle() {
        return title == null || title.trim().isEmpty() ? "未命名" : title;
    }

    protected MediaItem(Parcel in) {
        id = in.readLong();
        uri = in.readString();
        title = in.readString();
        type = in.readInt();
        duration = in.readLong();
        width = in.readInt();
        height = in.readInt();
        size = in.readLong();
        dateAdded = in.readLong();
        mime = in.readString();
        lastPos = in.readLong();
        lastPlayed = in.readLong();
        if (uri == null) {
            uri = "";
        }
        if (title == null) {
            title = "";
        }
    }

    @Override
    public void writeToParcel(Parcel dest, int flags) {
        dest.writeLong(id);
        dest.writeString(uri);
        dest.writeString(title);
        dest.writeInt(type);
        dest.writeLong(duration);
        dest.writeInt(width);
        dest.writeInt(height);
        dest.writeLong(size);
        dest.writeLong(dateAdded);
        dest.writeString(mime);
        dest.writeLong(lastPos);
        dest.writeLong(lastPlayed);
    }

    @Override
    public int describeContents() {
        return 0;
    }

    public static final Creator<MediaItem> CREATOR = new Creator<MediaItem>() {
        @Override
        public MediaItem createFromParcel(Parcel in) {
            return new MediaItem(in);
        }

        @Override
        public MediaItem[] newArray(int size) {
            return new MediaItem[size];
        }
    };
}
