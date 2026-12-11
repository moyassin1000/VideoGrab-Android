package com.videograb.android;

import java.util.Locale;
import java.util.regex.Pattern;

/** Retry policy for temporary transport and server failures; access/permission errors are not retried. */
final class DownloadRecoveryPolicy {
    static final int MAX_AUTO_RETRIES = 6;
    static final long INITIAL_DELAY_MS = 15_000L;
    static final long MAX_DELAY_MS = 5 * 60_000L;

    private static final Pattern RETRYABLE_HTTP_STATUS = Pattern.compile(
            "\\bHTTP(?:\\s+Error|\\s+status|\\s+response)?\\s*[:=]?\\s*(?:408|425|429|5\\d{2})\\b",
            Pattern.CASE_INSENSITIVE);

    private DownloadRecoveryPolicy() {}

    static boolean canRetry(int retryCount) {
        return retryCount < MAX_AUTO_RETRIES;
    }

    static long retryDelayMs(int retryNumber) {
        int exponent = Math.max(0, Math.min(10, retryNumber - 1));
        long delay = INITIAL_DELAY_MS * (1L << exponent);
        return Math.min(MAX_DELAY_MS, delay);
    }

    static boolean isTransientNetworkFailure(Throwable error) {
        StringBuilder message = new StringBuilder();
        Throwable current = error;
        for (int depth = 0; current != null && depth < 8; depth++, current = current.getCause()) {
            if (current.getMessage() != null) message.append(' ').append(current.getMessage());
        }
        String value = message.toString().toLowerCase(Locale.ROOT);
        if (RETRYABLE_HTTP_STATUS.matcher(value).find()) return true;
        String[] markers = {
                "timed out", "timeout", "read timed out", "connection reset",
                "connection aborted", "connection refused", "connection closed",
                "remote end closed", "server disconnected", "broken pipe",
                "network is unreachable", "no route to host", "temporary failure in name resolution",
                "name or service not known", "unable to resolve host", "unknown host",
                "no address associated with hostname", "incomplete read", "unexpected eof",
                "ssl: eof occurred", "tls handshake timeout", "temporary network failure"
        };
        for (String marker : markers) {
            if (value.contains(marker)) return true;
        }
        return false;
    }
}
