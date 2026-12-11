package com.videograb.android;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.ProgressDialog;
import android.content.Context;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.VideoView;

import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Locale;

final class TimelineStudio {
    private TimelineStudio() {}

    private static String text(boolean arabic, String english, String arabicText) {
        return arabic ? arabicText : english;
    }

    private static boolean alive(Activity activity) {
        return !activity.isFinishing() && !activity.isDestroyed();
    }

    private static int dp(Activity activity, int value) {
        return (int) (value * activity.getResources().getDisplayMetrics().density + 0.5f);
    }

    private static TextView label(Activity activity, LinearLayout parent, String value) {
        TextView view = new TextView(activity);
        view.setText(value);
        parent.addView(view);
        return view;
    }

    private static SeekBar slider(Activity activity, LinearLayout parent, String title, int value) {
        TextView valueLabel = label(activity, parent, title + " " + value);
        SeekBar slider = new SeekBar(activity);
        slider.setMax(100);
        slider.setProgress(value);
        parent.addView(slider);
        slider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar bar, int progress, boolean fromUser) {
                valueLabel.setText(title + " " + progress);
            }
            @Override public void onStartTrackingTouch(SeekBar bar) {}
            @Override public void onStopTrackingTouch(SeekBar bar) {}
        });
        return slider;
    }

    private static Spinner choices(Activity activity, LinearLayout parent, String[] values) {
        Spinner spinner = new Spinner(activity);
        spinner.setAdapter(new ArrayAdapter<>(
                activity, android.R.layout.simple_spinner_dropdown_item, values));
        parent.addView(spinner);
        return spinner;
    }

    static void open(Activity activity, Uri uri, boolean arabic, Runnable refresh) {
        LinearLayout panel = new LinearLayout(activity);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(dp(activity, 16), dp(activity, 8), dp(activity, 16), 0);

        android.widget.ScrollView scroll = new android.widget.ScrollView(activity);
        scroll.addView(panel);
        VideoView preview = new VideoView(activity);
        panel.addView(preview, new LinearLayout.LayoutParams(-1, dp(activity, 190)));

        TextView time = label(activity, panel, text(arabic, "Loading preview…", "تحميل المعاينة…"));
        label(activity, panel, text(arabic, "Start", "البداية"));
        SeekBar start = new SeekBar(activity);
        panel.addView(start);
        label(activity, panel, text(arabic, "End", "النهاية"));
        SeekBar end = new SeekBar(activity);
        panel.addView(end);

        Button play = new Button(activity);
        play.setText(text(arabic, "Preview selected segment", "معاينة المقطع المحدد"));
        play.setEnabled(false);
        panel.addView(play);

        label(activity, panel, text(arabic, "Crop", "قص الأبعاد"));
        Spinner crop = choices(activity, panel, new String[] {
                text(arabic, "Original", "الأصلية"), "1:1", "16:9", "9:16"
        });
        label(activity, panel, text(arabic, "Rotate", "التدوير"));
        Spinner rotation = choices(activity, panel, new String[] {"0°", "90°", "180°", "270°"});

        SeekBar brightness = slider(activity, panel, text(arabic, "Brightness", "السطوع"), 50);
        SeekBar contrast = slider(activity, panel, text(arabic, "Contrast", "التباين"), 50);
        SeekBar saturation = slider(activity, panel, text(arabic, "Saturation", "التشبع"), 50);
        SeekBar volume = slider(activity, panel, text(arabic, "Volume", "الصوت"), 100);

        label(activity, panel, text(arabic, "Export quality", "جودة التصدير"));
        Spinner quality = choices(activity, panel, new String[] {
                text(arabic, "Smaller file", "حجم أصغر"),
                text(arabic, "Balanced", "متوازن"),
                text(arabic, "High quality", "جودة عالية")
        });

        label(activity, panel, text(
                arabic,
                "Preview shows the original clip. Crop, color and audio effects are applied on export.",
                "المعاينة تعرض الفيديو الأصلي. يتم تطبيق القص والألوان والصوت عند التصدير."));

        AlertDialog dialog = new AlertDialog.Builder(activity)
                .setTitle(text(arabic, "Timeline studio", "استوديو الفيديو"))
                .setView(scroll)
                .setPositiveButton(text(arabic, "Export MP4", "تصدير MP4"), null)
                .setNegativeButton(text(arabic, "Cancel", "إلغاء"), null)
                .create();
        dialog.show();

        Button export = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
        export.setEnabled(false);
        boolean[] ready = {false};
        boolean[] playing = {false};
        Handler handler = new Handler(Looper.getMainLooper());
        Runnable updateTime = () -> time.setText(
                StudioPlan.sec(start.getProgress()) + " – "
                        + StudioPlan.sec(end.getProgress()) + " s");

        preview.setOnPreparedListener(mediaPlayer -> {
            if (!dialog.isShowing()) return;
            int duration = preview.getDuration();
            if (duration < 100) return;
            start.setMax(duration);
            end.setMax(duration);
            end.setProgress(duration);
            ready[0] = true;
            export.setEnabled(true);
            play.setEnabled(true);
            updateTime.run();
            preview.seekTo(0);
        });
        preview.setOnErrorListener((view, what, extra) -> {
            ready[0] = false;
            export.setEnabled(false);
            play.setEnabled(false);
            time.setText(text(arabic, "Preview unsupported", "المعاينة غير مدعومة"));
            return true;
        });

        SeekBar.OnSeekBarChangeListener bounds = new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar bar, int value, boolean fromUser) {
                if (fromUser && ready[0]) {
                    playing[0] = false;
                    preview.pause();
                    if (bar == start && value > end.getProgress() - 100) {
                        start.setProgress(Math.max(0, end.getProgress() - 100));
                    }
                    if (bar == end && value < start.getProgress() + 100) {
                        end.setProgress(Math.min(end.getMax(), start.getProgress() + 100));
                    }
                    preview.seekTo(bar.getProgress());
                }
                updateTime.run();
            }
            @Override public void onStartTrackingTouch(SeekBar bar) {}
            @Override public void onStopTrackingTouch(SeekBar bar) {}
        };
        start.setOnSeekBarChangeListener(bounds);
        end.setOnSeekBarChangeListener(bounds);

        play.setOnClickListener(view -> {
            playing[0] = true;
            preview.seekTo(start.getProgress());
            preview.start();
        });

        Runnable playbackTick = new Runnable() {
            @Override public void run() {
                if (!dialog.isShowing()) return;
                if (playing[0] && preview.getCurrentPosition() >= end.getProgress()) {
                    preview.pause();
                    playing[0] = false;
                }
                handler.postDelayed(this, 100);
            }
        };
        handler.post(playbackTick);
        dialog.setOnDismissListener(ignored -> {
            handler.removeCallbacksAndMessages(null);
            preview.stopPlayback();
        });

        export.setOnClickListener(view -> {
            try {
                StudioPlan plan = new StudioPlan(
                        start.getProgress(),
                        end.getProgress(),
                        crop.getSelectedItemPosition(),
                        brightness.getProgress(),
                        contrast.getProgress(),
                        saturation.getProgress(),
                        volume.getProgress(),
                        rotation.getSelectedItemPosition(),
                        quality.getSelectedItemPosition());
                dialog.dismiss();
                export(activity, uri, plan, arabic, refresh);
            } catch (IllegalArgumentException error) {
                time.setText(text(arabic, "Invalid range", "نطاق غير صالح"));
            }
        });
        preview.setVideoURI(uri);
    }

    static void render(Context context, File directory, File input, File output, StudioPlan plan)
            throws Exception {
        ArrayList<String> arguments = new ArrayList<>(Arrays.asList(
                "-ss", StudioPlan.sec(plan.start),
                "-i", input.getAbsolutePath(),
                "-t", StudioPlan.sec(plan.end - plan.start),
                "-map", "0:v:0",
                "-map", "0:a:0?",
                "-vf", plan.filter(),
                "-c:v", "libx264",
                "-pix_fmt", "yuv420p",
                "-preset", "veryfast",
                "-crf", String.valueOf(plan.crf()),
                "-threads", String.valueOf(ResourcePolicy.ffmpegThreads(
                        ResourcePolicy.memoryClassMb(context), Runtime.getRuntime().availableProcessors(), ResourcePolicy.powerConstrained(context))),
                "-c:a", "aac",
                "-movflags", "+faststart"));

        if (plan.volume == 0) {
            arguments.add("-an");
        } else {
            String probe = ExtraMedia.command(context, directory, Arrays.asList(
                    "-i", input.getAbsolutePath(), "-map", "0:v:0", "-t", "0", "-f", "null", "-"));
            boolean hasAudio = java.util.regex.Pattern
                    .compile("(?m)^\\s*Stream #0:[^\\r\\n]*?: Audio:")
                    .matcher(probe)
                    .find();
            if (hasAudio) {
                Collections.addAll(arguments, "-af",
                        String.format(Locale.US, "volume=%.3f", plan.volume / 100.0));
            }
        }

        arguments.add(output.getAbsolutePath());
        ExtraMedia.command(context, directory, arguments);
        if (!output.isFile() || output.length() == 0) throw new IOException("Empty export");
    }

    static void export(Activity activity, Uri uri, StudioPlan plan, boolean arabic, Runnable refresh) {
        ProgressDialog progress = new ProgressDialog(activity);
        progress.setMessage(text(arabic, "Exporting…", "جارٍ التصدير…"));
        progress.setCancelable(false);
        progress.show();

        Context app = activity.getApplicationContext();
        LocalTools.worker.execute(() -> {
            File directory = new File(app.getCacheDir(), "studio-" + java.util.UUID.randomUUID());
            try {
                if (!directory.mkdirs()) throw new IOException("Storage unavailable");
                File input = new File(directory, "input.media");
                File output = new File(directory, "edited.mp4");

                try (InputStream source = app.getContentResolver().openInputStream(uri);
                     OutputStream target = new FileOutputStream(input)) {
                    if (source == null) throw new IOException("File unavailable");
                    byte[] buffer = new byte[64 * 1024];
                    int count;
                    while ((count = source.read(buffer)) != -1) {
                        if (directory.getUsableSpace() < 32L * 1024 * 1024) {
                            throw new IOException("Not enough storage");
                        }
                        target.write(buffer, 0, count);
                    }
                }

                render(app, directory, input, output, plan);
                String name = "VideoGrab_Studio_" + System.currentTimeMillis() + ".mp4";
                Uri saved = LibraryStore.save(app, output, name, () -> false);
                LibraryStore.append(app, new JSONObject()
                        .put("name", name)
                        .put("uri", saved.toString())
                        .put("title", name)
                        .put("source", "Local")
                        .put("type", "video/mp4")
                        .put("bytes", output.length())
                        .put("time", System.currentTimeMillis()));

                activity.runOnUiThread(() -> {
                    if (progress.isShowing()) progress.dismiss();
                    if (!alive(activity)) return;
                    refresh.run();
                    android.widget.Toast.makeText(
                            activity,
                            text(arabic, "Edited copy saved", "تم حفظ النسخة المعدلة"),
                            android.widget.Toast.LENGTH_LONG).show();
                });
            } catch (Throwable error) {
                activity.runOnUiThread(() -> {
                    if (progress.isShowing()) progress.dismiss();
                    if (!alive(activity)) return;
                    new AlertDialog.Builder(activity)
                            .setTitle(text(arabic, "Export failed", "تعذر التصدير"))
                            .setMessage(ErrorDetails.summarize(error, 800))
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