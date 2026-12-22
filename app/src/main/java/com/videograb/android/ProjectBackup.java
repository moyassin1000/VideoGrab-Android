package com.videograb.android;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/** Portable backup of VideoGrab settings and the media-library index (not media bytes). */
final class ProjectBackup {
    private static final int FORMAT_VERSION = 1;
    private static final String[] SETTING_KEYS = {
            "ar", "turbo", "wifiOnly", "clipboard", "libraryFilter",
            "librarySort", "rateKB", "batterySaver", "saveFolder", "subtitleLanguage"
    };

    private ProjectBackup() {}

    static String create(Context context) throws Exception {
        SharedPreferences preferences = LibraryStore.prefs(context);
        JSONObject settings = new JSONObject();
        Map<String, ?> all = preferences.getAll();
        for (String key : SETTING_KEYS) {
            Object value = all.get(key);
            if (value instanceof Boolean || value instanceof Integer
                    || value instanceof Long || value instanceof Float
                    || value instanceof String) {
                settings.put(key, value);
            }
        }
        return new JSONObject()
                .put("format", "VideoGrabBackup")
                .put("version", FORMAT_VERSION)
                .put("createdAt", System.currentTimeMillis())
                .put("settings", settings)
                .put("library", LibraryStore.read(context))
                .toString(2);
    }

    static int restore(Context context, String json) throws Exception {
        JSONObject backup = new JSONObject(json);
        if (!"VideoGrabBackup".equals(backup.optString("format"))
                || backup.optInt("version") != FORMAT_VERSION) {
            throw new IllegalArgumentException("Unsupported VideoGrab backup format");
        }
        SharedPreferences preferences = LibraryStore.prefs(context);
        JSONObject settings = backup.optJSONObject("settings");
        SharedPreferences.Editor editor = preferences.edit();
        if (settings != null) {
            for (String key : SETTING_KEYS) {
                if (!settings.has(key)) continue;
                Object value = settings.opt(key);
                if (value instanceof Boolean) editor.putBoolean(key, (Boolean) value);
                else if (value instanceof Integer) editor.putInt(key, (Integer) value);
                else if (value instanceof Long) editor.putLong(key, (Long) value);
                else if (value instanceof String) editor.putString(key, (String) value);
            }
        }

        JSONArray current = LibraryStore.read(context);
        JSONArray incoming = backup.optJSONArray("library");
        Set<String> knownUris = new HashSet<>();
        for (int i = 0; i < current.length(); i++) {
            JSONObject item = current.optJSONObject(i);
            if (item != null) knownUris.add(item.optString("uri"));
        }
        int added = 0;
        if (incoming != null) {
            for (int i = 0; i < incoming.length(); i++) {
                JSONObject item = incoming.optJSONObject(i);
                if (item == null) continue;
                String uri = item.optString("uri");
                if (uri.isEmpty() || knownUris.contains(uri)) continue;
                current.put(new JSONObject(item.toString()));
                knownUris.add(uri);
                added++;
            }
        }
        editor.putString("records", current.toString()).apply();
        return added;
    }
}
