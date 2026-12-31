package com.qingbo.player;

import java.util.Locale;

public final class FormatUtils {
    private FormatUtils() {
    }

    public static String formatTime(long ms) {
        if (ms < 0) {
            ms = 0;
        }
        long totalSeconds = ms / 1000L;
        long hours = totalSeconds / 3600L;
        long minutes = (totalSeconds % 3600L) / 60L;
        long seconds = totalSeconds % 60L;
        if (hours > 0) {
            return String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds);
        }
        return String.format(Locale.US, "%d:%02d", minutes, seconds);
    }

    public static String formatSpeed(float speed) {
        String value = String.format(Locale.US, "%.2f", speed);
        value = value.replaceAll("0+$", "");
        value = value.replaceAll("\\.$", "");
        if (!value.contains(".")) {
            value += ".0";
        }
        return value + "x";
    }
}
