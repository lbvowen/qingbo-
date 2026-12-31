package com.qingbo.player;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

public final class HistoryStore {
    private static final Object LOCK = new Object();
    private static final String PREFS = "qingbo_history";
    private static final String KEY = "records";
    private static final int MAX_RECORDS = 500;

    private HistoryStore() {
    }

    private static SharedPreferences prefs(Context context) {
        return context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    private static List<MediaItem> read(Context context) {
        List<MediaItem> result = new ArrayList<>();
        try {
            String json = prefs(context).getString(KEY, null);
            if (json == null || json.isEmpty()) {
                return result;
            }
            JSONArray array = new JSONArray(json);
            for (int i = 0; i < array.length(); i++) {
                JSONObject obj = array.optJSONObject(i);
                if (obj == null) {
                    continue;
                }
                MediaItem item = new MediaItem();
                item.id = obj.optLong("id", -1);
                item.uri = obj.optString("uri", "");
                item.title = obj.optString("title", "");
                item.type = obj.optInt("type", MediaItem.TYPE_VIDEO);
                item.duration = obj.optLong("duration", 0);
                item.width = obj.optInt("width", 0);
                item.height = obj.optInt("height", 0);
                item.size = obj.optLong("size", 0);
                item.mime = obj.optString("mime", "");
                item.lastPos = obj.optLong("lastPos", 0);
                item.lastPlayed = obj.optLong("lastPlayed", 0);
                item.dateAdded = item.lastPlayed / 1000L;
                if (!item.uri.isEmpty()) {
                    result.add(item);
                }
                if (result.size() >= MAX_RECORDS) {
                    break;
                }
            }
        } catch (Exception ignored) {
            // A broken history must never prevent the home screen from opening.
        }
        Collections.sort(result, new Comparator<MediaItem>() {
            @Override
            public int compare(MediaItem a, MediaItem b) {
                return Long.compare(b.lastPlayed, a.lastPlayed);
            }
        });
        return result;
    }

    private static void write(Context context, List<MediaItem> items) {
        JSONArray array = new JSONArray();
        for (MediaItem item : items) {
            try {
                JSONObject obj = new JSONObject();
                obj.put("id", item.id);
                obj.put("uri", item.uri);
                obj.put("title", item.title);
                obj.put("type", item.type);
                obj.put("duration", item.duration);
                obj.put("width", item.width);
                obj.put("height", item.height);
                obj.put("size", item.size);
                obj.put("mime", item.mime);
                obj.put("lastPos", item.lastPos);
                obj.put("lastPlayed", item.lastPlayed);
                array.put(obj);
            } catch (Exception ignored) {
            }
        }
        prefs(context).edit().putString(KEY, array.toString()).apply();
    }

    public static List<MediaItem> load(Context context) {
        synchronized (LOCK) {
            return read(context);
        }
    }

    public static MediaItem find(Context context, String uri) {
        if (uri == null) {
            return null;
        }
        synchronized (LOCK) {
            for (MediaItem item : read(context)) {
                if (uri.equals(item.uri)) {
                    return item;
                }
            }
        }
        return null;
    }

    public static void record(Context context, MediaItem item) {
        if (item == null || item.uri == null || item.uri.isEmpty()) {
            return;
        }
        synchronized (LOCK) {
            List<MediaItem> items = read(context);
            removeByUri(items, item.uri);
            item.lastPlayed = System.currentTimeMillis();
            items.add(0, item);
            trim(items);
            write(context, items);
        }
    }

    public static void updateProgress(Context context, MediaItem item) {
        if (item == null || item.uri == null || item.uri.isEmpty()) {
            return;
        }
        synchronized (LOCK) {
            List<MediaItem> items = read(context);
            MediaItem old = null;
            int index = -1;
            for (int i = 0; i < items.size(); i++) {
                if (item.uri.equals(items.get(i).uri)) {
                    old = items.get(i);
                    index = i;
                    break;
                }
            }
            if (old == null) {
                item.lastPlayed = System.currentTimeMillis();
                items.add(0, item);
            } else {
                old.id = item.id;
                old.title = item.title;
                old.type = item.type;
                old.duration = item.duration;
                old.width = item.width;
                old.height = item.height;
                old.size = item.size;
                old.mime = item.mime;
                old.lastPos = item.lastPos;
            }
            trim(items);
            write(context, items);
        }
    }

    public static void remove(Context context, String uri) {
        if (uri == null || uri.isEmpty()) {
            return;
        }
        synchronized (LOCK) {
            List<MediaItem> items = read(context);
            removeByUri(items, uri);
            write(context, items);
        }
    }

    private static void removeByUri(List<MediaItem> items, String uri) {
        for (int i = items.size() - 1; i >= 0; i--) {
            if (uri.equals(items.get(i).uri)) {
                items.remove(i);
            }
        }
    }

    private static void trim(List<MediaItem> items) {
        while (items.size() > MAX_RECORDS) {
            items.remove(items.size() - 1);
        }
    }
}
