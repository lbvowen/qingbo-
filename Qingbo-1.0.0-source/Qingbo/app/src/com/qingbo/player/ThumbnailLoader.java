package com.qingbo.player;

import android.content.Context;
import android.graphics.Bitmap;
import android.media.MediaMetadataRetriever;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.util.LruCache;
import android.util.Size;

import java.util.Collections;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadFactory;

public class ThumbnailLoader {
    public interface Callback {
        void onLoaded(Bitmap bitmap);
    }

    private final Context context;
    private final LruCache<String, Bitmap> cache;
    private final Set<String> pending = Collections.synchronizedSet(new HashSet<String>());
    private final ExecutorService executor;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    public ThumbnailLoader(Context context) {
        this.context = context.getApplicationContext();
        int maxKb = (int) (Runtime.getRuntime().maxMemory() / 1024L / 8L);
        maxKb = Math.max(4 * 1024, Math.min(12 * 1024, maxKb));
        cache = new LruCache<String, Bitmap>(maxKb) {
            @Override
            protected int sizeOf(String key, Bitmap value) {
                return value.getByteCount() / 1024;
            }
        };
        executor = Executors.newFixedThreadPool(2, new ThreadFactory() {
            @Override
            public Thread newThread(Runnable runnable) {
                Thread thread = new Thread(runnable, "qingbo-thumb");
                thread.setDaemon(true);
                return thread;
            }
        });
    }

    public Bitmap getCached(String key) {
        return key == null ? null : cache.get(key);
    }

    public void load(final MediaItem item, final Callback callback) {
        if (item == null || item.type != MediaItem.TYPE_VIDEO || item.uri == null
                || item.uri.isEmpty()) {
            if (callback != null) {
                callback.onLoaded(null);
            }
            return;
        }
        final String key = item.uri;
        Bitmap cached = cache.get(key);
        if (cached != null) {
            if (callback != null) {
                callback.onLoaded(cached);
            }
            return;
        }
        if (!pending.add(key)) {
            if (callback != null) {
                callback.onLoaded(null);
            }
            return;
        }
        try {
            executor.execute(new Runnable() {
                @Override
                public void run() {
                    Bitmap bitmap = null;
                    try {
                        bitmap = loadBitmap(item);
                    } catch (Throwable ignored) {
                    }
                    if (bitmap != null) {
                        cache.put(key, bitmap);
                    }
                    pending.remove(key);
                    final Bitmap result = bitmap;
                    if (callback == null) {
                        return;
                    }
                    mainHandler.post(new Runnable() {
                        @Override
                        public void run() {
                            callback.onLoaded(result);
                        }
                    });
                }
            });
        } catch (Exception ignored) {
            pending.remove(key);
            if (callback != null) {
                callback.onLoaded(null);
            }
        }
    }

    private Bitmap loadBitmap(MediaItem item) {
        Uri uri = Uri.parse(item.uri);
        if (Build.VERSION.SDK_INT >= 29) {
            try {
                Bitmap bitmap = context.getContentResolver().loadThumbnail(
                        uri, new Size(320, 180), null);
                if (bitmap != null) {
                    return bitmap;
                }
            } catch (Throwable ignored) {
            }
        }
        if (item.id > 0) {
            try {
                Bitmap bitmap = MediaStore.Video.Thumbnails.getThumbnail(
                        context.getContentResolver(), item.id,
                        MediaStore.Video.Thumbnails.MINI_KIND, null);
                if (bitmap != null) {
                    return bitmap;
                }
            } catch (Throwable ignored) {
            }
        }
        MediaMetadataRetriever retriever = new MediaMetadataRetriever();
        try {
            if ("content".equals(uri.getScheme())) {
                retriever.setDataSource(context, uri);
            } else if (uri.getPath() != null) {
                retriever.setDataSource(uri.getPath());
            }
            return retriever.getFrameAtTime(-1, MediaMetadataRetriever.OPTION_CLOSEST_SYNC);
        } catch (Throwable ignored) {
            return null;
        } finally {
            try {
                retriever.release();
            } catch (Throwable ignored) {
            }
        }
    }

    public void shutdown() {
        try {
            executor.shutdownNow();
        } catch (Exception ignored) {
        }
        cache.evictAll();
    }
}
