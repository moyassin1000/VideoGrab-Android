package com.videograb.android;

import org.junit.Test;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import static org.junit.Assert.*;

public class AnalysisRecoveryTest {
    private static final String DIRECT = "https://www.youtube.com/watch?v=dQw4w9WgXcQ";
    private static final String SHARE = "https://fb.watch/example/";
    private static final String FACEBOOK = "https://www.facebook.com/reel/123";
    private static final AnalysisRecovery.Resolver NO_REDIRECT = (url, stopped) -> null;
    private static final AnalysisRecovery.RetryListener SILENT = (next, delay, redirected) -> {};
    private static final AnalysisRecovery.Sleeper NO_SLEEP = delay -> {};

    @Test public void networkFailureThenSuccess() throws Exception {
        List<Long> waits = new ArrayList<>();
        AnalysisRecovery.Result<String> result = AnalysisRecovery.run(DIRECT, () -> false,
                (url, n) -> {
                    if (n == 1) throw new IOException("Read timed out");
                    if (n == 2) throw new IOException("HTTP Error 503");
                    return "video";
                }, NO_REDIRECT, (next, delay, redirected) -> waits.add(delay), NO_SLEEP);
        assertEquals("video", result.value);
        assertEquals(DIRECT, result.url);
        assertEquals(3, result.attempts);
        assertEquals(Arrays.asList(2000L, 5000L), waits);
    }

    @Test public void stopsAfterThreeAttempts() throws Exception {
        AtomicInteger attempts = new AtomicInteger();
        try {
            AnalysisRecovery.run(DIRECT, () -> false, (url, n) -> {
                attempts.incrementAndGet();
                throw new IOException("HTTP Error 502");
            }, NO_REDIRECT, SILENT, NO_SLEEP);
            fail("Expected original error");
        } catch (IOException expected) {
            assertEquals(3, attempts.get());
            assertEquals("HTTP Error 502", expected.getMessage());
        }
    }

    @Test public void doesNotRetryRestrictedOrPermanentErrors() throws Exception {
        for (String error : Arrays.asList("HTTP Error 429", "HTTP Error 403", "Private video", "Login required",
                "Age restricted", "DRM protected", "No video formats", "Unsupported URL", "Video engine initialization failed")) {
            AtomicInteger attempts = new AtomicInteger();
            try {
                AnalysisRecovery.run(DIRECT, () -> false, (url, n) -> {
                    attempts.incrementAndGet();
                    throw new IOException(error);
                }, NO_REDIRECT, SILENT, NO_SLEEP);
                fail("Expected failure: " + error);
            } catch (IOException expected) {
                assertEquals(error, expected.getMessage());
                assertEquals(1, attempts.get());
            }
        }
    }

    @Test public void resolvesPublicShareOnlyAfterExtractionFailure() throws Exception {
        List<String> sources = new ArrayList<>();
        AnalysisRecovery.Result<String> result = AnalysisRecovery.run(SHARE, () -> false, (url, n) -> {
            sources.add(url);
            if (n == 1) throw new IOException("Unable to extract data");
            return "video";
        }, (url, canceled) -> FACEBOOK, SILENT, NO_SLEEP);
        assertEquals(Arrays.asList(SHARE, FACEBOOK), sources);
        assertEquals(FACEBOOK, result.url);
        assertEquals(2, result.attempts);
    }

    @Test public void refusesOffPlatformRedirectAndRateLimit() throws Exception {
        for (String error : Arrays.asList("Unsupported URL","HTTP Error 429")) {
            AtomicInteger resolverCalls = new AtomicInteger();
            try {
                AnalysisRecovery.run(SHARE, () -> false, (url, n) -> {
                    assertEquals(1, n);
                    throw new IOException(error);
                }, (url, canceled) -> {
                    resolverCalls.incrementAndGet();
                    return "https://example.com/video";
                }, SILENT, NO_SLEEP);
                fail("Expected original error");
            } catch (IOException expected) {
                assertEquals(error, expected.getMessage());
                assertEquals(error.contains("429") ? 0 : 1, resolverCalls.get());
            }
        }
    }

    @Test public void cancellationDuringBackoffPreventsSecondRequest() throws Exception {
        AtomicBoolean canceled = new AtomicBoolean(false);
        AtomicInteger attempts = new AtomicInteger();
        try {
            AnalysisRecovery.run(DIRECT, canceled::get, (url, n) -> {
                attempts.incrementAndGet();
                throw new IOException("Network is unreachable");
            }, NO_REDIRECT, SILENT, delay -> canceled.set(true));
            fail("Expected cancellation");
        } catch (InterruptedException expected) {
            assertEquals(1, attempts.get());
        }
    }

    @Test public void nestedAccessRestrictionOverridesTimeout() {
        assertEquals(AccessIssue.Kind.FORBIDDEN, AnalysisRecovery.classify(
                new IOException("Read timed out", new IOException("HTTP Error 403"))));
    }

    @Test public void earlierRateLimitIsNotHiddenByGenericError() {
        assertEquals(AccessIssue.Kind.RATE, AnalysisRecovery.classify(
                new IOException("ERROR: HTTP Error 429\nERROR: Unable to extract data")));
    }

    @Test public void resolverRestrictionStopsFallback() throws Exception {
        try {
            AnalysisRecovery.run(SHARE, () -> false, (url,n) -> {
                assertEquals(1,n);
                throw new IOException("Unsupported URL");
            }, (url,canceled) -> { throw new IOException("HTTP Error 429 while resolving share link"); },
                    SILENT, NO_SLEEP);
            fail("Expected rate-limit result");
        } catch (IOException expected) {
            assertEquals(AccessIssue.Kind.RATE, AnalysisRecovery.classify(expected));
        }
    }
}
