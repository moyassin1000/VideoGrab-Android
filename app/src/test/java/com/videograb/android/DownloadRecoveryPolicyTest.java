package com.videograb.android;

import org.junit.Test;

import java.io.IOException;

import static org.junit.Assert.*;

public class DownloadRecoveryPolicyTest {
    @Test public void retriesTransientNetworkFailures() {
        assertTrue(DownloadRecoveryPolicy.isTransientNetworkFailure(
                new IOException("Read timed out")));
        assertTrue(DownloadRecoveryPolicy.isTransientNetworkFailure(
                new IOException("HTTP Error 503: Service Unavailable")));
        assertTrue(DownloadRecoveryPolicy.isTransientNetworkFailure(
                new IOException("Temporary failure in name resolution")));
    }

    @Test public void doesNotRetryAccessDeniedResponses() {
        assertFalse(DownloadRecoveryPolicy.isTransientNetworkFailure(
                new IOException("HTTP Error 403: Forbidden")));
        assertFalse(DownloadRecoveryPolicy.isTransientNetworkFailure(
                new IOException("Unsupported URL")));
    }

    @Test public void retryDelayUsesBoundedExponentialBackoff() {
        assertEquals(15_000L, DownloadRecoveryPolicy.retryDelayMs(1));
        assertEquals(30_000L, DownloadRecoveryPolicy.retryDelayMs(2));
        assertEquals(60_000L, DownloadRecoveryPolicy.retryDelayMs(3));
        assertEquals(DownloadRecoveryPolicy.MAX_DELAY_MS,
                DownloadRecoveryPolicy.retryDelayMs(10));
    }

    @Test public void capsAutomaticRetries() {
        assertTrue(DownloadRecoveryPolicy.canRetry(0));
        assertTrue(DownloadRecoveryPolicy.canRetry(5));
        assertFalse(DownloadRecoveryPolicy.canRetry(6));
    }
}
