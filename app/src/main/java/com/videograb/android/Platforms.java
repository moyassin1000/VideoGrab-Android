package com.videograb.android;

import java.net.URI;
import java.util.ArrayList;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class Platforms {
    private static final Pattern LINK = Pattern.compile("https?://[^\\s<>\\\"“”«»\\u200e\\u200f\\u202a-\\u202e\\u2066-\\u2069\\u00a0]+",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern YOUTUBE_ID = Pattern.compile("[A-Za-z0-9_-]{11}");
    private Platforms() {}

    public static String extract(String text) {
        if (text == null) return "";
        Matcher m = LINK.matcher(text);
        while (m.find()) {
            String url = m.group();
            // Strip an enclosing parenthesis, not a legitimate character at the end of a signed URL.
            if (m.start() > 0 && text.charAt(m.start() - 1) == '(' && url.endsWith(")")) {
                url = url.substring(0, url.length() - 1);
            }
            try {
                URI u = new URI(url);
                if (u.getHost() == null || u.getUserInfo() != null) continue;
                // Copied social posts commonly append punctuation. Preserve generic/direct URLs exactly.
                if (!platform(u).equals("Web / Direct") && u.getRawQuery() == null
                        && u.getRawFragment() == null) {
                    url = url.replaceAll("[),.،؛]+$", "");
                }
                return url;
            } catch (Exception ignored) {}
        }
        return "";
    }

    private static boolean domain(String h, String d) {
        return h.equals(d) || h.endsWith("." + d);
    }

    private static String platform(URI uri) {
        if (uri.getHost() == null) return "";
        String h = uri.getHost().toLowerCase(Locale.ROOT);
        if (domain(h, "youtube.com") || domain(h, "youtu.be")) return "YouTube";
        if (domain(h, "instagram.com")) return "Instagram";
        if (domain(h, "tiktok.com")) return "TikTok";
        if (domain(h, "facebook.com") || domain(h, "fb.watch") || domain(h, "fb.com")) return "Facebook";
        if (domain(h, "x.com") || domain(h, "twitter.com")) return "X / Twitter";
        if (domain(h, "vimeo.com")) return "Vimeo";
        if (domain(h, "dailymotion.com") || domain(h, "dai.ly")) return "Dailymotion";
        if (domain(h, "reddit.com") || domain(h, "redd.it")) return "Reddit";
        if (domain(h, "twitch.tv")) return "Twitch";
        return "Web / Direct";
    }

    public static String detect(String text) {
        String url = extract(text);
        return url.isEmpty() ? "" : platform(URI.create(url));
    }

    private static URI httpsUri(String url) {
        try {
            URI uri = new URI(url);
            if (!"https".equalsIgnoreCase(uri.getScheme()) || uri.getHost() == null
                    || uri.getUserInfo() != null || (uri.getPort() != -1 && uri.getPort() != 443)) return null;
            return uri;
        } catch (Exception ignored) { return null; }
    }

    /** Remove only known share-tracking parameters from recognized public media routes. */
    public static String normalize(String text) {
        String url = extract(text);
        URI uri = httpsUri(url);
        if (uri == null) return url;
        String p = platform(uri);
        String host = uri.getHost().toLowerCase(Locale.ROOT);
        String path = uri.getRawPath();
        ArrayList<String> query = new ArrayList<>();
        if (uri.getRawQuery() != null) {
            for (String part : uri.getRawQuery().split("&", -1)) query.add(part);
        }
        String base = uri.getScheme() + "://" + uri.getRawAuthority() + path;
        if ("YouTube".equals(p)) {
            String videoId = null;
            if (domain(host, "youtu.be") && path.matches("/[A-Za-z0-9_-]{11}/?")) {
                videoId = path.substring(1).replace("/", "");
            } else if (path.matches("/shorts/[A-Za-z0-9_-]{11}/?")) {
                videoId = path.substring("/shorts/".length()).replace("/", "");
            }
            if (videoId != null) {
                final String id = videoId;
                query.removeIf(q -> key(q).equals("v"));
                query.add(0, "v=" + id);
                base = "https://www.youtube.com/watch";
            } else if (!path.equals("/watch") || !hasVideoId(query)) {
                return url;
            }
            query.removeIf(q -> key(q).equals("si") || key(q).equals("feature"));
        } else if (isDirectMedia(uri)) {
            if ("Instagram".equals(p)) query.removeIf(q -> key(q).equals("igsh") || key(q).equals("igshid"));
            else if ("Facebook".equals(p)) query.removeIf(q -> key(q).equals("mibextid"));
            else if ("TikTok".equals(p)) query.removeIf(q -> key(q).equals("is_from_webapp") || key(q).equals("sender_device"));
            else return url;
        } else return url;
        return base + (query.isEmpty() ? "" : "?" + String.join("&", query))
                + (uri.getRawFragment() == null ? "" : "#" + uri.getRawFragment());
    }

    private static String key(String queryPart) {
        int equals = queryPart.indexOf('=');
        return equals < 0 ? queryPart : queryPart.substring(0, equals);
    }

    private static boolean hasVideoId(ArrayList<String> query) {
        for (String part : query)
            if (part.startsWith("v=") && YOUTUBE_ID.matcher(part.substring(2)).matches()) return true;
        return false;
    }

    static String youtubeVideoId(String text) {
        String url = extract(text);
        URI uri = httpsUri(url);
        if (uri == null || !"YouTube".equals(platform(uri))) return "";
        String host = uri.getHost().toLowerCase(Locale.ROOT);
        String path = uri.getRawPath() == null ? "" : uri.getRawPath();
        if (domain(host, "youtu.be") && path.matches("/[A-Za-z0-9_-]{11}/?")) {
            return path.substring(1).replace("/", "");
        }
        if (path.matches("/shorts/[A-Za-z0-9_-]{11}/?")) {
            return path.substring("/shorts/".length()).replace("/", "");
        }
        return queryValue(uri, "v", YOUTUBE_ID);
    }

    static String youtubePlaylistId(String text) {
        String url = extract(text);
        URI uri = httpsUri(url);
        if (uri == null || !"YouTube".equals(platform(uri))) return "";
        return queryValue(uri, "list", Pattern.compile("[A-Za-z0-9_-]{10,200}"));
    }

    private static String queryValue(URI uri, String wanted, Pattern valuePattern) {
        String raw = uri.getRawQuery();
        if (raw == null) return "";
        for (String part : raw.split("&")) {
            int equals = part.indexOf('=');
            if (equals <= 0 || !wanted.equals(part.substring(0, equals))) continue;
            String value = part.substring(equals + 1);
            if (valuePattern.matcher(value).matches()) return value;
        }
        return "";
    }

    static boolean isShortShareLink(String url) {
        URI uri = httpsUri(url);
        if (uri == null) return false;
        String h = uri.getHost().toLowerCase(Locale.ROOT);
        String path = uri.getPath();
        String lower = path.toLowerCase(Locale.ROOT);
        if (lower.matches(".*/(?:login|signin|sign-in|checkpoint|challenge|accounts|consent)(?:/.*)?")) return false;
        switch (platform(uri)) {
            case "Facebook": return (domain(h, "fb.watch") && path.matches("/[A-Za-z0-9_-]+/?"))
                    || path.startsWith("/share/");
            case "TikTok": return ((h.equals("vm.tiktok.com") || h.equals("vt.tiktok.com")) && path.matches("/[A-Za-z0-9_-]+/?"))
                    || path.startsWith("/t/");
            case "Instagram": return path.startsWith("/share/");
            default: return false;
        }
    }

    private static boolean isDirectMedia(URI uri) {
        String path = uri.getPath();
        if (path == null) return false;
        switch (platform(uri)) {
            case "Facebook":
                if (domain(uri.getHost().toLowerCase(Locale.ROOT), "fb.watch")) return false;
                return path.matches("/(?:reel|reels)/[0-9]+/?")
                        || path.matches("/(?:[^/]+/)?videos/[0-9]+/?")
                        || ((path.equals("/watch") || path.equals("/watch/") || path.equals("/video.php"))
                        && uri.getRawQuery() != null && Pattern.compile("(?:^|&)v=[0-9]+(?:&|$)").matcher(uri.getRawQuery()).find());
            case "TikTok": return path.matches("/@[^/]+/video/[0-9]+/?") || path.matches("/v/[0-9]+(?:\\.html)?/?");
            case "Instagram": return path.matches("/(?:reel|reels|p|tv)/[A-Za-z0-9_-]+/?");
            default: return false;
        }
    }

    private static boolean samePlatform(String original, URI target) {
        URI source = httpsUri(original);
        return source != null && target != null && platform(source).equals(platform(target));
    }

    static boolean isDirectRedirectTarget(String original, String target) {
        URI uri = httpsUri(target);
        return isShortShareLink(original) && samePlatform(original, uri) && isDirectMedia(uri);
    }

    static boolean isSafeShareRedirect(String original, String target) {
        URI uri = httpsUri(target);
        return isShortShareLink(original) && samePlatform(original, uri) && isShortShareLink(target);
    }
}
