package com.videograb.android;

import android.app.Activity;
import android.app.AlertDialog;
import android.net.Uri;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.MediaController;
import android.widget.TextView;
import android.widget.VideoView;

import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/** Small playlist player for media selected from the downloaded-files screen. */
final class LibraryPlayer {
    private LibraryPlayer() {}

    static void open(Activity activity, List<JSONObject> source, boolean arabic, Runnable changed) {
        ArrayList<JSONObject> items = new ArrayList<>();
        for (JSONObject item : source) {
            if (LibraryCatalog.playable(item) && !item.optString("uri").isEmpty()) items.add(item);
        }
        if (items.isEmpty()) return;

        LinearLayout panel = new LinearLayout(activity);
        panel.setOrientation(LinearLayout.VERTICAL);
        int pad = Math.round(16 * activity.getResources().getDisplayMetrics().density);
        panel.setPadding(pad, pad / 2, pad, 0);

        TextView title = new TextView(activity);
        title.setTextSize(16);
        panel.addView(title, new LinearLayout.LayoutParams(-1, -2));

        VideoView player = new VideoView(activity);
        MediaController controller = new MediaController(activity);
        controller.setAnchorView(player);
        player.setMediaController(controller);
        panel.addView(player, new LinearLayout.LayoutParams(-1, pad * 17));

        LinearLayout controls = new LinearLayout(activity);
        Button previous = new Button(activity);
        previous.setText(arabic ? "السابق" : "Previous");
        Button next = new Button(activity);
        next.setText(arabic ? "التالي" : "Next");
        controls.addView(previous, new LinearLayout.LayoutParams(0, -2, 1));
        controls.addView(next, new LinearLayout.LayoutParams(0, -2, 1));
        panel.addView(controls);

        final int[] index = {0};
        final int[] duration = {0};
        final boolean[] switching = {false};
        final Runnable[] load = new Runnable[1];

        Runnable save = () -> {
            JSONObject item = items.get(index[0]);
            LibraryStore.updatePlayback(
                    activity, item.optString("uri"), player.getCurrentPosition(), duration[0]);
            if (changed != null) changed.run();
        };

        load[0] = () -> {
            JSONObject item = items.get(index[0]);
            title.setText((index[0] + 1) + " / " + items.size() + "  "
                    + item.optString("title", item.optString("name")));
            previous.setEnabled(index[0] > 0);
            next.setEnabled(index[0] < items.size() - 1);
            duration[0] = item.optInt("durationMs", 0);
            player.setVideoURI(Uri.parse(item.optString("uri")));
            player.setOnPreparedListener(media -> {
                duration[0] = media.getDuration();
                int position = item.optInt("positionMs", 0);
                if (position > 0 && position < duration[0] - 1000) player.seekTo(position);
                player.start();
            });
        };

        View.OnClickListener move = view -> {
            save.run();
            switching[0] = true;
            index[0] += view == next ? 1 : -1;
            load[0].run();
            switching[0] = false;
        };
        previous.setOnClickListener(move);
        next.setOnClickListener(move);

        AlertDialog dialog = new AlertDialog.Builder(activity)
                .setTitle(arabic ? "قائمة التشغيل" : "Library playlist")
                .setView(panel)
                .setPositiveButton(arabic ? "إغلاق" : "Close", null)
                .create();
        dialog.setOnDismissListener(ignored -> {
            if (!switching[0]) save.run();
            player.stopPlayback();
        });
        player.setOnCompletionListener(media -> {
            LibraryStore.updatePlayback(
                    activity, items.get(index[0]).optString("uri"), 0, duration[0]);
            if (index[0] < items.size() - 1) {
                switching[0] = true;
                index[0]++;
                load[0].run();
                switching[0] = false;
            } else if (changed != null) {
                changed.run();
            }
        });
        dialog.show();
        load[0].run();
    }
}
