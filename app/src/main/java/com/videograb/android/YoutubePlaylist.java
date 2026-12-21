package com.videograb.android;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Locale;

/** Converts flat yt-dlp playlist metadata into safe, individual YouTube jobs. */
final class YoutubePlaylist {
    static final long ANALYSIS_TIMEOUT_MS = 300_000L;

    static final class Item {
        final String id;
        final String url;
        final String title;

        Item(String id, String title) {
            this.id = id;
            this.url = "https://www.youtube.com/watch?v=" + id;
            this.title = title;
        }
    }

    static final class Result {
        final String title;
        final ArrayList<Item> items;
        final int skipped;

        Result(String title, ArrayList<Item> items, int skipped) {
            this.title = title;
            this.items = items;
            this.skipped = skipped;
        }
    }

    private YoutubePlaylist() {}

    static Item item(String id, String rawUrl, String webpageUrl, String title,
                     String availability, boolean live, int position) {
        if (live || restricted(availability) || unavailableTitle(title)) return null;
        String videoId = safeId(id);
        if (videoId.isEmpty()) videoId = safeId(rawUrl);
        if (videoId.isEmpty()) videoId = Platforms.youtubeVideoId(webpageUrl);
        if (videoId.isEmpty() && rawUrl != null) videoId = Platforms.youtubeVideoId(rawUrl);
        if (videoId.isEmpty()) return null;
        String cleanTitle = title == null ? "" : title.trim();
        if (cleanTitle.isEmpty()) cleanTitle = "YouTube video " + position;
        if (cleanTitle.length() > 180) cleanTitle = cleanTitle.substring(0, 180);
        return new Item(videoId, cleanTitle);
    }

    static Result parse(JSONObject info) {
        JSONArray entries = info == null ? null : info.optJSONArray("entries");
        LinkedHashMap<String, Item> unique = new LinkedHashMap<>();
        int skipped = 0;
        if (entries != null) {
            for (int i = 0; i < entries.length(); i++) {
                JSONObject entry = entries.optJSONObject(i);
                if (entry == null) {
                    skipped++;
                    continue;
                }
                Item item = item(entry.optString("id"), entry.optString("url"),
                        entry.optString("webpage_url"), entry.optString("title"),
                        entry.optString("availability"), entry.optBoolean("is_live", false), i + 1);
                if (item == null) skipped++;
                else if (!unique.containsKey(item.id)) unique.put(item.id, item);
            }
        }
        String title = info == null ? "" : info.optString("title").trim();
        if (title.isEmpty()) title = "YouTube playlist";
        return new Result(title, new ArrayList<>(unique.values()), skipped);
    }

    private static String safeId(String value) {
        String id = value == null ? "" : value.trim();
        return id.matches("[A-Za-z0-9_-]{11}") ? id : "";
    }

    private static boolean restricted(String availability) {
        String value = availability == null ? "" : availability.toLowerCase(Locale.ROOT);
        return value.equals("private") || value.equals("premium_only")
                || value.equals("subscriber_only") || value.equals("needs_auth");
    }

    private static boolean unavailableTitle(String title) {
        String value = title == null ? "" : title.trim().toLowerCase(Locale.ROOT);
        return value.equals("[private video]") || value.equals("[deleted video]");
    }
}
