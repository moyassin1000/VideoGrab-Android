package com.videograb.android;

import java.util.Locale;
import java.util.regex.Pattern;

final class AccessIssue {
    enum Kind {
        AGE, LOGIN, PRIVATE, REMOVED, REGION, DRM, FORBIDDEN, NETWORK, RATE,
        UNSUPPORTED, NO_FORMAT, PLAYLIST, LIVE, ENGINE, EXTRACTOR, OTHER
    }

    private static boolean has(String text, String... markers) {
        for (String marker : markers) if (text.contains(marker)) return true;
        return false;
    }

    private static boolean http(String text, String status) {
        return Pattern.compile("\\bhttp(?:\\s+error|\\s+status|\\s+response)?\\s*[:=]?\\s*(?:" + status + ")\\b")
                .matcher(text).find();
    }

    static Kind classify(String text) {
        String s = text == null ? "" : text.toLowerCase(Locale.ROOT);
        if (has(s, "video engine initialization failed", "engine version mismatch", "bundled engine checksum mismatch",
                "engine/yt-dlp", "ffmpeg c++ runtime missing")) return Kind.ENGINE;
        if (has(s, "age-restricted", "age restricted", "verify your age", "confirm your age", "age restriction")) return Kind.AGE;
        if (has(s, "private video", "video is private", "friends only", "not authorized to access")) return Kind.PRIVATE;
        if (has(s, "drm protected", "drm-protected", "drm protection", "protected by drm", "all formats have drm")) return Kind.DRM;
        if (has(s, "not available in your country", "not available in your region", "geo-restricted", "geo restricted")) return Kind.REGION;
        if (has(s, "deleted", "removed by", "video has been removed", "no longer available")) return Kind.REMOVED;
        if (http(s, "429") || has(s, "too many requests", "rate limit")) return Kind.RATE;
        if (http(s, "401") || has(s, "requires authentication", "login required", "log in", "sign in",
                "login is required", "authentication required", "cookies are needed")) return Kind.LOGIN;
        if (http(s, "403") || has(s, "access denied", "forbidden")) return Kind.FORBIDDEN;
        if (http(s, "404|410")) return Kind.REMOVED;
        if (http(s, "408|425|5[0-9]{2}") || has(s, "timed out", "timeout", "connection reset",
                "connection aborted", "connection closed", "connection refused", "unable to resolve",
                "temporary failure in name resolution", "unknown host", "network is unreachable",
                "server disconnected", "remote end closed", "broken pipe", "unexpected eof",
                "incomplete read", "no route to host", "temporary network failure")) return Kind.NETWORK;
        if (has(s, "choose one video", "playlist is not supported")) return Kind.PLAYLIST;
        if (has(s, "live streams are not supported")) return Kind.LIVE;
        if (has(s, "requested format is not available", "no video formats", "no downloadable formats",
                "no suitable formats", "no formats found")) return Kind.NO_FORMAT;
        if (has(s, "unsupported url", "not a valid url", "unsupported link")) return Kind.UNSUPPORTED;
        if (has(s, "unable to extract", "could not extract", "invalid video metadata",
                "failed to extract", "unable to parse")) return Kind.EXTRACTOR;
        return Kind.OTHER;
    }

    static String message(Kind k, boolean ar) {
        switch (k) {
            case AGE: return ar ? "المصدر يتطلب التحقق من العمر أو تسجيل الدخول." : "The source requires age verification or login.";
            case LOGIN: return ar ? "المصدر يتطلب تسجيل الدخول. افتح الفيديو في الموقع الرسمي." : "The source requires login. Open the official video.";
            case PRIVATE: return ar ? "الفيديو خاص أو لا تتوفر صلاحية الوصول إليه." : "The video is private or access is unavailable.";
            case REMOVED: return ar ? "الفيديو أو الرابط غير متاح في المصدر." : "The video or link is no longer available from the source.";
            case REGION: return ar ? "الفيديو غير متاح في منطقتك." : "The video is not available in your region.";
            case DRM: return ar ? "الفيديو محمي باستخدام DRM ولا يمكن تنزيله بالتطبيق." : "The video is DRM-protected and cannot be downloaded by the app.";
            case FORBIDDEN: return ar ? "المصدر رفض الطلب (403). تحقق من أن الفيديو متاح للعامة." : "The source denied access (403). Check that the video is publicly available.";
            case RATE: return ar ? "المصدر يقيّد الطلبات مؤقتاً. انتظر قليلاً قبل إعادة المحاولة." : "The source is rate limiting requests. Wait before retrying.";
            case NETWORK: return ar ? "تعذر الاتصال أو لم يستجب خادم المصدر. تحقق من الإنترنت وأعد المحاولة." : "The network or source server did not respond. Check your connection and retry.";
            case UNSUPPORTED: return ar ? "الرابط غير مدعوم. جرّب رابط الفيديو الأصلي مباشرةً." : "Unsupported link. Try the original video URL.";
            case NO_FORMAT: return ar ? "لم يعرض المصدر صيغة فيديو قابلة للتنزيل." : "The source did not expose a downloadable video format.";
            case PLAYLIST: return ar ? "تعذر استيراد القائمة. استخدم رابط قائمة تشغيل YouTube عامة." : "Could not import the playlist. Use a public YouTube playlist URL.";
            case LIVE: return ar ? "البث المباشر غير مدعوم. جرّب الفيديو بعد انتهاء البث." : "Live streams are not supported. Try the video when the stream ends.";
            case ENGINE: return ar ? "تعذر تشغيل محرك الفيديو. تحقق من تحديث التطبيق واعرض التفاصيل." : "The video engine could not start. Check for app updates and view details.";
            case EXTRACTOR: return ar ? "لم يتمكن المحرك من قراءة بيانات الفيديو من المصدر. اعرض التفاصيل." : "The engine could not read video metadata from the source. View details.";
            default: return ar ? "تعذر استخراج بيانات الفيديو. اضغط لعرض التفاصيل." : "Could not extract video details. Tap to see details.";
        }
    }

    static boolean restricted(Kind k) {
        return k == Kind.AGE || k == Kind.LOGIN || k == Kind.PRIVATE || k == Kind.DRM
                || k == Kind.REGION || k == Kind.FORBIDDEN;
    }
}
