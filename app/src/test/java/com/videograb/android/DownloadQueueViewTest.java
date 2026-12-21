package com.videograb.android;

import org.junit.Test;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class DownloadQueueViewTest {
    @Test
    public void completedDownloadsOnlyAppearInTheFileLibrary() {
        assertFalse(DownloadQueueView.visible("done"));
    }

    @Test
    public void actionableJobsRemainInTheDownloadManager() {
        assertTrue(DownloadQueueView.visible("queued"));
        assertTrue(DownloadQueueView.visible("running"));
        assertTrue(DownloadQueueView.visible("paused"));
        assertTrue(DownloadQueueView.visible("failed"));
        assertTrue(DownloadQueueView.visible("canceled"));
    }
}
