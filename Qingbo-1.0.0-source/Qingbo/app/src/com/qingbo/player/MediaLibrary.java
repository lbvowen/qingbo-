package com.qingbo.player;

import android.Manifest;
import android.content.ContentUris;
import android.content.Context;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.provider.MediaStore;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class MediaLibrary {
    public static final int FILTER_ALL = 0;
    public static final int FILTER_VIDEO = 1;
    public static final int FILTER_AUDIO = 2;

    private MediaLibrary() {
    }

    public static boolean canReadVideo(Context context) {
        if (Build.VERSION.SDK_INT >= 34) {
            if (context.checkSelfPermission(Manifest.permission.READ_MEDIA_VIDEO)
                    == PackageManager.PERMISSION_GRANTED) {
                return true;
            }
            // 用户可能选择了“仅允许访问部分视频”，此时 MediaStore 只返回已选项目。
            return context.checkSelfPermission(
                    Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)
                    == PackageManager.PERMISSION_GRANTED;
        }
        if (Build.VERSION.SDK_INT >= 33) {
            return context.checkSelfPermission(Manifest.permission.READ_MEDIA_VIDEO)
                    == PackageManager.PERMISSION_GRANTED;
        }
        return context.checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE)
                == PackageManager.PERMISSION_GRANTED;
    }

    public static boolean canReadAudio(Context context) {
        if (Build.VERSION.SDK_INT >= 33) {
            return context.checkSelfPermission(Manifest.permission.READ_MEDIA_AUDIO)
                    == PackageManager.PERMISSION_GRANTED;
        }
        return context.checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE)
                == PackageManager.PERMISSION_GRANTED;
    }

    public static boolean hasMediaPermission(Context context) {
        return canReadVideo(context) || canReadAudio(context);
    }

    public static List<MediaItem> query(Context context, int filter) {
        Context app = context.getApplicationContext();
        List<MediaItem> all = new ArrayList<>();
        if (canReadVideo(app)) {
            all.addAll(queryVideos(app));
        }
        if (canReadAudio(app)) {
            all.addAll(queryAudios(app));
        }
        Collections.sort(all, new Comparator<MediaItem>() {
            @Override
            public int compare(MediaItem a, MediaItem b) {
                int date = Long.compare(b.dateAdded, a.dateAdded);
                if (date != 0) {
                    return date;
                }
                return a.displayTitle().compareToIgnoreCase(b.displayTitle());
            }
        });
        return filter(all, filter);
    }

    public static List<MediaItem> filter(List<MediaItem> items, int filter) {
        if (filter == FILTER_ALL) {
            return new ArrayList<>(items);
        }
        int type = filter == FILTER_VIDEO ? MediaItem.TYPE_VIDEO : MediaItem.TYPE_AUDIO;
        List<MediaItem> result = new ArrayList<>();
        for (MediaItem item : items) {
            if (item.type == type) {
                result.add(item);
            }
        }
        return result;
    }

    public static void mergeHistory(Context context, List<MediaItem> items) {
        List<MediaItem> history = HistoryStore.load(context);
        Map<String, MediaItem> map = new HashMap<>();
        for (MediaItem item : history) {
            map.put(item.uri, item);
        }
        for (MediaItem item : items) {
            MediaItem record = map.get(item.uri);
            if (record != null) {
                item.lastPos = record.lastPos;
                if (item.duration <= 0) {
                    item.duration = record.duration;
                }
            }
        }
    }

    private static List<MediaItem> queryVideos(Context context) {
        List<MediaItem> result = new ArrayList<>();
        String[] projection = new String[]{
                MediaStore.Video.Media._ID,
                MediaStore.MediaColumns.DISPLAY_NAME,
                MediaStore.Video.Media.DURATION,
                MediaStore.Video.Media.WIDTH,
                MediaStore.Video.Media.HEIGHT,
                MediaStore.MediaColumns.SIZE,
                MediaStore.MediaColumns.DATE_ADDED,
                MediaStore.MediaColumns.MIME_TYPE
        };
        String sort = MediaStore.MediaColumns.DATE_ADDED + " DESC";
        Cursor cursor = null;
        try {
            cursor = context.getContentResolver().query(
                    MediaStore.Video.Media.EXTERNAL_CONTENT_URI, projection, null, null, sort);
            if (cursor == null) {
                return result;
            }
            int idCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media._ID);
            int nameCol = cursor.getColumnIndex(MediaStore.MediaColumns.DISPLAY_NAME);
            int durationCol = cursor.getColumnIndex(MediaStore.Video.Media.DURATION);
            int widthCol = cursor.getColumnIndex(MediaStore.Video.Media.WIDTH);
            int heightCol = cursor.getColumnIndex(MediaStore.Video.Media.HEIGHT);
            int sizeCol = cursor.getColumnIndex(MediaStore.MediaColumns.SIZE);
            int dateCol = cursor.getColumnIndex(MediaStore.MediaColumns.DATE_ADDED);
            int mimeCol = cursor.getColumnIndex(MediaStore.MediaColumns.MIME_TYPE);
            while (cursor.moveToNext()) {
                long id = cursor.getLong(idCol);
                String name = nameCol >= 0 && !cursor.isNull(nameCol) ? cursor.getString(nameCol) : null;
                long duration = durationCol >= 0 && !cursor.isNull(durationCol)
                        ? cursor.getLong(durationCol) : 0;
                int width = widthCol >= 0 && !cursor.isNull(widthCol) ? cursor.getInt(widthCol) : 0;
                int height = heightCol >= 0 && !cursor.isNull(heightCol) ? cursor.getInt(heightCol) : 0;
                long size = sizeCol >= 0 && !cursor.isNull(sizeCol) ? cursor.getLong(sizeCol) : 0;
                long date = dateCol >= 0 && !cursor.isNull(dateCol) ? cursor.getLong(dateCol) : 0;
                String mime = mimeCol >= 0 && !cursor.isNull(mimeCol) ? cursor.getString(mimeCol) : null;
                Uri uri = ContentUris.withAppendedId(
                        MediaStore.Video.Media.EXTERNAL_CONTENT_URI, id);
                MediaItem item = new MediaItem(id, uri.toString(),
                        name == null || name.trim().isEmpty() ? "未命名" : name,
                        MediaItem.TYPE_VIDEO, duration, width, height, size, date, mime);
                result.add(item);
            }
        } catch (Exception ignored) {
            // Missing permission or a vendor media store bug should just yield no videos.
        } finally {
            if (cursor != null) {
                cursor.close();
            }
        }
        return result;
    }

    private static List<MediaItem> queryAudios(Context context) {
        List<MediaItem> result = new ArrayList<>();
        String[] projection = new String[]{
                MediaStore.Audio.Media._ID,
                MediaStore.Audio.Media.TITLE,
                MediaStore.MediaColumns.DISPLAY_NAME,
                MediaStore.Audio.Media.DURATION,
                MediaStore.MediaColumns.SIZE,
                MediaStore.MediaColumns.DATE_ADDED,
                MediaStore.MediaColumns.MIME_TYPE
        };
        String sort = MediaStore.MediaColumns.DATE_ADDED + " DESC";
        Cursor cursor = null;
        try {
            cursor = context.getContentResolver().query(
                    MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, projection, null, null, sort);
            if (cursor == null) {
                return result;
            }
            int idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID);
            int titleCol = cursor.getColumnIndex(MediaStore.Audio.Media.TITLE);
            int nameCol = cursor.getColumnIndex(MediaStore.MediaColumns.DISPLAY_NAME);
            int durationCol = cursor.getColumnIndex(MediaStore.Audio.Media.DURATION);
            int sizeCol = cursor.getColumnIndex(MediaStore.MediaColumns.SIZE);
            int dateCol = cursor.getColumnIndex(MediaStore.MediaColumns.DATE_ADDED);
            int mimeCol = cursor.getColumnIndex(MediaStore.MediaColumns.MIME_TYPE);
            while (cursor.moveToNext()) {
                long id = cursor.getLong(idCol);
                String title = titleCol >= 0 && !cursor.isNull(titleCol)
                        ? cursor.getString(titleCol) : null;
                String name = nameCol >= 0 && !cursor.isNull(nameCol) ? cursor.getString(nameCol) : null;
                if (title == null || title.trim().isEmpty()) {
                    title = name;
                }
                long duration = durationCol >= 0 && !cursor.isNull(durationCol)
                        ? cursor.getLong(durationCol) : 0;
                long size = sizeCol >= 0 && !cursor.isNull(sizeCol) ? cursor.getLong(sizeCol) : 0;
                long date = dateCol >= 0 && !cursor.isNull(dateCol) ? cursor.getLong(dateCol) : 0;
                String mime = mimeCol >= 0 && !cursor.isNull(mimeCol) ? cursor.getString(mimeCol) : null;
                Uri uri = ContentUris.withAppendedId(
                        MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id);
                MediaItem item = new MediaItem(id, uri.toString(),
                        title == null || title.trim().isEmpty() ? "未命名" : title,
                        MediaItem.TYPE_AUDIO, duration, 0, 0, size, date, mime);
                result.add(item);
            }
        } catch (Exception ignored) {
            // See queryVideos().
        } finally {
            if (cursor != null) {
                cursor.close();
            }
        }
        return result;
    }
}
