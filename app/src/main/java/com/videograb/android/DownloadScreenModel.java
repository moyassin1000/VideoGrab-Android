package com.videograb.android;

import org.json.JSONArray;
import org.json.JSONObject;

/** Pure presentation model for the download screen. */
final class DownloadScreenModel {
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
                if (job == null) continue;
                switch (section(job.optString("state"))) {
                    case PAUSED: paused++; break;
                    case ATTENTION: attention++; break;
                    default: active++;
                }
            }
        }
        return new Summary(active, paused, attention);
    }

    static long estimatedSeconds(long bytes, int rateKb) {
        if (bytes <= 0 || rateKb <= 0) return -1;
        return Math.max(1, (bytes + rateKb * 1024L - 1) / (rateKb * 1024L));
    }
}
