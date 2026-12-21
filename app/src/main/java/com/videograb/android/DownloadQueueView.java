package com.videograb.android;

/** Presentation rules for the active download queue. */
final class DownloadQueueView {
    private DownloadQueueView() {}

    static boolean visible(String state) {
        return !"done".equals(state);
    }
}
