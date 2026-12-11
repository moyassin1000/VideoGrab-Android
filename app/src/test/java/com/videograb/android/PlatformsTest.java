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
}
