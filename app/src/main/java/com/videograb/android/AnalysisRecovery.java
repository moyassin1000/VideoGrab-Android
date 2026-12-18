package com.videograb.android;

import java.util.function.BooleanSupplier;

/** Bounded recovery of one analysis. Never retries access restrictions or rate limits. */
final class AnalysisRecovery {
    static final int MAX_ATTEMPTS = 3;
    static final long OVERALL_TIMEOUT_MS = 150_000L;
    static final int SOCKET_TIMEOUT_SECONDS = 20;

    interface Attempt<T> { T run(String url, int number) throws Exception; }
    interface Resolver { String resolve(String url, BooleanSupplier canceled) throws Exception; }
    interface RetryListener { void onRetry(int nextAttempt, long delayMs, boolean redirected); }
    interface Sleeper { void sleep(long delayMs) throws InterruptedException; }

    static final class Result<T> {
        final T value;
        final String url;
        final int attempts;

        Result(T value, String url, int attempts) {
            this.value = value;
            this.url = url;
            this.attempts = attempts;
        }
    }

    private AnalysisRecovery() {}

    static AccessIssue.Kind classify(Throwable error) {
        // Give a restriction in any relevant cause priority over a transport error.
        StringBuilder causes = new StringBuilder();
        Throwable cause = error;
        for (int i = 0; i < 8 && cause != null; i++, cause = cause.getCause()) {
            String message = cause.getMessage();
            if (message == null || message.trim().isEmpty()) message = cause.getClass().getSimpleName();
            // Keep earlier HTTP/restriction diagnostics even when the extractor's last line is generic.
            causes.append(' ').append(message.replaceAll("(?i)https?://[^\\s]+", "[URL]"));
        }
        AccessIssue.Kind kind = AccessIssue.classify(causes.toString());
        if (kind != AccessIssue.Kind.OTHER) return kind;
        return DownloadRecoveryPolicy.isTransientNetworkFailure(error)
                ? AccessIssue.Kind.NETWORK : AccessIssue.Kind.OTHER;
    }

    static long delayMs(int failedAttempt) {
        return failedAttempt <= 1 ? 2_000L : 5_000L;
    }

    static void checkCanceled(BooleanSupplier canceled) throws InterruptedException {
        if (canceled.getAsBoolean() || Thread.currentThread().isInterrupted()) {
            throw new InterruptedException("Analysis canceled");
        }
    }

    static <T> Result<T> run(String original, BooleanSupplier canceled, Attempt<T> attempt,
                             Resolver resolver, RetryListener listener, Sleeper sleeper)
            throws Exception {
        String url = original;
        boolean redirectChecked = false;
        for (int number = 1; number <= MAX_ATTEMPTS; number++) {
            checkCanceled(canceled);
            try {
                T value = attempt.run(url, number);
                checkCanceled(canceled);
                return new Result<>(value, url, number);
            } catch (InterruptedException e) {
                throw e;
            } catch (Exception error) {
                checkCanceled(canceled);
                if (number == MAX_ATTEMPTS) throw error;
                AccessIssue.Kind kind = classify(error);
                // Only public share URLs get this fallback, and only for extraction/URL failures.
                if (!redirectChecked && Platforms.isShortShareLink(url)
                        && (kind == AccessIssue.Kind.EXTRACTOR || kind == AccessIssue.Kind.UNSUPPORTED
                        || kind == AccessIssue.Kind.OTHER)) {
                    redirectChecked = true;
                    String target = null;
                    try {
                        target = resolver.resolve(url, canceled);
                    } catch (InterruptedException e) {
                        throw e;
                    } catch (Exception redirectError) {
                        AccessIssue.Kind redirectKind = classify(redirectError);
                        if (redirectKind == AccessIssue.Kind.RATE || AccessIssue.restricted(redirectKind))
                            throw redirectError;
                        // Keep the original extractor diagnosis if redirect resolution is unavailable.
                    }
                    checkCanceled(canceled);
                    if (Platforms.isDirectRedirectTarget(url, target)) {
                        url = Platforms.normalize(target);
                        listener.onRetry(number + 1, 0, true);
                        continue;
                    }
                }
                if (kind != AccessIssue.Kind.NETWORK) throw error;
                long delay = delayMs(number);
                listener.onRetry(number + 1, delay, false);
                // Cancellation remains responsive during backoff; no new request after cancellation.
                while (delay > 0) {
                    checkCanceled(canceled);
                    long slice = Math.min(200L, delay);
                    sleeper.sleep(slice);
                    delay -= slice;
                }
            }
        }
        throw new IllegalStateException("Analysis attempts exhausted");
    }
}
