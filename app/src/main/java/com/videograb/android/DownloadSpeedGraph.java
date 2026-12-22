package com.videograb.android;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.view.View;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayDeque;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Small rolling graph of the aggregate live download speed. */
final class DownloadSpeedGraph extends View {
    private static final int SAMPLES = 60;
    private static final Pattern SPEED = Pattern.compile(
            "([0-9]+(?:\\.[0-9]+)?)\\s*([KMG]i?B|B)/s", Pattern.CASE_INSENSITIVE);
    private final ArrayDeque<Long> samples = new ArrayDeque<>();
    private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint grid = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint label = new Paint(Paint.ANTI_ALIAS_FLAG);
    private long latestBytesPerSecond;

    DownloadSpeedGraph(Context context) {
        super(context);
        setMinimumHeight((int) (104 * getResources().getDisplayMetrics().density));
        line.setColor(0xff8ae9d0);
        line.setStrokeWidth(3f);
        line.setStyle(Paint.Style.STROKE);
        line.setStrokeJoin(Paint.Join.ROUND);
        grid.setColor(0x334b6385);
        grid.setStrokeWidth(1f);
        label.setColor(0xffb1bed5);
        label.setTextSize(11 * getResources().getDisplayMetrics().scaledDensity);
    }

    static long parseBytesPerSecond(String value) {
        if (value == null) return 0;
        Matcher matcher = SPEED.matcher(value.trim());
        if (!matcher.find()) return 0;
        try {
            double amount = Double.parseDouble(matcher.group(1));
            String unit = matcher.group(2).toUpperCase(Locale.ROOT);
            long multiplier = 1;
            if (unit.startsWith("K")) multiplier = 1024L;
            else if (unit.startsWith("M")) multiplier = 1024L * 1024L;
            else if (unit.startsWith("G")) multiplier = 1024L * 1024L * 1024L;
            return Math.max(0, (long) (amount * multiplier));
        } catch (NumberFormatException ignored) {
            return 0;
        }
    }

    void recordFrom(JSONArray jobs) {
        long aggregate = 0;
        if (jobs != null) {
            for (int i = 0; i < jobs.length(); i++) {
                JSONObject job = jobs.optJSONObject(i);
                if (job != null && "running".equals(job.optString("state"))) {
                    aggregate += parseBytesPerSecond(job.optString("speed"));
                }
            }
        }
        latestBytesPerSecond = aggregate;
        samples.addLast(aggregate);
        while (samples.size() > SAMPLES) samples.removeFirst();
        postInvalidate();
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float left = getPaddingLeft() + 8f;
        float right = getWidth() - getPaddingRight() - 8f;
        float top = getPaddingTop() + 22f;
        float bottom = getHeight() - getPaddingBottom() - 18f;
        if (right <= left || bottom <= top) return;
        canvas.drawText("Live total speed · " + format(latestBytesPerSecond), left, top - 6f, label);
        for (int i = 0; i < 3; i++) {
            float y = top + (bottom - top) * i / 2f;
            canvas.drawLine(left, y, right, y, grid);
        }
        if (samples.size() < 2) return;
        long max = 1;
        for (Long sample : samples) max = Math.max(max, sample);
        Path path = new Path();
        int index = 0;
        int count = samples.size();
        for (Long sample : samples) {
            float x = left + (right - left) * index / Math.max(1, SAMPLES - 1);
            float y = bottom - (bottom - top) * sample / (float) max;
            if (index == 0) path.moveTo(x, y); else path.lineTo(x, y);
            index++;
        }
        canvas.drawPath(path, line);
    }

    private static String format(long bytes) {
        if (bytes >= 1024L * 1024L) return String.format(Locale.ROOT, "%.1f MiB/s", bytes / 1048576.0);
        if (bytes >= 1024L) return String.format(Locale.ROOT, "%.0f KiB/s", bytes / 1024.0);
        return bytes + " B/s";
    }
}
