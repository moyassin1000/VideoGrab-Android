package com.videograb.android;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

public class YoutubePlaylistTest {
    @Test
    public void createsSafeIndividualVideoJob() {
        YoutubePlaylist.Item item = YoutubePlaylist.item("dQw4w9WgXcQ", "", "",
                "Example video", "public", false, 1);
        assertEquals("https://www.youtube.com/watch?v=dQw4w9WgXcQ", item.url);
        assertEquals("Example video", item.title);
    }

    @Test
    public void acceptsYoutubeWebpageUrlWhenFlatEntryIdIsMissing() {
        YoutubePlaylist.Item item = YoutubePlaylist.item("", "",
                "https://www.youtube.com/watch?v=dQw4w9WgXcQ", "", "", false, 7);
        assertEquals("dQw4w9WgXcQ", item.id);
        assertEquals("YouTube video 7", item.title);
    }

    @Test
    public void skipsPrivateDeletedLiveAndInvalidEntries() {
        assertNull(YoutubePlaylist.item("dQw4w9WgXcQ", "", "", "Private",
                "private", false, 1));
        assertNull(YoutubePlaylist.item("dQw4w9WgXcQ", "", "", "[Deleted video]",
                "", false, 1));
        assertNull(YoutubePlaylist.item("dQw4w9WgXcQ", "", "", "Live",
                "public", true, 1));
        assertNull(YoutubePlaylist.item("not-a-video!", "", "", "Invalid",
                "public", false, 1));
    }
}
