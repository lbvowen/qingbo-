package com.qingbo.player;

import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.provider.OpenableColumns;
import android.webkit.MimeTypeMap;

import java.util.Locale;

public final class MediaUtils {
    private MediaUtils() {
    }

    /**
     * Builds a displayable media item for a URI received from a picker or another app.
     * typeHint is -1 when unknown, otherwise MediaItem.TYPE_VIDEO / TYPE_AUDIO.
     */
    public static MediaItem fromUri(Context context, Uri uri, int typeHint) {
        if (uri == null) {
            return null;
        }
        Context app = context.getApplicationContext();
        String mime = null;
        String name = null;
        long size = -1;
        try {
            mime = app.getContentResolver().getType(uri);
        } catch (Exception ignored) {
        }
        try (Cursor cursor = app.getContentResolver().query(
                uri, new String[]{OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE},
                null, null, null)) {
            if (cursor != null && cursor.moveToFirst()) {
                int nameCol = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                int sizeCol = cursor.getColumnIndex(OpenableColumns.SIZE);
                if (nameCol >= 0 && !cursor.isNull(nameCol)) {
                    name = cursor.getString(nameCol);
                }
                if (sizeCol >= 0 && !cursor.isNull(sizeCol)) {
                    size = cursor.getLong(sizeCol);
                }
            }
        } catch (Exception ignored) {
        }
        if (name == null || name.trim().isEmpty()) {
            name = nameFromUri(uri);
        }
        if (mime == null) {
            mime = mimeFromName(name);
        }
        int type = typeHint;
        if (type != MediaItem.TYPE_VIDEO && type != MediaItem.TYPE_AUDIO) {
            type = typeFromMime(mime);
        }
        if (type != MediaItem.TYPE_VIDEO && type != MediaItem.TYPE_AUDIO) {
            type = typeFromName(name);
        }
        long id = -1;
        if ("media".equals(uri.getAuthority())) {
            String last = uri.getLastPathSegment();
            if (last != null) {
                try {
                    id = Long.parseLong(last);
                } catch (NumberFormatException ignored) {
                }
            }
        }
        return new MediaItem(id, uri.toString(),
                name == null || name.trim().isEmpty() ? "未命名" : name,
                type, 0, 0, 0, Math.max(0, size),
                System.currentTimeMillis() / 1000L, mime);
    }

    public static int typeFromMime(String mime) {
        if (mime != null) {
            String lower = mime.toLowerCase(Locale.US);
            if (lower.startsWith("audio/")) {
                return MediaItem.TYPE_AUDIO;
            }
            if (lower.startsWith("video/")) {
                return MediaItem.TYPE_VIDEO;
            }
        }
        return -1;
    }

    public static int typeFromName(String name) {
        String lower = name == null ? "" : name.toLowerCase(Locale.US);
        int dot = lower.lastIndexOf('.');
        String ext = dot >= 0 ? lower.substring(dot + 1) : "";
        if (ext.equals("mp3") || ext.equals("m4a") || ext.equals("aac") || ext.equals("flac")
                || ext.equals("wav") || ext.equals("ogg") || ext.equals("opus") || ext.equals("ape")
                || ext.equals("wma") || ext.equals("amr") || ext.equals("mid") || ext.equals("midi")) {
            return MediaItem.TYPE_AUDIO;
        }
        return MediaItem.TYPE_VIDEO;
    }

    public static String mimeFromName(String name) {
        if (name == null) {
            return null;
        }
        int dot = name.lastIndexOf('.');
        if (dot < 0 || dot == name.length() - 1) {
            return null;
        }
        String ext = name.substring(dot + 1).toLowerCase(Locale.US);
        return MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext);
    }

    private static String nameFromUri(Uri uri) {
        String last = uri.getLastPathSegment();
        if (last == null) {
            return "未命名";
        }
        last = Uri.decode(last);
        int slash = last.lastIndexOf('/');
        if (slash >= 0) {
            last = last.substring(slash + 1);
        }
        int colon = last.lastIndexOf(':');
        if (colon >= 0) {
            last = last.substring(colon + 1);
        }
        return last.trim().isEmpty() ? "未命名" : last;
    }
}
