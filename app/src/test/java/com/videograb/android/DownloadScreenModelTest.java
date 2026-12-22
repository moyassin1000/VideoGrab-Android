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
    public void largePlaylistIsPagedWithoutLosingJobs() throws Exception {
        JSONArray jobs = new JSONArray();
        for (int i = 0; i < 1000; i++) {
            jobs.put(new JSONObject().put("id", i).put("state", "queued"));
        }
        jobs.put(new JSONObject().put("state", "paused"));
        jobs.put(new JSONObject().put("state", "done"));
        assertEquals(1000, DownloadScreenModel.summarize(jobs).active);
        int pages = DownloadScreenModel.pageCount(1000);
        java.util.Set<Integer> ids = new java.util.HashSet<>();
        for (int p = 0; p < pages; p++) {
            java.util.List<JSONObject> page = DownloadScreenModel.page(jobs, DownloadScreenModel.ACTIVE, p);
            org.junit.Assert.assertTrue(page.size() <= DownloadScreenModel.PAGE_SIZE);
            for (JSONObject job : page) org.junit.Assert.assertTrue(ids.add(job.getInt("id")));
        }
        assertEquals(1000, ids.size());
        assertEquals(999, DownloadScreenModel.page(jobs, DownloadScreenModel.ACTIVE, 0).get(0).getInt("id"));
        assertEquals(1, DownloadScreenModel.page(jobs, DownloadScreenModel.PAUSED, 0).size());
    }

    @Test
    public void playlistAggregateCountsLargeQueuesAndCalculatesProgress() throws Exception {
        JSONArray jobs = new JSONArray();
        for (int i = 0; i < 1000; i++) {
            String state = i < 400 ? "done" : i < 450 ? "failed" : "running";
            jobs.put(new JSONObject().put("state", state).put("pct", state.equals("running") ? 50 : 0));
        }
        PlaylistQueueModel stats = PlaylistQueueModel.summarize(jobs);
        assertEquals(1000, stats.total);
        assertEquals(400, stats.completed);
        assertEquals(50, stats.failed);
        assertEquals(550, stats.remaining);
        assertEquals(67, stats.progress);
    }

    @Test
    public void playlistAggregateHandlesEmptyQueue() {
        PlaylistQueueModel stats = PlaylistQueueModel.summarize(new JSONArray());
        assertEquals(0, stats.total);
        assertEquals(0, stats.progress);
    }

    @Test
    public void formatChoicesMatchEngineSelectors() {
        assertEquals("MP4", DownloadFormat.VIDEO.extension);
        assertEquals("bestvideo+bestaudio/best", DownloadFormat.VIDEO.selector);
        assertEquals("MP3", DownloadFormat.AUDIO.extension);
        assertEquals("audio", DownloadFormat.AUDIO.selector);
    }

    @Test
    public void estimatesUsingConfiguredRateLimit() {
        assertEquals(10, DownloadScreenModel.estimatedSeconds(10 * 1024L * 1024L, 1024));
        assertEquals(-1, DownloadScreenModel.estimatedSeconds(10, 0));
    }
}
