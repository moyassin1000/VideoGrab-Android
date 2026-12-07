package com.videograb.android;
import org.junit.Test;
import static org.junit.Assert.*;
public class MediaIdentityTest {
 @Test public void keysAreStableAndQualitySpecific(){String a=MediaIdentity.key("https://example.org/video","720p");assertEquals(64,a.length());assertEquals(a,MediaIdentity.key("https://example.org/video","720p"));assertNotEquals(a,MediaIdentity.key("https://example.org/video","1080p"));assertNotEquals(a,MediaIdentity.key("https://example.org/other","720p"));}
}