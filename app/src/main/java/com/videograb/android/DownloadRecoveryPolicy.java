package com.videograb.android;

import java.util.Locale;

/** Retry policy for temporary transport and server failures; access/permission errors are not retried. */
final class DownloadRecoveryPolicy {
    static final int MAX_AUTO_RETRIES = 6;
    static final long INITIAL_DELAY_MS = 15_000L;
    static final long MAX_DELAY_MS = 5 * 60_000L;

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
        String[] markers = {
                "timed out", "timeout", "read timed out", "connection reset",
                "connection aborted", "connection refused", "connection closed",
                "remote end closed", "server disconnected", "broken pipe",
                "network is unreachable", "no route to host", "temporary failure in name resolution",
                "name or service not known", "unable to resolve host", "unknown host",
                "no address associated with hostname", "incomplete read", "unexpected eof",
                "ssl: eof occurred", "tls handshake timeout", "temporary network failure",
                "http error 408", "http error 425", "http error 429",
                "http error 500", "http error 501", "http error 502",
                "http error 503", "http error 504", "http error 505",
                "http status 408", "http status 425", "http status 429",
                "http status 500", "http status 502", "http status 503", "http status 504"
        };
        for (String marker : markers) {
            if (value.contains(marker)) return true;
        }
        return false;
    }
}
