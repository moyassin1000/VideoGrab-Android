package com.videograb.android;

import org.json.JSONArray;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.List;

/** Pure presentation model for the download screen. */
final class DownloadScreenModel {
    static final int PAGE_SIZE = 12;
    static final int ACTIVE = 0;
    static final int PAUSED = 1;
    static final int ATTENTION = 2;

    static final class Summary {
        final int active;
        final int paused;
        final int attention;

        Summary(int active, int paused, int attention) {
            this.active = active;
            this.paused = paused;
            this.attention = attention;
        }

        int total() {
            return active + paused + attention;
        }
    }

    private DownloadScreenModel() {}

    static int section(String state) {
        if ("failed".equals(state) || "canceled".equals(state)) return ATTENTION;
        if ("paused".equals(state) || "scheduled".equals(state)
                || "waiting".equals(state) || "waiting_network".equals(state)) {
            return PAUSED;
        }
        return ACTIVE;
    }

    static Summary summarize(JSONArray jobs) {
        int active = 0;
        int paused = 0;
        int attention = 0;
        if (jobs != null) {
            for (int i = 0; i < jobs.length(); i++) {
                JSONObject job = jobs.optJSONObject(i);
                if (job == null || !DownloadQueueView.visible(job.optString("state"))) continue;
                switch (section(job.optString("state"))) {
                    case PAUSED: paused++; break;
                    case ATTENTION: attention++; break;
                    default: active++;
                }
            }
        }
        return new Summary(active, paused, attention);
    }

    static int pageCount(int count) {
        return Math.max(1, (count + PAGE_SIZE - 1) / PAGE_SIZE);
    }

    /** Newest first, with a bounded number of cards per status section. */
    static List<JSONObject> page(JSONArray jobs, int group, int page) {
        ArrayList<JSONObject> result = new ArrayList<>();
        int skip = Math.max(0, page) * PAGE_SIZE;
        for (int i = jobs.length() - 1; i >= 0; i--) {
            JSONObject job = jobs.optJSONObject(i);
            if (job == null || !DownloadQueueView.visible(job.optString("state"))
                    || section(job.optString("state")) != group) continue;
            if (skip > 0) { skip--; continue; }
            result.add(job);
            if (result.size() >= PAGE_SIZE) break;
        }
        return result;
    }

    static long estimatedSeconds(long bytes, int rateKb) {
        if (bytes <= 0 || rateKb <= 0) return -1;
        return Math.max(1, (bytes + rateKb * 1024L - 1) / (rateKb * 1024L));
    }
}
