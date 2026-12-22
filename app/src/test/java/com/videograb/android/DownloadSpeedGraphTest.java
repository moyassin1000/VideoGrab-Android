package com.videograb.android;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

public class DownloadSpeedGraphTest {
    @Test public void parsesBinaryAndDecimalStyleSpeedUnits() {
        assertEquals(1024L, DownloadSpeedGraph.parseBytesPerSecond("1 KiB/s"));
        assertEquals(2L * 1024L * 1024L, DownloadSpeedGraph.parseBytesPerSecond("2 MB/s"));
        assertEquals(512L, DownloadSpeedGraph.parseBytesPerSecond("512 B/s"));
    }

    @Test public void invalidOrMissingSpeedIsZero() {
        assertEquals(0L, DownloadSpeedGraph.parseBytesPerSecond(""));
        assertEquals(0L, DownloadSpeedGraph.parseBytesPerSecond("unknown"));
        assertEquals(0L, DownloadSpeedGraph.parseBytesPerSecond(null));
    }
}
