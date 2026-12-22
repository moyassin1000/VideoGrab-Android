package com.videograb.android;

/** Output format and engine selector shared by every download picker. */
enum DownloadFormat {
    VIDEO("MP4", "bestvideo+bestaudio/best"),
    AUDIO("MP3", "audio");

    final String extension;
    final String selector;

    DownloadFormat(String extension, String selector) {
        this.extension = extension;
        this.selector = selector;
    }
}
