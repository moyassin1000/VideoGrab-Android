package com.videograb.android;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Locale;

/** Pure filtering and ordering logic for the downloaded-files screen. */
final class LibraryCatalog {
    private LibraryCatalog() {}

    static boolean favorite(JSONObject item) {
        return item != null && item.optBoolean("favorite", false);
    }

    static boolean playable(JSONObject item) {
        if (item == null) return false;
        String type = item.optString("type").toLowerCase(Locale.ROOT);
        return type.startsWith("video/") || type.startsWith("audio/");
    }

    static boolean matches(JSONObject item, int filter, String search, boolean favoritesOnly) {
        if (item == null || (favoritesOnly && !favorite(item))) return false;
        String type = item.optString("type").toLowerCase(Locale.ROOT);
        String source = item.optString("source");
        boolean category;
        switch (filter) {
            case 1: category = type.startsWith("video/"); break;
            case 2: category = type.startsWith("audio/"); break;
            case 3: category = type.startsWith("image/"); break;
            case 4:
                category = type.contains("vtt") || type.contains("subrip")
                        || type.startsWith("text/");
                break;
            case 5: category = source.equalsIgnoreCase("YouTube"); break;
            case 6: category = source.equalsIgnoreCase("Facebook"); break;
            case 7: category = source.equalsIgnoreCase("Instagram"); break;
            case 8: category = source.equalsIgnoreCase("TikTok"); break;
            case 9: category = source.equalsIgnoreCase("Local"); break;
            default: category = true;
        }
        if (!category) return false;
        String query = search == null ? "" : search.trim().toLowerCase(Locale.ROOT);
        if (query.isEmpty()) return true;
        String haystack = (item.optString("name") + " "
                + item.optString("title", item.optString("name")) + " "
                + source + " " + item.optString("quality") + " "
                + item.optString("folder")).toLowerCase(Locale.ROOT);
        return haystack.contains(query);
    }

    static ArrayList<JSONObject> select(
            JSONArray records, int filter, String search, boolean favoritesOnly, int sort) {
        ArrayList<JSONObject> result = new ArrayList<>();
        if (records != null) {
            for (int i = 0; i < records.length(); i++) {
                JSONObject item = records.optJSONObject(i);
                if (matches(item, filter, search, favoritesOnly)) result.add(item);
            }
        }
        result.sort((a, b) -> {
            int favoriteOrder = Boolean.compare(favorite(b), favorite(a));
            if (favoriteOrder != 0) return favoriteOrder;
            if (sort == 1) return Long.compare(b.optLong("bytes"), a.optLong("bytes"));
            if (sort == 2) {
                return a.optString("title", a.optString("name"))
                        .compareToIgnoreCase(b.optString("title", b.optString("name")));
            }
            if (sort == 3) return Long.compare(b.optLong("lastPlayed"), a.optLong("lastPlayed"));
            return Long.compare(b.optLong("time"), a.optLong("time"));
        });
        return result;
    }
}
