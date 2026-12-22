package com.videograb.android;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.net.ConnectivityManager;
import android.net.NetworkCapabilities;
import android.net.Uri;
import android.os.Handler;
import android.os.IBinder;
import android.os.HandlerThread;
import android.os.PowerManager;

import com.yausername.youtubedl_android.YoutubeDL;
import com.yausername.youtubedl_android.YoutubeDLRequest;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.IOException;
import java.io.InterruptedIOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import kotlin.Unit;

/** Persistent download queue executed by a user-visible foreground service. */
public class DownloadService extends Service {
    private static final Object LOCK = new Object();
    private static final LinkedHashMap<String, Job> JOBS = new LinkedHashMap<>();
    private static final String PREFS = "downloads_v2";
    private static final String JOBS_KEY = "jobs";
    private static final String CHANNEL_ID = "downloads";
    private static final int NOTIFICATION_ID = 41;
    private static final String ACTION_PAUSE_ALL = "com.videograb.android.action.PAUSE_ALL";
    private static final long WAKE_LOCK_TIMEOUT_MS = TimeUnit.HOURS.toMillis(5);

    private static boolean loaded;
    private final HandlerThread dispatcher = new HandlerThread("VideoGrab-queue");
    private Handler control;
    private final ExecutorService pool = Executors.newFixedThreadPool(3);
    private volatile int active;
    private volatile boolean closing;
    private PowerManager.WakeLock wakeLock;

    static final class Job {
        String id;
        String url;
        String selector;
        String title;
        String quality;
        String key;
        String playlistId = "", playlistTitle = "";
        String state = "queued";
        String detail = "";
        String speed = "";
        String subtitles = "";
        boolean fast;
        long scheduledAt;
        volatile boolean stop;
        volatile boolean discard;
        int pct;
        long eta = -1;
        int retryCount;
        long nextRetryAt;
        volatile boolean networkInterrupted;

        JSONObject toJson() {
            JSONObject json = new JSONObject();
            try {
                json.put("id", id).put("url", url).put("selector", selector)
                        .put("title", title).put("quality", quality).put("key", key)
                        .put("playlistId", playlistId).put("playlistTitle", playlistTitle).put("state", state).put("detail", detail).put("speed", speed)
                        .put("fast", fast).put("scheduledAt", scheduledAt)
                        .put("subtitles", subtitles).put("pct", pct).put("eta", eta)
                        .put("retryCount", retryCount).put("nextRetryAt", nextRetryAt)
                        .put("networkInterrupted", networkInterrupted);
            } catch (Exception ignored) {
                // Persist fields already written.
            }
            return json;
        }

        static Job fromJson(JSONObject json) {
            Job job = new Job();
            job.id = json.optString("id");
            job.playlistId = json.optString("playlistId");
            job.playlistTitle = json.optString("playlistTitle");
            job.url = json.optString("url");
            job.selector = json.optString("selector");
            job.title = json.optString("title");
            job.quality = json.optString("quality");
            job.key = json.optString("key");
            job.fast = json.optBoolean("fast", true);
            job.scheduledAt = json.optLong("scheduledAt", 0);
            job.subtitles = ScheduleRules.safeLanguage(json.optString("subtitles", ""));
            job.state = json.optString("state", "paused");
            job.pct = json.optInt("pct");
            job.detail = json.optString("detail");
            job.retryCount = Math.max(0, json.optInt("retryCount", 0));
            job.nextRetryAt = Math.max(0, json.optLong("nextRetryAt", 0));
            job.networkInterrupted = json.optBoolean("networkInterrupted", false);
            if ("running".equals(job.state)) {
                // yt-dlp uses --continue; a restarted service can resume partial media.
                job.state = "queued";
            } else if ("stopping".equals(job.state)) {
                job.state = job.networkInterrupted ? "waiting_network" : "paused";
            }
            job.networkInterrupted = false;
            return job;
        }
    }

    static final class Request {
        final String url;
        final String selector;
        final String title;
        final String quality;
        final String key;
        final boolean fast;
        final long scheduledAt;
        final String subtitles;
        String playlistId = "", playlistTitle = "";

        Request(String url, String selector, String title, String quality, String key,
                boolean fast, long scheduledAt, String subtitles) {
            this.url = url;
            this.selector = selector;
            this.title = title;
            this.quality = quality;
            this.key = key;
            this.fast = fast;
            this.scheduledAt = scheduledAt;
            this.subtitles = subtitles;
        }
    }

    private static android.content.SharedPreferences preferences(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    private static void load(Context context) {
        synchronized (LOCK) {
            if (loaded) return;
            loaded = true;
            try {
                JSONArray saved = new JSONArray(preferences(context).getString(JOBS_KEY, "[]"));
                for (int i = 0; i < saved.length(); i++) {
                    JSONObject item = saved.optJSONObject(i);
                    if (item == null) continue;
                    Job job = Job.fromJson(item);
                    if (!DownloadQueueView.visible(job.state)
                            && !("done".equals(job.state) && !job.playlistId.isEmpty())) continue;
                    if (job.id != null && !job.id.isEmpty()) JOBS.put(job.id, job);
                }
            } catch (Exception error) {
                android.util.Log.w("VideoGrabDownloads", "Could not restore download queue", error);
            }
        }
    }

    private static void persist(Context context) {
        synchronized (LOCK) {
            JSONArray saved = new JSONArray();
            for (Job job : JOBS.values()) saved.put(job.toJson());
            preferences(context).edit().putString(JOBS_KEY, saved.toString()).apply();
        }
    }

    static JSONArray snapshot(Context context) {
        load(context);
        synchronized (LOCK) {
            JSONArray result = new JSONArray();
            for (Job job : JOBS.values()) {
                if (DownloadQueueView.visible(job.state) || ("done".equals(job.state) && !job.playlistId.isEmpty())) result.put(job.toJson());
            }
            return result;
        }
    }

    static boolean enqueue(Context context, String url, String selector, String title,
                           String quality, String key, boolean fast) {
        return enqueue(context, url, selector, title, quality, key, fast, 0,
                LibraryStore.prefs(context).getString("subtitleLanguage", ""));
    }

    static boolean enqueue(Context context, String url, String selector, String title,
                           String quality, String key, boolean fast, long scheduledAt,
                           String subtitles) {
        Request request = new Request(url, selector, title, quality, key, fast,
                scheduledAt, subtitles);
        return enqueueAll(context, Collections.singletonList(request)) == 1;
    }

    static int enqueueAll(Context context, List<Request> requests) {
        load(context);
        int added = 0;
        boolean hasImmediate = false;
        boolean hasScheduled = false;
        synchronized (LOCK) {
            HashSet<String> occupiedKeys = new HashSet<>();
            for (Job existing : JOBS.values()) {
                if (!"done".equals(existing.state) && !"canceled".equals(existing.state)
                        && !"failed".equals(existing.state)) occupiedKeys.add(existing.key);
            }
            for (Request request : requests) {
                if (request == null || request.url == null || request.key == null
                        || request.url.isEmpty() || request.key.isEmpty()) continue;
                if (!occupiedKeys.add(request.key)) continue;
                Job job = new Job();
                job.id = UUID.randomUUID().toString();
                job.url = request.url;
                job.selector = request.selector;
                job.title = request.title;
                job.quality = request.quality;
                job.key = request.key;
                job.fast = request.fast;
                job.scheduledAt = request.scheduledAt;
                job.playlistId = request.playlistId;
                job.playlistTitle = request.playlistTitle;
                job.subtitles = ScheduleRules.safeLanguage(request.subtitles);
                if (request.scheduledAt > 0) {
                    job.state = "scheduled";
                    hasScheduled = true;
                } else hasImmediate = true;
                JOBS.put(job.id, job);
                added++;
            }
            if (added > 0) persist(context);
        }
        if (hasScheduled) refreshSchedule(context);
        if (hasImmediate) startService(context);
        return added;
    }

    static void ensureRunning(Context context) {
        load(context);
        boolean pending = false;
        synchronized (LOCK) {
            for (Job job : JOBS.values()) {
                if ("queued".equals(job.state) || "waiting".equals(job.state)
                        || "waiting_network".equals(job.state) || "retry_wait".equals(job.state)) {
                    pending = true;
                    break;
                }
            }
        }
        if (pending) startService(context);
    }

    private static boolean startService(Context context) {
        try {
            context.startForegroundService(new Intent(context, DownloadService.class));
            return true;
        } catch (RuntimeException error) {
            android.util.Log.w("VideoGrabDownloads", "Could not start foreground download service", error);
            synchronized (LOCK) {
                for (Job job : JOBS.values()) {
                    if ("queued".equals(job.state)) {
                        job.state = "paused";
                        job.detail = "Open VideoGrab and resume this download.";
                    }
                }
                persist(context);
            }
            return false;
        }
    }

    static void command(Context context, String id, String action) {
        load(context);
        synchronized (LOCK) {
            Job job = JOBS.get(id);
            if (job == null) return;
            if ("resume".equals(action)
                    && ("paused".equals(job.state) || "failed".equals(job.state)
                    || "waiting".equals(job.state) || "waiting_network".equals(job.state)
                    || "retry_wait".equals(job.state) || "scheduled".equals(job.state))) {
                job.scheduledAt = 0;
                job.stop = false;
                job.discard = false;
                job.networkInterrupted = false;
                job.retryCount = 0;
                job.nextRetryAt = 0;
                job.state = "queued";
                job.detail = "";
            } else if ("pause".equals(action)) {
                if ("running".equals(job.state)) {
                    job.stop = true;
                    job.networkInterrupted = false;
                    job.state = "stopping";
                    Engine.stopAsync(job.id);
                } else if ("queued".equals(job.state) || "waiting".equals(job.state)
                        || "waiting_network".equals(job.state) || "retry_wait".equals(job.state)
                        || "scheduled".equals(job.state)) {
                    job.state = "paused";
                    job.nextRetryAt = 0;
                    job.scheduledAt = 0;
                }
            } else if ("cancel".equals(action)) {
                if ("running".equals(job.state) || "stopping".equals(job.state)) {
                    job.stop = true;
                    job.discard = true;
                    job.state = "stopping";
                    Engine.stopAsync(job.id);
                } else {
                    job.state = "canceled";
                    job.nextRetryAt = 0;
                    clean(new File(context.getFilesDir(), "queue/" + job.id));
                }
            } else if ("remove".equals(action)
                    && ("done".equals(job.state) || "canceled".equals(job.state)
                    || "failed".equals(job.state))) {
                JOBS.remove(id);
                clean(new File(context.getFilesDir(), "queue/" + id));
            }
            persist(context);
        }
        refreshSchedule(context);
        if ("resume".equals(action)) startService(context);
    }

    static void commandPlaylist(Context context,String playlistId,String action) {
        if(playlistId==null||playlistId.isEmpty())return;
        load(context);
        ArrayList<String> stopping=new ArrayList<>(),cleanup=new ArrayList<>();
        synchronized(LOCK){
            java.util.Iterator<Job> iterator=JOBS.values().iterator();
            while(iterator.hasNext()){
                Job job=iterator.next();
                if(!playlistId.equals(job.playlistId))continue;
                String state=job.state;
                if("remove".equals(action)){
                    if("running".equals(state)||"stopping".equals(state)){job.stop=true;job.discard=true;stopping.add(job.id);}
                    else cleanup.add(job.id);
                    iterator.remove();
                }else if("pause".equals(action)){
                    if("running".equals(state)){job.stop=true;job.networkInterrupted=false;job.state="stopping";stopping.add(job.id);}
                    else if("queued".equals(state)||"waiting".equals(state)||"waiting_network".equals(state)||"retry_wait".equals(state)||"scheduled".equals(state)){job.state="paused";job.nextRetryAt=0;job.scheduledAt=0;}
                }else if(("resume".equals(action)&&("paused".equals(state)||"failed".equals(state)||"waiting".equals(state)||"waiting_network".equals(state)||"retry_wait".equals(state)||"scheduled".equals(state))) || ("retry_failed".equals(action)&&"failed".equals(state))){
                    job.stop=false;job.discard=false;job.networkInterrupted=false;job.retryCount=0;job.nextRetryAt=0;job.scheduledAt=0;job.state="queued";job.detail="";
                }
            }
            persist(context);
        }
        for(String id:stopping)Engine.stopAsync(id);
        for(String id:cleanup)clean(new File(context.getFilesDir(),"queue/"+id));
        refreshSchedule(context);
        if("resume".equals(action))startService(context);
    }

    static int removeAll(Context context) {
        load(context);
        ArrayList<String> cleanup = new ArrayList<>();
        ArrayList<String> stopping = new ArrayList<>();
        int count;
        synchronized (LOCK) {
            count = JOBS.size();
            for (Job job : JOBS.values()) {
                if ("running".equals(job.state) || "stopping".equals(job.state)) {
                    job.stop = true;
                    job.discard = true;
                    stopping.add(job.id);
                } else {
                    cleanup.add(job.id);
                }
            }
            JOBS.clear();
            persist(context);
        }
        for (String id : stopping) Engine.stopAsync(id);
        for (String id : cleanup) clean(new File(context.getFilesDir(), "queue/" + id));
        refreshSchedule(context);
        return count;
    }

    static void pauseAll(Context context) {
        load(context);
        synchronized (LOCK) {
            for (Job job : JOBS.values()) {
                if ("running".equals(job.state)) {
                    job.stop = true;
                    job.state = "stopping";
                    Engine.stopAsync(job.id);
                } else if ("queued".equals(job.state) || "waiting".equals(job.state)
                        || "waiting_network".equals(job.state) || "retry_wait".equals(job.state)) {
                    job.state = "paused";
                    job.nextRetryAt = 0;
                }
            }
            persist(context);
        }
    }

    static void resumeAll(Context context) {
        load(context);
        synchronized (LOCK) {
            for (Job job : JOBS.values()) {
                if ("paused".equals(job.state)) {
                    job.stop = false;
                    job.discard = false;
                    job.networkInterrupted = false;
                    job.retryCount = 0;
                    job.nextRetryAt = 0;
                    job.state = "queued";
                    job.detail = "";
                }
            }
            persist(context);
        }
        startService(context);
    }

    static void activateDue(Context context) {
        load(context);
        ArrayList<Job> due = new ArrayList<>();
        synchronized (LOCK) {
            for (Job job : JOBS.values()) {
                if (ScheduleRules.due(job.state, job.scheduledAt, System.currentTimeMillis())) {
                    job.state = "queued";
                    due.add(job);
                }
            }
            if (!due.isEmpty()) persist(context);
        }
        if (!due.isEmpty()) {
            startService(context);
            refreshSchedule(context);
        }
    }

    private static void refreshSchedule(Context context) {
        try {
            ScheduleReceiver.refresh(context);
        } catch (RuntimeException error) {
            android.util.Log.w("VideoGrabDownloads", "Could not refresh scheduled reminders", error);
        }
    }

    static boolean wifi(Context context) {
        ConnectivityManager manager =
                (ConnectivityManager) context.getSystemService(CONNECTIVITY_SERVICE);
        if (manager == null) return false;
        NetworkCapabilities capabilities = manager.getNetworkCapabilities(manager.getActiveNetwork());
        return capabilities != null && capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI);
    }

    private boolean hasInternetConnection() {
        ConnectivityManager manager = getSystemService(ConnectivityManager.class);
        if (manager == null) return false;
        NetworkCapabilities capabilities = manager.getNetworkCapabilities(manager.getActiveNetwork());
        return capabilities != null
                && capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                && capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED);
    }

    private boolean permitted() {
        return !LibraryStore.prefs(this).getBoolean("wifiOnly", false) || wifi(this);
    }

    private boolean arabicUi() {
        return LibraryStore.prefs(this).getBoolean("ar", false);
    }

    private String waitingForInternetMessage() {
        return arabicUi()
                ? "انقطع اتصال الإنترنت. سيتم استكمال التحميل تلقائياً عند عودته."
                : "Internet connection lost. Download will resume automatically.";
    }

    private String waitingForWifiMessage() {
        return arabicUi()
                ? "في انتظار الاتصال عبر Wi-Fi حسب إعداداتك."
                : "Waiting for Wi-Fi allowed by your settings.";
    }

    private String connectionRestoredMessage() {
        return arabicUi() ? "عاد الاتصال. جارٍ استكمال التحميل…" : "Connection restored. Resuming download…";
    }

    private String automaticRetryMessage(int retryNumber, long delayMs) {
        long seconds = Math.max(1, delayMs / 1000);
        if (arabicUi()) {
            return "انقطع الاتصال مؤقتاً. إعادة المحاولة تلقائياً "
                    + retryNumber + "/" + DownloadRecoveryPolicy.MAX_AUTO_RETRIES
                    + " خلال " + seconds + " ثانية.";
        }
        return "Temporary connection issue. Automatic retry " + retryNumber + "/"
                + DownloadRecoveryPolicy.MAX_AUTO_RETRIES + " in " + seconds + "s.";
    }

    private boolean powerSaveEnabled() {
        PowerManager manager = getSystemService(PowerManager.class);
        return manager != null && manager.isPowerSaveMode();
    }

    private synchronized void acquireWakeLock() {
        if (closing) return;
        PowerManager manager = getSystemService(PowerManager.class);
        if (manager == null) return;
        if (wakeLock == null) {
            wakeLock = manager.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "VideoGrab:Downloads");
            wakeLock.setReferenceCounted(false);
        }
        if (!wakeLock.isHeld()) wakeLock.acquire(WAKE_LOCK_TIMEOUT_MS);
    }

    private synchronized void releaseWakeLock() {
        if (wakeLock != null && wakeLock.isHeld()) {
            try {
                wakeLock.release();
            } catch (RuntimeException ignored) {
                // The OS may already have released the timed wake lock.
            }
        }
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public void onCreate() {
        super.onCreate();
        dispatcher.start();
        control = new Handler(dispatcher.getLooper());
        NotificationManager manager = getSystemService(NotificationManager.class);
        if (manager != null) {
            manager.createNotificationChannel(new NotificationChannel(
                    CHANNEL_ID, "VideoGrab downloads", NotificationManager.IMPORTANCE_LOW));
        }
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        try {
            startForeground(NOTIFICATION_ID, notification(false));
        } catch (RuntimeException error) {
            synchronized (LOCK) {
                for (Job job : JOBS.values()) {
                    if ("queued".equals(job.state)) {
                        job.state = "paused";
                        job.detail = "Foreground service unavailable; resume from VideoGrab.";
                    }
                }
                persist(this);
            }
            stopSelf();
            return START_NOT_STICKY;
        }

        boolean pause = intent != null && ACTION_PAUSE_ALL.equals(intent.getAction());
        control.post(() -> {
            if (closing) return;
            load(this);
            if (pause) pauseAll(this);
            control.removeCallbacks(tick);
            control.post(tick);
        });
        return START_STICKY;
    }

    private Notification notification(boolean includeQueue) {
        int running = 0;
        int pending = 0;
        int progress = 0;
        String currentTitle = "";
        if (includeQueue) synchronized (LOCK) {
            for (Job job : JOBS.values()) {
                if ("running".equals(job.state)) {
                    running++;
                    progress += job.pct;
                    if (currentTitle.isEmpty()) currentTitle = job.title;
                }
                if ("queued".equals(job.state) || "waiting".equals(job.state)
                        || "waiting_network".equals(job.state) || "retry_wait".equals(job.state)
                        || "stopping".equals(job.state)) pending++;
            }
        }

        boolean arabic = LibraryStore.prefs(this).getBoolean("ar", false);
        String title = currentTitle.isEmpty() ? "VideoGrab" : currentTitle;
        String detail = includeQueue ? (pending + running) + (arabic ? " تنزيلات في القائمة" : " downloads in queue") : (arabic ? "جارٍ تجهيز قائمة التحميل…" : "Preparing download queue…");
        Notification.Builder builder = new Notification.Builder(this, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.stat_sys_download)
                .setContentTitle(title)
                .setContentText(detail)
                .setOnlyAlertOnce(true)
                .setOngoing(!includeQueue || pending > 0 || running > 0)
                .setContentIntent(PendingIntent.getActivity(
                        this, 0,
                        new Intent(this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
                        PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT));

        if (running > 0) builder.setProgress(100, progress / running, false);
        if (pending > 0 || running > 0) {
            builder.addAction(android.R.drawable.ic_media_pause,
                    arabic ? "إيقاف الكل" : "Pause all",
                    serviceAction(ACTION_PAUSE_ALL, 51));
        }
        return builder.build();
    }

    private PendingIntent serviceAction(String action, int requestCode) {
        Intent intent = new Intent(this, DownloadService.class).setAction(action);
        return PendingIntent.getService(
                this, requestCode, intent,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }

    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            if (closing) return;
            boolean connected = hasInternetConnection();
            boolean networkAllowed = permitted();
            boolean pending = false;
            boolean needsCpu = false;
            long now = System.currentTimeMillis();
            int maxActive = (LibraryStore.prefs(DownloadService.this).getBoolean("batterySaver", false)
                    || powerSaveEnabled())
                    ? 1
                    : BatchLinks.concurrency(
                            LibraryStore.prefs(DownloadService.this).getInt("parallelJobs", 2));

            synchronized (LOCK) {
                if (closing) return;
                for (Job job : JOBS.values()) {
                    if ("running".equals(job.state) && (!connected || !networkAllowed)) {
                        job.stop = true;
                        job.networkInterrupted = true;
                        job.state = "stopping";
                        job.detail = connected
                                ? waitingForWifiMessage()
                                : waitingForInternetMessage();
                        Engine.stopAsync(job.id);
                    }
                    if ("waiting_network".equals(job.state) && connected) {
                        if (networkAllowed) {
                            job.state = "queued";
                            job.detail = connectionRestoredMessage();
                        } else {
                            job.state = "waiting";
                            job.detail = waitingForWifiMessage();
                        }
                    }
                    if ("waiting".equals(job.state) && connected && networkAllowed) {
                        job.state = "queued";
                        job.detail = connectionRestoredMessage();
                    }
                    if ("retry_wait".equals(job.state) && connected && !networkAllowed) {
                        job.state = "waiting";
                        job.detail = waitingForWifiMessage();
                    }
                    if ("retry_wait".equals(job.state) && connected && networkAllowed
                            && now >= job.nextRetryAt) {
                        job.state = "queued";
                        job.nextRetryAt = 0;
                        job.detail = (arabicUi() ? "جارٍ إعادة المحاولة تلقائياً…" : "Retrying automatically…");
                    }
                    if ("queued".equals(job.state) && !connected) {
                        job.state = "waiting_network";
                        job.detail = waitingForInternetMessage();
                    } else if ("queued".equals(job.state) && !networkAllowed) {
                        job.state = "waiting";
                        job.detail = waitingForWifiMessage();
                    }

                    if ("queued".equals(job.state) && active < maxActive && connected && networkAllowed) {
                        active++;
                        job.state = "running";
                        job.stop = false;
                        job.discard = false;
                        job.networkInterrupted = false;
                        pool.execute(() -> runJob(job));
                    }
                    if ("queued".equals(job.state) || "waiting".equals(job.state)
                            || "waiting_network".equals(job.state) || "retry_wait".equals(job.state)
                            || "running".equals(job.state) || "stopping".equals(job.state)) {
                        pending = true;
                    }
                    if ("running".equals(job.state) || "stopping".equals(job.state)) needsCpu = true;
                    if ("queued".equals(job.state) && connected && networkAllowed) needsCpu = true;
                }
                persist(DownloadService.this);
            }

            if (closing) return;
            if (needsCpu) acquireWakeLock();
            else releaseWakeLock();

            NotificationManager manager = getSystemService(NotificationManager.class);
            if (manager != null) manager.notify(NOTIFICATION_ID, notification(true));
            if (pending || active > 0) {
                if (!closing) control.postDelayed(this, needsCpu || active > 0 ? 1500 : 10000);
            } else {
                releaseWakeLock();
                stopForeground(STOP_FOREGROUND_REMOVE);
                stopSelf();
            }
        }
    };

    private void runJob(Job job) {
        File directory = new File(getFilesDir(), "queue/" + job.id);
        try {
            if (!directory.exists() && !directory.mkdirs()) throw new IOException("Storage unavailable");
            if (directory.getUsableSpace() < 32L * 1024 * 1024) {
                throw new IOException("Not enough free storage");
            }
            synchronized (LOCK) {
                job.detail = LibraryStore.prefs(this).getBoolean("ar", false)
                        ? "جارٍ تجهيز محرك التحميل…" : "Preparing download engine…";
            }
            Engine.prepareForUse(this, true);
            synchronized (LOCK) {
                job.detail = "";
            }
            if (job.stop) throw new InterruptedIOException("Stopped");

            boolean audio = "audio".equals(job.selector);
            YoutubeDLRequest request = new YoutubeDLRequest(job.url);
            Engine.addFacebookImpersonation(request, job.url);
            request.addOption("--no-playlist");
            request.addOption("--continue");
            request.addOption("--no-mtime");
            request.addOption("--restrict-filenames");
            request.addOption("--socket-timeout", "20");
            request.addOption("--retries", "3");
            request.addOption("--fragment-retries", "3");
            boolean fastMode = job.fast
                    && LibraryStore.prefs(this).getInt("rateKB", 0) == 0
                    && !LibraryStore.prefs(this).getBoolean("batterySaver", false)
                    && !powerSaveEnabled();
            request.addOption("--concurrent-fragments", fastMode ? "4" : "1");
            int rateLimit = BatchLinks.rate(LibraryStore.prefs(this).getInt("rateKB", 0));
            if (rateLimit > 0) request.addOption("--limit-rate", rateLimit + "K");
            request.addOption("--newline");
            request.addOption("-o", new File(directory, "%(title).150s-%(id)s.%(ext)s").getAbsolutePath());

            if (audio) {
                request.addOption("-f", "bestaudio/best");
                request.addOption("-x");
                request.addOption("--audio-format", "mp3");
                request.addOption("--audio-quality", "0");
            } else {
                request.addOption("-f", job.selector);
                request.addOption("--merge-output-format", "mp4");
                request.addOption("--remux-video", "mp4");
            }

            YoutubeDL.INSTANCE.execute(request, job.id, (percent, eta, line) -> {
                if (job.stop) Engine.stopAsync(job.id);
                synchronized (LOCK) {
                    job.pct = Math.max(0, Math.min(99, percent.intValue()));
                    job.eta = eta;
                    Matcher matcher = Pattern.compile(
                            "([0-9.]+\\s*(?:[KMG]i?B|B)/s)", Pattern.CASE_INSENSITIVE)
                            .matcher(line == null ? "" : line);
                    if (matcher.find()) job.speed = matcher.group(1);
                }
                return Unit.INSTANCE;
            });
            if (job.stop) throw new InterruptedIOException("Stopped");

            File[] mediaFiles = directory.listFiles((dir, name) -> audio
                    ? name.toLowerCase(Locale.ROOT).endsWith(".mp3")
                    : name.toLowerCase(Locale.ROOT).matches(
                            ".*\\.(mp4|webm|mkv|mov|m4v|3gp|avi|flv|ts)$"));
            if (mediaFiles == null || mediaFiles.length == 0) {
                throw new IOException("No media file was produced");
            }
            for (File file : mediaFiles) {
                if (job.stop) throw new InterruptedIOException("Stopped");
                String source = Platforms.detect(job.url);
                Uri saved = LibraryStore.save(
                        this, file, file.getName(), source, () -> job.stop);
                LibraryStore.append(this, new JSONObject()
                        .put("name", file.getName())
                        .put("uri", saved.toString())
                        .put("type", LibraryStore.mime(file.getName()))
                        .put("title", job.title)
                        .put("source", source)
                        .put("folder", LibraryStore.safeFolder(source))
                        .put("quality", job.quality)
                        .put("key", job.key)
                        .put("bytes", file.length())
                        .put("time", System.currentTimeMillis()));
                file.delete();
            }

            String subtitleNote = "";
            if (!audio && !job.subtitles.isEmpty() && !job.stop) {
                subtitleNote = downloadSubtitles(job, directory);
            }
            synchronized (LOCK) {
                job.state = "done";
                job.pct = 100;
                job.retryCount = 0;
                job.nextRetryAt = 0;
                job.detail = subtitleNote;
            }
            clean(directory);
        } catch (Throwable error) {
            String raw = ErrorDetails.summarize(error, 600);
            synchronized (LOCK) {
                if (job.stop) {
                    if (job.discard) {
                        job.state = "canceled";
                        job.detail = "";
                    } else if (job.networkInterrupted) {
                        boolean connected = hasInternetConnection();
                        job.state = connected ? "waiting" : "waiting_network";
                        job.detail = connected
                                ? waitingForWifiMessage()
                                : waitingForInternetMessage();
                    } else if (!permitted()) {
                        job.state = "waiting";
                        job.detail = waitingForWifiMessage();
                    } else {
                        job.state = "paused";
                    }
                    job.networkInterrupted = false;
                } else if (DownloadRecoveryPolicy.isTransientNetworkFailure(error)) {
                    if (!hasInternetConnection()) {
                        job.state = "waiting_network";
                        job.detail = waitingForInternetMessage();
                        job.nextRetryAt = 0;
                    } else if (!permitted()) {
                        job.state = "waiting";
                        job.detail = waitingForWifiMessage();
                    } else if (DownloadRecoveryPolicy.canRetry(job.retryCount)) {
                        job.retryCount++;
                        long delay = DownloadRecoveryPolicy.retryDelayMs(job.retryCount);
                        job.nextRetryAt = System.currentTimeMillis() + delay;
                        job.state = "retry_wait";
                        job.detail = automaticRetryMessage(job.retryCount, delay);
                    } else {
                        job.state = "failed";
                        job.detail = AccessIssue.message(AccessIssue.classify(raw),
                                LibraryStore.prefs(this).getBoolean("ar", false)) + "\n" + raw;
                    }
                } else {
                    job.state = "failed";
                    job.detail = AccessIssue.message(
                            AccessIssue.classify(raw),
                            LibraryStore.prefs(this).getBoolean("ar", false))
                            + "\n" + raw;
                }
            }
            if (job.discard) clean(directory);
        } finally {
            synchronized (LOCK) {
                active = Math.max(0, active - 1);
                if (!DownloadQueueView.visible(job.state)
                        && !("done".equals(job.state) && !job.playlistId.isEmpty())) JOBS.remove(job.id);
                persist(this);
            }
        }
    }

    private String downloadSubtitles(Job job, File directory) {
        try {
            YoutubeDLRequest request = new YoutubeDLRequest(job.url);
            Engine.addFacebookImpersonation(request, job.url);
            request.addOption("--no-playlist");
            request.addOption("--skip-download");
            request.addOption("--write-subs");
            request.addOption("--sub-langs", job.subtitles);
            request.addOption("--sub-format", "vtt/srt");
            request.addOption("--socket-timeout", "15");
            request.addOption("--retries", "1");
            request.addOption("--restrict-filenames");
            request.addOption("-o", new File(directory, "%(title).150s-%(id)s.%(ext)s").getAbsolutePath());

            YoutubeDL.INSTANCE.execute(request, job.id, (percent, eta, line) -> {
                if (job.stop) Engine.stopAsync(job.id);
                return Unit.INSTANCE;
            });

            File[] captions = directory.listFiles((dir, name) ->
                    name.toLowerCase(Locale.ROOT).matches(".*\\.(vtt|srt)$"));
            int count = 0;
            if (captions != null) {
                for (File file : captions) {
                    if (job.stop) break;
                    String source = Platforms.detect(job.url);
                    Uri saved = LibraryStore.save(
                            this, file, file.getName(), source, () -> job.stop);
                    LibraryStore.append(this, new JSONObject()
                            .put("name", file.getName())
                            .put("uri", saved.toString())
                            .put("type", LibraryStore.mime(file.getName()))
                            .put("title", file.getName())
                            .put("source", source)
                            .put("folder", LibraryStore.safeFolder(source))
                            .put("key", job.key + ":subtitle:" + file.getName())
                            .put("bytes", file.length())
                            .put("time", System.currentTimeMillis()));
                    count++;
                }
            }
            boolean arabic = LibraryStore.prefs(this).getBoolean("ar", false);
            if (count == 0) return arabic
                    ? "تم حفظ الفيديو؛ لا توجد ترجمة متاحة"
                    : "Video saved; no matching captions available";
            return (arabic ? "تم حفظ ملفات الترجمة: " : "Caption files saved: ") + count;
        } catch (Exception error) {
            boolean arabic = LibraryStore.prefs(this).getBoolean("ar", false);
            return (arabic ? "تم حفظ الفيديو؛ تعذر حفظ الترجمة: "
                    : "Video saved; caption download failed: ")
                    + ErrorDetails.summarize(error, 300);
        }
    }

    private static void clean(File directory) {
        File[] children = directory.listFiles();
        if (children != null) {
            for (File child : children) clean(child);
        }
        directory.delete();
    }

    @Override
    public void onDestroy() {
        closing = true;
        control.removeCallbacksAndMessages(null);
        dispatcher.quitSafely();
        synchronized (LOCK) {
            for (Job job : JOBS.values()) {
                if ("running".equals(job.state) || "stopping".equals(job.state)) {
                    job.stop = true;
                    Engine.stopAsync(job.id);
                    job.state = "paused";
                }
            }
            persist(this);
        }
        pool.shutdown();
        releaseWakeLock();
        super.onDestroy();
    }

    @Override
    public void onTimeout(int startId, int foregroundServiceType) {
        synchronized (LOCK) {
            for (Job job : JOBS.values()) {
                if ("running".equals(job.state)) {
                    job.stop = true;
                    job.state = "stopping";
                    job.detail = "Paused by Android's background transfer time limit. Open VideoGrab to resume.";
                    Engine.stopAsync(job.id);
                } else if ("queued".equals(job.state)) {
                    job.state = "paused";
                    job.detail = "Paused by Android's background transfer time limit. Open VideoGrab to resume.";
                }
            }
            persist(this);
        }
        releaseWakeLock();
        stopSelf();
    }
}
