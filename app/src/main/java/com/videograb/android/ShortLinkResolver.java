package com.videograb.android;

import java.io.IOException;
import java.net.HttpURLConnection;
import java.net.URI;
import java.util.function.BooleanSupplier;

/** Resolve only known public media-share redirects, never account/login or off-platform URLs. */
final class ShortLinkResolver {
    private ShortLinkResolver() {}

    static String resolve(String original, BooleanSupplier canceled) throws Exception {
        if (!Platforms.isShortShareLink(original)) return null;
        String current = original;
        for (int hop = 0; hop < 3; hop++) {
            AnalysisRecovery.checkCanceled(canceled);
            HttpURLConnection connection = (HttpURLConnection) URI.create(current).toURL().openConnection();
            try {
                connection.setConnectTimeout(4_000);
                connection.setReadTimeout(4_000);
                connection.setInstanceFollowRedirects(false);
                connection.setRequestMethod("GET");
                int status = connection.getResponseCode();
                if (status == 401 || status == 403 || status == 429) {
                    throw new IOException("HTTP Error " + status + " while resolving share link");
                }
                if (status != 301 && status != 302 && status != 303 && status != 307 && status != 308) return null;
                String location = connection.getHeaderField("Location");
                if (location == null) return null;
                String next = URI.create(current).resolve(location).toString();
                if (Platforms.isDirectRedirectTarget(original, next)) return next;
                if (!Platforms.isSafeShareRedirect(original, next) || current.equals(next)) return null;
                current = next;
            } finally {
                connection.disconnect();
            }
        }
        return null;
    }
}
