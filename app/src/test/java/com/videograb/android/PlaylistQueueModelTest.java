package com.videograb.android;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;

import static org.junit.Assert.assertEquals;

public class PlaylistQueueModelTest {
    @Test
    public void completedItemsRemainInTotalAndProgress() throws Exception {
        JSONArray jobs = new JSONArray()
                .put(new JSONObject().put("state", "done").put("pct", 100))
                .put(new JSONObject().put("state", "running").put("pct", 50))
                .put(new JSONObject().put("state", "queued").put("pct", 0));

        PlaylistQueueModel stats = PlaylistQueueModel.summarize(jobs);

        assertEquals(3, stats.total);
        assertEquals(1, stats.completed);
        assertEquals(0, stats.failed);
        assertEquals(2, stats.remaining);
        assertEquals(50, stats.progress);
    }

    @Test
    public void onlyFailedItemsAreMarkedRetryable() throws Exception {
        JSONArray jobs = new JSONArray()
                .put(new JSONObject().put("state", "failed").put("pct", 20))
                .put(new JSONObject().put("state", "canceled").put("pct", 0))
                .put(new JSONObject().put("state", "done").put("pct", 100));

        PlaylistQueueModel stats = PlaylistQueueModel.summarize(jobs);

        assertEquals(2, stats.failed);
        assertEquals(1, stats.retryable);
        assertEquals(0, stats.remaining);
    }

    @Test
    public void emptyPlaylistHasZeroProgress() {
        PlaylistQueueModel stats = PlaylistQueueModel.summarize(new JSONArray());
        assertEquals(0, stats.total);
        assertEquals(0, stats.progress);
        assertEquals(0, stats.retryable);
    }
}
