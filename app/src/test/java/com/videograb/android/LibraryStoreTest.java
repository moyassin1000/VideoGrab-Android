package com.videograb.android;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

public class LibraryStoreTest {
    @Test
    public void recognizesCommonMediaTypes() {
        assertEquals("video/mp4", LibraryStore.mime("clip.mp4"));
        assertEquals("video/webm", LibraryStore.mime("clip.webm"));
        assertEquals("audio/mpeg", LibraryStore.mime("audio.mp3"));
        assertEquals("image/jpeg", LibraryStore.mime("frame.jpg"));
        assertEquals("text/vtt", LibraryStore.mime("captions.vtt"));
        assertEquals("application/x-subrip", LibraryStore.mime("captions.srt"));
    }

    @Test
    public void sanitizesSourceFolders() {
        assertEquals("YouTube", LibraryStore.safeFolder("YouTube"));
        assertEquals("X _ Twitter", LibraryStore.safeFolder("X / Twitter"));
        assertEquals("", LibraryStore.safeFolder(".."));
    }
}
