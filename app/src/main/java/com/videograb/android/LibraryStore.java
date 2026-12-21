package com.videograb.android;

import android.content.ContentValues;
import android.content.Context;
import android.net.Uri;
import android.provider.MediaStore;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InterruptedIOException;
import java.io.OutputStream;
import java.util.Locale;

/** Owns VideoGrab's MediaStore output and lightweight library index. */
final class LibraryStore {
    private static final String PREFERENCES = "MainActivity";
    private static final String RECORDS_KEY = "records";
    private static final String DEFAULT_FOLDER = "VideoGrab";

    private LibraryStore() {}

    static android.content.SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE);
    }

    static synchronized JSONArray read(Context context) {
        try {
            return new JSONArray(prefs(context).getString(RECORDS_KEY, "[]"));
        } catch (Exception ignored) {
            return new JSONArray();
        }
    }

    static synchronized void append(Context context, JSONObject item) {
        JSONArray records = read(context);
        String uri = item.optString("uri");
        if (!item.has("time")) {
            try {
                item.put("time", System.currentTimeMillis());
            } catch (Exception ignored) {
                // The item is still useful without an index timestamp.
            }
        }
        for (int i = records.length() - 1; i >= 0; i--) {
            JSONObject existing = records.optJSONObject(i);
            if (existing != null && !uri.isEmpty() && uri.equals(existing.optString("uri"))) {
                records.remove(i);
            }
        }
        records.put(item);
        prefs(context).edit().putString(RECORDS_KEY, records.toString()).apply();
    }

    static synchronized void remove(Context context, String uri) {
        JSONArray records = read(context);
        for (int i = records.length() - 1; i >= 0; i--) {
            JSONObject item = records.optJSONObject(i);
            if (item != null && uri.equals(item.optString("uri"))) records.remove(i);
        }
        prefs(context).edit().putString(RECORDS_KEY, records.toString()).apply();
    }

    static synchronized void setFavorite(Context context, String uri, boolean favorite) {
        JSONArray records = read(context);
        for (int i = 0; i < records.length(); i++) {
            JSONObject item = records.optJSONObject(i);
            if (item == null || !uri.equals(item.optString("uri"))) continue;
            try {
                item.put("favorite", favorite);
            } catch (Exception ignored) {
                return;
            }
        }
        prefs(context).edit().putString(RECORDS_KEY, records.toString()).apply();
    }

    static synchronized void updatePlayback(
            Context context, String uri, int positionMs, int durationMs) {
        JSONArray records = read(context);
        for (int i = 0; i < records.length(); i++) {
            JSONObject item = records.optJSONObject(i);
            if (item == null || !uri.equals(item.optString("uri"))) continue;
            try {
                boolean complete = durationMs > 0 && positionMs >= durationMs - 1000;
                item.put("positionMs", complete ? 0 : Math.max(0, positionMs));
                item.put("durationMs", Math.max(0, durationMs));
                item.put("lastPlayed", System.currentTimeMillis());
            } catch (Exception ignored) {
                return;
            }
        }
        prefs(context).edit().putString(RECORDS_KEY, records.toString()).apply();
    }

    static synchronized int cleanMissing(Context context) {
        JSONArray records = read(context);
        int removed = 0;
        for (int i = records.length() - 1; i >= 0; i--) {
            JSONObject item = records.optJSONObject(i);
            if (item == null || !exists(context, item.optString("uri"))) {
                records.remove(i);
                removed++;
            }
        }
        if (removed > 0) {
            prefs(context).edit().putString(RECORDS_KEY, records.toString()).apply();
        }
        return removed;
    }

    private static boolean exists(Context context, String rawUri) {
        if (rawUri == null || rawUri.isEmpty()) return false;
        try (android.os.ParcelFileDescriptor descriptor =
                     context.getContentResolver().openFileDescriptor(Uri.parse(rawUri), "r")) {
            return descriptor != null;
        } catch (Exception ignored) {
            return false;
        }
    }

    static String safeFolder(String value) {
        String folder = value == null ? "" : value.trim();
        folder = folder.replaceAll("[^\\p{L}\\p{N}._ -]", "_")
                .replaceAll("\\s+", " ").trim();
        if (folder.equals(".") || folder.equals("..")) folder = "";
        if (folder.length() > 40) folder = folder.substring(0, 40).trim();
        return folder;
    }

    static String mime(String name) {
        int dot = name == null ? -1 : name.lastIndexOf('.');
        String extension = dot < 0 ? "" : name.substring(dot + 1).toLowerCase(Locale.ROOT);
        switch (extension) {
            case "mp3": return "audio/mpeg";
            case "m4a": return "audio/mp4";
            case "webm": return "video/webm";
            case "mkv": return "video/x-matroska";
            case "mov": return "video/quicktime";
            case "jpg":
            case "jpeg": return "image/jpeg";
            case "png": return "image/png";
            case "gif": return "image/gif";
            case "vtt": return "text/vtt";
            case "srt": return "application/x-subrip";
            case "3gp": return "video/3gpp";
            case "avi": return "video/x-msvideo";
            case "flv": return "video/x-flv";
            case "ts": return "video/mp2t";
            default: return "video/mp4";
        }
    }

    interface Stop {
        boolean stopped();
    }

    static Uri save(Context context, File source, String name, Stop stop) throws Exception {
        return save(context, source, name, "", stop);
    }

    static Uri save(Context context, File source, String name, String subfolder, Stop stop)
            throws Exception {
        ContentValues values = new ContentValues();
        values.put(MediaStore.MediaColumns.DISPLAY_NAME, name);
        values.put(MediaStore.MediaColumns.MIME_TYPE, mime(name));
        String path = "Download/" + prefs(context).getString("saveFolder", DEFAULT_FOLDER);
        String safeSubfolder = safeFolder(subfolder);
        if (!safeSubfolder.isEmpty()) path += "/" + safeSubfolder;
        values.put(MediaStore.MediaColumns.RELATIVE_PATH, path);
        values.put(MediaStore.MediaColumns.IS_PENDING, 1);

        Uri uri = context.getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values);
        if (uri == null) throw new IOException("Storage unavailable");

        try (InputStream input = new FileInputStream(source);
             OutputStream output = context.getContentResolver().openOutputStream(uri)) {
            if (output == null) throw new IOException("Storage unavailable");
            byte[] buffer = new byte[64 * 1024];
            int count;
            while ((count = input.read(buffer)) != -1) {
                if (stop.stopped()) throw new InterruptedIOException("Stopped");
                output.write(buffer, 0, count);
            }
            output.flush();
        } catch (Exception error) {
            context.getContentResolver().delete(uri, null, null);
            throw error;
        }

        values.clear();
        values.put(MediaStore.MediaColumns.IS_PENDING, 0);
        int updated = context.getContentResolver().update(uri, values, null, null);
        if (updated <= 0) {
            context.getContentResolver().delete(uri, null, null);
            throw new IOException("Could not finalize saved media");
        }
        return uri;
    }
}
