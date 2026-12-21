package com.videograb.android;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;

import static org.junit.Assert.assertEquals;

public class DownloadScreenModelTest {
    @Test
    public void separatesActivePausedAndAttentionJobs() throws Exception {
        JSONArray jobs = new JSONArray()
                .put(new JSONObject().put("state", "running"))
                .put(new JSONObject().put("state", "queued"))
                .put(new JSONObject().put("state", "paused"))
                .put(new JSONObject().put("state", "scheduled"))
                .put(new JSONObject().put("state", "failed"));
        DownloadScreenModel.Summary summary = DownloadScreenModel.summarize(jobs);
        assertEquals(2, summary.active);
        assertEquals(2, summary.paused);
        assertEquals(1, summary.attention);
        assertEquals(5, summary.total());
    }

    @Test
    public void estimatesUsingConfiguredRateLimit() {
        assertEquals(10, DownloadScreenModel.estimatedSeconds(10 * 1024L * 1024L, 1024));
        assertEquals(-1, DownloadScreenModel.estimatedSeconds(10, 0));
    }
}
