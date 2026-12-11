package com.videograb.android;

import java.util.ArrayList;
import java.util.Locale;

/** Immutable export settings for the timeline editor. */
final class StudioPlan {
    final int start;
    final int end;
    final int crop;
    final int brightness;
    final int contrast;
    final int saturation;
    final int volume;
    final int rotation;
    final int quality;

    StudioPlan(int start, int end, int crop, int brightness, int contrast,
               int saturation, int volume, int rotation) {
        this(start, end, crop, brightness, contrast, saturation, volume, rotation, 1);
    }

    StudioPlan(int start, int end, int crop, int brightness, int contrast,
               int saturation, int volume, int rotation, int quality) {
        if (start < 0 || end - start < 100 || crop < 0 || crop > 3
                || rotation < 0 || rotation > 3 || quality < 0 || quality > 2) {
            throw new IllegalArgumentException("Invalid edit settings");
        }
        for (int value : new int[] {brightness, contrast, saturation, volume}) {
            if (value < 0 || value > 100) throw new IllegalArgumentException("Invalid effect");
        }
        this.start = start;
        this.end = end;
        this.crop = crop;
        this.brightness = brightness;
        this.contrast = contrast;
        this.saturation = saturation;
        this.volume = volume;
        this.rotation = rotation;
        this.quality = quality;
    }

    static String sec(int milliseconds) {
        return String.format(Locale.US, "%.3f", milliseconds / 1000.0);
    }

    int crf() {
        if (quality == 0) return 28;
        if (quality == 2) return 18;
        return 23;
    }

    String filter() {
        ArrayList<String> filters = new ArrayList<>();
        if (rotation == 1) filters.add("transpose=1");
        if (rotation == 2) {
            filters.add("hflip");
            filters.add("vflip");
        }
        if (rotation == 3) filters.add("transpose=2");
        if (crop > 0) {
            String ratio = crop == 1 ? "1" : crop == 2 ? "16/9" : "9/16";
            filters.add("crop=trunc(min(iw\\,ih*(" + ratio + "))/2)*2:"
                    + "trunc(min(ih\\,iw/(" + ratio + "))/2)*2");
        }
        filters.add("scale=trunc(iw/2)*2:trunc(ih/2)*2");
        filters.add(String.format(
                Locale.US,
                "eq=brightness=%.3f:contrast=%.3f:saturation=%.3f",
                (brightness - 50) / 100.0,
                0.5 + contrast / 100.0,
                saturation / 50.0));
        filters.add("setsar=1");
        return String.join(",", filters);
    }
}