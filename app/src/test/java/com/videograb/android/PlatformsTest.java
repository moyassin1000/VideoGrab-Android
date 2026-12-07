package com.videograb.android;
import org.junit.Test;
import static org.junit.Assert.*;
public class PlatformsTest {
 @Test public void detectPlatforms(){
  assertEquals("YouTube",Platforms.detect("https://youtu.be/demo"));
  assertEquals("Instagram",Platforms.detect("https://www.instagram.com/reel/demo/"));
  assertEquals("TikTok",Platforms.detect("https://vm.tiktok.com/demo/"));
  assertEquals("Facebook",Platforms.detect("https://fb.watch/demo/"));
  assertEquals("Web / Direct",Platforms.detect("https://youtube.com.example.org/a.mp4"));
  assertEquals("",Platforms.extract("not a link"));
  assertEquals("",Platforms.extract("https://user@example.org"));
 }
}