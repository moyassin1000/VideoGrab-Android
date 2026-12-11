package com.videograb.android;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.ProgressDialog;
import android.content.Context;
import android.graphics.Bitmap;
import android.media.MediaCodec;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.media.MediaMetadataRetriever;
import android.media.MediaMuxer;
import android.net.Uri;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Toast;

import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

final class LocalTools {
    static final ExecutorService worker = Executors.newSingleThreadExecutor();

    private LocalTools() {}

    private static boolean alive(Activity activity) {
        return !activity.isFinishing() && !activity.isDestroyed();
    }

    static void edit(Activity activity, Uri source, String title, boolean arabic, Runnable refresh) {
        String[] choices = arabic
                ? new String[] {"قص الفيديو (MP4)", "إزالة الصوت", "استخراج الصوت (M4A)", "استخراج صورة من الفيديو"}
                : new String[] {"Trim video (MP4)", "Mute video", "Extract audio (M4A)", "Save video frame"};

        new AlertDialog.Builder(activity)
                .setTitle(title)
                .setItems(choices, (dialog, choice) -> {
                    if (choice == 0 || choice == 3) {
                        LinearLayout panel = new LinearLayout(activity);
                        panel.setOrientation(LinearLayout.VERTICAL);
                        EditText start = new EditText(activity);
                        start.setHint(arabic ? "البداية بالثواني" : "Start seconds");
                        start.setInputType(8194);
                        panel.addView(start);

                        EditText end = new EditText(activity);
                        end.setHint(arabic ? "النهاية بالثواني" : "End seconds");
                        end.setInputType(8194);
                        if (choice == 0) panel.addView(end);

                        new AlertDialog.Builder(activity)
                                .setTitle(choices[choice])
                                .setView(panel)
                                .setPositiveButton(arabic ? "تنفيذ" : "Run", (inner, which) -> {
                                    try {
                                        double from = Double.parseDouble(start.getText().toString());
                                        double to = choice == 3
                                                ? from
                                                : Double.parseDouble(end.getText().toString());
                                        if (from < 0 || to < from || (choice == 0 && to == from)) {
                                            throw new IllegalArgumentException("Invalid time range");
                                        }
                                        run(activity, source, title, choice,
                                                (long) (from * 1_000_000),
                                                (long) (to * 1_000_000), arabic, refresh);
                                    } catch (Exception error) {
                                        Toast.makeText(
                                                activity,
                                                arabic ? "وقت غير صالح" : "Invalid time",
                                                Toast.LENGTH_SHORT).show();
                                    }
                                })
                                .setNegativeButton(arabic ? "إلغاء" : "Cancel", null)
                                .show();
                    } else {
                        run(activity, source, title, choice, 0, Long.MAX_VALUE, arabic, refresh);
                    }
                })
                .setNegativeButton(arabic ? "إغلاق" : "Close", null)
                .show();
    }

    private static void run(
            Activity activity,
            Uri source,
            String title,
            int operation,
            long start,
            long end,
            boolean arabic,
            Runnable refresh) {
        ProgressDialog progress = new ProgressDialog(activity);
        progress.setMessage(arabic ? "جارٍ معالجة الملف…" : "Processing media…");
        progress.setCancelable(false);
        progress.show();

        Context app = activity.getApplicationContext();
        worker.execute(() -> {
            File output = null;
            try {
                String extension = operation == 3 ? ".jpg" : operation == 2 ? ".m4a" : ".mp4";
                output = File.createTempFile("edit-", extension, app.getCacheDir());

                if (operation == 3) {
                    MediaMetadataRetriever retriever = new MediaMetadataRetriever();
                    try {
                        retriever.setDataSource(app, source);
                        Bitmap frame = retriever.getFrameAtTime(
                                start, MediaMetadataRetriever.OPTION_CLOSEST);
                        if (frame == null) throw new IOException("No frame at this time");
                        try (OutputStream stream = new FileOutputStream(output)) {
                            if (!frame.compress(Bitmap.CompressFormat.JPEG, 92, stream)) {
                                throw new IOException("Frame export failed");
                            }
                        } finally {
                            frame.recycle();
                        }
                    } finally {
                        retriever.release();
                    }
                } else {
                    mux(app, source, output, operation, start, end);
                }

                if (!output.isFile() || output.length() == 0) {
                    throw new IOException("Media operation returned an empty file");
                }

                String name = "VideoGrab_" + System.currentTimeMillis() + extension;
                Uri saved = LibraryStore.save(app, output, name, () -> false);
                String operationName = operation == 0 ? "Trim"
                        : operation == 1 ? "Mute"
                        : operation == 2 ? "Audio" : "Frame";
                LibraryStore.append(app, new JSONObject()
                        .put("name", name)
                        .put("uri", saved.toString())
                        .put("type", LibraryStore.mime(name))
                        .put("title", title + " · " + operationName)
                        .put("source", "Local")
                        .put("bytes", output.length())
                        .put("time", System.currentTimeMillis()));

                activity.runOnUiThread(() -> {
                    if (progress.isShowing()) progress.dismiss();
                    if (!alive(activity)) return;
                    refresh.run();
                    Toast.makeText(
                            activity,
                            arabic ? "تم الحفظ" : "Saved",
                            Toast.LENGTH_LONG).show();
                });
            } catch (Throwable error) {
                activity.runOnUiThread(() -> {
                    if (progress.isShowing()) progress.dismiss();
                    if (!alive(activity)) return;
                    new AlertDialog.Builder(activity)
                            .setTitle(arabic ? "تعذر معالجة الملف" : "Media operation failed")
                            .setMessage((arabic ? "سبب الخطأ: " : "Error: ")
                                    + ErrorDetails.summarize(error, 600))
                            .setPositiveButton("OK", null)
                            .show();
                });
            } finally {
                if (output != null) output.delete();
            }
        });
    }

    private static void mux(
            Context context, Uri uri, File output, int operation, long start, long end)
            throws Exception {
        MediaExtractor extractor = new MediaExtractor();
        MediaMuxer muxer = null;
        boolean started = false;
        try {
            extractor.setDataSource(context, uri, null);
            muxer = new MediaMuxer(
                    output.getAbsolutePath(), MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);

            Map<Integer, Integer> outputTracks = new HashMap<>();
            boolean hasVideo = false;
            boolean hasAudio = false;
            for (int index = 0; index < extractor.getTrackCount(); index++) {
                MediaFormat format = extractor.getTrackFormat(index);
                String mime = format.getString(MediaFormat.KEY_MIME);
                if (mime == null) continue;
                boolean video = mime.startsWith("video/");
                boolean audio = mime.startsWith("audio/");
                if ((video && operation != 2) || (audio && operation != 1)) {
                    outputTracks.put(index, muxer.addTrack(format));
                    extractor.selectTrack(index);
                    hasVideo |= video;
                    hasAudio |= audio;
                }
            }

            if (outputTracks.isEmpty() || (operation == 2 && !hasAudio)
                    || (operation != 2 && !hasVideo)) {
                throw new IOException("No compatible media tracks");
            }

            muxer.start();
            started = true;
            if (start > 0) extractor.seekTo(start, MediaExtractor.SEEK_TO_PREVIOUS_SYNC);

            ByteBuffer buffer = ByteBuffer.allocate(16 * 1024 * 1024);
            MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
            long baseTime = -1;
            int sampleCount = 0;
            while (true) {
                int track = extractor.getSampleTrackIndex();
                long time = extractor.getSampleTime();
                if (track < 0 || time < 0 || time > end) break;
                buffer.clear();
                int size = extractor.readSampleData(buffer, 0);
                if (size < 0) break;
                if (baseTime < 0) baseTime = time;
                int sampleFlags = extractor.getSampleFlags();
                if ((sampleFlags & MediaExtractor.SAMPLE_FLAG_ENCRYPTED) != 0) {
                    throw new IOException("Encrypted media cannot be edited by the local muxer");
                }
                int codecFlags = 0;
                if ((sampleFlags & MediaExtractor.SAMPLE_FLAG_SYNC) != 0) {
                    codecFlags |= MediaCodec.BUFFER_FLAG_KEY_FRAME;
                }
                if ((sampleFlags & MediaExtractor.SAMPLE_FLAG_PARTIAL_FRAME) != 0) {
                    codecFlags |= MediaCodec.BUFFER_FLAG_PARTIAL_FRAME;
                }
                info.set(0, size, Math.max(0, time - baseTime), codecFlags);
                Integer outputTrack = outputTracks.get(track);
                if (outputTrack != null) {
                    muxer.writeSampleData(outputTrack, buffer, info);
                    sampleCount++;
                }
                extractor.advance();
            }
            if (sampleCount == 0) throw new IOException("Empty media result");
            muxer.stop();
            started = false;
        } finally {
            extractor.release();
            if (muxer != null) {
                if (started) {
                    try {
                        muxer.stop();
                    } catch (Exception ignored) {
                        // Preserve the original processing error.
                    }
                }
                muxer.release();
            }
        }
    }
}