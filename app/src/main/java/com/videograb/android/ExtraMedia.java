package com.videograb.android;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.ProgressDialog;
import android.content.Context;
import android.media.MediaMetadataRetriever;
import android.net.Uri;
import android.widget.Toast;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.io.PrintWriter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.regex.Pattern;

final class ExtraMedia {
    private static final Pattern AUDIO_STREAM =
            Pattern.compile("(?m)^\\s*Stream #0:[^\\r\\n]*?: Audio:");
    private static final java.util.concurrent.Semaphore PROCESS_SLOTS =
            new java.util.concurrent.Semaphore(1, true);
    private static final ExecutorService PROCESS_READERS = Executors.newFixedThreadPool(1);

    private ExtraMedia() {}

    static String command(Context context, File directory, List<String> arguments) throws Exception {
        Engine.prepare(context, true);
        File binary = new File(context.getApplicationInfo().nativeLibraryDir, "libffmpeg.so");
        if (!binary.canExecute()) throw new IOException("FFmpeg executable unavailable");

        ArrayList<String> command = new ArrayList<>(Arrays.asList(
                binary.getAbsolutePath(), "-hide_banner", "-nostdin", "-y"));
        command.addAll(arguments);

        ProcessBuilder builder = new ProcessBuilder(command)
                .directory(directory)
                .redirectErrorStream(true);

        String nativePath = context.getApplicationInfo().nativeLibraryDir;
        File packages = new File(context.getNoBackupFilesDir(), "youtubedl-android/packages");
        String libraryPath = Engine.ffmpegLibDir(context).getAbsolutePath()
                + ":" + nativePath
                + ":" + new File(packages, "python/usr/lib").getAbsolutePath();
        builder.environment().put("LD_LIBRARY_PATH", libraryPath);
        builder.environment().put("TMPDIR", context.getCacheDir().getAbsolutePath());

        Process process = null;
        Future<?> reader = null;
        boolean slotAcquired = false;
        StringBuilder output = new StringBuilder();
        try {
            PROCESS_SLOTS.acquire();
            slotAcquired = true;
            process = builder.start();
            final Process activeProcess = process;
            reader = PROCESS_READERS.submit(() -> {
                try (BufferedReader stream = new BufferedReader(
                        new InputStreamReader(activeProcess.getInputStream()))) {
                    String line;
                    while ((line = stream.readLine()) != null) {
                        synchronized (output) {
                            output.append(line).append('\n');
                            if (output.length() > 12_000) {
                                output.delete(0, output.length() - 12_000);
                            }
                        }
                    }
                } catch (IOException ignored) {
                    // The process may close its stream while being cancelled.
                }
            });

            if (!process.waitFor(15, TimeUnit.MINUTES)) {
                process.destroyForcibly();
                throw new IOException("FFmpeg processing timed out");
            }
            reader.get(10, TimeUnit.SECONDS);
            if (process.exitValue() != 0) {
                throw new IOException("FFmpeg exit " + process.exitValue() + "\n" + output);
            }
            return output.toString();
        } catch (InterruptedException error) {
            Thread.currentThread().interrupt();
            if (process != null) process.destroyForcibly();
            throw error;
        } catch (ExecutionException | TimeoutException error) {
            if (process != null) process.destroyForcibly();
            throw new IOException("Could not read FFmpeg output", error);
        } finally {
            if (process != null && process.isAlive()) process.destroyForcibly();
            if (reader != null) reader.cancel(true);
            if (slotAcquired) PROCESS_SLOTS.release();
        }
    }

    static void transform(Context context, File directory, List<File> inputs,
                          int mode, File output) throws Exception {
        if (inputs.isEmpty()) throw new IOException("No input media");
        if (mode == 4) {
            merge(context, directory, inputs, output);
            return;
        }
        if (mode >= 5 && mode <= 8) {
            studio(context, directory, inputs.get(0), mode, output);
            return;
        }

        ArrayList<String> arguments = new ArrayList<>();
        Collections.addAll(arguments, "-i", inputs.get(0).getAbsolutePath());
        switch (mode) {
            case 0:
                Collections.addAll(arguments,
                        "-map", "0:v:0", "-map", "0:a:0?",
                        "-vf", "scale=-2:min(720\\,ih)",
                        "-c:v", "libx264", "-pix_fmt", "yuv420p",
                        "-crf", "27", "-preset", "veryfast",
                        "-c:a", "aac", "-b:a", "96k", "-movflags", "+faststart");
                break;
            case 1:
                Collections.addAll(arguments,
                        "-map", "0:v:0", "-map", "0:a:0?",
                        "-c:v", "libx264", "-pix_fmt", "yuv420p",
                        "-preset", "veryfast", "-c:a", "aac", "-movflags", "+faststart");
                break;
            case 2:
                Collections.addAll(arguments, "-map", "0:v:0", "-map", "0:a:0?", "-c", "copy");
                break;
            case 3:
                Collections.addAll(arguments,
                        "-map", "0:a:0", "-vn", "-c:a", "libmp3lame", "-q:a", "2");
                break;
            default:
                throw new IllegalArgumentException("Unknown media operation: " + mode);
        }
        if (mode == 0 || mode == 1) {
            arguments.add("-threads");
            arguments.add(Integer.toString(ResourcePolicy.ffmpegThreads(
                    ResourcePolicy.memoryClassMb(context), Runtime.getRuntime().availableProcessors(), ResourcePolicy.powerConstrained(context))));
        }
        arguments.add(output.getAbsolutePath());
        command(context, directory, arguments);
        requireOutput(output);
    }

    private static void studio(Context context, File directory, File input,
                               int mode, File output) throws Exception {
        ArrayList<String> arguments = new ArrayList<>(Arrays.asList("-i", input.getAbsolutePath()));
        if (mode == 8) {
            Collections.addAll(arguments,
                    "-t", "10", "-vf", "fps=10,scale=480:-2:flags=lanczos",
                    "-an", "-loop", "0");
        } else {
            Collections.addAll(arguments,
                    "-map", "0:v:0", "-map", "0:a:0?",
                    "-c:v", "libx264", "-pix_fmt", "yuv420p",
                    "-preset", "veryfast", "-crf", "23",
                    "-c:a", "aac", "-movflags", "+faststart");
            if (mode == 5) {
                Collections.addAll(arguments, "-vf", "transpose=1");
            } else if (mode == 6 || mode == 7) {
                Collections.addAll(arguments, "-vf", mode == 6 ? "setpts=0.5*PTS" : "setpts=2*PTS");
                String probe = command(context, directory, Arrays.asList(
                        "-i", input.getAbsolutePath(), "-map", "0:v:0", "-t", "0", "-f", "null", "-"));
                if (AUDIO_STREAM.matcher(probe).find()) {
                    Collections.addAll(arguments, "-af", mode == 6 ? "atempo=2" : "atempo=0.5");
                }
            } else {
                throw new IllegalArgumentException("Unknown studio operation: " + mode);
            }
        }
        arguments.add("-threads");
        arguments.add(Integer.toString(ResourcePolicy.ffmpegThreads(
                ResourcePolicy.memoryClassMb(context), Runtime.getRuntime().availableProcessors(), ResourcePolicy.powerConstrained(context))));
        arguments.add(output.getAbsolutePath());
        command(context, directory, arguments);
        requireOutput(output);
    }

    interface MergeProgress {
        void update(int current, int total);
    }

    private static final MergeProgress NO_PROGRESS = (current, total) -> {};

    static void merge(Context context, File directory, List<File> inputs, File output)
            throws Exception {
        merge(context, directory, inputs, output, NO_PROGRESS);
    }

    static void merge(Context context, File directory, List<File> inputs,
                      File output, MergeProgress progress) throws Exception {
        if (inputs.size() < 2) throw new IOException("Select at least two videos");

        int width = 1280;
        int height = 720;
        MediaMetadataRetriever metadata = new MediaMetadataRetriever();
        try {
            metadata.setDataSource(inputs.get(0).getAbsolutePath());
            int sourceWidth = Integer.parseInt(metadata.extractMetadata(
                    MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH));
            int sourceHeight = Integer.parseInt(metadata.extractMetadata(
                    MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT));
            String rotation = metadata.extractMetadata(
                    MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION);
            if ("90".equals(rotation) || "270".equals(rotation)) {
                int swap = sourceWidth;
                sourceWidth = sourceHeight;
                sourceHeight = swap;
            }
            if (sourceHeight > sourceWidth) {
                width = 720;
                height = 1280;
            }
        } catch (RuntimeException ignored) {
            // Use the default landscape canvas when metadata is unavailable.
        } finally {
            metadata.release();
        }

        ArrayList<File> normalized = new ArrayList<>();
        try {
            int index = 0;
            for (File input : inputs) {
                progress.update(index + 1, inputs.size());
                if (directory.getUsableSpace() < 32L * 1024 * 1024) {
                    throw new IOException("Not enough storage for merge");
                }

                String probe = command(context, directory, Arrays.asList(
                        "-i", input.getAbsolutePath(), "-map", "0:v:0", "-t", "0", "-f", "null", "-"));
                boolean hasAudio = AUDIO_STREAM.matcher(probe).find();
                File part = new File(directory, "normalized_" + (++index) + ".mp4");
                normalized.add(part);

                ArrayList<String> arguments = new ArrayList<>(Arrays.asList("-i", input.getAbsolutePath()));
                if (!hasAudio) {
                    Collections.addAll(arguments, "-f", "lavfi", "-i", "anullsrc=r=48000:cl=stereo");
                }
                Collections.addAll(arguments,
                        "-map", "0:v:0", "-map", hasAudio ? "0:a:0" : "1:a:0",
                        "-vf", "scale=" + width + ":" + height
                                + ":force_original_aspect_ratio=decrease:force_divisible_by=2"
                                + ",pad=" + width + ":" + height
                                + ":(ow-iw)/2:(oh-ih)/2,setsar=1,fps=30,setpts=PTS-STARTPTS",
                        "-af", "aresample=48000,asetpts=PTS-STARTPTS,apad",
                        "-c:v", "libx264", "-preset", "veryfast", "-crf", "23",
                        "-pix_fmt", "yuv420p", "-threads", Integer.toString(ResourcePolicy.ffmpegThreads(
                                ResourcePolicy.memoryClassMb(context), Runtime.getRuntime().availableProcessors(), ResourcePolicy.powerConstrained(context))),
                        "-video_track_timescale", "90000",
                        "-c:a", "aac", "-b:a", "128k", "-ar", "48000", "-ac", "2",
                        "-shortest", "-map_metadata", "-1", "-map_chapters", "-1",
                        "-metadata:s:v:0", "rotate=0", part.getAbsolutePath());
                command(context, directory, arguments);
                requireOutput(part);
            }

            progress.update(inputs.size() + 1, inputs.size());
            File list = new File(directory, "concat_normalized.txt");
            try (PrintWriter writer = new PrintWriter(list)) {
                for (File part : normalized) writer.println("file '" + part.getName() + "'");
                if (writer.checkError()) throw new IOException("Cannot write merge list");
            }
            command(context, directory, Arrays.asList(
                    "-f", "concat", "-safe", "1", "-i", list.getAbsolutePath(),
                    "-map", "0:v:0", "-map", "0:a:0", "-c", "copy",
                    "-movflags", "+faststart", output.getAbsolutePath()));
            requireOutput(output);
        } finally {
            for (File part : normalized) part.delete();
            new File(directory, "concat_normalized.txt").delete();
        }
    }

    private static void requireOutput(File output) throws IOException {
        if (!output.isFile() || output.length() == 0) {
            throw new IOException("FFmpeg returned an empty output file");
        }
    }

    private static boolean alive(Activity activity) {
        return !activity.isFinishing() && !activity.isDestroyed();
    }

    static void run(Activity activity, List<Uri> uris, int mode, boolean arabic, Runnable refresh) {
        ProgressDialog progress = new ProgressDialog(activity);
        progress.setMessage(arabic ? "جارٍ تجهيز الملف…" : "Processing…");
        progress.setCancelable(false);
        progress.show();

        Context app = activity.getApplicationContext();
        LocalTools.worker.execute(() -> {
            File directory = new File(app.getCacheDir(), "media-" + UUID.randomUUID());
            try {
                if (!directory.mkdirs()) throw new IOException("Storage unavailable");
                ArrayList<File> inputs = new ArrayList<>();
                int index = 0;
                for (Uri uri : uris) {
                    File input = new File(directory, "input" + (++index) + ".media");
                    try (InputStream source = app.getContentResolver().openInputStream(uri);
                         OutputStream target = new FileOutputStream(input)) {
                        if (source == null) throw new IOException("File not available");
                        byte[] buffer = new byte[64 * 1024];
                        int count;
                        while ((count = source.read(buffer)) != -1) {
                            if (directory.getUsableSpace() < 32L * 1024 * 1024) {
                                throw new IOException("Not enough free storage");
                            }
                            target.write(buffer, 0, count);
                        }
                    }
                    inputs.add(input);
                }

                String extension = mode == 2 ? ".mkv"
                        : mode == 3 ? ".mp3"
                        : mode == 8 ? ".gif" : ".mp4";
                File output = new File(directory, "output" + extension);
                if (mode == 4) {
                    merge(app, directory, inputs, output, (current, total) ->
                            activity.runOnUiThread(() -> {
                                if (!alive(activity)) return;
                                progress.setMessage(current <= total
                                        ? (arabic ? "تجهيز الفيديو " : "Preparing clip ")
                                                + current + " / " + total
                                        : (arabic ? "جارٍ دمج الفيديوهات…" : "Merging videos…"));
                            }));
                } else {
                    transform(app, directory, inputs, mode, output);
                }

                String name = "VideoGrab_" + System.currentTimeMillis() + extension;
                Uri saved = LibraryStore.save(app, output, name, () -> false);
                LibraryStore.append(app, new JSONObject()
                        .put("name", name)
                        .put("uri", saved.toString())
                        .put("title", name)
                        .put("type", LibraryStore.mime(name))
                        .put("source", "Local")
                        .put("bytes", output.length())
                        .put("time", System.currentTimeMillis()));

                activity.runOnUiThread(() -> {
                    if (progress.isShowing()) progress.dismiss();
                    if (!alive(activity)) return;
                    refresh.run();
                    Toast.makeText(activity, arabic ? "تم الحفظ" : "Saved", Toast.LENGTH_LONG).show();
                });
            } catch (Throwable error) {
                String details = ErrorDetails.summarize(error, 800);
                activity.runOnUiThread(() -> {
                    if (progress.isShowing()) progress.dismiss();
                    if (!alive(activity)) return;
                    new AlertDialog.Builder(activity)
                            .setTitle(arabic ? "تعذر المعالجة" : "Processing failed")
                            .setMessage((arabic ? "سبب الخطأ: " : "Error: ") + details)
                            .setPositiveButton("OK", null)
                            .show();
                });
            } finally {
                File[] files = directory.listFiles();
                if (files != null) {
                    for (File file : files) file.delete();
                }
                directory.delete();
            }
        });
    }
}