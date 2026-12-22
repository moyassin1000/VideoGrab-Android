package com.videograb.android;

import org.json.JSONArray;
import org.json.JSONObject;

/** Lightweight aggregate statistics for a playlist; scans each item once. */
final class PlaylistQueueModel {
    final int total;
    final int completed;
    final int failed;
    final int retryable;
    final int remaining;
    final int progress;

    private PlaylistQueueModel(int total, int completed, int failed, int retryable, int remaining, int progress) {
        this.total = total;
        this.completed = completed;
        this.failed = failed;
        this.retryable = retryable;
        this.remaining = remaining;
        this.progress = progress;
    }

    static PlaylistQueueModel summarize(JSONArray jobs) {
        int total = jobs == null ? 0 : jobs.length();
        int completed = 0;
        int failed = 0;
        int retryable = 0;
        long progressSum = 0;
        for (int i = 0; i < total; i++) {
            JSONObject job = jobs.optJSONObject(i);
            if (job == null) continue;
            String state = job.optString("state", "");
            if ("done".equals(state)) {
                completed++;
                progressSum += 100;
            } else if ("failed".equals(state) || "canceled".equals(state)) {
                failed++;
                if ("failed".equals(state)) retryable++;
                progressSum += Math.max(0, Math.min(100, job.optInt("pct", 0)));
            } else {
                progressSum += Math.max(0, Math.min(100, job.optInt("pct", 0)));
            }
        }
        int remaining = Math.max(0, total - completed - failed);
        int progress = total == 0 ? 0 : (int) (progressSum / total);
        return new PlaylistQueueModel(total, completed, failed, retryable, remaining, progress);
    }
}
