package com.videograb.android;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

public class PlatformsTest {
    @Test
    public void recognizesExplicitPlatforms() {
        assertEquals("YouTube", Platforms.detect("https://youtu.be/demo"));
        assertEquals("YouTube", Platforms.detect("https://www.youtube.com/shorts/demo"));
        assertEquals("Instagram", Platforms.detect("https://www.instagram.com/reel/demo/"));
        assertEquals("TikTok", Platforms.detect("https://vm.tiktok.com/demo/"));
        assertEquals("Facebook", Platforms.detect("https://fb.watch/demo/"));
        assertEquals("Facebook", Platforms.detect("https://www.facebook.com/watch/demo"));
        assertEquals("X / Twitter", Platforms.detect("https://x.com/user/status/1"));
        assertEquals("X / Twitter", Platforms.detect("https://twitter.com/user/status/1"));
        assertEquals("Vimeo", Platforms.detect("https://vimeo.com/123"));
        assertEquals("Dailymotion", Platforms.detect("https://dai.ly/demo"));
        assertEquals("Dailymotion", Platforms.detect("https://www.dailymotion.com/video/demo"));
        assertEquals("Reddit", Platforms.detect("https://redd.it/demo"));
        assertEquals("Reddit", Platforms.detect("https://www.reddit.com/r/videos/demo"));
        assertEquals("Twitch", Platforms.detect("https://clips.twitch.tv/demo"));
    }

    @Test
    public void rejectsSpoofedDomainsAndInvalidLinks() {
        assertEquals("Web / Direct", Platforms.detect("https://youtube.com.example.org/a.mp4"));
        assertEquals("Web / Direct", Platforms.detect("https://example.com/video.mp4"));
        assertEquals("", Platforms.extract("not a link"));
        assertEquals("", Platforms.extract("https://user@example.org"));
    }

    @Test
    public void normalizesCopiedPublicLinksWithoutDroppingMeaningfulParameters() {
        assertEquals("https://www.youtube.com/watch?v=dQw4w9WgXcQ&t=5", Platforms.normalize(
                "شاهد الفيديو «https://youtu.be/dQw4w9WgXcQ?si=tracking&t=5»"));
        assertEquals("https://www.youtube.com/watch?v=dQw4w9WgXcQ&list=example", Platforms.normalize(
                "https://www.youtube.com/shorts/dQw4w9WgXcQ?list=example&feature=share"));
        assertEquals("https://www.instagram.com/reel/AbCd123/?foo=a%2Fb", Platforms.normalize(
                "https://www.instagram.com/reel/AbCd123/?igsh=tracking&foo=a%2Fb"));
        assertEquals("https://www.facebook.com/watch/?v=123", Platforms.normalize(
                "https://www.facebook.com/watch/?v=123&mibextid=tracking"));
        assertEquals("https://www.tiktok.com/@example/video/123?foo=keep", Platforms.normalize(
                "https://www.tiktok.com/@example/video/123?is_from_webapp=1&foo=keep"));
        assertEquals("https://vm.tiktok.com/abc/?_t=signed", Platforms.normalize(
                "https://vm.tiktok.com/abc/?_t=signed"));
        assertEquals("https://example.com/video.mp4?si=mustkeep&token=a%2Bb", Platforms.normalize(
                "https://example.com/video.mp4?si=mustkeep&token=a%2Bb"));
        assertEquals("https://example.com/video.mp4?token=abc.", Platforms.normalize(
                "https://example.com/video.mp4?token=abc."));
    }

    @Test
    public void validatesShareRedirectsStrictly() {
        String share = "https://fb.watch/abc/";
        org.junit.Assert.assertTrue(Platforms.isShortShareLink(share));
        org.junit.Assert.assertTrue(Platforms.isDirectRedirectTarget(share, "https://www.facebook.com/reel/123"));
        org.junit.Assert.assertTrue(Platforms.isSafeShareRedirect(share, "https://www.facebook.com/share/v/abc/"));
        org.junit.Assert.assertFalse(Platforms.isDirectRedirectTarget(share, "https://www.facebook.com.evil.example/reel/123"));
        org.junit.Assert.assertFalse(Platforms.isDirectRedirectTarget(share, "https://facebook.com/login/"));
        org.junit.Assert.assertFalse(Platforms.isDirectRedirectTarget(share, "http://facebook.com/reel/123"));
        org.junit.Assert.assertFalse(Platforms.isDirectRedirectTarget(share, "https://person@facebook.com/reel/123"));
        org.junit.Assert.assertFalse(Platforms.isDirectRedirectTarget(share, "https://facebook.com:8443/reel/123"));
        org.junit.Assert.assertFalse(Platforms.isDirectRedirectTarget(share, "https://www.tiktok.com/@x/video/123"));
        org.junit.Assert.assertFalse(Platforms.isSafeShareRedirect(share, "https://facebook.com/login/"));
        org.junit.Assert.assertFalse(Platforms.isDirectRedirectTarget(share, null));
    }

    @Test
    public void detectsYoutubePlaylistAndVideoIdsWithoutTrustingSpoofedHosts() {
        assertEquals("PL1234567890abcdef", Platforms.youtubePlaylistId(
                "https://www.youtube.com/playlist?list=PL1234567890abcdef"));
        assertEquals("PL1234567890abcdef", Platforms.youtubePlaylistId(
                "https://www.youtube.com/watch?v=dQw4w9WgXcQ&list=PL1234567890abcdef"));
        assertEquals("dQw4w9WgXcQ", Platforms.youtubeVideoId(
                "https://youtu.be/dQw4w9WgXcQ?list=PL1234567890abcdef"));
        assertEquals("", Platforms.youtubePlaylistId(
                "https://youtube.com.example.org/playlist?list=PL1234567890abcdef"));
        assertEquals("", Platforms.youtubePlaylistId(
                "https://www.youtube.com/playlist?list=bad%2Fvalue"));
    }
}
