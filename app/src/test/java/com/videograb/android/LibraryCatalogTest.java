package com.videograb.android;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;

import java.util.ArrayList;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class LibraryCatalogTest {
    @Test
    public void filtersFavoritesAndSearchesFolders() throws Exception {
        JSONObject favorite = new JSONObject()
                .put("name", "one.mp4").put("title", "One")
                .put("type", "video/mp4").put("source", "YouTube")
                .put("folder", "Playlist A").put("favorite", true);
        JSONObject other = new JSONObject()
                .put("name", "two.mp3").put("title", "Two")
                .put("type", "audio/mpeg").put("source", "TikTok");
        JSONArray records = new JSONArray().put(other).put(favorite);
        ArrayList<JSONObject> selected = LibraryCatalog.select(records, 0, "playlist", true, 0);
        assertEquals(1, selected.size());
        assertEquals("one.mp4", selected.get(0).getString("name"));
    }

    @Test
    public void detectsPlayableMedia() throws Exception {
        assertTrue(LibraryCatalog.playable(new JSONObject().put("type", "video/mp4")));
        assertTrue(LibraryCatalog.playable(new JSONObject().put("type", "audio/mpeg")));
        assertFalse(LibraryCatalog.playable(new JSONObject().put("type", "image/jpeg")));
    }
}
