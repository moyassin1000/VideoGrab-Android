package com.videograb.android;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class ResourcePolicyTest {
    @Test
    public void lowMemoryDevicesUseSmallLibraryAndSingleThreadedWork() {
        assertEquals(18, ResourcePolicy.libraryPageSize(96));
        assertEquals(480, ResourcePolicy.previewMaxDimension(128));
        assertEquals(1, ResourcePolicy.maxConcurrentDownloads(128, 8, 3, false, false, false));
        assertEquals(1, ResourcePolicy.concurrentFragments(128, 8, true));
        assertEquals(1, ResourcePolicy.ffmpegThreads(128, 8));
    }

    @Test
    public void midRangeDevicesAreCappedAtTwoConcurrentJobsAndFragments() {
        assertEquals(24, ResourcePolicy.libraryPageSize(128));
        assertEquals(2, ResourcePolicy.maxConcurrentDownloads(192, 8, 3, false, false, false));
        assertEquals(2, ResourcePolicy.concurrentFragments(192, 8, true));
        assertEquals(2, ResourcePolicy.ffmpegThreads(192, 8));
    }

    @Test
    public void highEndDevicesStillRespectTheUsersSelectedLimit() {
        assertEquals(36, ResourcePolicy.libraryPageSize(256));
        assertEquals(3, ResourcePolicy.maxConcurrentDownloads(256, 8, 3, false, false, false));
        assertEquals(2, ResourcePolicy.maxConcurrentDownloads(256, 8, 2, false, false, false));
        assertEquals(4, ResourcePolicy.concurrentFragments(256, 8, true));
    }

    @Test
    public void powerAndThermalLimitsAlwaysReduceToOneJob() {
        assertEquals(1, ResourcePolicy.maxConcurrentDownloads(256, 8, 3, true, false, false));
        assertEquals(1, ResourcePolicy.maxConcurrentDownloads(256, 8, 3, false, true, false));
        assertEquals(1, ResourcePolicy.maxConcurrentDownloads(256, 8, 3, false, false, true));
        assertEquals(1, ResourcePolicy.concurrentFragments(256, 8, false));
    }

    @Test
    public void thumbnailCacheBudgetIsBounded() {
        assertTrue(ResourcePolicy.thumbnailCacheKiB(64) >= 1024);
        assertTrue(ResourcePolicy.thumbnailCacheKiB(128) <= 6144);
        assertEquals(6144, ResourcePolicy.thumbnailCacheKiB(512));
    }

    @Test
    public void invalidDeviceValuesFailSafely() {
        assertEquals(1, ResourcePolicy.maxConcurrentDownloads(0, 0, 0, false, false, false));
        assertEquals(1, ResourcePolicy.concurrentFragments(0, 0, true));
    }
}
