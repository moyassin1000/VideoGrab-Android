package com.videograb.android;

import android.app.ActivityManager;
import android.content.Context;
import android.os.PowerManager;

/** Conservative resource limits shared by the downloader, media tools and library UI. */
final class ResourcePolicy {
    private ResourcePolicy() {}

    static int memoryClassMb(Context context) {
        ActivityManager manager =
                (ActivityManager) context.getSystemService(Context.ACTIVITY_SERVICE);
        return manager == null ? 128 : Math.max(32, manager.getMemoryClass());
    }

    static int thumbnailCacheKiB(int memoryClassMb) {
        int memory = Math.max(32, memoryClassMb);
        return Math.max(1024, Math.min(6144, memory * 1024 / 24));
    }

    static int previewMaxDimension(int memoryClassMb) {
        return memoryClassMb <= 128 ? 480 : 720;
    }

    static int maxConcurrentDownloads(int memoryClassMb, int processors, int requested,
                                      boolean batterySaver, boolean powerSave,
                                      boolean thermalRestricted) {
        if (batterySaver || powerSave || thermalRestricted) return 1;
        int memory = Math.max(32, memoryClassMb);
        int cores = Math.max(1, processors);
        int deviceLimit;
        if (memory <= 128 || cores <= 2) {
            deviceLimit = 1;
        } else if (memory <= 192 || cores <= 4) {
            deviceLimit = 2;
        } else {
            deviceLimit = 3;
        }
        int userLimit = Math.max(1, Math.min(3, requested));
        return Math.max(1, Math.min(deviceLimit, userLimit));
    }

    static int concurrentFragments(int memoryClassMb, int processors, boolean fastMode) {
        int memory = Math.max(32, memoryClassMb);
        int cores = Math.max(1, processors);
        if (!fastMode || memory <= 128 || cores <= 2) return 1;
        if (memory <= 192 || cores <= 4) return 2;
        return 4;
    }

    static boolean thermalRestricted(Context context) {
        PowerManager manager = context.getSystemService(PowerManager.class);
        return manager != null
                && manager.getCurrentThermalStatus() >= PowerManager.THERMAL_STATUS_MODERATE;
    }

    static boolean powerConstrained(Context context) {
        PowerManager manager = context.getSystemService(PowerManager.class);
        boolean appSaver = LibraryStore.prefs(context).getBoolean("batterySaver", false);
        return appSaver || (manager != null
                && (manager.isPowerSaveMode()
                || manager.getCurrentThermalStatus() >= PowerManager.THERMAL_STATUS_MODERATE));
    }

    static int ffmpegThreads(int memoryClassMb, int processors, boolean powerConstrained) {
        return powerConstrained || memoryClassMb <= 128 || processors <= 2 ? 1 : 2;
    }
}
